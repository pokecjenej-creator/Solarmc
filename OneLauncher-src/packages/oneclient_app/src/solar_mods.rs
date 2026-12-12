//! Solar mod hot-fixes: newer Solar mod jars published to Supabase Storage without a launcher release.
//!
//! `mods/mods.json` in the public update bucket is `{ "payload": <base64 JSON>, "signature": <base64 minisign> }`,
//! signed with the same key as launcher updates (`UPDATER_PUBKEY`), so only whoever holds the release key can
//! ship a jar. The payload lists one jar per Minecraft version with its SHA-256, size and publish time. A jar is
//! only used when it was published after the jars bundled in this launcher (`SOLAR_BUNDLE_TIME`), so a newer
//! launcher release always wins over an older hot-fix. Verified jars are cached in `<data dir>/solar-mods`, so
//! they keep working offline. Dropping a version from the manifest rolls it back to the bundled jar.

use std::collections::BTreeMap;
use std::path::{Path, PathBuf};
use std::sync::Arc;
use std::time::Duration;

use base64::Engine;
use oneclient_core::LauncherState;
use serde::{Deserialize, Serialize};
use sha2::{Digest, Sha256};

use crate::constants::UPDATER_PUBKEY;

pub const MANIFEST_URL: &str =
    "https://api.solarmc.fun/storage/v1/object/public/rclient-updates/mods/mods.json";
/// Only jars from this bucket folder are accepted, whatever the (signed) manifest says.
const JAR_URL_PREFIX: &str = "https://api.solarmc.fun/storage/v1/object/public/rclient-updates/mods/";
/// When the bundled jars were last changed (unix seconds), set by build.rs.
pub const BUNDLE_TIME: u64 = match u64::from_str_radix(env!("SOLAR_BUNDLE_TIME"), 10) {
    Ok(t) => t,
    Err(_) => 0,
};
const MAX_JAR: u64 = 50 * 1024 * 1024;
const MANIFEST_TIMEOUT: Duration = Duration::from_secs(8);
const JAR_TIMEOUT: Duration = Duration::from_secs(60);

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct ModEntry {
    pub url: String,
    pub sha256: String,
    pub size: u64,
    pub published: u64,
}

#[derive(Debug, Clone, Default, PartialEq, Eq, Serialize, Deserialize)]
pub struct Manifest {
    #[serde(default)]
    pub mods: BTreeMap<String, ModEntry>,
}

#[derive(Deserialize)]
struct SignedManifest {
    payload: String,
    signature: String,
}

/// What is in the cache folder: Minecraft version -> the entry its jar was downloaded and verified for.
type CacheState = BTreeMap<String, ModEntry>;

fn b64(s: &str) -> anyhow::Result<Vec<u8>> {
    Ok(base64::engine::general_purpose::STANDARD.decode(s.trim())?)
}

pub fn sha256_hex(bytes: &[u8]) -> String {
    Sha256::digest(bytes).iter().map(|b| format!("{b:02x}")).collect()
}

/// Checks the minisign signature (cargo-packager format: base64 of the minisign text) and parses the payload.
pub fn verify_manifest(raw: &[u8], pubkey_b64: &str, jar_prefix: &str) -> anyhow::Result<Manifest> {
    let signed: SignedManifest = serde_json::from_slice(raw)?;
    let payload = b64(&signed.payload)?;
    let public_key = minisign_verify::PublicKey::decode(std::str::from_utf8(&b64(pubkey_b64)?)?)?;
    let signature = minisign_verify::Signature::decode(std::str::from_utf8(&b64(&signed.signature)?)?)?;
    public_key
        .verify(&payload, &signature, false)
        .map_err(|e| anyhow::anyhow!("mod manifest signature is not valid: {e}"))?;
    let manifest: Manifest = serde_json::from_slice(&payload)?;
    for (mc, entry) in &manifest.mods {
        anyhow::ensure!(entry.url.starts_with(jar_prefix), "jar for {mc} is outside the update bucket");
        anyhow::ensure!(entry.sha256.len() == 64, "bad sha256 for {mc}");
        anyhow::ensure!(entry.size > 0 && entry.size <= MAX_JAR, "bad size for {mc}");
    }
    Ok(manifest)
}

