# Yggdrasil Basin 0.9.6 Baseline Report (Task A)

Baseline captured before build-system migration (Task B) and multi-version/multi-loader refactoring (Tasks C–F). No worldgen or gameplay code under `src/main/java` was modified to produce this baseline.

## 1. Reference Environment and Artifact

| Field | Value |
|---|---|
| Base commit | `e254fc6` (`main` — 0.9.6 Rootbank Expeditions) |
| Mod version | `0.9.6` (`Yggdrasil.VERSION` and `META-INF/neoforge.mods.toml`) |
| Target platform | Minecraft `1.21.1` + NeoForge `21.1.268` |
| JDK used for capture | Eclipse Temurin `21.0.13.1+2` |
| Reference JAR | `release/yggdrasil-basin-0.9.6.jar` |
| Reference JAR SHA-256 | `d962cf9c2a3b3566993c459441e3eaf5544d105b444517caa1dbef6c3834400c` |
| Reference JAR entries | `197` non-directory entries |
| Reference JAR canonical entry-tree SHA-256 | `524a2176e938c444b8d05657e0e8c02b1b7604d60f4e501b660f159dc6367501` |

Canonical entry-tree hashing sorts all non-directory JAR entries by path and hashes `path=entry_sha256`, ignoring ZIP timestamps and archive order.

## 2. Audit of Existing QA Checkers (Rules Actually Invoked)

Before adding fixtures, existing checkers were audited against `ExpeditionWorldOrigin`, `BasinLayout`, `VillageSite`, and `CanopyWalk`:

| Checker | Biome source | Town rules invoked | CanopyWalk rules invoked | Notes / gaps |
|---|---|---|---|---|
| `tools/expeditions/RouteSurvey.java` (`check-baseline.ps1`) | Simulated (`Preview.fakeBiomes`) | Always `0.8.2` (`LEGACY`) | Not tested | Covers 4 seeds (`12345, 42, 9876, 2715643205197661502`), omits `-5956141534498808409` and `0.9.4` rules. |
| `tools/expeditions/BoatPassageCheck.java` | Simulated (`Preview.fakeBiomes`) | Both `0.8.2` and `0.9.4` | Not tested | Covers 3 seeds (`12345, 42, 9876`), radius 3. |
| `tools/preview/forest/yggdrasil/Preview.java` | Simulated (`Preview.fakeBiomes`) | Controlled by `-Dyggdrasil.rules` (`0.9.4` or `0.8.2` default) | Not tested | Dependency-free terrain & walkway QA. |
| `tools/expeditions/CanopySurvey.java` (`check-canopy.ps1`) | Simulated (`Preview.fakeBiomes`) | Controlled by `-Dyggdrasil.rules` (defaults to `0.8.2`) | **Always `0.9.6` (`modern=true, rooted=true`)** | Calls `new CanopyWalk(l, tree)` which hardcodes `this(l, tree, true, true)`. Never tests `0.9.3/0.9.4` legacy walks or `0.9.5` unrooted spirals. |
| `tools/village/forest/yggdrasil/VillageDataCheck.java` (`check-offline.ps1`) | Real MC 1.21.1 `MultiNoiseBiomeSource` | Controlled by `-Dyggdrasil.rules` (defaults to `0.8.2`) | **Always `0.9.6` (`modern=true, rooted=true`)** | `expeditionRules()` checked `0.9.1`–`0.9.4` gates, but did not assert `0.9.5` (`spiral`) or `0.9.6` (`rooted`). |
| `tools/village/test_templates.py` | N/A | N/A | N/A | Pure Python structural template check (3 tests). |

## 3. Baseline Fixtures and Separation of Layers

Fixtures are separated into two layers so planner formula invariance can be verified independently of Minecraft-version biome differences:

1. **Layer 1 — Pure Planner (`tools/baseline/planner-0.9.6.txt`)**
   - Harness: `tools/baseline/PlannerBaselineCheck.java` (zero Minecraft/NeoForge dependencies).
   - Input: `Preview.fakeBiomes(seed)` on the 5 core seeds (`12345`, `42`, `9876`, `2715643205197661502`, `-5956141534498808409`), grid radius `2` (`-2..2` = 25 basins/seed, 125 basins total).
   - Rules tested: `0.8.2` (`LEGACY`) and `0.9.4` (`TOWNS`), plus `Generate Structures = false`, positive/negative coordinates, chunk borders in forward vs reversed chunk order, and A → B → C → A world-context switching.
   - Expected invariance across future loaders and Minecraft versions: **exact match** on the same simulated input.

