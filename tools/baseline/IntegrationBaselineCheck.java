package forest.yggdrasil;

import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.*;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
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
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.saveddata.maps.MapId;

/**
 * Layer 2 baseline check: Minecraft 1.21.1 + NeoForge 21.1.268 integration baseline.
 * Covers:
 *  - ExpeditionWorldOrigin parsing and feature gates (0.8.2, 0.9.0-0.9.6, 0.9.10, 1.0.x, empty/malformed)
 *  - CanopyWalk across all 3 rule generations (0.9.3/0.9.4 legacy, 0.9.5 spiral, 0.9.6 rooted)
 *  - Real Minecraft 1.21.1 MultiNoiseBiomeSource overworld biomes across the 5 core seeds
 *  - Stronghold concentric ring filtering (before/after counts + near/far boundary checks)
 *  - OldLanding (town + derelict), RiverJournal (guide + cargo), ExpeditionMap canonical digests
 *  - Forward vs reversed chunk order equality for CanopyWalk and OldLanding
 *  - Generate Structures = false and A -> B -> A world-context lifecycle switching
 *
 * Usage:
 *   IntegrationBaselineCheck (--generate|--verify) <fixture.txt> <repoRoot> [--jar <jarPath>]
 */
public final class IntegrationBaselineCheck {
    static final long[] SEEDS = {
        12345L,
        42L,
        9876L,
        2715643205197661502L,
        -5956141534498808409L
    };

    private static Constructor<CanopyWalk> canopyCtor;

    public static void main(String[] args) throws Exception {
        Locale.setDefault(Locale.ROOT);
        if (args.length < 3 || (!args[0].equals("--generate") && !args[0].equals("--verify"))) {
            System.err.println("Usage: IntegrationBaselineCheck (--generate|--verify) <fixture.txt> <repoRoot> [--jar <jarPath>]");
            System.exit(2);
        }
        String mode = args[0];
        Path fixture = Path.of(args[1]);
        Path repo = Path.of(args[2]);
        Path jarToAudit = null;
        for (int i = 3; i < args.length - 1; i++) {
            if (args[i].equals("--jar")) jarToAudit = Path.of(args[i + 1]);
        }

        bootstrapMinecraft();
        RegistryAccess.Frozen access = loadRegistries(repo);

        canopyCtor = CanopyWalk.class.getDeclaredConstructor(BasinLayout.class, TreeShape.class, boolean.class, boolean.class);
        canopyCtor.setAccessible(true);

        String report = buildReport(access);
        if (mode.equals("--generate")) {
            if (fixture.getParent() != null) Files.createDirectories(fixture.getParent());
            Files.writeString(fixture, report, StandardCharsets.UTF_8);
            System.out.println("Generated integration baseline fixture: " + fixture);
            printSummary(report);
        } else {
            String expected = stripHeaderVersion(Files.readString(fixture, StandardCharsets.UTF_8).replace("\r\n", "\n"));
            String actual = stripHeaderVersion(report.replace("\r\n", "\n"));
            if (!expected.equals(actual)) {
                System.err.println("INTEGRATION BASELINE MISMATCH against " + fixture);
                String[] expLines = expected.split("\n", -1);
                String[] actLines = actual.split("\n", -1);
                int max = Math.max(expLines.length, actLines.length);
                int shown = 0;
                for (int i = 0; i < max && shown < 30; i++) {
                    String e = i < expLines.length ? expLines[i] : "<EOF>";
                    String a = i < actLines.length ? actLines[i] : "<EOF>";
                    if (!e.equals(a)) {
                        System.err.println("  line " + (i + 1) + ":");
                        System.err.println("    expected: " + e);
                        System.err.println("    actual  : " + a);
                        shown++;
                    }
                }
                System.exit(1);
            }
            System.out.println("INTEGRATION BASELINE VERIFIED OK (" + fixture + ", runtime MOD_VERSION=" + YggdrasilCommon.VERSION + ")");
            printSummary(report.replace("\r\n", "\n"));
        }

        if (jarToAudit != null) {
            auditJar(jarToAudit);
        }
    }

    private static String stripHeaderVersion(String text) {
        return text.replaceFirst("(?m)^MOD_VERSION=.*$", "MOD_VERSION=<runtime>");
    }

