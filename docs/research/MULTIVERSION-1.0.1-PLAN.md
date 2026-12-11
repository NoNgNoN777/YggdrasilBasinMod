# แผนรองรับหลาย Minecraft รุ่นและหลาย Loader (สาย 1.0.x)

> **สถานะล่าสุด · 11 ธันวาคม 2026**
> - **ปล่อย `1.0.1` บน `main` (`92b2db2`) แล้ว:** รองรับ **Minecraft 1.21.1 + NeoForge** และ **Minecraft 1.21.1 + Fabric** ครบทั้ง offline baseline, GitHub Actions CI (4/4 checks) และ Dedicated Server smoke test
> - **เป้าหมายถัดไป (`1.0.2` เสนอ):** พอร์ตให้ครบ 4 คู่หลัก โดยเพิ่ม **Minecraft 26.4 + Fabric** (มีโค้ดและ `checkDataPack26_4` แล้วบนสาขาเดิม `de07bdf`) และ **Minecraft 26.4 + NeoForge** (ใช้ `MDK-26.4-ModDevGradle` + `26.4.0.16-beta`)
> - พักรุ่นกลาง (`1.21.2`–`26.3`) และพัก Forge ไว้ก่อน และไม่เพิ่มฟีเจอร์เกมเพลย์ใหม่ระหว่างพอร์ต

## แผนพอร์ต Minecraft 26.4 สาย 1.0.2 — อัปเดต 11 ธันวาคม 2026

### 1. โครงสร้างโปรเจกต์เป้าหมายสำหรับ 4 คู่หลัก

แยกให้ชัดระหว่างสูตรคำนวณล้วน (แชร์ทุกเวอร์ชัน), โค้ดผูก Minecraft 1.21.1, และโค้ดผูก Minecraft 26.4 เพื่อแก้บั๊กครั้งเดียวแล้วมีผลครบทั้งสอง loader ของรุ่นนั้น:

```text
YggdrasilBasinMod/
├── src/
│   ├── main/            # สูตรคำนวณล้วน 8 ไฟล์ + โค้ดกลาง/resources ของ Minecraft 1.21.1
│   └── neoforge/        # NeoForge 1.21.1 adapter (เผยแพร่แล้ว 1.0.1)
├── ports/
│   ├── fabric-1.21.1/   # Fabric 1.21.1 adapter (เผยแพร่แล้ว 1.0.1)
│   ├── common-26.4/     # โค้ดและ data-pack overrides ของ Minecraft 26.4 ที่ใช้ร่วมสอง loader
│   ├── fabric-26.4/     # Fabric 26.4 adapter + Loom build
│   └── neoforge-26.4/   # NeoForge 26.4 adapter + ModDevGradle build
├── tools/               # ชุดตรวจ baseline, save/cache, boat, canopy, village
├── docs/                # คู่มือพัฒนา รายงาน baseline และแผนพอร์ต
└── release/             # ไฟล์ JAR ที่พร้อมเผยแพร่และ SHA256SUMS.txt
```

> **ข้อสำคัญ:** สูตรคำนวณล้วน 8 ไฟล์ (`Noise`, `Basin`, `BasinLayout`, `TreeShape`, `Terrain`, `RootLightPaths`, `VillageSite`, `OldLandingPlan`) ยังเก็บที่ `src/main/java` เพียงชุดเดียว แล้วดึงไปคอมไพล์ใน `26.4` ด้วย Gradle `Sync` เพื่อไม่ให้เกิดไฟล์ซ้ำหรือสูตรเพี้ยนข้ามรุ่น

### 2. รุ่นเครื่องมือพัฒนา 26.4 ที่ยืนยันแล้ว (11 ธันวาคม 2026)

| รายการ | รุ่นที่ใช้ | หลักฐานที่ตรวจสอบแล้ว |
|---|---|---|
| **Minecraft** | `26.4` | เป้าหมายร่วมทั้งสอง loader (Mojang มี `26.4.1-rc1` และ Fabric API มี `+26.4.1` แล้ว แต่ NeoForge ยังไม่มีบิลด์ `26.4.1` จึงยึด `26.4` ก่อน) |
| **Java** | `25` | เกมสาย 26.x เลิก obfuscation และใช้ Java 25 ทั้งรัน Gradle และ bytecode |
| **Fabric 26.4** | Loader `0.20.1`, Fabric API `0.169.3+26.4`, Loom `1.19.7`, Gradle `9.8.2` | บิลด์และผ่าน `verifyModJar` + `checkDataPack26_4` บนเครื่องแล้วที่ `de07bdf` |
| **NeoForge 26.4** | `26.4.0.16-beta`, `net.neoforged.moddev` `2.0.150`, Gradle `9.2.1` | ยืนยันจาก `NeoForgeMDKs/MDK-26.4-ModDevGradle` (`3d7024a2`) และ NeoForge Maven ล่าสุด (ยังเป็นสถานะ Beta) |

### 3. ประเด็นเทคนิคและความเสี่ยงที่ต้องคุมก่อนปล่อย

1. **ห้าม merge สาขา `feat/1.0.1-multiloader-and-ports` (`de07bdf`) เข้า `main` ตรง ๆ:** เพราะแตกจาก `e254fc6` ก่อนปล่อย 1.0.1 ให้สร้างสาขาใหม่ `feat/1.0.2-minecraft-26.4` จาก `main` ล่าสุด แล้วดึงเฉพาะงาน 26.4 เข้ามาโดยไม่กระทบไฟล์ 1.0.1
2. **ไบโอมระดับบล็อก 16×16×16 ใน 26.4:** ขั้น `upscaleBiomes` ของ 26.4 ขยายไบโอมต่อ section เป็น `16×16×16` (4,096 ช่อง) จริงตาม bytecode โค้ด `de07bdf` คำนวณ `layout.inBiome` เพียง 256 คอลัมน์ต่อชังก์และข้ามต่ำกว่า `Y = -32` แล้ว แต่ให้เพิ่ม guard ข้ามชังก์ที่ไม่อยู่ในเขตไบโอมแอ่งเลย (`!anyInBiome`) เพื่อตัดงานส่วนเกินบริเวณขอบสันเขา พร้อมวัดเวลาสร้างชังก์และตรวจรอยต่อสีหญ้า/ใบไม้/การเกิดม็อบในเกม
3. **การสุ่มขายแผนที่ Cartographer ระดับ 3:** บน 26.4 ระบบค้าขายย้ายไป `trade_set` JSON มิกซ์อินของเราใช้วิธีสุ่ม `2/4` (50%) แทนที่ข้อเสนอใหม่ 1 ช่อง ต้องมี test จำลองสุ่มนอกเกมยืนยันอัตราออก ~50%, จำนวนข้อเสนอใหม่คงที่ 2 ช่อง, โหลดซ้ำไม่เพิ่มซ้ำ และระวังไม่ทับรายการค้าจากม็อดอื่นนอกเงื่อนไข
4. **บังคับรัน `checkDataPack26_4` ทุกครั้งที่ `check` / CI:** ผูก `check.dependsOn checkDataPack26_4` เพื่อตรวจ `basin.json`, `processor_list`, `template_pool` 41 ไฟล์, `loot_table` 7 ไฟล์, `.nbt` 50 ไฟล์, ฟีเจอร์ต้นไม้ 5 ชนิด และ `ExpeditionMap` / `ExpeditionWorldOrigin` CODEC อัตโนมัติ
5. **เซฟข้ามเวอร์ชัน:** ยืนยัน `ExpeditionWorldOrigin` รักษากฎโลกเดิมได้ครบ แต่ยังไม่ประกาศรับรองการอัปเกรดโลก `1.21.1 → 26.4` หรือย้ายเซฟข้าม loader จนกว่าจะได้ทดสอบกับสำเนาโลกจริง

### 4. ลำดับลงมือ Phase A → G

- **Phase A — จัดฐานโค้ดใหม่จาก `main`:**
  - แตกสาขา `feat/1.0.2-minecraft-26.4` จาก `main` ล่าสุด (`92b2db2`)
  - นำเฉพาะ `ports/fabric-26.4/` และเอกสารตารางสถานะพอร์ตจาก `de07bdf` เข้ามา รักษาไฟล์ `release/` ของ `1.0.1` และ `.github/workflows/mod-build.yml` เดิมไว้ครบ
  - ผูก `check.dependsOn checkDataPack26_4` และรันตรวจยืนยันว่า `1.21.1` (NeoForge + Fabric) ยังผ่านทุกชุดเหมือนเดิม แล้ว commit แยก