| Layer 1 Rule Set | Basins | Towns | No-Town | Docks | Town Landings | Abandoned | Sizes | Tree Forms | Neg / Pos Coords |
|---|---:|---:|---:|---:|---:|---:|---|---|---|
| `0.8.2` (`LEGACY`) | 125 | 59 | 66 | 59 | 9 | 0 | `MARKET=59` | `SPREADING=38, TIERED=41, TWIN=46` | `80 / 45` |
| `0.9.4` (`TOWNS`) | 125 | 85 | 40 | 85 | 50 | 25 | `CRAFT=31, MARKET=26, PORT=28` | `SPREADING=38, TIERED=41, TWIN=46` | `80 / 45` |

   - Layer 1 overall canonical SHA-256: `0cd790513309d942c4ca333c25b4b775f9433875ed1b9108f3f008a6bc068cac`

2. **Layer 2 — Minecraft 1.21.1 + NeoForge Integration (`tools/baseline/integration-1.21.1-0.9.6.txt`)**
   - Harness: `tools/baseline/IntegrationBaselineCheck.java` (Minecraft 1.21.1 `MultiNoiseBiomeSource`, `ConcentricRingsStructurePlacement`, `CanopyWalk`, `OldLanding`, `RiverJournal`, `ExpeditionMap`, `ExpeditionWorldOrigin`).
   - Note: Cross-version Minecraft ports (e.g. 26.4) may yield different vanilla biome inputs; Layer 2 fixes the Minecraft 1.21.1 reference for NeoForge/Fabric 1.21.1 parity and build migration verification.

### 3.1 Origin Rules Matrix (`ExpeditionWorldOrigin`)

20 cases verified (`ORIGIN_SUMMARY digest=a69d93906bc896657361d25ae625f2f29b1b1ea4cf9f92d7672c4be23ba4e9ea`):
- `0.8.2`, `0.9.0`: `LEGACY`, all expedition gates `false`
- `0.9.1`: `LEGACY`, `landings=true`
- `0.9.2`: `LEGACY`, `landings=true, journals=true`
- `0.9.3`: `LEGACY`, `landings=true, journals=true, canopy=true`
- `0.9.4`: `TOWNS`, `landings..towns=true`, `spiral=false, rooted=false`
- `0.9.5`: `TOWNS`, `spiral=true, rooted=false`
- `0.9.6`, `0.9.10`, `1.0.0`, `1.0.1`, `1.0.2`: `TOWNS`, all 6 gates `true`
- Empty `""`, `null`, malformed (`"abc"`, `"0.9"`, `"0.9.3.1"`, `"0.9.-3"`, `"1000.0.0"`, `" 0.9.6"`): `parsed=-1`, `LEGACY`, all gates `false`

### 3.2 CanopyWalk Across All Rule Generations (5 Seeds × 25 = 125 Basins, Simulated Biomes)

| Generation | Town Rules | `modern` / `rooted` | Walks | No-Walk | Forms (Walk) | Chunk-Order Verified | Canonical Block-State Digest |
|---|---|---|---:|---:|---|---:|---|
| `0.9.3-0.9.4-legacy` | `0.8.2` | `false / false` | 68 | 57 | `SPREADING=21, TIERED=28, TWIN=19` | 6 | `3adbb7bc6cf90bd7...` |
| `0.9.4-towns-legacywalk` | `0.9.4` | `false / false` | 68 | 57 | `SPREADING=21, TIERED=28, TWIN=19` | 6 | `5e17ba1621d716cd...` |
| `0.9.5-spiral` | `0.9.4` | `true / false` | 61 | 64 | `SPREADING=19, TIERED=20, TWIN=22` | 6 | `57ddcc2a295ddf77...` |
| `0.9.6-rooted` | `0.9.4` | `true / true` | 44 | 81 | `SPREADING=19, TIERED=11, TWIN=14` | 6 | `b3493abd79c25629...` |

### 3.3 Real Minecraft 1.21.1 Overworld Biomes (Before / After Stronghold Filtering)

