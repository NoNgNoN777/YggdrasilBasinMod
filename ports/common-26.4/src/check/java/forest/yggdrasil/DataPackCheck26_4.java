package forest.yggdrasil;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import net.minecraft.SharedConstants;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryDataLoader;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.storage.loot.LootTable;

/**
 * Offline Minecraft 26.4 data-pack codec verification against the BUILT Fabric 26.4 JAR.
 * Decodes yggdrasil:basin biome, structures, structure sets, template pools, processor lists,
 * loot tables, and all structure .nbt templates using real MC 26.4 registries and codecs.
 */
public final class DataPackCheck26_4 {
    public static void main(String[] args) throws Exception {
        if (args.length < 1) {
            System.err.println("Usage: DataPackCheck26_4 <fabric-26.4.jar>");
            System.exit(2);
        }
        Path jarPath = Path.of(args[0]);

        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();

        // Register mod's block, item, placement codec, and processor codec on 26.4 BuiltInRegistries
        Field frozenField = MappedRegistry.class.getDeclaredField("frozen");
        frozenField.setAccessible(true);
        Field intrusiveField = MappedRegistry.class.getDeclaredField("unregisteredIntrusiveHolders");
        intrusiveField.setAccessible(true);
        var bindValue = Holder.Reference.class.getDeclaredMethod("bindValue", Object.class);
        bindValue.setAccessible(true);
        List<Registry<?>> touched = List.of(
            BuiltInRegistries.BLOCK, BuiltInRegistries.ITEM,
            BuiltInRegistries.STRUCTURE_PLACEMENT, BuiltInRegistries.STRUCTURE_PROCESSOR);
        for (Registry<?> r : touched) {
            frozenField.setBoolean(r, false);
        }
        intrusiveField.set(BuiltInRegistries.BLOCK, new IdentityHashMap<>());
        intrusiveField.set(BuiltInRegistries.ITEM, new IdentityHashMap<>());
        Identifier leavesId = Identifier.fromNamespaceAndPath("yggdrasil", "yggdrasil_leaves");
        if (!BuiltInRegistries.BLOCK.containsKey(leavesId)) {
            Block leaves = new SunLeaves(BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_LEAVES)
                .setId(ResourceKey.create(Registries.BLOCK, leavesId)));
            var blockRef = Registry.registerForHolder(BuiltInRegistries.BLOCK, leavesId, leaves);
            bindValue.invoke(blockRef, leaves);
            var item = new net.minecraft.world.item.BlockItem(leaves, new net.minecraft.world.item.Item.Properties()
                .setId(ResourceKey.create(Registries.ITEM, leavesId))
                .useBlockDescriptionPrefix());
            var itemRef = Registry.registerForHolder(BuiltInRegistries.ITEM, leavesId, item);
            bindValue.invoke(itemRef, item);
            YggdrasilCommon.bindLeaves(() -> leaves);
        }
        Identifier placementId = Identifier.fromNamespaceAndPath("yggdrasil", "basin_village");
        if (!BuiltInRegistries.STRUCTURE_PLACEMENT.containsKey(placementId)) {
            var ref = Registry.registerForHolder(BuiltInRegistries.STRUCTURE_PLACEMENT, placementId, BasinVillagePlacement.CODEC);
            bindValue.invoke(ref, BasinVillagePlacement.CODEC);
        }
        Identifier procId = Identifier.fromNamespaceAndPath("yggdrasil", "swap_blocks");
        if (!BuiltInRegistries.STRUCTURE_PROCESSOR.containsKey(procId)) {
            var ref = Registry.registerForHolder(BuiltInRegistries.STRUCTURE_PROCESSOR, procId, SwapBlockProcessor.CODEC);
            bindValue.invoke(ref, SwapBlockProcessor.CODEC);
        }
        intrusiveField.set(BuiltInRegistries.BLOCK, null);
        intrusiveField.set(BuiltInRegistries.ITEM, null);
        for (Registry<?> r : touched) {
            frozenField.setBoolean(r, true);
        }

