package forest.yggdrasil;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * Structures ask for ground height before a chunk exists. On the rim berm both questions the game can ask must see the
 * raised ground, or a structure placed there would sit inside the ridge.
 */
class BaseHeightTest {
    @AfterEach
    void restore() {
        Worldgen.overworld = null;
        BasinLayout.clearWorldContext();
    }

    @Test
    void freeAndOccupiedHeightsAgreeOnTheRaisedRim() {
        var access = TestWorld.registries();
        long seed = 12345L;
        var generator = new NoiseBasedChunkGenerator(
            new FixedBiomeSource(access.lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.PLAINS)),
            access.lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(NoiseGeneratorSettings.OVERWORLD));
        var height = LevelHeightAccessor.create(-64, 384);
        var random = RandomState.createForGenerator(access.lookupOrThrow(Registries.NOISE), seed, generator, height);
        BasinLayout.useRules(VillageSite.Rules.TOWNS);
        BasinLayout.useVillages(true);
        BasinLayout.useBiomes(seed, (x, z) -> 0);
        Worldgen.overworldSeed = seed;

        var type = Heightmap.Types.WORLD_SURFACE_WG;
        List<String> wrong = new ArrayList<>();
        int raisedPoints = 0;
        for (int gx = -2; gx <= 2 && raisedPoints < 40; gx++) {
            BasinLayout layout = Basin.cell(seed, gx, 0).layout(seed);
            for (int angle = 0; angle < 360 && raisedPoints < 40; angle += 15) {
                double dx = Math.cos(Math.toRadians(angle)), dz = Math.sin(Math.toRadians(angle));
                for (int r = 0; r < 900; r += 3) {
                    int x = (int) Math.floor(layout.treeX + dx * r), z = (int) Math.floor(layout.treeZ + dz * r);
                    double u = layout.inside(x + .5, z + .5);
                    if (u >= 0 || u < -BasinLayout.BERM_REACH) continue;
                    Worldgen.overworld = null;
                    int plain = generator.getFirstFreeHeight(x, z, type, height, random);
                    Worldgen.overworld = generator;
                    int free = generator.getFirstFreeHeight(x, z, type, height, random);
                    if (free <= plain) continue;
                    int occupied = generator.getFirstOccupiedHeight(x, z, type, height, random);
                    raisedPoints++;
                    if (occupied != free - 1) wrong.add(x + "," + z + " free=" + free + " occupied=" + occupied + " plain=" + plain);
                    break;
                }
            }
        }
        System.out.println("Raised rim points compared: " + raisedPoints);
        assertTrue(raisedPoints >= 20, "Only " + raisedPoints + " raised rim points were found");
        assertEquals(List.of(), wrong, wrong.size() + " of " + raisedPoints + " raised points disagree");
    }
}
