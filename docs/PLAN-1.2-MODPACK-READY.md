# แผน 1.2 · Modpack & Server Ready

เขียนเมื่อ 15 ธันวาคม 2026 บนสาขา `docs/1.2-modpack-ready` (ต่อจาก `feat/1.1-heartwood`)
สถานะ: **แผนและงานรีเสิร์ช ยังไม่มีโค้ดในมอด** · ปรับรอบ 2 หลังตรวจกับ Modpack จริง 3 แพ็ก

รุ่น 1.2 มีงานเดียว คือให้ Yggdrasil Basin **ลงใน Modpack ขนาด 100–500 มอดแล้วบูตได้ เกิดแอ่งได้ถูก และไม่ทำของมอดอื่นพัง** และใช้บนเซิร์ฟเวอร์เล่นหลายคนได้ ไม่เพิ่มเนื้อหาใหม่
เมื่อเล่นเกมวานิลลาหรือเปิดโลกที่สร้างจาก 1.0.x / 1.1.x ผลต้องเหมือนเดิมทุกบล็อก

---

## 0. สรุปสั้น: รอบนี้เปลี่ยนอะไรจากร่างแรก

ร่างแรกเขียนจากการอ่านโค้ดของเราอย่างเดียว รอบนี้เปิดไฟล์ JAR ของมอดในแพ็กจริงทีละตัว (รายละเอียดในข้อ 2) แล้วพบว่า

| # | เรื่อง | ร่างแรก | หลังตรวจกับแพ็กจริง |
|---|---|---|---|
| 1 | **รุ่น NeoForge ขั้นต่ำ** | ไม่ได้พูดถึง | **เป็นตัวบล็อกอันดับหนึ่ง** เราตั้ง `[21.1.268,21.2)` แต่ Craftoria ใช้ 21.1.249 และ Tensura ใช้ 21.1.265 จึงลงมอดไม่ได้เลย ลองคอมไพล์กับ 21.1.249 แล้วผ่าน |
| 2 | `@Redirect` ชนจริง | ระบุว่าเสี่ยง ยกตัวอย่าง Lithostitched และ C2ME | ชนจริงกับ **StructBlend** (อยู่ใน Tensura) ซึ่ง `@Redirect` คำสั่ง `Structure.generate` ใน `tryGenerateStructure` จุดเดียวกับเรา ส่วน Lithostitched, C2ME และ ModernFix ไม่ได้แตะจุดของเรา |
| 3 | วิธีแก้ StructureMixin | `@WrapOperation` | **`@Inject` ใน `Structure.generate`** แบบที่ 26.4 ใช้อยู่แล้ว ยังไม่มีใครยืนยันว่า `@WrapOperation` ซ้อนกับ `@Redirect` ของมอดอื่นได้ |
| 4 | Stronghold ของ YUNG's | แก้แค่ sink และ portal | YUNG's Better Strongholds **มีครบทั้ง 3 แพ็ก** และใช้ placement ของตัวเอง `clearOfStrongholds` ที่ CanopyWalk, Heartwood และ OldLanding ใช้เลือกที่ ดูแค่วงแหวนของวานิลลา ทำให้ลำต้นและอุโมงค์ทับห้องพอร์ทัลของ YUNG's ได้ ต้องแก้ทั้ง 3 จุด |
| 5 | แท็กไบโอมน้ำ | ใช้ `c:is_wet_overworld` | **ห้ามใช้ `c:is_wet`** เพราะทำให้ jungle, lush_caves, dripstone_caves กลายเป็นน้ำ ใช้ชุดแท็กที่ทดสอบแล้วว่าไม่เปลี่ยนไบโอมวานิลลาเลย และต้องผูกกับรุ่นที่สร้างโลก |
| 6 | Config `spacingMultiplier` | ทำใน 1.2 | **ย้ายไป 1.3 (หรือตัดทิ้ง)** ต้องแตะ Basin, placement codec, locate, Seed Finder และ baseline ทั้งหมด ขณะที่คนทำแพ็กจริงปรับโลกด้วย datapack ไม่ใช่ไฟล์ config ของมอด |
| 7 | Cache stampede | รื้อเป็น LRU | **ลดขนาดงาน** 1 แอ่งกินพื้นที่ 12,288² บล็อก pre-gen รัศมี 10,000 บล็อกแตะแค่ราว 9 แอ่ง จึงแทบไม่ถึงเพดาน 64 แก้เล็กน้อยพร้อม test ก็พอ |
| 8 | ผูกกับรุ่นโลก | ใช้กับ config อย่างเดียว | **ทุกการเปลี่ยนที่กระทบรูปแอ่งหรือการเลือกที่ ต้องผูกกับ `ExpeditionWorldOrigin` รุ่น 1.2.0** ไม่อย่างนั้นโลก 1.1 ที่มีมอดไบโอมจะได้ขอบแอ่งขาดตรงรอยต่อชังก์เก่ากับใหม่ |

---

## 1. เป้าหมายและข้อตกลงหลัก

| เรื่อง | เป้าหมาย | วิธีวัด |
|---|---|---|
| ลงแพ็กได้ | NeoForge 21.1.249 ขึ้นไป (ครอบ Craftoria และ Tensura) · Fabric Loader 0.20.1 กับ Fabric API ตัวใดก็ได้ (ครอบ Fantasy MC) | CI คอมไพล์กับรุ่นขั้นต่ำ + เจ้าของบูตแพ็กจริง |
| Mixin ไม่ชน | ไม่มี `@Redirect` ใน JAR ทั้ง 4 ตัว | test สแกนซอร์ส + บูต Tensura ที่มี StructBlend |
| ค่าเริ่มต้นไม่เปลี่ยน | โลกวานิลลาและโลก 1.0/1.1 ได้ผลเหมือนเดิมทุกบล็อก | `checkPlannerBaseline`, `checkIntegrationBaseline`, `checkOfflineVillage` ไม่ขยับ |
| คุมด้วย datapack | คนทำแพ็กใช้แท็กคุมโครงสร้างและไบโอมได้ ไม่ต้องแก้โค้ด | ตัวอย่างใน `MODPACK-GUIDE.md` ใช้ได้กับ KubeJS `kubejs/data` และ datapack ธรรมดา |
| ไม่มีไฟล์ config ใน 1.2 | ทุกอย่างคุมด้วย datapack (แท็กและ loot table) | ไม่ต้องดูแล config 4 loader ไม่ต้องเก็บค่าลงเซฟ |
| ทำครบ 4 target | NeoForge 1.21.1, Fabric 1.21.1, Fabric 26.4, NeoForge 26.4 | build และ check ทั้ง 4 ผ่าน |

**กฎเหล็กเรื่องรุ่นโลก.** เพิ่ม `ExpeditionWorldOrigin.MODPACK = code(1, 2, 0)`
การเปลี่ยนที่ทำให้บล็อกในชังก์ที่ยังไม่ถูกสร้างต่างจาก 1.1 ต้องเช็ก `has(origin, MODPACK)` เสมอ ได้แก่ รูปขอบแอ่ง, การเลือกว่าต้นไหนมี CanopyWalk / Heartwood / OldLanding, และกล่องที่รากไม้ต้องหลบ
หลักเดียวกับที่ใช้อยู่แล้วตอนเพิ่ม TOWNS และ HEARTWOOD (ดูคอมเมนต์หัวคลาส `ExpeditionWorldOrigin`)

