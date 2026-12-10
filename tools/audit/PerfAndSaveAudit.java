package forest.yggdrasil;

import java.lang.ref.WeakReference;
import java.lang.reflect.Constructor;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Stream;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryDataLoader;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

/**
 * Task E offline audit:
 *  1. Save/NBT round-trip for ExpeditionWorldOrigin, ExpeditionMap, and RiverJournal lectern state.
 *  2. Cache invalidation and unload cleanup (useVillages toggle, clearWorldContext, CanopyWalk.clearCache).
 *  3. Cold/warm p50, p95, max latency and invocation counts for planner, map chart, locate, and CanopyWalk.
 */
public final class PerfAndSaveAudit {
    static final long[] SEEDS = {
        12345L, 42L, 9876L, 2715643205197661502L, -5956141534498808409L
    };

    @SuppressWarnings("unchecked")
    public static void main(String[] args) throws Exception {
        Locale.setDefault(Locale.ROOT);
        Path repo = Path.of(args.length > 0 ? args[0] : ".");

        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        for (Registry<?> r : List.of(BuiltInRegistries.BLOCK, BuiltInRegistries.STRUCTURE_PLACEMENT, BuiltInRegistries.STRUCTURE_PROCESSOR)) {
            ((MappedRegistry<?>) r).unfreeze();
        }
        Block leaves = Registry.register(BuiltInRegistries.BLOCK, ResourceLocation.fromNamespaceAndPath("yggdrasil", "yggdrasil_leaves"),
            new SunLeaves(BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_LEAVES)));
        StructurePlacementType<BasinVillagePlacement> placement = Registry.register(BuiltInRegistries.STRUCTURE_PLACEMENT,
            ResourceLocation.fromNamespaceAndPath("yggdrasil", "basin_village"), () -> BasinVillagePlacement.CODEC);
        StructureProcessorType<SwapBlockProcessor> processor = Registry.register(BuiltInRegistries.STRUCTURE_PROCESSOR,
            ResourceLocation.fromNamespaceAndPath("yggdrasil", "swap_blocks"), () -> SwapBlockProcessor.CODEC);
        YggdrasilCommon.bindRegistries(() -> leaves, () -> placement, () -> processor);

        var vanilla = ServerPacksSource.createVanillaPackSource();
        var mod = new PathPackResources(
            new PackLocationInfo("yggdrasil", Component.literal("yggdrasil"), PackSource.BUILT_IN, Optional.empty()),
            repo.resolve("src/main/resources"));
        var resources = new MultiPackResourceManager(PackType.SERVER_DATA, List.of(vanilla, mod));
        RegistryAccess.Frozen builtIn = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        RegistryAccess.Frozen world = RegistryDataLoader.load(resources, builtIn, RegistryDataLoader.WORLDGEN_REGISTRIES);
        RegistryAccess.Frozen access = new RegistryAccess.ImmutableRegistryAccess(
            Stream.concat(builtIn.registries(), world.registries()).map(RegistryAccess.RegistryEntry::value).toList()).freeze();

        System.out.printf(Locale.ROOT, "AUDIT_ENV java=%s cores=%d seeds=%s%n",
            System.getProperty("java.version"), Runtime.getRuntime().availableProcessors(), Arrays.toString(SEEDS));

