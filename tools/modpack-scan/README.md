# Modpack Scanner (`tools/modpack-scan`)

Read-only Python scripts for checking compatibility between **Yggdrasil Basin** and any Minecraft modpack instance folder (without decompiling Minecraft or mod JARs).

> **Note:** Never commit third-party mod JARs or scan output JSONs into this repository.

## Scripts

| Script | Purpose | Usage |
| --- | --- | --- |
| `scan.py` | Scans all JARs (including nested JARs) in an instance folder for mixins touching Yggdrasil Basin's target classes/methods (both Mojang and Intermediary names) and reports the mixin annotation (`@Redirect`, `@Inject`, `@WrapOperation`, etc.). | `python -I tools/modpack-scan/scan.py "<instance-path>"` |
| `strs.py` | Prints readable constant-pool strings from a class inside a JAR to inspect target descriptors and whether a mixin calls through to the original method. | `python -I tools/modpack-scan/strs.py <jar> <class-name>` |
| `biomes.py` | Reads biome definitions and biome/structure tags from all JARs in an instance and compares Yggdrasil's path-name water heuristic against the 1.2 biome-tag rules. | `python -I tools/modpack-scan/biomes.py "<instance-path>"` |