    private static void printSummary(String report) {
        for (String line : report.split("\n")) {
            if (line.startsWith("ORIGIN_SUMMARY ") || line.startsWith("CANOPY_GEN ")
                || line.startsWith("REAL_SUMMARY ") || line.startsWith("STRONGHOLD_BOUNDARY ")
                || line.startsWith("INTEGRATION_LIFECYCLE ") || line.startsWith("OVERALL_DIGEST ")) {
                System.out.println(line);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static void bootstrapMinecraft() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        for (Registry<?> r : List.of(BuiltInRegistries.BLOCK, BuiltInRegistries.STRUCTURE_PLACEMENT, BuiltInRegistries.STRUCTURE_PROCESSOR)) {
            ((MappedRegistry<?>) r).unfreeze();
        }
        ResourceLocation leavesId = ResourceLocation.fromNamespaceAndPath("yggdrasil", "yggdrasil_leaves");
        Block leaves = BuiltInRegistries.BLOCK.containsKey(leavesId) ? BuiltInRegistries.BLOCK.get(leavesId)
            : Registry.register(BuiltInRegistries.BLOCK, leavesId,
                new SunLeaves(BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_LEAVES)));
        ResourceLocation placementId = ResourceLocation.fromNamespaceAndPath("yggdrasil", "basin_village");
        StructurePlacementType<BasinVillagePlacement> placement = BuiltInRegistries.STRUCTURE_PLACEMENT.containsKey(placementId)
            ? (StructurePlacementType<BasinVillagePlacement>) BuiltInRegistries.STRUCTURE_PLACEMENT.get(placementId)
            : Registry.register(BuiltInRegistries.STRUCTURE_PLACEMENT, placementId, () -> BasinVillagePlacement.CODEC);
        ResourceLocation procId = ResourceLocation.fromNamespaceAndPath("yggdrasil", "swap_blocks");
        StructureProcessorType<SwapBlockProcessor> processor = BuiltInRegistries.STRUCTURE_PROCESSOR.containsKey(procId)
            ? (StructureProcessorType<SwapBlockProcessor>) BuiltInRegistries.STRUCTURE_PROCESSOR.get(procId)
            : Registry.register(BuiltInRegistries.STRUCTURE_PROCESSOR, procId, () -> SwapBlockProcessor.CODEC);
        YggdrasilCommon.bindRegistries(() -> leaves, () -> placement, () -> processor);
    }

    private static RegistryAccess.Frozen loadRegistries(Path repo) {
        var vanilla = ServerPacksSource.createVanillaPackSource();
        var mod = new PathPackResources(
            new PackLocationInfo("yggdrasil", Component.literal("yggdrasil"), PackSource.BUILT_IN, Optional.empty()),
            repo.resolve("src/main/resources"));
        var resources = new MultiPackResourceManager(PackType.SERVER_DATA, List.of(vanilla, mod));
        RegistryAccess.Frozen builtIn = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        RegistryAccess.Frozen world = RegistryDataLoader.load(resources, builtIn, RegistryDataLoader.WORLDGEN_REGISTRIES);
        RegistryAccess.Frozen access = new RegistryAccess.ImmutableRegistryAccess(
            Stream.concat(builtIn.registries(), world.registries()).map(RegistryAccess.RegistryEntry::value).toList()).freeze();
        var biomeReg = access.registryOrThrow(Registries.BIOME);
        var biomeTags = new HashMap<net.minecraft.tags.TagKey<net.minecraft.world.level.biome.Biome>,
            List<Holder<net.minecraft.world.level.biome.Biome>>>();
        new net.minecraft.tags.TagLoader<Holder<net.minecraft.world.level.biome.Biome>>(
            id -> biomeReg.getHolder(ResourceKey.create(Registries.BIOME, id)), "tags/worldgen/biome").loadAndBuild(resources)
            .forEach((id, list) -> biomeTags.put(net.minecraft.tags.TagKey.create(Registries.BIOME, id), List.copyOf(list)));
        biomeReg.bindTags(biomeTags);
        return access;
    }

    private static String buildReport(RegistryAccess.Frozen access) throws Exception {
        StringBuilder out = new StringBuilder();
        out.append("# Yggdrasil Basin Layer 2 (Minecraft 1.21.1 + NeoForge) Integration Baseline Fixture\n");
        out.append("FORMAT=1\n");
        out.append("MOD_VERSION=").append(Yggdrasil.VERSION).append("\n");
        out.append("MC_VERSION=1.21.1\n");
        out.append("SEEDS=").append(Arrays.toString(SEEDS)).append("\n");

        MessageDigest overall = sha256();

        // 1. Origin rules matrix
        out.append("\n[ORIGIN_MATRIX]\n");
        String[] versions = {
            "0.8.2", "0.9.0", "0.9.1", "0.9.2", "0.9.3", "0.9.4", "0.9.5", "0.9.6",
            "0.9.10", "1.0.0", "1.0.1", "1.0.2",
            "", null, "abc", "0.9", "0.9.3.1", "0.9.-3", "1000.0.0", " 0.9.6"
        };
        MessageDigest originMd = sha256();
        for (String v : versions) {
            int parsed = ExpeditionWorldOrigin.parse(v);
            boolean landings = ExpeditionWorldOrigin.has(parsed, ExpeditionWorldOrigin.LANDINGS);
            boolean journals = ExpeditionWorldOrigin.has(parsed, ExpeditionWorldOrigin.JOURNALS);
            boolean canopy = ExpeditionWorldOrigin.has(parsed, ExpeditionWorldOrigin.CANOPY);
            boolean towns = ExpeditionWorldOrigin.has(parsed, ExpeditionWorldOrigin.TOWNS);
            boolean spiral = ExpeditionWorldOrigin.has(parsed, ExpeditionWorldOrigin.code(0, 9, 5));
            boolean rooted = ExpeditionWorldOrigin.has(parsed, ExpeditionWorldOrigin.code(0, 9, 6));
            String rulesId = ExpeditionWorldOrigin.rules(parsed).id();
            String label = v == null ? "<null>" : (v.isEmpty() ? "<empty>" : v);
            String line = String.format(Locale.ROOT,
                "ORIGIN version=%s parsed=%d rules=%s landings=%b journals=%b canopy=%b towns=%b spiral=%b rooted=%b",
                label, parsed, rulesId, landings, journals, canopy, towns, spiral, rooted);
            out.append(line).append("\n");
            update(originMd, line);
            update(overall, line);
        }
        out.append("ORIGIN_SUMMARY count=").append(versions.length).append(" digest=").append(hex(originMd.digest())).append("\n");

        // 2. CanopyWalk across all 3 rule generations on simulated biomes (5 seeds, radius 2 = 125 basins)
        out.append("\n[CANOPY_WALK_GENERATIONS]\n");
        Object[][] gens = {
            {"0.9.3-0.9.4-legacy", VillageSite.Rules.LEGACY, false, false},
            {"0.9.4-towns-legacywalk", VillageSite.Rules.TOWNS, false, false},
            {"0.9.5-spiral", VillageSite.Rules.TOWNS, true, false},
            {"0.9.6-rooted", VillageSite.Rules.TOWNS, true, true}
        };
        for (Object[] g : gens) {
            String name = (String) g[0];
            VillageSite.Rules rules = (VillageSite.Rules) g[1];
            boolean modern = (boolean) g[2];
            boolean rooted = (boolean) g[3];
            int basins = 0, walks = 0, noWalks = 0, chunkOrderChecks = 0;
            Map<String, Integer> walkForms = new TreeMap<>();
            Map<String, Integer> noWalkForms = new TreeMap<>();
            MessageDigest genMd = sha256();
            for (long seed : SEEDS) {
                BasinLayout.useVillages(true);
                BasinLayout.useRules(rules);
                BasinLayout.useBiomes(seed, Preview.fakeBiomes(seed));
                for (int gx = -2; gx <= 2; gx++) {
                    for (int gz = -2; gz <= 2; gz++) {
                        basins++;
                        BasinLayout l = Basin.cell(seed, gx, gz).layout(seed);
                        l.village();
                        TreeShape tree = l.tree();
                        CanopyWalk w = canopyCtor.newInstance(l, tree, modern, rooted);
                        String walkDigest = canonicalCanopyDigest(w);
                        if (!w.chunks.isEmpty()) {
                            walks++;
                            walkForms.merge(tree.form.name(), 1, Integer::sum);
                            // Verify isolated per-chunk replay (nearTree filter, chunk ownership, build-height bounds)
                            // across forward and reversed chunk orders on freshly constructed plans.
                            if (chunkOrderChecks < 6) {
                                verifyCanopyChunkReplay(l, modern, rooted, walkDigest);
                                chunkOrderChecks++;
                            }
                        } else {
                            noWalks++;
                            noWalkForms.merge(tree.form.name(), 1, Integer::sum);
                        }
                        update(genMd, seed + "|" + gx + "," + gz + "|" + tree.form + "|" + walkDigest);
                    }
                }
            }
            if (walks == 0 || noWalks == 0) {
                throw new AssertionError("Expected both walk and no-walk basins for " + name + " (walks=" + walks + ", noWalks=" + noWalks + ")");
            }
            String digest = hex(genMd.digest());
            String line = String.format(Locale.ROOT,
                "CANOPY_GEN gen=%s rules=%s modern=%b rooted=%b basins=%d walks=%d no_walks=%d walk_forms=%s no_walk_forms=%s order_checked=%d digest=%s",
                name, rules.id(), modern, rooted, basins, walks, noWalks, walkForms, noWalkForms, chunkOrderChecks, digest);
            out.append(line).append("\n");
            update(overall, line);
        }

        // 3. Real Minecraft 1.21.1 Overworld Biomes + Stronghold Rings + OldLanding + RiverJournal + ExpeditionMap
        out.append("\n[REAL_BIOMES_1_21_1]\n");
        var presets = access.registryOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST);
        var source = MultiNoiseBiomeSource.createFromPreset(presets.getHolderOrThrow(ResourceKey.create(
            Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST, ResourceLocation.withDefaultNamespace("overworld"))));
        var settings = access.registryOrThrow(Registries.NOISE_SETTINGS).getHolderOrThrow(NoiseGeneratorSettings.OVERWORLD);
        var noise = new NoiseBasedChunkGenerator(source, settings);
        var strongholdSet = access.registryOrThrow(Registries.STRUCTURE_SET).get(ResourceLocation.withDefaultNamespace("strongholds"));
        var strongholdPlacement = (ConcentricRingsStructurePlacement) strongholdSet.placement();

        Object[][] realRuns = {
            {VillageSite.Rules.TOWNS, 2},   // 5 seeds x 25 = 125 basins under 0.9.4+ rules
            {VillageSite.Rules.LEGACY, 1}   // 5 seeds x 9 = 45 basins under 0.8.2 rules
        };
        for (Object[] run : realRuns) {
            VillageSite.Rules rules = (VillageSite.Rules) run[0];
            int radius = (int) run[1];
            int totalBasins = 0, towns = 0, noTowns = 0;
            int townLandingsBefore = 0, townLandingsAfter = 0;
            int abandonedBefore = 0, abandonedAfter = 0;
            int walksBefore = 0, walksAfter = 0;
            int guideBooks = 0, cargoBooks = 0, mapsChecked = 0;
            int landingOrderChecked = 0;
            Map<String, Integer> sizes = new TreeMap<>();
            Map<String, Integer> forms = new TreeMap<>();
            MessageDigest realMd = sha256();

            for (long seed : SEEDS) {
                var random = RandomState.create(settings.value(), access.lookupOrThrow(Registries.NOISE), seed);
                List<ChunkPos> ring = noise.createState(access.lookupOrThrow(Registries.STRUCTURE_SET), random, seed)
                    .getRingPositionsFor(strongholdPlacement);
                if (ring == null || ring.isEmpty()) throw new AssertionError("Missing stronghold rings for seed " + seed);

                Worldgen.overworld = noise;
                Worldgen.overworldSeed = seed;
                BasinLayout.useVillages(true);
                BasinLayout.useRules(rules);
                BasinLayout.useBiomes(seed, Worldgen.biomes(source, random));

                int sTowns = 0, sNoTowns = 0;
                int sTlBefore = 0, sTlAfter = 0, sAbBefore = 0, sAbAfter = 0, sWalkBefore = 0, sWalkAfter = 0;
                MessageDigest seedMd = sha256();

                // ExpeditionMap canonical check on nearest basin to (0,0) and (-20000, 20000)
                for (int[] mp : new int[][]{{0, 0}, {-20000, 20000}}) {
                    BasinLayout ml = Basin.nearest(seed, mp[0], mp[1]).layout(seed);
                    var chart = ExpeditionMap.chart(ml, access);
                    var offer = ExpeditionMap.offer(ml, new MapId(1));
                    var stack = offer.assemble();
                    var marker = stack.get(DataComponents.MAP_DECORATIONS).decorations().get("yggdrasil_tree");
                    MessageDigest mapMd = sha256();
                    update(mapMd, chart.centerX + "," + chart.centerZ + "," + marker.x() + "," + marker.z());
                    mapMd.update(chart.colors);
                    update(seedMd, "MAP|" + mp[0] + "," + mp[1] + "|" + hex(mapMd.digest()));
                    mapsChecked++;
                }

                for (int gx = -radius; gx <= radius; gx++) {
                    for (int gz = -radius; gz <= radius; gz++) {
                        totalBasins++;
                        BasinLayout l = Basin.cell(seed, gx, gz).layout(seed);
                        TreeShape tree = l.tree();
                        forms.merge(tree.form.name(), 1, Integer::sum);
                        VillageSite v = l.village();
                        CanopyWalk walk = canopyCtor.newInstance(l, tree, true, true);
                        boolean hasWalk = !walk.chunks.isEmpty();
                        boolean walkClear = !hasWalk || RiverJournal.clearOfStarts(ring, (int) Math.floor(l.treeX), (int) Math.floor(l.treeZ), CanopyWalk.STRONGHOLD_CHUNKS);
                        if (hasWalk) {
                            walksBefore++;
                            sWalkBefore++;
                            if (walkClear) { walksAfter++; sWalkAfter++; }
                        }

                        StringBuilder rec = new StringBuilder();
                        rec.append(String.format(Locale.ROOT,
                            "cell=%d,%d|type=%s|center=%s|form=%s|walk=%b/%b",
                            gx, gz, l.type, l.center, tree.form, hasWalk, hasWalk && walkClear));

                        if (v != null) {
                            towns++;
                            sTowns++;
                            sizes.merge(v.size.name(), 1, Integer::sum);
                            OldLandingPlan.Result lr = v.landing(l);
                            boolean hasLanding = lr.landing() != null;
                            boolean landingClear = hasLanding && RiverJournal.clearOfStarts(ring, lr.landing());
                            if (hasLanding) {
                                townLandingsBefore++;
                                sTlBefore++;
                                if (landingClear) { townLandingsAfter++; sTlAfter++; }
                                String bDig = canonicalOldLandingDigest(lr.landing(), false);
                                String bDigRev = canonicalOldLandingDigestReversed(lr.landing(), false);
                                if (!bDig.equals(bDigRev)) throw new AssertionError("OldLanding chunk order mismatch");
                                landingOrderChecked++;
                                String bookDig = canonicalBookDigest(lr, true, access);
                                guideBooks++;
                                rec.append("|town=").append(v.size).append("@").append(v.chunkX).append(",").append(v.chunkZ)
                                    .append("|landing=").append(landingClear ? "built" : "stronghold_dropped")
                                    .append("|blocks=").append(bDig.substring(0, 16))
                                    .append("|guide=").append(bookDig.substring(0, 16));
                            } else {
                                String bookDig = canonicalBookDigest(lr, false, access);
                                cargoBooks++;
                                rec.append("|town=").append(v.size).append("@").append(v.chunkX).append(",").append(v.chunkZ)
                                    .append("|landing=none:").append(lr.reason())
                                    .append("|cargo=").append(bookDig.substring(0, 16));
                            }
                        } else {
                            noTowns++;
                            sNoTowns++;
                            OldLandingPlan.Result ab = l.abandoned();
                            if (ab != null && ab.landing() != null) {
                                abandonedBefore++;
                                sAbBefore++;
                                boolean abClear = RiverJournal.clearOfStarts(ring, ab.landing());
                                if (abClear) { abandonedAfter++; sAbAfter++; }
                                String bDig = canonicalOldLandingDigest(ab.landing(), true);
                                String bDigRev = canonicalOldLandingDigestReversed(ab.landing(), true);
                                if (!bDig.equals(bDigRev)) throw new AssertionError("Abandoned OldLanding chunk order mismatch");
                                landingOrderChecked++;
                                rec.append("|no_town|abandoned=").append(abClear ? "built" : "stronghold_dropped")
                                    .append("|blocks=").append(bDig.substring(0, 16));
                            } else {
                                rec.append("|no_town|abandoned=none");
                            }
                        }
                        update(seedMd, rec.toString());
                        update(realMd, seed + "|" + rec);
                    }
                }
                String sDigest = hex(seedMd.digest());
                out.append(String.format(Locale.ROOT,
                    "REAL_SEED rules=%s radius=%d seed=%d towns=%d no_towns=%d town_landings=%d->%d abandoned=%d->%d walks096=%d->%d digest=%s\n",
                    rules.id(), radius, seed, sTowns, sNoTowns, sTlBefore, sTlAfter, sAbBefore, sAbAfter, sWalkBefore, sWalkAfter, sDigest));
            }

            if (towns == 0 || noTowns == 0 || walksBefore == 0) {
                throw new AssertionError("Missing coverage in real biomes for " + rules.id());
            }
            if (rules == VillageSite.Rules.TOWNS && (sizes.size() != VillageSite.Size.values().length || townLandingsBefore == 0 || abandonedBefore == 0 || guideBooks == 0 || cargoBooks == 0)) {
                throw new AssertionError("Missing 0.9.4 real-biome coverage: sizes=" + sizes + " tl=" + townLandingsBefore + " ab=" + abandonedBefore + " g=" + guideBooks + " c=" + cargoBooks);
            }
            String rDigest = hex(realMd.digest());
            String summary = String.format(Locale.ROOT,
                "REAL_SUMMARY rules=%s radius=%d basins=%d towns=%d no_towns=%d sizes=%s forms=%s town_landings_before=%d town_landings_after=%d abandoned_before=%d abandoned_after=%d walks096_before=%d walks096_after=%d guide_books=%d cargo_books=%d maps=%d landing_order_checked=%d digest=%s",
                rules.id(), radius, totalBasins, towns, noTowns, sizes, forms,
                townLandingsBefore, townLandingsAfter, abandonedBefore, abandonedAfter,
                walksBefore, walksAfter, guideBooks, cargoBooks, mapsChecked, landingOrderChecked, rDigest);
            out.append(summary).append("\n");
            update(overall, summary);
        }

        // 4. Explicit stronghold near (dropped) & far (kept) boundary verification
        int nearDropped = 0, farKept = 0;
        for (int[] coords : new int[][]{{-1000, 2000}, {5000, -3000}}) {
            int x = coords[0], z = coords[1];
            for (int margin : new int[]{RiverJournal.LANDING_CHUNKS, CanopyWalk.STRONGHOLD_CHUNKS}) {
                ChunkPos edge = new ChunkPos((x >> 4) + margin, (z >> 4) - margin);
                ChunkPos beyond = new ChunkPos((x >> 4) + margin + 1, (z >> 4) - margin);
                if (RiverJournal.clearOfStarts(List.of(edge), x, z, margin)) {
                    throw new AssertionError("Stronghold at margin " + margin + " was not dropped");
                }
                nearDropped++;
                if (!RiverJournal.clearOfStarts(List.of(beyond), x, z, margin)) {
                    throw new AssertionError("Stronghold beyond margin " + margin + " was dropped");
                }
                farKept++;
            }
        }
        String shLine = String.format(Locale.ROOT,
            "STRONGHOLD_BOUNDARY status=OK near_dropped=%d far_kept=%d landing_chunks=%d canopy_chunks=%d",
            nearDropped, farKept, RiverJournal.LANDING_CHUNKS, CanopyWalk.STRONGHOLD_CHUNKS);
        out.append(shLine).append("\n");
        update(overall, shLine);

        // 5. Real-biome A -> B -> A world-context lifecycle test + Generate Structures = false
        String lcDigest = checkRealLifecycle(access, source, settings, noise);
        String lcLine = "INTEGRATION_LIFECYCLE status=OK digest=" + lcDigest;
        out.append(lcLine).append("\n");
        update(overall, lcLine);

        out.append("OVERALL_DIGEST ").append(hex(overall.digest())).append("\n");
        return out.toString();
    }

