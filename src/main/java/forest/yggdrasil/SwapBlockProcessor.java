package forest.yggdrasil;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/**
 * Changes one block kind into another and keeps every property the two share (log axis, stair facing and shape, leaf
 * persistence, wall connections). Vanilla rule processors write a fixed state, which would turn logs and stairs.
 */
public final class SwapBlockProcessor extends StructureProcessor {
    record Swap(Block from, Block to, float chance) {
        static final Codec<Swap> CODEC = RecordCodecBuilder.create(i -> i.group(
            BuiltInRegistries.BLOCK.byNameCodec().fieldOf("from").forGetter(Swap::from),
            BuiltInRegistries.BLOCK.byNameCodec().fieldOf("to").forGetter(Swap::to),
            Codec.floatRange(0, 1).fieldOf("chance").forGetter(Swap::chance)).apply(i, Swap::new));
    }

    public static final MapCodec<SwapBlockProcessor> CODEC = Swap.CODEC.listOf().fieldOf("swaps")
        .xmap(SwapBlockProcessor::new, p -> p.swaps);

    private final List<Swap> swaps;

    SwapBlockProcessor(List<Swap> swaps) {
        this.swaps = swaps;
    }

    @Override
    public StructureTemplate.StructureBlockInfo processBlock(LevelReader level, BlockPos offset, BlockPos pos,
            StructureTemplate.StructureBlockInfo original, StructureTemplate.StructureBlockInfo placed, StructurePlaceSettings settings) {
        BlockState state = placed.state();
        for (Swap swap : swaps) {
            if (!state.is(swap.from())) continue;
            // Salted: the vanilla mossify rules roll the unsalted position seed, and these chances stack on top of them.
            if (swap.chance() < 1 && RandomSource.create(Mth.getSeed(placed.pos()) ^ 0x524F4F5442414E4BL).nextFloat() >= swap.chance())
                return placed;
            BlockState out = swap.to().defaultBlockState();
            for (Property<?> property : state.getProperties()) out = copy(state, out, property);
            return new StructureTemplate.StructureBlockInfo(placed.pos(), out, placed.nbt());
        }
        return placed;
    }

    private static <T extends Comparable<T>> BlockState copy(BlockState from, BlockState to, Property<T> property) {
        return to.hasProperty(property) ? to.setValue(property, from.getValue(property)) : to;
    }

    @Override
    protected StructureProcessorType<?> getType() {
        return YggdrasilCommon.swapBlocks();
    }
}
