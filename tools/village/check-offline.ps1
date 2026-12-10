param(
    [string]$JdkBin = $(if ($env:JAVA_HOME) { "$env:JAVA_HOME/bin" } else { '' }),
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
    # Compile only. Never run launch.ps1, Probe, a game client or a server.
    & ./gradlew.bat classes writeClasspath --no-daemon
    if ($LASTEXITCODE) { throw 'Gradle compilation failed' }

    $cp = (Get-Content build/gradle-runtime-classpath.txt -Raw).Trim()
    $modClasses = 'build/classes/java/main;build/resources/main'
    New-Item -ItemType Directory -Force build/offline-review | Out-Null
    & (Join-Path $JdkBin 'javac.exe') --release 21 -proc:none -encoding UTF-8 -cp "$modClasses;$cp" -d build/offline-review `
        tools/village/forest/yggdrasil/VillageDataCheck.java tools/expeditions/LandingSurvey.java
    if ($LASTEXITCODE) { throw 'Offline checker compilation failed' }

    $count = if ($Radius -gt 0) { "rate:$Radius" } else { "$Villages" }
    foreach ($seed in $Seeds) {
        $jvmArgs = @('-Xmx3G')
        if ($Rules) { $jvmArgs += "-Dyggdrasil.rules=$Rules" }
        & (Join-Path $JdkBin 'java.exe') @jvmArgs -cp "build/offline-review;$modClasses;$cp" `
            forest.yggdrasil.VillageDataCheck "$seed" $count $repo *> "build/offline-review/seed-$seed.log"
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
