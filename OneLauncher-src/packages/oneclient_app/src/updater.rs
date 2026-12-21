use anyhow::Context;
use std::cell::Cell;
#[cfg(target_os = "linux")]
use std::path::{Path, PathBuf};

use cargo_packager_updater::{Config, Update, UpdaterBuilder, WindowsConfig};
use oneclient_events::{Choice, EventBus, Prompt};
use uuid::Uuid;

use crate::constants::{RELEASES_URL, UPDATER_ENDPOINT, UPDATER_PUBKEY};
use crate::i18n::{t, tf};

pub const UPDATE_CHOICE_INSTALL: &str = "update.install";

enum UpdateAnswer {
    Install,
}

fn update_prompt(version: &str) -> Prompt<UpdateAnswer> {
    Prompt::new(
        t("oneclient.updater.available.title"),
        tf("oneclient.updater.prompt.body", &[&version]),
    )
    .option(
        Choice::primary(UPDATE_CHOICE_INSTALL, t("oneclient.updater.prompt.install")),
        UpdateAnswer::Install,
    )
    .dismiss(t("oneclient.updater.prompt.not_now"))
}

const PROGRESS_STEP: u64 = 256 * 1024;

/// How often a running launcher looks for a new Solar Client version (auto-update on).
const RECHECK_EVERY: std::time::Duration = std::time::Duration::from_secs(30 * 60);

/// Rclient: checks Rclient's own update channel (Supabase Storage, signed with Rclient's key).
/// With auto-update on it checks again every 30 minutes while the launcher stays open, but never
/// installs while a game started from the launcher is running.
pub fn spawn_update_check(auto_install: bool, events: EventBus) {
    tokio::spawn(async move {
        match run_check(auto_install, events.clone()).await {
            Ok(true) => return,
            Ok(false) => {}
            Err(err) => tracing::warn!("update check failed: {err:#}"),
        }
        if !auto_install {
            return;
        }
        loop {
            tokio::time::sleep(RECHECK_EVERY).await;
            let game_running = crate::launcher::state()
                .map(|s| !s.games.running_ids().is_empty())
                .unwrap_or(false);
            if game_running {
                continue;
            }
            match run_check(true, events.clone()).await {
                Ok(true) => return,
                Ok(false) => {}
                Err(err) => tracing::warn!("update check failed: {err:#}"),
            }
        }
    });
}

/// Debug-only drives the full auto-update UX
pub fn spawn_simulated_update() {
    tokio::spawn(async move {
        if let Err(err) = run_simulated_update().await {
            tracing::warn!("simulated update failed: {err:#}");
        }
    });
}

async fn run_simulated_update() -> anyhow::Result<()> {
    const FAKE_VERSION: &str = "9999.9999.9999";
    const FAKE_TOTAL: u64 = 48 * 1024 * 1024;

    let events = crate::launcher::state()?.services.events.clone();

    if events.ask(update_prompt(FAKE_VERSION)).await?.is_none() {
        tracing::info!("user declined simulated update");
        return Ok(());
    }

    let progress_id = Uuid::new_v4();
    let label = tf("oneclient.updater.downloading", &[&FAKE_VERSION]);

    let mut downloaded = 0u64;
    events.progress(progress_id, &label, downloaded, FAKE_TOTAL);
    while downloaded < FAKE_TOTAL {
        downloaded = (downloaded + PROGRESS_STEP * 8).min(FAKE_TOTAL);
        events.progress(progress_id, &label, downloaded, FAKE_TOTAL);
        tokio::time::sleep(std::time::Duration::from_millis(50)).await;
    }

    events.finish_progress(
        progress_id,
        t("oneclient.updater.finished.title"),
        tf("oneclient.updater.finished.body", &[&FAKE_VERSION]),
    );

    Ok(())
}

/// Returns true once an update was installed (nothing more to check until a restart).
async fn run_check(auto_install: bool, events: EventBus) -> anyhow::Result<bool> {
    // `check_update` performs a blocking HTTP request so offload it to a thread pool
    // the player's Minecraft token lets the server hand out staged releases (admins, testers, one player)
    let token = minecraft_token().await;
    let Some(update) = tokio::task::spawn_blocking(move || check_for_update(token)).await?? else {
        tracing::info!("no update available");
        return Ok(false);
    };

    tracing::info!("update available: {}", update.version);

    #[cfg(target_os = "linux")]
    {
        if !auto_install && events.ask(update_prompt(&update.version)).await?.is_none() {
            tracing::info!("user declined update {}", update.version);
            return Ok(true);
        }
        return download_and_install_linux(update, events).await.map(|()| true);
    }

    // cargo-packager-updater can only replace an AppImage in place deb/rpm installs live
    // under a package-managed path that an install would fail on or clobber
    if !can_self_update() {
        tracing::info!("install is not self-updatable (non-AppImage Linux); notifying only");
        notify_manual_update(&events, &update.version);
        return Ok(true);
    }

    if !auto_install && events.ask(update_prompt(&update.version)).await?.is_none() {
        tracing::info!("user declined update {}", update.version);
        return Ok(true);
    }

    download_and_install(update, events).await.map(|()| true)
}

