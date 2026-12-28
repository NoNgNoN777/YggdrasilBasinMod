package forest.yggdrasil.fabric;

import forest.yggdrasil.BasinVillagePlacement;
import forest.yggdrasil.BranchKeeper;
import forest.yggdrasil.BranchStructure;
import forest.yggdrasil.ExpeditionMap;
import forest.yggdrasil.SunLeaves;
import forest.yggdrasil.SwapBlockProcessor;
import forest.yggdrasil.TreeWood;
import forest.yggdrasil.YggdrasilCommon;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.fabricmc.fabric.api.object.builder.v1.trade.TradeOfferHelper;
import net.fabricmc.fabric.api.registry.FlammableBlockRegistry;
import net.fabricmc.fabric.api.registry.FuelRegistry;
import net.fabricmc.fabric.api.registry.StrippableBlockRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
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
            new SunLeaves(TreeWood.leavesProperties()));
        Registry.register(BuiltInRegistries.ITEM, leavesId, new BlockItem(leaves, new Item.Properties()));

        RotatedPillarBlock wood = registerBlockWithItem("yggdrasil_wood", new RotatedPillarBlock(TreeWood.woodProperties()));
        RotatedPillarBlock strippedWood = registerBlockWithItem("stripped_yggdrasil_wood", new RotatedPillarBlock(TreeWood.woodProperties()));
        Block planks = registerBlockWithItem("yggdrasil_planks", new Block(TreeWood.woodProperties()));
        StairBlock stairs = registerBlockWithItem("yggdrasil_stairs", new StairBlock(planks.defaultBlockState(), TreeWood.woodProperties()));

        // Slow-burning fire values: ignite=0, burn=20 (leaves) / burn=10 (wood); FabricFireBlockMixin lets fire catch dry blocks
        FlammableBlockRegistry flammable = FlammableBlockRegistry.getDefaultInstance();
        flammable.add(leaves, 0, 20);
        flammable.add(wood, 0, 10);
        flammable.add(strippedWood, 0, 10);
        flammable.add(planks, 0, 10);
        flammable.add(stairs, 0, 10);

        StrippableBlockRegistry.register(wood, strippedWood);

        List<Block> woodSet = new ArrayList<>();
        for (TreeWood.Extra extra : TreeWood.WOOD_SET) {
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(YggdrasilCommon.MOD_ID, extra.name());
            Block block = Registry.register(BuiltInRegistries.BLOCK, id, extra.factory().apply(extra.properties().get()));
            FuelRegistry.INSTANCE.add(
                Registry.register(BuiltInRegistries.ITEM, id, extra.item(block, new Item.Properties())), extra.fuel());
            if (extra.burns()) flammable.add(block, 0, 10);
            if (extra.name().equals("yggdrasil_door")) YggdrasilCommon.bindDoor(() -> block);
            woodSet.add(block);
        }

        StructurePlacementType<BasinVillagePlacement> placement = Registry.register(
            BuiltInRegistries.STRUCTURE_PLACEMENT,
            ResourceLocation.fromNamespaceAndPath(YggdrasilCommon.MOD_ID, "basin_village"),
            () -> BasinVillagePlacement.CODEC);

        StructureProcessorType<SwapBlockProcessor> processor = Registry.register(
            BuiltInRegistries.STRUCTURE_PROCESSOR,
            ResourceLocation.fromNamespaceAndPath(YggdrasilCommon.MOD_ID, "swap_blocks"),
            () -> SwapBlockProcessor.CODEC);

        StructureType<BranchStructure> branch = Registry.register(BuiltInRegistries.STRUCTURE_TYPE,
            ResourceLocation.fromNamespaceAndPath(YggdrasilCommon.MOD_ID, "fallen_branch"), () -> BranchStructure.CODEC);
        StructurePieceType branchPiece = Registry.register(BuiltInRegistries.STRUCTURE_PIECE,
            ResourceLocation.fromNamespaceAndPath(YggdrasilCommon.MOD_ID, "fallen_branch"), BranchStructure.Piece.type());
        YggdrasilCommon.bindBranches(() -> branch, () -> branchPiece);

        EntityType<BranchKeeper> keeper = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(YggdrasilCommon.MOD_ID, "branch_keeper"),
            BranchKeeper.builder().build("yggdrasil:branch_keeper"));
        FabricDefaultAttributeRegistry.register(keeper, BranchKeeper.createAttributes());
        YggdrasilCommon.bindKeeper(() -> keeper);

        Item rootKey = Registry.register(BuiltInRegistries.ITEM,
            ResourceLocation.fromNamespaceAndPath(YggdrasilCommon.MOD_ID, "root_key"),
            new Item(new Item.Properties()));

        YggdrasilCommon.bindRegistries(() -> leaves, () -> placement, () -> processor);
        YggdrasilCommon.bindWood(() -> wood, () -> strippedWood, () -> planks, () -> stairs);
        YggdrasilCommon.bindRootKey(() -> rootKey);

        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.BUILDING_BLOCKS).register(entries -> {
            entries.accept(wood);
            entries.accept(strippedWood);
            entries.accept(planks);
            entries.accept(stairs);
            woodSet.forEach(entries::accept);
        });
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.NATURAL_BLOCKS).register(entries -> entries.accept(leaves));
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.INGREDIENTS).register(entries -> entries.accept(rootKey));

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

    private static <T extends Block> T registerBlockWithItem(String name, T block) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(YggdrasilCommon.MOD_ID, name);
        T registered = Registry.register(BuiltInRegistries.BLOCK, id, block);
        Item item = Registry.register(BuiltInRegistries.ITEM, id, new BlockItem(registered, new Item.Properties()));
        FuelRegistry.INSTANCE.add(item, 600);
        return registered;
    }
}
