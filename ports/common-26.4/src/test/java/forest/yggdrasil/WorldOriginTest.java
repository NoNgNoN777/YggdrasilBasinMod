package forest.yggdrasil;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Reading the world origin record of saves made before the 26.4 storage layout. */
class WorldOriginTest {
    private static final String FLAT = "data/yggdrasil_world_origin.dat";
    private static final String[] ALL = {FLAT, "data/minecraft/yggdrasil_world_origin.dat",
        "dimensions/minecraft/overworld/data/yggdrasil_world_origin.dat",
        "dimensions/minecraft/overworld/data/minecraft/yggdrasil_world_origin.dat"};

    /** The layout Minecraft 1.21.1 writes: gzip NBT {data:{version},DataVersion}. */
    private static Path write(Path world, String name, String version) throws IOException {
        var data = new CompoundTag();
        data.putString("version", version);
        var root = new CompoundTag();
        root.put("data", data);
        root.putInt("DataVersion", 3955);
        Path file = world.resolve(name);
        Files.createDirectories(file.getParent());
        NbtIo.writeCompressed(root, file);
        return file;
    }

    @Test
    void findsTheRecordInEveryKnownPlace(@TempDir Path root) throws IOException {
        for (int i = 0; i < ALL.length; i++) {
            Path world = root.resolve("w" + i);
            Path file = write(world, ALL[i], "1.0.1");
            var found = ExpeditionWorldOrigin.savedVersion(world).orElseThrow();
            assertEquals("1.0.1", found.version(), ALL[i]);
            assertEquals(file, found.file(), ALL[i]);
        }
    }

    @Test
    void theFlatFileOf1211WinsOverLaterPlaces(@TempDir Path world) throws IOException {
        write(world, ALL[3], "0.9.6");
        write(world, FLAT, "0.9.1");
        assertEquals("0.9.1", ExpeditionWorldOrigin.savedVersion(world).orElseThrow().version());
    }

    @Test
    void aWorldWithoutARecordHasNone(@TempDir Path world) {
        assertTrue(ExpeditionWorldOrigin.savedVersion(world).isEmpty());
    }

    @Test
    void aBrokenFileReadsAsNoVersionAndIsLeftAlone(@TempDir Path world) throws IOException {
        Path file = world.resolve(FLAT);
        Files.createDirectories(file.getParent());
        byte[] junk = "not nbt".getBytes(StandardCharsets.UTF_8);
        Files.write(file, junk);
        var found = ExpeditionWorldOrigin.savedVersion(world).orElseThrow();
        assertEquals("", found.version());
        assertArrayEquals(junk, Files.readAllBytes(file));
    }

    @Test
    void anUnknownVersionDoesNotUnlockNewRules(@TempDir Path world) throws IOException {
        Path file = write(world, FLAT, "abc");
        byte[] before = Files.readAllBytes(file);
        var found = ExpeditionWorldOrigin.savedVersion(world).orElseThrow();
        assertEquals(-1, ExpeditionWorldOrigin.parse(found.version()));
        assertEquals(VillageSite.Rules.LEGACY, ExpeditionWorldOrigin.rules(ExpeditionWorldOrigin.parse(found.version())));
        assertArrayEquals(before, Files.readAllBytes(file));
    }

    @Test
    void theNewRootbankAndFallenBranchesStartWith130() {
        for (String older : new String[] {"0.9.4", "1.0.0", "1.2.0", "1.2.9"}) {
            int origin = ExpeditionWorldOrigin.parse(older);
            assertEquals(VillageSite.Rules.TOWNS, ExpeditionWorldOrigin.rules(origin), older);
            assertFalse(ExpeditionWorldOrigin.has(origin, ExpeditionWorldOrigin.RELEASE_1_3), older);
        }
        int origin = ExpeditionWorldOrigin.parse("1.3.0");
        assertEquals(VillageSite.Rules.REBORN, ExpeditionWorldOrigin.rules(origin));
        assertTrue(ExpeditionWorldOrigin.has(origin, ExpeditionWorldOrigin.RELEASE_1_3));
        // The new style keeps the old plan: only what is built differs.
        assertEquals(VillageSite.Rules.TOWNS.chance(), VillageSite.Rules.REBORN.chance());
        assertEquals(VillageSite.Rules.TOWNS.sizes(), VillageSite.Rules.REBORN.sizes());
        assertSame(VillageSite.Rules.TOWNS.aims(), VillageSite.Rules.REBORN.aims());
    }
}
