package forest.yggdrasil;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.Heightmap;

/** Places the basin's tree skeleton into one chunk. Every chunk clips the same skeleton to its own bounds. */
final class WorldTree {
    private static final BlockState BARK = Blocks.DARK_OAK_WOOD.defaultBlockState();
    private static final BlockState GLOW = Blocks.SHROOMLIGHT.defaultBlockState();
    private static final BlockState BEAD = Blocks.GLOWSTONE.defaultBlockState();
    private static final BlockState GREEN = YggdrasilCommon.leaves().defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);

    private WorldTree() {}

    static void draw(WorldGenLevel region, ChunkAccess chunk, TreeShape tree, List<BoundingBox> keepOut) {
        draw(region, chunk, tree, keepOut, TreeWood.DARK_OAK);
    }

    static void draw(WorldGenLevel region, ChunkAccess chunk, TreeShape tree, List<BoundingBox> keepOut, TreeWood wood) {
        BlockState bark = wood.bark();
        int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ(), x1 = x0 + 15, z1 = z0 + 15;
        if (x1 < tree.minX || x0 > tree.maxX || z1 < tree.minZ || z0 > tree.maxZ) return;
        int minY = chunk.getMinBuildHeight(), maxY = chunk.getMaxBuildHeight() - 1;
        var pos = new BlockPos.MutableBlockPos();
        // Flush ground lights first; roots drawn afterwards simply cover the ones they land on.
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
            if (!tree.groundLight(x, z)) continue;
            int y = chunk.getHeight(Heightmap.Types.OCEAN_FLOOR, x & 15, z & 15);
            BlockState top = chunk.getBlockState(pos.set(x, y, z));
            if (!chunk.getBlockState(pos.set(x, y + 1, z)).getFluidState().isEmpty()) continue;
            if (top.is(BlockTags.DIRT) || top.is(Blocks.DIRT_PATH)) chunk.setBlockState(pos.set(x, y, z), GLOW, false);
        }
        for (TreeShape.Crown c : tree.crowns) {
            int w = (int) Math.ceil(c.w());
            int ax = Math.max(x0, (int) Math.floor(c.x()) - w), bx = Math.min(x1, (int) Math.floor(c.x()) + w);
            int az = Math.max(z0, (int) Math.floor(c.z()) - w), bz = Math.min(z1, (int) Math.floor(c.z()) + w);
            for (int x = ax; x <= bx; x++) for (int z = az; z <= bz; z++) {
                double norm = (sq(x + .5 - c.x()) + sq(z + .5 - c.z())) / sq(c.w());
                double rough = .08 * Math.sin(x * .47) * Math.cos(z * .37);
                if (norm > 1 + rough) continue;
                double h = c.h() * Math.sqrt(Math.max(0, 1 + rough - norm));
                for (int y = (int) Math.ceil(c.y() - h); y <= Math.min(maxY, c.y() + h); y++)
                    chunk.setBlockState(pos.set(x, y, z), GREEN, false);
            }
        }
        for (TreeShape.Limb l : tree.limbs) {
            if (l.maxX() < x0 || l.minX() > x1 || l.maxZ() < z0 || l.minZ() > z1) continue;
            int ax = Math.max(x0, l.minX()), bx = Math.min(x1, l.maxX());
            int az = Math.max(z0, l.minZ()), bz = Math.min(z1, l.maxZ());
            int ay = Math.max(minY, l.minY()), by = Math.min(maxY, l.maxY());
            for (int x = ax; x <= bx; x++) for (int z = az; z <= bz; z++) for (int y = ay; y <= by; y++) {
                double px = x + .5 - l.ax(), py = y + .5 - l.ay(), pz = z + .5 - l.az();
                double t = l.projection(px, py, pz);
                double ox = px - t * l.vx(), oy = py - t * l.vy(), oz = pz - t * l.vz();
                double d2 = ox * ox + oy * oy + oz * oz, r = l.radius(t);
                if (d2 > r * r || inside(keepOut, x, y, z)) continue;
                boolean shell = d2 >= sq(Math.max(0, r - 1.1));
                int light = shell ? tree.light(l, x, y, z, oy / Math.sqrt(Math.max(d2, 1e-6)), ox, oz) : TreeShape.NO_GLOW;
                BlockState state = light == TreeShape.SHROOM ? GLOW : light == TreeShape.GLOWSTONE ? BEAD : bark;
                chunk.setBlockState(pos.set(x, y, z), state, false);
            }
        }
        // Root veins, drawn over the finished bark so intersecting roots cannot erase them. Only bark that shows (next
        // to air or water) lights up; where a root runs under the ground it stays plain wood.
        for (var voxel : tree.rootLights().inChunk(x0 >> 4, z0 >> 4)) {
            if (!chunk.getBlockState(pos.set(voxel.x(), voxel.y(), voxel.z())).equals(bark)) continue;
            if (!open(region, pos, voxel.x(), voxel.y(), voxel.z())) continue;
            chunk.setBlockState(pos.set(voxel.x(), voxel.y(), voxel.z()), GLOW, false);
        }
    }

    private static boolean inside(List<BoundingBox> boxes, int x, int y, int z) {
        for (BoundingBox b : boxes)
            if (x >= b.minX() && x <= b.maxX() && y >= b.minY() && y <= b.maxY() && z >= b.minZ() && z <= b.maxZ()) return true;
        return false;
    }

    private static final int[][] FACES = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};

    /** Whether a face of (x,y,z) touches air or water. Reads neighbour chunks through the region (radius 1). */
    private static boolean open(WorldGenLevel region, BlockPos.MutableBlockPos pos, int x, int y, int z) {
        for (int[] d : FACES) {
            BlockState s = region.getBlockState(pos.set(x + d[0], y + d[1], z + d[2]));
            if (s.isAir() || !s.getFluidState().isEmpty()) return true;
        }
        return false;
    }

    private static double sq(double n) {
        return n * n;
    }
}