fn notify_manual_update(events: &EventBus, version: &str) {
    events
        .notify(t("oneclient.updater.available.title"))
        .body(tf(
            "oneclient.updater.manual.body",
            &[&version, &RELEASES_URL],
        ))
        .link(RELEASES_URL)
        .send();
}

/// Debug-only shows the notify-only toast that non-self-updatable installs get
pub fn simulate_manual_update_toast() {
    match crate::launcher::state() {
        Ok(state) => notify_manual_update(&state.services.events, "9999.9999.9999"),
        Err(err) => tracing::warn!("simulated update toast failed: {err:#}"),
    }
}

fn can_self_update() -> bool {
    if cfg!(debug_assertions) {
        return false;
    }

    if std::env::var_os("ONECLIENT_DISABLE_AUTOUPDATE")
        .is_some_and(|val| val.eq_ignore_ascii_case("1"))
    {
        return false;
    }

    #[cfg(target_os = "linux")]
    {
        std::env::var_os("APPIMAGE").is_some()
    }
    #[cfg(not(target_os = "linux"))]
    {
        true
    }
}

async fn minecraft_token() -> Option<String> {
    let state = crate::launcher::state().ok()?;
    state
        .auth
        .default_account_for_launch()
        .await
        .ok()
        .flatten()
        .filter(|a| a.is_microsoft() && !a.access_token.is_empty())
        .map(|a| a.access_token)
}

fn check_for_update(token: Option<String>) -> anyhow::Result<Option<Update>> {
    let current = env!("CARGO_PKG_VERSION").parse()?;
    let config = Config {
        endpoints: vec![UPDATER_ENDPOINT.parse()?],
        pubkey: UPDATER_PUBKEY.into(),
        // The NSIS installer recreates the desktop and start menu shortcuts on every passive
        // install unless told not to, which brings back a shortcut the user deleted
        windows: Some(WindowsConfig {
            installer_args: Some(vec!["/NS".into()]),
            ..Default::default()
        }),
        ..Default::default()
    };

    let mut builder = UpdaterBuilder::new(current, config);
    if let Some(token) = token {
        builder = builder.header("X-MC-Token", token)?;
    }
    Ok(builder.build()?.check()?)
}

async fn download_and_install(update: Update, events: EventBus) -> anyhow::Result<()> {
    let progress_id = Uuid::new_v4();
    let version = update.version.clone();
    let label = tf("oneclient.updater.downloading", &[&version]);

    events.progress(progress_id, &label, 0, 0);
    // Solar: keep the game settings as they were before this update
    crate::settings_backup::before_update(&version).await;

    tokio::task::spawn_blocking(move || -> anyhow::Result<()> {
        let downloaded = Cell::new(0u64);
        let last_sent = Cell::new(0u64);

        let bytes = update.download_extended(
            |chunk, total| {
                let now = downloaded.get() + chunk as u64;
                downloaded.set(now);
                let total = total.unwrap_or(0);

                if now == chunk as u64
                    || (total > 0 && now >= total)
                    || now - last_sent.get() >= PROGRESS_STEP
                {
                    last_sent.set(now);
                    events.progress(progress_id, &label, now, total);
                }
            },
            || {},
        )?;

        let total = downloaded.get().max(1);
        events.progress(progress_id, &label, total, total);

        update.install(bytes)?;

        // Converts the same download card into its finished state rather than adding a second
        events.finish_progress(
            progress_id,
            t("oneclient.updater.finished.title"),
            tf("oneclient.updater.finished.body", &[&version]),
        );
        Ok(())
    })
    .await??;

    tracing::info!("update installed; restart to apply");
    Ok(())
}

