# ส่งต่องานสาย 1.0.x · แผน 1.0.1 เดิม

อัปเดต 10 ธันวาคม 2026 · **ดำเนินงาน A → B → C → D → E → F ครบช่วงนอกเกมแล้ว** (ยังไม่เปลี่ยนเลขรุ่น `0.9.6`, ยังไม่เปิดเกม/server และยังรอเปิด clean GitHub Actions CI ด้วยสิทธิ์ `workflow`)

## สาขาและฐาน

- **สาขาแผนเอกสาร:** `docs/1.0.1-multiversion-plan` (ฐาน `main` ที่ `e254fc6`)
- **สาขางาน A–B:** `feat/1.0.1-baseline-and-build` (ฐาน `main` `e254fc6`, push แล้ว)
  - `3620b5b` — งาน A: Baseline & fixtures 0.9.6 (`docs/baseline/BASELINE-0.9.6.md`, `tools/baseline/*`)
  - `7e96b99` — งาน B: Gradle Wrapper `9.2.1` + ModDevGradle `2.0.150` + `verifyModJar` + QA tasks + `docs/ci/mod-build.yml`
  - `39f7a6f` — แก้ตามรีวิว: เสริม `verifyCanopyChunkReplay` (per-chunk replay + `nearTree` + ownership + build height) และอัปเดต `docs/DEVELOPMENT.md` / `BASELINE-0.9.6.md`
- **สาขางาน C–F (ซ้อนบน A–B):** `feat/1.0.1-multiloader-and-ports` (push แล้ว)
  - `6da424c` — **งาน C:** แยก `src/main/java` ให้ปลอด import ของ NeoForge/Fabric (`:verifyLoaderSeparation` ผ่าน) ย้าย NeoForge adapter ไป `src/neoforge/java` และตรวจ baseline/Canopy/Village ผ่าน 100%
  - `ea9dd82` — **งาน D:** เพิ่ม **Fabric 1.21.1** (`ports/fabric-1.21.1/`, Loom `1.19.7`, Loader `0.20.1`, Fabric API `0.116.19+1.21.1`, Mojang mappings, แชร์ `src/main/java` + `src/main/resources`) พร้อม `YggdrasilFabric`, `YggdrasilFabricClient` แยกฝั่ง client, `FabricInitialSpawnMixin` (ไม่ประทับ origin ตอน LOAD), บิลด์ + remap Intermediary + `verifyModJar` ผ่าน
  - `c317843` — **งาน E:** เพิ่ม `tools/audit/PerfAndSaveAudit.java` (`:checkPerfAndSaveAudit`), แก้ `BasinLayout.useVillages` ให้ล้าง cache เมื่อสลับค่า, เพิ่ม `BasinLayout.clearWorldContext()` และ `CanopyWalk.clearCache()` ตอน unload โลก (ตรวจ `layout_gc=true, tree_gc=true`, Origin/Map/Lectern NBT round-trip ผ่าน, วัด cold/warm p50/p95/max ครบ)
  - `7108542` — **งาน F:** เพิ่ม **Fabric 26.4** (`ports/fabric-26.4/`, Gradle `9.8.2`, `net.fabricmc.fabric-loom` `1.19.7`, Java `25`, MC `26.4`, Fabric API `0.169.3+26.4`, แชร์ pure planner 8 ไฟล์จาก `src/main/java` ผ่าน `syncPurePlanner`) พอร์ต API 1.21.2–26.4 ครบทุกจุด และเขียนตารางสถานะ + ประเมิน NeoForge 26.4 (`26.4.0.4-beta`) / Forge ใน `docs/ports/PORT-STATUS-MATRIX.md`
  - `3add8f0` — **แก้ตามรีวิว A–F (`Yggdrasil-1.0-AF-RESULT-7108542.md`):**
    - **P1 (Fabric 26.4 data-pack):** เพิ่มไฟล์ override รูปแบบ MC 26.4 ใต้ `ports/fabric-26.4/src/main/resources/data/yggdrasil/` ได้แก่ `worldgen/biome/basin.json` (`carvers: []`, `attributes["minecraft:gameplay/natural_mob_spawns"]` ครบม็อบเดิม, `attributes["minecraft:visual/sky_color"]`, `effects` แบบ hex) และ `worldgen/processor_list/rootbank/{farm_plains,mossify_10_percent,mossify_20_percent}.json` (`output_state` รูปแบบสตริงของ 26.4) พร้อมเพิ่มตัวตรวจจริง `checkDataPack26_4` ที่โหลด JAR ที่บิลด์แล้วผ่าน MC 26.4 `RegistryDataLoader.WORLD_REGISTRIES`, `LootTable.DIRECT_CODEC` และ `StructureTemplate.load` → **ผ่าน 0 error** (`DATAPACK_26_4_CHECK OK biome=yggdrasil:basin pools=41 processors=3 loot_tables=7 structures_nbt=50`)
    - **P2 (Fabric 26.4 villager trade):** ปรับ `FabricVillagerTradeMixin` ให้จับจำนวนข้อเสนอที่เพิ่มใน `updateTrades` แล้วสุ่มแทนที่ข้อเสนอระดับ 3 ใหม่ 1 รายการด้วยโอกาส 2/4 (50%) ให้ตรงกติกา 1.21.1 ทั้งอัตราออกและจำนวนข้อเสนอใหม่ (2 รายการ) พร้อมกันซ้ำ/กันรีโหลด
    - **P2 (ความเข้มงวด `PerfAndSaveAudit`):** เพิ่ม `BasinLayout.cacheSize()` และ `CanopyWalk.cacheSize()` ตรวจขนาด cache เป็น 0 โดยตรงหลัง toggle/unload, บังคับ assert `layout_gc=true && tree_gc=true && walk_gc=true` และ assert จำนวนตัวอย่างครบ (`origin=11`, `cold/warm/canopy=45`, `map=5`, `lectern=5`) → `PERF_AND_SAVE_AUDIT OK`
    - **Reproducibility:** ทดสอบ clean rebuild ซ้ำ 2 รอบติดกันทั้ง Fabric 1.21.1 (`31e14cff...`) และ Fabric 26.4 (`461eed09...`) ได้ SHA-256 ตรงกัน 100% ทุกบิต (ส่วนต่างเดิมมาจาก `core.autocrlf=true` ของ Git บน Windows ที่เปลี่ยน LF→CRLF ตอน checkout)
