package forest.yggdrasil;

import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DoubleHighBlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.PressurePlateBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.block.state.properties.WoodType;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

/**
 * Wood material palette for a world tree and its Canopy Walk.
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
            .sound(SoundType.WOOD);
    }

    /** One block of the 1.3 wood set: how to build it, whether fire catches it (as in vanilla) and its furnace time. */
    public record Extra(String name, Function<BlockBehaviour.Properties, Block> factory,
            Supplier<BlockBehaviour.Properties> properties, boolean burns, int fuel) {
        /**
         * The item that places this block. A door needs the item vanilla doors have, which clears the space for the upper
         * half first: with a plain block item a door put on tall grass is used up and nothing is left standing.
         */
        public BlockItem item(Block block, Item.Properties properties) {
            return block instanceof DoorBlock ? new DoubleHighBlockItem(block, properties) : new BlockItem(block, properties);
        }
    }

    /** The seven blocks every loader registers, in creative-tab order. Textures and shapes are vanilla dark oak's. */
    public static final List<Extra> WOOD_SET = List.of(
        new Extra("yggdrasil_slab", SlabBlock::new, TreeWood::woodProperties, true, 300),
        new Extra("yggdrasil_fence", FenceBlock::new, TreeWood::woodProperties, true, 600),
        new Extra("yggdrasil_fence_gate", p -> new FenceGateBlock(WoodType.DARK_OAK, p), TreeWood::woodProperties, true, 600),
        new Extra("yggdrasil_door", p -> new DoorBlock(BlockSetType.DARK_OAK, p) {}, TreeWood::doorProperties, false, 400),
        new Extra("yggdrasil_trapdoor", p -> new TrapDoorBlock(BlockSetType.DARK_OAK, p) {},
            TreeWood::trapdoorProperties, false, 600),
        new Extra("yggdrasil_button", p -> new ButtonBlock(BlockSetType.DARK_OAK, 30, p) {},
            TreeWood::buttonProperties, false, 200),
        new Extra("yggdrasil_pressure_plate", p -> new PressurePlateBlock(BlockSetType.DARK_OAK, p) {},
            TreeWood::plateProperties, false, 600));

    public static BlockBehaviour.Properties doorProperties() {
        return woodProperties().noOcclusion().pushReaction(PushReaction.DESTROY);
    }

    public static BlockBehaviour.Properties trapdoorProperties() {
        return woodProperties().noOcclusion().isValidSpawn((state, level, pos, type) -> false);
    }

    public static BlockBehaviour.Properties buttonProperties() {
        return BlockBehaviour.Properties.of().noCollission().strength(0.5F).pushReaction(PushReaction.DESTROY);
    }

    public static BlockBehaviour.Properties plateProperties() {
        return BlockBehaviour.Properties.of()
            .mapColor(MapColor.COLOR_BROWN)
            .forceSolidOn()
            .instrument(NoteBlockInstrument.BASS)
            .noCollission()
            .strength(0.5F)
            .pushReaction(PushReaction.DESTROY);
    }

    /** Properties for Yggdrasil leaves: matches oak leaves except never ignited by lava. */
    public static BlockBehaviour.Properties leavesProperties() {
        return BlockBehaviour.Properties.of()
            .mapColor(MapColor.PLANT)
            .strength(0.2F)
            .randomTicks()
            .sound(SoundType.GRASS)
            .noOcclusion()
            .isValidSpawn(Blocks::ocelotOrParrot)
            .isSuffocating((state, level, pos) -> false)
            .isViewBlocking((state, level, pos) -> false)
            .pushReaction(PushReaction.DESTROY)
            .isRedstoneConductor((state, level, pos) -> false);
    }
}
