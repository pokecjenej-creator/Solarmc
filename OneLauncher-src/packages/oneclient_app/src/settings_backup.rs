//! Solar: when the launcher backs up the game settings (see `oneclient_core::backup_settings`):
//! before it installs an update of itself, and once a day before the first game starts (Solar's
//! mods update with the game, so that day's settings are kept before they run).

use std::path::PathBuf;

/// Every game folder the versions use (shared ones once).
pub async fn game_dirs() -> Vec<PathBuf> {
    let Ok(state) = crate::launcher::state() else { return Vec::new() };
    let Ok(clusters) = state.clusters.list().await else { return Vec::new() };
    let mut dirs: Vec<PathBuf> = clusters.iter().filter_map(|c| c.game_dir().ok()).collect();
    dirs.sort();
    dirs.dedup();
    dirs
}

/// True when no backup was taken today (names start with the date).
pub(crate) fn needs_daily(newest: Option<&str>, today: &str) -> bool {
    newest.is_none_or(|name| !name.starts_with(today))
}

/// Before a launcher update to `version` installs.
pub async fn before_update(version: &str) {
    let dirs = game_dirs().await;
    if let Some(b) = oneclient_core::backup_settings(format!("before-{version}"), dirs).await {
        tracing::info!(backup = %b.name, "settings backed up before the update");
    }
}

/// Before a game starts: the first one each day backs up the settings.
pub async fn daily_before_launch() {
    let today = chrono::Local::now().format("%Y-%m-%d").to_string();
    let newest = oneclient_core::settings_backups().await.into_iter().next().map(|b| b.name);
    if needs_daily(newest.as_deref(), &today) {
        let dirs = game_dirs().await;
        let _ = oneclient_core::backup_settings("daily".into(), dirs).await;
    }
}

/// Human name of a backup: "9 Dec 14:03 · before 1.0.44".
pub fn backup_label(name: &str) -> String {
    let (date, label) = name.split_at(name.len().min(19));
    let label = label.trim_start_matches('_').replace('-', " ");
    match chrono::NaiveDateTime::parse_from_str(date, "%Y-%m-%d_%H-%M-%S") {
        Ok(at) => format!("{} · {}", at.format("%-d %b %H:%M"), label),
        Err(_) => name.to_string(),
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn one_daily_backup_a_day() {
        assert!(needs_daily(None, "2026-12-09"));
        assert!(needs_daily(Some("2026-12-08_23-59-00_daily"), "2026-12-09"));
        assert!(!needs_daily(Some("2026-12-09_08-00-00_before-1.0.44"), "2026-12-09"));
    }

    #[test]
    fn labels_read_like_a_date() {
        assert_eq!(backup_label("2026-12-09_14-03-05_before-1.0.44"), "9 Dec 14:03 · before 1.0.44");
        assert_eq!(backup_label("odd"), "odd");
    }
}
