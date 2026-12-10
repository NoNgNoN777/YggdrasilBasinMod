param(
    [string]$JdkBin = $(if ($env:JAVA_HOME) { "$env:JAVA_HOME/bin" } else { '' }),
    [switch]$WithProbe
)
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot

if (-not $JdkBin -or -not (Test-Path (Join-Path $JdkBin 'javac.exe'))) {
    $cand = Get-ChildItem (Join-Path $HOME '.jdks') -Directory -Filter 'jdk-21*' -ErrorAction SilentlyContinue |
        Sort-Object Name -Descending | Select-Object -First 1
    if ($cand -and (Test-Path (Join-Path $cand.FullName 'bin/javac.exe'))) {
        $JdkBin = Join-Path $cand.FullName 'bin'
    } else {
        throw 'JDK 21 not found. Pass -JdkBin path/to/jdk-21/bin or set JAVA_HOME.'
    }
}
$env:JAVA_HOME = (Split-Path -Parent (Resolve-Path $JdkBin).Path)

& ./gradlew.bat build verifyModJar writeClasspath --no-daemon
if ($LASTEXITCODE) { throw 'Gradle build failed' }

$props = @{}
foreach ($line in Get-Content gradle.properties) {
    if ($line -match '^\s*([^#=]+?)\s*=\s*(.+?)\s*$') { $props[$matches[1]] = $matches[2] }
}
$archiveName = "$($props['mod_archive_name'])-$($props['mod_version']).jar"
$builtJar = Join-Path 'build/libs' $archiveName
if (-not (Test-Path -LiteralPath $builtJar)) { throw "Expected JAR not found: $builtJar" }
Copy-Item -LiteralPath $builtJar -Destination (Join-Path 'build' $archiveName) -Force
Write-Host "Built mod JAR: $builtJar (copied to build/$archiveName)"

if ($WithProbe) {
    $cp = (Get-Content build/gradle-compile-classpath.txt -Raw).Trim()
    $qaClasses = New-Item -ItemType Directory -Force build/qa/classes
    $mods = New-Item -ItemType Directory -Force build/qa/game/mods
    $modJar = (Resolve-Path $builtJar).Path
    $probeArgs = @('--release','21','-encoding','UTF-8','-proc:none','-classpath',
        ('"' + (($cp + ';' + $modJar).Replace('\','/')) + '"'),'-d','build/qa/classes','tools/qa/Probe.java')
    $argsPath = Join-Path $PSScriptRoot 'build/qa/javac.args'
    [IO.File]::WriteAllLines($argsPath, $probeArgs, [Text.UTF8Encoding]::new($false))
    & (Join-Path $JdkBin 'javac.exe') "@$argsPath"
    if ($LASTEXITCODE) { throw 'Probe compilation failed' }
    & (Join-Path $JdkBin 'jar.exe') --create --file "$($mods.FullName)/probe.jar" -C $qaClasses.FullName . -C tools/qa/res .
    if ($LASTEXITCODE) { throw 'Probe packaging failed' }
    Copy-Item -LiteralPath $modJar -Destination $mods.FullName -Force
}
