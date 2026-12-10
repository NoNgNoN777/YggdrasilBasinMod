package forest.yggdrasil.fabric;

import forest.yggdrasil.BasinVillagePlacement;
import forest.yggdrasil.ExpeditionMap;
import forest.yggdrasil.SunLeaves;
import forest.yggdrasil.SwapBlockProcessor;
import forest.yggdrasil.YggdrasilCommon;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.fabricmc.fabric.api.object.builder.v1.trade.TradeOfferHelper;
import net.fabricmc.fabric.api.registry.FlammableBlockRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;

/**
 * Fabric 1.21.1 common entrypoint (runs on both client and dedicated server).
 * Must never reference client-only classes.
 */
public final class YggdrasilFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        ResourceLocation leavesId = ResourceLocation.fromNamespaceAndPath(YggdrasilCommon.MOD_ID, "yggdrasil_leaves");
        SunLeaves leaves = Registry.register(BuiltInRegistries.BLOCK, leavesId,
            new SunLeaves(BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_LEAVES)));
        Registry.register(BuiltInRegistries.ITEM, leavesId, new BlockItem(leaves, new Item.Properties()));
        // Match NeoForgeSunLeaves / oak leaves flammability: fireSpreadSpeed=30, flammability=60
        FlammableBlockRegistry.getDefaultInstance().add(leaves, 30, 60);

        StructurePlacementType<BasinVillagePlacement> placement = Registry.register(
            BuiltInRegistries.STRUCTURE_PLACEMENT,
            ResourceLocation.fromNamespaceAndPath(YggdrasilCommon.MOD_ID, "basin_village"),
            () -> BasinVillagePlacement.CODEC);

        StructureProcessorType<SwapBlockProcessor> processor = Registry.register(
            BuiltInRegistries.STRUCTURE_PROCESSOR,
            ResourceLocation.fromNamespaceAndPath(YggdrasilCommon.MOD_ID, "swap_blocks"),
            () -> SwapBlockProcessor.CODEC);

        YggdrasilCommon.bindRegistries(() -> leaves, () -> placement, () -> processor);

        // World lifecycle: LOAD reads existing origin without upgrading it; initialSpawn is handled by FabricInitialSpawnMixin
        ServerWorldEvents.LOAD.register((server, world) -> YggdrasilCommon.onLevelLoaded(world));
        ServerWorldEvents.UNLOAD.register((server, world) -> YggdrasilCommon.onLevelUnloaded(world));

        // Operator command /yggdrasil locate (permission level 2)
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
            YggdrasilCommon.registerCommands(dispatcher));

        // Journeyman (level 3) cartographer expedition map trade
        TradeOfferHelper.registerVillagerOffers(VillagerProfession.CARTOGRAPHER, 3,
            factories -> factories.add(ExpeditionMap::createOffer));
    }
}
