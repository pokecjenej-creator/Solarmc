# Launcher platform: Windows signing, macOS build, mod auto-updates (2026-11-28)

Plan approved by the user ("okay approve all of them"), relayed by the top session. The signing
account question is still open.

## Why

- New Windows users see SmartScreen's "unknown publisher" warning.
- There is no macOS build.
- A one-line mod fix currently needs a whole launcher release, because the Solar mod jars are
  compiled into the launcher (`include_bytes!` in `oneclient_app/src/rclient.rs`).

## 1. Windows code signing — ready, waiting on a certificate

Facts found:
- This PC has no trusted code-signing certificate, only self-signed test certificates, which SmartScreen ignores.
- `OneLauncher-src/.signpath/*` is Polyfrost's SignPath setup (their project, their GitHub Actions). It does nothing for Solar.
- cargo-packager signs `SolarClient.exe` and the NSIS installer when `[package.metadata.packager.windows]`
  has `certificate-thumbprint` or `sign-command`. `release.ps1` already runs it.
- No certificate makes the warning disappear on day one. Since 2024 even EV certificates build up
  SmartScreen reputation through downloads. Signing is what lets that reputation build up at all.

Design: `release.ps1` reads `%USERPROFILE%\.rclient-release\signing.json` (never in the repo). It picks one of three modes:
- `trusted-signing`: Microsoft Artifact Signing / Trusted Signing (Azure). signtool + the Azure dlib + `metadata.json`.
- `thumbprint`: a certificate in the Windows store (Certum, Sectigo, … on a token or in the cloud).
- `command`: any signing command.

It passes the result to cargo-packager through `CARGO_PACKAGER_*` / a generated config, then checks the signature
with `Get-AuthenticodeSignature`. Without `signing.json` the release stays unsigned, with a warning, as it is today.
`Rclient/release/signing/README.md` lists what to buy or set up for each option.

## 2. macOS — prepared, not buildable here

- Route: a GitHub Actions `macos-14` runner (Apple Silicon, also cross-builds x86_64) once the repo has a GitHub remote.
  The user's own Mac works with the same script.
- `Rclient/release/macos/build-macos.sh` builds `.app` + `.dmg` with cargo-packager (universal or per-arch).
  `.github/workflows/solar-macos.yml` is manual only, outputs an artifact and never publishes (same as `solar-linux.yml`).
- Without an Apple Developer account ($99/yr) the app is unsigned and not notarized, so Gatekeeper blocks the first open
  (right-click → Open). With one: Developer ID signing + `notarytool`, with secrets as GitHub secrets.
- The updater manifest gets `darwin-aarch64` / `darwin-x86_64` entries once the release flow uploads mac builds.
  Documented, not wired into `release.ps1` yet, because nothing can build it here.

## 3. Mod auto-updates without a launcher release

Approach picked: a **signed manifest in the existing public bucket**, checked against the updater key the launcher
already trusts (`UPDATER_PUBKEY`). Checksums alone would not help if the bucket itself were compromised.

- Remote file `mods/mods.json` (no-cache) = `{ "payload": "<base64 JSON>", "signature": "<base64 minisign sig>" }`.
  One file, so the manifest and its signature can never be out of step.
  The payload is `{ "mods": { "<mc>": { "url", "sha256", "size", "published": <unix secs> } } }`.
- Jars live at `mods/rclient-<mc>-<sha256[0..12]>.jar` (immutable names).
- The launcher embeds `SOLAR_BUNDLE_TIME` (build.rs, set when the bundled jars change). A remote jar is used only if
  `published > SOLAR_BUNDLE_TIME`, so a newer launcher release always wins over an older hot-fix.
- On start, `ensure_modes` refreshes first, within a short budget (~10 s). It fetches the manifest, verifies the
  signature, downloads missing jars, checks sha256 + size, and stores them in `<data dir>/solar-mods/` with
  `state.json`. If a version is no longer listed or no longer newer, its cache is deleted, which works as a rollback.
- Offline or failed: the last verified cache is used if it is still newer than the bundle, otherwise the bundled jar.
- `install_rclient_mod` takes bytes from the cache or the bundle. The existing fingerprint marker reinstalls on change.
- Publishing: `Rclient/release/publish-mods.ps1 [-Versions …] [-SkipBuild] [-Remove …]`. It builds the jars, downloads
  and merges the current manifest, signs it with `cargo packager signer sign` (updater key from `.rclient-release`),
  uploads the jars, then the manifest. It asks before uploading.
- Server: `rclient-release` ALLOWED gets `mods/mods.json` and `mods/rclient-<mc>-<hex12>.jar`. Deploying this needs
  the user's OK.
- No launcher UI change. Only log lines.

Non-goals: per-player staging of mod updates (launcher releases have it; can come later), delta updates.
