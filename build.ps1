param([string]$Install = 'D:/minecraft/Install', [string]$JdkBin = "$env:JAVA_HOME/bin")
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
$version = '21.1.268'
$libs = "$Install/libraries"
$classpath = @(
    "$libs/net/neoforged/neoforge/$version/neoforge-$version-client.jar"
    "$libs/net/neoforged/neoforge/$version/neoforge-$version-universal.jar"
    "$libs/net/minecraft/client/1.21.1-20240808.144430/client-1.21.1-20240808.144430-srg.jar"
)
foreach ($profile in @("neoforge-$version",'1.21.1')) {
    $manifest = Get-Content "$Install/versions/$profile/$profile.json" -Raw | ConvertFrom-Json
    foreach ($lib in $manifest.libraries) {
        $path = $lib.downloads.artifact.path
        if ($path -and (Test-Path "$libs/$path")) { $classpath += "$libs/$path" }
    }
}
# Start clean so classes of removed sources (0.1.0 had SurfaceMixin) do not end up in the jar.
if (Test-Path build/classes) { Remove-Item build/classes -Recurse -Force }
New-Item -ItemType Directory -Force build/classes | Out-Null
$sources = (Get-ChildItem src/main/java -Recurse -Filter '*.java').FullName
$argsFile = @('--release','21','-encoding','UTF-8','-proc:none','-classpath',('"' + ($classpath -join ';') + '"'),'-d','build/classes') + ($sources | ForEach-Object { '"' + $_ + '"' })
$argsFile.Replace('\','/') | Set-Content build/javac.args -Encoding utf8NoBOM
& "$JdkBin/javac.exe" '@build/javac.args'
if ($LASTEXITCODE) { throw 'Compilation failed' }
& "$JdkBin/jar.exe" --create --file build/yggdrasil-basin-0.2.0.jar -C build/classes . -C src/main/resources .
if ($LASTEXITCODE) { throw 'Packaging failed' }
