//! Rclient: the three launch modes on top of OneClient's instance ("cluster") system.
//!
//! * **Solar Client** – Fabric 26.2 made from Solar Client's own modpack (`rclient/solar-pack.mrpack`:
//!   Sodium, Lithium, FerriteCore, EntityCulling, ImmediatelyFast, Iris, HUD and QoL mods with their settings)
//!   plus the Solar mod. The pack's mods download from Modrinth when the instance is made.
//! * **Fabric (clean)** – latest release on Fabric with an empty mods folder.
//! * **Vanilla (clean)** – latest release, no loader, no mods.
//!
//! Each mode is an ordinary isolated instance, so it launches, signs in, downloads
//! and manages Java exactly like every other OneClient instance.

use std::path::PathBuf;
use std::sync::Arc;

use oneclient_cluster::CreateClusterOptions;
use oneclient_common::domain::{ContentType, GameLoader};
use oneclient_core::LauncherState;
use oneclient_core::clusters::{Cluster, ClusterKind};
use oneclient_core::GameVersionKind;

/// Minecraft version of the Solar Client modpack (must match `SOLAR_PACK`).
pub const RCLIENT_MC: &str = "26.2";

/// Solar Client's modpack (OneClient share export, ~350 KB; the mods themselves download from Modrinth).
const SOLAR_PACK: &[u8] = include_bytes!("../rclient/solar-pack.mrpack");

/// Modrinth project id of Polyfrost's Poly+ mod (left out of Rclient's bundles).
const POLYPLUS_PROJECT: &str = "Iw9mZi4a";

/// The Solar mod for every Minecraft version OneClient ships bundles for. 1.8.9 runs on Ornithe (built from
/// Rclient/mod-1.8.9), the rest on Fabric (Rclient/mod).
const MOD_JARS: [(&str, &str, &[u8]); 13] = [
    ("1.8.9", "rclient-1.8.9.jar", include_bytes!("../rclient/rclient-1.8.9.jar")),
    ("1.9.4", "rclient-1.9.4.jar", include_bytes!("../rclient/rclient-1.9.4.jar")),
    ("1.10.2", "rclient-1.10.2.jar", include_bytes!("../rclient/rclient-1.10.2.jar")),
    ("1.11.2", "rclient-1.11.2.jar", include_bytes!("../rclient/rclient-1.11.2.jar")),
    ("1.12.2", "rclient-1.12.2.jar", include_bytes!("../rclient/rclient-1.12.2.jar")),
    ("1.16.5", "rclient-1.16.5.jar", include_bytes!("../rclient/rclient-1.16.5.jar")),
    ("1.20.1", "rclient-1.20.1.jar", include_bytes!("../rclient/rclient-1.20.1.jar")),
    ("1.21.1", "rclient-1.21.1.jar", include_bytes!("../rclient/rclient-1.21.1.jar")),
    ("1.21.10", "rclient-1.21.10.jar", include_bytes!("../rclient/rclient-1.21.10.jar")),
    ("1.21.11", "rclient-1.21.11.jar", include_bytes!("../rclient/rclient-1.21.11.jar")),
    ("26.1.2", "rclient-26.1.2.jar", include_bytes!("../rclient/rclient-26.1.2.jar")),
    ("26.2", "rclient-26.2.jar", include_bytes!("../rclient/rclient-26.2.jar")),
    ("26.3", "rclient-26.3.jar", include_bytes!("../rclient/rclient-26.3.jar")),
];