- **Phase B — เก็บงานและตรวจรับ Fabric 26.4 นอกเกม + เปิด CI:**
  - เพิ่ม early-exit `!anyInBiome` ก่อน `section.fillBiome` ใน `Worldgen.terrain`
  - เพิ่มชุดตรวจ `ExpeditionWorldOrigin` CODEC round-trip, จำลองสุ่มการค้า Cartographer และวัดเวลา planner/biome fill ในชุดตรวจ 26.4
  - ตรวจซ้ำ Mixin ทั้ง 7 ตัว, คำสั่ง `/yggdrasil locate` และการแยกคลาส client ออกจาก server
  - เพิ่ม job `build-fabric-26-4` (Java 25: `build verifyModJar checkDataPack26_4`) ใน `.github/workflows/mod-build.yml`
- **Phase C — แยก `ports/common-26.4/`:**
  - ย้ายโค้ด Minecraft 26.4 ที่ใช้ร่วมกันและไฟล์ data-pack override ของ 26.4 (`basin.json`, `processor_list` 3 ไฟล์) ไป `ports/common-26.4/`
  - ปรับ `ports/fabric-26.4/` ให้ดึงจาก `ports/common-26.4/` + สูตรกลาง 8 ไฟล์จาก `src/main/java` แล้วพิสูจน์ว่าผลบิลด์และชุดตรวจตรงเดิม
- **Phase D — พัฒนา `ports/neoforge-26.4/`:**
  - สร้างโปรเจกต์ตาม `MDK-26.4-ModDevGradle` (`net.neoforged.moddev` `2.0.150`, `NeoForge 26.4.0.16-beta`, Java 25) ใช้ `ports/common-26.4/` และสูตรกลางร่วมกัน
  - เขียน NeoForge 26.4 adapter: ลงทะเบียนบล็อก/ไอเทม `yggdrasil_leaves` (พร้อมค่าติดไฟ 30/60 และสีใบไม้ฝั่ง client), `basin_village` placement, `swap_blocks` processor, lifecycle โหลด/ปิด/สร้างโลกใหม่, การค้าแผนที่ระดับ 3 และคำสั่ง `/yggdrasil locate`
  - เพิ่ม `verifyModJar`, `checkDataPack26_4` และเพิ่ม job `build-neoforge-26-4` ใน GitHub Actions CI
- **Phase E — ทดสอบ Regression และประสิทธิภาพครบ 4 ชุด:**
  - รันตรวจบน 5 seed มาตรฐาน (`12345`, `42`, `9876`, `2715643205197661502`, `-5956141534498808409`) ครบทั้งผังแอ่ง, หมู่บ้าน, ที่กลับเรือ 6×6 (36 ช่อง), น้ำตก, Canopy Walk, Stronghold, เซฟ, ความเร็ว cold/warm และความสะอาดของ JAR ทั้ง 4 เป้าหมาย
  - แยกความต่างที่มาจากไบโอมวานิลลาของ 26.4 ออกจากสูตรของมอดอย่างชัดเจน
- **Phase F — ส่งให้เจ้าของทดสอบในเกมจริง:**
  - ส่งไฟล์ candidate ของ **Fabric 26.4** และ **NeoForge 26.4** พร้อม seed/พิกัดทดสอบให้เจ้าของลองใน Singleplayer (และ Dedicated Server เมื่อพร้อม/สั่งรัน) เช็กโลกใหม่, ออกเข้าซ้ำ, รอยต่อไบโอม F3, ม็อบเกิด, น้ำตก, หมู่บ้าน, แผนที่ และ Canopy Walk
- **Phase G — เตรียมเผยแพร่ `1.0.2`:**
  - ตั้งรุ่นมอดสำหรับคู่ 26.4 เป็น `1.0.2` (หากโค้ด 1.21.1 ไม่ถูกแก้ไข ไม่ต้องบิลด์ทับหรืออัปโหลดไฟล์ 1.0.1 ของ 1.21.1 ซ้ำ)
  - อัปเดต `README.md`, `CHANGELOG.md`, `release/README.md`, `release/SHA256SUMS.txt` และเตรียมข้อความ CurseForge แยกแต่ละ loader (หาก NeoForge 26.4 ยังเป็น `-beta` ตอนปล่อย ให้ระบุในหมายเหตุหรือเลือก Release Type บน CurseForge ให้ตรงจริง)
  - เปิด PR เข้า `main` รอ CI เขียวครบทุกตัวและรีวิวผ่านก่อน merge

---

## บันทึกประวัติแผนเดิม (9–10 ธันวาคม 2026)

> ข้อความด้านล่างเก็บไว้เป็นบันทึกประวัติการวิจัยและแผนช่วง `0.9.6 → 1.0.1` (งาน A–E ของ 1.21.1 ทำเสร็จและปล่อยใน `1.0.1` แล้ว ให้ยึด **แผนพอร์ต Minecraft 26.4 สาย 1.0.2** ด้านบนเป็นแผนปฏิบัติปัจจุบัน)

## ขอบเขตรุ่นและวิธีพอร์ต — ตรวจเพิ่ม 10 ธันวาคม 2026

**แผนไปถึง Minecraft Java 26.4 แต่ยังไม่มี JAR พอร์ตใหม่** ฐานที่มีคือมอด 0.9.6 บน Minecraft 1.21.1 + NeoForge เลข 1.0.x เป็นรุ่นของมอด ไม่ใช่เลขเกม และยังไม่ได้กำหนดว่า mod 1.0.2/1.0.3 จะตรงกับเกมรุ่นใด

| ลำดับเสนอ | เป้าหมาย | สถานะและขอบเขต |
|---|---|---|
| 1 | NeoForge 1.21.1 | รักษาฐานเดิม ย้าย build และตรึงผลก่อนพอร์ต |
| 2 | Fabric 1.21.1 | เป้าหมายเพิ่ม loader แรก ยังไม่ลงมือ |
| 3 | Fabric 26.4 | เป้าหมายรุ่นเกมล่าสุดที่ตรวจพบ มีคู่มือ tooling ทางการ ยังไม่ทดลอง build มอด |
| 4 | NeoForge 26.4 | อยู่ในแผน ต้องยืนยัน artifact, MDK และ plugin ของ target ก่อนเลือกเลข dependency |
| ตามความต้องการ | 1.21.4, 1.21.8, 1.21.11 และ 26.1–26.3 | เป็นจุดประเมิน/พักตรวจ API ไม่ผูกมัดว่าจะปล่อยทุก patch; แต่ละคู่ต้องมีผลตรวจเอง |
| งานแยก | Forge 1.21.1 / 26.4 | ประเมินหลัง Fabric parity; หน้า Forge มี 26.4 แล้ว ไม่แปลว่ามอดเราพร้อม |

ยังไม่มีขอบเขต 1.20.x/Bedrock หรือรุ่นหลัง 26.4 การอ่าน migration ทุกช่วงไม่จำเป็นต้องสร้างไฟล์สาธารณะทุกช่วง แนะนำดูแลสองสายหลักก่อนคือ 1.21.1 กับ 26.4 แล้วเพิ่มรุ่นกลางเมื่อมีความต้องการจริง

### หลักฐานเครื่องมือที่ยืนยันรอบนี้

