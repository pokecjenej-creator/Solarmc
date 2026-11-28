# Solar Client for macOS

macOS apps can only be built on a Mac. There is none here, so this folder prepares the build for one of two places:

| Where | What you need | Notes |
|---|---|---|
| **GitHub Actions** (recommended) | The repo on GitHub (private is fine) | `.github/workflows/solar-macos.yml`, manual, builds Apple Silicon + Intel. macOS runners use GitHub's free minutes at 10× the rate (a private repo's 2,000 free min/month ≈ 200 macOS minutes; one build is about 20–30 min per architecture). Public repos are free. |
| **Your own Mac** | Xcode command line tools (`xcode-select --install`), Rust (`rustup`), the repo | `bash Rclient/release/macos/build-macos.sh OneLauncher-src Rclient/dist/macos` |

Neither one publishes anything. Releasing a Mac build is a later step (below).

## 1. Get the repo onto GitHub (for the Actions route)

```powershell
gh repo create solar-client --private --source "C:\Users\PC\Documents\miencraft client" --push
```

Then on github.com: **Actions → Solar Client macOS build → Run workflow**. When it finishes, the `.dmg` files are
under the run's **Artifacts**.

## 2. Unsigned vs. signed

**Unsigned** (free, works today): the app runs, but on first open macOS says it "can't be opened because Apple cannot
check it for malicious software". Users right-click the app → **Open** (or System Settings → Privacy & Security →
**Open Anyway**) once. Downloads from a browser can also show "is damaged"; `xattr -cr /Applications/Solar\ Client.app`
fixes that. Fine for testers, rough for the public.

**Signed + notarized** (no warnings): needs an **Apple Developer Program** membership, $99/year, as an individual
or an organization.

1. Enroll at developer.apple.com/programs (Apple ID with two-factor authentication; identity check).
2. Certificates → **+** → **Developer ID Application**. Make the certificate request on any Mac, or with
   `openssl` on Windows. Export the certificate together with its key as a `.p12` with a password.
3. appleid.apple.com → Sign-In and Security → **App-Specific Passwords** → make one for notarization.
4. In the GitHub repo → Settings → Secrets and variables → Actions, add:
   - `APPLE_CERTIFICATE`: the .p12 as base64 (`[Convert]::ToBase64String([IO.File]::ReadAllBytes("cert.p12"))`)
   - `APPLE_CERTIFICATE_PASSWORD`: the .p12 password
   - `APPLE_ID`: your Apple ID email
   - `APPLE_PASSWORD`: the app-specific password
   - `APPLE_TEAM_ID`: the 10-character team id (developer.apple.com → Membership)

The workflow then signs with your Developer ID and cargo-packager sends the app to Apple's notary service. On your
own Mac: import the certificate into the login keychain and set the same values as environment variables
(`APPLE_SIGNING_IDENTITY="Developer ID Application: … (TEAMID)"` instead of the .p12).

## 3. Releasing it later (not wired up yet)

The update server already accepts `darwin-aarch64` / `darwin-x86_64` platforms and the upload function accepts
`SolarClient-<version>-<aarch64|x86_64|universal>.dmg` and `.app.tar.gz` names. That needs the edge function
redeployed, along with the mod hot-fix change. To ship Mac updates:

1. Build with `CARGO_PACKAGER_SIGN_PRIVATE_KEY` + `_PASSWORD` set (the same updater key as Windows, from
   `%USERPROFILE%\.rclient-release`). It becomes a GitHub secret, or is set on your Mac. The build then also writes
   `.app.tar.gz.sig`.
2. Add the `.app.tar.gz` + signature to `latest.json` / the release registration as `darwin-aarch64` and
   `darwin-x86_64`, the same way `release.ps1` adds `linux-x86_64`, and upload the `.dmg` for new users.

This stays manual until a Mac build has actually been run and tested once.

## What has not been checked

- Nothing here has been run yet (there is no Mac). The workflow copies the steps Polyfrost's OneClient uses for its
  macOS releases, but the first run may still need fixes.
- `icons/icon.icns` in the repo is still OneClient's. The script makes a Solar one from `icons/512x512.png` at build time.
- The Solar mod jars and Java downloads are platform-independent, so the game side should work as it does on Windows.
