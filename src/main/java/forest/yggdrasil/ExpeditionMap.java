package forest.yggdrasil;

import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.saveddata.maps.MapDecorationTypes;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.neoforged.neoforge.event.village.VillagerTradesEvent;

final class ExpeditionMap {
    private static final byte SCALE = 3;

    static void trades(VillagerTradesEvent event) {
        if (event.getType() != VillagerProfession.CARTOGRAPHER) return;
        event.getTrades().get(3).add((merchant, random) -> {
            if (!(merchant.level() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD
                || !(level.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator)) return null;
            BasinLayout layout = Basin.nearest(level.getSeed(), merchant.getBlockX(), merchant.getBlockZ()).layout(level.getSeed());
            MapItemSavedData data = chart(layout, level.registryAccess());
            MapId id = level.getFreeMapId();
            level.setMapData(id, data);
            return offer(layout, id);
        });
    }

    static MapItemSavedData chart(BasinLayout layout, HolderLookup.Provider registries) {
        int x = (int) Math.round(layout.treeX), z = (int) Math.round(layout.treeZ);
        MapItemSavedData map = MapItemSavedData.createFresh(x, z, SCALE, true, true, Level.OVERWORLD);
        // Vanilla drops non-player decorations outside +/-63 pixels, including the outer edge of its own grid.
        if (Math.abs(x - map.centerX) > (63 << SCALE) || Math.abs(z - map.centerZ) > (63 << SCALE)) {
            var tag = map.save(new net.minecraft.nbt.CompoundTag(), registries);
            tag.putInt("xCenter", x);
            tag.putInt("zCenter", z);
            map = MapItemSavedData.load(tag, registries);
        }
        // Draw the survey from the seed plan. Looking up world blocks here would generate distant chunks.
        for (int row = 0; row < 128; row++) for (int col = 0; col < 128; col++) {
            int px = map.centerX + ((col - 64) << SCALE), pz = map.centerZ + ((row - 64) << SCALE);
            double inside = layout.inside(px, pz);
            MapColor color = inside < 0 ? MapColor.PLANT : inside < 12 ? MapColor.STONE
                : layout.waterEdge(px, pz, null) < 0 ? MapColor.WATER : MapColor.GRASS;
            map.setColor(col, row, color.getPackedId(MapColor.Brightness.NORMAL));
        }
        return map;
    }

    static MerchantOffer offer(BasinLayout layout, MapId id) {
        var stack = new ItemStack(Items.FILLED_MAP);
        stack.set(DataComponents.MAP_ID, id);
        stack.set(DataComponents.ITEM_NAME, Component.translatable("item.yggdrasil.expedition_map"));
        var target = new BlockPos((int) Math.round(layout.treeX), layout.treeBaseY, (int) Math.round(layout.treeZ));
        MapItemSavedData.addTargetDecoration(stack, target, "yggdrasil_tree", MapDecorationTypes.TARGET_X);
        return new MerchantOffer(new ItemCost(Items.EMERALD, 14), Optional.of(new ItemCost(Items.COMPASS)), stack, 12, 10, .2F);
    }
}
