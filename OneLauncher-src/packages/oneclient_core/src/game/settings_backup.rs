//! Solar: a copy of the game settings (options.txt with the key binds, servers.dat, the mods' config
//! folder with Solar's own settings) taken before an update changes things, and a one-click way back.
//! Backups live in `<data>/backups/settings/<name>/<game folder>/` and the newest five are kept.

use std::path::{Path, PathBuf};

const KEEP: usize = 5;
/// Files copied from the game folder; `config` is copied whole (mod settings, Solar's settings).
const FILES: [&str; 4] = ["options.txt", "optionsof.txt", "optionsshaders.txt", "servers.dat"];
const DIRS: [&str; 1] = ["config"];
/// A config folder bigger than this is something else (cached data), not settings.
const MAX_DIR_BYTES: u64 = 64 * 1024 * 1024;

#[derive(Clone, Debug, PartialEq, Eq)]
pub struct SettingsBackup {
    /// e.g. "2026-12-09_14-03_before-1.0.44"
    pub name: String,
    pub path: PathBuf,
}

fn backups_root() -> Option<PathBuf> {
    oneclient_common::paths::data_dir().ok().map(|d| d.join("backups").join("settings"))
}

/// A folder name for a backup taken now, for `label` ("before-1.0.44").
#[must_use]
pub fn backup_name(now: chrono::DateTime<chrono::Local>, label: &str) -> String {
    let label: String = label.chars().map(|c| if c.is_ascii_alphanumeric() || c == '.' || c == '-' { c } else { '-' }).collect();
    format!("{}_{label}", now.format("%Y-%m-%d_%H-%M-%S"))
}

fn dir_size(dir: &Path) -> u64 {
    walkdir_files(dir).iter().filter_map(|p| std::fs::metadata(p).ok()).map(|m| m.len()).sum()
}

fn walkdir_files(dir: &Path) -> Vec<PathBuf> {
    let mut out = Vec::new();
    let mut stack = vec![dir.to_path_buf()];
    while let Some(d) = stack.pop() {
        let Ok(entries) = std::fs::read_dir(&d) else { continue };
        for e in entries.flatten() {
            let p = e.path();
            match e.file_type() {
                Ok(t) if t.is_dir() => stack.push(p),
                Ok(t) if t.is_file() => out.push(p),
                _ => {}
            }
        }
    }
    out
}

fn copy_tree(from: &Path, to: &Path) -> std::io::Result<()> {
    for file in walkdir_files(from) {
        let rel = file.strip_prefix(from).unwrap_or(&file);
        let dest = to.join(rel);
        if let Some(parent) = dest.parent() {
            std::fs::create_dir_all(parent)?;
        }
        std::fs::copy(&file, dest)?;
    }
    Ok(())
}

/// Copies the settings of each game folder into `<root>/<name>/<folder name>/`. Returns how many
/// files it copied (none: nothing to back up, and no empty backup is left behind).
pub fn backup_into(root: &Path, name: &str, game_dirs: &[PathBuf]) -> std::io::Result<usize> {
    let target = root.join(name);
    let mut copied = 0;
    for game in game_dirs {
        let Some(folder) = game.file_name() else { continue };
        let dest = target.join(folder);
        for f in FILES {
            let src = game.join(f);
            if src.is_file() {
                std::fs::create_dir_all(&dest)?;
                std::fs::copy(&src, dest.join(f))?;
                copied += 1;
            }
        }
        for d in DIRS {
            let src = game.join(d);
            if src.is_dir() && dir_size(&src) <= MAX_DIR_BYTES {
                let before = walkdir_files(&src).len();
                copy_tree(&src, &dest.join(d))?;
                copied += before;
            }
        }
    }
    if copied == 0 {
        let _ = std::fs::remove_dir_all(&target);
    }
    prune(root, KEEP);
    Ok(copied)
}

/// Keeps the `keep` newest backups (names start with the date, so they sort by age).
pub fn prune(root: &Path, keep: usize) {
    let mut names = list_in(root);
    while names.len() > keep {
        let oldest = names.remove(names.len() - 1);
        let _ = std::fs::remove_dir_all(oldest.path);
    }
}

/// Backups in `root`, newest first.
#[must_use]
pub fn list_in(root: &Path) -> Vec<SettingsBackup> {
    let mut out: Vec<SettingsBackup> = std::fs::read_dir(root)
        .into_iter()
        .flatten()
        .flatten()
        .filter(|e| e.file_type().is_ok_and(|t| t.is_dir()))
        .map(|e| SettingsBackup { name: e.file_name().to_string_lossy().into_owned(), path: e.path() })
        .collect();
    out.sort_by(|a, b| b.name.cmp(&a.name));
    out
}

