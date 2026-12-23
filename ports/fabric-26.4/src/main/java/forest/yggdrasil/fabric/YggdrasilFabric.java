package forest.yggdrasil.fabric;

import forest.yggdrasil.BasinVillagePlacement;
import forest.yggdrasil.BranchKeeper;
import forest.yggdrasil.BranchStructure;
import forest.yggdrasil.SunLeaves;
import forest.yggdrasil.SwapBlockProcessor;
import forest.yggdrasil.TreeWood;
import forest.yggdrasil.YggdrasilCommon;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLevelEvents;
import net.fabricmc.fabric.api.item.v1.BlockTransformerHelper;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.fabricmc.fabric.api.registry.FlammableBlockRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;

/** Fabric 26.4 common entrypoint (server + client safe; never loads client classes). */
public final class YggdrasilFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        Identifier leavesId = Identifier.fromNamespaceAndPath(YggdrasilCommon.MOD_ID, "yggdrasil_leaves");
        SunLeaves leaves = Registry.register(BuiltInRegistries.BLOCK, leavesId,
            new SunLeaves(TreeWood.leavesProperties()
                .setId(ResourceKey.create(Registries.BLOCK, leavesId))));
        Registry.register(BuiltInRegistries.ITEM, leavesId,
            new BlockItem(leaves, new Item.Properties()
                .setId(ResourceKey.create(Registries.ITEM, leavesId))
                .useBlockDescriptionPrefix()));

        RotatedPillarBlock wood = registerWood("yggdrasil_wood", props -> new RotatedPillarBlock(props));
        RotatedPillarBlock strippedWood = registerWood("stripped_yggdrasil_wood", props -> new RotatedPillarBlock(props));
        Block planks = registerWood("yggdrasil_planks", Block::new);
        StairBlock stairs = registerWood("yggdrasil_stairs", props -> new StairBlock(planks.defaultBlockState(), props));

        FlammableBlockRegistry flammable = FlammableBlockRegistry.getDefaultInstance();
        flammable.add(leaves, 0, 20);
        flammable.add(wood, 0, 10);
        flammable.add(strippedWood, 0, 10);
        flammable.add(planks, 0, 10);
        flammable.add(stairs, 0, 10);

        BlockTransformerHelper.registerStripping(wood, strippedWood);

        java.util.List<Block> woodSet = new java.util.ArrayList<>();
        for (TreeWood.Extra extra : TreeWood.WOOD_SET) {
            Identifier id = Identifier.fromNamespaceAndPath(YggdrasilCommon.MOD_ID, extra.name());
            Block block = Registry.register(BuiltInRegistries.BLOCK, id,
                extra.factory().apply(extra.properties().get().setId(ResourceKey.create(Registries.BLOCK, id))));
            Registry.register(BuiltInRegistries.ITEM, id, new BlockItem(block, new Item.Properties()
                .setId(ResourceKey.create(Registries.ITEM, id))
                .useBlockDescriptionPrefix()
                .cookingFuel(YggdrasilCommon.woodFuel(extra.fuel()))));
            if (extra.burns()) flammable.add(block, 0, 10);
            if (extra.name().equals("yggdrasil_door")) YggdrasilCommon.bindDoor(() -> block);
            woodSet.add(block);
        }

        Registry.register(BuiltInRegistries.STRUCTURE_PLACEMENT,
            Identifier.fromNamespaceAndPath(YggdrasilCommon.MOD_ID, "basin_village"),
            BasinVillagePlacement.CODEC);
        Registry.register(BuiltInRegistries.STRUCTURE_PROCESSOR,
            Identifier.fromNamespaceAndPath(YggdrasilCommon.MOD_ID, "swap_blocks"),
            SwapBlockProcessor.CODEC);

        StructureType<BranchStructure> branch = Registry.register(BuiltInRegistries.STRUCTURE_TYPE,
            Identifier.fromNamespaceAndPath(YggdrasilCommon.MOD_ID, "fallen_branch"), () -> BranchStructure.CODEC);
        StructurePieceType branchPiece = Registry.register(BuiltInRegistries.STRUCTURE_PIECE,
            Identifier.fromNamespaceAndPath(YggdrasilCommon.MOD_ID, "fallen_branch"), BranchStructure.Piece.type());
        YggdrasilCommon.bindBranches(() -> branch, () -> branchPiece);

        Identifier keeperId = Identifier.fromNamespaceAndPath(YggdrasilCommon.MOD_ID, "branch_keeper");
        EntityType<BranchKeeper> keeper = Registry.register(BuiltInRegistries.ENTITY_TYPE, keeperId,
            BranchKeeper.builder().build(ResourceKey.create(Registries.ENTITY_TYPE, keeperId)));
        FabricDefaultAttributeRegistry.register(keeper, BranchKeeper.createAttributes());
        YggdrasilCommon.bindKeeper(() -> keeper);

        Identifier rootKeyId = Identifier.fromNamespaceAndPath(YggdrasilCommon.MOD_ID, "root_key");
        Item rootKey = Registry.register(BuiltInRegistries.ITEM, rootKeyId,
            new Item(new Item.Properties().setId(ResourceKey.create(Registries.ITEM, rootKeyId))));

        YggdrasilCommon.bindLeaves(() -> leaves);
        YggdrasilCommon.bindWood(() -> wood, () -> strippedWood, () -> planks, () -> stairs);
        YggdrasilCommon.bindRootKey(() -> rootKey);

        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.BUILDING_BLOCKS).register(entries -> {
            entries.accept(wood);
            entries.accept(strippedWood);
            entries.accept(planks);
            entries.accept(stairs);
            woodSet.forEach(entries::accept);
        });
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.NATURAL_BLOCKS).register(entries -> entries.accept(leaves));
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.INGREDIENTS).register(entries -> entries.accept(rootKey));

        ServerLevelEvents.LOAD.register((server, level) -> YggdrasilCommon.onLevelLoaded(level));
        ServerLevelEvents.UNLOAD.register((server, level) -> YggdrasilCommon.onLevelUnloaded(level));
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
            YggdrasilCommon.registerCommands(dispatcher));
    }

    private static <T extends Block> T registerWood(String name, java.util.function.Function<BlockBehaviour.Properties, T> factory) {
        Identifier id = Identifier.fromNamespaceAndPath(YggdrasilCommon.MOD_ID, name);
        T block = Registry.register(BuiltInRegistries.BLOCK, id,
            factory.apply(TreeWood.woodProperties().setId(ResourceKey.create(Registries.BLOCK, id))));
        Registry.register(BuiltInRegistries.ITEM, id,
            new BlockItem(block, new Item.Properties()
                .setId(ResourceKey.create(Registries.ITEM, id))
                .useBlockDescriptionPrefix()
                .cookingFuel(YggdrasilCommon.WOOD_FUEL)));
        return block;
    }
}