    private static String checkRealLifecycle(RegistryAccess.Frozen access, MultiNoiseBiomeSource source,
                                             Holder<NoiseGeneratorSettings> settings, NoiseBasedChunkGenerator noise) {
        long seedA = 12345L, seedB = -5956141534498808409L;
        String snapA1 = realLoadSnapshot(access, source, settings, noise, seedA, VillageSite.Rules.LEGACY, true);
        String snapB = realLoadSnapshot(access, source, settings, noise, seedB, VillageSite.Rules.TOWNS, false);
        if (!snapB.contains("towns=0,abandoned=0")) {
            throw new AssertionError("Generate Structures=false produced village/abandoned in real biomes: " + snapB);
        }
        String snapA2 = realLoadSnapshot(access, source, settings, noise, seedA, VillageSite.Rules.LEGACY, true);
        if (!snapA1.equals(snapA2)) {
            throw new AssertionError("Real-biome A -> B -> A leaked context!\n  A1=" + snapA1 + "\n  A2=" + snapA2);
        }
        MessageDigest md = sha256();
        update(md, snapA1);
        update(md, snapB);
        return hex(md.digest());
    }

    private static String realLoadSnapshot(RegistryAccess.Frozen access, MultiNoiseBiomeSource source,
                                           Holder<NoiseGeneratorSettings> settings, NoiseBasedChunkGenerator noise,
                                           long seed, VillageSite.Rules rules, boolean generateStructures) {
        var random = RandomState.create(settings.value(), access.lookupOrThrow(Registries.NOISE), seed);
        Worldgen.overworldSeed = seed;
        Worldgen.overworld = noise;
        BasinLayout.useRules(rules);
        BasinLayout.useVillages(generateStructures);
        BasinLayout.useBiomes(seed, Worldgen.biomes(source, random));
        int towns = 0, abandoned = 0;
        StringBuilder sb = new StringBuilder();
        for (int gx = -1; gx <= 1; gx++) {
            for (int gz = -1; gz <= 1; gz++) {
                BasinLayout l = Basin.cell(seed, gx, gz).layout(seed);
                VillageSite v = l.village();
                OldLandingPlan.Result ab = l.abandoned();
                if (v != null) towns++;
                if (ab != null) abandoned++;
                sb.append(gx).append(',').append(gz).append('=')
                    .append(v == null ? "none" : v.size + "@" + v.chunkX + "," + v.chunkZ)
                    .append('/').append(ab == null ? "noab" : ab.landing().x() + "," + ab.landing().z())
                    .append(';');
            }
        }
        return "seed=" + Worldgen.overworldSeed + ",rules=" + BasinLayout.rules().id()
            + ",towns=" + towns + ",abandoned=" + abandoned + "|" + sb;
    }

