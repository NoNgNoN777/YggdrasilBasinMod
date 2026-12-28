# ไฟล์มอดสำหรับติดตั้ง

แต่ละเวอร์ชันจัดแยกเป็นโฟลเดอร์ย่อย (`1.3.0/`, `1.2.0/`, `1.1.1/`, `1.1.0/`, `1.0.1/`, `legacy/`) เพื่อไม่ให้สับสนระหว่างเวอร์ชันและโหลดเดอร์

## 1.3.0 · Fallen Branches (NeoForge 1.21.1)

- **NeoForge 1.21.1:** [1.3.0/yggdrasil-basin-1.3.0.jar](1.3.0/yggdrasil-basin-1.3.0.jar) (Minecraft 1.21.1 · NeoForge 21.1.249+ ในสาย 21.1.x · Java 21)
- [Changelog ภาษาอังกฤษสำหรับ CurseForge](../docs/curseforge/CHANGELOG-1.3.0.txt) · [Modpack Guide](../docs/MODPACK-GUIDE.md) · [SHA256SUMS.txt](SHA256SUMS.txt)

เพิ่มชุดไม้อิกดราซิลครบ 7 ชิ้นใหม่ (slab, fence, fence gate, door, trapdoor, button, pressure plate), บรรยากาศในแอ่ง (เพลง + ละอองสปอร์), ห้องต่อสู้ Heartwood แบบ Ominous Trial ที่ยากขึ้น, กิ่งที่ร่วงหล่น 5 รูปแบบนอกแอ่ง (ทุกโลก เฉพาะชังก์ใหม่) และในแอ่ง (โลก 1.3.0+), คนเฝ้ากิ่ง (Branch Keeper) พร้อมระบบแลกของแบบ datapack และเมือง Rootbank โฉมใหม่ (`rootbank2_*`, เฉพาะโลก 1.3.0+) รอบนี้ปล่อยเฉพาะ **NeoForge 1.21.1** ที่ลองเล่นในเกมแล้วก่อน ส่วน Fabric 1.21.1 และ 26.4 จะตามมาหลังทดสอบ

## 1.2.0 · Modpack & Server Ready (1.21.1 & 26.4)

- **NeoForge 1.21.1:** [1.2.0/yggdrasil-basin-1.2.0.jar](1.2.0/yggdrasil-basin-1.2.0.jar) (Minecraft 1.21.1 · NeoForge 21.1.249+ ในสาย 21.1.x · Java 21)
- **Fabric 1.21.1:** [1.2.0/yggdrasil-basin-1.2.0-fabric-1.21.1.jar](1.2.0/yggdrasil-basin-1.2.0-fabric-1.21.1.jar) (Minecraft 1.21.1 · Fabric Loader 0.20.1+ + Fabric API 0.116.0+ · Java 21)
- **Fabric 26.4:** [1.2.0/yggdrasil-basin-1.2.0-fabric-26.4.jar](1.2.0/yggdrasil-basin-1.2.0-fabric-26.4.jar) (Minecraft 26.4 · Fabric Loader 0.20.1+ + Fabric API 0.169.0+ · Java 25)
- **NeoForge 26.4:** [1.2.0/yggdrasil-basin-1.2.0-neoforge-26.4.jar](1.2.0/yggdrasil-basin-1.2.0-neoforge-26.4.jar) (Minecraft 26.4 · NeoForge 26.4.0.16-beta+ · Java 25)
- [Changelog ภาษาอังกฤษสำหรับ CurseForge](../docs/curseforge/CHANGELOG-1.2.0.txt) · [Modpack Guide](../docs/MODPACK-GUIDE.md) · [Compat Matrix](../docs/COMPAT-MATRIX.md) · [SHA256SUMS.txt](SHA256SUMS.txt)

