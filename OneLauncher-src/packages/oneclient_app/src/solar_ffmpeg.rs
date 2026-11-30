//! ffmpeg for Solar Clips: the Solar mod records clips by piping frames into an external ffmpeg process.
//!
//! The launcher fetches an LGPL build (no libx264, so nothing GPL ships with Solar) once, on demand, the first time
//! a Solar instance launches, into `<data dir>/ffmpeg/`, and passes `-Dsolar.ffmpeg=<path>` to the game. The build
//! is pinned: exact archive, size and SHA-256 from BtbN/FFmpeg-Builds (official FFmpeg auto-builds). Our own
//! update bucket is tried first as a mirror (BtbN prunes old auto-builds); both must match the same checksum.
//! The download runs in the background and never delays a launch: clips work from the next start, and the mod
//! also finds the folder by itself.

use std::io::Write;
use std::path::{Path, PathBuf};
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::Arc;
use std::time::Duration;

use oneclient_core::LauncherState;
use sha2::{Digest, Sha256};

/// One pinned ffmpeg build for this platform.
#[derive(Debug, Clone, Copy)]
pub struct Build {
    /// File name of the archive (also its name in the mirror folder).
    pub archive: &'static str,
    pub sha256: &'static str,
    pub size: u64,
    /// Upstream download (BtbN/FFmpeg-Builds release asset).
    pub url: &'static str,
}

const MIRROR_PREFIX: &str = "https://ovuqtzkvkpfdubvoejvx.supabase.co/storage/v1/object/public/rclient-updates/ffmpeg/";

/// FFmpeg 8.1 release branch (n8.1.3-1004), LGPL, static, from autobuild-2026-11-28-13-45.
#[cfg(windows)]
pub const BUILD: Option<Build> = Some(Build {
    archive: "ffmpeg-n8.1.3-1004-g8524289d26-win64-lgpl-8.1.zip",
    sha256: "9d158940d77b1f5686698f50e2b88c012fcf6593d2b870d7d31f54a96107bbd3",
    size: 171_076_388,
    url: "https://github.com/BtbN/FFmpeg-Builds/releases/download/autobuild-2026-11-28-13-45/ffmpeg-n8.1.3-1004-g8524289d26-win64-lgpl-8.1.zip",
});

#[cfg(all(target_os = "linux", target_arch = "x86_64"))]
pub const BUILD: Option<Build> = Some(Build {
    archive: "ffmpeg-n8.1.3-1004-g8524289d26-linux64-lgpl-8.1.tar.xz",
    sha256: "675c01f8ecb1bd656f4c9b0772f5bd7cebc565fab34594e06d3a63677fb6d9b6",
    size: 56_543_732,
    url: "https://github.com/BtbN/FFmpeg-Builds/releases/download/autobuild-2026-11-28-13-45/ffmpeg-n8.1.3-1004-g8524289d26-linux64-lgpl-8.1.tar.xz",
});

/// macOS and other platforms: no pinned build (the mod also looks on PATH).
#[cfg(not(any(windows, all(target_os = "linux", target_arch = "x86_64"))))]
pub const BUILD: Option<Build> = None;

const EXE: &str = if cfg!(windows) { "ffmpeg.exe" } else { "ffmpeg" };
/// Written last, holding the archive checksum: the install is complete and matches the pinned build.
const MARKER: &str = "installed.sha256";
const DOWNLOAD_TIMEOUT: Duration = Duration::from_secs(15 * 60);

static RUNNING: AtomicBool = AtomicBool::new(false);

fn install_dir() -> anyhow::Result<PathBuf> {
    Ok(oneclient_common::paths::data_dir()?.join("ffmpeg"))
}

/// The installed ffmpeg, if the pinned build is fully installed.
pub fn installed() -> Option<PathBuf> {
    installed_in(&install_dir().ok()?, &BUILD?)
}

fn installed_in(dir: &Path, build: &Build) -> Option<PathBuf> {
    let marker = std::fs::read_to_string(dir.join(MARKER)).ok()?;
    let exe = dir.join(EXE);
    (marker.trim() == build.sha256 && exe.is_file()).then_some(exe)
}

/// `extra` plus `-Dsolar.ffmpeg=<path>` when ffmpeg is installed (quoted: the data dir may contain spaces).
pub fn with_jvm_arg(extra: Option<String>) -> Option<String> {
    with_jvm_arg_for(extra, installed().as_deref())
}

fn with_jvm_arg_for(extra: Option<String>, exe: Option<&Path>) -> Option<String> {
    let Some(exe) = exe else { return extra };
    let arg = format!("\"-Dsolar.ffmpeg={}\"", exe.display());
    Some(match extra {
        Some(e) if !e.trim().is_empty() => format!("{e} {arg}"),
        _ => arg,
    })
}