    private static String canonicalCanopyDigest(CanopyWalk walk) {
        TreeMap<BlockPos, String> sorted = new TreeMap<>(Comparator
            .comparingInt((BlockPos p) -> p.getX()).thenComparingInt(p -> p.getY()).thenComparingInt(p -> p.getZ()));
        List<Long> keys = new ArrayList<>(walk.chunks.keySet());
        Collections.sort(keys);
        for (long key : keys) {
            for (var e : walk.chunks.get(key)) {
                sorted.put(e.getKey(), canonicalState(e.getValue()));
            }
        }
        return hashBlockMap(sorted, walk.entryFloor, walk.lookoutFloor);
    }

    /**
     * Replays a CanopyWalk through the same per-chunk ownership, nearTree, and build-height
     * filters that CanopyWalk.draw uses, writing into isolated per-chunk state maps in both
     * forward and reversed chunk orders and verifying the final per-chunk block maps match.
     */
    private static void verifyCanopyChunkReplay(BasinLayout layout, boolean modern, boolean rooted,
                                                String expectedDigest) throws Exception {
        CanopyWalk forwardWalk = canopyCtor.newInstance(layout, new TreeShape(layout), modern, rooted);
        CanopyWalk reverseWalk = canopyCtor.newInstance(layout, new TreeShape(layout), modern, rooted);

        int minCx = ((int) Math.floor(layout.treeX - 110)) >> 4;
        int maxCx = ((int) Math.floor(layout.treeX + 110)) >> 4;
        int minCz = ((int) Math.floor(layout.treeZ - 110)) >> 4;
        int maxCz = ((int) Math.floor(layout.treeZ + 110)) >> 4;

        List<ChunkPos> grid = new ArrayList<>();
        for (int cx = minCx; cx <= maxCx; cx++) {
            for (int cz = minCz; cz <= maxCz; cz++) {
                grid.add(new ChunkPos(cx, cz));
            }
        }
        // Every chunk key emitted by the plan must pass CanopyWalk.nearTree.
        for (long key : forwardWalk.chunks.keySet()) {
            ChunkPos cp = new ChunkPos(key);
            if (!CanopyWalk.nearTree(layout, cp)) {
                throw new AssertionError("CanopyWalk emitted write outside nearTree: " + cp);
            }
        }

        Map<Long, TreeMap<BlockPos, String>> forwardChunks = replayCanopyChunks(layout, forwardWalk, grid);
        List<ChunkPos> reversedGrid = new ArrayList<>(grid);
        Collections.reverse(reversedGrid);
        Map<Long, TreeMap<BlockPos, String>> reverseChunks = replayCanopyChunks(layout, reverseWalk, reversedGrid);

        if (!forwardChunks.equals(reverseChunks)) {
            throw new AssertionError("Per-chunk CanopyWalk replay differed between forward and reversed chunk orders");
        }
        TreeMap<BlockPos, String> merged = new TreeMap<>(Comparator
            .comparingInt((BlockPos p) -> p.getX()).thenComparingInt(p -> p.getY()).thenComparingInt(p -> p.getZ()));
        for (var chunkBlocks : forwardChunks.values()) {
            for (var e : chunkBlocks.entrySet()) {
                if (merged.put(e.getKey(), e.getValue()) != null) {
                    throw new AssertionError("Two chunks wrote the same CanopyWalk block: " + e.getKey());
                }
            }
        }
        String replayedDigest = hashBlockMap(merged, forwardWalk.entryFloor, forwardWalk.lookoutFloor);
        if (!replayedDigest.equals(expectedDigest)) {
            throw new AssertionError("Replayed per-chunk CanopyWalk digest differed from plan digest");
        }
    }

