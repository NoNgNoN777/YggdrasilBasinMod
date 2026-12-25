package forest.yggdrasil.neoforge;

import com.mojang.serialization.MapCodec;
import forest.yggdrasil.BasinVillagePlacement;
import forest.yggdrasil.BranchKeeper;
import forest.yggdrasil.BranchStructure;
import forest.yggdrasil.SwapBlockProcessor;
import forest.yggdrasil.TreeWood;
import forest.yggdrasil.YggdrasilCommon;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** NeoForge 26.4 common entrypoint (server + client safe; never references client classes). */
@Mod(YggdrasilCommon.MOD_ID)
public final class Yggdrasil {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(YggdrasilCommon.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(YggdrasilCommon.MOD_ID);
    private static final DeferredRegister<MapCodec<? extends StructurePlacement>> PLACEMENTS =
        DeferredRegister.create(Registries.STRUCTURE_PLACEMENT, YggdrasilCommon.MOD_ID);
    private static final DeferredRegister<MapCodec<? extends StructureProcessor>> PROCESSORS =
        DeferredRegister.create(Registries.STRUCTURE_PROCESSOR, YggdrasilCommon.MOD_ID);

    private static final DeferredRegister<StructureType<?>> STRUCTURES =
        DeferredRegister.create(Registries.STRUCTURE_TYPE, YggdrasilCommon.MOD_ID);
    private static final DeferredRegister<StructurePieceType> PIECES =
        DeferredRegister.create(Registries.STRUCTURE_PIECE, YggdrasilCommon.MOD_ID);
    static {
        var branch = STRUCTURES.<StructureType<BranchStructure>>register("fallen_branch", () -> () -> BranchStructure.CODEC);
        var piece = PIECES.register("fallen_branch", BranchStructure.Piece::type);
        YggdrasilCommon.bindBranches(branch, piece);
    }

    private static final DeferredRegister<EntityType<?>> ENTITIES =
        DeferredRegister.create(Registries.ENTITY_TYPE, YggdrasilCommon.MOD_ID);
    private static final DeferredHolder<EntityType<?>, EntityType<BranchKeeper>> KEEPER = ENTITIES.register(
        "branch_keeper", id -> BranchKeeper.builder().build(ResourceKey.create(Registries.ENTITY_TYPE, id)));
    static {
        YggdrasilCommon.bindKeeper(KEEPER);
    }

    public static final DeferredBlock<NeoForgeSunLeaves> LEAVES = BLOCKS.registerBlock("yggdrasil_leaves",
        NeoForgeSunLeaves::new, TreeWood::leavesProperties);
    public static final DeferredBlock<NeoForgeYggdrasilWood.Pillar> STRIPPED_WOOD = BLOCKS.registerBlock("stripped_yggdrasil_wood",
        NeoForgeYggdrasilWood.Pillar::new, TreeWood::woodProperties);
    public static final DeferredBlock<NeoForgeYggdrasilWood.Pillar> WOOD = BLOCKS.registerBlock("yggdrasil_wood",
        NeoForgeYggdrasilWood.Pillar::new, TreeWood::woodProperties);
    public static final DeferredBlock<NeoForgeYggdrasilWood.Planks> PLANKS = BLOCKS.registerBlock("yggdrasil_planks",
        NeoForgeYggdrasilWood.Planks::new, TreeWood::woodProperties);
    public static final DeferredBlock<NeoForgeYggdrasilWood.Stairs> STAIRS = BLOCKS.registerBlock("yggdrasil_stairs",
        props -> new NeoForgeYggdrasilWood.Stairs(PLANKS.get().defaultBlockState(), props), TreeWood::woodProperties);
    public static final net.neoforged.neoforge.registries.DeferredItem<Item> ROOT_KEY =
        ITEMS.registerSimpleItem("root_key");

    private static final java.util.List<DeferredBlock<net.minecraft.world.level.block.Block>> WOOD_SET = new java.util.ArrayList<>();
    static {
        for (TreeWood.Extra extra : TreeWood.WOOD_SET) {
            DeferredBlock<net.minecraft.world.level.block.Block> block = BLOCKS.registerBlock(extra.name(),
                props -> NeoForgeYggdrasilWood.build(extra, props), extra.properties());
            ITEMS.registerItem(extra.name(), props -> extra.item(block.get(), props),
                () -> new Item.Properties().useBlockDescriptionPrefix().cookingFuel(YggdrasilCommon.woodFuel(extra.fuel())));
            WOOD_SET.add(block);
            if (extra.name().equals("yggdrasil_door")) YggdrasilCommon.bindDoor(block);
        }
    }

    static {
        ITEMS.registerSimpleBlockItem(LEAVES);
        ITEMS.registerSimpleBlockItem(WOOD, () -> new Item.Properties().cookingFuel(YggdrasilCommon.WOOD_FUEL));
        ITEMS.registerSimpleBlockItem(STRIPPED_WOOD, () -> new Item.Properties().cookingFuel(YggdrasilCommon.WOOD_FUEL));
        ITEMS.registerSimpleBlockItem(PLANKS, () -> new Item.Properties().cookingFuel(YggdrasilCommon.WOOD_FUEL));
        ITEMS.registerSimpleBlockItem(STAIRS, () -> new Item.Properties().cookingFuel(YggdrasilCommon.WOOD_FUEL));
        PLACEMENTS.register("basin_village", () -> BasinVillagePlacement.CODEC);
        PROCESSORS.register("swap_blocks", () -> SwapBlockProcessor.CODEC);
    }

    public Yggdrasil(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        PLACEMENTS.register(modBus);
        PROCESSORS.register(modBus);
        STRUCTURES.register(modBus);
        PIECES.register(modBus);
        ENTITIES.register(modBus);
        modBus.addListener(Yggdrasil::attributes);
        modBus.addListener(Yggdrasil::creativeTabs);

        YggdrasilCommon.bindLeaves(LEAVES);
        YggdrasilCommon.bindWood(WOOD, STRIPPED_WOOD, PLANKS, STAIRS);
        YggdrasilCommon.bindRootKey(ROOT_KEY);

        NeoForge.EVENT_BUS.addListener(Yggdrasil::levelLoaded);
        NeoForge.EVENT_BUS.addListener(Yggdrasil::levelUnloaded);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, true, Yggdrasil::worldCreated);
        NeoForge.EVENT_BUS.addListener(Yggdrasil::commands);
    }

    private static void attributes(EntityAttributeCreationEvent event) {
        event.put(KEEPER.get(), BranchKeeper.createAttributes().build());
    }

    private static void creativeTabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.BUILDING_BLOCKS) {
            event.accept(WOOD);
            event.accept(STRIPPED_WOOD);
            event.accept(PLANKS);
            event.accept(STAIRS);
            WOOD_SET.forEach(block -> event.accept(block.get()));
        } else if (event.getTabKey() == CreativeModeTabs.NATURAL_BLOCKS) {
            event.accept(LEAVES);
        } else if (event.getTabKey() == CreativeModeTabs.INGREDIENTS) {
            event.accept(ROOT_KEY.get());
        }
    }

    private static void levelLoaded(LevelEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel level) {
            YggdrasilCommon.onLevelLoaded(level);
        }
    }

    private static void levelUnloaded(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            YggdrasilCommon.onLevelUnloaded(level);
        }
    }

    private static void worldCreated(LevelEvent.CreateSpawnPosition event) {
        if (event.getLevel() instanceof ServerLevel level) {
            YggdrasilCommon.onInitialSpawn(level);
        }
    }

    private static void commands(RegisterCommandsEvent event) {
        YggdrasilCommon.registerCommands(event.getDispatcher());
    }
}