/// Versions OneClient has no bundles (and so no instance) for, where the launcher makes a Solar instance itself:
/// (version, loader, Java to run on when the version's own metadata asks for an older one). The Solar mods for these
/// (Rclient/mod-1.8.9 on Ornithe, Rclient/mod-fabric-lite on Fabric) target Java 17 and nest what they need.
/// Ornithe ships LWJGL builds that run on modern Java (OneClient runs 1.8.9 on 25 too).
pub const EXTRA_VERSIONS: [(&str, GameLoader, Option<u32>); 6] = [
    ("1.20.1", GameLoader::Fabric, None),
    ("1.16.5", GameLoader::Fabric, Some(17)),
    ("1.12.2", GameLoader::Ornithe, Some(25)),
    ("1.11.2", GameLoader::Ornithe, Some(25)),
    ("1.10.2", GameLoader::Ornithe, Some(25)),
    ("1.9.4", GameLoader::Ornithe, Some(25)),
];

/// Tag of the Solar instance for an extra version (OneClient limits tags to 20 characters).
pub fn extra_tag(mc_version: &str) -> String {
    format!("rc:solar@{mc_version}")
}

/// The Java major an instance must run on for the Solar mod, when its metadata would pick an older one (vanilla
/// metadata asks for Java 8 below 1.17; the Solar mods need 17+).
pub fn modern_java_for(cluster: &Cluster) -> Option<u32> {
    if !cluster.tags.iter().any(|t| *t == extra_tag(&cluster.mc_version)) {
        return None;
    }
    EXTRA_VERSIONS
        .iter()
        .find(|(version, _, _)| *version == cluster.mc_version)
        .and_then(|(_, _, java)| *java)
}

/// Points the instance at a Java runtime new enough for the Solar mod (installs one if needed), once.
async fn use_modern_java(state: &Arc<LauncherState>, cluster: &Cluster) -> anyhow::Result<()> {
    let Some(major) = modern_java_for(cluster) else { return Ok(()) };
    let marker = cluster.dir()?.join(format!(".rclient-java-{major}"));
    if marker.exists() {
        return Ok(());
    }
    let runtime = state.java.prepare(major, true, true, None).await?;
    state
        .clusters
        .update_profile(
            cluster.id,
            oneclient_cluster::ProfileUpdate {
                java_path: oneclient_common::patch::Patch::Set(runtime.absolute_path.clone()),
                ..Default::default()
            },
        )
        .await?;
    std::fs::create_dir_all(cluster.dir()?)?;
    std::fs::write(&marker, &runtime.absolute_path)?;
    tracing::info!(cluster_id = cluster.id, major, "Solar instance runs on Java {major}");
    Ok(())
}

/// The Solar mod jar (file name, bytes) for a Minecraft version, if one is bundled.
pub fn mod_jar_for(mc_version: &str) -> Option<(&'static str, &'static [u8])> {
    MOD_JARS
        .iter()
        .find(|(version, _, _)| *version == mc_version)
        .map(|(_, name, bytes)| (*name, *bytes))
}

/// One of OneClient's own per-version instances (made from the bundle catalog) that gets the Solar mod.
pub fn is_solar_version_instance(cluster: &Cluster) -> bool {
    if mod_jar_for(&cluster.mc_version).is_none() {
        return false;
    }
    let oneclient_own = cluster.kind == ClusterKind::OneClient && !cluster.user_created;
    oneclient_own || cluster.tags.iter().any(|t| *t == extra_tag(&cluster.mc_version))
}

