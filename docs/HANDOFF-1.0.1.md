# ส่งต่องานสาย 1.0.x · แผนพอร์ต Minecraft 26.4 (1.0.2)

อัปเดต 11 ธันวาคม 2026 · **ปล่อย 1.0.1 สำหรับ Minecraft 1.21.1 (NeoForge + Fabric) เข้า `main` เรียบร้อยแล้ว** ขั้นต่อไปคือจัดฐานและพอร์ตคู่ **Minecraft 26.4 (Fabric + NeoForge)** ในสาย `1.0.2` โดยยังไม่เพิ่มฟีเจอร์เกมใหม่ระหว่างพอร์ต

## 1. ภาพรวมสถานะปัจจุบัน (4 คู่เป้าหมายหลัก)

เราตกลงขอบเขตชัดเจนไว้ที่ **4 คู่เกม/loader เท่านั้น** (พักรุ่นกลาง `1.21.2`–`26.3` และพัก Forge ไว้ก่อน):

| Minecraft | Loader | รุ่นมอด | สถานะปัจจุบัน |
|---|---|---|---|
| **1.21.1** | **NeoForge** (`21.1.268+`) | `1.0.1` | ✅ รวมเข้า `main` แล้ว · ผ่าน offline QA, GitHub Actions CI และ Dedicated Server |
| **1.21.1** | **Fabric** (`0.20.1+` + Fabric API) | `1.0.1` | ✅ รวมเข้า `main` แล้ว · เจ้าของลองเล่นแล้ว, ผ่าน CI และ Dedicated Server |
| **26.4** | **Fabric** (`0.20.1` + Fabric API `0.169.3+26.4`) | `1.0.2` *(เสนอ)* | 🟡 มีโค้ดและผ่าน `checkDataPack26_4` นอกเกมบน `de07bdf` · รอย้ายขึ้นฐาน `main` ใหม่และทดสอบในเกม |
| **26.4** | **NeoForge** (`26.4.0.16-beta`) | `1.0.2` *(เสนอ)* | ⬜ ยังไม่ได้เริ่ม · ยืนยัน `MDK-26.4-ModDevGradle` ทางการแล้ว |

### สถานะ Branch บน GitHub

- `main` (`92b2db2`): รุ่น `1.0.1` ของ 1.21.1 ทั้งสอง loader + `.github/workflows/mod-build.yml` ที่รันเขียวครบ 4/4 checks
- `docs/1.0.1-multiversion-plan` *(สาขาเอกสารแผนนี้)*: ซิงก์กับ `main` ล่าสุดแล้ว เก็บแผนและบันทึกส่งต่อ
- `feat/1.0.1-multiloader-and-ports` (`de07bdf`): สาขาต้นฉบับที่มีงาน **Fabric 26.4** (ยังอยู่บนฐานเก่า `e254fc6` ก่อนปล่อย 1.0.1 — **เก็บไว้เป็นต้นฉบับอ้างอิง ห้าม merge ทั้งสาขาเข้า `main` ตรง ๆ**)

---

## 2. สิ่งที่รีเช็กจากโค้ดจริงและต้นทางทางการ (11 ธันวาคม 2026)

1. **ต้องย้ายฐาน Branch 26.4 ก่อนทำต่อ (สำคัญที่สุด)**
   - `feat/1.0.1-multiloader-and-ports` (`de07bdf`) แตกมาจาก `e254fc6` ทำให้เลขรุ่นยังเป็น `0.9.6`, ไม่มีไฟล์ `release/` ของ `1.0.1`, ไฟล์ CI ยังอยู่ตำแหน่งเก่า และ README/Changelog เก่ากว่า `main`
   - **วิธีแก้:** เปิดสาขาใหม่ `feat/1.0.2-minecraft-26.4` จาก `main` ล่าสุด แล้วดึงเฉพาะโฟลเดอร์ `ports/fabric-26.4/` และเอกสารสถานะพอร์ตจาก `de07bdf` เข้ามา ส่วนสาขาเดิมเก็บไว้เฉย ๆ ไม่ต้อง reset หรือ force-push