---

## 2. แพ็กตัวอย่างที่ใช้ตรวจ และวิธีตรวจ

### 2.1 แพ็กในเครื่อง (`D:\game2\Instances`)

| แพ็ก | Loader / MC | จำนวนมอด | มอดที่เกี่ยวกับเรา |
|---|---|---|---|
| **Craftoria** | NeoForge 21.1.249 · 1.21.1 | 523 | YUNG's API 5.1.8 + Better Strongholds 5.1.3 + YUNG's ชุดเต็ม, Tectonic 3.0.28, TerraBlender 4.1.0.8, Oh The Biomes We've Gone, Lithostitched 1.8.0-beta6, C2ME 0.4.0-alpha.0.120, ModernFix 5.27.24, Dungeons Arise 2.1.68 (+ Seven Seas), Structory 1.3.7 + Towers, KubeJS 2101.7.2, LootJS 3.7.0, FTB Quests, lootintegrations (yungs, structory, towns&towers), Xaero's |
| **Tensura Neo Otherworld** | NeoForge 21.1.265 · 1.21.1 | 265 | **StructBlend 1.0.3**, YUNG's Better Strongholds 5.1.3, Regions Unexplored 0.6.2, TerraBlender, CTOV 3.5.9a, Yeehaw Towns, Dungeons Arise, Lithium 0.15.3, Lithostitched 1.8.0, ModernFix 5.27.27, KubeJS, LootJS, Xaero's |
| **Fantasy MC Fabric** | Fabric Loader 0.20.1 · 1.21.1 · Fabric API 0.116.17 | 135 | YUNG's Better Strongholds 5.1.3 (Fabric), Nature's Spirit 2.2.6, Clifftree 3.1.4b, Terrestria, Dungeons and Taverns 4.4.4, nova_structures, C2ME 0.4.0-alpha.0.30, Lithium 0.15.4, Lithostitched 1.8.1, ModernFix 5.25.1 |

แพ็กอื่นในเครื่องใช้ตรวจไม่ได้: Better MC (Forge 1.20.1), Prominence II (Fabric 1.20.1), Immersed With Shaders และ Show the Lyrics (Fabric 26.3 ซึ่งเรารองรับแค่ 26.4)
**ยังไม่มีแพ็ก 26.4 ให้ตรวจ** ฝั่ง 26.4 จึงพึ่ง test อัตโนมัติไปก่อน

### 2.2 วิธีตรวจ (ทำซ้ำได้)

สคริปต์อยู่ใน `.scratch/modpack-scan/` ซึ่งไม่ขึ้น git (ขั้น S7 เสนอให้ย้ายเข้า `tools/`) อ่านไฟล์ใน JAR อย่างเดียว ไม่ decompile และไม่แตะโค้ดของ Minecraft

| สคริปต์ | ทำอะไร | คำสั่ง |
|---|---|---|
| `scan.py` | ไล่ทุก JAR รวม JAR ซ้อน หาคลาส mixin ที่อ้างคลาสและเมธอดเป้าหมายของเรา ทั้งชื่อ Mojang และชื่อ intermediary แล้วบอกว่าใช้ annotation อะไร (`@Redirect` / `@Inject` / `@WrapOperation` …) | `python -I scan.py "<instance>"` → `<pack>.json` |
| `strs.py` | พิมพ์สตริงที่อ่านได้ของคลาสหนึ่งใน JAR (ดูว่า mixin ชี้ไปเมธอดไหน และเรียกเมธอดเดิมต่อหรือไม่) | `python -I strs.py <jar> <ชื่อคลาส>` |
| `biomes.py` | อ่านนิยามไบโอมกับแท็ก biome/structure จากทุก JAR แล้วเทียบผลระหว่างกฎชื่อ path กับกฎแท็ก | `python -I biomes.py "<instance>"` |

เป้าหมายที่ `scan.py` ค้น (ชื่อ intermediary อ่านจาก JAR Fabric ของเรา):

| จุดที่เราแตะ | Mojang | Intermediary |
|---|---|---|
| DecorationMixin | `ChunkGenerator.applyBiomeDecoration` | `class_2794.method_12102` |
| StructureMixin (1.21.1) | `ChunkGenerator.tryGenerateStructure` → `Structure.generate` | `method_41044` → `method_41614` |
| TerrainMixin | `NoiseBasedChunkGenerator.applyCarvers` | `class_3754.method_12108` |
| BaseHeightMixin | `NoiseBasedChunkGenerator.getBaseHeight` | `method_16397` |
| StructureCheckMixin | `StructureCheck.canCreateStructure` | `class_6832.method_39829` |
| FishSpawnMixin | `WaterAnimal.checkSurfaceWaterAnimalSpawnRules` | `class_1480.method_38986` |
| ไม้ทนไฟ | `FireBlock.canBurn` | `class_2358.method_10195` |

---

## 3. ข้อค้นพบ (เรียงตามความรุนแรง)

### F1 · NeoForge ขั้นต่ำสูงเกินจนลงแพ็กไม่ได้ — **ร้ายแรงที่สุด**
- `gradle.properties`: `neo_version=21.1.268`, `neo_version_range=[21.1.268,21.2)`
- ค่านี้มาจากคอมมิต `fe9c6be` ตอนย้ายระบบ build ไม่ได้มาจาก API ที่จำเป็นต้องใช้
- Craftoria (21.1.249) และ Tensura (21.1.265) จะขึ้นหน้าจอ "missing dependency" แล้วไม่ยอมโหลด
- ลองแล้ว: `./gradlew compileJava -Pneo_version=21.1.249` **ผ่าน** (15 ธ.ค. 2026)
- MixinExtras ที่ NeoForge แนบมา: 21.1.249 → 0.5.3 · 21.1.268 → 0.5.5 (อ่านจาก `.module` ใน Gradle cache) ทั้งคู่มี `@WrapOperation`
- Fabric ไม่มีปัญหา: `fabricloader >=0.20.1` ตรงกับ Fantasy และ `fabric-api *`

### F2 · `@Redirect` ชนกับ StructBlend จริง — **แครชตอนบูต Tensura**
- `structblend-1.0.3.jar` → `cn/star/structblend/mixin/ChunkGeneratorMixin` มี `@Redirect` ใน `tryGenerateStructure` เป้าหมาย `Structure.generate(...)` **descriptor เดียวกับ StructureMixin ของเรา (1.21.1)**
- Mixin ไม่ยอมให้ 2 มอด redirect คำสั่งเดียวกัน (Fabric wiki: "makes it impossible to chain or nest redirects") จึงน่าจะแครชตอนบูต หรือฝั่งหนึ่งหายเงียบ
- handler ของ StructBlend **เรียก `structure.generate(...)` ต่อเอง** (มี method ref นี้ใน constant pool ของคลาส) ดังนั้น `@Inject` ที่อยู่ข้างใน `Structure.generate` ยังทำงานแม้มี StructBlend
- ตัวอื่นที่เจอแต่ **ไม่ชน**:
  - ModernFix `perf/cache_strongholds/ChunkGeneratorMixin` แคชวงแหวน concentric ไม่แตะคำสั่งของเรา
  - ByePregen redirect จุดที่ *เรียก* `applyBiomeDecoration` ใน `ChunkStatusTasks.generateFeatures` ไม่ใช่ข้างในเมธอด
  - Lithostitched redirect ข้างใน JigsawStructure
  - YUNG's `DisableVanilla*Mixin` เป็น `@Inject` ที่หัว `tryGenerateStructure` อยู่ร่วมกันได้