    private static Map<Long, TreeMap<BlockPos, String>> replayCanopyChunks(BasinLayout layout, CanopyWalk plan,
                                                                           List<ChunkPos> order) {
        Map<Long, TreeMap<BlockPos, String>> perChunk = new TreeMap<>();
        for (ChunkPos chunkPos : order) {
            if (!CanopyWalk.nearTree(layout, chunkPos)) continue;
            var writes = plan.chunks.get(chunkPos.toLong());
            if (writes == null || writes.isEmpty()) continue;
            TreeMap<BlockPos, String> chunkBuf = new TreeMap<>(Comparator
                .comparingInt((BlockPos p) -> p.getX()).thenComparingInt(p -> p.getY()).thenComparingInt(p -> p.getZ()));
            for (var write : writes) {
                BlockPos p = write.getKey();
                if (!new ChunkPos(p).equals(chunkPos)) {
                    throw new AssertionError("Cross-chunk CanopyWalk write " + p + " inside chunk " + chunkPos);
                }
                if (p.getY() < -64 || p.getY() > 319) {
                    throw new AssertionError("CanopyWalk write outside Overworld build height: " + p);
                }
                chunkBuf.put(p, canonicalState(write.getValue()));
            }
            perChunk.put(chunkPos.toLong(), chunkBuf);
        }
        return perChunk;
    }

