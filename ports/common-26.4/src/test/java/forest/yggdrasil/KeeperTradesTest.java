package forest.yggdrasil;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A datapack may rewrite what a keeper trades: a mistake there costs that line, never the server or the shop. */
class KeeperTradesTest {
    private static final String APPLES = "{\"cost\":{\"item\":\"minecraft:apple\",\"count\":8},"
        + "\"result\":{\"item\":\"minecraft:emerald\",\"count\":1},\"max_uses\":12}";

    @BeforeAll
    static void boot() {
        TestWorld.registries();
    }

    private static KeeperTrades.Sheet parse(String json) {
        return assertDoesNotThrow(() -> KeeperTrades.parse(new StringReader(json), "test"));
    }

    @Test
    void textThatIsNotJsonGivesNothing() {
        assertTrue(parse("{\"trades\": [").trades().isEmpty());
        assertTrue(parse("").trades().isEmpty());
    }

    @Test
    void aFileWithoutTradesGivesNothing() {
        assertTrue(parse("{\"local\":\"minecraft:apple\"}").trades().isEmpty());
        assertTrue(parse("{\"trades\":7}").trades().isEmpty());
    }

    @Test
    void aBrokenLineIsDroppedAndTheRestKept() {
        String unknown = APPLES.replace("minecraft:apple", "nowhere:apple");
        String tooMany = APPLES.replace("\"count\":8", "\"count\":65");
        String neverSold = APPLES.replace("\"max_uses\":12", "\"max_uses\":0");
        String noResult = "{\"cost\":{\"item\":\"minecraft:apple\",\"count\":8},\"max_uses\":12}";
        var sheet = parse("{\"trades\":[" + String.join(",", unknown, tooMany, APPLES, neverSold, noResult, "5") + "]}");
        assertEquals(1, sheet.trades().size());
        assertEquals(Items.APPLE, sheet.trades().getFirst().cost().item());
    }

    /** The Root Key in common.json costs local goods: a rewritten file that names none used to lose it in silence. */
    @Test
    void tradesInLocalGoodsNobodyNamesAreLeftOutAndLogged() {
        String forLocalGoods = APPLES.replace("\"max_uses\"", "\"cost_b\":{\"item\":\"local\",\"count\":16},\"max_uses\"");
        var common = parse("{\"trades\":[" + forLocalGoods + "," + APPLES + "]}");
        assertEquals(2, common.trades().size());

        var named = parse("{\"local\":\"minecraft:cactus\",\"trades\":[" + APPLES + "]}");
        assertEquals(3, KeeperTrades.trades(common, named, "named").size());
        assertTrue(KeeperTrades.REPORTED.stream().noneMatch(line -> line.startsWith("named")));

        var silent = parse("{\"trades\":[" + APPLES + "]}");
        assertEquals(2, KeeperTrades.trades(common, silent, "silent").size());
        assertTrue(KeeperTrades.REPORTED.stream().anyMatch(line -> line.startsWith("silent")));

        var misspelt = parse("{\"local\":\"minecraft:cactsu\",\"trades\":[" + APPLES + "]}");
        assertTrue(KeeperTrades.REPORTED.stream().anyMatch(line -> line.contains("minecraft:cactsu")));
        assertEquals(2, KeeperTrades.trades(common, misspelt, "misspelt").size());
        assertTrue(KeeperTrades.REPORTED.stream().anyMatch(line -> line.startsWith("misspelt")));
    }

    @Test
    void everyBranchVariantShipsItsLocalGoods() {
        for (var variant : BranchShape.Variant.values()) {
            var sheet = KeeperTrades.builtIn(variant.name().toLowerCase(java.util.Locale.ROOT));
            assertNotNull(sheet.local(), variant + " names its local goods");
            assertTrue(!sheet.trades().isEmpty(), variant + " has a trade");
        }
    }
}
