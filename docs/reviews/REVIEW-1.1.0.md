# รีวิวทั้งโปรเจ็กต์ · Yggdrasil Basin 1.1.0

- **วันที่:** 18 ธันวาคม 2026
- **ฐานที่รีวิว:** `main` คอมมิต `be84b7b` (merge PR #17) ซึ่งตรงกับคอมมิตที่ปล่อย `93a3240` ทุกไฟล์
- **สถานะ:** 1.1.0 ปล่อยบน CurseForge แล้วทั้ง 4 target
- **ขอบเขต:** โค้ดทั้งหมดใน `src/` และ `ports/`, ข้อมูลเกม (`data/`, `assets/`), build, CI และ JAR ใน `release/`
- **การแก้ไข:** เอกสารนี้ไม่ได้แก้โค้ด เป็นรายการให้เจ้าของเลือกว่าจะแก้ข้อไหนใน 1.1.1 / 1.2

---

## 0. สรุปสั้น

ภาพรวมดี ไม่พบบั๊กทำเซฟพัง ช่องปั๊มของ หรือของที่หายจาก JAR
JAR ที่ปล่อยไป build ตรงจากโค้ดที่ merge จริง และประตูลูกสูบเปลือกไม้ที่นำกลับมา ไม่ค้าง ไม่ทำงานซ้ำ และเปิดจากข้างนอกโดยไม่กดปุ่มไม่ได้

| ระดับ | จำนวน | ข้อ |
|---|---|---|
| ร้ายแรง (ควรออก 1.1.1) | 2 | R1 แครชโลก Single Biome / แพ็กที่ลบ feature (รอยืนยันในเกม) · R2 รูพื้นอุโมงค์เผยสายเรดสโตน |
| ควรแก้ | 8 | M1–M8 |
| เล็กน้อย | 14 | m1–m14 |

ลำดับที่แนะนำ:
1. ลองข้อ R1 ในเกม (ข้อ 5)
2. ออก **1.1.1** = R1 + R2 + M1 + M2 + M5 + M6 + M8
3. ที่เหลือรวมเข้า 1.2

ข้อ M1 กับ M2 มีโค้ดแก้อยู่แล้วในสาขา `feat/1.2-modpack-ready` หยิบออกมาใช้ได้เลย

---

## 1. วิธีรีวิว

แบ่งเป็น 4 ส่วน แต่ละส่วนอ่านโค้ดจริงทุกไฟล์ในขอบเขต แล้วตรวจซ้ำข้อที่มีผลต่อผู้เล่นกับไฟล์ของมอดอีกรอบ

| ส่วน | ขอบเขต | วิธี |
|---|---|---|
| Heartwood และประตู | `HeartwoodPlan`, `Heartwood`, `CanopyWalk`, test ประตูเรดสโตน, คอมมิต `d5b88bd..ac00fa2` | อ่านโค้ด + ไล่จังหวะ tick ด้วยมือ + สร้างแผนจริง 600 แผน (12 seed × 25 แอ่ง × มี/ไม่มี lookout) แล้วตรวจบล็อกทีละช่อง |
| Worldgen หลัก | `Worldgen`, `Terrain`, `Basin*`, `TreeShape`, `WorldTree`, `VillageSite`, mixin ทั้งหมด, `ExpeditionWorldOrigin`, glue ของ loader | อ่านโค้ด เน้นความแน่นอนข้ามชังก์ หลายเธรด การผูกรุ่นโลก และความต่างระหว่าง 1.21.1 กับ 26.4 |
| Build / port / JAR | `build.gradle`, metadata, CI, `release/*.jar`, `SHA256SUMS.txt` | แตก JAR ของเราเอง เทียบกับ build ใหม่จาก `main` ทุกไฟล์ + รัน build ทั้ง 4 target |
| ข้อมูลเกม | หมู่บ้าน, ไม้, loot, advancement, spawner/vault, ภาษา, การเกิดม็อบ, คำสั่ง | ไล่ทุก id ที่อ้างถึงว่ามีไฟล์จริง, เทียบคีย์ภาษา en/th, ตรวจ JSON ทุกไฟล์ |

ข้อตกลงที่ใช้: ไม่เปิดเกม ไม่รันเซิร์ฟเวอร์ ไม่แกะโค้ดของ Minecraft
ข้อที่ต้องพึ่งพฤติกรรมภายในของเกมจึงระบุว่า "รอยืนยันในเกม" พร้อมวิธีลอง

ระดับความมั่นใจ:
- **ยืนยัน** = เห็นในโค้ด / ข้อมูล / ผลสร้างแผนของเราเอง
- **น่าจะใช่** = กลไกสมเหตุสมผลแต่ต้องลองในเกม

---

## 2. ส่วนที่ตรวจแล้วผ่าน

**JAR ที่ปล่อย**
- `SHA256SUMS.txt` ตรงกับ JAR ทั้ง 12 ไฟล์
- build ใหม่จาก `main` ได้ class, `.nbt`, metadata และ mixin json เหมือน JAR ที่ปล่อยทุกไบต์ ต่างแค่การขึ้นบรรทัดในไฟล์ข้อความ (ดู m12)
- id `yggdrasil`, รุ่น `1.1.0`, license "All Rights Reserved" ตรงกับ `LICENSE` ทั้ง 4 ไฟล์
- Fabric: `environment "*"`, Java `>=21` (1.21.1) / `>=25` (26.4), แยก entrypoint main / client
- คลาสทุกตัวที่ mixin config อ้างมีอยู่ใน JAR · Fabric 1.21.1 ไม่ต้องมี refmap เพราะ Loom remap แบบ static เป้าหมายใน class เป็นชื่อ intermediary แล้ว
- ไม่มีคลาสเทสต์ / probe / tool ติดไป · JAR Fabric ไม่อ้าง `net/neoforged` และกลับกัน · ฝั่งเซิร์ฟเวอร์ไม่อ้างคลาสฝั่ง client
- ไฟล์ใน `src/main/resources` อยู่ครบใน JAR ทั้ง 4 ตัว ไฟล์ override ของ 26.4 ถูกตัวที่ใช้

**Heartwood และประตูลูกสูบเปลือกไม้**
- จังหวะเปิด: bulb สลับที่ tick 0 → ลูกสูบหน้าหดที่ 10 เปลือกถึงที่ 12 → ลูกสูบข้างหดที่ 16 ถึงที่ 18
- จังหวะปิด: ลูกสูบข้างดันที่ 6 ถึงที่ 8 → ลูกสูบหน้ายืดที่ 10
- ปุ่มกดซ้ำได้เร็วสุดราว tick 20 (ปุ่มหิน 20, ปุ่มไม้ 30 + repeater) จึงไม่มีจังหวะทับกัน ไม่ค้าง ไม่สลับสองครั้ง แม้กดทั้งสองปุ่ม
- quasi-connectivity: ลูกสูบหน้าตอนจอดอยู่ถูกจ่ายไฟได้จากบล็อกที่ไม่มีไฟเสมอในจังหวะนั้น สายจากปุ่มนอกไม่ถึงลูกสูบทั้งทางตรงและทาง QC
- สถานะเริ่มต้นตอนสร้างโลกนิ่ง (comparator, bulb, repeater ตรงกับอินพุต) · สายที่วางตอนสร้างโลกต่อ 4 ด้านแต่ไม่มีผล และเกมแก้รูปเองเมื่อไฟเปลี่ยนครั้งแรก
- จากข้างนอกจ่ายไฟให้กลไกไม่ได้ ดันประตูเข้าไปไม่ได้ (หัวลูกสูบกันไว้)
- ทั้ง 600 แผน:
  - ฝุ่น, repeater, comparator, ปุ่ม วางบนบล็อกตันทุกตัว
  - กลไกไม่โผล่ออกนอกลำต้น (`doorR` = 50–51 เสมอ)
  - ทางเข้าต่อถึง Root Hall
  - ปุ่มนอกมีที่ยึดและหน้าโล่ง
  - จำนวนลูกสูบ / หัว / repeater ถูก
- การวางบล็อกมาจากแผนเดียวแบบไม่มี block update ลำดับชังก์ไม่มีผล
- `HeartwoodPlan.java` เป็นไฟล์เดียวใช้ทั้ง 4 target · `Heartwood.java` และ `CanopyWalk.java` สองชุดต่างกันแค่ชื่อ API

**Worldgen**
- ทุกชังก์คำนวณแผนแอ่งจากเซลล์ 12,288 บล็อกของตัวเอง ชังก์ข้างเคียงได้ผลเดียวกัน
- `HashMap` ใน `patchwork` และการหาที่ตั้งเมืองไม่ขึ้นกับลำดับการวนลูป
- ฟิลด์ที่คำนวณทีหลังใน layout ให้ผลแน่นอน
- lock เข้าตามลำดับเดียวกันเสมอ (tree → town → layout) จึงไม่ deadlock
- ค่า static ถูกล้างตอน Overworld unload · cache ไม่ค้างอ้าง `ServerLevel`
- superflat, Nether และมิติของมอดถูกกันไว้ถูกต้อง
- ตั้งแต่ 1.0.1 ไม่มีการเปลี่ยนรูปแอ่งที่ไม่ผูกรุ่นโลก (เปลี่ยนแค่ชนิดไม้ และผูกรุ่นแล้ว)
- ความต่างระหว่าง 1.21.1 กับ 26.4 ที่ตรวจแล้วว่าตั้งใจ:
  - `isSoil` เพิ่มหญ้าเพราะ 26.4 เอาหญ้าออกจาก `#dirt`
  - ระบายไบโอมทีละบล็อก (26.4) / ทีละ 4×4 (1.21.1) ตามรูปแบบการเก็บที่เปลี่ยน
  - hook ความสูงพื้นฐานย้ายไป `getFirstFreeHeight`
  - `horizontal()` แทน `Direction.fromDelta`
  - อ่านไฟล์ origin รุ่นเก่าเพื่ออัปเกรดเซฟ

**ข้อมูลเกม**
- template pool, processor, NBT, jigsaw pool และ loot table ที่ NBT อ้างถึง มีไฟล์จริงครบ · `start_jigsaw_name` `yggdrasil:center` มีในทุก plaza
- ใบไม้ในเทมเพลตเป็น `persistent=true` ทุกช่อง และ swap processor คงค่านี้ไว้
- `en_us.json` กับ `th_th.json` มีคีย์ตรงกัน 48 คีย์ ไม่ซ้ำ จำนวน `%1$s` ตรงกัน · คีย์ที่โค้ดสร้างตอนรันมีครบ
- JSON ทุกไฟล์ใน `src` และ `ports` อ่านได้
- สาย advancement: basin → enter_heartwood → (root_key → open_vault, secret_room) · รูปแบบ trigger ถูกทั้งสองรุ่น
- trial spawner 4 ตัวมีทั้ง `normal_config` และ `ominous_config` ชี้ `spawners/heartwood/reward` · vault ใช้กุญแจ `yggdrasil:root_key` และ loot `vaults/heartwood/root`
- loot ของบล็อก: กรรไกร / silk touch / survives_explosion ถูก
- ค่าไฟ: ไม้ 0/10, ใบ 0/20, ลำดับอาร์กิวเมนต์ฝั่ง Fabric ถูก · เชื้อเพลิง 600 ทุก loader · `#yggdrasil:wood` ไม่อยู่ใน `#minecraft:logs` ตามที่ตั้งใจ
- `/yggdrasil` ต้อง OP ระดับ 2 ทุกรุ่น · การแลกแผนที่ (14 มรกต + เข็มทิศ, 12 ครั้ง) ไม่มีช่องโกง
- ลำดับ event: `LevelEvent.Load` / Fabric LOAD เกิดก่อน `setInitialSpawn` และก่อนชังก์รอบจุดเกิดทุก loader จึงบันทึกรุ่นโลกทันก่อนสร้างชังก์แรก

---

## 3. ร้ายแรง

### R1 · อาจแครชตอนวาง feature ในโลก Single Biome และในแพ็กที่ลบ feature วานิลลา
- **ระดับ:** ร้ายแรง (เซิร์ฟเวอร์แครช) · **ความมั่นใจ:** น่าจะใช่ รอยืนยันในเกม
- **ที่:** `src/main/java/forest/yggdrasil/mixin/DecorationMixin.java:23-30` (26.4 เหมือนกัน) + `src/main/resources/data/yggdrasil/worldgen/biome/basin.json`
- **กลไก:**
  - ตอนวาง feature เกมสร้างดัชนี feature ต่อขั้นจากไบโอมที่ biome source สร้างได้เท่านั้น
  - `DecorationMixin` ใส่ไบโอมแอ่งกลับเข้าชุดที่จะวาง
  - ถ้า feature ของไบโอมแอ่งไม่มีอยู่ในไบโอมอื่นของโลกเลย ดัชนีของมันจะเป็น −1 แล้วการดึง feature ที่ −1 จะโยน exception
- **feature ของไบโอมแอ่งที่เสี่ยง** (อ่านจาก `basin.json`):
  - ขั้น 9: `flower_meadow` (มีแค่ meadow), `forest_flowers`, `patch_waterlily` (swamp), `patch_sugar_cane`
  - ขั้น 6: `underwater_magma`, `disk_clay`, `disk_gravel` (ทะเล/แม่น้ำ)
  - ขั้น 3: `monster_room`
- **สถานการณ์ที่เจอ:**
  1. สร้างโลกแบบ Single Biome เช่น plains · Overworld ยังเป็น noise generator แอ่งจึงยังเกิด แต่ plains ไม่มี `flower_meadow` / `patch_waterlily` / `underwater_magma`
  2. แพ็กที่ลบ feature วานิลลาออกจาก `#minecraft:is_overworld` (มอดเปลี่ยนแร่ที่ใช้ `neoforge:remove_features` หรือ Fabric `BiomeModifications`) · `yggdrasil:basin` ไม่อยู่ในแท็กนี้ จึงยังมี feature นั้นค้าง ขณะที่ไบโอมอื่นไม่มีแล้ว
- **วิธียืนยัน** (ข้อ 5.1)
- **วิธีแก้ที่แนะนำ:**
  - ทางหลัก: ใน `DecorationMixin` ใส่ไบโอมแอ่งกลับก็ต่อเมื่อทุก feature ของมันมีในดัชนีของขั้นนั้น หรือหลีกเลี่ยงด้วยการวาง feature ของแอ่งเองเฉพาะตัวที่ดัชนีรู้จัก
  - ทางเสริม: เพิ่ม `yggdrasil:basin` ลง `#minecraft:is_overworld` ให้มอด biome modifier ลบ feature จากไบโอมแอ่งด้วย (ต้องตรวจว่าแท็กนี้ไม่ทำให้โครงสร้างวานิลลาเลือกไบโอมแอ่ง)
  - ทำ test นอกเกม: ไบโอมแอ่ง + biome source ไบโอมเดียว ต้องไม่ใส่ feature ที่ไม่มีดัชนี

### R2 · ต้นที่ไม่มี Canopy Walk: พื้นอุโมงค์ทางเข้ามีรูเผยสายเรดสโตน ถมแล้วปุ่มนอกใช้ไม่ได้
- **ระดับ:** ร้ายแรง (ทางเข้าเดียวของต้นเสียได้ง่าย) · **ความมั่นใจ:** ยืนยัน (75 จาก 75 แผนที่ไม่มี lookout)
- **ที่:** `src/main/java/forest/yggdrasil/HeartwoodPlan.java:1473-1479` พิกัด `(dr, w, h)` นับจากประตู
  - `:1473` ตั้ง `(-9, +1, 0)` เป็น AIR
  - `:1476` ตั้ง `(-9, +2, 1)` เป็น AIR
  - `:1479` ตั้ง `(-9, +3, 2)` เป็น AIR (ช่องเว้าในผนังสำหรับสายขาขึ้น)
- **ที่มา:** อุโมงค์ด้านในยาวจาก rr=13 ถึง doorR−4 ดังนั้น dr=−9 อยู่ในทางเดิน และ w=+1 คือเลนขวา ผลคือรูพื้น 1×1 กับช่องเว้าระดับเท้าที่ผนังขวา มองเห็นฝุ่นเรดสโตน `(-9,1,-1)`, `(-9,2,0)`, `(-9,3,1)`
- **ผลในเกม:**
  - สายเฉียงผ่านช่องอากาศนี้เป็นทางเดียวที่ต่อปุ่มไม้นอกลำต้นไปยัง copper bulb
  - ผู้เล่นถมรู ถมช่อง เทน้ำ หรือทุบฝุ่น → สายขาด → ปุ่มนอกใช้ไม่ได้
  - ต้นที่ไม่มี Canopy Walk มีประตูรากเป็นทางเข้าทางเดียว ครั้งต่อไปต้องขุดเข้า
  - ปุ่มหินด้านในยังใช้ได้ ผู้เล่นไม่ติดอยู่ข้างใน
- **ต้นที่มี lookout:** ไม่มีสายนี้ พื้นเป็นไม้กระดานปกติ
- **ทำไมไม่มีใครเจอ:** `HeartwoodWalkCheck` ข้ามช่องที่อยู่ภายใน 8 บล็อกจากประตูตอนตรวจรั่ว และ JUnit ไม่ได้ตรวจสิ่งที่มองเห็นจากในอุโมงค์
- **วิธีแก้ที่แนะนำ:**
  - ย้ายสายขาขึ้นไปหา bulb ไปไว้หลังผนังด้านนอกเลนเดิน (w ≥ 3) หรือใต้พื้นทั้งเส้น แล้วจ่ายเข้า bulb ด้วย repeater / บล็อกตันแทนการเดินเฉียง
  - เพิ่มเกณฑ์ใน `HeartwoodWalkCheck` และ `HeartwoodTest`: ห้ามช่องอากาศในอุโมงค์ติดกับบล็อกกลไกเรดสโตน (ไม่มีข้อยกเว้น 8 บล็อกสำหรับกลไก)
- **โลกที่สร้างแล้ว:** เป็นการเปลี่ยนรูปแผนของ Heartwood ต้องผูกรุ่นโลก (`code(1,1,1)`) หรือยอมรับว่าต้นในชังก์ที่ยังไม่สร้างของโลก 1.1.0 จะต่างไป · แผนทั้งต้นถูกวางพร้อมกันตามชังก์ที่ลำต้นแตะ ถ้าต้นสร้างเสร็จแล้วก็ไม่กระทบ แต่ต้นที่สร้างไปครึ่งเดียวจะได้สองแบบ จึงแนะนำผูกรุ่นโลก

---

## 4. ควรแก้

### M1 · NeoForge ขั้นต่ำ 21.1.268 สูงเกินจำเป็น
- **ความมั่นใจ:** ยืนยัน
- **ที่:** `gradle.properties` → `neo_version_range=[21.1.268,21.2)` → `neoforge.mods.toml`
- **ผล:** แพ็กจริงที่ใช้ 21.1.249 (Craftoria) และ 21.1.265 (Tensura Neo Otherworld) โหลดมอดไม่ได้
- **ที่มา:** ค่านี้มาพร้อมการย้ายไป ModDevGradle (`fe9c6be`) เป็นรุ่นที่ใช้ build ไม่ได้มาจาก API ที่ต้องใช้
- **หลักฐาน:** `./gradlew compileJava -Pneo_version=21.1.249 --rerun-tasks` ผ่าน (loader 4.0.44 อยู่ใน `[4,5)`)
- **ยังต้องลอง:** บูตเกมจริงบน 21.1.249 หนึ่งครั้ง
- **แก้แล้วใน:** `feat/1.2-modpack-ready` (`[21.1.249,21.2)` + CI คอมไพล์กับรุ่นขั้นต่ำ)

### M2 · `@Redirect` ชนกับมอดอื่นได้
- **ความมั่นใจ:** ยืนยัน (ชนกับ StructBlend 1.0.3 จริง)
- **ที่:**
  - `src/main/java/forest/yggdrasil/mixin/StructureMixin.java:23` (`Structure.generate` ใน `tryGenerateStructure`)
  - `src/main/java/forest/yggdrasil/mixin/DecorationMixin.java:24` และ `ports/common-26.4/.../mixin/DecorationMixin.java:24` (`Set.retainAll`)
- **ผล:** `structblend-1.0.3.jar` (อยู่ใน Tensura Neo Otherworld) `@Redirect` คำสั่งเดียวกับ `StructureMixin` ของ 1.21.1 · Mixin ไม่ให้สองมอด redirect จุดเดียวกัน และ config ตั้ง `defaultRequire: 1` จึงน่าจะแครชตอนบูต
- **แก้แล้วใน:** `feat/1.2-modpack-ready` (`StructureMixin` → `@Inject` ใน `Structure.generate` แบบ 26.4 · `DecorationMixin` → `@WrapOperation` · test กัน `@Redirect`)

### M3 · CI ไม่ได้ทดสอบฝั่ง 1.21.1 ตอนรันจริง
- **ความมั่นใจ:** ยืนยัน
- **ที่:** `.github/workflows/mod-build.yml`, `tools/village/forest/yggdrasil/VillageDataCheck.java:310-316`
- **รายละเอียด:**
  - JUnit 25 ตัว (รวม `MixinApplyTest` และ test ประตูใน `HeartwoodTest`) อยู่ใน `ports/common-26.4/src/test` รันเฉพาะ job 26.4 · โปรเจ็กต์รากไม่มี test source set
  - job Fabric 1.21.1 แค่คอมไพล์และตรวจ JAR ไม่มีอะไรตรวจว่า mixin 8 ตัว (`defaultRequire: 1`) apply ได้ ถ้าพังจะรู้ตอนเปิดเกม
  - ฝั่ง 1.21.1 ตรวจข้อมูลด้วยตัวอ่านของเกมแค่ loot หีบ Rootbank 6 ไฟล์ · ข้อมูลใหม่ของ 1.1 (loot heartwood / vault / spawner / บล็อก, recipe 3, advancement 8, แท็ก) ไม่ถูกตรวจ
  - เทียบกับ `DataPackCheck26_4` ที่อ่าน loot 19, recipe 3, advancement 8 และ `.nbt` 55 ไฟล์ของ 26.4
- **แก้:**
  - เพิ่ม DataPackCheck ฝั่ง 1.21.1 ทำแบบเดียวกับ 26.4
  - ให้ test ที่เป็นตรรกะล้วน (ประตู, แผน Heartwood) รันในโปรเจ็กต์รากด้วย
  - ถ้าทำได้ เพิ่ม mixin apply test ของ 1.21.1

### M4 · changelog บน CurseForge อ้างการทดสอบเกินจริง
- **ความมั่นใจ:** ยืนยัน
- **ที่:** `docs/curseforge/CHANGELOG-1.1.0.txt` (หัวข้อ Validation), `release/README.md`
- **ที่เขียน:** ทั้ง 4 target ผ่าน JUnit 25 ตัว, HeartwoodWalkCheck 100 แอ่ง และ DataPackCheck
- **ความจริง:** JUnit รันเฉพาะ 26.4 · HeartwoodWalkCheck รันเฉพาะ NeoForge 1.21.1 (โค้ดแผนใช้ร่วมกันทั้ง 4 target ผลจึงใช้แทนกันได้ แต่ข้อความควรตรง) · DataPackCheck เฉพาะ 26.4
- **แก้:** ปรับข้อความในหน้า 1.1.0 บน CurseForge และ `release/README.md`

### M5 · Slime เกิดกลางวันบนพื้นแอ่งและในเมือง Rootbank
- **ความมั่นใจ:** ยืนยัน (จากกฎ slime chunk ของวานิลลาที่รู้กันทั่วไป และความสูงของพื้นแอ่ง)
- **ที่:** `src/main/resources/data/yggdrasil/worldgen/biome/basin.json:165` และ `ports/common-26.4/.../basin.json:81` (slime น้ำหนัก 100 ลอกมาจาก plains)
- **กลไก:** พื้นแอ่งอยู่ราว Y 4–10 (หุบ Y 22–28) ตาม `BasinLayout.floorY` = `waterY` (4–6) + 0–4 · slime chunk ให้ slime เกิดใต้ Y 40 ได้ทุกระดับแสง
- **ผลในเกม:** ราว 1 ใน 10 ชังก์มี slime โผล่บนหญ้ากลางวัน รวมในเมืองที่สว่าง แล้ว iron golem ไปสู้
- **แก้:** เอา slime ออกจาก `basin.json` (ทั้งสองรุ่น) · ไบโอมแอ่งเป็นป่าโล่ง ไม่ใช่หนองน้ำ

### M6 · ไอเท็มทั้ง 6 ชิ้นไม่อยู่ในแท็บ creative
- **ความมั่นใจ:** ยืนยัน (ไม่มี `BuildCreativeModeTabContentsEvent` หรือ `ItemGroupEvents` ในโค้ดเลย)
- **ผล:** ไม้ Yggdrasil, ไม้ลอกเปลือก, ไม้กระดาน, บันได, ใบ และ Root Key หาไม่เจอในโหมดสร้างสรรค์และช่องค้นหา ได้แค่ `/give` กับคลิกกลาง
- **แก้:**
  - NeoForge: `BuildCreativeModeTabContentsEvent`
  - Fabric: `ItemGroupEvents.modifyEntriesEvent`
  - ใส่ลงแท็บ Building Blocks / Natural Blocks / Ingredients ตามชนิด

### M7 · `/locate` และแผนที่สำรวจชี้ไปโครงสร้างที่ไม่ถูกสร้าง (รอบขอบแอ่ง)
- **ความมั่นใจ:** ยืนยัน
- **ที่:** `src/main/java/forest/yggdrasil/Worldgen.java`
  - `:508` `blockedStart` (ที่ `StructureCheckMixin` ใช้) เช็กแค่จุดกลางชังก์เริ่มต้น
  - `:489` `allowStructure` ตัดทุก start ที่กล่อง + 8 บล็อกแตะเขตโครงสร้างของแอ่ง
- **ผล:** วงรอบแอ่งกว้างราวหนึ่งโครงสร้าง หมู่บ้าน คฤหาสน์ อนุสาวรีย์ใต้ทะเล หรือ trial chamber ถูก `/locate` รายงานว่ามี แต่ไม่เกิด · แผนที่ woodland / ocean / trial explorer พาไปเจอที่ว่าง
- **แก้:** ใน `blockedStart` ประเมินกล่องโดยประมาณของโครงสร้าง (เช่นใช้รัศมีสูงสุดของ jigsaw / ขนาดโครงสร้าง) แบบเดียวกับ `allowStructure` หรืออย่างน้อยขยายรัศมีที่เช็กให้ครอบ

### M8 · NeoForge: ถ้ามอดอื่นยกเลิก event จุดเกิด รุ่นโลกจะไม่ถูกบันทึก
- **ความมั่นใจ:** น่าจะใช่
- **ที่:** `src/neoforge/java/forest/yggdrasil/Yggdrasil.java:70` (`addListener(Yggdrasil::initialSpawn)`) และไฟล์เดียวกันใน `ports/neoforge-26.4`
- **กลไก:** listener ไม่ได้รับ event ที่ถูกยกเลิก · มอดที่ตั้งจุดเกิดเอง (skyblock, spawn control) มักยกเลิก `LevelEvent.CreateSpawnPosition`
- **ผล:** โลกใหม่ถูกนับเป็นโลกเก่าตลอดไป: ไม่มี Heartwood / Canopy Walk / ท่าเก่า, ลำต้นเป็นไม้ dark oak และใช้กฎเมือง 0.8
- **Fabric:** ไม่เจอปัญหานี้ เพราะ inject ที่หัวเมธอดทำงานเสมอ
- **แก้:** `NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, true, Yggdrasil::initialSpawn)`

---

## 5. เล็กน้อย

| # | เรื่อง | ที่ | ความมั่นใจ | แก้ |
|---|---|---|---|---|
| m1 | บล็อกมอสโผล่ด้านหน้าประตูเปลือกไม้ที่ควรกลมกลืน: `(1,0,0)` 68/300 แผน, `(1,±1,1)` ~60/300, `(1,-2,0)` 75/300 | `HeartwoodPlan.java` `skinWalls()` 1908-1945 + `isOpenInterior()` 1947 (นับช่องหน้าประตู พรมมอส และปุ่มนอกเป็น "ภายใน" จึงหุ้มผนังด้วยมอส ~22%) | ยืนยัน | ไม่นับช่องนอกลำต้นเป็นภายใน · เพิ่มเกณฑ์ใน `HeartwoodTest.java:298-308` ห้ามมอสด้านนอก |
| m2 | ตัวจำลองเรดสโตนใน test ไม่ตรงเกมทุกจุด: ลูกสูบขยับทันที (เกม 2 tick), ช่องนอกแผนนับเป็นอากาศ (จริงคือไม้ตัน), ฝุ่นต่อตามที่คำนวณ (จริงต่อ 4 ด้าน) | `HeartwoodTest.java:375-672` | ยืนยัน (ตรวจแล้วว่าไม่เปลี่ยนผลของแบบปัจจุบัน ระยะเผื่อ 4 tick ตอนเปิด / 2 tick ตอนปิด) | เพิ่ม delay ลูกสูบ 2 tick และนับช่องนอกแผนเป็นไม้ตัน กันแก้ทีหลังแล้วค้างโดยไม่รู้ |
| m3 | trial spawner ห้องรากเกิด slime ใหญ่ได้ (ไม่กำหนด `Size`) แตกเป็น ~16 ตัวเล็กที่ spawner ไม่นับ | `structure/heartwood/spawner_subroot.nbt` ทั้งสอง config | น่าจะใช่ | กำหนด `Size: 0` หรือ `1` ใน spawn data |
| m4 | ชื่อหนังสือไม่แปล: หนังสือที่เขียนแล้วใช้ title ของมันเป็นชื่อ `ITEM_NAME` ในโค้ดจึงไม่มีผล ผู้เล่นไทยเห็นชื่ออังกฤษ | `RiverJournal.java:37-40`, `Heartwood.java:239-241`, title ใน loot table (เช่น "Warden's Journal 1", "Cargo Ledger") · คีย์ `journal.yggdrasil.title`, `.ledger`, `.heartwood.title` ไม่ถูกใช้ | ยืนยัน | ใช้ `CUSTOM_NAME` แบบ translatable หรือยอมรับเป็นอังกฤษแล้วลบคีย์ที่ไม่ใช้ |
| m5 | หีบท่าเก่าให้ Root Key ในแอ่งที่ไม่มี Heartwood (ท่าเก่าหลบ Stronghold 12 ชังก์ แต่ Heartwood หลบ 19) | `OldLanding.java:32,41` เทียบ `Heartwood.java:103` | น่าจะใช่ (เกิดไม่บ่อย) | เลือก loot `old_landing` ปกติเมื่อแอ่งนั้นไม่มี Heartwood |
| m6 | คำบรรยาย advancement `root_key` บอกว่า "ในหัวใจไม้" แต่ได้จากท่าเก่าก็ได้ (`inventory_changed`) | `en_us.json:36`, `th_th.json:36`, `advancement/heartwood/root_key.json` | ยืนยัน | แก้คำบรรยาย |
| m7 | `/yggdrasil locate` ในโลก superflat / non-noise บอกพิกัดต้นที่ไม่มี และข้อความเป็น `Component.literal` ภาษาอังกฤษล้วน | `YggdrasilCommon.java:133-154` | ยืนยัน | เช็ก `NoiseBasedChunkGenerator` แบบ `ExpeditionMap.createOffer` · ย้ายข้อความเป็น translatable |
| m8 | `STRONGHOLD_FLOOR = -59` ค่าตายตัว ถ้า datapack ตั้ง `min_y = 0` Stronghold ใต้แอ่งอาจถูกกดลงใต้โลก ห้องพอร์ทัลหาย | `Worldgen.java:580,598` · น้ำแอ่ง Y 4–6 ก็ตายตัว | น่าจะใช่ (ต้องมี datapack เปลี่ยนความสูง) | คิดจาก `getMinBuildHeight()` |
| m9 | salmon เกิดในน้ำถ้ำ / aquifer ใต้แอ่งได้ (ไบโอมแอ่งถูกระบายตั้งแต่ Y −32 และกฎ Y 1–6 ไม่ได้เช็กว่าเป็นน้ำผิวดิน) | `FishSpawnMixin.java:30-36`, `Worldgen.java:216` | ยืนยัน | เช็ก `canSeeSky` หรือเทียบกับระดับพื้นแอ่ง |
| m10 | ไฟล์ `yggdrasil_world_origin.dat` หาย/อ่านไม่ได้ → โลกกลายเป็นรุ่นเก่าเงียบๆ (1.21.1 ไม่ log, 26.4 log) ลำต้นใหม่เป็น dark oak และเมืองวางแผนใหม่ด้วยกฎ 0.8 | `ExpeditionWorldOrigin.java:47-51` | น่าจะใช่ (ต้องไฟล์หาย) | log เตือนแบบ 26.4 |
| m11 | สายรากเรืองแสงตรงขอบชังก์ขึ้นกับลำดับการสร้างชังก์ (`open()` อ่านชังก์ข้างเคียง) ผลต่างกันระหว่างรอบและกับ C2ME | `WorldTree.java:73-76,88-94` | ยืนยัน (แค่หน้าตา) | ตัดสินจากรูปทรงในแผน ไม่อ่านโลก |
| m12 | JAR ที่ปล่อย build ซ้ำให้ได้ไบต์ตรงกันไม่ได้: CRLF ใน 54/~115 ไฟล์ข้อความ (`core.autocrlf=true`, ไม่มี `.gitattributes`) · CI ไม่ได้ build JAR ปล่อย | `release/`, ราก repo | ยืนยัน | เพิ่ม `.gitattributes` `* text=auto eol=lf` หรือ build JAR ปล่อยใน CI |
| m13 | CI ยกเลิกรอบเก่าบน `main` เมื่อ push ติดกัน (`cancel-in-progress: true` ตาม `github.ref`) คอมมิตปล่อยอาจไม่มีผล CI เต็ม | `.github/workflows/*.yml` | ยืนยัน | ยกเว้น `main` จาก cancel-in-progress |
| m14 | build อื่นๆ: `verifyCommon26_4Separation` เช็กแค่บรรทัด `import` (ชื่อเต็มหลุดได้) · Gradle wrapper ต่างรุ่น (9.2.1 / 9.8.2) ไม่มี `distributionSha256Sum` · `LeafColors` ใช้ `EventBusSubscriber.Bus.MOD` ที่กำลังถูกถอด | `ports/common-26.4` build, `gradle/wrapper/*`, `src/neoforge/.../LeafColors.java` | ยืนยัน | เช็กทุกการอ้างถึงแบบ root · ใช้ wrapper รุ่นเดียว + checksum |

**อื่นๆ ที่ไม่ใช่บั๊กแต่ควรทำ**
- `docs/curseforge/DESCRIPTION.md` ยังเป็นของ 0.9.6: บอก "NeoForge 1.21.1 เท่านั้น", "ไม่รองรับ Fabric/Forge" และไม่พูดถึง Heartwood, ชุดไม้, Fabric, 26.4
- metadata ของมอดไม่มีไอคอน ผู้เขียน ลิงก์หน้าแรก / ซอร์ส / รายงานบั๊ก ทั้ง `neoforge.mods.toml` และ `fabric.mod.json` · รายชื่อมอดในเกมจึงไม่มีลิงก์ไปรายงานปัญหา
- Fabric: `fabric-api: "*"` ไม่มีรุ่นขั้นต่ำ ทั้งที่ build กับ 0.116.19
- ประสิทธิภาพ cache: `BasinLayout.java:132` ล้างทั้งก้อนเมื่อเกิน 64 และสร้าง layout ภายใน `computeIfAbsent` (ถือ lock นาน) · การค้นหาเมืองถือ lock ของ layout · มีผลเฉพาะ pre-gen ใหญ่ / C2ME · แก้แล้วในสาขา 1.2
- 26.4: `StructureMixin` คืน null เมื่อกรองออก ทำให้ `/place structure` ในแอ่งล้มเหลว และ `/place structure yggdrasil:rootbank_*` ใช้ได้แค่ชังก์ที่วางแผนไว้ · 1.2 ตั้งใจให้ 1.21.1 ทำแบบเดียวกัน ควรเขียนลง changelog
- 26.4: `TerrainMixin` ข้าม terrain แอ่งเมื่อ region เป็น null (log ครั้งเดียว) โค้ดเองระบุว่ายังไม่รู้ว่ามีชังก์จริงเข้าทางนี้หรือไม่ ควรดู log จากการลองเล่น 26.4

---

## 6. วิธีลองในเกม (สำหรับข้อที่รอยืนยัน)

### 6.1 R1 · Single Biome
1. สำรองไฟล์ก่อน สร้างโลกใหม่ ประเภท **Single Biome** = Plains ติ๊ก Generate Structures
2. `/yggdrasil locate` แล้วบินไปที่ต้นโลก
3. ผล: ถ้าเซิร์ฟเวอร์แครชตอนชังก์แอ่งโหลด ให้ดู crash report ว่ามี "Biome decoration" / `IndexOutOfBoundsException` / feature index −1 หรือไม่ → ยืนยัน R1
4. ลองซ้ำกับ Single Biome = Desert (ไม่มี `patch_waterlily`, `flower_meadow`)

### 6.2 R2 · รูพื้นอุโมงค์
1. หาต้นที่ไม่มี Canopy Walk (ไม่มีชานบนเรือนยอด)
2. เข้าทางประตูเปลือกไม้ เดินเข้าอุโมงค์ราว 9 บล็อก มองพื้นเลนขวา
3. ผลที่คาด: มีรู 1 ช่องเห็นฝุ่นเรดสโตน → ถมรูด้วยดิน → ออกไปกดปุ่มไม้ด้านนอก → ประตูไม่เปิด

### 6.3 M8 · มอดยกเลิก event จุดเกิด
ลงมอด skyblock / spawn control บน NeoForge → สร้างโลกใหม่ → `/yggdrasil info` (ถ้ามีใน 1.2) หรือดูว่าลำต้นเป็นไม้ Yggdrasil หรือ dark oak

### 6.4 M5 · slime
หา slime chunk ที่อยู่ในแอ่ง (ใช้ Chunkbase หรือ `/yggdrasil locate` แล้วยืนรอกลางวันในโหมด survival) · ดูว่ามี slime เกิดบนหญ้าหรือไม่

---

## 7. ข้อเสนอการจัดรุ่น

**1.1.1 (hotfix ไม่เปลี่ยนรูปโลกเดิม ยกเว้น R2 ที่ผูกรุ่นโลก)**
- R1 แครช Single Biome (ถ้ายืนยัน)
- R2 รูพื้นอุโมงค์ (ผูก `code(1,1,1)`)
- M1 NeoForge ขั้นต่ำ, M2 `@Redirect` (หยิบจาก `feat/1.2-modpack-ready`)
- M5 slime, M6 แท็บ creative, M8 `receiveCanceled`
- M4 แก้ข้อความ changelog / หน้า CurseForge
- test ใหม่: R1 (biome source ไบโอมเดียว), R2 (กลไกห้ามติดช่องอากาศ)

**1.2.0 (Modpack & Server Ready ตามแผน)**
- M3 CI ฝั่ง 1.21.1, M7 `/locate` ขอบแอ่ง
- m1–m14 ตามความเหมาะสม
- `DESCRIPTION.md` และ metadata ของมอด

**สาขา `feat/1.2-modpack-ready`**
- ปัจจุบันต่อจาก `7f81928` (ก่อนคอมมิตประตู `d5b88bd..93a3240`)
- ลอง merge กับ `main` แล้ว ชนแค่ `CHANGELOG.md`
- ถ้าหยิบ M1 / M2 ไป 1.1.1 แล้ว ต้อง rebase สาขา 1.2 บน `main` ใหม่
