package forest.yggdrasil;

import java.util.List;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;

/**
 * What a mod loader would register, for the offline checks that read the mod's data pack and templates after vanilla's
 * Bootstrap. Call it once Bootstrap has run.
 */
final class QaContent {
    private static boolean registered;

    private QaContent() {}

    static synchronized void register() {
        if (registered) return;
        registered = true;
        for (Registry<?> r : List.of(BuiltInRegistries.BLOCK, BuiltInRegistries.STRUCTURE_PLACEMENT,
                BuiltInRegistries.STRUCTURE_PROCESSOR, BuiltInRegistries.STRUCTURE_TYPE, BuiltInRegistries.STRUCTURE_PIECE))
            ((MappedRegistry<?>) r).unfreeze();
        Block leaves = block("yggdrasil_leaves", new SunLeaves(BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_LEAVES)));
        Block wood = block("yggdrasil_wood", new RotatedPillarBlock(TreeWood.woodProperties()));
        Block stripped = block("stripped_yggdrasil_wood", new RotatedPillarBlock(TreeWood.woodProperties()));
        Block planks = block("yggdrasil_planks", new Block(TreeWood.woodProperties()));
        Block stairs = block("yggdrasil_stairs", new StairBlock(planks.defaultBlockState(), TreeWood.woodProperties()) {});
        for (TreeWood.Extra extra : TreeWood.WOOD_SET) {
            Block made = block(extra.name(), extra.factory().apply(extra.properties().get()));
            if (extra.name().equals("yggdrasil_door")) YggdrasilCommon.bindDoor(() -> made);
        }
        YggdrasilCommon.bindWood(() -> wood, () -> stripped, () -> planks, () -> stairs);
        StructurePlacementType<BasinVillagePlacement> placement = Registry.register(BuiltInRegistries.STRUCTURE_PLACEMENT,
            id("basin_village"), () -> BasinVillagePlacement.CODEC);
        StructureProcessorType<SwapBlockProcessor> processor = Registry.register(BuiltInRegistries.STRUCTURE_PROCESSOR,
            id("swap_blocks"), () -> SwapBlockProcessor.CODEC);
        YggdrasilCommon.bindRegistries(() -> leaves, () -> placement, () -> processor);
        StructureType<BranchStructure> branch = Registry.register(BuiltInRegistries.STRUCTURE_TYPE, id("fallen_branch"),
            () -> BranchStructure.CODEC);
        StructurePieceType piece = Registry.register(BuiltInRegistries.STRUCTURE_PIECE, id("fallen_branch"),
            BranchStructure.Piece.type());
        YggdrasilCommon.bindBranches(() -> branch, () -> piece);
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("yggdrasil", path);
    }

    private static Block block(String path, Block made) {
        return Registry.register(BuiltInRegistries.BLOCK, id(path), made);
    }
}
