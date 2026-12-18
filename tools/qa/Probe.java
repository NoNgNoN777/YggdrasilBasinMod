package qa;

import forest.yggdrasil.Basin;
import forest.yggdrasil.BasinLayout;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * In-game check for Yggdrasil Basin 0.9.4. Creates a fresh world, generates the chunks that matter around two basins
 * (the one nearest spawn and the most sea-facing one nearby), prints BASIN_QA lines, waits ten seconds of ticks so
 * water can move, checks again and quits. Seed: -Dbasin.seed (default 12345).
 */
@Mod("basinprobe")
public class Probe {
    static final long SEED = Long.getLong("basin.seed", 12345L);
    boolean started;
    BlockPos lightSample;
    int phase, wait;
    final List<BasinLayout> basins = new ArrayList<>();
    final Map<BasinLayout, Set<ChunkPos>> forced = new HashMap<>();

    public Probe() {
        NeoForge.EVENT_BUS.addListener(this::client);
        NeoForge.EVENT_BUS.addListener(this::server);
    }

    void client(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (!started && mc.screen instanceof TitleScreen && mc.getOverlay() == null) {
            started = true;
            mc.createWorldOpenFlows().createFreshLevel("BasinQA-" + SEED + "-" + System.currentTimeMillis() % 100000,
                new LevelSettings("BasinQA", GameType.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT),
                new WorldOptions(SEED, true, false), WorldPresets::createNormalWorldDimensions, mc.screen);
        }
    }