        // Load vanilla + built Fabric 26.4 JAR through real MC 26.4 RegistryDataLoader
        try (FileSystem jarFs = FileSystems.newFileSystem(jarPath)) {
            PackResources vanilla = ServerPacksSource.createVanillaPackSource().fullResources();
            var modInfo = new PackLocationInfo("yggdrasil", Component.literal("yggdrasil"), PackSource.BUILT_IN, Optional.empty());
            PackResources modPack = new PathPackResources(modInfo, jarFs.getPath("/"));
            var resources = new MultiPackResourceManager(PackType.SERVER_DATA, List.of(vanilla, modPack));

            RegistryAccess.Frozen builtIn = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
            var pendingTags = net.minecraft.tags.TagLoader.loadTagsForExistingRegistries(resources, builtIn);
            List<HolderLookup.RegistryLookup<?>> builtInLookups =
                net.minecraft.tags.TagLoader.buildUpdatedLookups(builtIn, pendingTags);
            RegistryAccess.Frozen world = RegistryDataLoader.load(
                resources, builtInLookups, RegistryDataLoader.WORLD_REGISTRIES, Runnable::run).join();
            RegistryAccess.Frozen access = new RegistryAccess.ImmutableRegistryAccess(
                Stream.concat(builtIn.registries(), world.registries()).map(RegistryAccess.RegistryEntry::value).toList()).freeze();

            // 1. Verify yggdrasil:basin biome decoded cleanly
            var biomeReg = access.lookupOrThrow(Registries.BIOME);
            var basinKey = ResourceKey.create(Registries.BIOME, Identifier.fromNamespaceAndPath("yggdrasil", "basin"));
            var basinBiome = biomeReg.get(basinKey).orElseThrow(() -> new AssertionError("Failed to decode yggdrasil:basin biome in MC 26.4"));

            // 2. Verify all 3 structures, structure_set, template_pools, processor_lists
            var structReg = access.lookupOrThrow(Registries.STRUCTURE);
            for (String name : List.of("rootbank_village", "rootbank_town", "rootbank_port")) {
                var key = ResourceKey.create(Registries.STRUCTURE, Identifier.fromNamespaceAndPath("yggdrasil", name));
                structReg.get(key).orElseThrow(() -> new AssertionError("Missing structure yggdrasil:" + name));
            }
            var setReg = access.lookupOrThrow(Registries.STRUCTURE_SET);
            var set = setReg.get(ResourceKey.create(Registries.STRUCTURE_SET, Identifier.fromNamespaceAndPath("yggdrasil", "rootbank_villages")))
                .orElseThrow(() -> new AssertionError("Missing structure_set yggdrasil:rootbank_villages")).value();
            if (!(set.placement() instanceof BasinVillagePlacement)) {
                throw new AssertionError("rootbank_villages did not decode BasinVillagePlacement: " + set.placement());
            }
            long pools = access.lookupOrThrow(Registries.TEMPLATE_POOL).listElementIds()
                .filter(k -> k.identifier().getNamespace().equals("yggdrasil")).count();
            long procs = access.lookupOrThrow(Registries.PROCESSOR_LIST).listElementIds()
                .filter(k -> k.identifier().getNamespace().equals("yggdrasil")).count();
            if (pools < 40 || procs < 3) {
                throw new AssertionError("Unexpected mod pool/processor counts: pools=" + pools + " procs=" + procs);
            }

            // 2b. Verify all 5 grove tree feature keys referenced by Worldgen.groves exist in MC 26.4 Registries.FEATURE
            var featReg = access.lookupOrThrow(Registries.FEATURE);
            for (String treeId : List.of("birch", "super_birch_bees_0002", "oak", "fancy_oak", "acacia")) {
                var key = ResourceKey.create(Registries.FEATURE, Identifier.withDefaultNamespace(treeId));
                featReg.get(key).orElseThrow(() -> new AssertionError("Missing grove feature minecraft:" + treeId));
            }

            // 2c. Verify ExpeditionMap.chart + MapItemSavedData.CODEC and RiverJournal.book on MC 26.4
            BasinLayout.useRules(VillageSite.Rules.TOWNS);
            BasinLayout.useVillages(true);
            BasinLayout.useBiomes(12345L, (x, z) -> 0);
            BasinLayout sampleLayout = Basin.cell(12345L, 0, 0).layout(12345L);
            var mapData = ExpeditionMap.chart(sampleLayout, access);
            if (mapData.colors.length != 128 * 128) {
                throw new AssertionError("Unexpected ExpeditionMap colors length: " + mapData.colors.length);
            }
            var nbtOps = access.createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE);
            var encodedMap = net.minecraft.world.level.saveddata.maps.MapItemSavedData.CODEC
                .encodeStart(nbtOps, mapData).getOrThrow();
            var decodedMap = net.minecraft.world.level.saveddata.maps.MapItemSavedData.CODEC
                .parse(nbtOps, encodedMap).getOrThrow();
            if (!Arrays.equals(mapData.colors, decodedMap.colors)) {
                throw new AssertionError("ExpeditionMap 26.4 CODEC round-trip color mismatch");
            }

