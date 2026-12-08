# Build and verification

Branch 0.9.x: [implementation plan, current status and next task](HANDOFF-0.9.md).

Run commands from the repository root with PowerShell 7 and JDK 21. The build currently uses a local Minecraft installation containing NeoForge 21.1.268; it is not a standalone Gradle build.

```powershell
./build.ps1 -Install 'D:/minecraft/Install' -JdkBin 'path/to/jdk-21/bin'
./tools/village/check-offline.ps1 -Install 'D:/minecraft/Install' -JdkBin 'path/to/jdk-21/bin'
python tools/village/test_templates.py
```

Build output: `build/yggdrasil-basin-0.9.3.jar`. Offline logs: `build/offline-review/`. Python 3 template checks need no third-party packages.

## Preview without Minecraft

Bash with JDK 21:

```bash
mkdir -p build/preview-classes
javac --release 21 -encoding UTF-8 -d build/preview-classes src/main/java/forest/yggdrasil/{Noise,Basin,BasinLayout,TreeShape,Terrain,RootLightPaths,VillageSite,OldLandingPlan}.java tools/preview/forest/yggdrasil/Preview.java
java -Xmx2g -cp build/preview-classes forest.yggdrasil.Preview 12345 build/preview stats
```

The GitHub Actions workflow checks three simulated-biome seeds. It does not build the NeoForge mod or test gameplay.

## Manual game QA (only when the owner requests it)

```powershell
./build.ps1 -WithProbe -JdkBin 'path/to/jdk-21/bin'
# Keep one Yggdrasil mod version in build/qa/game/mods.
./tools/qa/launch.ps1
```

The second command starts Minecraft and the Probe; do not run it as part of offline verification. QA source lives in `tools/qa/`; the generated game instance stays in ignored `build/qa/game/`. See [test handoff](TESTING.md).

## Release maintenance

Keep only the intended upload JAR in `release/`. After an authorized code release, build it, update `release/SHA256SUMS.txt`, the checksum in [TESTING.md](TESTING.md), and [changelog](../CHANGELOG.md). Verify metadata/version and review the diff before committing. Do not upload a source ZIP, QA probe, launcher, libraries or world saves as the mod file.