/// Home's version list leaves out OneClient instances without the Solar mod, and OneClient's own instance of the
/// Solar pack's version (the Solar Client mode instance already is that version).
pub fn shown_on_home(cluster: &Cluster) -> bool {
    if cluster.kind != ClusterKind::OneClient || cluster.user_created {
        return true;
    }
    is_solar_version_instance(cluster) && cluster.mc_version != RCLIENT_MC
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Mode {
    Rclient,
    Fabric,
    Vanilla,
}

impl Mode {
    pub const ALL: [Mode; 3] = [Mode::Rclient, Mode::Fabric, Mode::Vanilla];

    pub fn name(self) -> &'static str {
        match self {
            Mode::Rclient => "Solar Client",
            Mode::Fabric => "Fabric (clean)",
            Mode::Vanilla => "Vanilla (clean)",
        }
    }

    pub fn short(self) -> &'static str {
        match self {
            Mode::Rclient => "Solar",
            Mode::Fabric => "Fabric",
            Mode::Vanilla => "Vanilla",
        }
    }

    fn tag(self) -> &'static str {
        match self {
            // versioned, so moving Solar Client to a new pack/MC version creates a fresh instance.
            // OneClient limits tags to 20 characters. (Before the Solar pack: "rc:rclient@1.21.11".)
            Mode::Rclient => "rc:pack@26.2",
            Mode::Fabric => "rclient:mode:fabric",
            Mode::Vanilla => "rclient:mode:vanilla",
        }
    }

    pub fn of(cluster: &Cluster) -> Option<Mode> {
        if !cluster.user_created {
            return None;
        }
        Mode::ALL
            .into_iter()
            .find(|mode| cluster.tags.iter().any(|t| t == mode.tag()))
    }

    /// Rclient first, then the clean modes; everything else after.
    pub fn rank(cluster: &Cluster) -> u8 {
        match Mode::of(cluster) {
            Some(Mode::Rclient) => 0,
            Some(Mode::Fabric) => 1,
            Some(Mode::Vanilla) => 2,
            None => 3,
        }
    }
}

/// Creates any missing mode instance and keeps the Rclient mod up to date.
pub async fn ensure_modes(state: &Arc<LauncherState>) -> anyhow::Result<()> {
    // fetch Solar mod hot-fixes first, so the jars installed below are the newest (bounded: never blocks long)
    let _ = tokio::time::timeout(std::time::Duration::from_secs(30), crate::solar_mods::refresh(state)).await;
    let clusters = state.clusters.list().await?;
    remove_legacy_mod(state, &clusters).await;
    let latest = latest_release(state).await;

    for mode in Mode::ALL {
        let existing = clusters.iter().find(|c| Mode::of(c) == Some(mode)).cloned();
        let cluster = match existing {
            // Rename the mode instance once after the Rclient -> Solar Client rebrand.
            Some(cluster) if mode == Mode::Rclient && cluster.name.starts_with("Rclient") => {
                let update = oneclient_cluster::ClusterUpdate {
                    name: Some(mode.name().to_string()),
                    ..Default::default()
                };
                match state.clusters.update(cluster.id, update).await {
                    Ok(renamed) => renamed,
                    Err(err) => {
                        tracing::warn!("could not rename the Solar Client instance: {err:#}");
                        cluster
                    }
                }
            }
            Some(cluster) => cluster,
            None if mode == Mode::Rclient => match create_pack_instance(state).await {
                Ok(cluster) => cluster,
                Err(err) => {
                    tracing::error!("setting up the Solar Client modpack failed: {err:#}");
                    continue;
                }
            },
            None => {
                let (version, loader, kind) = match mode {
                    Mode::Rclient => unreachable!("made from the Solar pack above"),
                    Mode::Fabric => match &latest {
                        Some(v) => (v.clone(), GameLoader::Fabric, ClusterKind::Modded),
                        None => continue,
                    },
                    Mode::Vanilla => match &latest {
                        Some(v) => (v.clone(), GameLoader::Vanilla, ClusterKind::Vanilla),
                        None => continue,
                    },
                };
                let options = CreateClusterOptions::new(mode.name(), version, loader)
                    .kind(kind)
                    .user_created(true)
                    .tags(vec![mode.tag().to_string()]);
                let global = state.settings.read().global_game_settings.clone();
                let cluster = state.clusters.create(&global, options).await?;
                tracing::info!(cluster_id = cluster.id, mode = mode.name(), "created Rclient mode instance");
                cluster
            }
        };

        if mode == Mode::Rclient {
            if let Err(err) = install_rclient_mod(state, &cluster).await {
                tracing::error!("installing the Rclient mod failed: {err:#}");
            }
        }
    }

    // Versions without OneClient bundles (1.9.4 - 1.12.2, 1.16.5, 1.20.1) get a Solar instance of their own.
    let mut clusters = clusters;
    for (version, loader, _) in EXTRA_VERSIONS {
        let tag = extra_tag(version);
        if clusters.iter().any(|c| c.tags.iter().any(|t| *t == tag)) {
            continue;
        }
        let options = CreateClusterOptions::new(format!("{} {version}", Mode::Rclient.name()), version.to_string(), loader)
            .kind(ClusterKind::Modded)
            .user_created(true)
            .tags(vec![tag])
            .description("Solar Client: branding and Solar capes");
        let global = state.settings.read().global_game_settings.clone();
        match state.clusters.create(&global, options).await {
            Ok(cluster) => {
                tracing::info!(cluster_id = cluster.id, mc_version = version, "created Solar instance");
                clusters.push(cluster);
            }
            Err(err) => tracing::error!(mc_version = version, "could not create the Solar instance: {err:#}"),
        }
    }

    // OneClient's own per-version instances (1.21.1, 26.2, ...) and the extra Solar instances get the Solar mod, so
    // every version in the list is Solar Client (SolarConfig, HUD, capes) and not plain OneClient.
    for cluster in clusters.iter().filter(|c| is_solar_version_instance(c)) {
        leave_out_polyplus(state, cluster).await;
        if let Err(err) = use_modern_java(state, cluster).await {
            tracing::error!(mc_version = %cluster.mc_version, "could not set up Java for the Solar instance: {err:#}");
        }
        if let Err(err) = install_rclient_mod(state, cluster).await {
            tracing::error!(mc_version = %cluster.mc_version, "installing the Solar mod failed: {err:#}");
        }
    }
    Ok(())
}

