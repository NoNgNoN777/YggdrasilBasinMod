package forest.yggdrasil;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

/**
 * Wood material palette for a world tree and its Canopy Walk (Minecraft 26.4).
 * Worlds created before 1.1 keep vanilla dark oak; worlds created with 1.1+ use fire-resistant Yggdrasil wood.
 * Never stored in a static mutable field — always resolved per ServerLevel and passed explicitly.
 */
public record TreeWood(BlockState bark, BlockState beam, BlockState stripped, BlockState planks, Block stairs) {
    public static final TreeWood DARK_OAK = new TreeWood(
        Blocks.DARK_OAK_WOOD.defaultBlockState(),
        Blocks.DARK_OAK_LOG.defaultBlockState(),
        Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState(),
        Blocks.DARK_OAK_PLANKS.defaultBlockState(),
        Blocks.DARK_OAK_STAIRS
    );

    public static TreeWood yggdrasil() {
        BlockState bark = YggdrasilCommon.wood().defaultBlockState();
        return new TreeWood(
            bark,
            bark,
            YggdrasilCommon.strippedWood().defaultBlockState(),
            YggdrasilCommon.planks().defaultBlockState(),
            YggdrasilCommon.stairs()
        );
    }

    public static TreeWood forLevel(ServerLevel level) {
        return ExpeditionWorldOrigin.heartwood(level) ? yggdrasil() : DARK_OAK;
    }

    /** Properties for all 4 Yggdrasil wood blocks: hardness 3, blast resistance 6, never ignited by lava. */
    public static BlockBehaviour.Properties woodProperties() {
        return BlockBehaviour.Properties.of()
            .mapColor(MapColor.COLOR_BROWN)
            .instrument(NoteBlockInstrument.BASS)
            .strength(3.0F, 6.0F)
            .sound(BlockSoundSets.WOOD);
    }

    /** Properties for Yggdrasil leaves: matches oak leaves except never ignited by lava. */
    public static BlockBehaviour.Properties leavesProperties() {
        return BlockBehaviour.Properties.of()
            .mapColor(MapColor.PLANT)
            .strength(0.2F)
            .randomTicks()
            .sound(BlockSoundSets.GRASS)
            .noOcclusion()
            .isValidSpawn(Blocks::ocelotOrParrot)
            .isSuffocating((state, level, pos) -> false)
            .isViewBlocking((state, level, pos, aabb) -> false)
            .pushReaction(PushReaction.POPPED)
            .isRedstoneConductor((state, level, pos) -> false);
    }
}
