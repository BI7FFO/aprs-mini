# Desktop round-trip test for the AFSK 1200 demodulator. Needs only a JDK.
# Compiles the four Android-free classes plus tools/AfskSelfTest.java and runs it.
$ErrorActionPreference = 'Stop'

$Root = Split-Path -Parent (Split-Path -Parent $MyInvocation.MyCommand.Path)
$Pkg = Join-Path $Root 'app\src\main\java\com\dsh\aprsmini'
$Out = Join-Path $env:TEMP ('aprs-mini-selftest-' + [guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Force -Path $Out | Out-Null

$Sources = @('Afsk1200.java', 'Ax25Codec.java', 'AprsPacket.java', 'AfskDemod.java') |
    ForEach-Object { Join-Path $Pkg $_ }
$Test = Join-Path $Root 'tools\AfskSelfTest.java'

try {
    & javac -encoding UTF-8 -nowarn -d $Out ($Sources + $Test)
    if ($LASTEXITCODE -ne 0) { throw 'javac failed' }
    & java -cp $Out AfskSelfTest
    if ($LASTEXITCODE -ne 0) { throw 'self test failed' }
} finally {
    Remove-Item $Out -Recurse -Force -ErrorAction SilentlyContinue
}