/// Makes the Solar Client instance from Solar Client's own modpack (mods, their settings and options.txt), with the
/// launcher's normal modpack import, then marks it as the Solar Client mode instance.
async fn create_pack_instance(state: &Arc<LauncherState>) -> anyhow::Result<Cluster> {
    use oneclient_core::clusters::{ModpackSource, create_modpack_instance, install_modpack_instance, prepare_modpack};

    let path = std::env::temp_dir().join("solar-client-pack.mrpack");
    std::fs::write(&path, SOLAR_PACK)?;
    let session = oneclient_events::GroupedProgressSession::start(&state.services.events, "Setting up Solar Client");
    let result = async {
        let prepared = prepare_modpack(state, &ModpackSource::File(path.clone()), Some(&session)).await?;
        let cluster = create_modpack_instance(state, &prepared).await?;
        install_modpack_instance(state, cluster.id, &prepared, Some(&session)).await?;
        let update = oneclient_cluster::ClusterUpdate {
            tags: Some(vec![Mode::Rclient.tag().to_string()]),
            description: oneclient_common::patch::Patch::Set(
                "Solar Client by LilReaper6 – optimized modpack, HUD, SolarConfig and capes".to_string(),
            ),
            ..Default::default()
        };
        let cluster = state.clusters.update(cluster.id, update).await?;
        // the pack's own name stays if "Solar Client" is still taken by the old 1.21.11 instance
        let named = oneclient_cluster::ClusterUpdate { name: Some(Mode::Rclient.name().to_string()), ..Default::default() };
        let cluster = match state.clusters.update(cluster.id, named).await {
            Ok(renamed) => renamed,
            Err(err) => {
                tracing::debug!("kept the pack's instance name: {err:#}");
                state.clusters.get(cluster.id).await?
            }
        };
        anyhow::Ok(cluster)
    }
    .await;
    session.finish();
    let _ = std::fs::remove_file(&path);
    let cluster = result?;
    tracing::info!(cluster_id = cluster.id, "created the Solar Client instance from the Solar pack");
    Ok(cluster)
}