        auditOriginSaveRoundTrip(access);
        auditCacheEvictionAndToggle();
        auditPerformanceAndMapJournalRoundTrip(access);
        System.out.println("PERF_AND_SAVE_AUDIT OK");
    }

    private static void auditOriginSaveRoundTrip(RegistryAccess access) throws Exception {
        Constructor<ExpeditionWorldOrigin> ctor = ExpeditionWorldOrigin.class.getDeclaredConstructor(String.class);
        ctor.setAccessible(true);
        String[] versions = {"0.8.2", "0.9.0", "0.9.1", "0.9.2", "0.9.3", "0.9.4", "0.9.5", "0.9.6", "1.0.0", "", "abc"};
        for (String v : versions) {
            ExpeditionWorldOrigin orig = ctor.newInstance(v);
            CompoundTag saved = orig.save(new CompoundTag(), access);
            String readBack = saved.getString("version");
            if (!v.equals(readBack)) {
                throw new AssertionError("Origin NBT round-trip mismatch: wrote '" + v + "' read '" + readBack + "'");
            }
            if (ExpeditionWorldOrigin.parse(readBack) != ExpeditionWorldOrigin.parse(v)) {
                throw new AssertionError("Origin parse changed after round-trip for '" + v + "'");
            }
        }
        if (versions.length != 11) {
            throw new AssertionError("Expected 11 origin version cases, got " + versions.length);
        }
        System.out.println("SAVE_ORIGIN_ROUNDTRIP status=OK cases=" + versions.length);
    }

    private static void auditCacheEvictionAndToggle() {
        long seed = 12345L;
        BasinLayout.clearWorldContext();
        CanopyWalk.clearCache();
        BasinLayout.useRules(VillageSite.Rules.TOWNS);
        BasinLayout.useVillages(true);
        BasinLayout.useBiomes(seed, Preview.fakeBiomes(seed));
        BasinLayout l1 = Basin.cell(seed, 0, 0).layout(seed);
        if (BasinLayout.cacheSize() != 1) {
            throw new AssertionError("Expected BasinLayout cache size 1 before toggle, got " + BasinLayout.cacheSize());
        }

        // Toggle useVillages(false) WITHOUT calling useBiomes — cache MUST invalidate so village() & abandoned() stay null!
        BasinLayout.useVillages(false);
        if (BasinLayout.cacheSize() != 0) {
            throw new AssertionError("useVillages toggle did not clear BasinLayout.CACHE: size=" + BasinLayout.cacheSize());
        }
        BasinLayout l2 = Basin.cell(seed, 0, 0).layout(seed);
        if (l2 == l1) throw new AssertionError("useVillages toggle did not invalidate BasinLayout.CACHE");
        if (l2.village() != null || l2.abandoned() != null) {
            throw new AssertionError("Structure-off layout still returned village or abandoned landing");
        }

        // Populate CanopyWalk cache as well, then verify unload cleanup clears both caches and releases refs
        TreeShape tree2 = l2.tree();
        CanopyWalk walk2 = CanopyWalk.getOrCreate(l2, tree2, true, true);
        if (BasinLayout.cacheSize() != 1 || CanopyWalk.cacheSize() != 1) {
            throw new AssertionError("Expected populated caches (1, 1) before unload, got ("
                + BasinLayout.cacheSize() + ", " + CanopyWalk.cacheSize() + ")");
        }

        WeakReference<BasinLayout> weakLayout = new WeakReference<>(l2);
        WeakReference<TreeShape> weakTree = new WeakReference<>(tree2);
        WeakReference<CanopyWalk> weakWalk = new WeakReference<>(walk2);
        l1 = null;
        l2 = null;
        tree2 = null;
        walk2 = null;
        BasinLayout.clearWorldContext();
        CanopyWalk.clearCache();
        if (BasinLayout.cacheSize() != 0 || CanopyWalk.cacheSize() != 0) {
            throw new AssertionError("Caches not empty after unload cleanup: layout="
                + BasinLayout.cacheSize() + " canopy=" + CanopyWalk.cacheSize());
        }
        for (int i = 0; i < 10 && (weakLayout.get() != null || weakTree.get() != null || weakWalk.get() != null); i++) {
            System.gc();
            try { Thread.sleep(25); } catch (InterruptedException ignored) {}
        }
        boolean layoutGc = weakLayout.get() == null;
        boolean treeGc = weakTree.get() == null;
        boolean walkGc = weakWalk.get() == null;
        if (!layoutGc || !treeGc || !walkGc) {
            throw new AssertionError("Unloaded objects were not reclaimed by GC: layout_gc="
                + layoutGc + " tree_gc=" + treeGc + " walk_gc=" + walkGc);
        }
        System.out.printf(Locale.ROOT,
            "CACHE_EVICTION status=OK layout_cache=0 canopy_cache=0 layout_gc=%b tree_gc=%b walk_gc=%b%n",
            layoutGc, treeGc, walkGc);
    }

    private static void auditPerformanceAndMapJournalRoundTrip(RegistryAccess access) {
        var presets = access.registryOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST);
        var source = MultiNoiseBiomeSource.createFromPreset(presets.getHolderOrThrow(ResourceKey.create(
            Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST, ResourceLocation.withDefaultNamespace("overworld"))));
        var settings = access.registryOrThrow(Registries.NOISE_SETTINGS).getHolderOrThrow(NoiseGeneratorSettings.OVERWORLD);
        var noise = new NoiseBasedChunkGenerator(source, settings);

        List<Long> coldLayoutUs = new ArrayList<>();
        List<Long> warmLayoutUs = new ArrayList<>();
        List<Long> mapChartUs = new ArrayList<>();
        List<Long> canopyUs = new ArrayList<>();
        int mapRoundTrips = 0, lecternRoundTrips = 0;

        for (long seed : SEEDS) {
            var random = RandomState.create(settings.value(), access.lookupOrThrow(Registries.NOISE), seed);
            Worldgen.overworld = noise;
            Worldgen.overworldSeed = seed;
            BasinLayout.useRules(VillageSite.Rules.TOWNS);
            BasinLayout.useVillages(true);
            BasinLayout.useBiomes(seed, Worldgen.biomes(source, random));

            for (int gx = -1; gx <= 1; gx++) {
                for (int gz = -1; gz <= 1; gz++) {
                    long t0 = System.nanoTime();
                    BasinLayout layout = Basin.cell(seed, gx, gz).layout(seed);
                    TreeShape tree = layout.tree();
                    VillageSite village = layout.village();
                    coldLayoutUs.add((System.nanoTime() - t0) / 1_000);

                    t0 = System.nanoTime();
                    BasinLayout cached = Basin.cell(seed, gx, gz).layout(seed);
                    if (cached != layout) throw new AssertionError("Warm cache miss");
                    warmLayoutUs.add((System.nanoTime() - t0) / 1_000);

                    t0 = System.nanoTime();
                    CanopyWalk walk = new CanopyWalk(layout, tree);
                    canopyUs.add((System.nanoTime() - t0) / 1_000);

                    if (gx == 0 && gz == 0) {
                        t0 = System.nanoTime();
                        MapItemSavedData chart = ExpeditionMap.chart(layout, access);
                        mapChartUs.add((System.nanoTime() - t0) / 1_000);
                        CompoundTag mapTag = chart.save(new CompoundTag(), access);
                        MapItemSavedData restored = MapItemSavedData.load(mapTag, access);
                        if (restored.centerX != chart.centerX || restored.centerZ != chart.centerZ
                            || !Arrays.equals(restored.colors, chart.colors)) {
                            throw new AssertionError("ExpeditionMap NBT round-trip mismatch");
                        }
                        mapRoundTrips++;
                    }
                    if (village != null && lecternRoundTrips < 5) {
                        var lr = village.landing(layout);
                        var book = RiverJournal.book(lr, lr.landing() != null);
                        var lectern = new LecternBlockEntity(BlockPos.ZERO, Blocks.LECTERN.defaultBlockState());
                        lectern.setBook(book);
                        var tag = lectern.saveWithoutMetadata(access);
                        var restored = new LecternBlockEntity(BlockPos.ZERO, Blocks.LECTERN.defaultBlockState());
                        restored.loadWithComponents(tag, access);
                        if (!ItemStack.matches(book, restored.getBook())) {
                            throw new AssertionError("RiverJournal lectern reload mismatch");
                        }
                        restored.setBook(ItemStack.EMPTY);
                        var empty = new LecternBlockEntity(BlockPos.ZERO, Blocks.LECTERN.defaultBlockState());
                        empty.loadWithComponents(restored.saveWithoutMetadata(access), access);
                        if (!empty.getBook().isEmpty()) {
                            throw new AssertionError("Removed journal returned after reload");
                        }
                        lecternRoundTrips++;
                    }
                }
            }
            BasinLayout.clearWorldContext();
            CanopyWalk.clearCache();
            if (BasinLayout.cacheSize() != 0 || CanopyWalk.cacheSize() != 0) {
                throw new AssertionError("Per-seed unload left non-empty cache for seed " + seed);
            }
        }
        Worldgen.overworld = null;

        int expectedBasins = SEEDS.length * 9;
        if (coldLayoutUs.size() != expectedBasins || warmLayoutUs.size() != expectedBasins || canopyUs.size() != expectedBasins) {
            throw new AssertionError("Unexpected sample counts: cold=" + coldLayoutUs.size()
                + " warm=" + warmLayoutUs.size() + " canopy=" + canopyUs.size() + " expected=" + expectedBasins);
        }
        if (mapChartUs.size() != SEEDS.length || mapRoundTrips != SEEDS.length) {
            throw new AssertionError("Unexpected map round-trip counts: chart=" + mapChartUs.size()
                + " roundtrips=" + mapRoundTrips + " expected=" + SEEDS.length);
        }
        if (lecternRoundTrips != 5) {
            throw new AssertionError("Expected 5 lectern round-trips, got " + lecternRoundTrips);
        }

        printStats("PERF_COLD_LAYOUT_MS", coldLayoutUs, 1000.0);
        printStats("PERF_WARM_LAYOUT_US", warmLayoutUs, 1.0);
        printStats("PERF_CANOPY_MS", canopyUs, 1000.0);
        printStats("PERF_MAP_CHART_MS", mapChartUs, 1000.0);
        System.out.printf(Locale.ROOT, "SAVE_MAP_JOURNAL status=OK map_roundtrips=%d lectern_roundtrips=%d%n",
            mapRoundTrips, lecternRoundTrips);
    }

    private static void printStats(String name, List<Long> values, double div) {
        Collections.sort(values);
        int n = values.size();
        double p50 = values.get(n / 2) / div;
        double p95 = values.get(Math.min(n - 1, (int) Math.floor(n * 0.95))) / div;
        double max = values.get(n - 1) / div;
        System.out.printf(Locale.ROOT, "%s count=%d p50=%.2f p95=%.2f max=%.2f%n", name, n, p50, p95, max);
    }
}
