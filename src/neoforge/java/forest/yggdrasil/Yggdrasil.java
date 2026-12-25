package forest.yggdrasil;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.village.VillagerTradesEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** NeoForge 1.21.1 loader adapter. All worldgen/planner logic lives in loader-neutral src/main/java. */
@Mod(YggdrasilCommon.MOD_ID)
public final class Yggdrasil {
    /** Mod version; generated from gradle.properties (single source of truth with META-INF/neoforge.mods.toml). */
    static final String VERSION = YggdrasilCommon.VERSION;

    static final DeferredRegister.Blocks BLOCKS =
        DeferredRegister.createBlocks(YggdrasilCommon.MOD_ID);
    static final DeferredBlock<NeoForgeSunLeaves> LEAVES = BLOCKS.registerBlock(
        "yggdrasil_leaves", NeoForgeSunLeaves::new, TreeWood.leavesProperties());
    static final DeferredBlock<NeoForgeYggdrasilWood.Pillar> STRIPPED_WOOD = BLOCKS.register(
        "stripped_yggdrasil_wood", () -> new NeoForgeYggdrasilWood.Pillar(TreeWood.woodProperties(), null));
    static final DeferredBlock<NeoForgeYggdrasilWood.Pillar> WOOD = BLOCKS.register(
        "yggdrasil_wood", () -> new NeoForgeYggdrasilWood.Pillar(TreeWood.woodProperties(), STRIPPED_WOOD));
    static final DeferredBlock<NeoForgeYggdrasilWood.Planks> PLANKS = BLOCKS.register(
        "yggdrasil_planks", () -> new NeoForgeYggdrasilWood.Planks(TreeWood.woodProperties()));
    static final DeferredBlock<NeoForgeYggdrasilWood.Stairs> STAIRS = BLOCKS.register(
        "yggdrasil_stairs", () -> new NeoForgeYggdrasilWood.Stairs(PLANKS.get().defaultBlockState(), TreeWood.woodProperties()));
    private static final DeferredRegister.Items ITEMS =
        DeferredRegister.createItems(YggdrasilCommon.MOD_ID);
    static final DeferredHolder<net.minecraft.world.item.Item, net.minecraft.world.item.Item> ROOT_KEY =
        ITEMS.registerSimpleItem("root_key");
    static {
        ITEMS.registerSimpleBlockItem(LEAVES);
        ITEMS.registerSimpleBlockItem(WOOD);
        ITEMS.registerSimpleBlockItem(STRIPPED_WOOD);
        ITEMS.registerSimpleBlockItem(PLANKS);
        ITEMS.registerSimpleBlockItem(STAIRS);
    }

    static final List<DeferredBlock<Block>> WOOD_SET = new ArrayList<>();
    static {
        for (TreeWood.Extra extra : TreeWood.WOOD_SET) {
            DeferredBlock<Block> block = BLOCKS.register(extra.name(), () -> NeoForgeYggdrasilWood.build(extra));
            ITEMS.register(extra.name(), () -> extra.item(block.get(), new net.minecraft.world.item.Item.Properties()));
            WOOD_SET.add(block);
            if (extra.name().equals("yggdrasil_door")) YggdrasilCommon.bindDoor(block);
        }
    }

    private static final DeferredRegister<StructurePlacementType<?>> PLACEMENTS =
        DeferredRegister.create(Registries.STRUCTURE_PLACEMENT, YggdrasilCommon.MOD_ID);
    static final DeferredHolder<StructurePlacementType<?>, StructurePlacementType<BasinVillagePlacement>> VILLAGE_PLACEMENT =
        PLACEMENTS.register("basin_village", () -> () -> BasinVillagePlacement.CODEC);

    private static final DeferredRegister<StructureProcessorType<?>> PROCESSORS =
        DeferredRegister.create(Registries.STRUCTURE_PROCESSOR, YggdrasilCommon.MOD_ID);
    static final DeferredHolder<StructureProcessorType<?>, StructureProcessorType<SwapBlockProcessor>> SWAP_BLOCKS =
        PROCESSORS.register("swap_blocks", () -> () -> SwapBlockProcessor.CODEC);

    private static final DeferredRegister<StructureType<?>> STRUCTURES =
        DeferredRegister.create(Registries.STRUCTURE_TYPE, YggdrasilCommon.MOD_ID);
    static final DeferredHolder<StructureType<?>, StructureType<BranchStructure>> BRANCH_STRUCTURE =
        STRUCTURES.register("fallen_branch", () -> () -> BranchStructure.CODEC);
    private static final DeferredRegister<StructurePieceType> PIECES =
        DeferredRegister.create(Registries.STRUCTURE_PIECE, YggdrasilCommon.MOD_ID);
    static final DeferredHolder<StructurePieceType, StructurePieceType> BRANCH_PIECE =
        PIECES.register("fallen_branch", BranchStructure.Piece::type);

    private static final DeferredRegister<EntityType<?>> ENTITIES =
        DeferredRegister.create(Registries.ENTITY_TYPE, YggdrasilCommon.MOD_ID);
    static final DeferredHolder<EntityType<?>, EntityType<BranchKeeper>> KEEPER =
        ENTITIES.register("branch_keeper", () -> BranchKeeper.builder().build("yggdrasil:branch_keeper"));

    static {
        YggdrasilCommon.bindKeeper(KEEPER);
        YggdrasilCommon.bindBranches(BRANCH_STRUCTURE, BRANCH_PIECE);
        YggdrasilCommon.bindRegistries(LEAVES, VILLAGE_PLACEMENT, SWAP_BLOCKS);
        YggdrasilCommon.bindWood(WOOD, STRIPPED_WOOD, PLANKS, STAIRS);
        YggdrasilCommon.bindRootKey(ROOT_KEY);
    }

    public Yggdrasil(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        PLACEMENTS.register(bus);
        PROCESSORS.register(bus);
        STRUCTURES.register(bus);
        PIECES.register(bus);
        ENTITIES.register(bus);
        bus.addListener(Yggdrasil::attributes);
        bus.addListener(Yggdrasil::creativeTabs);
        NeoForge.EVENT_BUS.addListener(Yggdrasil::trades);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, true, Yggdrasil::initialSpawn);
        NeoForge.EVENT_BUS.addListener(Yggdrasil::levelUnloaded);
        NeoForge.EVENT_BUS.addListener(Yggdrasil::commands);
        NeoForge.EVENT_BUS.addListener(Yggdrasil::levelLoaded);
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

    private static void trades(VillagerTradesEvent event) {
        if (event.getType() != VillagerProfession.CARTOGRAPHER) return;
        event.getTrades().get(3).add(ExpeditionMap::createOffer);
    }

    private static void initialSpawn(LevelEvent.CreateSpawnPosition event) {
        if (event.getLevel() instanceof ServerLevel level) YggdrasilCommon.onInitialSpawn(level);
    }

    private static void levelLoaded(LevelEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel level) YggdrasilCommon.onLevelLoaded(level);
    }

    private static void levelUnloaded(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) YggdrasilCommon.onLevelUnloaded(level);
    }

    private static void commands(RegisterCommandsEvent event) {
        YggdrasilCommon.registerCommands(event.getDispatcher());
    }
}
