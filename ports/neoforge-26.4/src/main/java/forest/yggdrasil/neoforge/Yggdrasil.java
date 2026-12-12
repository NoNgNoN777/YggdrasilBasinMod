package forest.yggdrasil.neoforge;

import com.mojang.serialization.MapCodec;
import forest.yggdrasil.BasinVillagePlacement;
import forest.yggdrasil.SwapBlockProcessor;
import forest.yggdrasil.YggdrasilCommon;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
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

    public static final DeferredBlock<NeoForgeSunLeaves> LEAVES = BLOCKS.registerBlock("yggdrasil_leaves",
        NeoForgeSunLeaves::new, () -> BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_LEAVES));

    static {
        ITEMS.registerSimpleBlockItem(LEAVES);
        PLACEMENTS.register("basin_village", () -> BasinVillagePlacement.CODEC);
        PROCESSORS.register("swap_blocks", () -> SwapBlockProcessor.CODEC);
    }

    public Yggdrasil(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        PLACEMENTS.register(modBus);
        PROCESSORS.register(modBus);

        YggdrasilCommon.bindLeaves(LEAVES);

        NeoForge.EVENT_BUS.addListener(Yggdrasil::levelLoaded);
        NeoForge.EVENT_BUS.addListener(Yggdrasil::levelUnloaded);
        NeoForge.EVENT_BUS.addListener(Yggdrasil::worldCreated);
        NeoForge.EVENT_BUS.addListener(Yggdrasil::commands);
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
