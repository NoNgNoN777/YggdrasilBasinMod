param(
    [string]$Install = 'D:/minecraft/Install',
    [string]$JdkBin = $(if ($env:JAVA_HOME) { "$env:JAVA_HOME/bin" } else { '' }),
    [switch]$Generate,
    [switch]$PlannerOnly,
    [string]$JarPath = 'release/yggdrasil-basin-0.9.6.jar'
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

    # Layer 2: Minecraft 1.21.1 + NeoForge 21.1.268 integration baseline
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
    $cp = ($classpath -join ';').Replace('\','/')
    $extra = Join-Path $Install 'libraries/net/minecraft/client/1.21.1-20240808.144430/client-1.21.1-20240808.144430-extra.jar'
    if (-not (Test-Path -LiteralPath $extra)) { throw "Missing vanilla data: $extra" }

    $modOut = 'build/baseline-mod-classes'
    if (Test-Path $modOut) { Remove-Item $modOut -Recurse -Force }
    New-Item -ItemType Directory -Force $modOut | Out-Null
    $sources = (Get-ChildItem src/main/java -Recurse -Filter '*.java').FullName
    $argsFile = @('--release','21','-encoding','UTF-8','-proc:none','-classpath',('"' + $cp + '"'),'-d',$modOut) +
        ($sources | ForEach-Object { '"' + $_.Replace('\','/') + '"' })
    $argsPath = Join-Path $repo 'build/baseline-mod-javac.args'
    [IO.File]::WriteAllLines($argsPath, $argsFile, [Text.UTF8Encoding]::new($false))
    & $javac "@$argsPath"
    if ($LASTEXITCODE) { throw 'Mod compilation for Layer 2 baseline failed' }

    $intOut = New-Item -ItemType Directory -Force build/baseline-integration
    & $javac --release 21 -proc:none -encoding UTF-8 -cp "$cp;$modOut" -d $intOut `
        tools/preview/forest/yggdrasil/Preview.java `
        tools/baseline/IntegrationBaselineCheck.java
    if ($LASTEXITCODE) { throw 'Layer 2 (integration) baseline compilation failed' }

    $intFixture = 'tools/baseline/integration-1.21.1-0.9.6.txt'
    $extraArgs = @()
    if ($JarPath -and (Test-Path -LiteralPath $JarPath)) {
        $extraArgs += @('--jar', $JarPath)
    }
    & $java -Xmx3G -cp "$intOut;$modOut;src/main/resources;$cp;$extra" `
        forest.yggdrasil.IntegrationBaselineCheck $mode $intFixture $repo @extraArgs
    if ($LASTEXITCODE) { throw 'Layer 2 (integration) baseline check failed' }
} finally {
    Pop-Location
}