| Rules / Grid | Basins | Towns / No-Town | Sizes | Town Landings (Before → After) | Abandoned (Before → After) | CanopyWalk 0.9.6 (Before → After) | Books (`guide / cargo`) | Maps | Landing Chunk-Order Checked |
|---|---:|---|---|---:|---:|---:|---|---:|---:|
| `0.9.4` (`radius=2`, 5 seeds) | 125 | `79 / 46` | `CRAFT=26, MARKET=24, PORT=29` | `52 → 52` | `28 → 28` | `45 → 44` (1 dropped in seed `12345`) | `52 / 27` | 10 | 80 |
| `0.8.2` (`radius=1`, 5 seeds) | 45 | `15 / 30` | `MARKET=15` | `4 → 4` | `0 → 0` | `19 → 18` (1 dropped in seed `12345`) | `4 / 11` | 10 | 4 |

- Stronghold boundary unit checks: `near_dropped=4`, `far_kept=4` (`LANDING_CHUNKS=12`, `STRONGHOLD_CHUNKS=19`).
- Layer 2 overall canonical SHA-256: `5f57ab00d68563936785af1f9620a8e0478b1a7b89552767c09b1e8a8781e9db`.

## 4. World-Context & Cache Lifecycle Findings (A → B → A)

- Both Layer 1 (`LIFECYCLE`) and Layer 2 (`INTEGRATION_LIFECYCLE`) verify switching World A → World B (`Generate Structures = false`) → World A produces byte-identical layouts and rules with zero leakage.
- Code-level observation for Tasks C–E: `BasinLayout.useVillages(boolean)` does **not** clear `BasinLayout.CACHE` on its own; it relies on `Yggdrasil.levelLoaded` calling `BasinLayout.useBiomes(...)` immediately afterward (which clears `CACHE`). Similarly, `CanopyWalk.CACHE` is a `WeakHashMap<TreeShape, CanopyWalk>` that relies on `BasinLayout.CACHE` being cleared on world load so a new `TreeShape` instance is created. This invariant must be preserved (or made explicit per-world) during Task C/D/E.

## 5. Reproduction Commands

With the Gradle Wrapper (Task B — no local `D:/minecraft` installation required):

```powershell
# Clean build, JAR audit, and Layer 1 + Layer 2 baseline verification
./gradlew.bat clean build verifyModJar checkPlannerBaseline checkIntegrationBaseline --no-daemon

# Additional offline QA suites
./gradlew.bat checkBoatPassage checkCanopy checkOfflineVillage --no-daemon
python tools/village/test_templates.py
```

Or via the PowerShell wrapper:

```powershell
# Verify Layer 1 + Layer 2 baseline
./tools/baseline/check-baseline.ps1

# Verify Layer 1 (pure planner) only, without Minecraft libraries
./tools/baseline/check-baseline.ps1 -PlannerOnly
```

## 6. Limitations and Verification Scope

- **Offline verification only:** Minecraft client, GameTest, and dedicated server were **not** launched (per repository policy).
- **CanopyWalk per-chunk replay scope:** `IntegrationBaselineCheck.verifyCanopyChunkReplay` replays each chunk through `CanopyWalk.nearTree`, strict chunk ownership (`new ChunkPos(p).equals(chunkPos)`), Overworld build-height bounds (`-64..319`), and isolated per-chunk block maps in forward vs reversed chunk orders. It does **not** invoke `CanopyWalk.draw(ServerLevel, ...)` or live `ServerLevel` lifecycle events/cache lookups; runtime event-driven `CanopyWalk.draw` and world load/unload events remain pending in-game / dedicated server testing.
- **A → B → A lifecycle scope:** Offline lifecycle tests set planner/world context directly (`useRules`, `useVillages`, `useBiomes`, `Worldgen.overworld`, `Worldgen.overworldSeed`) in the same order as `Yggdrasil.levelLoaded`, rather than firing NeoForge `LevelEvent.Load`/`Unload`/`CreateSpawnPosition` on a live server.
- **GitHub Actions clean CI (Task B pending):** The full NeoForge build + baseline workflow is staged at `docs/ci/mod-build.yml` because the local OAuth token lacks GitHub's `workflow` scope. Clean CI is **not** complete until that file is moved to `.github/workflows/mod-build.yml` and passes on GitHub Actions for the reviewed commit SHA.