2. **ไบโอม 16×16×16 ใน Minecraft 26.4 (ตรวจ bytecode ยืนยันแล้ว)**
   - ตรวจ `LevelChunkSection`, `PalettedContainerFactory` และ `BiomeResolver.fillSection` ใน `minecraft-merged-26.4.jar` ซ้ำแล้ว: เกมยังสร้าง noise biome ตอนแรกเป็น `4×4×4` (`noiseBiomeStrategy`) แต่ขั้น `ChunkStatusTasks.upscaleBiomes` ขยาย `section.biomes` เป็น **`16×16×16` ต่อบล็อก (4,096 ตำแหน่ง/section)** ก่อนเข้า `buildTerrain` จริง การแก้ใน `de07bdf` จึงถูกต้องตามโครงสร้างข้อมูลของ 26.4
   - ในโค้ดปัจจุบัน เราคำนวณ `layout.inBiome` แค่ชังก์ละ `16×16 = 256` คอลัมน์ลงอาเรย์ `boolean[256]` (ไม่ได้เรียกซ้ำ 4,096 ครั้งต่อ section) และข้าม section ต่ำกว่า `Y = -32` ไปแล้ว
   - **สิ่งที่ควรเสริมใน Phase B:** เพิ่มตัวเช็กสั้น ๆ ว่าถ้าทั้ง 256 คอลัมน์ในชังก์ไม่อยู่ในเขตไบโอมแอ่งเลย (เช่น ชังก์ขอบสันเขานอกแอ่ง) ให้ข้ามลูป `section.fillBiome` ทันที เพื่อลดงานส่วนเกินเป็นศูนย์ แล้ววัดเวลาสร้างชังก์ + ตรวจรอยต่อไบโอม, สีหญ้า/ใบไม้, การเกิดม็อบ และถ้ำต่ำกว่า `Y = -32` ในเกมจริง

3. **ระบบขายแผนที่ Cartographer ระดับ 3 บน 26.4**
   - `FabricVillagerTradeMixin` ปัจจุบันจับจำนวนข้อเสนอที่เพิ่งเพิ่มตอนเลื่อนเป็นระดับ 3 แล้วสุ่มโอกาส `2/4` (50%) เพื่อแทนที่ 1 รายการใหม่ คงจำนวนข้อเสนอรวม 2 รายการและกันซ้ำตอนรีโหลด (`added <= 0`)
   - **สิ่งที่ต้องตรวจเพิ่ม:** เขียนชุดจำลองสุ่มนอกเกมยืนยันอัตราออก ~50%, จำนวนข้อเสนอไม่เกิน 2, โหลดซ้ำไม่ซ้ำ และตรวจผลร่วมกับม็อดอื่นที่เพิ่มอาชีพ/รายการค้า

4. **ผูก `checkDataPack26_4` เข้ากับ `check` และ CI**
   - ตอนนี้ `checkDataPack26_4` ยังต้องสั่งรันแยก ควรผูก `check.dependsOn checkDataPack26_4` ใน `build.gradle` ของ 26.4 ทุก loader และใส่ใน GitHub Actions CI เลย เพื่อไม่ให้โค้ดคอมไพล์ผ่านแต่ JSON/NBT พังตอนสร้างโลก

5. **เครื่องมือพัฒนา 26.4 ล่าสุดที่ยืนยันจาก Maven และ GitHub ทางการ**
   - **Java:** `25` (ทั้งรัน Gradle และ bytecode ของ 26.4 ซึ่งเลิก obfuscation แล้ว)
   - **Fabric 26.4:** Gradle `9.8.2`, `net.fabricmc.fabric-loom` `1.19.7`, Fabric Loader `0.20.1`, Fabric API `0.169.3+26.4`
   - **NeoForge 26.4:** มีเทมเพลตทางการ `NeoForgeMDKs/MDK-26.4-ModDevGradle` (commit `3d7024a2...`) ใช้ Gradle `9.2.1` และปลั๊กอิน `net.neoforged.moddev` `2.0.150` ตัวเดียวกับ root 1.21.1 ส่วน artifact บน NeoForge Maven ล่าสุดขยับถึง **`26.4.0.16-beta`** (ยังเป็น Beta)
   - **หมายเหตุเรื่อง 26.4.1 RC1:** Mojang ออก `26.4.1-rc1` เมื่อ 10 ธันวาคม และ Fabric API มี `0.169.3+26.4.1` มารอแล้ว แต่ฝั่ง NeoForge ยังไม่มีบิลด์ `26.4.1` จึงยึด **`26.4`** เป็นเป้าหมายร่วมทั้งสอง loader ก่อน หาก `26.4.1` ตัวเต็มออกและทั้งสอง loader ขยับตามค่อยประเมินปรับเลขพร้อมกัน

6. **ขอบเขตเซฟข้ามเวอร์ชัน/ข้าม loader**
   - เพิ่มชุดตรวจ `ExpeditionWorldOrigin` CODEC round-trip บน 26.4 ให้ครบเหมือน 1.21.1 เพื่อรักษากฎกำเนิดโลกเดิม
   - ยัง **ไม่ประกาศรองรับ** การย้ายเซฟจาก `1.21.1 → 26.4` หรือสลับ `NeoForge ↔ Fabric` บนเซฟเดิม จนกว่าจะได้ลองกับสำเนาโลกจริง

---

## 3. ลำดับงาน Phase A → G (แผนลงมือสำหรับ 26.4)

