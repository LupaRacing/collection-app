# Compile l'APK release et le publie sur GitHub : l'appli le propose a l'ouverture sur chaque telephone.
# 1. Augmenter versionCode (+1) et versionName dans app/build.gradle.kts
# 2. .\tools\release.ps1 "Ce qui change dans cette version"
param([string]$Notes = "")
$ErrorActionPreference = 'Stop'
Set-Location (Join-Path $PSScriptRoot '..')

$gradle = Get-Content app\build.gradle.kts -Raw
$code = [regex]::Match($gradle, 'versionCode\s*=\s*(\d+)').Groups[1].Value
$name = [regex]::Match($gradle, 'versionName\s*=\s*"([^"]+)"').Groups[1].Value
if (-not $code -or -not $name) { throw "versionCode / versionName introuvables dans app/build.gradle.kts" }

.\gradlew.bat assembleRelease
if ($LASTEXITCODE) { throw "Echec de la compilation" }

# Nom fixe : l'appli prend le premier .apk de la release.
$apk = Join-Path $env:TEMP 'collection.apk'
Copy-Item app\build\outputs\apk\release\app-release.apk $apk -Force

gh release create "v$code" $apk --repo LupaRacing/collection-app-releases --title $name --notes $Notes --latest
if ($LASTEXITCODE) { throw "Echec de la publication (la version v$code existe deja ? augmenter versionCode)" }
Write-Host "Version $name (v$code) publiee."