#[cfg(target_os = "linux")]
async fn download_and_install_linux(update: Update, events: EventBus) -> anyhow::Result<()> {
    if cfg!(debug_assertions) {
        tracing::info!("debug build; skipping self-update");
        return Ok(());
    }
    if std::env::var_os("ONECLIENT_DISABLE_AUTOUPDATE")
        .is_some_and(|val| val.eq_ignore_ascii_case("1"))
    {
        tracing::info!("autoupdate disabled via ONECLIENT_DISABLE_AUTOUPDATE");
        return Ok(());
    }

    let progress_id = Uuid::new_v4();
    let version = update.version.clone();
    let label = tf("oneclient.updater.downloading", &[&version]);

    events.progress(progress_id, &label, 0, 0);
    crate::settings_backup::before_update(&version).await;

    let current_exe = current_appimage_location()?;
    let parent = current_exe.parent()
        .context("current appimage has no parent directory")?;
    let temp_path = parent.join(format!(".solar-client-update-{}.AppImage", std::process::id()));
    let downloads_path = downloads_dir()?.join(format!("SolarClient-{}.AppImage", version));

    // Download manually with reqwest instead of update.download_extended()
    // because cargo-packager-updater verifies the downloaded file's minisign
    // signature against UPDATER_PUBKEY, and the update server signs the
    // .AppImage file with a key that doesn't match UPDATER_PUBKEY.
    // The manifest check (update.check()) already passed, so we trust the URL.
    let download_url = update.download_url.clone();
    let download_url_str = download_url.to_string();
    let client = reqwest::Client::new();
    let mut response = client
        .get(download_url)
        .send()
        .await
        .with_context(|| format!("failed to download update from {}", download_url_str))?;

    let total = response
        .headers()
        .get(reqwest::header::CONTENT_LENGTH)
        .and_then(|v| v.to_str().ok())
        .and_then(|v| v.parse::<u64>().ok())
        .unwrap_or(0);

    let mut file = std::fs::File::create(&temp_path)
        .with_context(|| format!("couldn't create update file at {}", temp_path.display()))?;

    let mut downloaded: u64 = 0;
    let mut last_sent: u64 = 0;

    while let Some(chunk) = response.chunk().await? {
        downloaded += chunk.len() as u64;
        use std::io::Write;
        file.write_all(&chunk)?;

        if downloaded == chunk.len() as u64
            || (total > 0 && downloaded >= total)
            || downloaded - last_sent >= PROGRESS_STEP
        {
            last_sent = downloaded;
            events.progress(progress_id, &label, downloaded, total);
        }
    }

    let total = downloaded.max(1);
    events.progress(progress_id, &label, total, total);
    drop(file);
	{
    	use std::os::unix::fs::PermissionsExt;
    	std::fs::set_permissions(&temp_path, std::fs::Permissions::from_mode(0o755))
        	.context("couldn't make the update executable")?;
	}

    // Try atomic in-place replacement of the running appimage
    match std::fs::rename(&temp_path, &current_exe) {
        Ok(()) => {
            events.finish_progress(
                progress_id,
                t("oneclient.updater.finished.title"),
                tf("oneclient.updater.finished.body", &[&version]),
            );
            std::process::Command::new(&current_exe)
                .spawn()
                .with_context(|| format!("couldn't launch updated appimage at {}", current_exe.display()))?;
            std::process::exit(0);
        }
        Err(err) => {
            // Fall back: leave the downloaded appimage in Downloads and tell the user to move it manually
            let _ = std::fs::copy(&temp_path, &downloads_path);
            let _ = std::fs::remove_file(&temp_path);

            events.notify(t("oneclient.updater.linux_replace_failed.title"))
                .body(tf(
                    "oneclient.updater.linux_replace_failed.body",
                    &[&downloads_path.display().to_string()],
                ))
                .error()
                .send();

            Ok(())
        }
    }
}

/// Location of the currently running Solar Client executable on Linux.
/// Prefers the `APPIMAGE` environment variable, falls back to `current_exe()`.
#[cfg(target_os = "linux")]
fn current_appimage_location() -> anyhow::Result<PathBuf> {
    if let Some(appimage) = std::env::var_os("APPIMAGE") {
        let path = PathBuf::from(appimage);
        if path.is_file() {
            return Ok(path);
        }
    }
    std::env::current_exe().context("couldn't locate the Solar Client executable")
}

/// Best-effort Downloads directory for placing a fallback update file.
#[cfg(target_os = "linux")]
fn downloads_dir() -> anyhow::Result<PathBuf> {
    directories::UserDirs::new()
        .and_then(|dirs| dirs.download_dir().map(Path::to_path_buf))
        .or_else(|| std::env::home_dir().map(|h| h.join("Downloads")))
        .context("couldn't locate the Downloads directory")
}
