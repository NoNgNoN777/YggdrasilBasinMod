# Yggdrasil Basin

NeoForge mod for Minecraft 1.21.1 (NeoForge 21.1.268): sunken Overworld basins, each built around one giant world tree.

Design notes: [DESIGN-HANDOFF.md](DESIGN-HANDOFF.md)

## Build

```powershell
.\build.ps1            # needs D:/minecraft/Install with NeoForge 21.1.268 and a JDK 21+ (JAVA_HOME)
```

Output: `build/yggdrasil-basin-0.3.0.jar`

## In-game check

```powershell
New-Item -ItemType Directory -Force build/qa/game/mods | Out-Null
javac @build/qa.args
jar --create --file build/qa/game/mods/probe.jar -C build/qa/classes . -C build/qa/res .
# put build/yggdrasil-basin-0.3.0.jar in build/qa/game/mods (remove any 0.1.0 jar)
.\build\qa\launch.ps1
```

Look for `BASIN_QA` lines in `build/qa/game/client-test.log`. The old 0.1.0 run is kept as `build/qa/client-test-0.1.0.log`.

## Layout preview without the game

`tools/preview/forest/yggdrasil/Preview.java` renders top-down maps and checks water containment:

```bash
javac --release 21 -d out src/main/java/forest/yggdrasil/{Noise,Basin,BasinLayout,TreeShape,Terrain}.java tools/preview/forest/yggdrasil/Preview.java
java -cp out forest.yggdrasil.Preview 12345 render sheet     # contact sheet of the four archetypes
java -cp out forest.yggdrasil.Preview 12345 render 8 ocean   # eight basins over open sea
```
