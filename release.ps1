param([switch]$Offline, [switch]$Init, [switch]$ShowPassword, [switch]$CloudPreview, [switch]$GitHubRelease)
$ErrorActionPreference = 'Stop'
Set-Location -LiteralPath $PSScriptRoot
$folder = Join-Path $PSScriptRoot '.signing'
$key = Join-Path $folder 'pomnyu.p12'
$vault = Join-Path $folder 'password.dpapi'
$jdk = if ($env:JAVA_HOME) { $env:JAVA_HOME } else { 'C:\Program Files\Android\Android Studio\jbr' }
if ($Init) {
    if ((Test-Path -LiteralPath $key) -or (Test-Path -LiteralPath $vault)) { throw "Signing material already exists. Never regenerate it for updates." }
    New-Item -ItemType Directory -Force -Path $folder | Out-Null
    $bytes = [Security.Cryptography.RandomNumberGenerator]::GetBytes(36)
    $protected = ConvertTo-SecureString ([Convert]::ToBase64String($bytes)) -AsPlainText -Force
    $protected | ConvertFrom-SecureString | Set-Content -LiteralPath $vault -NoNewline
}
if (!(Test-Path -LiteralPath $vault)) { throw 'Restore the key and password first.' }
$secret = Get-Content -Raw -LiteralPath $vault | ConvertTo-SecureString
$credential = [PSCredential]::new('pomnyu',$secret)
if ($ShowPassword) {
    Write-Host $credential.GetNetworkCredential().Password
    return
}
try {
    $env:POMNYU_STORE_PASSWORD = $credential.GetNetworkCredential().Password
    if ($Init) {
        & "$jdk\bin\keytool.exe" -genkeypair -storetype PKCS12 -keystore $key -storepass:env POMNYU_STORE_PASSWORD -alias pomnyu -keyalg RSA -keysize 4096 -sigalg SHA256withRSA -validity 15000 -dname 'CN=Pomnyu Release, O=Pomnyu'
        if ($LASTEXITCODE -ne 0) { throw 'Signing key creation failed.' }
    }
    if (!(Test-Path -LiteralPath $key)) { throw 'Missing release key.' }
    $options = @('build.py','--rustore')
    if ($GitHubRelease) { $options += '--github-release' }
    if ($CloudPreview) { $options += '--cloud-preview' }
    if ($Offline) { $options += '--offline' }
    & python @options
    if ($LASTEXITCODE -ne 0) { throw 'Release build failed.' }
} finally {
    Remove-Item -LiteralPath Env:POMNYU_STORE_PASSWORD -ErrorAction SilentlyContinue
}