/// Leaves Polyfrost's Poly+ mod out of every bundle of the instance: Solar Client turns Poly+ off.
async fn leave_out_polyplus(state: &Arc<LauncherState>, cluster: &Cluster) {
    let ctx = state.services.content();
    let archives = state
        .bundles
        .archives_for(&ctx, &cluster.mc_version, cluster.mc_loader)
        .await
        .unwrap_or_default();
    let overrides: Vec<(String, String, oneclient_db::models::OverrideType)> = archives
        .iter()
        .flat_map(|archive| {
            archive
                .manifest
                .files
                .iter()
                .filter(|file| file.kind.package_id() == POLYPLUS_PROJECT)
                .map(|file| {
                    (
                        archive.manifest.name.clone(),
                        file.kind.package_id(),
                        oneclient_db::models::OverrideType::Removed,
                    )
                })
        })
        .collect();
    if !overrides.is_empty()
        && let Err(err) = oneclient_core::set_bundle_package_overrides(cluster.id, &overrides, &ctx).await
    {
        tracing::warn!("could not leave Poly+ out of the Rclient bundles: {err:#}");
    }
}

/// Jar name of the old 1.21.4 Rclient with the cheat modules and the old Right Shift menu.
const LEGACY_MOD_JAR: &str = "rclient-1.21.4.jar";

/// Takes the old cheat build of Rclient out of every instance (it was installed by early
/// launcher builds into a 1.21.4 "Rclient" instance).
async fn remove_legacy_mod(state: &Arc<LauncherState>, clusters: &[Cluster]) {
    let ctx = state.services.content();
    for cluster in clusters {
        let Ok(rows) =
            oneclient_db::dao::artifact::list_cluster_artifacts_detailed(&state.services.db, cluster.id).await
        else {
            continue;
        };
        for row in rows {
            if row.cluster_file_name.eq_ignore_ascii_case(LEGACY_MOD_JAR)
                || row.file_name.eq_ignore_ascii_case(LEGACY_MOD_JAR)
            {
                match oneclient_content::bundles::delete_artifact(cluster.id, &row.hash, &ctx).await {
                    Ok(()) => tracing::info!(cluster_id = cluster.id, "removed the old Rclient cheat build"),
                    Err(err) => tracing::warn!("could not remove the old Rclient build: {err:#}"),
                }
            }
        }
    }
}

/// Removes any other Rclient jar from the Rclient instance before a new one is imported.
async fn remove_other_rclient_jars(state: &Arc<LauncherState>, cluster: &Cluster) {
    let ctx = state.services.content();
    let Ok(rows) =
        oneclient_db::dao::artifact::list_cluster_artifacts_detailed(&state.services.db, cluster.id).await
    else {
        return;
    };
    for row in rows {
        let name = row.cluster_file_name.to_ascii_lowercase();
        if name.starts_with("rclient-") && name.ends_with(".jar")
            && let Err(err) = oneclient_content::bundles::delete_artifact(cluster.id, &row.hash, &ctx).await
        {
            tracing::warn!("could not remove an old Rclient jar: {err:#}");
        }
    }
}

async fn latest_release(state: &Arc<LauncherState>) -> Option<String> {
    let mut metadata = state.metadata.lock().await;
    let versions = oneclient_core::get_version_ids(&mut metadata, &state.services.mc())
        .await
        .ok()?;
    versions
        .into_iter()
        .filter(|v| v.kind == GameVersionKind::Release)
        .max_by_key(|v| v.released)
        .map(|v| v.id)
}

