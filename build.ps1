# Build, align and sign APRS Mini without Gradle.
# Requires Android SDK platform 34 + build-tools 34/36 and JDK 21.
$ErrorActionPreference = 'Stop'

$RootReal = Split-Path -Parent $MyInvocation.MyCommand.Path
$BuildRoot = $RootReal
$TempRoot = $null

# aapt2's Windows build cannot open paths containing non-ASCII characters.
# Build inside an ASCII temporary directory and copy the result back.
if ($RootReal -match '[^\x00-\x7F]') {
    $TempRoot = Join-Path $env:TEMP ("aprs-mini-build-" + [guid]::NewGuid().ToString('N'))
    New-Item -ItemType Directory -Force -Path $TempRoot | Out-Null
    Copy-Item (Join-Path $RootReal 'app') $TempRoot -Recurse -Force
    $BuildRoot = $TempRoot
}

try {
    $Sdk = if ($env:ANDROID_SDK_ROOT) { $env:ANDROID_SDK_ROOT } elseif ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { 'E:\Android\sdk' }
    $BuildTools = Join-Path $Sdk 'build-tools\34.0.0'
    $D8Jar = Join-Path $Sdk 'build-tools\36.0.0\lib\d8.jar'
    $AndroidJar = Join-Path $Sdk 'platforms\android-34\android.jar'
    $JdkCandidates = @('C:\Program Files\Java\jdk-21', 'D:\tools\jdk-21-msft', $env:JAVA_HOME)
    $Jdk = $null
    foreach ($candidate in $JdkCandidates) {
        if ($candidate -and (Test-Path (Join-Path $candidate 'bin\javac.exe'))) {
            $Jdk = $candidate
            break
        }
    }
    if (-not $Jdk) { throw 'JDK 21 not found' }
    $Java = Join-Path $Jdk 'bin\java.exe'
    $Javac = Join-Path $Jdk 'bin\javac.exe'

    $App = Join-Path $BuildRoot 'app'
    $Build = Join-Path $BuildRoot 'build'
    $Gen = Join-Path $Build 'gen'
    $Classes = Join-Path $Build 'classes'
    $Dex = Join-Path $Build 'dex'
    $Res = Join-Path $Build 'res'
    $ApkUnsigned = Join-Path $Build 'aprs-mini-unsigned.apk'
    $ApkAligned = Join-Path $Build 'aprs-mini-aligned.apk'
    $ApkFinal = Join-Path $Build 'APRS-Mini-2.3.0.apk'
    $Dist = Join-Path $RootReal 'dist'
    $DistFinal = Join-Path $Dist 'APRS-Mini-2.3.0.apk'

    foreach ($path in @($BuildTools, $D8Jar, $AndroidJar, $Java, $Javac)) {
        if (-not (Test-Path $path)) { throw "Missing build dependency: $path" }
    }

    # Sign with this machine's key by default (keystore/aprsmini.jks, git-ignored);
    # the APRS_KEYSTORE* variables still override it.
    $Keystore = if ($env:APRS_KEYSTORE) { $env:APRS_KEYSTORE } else { Join-Path $RootReal 'keystore\aprsmini.jks' }
    if (-not (Test-Path $Keystore)) {
        throw "Set APRS_KEYSTORE to your JKS/P12 signing key before building (looked for $Keystore)."
    }
    $StorePassword = $env:APRS_KEYSTORE_PASSWORD
    if (-not $StorePassword) {
        $PassFile = Join-Path $RootReal 'keystore\storepass.txt'
        if (Test-Path $PassFile) { $StorePassword = (Get-Content $PassFile -Raw).Trim() }
    }
    if (-not $StorePassword) {
        throw 'Set APRS_KEYSTORE_PASSWORD (or create keystore\storepass.txt) before building.'
    }
    $env:APRS_KEYSTORE_PASSWORD = $StorePassword
    if (-not $env:APRS_KEY_PASSWORD) {
        $env:APRS_KEY_PASSWORD = $StorePassword
    }
    $KeyAlias = if ($env:APRS_KEY_ALIAS) { $env:APRS_KEY_ALIAS } else { 'aprsmini' }

    if (Test-Path $Build) { Remove-Item $Build -Recurse -Force }
    New-Item -ItemType Directory -Force -Path $Gen, $Classes, $Dex, $Res, $Dist | Out-Null

    & (Join-Path $BuildTools 'aapt2.exe') compile --dir (Join-Path $App 'src\main\res') -o (Join-Path $Res 'resources.zip')
    if ($LASTEXITCODE -ne 0) { throw 'aapt2 compile failed' }

    & (Join-Path $BuildTools 'aapt2.exe') link `
        -o $ApkUnsigned `
        -I $AndroidJar `
        --manifest (Join-Path $App 'src\main\AndroidManifest.xml') `
        -R (Join-Path $Res 'resources.zip') `
        --java $Gen `
        --auto-add-overlay `
        --min-sdk-version 23 `
        --target-sdk-version 34 `
        --version-code 11 `
        --version-name '2.3.0'
    if ($LASTEXITCODE -ne 0) { throw 'aapt2 link failed' }

    $Sources = @(Get-ChildItem (Join-Path $App 'src\main\java') -Recurse -Filter '*.java' | ForEach-Object { $_.FullName })
    $JavaSources = @(Get-ChildItem $Gen -Recurse -Filter '*.java' | ForEach-Object { $_.FullName })
    $JavacLog = Join-Path $Build 'javac.log'
    $previousErrorPreference = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    & $Javac -encoding UTF-8 --release 8 -nowarn -Xlint:none `
        -classpath $AndroidJar `
        -d $Classes ($Sources + $JavaSources) 2> $JavacLog
    $javacExit = $LASTEXITCODE
    $ErrorActionPreference = $previousErrorPreference
    if ($javacExit -ne 0) {
        if (Test-Path $JavacLog) { Get-Content $JavacLog | Write-Host }
        throw 'javac failed'
    }

    $ClassFiles = @(Get-ChildItem $Classes -Recurse -Filter '*.class' | ForEach-Object { $_.FullName })
    & $Java -cp $D8Jar com.android.tools.r8.D8 `
        --lib $AndroidJar --min-api 23 --output $Dex $ClassFiles
    if ($LASTEXITCODE -ne 0) { throw 'd8 failed' }

    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $zip = [System.IO.Compression.ZipFile]::Open($ApkUnsigned, 'Update')
    try {
        [System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile(
            $zip, (Join-Path $Dex 'classes.dex'), 'classes.dex') | Out-Null
        $Assets = Join-Path $App 'src\main\assets'
        if (Test-Path $Assets) {
            Get-ChildItem $Assets -Recurse -File | ForEach-Object {
                $relative = $_.FullName.Substring($Assets.Length + 1).Replace('\', '/')
                [System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile(
                    $zip, $_.FullName, ('assets/' + $relative)) | Out-Null
            }
        }
    } finally {
        $zip.Dispose()
    }

    & (Join-Path $BuildTools 'zipalign.exe') -f 4 $ApkUnsigned $ApkAligned
    if ($LASTEXITCODE -ne 0) { throw 'zipalign failed' }

    & (Join-Path $BuildTools 'apksigner.bat') sign `
        --ks $Keystore --ks-key-alias $KeyAlias `
        --ks-pass env:APRS_KEYSTORE_PASSWORD --key-pass env:APRS_KEY_PASSWORD `
        --min-sdk-version 23 `
        --out $ApkFinal $ApkAligned
    if ($LASTEXITCODE -ne 0) { throw 'apksigner failed' }

    & (Join-Path $BuildTools 'apksigner.bat') verify --verbose $ApkFinal
    if ($LASTEXITCODE -ne 0) { throw 'apksigner verify failed' }

    # Every build must carry the canonical release certificate, otherwise future
    # updates cannot be installed over the existing app. Override only on purpose:
    #   $env:APRS_EXPECTED_CERT_SHA256 = '<new fingerprint>'
    $ExpectedCert = if ($env:APRS_EXPECTED_CERT_SHA256) {
        $env:APRS_EXPECTED_CERT_SHA256.ToLowerInvariant() -replace ':', ''
    } else {
        'c1f6cc4a60b3a1d1f8fc154596f28da8e4aebd2feea06defc4fa21f0ce5d945c'
    }
    # Windows PowerShell 5.1 turns native stderr into a terminating error while
    # $ErrorActionPreference is Stop, and apksigner on JDK 24+ warns on stderr
    # about restricted native methods. Relax the preference for this one call so
    # the check works on both 5.1 and pwsh 7.
    $certPreference = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    $CertText = & (Join-Path $BuildTools 'apksigner.bat') verify --print-certs $ApkFinal 2>&1 | Out-String
    $ErrorActionPreference = $certPreference
    $CertMatch = [regex]::Match($CertText, 'SHA-256 digest:\s*([0-9a-fA-F]+)')
    if (-not $CertMatch.Success -or $CertMatch.Groups[1].Value.ToLowerInvariant() -ne $ExpectedCert) {
        throw "APK certificate mismatch: expected $ExpectedCert, got $($CertMatch.Groups[1].Value)"
    }

    Copy-Item $ApkFinal $DistFinal -Force
    $size = (Get-Item $DistFinal).Length
    Write-Host "APK: $DistFinal ($([math]::Round($size / 1KB)) KB)"
} finally {
    if ($TempRoot -and (Test-Path $TempRoot)) {
        Remove-Item $TempRoot -Recurse -Force -ErrorAction SilentlyContinue
    }
}

