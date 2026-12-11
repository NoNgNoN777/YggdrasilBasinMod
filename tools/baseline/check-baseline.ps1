param(
    [string]$JdkBin = $(if ($env:JAVA_HOME) { "$env:JAVA_HOME/bin" } else { '' }),
    [switch]$Generate,
    [switch]$PlannerOnly,
    [string]$JarPath = ''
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
    $javac = Join-Path $JdkBin 'javac.exe'
    $java  = Join-Path $JdkBin 'java.exe'
    $mode  = if ($Generate) { '--generate' } else { '--verify' }

    # Layer 1: Pure planner baseline (zero Minecraft/NeoForge dependencies)
    $plannerOut = New-Item -ItemType Directory -Force build/baseline-planner
    $plannerSources = @(
        'Noise','Basin','BasinLayout','TreeShape','Terrain','RootLightPaths','VillageSite','OldLandingPlan'
    ) | ForEach-Object { "src/main/java/forest/yggdrasil/$_.java" }
    & $javac --release 21 -encoding UTF-8 -d $plannerOut @plannerSources `
        tools/preview/forest/yggdrasil/Preview.java `
        tools/baseline/PlannerBaselineCheck.java
    if ($LASTEXITCODE) { throw 'Layer 1 (planner) baseline compilation failed' }

    $plannerFixture = 'tools/baseline/planner-0.9.6.txt'
    & $java -Xmx2G -cp $plannerOut forest.yggdrasil.PlannerBaselineCheck $mode $plannerFixture
    if ($LASTEXITCODE) { throw 'Layer 1 (planner) baseline check failed' }

    if ($PlannerOnly) { return }

    # Layer 2: Minecraft 1.21.1 + NeoForge integration baseline (via Gradle classpath — no D:/minecraft needed)
    if (-not $Generate -and -not $JarPath) {
        & ./gradlew.bat checkIntegrationBaseline --no-daemon
        if ($LASTEXITCODE) { throw 'Layer 2 (integration) baseline check failed' }
        return
    }

    & ./gradlew.bat jar writeClasspath --no-daemon
    if ($LASTEXITCODE) { throw 'Gradle build failed' }
    $cp = (Get-Content build/gradle-runtime-classpath.txt -Raw).Trim()
    $modClasses = 'build/classes/java/main;build/resources/main'

    $intOut = New-Item -ItemType Directory -Force build/baseline-integration
    & $javac --release 21 -proc:none -encoding UTF-8 -cp "$modClasses;$cp" -d $intOut `
        tools/preview/forest/yggdrasil/Preview.java `
        tools/baseline/IntegrationBaselineCheck.java
    if ($LASTEXITCODE) { throw 'Layer 2 (integration) baseline compilation failed' }

    $intFixture = 'tools/baseline/integration-1.21.1-0.9.6.txt'
    $extraArgs = @()
    if ($JarPath -and (Test-Path -LiteralPath $JarPath)) {
        $extraArgs += @('--jar', $JarPath)
    }
    & $java -Xmx3G -cp "$intOut;$modClasses;$cp" `
        forest.yggdrasil.IntegrationBaselineCheck $mode $intFixture $repo @extraArgs
    if ($LASTEXITCODE) { throw 'Layer 2 (integration) baseline check failed' }
} finally {
    Pop-Location
}