- [Minecraft 26.4](https://www.minecraft.net/en-us/article/minecraft-java-edition-26-4) มีประกาศ release ทางการ
- [Fabric 26.4](https://fabricmc.net/2026/12/08/264.html) ระบุ Loom 1.19, Gradle 9.8.0, Loader 0.20.1 ณ วันเขียน ใช้เป็นชุดทดลองของ 26.4 เท่านั้น ไม่ยกไปครอบ 1.21.1
- [Fabric 26.1](https://fabricmc.net/2026/03/14/261.html) อธิบายการเลิก obfuscation และ Java 25 รวมถึงเปลี่ยน plugin เป็น `net.fabricmc.fabric-loom`, dependency configuration แบบปกติ และ `jar` แทน `remapJar` สำหรับสายใหม่ ต้องแยก build ของสายเก่าออกจากสายนี้
- [MDK NeoForge 1.21.1](https://github.com/NeoForgeMDKs/MDK-1.21.1-ModDevGradle) มีตัวอย่างตรงฐานเดิม [build.gradle](https://github.com/NeoForgeMDKs/MDK-1.21.1-ModDevGradle/blob/main/build.gradle) ใช้ Java 21 และ ModDevGradle 2.0.150 ณ รอบค้น ให้เลือก commit ของ template แล้วตรึง wrapper/plugin พร้อม NeoForge 21.1.268 เดิมก่อน ไม่เปลี่ยน API ของเกมไปพร้อมการย้าย build
- [Forge downloads](https://files.minecraftforge.net/net/minecraftforge/forge/) ตอนตรวจใหม่แสดง **26.4 / 67.0.0** พร้อม MDK แทนข้อมูล 26.3 ในรายงานเก่า ยังไม่มีผลทดสอบ Forge ของโครงการนี้
- [NeoForge Maven metadata](https://maven.neoforged.net/api/maven/versions/releases/net/neoforged/neoforge) เปิดผ่านเว็บได้ แต่ผลเครื่องมือไม่แสดงรายการ artifact ที่ตรวจสอบเลขได้ ส่วน HTTP จาก shell ติด DNS จึง **ยังไม่ตรึง NeoForge 26.4** และไม่สรุปว่าไม่มีรุ่นรองรับ

### วิธีลงมือที่ผูกกับโค้ดจริง

1. **Build เดิมก่อน:** ใช้ MDK ของ 1.21.1 เป็นต้นแบบเฉพาะ tooling เก็บ mod ID `yggdrasil`, resource paths และ registry IDs เดิม ย้ายเลขเวอร์ชันไปแหล่งเดียว คำสั่งเป้าหมายหลังเพิ่ม wrapper คือ `./gradlew build` และชุด QA เดิมที่รับ classpath ใหม่ คำสั่งนี้ยังรันไม่ได้ใน repo ก่อนทำงาน B
2. **แยก loader บนเกมเดิม:** ย้าย NeoForge registrations/events จาก `Yggdrasil.java` ไป adapter; สูตรกลางและ seed salt ต้องไม่เปลี่ยน ใช้ official Mojang names ใน shared source เมื่อ tooling รองรับ ตรวจชื่อ Yarn ใน Fabric Javadocs เทียบ mappings ก่อนคัดลอกตัวอย่าง
3. **การค้า:** ทดลอง `TradeOfferHelper.registerVillagerOffers` ของ Fabric แทน event NeoForge โดยเก็บ factory ของ `ExpeditionMap` และเงื่อนไข cartographer ระดับ 3, Overworld, generator, ราคา และการสร้าง map ID ตรวจซื้อซ้ำ/โหลดซ้ำ ไม่สร้างข้อมูลแผนที่ตอนลงทะเบียน global ดู [Fabric 1.21.1 trade API](https://maven.fabricmc.net/docs/fabric-api-0.115.6%2B1.21.1/net/fabricmc/fabric/api/object/builder/v1/trade/TradeOfferHelper.html) เป็น API อ้างอิง ไม่ใช่การ pin dependency ทั้งโปรเจกต์
4. **โหลดโลกไม่ใช่สร้างโลก:** [ServerWorldEvents.LOAD/UNLOAD](https://maven.fabricmc.net/docs/fabric-api-0.116.17%2B1.21.1/net/fabricmc/fabric/api/event/lifecycle/v1/ServerWorldEvents.html) ใช้พิจารณาโหลด/คืน world context แต่ไม่ใช่ตัวแทน `CreateSpawnPosition` อัตโนมัติ ต้องหาจุดสร้างโลกครั้งแรกก่อน generation และพิสูจน์ลำดับ การไม่มี `yggdrasil_world_origin` อาจเป็นเซฟเก่า ห้ามใช้ `computeIfAbsent` บนทุก LOAD แล้วประทับเป็นรุ่นใหม่
5. **จุดฉีด terrain:** `TerrainMixin` ปัจจุบันฉีด RETURN ของ `applyCarvers` และกรอง `GenerationStep.Carving.AIR`; [primer 1.21.2](https://docs.neoforged.net/primer/docs/1.21.2/) ยืนยันว่า enum/argument ถูกถอด ต้องแก้ descriptor และให้ terrain ทำหลัง carvers ครั้งเดียวต่อขั้นที่ต้องการ ตรวจน้ำรั่วและ generation order ไม่ใช้ `require=0` เพื่อซ่อน target ที่หาไม่เจอ
6. **เซฟและแผนที่:** [primer 1.21.5](https://docs.neoforged.net/primer/docs/1.21.5/) เปลี่ยน SavedData เป็น SavedDataType/codec และย้ายวิธีเก็บ map data โค้ด `ExpeditionWorldOrigin` ยังใช้ Factory + save NBT; `ExpeditionMap` ยังเรียก `map.save(CompoundTag, registries)` จึงต้องพอร์ตทั้งสองจุด เก็บชื่อไฟล์และ field `version` เดิม อ่าน fixture เก่าแล้วเขียนกลับตรวจค่าไม่สูญหาย อ้าง [SavedData 1.21.5](https://docs.neoforged.net/docs/1.21.5/datastorage/saveddata/) พร้อมตรวจ API ของ target จริง
7. **หนังสือและ block entity:** `RiverJournal` ใช้ `WRITTEN_BOOK_CONTENT`/`ITEM_NAME` และแม่แบบมีข้อมูลหีบ/แท่นอ่าน ให้ตรวจ schema และ serialization ใหม่ทีละ target โดยเฉพาะ [ValueInput/ValueOutput ใน 1.21.6](https://docs.neoforged.net/primer/docs/1.21.6/) แปลงเฉพาะ API ที่ใช้งานจริง ไม่ทำ text replace ทุก CompoundTag และตรวจหนังสือไทย/อังกฤษ หีบ loot กับสถานะหยิบของไปแล้ว
8. **Client:** `LeafColors` ลงทะเบียนทั้ง block/item tint ผ่าน NeoForge ให้ทำ Fabric client entrypoint แยก ตรวจสีในโลก/ใน inventory และกรณีไม่มี level; schema item model และ renderer เปลี่ยนข้ามรุ่น ต้องตรวจใหม่ ไม่อาศัย server compile ผ่านแทนผล client
9. **ข้ามไป 26.x:** แยก JDK/tooling ของแต่ละสาย อ่าน [ดัชนี migration](https://docs.neoforged.net/primer/docs/) ทุกช่วงตั้งแต่ 1.21.2 ถึง target แล้วทำรายการ descriptor/codec/resource ที่กระทบ แม้ไม่ปล่อยรุ่นกลาง ไม่มี JAR 1.21.1 ใช้ตรงใน 26.4 ด้วยการขยาย metadata อย่างเดียว
10. **26.4 โดยเฉพาะ:** Fabric ระบุการถอด PoiHelper และ renderer registries บางตัว พร้อม biome modifiers แบบ data-driven ให้ audit ว่า adapter ที่เพิ่มได้เรียก API เก่าเหล่านี้หรือไม่ ไม่เปลี่ยน terrain carving ของมอดเป็น biome JSON เพียงเพราะมี API ใหม่นี้ เพราะหน้าที่ต่างกัน

### ลำดับทดลองและเกณฑ์หยุดเพื่อแก้ต้นเหตุ

ทำ A–E บน 1.21.1 ให้จบก่อน F แล้วเลือก Fabric 26.4 เป็น spike ข้ามรุ่นหนึ่งคู่ แบ่ง commit เป็น build → registry/data → SavedData/maps → mixins → client → QA หากพบ source error หลายช่วงให้ใช้ 1.21.4/1.21.5/1.21.11 เป็นจุดทดลองภายในเพื่อระบุช่วงที่เสีย ไม่เปิด support matrix สาธารณะเพิ่มโดยอัตโนมัติ

รายงานต่อ target ต้องบันทึก Minecraft, loader, API, JDK, plugin, wrapper, mappings, commit ฐาน, คำสั่ง build, SHA256 JAR, tests ผ่าน/ค้างและข้อจำกัด ทุก source dependency ต้องเป็น artifact ของ target จริง ห้ามใช้เลข “latest” แบบลอย

**ข้อจำกัดการเทียบ seed:** สูตร planner บน input ไบโอมและ rules เดียวกันต้องเท่ากัน แต่ Minecraft ต่างรุ่นอาจมี biome/generation input ต่างกัน จึงไม่บังคับให้หมู่บ้านบนไบโอมจริงมีพิกัดเท่าฐานทุกตัว แยก fixture สูตรกลางออกจาก fixture integration ของเกมแต่ละรุ่น และเพิ่ม Minecraft/loader/rules ในผล Seed Map เมื่อเริ่มรองรับหลายรุ่น

หาก build ผ่านแต่ไม่ทราบว่า mixin ทำงาน หรือ origin ถูกอ่านก่อนวางชังก์ ให้ค้างสถานะ integration ไม่ข้ามไปประกาศรองรับ การทดสอบในเกม/เซิร์ฟเวอร์ให้เจ้าของทำเมื่อพร้อมตามกติกาเดิม งานวิจัยนี้ไม่ถือเป็นผล runtime หรือการรับรองย้ายเซฟข้าม loader

## แผนลงมือจากฐาน 0.9.6

### เป้าหมายและขอบเขต

เป้าหมายเดิมยังเป็นการขยาย Minecraft และ loader โดยเริ่มที่เกมรุ่นเดิมก่อนเปลี่ยนรุ่นเกม ให้ผู้เล่นเห็นเมือง ท่า แผนที่ สมุด และบันไดเหมือนกันในคู่ที่ประกาศรองรับ คง NeoForge 1.21.1 เป็นฐานเทียบ ไม่เพิ่มเรือ entity ใหม่ บอส ดันเจียน หรือปรับอัตราเกิดเมืองระหว่างพอร์ต เพราะจะทำให้ระบุสาเหตุของความต่างยากขึ้น

คำแนะนำคือให้ milestone แรกเป็น “build ที่ย้ายเครื่องมือแล้วบน NeoForge 1.21.1” จากนั้น “Fabric 1.21.1 ที่มีฟีเจอร์ครบ” แล้วค่อยเพิ่มคู่เกมรุ่นอื่น หมายเลข 1.0.0 หรือ 1.0.1 ของไฟล์สาธารณะตัดสินเมื่อกำหนดขอบเขตปล่อยได้ ห้ามเปลี่ยน metadata เป็นรุ่นใหม่ตั้งแต่ทำเอกสาร

### สิ่งที่ตรวจจาก repo รอบนี้

| จุด | สถานะฐาน 0.9.6 และผลต่อแผน |
|---|---|
| `Yggdrasil.java` | มี DeferredRegister ของบล็อก ไอเทม placement และ processor พร้อม events การค้า คำสั่งและโหลดโลก ต้องทำ adapter ให้ครบ |
| `ExpeditionMap.trades` | ผูก NeoForge และสร้าง map data ตอนสร้างข้อเสนอระดับ 3 ต้องรักษาเงื่อนไข Overworld/generator และไม่สร้าง map ID ซ้ำจาก callback ที่ถูกเรียกหลายรอบ |
| `ExpeditionWorldOrigin` | ใช้ SavedData ชื่อ `yggdrasil_world_origin` กฎเมืองเริ่ม 0.9.4 บันไดวนเริ่ม 0.9.5 และแบบเกาะรากเริ่ม 0.9.6 ต้องย้าย lifecycle โดยไม่เขียนรุ่นกำเนิดเซฟใหม่ |
| `CanopyWalk` | เก็บ cache ด้วย TreeShape วางแยกตามชังก์ มีกรอง stronghold/ท่าเรือ และมีทางเก่าหลายรุ่น ต้องมี fixture ทดสอบแต่ละรุ่น ไม่ตรวจเฉพาะ constructor ที่เลือกกฎใหม่ |
| รูปแบบทาง | ค้นจุดเริ่ม 96 มุม จำกัด 32 ทำเล เส้นละสูงสุด 420 ก้าว ชาน 6×6 ต้องรักษาเพดานงานและการตัดสินที่สร้างซ้ำได้ ห้ามใช้เวลานาฬิกาตัดการค้นจน seed เดิมได้คนละผัง |
| ผลตรวจ 0.9.6 | ชุดไบโอมจำลอง 125 แอ่งได้บันได 44 แห่ง ไบโอมจริง seed ผู้เล่นรัศมี 1 ได้ 4/9 ไม่มีชุดถูกกรอง stronghold เป็นฐานเทียบ ไม่ใช่เป้าให้ทุกแอ่งมีบันได |
| การเล่นจริง | เจ้าของยืนยัน “โอเคได้ละ” หลังลองบันได ไม่ได้ระบุว่าตรวจ client/server แผนที่ raid เซฟทุกรุ่น และทุก seed ครบแล้ว |
| Build | `build.ps1` อ่าน dependency จากเกมที่ติดตั้งในเครื่อง มีเลขเวอร์ชันไฟล์หลายจุด ต้องย้ายเป็น build จาก checkout ใหม่ได้ |
| CI | `.github/workflows/basin-preview.yml` ตรวจสูตร terrain สองกฎกับทางเรือ แต่ไม่ได้ compile NeoForge integration หรือ CanopyWalk จึงยังไม่ใช่ CI ของ JAR ปล่อย |
| เอกสาร | `HANDOFF-0.9.md`, `DEVELOPMENT.md` และหัวข้อ concept บางแห่งยังอ้างรุ่นเก่า ต้องแก้ทีละรายการตามสถานะจริง ไม่แทนเลขรุ่นทั่ว repo |

### งาน A — ตรึงฐานและทำข้อมูลเปรียบเทียบก่อนย้าย

1. เก็บ commit ฐาน `e254fc6`, SHA256 ของ JAR 0.9.6 และรายการไฟล์ภายใน ให้ใช้ไฟล์เดียวกับที่เจ้าของเล่นเป็นตัวเทียบ
2. เก็บผล seed 12345, 42, 9876, 2715643205197661502 และ -5956141534498808409 แยกไบโอมจำลองกับไบโอมจริง ต้องระบุช่วง grid, origin rules, Generate Structures และเวอร์ชันเครื่องมือ
3. เก็บ canonical digest ของแอ่ง เมือง ท่า ทางเรือ และ CanopyWalk โดยเรียงพิกัด+block state ก่อน hash ไม่พึ่งลำดับ HashMap หรือ timestamp ใน ZIP
4. ข้อมูล fixture ต้องมี town/no-town, ท่าร้าง, stronghold ใกล้/ไกล, seed ลบ, พิกัดชังก์ลบ และต้นไม้ทั้ง TIERED/SPREADING/TWIN บางต้นที่ไม่มีทางเป็นกรณีที่ต้องเก็บด้วย
5. ตรวจการเลือกกฎด้วย origin 0.8.2, 0.9.0–0.9.6, 1.0.x, ค่าว่างและค่าผิดรูปแบบ แยกจากการสร้างโลกจริง ทดสอบเปิด A → B → A ด้วย fixture ของ lifecycle ก่อนส่งให้เจ้าของลองในเกม

**ส่งมอบ** รายงาน baseline พร้อมคำสั่งสร้างซ้ำและ fixture เล็กที่อ่านได้ ห้ามนำเซฟส่วนตัว/log ที่มีข้อมูลส่วนตัวเข้า Git

**ผ่านเมื่อ** คำสั่งรายงาน seed/rules ถูกต้อง ผลสร้างซ้ำและชังก์กลับลำดับเท่ากัน และไม่มีการแก้สูตร worldgen เพื่อทำให้ baseline ผ่าน

### งาน B — Build มาตรฐานและ CI ของไฟล์มอด

1. ตรวจ tooling ทางการที่รองรับ NeoForge 21.1.268 และ Minecraft 1.21.1 จริงก่อนตรึง Gradle Wrapper/plugin/JDK ห้ามใช้เลข plugin ในรายงานเก่าโดยอัตโนมัติ
2. ทำ build NeoForge เดิมให้สำเร็จก่อนแยก loader ให้ metadata, resource expansion, mixin config, mapping และ output JAR ครบ แหล่งเลขเวอร์ชันควรมีจุดเดียว
3. คง `build.ps1` เป็นตัวเรียก workflow ชั่วคราว ตรวจสคริปต์ preview/QA ที่อ่าน `build/javac.args` แล้วปรับทางรับ classpath ใหม่โดยไม่ทำให้ชุดตรวจหยุดทำงาน
4. CI ต้อง checkout ใหม่ โหลด dependency และบิลด์ JAR ได้โดยไม่มี `D:/minecraft` รันชุดตรวจสูตร แม่แบบ village, finder, route/landing และ canopy ที่ใช้ API เกมแยกตาม dependency ที่จำเป็น
5. ตรวจผลภายใน JAR ทุก entry กัน test classes, Probe, logs, saves, game libraries และไฟล์ลับหลุด ตั้ง archive timestamp/order คงที่ หากยังทำไม่ได้ให้เทียบ entry digest และอธิบายสาเหตุที่ SHA ต่าง

**ผ่านเมื่อ** บิลด์บนเครื่องและ clean CI ได้ และ baseline เดิมตรง ย้ายเครื่องมือไม่ทำให้ layout/registry/loot เปลี่ยน

### งาน C — แบ่งโค้ดตามขอบเขตจริง

| ขอบเขตเสนอ | สิ่งที่รวม | สิ่งต้องพิสูจน์ |
|---|---|---|
| planner | Noise, Basin, BasinLayout, TreeShape, Terrain, VillageSite, OldLandingPlan และ RootLightPaths เท่าที่ไม่ดึง API เกม | dependency-free checks ยังทำงาน ไม่สร้าง static world context ร่วมข้ามโลกโดยไม่ตั้งใจ |
| Minecraft integration ของ 1.21.1 | Worldgen/WorldTree/CanopyWalk/OldLanding/RiverJournal และ data ที่ schema เหมือนกัน | lifecycle และ generation order ตรงฐาน |
| NeoForge adapter | registrations, events, commands, client initialization, metadata | ได้ไฟล์เดิมที่เล่นได้หลังย้าย |
| Fabric adapter | registrations/callbacks/commands/client entrypoint และ metadata ของ Fabric | ฟีเจอร์ครบตามตาราง ไม่เกิด client class loading บน server |
| API ของเกมรุ่นอื่น | adapter/overlay เฉพาะส่วนที่เปลี่ยน | ไม่มีการ if รุ่นเกมกระจายทั่ว planner และไม่ทำ metadata กว้างแทนการพอร์ต |

คำแบ่งนี้เป็นข้อเสนอ ยังไม่กำหนดให้ต้องมี 5 Gradle modules ทดลองย้าย registry กับ lifecycle ชุดเล็กบน tooling ที่เลือก แล้วตรวจ compile ก่อนจัดทั้งโปรเจกต์ ไม่เพิ่ม dependency ฝั่งผู้เล่นถ้าไม่ได้ใช้จริง

### งาน D — Fabric บน 1.21.1 ให้ครบพฤติกรรม

ลำดับลงมือคือ registration และ data → สีใบไม้ฝั่ง client → lifecycle/SavedData → commands → worldgen mixins → trades/map → โครงสร้างและรางวัล ทุกช่วงต้องบิลด์ NeoForge ต่อได้

ตรวจ descriptor ของ mixin ทั้งห้าตัว ลำดับเรียก `terrain`, `WorldTree.draw`, `CanopyWalk.draw`, โครงสร้างหมู่บ้าน และการกัน portal room ต้องดูพฤติกรรมในขั้นเดียวกับฐาน ห้ามลดความเข้ม injection ให้ “เปิดได้” โดยไม่ได้ทำงาน

| ระบบ | กรณีรับงานของ Fabric ที่ต้องเทียบ NeoForge |
|---|---|
| Terrain/ต้นไม้ | ผลสูตรบน input เดียวกันเท่ากัน รวม origin รุ่นเก่าและชังก์ติดขอบ |
| เมือง | placement, template ต่อชิ้น, POI/เตียง/loot และ Locate พบทุกขนาด |
| เรือ | เช็กพื้นที่กลับลำครบ 36 ช่อง รวมสะพาน ราว ค้ำ เสา โคม และสิ่งตกแต่งจากขั้นหลังสุด |
| CanopyWalk | พื้นต่อเนื่อง ช่องหัว ราว ชาน และไม่ตัดไม้/ทางเรือ ผลตัด stronghold ทั้งต้นเหมือนฐาน |
| Map/trades | ซื้อซ้ำ สลับผู้เล่น โหลดซ้ำ map ID/target ไม่หาย และไม่มีรายการค้านอกเงื่อนไข |
| สมุด/หีบ | ทิศถูก ยกสมุดออกแล้วยังอยู่ตามสถานะจริง ไม่มีแจกของใหม่จากการโหลดซ้ำ |
| Lifecycle | โหลดโลกใหม่/เก่า/ไม่มี origin และสลับโลก ไม่ปน seed, generator, rules หรือ cache |
| Client/server | loader ฝั่ง server ไม่อ้าง client class และผู้เล่นได้รับ lang สีใบและแผนที่ถูกต้อง |

**ผ่านเมื่อ** ข้อเทียบสูตรและ integration ผ่านทั้งหมด พร้อมรายการเล่นจริงที่เจ้าของตรวจได้ ยังไม่ติดป้าย “รองรับ Fabric” จาก build ผ่านเพียงอย่างเดียว

### งาน E — ความเสถียรและต้นทุนก่อนประกาศ 1.0.x

- เก็บ cold/warm p50, p95, max และจำนวนครั้งเรียก planner ตอนสร้างชังก์ ทำข้อเสนอค้า และ locate แยกจาก FPS ต้องระบุเครื่องและ seed เสมอ
- ใช้ 0.9.6 เป็น baseline ของ target เดิม ถ้า p95 เพิ่มเกิน 20% ให้ตรวจสาเหตุ ไม่ถือเป็นตัวเลขรับรองความเร็วข้ามเครื่อง ตั้งเป้า first build และ initial planning แยกจาก steady state
- ตรวจ memory ก่อน/หลังออกโลกและ cache eviction ตรวจ references จาก `Worldgen.overworld`, `BasinLayout`, `ExpeditionWorldOrigin` และ CanopyWalk หากพบรั่วให้เพิ่ม regression case ก่อนแก้
- ตรวจ config ที่อาจเปลี่ยนผัง ถ้าทำต้องบันทึกค่าตอนสร้างโลกและ schema ของกฎ ห้ามให้ค่า global ใหม่เปลี่ยนตำแหน่งในเซฟเดิมกลางทาง รุ่นแรกอาจส่งเฉพาะการวัดโดยไม่เพิ่ม config
- เปรียบเทียบผัง old-origin หลัง refactor ทุกครั้ง ไม่อัปเกรด origin อัตโนมัติ และไม่ทำ retrogen ลบ/สร้างบล็อกทับสิ่งที่ผู้เล่นสร้าง
- DH/มอดภูมิประเทศให้จัดเป็นการตรวจความเข้ากันได้แยก ระบุรุ่นและอาการจริงก่อนออกแบบ adapter ปัญหา LOD เก่ากับ generation ไม่ตรงกันต้องแยกวินิจฉัย ห้ามลบ cache/region ของผู้เล่นอัตโนมัติ

### งาน F — ขยาย Minecraft รุ่นอื่นและ Forge

เริ่มหลัง B–D มีฐานที่สร้างและตรวจซ้ำได้ ตรวจรุ่นเกม/loader/JDK/mappings ณ วันเริ่ม แล้วเลือกคู่ทดลองหนึ่งคู่ เก็บตาราง “วางแผน / build ผ่าน / offline ผ่าน / เกมผ่าน / server ผ่าน / เผยแพร่” ต่อคู่อย่างชัดเจน การขยายทั้งหมดในงานเดียวไม่ใช่เกณฑ์บังคับของรุ่นแรก

แยกงานย้าย signatures worldgen, registry codecs, structure NBT, item components, map data และ client rendering ทีละรอยต่อ ใช้ overlay เฉพาะ data ที่ต่าง ห้ามคัดลอกสูตร planner แล้วปล่อยให้ seed drift

Forge เป็นงานแยกเมื่อยืนยัน target และความต้องการของผู้เล่น ห้ามให้ Forge ที่ยังไม่ผ่านขวางการปล่อยคู่ที่ผ่านแล้ว การย้ายเซฟข้าม Minecraft/loader ยังไม่รับรองจนกว่าจะตรวจสำเนาเซฟครบ

### แผนตรวจรับและการเล่นที่บ้าน

1. **ทุก commit ที่เปลี่ยนพฤติกรรม** compile target ที่เกี่ยวข้อง ตรวจ fixture ที่กระทบ และ diff ของ data/mixin/generated outputs
2. **ก่อนเสนอรวม** baseline 5 seed และชุด 24 seed × 25 แอ่ง แยก counts ตามรุ่นทางเดิน ห้ามรายงานจำนวน 0 เป็นผ่านแม้ไม่มี assertion ล้ม
3. **ไบโอมจริง** ตรวจ template assembly, locate/stronghold และเช็ก final blocks ของเรือ/บันได จำนวนก่อนและหลังกรองต้องแสดงทั้งคู่
4. **เจ้าของเล่นจริงเมื่อพร้อม** โลกใหม่ seed ผู้เล่น เดินขึ้นลงจริง พายกลับลำ เปิดหีบ อ่านสมุด ซื้อแผนที่ ออกจากเกม/โหลดซ้ำ แล้วตรวจสำเนาโลก 0.8.2, 0.9.4, 0.9.5, 0.9.6 อย่างละกรณี
5. **server** ให้เจ้าของหรือผู้ที่ได้รับอนุญาตรัน dedicated server ผู้เล่นสองคน ตรวจเข้า/ออกพร้อมกัน แผนที่ ชังก์ และเวลา tick แยกจากผล singleplayer
6. **retest เฉพาะหลังแก้** เก็บ defect เป็น seed/XYZ/origin/loader/JAR SHA และขั้นทำซ้ำ แก้เคสต้นเหตุแล้วรัน regression ก่อนส่งทดสอบรอบรวม

เอกสารนี้ไม่อนุญาตให้ AI เปิด Minecraft, GameTest หรือ server เพิ่มเองตามกติกาเจ้าของ ภาพทดสอบในเกมต้องระบุรุ่นและไม่ใช้ภาพวาด concept เป็นหลักฐาน

### ลำดับ PR และการส่งต่อให้ AI ตัวอื่น

| งาน | ขึ้นกับ | ขนาดสัมพัทธ์ | ผลที่ต้องแนบ |
|---|---|---|---|
| A baseline + rules fixtures | ฐาน 0.9.6 | เล็ก–กลาง | seed table, digest, คำสั่ง |
| B build + CI | A | กลาง–ใหญ่ | clean build logs, JAR entries, version check |
| C แบ่งขอบเขตโค้ด | B | กลาง | output เท่าฐานทั้งก่อน/หลังย้าย |
| D Fabric parity | C | ใหญ่ | matrix ฟีเจอร์และ mixin ตรง target |
| E performance/save audit | A แล้วทำควบ B–D | กลาง | measurements และเซฟเดิม fixtures |
| F เกมรุ่นใหม่/Forge | B–E | ใหญ่ แยกต่อคู่ | port report และสถานะต่อ target |
| Release | คู่ที่จะปล่อยผ่านเกณฑ์ | เล็ก–กลาง | JAR/checksum/changelog/upload metadata |

ใช้ branch แผนเดิมนี้ต่อ ห้ามสร้าง roadmap ซ้ำ การทำโค้ดแต่ละช่วงแยก branch งานจากฐานล่าสุดหรือซ้อนเฉพาะ dependency ที่ต้องใช้จริงตาม AGENTS.md และส่ง PR ให้รีวิว ห้าม push งานพอร์ตเข้า main จากการยกเว้น push 0.9.6 ในครั้งก่อน

ทุก PR อธิบายพฤติกรรมที่เปลี่ยน tests ที่ผ่านและค้าง ความต่างของ origin และการย้อนกลับ หากมี bug ที่รู้ว่าต้องแก้ก่อนรับให้เป็น Draft ไม่มีการตั้งวันเสร็จก่อนทดลอง build และสรุปจุดพอร์ตจริง

### เกณฑ์ปล่อยและสิ่งที่ยังต้องตัดสิน

- คู่ปล่อยชุดแรกเสนอ NeoForge 1.21.1 + Fabric 1.21.1 หาก Fabric ยังติดปัญหาให้แสดงสถานะตรงจริง ไม่ยก metadata หรือ JAR ทดสอบเป็นรองรับแล้ว
- ไม่มี bug ที่ทำข้อมูลหาย ทางเข้าห้อง End ถูกทำลาย เรือถูกกั้น หรือ client/server crash ค้างอยู่สำหรับคู่ที่จะปล่อย
- เลขใน mod metadata, ชื่อ JAR, checksum, README, DESCRIPTION, Changelog, Seed Map และ release matrix ตรงกัน ชื่อไฟล์ต้องบอก Minecraft/loader ให้ผู้ใช้เลือกถูก
- เก็บ origin rules แยกจากเลข release เมื่อ refactor แล้วต้องมี migration ที่อ่านข้อมูลเก่าได้ ไม่มีการแทน `0.9.6` เป็น `1.0.x` ทั่วไฟล์แบบเหมารวม
- คืนข้อมูลย้อนกลับด้วย backup เท่านั้น ไม่รับรอง downgrade เซฟที่ถูกเขียนด้วย runtime ใหม่แล้ว
- รอเลือกหมายเลข 1.0.0/1.0.1, จำนวนคู่ที่ดูแล และจะรับรอง cross-loader save หรือเพียงโลกใหม่ก่อนลงมือพอร์ตจริง ตัวเลือกเริ่มต้นคือคงชื่อแผน 1.0.1 และใช้โลกใหม่สำหรับ target ใหม่
- งานถัดไปที่ทำได้ทันทีเมื่อเจ้าของสั่งลงมือคือ **A baseline/fixtures จาก 0.9.6** ไม่ใช่เปลี่ยน dependency ทุกตัวพร้อมเพิ่ม loader

## ภาคบันทึกงานวิจัยเดิม 9 ธันวาคม 2026

ข้อความด้านล่างเก็บบริบทเดิม ไม่ใช่ลำดับงานล่าสุด ให้ใช้ A–F ฐาน 0.9.6 และงานวิจัยเพิ่ม 10 ธันวาคมด้านบน โดยเฉพาะสถานะ Forge ที่เปลี่ยนแล้ว ยังไม่ได้เริ่มพอร์ตหรือเปลี่ยนโค้ดมอด

## ข้อเสนอหลัก

ปล่อยและตรวจรับ 0.9.4 บน Minecraft 1.21.1 + NeoForge ให้เรียบร้อยก่อน ให้รอบ 1.0.1 เน้นการใช้ร่วมกับหลาย loader โดยเริ่มจาก Fabric บน Minecraft 1.21.1 ซึ่งแยกปัญหา loader ออกจากปัญหาข้ามรุ่นเกมได้ จากนั้นพอร์ตไปสายปัจจุบันด้วย NeoForge/Fabric ตามที่ loader มีรุ่นรองรับจริง ส่วน Forge เพิ่มเมื่อมีผู้ใช้หรือ modpack เป้าหมายชัดเจน

เป้าหมายระยะยาวคือผู้เล่นเลือกหลายรุ่นได้ แต่ประกาศรายคู่ Minecraft + loader ที่ทดสอบผ่าน คำว่า “1.21 ขึ้นไป” ไม่ควรหมายถึง JAR เดียวใช้ทุก patch หรือรองรับทุกรุ่นทันที การขยายสาม loader คูณหลายรุ่นเพิ่มทั้งจำนวน build และจำนวนชุดทดสอบ

## ข้อเท็จจริงที่ตรวจแล้ว

| ประเด็น | หลักฐานและข้อจำกัด |
|---|---|
| Minecraft Java ปัจจุบัน | 26.4 มีประกาศทางการแล้ว [ประกาศ Minecraft](https://www.minecraft.net/en-us/article/minecraft-java-edition-26-4) |
| Fabric ปัจจุบัน | มีบทความรองรับ 26.4 ลงวันที่ 8 ธันวาคม 2026 พร้อมเครื่องมือ Loom 1.19, Gradle 9.8.0 และ Loader 0.20.1 ณ วันเขียน ไม่ควรนำเลขเหล่านี้ไปใช้กับทุก target โดยอัตโนมัติ [Fabric 26.4](https://fabricmc.net/2026/12/08/264.html) |
| Forge ปัจจุบันที่เห็นในหน้าดาวน์โหลด | หน้า landing แสดง Minecraft 26.3 และ Forge 66.1.11 ยังไม่เห็น 26.4 ณ รอบตรวจนี้ จึงยังไม่ประกาศแผนปล่อย Forge 26.4 [Forge downloads](https://files.minecraftforge.net/net/minecraftforge/forge/) |
| NeoForge ปัจจุบัน | เว็บไซต์มีข่าว 26.1 และตัวเลือกดาวน์โหลดแบบ dynamic การอ่านครั้งนี้ยังยืนยัน build สำหรับ 26.4 ไม่ได้ ต้องตรวจ repository metadata และ MDK ก่อนตรึง target [NeoForge](https://neoforged.net/) · [รายการเวอร์ชัน](https://maven.neoforged.net/api/maven/versions/releases/net/neoforged/neoforge) |
| รอยต่อ 1.21.11 → 26.1 | Fabric ระบุว่าเกมยกเลิก obfuscation, เปลี่ยนเครื่องมือ build/remap, ย้ายไป official names และใช้ Java 25 เป็นขั้นต่ำของ Gradle JVM เป็นงานพอร์ตจริง แม้มอดไม่เพิ่มฟีเจอร์ [Fabric 26.1](https://fabricmc.net/2026/03/14/261.html) |
| มอดใน repo | metadata ระบุ Minecraft [1.21.1] และ NeoForge [21.1.268,21.2) เป็นรุ่นเดียว build.ps1 อ่าน JAR จากเกมที่ติดตั้งในเครื่อง ไม่ใช่ build ที่เตรียม dependency ใหม่ได้จาก checkout อย่างเดียว |

สถานะ loader ต้องตรวจอีกครั้งตอนเริ่มพอร์ตและก่อนปล่อยจริง โดยเฉพาะ 26.4 ที่เพิ่งออก การมี loader ให้ดาวน์โหลดไม่ได้พิสูจน์ว่า Yggdrasil Basin ใช้งานได้

## ตารางรุ่นเกมที่ต้องประเมิน

ตารางนี้แบ่งกลุ่มสำหรับจัดลำดับงานเท่านั้น ไม่ใช่คำรับรองว่า patch ในกลุ่มใช้ binary เดียวกันได้

| กลุ่มเกม | บทบาทเสนอ | สิ่งต้องตรวจ |
|---|---|---|
| 1.21 และ 1.21.1 | ให้ 1.21.1 เป็นฐานที่รองรับแล้ว ไม่ย้อนทำ 1.21.0 โดยอัตโนมัติ | ตรวจรายการดาวน์โหลดและผู้ใช้ก่อนเพิ่ม 1.21.0 เป็น target แยก |
| 1.21.2–1.21.4 | รุ่นกลางที่อาจมีผู้ใช้ modpack | ตรวจ migration ต่อ patch, worldgen methods, registry, data format และ client APIs |
| 1.21.5–1.21.8 | กลุ่มถัดมาที่ต้องประเมินแยก | แม่แบบโครงสร้าง NBT, codec, text/item/map data, client rendering และ tags |
| 1.21.9–1.21.11 | ปลายสาย 1.21 | ทบทวน saved data และ method signatures ใหม่ อย่าสมมติว่าคล้าย 1.21.1 เพราะชื่อรุ่นขึ้นต้นเหมือนกัน |
| 26.1–26.3 | ช่วงเปลี่ยนเครื่องมือและ API | Java 25, official names, build plugins และข้อมูลเซฟ ใช้ migration primer ทีละรอยต่อ |
| 26.4 | เป้าหมายปัจจุบัน | เริ่มได้เมื่อ loader/tooling พร้อม ต้องตรวจการเปลี่ยน API เพิ่มจาก 26.3 |

NeoForge มี primer แยกตามรอยต่อเกมหลายช่วง รวม 1.21.1→1.21.2, 1.21.4→1.21.5, 1.21.8→1.21.9 และ 1.21.11→26.1 จึงควรใช้แต่ละเอกสารเป็นรายการตรวจของ vanilla API แม้ทำ Fabric [1.21.2 primer](https://docs.neoforged.net/primer/docs/1.21.2/) · [1.21.5 primer](https://docs.neoforged.net/primer/docs/1.21.5/) · [1.21.9 primer](https://docs.neoforged.net/primer/docs/1.21.9/) · [26.1 primer](https://docs.neoforged.net/primer/docs/26.1/)

## สิ่งที่โค้ดปัจจุบันต้องแยก

| ส่วน | ไฟล์ตัวอย่าง | แนวทาง |
|---|---|---|
| สูตรคำนวณที่ไม่ผูก Minecraft API | Noise, Basin, BasinLayout, Terrain, TreeShape, VillageSite, OldLandingPlan | ให้เป็นส่วนกลาง รักษาการสุ่มและ world rules ใช้ regression เดิม |
| งานใช้ Minecraft API | Worldgen, WorldTree, CanopyWalk, OldLanding, RiverJournal, SunLeaves, SwapBlockProcessor, BasinVillagePlacement | แชร์ภายในรุ่นเกมที่ API เหมือนกัน แยก adapter ตาม API ที่เปลี่ยนจริง |
| Loader bootstrap และ events | Yggdrasil, ExpeditionMap.trades, ExpeditionWorldOrigin event handlers | NeoForge event bus/deferred register แปลงเป็น Fabric registration/callback โดยเก็บพฤติกรรมเดียวกัน |
| Client อย่างเดียว | LeafColors และการลงทะเบียนสีใบไม้ | แยก client entrypoint ป้องกัน dedicated server โหลด client class |
| จุดฉีด worldgen | TerrainMixin, BaseHeightMixin, DecorationMixin, StructureMixin, StructureCheckMixin | ตรวจ descriptor และลำดับ generation ใหม่ทุก target ใช้ fail-fast และรายงานเมื่อ mixin ไม่ทำงาน |
| ข้อมูลและ assets | biome, structure pools, NBT templates, blockstates, models, lang, textures | แชร์ไฟล์เมื่อ schema และชื่อ ID ตรงกัน แยก overlay/datagen เมื่อรูปแบบต่างกัน |

ตัวอย่างที่ยืนยันว่าขยายช่วงเวอร์ชันใน metadata อย่างเดียวไม่ได้ คือ TerrainMixin ใช้ GenerationStep.Carving และรับ argument นี้ใน applyCarvers แต่ primer 1.21.2 ระบุว่าทั้ง enum และ argument ถูกถอดออกแล้ว ต้องพอร์ต injection จริง [การเปลี่ยน 1.21.2](https://docs.neoforged.net/primer/docs/1.21.2/)

StructureMixin ปัจจุบัน redirect Structure.generate ด้วย descriptor ยาว ส่วน TerrainMixin inject applyCarvers ที่ RETURN แล้วคัด Carving.AIR จุดเหล่านี้ต้องพิสูจน์ว่าเรียกในเวลาเดียวกันบน target ใหม่ การ compile ผ่านอย่างเดียวไม่ตรวจว่าพื้นแอ่ง ต้นไม้ และการกันโครงสร้างเกิดถูกขั้นตอน

## เปรียบเทียบแนวทางจัดโปรเจกต์

| วิธี | ใช้โค้ดร่วม | ภาระเพิ่ม | ความเหมาะสม |
|---|---|---|---|
| MultiLoader Template | common + module ของ loader ใช้ adapter ของเรา | ต้องทำ event/registry bridge ที่มอดใช้เอง | แนะนำให้ทดลองก่อน เพราะสูตร worldgen ของเราแยกจาก loader ได้อยู่แล้ว |
| Architectury Plugin และอาจใช้ Architectury API | common module และ API กลางสำหรับบางระบบ | dependency/tooling ต้องมีรุ่นที่ตรงทุก target และยังต้องพอร์ต mixins/vanilla API | เหมาะถ้า event/registration ที่ใช้ร่วมเพิ่มมาก ต้องแยกบทบาท plugin จาก API |
| branch แยกเต็มสำหรับทุกคู่ | พอร์ตแต่ละคู่ได้อิสระ | แก้บั๊กซ้ำ cherry-pick ยาก สูตรคำนวณเสี่ยงต่างกัน | ใช้ได้กับ API era ที่ต่างมาก แต่ไม่ควรคัดลอก planner ทุก loader |

[MultiLoader Template](https://github.com/jaredlll08/MultiLoader-Template) ใช้ common source set กับ loader modules ส่วน [Architectury Plugin](https://docs.architectury.dev/plugin/introduction/) มีหน้าที่ช่วยจัด common module หลาย loader การเลือกเครื่องมือใดไม่ทำให้รองรับ Minecraft ทุกรุ่นทันที และไม่จำเป็นต้องเพิ่ม Architectury API เพียงเพราะใช้ plugin โดย README ของ API แยกว่าตัว runtime API เป็น optional [Architectury API](https://github.com/architectury/architectury-api)

ตัวอย่างโครงการโลกเกมที่ควรอ่านคือ [TerraBlender](https://github.com/Glitchfiend/TerraBlender) ซึ่งมีการแยก common/fabric/forge/neoforge ในสาย 26.3 ใช้ดูวิธีจัด build และ registration เท่านั้น ไม่ได้เสนอให้เพิ่ม TerraBlender เป็น dependency ของมอดนี้ การใช้ biome datapack อย่างเดียวเป็นตัวอย่างไม่พอสำหรับมอดเราที่มี custom blocks, saved data, commands และ mixins

## ลำดับงานที่เสนอ

### ระยะ A เก็บฐาน 0.9.4

ปล่อยหลังเจ้าของทดสอบที่บ้านและ Dot รีวิว บันทึก worldgen rules, seed/พิกัด, หมู่บ้าน ท่าเก่า ชานต้นไม้ แสง น้ำ และโลกรุ่นเก่าไว้เป็นฐาน อัตราเมือง 58.4% ได้รับการยอมรับแล้ว ไม่เปิดประเด็นปรับอัตราเกิดจากงานพอร์ต

เกณฑ์ผ่านคือ build/review ผ่านและชุดทดสอบเกมของเจ้าของเสร็จ โดยยังคง Minecraft 1.21.1 + NeoForge เป็นรุ่นที่ดูแลได้

### ระยะ B ย้ายเครื่องมือ build โดยคง target เดิม

เปลี่ยนจาก build.ps1 ที่พึ่งโฟลเดอร์ติดตั้งเกมไป Gradle Wrapper กับ MDK/tooling ทางการ ตรึง dependencies และ toolchain ให้ checkout ใหม่ใน CI build ได้ ไม่บรรจุ Minecraft JAR ไว้ใน repo ให้ PowerShell เดิมเป็นตัวเรียก workflow ได้ระหว่างเปลี่ยนผ่าน

แยก common planner, Minecraft integration และ loader module เท่าที่จำเป็น ทดสอบผล worldgen เดิมก่อนเพิ่ม Fabric อย่าอาศัยชื่อ version ของ JAR เป็นหลักฐานว่าพฤติกรรมเหมือนเดิม [NeoForge getting started](https://docs.neoforged.net/docs/gettingstarted/) · [Forge getting started](https://docs.minecraftforge.net/en/1.21.x/gettingstarted/)

### ระยะ C Fabric 1.21.1

พอร์ต registration, events, trades, commands, client colors, world origin lifecycle และ mixin configuration ให้ใช้ฟีเจอร์เดียวกับ NeoForge ตรวจ seed เดียวกันและ vanilla biome input เดียวกันว่าผังสูตรกลางตรงกัน ก่อนเทียบ generation จริง

เสนอให้นี่เป็นขอบเขตเริ่มต้นของ 1.0.1 คู่ 1.21.1 + NeoForge และ 1.21.1 + Fabric ปล่อยได้เมื่อทั้ง client และ dedicated server ผ่าน การรองรับ Forge ไม่จำเป็นต้องผูกเป็นเงื่อนไขให้ Fabric รอ

### ระยะ D พอร์ตไปเกมปัจจุบัน

เลือก 26.4 + Fabric ซึ่งมีประกาศรองรับแล้ว และ 26.4 + NeoForge เมื่อยืนยัน build/toolchain ได้ ถ้ายังไม่พร้อม ให้ใช้ 26.3 เป็น candidate ที่ระบุเลขชัดเจนโดยตรวจอีกครั้ง แยกงานเปลี่ยน Java/build/mappings ออกจากงาน API โลกเกม ใช้ primer ไล่ตรวจแต่ละรอยต่อแม้ไม่ปล่อยรุ่นกลางทั้งหมด

เกณฑ์ผ่านรวมโลกใหม่ โหลดซ้ำ ข้ามชังก์ registry/data validation, map/trade IDs, เกิดเมือง/ท่า และการกัน structure ไม่มี requirement ว่า vanilla biome รอบแอ่งต้องตรงกับ 1.21.1 เพราะสูตรเกมอาจเปลี่ยน

### ระยะ E Forge และรุ่นกลาง

เพิ่ม Forge 1.21.1 หรือรุ่นที่มี modpack ขอใช้งานจริงก่อน ประเมินทีละคู่ด้วยเกณฑ์เดียวกัน ทั้ง build, mixin, events, client/server, save และ performance อย่าเพิ่มทุก 1.21.x เพียงเพื่อให้ช่อง supported versions ยาวขึ้น

1.0.1 อาจครอบคลุมระยะ C ก่อน ส่วนระยะ D/E จัดเป็นรุ่นติดตาม เช่น 1.0.2 หรือ 1.1.0 ตามขนาด API ที่เปลี่ยน เจ้าของเป็นคนกำหนดเลขรุ่นสุดท้าย แผนนี้ไม่ได้บังคับการเปลี่ยนเลขจากที่ผู้ใช้เสนอ

## การรักษาโลกและ seed

- คง mod ID, block/item/biome/structure IDs, property names และ saved-data key เดิม โดยตรวจ schema ต่อ target
- ExpeditionWorldOrigin ปัจจุบันบันทึกรุ่นกำเนิดโลกใน yggdrasil_world_origin และไม่อัปเกรดโลกเพียงเปิดเซฟ ต้องรักษาพฤติกรรมนี้ ไม่ใช้เลข 1.0.1 ไปเปลี่ยนกฎเมืองของโลกเก่า
- แยก game version, loader, mod version, worldgen rules และ save schema ในผลทดสอบ ชื่อ “รุ่นโลก” ต้องไม่สับสนกับรุ่นมอดที่เปิดปัจจุบัน
- การได้ผังสูตรกลางเหมือนกันจาก seed เดียว ไม่เท่ากับ vanilla biomes, surface height หรือ structure placement เหมือนกันข้าม Minecraft ทุกเวอร์ชัน
- การย้ายเซฟ NeoForge ↔ Fabric ยังไม่ยืนยัน ต้องทดลองสำเนาโลกที่มีใบไม้ custom, หมู่บ้าน, สมุด, แผนที่, ชาวบ้านและชังก์เดิม/ใหม่ครบก่อนประกาศ รองรับการติดตั้งสอง loader แยกกันไม่ได้แปลว่าสลับ loader ในเซฟได้อย่างปลอดภัย
- การอัปเกรดข้ามรุ่นเกมเป็นอีกชุดทดสอบหนึ่ง ไม่รับประกัน downgrade และไม่จำเป็นต้องรับประกันการย้ายเซฟทุกคู่เพื่อปล่อยมอดแบบหลาย loader

## CI และการทดสอบที่ต้องมี

| ชั้นตรวจ | ต้องพิสูจน์ |
|---|---|
| สูตรกลาง | seed/hash, outline, tree, river, village/landing, LEGACY/TOWNS, chunk order ให้ตรง baseline ภายในกฎเดียวกัน |
| Build ต่อ target | dependencies ดาวน์โหลดได้ metadata และ resource schemas ถูกต้อง mixin config อยู่ใน JAR ชื่อไฟล์/รุ่นไม่สลับ |
| Integration | registration, world lifecycle, structure locate, saved data, maps/trades และ injection เข้า method จริง |
| Dedicated server | ไม่โหลด client-only classes เปิด/บันทึก/ปิด server ได้ตามชุดทดสอบที่เจ้าของอนุญาต |
| เกมจริงที่บ้าน | โลกใหม่/เก่า ข้ามชังก์ แสงใต้ใบไม้ น้ำรั่ว ทางเดิน เรือ NPC map/trade และโหลดซ้ำ |
| Performance | seed/พิกัด/ระยะมอง/เครื่อง/กราฟิกเดียวกัน วัดสร้างชังก์ เวลาหยุดค้าง หน่วยความจำ และ FPS ตอนหันเข้าต้นไม้เทียบฐานของ target นั้น |

วัดต้นทุน worldgen กับต้นทุน render แยกกัน MultiLoader เองไม่ควรถูกโฆษณาว่าช่วย FPS การรวม logic ไม่ควรทำให้เรียก Terrain.plan หรือค้นหาหมู่บ้านซ้ำมากขึ้น เก็บ cache key ที่รวม seed, dimension/world identity และ rules ตามความจำเป็น ไม่ให้โลกสองใบใช้ cache ปนกัน

คำสั่งเปิดเกมหรือ server จะไม่รันในรอบวางแผนนี้ เจ้าของยังเป็นผู้ทดสอบเกมที่บ้าน ห้ามตีความหัวข้อ integration ในเอกสารว่าได้รับอนุญาตให้เปิดเกมแล้ว

## นโยบายปล่อยที่เสนอ

เริ่มจาก release เสถียรที่ผ่านการตรวจ ไม่มี snapshot/pre-release ในรายการรองรับทั่วไป เก็บตารางต่อคู่พร้อมสถานะ วางแผน / build ผ่าน / เกมผ่าน / เผยแพร่แล้ว รุ่นที่เลิกดูแลประกาศชัดเพื่อไม่ต้องซ่อมย้อนหลังทุก patch

ตั้งชื่อไฟล์แบบ yggdrasil-basin-1.0.1-mc1.21.1-neoforge.jar และ yggdrasil-basin-1.0.1-mc1.21.1-fabric.jar กำหนด metadata และ dependency ranges ของแต่ละไฟล์ตรง target ที่ทดสอบ ติด tag Minecraft และ loader บน CurseForge/Modrinth ให้ตรงไฟล์จริง ไม่ตั้งช่วงกว้างครอบคลุมที่ยังไม่ตรวจ

โค้ดและ assets ที่มอดเป็นเจ้าของใช้ร่วมได้ตาม license ของโครงการ หากนำ template build หรือ API มาใช้ให้คง notice/license ที่เกี่ยวข้อง ตรวจที่มาของบ้าน/ข้อมูลที่ดึงจากเกม และไม่ใส่ vanilla game JAR หรืออ้างว่าเป็นเจ้าของ vanilla assets ประเด็น redistribution ต้องอ่าน EULA/นโยบาย Mojang และ license ของ dependency ก่อนปล่อย ไม่สรุปสิทธิ์จากการที่ไฟล์อยู่ในเครื่อง [Minecraft EULA](https://www.minecraft.net/en-us/eula)

## สิ่งที่ยังไม่ทราบและควรตัดสินก่อนลงมือ

1. ผู้เล่นต้องการ Fabric หรือ Forge มากกว่าในรุ่นเกมใด ต้องใช้ยอดดาวน์โหลด/คำขอจริง ไม่เดาความนิยม
2. NeoForge 26.4 พร้อม MDK ที่เหมาะกับโครงการหรือยัง ต้องยืนยันจาก metadata ใหม่
3. ความเข้ากันของ worldgen mixins กับแต่ละ loader และมอดสร้างโลกอื่น ยังไม่ผ่านการทดลอง
4. ต้องการรับประกันการย้ายเซฟระหว่าง loader หรือเพียงติดตั้งเล่นใหม่ได้ ถ้ารับประกันย้ายเซฟจะมีต้นทุนตรวจเพิ่ม
5. จะดูแลรุ่นหลักพร้อมกันกี่สาย เริ่ม 1.21.1 กับรุ่นปัจจุบันสองสายแล้วค่อยเพิ่มเป็นข้อเสนอที่ควบคุมภาระได้
6. การเลือก MultiLoader Template หรือ Architectury ควรพิสูจน์ด้วยการพอร์ต registration/event เล็กหนึ่งชุดบน branch งานก่อนตัดสิน ไม่เริ่มสร้าง abstraction ครบทุก API ล่วงหน้า

ไม่มีการประมาณวันเสร็จจนกว่าจะสำรวจ compile errors และ mixin targets ของรุ่นใหม่ ความซับซ้อนสัมพัทธ์คืองาน Fabric บนเกมเดิมระดับกลาง งานข้าม 1.21.1 ไป 26.x สูง และการเปิดทุก patch พร้อมสาม loader สูงสุดจากจำนวนชุดตรวจ ไม่ใช่เพียงจำนวนไฟล์โค้ด
