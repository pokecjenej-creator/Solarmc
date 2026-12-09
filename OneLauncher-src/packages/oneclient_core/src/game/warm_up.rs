//! Solar: a head start for PLAY. When the pointer rests on PLAY, the launcher looks up the version
//! the same way a launch does (so its metadata is fresh and cached) and reads the game's jars once,
//! so Windows already holds them in memory when Java starts loading classes from them.

use std::path::{Path, PathBuf};
use std::sync::Arc;

use tokio::io::AsyncReadExt;

use super::{download_version_info, get_library, get_loader_version, resolve_minecraft_version};
use crate::state::LauncherState;
use oneclient_cluster::ClusterStage;
use oneclient_common::paths;

/// Stop reading after this much: enough for the game and a big mod list, not the whole disk.
const READ_BUDGET: u64 = 900 * 1024 * 1024;

/// The jars a launch of a Ready version will open: libraries, the client jar, then the mods.
pub(crate) fn jar_paths(libraries: Vec<PathBuf>, client_jar: PathBuf, mods: Vec<PathBuf>) -> Vec<PathBuf> {
    let mut out = libraries;
    out.push(client_jar);
    out.extend(mods.into_iter().filter(|p| p.extension().is_some_and(|e| e.eq_ignore_ascii_case("jar"))));
    out
}

async fn read_through(path: &Path, budget: &mut u64) {
    let Ok(mut file) = tokio::fs::File::open(path).await else { return };
    let mut buf = vec![0u8; 1024 * 1024];
    while *budget > 0 {
        match file.read(&mut buf).await {
            Ok(0) | Err(_) => return,
            Ok(n) => *budget = budget.saturating_sub(n as u64),
        }
    }
}

/// Warms up `cluster_id` for a launch; does nothing while it runs or isn't installed yet.
/// Returns how many bytes it read.
pub async fn warm_up_cluster(state: &Arc<LauncherState>, cluster_id: i64) -> u64 {
    if state.games.is_active(cluster_id) {
        return 0;
    }
    let Ok(cluster) = state.clusters.get(cluster_id).await else { return 0 };
    if cluster.stage != ClusterStage::Ready {
        return 0;
    }
    let mc_version = oneclient_common::version::normalize_mc_version_input(&cluster.mc_version);
    let (version_name, libraries) = {
        let mut metadata = state.metadata.lock().await;
        let Ok((version, _, _)) = resolve_minecraft_version(&mut metadata, &state.services.mc(), &mc_version).await
        else {
            return 0;
        };
        let Ok(loader) = get_loader_version(
            &mut metadata,
            &state.services.mc(),
            &mc_version,
            cluster.mc_loader,
            cluster.mc_loader_version.as_deref(),
        )
        .await
        else {
            return 0;
        };
        let Ok(info) =
            download_version_info(&state.services.mc(), None, &version, cluster.mc_loader, loader.as_ref(), false).await
        else {
            return 0;
        };
        let name = loader.as_ref().map_or_else(|| version.id.clone(), |lv| format!("{}-{}", version.id, lv.id));
        (name, info.libraries.iter().map(|l| l.name.clone()).collect::<Vec<_>>())
    };
    let (Ok(lib_dir), Ok(versions)) = (paths::libraries_dir(), paths::versions_dir()) else { return 0 };
    let libs = libraries
        .iter()
        .filter_map(|name| get_library(&lib_dir, name, true).ok().map(PathBuf::from))
        .collect();
    let client_jar = versions.join(&version_name).join(format!("{version_name}.jar"));
    let mut mods = Vec::new();
    if let Ok(dir) = cluster.game_dir()
        && let Ok(mut entries) = tokio::fs::read_dir(dir.join("mods")).await
    {
        while let Ok(Some(e)) = entries.next_entry().await {
            mods.push(e.path());
        }
    }
    let mut budget = READ_BUDGET;
    for path in jar_paths(libs, client_jar, mods) {
        if budget == 0 || state.games.is_active(cluster_id) {
            break;
        }
        read_through(&path, &mut budget).await;
    }
    let read = READ_BUDGET - budget;
    tracing::debug!(cluster_id, read, "warmed up for launch");
    read
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn libraries_then_client_then_only_mod_jars() {
        let paths = jar_paths(
            vec![PathBuf::from("lib/a.jar")],
            PathBuf::from("versions/1.21/1.21.jar"),
            vec![PathBuf::from("mods/x.JAR"), PathBuf::from("mods/readme.txt"), PathBuf::from("mods/y.jar.disabled")],
        );
        assert_eq!(paths, [PathBuf::from("lib/a.jar"), PathBuf::from("versions/1.21/1.21.jar"), PathBuf::from("mods/x.JAR")]);
    }

    #[tokio::test]
    async fn reading_stops_at_the_budget() {
        let path = std::env::temp_dir().join(format!("solar-warm-{}.bin", std::process::id()));
        tokio::fs::write(&path, vec![7u8; 3 * 1024 * 1024]).await.unwrap();
        let mut budget = 1024 * 1024;
        read_through(&path, &mut budget).await;
        assert_eq!(budget, 0);
        let mut budget = 10 * 1024 * 1024;
        read_through(&path, &mut budget).await;
        assert_eq!(budget, 7 * 1024 * 1024);
        let _ = tokio::fs::remove_file(&path).await;
    }
}
