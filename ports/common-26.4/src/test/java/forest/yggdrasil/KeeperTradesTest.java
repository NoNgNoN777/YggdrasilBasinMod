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

    @Test
    void everyBranchVariantShipsItsLocalGoods() {
        for (var variant : BranchShape.Variant.values()) {
            var sheet = KeeperTrades.builtIn(variant.name().toLowerCase(java.util.Locale.ROOT));
            assertNotNull(sheet.local(), variant + " names its local goods");
            assertTrue(!sheet.trades().isEmpty(), variant + " has a trade");
        }
    }
}