/// The entries this launcher should use: only Minecraft versions it has a Solar jar for, and only jars
/// published after its bundled ones.
pub fn wanted(manifest: &Manifest, bundle_time: u64) -> CacheState {
    manifest
        .mods
        .iter()
        .filter(|(mc, e)| e.published > bundle_time && crate::rclient::mod_jar_for(mc).is_some())
        .map(|(mc, e)| (mc.clone(), e.clone()))
        .collect()
}

fn cache_dir() -> anyhow::Result<PathBuf> {
    Ok(oneclient_common::paths::data_dir()?.join("solar-mods"))
}

fn jar_path(dir: &Path, mc: &str) -> PathBuf {
    dir.join(format!("rclient-{mc}.jar"))
}

fn read_state(dir: &Path) -> CacheState {
    std::fs::read(dir.join("state.json"))
        .ok()
        .and_then(|b| serde_json::from_slice(&b).ok())
        .unwrap_or_default()
}

fn write_state(dir: &Path, state: &CacheState) -> anyhow::Result<()> {
    let tmp = dir.join("state.json.tmp");
    std::fs::write(&tmp, serde_json::to_vec_pretty(state)?)?;
    std::fs::rename(tmp, dir.join("state.json"))?;
    Ok(())
}

/// The hot-fix jar for a Minecraft version, if one is cached, verified and newer than the bundled jar.
pub fn cached_jar(mc: &str) -> Option<Vec<u8>> {
    let dir = cache_dir().ok()?;
    cached_jar_in(&dir, mc, BUNDLE_TIME)
}

fn cached_jar_in(dir: &Path, mc: &str, bundle_time: u64) -> Option<Vec<u8>> {
    let entry = read_state(dir).remove(mc)?;
    if entry.published <= bundle_time {
        return None;
    }
    let bytes = std::fs::read(jar_path(dir, mc)).ok()?;
    (bytes.len() as u64 == entry.size && sha256_hex(&bytes) == entry.sha256).then_some(bytes)
}

/// Brings the cache in line with a verified manifest: downloads what is new, deletes what is no longer wanted.
async fn sync_cache<F, Fut>(dir: &Path, want: &CacheState, download: F) -> anyhow::Result<()>
where
    // owned url + owned future (no async closure borrowing): keeps the future Send for the UI task
    F: Fn(String) -> Fut,
    Fut: std::future::Future<Output = anyhow::Result<Vec<u8>>> + Send,
{
    std::fs::create_dir_all(dir)?;
    let mut state = read_state(dir);

    // rollbacks / superseded by a newer launcher
    let stale: Vec<String> = state.keys().filter(|mc| !want.contains_key(*mc)).cloned().collect();
    for mc in stale {
        let _ = std::fs::remove_file(jar_path(dir, &mc));
        state.remove(&mc);
        tracing::info!(mc_version = %mc, "Solar mod hot-fix withdrawn, using the bundled jar");
    }
    write_state(dir, &state)?;

    for (mc, entry) in want {
        if state.get(mc) == Some(entry) && cached_jar_in(dir, mc, 0).is_some() {
            continue;
        }
        let result = async {
            let bytes = download(entry.url.clone()).await?;
            anyhow::ensure!(bytes.len() as u64 == entry.size, "size mismatch");
            anyhow::ensure!(sha256_hex(&bytes) == entry.sha256, "checksum mismatch");
            anyhow::ensure!(bytes.starts_with(b"PK"), "not a jar");
            Ok(bytes)
        }
        .await;
        match result {
            Ok(bytes) => {
                let tmp = dir.join(format!("rclient-{mc}.jar.tmp"));
                std::fs::write(&tmp, &bytes)?;
                std::fs::rename(&tmp, jar_path(dir, mc))?;
                state.insert(mc.clone(), entry.clone());
                write_state(dir, &state)?;
                tracing::info!(mc_version = %mc, sha256 = %entry.sha256, "downloaded a Solar mod hot-fix");
            }
            // keep whatever verified jar was there before
            Err(err) => tracing::warn!(mc_version = %mc, "Solar mod hot-fix download failed: {err:#}"),
        }
    }
    Ok(())
}

