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
 * Offline Minecraft 26.4 data-pack codec verification against a BUILT 26.4 mod JAR (Fabric or NeoForge).
 * Decodes yggdrasil:basin biome, structures, structure sets, template pools, processor lists,
 * loot tables, and all structure .nbt templates using real MC 26.4 registries and codecs.
 */
public final class DataPackCheck26_4 {
    public static void main(String[] args) throws Exception {
        if (args.length < 1) {
            System.err.println("Usage: DataPackCheck26_4 <mod-26.4.jar>");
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
            BuiltInRegistries.STRUCTURE_PLACEMENT, BuiltInRegistries.STRUCTURE_PROCESSOR,
            BuiltInRegistries.STRUCTURE_TYPE, BuiltInRegistries.STRUCTURE_PIECE);
        for (Registry<?> r : touched) {
            frozenField.setBoolean(r, false);
        }
        intrusiveField.set(BuiltInRegistries.BLOCK, new IdentityHashMap<>());
        intrusiveField.set(BuiltInRegistries.ITEM, new IdentityHashMap<>());
        Identifier leavesId = Identifier.fromNamespaceAndPath("yggdrasil", "yggdrasil_leaves");
        if (!BuiltInRegistries.BLOCK.containsKey(leavesId)) {
            Block leaves = new SunLeaves(TreeWood.leavesProperties()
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
        Block wood = registerSimpleBlock("yggdrasil_wood", id -> new net.minecraft.world.level.block.RotatedPillarBlock(
            TreeWood.woodProperties().setId(ResourceKey.create(Registries.BLOCK, id))), bindValue);
        Block strippedWood = registerSimpleBlock("stripped_yggdrasil_wood", id -> new net.minecraft.world.level.block.RotatedPillarBlock(
            TreeWood.woodProperties().setId(ResourceKey.create(Registries.BLOCK, id))), bindValue);
        Block planks = registerSimpleBlock("yggdrasil_planks", id -> new Block(
            TreeWood.woodProperties().setId(ResourceKey.create(Registries.BLOCK, id))), bindValue);
        Block stairs = registerSimpleBlock("yggdrasil_stairs", id -> new net.minecraft.world.level.block.StairBlock(
            planks.defaultBlockState(), TreeWood.woodProperties().setId(ResourceKey.create(Registries.BLOCK, id))), bindValue);
        YggdrasilCommon.bindWood(() -> wood, () -> strippedWood, () -> planks, () -> stairs);
        Map<String, Block> woodSet = new LinkedHashMap<>();
        for (TreeWood.Extra extra : TreeWood.WOOD_SET) {
            woodSet.put(extra.name(), registerSimpleBlock(extra.name(), id -> extra.factory().apply(
                extra.properties().get().setId(ResourceKey.create(Registries.BLOCK, id))), bindValue));
        }
        YggdrasilCommon.bindDoor(() -> woodSet.get("yggdrasil_door"));
        Identifier branchId = Identifier.fromNamespaceAndPath("yggdrasil", "fallen_branch");
        if (!BuiltInRegistries.STRUCTURE_TYPE.containsKey(branchId)) {
            net.minecraft.world.level.levelgen.structure.StructureType<BranchStructure> type = () -> BranchStructure.CODEC;
            var typeRef = Registry.registerForHolder(BuiltInRegistries.STRUCTURE_TYPE, branchId, type);
            bindValue.invoke(typeRef, type);
            var piece = BranchStructure.Piece.type();
            var pieceRef = Registry.registerForHolder(BuiltInRegistries.STRUCTURE_PIECE, branchId, piece);
            bindValue.invoke(pieceRef, piece);
            YggdrasilCommon.bindBranches(() -> type, () -> piece);
        }
        Identifier rootKeyId = Identifier.fromNamespaceAndPath("yggdrasil", "root_key");
        if (!BuiltInRegistries.ITEM.containsKey(rootKeyId)) {
            var rootKey = new net.minecraft.world.item.Item(new net.minecraft.world.item.Item.Properties()
                .setId(ResourceKey.create(Registries.ITEM, rootKeyId)));
            var keyRef = Registry.registerForHolder(BuiltInRegistries.ITEM, rootKeyId, rootKey);
            bindValue.invoke(keyRef, rootKey);
            YggdrasilCommon.bindRootKey(() -> rootKey);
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
            pendingTags.forEach(net.minecraft.core.Registry.PendingTags::apply);
            RegistryAccess.Frozen worldAccess = new RegistryAccess.ImmutableRegistryAccess(
                Stream.concat(builtIn.registries(), world.registries()).map(RegistryAccess.RegistryEntry::value).toList()).freeze();
            List<HolderLookup.RegistryLookup<?>> reloadLookups =
                Stream.concat(builtInLookups.stream(), world.registries().map(RegistryAccess.RegistryEntry::value)).toList();
            RegistryAccess.Frozen reloadable = RegistryDataLoader.load(
                resources, reloadLookups, RegistryDataLoader.RELOADABLE_REGISTRIES, Runnable::run).join();
            RegistryAccess.Frozen access = new RegistryAccess.ImmutableRegistryAccess(
                Stream.concat(worldAccess.registries(), reloadable.registries()).map(RegistryAccess.RegistryEntry::value).toList()).freeze();
            BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(access).forEach(pending -> pending.apply());

            // 1. Verify yggdrasil:basin biome decoded cleanly
            var biomeReg = access.lookupOrThrow(Registries.BIOME);
            var basinKey = ResourceKey.create(Registries.BIOME, Identifier.fromNamespaceAndPath("yggdrasil", "basin"));
            var basinBiome = biomeReg.get(basinKey).orElseThrow(() -> new AssertionError("Failed to decode yggdrasil:basin biome in MC 26.4"));

            // 2. Verify all structures, structure sets, template_pools, processor_lists
            var structReg = access.lookupOrThrow(Registries.STRUCTURE);
            for (String name : List.of("rootbank_village", "rootbank_town", "rootbank_port",
                    "rootbank2_village", "rootbank2_town", "rootbank2_port", "fallen_branch", "keeper_branch")) {
                var key = ResourceKey.create(Registries.STRUCTURE, Identifier.fromNamespaceAndPath("yggdrasil", name));
                structReg.get(key).orElseThrow(() -> new AssertionError("Missing structure yggdrasil:" + name));
            }
            var setReg = access.lookupOrThrow(Registries.STRUCTURE_SET);
            var set = setReg.get(ResourceKey.create(Registries.STRUCTURE_SET, Identifier.fromNamespaceAndPath("yggdrasil", "rootbank_villages")))
                .orElseThrow(() -> new AssertionError("Missing structure_set yggdrasil:rootbank_villages")).value();
            if (!(set.placement() instanceof BasinVillagePlacement)) {
                throw new AssertionError("rootbank_villages did not decode BasinVillagePlacement: " + set.placement());
            }
            if (set.structures().size() != 6) throw new AssertionError("rootbank_villages offers " + set.structures().size() + " structures");
            var branches = setReg.get(ResourceKey.create(Registries.STRUCTURE_SET, Identifier.fromNamespaceAndPath("yggdrasil", "fallen_branches")))
                .orElseThrow(() -> new AssertionError("Missing structure_set yggdrasil:fallen_branches")).value();
            if (branches.structures().size() != 2) throw new AssertionError("fallen_branches offers " + branches.structures().size());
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
            String[] originCases = {"0.8.2", "0.9.0", "0.9.1", "0.9.2", "0.9.3", "0.9.4", "0.9.5", "0.9.6", "1.0.0", "1.3.0", "", "abc"};
            for (String v : originCases) {
                var orig = originCtor.newInstance(v);
                var enc = originCodec.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, orig).getOrThrow();
                var dec = originCodec.parse(net.minecraft.nbt.NbtOps.INSTANCE, enc).getOrThrow();
                String readBack = (String) versionField.get(dec);
                if (!v.equals(readBack) || ExpeditionWorldOrigin.parse(readBack) != ExpeditionWorldOrigin.parse(v)) {
                    throw new AssertionError("Origin 26.4 CODEC round-trip mismatch for '" + v + "' -> '" + readBack + "'");
                }
            }

            // 2e. Verify 26.4 cache eviction, and the biome marking the game uses on chunks inside and outside the basin
            int cx0 = ((int) Math.floor(sampleLayout.treeX)) >> 4;
            int cz0 = ((int) Math.floor(sampleLayout.treeZ)) >> 4;
            List<Long> markUs = new ArrayList<>(400);
            int biomeChunks = 0, skippedChunks = 0;
            boolean[] mark = new boolean[256];
            // Every 8th chunk out to 1280 blocks from the trunk, so the sample covers the basin and the land around it.
            for (int dcx = -80; dcx < 80; dcx += 8) {
                for (int dcz = -80; dcz < 80; dcz += 8) {
                    int bx0 = (cx0 + dcx) << 4, bz0 = (cz0 + dcz) << 4;
                    long t0 = System.nanoTime();
                    boolean any = Worldgen.biomeMark(sampleLayout, bx0, bz0, mark);
                    markUs.add((System.nanoTime() - t0) / 1_000);
                    if (any) biomeChunks++; else skippedChunks++;
                }
            }
            Collections.sort(markUs);
            long markP50 = markUs.get(markUs.size() / 2);
            long markP95 = markUs.get((int) Math.floor(markUs.size() * 0.95));
            long markMax = markUs.get(markUs.size() - 1);
            if (biomeChunks == 0 || skippedChunks == 0) {
                throw new AssertionError("Sample must hold chunks inside and outside the basin: biome=" + biomeChunks + " skipped=" + skippedChunks);
            }

            BasinLayout.clearWorldContext();
            CanopyWalk.clearCache();
            if (BasinLayout.cacheSize() != 0 || CanopyWalk.cacheSize() != 0) {
                throw new AssertionError("26.4 cache not empty after unload cleanup");
            }

            System.out.printf(Locale.ROOT,
                "AUDIT_26_4 origin_cases=%d biome_mark_us(p50=%d p95=%d max=%d) biome_chunks=%d skipped=%d%n",
                originCases.length, markP50, markP95, markMax, biomeChunks, skippedChunks);

            // 2f. Verify S0 Yggdrasil wood tags & cooking fuel provider
            for (Block b : List.of(wood, strippedWood, planks, stairs)) {
                var state = b.defaultBlockState();
                if (!state.is(net.minecraft.tags.BlockTags.MINEABLE_WITH_AXE)) {
                    throw new AssertionError("Expected block in #minecraft:mineable/axe: " + b);
                }
                if (state.is(net.minecraft.tags.BlockTags.LOGS) || b.asItem().builtInRegistryHolder().is(net.minecraft.tags.ItemTags.LOGS_THAT_BURN)) {
                    throw new AssertionError("Yggdrasil wood must NOT be in #minecraft:logs: " + b);
                }
                if (!state.is(YggdrasilCommon.SLOW_BURNING_TAG)) {
                    throw new AssertionError("Expected block in #yggdrasil:slow_burning: " + b);
                }
            }
            if (!YggdrasilCommon.leaves().defaultBlockState().is(YggdrasilCommon.SLOW_BURNING_TAG)) {
                throw new AssertionError("Expected yggdrasil_leaves in #yggdrasil:slow_burning");
            }
            if (!wood.defaultBlockState().is(YggdrasilCommon.WOOD_TAG) || !strippedWood.defaultBlockState().is(YggdrasilCommon.WOOD_TAG)) {
                throw new AssertionError("Expected yggdrasil_wood and stripped_yggdrasil_wood in #yggdrasil:wood");
            }
            List<Boolean> darkOak = solidity(Blocks.DARK_OAK_WOOD);
            if (darkOak.contains(false)) throw new AssertionError("Dark oak wood is no measure for solid wood any more: " + darkOak);
            for (Block b : List.of(wood, strippedWood)) {
                if (!solidity(b).equals(darkOak)) {
                    throw new AssertionError("Not as solid as dark oak wood, see #minecraft:blocks_motion_no_leaves: " + b + " " + solidity(b));
                }
            }
            for (Block b : woodSet.values()) {
                if (!b.defaultBlockState().is(net.minecraft.tags.BlockTags.MINEABLE_WITH_AXE)) {
                    throw new AssertionError("Expected block in #minecraft:mineable/axe: " + b);
                }
            }
            for (String slow : List.of("yggdrasil_slab", "yggdrasil_fence", "yggdrasil_fence_gate")) {
                if (!woodSet.get(slow).defaultBlockState().is(YggdrasilCommon.SLOW_BURNING_TAG)) {
                    throw new AssertionError("Expected block in #yggdrasil:slow_burning: " + slow);
                }
            }
            access.lookupOrThrow(Registries.CONTEXT_INT_PROVIDER).get(YggdrasilCommon.WOOD_FUEL)
                .orElseThrow(() -> new AssertionError("Missing cooking fuel provider " + YggdrasilCommon.WOOD_FUEL.identifier()));

            // 3. Verify all loot tables, recipes, advancements, item definitions, and structure .nbt files inside the built JAR
            var jsonOps = RegistryOps.create(JsonOps.INSTANCE, access);
            int lootOk = 0, nbtOk = 0, recipeOk = 0, advOk = 0, tradeFiles = 0, failures = 0;
            boolean hasRootKeyItemDef = false;
            try (ZipFile zf = new ZipFile(jarPath.toFile())) {
                Enumeration<? extends ZipEntry> en = zf.entries();
                while (en.hasMoreElements()) {
                    ZipEntry e = en.nextElement();
                    if (e.isDirectory()) continue;
                    String name = e.getName();
                    if (name.equals("assets/yggdrasil/items/root_key.json")) {
                        hasRootKeyItemDef = true;
                    } else if (name.startsWith("data/yggdrasil/keeper_trades/") && name.endsWith(".json")) {
                        int written;
                        try (InputStream in = zf.getInputStream(e)) {
                            written = JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8))
                                .getAsJsonObject().getAsJsonArray("trades").size();
                        }
                        try (var reader = new java.io.InputStreamReader(zf.getInputStream(e), StandardCharsets.UTF_8)) {
                            var sheet = KeeperTrades.parse(reader, name);
                            if (sheet.trades().size() != written) {
                                System.err.println("TRADE_FAIL " + name + ": " + sheet.trades().size() + " of " + written + " trades usable");
                                failures++;
                            } else {
                                tradeFiles++;
                            }
                        }
                    } else if (name.startsWith("data/yggdrasil/loot_table/") && name.endsWith(".json")) {
                        String json;
                        try (InputStream in = zf.getInputStream(e)) {
                            json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                        }
                        if (json.contains("\\\"translate\\\"")) {
                            System.err.println("LOOT_FAIL " + name + ": stringified JSON text component (MC 26.4 requires JSON object {\"translate\":...})");
                            failures++;
                        }
                        var parsed = LootTable.DIRECT_CODEC.parse(jsonOps, JsonParser.parseString(json));
                        if (parsed.error().isPresent()) {
                            System.err.println("LOOT_FAIL " + name + ": " + parsed.error().get().message());
                            failures++;
                        } else {
                            lootOk++;
                        }
                    } else if (name.startsWith("data/yggdrasil/recipe/") && name.endsWith(".json")) {
                        String json;
                        try (InputStream in = zf.getInputStream(e)) {
                            json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                        }
                        var parsed = net.minecraft.world.item.crafting.Recipe.CODEC.parse(jsonOps, JsonParser.parseString(json));
                        if (parsed.error().isPresent()) {
                            System.err.println("RECIPE_FAIL " + name + ": " + parsed.error().get().message());
                            failures++;
                        } else {
                            recipeOk++;
                        }
                    } else if (name.startsWith("data/yggdrasil/advancement/") && name.endsWith(".json")) {
                        String json;
                        try (InputStream in = zf.getInputStream(e)) {
                            json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                        }
                        var parsed = net.minecraft.advancements.Advancement.CODEC.parse(jsonOps, JsonParser.parseString(json));
                        if (parsed.error().isPresent()) {
                            System.err.println("ADV_FAIL " + name + ": " + parsed.error().get().message());
                            failures++;
                        } else {
                            advOk++;
                        }
                    } else if (name.startsWith("data/yggdrasil/structure/") && name.endsWith(".nbt")) {
                        try (InputStream in = zf.getInputStream(e)) {
                            var tag = NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
                            // The loader turns an unknown block into air without a word, so look every name up.
                            var palette = tag.getListOrEmpty("palette");
                            for (int i = 0; i < palette.size(); i++) {
                                String block = palette.getCompoundOrEmpty(i).getStringOr("Name", "");
                                if (name.startsWith("data/yggdrasil/structure/rootbank2/")
                                        && !BuiltInRegistries.BLOCK.containsKey(Identifier.parse(block))) {
                                    System.err.println("NBT_FAIL " + name + ": unknown block " + block);
                                    failures++;
                                }
                            }
                            var tpl = StructureTemplate.load(BuiltInRegistries.BLOCK, tag);
                            if (tpl.getSize().getX() <= 0) {
                                System.err.println("NBT_FAIL " + name + ": empty size");
                                failures++;
                            } else {
                                if (name.startsWith("data/yggdrasil/structure/heartwood/")) {
                                    verifyHeartwoodBlockEntityNbt(name, tag, nbtOps);
                                }
                                nbtOk++;
                            }
                        } catch (Exception ex) {
                            System.err.println("NBT_FAIL " + name + ": " + ex.getMessage());
                            failures++;
                        }
                    }
                }
            }
            if (!hasRootKeyItemDef) {
                throw new AssertionError("Missing 26.4 item model definition: assets/yggdrasil/items/root_key.json");
            }
            if (lootOk != 28 || nbtOk != 114 || recipeOk != 10 || advOk != 15 || tradeFiles != 7) {
                throw new AssertionError("Unexpected asset counts in JAR: loot=" + lootOk + " (expected 28), nbt=" + nbtOk
                    + " (expected 114), recipes=" + recipeOk + " (expected 10), adv=" + advOk + " (expected 15), trade files="
                    + tradeFiles + " (expected 7)");
            }
            if (failures > 0) {
                throw new AssertionError("MC 26.4 data-pack codec verification failed with " + failures + " error(s)");
            }
            System.out.printf(Locale.ROOT,
                "DATAPACK_26_4_CHECK OK biome=%s pools=%d processors=%d loot_tables=%d recipes=%d adv=%d structures_nbt=%d%n",
                basinBiome.key().identifier(), pools, procs, lootOk, recipeOk, advOk, nbtOk);
        }
    }

    private static void verifyHeartwoodBlockEntityNbt(String name, net.minecraft.nbt.CompoundTag root,
            RegistryOps<net.minecraft.nbt.Tag> nbtOps) {
        var blocks = root.getList("blocks").orElseThrow(() -> new AssertionError(name + ": missing blocks list"));
        var block0 = blocks.getCompound(0).orElseThrow(() -> new AssertionError(name + ": missing blocks[0]"));
        var beNbt = block0.getCompound("nbt").orElseThrow(() -> new AssertionError(name + ": missing block entity nbt"));
        if (name.endsWith("/vault.nbt")) {
            var cfgTag = beNbt.get("config");
            if (cfgTag == null) throw new AssertionError(name + ": missing config tag");
            var cfg = net.minecraft.world.level.block.entity.vault.VaultConfig.CODEC.parse(nbtOps, cfgTag).getOrThrow();
            var keyId = BuiltInRegistries.ITEM.getKey(cfg.keyItem().getItem());
            if (!keyId.equals(Identifier.fromNamespaceAndPath("yggdrasil", "root_key"))) {
                throw new AssertionError(name + ": unexpected vault key_item=" + keyId);
            }
            if (!cfg.lootTable().identifier().equals(Identifier.fromNamespaceAndPath("yggdrasil", "vaults/heartwood/root"))) {
                throw new AssertionError(name + ": unexpected vault loot_table=" + cfg.lootTable().identifier());
            }
        } else if (name.contains("/spawner_")) {
            int range = beNbt.getIntOr("required_player_range", -1);
            if (range != 10) throw new AssertionError(name + ": expected required_player_range=10, got " + range);
            for (String cfgKey : List.of("normal_config", "ominous_config")) {
                var cfgTag = beNbt.get(cfgKey);
                if (cfgTag == null) throw new AssertionError(name + ": missing " + cfgKey + " tag");
                var cfg = net.minecraft.world.level.block.entity.trialspawner.TrialSpawnerConfig.DIRECT_CODEC.parse(nbtOps, cfgTag).getOrThrow();
                if (cfg.spawnPotentialsDefinition().isEmpty()) {
                    throw new AssertionError(name + ": empty spawn_potentials in " + cfgKey);
                }
                if (cfg.lootTablesToEject().isEmpty()) {
                    throw new AssertionError(name + ": empty loot_tables_to_eject in " + cfgKey);
                }
            }
            if (beNbt.get("normal_config").equals(beNbt.get("ominous_config"))) {
                throw new AssertionError(name + ": the ominous trial is the same as the normal one");
            }
        }
    }

    /**
     * What 26.4 reads from tags to call a block solid: it blocks motion, rain and snow stop on it (two height maps), a
     * body inside it suffocates, and endermen may land on it. Wood outside #minecraft:logs has to be listed for all that.
     */
    private static List<Boolean> solidity(Block block) {
        // The game works these out again whenever tags load; here it has to be asked to.
        block.getStateDefinition().getPossibleStates().forEach(BlockBehaviour.BlockStateBase::initCache);
        var state = block.defaultBlockState();
        return List.of(state.is(net.minecraft.tags.BlockTags.BLOCKS_MOTION),
            net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING.isOpaque().test(state),
            net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES.isOpaque().test(state),
            state.isSuffocating(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO),
            state.is(net.minecraft.tags.BlockTags.ENTITIES_CAN_TELEPORT_TO));
    }

    private static Block registerSimpleBlock(String path, java.util.function.Function<Identifier, Block> factory,
            java.lang.reflect.Method bindValue) throws Exception {
        Identifier id = Identifier.fromNamespaceAndPath("yggdrasil", path);
        if (BuiltInRegistries.BLOCK.containsKey(id)) {
            return BuiltInRegistries.BLOCK.getValue(id);
        }
        Block block = factory.apply(id);
        var blockRef = Registry.registerForHolder(BuiltInRegistries.BLOCK, id, block);
        bindValue.invoke(blockRef, block);
        var item = new net.minecraft.world.item.BlockItem(block, new net.minecraft.world.item.Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM, id))
            .useBlockDescriptionPrefix()
            .cookingFuel(YggdrasilCommon.WOOD_FUEL));
        var itemRef = Registry.registerForHolder(BuiltInRegistries.ITEM, id, item);
        bindValue.invoke(itemRef, item);
        return block;
    }
}