    private static String hashBlockMap(TreeMap<BlockPos, String> sorted, BlockPos entry, BlockPos lookout) {
        MessageDigest md = sha256();
        update(md, "entry=" + (entry == null ? "null" : entry.getX() + "," + entry.getY() + "," + entry.getZ())
            + "|lookout=" + (lookout == null ? "null" : lookout.getX() + "," + lookout.getY() + "," + lookout.getZ())
            + "|count=" + sorted.size());
        sorted.forEach((p, s) -> update(md, p.getX() + "," + p.getY() + "," + p.getZ() + "=" + s));
        return hex(md.digest());
    }

    private static String canonicalOldLandingDigest(OldLandingPlan.Landing site, boolean derelict) {
        return hashOldLanding(site, derelict, false);
    }

    private static String canonicalOldLandingDigestReversed(OldLandingPlan.Landing site, boolean derelict) {
        return hashOldLanding(site, derelict, true);
    }

    private static String hashOldLanding(OldLandingPlan.Landing site, boolean derelict, boolean reverse) {
        List<ChunkPos> chunks = new ArrayList<>();
        for (int cx = (site.x() - 10) >> 4; cx <= (site.x() + 10) >> 4; cx++) {
            for (int cz = (site.z() - 10) >> 4; cz <= (site.z() + 10) >> 4; cz++) {
                chunks.add(new ChunkPos(cx, cz));
            }
        }
        if (reverse) Collections.reverse(chunks);
        TreeMap<BlockPos, String> sorted = new TreeMap<>(Comparator
            .comparingInt((BlockPos p) -> p.getX()).thenComparingInt(p -> p.getY()).thenComparingInt(p -> p.getZ()));
        for (ChunkPos c : chunks) {
            OldLanding.blocks(c, List.of(), site, derelict, (p, b) -> {
                ResourceLocation id = BuiltInRegistries.BLOCK.getKey(b);
                if (sorted.put(p, id.toString()) != null) {
                    throw new AssertionError("Duplicate OldLanding write at " + p);
                }
            });
        }
        MessageDigest md = sha256();
        sorted.forEach((p, s) -> update(md, p.getX() + "," + p.getY() + "," + p.getZ() + "=" + s));
        return hex(md.digest());
    }

