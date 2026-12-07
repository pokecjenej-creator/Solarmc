//! Mod Guard: before a game starts, every mod it will load is checked for cheat code by what is
//! inside the jar, never by its name. Checked files are remembered by hash so a launch only reads
//! jars that are new or changed. See `docs/superpowers/specs/2026-12-07-mod-guard-design.md`.

mod classfile;
mod rules;
mod scan;

use std::collections::HashMap;
use std::path::{Path, PathBuf};
use std::time::{Duration, UNIX_EPOCH};

use serde::{Deserialize, Serialize};

pub use rules::{Rules, Verdict};

const RULES_URL: &str =
    "https://api.solarmc.fun/storage/v1/object/public/rclient-updates/mod-guard.json";
const RULES_FILE: &str = "mod_guard_rules.json";
const CACHE_FILE: &str = "mod_guard_cache.json";
const RULES_FETCH_TIMEOUT: Duration = Duration::from_secs(2);
/// Past this the cache starts over, it only grows with every mod version ever installed
const MAX_CACHED: usize = 20_000;

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct FlaggedMod {
    pub file: PathBuf,
    pub found: Vec<String>,
}

#[derive(Debug, Default, Serialize, Deserialize)]
struct Cache {
    rules_version: u32,
    files: HashMap<String, FileStamp>,
    verdicts: HashMap<String, Verdict>,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
struct FileStamp {
    len: u64,
    modified: u64,
    sha1: String,
}

/// The mod files the game will load from `mod_dirs` (and one folder down, Forge 1.8.9 also loads
/// `mods/1.8.9/`), plus jars the JVM arguments add with `-javaagent:` or `-Dfabric.addMods=`.
pub async fn jars_to_check(mod_dirs: &[PathBuf], jvm_args: &str) -> Vec<PathBuf> {
    let mut jars = Vec::new();
    for dir in mod_dirs {
        for path in list_dir(dir).await {
            if is_mod_file(&path) {
                jars.push(path);
            } else if path.is_dir() {
                jars.extend(list_dir(&path).await.into_iter().filter(|p| is_mod_file(p)));
            }
        }
    }
    for path in jvm_arg_jars(jvm_args) {
        if path.is_dir() {
            jars.extend(list_dir(&path).await.into_iter().filter(|p| is_mod_file(p)));
        } else {
            jars.push(path);
        }
    }
    let mut seen = std::collections::HashSet::new();
    jars.retain(|p| seen.insert(dunce::canonicalize(p).unwrap_or_else(|_| p.clone())));
    jars
}

async fn list_dir(dir: &Path) -> Vec<PathBuf> {
    let mut out = Vec::new();
    let Ok(mut read) = tokio::fs::read_dir(dir).await else {
        return out;
    };
    while let Ok(Some(entry)) = read.next_entry().await {
        out.push(entry.path());
    }
    out.sort();
    out
}

fn is_mod_file(path: &Path) -> bool {
    let ext = path.extension().and_then(|e| e.to_str()).map(str::to_ascii_lowercase);
    matches!(ext.as_deref(), Some("jar" | "zip")) && path.is_file()
}

fn jvm_arg_jars(jvm_args: &str) -> Vec<PathBuf> {
    let mut out = Vec::new();
    for arg in jvm_args.split_whitespace().map(|a| a.trim_matches('"')) {
        if let Some(rest) = arg.strip_prefix("-javaagent:") {
            // `-javaagent:path=options`, a Windows path keeps its drive colon
            let path = rest.split('=').next().unwrap_or(rest);
            if !path.is_empty() {
                out.push(PathBuf::from(path));
            }
        } else if let Some(list) = arg.strip_prefix("-Dfabric.addMods=") {
            out.extend(std::env::split_paths(list).filter(|p| !p.as_os_str().is_empty()));
        }
    }
    out
}

/// Checks `jars` with `rules`, reading only files the cache in `cache_path` hasn't seen as they are.
pub async fn check_jars(jars: &[PathBuf], rules: &Rules, cache_path: &Path) -> Vec<FlaggedMod> {
    let mut cache: Cache = tokio::fs::read(cache_path)
        .await
        .ok()
        .and_then(|b| serde_json::from_slice(&b).ok())
        .unwrap_or_default();
    if cache.rules_version != rules.version || cache.verdicts.len() > MAX_CACHED {
        cache = Cache { rules_version: rules.version, ..Cache::default() };
    }

    let mut flagged = Vec::new();
    let mut changed = false;
    for jar in jars {
        let Ok(meta) = tokio::fs::metadata(jar).await else {
            continue;
        };
        let modified = meta
            .modified()
            .ok()
            .and_then(|t| t.duration_since(UNIX_EPOCH).ok())
            .map_or(0, |d| d.as_secs());
        let key = jar.to_string_lossy().into_owned();
        let sha1 = match cache.files.get(&key) {
            Some(stamp) if stamp.len == meta.len() && stamp.modified == modified => {
                stamp.sha1.clone()
            }
            _ => {
                let Ok(sha1) = polyio::sha1_file(jar).await else {
                    continue;
                };
                cache.files.insert(key, FileStamp { len: meta.len(), modified, sha1: sha1.clone() });
                changed = true;
                sha1
            }
        };
        let verdict = if let Some(v) = cache.verdicts.get(&sha1) {
            v.clone()
        } else {
            let Ok(bytes) = tokio::fs::read(jar).await else {
                continue;
            };
            let verdict = rules.evaluate(&scan::read_jar(bytes).await);
            tracing::debug!(jar = %jar.display(), score = verdict.score, "mod guard scanned a jar");
            cache.verdicts.insert(sha1, verdict.clone());
            changed = true;
            verdict
        };
        if verdict.flagged {
            flagged.push(FlaggedMod { file: jar.clone(), found: verdict.found });
        }
    }

    if changed
        && let Ok(json) = serde_json::to_vec(&cache)
        && let Err(err) = polyio::write(cache_path, json).await
    {
        tracing::debug!(error = %err, "could not save the mod guard cache");
    }
    flagged
}

/// The newest usable rules among the built-in ones, the last copy saved in `data_dir` and the
/// server's (saved for next time when newer). Never fails, the built-in rules are the floor.
pub async fn current_rules(data_dir: &Path) -> Rules {
    let saved_path = data_dir.join(RULES_FILE);
    let mut best = Rules::builtin();
    if let Some(saved) = read_rules(&tokio::fs::read(&saved_path).await.unwrap_or_default())
        && saved.version > best.version
    {
        best = saved;
    }
    match fetch_rules().await {
        Some((remote, raw)) if remote.version > best.version => {
            if let Err(err) = polyio::write(&saved_path, raw).await {
                tracing::debug!(error = %err, "could not save the mod guard rules");
            }
            best = remote;
        }
        _ => {}
    }
    best
}

fn read_rules(bytes: &[u8]) -> Option<Rules> {
    serde_json::from_slice::<Rules>(bytes).ok().filter(Rules::is_usable)
}

async fn fetch_rules() -> Option<(Rules, Vec<u8>)> {
    let client = reqwest::Client::builder().timeout(RULES_FETCH_TIMEOUT).build().ok()?;
    let response = client.get(RULES_URL).send().await.ok()?.error_for_status().ok()?;
    let raw = response.bytes().await.ok()?.to_vec();
    Some((read_rules(&raw)?, raw))
}

/// Checks what a launch will load; the first flagged mod, if any.
pub async fn check_launch(mod_dirs: &[PathBuf], jvm_args: &str) -> Option<FlaggedMod> {
    let data_dir = oneclient_common::paths::data_dir().ok()?;
    let jars = jars_to_check(mod_dirs, jvm_args).await;
    let rules = current_rules(data_dir).await;
    check_jars(&jars, &rules, &data_dir.join(CACHE_FILE))
        .await
        .into_iter()
        .next()
}

#[cfg(test)]
mod tests {
    use super::classfile::tests::class_with;
    use super::scan::tests::jar;
    use super::*;

