# แผน 1.2 · Modpack & Server Ready

เขียนเมื่อ 15 ธันวาคม 2026 บนสาขา `docs/1.2-modpack-ready` (ต่อยอดจาก `feat/1.1-heartwood`) · สถานะ **แผนและงานรีเสิร์ช ยังไม่มีโค้ดในมอด**

รุ่น 1.2 มุ่งเตรียม Yggdrasil Basin ให้พร้อมเข้า **Modpack ขนาดกลาง–ใหญ่ (100–300+ มอด)** และ **เซิร์ฟเวอร์เล่นหลายคน (SMP)** ได้อย่างปลอดภัย โดยไม่เพิ่มเนื้อหาที่ทำให้สโคปบานปลาย และยังคงความเข้ากันได้กับโลก 1.0.x / 1.1.0 แบบ 100% เมื่อใช้ค่าเริ่มต้น

---

## 1. เป้าหมายและข้อตกลงหลัก

| เรื่อง | เป้าหมาย | เหตุผล |
|---|---|---|
| ค่าเริ่มต้น (Defaults) | ตรงกับ 1.1.0 ทุกพิกัดเมื่อไม่แก้ config | ไม่ทำลาย seed, offline baseline หรือเซฟเดิม |
| ความปลอดภัยของ Mixin | ไม่มี `@Redirect` เหลืออยู่ในทั้ง 4 JAR | `@Redirect` ชนกับมอด worldgen/structure อื่นได้ง่ายที่สุดใน Modpack |
| ระบบ Config | ไฟล์ JSON กลางตัวเดียว (`config/yggdrasil-basin.json`) อยู่ใน `src/main/java` (pure Java + Gson) | รักษาขอบเขต loader-neutral (`verifyLoaderSeparation`) ไม่ต้องพึ่ง Cloth/ForgeConfig ภายนอก |
| ความปลอดภัยของเซฟเมื่อแก้ Config | ค่าที่เปลี่ยนผังโลก (เช่นระยะห่างแอ่ง) บันทึกลง `ExpeditionWorldOrigin` ตอนสร้างโลกใหม่เท่านั้น | อัปเดต Modpack หรือแก้ config ภายหลังแล้วไม่ทำให้ขอบชังก์ของเซฟเดิมขาด |
| มอดโครงสร้างและไบโอมอื่น | ควบคุมผ่าน Datapack Tags และ Config ได้ | ใช้ร่วมกับ YUNG's, Terralith, Tectonic, CTOV, KubeJS, FTB Quests ได้โดยไม่ต้องแก้โค้ด |
| Pre-gen & Async Chunk Gen | แคชไม่เกิด stampede เมื่อรัน Chunky / C2ME | กัน RAM บวมและกันเธรดคำนวณผังซ้ำพร้อมกันตอน pre-gen แผนที่ใหญ่ |
| ขอบเขต 4 Targets | ทำพร้อมกันครบ NeoForge 1.21.1, Fabric 1.21.1, Fabric 26.4, NeoForge 26.4 | โครงสร้างพอร์ตยังคงเดินหน้าไปด้วยกัน |

---

## 2. ผลรีเสิร์ชจากโค้ดปัจจุบัน (Audit จุดเสี่ยงใน Modpack)

จากการตรวจสอบซอร์สโค้ดจริงบนสาขา `feat/1.1-heartwood` พบ **6 จุดเสี่ยงหลัก** ที่จะเกิดปัญหาเมื่อนำมอดไปรวมกับมอดอื่นใน Modpack:

### 2.1 `@Redirect` ใน Mixin (เสี่ยงแครชตอนเปิดเกม)
- `src/main/java/forest/yggdrasil/mixin/DecorationMixin.java` (บรรทัด 24) และ `ports/common-26.4/src/main/java/forest/yggdrasil/mixin/DecorationMixin.java` (บรรทัด 24): ใช้ `@Redirect` ที่ `ChunkGenerator.applyBiomeDecoration` (`Set.retainAll`)
- `src/main/java/forest/yggdrasil/mixin/StructureMixin.java` (บรรทัด 23): ใช้ `@Redirect` ที่ `ChunkGenerator.tryGenerateStructure` (`Structure.generate`) *(หมายเหตุ: ฝั่ง `ports/common-26.4` เปลี่ยนไปใช้ `@Inject` บน `Structure.generate` แล้ว จึงปลอดภัยกว่าฝั่ง 1.21.1)*
- **ผลกระทบใน Modpack:** มอดอย่าง Lithostitched, C2ME, Structure Essentials หรือมอด worldgen อื่นที่แตะจุดเดียวกันจะชน `@Redirect` และแครชตอนบูตทันที

### 2.2 โครงสร้างจากมอดอื่นเกิดทับแอ่งและต้นโลกได้หมด
- `Worldgen.keep()` (`src/main/java/forest/yggdrasil/Worldgen.java` บรรทัด 631–635):
  ```java
  if (holder.is(StructureTags.EYE_OF_ENDER_LOCATED)) return true;
  return holder.unwrapKey().map(k -> !k.location().getNamespace().equals("minecraft")).orElse(true);
  ```
- โค้ดเดิมปล่อยให้โครงสร้างจากมอดอื่น **ทุกตัว** ผ่านเข้าแอ่งได้หมด ใน Modpack ที่มี Structory, Towns & Towers, CTOV, Dungeons Arise หรือ Repurposed Structures จะเจอสิ่งก่อสร้างลอยกลางอากาศเหนือแอ่งที่ถูกขุด หรือเกิดชนต้นโลก/เมือง Rootbank

### 2.3 ระบบกด Stronghold (`sinkStronghold`) ไม่ทำงานกับ YUNG's Better Strongholds
- `Worldgen.sinkStronghold()` (`Worldgen.java` บรรทัด 589) และ `Worldgen.portalRooms()` (บรรทัด 621) ตรวจด้วย `structure instanceof StrongholdStructure`
- **YUNG's Better Strongholds** (และมอดแทนที่ Stronghold ส่วนใหญ่) ใช้คลาส Jigsaw/Structure ของตัวเองแต่ติดแท็ก `#minecraft:eye_of_ender_located`
- **ผลลัพธ์ปัจจุบัน:** `keep()` เก็บ YUNG's Stronghold ไว้ (ไม่ลบ) แต่ `sinkStronghold()` ข้ามมันไป ทำให้ Stronghold ถูกแอ่งขุดผ่ากลางห้องพอร์ทัลได้