ลดรุ่นขั้นต่ำ NeoForge 1.21.1 เป็น `21.1.249+`, ถอด `@Redirect`/`@Overwrite` ออกจากทุก mixin, รองรับ Stronghold/โครงสร้าง/ไบโอมน้ำจากมอดผ่านแท็ก (`#yggdrasil:sink_under_basin`, `allowed_in_basin`, `blocked_in_basin`, `#c:is_*`), เพิ่มคำสั่ง `/yggdrasil info` และปรับแคชให้รองรับ pre-gen แบบ multi-thread (ทดสอบบูตและเล่นจริงแล้วใน Craftoria 1.37.0 · 523 มอด) สำรองเซฟก่อนอัปเดต โลกเก่า `1.0.x`/`1.1.x` จะคงกฎเดิมอัตโนมัติ

## 1.1.1 · Hotfix & Root Key Art Update (1.21.1 & 26.4)

- **NeoForge 1.21.1:** [1.1.1/yggdrasil-basin-1.1.1.jar](1.1.1/yggdrasil-basin-1.1.1.jar) (Minecraft 1.21.1 · NeoForge 21.1.268+ ในสาย 21.1.x · Java 21)
- **Fabric 1.21.1:** [1.1.1/yggdrasil-basin-1.1.1-fabric-1.21.1.jar](1.1.1/yggdrasil-basin-1.1.1-fabric-1.21.1.jar) (Minecraft 1.21.1 · Fabric Loader 0.20.1+ + Fabric API 0.116.0+ · Java 21)
- **Fabric 26.4:** [1.1.1/yggdrasil-basin-1.1.1-fabric-26.4.jar](1.1.1/yggdrasil-basin-1.1.1-fabric-26.4.jar) (Minecraft 26.4 · Fabric Loader 0.20.1+ + Fabric API 0.169.0+ · Java 25)
- **NeoForge 26.4:** [1.1.1/yggdrasil-basin-1.1.1-neoforge-26.4.jar](1.1.1/yggdrasil-basin-1.1.1-neoforge-26.4.jar) (Minecraft 26.4 · NeoForge 26.4.0.16-beta+ · Java 25)
- [Changelog ภาษาอังกฤษสำหรับ CurseForge](../docs/curseforge/CHANGELOG-1.1.1.txt) · [SHA256SUMS.txt](SHA256SUMS.txt)

อัปเดตภาพไอเทม **Root Key (64×64)** ใหม่ พร้อมชุดแก้ `1.1.1` (กันแครชโลก Single Biome, พื้นอุโมงค์ประตูลับตันสนิท, เพิ่ม Creative Tabs ครบทั้ง 6 ไอเทม, ตั้ง `EventPriority.HIGHEST` ให้จุดเกิด NeoForge, กัน `/yggdrasil locate` บนโลก Superflat/Debug, จำกัดการเกิดแซลมอนเฉพาะผิวน้ำที่รับแสงฟ้า และปรับปรุง metadata) สำรองเซฟก่อนอัปเดต และใช้ร่วมกับโลก `1.1.0` เดิมได้

## 1.1.0 · Heartwood & Yggdrasil Wood (1.21.1 & 26.4)

- **NeoForge 1.21.1:** [1.1.0/yggdrasil-basin-1.1.0.jar](1.1.0/yggdrasil-basin-1.1.0.jar) (Minecraft 1.21.1 · NeoForge 21.1.268+ ในสาย 21.1.x · Java 21)
- **Fabric 1.21.1:** [1.1.0/yggdrasil-basin-1.1.0-fabric-1.21.1.jar](1.1.0/yggdrasil-basin-1.1.0-fabric-1.21.1.jar) (Minecraft 1.21.1 · Fabric Loader 0.20.1+ + Fabric API 1.21.1 · Java 21)
- **Fabric 26.4:** [1.1.0/yggdrasil-basin-1.1.0-fabric-26.4.jar](1.1.0/yggdrasil-basin-1.1.0-fabric-26.4.jar) (Minecraft 26.4 · Fabric Loader 0.20.1+ + Fabric API 26.4 · Java 25)
- **NeoForge 26.4:** [1.1.0/yggdrasil-basin-1.1.0-neoforge-26.4.jar](1.1.0/yggdrasil-basin-1.1.0-neoforge-26.4.jar) (Minecraft 26.4 · NeoForge 26.4.0.16-beta+ · Java 25)
- [Changelog ภาษาอังกฤษสำหรับ CurseForge](../docs/curseforge/CHANGELOG-1.1.0.txt) · [SHA256SUMS.txt](SHA256SUMS.txt)