    async fn write(dir: &Path, name: &str, bytes: Vec<u8>) -> PathBuf {
        let path = dir.join(name);
        tokio::fs::write(&path, bytes).await.unwrap();
        path
    }

    async fn cheat_jar() -> Vec<u8> {
        jar(&[("q/w/TriggerBotModule.class", class_with(&["attack"]))]).await
    }

    async fn clean_jar() -> Vec<u8> {
        jar(&[("net/caffeinemc/mods/sodium/Sodium.class", class_with(&["velocity", "reach"]))]).await
    }

    #[tokio::test]
    async fn a_renamed_cheat_is_flagged_and_a_clean_mod_is_not() {
        let dir = polyio::testing::ScratchDir::new("mod-guard");
        let cheat = write(dir.path(), "sodium-extra.jar", cheat_jar().await).await;
        write(dir.path(), "sodium.jar", clean_jar().await).await;
        let jars = jars_to_check(&[dir.path().to_path_buf()], "").await;
        let flagged = check_jars(&jars, &Rules::builtin(), &dir.path().join("cache.json")).await;
        assert_eq!(flagged, vec![FlaggedMod { file: cheat, found: vec!["Trigger Bot".into()] }]);
    }

    #[tokio::test]
    async fn an_unchanged_file_is_answered_from_the_cache() {
        let dir = polyio::testing::ScratchDir::new("mod-guard");
        let mods = dir.path().join("mods");
        tokio::fs::create_dir(&mods).await.unwrap();
        let path = write(&mods, "a.jar", clean_jar().await).await;
        let cache = dir.path().join("cache.json");
        let jars = jars_to_check(&[mods.clone()], "").await;
        assert!(check_jars(&jars, &Rules::builtin(), &cache).await.is_empty());

        // A verdict planted for the file's hash is what a second launch answers with: nothing re-read
        let mut saved: Cache = serde_json::from_slice(&tokio::fs::read(&cache).await.unwrap()).unwrap();
        let sha1 = saved.files[&path.to_string_lossy().into_owned()].sha1.clone();
        saved.verdicts.insert(sha1, Verdict { score: 99, found: vec!["planted".into()], flagged: true });
        tokio::fs::write(&cache, serde_json::to_vec(&saved).unwrap()).await.unwrap();
        let flagged = check_jars(&jars, &Rules::builtin(), &cache).await;
        assert_eq!(flagged[0].found, vec!["planted"]);
    }

