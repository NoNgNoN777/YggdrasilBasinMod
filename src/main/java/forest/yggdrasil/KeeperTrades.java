package forest.yggdrasil;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import org.slf4j.Logger;

/**
 * What a keeper trades, read from data/yggdrasil/keeper_trades so a datapack can change it: common.json for everyone
 * plus one file per branch variant, which also names the local goods. A broken line is skipped and logged once; a file
 * with nothing usable falls back to the copy inside the mod, so a bad datapack never leaves a keeper empty-handed.
 */
final class KeeperTrades {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();

    /** A null item means the local goods of the branch variant. */
    record Price(Item item, int count) {}

    /** result is null for the map to the nearest world tree. */
    record Trade(Price cost, Price costB, Price result, int maxUses) {
        boolean map() { return result == null; }
    }

    /** One parsed file: the variant's local goods (null if it names none) and the usable trades. */
    record Sheet(Item local, List<Trade> trades) {}

    private KeeperTrades() {}

    static List<MerchantOffer> offers(ServerLevel level, BranchKeeper keeper) {
        Sheet local = load(level, keeper.variant().name().toLowerCase(Locale.ROOT));
        Sheet common = load(level, "common");
        List<Trade> trades = new ArrayList<>(common.trades());
        trades.addAll(local.trades());
        List<MerchantOffer> offers = new ArrayList<>(trades.size());
        for (Trade trade : trades) {
            ItemStack result;
            if (trade.map()) {
                // Charted once, when the keeper first opens shop; the offer keeps the same map afterwards.
                MerchantOffer chart = ExpeditionMap.createOffer(keeper, keeper.getRandom());
                if (chart == null) continue;
                result = chart.getResult();
            } else {
                Item item = trade.result().item() != null ? trade.result().item() : local.local();
                if (item == null) continue;
                result = new ItemStack(item, trade.result().count());
            }
            ItemCost cost = cost(trade.cost(), local.local());
            ItemCost costB = cost(trade.costB(), local.local());
            if (cost == null || trade.costB() != null && costB == null) continue;
            offers.add(new MerchantOffer(cost, Optional.ofNullable(costB), result, trade.maxUses(), 0, 0.0F));
        }
        return offers;
    }

    static boolean isKey(MerchantOffer offer) {
        return offer.getResult().is(YggdrasilCommon.rootKey());
    }

    private static ItemCost cost(Price price, Item local) {
        if (price == null) return null;
        Item item = price.item() != null ? price.item() : local;
        return item == null || item == Items.AIR ? null : new ItemCost(item, price.count());
    }

    private static Sheet load(ServerLevel level, String name) {
        var id = ResourceLocation.fromNamespaceAndPath(YggdrasilCommon.MOD_ID, "keeper_trades/" + name + ".json");
        var resource = level.getServer().getResourceManager().getResource(id);
        if (resource.isPresent()) {
            try (Reader reader = resource.get().openAsReader()) {
                Sheet sheet = parse(reader, id.toString());
                if (!sheet.trades().isEmpty()) return sheet;
            } catch (Exception e) {
                report(id.toString(), "cannot be read: " + e);
            }
        }
        return builtIn(name);
    }

    /** The copy shipped inside the mod. */
    static Sheet builtIn(String name) {
        String path = "/data/yggdrasil/keeper_trades/" + name + ".json";
        try (InputStream in = KeeperTrades.class.getResourceAsStream(path)) {
            if (in != null) return parse(new InputStreamReader(in, StandardCharsets.UTF_8), path);
        } catch (Exception e) {
            report(path, "cannot be read: " + e);
        }
        return new Sheet(null, List.of());
    }

    /** Never throws: whatever cannot be understood is left out and reported. */
    static Sheet parse(Reader reader, String source) {
        List<Trade> trades = new ArrayList<>();
        Item local = null;
        try {
            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
            if (root.has("local")) local = item(root.get("local").getAsString());
            for (JsonElement element : root.getAsJsonArray("trades")) {
                try {
                    JsonObject trade = element.getAsJsonObject();
                    JsonObject result = trade.getAsJsonObject("result");
                    boolean map = result.has("map");
                    Price cost = price(trade.getAsJsonObject("cost"));
                    Price costB = trade.has("cost_b") ? price(trade.getAsJsonObject("cost_b")) : null;
                    int uses = trade.get("max_uses").getAsInt();
                    if (uses < 1) throw new IllegalArgumentException("max_uses " + uses);
                    trades.add(new Trade(cost, costB, map ? null : price(result), uses));
                } catch (RuntimeException e) {
                    report(source, "has a trade that was skipped: " + e.getMessage());
                }
            }
        } catch (RuntimeException e) {
            report(source, "is not a trade file: " + e.getMessage());
        }
        return new Sheet(local, List.copyOf(trades));
    }

    private static Price price(JsonObject object) {
        String name = object.get("item").getAsString();
        int count = object.get("count").getAsInt();
        if (count < 1 || count > 64) throw new IllegalArgumentException("count " + count);
        if (name.equals("local")) return new Price(null, count);
        Item item = item(name);
        if (item == null) throw new IllegalArgumentException("unknown item " + name);
        return new Price(item, count);
    }

    private static Item item(String name) {
        ResourceLocation id = ResourceLocation.tryParse(name);
        return id == null ? null : BuiltInRegistries.ITEM.getOptional(id).filter(i -> i != Items.AIR).orElse(null);
    }

    private static void report(String source, String problem) {
        if (REPORTED.add(source + problem)) LOGGER.warn("Keeper trades {} {}", source, problem);
    }
}