ใส่เฉพาะไฟล์ที่ตรงกับรุ่น Minecraft และ loader เพียงไฟล์เดียวในโฟลเดอร์ `mods` ทั้งฝั่งผู้เล่นและเซิร์ฟเวอร์ สำรองเซฟก่อนอัปเดต และสร้างโลกใหม่โดยเปิด Generate Structures เพื่อใช้งานดันเจี้ยน Heartwood, ประตูกลเปลือกไม้ และไม้ Yggdrasil ครบชุด โลกที่สร้างด้วย `1.0.1` หรือเก่ากว่าจะคงกฎและไม้เดิมโดยอัตโนมัติ (คำเตือน: การถอดมอดออกจากโลก `1.1.0` จะทำให้ลำต้นไม้โลกหายไปเพราะสร้างจากบล็อกของมอดเอง)

ทั้ง 4 ชุดผ่าน GitHub Actions CI (6/6), unit test (25 เคสรวม redstone simulator ตามกฎ Mojang), `HeartwoodWalkCheck` (100 แอ่ง), `DataPackCheck26_4` และทดสอบ Dedicated Server จริงทั้ง 4 เป้าหมาย (สร้างโลก, วงจรประตูกล, 14 loot tables, รีบูตซ้ำ และอัปเกรดเซฟ `1.0.1 -> 1.1.0`) ส่วนการลองเล่นในเกมจริงโดยเจ้าของครอบคลุม NeoForge 1.21.1 และ 26.4 (ยังไม่ได้ทดสอบ multiplayer เต็มรูปแบบ)

## 1.0.1 · Multi-Version & Multi-Loader Release (1.21.1 & 26.4)

- **NeoForge 1.21.1:** [1.0.1/yggdrasil-basin-1.0.1.jar](1.0.1/yggdrasil-basin-1.0.1.jar) (Minecraft 1.21.1 · NeoForge 21.1.268+ ในสาย 21.1.x · Java 21)
- **Fabric 1.21.1:** [1.0.1/yggdrasil-basin-1.0.1-fabric-1.21.1.jar](1.0.1/yggdrasil-basin-1.0.1-fabric-1.21.1.jar) (Minecraft 1.21.1 · Fabric Loader 0.20.1+ + Fabric API 1.21.1 · Java 21)
- **Fabric 26.4:** [1.0.1/yggdrasil-basin-1.0.1-fabric-26.4.jar](1.0.1/yggdrasil-basin-1.0.1-fabric-26.4.jar) (Minecraft 26.4 · Fabric Loader 0.20.1+ + Fabric API 26.4 · Java 25)
- **NeoForge 26.4:** [1.0.1/yggdrasil-basin-1.0.1-neoforge-26.4.jar](1.0.1/yggdrasil-basin-1.0.1-neoforge-26.4.jar) (Minecraft 26.4 · NeoForge 26.4.0.16-beta+ · Java 25)
- [Changelog ภาษาอังกฤษสำหรับ CurseForge](../docs/curseforge/CHANGELOG-1.0.1.txt) · [SHA256SUMS.txt](SHA256SUMS.txt)