- **ลิงก์เปิด PR:**
  - PR งาน A–B: `https://github.com/NoNgNoN777/YggdrasilBasinMod/pull/new/feat/1.0.1-baseline-and-build`
  - PR งาน C–F: `https://github.com/NoNgNoN777/YggdrasilBasinMod/pull/new/feat/1.0.1-multiloader-and-ports`

## ผลตรวจจริง (งาน A และ B)

### งาน A — Baseline 0.9.6 (ก่อนย้าย build)
- Reference JAR: `release/yggdrasil-basin-0.9.6.jar` · SHA-256 `d962cf9c2a3b3566993c459441e3eaf5544d105b444517caa1dbef6c3834400c` · 197 entries · canonical tree SHA-256 `524a2176e938c444b8d05657e0e8c02b1b7604d60f4e501b660f159dc6367501`
- **Layer 1 (Pure Planner, 5 seed × 25 = 125 แอ่ง, `Preview.fakeBiomes`):**
  - `0.8.2`: 59 towns (`MARKET=59`), 66 no-town, 59 docks, 9 town landings, 0 abandoned, `SPREADING=38/TIERED=41/TWIN=46`, neg/pos `80/45`
  - `0.9.4`: 85 towns (`CRAFT=31/MARKET=26/PORT=28`), 40 no-town, 85 docks, 50 town landings, 25 abandoned
  - `CHUNK_BORDER=OK`, `LIFECYCLE (A→B→C→A + Generate Structures=false)=OK`
  - `OVERALL_DIGEST`: `0cd790513309d942c4ca333c25b4b775f9433875ed1b9108f3f008a6bc068cac`
