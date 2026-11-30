# Windows code signing for Solar Client

`release.ps1` signs `SolarClient.exe`, the installer and its uninstaller whenever
`%USERPROFILE%\.rclient-release\signing.json` exists. Without that file, releases are built unsigned and the
script prints a warning. Nothing about signing is stored in the repo.

Check the setup at any time (signs a throwaway copy of a Windows exe):

```powershell
& "C:\Users\PC\Documents\miencraft client\Rclient\release\signing\sign-file.ps1" -Check
```

## What signing does and doesn't do

- It replaces "Unknown publisher" with **LilReaper6** (or whatever name the certificate carries) and proves that
  nobody changed the file.
- It does **not** make SmartScreen's "Windows protected your PC" disappear on day one. Since 2024, every certificate
  (EV ones too) has to build up reputation through downloads. Signing is what lets that reputation build up:
  unsigned files start over with every release, while signed ones keep the publisher's reputation.

## Pick one way to get a certificate

| Option | Cost | Who can get it | `signing.json` mode |
|---|---|---|---|
| **Microsoft Artifact Signing** (formerly Trusted Signing, Azure) | about $10/month | Identity check by Microsoft. Individuals were limited to a few countries (US/Canada at launch); companies in more countries. Check the current list on the Azure page before paying. | `trusted-signing` |
| **Certum Open Source Code Signing** | about €30–70/year | Individuals, open-source projects (Solar is GPL-3.0 like OneClient). Cloud key via "SimplySign Desktop", which shows up as a certificate in Windows. | `thumbprint` |
| Any other OV/EV certificate (Sectigo, SSL.com, DigiCert …) on a token or in the cloud | €200+/year | Individuals or companies, identity check | `thumbprint` or `command` |
| **SignPath Foundation** (chosen) | free | Open-source projects whose builds run on a public GitHub repo with their CI integration. The repo is public now. | GitHub workflow, see below |

`OneLauncher-src\.signpath\` is Polyfrost's SignPath setup for OneClient. It is not connected to Solar; Solar's is in
`.signpath\` at the repository root.

## SignPath Foundation (free, set up in this repo)

SignPath only signs files that GitHub Actions built from this public repository, so signed releases are built by
`.github\workflows\solar-windows.yml` instead of on this PC. Without the SignPath secrets the workflow still runs and
produces an unsigned installer (useful to show SignPath that the build works).

### Apply (once)

1. Push this repo to GitHub (the workflow, `.signpath\` and `Rclient\website\code-signing.html` must be on `main`) and
   put the website online so https://solarmc.fun/code-signing.html works. SignPath requires that page.
2. Turn on two-factor authentication on the GitHub account pokecjenej-creator (required by SignPath).
3. Run the workflow once: GitHub → Actions → "Solar Client Windows build" → Run workflow → version, e.g. `1.0.27`.
   It must finish green.
4. Apply at https://signpath.org/apply with: project name Solar Client, repository
   https://github.com/pokecjenej-creator/Solarmc, licence GPL-3.0, homepage https://solarmc.fun, code signing policy
   https://solarmc.fun/code-signing.html. Answer their questions honestly; approval takes days to weeks.

### After approval

1. In the SignPath portal, in the project they create (rename its slug to `solar-client`, or change `project-slug`
   in the workflow):
   - Artifact configurations: slug `solar-exe` with the contents of `.signpath\solar-exe.artifact-configuration.xml`,
     slug `solar-installer` with `.signpath\solar-installer.artifact-configuration.xml`.
   - Signing policy slug `release-signing`, with GitHub as the trusted build system and you as approver.
   - Create a CI user / API token that may submit to that policy.
2. GitHub → repo Settings → Secrets and variables → Actions: add `SIGNPATH_API_TOKEN` and `SIGNPATH_ORGANIZATION_ID`.

### Each release

1. Commit and push. Run the workflow with the new version. Approve both signing requests in the SignPath portal
   (SolarClient.exe first, then the installer); the workflow waits for you.
2. Download the artifact `solar-client-windows` from the run and unzip it.
3. Publish it (adds the updater `.sig` and uploads a staged release, like every other release):

```powershell
& "C:\Users\PC\Documents\miencraft client\Rclient\release\release.ps1" -Version 1.0.27 -Installer "C:\Users\PC\Downloads\solar-client-windows\Solar Client_1.0.27_x64-setup.exe" -NoLinux
```

Notes:
- The CI build uses the mod jars committed in `OneLauncher-src\packages\oneclient_app\rclient\`. Run
  `Rclient\release\build-mods.ps1 -Bundle` and commit the jars before running the workflow when the mod changed.
- The uninstaller inside the installer stays unsigned; Windows only checks the installer and SolarClient.exe.

## signing.json

### Microsoft Artifact Signing

1. In the Azure portal: create an *Artifact Signing* account, complete identity validation, and create a certificate
   profile (*Public Trust*).
2. Give your Azure user (or an app registration) the role **Artifact Signing Certificate Profile Signer** on the account.
3. On this PC: `winget install -e --id Microsoft.Azure.ArtifactSigningClientTools` (brings `Azure.CodeSigning.Dlib.dll`)
   and the Windows SDK signing tools (`signtool.exe`, already installed here). Then run `az login`, or put
   `AZURE_TENANT_ID=…`, `AZURE_CLIENT_ID=…`, `AZURE_CLIENT_SECRET=…` lines in `%USERPROFILE%\.rclient-release\azure.env`.
4. `%USERPROFILE%\.rclient-release\signing.json`:

```json
{ "mode": "trusted-signing", "endpoint": "https://weu.codesigning.azure.net", "account": "<account name>", "profile": "<certificate profile name>" }
```

(Use the endpoint of your account's region, e.g. `https://eus.codesigning.azure.net` for East US.)

### A certificate in the Windows certificate store (Certum SimplySign, a USB token, …)

Find its thumbprint: `Get-ChildItem Cert:\CurrentUser\My -CodeSigningCert | Format-List Subject, Thumbprint`

```json
{ "mode": "thumbprint", "thumbprint": "<40 hex characters>", "timestamp": "http://time.certum.pl" }
```

(`timestamp` is optional; the default is DigiCert's.)

### Anything else

```json
{ "mode": "command", "command": "\"C:\\Tools\\my-signer.exe\" sign --file {file}" }
```

The command must sign `{file}` in place. Afterwards the script checks that Windows sees a valid signature.

## How it is wired

- `release.ps1` writes `%LOCALAPPDATA%\solar-sign\sign.cmd` (cargo-packager splits its sign command on spaces, and this
  repo's path has one). For the duration of the build only, it adds `sign-command = ".../sign.cmd %1"` to
  `[package.metadata.packager.windows]` in `oneclient_app\Cargo.toml`, then puts the file back.
- `sign.cmd` runs `sign-file.ps1 <file>`, which signs according to `signing.json` and checks the result.
- After packaging, `release.ps1` stops if `signing.json` exists but the installer isn't validly signed.
- The update signature (`.sig`, minisign) is made after code signing, so auto-updates keep working.