    private static String canonicalBookDigest(OldLandingPlan.Result plan, boolean guide, RegistryAccess access) {
        var stack = RiverJournal.book(plan, guide);
        var content = stack.get(DataComponents.WRITTEN_BOOK_CONTENT);
        var itemName = stack.get(DataComponents.ITEM_NAME);
        String pageJson = Component.Serializer.toJson(content.pages().getFirst().raw(), access);
        String nameJson = Component.Serializer.toJson(itemName, access);
        MessageDigest md = sha256();
        update(md, content.title().raw() + "|" + content.author() + "|" + nameJson + "|" + pageJson);
        return hex(md.digest());
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static String canonicalState(BlockState state) {
        StringBuilder sb = new StringBuilder();
        sb.append(BuiltInRegistries.BLOCK.getKey(state.getBlock()));
        var props = new ArrayList<Property<?>>(state.getProperties());
        if (!props.isEmpty()) {
            props.sort(Comparator.comparing(Property::getName));
            sb.append('[');
            for (int i = 0; i < props.size(); i++) {
                if (i > 0) sb.append(',');
                Property p = props.get(i);
                sb.append(p.getName()).append('=').append(p.getName(state.getValue(p)));
            }
            sb.append(']');
        }
        return sb.toString();
    }

    private static void auditJar(Path jarPath) throws Exception {
        MessageDigest fileMd = sha256();
        fileMd.update(Files.readAllBytes(jarPath));
        String fileSha = hex(fileMd.digest());

        TreeMap<String, String> entries = new TreeMap<>();
        try (ZipFile zf = new ZipFile(jarPath.toFile())) {
            Enumeration<? extends ZipEntry> en = zf.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                if (e.isDirectory()) continue;
                String name = e.getName();
                // Guard against leaked Probe/test/log/save/library/secret files
                String lower = name.toLowerCase(Locale.ROOT);
                if (lower.contains("probe") || lower.startsWith("qa/") || lower.endsWith(".log")
                    || lower.contains("saves/") || lower.endsWith(".jar") || lower.contains(".env")
                    || (lower.contains("secret") && !lower.startsWith("data/yggdrasil/")) || lower.contains("token")) {   // secret rooms are game data
                    throw new AssertionError("Forbidden entry in JAR " + jarPath + ": " + name);
                }
                MessageDigest emd = sha256();
                try (InputStream in = zf.getInputStream(e)) {
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = in.read(buf)) > 0) emd.update(buf, 0, n);
                }
                entries.put(name, hex(emd.digest()));
            }
        }
        MessageDigest treeMd = sha256();
        entries.forEach((k, v) -> update(treeMd, k + "=" + v));
        System.out.printf(Locale.ROOT, "JAR_AUDIT path=%s file_sha256=%s entries=%d canonical_tree_sha256=%s%n",
            jarPath.getFileName(), fileSha, entries.size(), hex(treeMd.digest()));
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static void update(MessageDigest md, String s) {
        md.update(s.getBytes(StandardCharsets.UTF_8));
        md.update((byte) '\n');
    }

    private static String hex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) sb.append(String.format(Locale.ROOT, "%02x", b & 0xff));
        return sb.toString();
    }
}