- **Layer 2 (MC 1.21.1 + NeoForge 21.1.268):**
  - Origin matrix 20 กรณี (`0.8.2`, `0.9.0`–`0.9.6`, `0.9.10`, `1.0.0`–`1.0.2`, ว่าง/null/ผิดรูป): `ORIGIN_SUMMARY digest=a69d93906bc896657361d25ae625f2f29b1b1ea4cf9f92d7672c4be23ba4e9ea`
  - CanopyWalk ครบ 3 ยุคบน 125 แอ่งจำลอง: `0.9.3/0.9.4-legacy` `68/125`, `0.9.4-towns-legacywalk` `68/125`, `0.9.5-spiral` `61/125`, `0.9.6-rooted` `44/125` (ทุกยุคตรวจ forward/reverse chunk order ผ่าน)
  - ไบโอมจริง MC 1.21.1 (`0.9.4` radius 2 = 125 แอ่ง): 79 towns (`CRAFT=26/MARKET=24/PORT=29`), 46 no-town, town landings `52→52`, abandoned `28→28`, walks 0.9.6 `45→44` (ถูก stronghold ring ตัดจริง 1 แห่งใน seed 12345), guide/cargo books `52/27`, maps `10`, landing chunk-order `80`
  - ไบโอมจริง MC 1.21.1 (`0.8.2` radius 1 = 45 แอ่ง): 15 towns, 30 no-town, town landings `4→4`, abandoned `0→0`, walks 0.9.6 `19→18`
  - Stronghold boundary: `near_dropped=4`, `far_kept=4` (`LANDING_CHUNKS=12`, `STRONGHOLD_CHUNKS=19`), `INTEGRATION_LIFECYCLE=OK`
  - `OVERALL_DIGEST`: `5f57ab00d68563936785af1f9620a8e0478b1a7b89552767c09b1e8a8781e9db`
- ชุด QA เดิมที่รันผ่านบนฐาน 0.9.6: `tools/village/test_templates.py` (3/3 OK), `tools/expeditions/check-baseline.ps1` (100/100 match 0.8.2), `BoatPassageCheck` (0.8.2: 8, 0.9.4: 54/98 = 55.1%).

### งาน B — Gradle Wrapper / ModDevGradle (หลังย้าย build)
- คำสั่งรันจริง (JDK Temurin `21.0.13.1+2`, ไม่พึ่ง `D:/minecraft`):
  - `./gradlew.bat build verifyModJar writeClasspath --no-daemon` → **BUILD SUCCESSFUL** (`yggdrasil-basin-0.9.6.jar`, 198 entries, SHA-256 `26db77b5ed5e8e2d54a3acdd37e1bacec79f2e50527c45adc0c7999218631457` คงที่เมื่อบิลด์ซ้ำ)
  - `./gradlew.bat checkPlannerBaseline checkBoatPassage checkIntegrationBaseline checkCanopy checkOfflineVillage --no-daemon` → **BUILD SUCCESSFUL** ทุก task และ **Layer 1 / Layer 2 digest ตรงกับงาน A 100% ทุกบิต**
  - `./build.ps1` → **BUILD SUCCESSFUL** บน Windows PowerShell 5.1
- เทียบ entry ของ JAR ใหม่กับ `release/yggdrasil-basin-0.9.6.jar`: ไม่มีไฟล์หาย (`only_ref: []`), เพิ่มเฉพาะ `forest/yggdrasil/ModVersion.class`, ไฟล์ resource/data/loot/structure/lang/mixin ทั้ง 120 ไฟล์ตรงกันระดับ byte และเนื้อหา `META-INF/neoforge.mods.toml` ตรงกันทั้งหมด (ต่างเฉพาะ EOL, `MANIFEST.MF` และ metadata คอมไพเลอร์ใน `.class`)

## ปัญหาที่พบและข้อจำกัดที่ยังค้าง