### 2.4 การตรวจไบโอมน้ำสำหรับขอบแอ่งพึ่งชื่อ Path อย่างเดียว
- `Worldgen.biomes()` (`Worldgen.java` บรรทัด 69–71) ส่ง `k.location().getPath()` เข้า `BasinLayout.waterOf(path)` ซึ่งเช็กแค่คำว่า `"ocean"`, `"beach"`, `"river"`, `"swamp"`, `"shore"`
- ไบโอมน้ำจากมอด (เช่น Terralith `mirage_isles`, Biomes O' Plenty `bayou` / `wetland` / `marsh` / `gravel_beach`) ที่ชื่อไม่มีคำเหล่านี้จะถูกมองเป็นบก ทำให้ขอบแอ่งยกสันดินกั้นน้ำผิดธรรมชาติ

### 2.5 ระยะห่างแอ่งและ Structure Placement ถูก Hardcode
- `Basin.java` (บรรทัด 10–12): `SITE = 6144`, `CELL = SITE * 2` (`12288`), `MARGIN = 1600`
- `BasinVillagePlacement.java` (บรรทัด 19–24): ส่ง `REGION = Basin.CELL / 16` (`768` ชังก์) เข้า constructor ของ `RandomSpreadStructurePlacement` ตอนโหลด registry ก่อนโหลดโลก
- หากเปลี่ยนความถี่แอ่งใน Config จะต้องให้ `BasinVillagePlacement` อ่าน `spacing()` แบบไดนามิกตามโลกที่เปิดอยู่ ไม่เช่นนั้น `/locate structure #yggdrasil:rootbank` และการเกิดเมือง Rootbank จะคลาดกับตำแหน่งแอ่ง

### 2.6 Cache Stampede ระหว่าง Pre-gen (Chunky / C2ME)
- `BasinLayout.java` (บรรทัด 132): `if (CACHE.size() > 64) CACHE.clear();`
- เมื่อรัน Chunky หรือ C2ME หลายเธรดพร้อมกันข้ามพื้นที่ใหญ่เกิน 64 แอ่ง การเรียก `CACHE.clear()` จะล้างทั้งแคชพร้อมกัน ส่งผลลูกโซ่ให้ `WeakHashMap` ของ `CanopyWalk.CACHE` และ `Heartwood.CACHE` (ซึ่งใช้ `TreeShape` จาก `BasinLayout` เป็น key) ถูก GC เก็บไปด้วย ทำให้เธรดจำนวนมากต้องคำนวณ `BasinLayout` + `CanopyWalk` + `HeartwoodPlan` ซ้ำพร้อมกัน

---

## 3. แผนการดำเนินงานแบบเป็นขั้น (S0–S5)

### ขั้น S0 · Mixin Safety (กำจัด `@Redirect`)
**เป้าหมาย:** ไม่มี `@Redirect` เหลือในทั้ง 4 JAR

1. **`DecorationMixin.java`** (ทั้ง `src/main/java` และ `ports/common-26.4`):
   - เปลี่ยน `@Redirect` บน `Set.retainAll` เป็น MixinExtras `@WrapOperation`:
     ```java
     @WrapOperation(method = "applyBiomeDecoration",
         at = @At(value = "INVOKE", target = "Ljava/util/Set;retainAll(Ljava/util/Collection;)Z"))
     private boolean yggdrasil$keepBasin(Set<Holder<Biome>> biomes, Collection<?> possible, Operation<Boolean> original) {
         Holder<Biome> basin = null;
         for (Holder<Biome> biome : biomes) if (biome.is(Worldgen.BIOME)) basin = biome;
         boolean changed = original.call(biomes, possible);
         if (basin != null) biomes.add(basin);
         return changed;
     }
     ```
2. **`StructureMixin.java`** (เฉพาะ `src/main/java` ของ 1.21.1 — ฝั่ง 26.4 เป็น `@Inject` แล้ว):
   - เปลี่ยน `@Redirect` บน `ChunkGenerator.tryGenerateStructure` เป็น `@WrapOperation` (หรือย้ายไป `@Inject` บน `Structure.generate` แบบเดียวกับ 26.4 หลังตรวจ signature ของ 1.21.1)
3. **ตรวจ Dependency ของ MixinExtras:**
   - NeoForge 1.21.1 (`21.1.268+`), Fabric Loader `0.20.1+`, และ 26.4 ทั้งสอง loader รวม `com.llamalad7.mixinextras` มาให้แล้วใน runtime และ compile classpath — ยืนยันว่าผ่าน `verifyLoaderSeparation` (ไม่ import `net.neoforged.*` หรือ `net.fabricmc.*`)
4. **อัปเดต `MixinApplyTest`:** เพิ่ม assertion ตรวจว่าไม่มีเมธอดใดในแพ็กเกจ `forest.yggdrasil.mixin` ใช้ `@Redirect` อีกต่อไป

---

### ขั้น S1 · Structure & Biome Tags สำหรับ Modpack
**เป้าหมาย:** ให้เจ้าของ Modpack คุมโครงสร้างและไบโอมของมอดอื่นได้จาก Datapack / KubeJS

1. **เพิ่ม Structure Tags (ทั้ง 1.21.1 และ 26.4):**
   - `data/yggdrasil/tags/worldgen/structure/allowed_in_basin.json` — โครงสร้างที่ **อนุญาต** ให้เกิดในแอ่งได้เสมอ (ค่าเริ่มต้น: `["#minecraft:eye_of_ender_located"]`)
   - `data/yggdrasil/tags/worldgen/structure/blocked_in_basin.json` — โครงสร้างที่ **ห้าม** เกิดในแอ่งเสมอ (มีความสำคัญสูงกว่า `allowed_in_basin` และ config, ค่าเริ่มต้น: `[]`)
   - `data/yggdrasil/tags/worldgen/structure/sink_under_basin.json` — โครงสร้างที่ต้อง **กดระดับลงใต้พื้นแอ่ง** และห้ามรากไม้เจาะทับ (ค่าเริ่มต้น: `["#minecraft:eye_of_ender_located"]`)
2. **อัปเดต `Worldgen.keep()`:**
   - ลำดับการตัดสินใจ (จากสำคัญมากไปน้อย):
     1. อยู่ใน `#yggdrasil:blocked_in_basin` → บล็อก (return `false`)
     2. อยู่ใน `#yggdrasil:allowed_in_basin` หรือ `#yggdrasil:sink_under_basin` → เก็บไว้ (return `true`)
     3. Namespace เป็น `minecraft` → บล็อก (เหมือน 1.1)
     4. Namespace เป็นมอดอื่น → อ่านจาก config `structures.blockModdedStructuresInBasins` (ค่าเริ่มต้น `true` สำหรับโลก 1.2+ เพื่อให้ Modpack สะอาดทันที หรือตั้ง `false` เพื่อกลับพฤติกรรม 1.1)
3. **อัปเดต `Worldgen.sinkStronghold()` และ `Worldgen.portalRooms()`:**
   - เปลี่ยนจาก `structure instanceof StrongholdStructure` เป็นเช็ก `holder.is(YggdrasilCommon.SINK_UNDER_BASIN_TAG)` (ซึ่งรวม `#minecraft:eye_of_ender_located` จึงครอบคลุมทั้ง Stronghold วานิลลาและ YUNG's Better Strongholds อัตโนมัติ)
   - ใน `portalRooms()`: ถ้าเป็น `StrongholdStructure` วานิลลา ให้เก็บเฉพาะ `StrongholdPieces.PortalRoom` เหมือนเดิม แต่ถ้าเป็นโครงสร้างอื่นใน `#yggdrasil:sink_under_basin` (เช่น YUNG's) ให้กันรากไม้ไม่ให้เจาะทับ BoundingBox ของชิ้นส่วนโครงสร้างที่อยู่ใต้ระดับพื้นแอ่ง เพื่อรับประกันว่าห้องพอร์ทัลของ YUNG's ไม่โดนรากไม้ทับ
4. **อัปเดต `Worldgen.biomes()` ให้ตรวจ Biome Tags ร่วมกับชื่อ Path:**
   - ระดับน้ำ `2` (ทะเล): `holder.is(BiomeTags.IS_OCEAN)` หรือ `holder.is(BiomeTags.IS_DEEP_OCEAN)` หรือ `waterOf(path) == 2`
   - ระดับน้ำ `1` (ชายฝั่ง/แม่น้ำ/บึง): `holder.is(BiomeTags.IS_BEACH)` หรือ `holder.is(BiomeTags.IS_RIVER)` หรือแท็ก convention `#c:is_swamp` / `#c:is_wet_overworld` (optional tag) หรือ `waterOf(path) == 1`
   - **หมายเหตุ:** สำหรับไบโอมวานิลลา ผลลัพธ์ยังคงเหมือนเดิม 100% จึงไม่เปลี่ยน seed baseline

---

### ขั้น S2 · Loader-Neutral Config + Per-World Snapshotting
**เป้าหมาย:** ปรับแต่งมอดได้ง่ายผ่านไฟล์ `config/yggdrasil-basin.json` โดยไม่ทำลายเซฟเก่า

#### 1. โครงสร้างไฟล์ `config/yggdrasil-basin.json`
ใช้ `com.google.gson` ที่มีใน Minecraft อยู่แล้วทุก target (ไม่เพิ่ม dependency, ผ่าน `verifyLoaderSeparation`):

```json
{
  "configVersion": 1,
  "worldgen": {
    "spacingMultiplier": 2,
    "enabledDimensions": ["minecraft:overworld"],
    "townChance": 0.90,
    "ruinChance": 0.78,
    "enableCanopyWalk": true,
    "enableHeartwood": true
  },
  "structures": {
    "blockModdedStructuresInBasins": true
  },
  "expedition": {
    "enableCartographerMap": true,
    "expeditionMapEmeralds": 14
  },
  "heartwood": {
    "spawnerMobMultiplier": 1.0,
    "allowOldLandingKey": true
  },
  "performance": {
    "layoutCacheMaxEntries": 64
  }
}
```

#### 2. คณิตศาสตร์ของ `spacingMultiplier` (รับประกันแอ่งไม่ซ้อนกัน)
ใน `Basin.java` มีค่าคงที่ `SITE = 6144`, `MARGIN = 1600`, และ `BasinLayout.MAX_EXTENT = 1560`:
- เนื่องจาก `MARGIN (1600) > MAX_EXTENT (1560)` แอ่งหนึ่งไม่มีวันยื่นออกนอกกรอบ `6144×6144` ของตัวเอง
- กำหนด `spacingMultiplier` เป็นจำนวนเต็มในช่วง `1..4`:
  - `1` (`CELL = 6,144`): 1 แอ่งต่อ 6,144×6,144 (ถี่กว่าปกติ 4 เท่า — เหมาะกับ SMP ขนาดเล็ก)
  - `2` (`CELL = 12,288`, **ค่าเริ่มต้น**): เลือก 1 จาก 4 ช่อง — **ตรงกับ 1.0.1 / 1.1.0 ทุกบิต**
  - `3` (`CELL = 18,432`): เลือก 1 จาก 9 ช่อง (หายากขึ้น 2.25 เท่า)
  - `4` (`CELL = 24,576`): เลือก 1 จาก 16 ช่อง (หายากขึ้น 4 เท่า — เหมาะกับ Modpack แผนที่ใหญ่)
- `Basin.cell()` ใช้ `pick = Math.floorMod((int) Noise.hash(seed ^ 0x52415245L, regionX, regionZ), mult * mult)` (เมื่อ `mult == 2` จะให้ผล `& 3` เหมือนเดิมทุกประการ)
- **`BasinVillagePlacement`:** เปลี่ยนจากการส่ง `REGION` คงที่ มาใช้ `spacing()` ที่อ่านค่า `Basin.cellBlocks() / 16` ของโลกปัจจุบัน และตรวจให้ `/locate structure #yggdrasil:rootbank` ทำงานตรงกับทั้ง 4 ค่า `mult`

#### 3. Per-World Snapshotting ใน `ExpeditionWorldOrigin`
- ฟิลด์ใน `worldgen` (`spacingMultiplier`, `townChance`, `ruinChance`, `enableCanopyWalk`, `enableHeartwood`) ที่กระทบผังโลก จะถูก **คัดลอกลง `ExpeditionWorldOrigin`** ในจังหวะ `onInitialSpawn` (สร้างโลกใหม่เท่านั้น)
- โลกเก่า (1.0.x / 1.1.0) ที่ไม่มีฟิลด์เหล่านี้ใน NBT จะใช้ค่าเริ่มต้น (`spacingMultiplier = 2`, `townChance = 0.90`, ...) โดยอัตโนมัติ
- ฟิลด์ที่ไม่กระทบผังภูมิประเทศ (`blockModdedStructuresInBasins`, `expeditionMapEmeralds`, `spawnerMobMultiplier`, `layoutCacheMaxEntries`) อ่านจากไฟล์ config ปัจจุบันได้ทันทีหลังรีสตาร์ตเซิร์ฟเวอร์

#### 4. การเชื่อม Config Directory ของทั้ง 4 Targets
| Target | วิธีรับ `Path configDir` | จุดเรียก `YggdrasilConfig.load(configDir)` |
|---|---|---|
| NeoForge 1.21.1 | `FMLPaths.CONFIGDIR.get()` | Constructor ของ `YggdrasilMod` |
| Fabric 1.21.1 | `FabricLoader.getInstance().getConfigDir()` | `YggdrasilFabric.onInitialize()` |
| Fabric 26.4 | `FabricLoader.getInstance().getConfigDir()` | `YggdrasilFabric.onInitialize()` |
| NeoForge 26.4 | `FMLPaths.CONFIGDIR.get()` | Constructor ของ `YggdrasilMod` |

#### 5. คำสั่ง `/yggdrasil info` (OP level 2)
เพิ่ม subcommand `/yggdrasil info` ไว้ให้เจ้าของ Modpack / แอดมินเซิร์ฟเวอร์เช็กได้ทันทีในเกม:
- เวอร์ชันที่สร้างโลก (`world_origin`)
- ค่า `spacingMultiplier` และกฎเมืองที่โลกนี้ใช้อยู่จริง
- จำนวนรายการในแคช (`BasinLayout`, `CanopyWalk`, `Heartwood`)
- จำนวนมิติที่เปิดใช้งาน

---

### ขั้น S3 · Thread-Safety & Bounded Caches (รองรับ Chunky / C2ME)
**เป้าหมาย:** Pre-gen 10,000×10,000 บล็อกหลายเธรดได้โดยไม่มี cache stampede หรือ race condition

1. **เปลี่ยน `BasinLayout.CACHE` จาก `clear()` ทั้งก้อนเป็น Bounded Eviction:**
   - ใช้ `ConcurrentHashMap<Key, Entry>` (เก็บ `lastAccessNanos`) หรือ `LinkedHashMap` แบบ access-order ภายใต้ lock เบาๆ ที่แยกจากการสร้าง `new BasinLayout(...)` (ไม่ถือ lock ตอนคำนวณผัง!)
   - เมื่อเกิน `layoutCacheMaxEntries` (ค่าเริ่มต้น 64) ให้ลบเฉพาะรายการที่เก่าที่สุดออก 25% แทนการล้างทั้งหมด
   - แอ่งที่เธรดอื่นกำลังสร้างชังก์อยู่จะยังคงอยู่ในแคชต่อไป ทำให้ `WeakHashMap` ของ `CanopyWalk` และ `Heartwood` ไม่หลุดตาม
2. **ตรวจ Per-Dimension State ใน `Worldgen`:**
   - ปัจจุบัน `Worldgen.overworld` และ `Worldgen.overworldSeed` เป็น static field เดี่ยว (รองรับเฉพาะ Overworld)
   - หากเปิด `enabledDimensions` มากกว่า 1 มิติ ให้เปลี่ยนเป็น `Map<ResourceKey<Level>, LevelContext>` หรือ `IdentityHashMap<ChunkGenerator, LevelContext>` (concurrent) เพื่อไม่ให้มิติเสริมเขียนทับข้อมูล Overworld
3. **Stress Test นอกเกม (`CacheConcurrencyTest`):**
   - เขียน JUnit test รัน 16 เธรดพร้อมกันสุ่มขอ `BasinLayout` + `CanopyWalk` + `HeartwoodPlan` ข้าม 200 แอ่ง ตรวจว่าไม่เกิด `ConcurrentModificationException`, ขนาดแคชไม่เกินเพดาน, และผลลัพธ์ตรงกับแบบ single-thread 100%

---

### ขั้น S4 · เอกสารสำหรับคนทำ Modpack (`docs/MODPACK-GUIDE.md`)
สร้างคู่มืออ้างอิงชุดเดียวครบจบสำหรับเอาไปใช้กับ KubeJS / LootJS / FTB Quests / Datapack:
- **คำอธิบายทุกฟิลด์ใน `config/yggdrasil-basin.json`** พร้อมแนะนำ preset (Vanilla+, SMP เล่นกับเพื่อน, Hardcore RPG)
- **ตาราง Loot Table IDs ทั้งหมด:**
  - `yggdrasil:chests/heartwood/key`
  - `yggdrasil:chests/heartwood/common`
  - `yggdrasil:chests/heartwood/secret_dry`, `secret_sap`, `secret_subroot`
  - `yggdrasil:spawners/heartwood/reward`
  - `yggdrasil:vaults/heartwood/root`
  - `yggdrasil:chests/rootbank/*` และ `yggdrasil:chests/rootbank/old_landing_key`
- **ตาราง Structure, Biome, Block, Item & Tag IDs** (`#yggdrasil:rootbank`, `yggdrasil:basin`, `#yggdrasil:wood`, `#yggdrasil:slow_burning`, `#yggdrasil:allowed_in_basin`, `#yggdrasil:blocked_in_basin`, `#yggdrasil:sink_under_basin`, `yggdrasil:root_key`)
- **ตัวอย่างโค้ด KubeJS / Datapack:**
  - เพิ่มของ Modpack ลงใน Root Vault (`yggdrasil:vaults/heartwood/root`)
  - อนุญาต/บล็อกโครงสร้างจากมอดอื่นในแอ่ง
  - ผูกเควสต์ FTB Quests กับ Advancement ของ Yggdrasil Basin

---

### ขั้น S5 · Compat Matrix & การทดสอบร่วมกับมอดจริง
ทดสอบและบันทึกผลลง `docs/COMPAT-MATRIX.md` (พร้อมระบุเวอร์ชันมอดที่ทดสอบจริง):

| กลุ่มมอด | มอดเป้าหมายที่ต้องทดสอบ | สิ่งที่ตรวจ |
|---|---|---|
| **Terrain / Biomes** | Terralith, Tectonic, Biomes O' Plenty, Regions Unexplored, Lithostitched | บูตไม่ชน Mixin, ขอบแอ่งและน้ำตกต่อกับไบโอมน้ำได้ถูกต้อง, ไม่เกิดกำแพงชังก์ขาด |
| **Structures** | YUNG's Better Strongholds, Towns & Towers, CTOV, Structory | Stronghold ของ YUNG's ถูกกดลงใต้แอ่งและพอร์ทัลไม่พัง, โครงสร้างอื่นไม่เกิดลอยในแอ่ง |
| **Performance / LOD** | Distant Horizons, C2ME, Chunky, Lithium, ModernFix | Pre-gen 5,000×5,000 ด้วย Chunky + C2ME ไม่แครช/ไม่ค้าง, Distant Horizons เรนเดอร์ต้นโลกและแอ่งได้ถูกต้อง |
| **Tree Choppers** | FallingTree, HT's TreeChop | ตัดลำต้น Yggdrasil 1 บล็อกแล้วต้นไม่ล้มทั้งต้นและเซิร์ฟไม่แลค |
| **Maps** | Xaero's World Map, JourneyMap | แสดงพุ่มต้นโลกและแอ่งบนแผนที่ได้ปกติ ไม่แครชจากบล็อกใหม่ |
| **Multiplayer** | Dedicated Server (ผู้เล่น 2–4 คน) | Trial Spawner ปรับจำนวนมอนสเตอร์ตามคน, Root Vault เปิดได้คนละครั้ง, รีสตาร์ตเซิร์ฟแล้วเซฟไม่เพี้ยน |

---

## 4. เกณฑ์ผ่านอัตโนมัติ ("ผ่านเมื่อ")

1. **Zero `@Redirect`:** `MixinApplyTest` (26.4) และ test ฝั่ง 1.21.1 ยืนยันว่าทุก Mixin โหลดผ่านและไม่มี `@Redirect` เหลืออยู่
2. **Default Parity:** ค่าเริ่มต้นของ `YggdrasilConfig` ให้ผล `Basin`, `BasinLayout`, `VillageSite`, `CanopyWalk`, `HeartwoodPlan` ตรงกับ baseline ของ 1.1.0 แบบ 100%
3. **Config Round-Trip & World Origin:**
   - ไฟล์ JSON เสีย/ขาดฟิลด์ → fallback ค่าเริ่มต้นพร้อม log เตือน (ไม่แครชตอนเปิดเกม)
   - สร้างโลกด้วย `spacingMultiplier = 1` → ปิดเกม → เปลี่ยน config เป็น `spacingMultiplier = 3` → เปิดโลกเดิม → โลกเดิมยังใช้ `1` อยู่ ไม่เปลี่ยนกลางทาง
   - เปิดโลก 1.0.x / 1.1.0 เดิม → ยังใช้ `spacingMultiplier = 2` และกฎเดิมครบ
4. **Spacing & Structure Placement:** JUnit ตรวจ `spacingMultiplier` 1, 2, 3, 4 ว่าไม่มีแอ่งซ้อนกัน และ `BasinVillagePlacement.spacing()` ตรงกับ `Basin.cellBlocks() / 16`
5. **Structure Tag Policy:** ทดสอบ `Worldgen.keep()` และ `sinkStronghold()` ครบทุกกรณี (`blocked_in_basin`, `allowed_in_basin`, `sink_under_basin`, modded structure default on/off)
6. **Cache Concurrency:** `CacheConcurrencyTest` 16 เธรด × 200 แอ่ง ผ่านโดยไม่มี exception และขนาดแคชไม่เกินเพดาน
7. **Build & DataPack Checks ทั้ง 4 Targets:**
   - NeoForge 1.21.1: `./gradlew build verifyLoaderSeparation verifyModJar`
   - Fabric 1.21.1: `cd ports/fabric-1.21.1 && ./gradlew build verifyModJar`
   - Fabric 26.4: `cd ports/fabric-26.4 && ./gradlew check` (อัปเดตตัวนับไฟล์ใน `DataPackCheck26_4` ตามจำนวน Tag ใหม่)
   - NeoForge 26.4: `cd ports/neoforge-26.4 && ./gradlew check`

---

## 5. รายการลองในเกม (หลังโค้ดเสร็จ)

- [ ] บูต Modpack ทดสอบที่มี Terralith + YUNG's Better Strongholds + Distant Horizons + C2ME + Chunky ครบโดยไม่แครช Mixin
- [ ] ใช้ `/yggdrasil info` ตรวจค่า config และแคชในเกมจริง
- [ ] สร้างโลกใหม่ด้วย `spacingMultiplier = 1` แล้วทดสอบ `/yggdrasil locate` และ `/locate structure #yggdrasil:rootbank` ว่าพาไปเจอแอ่งและเมืองจริง
- [ ] เปลี่ยน `spacingMultiplier` ในไฟล์ config แล้วเปิดเซฟเดิม ยืนยันว่าตำแหน่งแอ่งไม่เปลี่ยน
- [ ] รัน Chunky pre-gen รัศมี 2,500 บล็อก จับดู RAM และ log ว่าไม่มี error หรือเตือนเธรดชนกัน
- [ ] หา Stronghold ของ YUNG's ที่อยู่ใต้แอ่ง (หรือทดสอบผ่าน seed) ยืนยันว่าถูกกดลงใต้พื้นและห้องพอร์ทัลสมบูรณ์
- [ ] ทดสอบเซิร์ฟเวอร์เล่นกับเพื่อน 2+ คนลง Heartwood พร้อมกัน

---

## 6. จุดที่รอเจ้าของและเพื่อนตัดสินใจก่อนเริ่มเขียนโค้ด

1. **เวอร์ชัน/Loader หลักของ Modpack:** จะทำ Modpack บน `NeoForge 1.21.1`, `Fabric 1.21.1`, หรือ `26.4` เป็นหลัก (เพื่อจัดลำดับความสำคัญในการเทส compat กับมอดชุดแรก)
2. **ค่าเริ่มต้นของ `blockModdedStructuresInBasins`:** ควรตั้ง default เป็น `true` (สะอาดสำหรับ Modpack ทันที — มอดอื่นไม่เกิดทับแอ่ง) หรือ `false` (คงพฤติกรรมเดิม 1.1 แล้วให้คนทำ Modpack เปิดเอง)?
3. **เปิดรับมิติเสริม (`enabledDimensions`) ใน 1.2 เลยไหม:** หรือเก็บไว้เฉพาะ Overworld ก่อนใน 1.2 เพื่อให้ `Worldgen` เรียบง่ายและไม่เสี่ยงกระทบมิติมอดอื่น
4. **ลำดับการรวมสาขา:** รอทดสอบและ merge `feat/1.1-heartwood` เข้า `main` ก่อน แล้วค่อยเริ่มโค้ด `feat/1.2-modpack-ready` จาก `main`