รายละเอียดเต็มและเกณฑ์ผ่านของแต่ละช่วงอยู่ใน [MULTIVERSION-1.0.1-PLAN.md](research/MULTIVERSION-1.0.1-PLAN.md#แผนพอร์ต-minecraft-264-สาย-102--อัปเดต-11-ธันวาคม-2026):

1. **Phase A — ตั้งสาขาใหม่บนฐาน `main` ล่าสุด:** สร้าง `feat/1.0.2-minecraft-26.4` จาก `main` (`92b2db2`), ดึงเฉพาะ `ports/fabric-26.4` จาก `de07bdf`, ผูก `checkDataPack26_4` เข้า `check` และยืนยันว่า `1.21.1` ทั้งสอง loader ยังบิลด์และผ่าน baseline เหมือนเดิม
2. **Phase B — เก็บรายละเอียดและตรวจรับ Fabric 26.4 นอกเกม:** เพิ่ม guard ข้าม `fillBiome` ในชังก์นอกไบโอมแอ่ง, เพิ่มตัวตรวจ `ExpeditionWorldOrigin` CODEC + จำลองสุ่มขายแผนที่ใน `DataPackCheck26_4`, ตรวจความสะอาดคลาส client/server และเพิ่ม job `build-fabric-26-4` ใน GitHub Actions CI
3. **Phase C — แยก `ports/common-26.4/` สำหรับใช้ร่วมสอง loader:** ย้ายโค้ด Minecraft 26.4 ที่ไม่ผูก loader (`Worldgen`, `WorldTree`, `CanopyWalk`, `OldLanding`, `RiverJournal`, `ExpeditionMap`, `ExpeditionWorldOrigin`, `SunLeaves`, placement/processor, mixins กลาง 5 ตัว และ resource override 26.4) ไปไว้ `ports/common-26.4/` โดยยังดึงสูตรคำนวณล้วน 8 ไฟล์จาก `src/main/java` ที่เดียว แล้วเช็กว่า Fabric 26.4 ยังบิลด์และผ่านทุก test เท่าเดิม
4. **Phase D — พัฒนา `ports/neoforge-26.4/`:** ตั้งโปรเจกต์ตาม `MDK-26.4-ModDevGradle` (`net.neoforged.moddev` `2.0.150`, `NeoForge 26.4.0.16-beta`, Java 25) เชื่อม `ports/common-26.4/` + สูตรกลาง 8 ไฟล์ เขียน adapter ฝั่ง NeoForge (registries, client leaf tint,ไฟไหม้ใบไม้, world load/unload/initial spawn, cartographer trade, `/yggdrasil locate`) พร้อม `verifyModJar`, `checkDataPack26_4` และงาน CI
5. **Phase E — Regression และวัดประสิทธิภาพครบ 4 เป้าหมาย:** รันชุดตรวจ 5 seed มาตรฐาน (`12345`, `42`, `9876`, `2715643205197661502`, `-5956141534498808409`) เทียบผังสูตรกลาง, หมู่บ้าน, ที่กลับเรือ 36 ช่อง, น้ำตก, Canopy Walk, Stronghold, เซฟ และเวลาสร้างผัง/ลงไบโอม
6. **Phase F — ส่งให้เจ้าของลองในเกมและ Dedicated Server:** ส่ง JAR ของ **Fabric 26.4** และ **NeoForge 26.4** พร้อมพิกัดทดสอบให้เจ้าของลองเล่นจริง (หากมีการสั่งรัน Dedicated Server 26.4 เพิ่มเติมจึงค่อยรัน)
7. **Phase G — เตรียมปล่อย `1.0.2`:** ปรับเลขรุ่นฝั่ง 26.4 เป็น `1.0.2` (ถ้าโค้ด 1.21.1 ไม่เปลี่ยน ไม่ต้องอัปโหลดไฟล์ 1.0.1 ของ 1.21.1 ซ้ำ), อัปเดต README/Changelog/checksums, เปิด PR ให้ CI เขียวครบทุกเป้าหมาย และเตรียมข้อความอัปโหลด CurseForge (ระบุสถานะ Beta ของ NeoForge 26.4 ตามจริงหากตอนปล่อย NeoForge ยังเป็น `-beta`)

---

## เอกสารอ้างอิงใน Repo

- [แผนพอร์ตละเอียดและประวัติวิจัย](research/MULTIVERSION-1.0.1-PLAN.md)
- [กติกาการทำงานและ PR](../AGENTS.md)
- [รายงาน Baseline 0.9.6 / 1.21.1](baseline/BASELINE-0.9.6.md)
- [Changelog สำหรับ CurseForge 1.0.1](curseforge/CHANGELOG-1.0.1.txt)
- [ไฟล์ Release และ SHA-256 ปัจจุบัน](../release/SHA256SUMS.txt)