/// Fetches the manifest and updates the cache. Failures only log: the cached or bundled jar is used then.
pub async fn refresh(state: &Arc<LauncherState>) {
    let http = state.services.requester.http();
    let (manifest_url, jar_prefix) = endpoints();
    let result = match cache_dir() {
        Ok(dir) => refresh_from(&http, &manifest_url, &jar_prefix, UPDATER_PUBKEY, &dir, BUNDLE_TIME).await,
        Err(err) => Err(err),
    };
    if let Err(err) = result {
        tracing::warn!("could not check for Solar mod hot-fixes: {err:#}");
    }
}

/// The real bucket; debug builds can point at a local folder server with SOLAR_MODS_BASE (for testing
/// publish-mods.ps1 -DryRun output).
fn endpoints() -> (String, String) {
    #[cfg(debug_assertions)]
    if let Ok(base) = std::env::var("SOLAR_MODS_BASE") {
        let base = format!("{}/", base.trim_end_matches('/'));
        return (format!("{base}mods.json"), base);
    }
    (MANIFEST_URL.to_string(), JAR_URL_PREFIX.to_string())
}

pub async fn refresh_from(
    http: &reqwest::Client,
    manifest_url: &str,
    jar_prefix: &str,
    pubkey: &str,
    dir: &Path,
    bundle_time: u64,
) -> anyhow::Result<()> {
    let response = http.get(manifest_url).timeout(MANIFEST_TIMEOUT).send().await?;
    let manifest = if response.status() == reqwest::StatusCode::NOT_FOUND {
        // nothing published yet: same as an empty manifest
        Manifest::default()
    } else {
        let raw = response.error_for_status()?.bytes().await?;
        verify_manifest(&raw, pubkey, jar_prefix)?
    };
    let want = wanted(&manifest, bundle_time);
    let download = |jar_url: String| {
        let http = http.clone();
        async move {
            let response = http.get(jar_url).timeout(JAR_TIMEOUT).send().await?.error_for_status()?;
            anyhow::Ok(response.bytes().await?.to_vec())
        }
    };
    sync_cache(dir, &want, download).await
}

#[cfg(test)]
mod tests {
    use super::*;

    // Test-only key pair made with `cargo packager signer generate` (password "test"); not a release key.
    const TEST_PUBKEY: &str = include_str!("../tests/fixtures/solar_mods/test.key.pub");
    const SIGNED: &[u8] = include_bytes!("../tests/fixtures/solar_mods/mods.json");
    // the fixture was signed when the files were on Supabase; its jar urls start here
    const SIGNED_PREFIX: &str = "https://ovuqtzkvkpfdubvoejvx.supabase.co/storage/v1/object/public/rclient-updates/mods/";

    #[test]
    fn verifies_a_signed_manifest() {
        let m = verify_manifest(SIGNED, TEST_PUBKEY.trim(), SIGNED_PREFIX).expect("valid manifest");
        let e = &m.mods["1.21.11"];
        assert_eq!(e.size, 4);
        assert_eq!(e.published, 2_000_000_000);
    }

    #[test]
    fn rejects_the_wrong_key_and_tampering() {
        assert!(verify_manifest(SIGNED, UPDATER_PUBKEY, SIGNED_PREFIX).is_err());
        let mut signed: serde_json::Value = serde_json::from_slice(SIGNED).unwrap();
        let payload = String::from_utf8(b64(signed["payload"].as_str().unwrap()).unwrap()).unwrap();
        let evil = payload.replace("2000000000", "2000000001");
        signed["payload"] = base64::engine::general_purpose::STANDARD.encode(evil).into();
        assert!(verify_manifest(&serde_json::to_vec(&signed).unwrap(), TEST_PUBKEY.trim(), SIGNED_PREFIX).is_err());
    }