    void server(ServerTickEvent.Post event) {
        if (event.getServer().getPlayerCount() == 0) return;
        ServerLevel level = event.getServer().overworld();
        if (phase == 0) {
            phase = 1;
            // Sideways light can reach 14; only a direct vertical sky column reaches 15.
            lightSample = level.getSharedSpawnPos().atY(286);
            var leaves = level.registryAccess().registryOrThrow(Registries.BLOCK).get(
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("yggdrasil", "yggdrasil_leaves"))
                .defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true);
            for (int i = 1; i <= 24; i++) {
                level.setBlockAndUpdate(lightSample.above(i), leaves);
                level.setBlockAndUpdate(lightSample.east(3).above(i), Blocks.GLASS.defaultBlockState());
                level.setBlockAndUpdate(lightSample.east(6).above(i), Blocks.OAK_LEAVES.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true));
            }
            long seed = level.getSeed();
            basins.add(Basin.nearest(seed, 0, 0).layout(seed));
            BasinLayout sea = oceanic(level);
            if (sea != null && sea != basins.get(0)) basins.add(sea);
            for (BasinLayout b : basins) survey(level, b, "gen");
            wait = 200;
        } else if (phase == 1 && --wait <= 0) {
            phase = 2;
            int leaves = level.getBrightness(LightLayer.SKY, lightSample);
            int glass = level.getBrightness(LightLayer.SKY, lightSample.east(3));
            int oak = level.getBrightness(LightLayer.SKY, lightSample.east(6));
            System.out.printf("BASIN_QA skylight under 24 layers: yggdrasil=%d glass=%d oak=%d pass=%s%n",
                leaves, glass, oak, leaves == 15 && glass == 15 && oak < leaves);
            for (BasinLayout b : basins) settle(level, b);
            System.out.println("BASIN_QA done");
            Minecraft.getInstance().execute(() -> Minecraft.getInstance().stop());
        }
    }

    /** Basin among nearby cells whose zone samples hit the most ocean biome in the vanilla biome source. */
    BasinLayout oceanic(ServerLevel level) {
        long seed = level.getSeed();
        var source = level.getChunkSource().getGenerator().getBiomeSource();
        var sampler = level.getChunkSource().randomState().sampler();
        BasinLayout best = null;
        int bestHits = 0;
        for (int gx = -4; gx <= 4; gx++) for (int gz = -4; gz <= 4; gz++) {
            Basin basin = Basin.at(seed, gx * Basin.CELL, gz * Basin.CELL);
            int hits = 0;
            for (int a = 0; a < 16; a++) for (int r = 0; r <= 1200; r += 300) {
                int x = basin.x() + (int) (Math.cos(a * Math.PI / 8) * r), z = basin.z() + (int) (Math.sin(a * Math.PI / 8) * r);
                if (source.getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(60), QuartPos.fromBlock(z), sampler).is(BiomeTags.IS_OCEAN)) hits++;
            }
            if (hits > bestHits) { bestHits = hits; best = basin.layout(seed); }
        }
        System.out.println("BASIN_QA oceanic pick hits=" + bestHits + "/80");
        return best;
    }

    void survey(ServerLevel level, BasinLayout b, String tag) {
        long t0 = System.nanoTime();
        int sea = level.getSeaLevel();
        String id = b.typeName() + " @" + b.basin.x() + "," + b.basin.z();
        Set<ChunkPos> chunks = new LinkedHashSet<>(), treeChunks = new LinkedHashSet<>(), keep = new LinkedHashSet<>();
        int tx = (int) Math.floor(b.treeX), tz = (int) Math.floor(b.treeZ);
        for (int x = tx - 64; x <= tx + 64; x += 16) for (int z = tz - 64; z <= tz + 64; z += 16) treeChunks.add(new ChunkPos(x >> 4, z >> 4));
        for (double[] wf : b.waterfallPoints())
            for (int dx = -24; dx <= 24; dx += 16) for (int dz = -24; dz <= 24; dz += 16) keep.add(new ChunkPos(((int) wf[0] + dx) >> 4, ((int) wf[1] + dz) >> 4));
        for (double[] p : b.creekSamples(24)) keep.add(new ChunkPos((int) Math.floor(p[0]) >> 4, (int) Math.floor(p[1]) >> 4));
        chunks.addAll(treeChunks);
        chunks.addAll(keep);
        for (int a = 0; a < 24; a++) {
            double[] e = b.edgeFromTree(a * Math.PI / 12);
            for (int dx = -16; dx <= 16; dx += 16) for (int dz = -16; dz <= 16; dz += 16) chunks.add(new ChunkPos(((int) e[0] + dx) >> 4, ((int) e[1] + dz) >> 4));
        }
        chunks.add(new ChunkPos((int) Math.floor(b.viewX) >> 4, (int) Math.floor(b.viewZ) >> 4));
        for (ChunkPos c : keep) level.setChunkForced(c.x, c.z, true);
        forced.put(b, keep);
        Map<ChunkPos, LevelChunk> loaded = new HashMap<>();
        for (ChunkPos c : chunks) loaded.put(c, level.getChunk(c.x, c.z));
        long t1 = System.nanoTime();

        // Leaks: water the layout did not place, touching air beside or below it.
        List<String> leakAt = new ArrayList<>();
        int leaks = leakScan(level, b, loaded.values(), sea, leakAt);

        // Tree: trunk radius at eye height and Shroomlight count near the ground.
        int r = 0;
        while (r < 80 && isWood(level.getBlockState(new BlockPos(tx + r, b.treeBaseY + 20, tz)))) r++;
        int glow = 0;
        for (ChunkPos c : treeChunks) {
            LevelChunk ch = loaded.get(c);
            for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) for (int y = b.treeBaseY - 4; y < b.treeBaseY + 80; y++)
                if (ch.getBlockState(new BlockPos(c.getMinBlockX() + x, y, c.getMinBlockZ() + z)).is(Blocks.SHROOMLIGHT)) glow++;
        }
        BlockState high = level.getBlockState(new BlockPos(tx, 250, tz)), tip = level.getBlockState(new BlockPos(tx, 316, tz));
        int lightSum = 0, lightN = 0, dark = 0;
        for (double[] p : b.walkSamples(TreeShapeReach.NEAR, TreeShapeReach.FAR)) {
            BlockPos at = surface(level, (int) Math.floor(p[0]), (int) Math.floor(p[1]), b);
            if (at == null) continue;
            int light = level.getBrightness(LightLayer.BLOCK, at.above());
            lightSum += light; lightN++;
            if (light == 0) dark++;
        }

        // Water features.
        int creekOk = 0, creekN = 0;
        for (double[] p : b.creekSamples(24)) {
            int x = (int) Math.floor(p[0]), z = (int) Math.floor(p[1]);
            creekN++;
            boolean wet = level.getFluidState(new BlockPos(x, b.waterY, z)).is(FluidTags.WATER);
            boolean flush = !level.getFluidState(new BlockPos(x, b.waterY + 1, z)).is(FluidTags.WATER);
            if (wet && flush) creekOk++;
        }
        int[] fall = waterfall(level, b, sea);

        // Ground cover on open floor, small-tree logs, structures, biome.
        int floorN = 0, covered = 0, logs = 0;
        Set<String> structures = new TreeSet<>();
        var registry = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        for (LevelChunk ch : loaded.values()) {
            ChunkPos c = ch.getPos();
            for (int x = 0; x < 16; x += 2) for (int z = 0; z < 16; z += 2) {
                int wx = c.getMinBlockX() + x, wz = c.getMinBlockZ() + z;
                if (!b.inZone(wx, wz)) continue;
                for (int y = b.waterY; y < b.waterY + 40; y++)
                    if (ch.getBlockState(new BlockPos(wx, y, wz)).is(BlockTags.LOGS)
                        && !ch.getBlockState(new BlockPos(wx, y, wz)).is(Blocks.DARK_OAK_WOOD)
                        && !ch.getBlockState(new BlockPos(wx, y, wz)).is(YggdrasilCommon.WOOD_TAG)) logs++;
                if (!b.onFloor(wx + .5, wz + .5)) continue;
                BlockPos at = surface(level, wx, wz, b);
                if (at == null) continue;
                floorN++;
                BlockState above = ch.getBlockState(at.above());
                if (!above.isAir() && !above.isSolid()) covered++;
            }
            ch.getAllReferences().keySet().forEach(s -> {
                var key = registry.getKey(s);
                ChunkPos p = ch.getPos();
                if (b.inZone(p.getMiddleBlockX(), p.getMiddleBlockZ())) structures.add(String.valueOf(key));
            });
        }
        BlockPos view = new BlockPos((int) Math.floor(b.viewX), b.viewY, (int) Math.floor(b.viewZ));
        boolean viewOk = level.getBlockState(view.below()).isSolid() && !level.getBlockState(view).isSolid() && !level.getBlockState(view.above()).isSolid();
        String biome = level.getBiome(view).unwrapKey().map(k -> k.location().toString()).orElse("?");

        System.out.printf(Locale.ROOT, "BASIN_QA %s %s chunks=%d gen=%.1fs tree=(%d,%d) base=%d trunkR=%d (plan %.1f) at250=%s top316=%s shroom=%d walkLight=%.1f dark=%d of %d walkway samples found%n",
            tag, id, loaded.size(), (t1 - t0) / 1e9, tx, tz, b.treeBaseY, r, BasinLayout.trunkRadius(), name(high), name(tip), glow,
            lightN == 0 ? 0 : (double) lightSum / lightN, dark, lightN);
        System.out.printf(Locale.ROOT, "BASIN_QA %s %s waterY=%d creek=%d/%d springs=%d sheet=%d/%d leaks=%d %s%n",
            tag, id, b.waterY, creekOk, creekN, fall[0], fall[1], fall[2], leaks, leakAt);
        System.out.println("BASIN_QA " + tag + " " + id + " falls " + waterfallEach(level, b, sea));
        System.out.println("BASIN_QA " + tag + " " + id + " " + ridge(level, b, sea));
        System.out.printf(Locale.ROOT, "BASIN_QA %s %s floorCover=%d/%d (%.0f%%) smallLogs=%d structures=%s view=%s viewOk=%s biome=%s%n",
            tag, id, covered, floorN, floorN == 0 ? 0 : 100.0 * covered / floorN, logs, structures,
            String.format(Locale.ROOT, "%.1f %d %.1f %.0f %.0f", b.viewX, b.viewY, b.viewZ, b.viewYaw, b.viewPitch), viewOk, biome);
    }

    /** After ten seconds of ticking: the waterfall still falls and nothing new has run out of the cliffs. */
    void settle(ServerLevel level, BasinLayout b) {
        int sea = level.getSeaLevel();
        List<LevelChunk> chunks = new ArrayList<>();
        for (ChunkPos c : forced.get(b)) chunks.add(level.getChunk(c.x, c.z));
        List<String> at = new ArrayList<>();
        int leaks = leakScan(level, b, chunks, sea, at);
        int[] fall = waterfall(level, b, sea);
        int spill = 0;
        for (double[] wf : b.waterfallPoints()) for (int dx = -14; dx <= 14; dx++) for (int dz = -14; dz <= 14; dz++) {
            int x = (int) wf[0] + dx, z = (int) wf[1] + dz;
            for (int y = b.waterY + 1; y <= b.waterY + 3; y++)
                if (level.getFluidState(new BlockPos(x, y, z)).is(FluidTags.WATER) && !b.expectsWater(x, y, z, sea)) spill++;
        }
        System.out.printf(Locale.ROOT, "BASIN_QA ticked %s @%d,%d springs=%d sheet=%d/%d poolSpill=%d leaks=%d %s%n",
            b.typeName(), b.basin.x(), b.basin.z(), fall[0], fall[1], fall[2], spill, leaks, at);
        System.out.println("BASIN_QA ticked falls " + waterfallEach(level, b, sea));
        for (ChunkPos c : forced.get(b)) level.setChunkForced(c.x, c.z, false);
    }

    int leakScan(ServerLevel level, BasinLayout b, Collection<LevelChunk> chunks, int sea, List<String> at) {
        int leaks = 0;
        var pos = new BlockPos.MutableBlockPos();
        for (LevelChunk ch : chunks) {
            ChunkPos c = ch.getPos();
            for (int x = c.getMinBlockX(); x < c.getMinBlockX() + 16; x++) for (int z = c.getMinBlockZ(); z < c.getMinBlockZ() + 16; z++) {
                if (!b.inZone(x, z)) continue;
                for (int y = b.waterY - 4; y < 170; y++) {
                    if (!ch.getFluidState(pos.set(x, y, z)).is(FluidTags.WATER) || b.expectsWater(x, y, z, sea)) continue;
                    boolean open = level.getBlockState(pos.set(x, y - 1, z)).isAir();
                    for (Direction d : Direction.Plane.HORIZONTAL) open |= level.getBlockState(pos.set(x + d.getStepX(), y, z + d.getStepZ())).isAir();
                    if (open) {
                        leaks++;
                        if (at.size() < 6) at.add(x + "," + y + "," + z);
                    }
                }
            }
        }
        return leaks;
    }

    /** Over every waterfall: {spring sources present, falling water cells, sheet columns}. */
    int[] waterfall(ServerLevel level, BasinLayout b, int sea) {
        int springs = 0, falling = 0, columns = 0;
        for (double[] wf : b.waterfallPoints()) for (int dx = -reach(wf); dx <= reach(wf); dx++) for (int dz = -reach(wf); dz <= reach(wf); dz++) {
            int x = (int) Math.floor(wf[0]) + dx, z = (int) Math.floor(wf[1]) + dz, spring = b.springY(x, z, sea);
            boolean source = b.waterfallKind(x, z) == 1;
            boolean sheet = b.waterfallKind(x, z) == 2;
            if (source && level.getFluidState(new BlockPos(x, spring, z)).isSource()) springs++;
            if (sheet) {
                columns++;
                if (level.getFluidState(new BlockPos(x, (spring + b.waterY) / 2, z)).is(FluidTags.WATER)) falling++;
            }
        }
        return new int[] {springs, falling, columns};
    }

    /** Lowest standing spot: first solid, non-leaf block with two free blocks above, from just under the water up. */
    static BlockPos surface(ServerLevel level, int x, int z, BasinLayout b) {
        for (int y = b.waterY - 2; y <= b.waterY + 40; y++) {
            BlockState s = level.getBlockState(new BlockPos(x, y, z));
            if (!s.isSolid() || s.is(BlockTags.LEAVES)) continue;
            BlockPos ground = new BlockPos(x, y, z);
            BlockState feet = level.getBlockState(ground.above());
            BlockState head = level.getBlockState(ground.above(2));
            if (feet.getFluidState().isEmpty() && head.getFluidState().isEmpty()
                && feet.getCollisionShape(level, ground.above()).isEmpty()
                && head.getCollisionShape(level, ground.above(2)).isEmpty()) return ground;
        }
        return null;
    }

    /** One line per waterfall: where it is, whether its springs and falling sheet are there. */
    List<String> waterfallEach(ServerLevel level, BasinLayout b, int sea) {
        List<String> out = new ArrayList<>();
        int n = 0;
        for (double[] wf : b.waterfallPoints()) {
            int springs = 0, falling = 0, columns = 0;
            for (int dx = -reach(wf); dx <= reach(wf); dx++) for (int dz = -reach(wf); dz <= reach(wf); dz++) {
                int x = (int) Math.floor(wf[0]) + dx, z = (int) Math.floor(wf[1]) + dz, spring = b.springY(x, z, sea);
                boolean source = b.waterfallKind(x, z) == 1;
                boolean sheet = b.waterfallKind(x, z) == 2;
                if (source && level.getFluidState(new BlockPos(x, spring, z)).isSource()) springs++;
                if (sheet) { columns++; if (level.getFluidState(new BlockPos(x, (spring + b.waterY) / 2, z)).is(FluidTags.WATER)) falling++; }
            }
            out.add(String.format(Locale.ROOT, "#%d%s@%d,%d springs=%d sheet=%d/%d%s", n++, wf[5] > 0 ? "sea" : "", (int) wf[0], (int) wf[1], springs, falling, columns,
                springs == 0 || columns == 0 || falling < columns ? " BROKEN" : ""));
        }
        return out;
    }

    /** Scan radius round a waterfall point: the sea fall is wider. */
    static int reach(double[] wf) {
        return (int) Math.ceil(wf[4]) + 3;
    }

    /** Ground just outside the rim at 24 points round the tree, against the planned ridge. */
    String ridge(ServerLevel level, BasinLayout b, int sea) {
        int n = 0, ok = 0, hollow = 0, min = Integer.MAX_VALUE, max = Integer.MIN_VALUE;
        for (int a = 0; a < 24; a++) {
            double[] e = b.edgeFromTree(a * Math.PI / 12);
            double dx = e[0] - b.treeX, dz = e[1] - b.treeZ, l = Math.hypot(dx, dz);
            int x = (int) Math.floor(e[0] + dx / l * 3), z = (int) Math.floor(e[1] + dz / l * 3);
            if (!level.hasChunk(x >> 4, z >> 4)) continue;
            int y = level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z) - 1;
            for (int h = y - 1; h >= y - 30; h--) if (level.getBlockState(new BlockPos(x, h, z)).isAir()) hollow++;
            n++;
            min = Math.min(min, y);
            max = Math.max(max, y);
            if (y >= sea + 3) ok++;
        }
        return String.format(Locale.ROOT, "ridge outside rim: %d points, Y %d..%d, %d at or above sea+3, air within 30 below the surface=%d (should be about 0; natural caves can add some); seaFall=%s logs=%d", n, min, max, ok, hollow, b.hasSeaFall(), b.logCount());
    }

    static boolean isWood(BlockState s) {
        return s.is(Blocks.DARK_OAK_WOOD) || s.is(YggdrasilCommon.WOOD_TAG) || s.is(Blocks.SHROOMLIGHT) || s.is(Blocks.GLOWSTONE);
    }

    static String name(BlockState s) {
        return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
    }

    /** Walkway stretch that runs under the gate roots. */
    static final class TreeShapeReach {
        static final double NEAR = BasinLayout.trunkRadius() + 6, FAR = BasinLayout.trunkRadius() * 3;
    }
}