ใส่เฉพาะไฟล์ที่ตรงกับรุ่น Minecraft และ loader เพียงไฟล์เดียวในโฟลเดอร์ `mods` ทั้งฝั่งผู้เล่นและเซิร์ฟเวอร์ สำรองเซฟก่อนอัปเดต และสร้างโลกใหม่โดยเปิด Generate Structures เพื่อใช้งานฟีเจอร์ครบ ทั้ง 4 ชุดผ่านชุดตรวจนอกเกม, GitHub Actions CI และ Dedicated Server boot/reload แล้ว (Fabric 1.21.1, Fabric 26.4 และ NeoForge 26.4 ผ่านการลองเล่นในเกมโดยเจ้าของแล้ว; ยังไม่ได้ทดสอบ multiplayer เต็มรูปแบบ)

## 0.9.6 · Rootbank Expeditions

[ไฟล์สำหรับ CurseForge](legacy/yggdrasil-basin-0.9.6.jar) · [Changelog ภาษาอังกฤษ](../docs/curseforge/CHANGELOG-0.9.6.txt)

Minecraft Java 1.21.1 · NeoForge 21.1.268 ขึ้นไปในสาย 21.1.x · Java 21 ติดตั้งทั้งฝั่งผู้เล่นและเซิร์ฟเวอร์ สำรองเซฟและสร้างโลกใหม่โดยเปิด Generate Structures เพื่อดูทางเดินรุ่นใหม่

## 0.9.4 สำหรับทดสอบที่บ้าน

ดาวน์โหลด [legacy/yggdrasil-basin-0.9.4.jar](legacy/yggdrasil-basin-0.9.4.jar) แล้วใส่ในโฟลเดอร์ `mods` ของชุดเล่น Minecraft

- Minecraft Java 1.21.1
- NeoForge 21.1.268 ขึ้นไปในสาย 21.1.x
- Java 21 ขึ้นไปที่เข้ากับชุดติดตั้ง
- บิลด์ใหม่จาก PR แก้เรือผ่านลำธาร เมื่อ 9 ธันวาคม 2026 (JAR ก่อนหน้าจาก `45ca666` ปูพื้นไม้ทับลำธาร ท่าเก่าเหลือราว 1 ใน 3 ของเมือง)
- Build ผ่าน ยังไม่ได้เปิดเกมทดสอบ JAR นี้
- [พิกัดและผลตรวจ 0.9.4](../docs/ROOTBANK-0.9.4-PLAN.md)

นำ Yggdrasil Basin รุ่นเดิมออกจากชุดเล่นก่อน ใส่ไฟล์ของมอดนี้เพียงรุ่นเดียว และสำรองโลกเดิม แนะนำสร้างโลกใหม่เพื่อทดสอบฟีเจอร์ทั้งหมดของ 0.9.4 โลกที่สร้างด้วยมอดรุ่นเก่ายังคงกฎตามรุ่นกำเนิดโลก

มีเมืองสามขนาด ท่าเก่า/ท่าร้าง แผนที่สำรวจ สมุดนำทาง และชานต้นไม้ ลำธารเปิดให้เรือผ่านตามเดิม ตรวจการเดิน เรือ แสง NPC แผนที่ และโหลดชังก์ซ้ำที่บ้าน

## 0.8.2 เดิม

เก็บ [legacy/yggdrasil-basin-0.8.2.jar](legacy/yggdrasil-basin-0.8.2.jar) ไว้อ้างอิง ไม่ควรย้อนเปิดเซฟที่อัปเกรดแล้วโดยไม่ใช้สำเนาสำรอง

ตรวจ checksum ได้ที่ [SHA256SUMS.txt](SHA256SUMS.txt) ไฟล์ในโฟลเดอร์นี้ไม่ใช่การยืนยันว่าเผยแพร่บน CurseForge แล้ว ใช้ JAR เป็นไฟล์มอด ไม่ใช้ ZIP ของ repo และไม่ต้องนำ probe หรือ dependency สำหรับบิลด์ไปติดตั้งด้วย
