param([string]$JdkBin = "$env:JAVA_HOME/bin")
$ErrorActionPreference = 'Stop'
Push-Location (Join-Path $PSScriptRoot '../..')
try {
    $out = New-Item -ItemType Directory -Force build/expeditions-baseline
    $sources = 'Noise','Basin','BasinLayout','TreeShape','Terrain','VillageSite','OldLandingPlan','RootLightPaths' |
        ForEach-Object { "src/main/java/forest/yggdrasil/$_.java" }
    & "$JdkBin/javac.exe" --release 21 -d $out @sources tools/preview/forest/yggdrasil/Preview.java tools/expeditions/RouteSurvey.java
    if ($LASTEXITCODE) { throw 'Compilation failed' }
    & "$JdkBin/java.exe" -Xmx1g -cp $out forest.yggdrasil.RouteSurvey "$out/sample.txt" "$out/current.csv"
    if ($LASTEXITCODE) { throw 'Survey failed' }
    $diff = Compare-Object (Get-Content tools/expeditions/baseline-0.8.2.csv) (Get-Content "$out/current.csv")
    if ($diff) {
        $diff | Format-Table -Wrap
        throw 'Basin records differ from 0.8.2'
    }
    Write-Host 'All 100 basin records match 0.8.2.'
} finally {
    Pop-Location
}