- ไม่มีมอดไหนใน 3 แพ็กแตะ `applyCarvers`, `getBaseHeight`, `canCreateStructure`, `checkSurfaceWaterAnimalSpawnRules`, `FireBlock.canBurn` และ Fantasy ไม่มีตัวไหนชนเลย

### F3 · Stronghold ของ YUNG's ไม่ถูกรู้จักเลย — **ของมอดอื่นพัง และเสี่ยงหาพอร์ทัลไม่เจอ**
ข้อมูลจาก JAR `YungsBetterStrongholds-1.21.1-NeoForge-5.1.3` (Fabric รุ่นเดียวกันเหมือนกัน):
- โครงสร้าง `betterstrongholds:stronghold` · type `yungsapi:yung_jigsaw` · start height absolute −30..11 · size 15 · `max_distance_from_center` 116
- structure set ใช้ placement ของตัวเอง `betterstrongholds:stronghold` (คลาส `BetterStrongholdsPlacement` ต่อจาก `StructurePlacement` ตรง **ไม่ใช่** `ConcentricRingsStructurePlacement`) ค่า spacing 85, separation 50, `chunk_distance_to_first_ring` 80, `ring_chunk_thickness` 96
- ใส่ตัวเองลง `#minecraft:eye_of_ender_located` และปิด Stronghold วานิลลาด้วย `DisableVanillaStrongholdsMixin` (`@Inject` ใน `tryGenerateStructure`) structure set วานิลลายังอยู่ใน registry
- ห้องพอร์ทัลเป็นเทมเพลต `betterstrongholds:portal_rooms/portal_room` (มี `EndPortalFrameProcessor`)

ผลกับโค้ดของเรา:

