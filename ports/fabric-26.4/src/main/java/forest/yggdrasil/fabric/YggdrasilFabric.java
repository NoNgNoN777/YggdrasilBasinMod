package forest.yggdrasil.fabric;

import forest.yggdrasil.BasinVillagePlacement;
import forest.yggdrasil.SunLeaves;
import forest.yggdrasil.SwapBlockProcessor;
import forest.yggdrasil.YggdrasilCommon;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLevelEvents;
import net.fabricmc.fabric.api.registry.FlammableBlockRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;

/** Fabric 26.4 common entrypoint (server + client safe; never loads client classes). */
public final class YggdrasilFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        Identifier leavesId = Identifier.fromNamespaceAndPath(YggdrasilCommon.MOD_ID, "yggdrasil_leaves");
        SunLeaves leaves = Registry.register(BuiltInRegistries.BLOCK, leavesId,
            new SunLeaves(BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_LEAVES)
                .setId(ResourceKey.create(Registries.BLOCK, leavesId))));
        Registry.register(BuiltInRegistries.ITEM, leavesId,
            new BlockItem(leaves, new Item.Properties()
                .setId(ResourceKey.create(Registries.ITEM, leavesId))
                .useBlockDescriptionPrefix()));
        FlammableBlockRegistry.getDefaultInstance().add(leaves, 30, 60);

        Registry.register(BuiltInRegistries.STRUCTURE_PLACEMENT,
            Identifier.fromNamespaceAndPath(YggdrasilCommon.MOD_ID, "basin_village"),
            BasinVillagePlacement.CODEC);
        Registry.register(BuiltInRegistries.STRUCTURE_PROCESSOR,
            Identifier.fromNamespaceAndPath(YggdrasilCommon.MOD_ID, "swap_blocks"),
            SwapBlockProcessor.CODEC);

        YggdrasilCommon.bindLeaves(() -> leaves);

        ServerLevelEvents.LOAD.register((server, level) -> YggdrasilCommon.onLevelLoaded(level));
        ServerLevelEvents.UNLOAD.register((server, level) -> YggdrasilCommon.onLevelUnloaded(level));
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
            YggdrasilCommon.registerCommands(dispatcher));
    }
}
