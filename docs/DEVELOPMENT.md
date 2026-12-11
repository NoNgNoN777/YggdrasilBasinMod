# Build and verification

Run commands from the repository root with JDK 21. The build uses the pinned Gradle Wrapper (`9.2.1`) and NeoForge ModDevGradle (`2.0.150`) for Minecraft `1.21.1` + NeoForge `21.1.268`; no local `D:/minecraft` installation is required for building or offline verification.

Version metadata (`mod_version=0.9.6`) is defined in `gradle.properties` and expands into both `META-INF/neoforge.mods.toml` and `forest.yggdrasil.ModVersion`.

## Build and verify with Gradle

Windows (PowerShell or CMD):

```powershell
./gradlew.bat build verifyModJar --no-daemon
./gradlew.bat checkPlannerBaseline checkBoatPassage checkIntegrationBaseline checkCanopy checkOfflineVillage --no-daemon
python tools/village/test_templates.py
```

Linux / macOS:

```bash
./gradlew build verifyModJar --no-daemon
./gradlew checkPlannerBaseline checkBoatPassage checkIntegrationBaseline checkCanopy checkOfflineVillage --no-daemon
python3 tools/village/test_templates.py
```

Build output: `build/libs/yggdrasil-basin-0.9.6.jar` (reproducible archive order and timestamps; `verifyModJar` audits entries to block Probe/test/log/save/library/secret files).

## PowerShell wrapper scripts

`build.ps1` and the offline QA scripts wrap the Gradle build and resolved classpath (compatible with Windows PowerShell 5.1 and PowerShell 7):

```powershell
./build.ps1
./tools/baseline/check-baseline.ps1
./tools/expeditions/check-canopy.ps1 -Rules 0.9.4
./tools/village/check-offline.ps1 -Rules 0.9.4
```

Offline logs are written to `build/offline-review/`. Python 3 template checks (`tools/village/test_templates.py`) require no third-party packages.

## Preview without Minecraft

Bash with JDK 21:

```bash
mkdir -p build/preview-classes
javac --release 21 -encoding UTF-8 -d build/preview-classes src/main/java/forest/yggdrasil/{Noise,Basin,BasinLayout,TreeShape,Terrain,RootLightPaths,VillageSite,OldLandingPlan}.java tools/preview/forest/yggdrasil/Preview.java
java -Xmx2g -cp build/preview-classes forest.yggdrasil.Preview 12345 build/preview stats
```

The tracked `.github/workflows/basin-preview.yml` workflow checks three simulated-biome seeds and boat passage. The full NeoForge build + JAR audit + baseline CI workflow template is staged at `docs/ci/mod-build.yml` and must be moved to `.github/workflows/mod-build.yml` with a GitHub account/token that has the `workflow` scope to activate clean CI on GitHub Actions.

## Manual game QA (only when the owner requests it)

```powershell
./build.ps1 -WithProbe
# Keep one Yggdrasil mod version in build/qa/game/mods.
./tools/qa/launch.ps1
```

The second command starts Minecraft and the Probe; do not run it as part of offline verification. QA source lives in `tools/qa/`; the generated game instance stays in ignored `build/qa/game/`. See [test handoff](TESTING.md).

## Release maintenance

Keep only the intended upload JAR in `release/`. After an authorized code release, build it, update `release/SHA256SUMS.txt`, the checksum in [TESTING.md](TESTING.md), and [changelog](../CHANGELOG.md). Verify metadata/version and review the diff before committing. Do not upload a source ZIP, QA probe, launcher, libraries or world saves as the mod file.