1. **GitHub Actions CI ยังไม่ได้รันจริง (ค้าง):** Git OAuth token บนเครื่องไม่มี `workflow` scope (`refusing to allow an OAuth App to create or update workflow '.github/workflows/mod-build.yml' without 'workflow' scope`) จึงวางไฟล์ไว้ที่ `docs/ci/mod-build.yml` ในสาขา `feat/1.0.1-baseline-and-build` — **ห้ามถือว่า clean CI ผ่านจนกว่าเจ้าของหรือบัญชีที่มี `workflow` scope จะย้ายไฟล์ไป `.github/workflows/mod-build.yml` และเห็นผลรันเขียวบน GitHub Actions**
2. **การตรวจในเกมยังไม่ได้ทำ:** ไม่ได้เปิด Minecraft client, GameTest หรือ dedicated server ตามกติกา repo
3. **ข้อสังเกตจากโค้ดสำหรับงาน C–E:** `BasinLayout.useVillages(boolean)` ไม่ได้ล้าง `BasinLayout.CACHE` ด้วยตัวเอง (พึ่งลำดับเรียก `useBiomes` ต่อท้ายใน `Yggdrasil.levelLoaded`) และ `CanopyWalk.CACHE` ใช้ `WeakHashMap<TreeShape, CanopyWalk>` จึงพึ่งการสร้าง `BasinLayout`/`TreeShape` ใหม่ตอนโหลดโลก

## งานถัดไป

1. รีวิวซ้ำบน `feat/1.0.1-multiloader-and-ports` ที่ commit `3add8f0` (รวมรัน `checkDataPack26_4` ใน `ports/fabric-26.4` และ `checkPerfAndSaveAudit` ที่ root)
2. เจ้าของหรือผู้มีสิทธิ์ `workflow` ย้าย `docs/ci/mod-build.yml` → `.github/workflows/mod-build.yml` และตรวจผล clean CI บน GitHub Actions ให้ผ่านจริง
3. หลังผ่านรีวิวและ CI แล้ว เจ้าของทดสอบในเกมและ dedicated server จริง (NeoForge 1.21.1, Fabric 1.21.1, Fabric 26.4) ก่อนตัดสินใจรวม `main` และกำหนดเลขรุ่นปล่อยจริง

---

## บริบทเดิมจากการวางแผน 10 ธันวาคม 2026

เจ้าของยืนยันผลบันได 0.9.6 ว่าโอเคและสั่งรวม main เพื่อเตรียม CurseForge แล้ว แต่ยังไม่มีหลักฐานจากหน้า public ว่า 0.9.6 ผ่าน moderation และเผยแพร่เสร็จ จึงไม่อ้างสถานะนั้น การลองบันไดไม่เท่ากับตรวจ dedicated server หรือทุกฟีเจอร์ครบ

## เอกสารหลัก