| จุด | โค้ด | ผลเมื่อมี YUNG's |
|---|---|---|
| `Worldgen.keep()` | `holder.is(EYE_OF_ENDER_LOCATED)` → เก็บ | เก็บไว้ ✅ ถูกแล้ว |
| `Worldgen.sinkStronghold()` | `instanceof StrongholdStructure` | ไม่ทำงาน แอ่งขุดผ่ากลาง Stronghold ได้ |
| `Worldgen.portalRooms()` | `instanceof StrongholdStructure` + `StrongholdPieces.PortalRoom` | ไม่ทำงาน รากไม้เจาะห้องพอร์ทัล |
| `RiverJournal.clearOfStrongholds()` (ใช้โดย CanopyWalk, Heartwood, OldLanding) | อ่านแค่วงแหวนของ `BuiltinStructures.STRONGHOLD` | หลบที่ที่วานิลลา *จะ* วาง (แต่ YUNG's ปิดไปแล้ว) และไม่หลบที่ของ YUNG's จริง ลำต้นกับอุโมงค์ Heartwood จึงทับ Stronghold ของ YUNG's ได้ |

ข้อควรระวัง: Fantasy มี `nova_structures:end_castle` อยู่ใน `#minecraft:eye_of_ender_located` ด้วย ทั้งที่เป็นโครงสร้าง End
ทุกจุดที่ใช้แท็กนี้ต้องจำกัดไว้แค่ Overworld (`generator == Worldgen.overworld`) ซึ่ง sinkStronghold ทำอยู่แล้ว

### F4 · ไบโอมน้ำของมอดถูกมองเป็นบก
ผล `biomes.py` (กฎแท็กในข้อ S3 เทียบกับกฎชื่อ path เดิม):

| แพ็ก | ไบโอมมอดที่กฎเดิมผิด | ตัวอย่าง (เดิม → ใหม่) | ไบโอมวานิลลาที่เปลี่ยน |
|---|---|---|---|
| Craftoria | 8 | `biomeswevegone:bayou` 0→1, `cypress_wetlands` 0→1, `dead_sea` 0→2, `lush_stacks` 0→2, `pale_bog` 0→1, `white_mangrove_marshes` 0→1 | ไม่มี |
| Tensura | 7 | `regions_unexplored:bayou`, `fen`, `marsh` 0→1, `hyacinth_deeps`, `rocky_reef` 0→2 | ไม่มี |
| Fantasy | 8 | `natures_spirit:marsh`, `bamboo_wetlands` 0→1, `clifftree:kelp_forest` 0→2, `clifftree:bog` 0→1 | ไม่มี |

- `c:is_wet` / `c:is_wet/overworld` จะดึง `minecraft:jungle`, `bamboo_jungle`, `sparse_jungle`, `lush_caves`, `dripstone_caves`, `regions_unexplored:redwoods`, `rainforest` และอื่นๆ เข้ามา ซึ่งผิด **ห้ามใช้**
- ตัวที่ต้องดูในเกม (อาจเป็นผลบวกลวง): `natures_spirit:white_cliffs`, `wisteria_forest`, `ars_elemental:cascading_forest`, `terrestria:volcanic_island`
- Craftoria แก้แท็กไบโอมเองใน `kubejs/data` ด้วย ผลในเกมจึงอาจต่างจากที่อ่านจาก JAR ต้องดูใน `/yggdrasil info` (S5)

### F5 · โครงสร้างของมอดอื่นเกิดในแอ่งได้ทั้งหมด
- `Worldgen.keep()` ปล่อยทุก namespace ที่ไม่ใช่ `minecraft` ผ่าน ตามที่เจ้าของเคยตัดสินไว้ (คอมเมนต์ในโค้ด: "the design asks only for vanilla structures to be kept out")
- ในแพ็กจริงมีโครงสร้างใหญ่: Dungeons Arise (+ Seven Seas), Structory + Towers, CTOV, Yeehaw Towns, Dungeons and Taverns, nova_structures ผลคือของเหล่านี้เกิดลอยเหนือแอ่งที่ถูกขุด หรือชนเมือง Rootbank
- **ต้องให้เจ้าของตัดสินใหม่** (ข้อ 9) เพราะกลับคำตัดสินเดิม

### F6 · คนทำแพ็กปรับโลกด้วย datapack ไม่ใช่ config ของมอด
- Craftoria: config 742 toml, 536 json, 128 json5, 154 snbt · ใช้ KubeJS (`server_scripts/Loot.js`, `ConflictFixes.js`) และ `kubejs/data` ทับแท็กไบโอม · FTB Quests · LootJS · lootintegrations
- Tensura: มี runtime-overlay datapack ที่ทับ `structure_set`
- ข้อสรุป: ช่องทางที่คนทำแพ็กใช้จริงคือ **แท็ก, loot table, structure_set และ KubeJS** แท็กคุมโครงสร้างกับไบโอมใน S2–S4 ตอบโจทย์ตรงกว่าไฟล์ config

### F7 · Cache: ปัญหาเล็กกว่าที่ร่างแรกประเมิน
- `BasinLayout.CACHE` เป็น `ConcurrentHashMap` เมื่อเกิน 64 จะ `clear()` แล้ว `computeIfAbsent` ไม่มีการเรียกซ้อนใน `computeIfAbsent`
- `CanopyWalk.CACHE` และ `Heartwood.CACHE` เป็น `Collections.synchronizedMap(new WeakHashMap<>())` และ `synchronized (tree)` ปลอดภัยต่อเธรดแล้ว
- 1 แอ่งต่อ 12,288² บล็อก: pre-gen รัศมี 10,000 บล็อกแตะราว 9 แอ่ง (รวม 64 ไม่ได้ เว้นแต่ pre-gen รัศมีเกิน ~45,000 บล็อก)
- จุดที่ควรแก้จริง: `computeIfAbsent` ถือ lock ของ bin ระหว่างสร้าง layout ซึ่งอาจนาน เธรดที่ขอแอ่งอื่นใน bin เดียวกันต้องรอ · `clear()` ทิ้งแอ่งที่เธรดอื่นยังใช้

### F8 · `spacingMultiplier` คุ้มไม่พอสำหรับ 1.2
ต้องเปลี่ยน `Basin.SITE/CELL/MARGIN` ให้เป็นค่าต่อโลก, `BasinVillagePlacement.REGION` (ส่งเข้า codec ตอนโหลด registry ก่อนเปิดโลก), `/yggdrasil locate`, `/locate structure #yggdrasil:rootbank`, Seed Finder HTML, offline baseline และ test ทุกตัวที่ใช้ระยะ
แล้วยังต้องเก็บค่าลงเซฟ แต่ยังไม่มีคนทำแพ็กขอฟีเจอร์นี้ → **ย้ายไป 1.3 ถ้ามีคนขอ** (เหตุผลเต็มในข้อ 10)

---

## 4. ภาพรวมขั้นงาน

| ขั้น | งาน | ผลต่อโลกเดิม | ขนาด | PR |
|---|---|---|---|---|
| **S0** | ลด NeoForge ขั้นต่ำ + CI คอมไพล์กับรุ่นขั้นต่ำ | ไม่มี | เล็ก | PR-A |
| **S1** | Mixin: StructureMixin 1.21.1 → `@Inject` · DecorationMixin → `@WrapOperation` · test กัน `@Redirect` | ไม่มี | กลาง | PR-A |
| **S2** | Stronghold ตามแท็ก: sink, portal, หลบที่ (ทุก placement) | หลบที่ + กล่องราก: เฉพาะโลก 1.2 | กลาง–ใหญ่ | PR-B |
| **S3** | แท็กไบโอมน้ำ | เฉพาะโลก 1.2 | เล็ก–กลาง | PR-B |
| **S4** | แท็กนโยบายโครงสร้างในแอ่ง | เฉพาะโลก 1.2 | กลาง | PR-B |
| **S5** | `/yggdrasil info` สำหรับคนทำแพ็ก | ไม่มี | เล็ก | PR-C |
| **S6** | Cache แก้เล็ก + test หลายเธรด | ไม่มี | เล็ก | PR-C |
| **S7** | `MODPACK-GUIDE.md`, `COMPAT-MATRIX.md`, ย้ายสคริปต์สแกนเข้า `tools/` | ไม่มี | กลาง | PR-C (เอกสารล้วนขึ้น main ได้ตาม AGENTS.md) |

PR-A ปล่อยเป็น **1.1.1** ได้เลย (แก้บั๊กลงแพ็กไม่ได้ ไม่เปลี่ยนโลก) ส่วน PR-B และ PR-C รวมเป็น **1.2.0**

---

## 5. รายละเอียดแต่ละขั้น

### S0 · NeoForge ขั้นต่ำ

1. `gradle.properties`: `neo_version_range=[21.1.249,21.2)`
   - เลือก 249 เพราะเป็นรุ่นต่ำสุดที่เห็นในแพ็กจริงและคอมไพล์ผ่านแล้ว ถ้าอยากลงต่ำกว่านี้ต้องลองคอมไพล์รุ่นนั้นก่อน
   - `neo_version` (รุ่นที่ใช้ build) จะคงที่ 268 ก็ได้ แต่ CI ต้องคอมไพล์กับ 249 ด้วย
2. CI (`.github/workflows/mod-build.yml`) เพิ่มขั้น: `./gradlew compileJava -Pneo_version=21.1.249`
   - ถ้า build script ไม่ยอมรับ `-Pneo_version` (ตอนลองผ่านแล้วในเครื่อง) ให้ใช้ matrix
3. `src/main/templates/META-INF/neoforge.mods.toml` อ่าน `versionRange="${neo_version_range}"` อยู่แล้ว ไม่ต้องแก้ แค่ตรวจไฟล์ใน JAR
4. ฝั่ง Fabric ไม่ต้องแก้ · NeoForge 26.4 ยังเป็น beta คงค่าเดิมไว้
5. ฝาก CHANGELOG 1.1.1: "รองรับ NeoForge 21.1.249+ (เดิมต้อง 21.1.268+)"

**ผ่านเมื่อ:** CI เขียวทั้งคอมไพล์ 268 และ 249 · JAR มี `versionRange="[21.1.249,21.2)"`

### S1 · Mixin ที่ไม่ชนใคร

**S1.1 StructureMixin 1.21.1 → `@Inject` บน `Structure.generate`** (ไฟล์ `src/main/java/forest/yggdrasil/mixin/StructureMixin.java` ใช้ร่วมกับพอร์ต Fabric 1.21.1 ผ่าน `sourceSets` แก้ที่เดียวได้ทั้งคู่)

```java
@Mixin(Structure.class)
abstract class StructureMixin {
    @Inject(method = "generate", at = @At("RETURN"), cancellable = true)
    private void yggdrasil$keepOut(RegistryAccess access, ChunkGenerator generator, BiomeSource biomes,
                                   RandomState random, StructureTemplateManager templates, long seed, ChunkPos pos,
                                   int references, LevelHeightAccessor height, Predicate<Holder<Biome>> validBiome,
                                   CallbackInfoReturnable<StructureStart> cir) {
        StructureStart start = cir.getReturnValue();
        Structure self = (Structure) (Object) this;
        Worldgen.sinkStronghold(generator, seed, self, start);
        if (!Worldgen.allowStructure(access, generator, seed, self, start)) cir.setReturnValue(StructureStart.INVALID_START);
    }
}
```

- signature นี้ตรงกับ descriptor ที่ redirect อยู่ตอนนี้ (อ่านจาก `@Redirect` เดิม) ไม่ต้องเปิดโค้ด Minecraft
- 1.21.1 ไม่มีพารามิเตอร์ dimension ต่างจาก 26.4 ใช้ `generator == Worldgen.overworld` ที่อยู่ใน `allowStructure` / `sinkStronghold` แทน
- **พฤติกรรมที่ต่างจากเดิม (ตั้งใจ):** `Structure.generate` ถูกเรียกจากที่อื่นด้วย เช่น `/place structure` ทำให้คำสั่งนี้ในแอ่งโดนกรองด้วย ตรงกับ 26.4 ที่เป็นแบบนี้อยู่แล้ว เขียนลง CHANGELOG
- ลำดับกับมอดอื่น:
  - StructBlend redirect → เรียก `generate` → inject ของเราทำงานที่ RETURN ✅
  - YUNG's `DisableVanilla*` cancel ที่หัว `tryGenerateStructure` → ไม่ถึง `generate` ก็ไม่เป็นไร

**S1.2 DecorationMixin (ทั้ง 1.21.1 และ `ports/common-26.4`) → `@WrapOperation`**
- ใช้โค้ดตามร่างแรก (`original.call(biomes, possible)` แล้วเติมไบโอมแอ่งกลับ)
- ไม่พบมอดใน 3 แพ็กแตะ `Set.retainAll` ใน `applyBiomeDecoration` ความเสี่ยงต่ำ แต่เปลี่ยนไว้กันไว้ก่อน
- MixinExtras: NeoForge 21.1.249 แนบ 0.5.3 · Fabric Loader 0.20.1 แนบมาเอง · 26.4 ทั้งสองแนบมา ไม่ต้องเพิ่ม `include` / jar-in-jar
  - ถ้า compile classpath ฝั่งใดหา `com.llamalad7.mixinextras` ไม่เจอ ให้เพิ่มเป็น `compileOnly` เท่านั้น
- `verifyLoaderSeparation`: MixinExtras ไม่ใช่ `net.neoforged` / `net.fabricmc` จึงผ่าน แต่ต้องรันยืนยัน

**S1.3 กันพลาดซ้ำ**
- test ใหม่ (1.21.1 ใน `src/test`, 26.4 ต่อจาก `MixinApplyTest`): อ่านไฟล์ `.java` ในแพ็กเกจ `forest.yggdrasil.mixin` แล้ว fail ถ้าเจอ `@Redirect` หรือ `@Overwrite`
- ทำแบบอ่านไฟล์ข้อความพอ ไม่ต้องใช้ reflection

**ผ่านเมื่อ:** build ทั้ง 4 + test ใหม่เขียว · `checkPlannerBaseline` และ `checkIntegrationBaseline` ไม่ขยับ · เจ้าของบูต Tensura ได้ (ข้อ 8)

### S2 · Stronghold ตามแท็ก (YUNG's และมอดอื่น)

**S2.1 แท็กใหม่** `data/yggdrasil/tags/worldgen/structure/sink_under_basin.json` (ทั้ง 1.21.1 และ 26.4)
```json
{ "replace": false, "values": ["#minecraft:eye_of_ender_located"] }
```
คนทำแพ็กเพิ่มโครงสร้างใต้ดินอื่นที่อยากให้กดลงได้ หรือใช้ `replace: true` ตัดออก

**S2.2 `sinkStronghold`**
- เพิ่มพารามิเตอร์ให้รับ `RegistryAccess access` (ฝั่ง 1.21.1) หรือ `Holder<Structure> holder` (ฝั่ง 26.4) จาก `StructureMixin` ซึ่งมีตัวแปรนี้อยู่แล้วทั้งสองรุ่น
- เปลี่ยนเงื่อนไข `structure instanceof StrongholdStructure` เป็น `instanceof StrongholdStructure || holder.is(SINK_UNDER_BASIN)`
- คง `generator != overworld` (กัน end_castle ของ Fantasy) และ `start.isValid()` ไว้
- การกดใช้ `piece.move(0, -drop, 0)` เหมือนเดิม
  - **ต้องตรวจ:** ชิ้นของ YUNG's (`yungsapi:yung_jigsaw`) ต่อจาก `PoolElementStructurePiece` หรือไม่ ใช้ `strs.py` ดู superclass ของคลาส piece ใน YungsApi
  - ถ้าไม่ใช่ ให้ตรวจว่า `move` ขยับ junction และ bounding box ของ start ตามไปด้วย
- ห้ามกดต่ำกว่า `STRONGHOLD_FLOOR` (−59) เหมือนเดิม YUNG's เริ่มที่ −30..11 ขยับได้ไม่เกิน ~29–70 บล็อก ก่อนชน floor
- เรื่องโลกเก่า: start ที่ถูกเก็บลงเซฟแล้วไม่ถูกคำนวณใหม่ การกดจึงมีผลแค่ Stronghold ที่เกิดในชังก์ใหม่ **ไม่ต้องผูกรุ่นโลก** (ปรับได้ถ้าเจ้าของอยากให้เข้มกว่านี้)

**S2.3 `portalRooms` (กล่องที่รากไม้ต้องหลบ)**
- วานิลลา: คงแบบเดิม (`StrongholdPieces.PortalRoom`)
- โครงสร้างอื่นใน `#yggdrasil:sink_under_basin`: **หลบทุกชิ้นของ start** เพราะเดาชื่อชิ้นจากมอดอื่นไม่ได้ (YUNG's ตั้งชื่อ `portal_rooms/portal_room` แต่มอดอื่นอาจไม่ตั้งแบบนี้) รากจะเว้นรูปทรงรอบ Stronghold แทนการเจาะผ่าน
- `startsForStructure(pos, predicate)` ต้องรับ predicate ใหม่ ซึ่งต้องรู้ RegistryAccess เพื่อเช็กแท็ก ให้ส่งมาจากจุดเรียกบรรทัด ~273 ของ `Worldgen.java`
- **ผูกรุ่นโลก:** ใช้กฎใหม่เฉพาะ `has(origin, MODPACK)` เพราะกล่องรากเปลี่ยนบล็อกในชังก์ใหม่ ไม่งั้นโลก 1.1 จะได้รอยต่อ

**S2.4 `RiverJournal.clearOfStrongholds` รองรับทุก placement**
- ตอนนี้: ดึง placement ของ `BuiltinStructures.STRONGHOLD` เท่านั้น ถ้าไม่ใช่ concentric rings ก็ตอบ false
- ใหม่ (เฉพาะโลก 1.2):
  1. ไล่ทุกโครงสร้างใน `#yggdrasil:sink_under_basin` ที่ Overworld ใช้ได้จริง (ผ่าน `state.possibleStructureSets()` / `getPlacementsForStructure(holder)`)
  2. ถ้า placement เป็น `ConcentricRingsStructurePlacement` ใช้วิธีเดิม (`getRingPositionsFor` + `clearOfStarts`)
  3. ถ้าเป็นแบบอื่น (เช่น `BetterStrongholdsPlacement`) ไล่ชังก์ในกรอบ ±`chunks` แล้วเรียก `placement.isStructureChunk(state, cx, cz)` (เมธอดสาธารณะของ `StructurePlacement` ที่ใช้ได้กับทุกชนิด รวม frequency และ exclusion zone)
     - ถ้าเจอแม้ชังก์เดียว → ไม่ปลอดภัย
     - ไม่เช็กไบโอม จึงหลบเกินจริงบ้าง แต่ไม่พลาด และเป็นผลแน่นอนตาม seed ทุกชังก์ตอบเหมือนกัน
  4. ขยายกรอบด้วยรัศมีโครงสร้าง: YUNG's `max_distance_from_center` 116 บล็อก ≈ 8 ชังก์ ให้เพิ่มระยะจาก structure (ถ้าอ่านได้) หรือใช้ค่ากลาง +8 ชังก์
- ต้นทุน: `STRONGHOLD_CHUNKS` = 19 → (2×27+1)² ≈ 3,000 ครั้งต่อต้น เป็นแค่ hash จึงเร็ว แต่ **ต้องแคชคำตอบต่อต้น** (ใส่ใน `TreeShape` หรือ map เดียวกับ CanopyWalk) ไม่ให้คำนวณทุกชังก์
- โลกก่อน 1.2 ใช้โค้ดเดิมทุกตัวอักษร ไม่งั้นต้นที่มี Heartwood ครึ่งต้นจะหายครึ่ง

**S2.5 test (ไม่ต้องเปิดเกม)**
- `clearOfStarts` เดิมยังผ่าน
- ทางใหม่: ใช้ `RandomSpreadStructurePlacement` ปลอม ทดสอบว่าตอบ false เมื่อมีชังก์ structure ในกรอบ และ true เมื่อไม่มี
- ผลเหมือนกันทุกชังก์ของต้นเดียวกัน
- โลก origin 1.1 ยังใช้ทางเดิม

### S3 · แท็กไบโอมน้ำ

**กฎใหม่** (ทดสอบแล้วกับ 3 แพ็กด้วย `biomes.py`: ไม่เปลี่ยนไบโอมวานิลลาเลย)
```
water = max(waterOf(path),
            2 ถ้า #minecraft:is_ocean หรือ #minecraft:is_deep_ocean,
            1 ถ้า #minecraft:is_beach, #minecraft:is_river, #c:is_swamp, #c:is_beach,
                  #c:is_river, #c:is_ocean, #c:is_shallow_ocean)
```
- ใช้ `max` กับกฎเดิมเสมอ ไบโอมที่เคยเป็นน้ำจะไม่กลายเป็นบก
- `#c:is_ocean` ให้ระดับ 1 (ไม่ใช่ 2) ตามที่ทดสอบ เพราะบางมอดใส่ไบโอมชายฝั่งตื้นลงแท็กนี้ ถ้าเจ้าของอยากให้เป็น 2 ต้องรัน `biomes.py` ซ้ำ
- **ห้าม** `#c:is_wet` และ `#c:is_wet/overworld` (ดู F4)
- ใช้ `TagKey.create(Registries.BIOME, ...)` ตรงๆ แท็กที่ไม่มีใครประกาศจะว่างเฉยๆ ไม่ error · ฝั่ง Fabric / NeoForge ไม่ต้องพึ่ง `ConventionalBiomeTags`

**ที่แก้**
1. `Worldgen.biomes()` → `water()` เปลี่ยนจาก `waterOf(path)` เป็น `waterOf(holder)` ที่ใช้กฎบน เมื่อเปิดกฎแท็ก
   - แคชผลต่อ `Holder` ใน `IdentityHashMap` / `ConcurrentHashMap` (ไบโอมมีไม่กี่ร้อยตัว)
2. **ผูกรุ่นโลก:** กฎแท็กใช้เฉพาะโลก origin ≥ 1.2.0
   - ต้นแบบมีอยู่แล้ว: `ExpeditionWorldOrigin.loaded()` เรียก `BasinLayout.useRules(rules(origin))` และ `Key` ของ cache มี `rules` อยู่แล้ว
   - เพิ่มค่ากฎน้ำ (`WaterRule.PATH / TAGS`) ใน `Rules` หรือใน `Key` เพื่อไม่ให้ layout ที่สร้างด้วยกฎหนึ่งถูกใช้กับอีกกฎ
3. ลำดับตอนโหลดโลก: `useBiomes` กับ `useRules` ต้องตั้งก่อนชังก์แรก และล้าง cache ทั้งคู่ ให้ตรวจลำดับใน `YggdrasilCommon` ของทั้ง 4 target

**test**
- `BasinLayout.waterOf` (path) เดิมผ่าน
- กฎแท็กกับไบโอมวานิลลาทั้งหมดได้ผลเท่ากฎ path (ใช้ registry ที่ test มี หรือรายชื่อที่ฝังไว้ใน test)
- `Key` ต่างกันเมื่อกฎต่างกัน
- โลก origin 1.1 ใช้ PATH

### S4 · นโยบายโครงสร้างในแอ่ง

**แท็กใหม่** (ทั้ง 1.21.1 และ 26.4)
- `#yggdrasil:allowed_in_basin` — เกิดในแอ่งได้เสมอ · ค่าเริ่มต้น `["#minecraft:eye_of_ender_located"]`
- `#yggdrasil:blocked_in_basin` — ห้ามเสมอ ชนะทุกข้อ · ค่าเริ่มต้น `[]`

**ลำดับใน `Worldgen.keep()`** (ใช้ทั้งใน `allowStructure` และ `blockedStart` ที่ StructureCheckMixin เรียก จึงแก้จุดเดียวแล้ว `/locate` กับของจริงตรงกัน แต่ต้องมี test ยืนยัน · หมายเหตุ: ทั้งสองจุดไม่ได้รับ `ServerLevel` จึงต้องอ่านสถานะรุ่นโลก 1.2 จาก flag ของ Overworld ปัจจุบันใน `ExpeditionWorldOrigin` แบบเดียวกับ `BasinLayout.rules()` และล้างค่าตอน unload)
1. `blocked_in_basin` → ตัด
2. `allowed_in_basin` หรือ `sink_under_basin` → เก็บ
3. namespace `minecraft` → ตัด (เหมือน 1.1)
4. namespace อื่น:
   - โลกก่อน 1.2 → เก็บ (เหมือน 1.1)
   - โลก 1.2 → **รอเจ้าของตัดสิน** (ข้อ 9.1) · ข้อเสนอคือตัด แล้วให้คนทำแพ็กใส่ `allowed_in_basin` เอง

**ทำไมต้องผูกรุ่นโลก** ทั้งที่ start ถูกตัดทั้งก้อน (ไม่เกิดครึ่งๆ): ให้โลกเก่าทำตัวเหมือน 1.1 ทุกอย่าง เข้าใจง่าย และ `/locate` ในโลกเก่าไม่เปลี่ยนคำตอบ

**ตัวอย่างจากแพ็ก** (ไว้ใช้ใน guide และในการลองในเกม)
- Craftoria: `dungeons_arise:*`, `structory:*`, `structory_towers:*` → ถูกตัดถ้าเลือกค่าเริ่มต้น "ตัด"
- Tensura: `ctov:*` (หมู่บ้าน), `yeehaw_towns:*` → ถูกตัด จะให้เกิดในแอ่งได้ ต้องใส่ `allowed_in_basin`
- Fantasy: `nova_structures:end_castle` อยู่ใน eye_of_ender_located แต่เป็น End → ไม่เกี่ยว (แอ่งมีแค่ Overworld)

**ข้อควรระวัง** แท็ก `allowed_in_basin` ที่อ้าง id ของมอดที่ไม่ได้ลงจะทำให้ datapack โหลดไม่ขึ้น ใน guide ต้องสอนให้ใช้ `{"id": "...", "required": false}`

**test**
- ตาราง 6 กรณีของ `keep()`: blocked, allowed, sink, minecraft, modded × โลก 1.1, modded × โลก 1.2
- StructureCheckMixin ได้คำตอบเท่ากับ `keep()`

### S5 · `/yggdrasil info` (OP 2)

พิมพ์ข้อมูลที่คนทำแพ็กต้องใช้ตอนแก้ปัญหา ไม่มีอะไรให้ตั้งค่า:
- รุ่นมอด และรุ่นที่สร้างโลก (`world_origin`) พร้อมรายการฟีเจอร์ที่เปิด (towns, canopy, heartwood, modpack rules)
- กฎน้ำที่ใช้ (PATH / TAGS) และไบโอมมอดที่ถูกนับเป็นน้ำ (จำนวน + 10 ตัวแรก)
- โครงสร้างใน `sink_under_basin`, `allowed_in_basin`, `blocked_in_basin` ที่มีจริงใน registry
- placement ของ Stronghold ที่เจอ (concentric / ชื่อ type อื่น) เช่นบอกว่า "betterstrongholds:stronghold → betterstrongholds:stronghold placement"
- ขนาด cache ปัจจุบัน (BasinLayout, CanopyWalk, Heartwood)

ข้อความใช้ lang key (en_us + th_th) · test ใน `CommandTreeTest` ว่ามี node `info` และต้องใช้สิทธิ์ 2

### S6 · Cache (แก้เล็ก)

1. `BasinLayout.of()`: เปลี่ยนเป็นค่าที่สร้างนอก lock
   ```java
   BasinLayout made = new BasinLayout(seed, basin, r);
   BasinLayout raced = CACHE.putIfAbsent(key, made);
   return raced != null ? raced : made;
   ```
   ยอมคำนวณซ้ำได้ในกรณีชนกันน้อยครั้ง แลกกับไม่บล็อก bin
   - ทางเลือก: `ConcurrentHashMap<Key, Lazy>` ที่สร้างครั้งเดียวด้วย `synchronized` ใน Lazy
2. แทน `clear()` ทั้งก้อนด้วยการลบเฉพาะรายการที่ไม่ใช่ของแอ่งที่เพิ่งขอ หรือเพิ่มเพดานเป็น 256 (ข้อมูลต่อแอ่งเล็ก) — เลือกแบบง่ายที่สุดที่ test ผ่าน
3. `CacheConcurrencyTest`: 16 เธรด × 50 แอ่งแบบสุ่ม ขอ `BasinLayout.of` + `CanopyWalk` + `HeartwoodPlan`
   - ผลต้องเท่ากับแบบเธรดเดียว (เทียบ hash ของ layout)
   - ไม่มี exception
   - ขนาด cache ไม่เกินเพดาน
4. **ไม่ทำ** per-dimension state (`enabledDimensions`) ใน 1.2 แอ่งมีแค่ Overworld

### S7 · เอกสารและเครื่องมือสำหรับคนทำแพ็ก

**`docs/MODPACK-GUIDE.md`**
- ตารางทุก id ที่แพ็กใช้ (ตรวจกับ `src/main/resources/data/yggdrasil/` แล้ว ณ 15 ธ.ค. 2026):
  - structure: `yggdrasil:rootbank_village`, `rootbank_town`, `rootbank_port`
  - แท็ก structure: `#yggdrasil:rootbank` + ใหม่ `allowed_in_basin`, `blocked_in_basin`, `sink_under_basin`
  - แท็ก block / item: `#yggdrasil:wood`, `#yggdrasil:slow_burning` (block) · `#yggdrasil:wood` (item)
  - แท็กไบโอม: `#yggdrasil:has_structure/rootbank_village` · ไบโอม `yggdrasil:basin`
  - ไอเท็มและบล็อกใหม่ของ 1.1: `yggdrasil:root_key` (ไอเท็มลงทะเบียนเอง อ้างด้วย id นี้ตรงๆ ใน KubeJS / LootJS ได้เลย), `yggdrasil:yggdrasil_wood`, `stripped_yggdrasil_wood`, `yggdrasil_planks`, `yggdrasil_stairs`, `yggdrasil_leaves`
- loot table: `chests/heartwood/{key,common,secret_dry,secret_sap,secret_subroot}`, `spawners/heartwood/reward`, `vaults/heartwood/root`, `chests/rootbank/{abandoned_landing,archive,cargo,manor,old_landing,old_landing_key,trade_hall}`
- advancement (สำหรับ FTB Quests "Advancement task"): `yggdrasil:heartwood/root`, `heartwood/enter_heartwood`, `heartwood/root_key`, `heartwood/open_vault`, `heartwood/secret_room`
- ตัวอย่าง:
  1. datapack: เพิ่ม Dungeons Arise ลง `allowed_in_basin` แบบ `required: false`
  2. KubeJS (Craftoria ใช้ `kubejs/data`): วางไฟล์แท็กเดียวกันที่ `kubejs/data/yggdrasil/tags/worldgen/structure/allowed_in_basin.json`
  3. LootJS: เพิ่มไอเท็มของแพ็กลง `yggdrasil:vaults/heartwood/root`
  4. แท็กไบโอม: ใส่ไบโอมน้ำของมอดที่ยังไม่ติดแท็กลง `#c:is_swamp` หรือ `#minecraft:is_river`
  5. FTB Quests: เควสต์ "เข้า Heartwood" ผูก advancement `yggdrasil:heartwood/enter_heartwood`
- คำเตือน: ถอดมอดออกแล้วลำต้นหาย (มีใน README แล้ว), ต้องเริ่มโลกใหม่จึงจะได้กฎ 1.2, ห้ามใช้ `c:is_wet`

**`docs/COMPAT-MATRIX.md`** เริ่มด้วย 3 แพ็กในข้อ 2.1 คอลัมน์: แพ็ก, รุ่น loader, มอดที่เกี่ยว + รุ่น, ผลสแกน, ผลลองในเกม, วันที่, ผู้ทดสอบ

**`tools/modpack-scan/`** ย้าย `scan.py`, `strs.py`, `biomes.py` จาก `.scratch` พร้อม README สั้น
- รันกับโฟลเดอร์ instance ได้ทันที อ่านอย่างเดียว ไม่ decompile
- ห้ามเก็บ JAR ของคนอื่นลง repo

---

## 6. ลำดับทำงานและ PR

1. รอ `feat/1.1-heartwood` (PR #17) ผ่านการลองในเกมและ merge ก่อน
2. **PR-A `fix/1.1.1-modpack-boot`** จาก main: S0 + S1 → ปล่อย 1.1.1
3. **PR-B `feat/1.2-modpack-rules`**: S2 + S3 + S4 + `ExpeditionWorldOrigin.MODPACK`
4. **PR-C `feat/1.2-modpack-tools`**: S5 + S6 + S7
5. ปล่อย 1.2.0 หลังเจ้าของลองตามข้อ 8 ครบ

แต่ละ PR แยกเพื่อให้ Dot รีวิวทีละเรื่อง และให้ 1.1.1 ออกได้เร็วโดยไม่ต้องรอเรื่องรุ่นโลก

---

## 7. เกณฑ์ผ่านอัตโนมัติ

1. คอมไพล์ผ่านกับ NeoForge 21.1.249 และ 21.1.268
2. ไม่มี `@Redirect` / `@Overwrite` ในแพ็กเกจ mixin (test S1.3)
3. `checkPlannerBaseline`, `checkIntegrationBaseline`, `checkOfflineVillage`, `checkCanopy`, `checkBoatPassage`, `checkHeartwoodWalk` และ `checkPerfAndSaveAudit` **ไม่ขยับ** (โลกวานิลลาและโลก 1.1)
4. test S2.5, S3, S4 (ตาราง 6 กรณี), S5 (`CommandTreeTest`), S6 (`CacheConcurrencyTest`) ผ่าน
5. `DataPackCheck26_4`, `IntegrationBaselineCheck` และตัวนับไฟล์อัปเดตตามแท็กใหม่ 3 ไฟล์
6. คำสั่งทั้ง 4 target:
   - NeoForge 1.21.1: `./gradlew build verifyLoaderSeparation verifyModJar`
   - Fabric 1.21.1: `cd ports/fabric-1.21.1 && ./gradlew build verifyModJar`
   - Fabric 26.4: `cd ports/fabric-26.4 && ./gradlew check`
   - NeoForge 26.4: `cd ports/neoforge-26.4 && ./gradlew check`

---

## 8. ลองในเกม (เจ้าของทำ หลังโค้ดเสร็จ)

ทำบนสำเนาของแพ็ก ไม่ใช่ instance ที่เล่นอยู่ ใส่ JAR ของเราลง `mods/` แล้วสร้างโลกใหม่

**Tensura (StructBlend, NeoForge 21.1.265)** — ทดสอบ S0 + S1
- [ ] บูตถึงเมนูหลักได้ ไม่มี mixin error ใน `latest.log` (ค้น `yggdrasil` และ `structblend`)
- [ ] `/yggdrasil locate` ไปแอ่ง → ไม่มีโครงสร้างวานิลลาในแอ่ง
- [ ] `/locate structure betterstrongholds:stronghold` ใกล้แอ่ง → ห้องพอร์ทัลสมบูรณ์ ไม่โดนรากหรือลำต้นทับ
- [ ] ไบโอม `regions_unexplored:marsh` / `bayou` ที่ติดขอบแอ่ง → ขอบไม่ยกสันดินกั้นน้ำ

**Craftoria (NeoForge 21.1.249, C2ME, Tectonic)** — ทดสอบ S0 + S2 + S3 + S4
- [ ] บูตได้ (พิสูจน์ช่วงรุ่น NeoForge ใหม่)
- [ ] `/yggdrasil info` แสดงกฎ TAGS, ไบโอมน้ำของ biomeswevegone และ placement ของ YUNG's
- [ ] Chunky pre-gen รัศมี 2,500 บล็อกรอบแอ่งหนึ่ง (มี C2ME) → ไม่แครช ไม่มี exception ของ yggdrasil ใน log
- [ ] ขอบแอ่งตรงรอยต่อกับ Tectonic ไม่มีกำแพงชังก์ขาด
- [ ] หา Dungeons Arise / Structory ใกล้แอ่ง → ทำตามค่าเริ่มต้นที่เจ้าของเลือก

**Fantasy MC (Fabric)** — ทดสอบพอร์ต Fabric
- [ ] บูตได้ · `/yggdrasil info` ทำงาน
- [ ] ไบโอม `natures_spirit:marsh`, `clifftree:kelp_forest` ติดขอบแอ่ง → ขอบถูกต้อง
- [ ] ดู `natures_spirit:white_cliffs` (ผลบวกลวงที่สงสัย) ว่าขอบยังดูดีไหม

**ทุกแพ็ก**
- [ ] เปิดโลก 1.1 เดิม (ถ้ามี) → `/yggdrasil info` บอกกฎเดิม เดินไปชังก์ใหม่ที่ต่อจากขอบแอ่งเก่า ไม่มีรอยขาด
- [ ] เซิร์ฟเวอร์ 2 คนลง Heartwood พร้อมกัน → Trial Spawner และ Root Vault ทำงานต่อคน

ผลทั้งหมดบันทึกลง `COMPAT-MATRIX.md`

---

## 9. รอเจ้าของตัดสินใจ

1. **โครงสร้างของมอดอื่นในแอ่ง (โลก 1.2):** ตัดเป็นค่าเริ่มต้น แล้วให้คนทำแพ็กเปิดด้วย `allowed_in_basin` (ข้อเสนอ หลักฐาน: Dungeons Arise, Structory, CTOV อยู่ในแพ็กจริงและจะเกิดลอยในแอ่ง) หรือคงแบบ 1.1 ที่ปล่อยทั้งหมด แล้วให้คนทำแพ็กตัดเองด้วย `blocked_in_basin`?
2. **ปล่อย 1.1.1 แยกก่อนไหม** (S0 + S1 ไม่เปลี่ยนโลก ช่วยให้ลงแพ็ก NeoForge ได้ทันที) ข้อเสนอคือปล่อย
3. **NeoForge ขั้นต่ำ:** 21.1.249 (ข้อเสนอ คอมไพล์ผ่านแล้ว) หรือจะลองต่ำกว่านี้
4. **`spacingMultiplier`:** ย้ายไป 1.3 ตามข้อเสนอ หรือยังอยากได้ใน 1.2
5. **Stronghold ของมอดในโลก 1.1:** ยอมให้ sink ทำงานกับโลกเก่าด้วย (ข้อเสนอ เพราะมีผลแค่ start ใหม่) หรือผูกรุ่นโลกให้เข้มทั้งหมด

---

## 10. ตัดออกจากร่างแรก และเหตุผล

| ร่างแรก | ตัดสิน | เหตุผล |
|---|---|---|
| `config/yggdrasil-basin.json` | ตัด | ทุกค่าที่เหลือทำได้ด้วย datapack แล้ว · ไฟล์ config ต้องดูแล 4 loader และเก็บลงเซฟ · `townChance`, `ruinChance` เปลี่ยนรูปโลก จึงต้อง snapshot เหมือน spacing |
| `spacingMultiplier` 1..4 | ย้ายไป 1.3 | ดู F8 · ถ้าทำต้องเป็น gamerule / ค่าที่บันทึกตอนสร้างโลกเท่านั้น และต้องแก้ codec `BasinVillagePlacement` ให้อ่านค่าต่อโลก |
| `enabledDimensions` | ตัด | แอ่งออกแบบสำหรับ Overworld · มิติมอดมี generator ของตัวเอง |
| `spawnerMobMultiplier`, `expeditionMapEmeralds` | ตัด | แก้ได้ด้วย datapack (trial spawner config / loot table) และ KubeJS trade |
| LRU cache เต็มรูปแบบ | ลดเหลือ S6 | ดู F7 |
| `c:is_wet_overworld` | ตัด | ดู F4 |
| `@WrapOperation` ใน StructureMixin | เปลี่ยนเป็น `@Inject` | ดู F2 |

---

## ภาคผนวก · หลักฐานที่ใช้

- ไฟล์ผลสแกน: `.scratch/modpack-scan/Craftoria.json`, `Tensura_Neo_Otherworld.json`, `Fantasy_MC_Fabric.json`
- รุ่น MixinExtras: `~/.gradle/caches/modules-2/files-2.1/net.neoforged/neoforge/<ver>/*.module`
- Fabric wiki (Mixin redirect): `@Redirect` ต่อซ้อนกันไม่ได้ · ยังไม่มีเอกสารยืนยันว่า `@WrapOperation` อยู่ร่วมกับ `@Redirect` ของมอดอื่นได้
- โค้ดของเรา: `Worldgen.java` (`keep` ~631, `sinkStronghold` ~588, `portalRooms` ~619, `biomes` ~63), `RiverJournal.java` (`clearOfStrongholds` ~53), `BasinLayout.java` (`waterOf` ~24, `of` ~127), `ExpeditionWorldOrigin.java`
