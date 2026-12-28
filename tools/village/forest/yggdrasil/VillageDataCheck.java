package forest.yggdrasil;

import java.nio.file.*;
import java.util.*;
import java.util.stream.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryDataLoader;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.*;
import net.minecraft.server.packs.repository.*;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.util.datafix.DataFixers;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.structure.*;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;
import net.minecraft.world.level.levelgen.structure.templatesystem.*;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.storage.LevelStorageSource;

/**
 * Offline check of the village data and the real jigsaw assembly, without launching the game: loads the vanilla and mod
 * data through the game's own codecs, then asks the Rootbank structure to generate on village basins of one seed with
 * the real biome source, answering base height through the mod's own Worldgen.baseHeight.
 *
 * Needs the NeoForge 21.1.268 server libraries on the classpath. args: seed villages repoRoot
 *
 * With villages written as rate:R it instead measures how many of the (2R+1)^2 basins round the origin end up with an
 * assembled village, and prints the site table of the concept page's basin finder.
 */
public class VillageDataCheck {
    static int failures;

    static void check(boolean ok, String what) {
        if (!ok) {
            failures++;
            System.out.println("FAIL " + what);
        }
    }

    /** The noise generator is final, so the base-height hook is reproduced by delegating and calling the mod's method. */
    static final class RidgeHeights extends ChunkGenerator {
        private final NoiseBasedChunkGenerator noise;
        RidgeHeights(NoiseBasedChunkGenerator noise) { super(noise.getBiomeSource()); this.noise = noise; }
        @Override public int getBaseHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor level, RandomState random) {
            return Worldgen.baseHeight(this, x, z, noise.getBaseHeight(x, z, type, level, random));
        }
        @Override protected com.mojang.serialization.MapCodec<? extends ChunkGenerator> codec() { throw new UnsupportedOperationException(); }
        @Override public void applyCarvers(WorldGenRegion r, long s, RandomState st, BiomeManager b, StructureManager m, ChunkAccess c, GenerationStep.Carving g) {}
        @Override public void buildSurface(WorldGenRegion r, StructureManager m, RandomState st, ChunkAccess c) {}
        @Override public void spawnOriginalMobs(WorldGenRegion r) {}
        @Override public int getGenDepth() { return noise.getGenDepth(); }
        @Override public CompletableFuture<ChunkAccess> fillFromNoise(Blender b, RandomState st, StructureManager m, ChunkAccess c) { throw new UnsupportedOperationException(); }
        @Override public int getSeaLevel() { return noise.getSeaLevel(); }
        @Override public int getMinY() { return noise.getMinY(); }
        @Override public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor level, RandomState random) { return noise.getBaseColumn(x, z, level, random); }
        @Override public void addDebugScreenInfo(List<String> out, RandomState random, BlockPos pos) {}
    }

    /** Generates every stronghold of the seed's rings that comes near a basin, sinks it, and checks the result. */
    static void strongholds(RegistryAccess access, NoiseBasedChunkGenerator noise, BiomeSource source, RandomState random,
                            StructureTemplateManager templates, LevelHeightAccessor heights, long seed) {
        var structure = access.registryOrThrow(Registries.STRUCTURE).get(ResourceLocation.withDefaultNamespace("stronghold"));
        var set = access.registryOrThrow(Registries.STRUCTURE_SET).get(ResourceLocation.withDefaultNamespace("strongholds"));
        var state = noise.createState(access.lookupOrThrow(Registries.STRUCTURE_SET), random, seed);
        var ring = state.getRingPositionsFor((net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement) set.placement());
        Worldgen.overworld = noise;
        var column = new Terrain.Column();
        int total = 0, touched = 0, capped = 0, roots = 0, maxDrop = 0, worstLeft = 0, lowest = 999;
        for (ChunkPos pos : ring) {
            Basin basin = Basin.at(seed, pos.getMiddleBlockX(), pos.getMiddleBlockZ());
            if (!basin.reaches(pos.getMiddleBlockX(), pos.getMiddleBlockZ(), 200)) continue;
            StructureStart start = structure.generate(access, noise, source, random, templates, seed, pos, 0, heights, h -> true);
            if (!start.isValid()) continue;
            total++;
            int before = 0, top = -999;
            for (var p : start.getPieces()) before = Math.max(before, Worldgen.exposure(seed, p.getBoundingBox(), 63, column));
            if (before == 0) continue;
            touched++;
            int y0 = start.getPieces().get(0).getBoundingBox().minY();
            Worldgen.sinkStronghold(access, noise, seed, structure, start);
            int drop = y0 - start.getPieces().get(0).getBoundingBox().minY();
            int left = 0, min = 999, portal = 0;
            net.minecraft.world.level.levelgen.structure.BoundingBox room = null;
            for (var p : start.getPieces()) {
                left = Math.max(left, Worldgen.exposure(seed, p.getBoundingBox(), 63, column));
                min = Math.min(min, p.getBoundingBox().minY());
                if (p instanceof net.minecraft.world.level.levelgen.structure.structures.StrongholdPieces.PortalRoom) { room = p.getBoundingBox(); portal++; }
            }
            check(start.getBoundingBox().minY() <= min && start.getBoundingBox().minY() >= min - 12, "cached box follows the move");
            check(portal == 1, "portal room present");
            check(min >= Worldgen.STRONGHOLD_FLOOR, "lowest piece " + min);
            check(left == 0 || min == Worldgen.STRONGHOLD_FLOOR, "still exposed by " + left + " with room to sink, at " + pos);
            if (left > 0) capped++;
            maxDrop = Math.max(maxDrop, drop);
            worstLeft = Math.max(worstLeft, left);
            lowest = Math.min(lowest, min);
            TreeShape tree = basin.layout(seed).tree();
            if (room != null) {
                boolean hit = false;
                for (var l : tree.limbs)
                    if (l.maxX() >= room.minX() && l.minX() <= room.maxX() && l.maxZ() >= room.minZ() && l.minZ() <= room.maxZ()
                        && l.maxY() >= room.minY() && l.minY() <= room.maxY()) hit = true;
                if (hit) roots++;
            }
            System.out.printf(Locale.ROOT, "stronghold chunk %d,%d (block %d,%d): sank %d, left exposed %d, lowest %d, portal room y %d..%d%n",
                pos.x, pos.z, pos.getMinBlockX(), pos.getMinBlockZ(), drop, left, min, room == null ? 0 : room.minY(), room == null ? 0 : room.maxY());
        }
        System.out.println("strongholds near basins " + total + ", under dug ground " + touched + ", max sink " + maxDrop
            + ", still exposed " + capped + " (worst " + worstLeft + "), lowest piece " + (touched == 0 ? "-" : lowest) + ", portal rooms in root boxes " + roots);
    }

    /** Every template of the mod loads, and every block state in it names real blocks, properties and values. */
    static void templates(Path repo) throws Exception {
        List<Path> files = townTemplates(repo);
        int states = 0;
        for (Path file : files) {
            var tag = net.minecraft.nbt.NbtIo.readCompressed(file, net.minecraft.nbt.NbtAccounter.unlimitedHeap());
            var palette = tag.getList("palette", 10);
            for (int i = 0; i < palette.size(); i++) {
                var entry = palette.getCompound(i);
                var id = ResourceLocation.parse(entry.getString("Name"));
                check(BuiltInRegistries.BLOCK.containsKey(id), file.getFileName() + " block " + id);
                Block block = BuiltInRegistries.BLOCK.get(id);
                var props = entry.getCompound("Properties");
                for (var property : block.getStateDefinition().getProperties())
                    check(props.contains(property.getName()) || block.getStateDefinition().getPossibleStates().size() == 1,
                        file.getFileName() + " " + id + " leaves " + property.getName() + " unset");
                for (String key : props.getAllKeys()) {
                    var property = block.getStateDefinition().getProperty(key);
                    check(property != null && property.getValue(props.getString(key)).isPresent(), file.getFileName() + " " + id + " " + key + "=" + props.getString(key));
                }
                states++;
            }
            var loaded = new StructureTemplate();
            loaded.load(BuiltInRegistries.BLOCK.asLookup(), tag);
            check(loaded.getSize().getX() > 0, file.getFileName() + " loads");
        }
        System.out.println("templates " + files.size() + " palette entries " + states);
    }

    /** The packaged templates of both town styles. */
    static List<Path> townTemplates(Path repo) throws Exception {
        List<Path> files = new ArrayList<>();
        for (String folder : List.of("rootbank", "rootbank2"))
            try (var list = Files.list(repo.resolve("src/main/resources/data/yggdrasil/structure/" + folder))) {
                list.sorted().forEach(files::add);
            }
        return files;
    }

    static final class Town {
        int dwellings, beds, villagers, buildings, doored, low = 999, high = -999;
        double far;
        Map<String, Integer> kinds = new TreeMap<>();
        List<String> chests = new ArrayList<>();

        void add(Town t) {
            dwellings += t.dwellings;
            beds += t.beds;
            villagers += t.villagers;
            t.kinds.forEach((k, n) -> kinds.merge(k, n, Integer::sum));
        }
    }

    static String layoutOf(StructureStart start) {
        return start.getPieces().stream().map(p -> ((PoolElementStructurePiece) p).getElement() + "@" + p.getBoundingBox() + p.getRotation())
            .collect(Collectors.joining(";"));
    }

    static final List<String> CIVIC = List.of("rootbank/trade_hall", "rootbank/market", "rootbank/warehouse");
    static final List<String> SPECIAL = List.of("rootbank/manor", "rootbank/archive");

    static boolean dwelling(String name) {
        return name.contains("rootbank/cottage_") || name.contains("rootbank/home_") || name.contains("plains_small_house") || name.contains("plains_big_house");
    }

    /** Counts a town and checks it: the plaza, the four arms, every lot filled, one of each civic building, floors on
     *  the pad, nothing past it and no two buildings in each other. */
    static Town town(VillageSite v, StructureStart start) {
        Town t = new Town();
        List<net.minecraft.world.level.levelgen.structure.BoundingBox> lots = new ArrayList<>();
        List<String> names = new ArrayList<>();
        int arms = 0, plazas = 0, golems = 0;
        for (var piece : start.getPieces()) {
            var box = piece.getBoundingBox();
            String raw = ((PoolElementStructurePiece) piece).getElement().toString();
            // A town is one style or the other, never a mix; the checks below read both under the old folder's name.
            check(!raw.contains("yggdrasil:rootbank" + (BasinLayout.rules().reborn() ? "/" : "2/")), "style " + raw);
            String name = raw.replace("rootbank2/", "rootbank/");
            for (int px : new int[] {box.minX(), box.maxX() + 1}) for (int pz : new int[] {box.minZ(), box.maxZ() + 1})
                t.far = Math.max(t.far, v.pad(px, pz));
            if (name.contains("villagers/")) { t.villagers++; continue; }
            if (name.contains("iron_golem")) { golems++; continue; }
            // Cats, animals, farm crops and flowers the vanilla houses add from their own pools.
            if (!name.contains("Single[") || name.contains("/cats") || name.contains("common/")) continue;
            if (name.contains("rootbank/plaza")) { plazas++; check(box.minY() == v.padY, "plaza floor " + (box.minY() - v.padY)); }
            else if (name.contains("rootbank/arm_")) { arms++; check(box.minY() == v.padY, "arm floor " + (box.minY() - v.padY)); }
            else {
                int rel = box.minY() - v.padY;
                t.low = Math.min(t.low, rel);
                t.high = Math.max(t.high, rel);
                check(name.contains("rootbank/") ? rel == 0 : Math.abs(rel) <= 1, "building floor " + rel + " " + name);
                lots.add(box);
                names.add(name);
                if (dwelling(name)) t.dwellings++;
                if (hasDoor((PoolElementStructurePiece) piece)) t.doored++;
                String kind = name.replaceAll(".*(rootbank/[a-z_]+|village/plains/houses/[a-z_0-9]+).*", "$1");
                t.kinds.merge(kind, 1, Integer::sum);
                var element = (PoolElementStructurePiece) piece;
                t.beds += beds(element);
                for (String table : rewards(element)) t.chests.add(table);
            }
        }
        check(plazas == 1 && arms == 4, "plaza " + plazas + " arms " + arms);
        check(golems >= 1, "iron golem");
        // Lots per arm: 6 in the market town, 8 in the craft town, 10 in the port town.
        int arm = switch (v.size) { case MARKET -> 6; case CRAFT -> 8; case PORT -> 10; };
        check(lots.size() == 4 * arm, "lots filled " + lots.size() + " of " + 4 * arm + " (" + v.size + ")");
        var shops = names.stream().filter(n -> n.contains("rootbank/workshop_")).map(n -> n.replaceAll(".*workshop_([a-z]+).*", "$1")).toList();
        check(shops.size() == (v.size == VillageSite.Size.MARKET ? 0 : 4) && shops.stream().distinct().count() <= 1,
            "workshops of one trade " + shops);
        long waterfront = names.stream().filter(n -> n.matches(".*rootbank/(boatyard|net_rack|cargo_yard|signal_tower)\\b.*")).count();
        check(waterfront == (v.size == VillageSite.Size.PORT ? 4 : 0), "waterfront buildings " + waterfront);
        t.buildings = lots.size();
        for (String civic : CIVIC) check(names.stream().filter(n -> n.contains(civic)).count() == 1, "one " + civic);
        check(names.stream().filter(n -> SPECIAL.stream().anyMatch(n::contains)).count() == 1, "one special building");
        int homes = 16 + 2 * (arm - 6);                // each larger size adds a home lot to every arm
        check(t.dwellings >= homes && t.dwellings <= homes + 4, "dwellings " + t.dwellings + " for " + v.size);
        check(t.villagers >= t.dwellings, "villagers " + t.villagers + " for " + t.dwellings + " dwellings");
        // Only the civic staff come on top of the homes' own villagers.
        check(t.villagers <= t.beds + 4, "villagers " + t.villagers + " against " + t.beds + " beds");
        // The village's whole reward budget: the hall chest, the special building's chest and two cargo barrels.
        String special = names.stream().anyMatch(n -> n.contains("rootbank/manor")) ? "manor" : "archive";
        check(t.chests.stream().sorted().toList().equals(List.of("cargo", "cargo", special, "trade_hall").stream().sorted().toList()),
            "reward containers " + t.chests);
        check(t.far <= v.a + 1e-6, "pieces on the pad, farthest " + t.far);
        for (int i = 0; i < lots.size(); i++) for (int j = i + 1; j < lots.size(); j++)
            check(!lots.get(i).intersects(lots.get(j)), "buildings overlap " + names.get(i) + " " + names.get(j));
        return t;
    }

    static StructureTemplateManager manager;
    private static final Map<String, Boolean> DOORED = new HashMap<>();

    /**
     * Whether the template has a door, which is what makes a lot building a place to walk into. Farms, market stalls,
     * the boat shed, the net rack and the cargo yard have none and count as yards.
     */
    static String templateId(PoolElementStructurePiece piece) {
        return piece.getElement().toString().replaceAll(".*Left\\[([a-z0-9_.:/-]+)\\].*", "$1");
    }

    static boolean hasDoor(PoolElementStructurePiece piece) {
        String id = templateId(piece);
        return DOORED.computeIfAbsent(id, k -> {
            var template = manager.getOrCreate(ResourceLocation.parse(k));
            for (Block block : BuiltInRegistries.BLOCK)
                if (block instanceof net.minecraft.world.level.block.DoorBlock
                    && !template.filterBlocks(BlockPos.ZERO, new StructurePlaceSettings(), block).isEmpty()) return true;
            return false;
        });
    }
    /** The jigsaw structure of each town size. */
    static final Map<VillageSite.Size, Structure> STRUCTURES = new EnumMap<>(VillageSite.Size.class);

    static Structure structureFor(VillageSite v) {
        return STRUCTURES.get(v.size);
    }

    /** The same sizes in the style this run's rules do not build. */
    static final Map<VillageSite.Size, Structure> OTHER_STYLE = new EnumMap<>(VillageSite.Size.class);

    /** Every other size's structure is refused at the planned chunk; the planned one is not. */
    static void onlyPlannedSize(RegistryAccess access, long seed, VillageSite v) {
        for (var e : STRUCTURES.entrySet()) {
            boolean planned = e.getKey() == v.size;
            check(Worldgen.blockedStart(access, seed, e.getValue(), new ChunkPos(v.chunkX, v.chunkZ)) != planned,
                (planned ? "planned " : "other ") + e.getKey() + " structure at " + v.chunkX + "," + v.chunkZ);
        }
        for (var e : OTHER_STYLE.entrySet())
            check(Worldgen.blockedStart(access, seed, e.getValue(), new ChunkPos(v.chunkX, v.chunkZ)),
                "other style " + e.getKey() + " structure at " + v.chunkX + "," + v.chunkZ);
    }

    static int beds(PoolElementStructurePiece piece) {
        String id = templateId(piece);
        var template = manager.getOrCreate(ResourceLocation.parse(id));
        int n = 0;
        for (var block : List.of(Blocks.WHITE_BED, Blocks.YELLOW_BED, Blocks.RED_BED, Blocks.GREEN_BED, Blocks.BROWN_BED, Blocks.BLACK_BED))
            n += (int) template.filterBlocks(BlockPos.ZERO, new StructurePlaceSettings(), block).stream()
                .filter(b -> b.state().getValue(net.minecraft.world.level.block.BedBlock.PART) == net.minecraft.world.level.block.state.properties.BedPart.HEAD).count();
        return n;
    }

    /** The mod loot tables named by the containers of a piece. */
    static List<String> rewards(PoolElementStructurePiece piece) {
        String id = templateId(piece);
        var template = manager.getOrCreate(ResourceLocation.parse(id));
        List<String> out = new ArrayList<>();
        for (var block : List.of(Blocks.CHEST, Blocks.BARREL))
            for (var b : template.filterBlocks(BlockPos.ZERO, new StructurePlaceSettings(), block)) {
                String table = b.nbt() == null ? "" : b.nbt().getString("LootTable");
                if (table.startsWith("yggdrasil:chests/rootbank/")) out.add(table.substring("yggdrasil:chests/rootbank/".length()));
            }
        return out;
    }

    /** The reward tables and the banner blocks decode with the game's codecs, and every translated line has both texts. */
    static void rewardData(RegistryAccess access, Path repo) throws Exception {
        var ops = net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE, access);
        var keys = new java.util.TreeSet<String>();
        int tables = 0, items = 0;
        for (String name : List.of("trade_hall", "manor", "archive", "cargo", "old_landing", "abandoned_landing")) {
            String json = Files.readString(repo.resolve("src/main/resources/data/yggdrasil/loot_table/chests/rootbank/" + name + ".json"));
            var parsed = net.minecraft.world.level.storage.loot.LootTable.DIRECT_CODEC.parse(ops, com.google.gson.JsonParser.parseString(json));
            check(parsed.error().isEmpty(), "loot table " + name + " " + parsed.error().map(Object::toString).orElse(""));
            // A misspelt field is skipped by a codec: what was read must write back with every entry and function.
            if (parsed.result().isPresent()) {
                var back = net.minecraft.world.level.storage.loot.LootTable.DIRECT_CODEC.encodeStart(ops, parsed.result().get()).getOrThrow().toString();
                for (String part : List.of("\"name\":", "\"function\":", "\"rolls\":", "minecraft:banner_patterns", "minecraft:written_book_content"))
                    check(count(back, part) >= count(json.replace("\": ", "\":"), part) || part.equals("\"rolls\":"), name + " lost " + part);
            }
            var m = java.util.regex.Pattern.compile("(?:item|book)\\.yggdrasil\\.[a-z0-9_.]+").matcher(json);
            while (m.find()) keys.add(m.group());
            items += count(json, "\"minecraft:item\"");
            tables++;
        }
        for (String code : List.of("en_us", "th_th")) {
            var lang = com.google.gson.JsonParser.parseString(Files.readString(repo.resolve("src/main/resources/assets/yggdrasil/lang/" + code + ".json"))).getAsJsonObject();
            for (String key : keys) check(lang.has(key), code + " lacks " + key);
        }
        int banners = 0;
        List<Path> files = townTemplates(repo);
        var nbtOps = net.minecraft.resources.RegistryOps.create(net.minecraft.nbt.NbtOps.INSTANCE, access);
        for (Path file : files) {
            var blocks = net.minecraft.nbt.NbtIo.readCompressed(file, net.minecraft.nbt.NbtAccounter.unlimitedHeap()).getList("blocks", 10);
            for (int i = 0; i < blocks.size(); i++) {
                var tag = blocks.getCompound(i).getCompound("nbt");
                if (!tag.getString("id").equals("minecraft:banner")) continue;
                var layers = net.minecraft.world.level.block.entity.BannerPatternLayers.CODEC.parse(nbtOps, tag.get("patterns"));
                check(layers.error().isEmpty() && layers.result().get().layers().size() == 4, "banner patterns in " + file.getFileName());
                banners++;
            }
        }
        System.out.println("loot tables " + tables + " item entries " + items + " translation keys " + keys.size() + " banner blocks " + banners);
    }

    /** The mod version constant, the world-origin feature gates and the journal text keys. */
    static void expeditionRules(Path repo) throws Exception {
        Path tomlPath = repo.resolve("build/generated/sources/modMetadata/META-INF/neoforge.mods.toml");
        if (!Files.exists(tomlPath)) tomlPath = repo.resolve("src/main/resources/META-INF/neoforge.mods.toml");
        var toml = Files.readString(tomlPath);
        var m = java.util.regex.Pattern.compile("(?m)^version\\s*=\\s*\"([^\"]+)\"").matcher(toml);
        check(m.find() && m.group(1).equals(Yggdrasil.VERSION), "Yggdrasil.VERSION " + Yggdrasil.VERSION + " matches neoforge.mods.toml");
        // origin -> {landings, journals, canopy}
        Map<String, boolean[]> expected = new LinkedHashMap<>();
        expected.put("0.8.2", new boolean[] {false, false, false});
        expected.put("0.9.0", new boolean[] {false, false, false});
        expected.put("0.9.1", new boolean[] {true, false, false});
        expected.put("0.9.2", new boolean[] {true, true, false});
        expected.put("0.9.3", new boolean[] {true, true, true});
        expected.put("0.9.10", new boolean[] {true, true, true});
        expected.put("1.0.0", new boolean[] {true, true, true});
        expected.put("", new boolean[] {false, false, false});
        expected.put("abc", new boolean[] {false, false, false});
        expected.put("0.9", new boolean[] {false, false, false});
        expected.put("0.9.3.1", new boolean[] {false, false, false});
        expected.put("0.9.-3", new boolean[] {false, false, false});
        expected.forEach((version, want) -> {
            int origin = ExpeditionWorldOrigin.parse(version);
            boolean[] got = {ExpeditionWorldOrigin.has(origin, ExpeditionWorldOrigin.LANDINGS),
                ExpeditionWorldOrigin.has(origin, ExpeditionWorldOrigin.JOURNALS), ExpeditionWorldOrigin.has(origin, ExpeditionWorldOrigin.CANOPY)};
            check(Arrays.equals(got, want), "origin '" + version + "' features " + Arrays.toString(got));
        });
        check(ExpeditionWorldOrigin.parse("0.9.10") > ExpeditionWorldOrigin.parse("0.9.3"), "0.9.10 after 0.9.3");
        check(ExpeditionWorldOrigin.parse(Yggdrasil.VERSION) >= ExpeditionWorldOrigin.TOWNS, "current version has every feature");
        for (var e : Map.of("0.8.2", VillageSite.Rules.LEGACY, "0.9.3", VillageSite.Rules.LEGACY, "0.9.4", VillageSite.Rules.TOWNS,
                "1.0.0", VillageSite.Rules.TOWNS, "1.3.0", VillageSite.Rules.REBORN, "", VillageSite.Rules.LEGACY).entrySet())
            check(ExpeditionWorldOrigin.rules(ExpeditionWorldOrigin.parse(e.getKey())) == e.getValue(), "town rules for origin '" + e.getKey() + "'");
        // Every key RiverJournal.book can ask for, in both languages.
        List<String> keys = new ArrayList<>(List.of("title", "ledger", "start", "cargo", "lamp", "end"));
        for (var turn : OldLandingPlan.Turn.values()) {
            String name = turn.name().toLowerCase(Locale.ROOT);
            keys.add(name);
            if (turn != OldLandingPlan.Turn.LANDMARK) keys.add(name + "_later");
        }
        for (String code : List.of("en_us", "th_th")) {
            var lang = com.google.gson.JsonParser.parseString(Files.readString(repo.resolve("src/main/resources/assets/yggdrasil/lang/" + code + ".json"))).getAsJsonObject();
            for (String key : keys) check(lang.has("journal.yggdrasil." + key), code + " lacks journal.yggdrasil." + key);
        }
        System.out.println("expedition rules: " + expected.size() + " origin versions, " + keys.size() + " journal keys");
    }

    static int count(String text, String part) {
        int n = 0;
        for (int i = text.indexOf(part); i >= 0; i = text.indexOf(part, i + 1)) n++;
        return n;
    }

    /** How many canopy walks and old landings the stronghold rule removes, with the seed's real stronghold rings. */
    /** The stronghold start chunks of the seed, as the game computes them for its ring placement. */
    static List<ChunkPos> strongholdRing(RegistryAccess access, NoiseBasedChunkGenerator noise, RandomState random, long seed) {
        var set = access.registryOrThrow(Registries.STRUCTURE_SET).get(ResourceLocation.withDefaultNamespace("strongholds"));
        var ring = noise.createState(access.lookupOrThrow(Registries.STRUCTURE_SET), random, seed)
            .getRingPositionsFor((net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement) set.placement());
        check(ring != null && !ring.isEmpty(), "stronghold rings known");
        return ring;
    }

    /** How many canopy walks the stronghold rule removes (the old landings are counted in rate, built or not). */
    static void expeditionStrongholds(int radius, long seed, List<ChunkPos> ring) {
        int basins = 0, walks = 0, walksDropped = 0;
        for (int gx = -radius; gx <= radius; gx++) for (int gz = -radius; gz <= radius; gz++) {
            basins++;
            BasinLayout l = Basin.cell(seed, gx, gz).layout(seed);
            if (!new CanopyWalk(l, l.tree()).chunks.isEmpty()) {
                walks++;
                if (!RiverJournal.clearOfStarts(ring, (int) Math.floor(l.treeX), (int) Math.floor(l.treeZ), CanopyWalk.STRONGHOLD_CHUNKS)) {
                    walksDropped++;
                    System.out.printf(Locale.ROOT, "STRONGHOLD RULE drops the canopy walk of cell %d,%d (tree %d, %d)%n", gx, gz, Math.round(l.treeX), Math.round(l.treeZ));
                }
            }
        }
        System.out.printf(Locale.ROOT, "STRONGHOLD RULE seed %d basins %d: canopy walks %d, dropped %d%n", seed, basins, walks, walksDropped);
    }

    static void rate(int radius, long seed, RegistryAccess access, Structure village, ChunkGenerator generator, NoiseBasedChunkGenerator noise,
                     BiomeSource source, RandomState random, StructureTemplateManager templates, LevelHeightAccessor heights,
                     List<ChunkPos> ring) {
        int basins = 0, rolled = 0, sites = 0, built = 0, links = 0, manors = 0;
        // Landings the plan passes, and those the game builds once it has dropped the ones near a stronghold.
        int townPlanned = 0, townBuilt = 0, ruinPlanned = 0, ruinBuilt = 0;
        Map<String, List<Integer>> dooredBySize = new TreeMap<>(), yardsBySize = new TreeMap<>();
        List<Integer> dooredAll = new ArrayList<>();
        Map<String, Integer> sizes = new TreeMap<>();
        List<Integer> buildings = new ArrayList<>();
        long worst = 0, total = 0, worstLayout = 0;
        StringBuilder table = new StringBuilder();
        var stops = new java.util.StringJoiner(",", "{", "}");
        for (int gx = -radius; gx <= radius; gx++) for (int gz = -radius; gz <= radius; gz++) {
            basins++;
            if (VillageSite.rolls(seed, Basin.cell(seed, gx, gz), BasinLayout.rules())) rolled++;
            // The layout (outline, creeks, tree) and the town search are timed apart: the first call of a basin pays for both.
            long t0 = System.nanoTime();
            Basin.cell(seed, gx, gz).layout(seed).tree();
            long built0 = System.nanoTime() - t0;
            t0 = System.nanoTime();
            VillageSite v = Worldgen.villageIn(seed, gx * 768 + 1, gz * 768 + 1);
            long spent = System.nanoTime() - t0;
            total += spent;
            worst = Math.max(worst, spent);
            worstLayout = Math.max(worstLayout, built0);
            if ((spent + built0) / 1_000_000 > 1500)
                System.out.printf(Locale.ROOT, "SLOW seed %d cell %d,%d: layout %d ms, town search %d ms, %s%n", seed, gx, gz,
                    built0 / 1_000_000, spent / 1_000_000, v == null ? "no town" : v.size + " town");
            if (v == null) {
                // No town here: the basin may still hold an abandoned landing (0.9.4 rules).
                BasinLayout bare = Basin.cell(seed, gx, gz).layout(seed);
                if (LandingSurvey.measureAbandoned(bare)) {
                    ruinPlanned++;
                    if (RiverJournal.clearOfStarts(ring, bare.abandoned().landing())) {
                        ruinBuilt++;
                        stops.add(String.format(Locale.ROOT, "\"%d,%d\":\"ruin\"", gx, gz));
                    }
                }
                continue;
            }
            sites++;
            Worldgen.overworld = generator;
            Structure planned = structureFor(v);
            sizes.merge(v.size.name(), 1, Integer::sum);
            onlyPlannedSize(access, seed, v);
            StructureStart start = planned.generate(access, generator, source, random, templates, seed, new ChunkPos(v.chunkX, v.chunkZ), 0, heights, planned.biomes()::contains);
            check(start.isValid(), v.size + " town generates at " + v.chunkX + "," + v.chunkZ);
            if (!start.isValid()) continue;
            Worldgen.overworld = noise;
            boolean allowed = Worldgen.allowStructure(access, noise, seed, planned, start);
            check(allowed, "mod allows its " + v.size + " town");
            Worldgen.overworld = generator;
            if (!allowed) continue;
            int before = failures;
            Town t = town(v, start);
            if (failures != before) continue;
            built++;
            buildings.add(t.buildings);
            dooredBySize.computeIfAbsent(v.size.name(), k -> new ArrayList<>()).add(t.doored);
            yardsBySize.computeIfAbsent(v.size.name(), k -> new ArrayList<>()).add(t.buildings - t.doored);
            dooredAll.add(t.doored);
            BasinLayout home = Basin.cell(seed, gx, gz).layout(seed);
            LandingSurvey.measure(seed, gx, gz, home, v, access);
            var townLanding = v.landing(home).landing();
            if (townLanding != null) {
                townPlanned++;
                if (RiverJournal.clearOfStarts(ring, townLanding)) {
                    townBuilt++;
                    stops.add(String.format(Locale.ROOT, "\"%d,%d\":\"town\"", gx, gz));
                }
            }
            if (t.kinds.containsKey("rootbank/manor")) manors++;
            if (v.link != null) links++;
            if (Math.max(Math.abs(gx), Math.abs(gz)) <= 3)
                table.append(table.isEmpty() ? "" : ",").append('"').append(gx).append(',').append(gz).append("\":[")
                    .append(v.chunkX * 16).append(',').append(v.padY + 1).append(',').append(v.chunkZ * 16)
                    .append(",\"").append(v.size.name().toLowerCase(Locale.ROOT)).append("\"]");
        }
        System.out.printf(Locale.ROOT, "RATE seed %d basins %d rolled %d sites %d built %d = %.1f%% of basins (links %d, manors %d, archives %d), town search per basin avg %.0f ms worst %.0f ms, layout worst %.0f ms%n",
            seed, basins, rolled, sites, built, 100.0 * built / basins, links, manors, built - manors, total / 1e6 / basins, worst / 1e6, worstLayout / 1e6);
        Collections.sort(buildings);
        System.out.println("SCAN " + seed + " " + BasinLayout.rules().id() + " " + stops);
        System.out.println("DOORS " + dooredAll);
        // "built" is what the game generates: a landing within the stronghold margin is dropped, so it is not counted.
        System.out.printf(Locale.ROOT, "LANDINGS seed %d basins %d towns %d: town landings planned %d built %d, abandoned planned %d built %d, "
                + "built together %.1f%% of basins, %.1f%% of towns; planned together %.1f%%%n",
            seed, basins, built, townPlanned, townBuilt, ruinPlanned, ruinBuilt, 100.0 * (townBuilt + ruinBuilt) / basins,
            built == 0 ? 0 : 100.0 * townBuilt / built, 100.0 * (townPlanned + ruinPlanned) / basins);
        // Doored buildings against open yards, per town: the raw lists let several seeds be pooled.
        dooredBySize.forEach((size, list) -> System.out.println("DOORED seed " + seed + " " + size + " " + list
            + " yards " + yardsBySize.get(size)));
        System.out.println("SIZES seed " + seed + " rules " + BasinLayout.rules().id() + " " + sizes + " lot buildings per town median "
            + (buildings.isEmpty() ? 0 : buildings.get(buildings.size() / 2)) + " range " + (buildings.isEmpty() ? "-" : buildings.getFirst() + ".." + buildings.getLast()));
        System.out.println("DETAIL \"" + seed + "\": {" + table + "}");
    }

    @SuppressWarnings("unchecked")
    public static void main(String[] a) throws Exception {
        long seed = Long.parseLong(a[0]);
        int wanted = a[1].startsWith("rate:") ? 0 : Integer.parseInt(a[1]);
        Path repo = Path.of(a[2]);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();

        // Register what the mod registers, as the mod bus would.
        QaContent.register();
        Block leaves = YggdrasilCommon.leaves();

        var vanilla = ServerPacksSource.createVanillaPackSource();
        var mod = new PathPackResources(new PackLocationInfo("yggdrasil", Component.literal("yggdrasil"), PackSource.BUILT_IN, Optional.empty()),
            repo.resolve("src/main/resources"));
        var resources = new MultiPackResourceManager(PackType.SERVER_DATA, List.of(vanilla, mod));
        RegistryAccess.Frozen builtIn = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        RegistryAccess.Frozen world = RegistryDataLoader.load(resources, builtIn, RegistryDataLoader.WORLDGEN_REGISTRIES);
        RegistryAccess.Frozen access = new RegistryAccess.ImmutableRegistryAccess(
            Stream.concat(builtIn.registries(), world.registries()).map(RegistryAccess.RegistryEntry::value).toList()).freeze();
        // Biome tags, bound as a server reload binds them, so the structure's biome filter is the real one.
        var biomeReg = access.registryOrThrow(Registries.BIOME);
        var biomeTags = new java.util.HashMap<net.minecraft.tags.TagKey<net.minecraft.world.level.biome.Biome>,
            List<net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome>>>();
        new net.minecraft.tags.TagLoader<net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome>>(
            id -> biomeReg.getHolder(ResourceKey.create(Registries.BIOME, id)), "tags/worldgen/biome").loadAndBuild(resources)
            .forEach((id, list) -> biomeTags.put(net.minecraft.tags.TagKey.create(Registries.BIOME, id), List.copyOf(list)));
        biomeReg.bindTags(biomeTags);
        // Enchantment tags, for the loot tables that pick from #on_random_loot.
        var enchantReg = access.registryOrThrow(Registries.ENCHANTMENT);
        var enchantTags = new java.util.HashMap<net.minecraft.tags.TagKey<net.minecraft.world.item.enchantment.Enchantment>,
            List<net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment>>>();
        new net.minecraft.tags.TagLoader<net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment>>(
            id -> enchantReg.getHolder(ResourceKey.create(Registries.ENCHANTMENT, id)), "tags/enchantment").loadAndBuild(resources)
            .forEach((id, list) -> enchantTags.put(net.minecraft.tags.TagKey.create(Registries.ENCHANTMENT, id), List.copyOf(list)));
        enchantReg.bindTags(enchantTags);
        var structures = access.registryOrThrow(Registries.STRUCTURE);
        Structure village = structures.get(ResourceLocation.fromNamespaceAndPath("yggdrasil", "rootbank_village"));
        check(village != null, "structure loaded");
        boolean reborn = VillageSite.Rules.fromProperty().reborn();
        for (VillageSite.Size size : VillageSite.Size.values()) {
            for (boolean style : new boolean[] {false, true}) {
                String name = style ? size.structure.replace("rootbank_", "rootbank2_") : size.structure;
                Structure s = structures.get(ResourceLocation.fromNamespaceAndPath("yggdrasil", name));
                check(s != null && s.biomes().equals(village.biomes()), "structure " + name);
                (style == reborn ? STRUCTURES : OTHER_STYLE).put(size, s);
            }
        }
        check(access.registryOrThrow(Registries.STRUCTURE_SET).get(ResourceLocation.fromNamespaceAndPath("yggdrasil", "rootbank_villages"))
            .structures().size() == 2 * VillageSite.Size.values().length, "structure set offers every size in both styles");
        check(village.biomes().size() > 50 && village.biomes().contains(biomeReg.getHolderOrThrow(net.minecraft.world.level.biome.Biomes.PLAINS))
            && !village.biomes().contains(biomeReg.getHolderOrThrow(net.minecraft.world.level.biome.Biomes.NETHER_WASTES)),
            "village biome tag is the Overworld, " + village.biomes().size() + " biomes");
        var sets = access.registryOrThrow(Registries.STRUCTURE_SET);
        var set = sets.get(ResourceLocation.fromNamespaceAndPath("yggdrasil", "rootbank_villages"));
        check(set != null && set.placement() instanceof BasinVillagePlacement, "structure set uses the basin placement");
        System.out.println("data loaded: " + access.registryOrThrow(Registries.TEMPLATE_POOL).keySet().stream()
            .filter(k -> k.getNamespace().equals("yggdrasil")).count() + " mod pools");

        // Block swap keeps properties.
        var swap = new SwapBlockProcessor(List.of(new SwapBlockProcessor.Swap(Blocks.OAK_LOG, Blocks.DARK_OAK_LOG, 1),
            new SwapBlockProcessor.Swap(Blocks.OAK_LEAVES, leaves, 1),
            new SwapBlockProcessor.Swap(Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE, .3F)));
        BlockState log = Blocks.OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X);
        var info = new StructureTemplate.StructureBlockInfo(new BlockPos(3, 4, 5), log, null);
        BlockState out = swap.processBlock(null, BlockPos.ZERO, BlockPos.ZERO, info, info, null).state();
        check(out.is(Blocks.DARK_OAK_LOG) && out.getValue(RotatedPillarBlock.AXIS) == Direction.Axis.X, "log axis kept");
        int mossy = 0;
        for (int i = 0; i < 20000; i++) {
            var c = new StructureTemplate.StructureBlockInfo(new BlockPos(i * 7, i % 60, i * 13), Blocks.COBBLESTONE.defaultBlockState(), null);
            if (swap.processBlock(null, BlockPos.ZERO, BlockPos.ZERO, c, c, null).state().is(Blocks.MOSSY_COBBLESTONE)) mossy++;
        }
        check(Math.abs(mossy / 20000.0 - .3) < .02, "30% mossy, got " + mossy / 20000.0);

        templates(repo);
        rewardData(access, repo);
        expeditionRules(repo);

        // Real jigsaw assembly on village basins.
        var presets = access.registryOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST);
        var source = MultiNoiseBiomeSource.createFromPreset(presets.getHolderOrThrow(ResourceKey.create(
            Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST, ResourceLocation.withDefaultNamespace("overworld"))));
        var settings = access.registryOrThrow(Registries.NOISE_SETTINGS).getHolderOrThrow(NoiseGeneratorSettings.OVERWORLD);
        var noise = new NoiseBasedChunkGenerator(source, settings);
        var generator = new RidgeHeights(noise);
        var random = RandomState.create(settings.value(), access.lookupOrThrow(Registries.NOISE), seed);
        Worldgen.overworld = generator;
        Worldgen.overworldSeed = seed;
        BasinLayout.useRules(VillageSite.Rules.fromProperty());
        BasinLayout.useBiomes(seed, Worldgen.biomes(source, random));
        // Exercise positive and negative cell boundaries and persist the offer using the game's codec.
        var ops = access.createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE);
        for (int x : new int[]{-Basin.CELL - 1, -Basin.CELL, -1, 0, Basin.CELL - 1, Basin.CELL}) {
            for (int run = 0; run < 2; run++) {
                long begin = System.nanoTime();
                BasinLayout layout = Basin.nearest(seed, x, -x).layout(seed);
                long planned = System.nanoTime();
                var chart = ExpeditionMap.chart(layout, access);
                var id = new net.minecraft.world.level.saveddata.maps.MapId(81);
                var offer = ExpeditionMap.offer(layout, id);
                long micros = (System.nanoTime() - begin) / 1000;
                var codec = net.minecraft.world.item.trading.MerchantOffer.CODEC;
                var restored = codec.parse(ops, codec.encodeStart(ops, offer).getOrThrow()).getOrThrow();
                var stack = restored.assemble();
                var marker = stack.get(net.minecraft.core.component.DataComponents.MAP_DECORATIONS).decorations().get("yggdrasil_tree");
                check(id.equals(stack.get(net.minecraft.core.component.DataComponents.MAP_ID)), "map ID after reload");
                check(marker.x() == Math.round(layout.treeX) && marker.z() == Math.round(layout.treeZ), "tree marker after reload");
                check(Math.abs(marker.x() - chart.centerX) <= 504 && Math.abs(marker.z() - chart.centerZ) <= 504, "visible marker");
                check(net.minecraft.world.item.ItemStack.matches(stack, offer.assemble()), "repeat purchase");
                System.out.println("MAP x=" + x + " run=" + run + " us=" + micros + " mapUs=" + (micros - (planned - begin) / 1000));
            }
        }
        var storage = LevelStorageSource.createDefault(Files.createTempDirectory("yggcheck")).createAccess("w");
        var templates = new StructureTemplateManager(resources, storage, DataFixers.getDataFixer(), BuiltInRegistries.BLOCK.asLookup());
        manager = templates;
        var heights = LevelHeightAccessor.create(-64, 384);

        if (a[1].startsWith("rate:")) {
            List<ChunkPos> ring = strongholdRing(access, noise, random, seed);
            rate(Integer.parseInt(a[1].substring(5)), seed, access, village, generator, noise, source, random, templates, heights, ring);
            expeditionStrongholds(Integer.parseInt(a[1].substring(5)), seed, ring);
            System.out.println(failures == 0 ? "CHECK OK" : "CHECK FAILED " + failures);
            storage.close();
            System.exit(failures == 0 ? 0 : 1);
        }
        VillageSite first = null;
        int found = 0;
        Town sum = new Town();
        int minDwellings = 999, maxDwellings = 0;
        for (int ring = 0; ring < 12 && found < wanted; ring++)
            for (int gx = -ring; gx <= ring && found < wanted; gx++)
                for (int gz = -ring; gz <= ring && found < wanted; gz++) {
                    if (Math.max(Math.abs(gx), Math.abs(gz)) != ring) continue;
                    int cx = gx * 768 + 1, cz = gz * 768 + 1;
                    VillageSite v = Worldgen.villageIn(seed, cx, cz);
                    ChunkPos proposed = ((BasinVillagePlacement) set.placement()).getPotentialStructureChunk(seed, cx, cz);
                    if (v == null) {
                        check(!Worldgen.villageStart(seed, proposed.x, proposed.z), "region without village rejects its corner chunk");
                        continue;
                    }
                    found++;
                    check(proposed.x == v.chunkX && proposed.z == v.chunkZ, "placement proposes the planned chunk");
                    check(Worldgen.villageStart(seed, v.chunkX, v.chunkZ) && !Worldgen.villageStart(seed, v.chunkX + 1, v.chunkZ), "only the planned chunk");
                    Structure planned = structureFor(v);
                    onlyPlannedSize(access, seed, v);
                    StructureStart start = planned.generate(access, generator, source, random, templates, seed, new ChunkPos(v.chunkX, v.chunkZ), 0, heights, planned.biomes()::contains);
                    check(start.isValid(), "village generates at " + v.chunkX + "," + v.chunkZ);
                    if (!start.isValid()) continue;
                    if (first == null) first = v;
                    Worldgen.overworld = noise;
                    check(Worldgen.allowStructure(access, noise, seed, planned, start), "mod allows its village");
                    Worldgen.overworld = generator;
                    Town t = town(v, start);
                    // The same start twice is the same town: nothing depends on the order chunks load.
                    StructureStart again = planned.generate(access, generator, source, random, templates, seed, new ChunkPos(v.chunkX, v.chunkZ), 0, heights, planned.biomes()::contains);
                    check(layoutOf(start).equals(layoutOf(again)), "same layout on a second generation");
                    sum.add(t);
                    minDwellings = Math.min(minDwellings, t.dwellings);
                    maxDwellings = Math.max(maxDwellings, t.dwellings);
                    System.out.printf(Locale.ROOT, "village %d,%d at %d,%d padY %d: pieces %d dwellings %d beds %d villagers %d, floors rel pad %d..%d, farthest corner %.1f of %.1f%n",
                        gx, gz, v.chunkX * 16, v.chunkZ * 16, v.padY, start.getPieces().size(), t.dwellings, t.beds, t.villagers, t.low, t.high, t.far, v.a);
                }
        check(found == wanted, "found " + found + " of " + wanted + " villages");
        // A world with Generate Structures off: no site, so no pad, paths, dock or locate line either.
        BasinLayout.useVillages(false);
        BasinLayout.useRules(VillageSite.Rules.fromProperty());
        BasinLayout.useBiomes(seed, Worldgen.biomes(source, random));
        check(first != null && Worldgen.villageIn(seed, first.chunkX, first.chunkZ) == null
            && !Worldgen.villageStart(seed, first.chunkX, first.chunkZ), "no village when structures are off");
        BasinLayout.useVillages(true);
        System.out.println("villages " + found + " dwellings " + minDwellings + ".." + maxDwellings + " avg " + (found == 0 ? 0 : sum.dwellings / (double) found)
            + " beds avg " + (found == 0 ? 0 : sum.beds / (double) found) + " villagers avg " + (found == 0 ? 0 : sum.villagers / (double) found) + " pieces " + sum.kinds);
        strongholds(access, noise, source, random, templates, heights, seed);
        System.out.println(failures == 0 ? "CHECK OK" : "CHECK FAILED " + failures);
        storage.close();
        System.exit(failures == 0 ? 0 : 1);
    }
}
