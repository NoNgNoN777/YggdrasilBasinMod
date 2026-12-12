package forest.yggdrasil;

import java.util.function.Supplier;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;

/** The journeyman cartographer's expedition map, shared by both loaders' villager mixins. */
public final class ExpeditionTrade {
    private ExpeditionTrade() {}

    /**
     * Called after a level-3 cartographer gained offers (everything from index before). With 2/4 odds one of the new
     * offers becomes the map: 1.21.1 added the map as a fourth listing to a pool of three and rolled two. The map is
     * only made after the roll succeeds, because making it reserves a map id.
     */
    public static void replaceOne(MerchantOffers offers, int before, RandomSource random, Supplier<MerchantOffer> map) {
        int added = offers.size() - before;
        if (added <= 0) return;
        var name = Component.translatable("item.yggdrasil.expedition_map");
        for (MerchantOffer existing : offers)
            if (name.equals(existing.getResult().get(DataComponents.ITEM_NAME))) return;
        if (random.nextInt(4) >= 2) return;
        MerchantOffer offer = map.get();
        if (offer != null) offers.set(before + random.nextInt(added), offer);
    }
}