/// Puts a backup's files back into the game folders it was taken from (matched by folder name).
/// Returns how many files it restored.
pub fn restore_into(backup: &Path, game_dirs: &[PathBuf]) -> std::io::Result<usize> {
    let mut restored = 0;
    for game in game_dirs {
        let Some(folder) = game.file_name() else { continue };
        let src = backup.join(folder);
        if !src.is_dir() {
            continue;
        }
        let files = walkdir_files(&src);
        copy_tree(&src, game)?;
        restored += files.len();
    }
    Ok(restored)
}

/// Backs up the settings of `game_dirs` before `label` (an update). None when there was nothing.
pub async fn backup_settings(label: String, game_dirs: Vec<PathBuf>) -> Option<SettingsBackup> {
    let root = backups_root()?;
    tokio::task::spawn_blocking(move || {
        let name = backup_name(chrono::Local::now(), &label);
        match backup_into(&root, &name, &game_dirs) {
            Ok(n) if n > 0 => Some(SettingsBackup { path: root.join(&name), name }),
            Ok(_) => None,
            Err(err) => {
                tracing::warn!(%err, "settings backup failed");
                None
            }
        }
    })
    .await
    .ok()
    .flatten()
}

/// All settings backups, newest first.
pub async fn settings_backups() -> Vec<SettingsBackup> {
    let Some(root) = backups_root() else { return Vec::new() };
    tokio::task::spawn_blocking(move || list_in(&root)).await.unwrap_or_default()
}

/// Restores `backup` into the game folders; the current settings are backed up first, so a restore
/// can be undone too.
pub async fn restore_settings(backup: SettingsBackup, game_dirs: Vec<PathBuf>) -> std::io::Result<usize> {
    let _ = backup_settings("before-restore".into(), game_dirs.clone()).await;
    tokio::task::spawn_blocking(move || restore_into(&backup.path, &game_dirs))
        .await
        .map_err(std::io::Error::other)?
}

#[cfg(test)]
mod tests {
    use super::*;

    fn temp(name: &str) -> PathBuf {
        let d = std::env::temp_dir().join(format!("solar-backup-{name}-{}", std::process::id()));
        let _ = std::fs::remove_dir_all(&d);
        std::fs::create_dir_all(&d).unwrap();
        d
    }

    #[test]
    fn names_start_with_the_date_and_keep_the_label_safe() {
        let now = chrono::DateTime::parse_from_rfc3339("2026-12-09T14:03:05+01:00").unwrap().with_timezone(&chrono::Local);
        let name = backup_name(now, "before 1.0.44/x");
        assert!(name.ends_with("_before-1.0.44-x"), "{name}");
        assert_eq!(name.len(), "2026-12-09_14-03-05_before-1.0.44-x".len());
    }

    #[test]
    fn backs_up_and_restores_options_and_config() {
        let base = temp("roundtrip");
        let game = base.join("game").join("shared");
        std::fs::create_dir_all(game.join("config").join("rclient")).unwrap();
        std::fs::write(game.join("options.txt"), "key_key.jump:key.keyboard.space").unwrap();
        std::fs::write(game.join("config").join("rclient").join("mods.json"), "{\"zoom\":true}").unwrap();
        std::fs::write(game.join("level.dat"), "not a setting").unwrap();
        let root = base.join("backups");

        assert_eq!(backup_into(&root, "2026-12-09_a", &[game.clone()]).unwrap(), 2);
        assert!(!root.join("2026-12-09_a").join("shared").join("level.dat").exists());

        std::fs::write(game.join("options.txt"), "broken").unwrap();
        std::fs::remove_dir_all(game.join("config")).unwrap();
        let backup = list_in(&root).remove(0);
        assert_eq!(restore_into(&backup.path, &[game.clone()]).unwrap(), 2);
        assert_eq!(std::fs::read_to_string(game.join("options.txt")).unwrap(), "key_key.jump:key.keyboard.space");
        assert!(game.join("config").join("rclient").join("mods.json").is_file());
        let _ = std::fs::remove_dir_all(&base);
    }

    #[test]
    fn nothing_to_copy_leaves_no_backup_and_only_five_are_kept() {
        let base = temp("prune");
        let root = base.join("backups");
        let empty = base.join("empty");
        std::fs::create_dir_all(&empty).unwrap();
        assert_eq!(backup_into(&root, "2026-12-01_x", &[empty.clone()]).unwrap(), 0);
        assert!(list_in(&root).is_empty());

        std::fs::write(empty.join("options.txt"), "a").unwrap();
        for day in 1..=7 {
            backup_into(&root, &format!("2026-12-0{day}_x"), &[empty.clone()]).unwrap();
        }
        let names: Vec<_> = list_in(&root).into_iter().map(|b| b.name).collect();
        assert_eq!(names, ["2026-12-07_x", "2026-12-06_x", "2026-12-05_x", "2026-12-04_x", "2026-12-03_x"]);
        let _ = std::fs::remove_dir_all(&base);
    }
}
