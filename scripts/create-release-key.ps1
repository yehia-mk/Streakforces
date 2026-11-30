# Creates the app's release signing key (once, ever).
#
# Every release (GitHub and Google Play) must be signed with this same key, or phones can't update
# the app without uninstalling it. You choose the password; it is only stored in
# keystore.properties on this computer. Both files are git-ignored and never published.
#
# Run from the project folder:  powershell -ExecutionPolicy Bypass -File scripts\create-release-key.ps1

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
$keyFile = Join-Path $root "streakforces-release.jks"
$propsFile = Join-Path $root "keystore.properties"

if ((Test-Path $keyFile) -or (Test-Path $propsFile)) {
    Write-Host "A release key already exists ($keyFile / $propsFile). Nothing was changed." -ForegroundColor Yellow
    exit 1
}

$keytool = "C:\Program Files\Android\Android Studio\jbr\bin\keytool.exe"
if ($env:JAVA_HOME -and (Test-Path (Join-Path $env:JAVA_HOME "bin\keytool.exe"))) {
    $keytool = Join-Path $env:JAVA_HOME "bin\keytool.exe"
}
if (-not (Test-Path $keytool)) { throw "keytool not found. Is Android Studio installed?" }

function Read-Secret([string]$prompt) {
    $secure = Read-Host $prompt -AsSecureString
    $bstr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
    try { return [Runtime.InteropServices.Marshal]::PtrToStringBSTR($bstr) }
    finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr) }
}

Write-Host ""
Write-Host "Choose a password for the Streakforces release key."
Write-Host "At least 8 characters; letters, digits and ordinary symbols only (no accents or emoji)."
while ($true) {
    $password = Read-Secret "Password"
    if ($password.Length -lt 8) { Write-Host "Too short, use at least 8 characters." -ForegroundColor Yellow; continue }
    if ($password -match '[^\x21-\x7E]') { Write-Host "Use only letters, digits and symbols (no spaces, accents or emoji)." -ForegroundColor Yellow; continue }
    $again = Read-Secret "Type it again"
    if ($password -ne $again) { Write-Host "The two didn't match, try again." -ForegroundColor Yellow; continue }
    break
}

# The password goes to keytool through an environment variable, not the command line.
$env:STREAKFORCES_KEY_PASSWORD = $password
try {
    & $keytool -genkeypair -keystore $keyFile -storetype PKCS12 -alias streakforces `
        -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=Streakforces" `
        -storepass:env STREAKFORCES_KEY_PASSWORD -keypass:env STREAKFORCES_KEY_PASSWORD
    if ($LASTEXITCODE -ne 0) { throw "keytool failed (exit code $LASTEXITCODE)." }
} finally {
    Remove-Item Env:STREAKFORCES_KEY_PASSWORD -ErrorAction SilentlyContinue
}

# Java .properties files treat backslashes as escapes.
$escaped = $password.Replace('\', '\\')
$props = "storeFile=streakforces-release.jks`r`nstorePassword=$escaped`r`nkeyAlias=streakforces`r`nkeyPassword=$escaped`r`n"
[IO.File]::WriteAllText($propsFile, $props, [Text.Encoding]::ASCII)

Write-Host ""
Write-Host "Done. Your release key is ready:" -ForegroundColor Green
Write-Host "  $keyFile"
Write-Host "  $propsFile"
Write-Host ""
Write-Host "IMPORTANT: copy BOTH files somewhere safe now (a USB stick, a password manager, a private cloud folder)." -ForegroundColor Yellow
Write-Host "If they are lost, no update can ever be installed over this release. Never share them."