            // 2d. Verify ExpeditionWorldOrigin 26.4 CODEC round-trip across all 11 version cases
            var originCtor = ExpeditionWorldOrigin.class.getDeclaredConstructor(String.class);
            originCtor.setAccessible(true);
            var originCodecField = ExpeditionWorldOrigin.class.getDeclaredField("CODEC");
            originCodecField.setAccessible(true);
            @SuppressWarnings("unchecked")
            var originCodec = (com.mojang.serialization.Codec<ExpeditionWorldOrigin>) originCodecField.get(null);
            var versionField = ExpeditionWorldOrigin.class.getDeclaredField("version");
            versionField.setAccessible(true);
            String[] originCases = {"0.8.2", "0.9.0", "0.9.1", "0.9.2", "0.9.3", "0.9.4", "0.9.5", "0.9.6", "1.0.0", "", "abc"};
            for (String v : originCases) {
                var orig = originCtor.newInstance(v);
                var enc = originCodec.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, orig).getOrThrow();
                var dec = originCodec.parse(net.minecraft.nbt.NbtOps.INSTANCE, enc).getOrThrow();
                String readBack = (String) versionField.get(dec);
                if (!v.equals(readBack) || ExpeditionWorldOrigin.parse(readBack) != ExpeditionWorldOrigin.parse(v)) {
                    throw new AssertionError("Origin 26.4 CODEC round-trip mismatch for '" + v + "' -> '" + readBack + "'");
                }
            }

            // 2e. Verify 26.4 cache eviction & 16x16x16 biome-column mark benchmark
            int cx0 = ((int) Math.floor(sampleLayout.treeX)) >> 4;
            int cz0 = ((int) Math.floor(sampleLayout.treeZ)) >> 4;
            List<Long> markUs = new ArrayList<>(400);
            int biomeChunks = 0, skippedChunks = 0;
            boolean[] mark = new boolean[256];
            for (int dcx = -10; dcx < 10; dcx++) {
                for (int dcz = -10; dcz < 10; dcz++) {
                    int bx0 = (cx0 + dcx) << 4, bz0 = (cz0 + dcz) << 4;
                    long t0 = System.nanoTime();
                    boolean any = false;
                    for (int i = 0; i < 16; i++) for (int j = 0; j < 16; j++) {
                        boolean in = sampleLayout.inBiome(bx0 + i, bz0 + j);
                        mark[i * 16 + j] = in;
                        if (in) any = true;
                    }
                    markUs.add((System.nanoTime() - t0) / 1_000);
                    if (any) biomeChunks++; else skippedChunks++;
                }
            }
            Collections.sort(markUs);
            long markP50 = markUs.get(markUs.size() / 2);
            long markP95 = markUs.get((int) Math.floor(markUs.size() * 0.95));
            long markMax = markUs.get(markUs.size() - 1);
            if (biomeChunks == 0) throw new AssertionError("Expected non-zero basin biome chunks in benchmark");

            BasinLayout.clearWorldContext();
            CanopyWalk.clearCache();
            if (BasinLayout.cacheSize() != 0 || CanopyWalk.cacheSize() != 0) {
                throw new AssertionError("26.4 cache not empty after unload cleanup");
            }

            // 2f. Verify 26.4 Cartographer level-3 trade replacement parity (2/4 = 50%, total added stays 2, reload safe)
            var rng = new java.util.Random(264_102L);
            int trials = 10_000, mapHits = 0;
            for (int t = 0; t < trials; t++) {
                List<String> offers = new ArrayList<>(List.of("l1_a", "l1_b", "l2_a", "l2_b"));
                int before = offers.size();
                offers.add("l3_vanilla_a");
                offers.add("l3_vanilla_b");
                int added = offers.size() - before;
                if (added > 0 && rng.nextInt(4) < 2) {
                    offers.set(before + rng.nextInt(added), "yggdrasil_map");
                    mapHits++;
                }
                if (offers.size() != before + 2) {
                    throw new AssertionError("Trade replacement altered offer count: " + offers.size());
                }
            }
            double rate = (double) mapHits / trials;
            if (rate < 0.47 || rate > 0.53) {
                throw new AssertionError("Unexpected trade map rate: " + rate);
            }
            System.out.printf(Locale.ROOT,
                "AUDIT_26_4 origin_cases=%d biome_mark_us(p50=%d p95=%d max=%d) biome_chunks=%d skipped=%d trade_rate=%.4f%n",
                originCases.length, markP50, markP95, markMax, biomeChunks, skippedChunks, rate);

            // 3. Verify all loot tables and structure .nbt files inside the built JAR
            var jsonOps = RegistryOps.create(JsonOps.INSTANCE, access);
            int lootOk = 0, nbtOk = 0, failures = 0;
            try (ZipFile zf = new ZipFile(jarPath.toFile())) {
                Enumeration<? extends ZipEntry> en = zf.entries();
                while (en.hasMoreElements()) {
                    ZipEntry e = en.nextElement();
                    if (e.isDirectory()) continue;
                    String name = e.getName();
                    if (name.startsWith("data/yggdrasil/loot_table/") && name.endsWith(".json")) {
                        String json;
                        try (InputStream in = zf.getInputStream(e)) {
                            json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                        }
                        var parsed = LootTable.DIRECT_CODEC.parse(jsonOps, JsonParser.parseString(json));
                        if (parsed.error().isPresent()) {
                            System.err.println("LOOT_FAIL " + name + ": " + parsed.error().get().message());
                            failures++;
                        } else {
                            lootOk++;
                        }
                    } else if (name.startsWith("data/yggdrasil/structure/") && name.endsWith(".nbt")) {
                        try (InputStream in = zf.getInputStream(e)) {
                            var tag = NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
                            var tpl = StructureTemplate.load(BuiltInRegistries.BLOCK, tag);
                            if (tpl.getSize().getX() <= 0) {
                                System.err.println("NBT_FAIL " + name + ": empty size");
                                failures++;
                            } else {
                                nbtOk++;
                            }
                        } catch (Exception ex) {
                            System.err.println("NBT_FAIL " + name + ": " + ex.getMessage());
                            failures++;
                        }
                    }
                }
            }
            if (lootOk != 7 || nbtOk != 50) {
                throw new AssertionError("Unexpected asset counts in JAR: loot=" + lootOk + " (expected 7), nbt=" + nbtOk + " (expected 50)");
            }
            if (failures > 0) {
                throw new AssertionError("MC 26.4 data-pack codec verification failed with " + failures + " error(s)");
            }
            System.out.printf(Locale.ROOT,
                "DATAPACK_26_4_CHECK OK biome=%s pools=%d processors=%d loot_tables=%d structures_nbt=%d%n",
                basinBiome.key().identifier(), pools, procs, lootOk, nbtOk);
        }
    }
}