/// Starts the one-time download in the background if ffmpeg is missing (at most one at a time). Never blocks.
pub fn ensure_in_background(state: &Arc<LauncherState>) {
    let Some(build) = BUILD else { return };
    if installed().is_some() || RUNNING.swap(true, Ordering::SeqCst) {
        return;
    }
    let http = state.services.requester.http().clone();
    tokio::spawn(async move {
        let result = async {
            let dir = install_dir()?;
            install(&http, &dir, &build).await
        }
        .await;
        match result {
            Ok(exe) => tracing::info!(path = %exe.display(), "ffmpeg for Solar Clips installed"),
            Err(err) => tracing::warn!("could not install ffmpeg for Solar Clips: {err:#}"),
        }
        RUNNING.store(false, Ordering::SeqCst);
    });
}

async fn install(http: &reqwest::Client, dir: &Path, build: &Build) -> anyhow::Result<PathBuf> {
    std::fs::create_dir_all(dir)?;
    let archive = dir.join(format!("{}.part", build.archive));
    let mut last_err = None;
    for url in [format!("{MIRROR_PREFIX}{}", build.archive), build.url.to_string()] {
        match download(http, &url, &archive, build).await {
            Ok(()) => {
                last_err = None;
                break;
            }
            Err(err) => {
                tracing::debug!(%url, "ffmpeg download failed: {err:#}");
                last_err = Some(err);
            }
        }
    }
    if let Some(err) = last_err {
        let _ = std::fs::remove_file(&archive);
        return Err(err);
    }
    let result = install_archive(dir, &archive, build);
    let _ = std::fs::remove_file(&archive);
    result
}

/// Streams `url` to `to`, checking size and SHA-256 as it goes. A wrong file is deleted.
async fn download(http: &reqwest::Client, url: &str, to: &Path, build: &Build) -> anyhow::Result<()> {
    let mut response = http.get(url).timeout(DOWNLOAD_TIMEOUT).send().await?.error_for_status()?;
    let mut file = std::fs::File::create(to)?;
    let mut hash = Sha256::new();
    let mut size = 0u64;
    while let Some(chunk) = response.chunk().await? {
        size += chunk.len() as u64;
        anyhow::ensure!(size <= build.size, "larger than the pinned build");
        hash.update(&chunk);
        file.write_all(&chunk)?;
    }
    file.flush()?;
    drop(file);
    let digest: String = hash.finalize().iter().map(|b| format!("{b:02x}")).collect();
    if size != build.size || digest != build.sha256 {
        let _ = std::fs::remove_file(to);
        anyhow::bail!("checksum mismatch ({size} bytes, sha256 {digest})");
    }
    Ok(())
}

/// Verifies a downloaded archive against the pinned build, unpacks it with the system `tar` (Windows 10+ ships
/// bsdtar, which reads zip; Linux tar reads .tar.xz), and keeps only `ffmpeg` and the licence.
fn install_archive(dir: &Path, archive: &Path, build: &Build) -> anyhow::Result<PathBuf> {
    let bytes = std::fs::metadata(archive)?.len();
    anyhow::ensure!(bytes == build.size, "size mismatch");
    anyhow::ensure!(file_sha256(archive)? == build.sha256, "checksum mismatch");

    let unpack = dir.join("unpack.tmp");
    let _ = std::fs::remove_dir_all(&unpack);
    std::fs::create_dir_all(&unpack)?;
    let status = std::process::Command::new("tar")
        .arg("-xf")
        .arg(archive)
        .arg("-C")
        .arg(&unpack)
        .status()?;
    let result = (|| {
        anyhow::ensure!(status.success(), "tar failed ({status})");
        let exe = find_file(&unpack, EXE, Some("bin")).ok_or_else(|| anyhow::anyhow!("no {EXE} in the archive"))?;
        let _ = std::fs::remove_file(dir.join(MARKER));
        let target = dir.join(EXE);
        let tmp = dir.join(format!("{EXE}.tmp"));
        std::fs::copy(&exe, &tmp)?;
        #[cfg(unix)]
        {
            use std::os::unix::fs::PermissionsExt;
            std::fs::set_permissions(&tmp, std::fs::Permissions::from_mode(0o755))?;
        }
        std::fs::rename(&tmp, &target)?;
        if let Some(license) = find_file(&unpack, "LICENSE.txt", None) {
            let _ = std::fs::copy(license, dir.join("LICENSE.txt"));
        }
        std::fs::write(dir.join("SOURCE.txt"), format!("FFmpeg (LGPL) from {}\nsha256 {}\n", build.url, build.sha256))?;
        std::fs::write(dir.join(MARKER), build.sha256)?;
        Ok(target)
    })();
    let _ = std::fs::remove_dir_all(&unpack);
    result
}

fn file_sha256(path: &Path) -> anyhow::Result<String> {
    let mut file = std::fs::File::open(path)?;
    let mut hash = Sha256::new();
    let mut buf = vec![0u8; 1 << 20];
    loop {
        let n = std::io::Read::read(&mut file, &mut buf)?;
        if n == 0 {
            break;
        }
        hash.update(&buf[..n]);
    }
    Ok(hash.finalize().iter().map(|b| format!("{b:02x}")).collect())
}