- [แผนลงมือ A–F พร้อมเกณฑ์ผ่าน](research/MULTIVERSION-1.0.1-PLAN.md#แผนลงมือจากฐาน-096)
- [หน้า concept แท็บเดิม](../concept/new-basin-concepts.html#compatibility)
- [ข้อความปล่อย 0.9.6](curseforge/CHANGELOG-0.9.6.txt)
- [ฐานไฟล์และ checksum](../release/SHA256SUMS.txt)
- [กติกาของ repo](../AGENTS.md)

## เจตนาและขอบเขต

งานเดิมคือรองรับหลายรุ่น Minecraft และ loader โดยเริ่ม NeoForge 1.21.1 เดิม → Fabric 1.21.1 → เกมรุ่นอื่น แล้วประเมิน Forge แยก รายละเอียดนี้ยังเป็นข้อเสนอจนกว่าจะเลือกคู่ปล่อย ไม่ปรับความถี่เมืองหรือเติมระบบ gameplay ใหญ่ระหว่างพอร์ต

เจ้าของเรียกงานรอบนี้ว่า “1.0” ให้ใช้แผน 1.0.1 ที่มีอยู่ต่อ ยังไม่เปลี่ยนชื่อเวอร์ชันใน metadata และไม่ประกาศว่าทุก target รองรับแล้ว

## งานวิจัยเพิ่ม 10 ธันวาคม

แผนไปถึง Minecraft 26.4 แต่ยังไม่มี target ใหม่ที่ build ผ่าน อ่านหัวข้อ “ขอบเขตรุ่นและวิธีพอร์ต” ในเอกสารหลักก่อนลงมือ: มี MDK 1.21.1, Fabric callbacks, จุดเปลี่ยน Carving 1.21.2, SavedData/map 1.21.5, serialization 1.21.6 และ toolchain 26.x ผูกกับโค้ดจริง

ข้อมูล Forge เก่าถูกแทนด้วยหน้าทางการที่พบ 26.4 / 67.0.0 ส่วน NeoForge 26.4 ยังไม่ได้ยืนยันเลข artifact อย่าคัดลอกค่าที่เดาเอง ระวัง LOAD ไม่เท่ากับการสร้างโลกใหม่ และผลไบโอมจริงข้าม Minecraft อาจต่างแม้สูตรกลางเท่ากัน

## งานแรกเมื่อสั่งเริ่ม

**A baseline/fixtures ของ 0.9.6**

1. เช็ก status/remote/HEAD รักษางานค้างและตรวจว่าฐาน main ขยับหรือไม่
2. อ่านวิธีเลือก world origin, planner cache และ constructor ของ CanopyWalk ปัจจุบันให้ครบก่อนเขียน fixture
3. เก็บ seed 12345/42/9876/2715643205197661502/-5956141534498808409 แยกจำลองกับจริงและ origin ทุกช่วง
4. เทียบ canonical block/layout digest แบบเรียงพิกัด ห้ามเทียบ zip timestamp เป็นผล worldgen
5. ส่งรายงานรวม counts ก่อน/หลังกรอง stronghold พร้อมค่าว่าง/ผิดรูปแบบของ origin และเคสที่ไม่มีทางเดิน

จากนั้นทำ B build มาตรฐาน → C แบ่งขอบเขต → D Fabric parity พร้อม E performance/save audit → F พอร์ต target เพิ่มตามแผน

## ความเสี่ยงสำคัญที่ต้องจำ

- Build เดิมยังอ่าน dependency จากเกมที่ติดตั้ง CI ปัจจุบันตรวจ preview แต่ยังไม่ compile ตัวมอดทั้งหมด
- 0.9.6 มีแบบบันไดตาม origin อย่างน้อยสามช่วง ต้องเทียบ legacy/0.9.5/0.9.6 แยกกัน ไม่บังคับ origin เดิมเป็นรุ่นใหม่
- โค้ดมี mutable world context ต้องตรวจสลับโลกและการ unload/cache ไม่ปน seed/generator
- CanopyWalk 0.9.6 ตรวจนอกเกม 44/125 แอ่งผ่าน ไม่ควรตั้งเป้า 100% จนทางไกลออกจากต้นเหมือนปัญหาเดิม
- ชื่อรุ่น/toolchain ในงานวิจัยเก่าต้องยืนยันจากแหล่งทางการใหม่ตอนเริ่ม ไม่คัดลอกเลขเวอร์ชันไปใช้ทุก target
- การย้ายเซฟข้าม Minecraft/loader ยังไม่รับรอง ใช้สำเนาทดสอบและระบุขอบเขตจริง

## วิธีส่งงาน

งานเอกสารรอบนี้อยู่สาขาเดิม ไม่รวม main อัตโนมัติ งานโค้ดและบิลด์ใช้ PR ตาม AGENTS.md การที่เจ้าของยกเว้นให้รวม 0.9.6 ตรงเข้า main ไม่ใช่การยกเว้นงานพอร์ตนี้

AI ทำ build และตรวจนอกเกมได้ การเปิด Minecraft, GameTest หรือ dedicated server ต้องมีคำสั่งเจ้าของก่อน ทดสอบเกมชุดใหญ่ส่งให้เจ้าของลองพร้อมพิกัดและขั้นทำซ้ำ

## จุดจบของรอบวางแผน

แผน A–F, dependency ระหว่างงาน, acceptance criteria, ความเสี่ยง, วิธีตรวจและรายการตัดสินใจอยู่ครบในเอกสารหลัก ลำดับแรกคือ A ยังไม่ได้ทำ A และยังไม่มี Fabric/Forge JAR จากงานนี้
