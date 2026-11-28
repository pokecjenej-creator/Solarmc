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
| SignPath Foundation | free | Open-source projects whose builds run on a public GitHub repo with their CI integration. Not usable until the repo is public. | (their GitHub Action) |

`OneLauncher-src\.signpath\` is Polyfrost's SignPath setup for OneClient. It is not connected to Solar.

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
