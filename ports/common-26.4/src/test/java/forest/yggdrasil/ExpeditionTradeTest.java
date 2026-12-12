package forest.yggdrasil;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The real trade replacement, on real offer lists. */
class ExpeditionTradeTest {
    @BeforeAll
    static void registries() {
        TestWorld.registries();
    }

    private static MerchantOffer offer(String name) {
        var stack = new ItemStack(Items.PAPER);
        if (name != null) stack.set(DataComponents.ITEM_NAME, Component.translatable(name));
        return new MerchantOffer(new ItemCost(Items.EMERALD, 1), stack, 1, 1, .05F);
    }

    /** Four offers from levels 1 and 2, then the two new level-3 ones. */
    private static MerchantOffers offers() {
        var offers = new MerchantOffers();
        for (int i = 0; i < 6; i++) offers.add(offer(null));
        return offers;
    }

    @Test
    void halfTheCartographersSwapOneNewOfferForTheMap() {
        var random = RandomSource.create(264_102L);
        int trials = 10_000, hits = 0;
        var slots = new int[6];
        for (int t = 0; t < trials; t++) {
            var offers = offers();
            var original = new ArrayList<>(offers);
            var map = offer("item.yggdrasil.expedition_map");
            ExpeditionTrade.replaceOne(offers, 4, random, () -> map);
            assertEquals(6, offers.size());
            for (int i = 0; i < 6; i++) {
                if (offers.get(i) == map) {
                    slots[i]++;
                    hits++;
                } else assertSame(original.get(i), offers.get(i));
            }
        }
        double rate = (double) hits / trials;
        assertTrue(rate > .47 && rate < .53, "map rate " + rate);
        assertEquals(0, slots[0] + slots[1] + slots[2] + slots[3], "an older offer was replaced");
        assertTrue(slots[4] > 0 && slots[5] > 0, "only one of the new slots is ever used");
    }

    @Test
    void theMapIsOnlyMadeWhenItWillBeUsed() {
        var random = RandomSource.create(7L);
        var made = new AtomicInteger();
        int swapped = 0;
        for (int t = 0; t < 200; t++) {
            var offers = offers();
            var before = new ArrayList<>(offers);
            ExpeditionTrade.replaceOne(offers, 4, random, () -> {
                made.incrementAndGet();
                return offer("item.yggdrasil.expedition_map");
            });
            if (!List.copyOf(offers).equals(before)) swapped++;
        }
        assertEquals(swapped, made.get());
    }

    @Test
    void nothingChangesWithoutNewOffersWithAMapAlreadyOrWhenNoMapCanBeMade() {
        var random = RandomSource.create(1L);
        for (int t = 0; t < 200; t++) {
            var none = offers();
            var copy = List.copyOf(none);
            ExpeditionTrade.replaceOne(none, 6, random, () -> offer("item.yggdrasil.expedition_map"));
            assertEquals(copy, List.copyOf(none));

            var has = offers();
            has.set(0, offer("item.yggdrasil.expedition_map"));
            var hasCopy = List.copyOf(has);
            ExpeditionTrade.replaceOne(has, 4, random, () -> offer("item.yggdrasil.expedition_map"));
            assertEquals(hasCopy, List.copyOf(has));

            var noMap = offers();
            var noMapCopy = List.copyOf(noMap);
            ExpeditionTrade.replaceOne(noMap, 4, random, () -> null);
            assertEquals(noMapCopy, List.copyOf(noMap));
        }
    }
}