/// Imports the bundled jars through OneClient's own package store, so they show
/// up (and can be toggled) on the instance's Mods page like any other mod.
async fn install_rclient_mod(state: &Arc<LauncherState>, cluster: &Cluster) -> anyhow::Result<()> {
    let Some((jar_name, bundled)) = mod_jar_for(&cluster.mc_version) else {
        anyhow::bail!("no Solar mod is bundled for Minecraft {}", cluster.mc_version);
    };
    // a newer hot-fix jar from the update bucket (verified and cached by solar_mods::refresh) wins
    let hotfix = crate::solar_mods::cached_jar(&cluster.mc_version);
    let jar: &[u8] = hotfix.as_deref().unwrap_or(bundled);
    let marker = cluster.dir()?.join(format!(".rclient-installed-{}", fingerprint(jar)));
    if marker.exists() {
        return Ok(());
    }

    let seed = std::env::temp_dir().join("rclient-seed");
    std::fs::create_dir_all(&seed)?;
    let jars: [(PathBuf, &[u8]); 1] = [(seed.join(jar_name), jar)];
    for (path, bytes) in &jars {
        std::fs::write(path, bytes)?;
    }
    let files: Vec<(PathBuf, ContentType)> =
        jars.iter().map(|(p, _)| (p.clone(), ContentType::Mod)).collect();

    let ctx = state.services.content();
    remove_other_rclient_jars(state, cluster).await;

    // Remove the previously installed Rclient jar (its hash is stored in the old marker) so an
    // update never leaves two copies of the mod in the instance.
    if let Ok(entries) = std::fs::read_dir(cluster.dir()?) {
        for entry in entries.flatten() {
            if !entry.file_name().to_string_lossy().starts_with(".rclient-installed-") {
                continue;
            }
            if let Ok(old_hash) = std::fs::read_to_string(entry.path()) {
                let old_hash = old_hash.trim();
                if !old_hash.is_empty() && !old_hash.ends_with(".jar")
                    && let Err(err) = oneclient_content::bundles::delete_artifact(cluster.id, old_hash, &ctx).await
                {
                    tracing::warn!("could not remove the old Rclient mod: {err:#}");
                }
            }
        }
    }

    let report =
        oneclient_content::packages::PackageStore::import_local_files(&files, cluster.id, &ctx).await?;
    for row in &report.imported {
        let _ = oneclient_content::packages::PackageStore::sync_live_content(cluster.id, row, &ctx).await;
    }
    if !report.failed.is_empty() {
        anyhow::bail!("{} bundled jar(s) could not be imported", report.failed.len());
    }

    if let Some(parent) = marker.parent() {
        std::fs::create_dir_all(parent)?;
        if let Ok(entries) = std::fs::read_dir(parent) {
            for entry in entries.flatten() {
                if entry.file_name().to_string_lossy().starts_with(".rclient-installed-") {
                    let _ = std::fs::remove_file(entry.path());
                }
            }
        }
    }
    // remember which artifact we installed, so the next update can remove it
    let installed = report.imported.first().map(|row| row.hash.clone()).unwrap_or_default();
    std::fs::write(&marker, installed)?;
    tracing::info!(cluster_id = cluster.id, "installed the Rclient mod");
    Ok(())
}

fn fingerprint(bytes: &[u8]) -> String {
    // FNV-1a: enough to notice a rebuilt mod jar.
    let mut hash: u64 = 0xcbf29ce484222325;
    for b in bytes {
        hash ^= u64::from(*b);
        hash = hash.wrapping_mul(0x100000001b3);
    }
    format!("{hash:016x}")
}

#[cfg(test)]
mod tests {
    use super::*;
    use oneclient_core::clusters::ClusterKind;

    fn cluster(version: &str, kind: ClusterKind, user_created: bool) -> Cluster {
        Cluster {
            id: 1,
            name: format!("{version} Fabric"),
            folder_name: version.into(),
            setting_profile_name: None,
            mc_version: version.into(),
            mc_loader: GameLoader::Fabric,
            mc_loader_version: None,
            stage: Default::default(),
            created_at: None,
            last_played: None,
            overall_played: std::time::Duration::ZERO,
            linked_modpack_hash: None,
            kind,
            user_created,
            description: None,
            tags: Vec::new(),
            cover_path: None,
            dir_target: Default::default(),
            takes_bundles: false,
        }
    }