    fn entry(bytes: &[u8], published: u64) -> ModEntry {
        ModEntry {
            url: format!("{JAR_URL_PREFIX}rclient-test.jar"),
            sha256: sha256_hex(bytes),
            size: bytes.len() as u64,
            published,
        }
    }

    #[test]
    fn only_newer_jars_for_known_versions_are_wanted() {
        let mut m = Manifest::default();
        m.mods.insert("1.21.11".into(), entry(b"PKa", 200));
        m.mods.insert("26.3".into(), entry(b"PKb", 100));
        // a version the launcher has no Solar jar for (1.18.2 has none yet)
        m.mods.insert("1.18.2".into(), entry(b"PKc", 300));
        let w = wanted(&m, 150);
        assert_eq!(w.keys().collect::<Vec<_>>(), vec!["1.21.11"]);
    }

    #[test]
    fn cache_downloads_verifies_and_rolls_back() {
        let dir = std::env::temp_dir().join(format!("solar-mods-test-{}", std::process::id()));
        let _ = std::fs::remove_dir_all(&dir);
        let good = b"PKgood".to_vec();
        let rt = tokio::runtime::Builder::new_current_thread().enable_all().build().unwrap();

        // a good jar is stored and served
        let mut want = CacheState::new();
        want.insert("1.21.11".into(), entry(&good, 200));
        let g = good.clone();
        rt.block_on(sync_cache(&dir, &want, move |_| std::future::ready(anyhow::Ok(g.clone())))).unwrap();
        assert_eq!(cached_jar_in(&dir, "1.21.11", 100), Some(good.clone()));
        // ... but not by a launcher whose bundle is newer
        assert_eq!(cached_jar_in(&dir, "1.21.11", 300), None);

        // a corrupt download never replaces the verified jar
        let mut want2 = CacheState::new();
        want2.insert("1.21.11".into(), entry(b"PKnewer", 250));
        rt.block_on(sync_cache(&dir, &want2, |_| std::future::ready(anyhow::Ok(b"PKevil!".to_vec())))).unwrap();
        assert_eq!(cached_jar_in(&dir, "1.21.11", 100), Some(good.clone()));

        // dropped from the manifest -> back to the bundled jar
        rt.block_on(sync_cache(&dir, &CacheState::new(), |_| async { unreachable!() })).unwrap();
        assert_eq!(cached_jar_in(&dir, "1.21.11", 100), None);
        let _ = std::fs::remove_dir_all(&dir);
    }

    /// End to end against `publish-mods.ps1 -DryRun` output served locally, signed with the real updater key:
    ///   publish-mods.ps1 -DryRun -PublicBase http://127.0.0.1:8765 -SkipBuild
    ///   python -m http.server 8765 --directory <the printed dry-run folder>
    ///   SOLAR_MODS_E2E_BASE=http://127.0.0.1:8765 cargo test -p oneclient_app --lib solar_mods::tests::e2e -- --ignored
    #[test]
    #[ignore]
    fn e2e_publish_dry_run() {
        let base = format!("{}/", std::env::var("SOLAR_MODS_E2E_BASE").expect("SOLAR_MODS_E2E_BASE").trim_end_matches('/'));
        let dir = std::env::temp_dir().join(format!("solar-mods-e2e-{}", std::process::id()));
        let _ = std::fs::remove_dir_all(&dir);
        let rt = tokio::runtime::Builder::new_current_thread().enable_all().build().unwrap();
        let http = reqwest::Client::new();
        rt.block_on(refresh_from(&http, &format!("{base}mods.json"), &base, UPDATER_PUBKEY, &dir, 0)).unwrap();
        let state = read_state(&dir);
        assert!(!state.is_empty(), "nothing was downloaded");
        for mc in state.keys() {
            let jar = cached_jar_in(&dir, mc, 0).unwrap_or_else(|| panic!("{mc} not cached"));
            println!("{mc}: {} bytes, sha256 ok", jar.len());
        }
        let _ = std::fs::remove_dir_all(&dir);
    }
}
