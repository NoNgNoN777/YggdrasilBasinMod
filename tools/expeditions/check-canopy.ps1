param([string]$Install='D:/minecraft/Install',[string]$JdkBin="$env:JAVA_HOME/bin",[switch]$Wide,[string]$Rules='')
$ErrorActionPreference='Stop'
Push-Location (Join-Path $PSScriptRoot '../..')
try {
    & ./build.ps1 -Install $Install -JdkBin $JdkBin
    $lines=Get-Content build/javac.args
    $cp=$lines[[Array]::IndexOf($lines,'-classpath')+1].Trim('"')
    $extra="$Install/libraries/net/minecraft/client/1.21.1-20240808.144430/client-1.21.1-20240808.144430-extra.jar"
    $out=New-Item -Force -ItemType Directory build/canopy-survey
    & "$JdkBin/javac.exe" --release 21 -proc:none -cp "build/classes;$cp" -d $out tools/expeditions/CanopySurvey.java tools/preview/forest/yggdrasil/Preview.java
    if ($LASTEXITCODE) { throw 'Canopy survey compilation failed' }
    & "$JdkBin/java.exe" -Xmx2G $(if ($Rules) { "-Dyggdrasil.rules=$Rules" }) -cp "$out;build/classes;$cp;$extra" forest.yggdrasil.CanopySurvey @(if ($Wide) { 'wide' })
    if ($LASTEXITCODE) { throw 'Canopy survey failed' }
} finally { Pop-Location }
