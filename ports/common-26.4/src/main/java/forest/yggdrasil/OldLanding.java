package forest.yggdrasil;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.storage.loot.LootTable;

final class OldLanding {
    private static final ResourceKey<LootTable> LOOT = ResourceKey.create(Registries.LOOT_TABLE,
        Identifier.fromNamespaceAndPath("yggdrasil", "chests/rootbank/old_landing"));
    private static final ResourceKey<LootTable> LOOT_KEY = ResourceKey.create(Registries.LOOT_TABLE,
        Identifier.fromNamespaceAndPath("yggdrasil", "chests/rootbank/old_landing_key"));
    private static final ResourceKey<LootTable> RUIN_LOOT = ResourceKey.create(Registries.LOOT_TABLE,
        Identifier.fromNamespaceAndPath("yggdrasil", "chests/rootbank/abandoned_landing"));

    interface Writer { void put(BlockPos pos, Block block); }

    /** derelict: the abandoned landing of a basin without a town; same frame, rotted and open at the back. */
    static void draw(WorldGenLevel level, ChunkPos chunk, List<BoundingBox> rooms, OldLandingPlan.Landing site, boolean derelict) {
        if (site == null) return;
        if (Math.abs(chunk.getMinBlockX()+8-site.x())>18 || Math.abs(chunk.getMinBlockZ()+8-site.z())>18) return;
        if (!RiverJournal.clearOfStrongholds(level.getLevel(),site)) return;
        blocks(chunk, rooms, site, derelict, (pos, block) -> {
            if (block == Blocks.CHEST && level.getBlockState(pos).is(Blocks.CHEST)) return;
            // The warehouse opens towards the water at a = 3; the chest faces that doorway.
            var state = block == Blocks.CHEST
                ? Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, horizontal(-site.ax(), -site.az()))
                : block.defaultBlockState();
            level.setBlock(pos, state, 2);
            if (block == Blocks.CHEST && level.getBlockEntity(pos) instanceof ChestBlockEntity chest) {
                var table = derelict ? RUIN_LOOT : (ExpeditionWorldOrigin.heartwood(level.getLevel()) ? LOOT_KEY : LOOT);
                chest.setLootTable(table, Noise.hash(level.getSeed(), pos.getX(), pos.getZ()));
            }
        });
    }

    private static Direction horizontal(int dx, int dz) {
        if (dx > 0) return Direction.EAST;
        if (dx < 0) return Direction.WEST;
        if (dz > 0) return Direction.SOUTH;
        return Direction.NORTH;
    }

    static void blocks(ChunkPos chunk, List<BoundingBox> rooms, OldLandingPlan.Landing d, Writer writer) {
        blocks(chunk, rooms, d, false, writer);
    }

    /**
     * Generate the same cells in each world chunk regardless of which neighbour was decorated first. A derelict
     * landing decides what has rotted away from the block position alone, so every chunk agrees on it too.
     */
    static void blocks(ChunkPos chunk, List<BoundingBox> rooms, OldLandingPlan.Landing d, boolean derelict, Writer writer) {
        if (derelict) {
            blocks(chunk, rooms, d, false, (pos, block) -> writer.put(pos, rot(d, pos, block)));
            return;
        }
        int endX = d.x()+7*d.ax(), endZ = d.z()+7*d.az();
        int sideX = 2*Math.abs(d.az()), sideZ = 2*Math.abs(d.ax());
        var box = new BoundingBox(Math.min(d.x(),endX)-sideX,d.y()-7,Math.min(d.z(),endZ)-sideZ,
            Math.max(d.x(),endX)+sideX,d.y()+4,Math.max(d.z(),endZ)+sideZ);
        if (!box.intersects(chunk.getMinBlockX(),chunk.getMinBlockZ(),chunk.getMaxBlockX(),chunk.getMaxBlockZ())) return;
        for (var room : rooms) if (room.intersects(box)) return;
        for (int a=0;a<=7;a++) for(int w=-2;w<=2;w++) {
            int x=d.x()+a*d.ax()-w*d.az(), z=d.z()+a*d.az()+w*d.ax();
            if ((x>>4)!=chunk.x() || (z>>4)!=chunk.z()) continue;
            var floor = new BlockPos(x,d.y(),z);
            writer.put(floor,Blocks.DARK_OAK_PLANKS);
            boolean post = Math.abs(w)==2 && (a==0 || a==3 || a==7);
            if (post) for(int h=1;h<=7;h++) writer.put(floor.below(h),Blocks.DARK_OAK_LOG);
            if (a==0 && post) writer.put(floor.above(),Blocks.DARK_OAK_FENCE);
            if (a<3) continue;
            for(int h=1;h<=3;h++) {
                Block block = post ? Blocks.STRIPPED_DARK_OAK_LOG
                    : a==7 || Math.abs(w)==2 && h!=2 ? Blocks.SPRUCE_PLANKS : Blocks.AIR;
                if (a==6 && w==0 && h==1) block=Blocks.CHEST;
                writer.put(floor.above(h),block);
            }
            writer.put(floor.above(4),Blocks.DARK_OAK_SLAB);
        }
    }

    /** What is left of a block of an abandoned landing. The walk from the open back to the chest stays whole. */
    private static Block rot(OldLandingPlan.Landing d, BlockPos pos, Block block) {
        int dx = pos.getX() - d.x(), dz = pos.getZ() - d.z(), a = dx * d.ax() + dz * d.az(), w = dx * d.az() - dz * d.ax();
        int h = pos.getY() - d.y();
        long roll = Noise.hash(0x52554E45L + h, pos.getX(), pos.getZ()) & 15;
        if (a == 7 && w == 0 && (h == 1 || h == 2)) return Blocks.AIR;                         // the way in from the bank
        if (block == Blocks.DARK_OAK_SLAB) return roll < 7 ? Blocks.AIR : block;             // half the roof gone
        if (block == Blocks.SPRUCE_PLANKS) return roll < 5 ? Blocks.AIR : roll < 8 ? Blocks.MOSSY_COBBLESTONE : block;
        if (block == Blocks.DARK_OAK_PLANKS && h == 0 && Math.abs(w) == 2 && a < 3) return roll < 6 ? Blocks.AIR : block;
        if (block == Blocks.DARK_OAK_FENCE) return Blocks.AIR;
        if (block == Blocks.AIR && h == 1 && Math.abs(w) == 1 && a >= 4 && roll < 6) return Blocks.MOSS_CARPET;
        if (block == Blocks.AIR && h == 3 && Math.abs(w) == 1 && (a == 4 || a == 6) && roll < 8) return Blocks.COBWEB;
        return block;
    }
}
