<#
  Writes the changelog section for a Solar Client release into Rclient\CHANGELOG.md, from the commits since the
  previous release (git tag launcher-v<version>, which release.ps1 creates after each release).

  Usage:  & "...\Rclient\release\changelog.ps1" -Version 1.0.16           (writes it and prints it)
          & "...\Rclient\release\changelog.ps1" -Version 1.0.16 -Preview  (only prints it)

  Commit subjects decide where an entry goes (conventional commits):
      feat: ...        -> New
      fix: ...         -> Fixed
      perf: / style: / ui: / improve: ...  -> Improved
  Scopes website, server, release, docs and chore/test/build/ci commits are not client changes and are skipped.
  If CHANGELOG.md already has a "## <version>" section (written or edited by hand), it is kept as it is.
  The script returns the section's entries as plain text (used as the update notes in the launcher).
#>
param(
    [Parameter(Mandatory)][ValidatePattern('^\d+\.\d+\.\d+$')][string]$Version,
    [switch]$Preview
)
$ErrorActionPreference = 'Stop'

$RepoRoot = Resolve-Path "$PSScriptRoot\..\.."
$File = Join-Path $RepoRoot 'Rclient\CHANGELOG.md'
$Header = "# Solar Client changelog"
$text = if (Test-Path $File) { [IO.File]::ReadAllText($File) } else { "$Header`n" }

function Get-Entries([string]$section) {
    @($section -split "`r?`n" | Where-Object { $_ -match '^\s*[-*] ' } | ForEach-Object { ($_ -replace '^\s*[-*] ', '').Trim() })
}

$existing = [regex]::Match($text, "(?ms)^## $([regex]::Escape($Version))\b.*?(?=^## |\z)")
if ($existing.Success) {
    Write-Host "CHANGELOG.md already has $Version, keeping it:"
    Write-Host $existing.Value.TrimEnd()
    return ((Get-Entries $existing.Value | ForEach-Object { "- $_" }) -join "`n")
}

# previous release = newest launcher-v* tag that is an ancestor of HEAD
$prev = (& git -C $RepoRoot describe --tags --abbrev=0 --match 'launcher-v*' HEAD 2>$null)
$range = if ($LASTEXITCODE -eq 0 -and $prev) { "$prev..HEAD" } else { 'HEAD' }
$subjects = @(& git -C $RepoRoot log $range --no-merges --format=%s)
if ($LASTEXITCODE) { throw "git log failed" }

$groups = [ordered]@{ 'New' = [Collections.Generic.List[string]]::new(); 'Improved' = [Collections.Generic.List[string]]::new(); 'Fixed' = [Collections.Generic.List[string]]::new() }
$skipScopes = 'website', 'site', 'server', 'release', 'docs', 'ci', 'build'
foreach ($s in $subjects) {
    $m = [regex]::Match($s, '^(?<type>[a-z]+)(\((?<scope>[^)]+)\))?!?:\s*(?<msg>.+)$')
    if (-not $m.Success) { continue }
    $type = $m.Groups['type'].Value; $scope = $m.Groups['scope'].Value.ToLower(); $msg = $m.Groups['msg'].Value.Trim()
    if ($skipScopes -contains $scope) { continue }
    $group = switch ($type) {
        'feat' { 'New' }
        'fix' { 'Fixed' }
        { $_ -in 'perf', 'style', 'ui', 'improve' } { 'Improved' }
        default { $null }
    }
    if (-not $group) { continue }
    $msg = $msg.Substring(0, 1).ToUpper() + $msg.Substring(1)
    if ($msg -notmatch '[.!?]$') { $msg += '.' }
    if (-not $groups[$group].Contains($msg)) { $groups[$group].Add($msg) }
}

$date = Get-Date -Format 'yyyy-MM-dd'
$lines = @("## $Version ($date)", "")
foreach ($g in $groups.Keys) {
    if ($groups[$g].Count -eq 0) { continue }
    $lines += "### $g"
    $lines += @($groups[$g] | ForEach-Object { "- $_" })
    $lines += ""
}
if ($lines.Count -le 2) { $lines += @("### Improved", "- Small fixes and improvements.", "") }
$section = ($lines -join "`n")

Write-Host "Changelog for $Version (from $range):"
Write-Host $section.TrimEnd()

if (-not $Preview) {
    $headerMatch = [regex]::Match($text, '(?m)^# .*\r?\n')
    if ($headerMatch.Success) {
        $at = $headerMatch.Index + $headerMatch.Length
        $new = $text.Substring(0, $at) + "`n" + $section + $text.Substring($at).TrimStart("`r", "`n").Insert(0, "`n")
    } else {
        $new = "$Header`n`n$section`n$text"
    }
    [IO.File]::WriteAllText($File, ($new -replace "`n{3,}", "`n`n"))
    Write-Host "Written to $File (edit it before releasing if you want different wording)"
}

return ((Get-Entries $section | ForEach-Object { "- $_" }) -join "`n")
