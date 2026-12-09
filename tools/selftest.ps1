# Desktop tests for the Android-free logic: AFSK round trip, EGM96 grid and the
# altitude filter. Needs only a JDK (21 recommended).
$ErrorActionPreference = 'Stop'

$Root = Split-Path -Parent (Split-Path -Parent $MyInvocation.MyCommand.Path)
$Pkg = Join-Path $Root 'app\src\main\java\com\dsh\aprsmini'
$Out = Join-Path $env:TEMP ('aprs-mini-selftest-' + [guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Force -Path $Out | Out-Null

$Sources = @('Afsk1200.java', 'Ax25Codec.java', 'AprsPacket.java', 'AfskDemod.java',
             'Egm96Grid.java', 'AltitudeFilter.java') |
    ForEach-Object { Join-Path $Pkg $_ }
$Tests = @('AfskSelfTest.java', 'Egm96SelfTest.java', 'AltitudeFilterSelfTest.java',
           'AfrsSelfTest.java') |
    ForEach-Object { Join-Path $Root ('tools\' + $_) }
$Grid = Join-Path $Root 'app\src\main\assets\egm96_1deg.bin'

# Prefer JAVA_HOME's tools so an older ``java`` earlier on PATH cannot shadow JDK 21.
$Javac = 'javac'
$Java = 'java'
if ($env:JAVA_HOME -and (Test-Path (Join-Path $env:JAVA_HOME 'bin\javac.exe'))) {
    $Javac = Join-Path $env:JAVA_HOME 'bin\javac.exe'
    $Java = Join-Path $env:JAVA_HOME 'bin\java.exe'
}

try {
    & $Javac -encoding UTF-8 -nowarn -d $Out ($Sources + $Tests)
    if ($LASTEXITCODE -ne 0) { throw 'javac failed' }

    & $Java -cp $Out AfskSelfTest
    if ($LASTEXITCODE -ne 0) { throw 'AFSK self test failed' }

    & $Java -cp $Out Egm96SelfTest $Grid
    if ($LASTEXITCODE -ne 0) { throw 'EGM96 self test failed' }

    & $Java -cp $Out AltitudeFilterSelfTest
    if ($LASTEXITCODE -ne 0) { throw 'altitude filter self test failed' }

    & $Java -cp $Out AfrsSelfTest
    if ($LASTEXITCODE -ne 0) { throw 'AFRS self test failed' }
} finally {
    Remove-Item $Out -Recurse -Force -ErrorAction SilentlyContinue
}