    #[test]
    fn every_bundle_version_has_a_solar_jar() {
        for v in ["1.8.9", "1.21.1", "1.21.10", "1.21.11", "26.1.2", "26.2", "26.3"] {
            let (name, bytes) = mod_jar_for(v).unwrap_or_else(|| panic!("no Solar jar for {v}"));
            assert_eq!(name, format!("rclient-{v}.jar"));
            assert!(bytes.starts_with(b"PK"), "{name} is not a jar");
        }
        assert!(mod_jar_for("1.18.2").is_none());
    }

    #[test]
    fn oneclient_version_instances_become_solar() {
        assert!(is_solar_version_instance(&cluster("26.2", ClusterKind::OneClient, false)));
        assert!(is_solar_version_instance(&cluster("1.8.9", ClusterKind::OneClient, false)));
        assert!(!is_solar_version_instance(&cluster("1.18.2", ClusterKind::OneClient, false)));
        // the user's own instances stay as they made them
        assert!(!is_solar_version_instance(&cluster("26.2", ClusterKind::Modded, true)));
    }

    #[test]
    fn versions_without_bundles_get_their_own_solar_instance() {
        for (version, loader, _) in EXTRA_VERSIONS {
            let ornithe = matches!(version, "1.9.4" | "1.10.2" | "1.11.2" | "1.12.2");
            let expected = if ornithe { GameLoader::Ornithe } else { GameLoader::Fabric };
            assert_eq!(loader, expected, "{version} loader");
            assert!(mod_jar_for(version).is_some(), "no Solar jar for {version}");
            assert!(extra_tag(version).len() <= 20, "OneClient limits tags to 20 characters");
        }
    }

    #[test]
    fn tagged_instances_are_solar() {
        let mut solar = cluster("1.12.2", ClusterKind::Modded, true);
        solar.tags = vec![extra_tag("1.12.2")];
        assert!(is_solar_version_instance(&solar));
        assert!(!is_solar_version_instance(&cluster("1.12.2", ClusterKind::Modded, true)));
    }

    #[test]
    fn extra_instances_need_modern_java() {
        // the Solar mod targets Java 17+, and vanilla metadata asks for Java 8 below 1.17
        let mut solar = cluster("1.12.2", ClusterKind::Modded, true);
        solar.tags = vec![extra_tag("1.12.2")];
        assert_eq!(modern_java_for(&solar), Some(25));
        assert_eq!(modern_java_for(&cluster("1.12.2", ClusterKind::Modded, true)), None);
        let mut fabric = cluster("1.16.5", ClusterKind::Modded, true);
        fabric.tags = vec![extra_tag("1.16.5")];
        assert_eq!(modern_java_for(&fabric), Some(17));
        let mut new = cluster("1.20.1", ClusterKind::Modded, true);
        new.tags = vec![extra_tag("1.20.1")];
        assert_eq!(modern_java_for(&new), None, "1.20.1 already asks for Java 17");
        assert_eq!(modern_java_for(&cluster("1.8.9", ClusterKind::OneClient, false)), None);
    }

    #[test]
    fn home_hides_plain_oneclient_instances() {
        // 1.18.2 has no Solar mod yet, and RCLIENT_MC is already the Solar Client mode instance
        assert!(!shown_on_home(&cluster("1.18.2", ClusterKind::OneClient, false)));
        assert!(shown_on_home(&cluster("1.8.9", ClusterKind::OneClient, false)));
        assert!(!shown_on_home(&cluster(RCLIENT_MC, ClusterKind::OneClient, false)));
        assert!(shown_on_home(&cluster("26.3", ClusterKind::OneClient, false)));
        assert!(shown_on_home(&cluster("1.8.9", ClusterKind::Modded, true)));
    }
}