/// First file called `name` under `root` (inside a folder called `parent`, when given).
fn find_file(root: &Path, name: &str, parent: Option<&str>) -> Option<PathBuf> {
    let mut stack = vec![root.to_path_buf()];
    while let Some(dir) = stack.pop() {
        for entry in std::fs::read_dir(&dir).ok()?.flatten() {
            let path = entry.path();
            if path.is_dir() {
                stack.push(path);
            } else if path.file_name().is_some_and(|n| n == name)
                && parent.is_none_or(|p| path.parent().and_then(Path::file_name).is_some_and(|n| n == p))
            {
                return Some(path);
            }
        }
    }
    None
}

#[cfg(test)]
mod tests {
    use super::*;

    fn temp(name: &str) -> PathBuf {
        let dir = std::env::temp_dir().join(format!("solar-ffmpeg-{name}-{}", std::process::id()));
        let _ = std::fs::remove_dir_all(&dir);
        std::fs::create_dir_all(&dir).unwrap();
        dir
    }

    /// A small archive laid out like BtbN's (`<name>/bin/ffmpeg`, `<name>/LICENSE.txt`), made with the system tar.
    fn fake_archive(work: &Path) -> (PathBuf, Build) {
        let src = work.join("src");
        let top = src.join("ffmpeg-test-lgpl");
        std::fs::create_dir_all(top.join("bin")).unwrap();
        std::fs::write(top.join("bin").join(EXE), b"not really ffmpeg").unwrap();
        std::fs::write(top.join("LICENSE.txt"), b"LGPL").unwrap();
        let archive = work.join("ffmpeg-test.tar");
        let ok = std::process::Command::new("tar")
            .arg("-cf")
            .arg(&archive)
            .arg("-C")
            .arg(&src)
            .arg("ffmpeg-test-lgpl")
            .status()
            .unwrap()
            .success();
        assert!(ok, "tar -cf failed");
        let bytes = std::fs::read(&archive).unwrap();
        let build = Build {
            archive: "ffmpeg-test.tar",
            sha256: Box::leak(crate::solar_mods::sha256_hex(&bytes).into_boxed_str()),
            size: bytes.len() as u64,
            url: "https://example.invalid/ffmpeg-test.tar",
        };
        (archive, build)
    }

    #[test]
    fn installs_a_verified_archive() {
        let work = temp("ok");
        let dir = work.join("ffmpeg");
        let (archive, build) = fake_archive(&work);
        assert_eq!(installed_in(&dir, &build), None);
        let exe = install_archive(&dir, &archive, &build).unwrap();
        assert_eq!(std::fs::read(&exe).unwrap(), b"not really ffmpeg");
        assert!(dir.join("LICENSE.txt").is_file());
        assert_eq!(installed_in(&dir, &build), Some(exe));
        assert!(!dir.join("unpack.tmp").exists());
        let _ = std::fs::remove_dir_all(&work);
    }

    #[test]
    fn rejects_a_tampered_archive() {
        let work = temp("bad");
        let dir = work.join("ffmpeg");
        let (archive, mut build) = fake_archive(&work);
        build.sha256 = "0000000000000000000000000000000000000000000000000000000000000000";
        assert!(install_archive(&dir, &archive, &build).is_err());
        assert_eq!(installed_in(&dir, &build), None);
        assert!(!dir.join(EXE).exists());
        let _ = std::fs::remove_dir_all(&work);
    }

    #[test]
    fn another_pinned_build_means_not_installed() {
        let work = temp("old");
        let dir = work.join("ffmpeg");
        let (archive, build) = fake_archive(&work);
        install_archive(&dir, &archive, &build).unwrap();
        let newer = Build { sha256: "1111111111111111111111111111111111111111111111111111111111111111", ..build };
        assert_eq!(installed_in(&dir, &newer), None);
        let _ = std::fs::remove_dir_all(&work);
    }

    #[test]
    fn jvm_arg_is_quoted_and_appended() {
        let exe = Path::new("C:/Users/Some One/AppData/Roaming/LilReaper6/Rclient/ffmpeg/ffmpeg.exe");
        assert_eq!(with_jvm_arg_for(None, None), None);
        assert_eq!(
            with_jvm_arg_for(None, Some(exe)).unwrap(),
            "\"-Dsolar.ffmpeg=C:/Users/Some One/AppData/Roaming/LilReaper6/Rclient/ffmpeg/ffmpeg.exe\""
        );
        assert_eq!(
            with_jvm_arg_for(Some("-Dsolar.quickPlayMultiplayer=mc.example.net".into()), Some(exe)).unwrap(),
            "-Dsolar.quickPlayMultiplayer=mc.example.net \"-Dsolar.ffmpeg=C:/Users/Some One/AppData/Roaming/LilReaper6/Rclient/ffmpeg/ffmpeg.exe\""
        );
    }

    #[test]
    fn pinned_build_is_well_formed() {
        if let Some(b) = BUILD {
            assert_eq!(b.sha256.len(), 64);
            assert!(b.url.ends_with(b.archive));
            assert!(b.archive.contains("lgpl"), "only LGPL builds may ship with Solar");
        }
    }
}