    #[tokio::test]
    async fn new_rules_throw_the_cache_away() {
        let dir = polyio::testing::ScratchDir::new("mod-guard");
        let path = write(dir.path(), "a.jar", cheat_jar().await).await;
        let cache = dir.path().join("cache.json");
        let mut lenient = Rules::builtin();
        lenient.threshold = 1000;
        assert!(check_jars(&[path.clone()], &lenient, &cache).await.is_empty());
        let mut strict = Rules::builtin();
        strict.version = lenient.version + 1;
        assert_eq!(check_jars(&[path], &strict, &cache).await.len(), 1);
    }

    #[tokio::test]
    async fn forge_subfolders_and_jvm_argument_jars_are_checked() {
        let dir = polyio::testing::ScratchDir::new("mod-guard");
        let mods = dir.path().join("mods");
        tokio::fs::create_dir_all(mods.join("1.8.9")).await.unwrap();
        let nested = write(&mods.join("1.8.9"), "raven.jar", cheat_jar().await).await;
        let agent = write(dir.path(), "agent.jar", cheat_jar().await).await;
        let added = write(dir.path(), "added.jar", cheat_jar().await).await;
        write(&mods, "notes.txt", b"hi".to_vec()).await;
        let args = format!(
            "-Xmx4G -javaagent:{}=opt -Dfabric.addMods={}",
            agent.display(),
            added.display()
        );
        let jars = jars_to_check(&[mods], &args).await;
        assert_eq!(jars, vec![nested, agent, added]);
    }

    #[test]
    fn a_windows_agent_path_keeps_its_drive() {
        assert_eq!(
            jvm_arg_jars("-javaagent:C:\\x\\a.jar=port=1"),
            vec![PathBuf::from("C:\\x\\a.jar")]
        );
    }
}

/// Not a unit test: scans every jar under `MOD_GUARD_DIR` (recursively) and prints what scored,
/// for checking the rules against real mods. `cargo test -p oneclient_core --lib calibrate -- --ignored --nocapture`
#[cfg(test)]
mod calibrate {
    use super::*;

    fn all_jars(dir: &Path, out: &mut Vec<PathBuf>) {
        let Ok(read) = std::fs::read_dir(dir) else { return };
        for entry in read.flatten() {
            let path = entry.path();
            if path.is_dir() {
                all_jars(&path, out);
            } else if is_mod_file(&path) {
                out.push(path);
            }
        }
    }

    #[tokio::test]
    #[ignore = "needs MOD_GUARD_DIR"]
    async fn calibrate() {
        let dir = PathBuf::from(std::env::var("MOD_GUARD_DIR").expect("set MOD_GUARD_DIR"));
        let mut jars = Vec::new();
        all_jars(&dir, &mut jars);
        let rules = Rules::builtin();
        let (mut scored, mut flagged) = (0, 0);
        for jar in &jars {
            let verdict = rules.evaluate(&scan::read_jar(std::fs::read(jar).unwrap()).await);
            if verdict.score > 0 {
                scored += 1;
                flagged += usize::from(verdict.flagged);
                println!(
                    "{} score={} {:?} {}",
                    if verdict.flagged { "FLAG" } else { "    " },
                    verdict.score,
                    verdict.found,
                    jar.display()
                );
            }
        }
        println!("{} jars, {scored} scored, {flagged} flagged", jars.len());
    }
}
