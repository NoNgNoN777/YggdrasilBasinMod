param(
    [string]$Install = 'D:/minecraft/Install',
    [string]$JdkBin = "$env:JAVA_HOME/bin",
    [long[]]$Seeds = @(12345, 42, 103),
    [ValidateRange(1, 10000)][int]$Villages = 10,
    [ValidateRange(0, 7)][int]$Radius = 0,
    # '0.9.4' plans towns with the 0.9.4 rules (sizes, bays, abandoned landings); empty keeps the 0.8.x rules.
    [string]$Rules = ''
)
$ErrorActionPreference = 'Stop'
$repo = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '../..'))
Push-Location $repo
try {
    # Compile only. Never run launch.ps1, Probe, a game client or a server.
    & ./build.ps1 -Install $Install -JdkBin $JdkBin
    $argsLines = Get-Content build/javac.args
    $cpIndex = [Array]::IndexOf($argsLines, '-classpath')
    if ($cpIndex -lt 0) { throw 'Build classpath not found' }
    $cp = $argsLines[$cpIndex + 1].Trim('"')
    $extra = Join-Path $Install 'libraries/net/minecraft/client/1.21.1-20240808.144430/client-1.21.1-20240808.144430-extra.jar'
    if (-not (Test-Path -LiteralPath $extra)) { throw "Missing vanilla data: $extra" }
    New-Item -ItemType Directory -Force build/offline-review | Out-Null
    & "$JdkBin/javac.exe" --release 21 -proc:none -encoding UTF-8 -cp "$cp;build/classes" -d build/offline-review tools/village/forest/yggdrasil/VillageDataCheck.java tools/expeditions/LandingSurvey.java
    if ($LASTEXITCODE) { throw 'Offline checker compilation failed' }
    $count = if ($Radius -gt 0) { "rate:$Radius" } else { "$Villages" }
    foreach ($seed in $Seeds) {
        & "$JdkBin/java.exe" -Xmx3G $(if ($Rules) { "-Dyggdrasil.rules=$Rules" }) -cp "build/offline-review;build/classes;src/main/resources;$cp;$extra" forest.yggdrasil.VillageDataCheck "$seed" $count $repo *> "build/offline-review/seed-$seed.log"
        $code = $LASTEXITCODE
        if ($Radius -gt 0 -and $code -eq 0) {
            Get-Content "build/offline-review/seed-$seed.log" | Select-String -Pattern '^(SCAN |LANDINGS |RATE |DETAIL |CHECK OK$)' | ForEach-Object { $_.Line }
        } else {
            Get-Content "build/offline-review/seed-$seed.log" -Tail 5
        }
        if ($code) { throw "Offline check failed for seed $seed; see build/offline-review/seed-$seed.log" }
    }
} finally {
    Pop-Location
}
