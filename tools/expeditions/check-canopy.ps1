param(
    [string]$JdkBin = $(if ($env:JAVA_HOME) { "$env:JAVA_HOME/bin" } else { '' }),
    [switch]$Wide,
    [string]$Rules = ''
)
$ErrorActionPreference = 'Stop'
Push-Location (Join-Path $PSScriptRoot '../..')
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
    & ./gradlew.bat classes writeClasspath --no-daemon
    if ($LASTEXITCODE) { throw 'Gradle compilation failed' }

    $cp = (Get-Content build/gradle-runtime-classpath.txt -Raw).Trim()
    $modClasses = 'build/classes/java/main;build/resources/main'
    $out = New-Item -Force -ItemType Directory build/canopy-survey
    & (Join-Path $JdkBin 'javac.exe') --release 21 -proc:none -encoding UTF-8 -cp "$modClasses;$cp" -d $out `
        tools/expeditions/CanopySurvey.java tools/preview/forest/yggdrasil/Preview.java
    if ($LASTEXITCODE) { throw 'Canopy survey compilation failed' }

    $jvmArgs = @('-Xmx2G')
    if ($Rules) { $jvmArgs += "-Dyggdrasil.rules=$Rules" }
    $appArgs = @()
    if ($Wide) { $appArgs += 'wide' }
    & (Join-Path $JdkBin 'java.exe') @jvmArgs -cp "$out;$modClasses;$cp" forest.yggdrasil.CanopySurvey @appArgs
    if ($LASTEXITCODE) { throw 'Canopy survey failed' }
} finally {
    Pop-Location
}
