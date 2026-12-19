package forest.yggdrasil;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Loads every mixin target through the loader's class loader and checks that the handlers were merged into it. A build
 * only proves that the sources compile; a wrong target or injection point would fail here, or at game start.
 * This is not an in-game test.
 */
class MixinApplyTest {
    private static List<String> missing(String target, String... handlers) throws Exception {
        Class<?> type = Class.forName(target, false, MixinApplyTest.class.getClassLoader());
        List<String> names = Arrays.stream(type.getDeclaredMethods()).map(Method::getName).toList();
        List<String> out = new ArrayList<>();
        for (String handler : handlers)
            if (names.stream().noneMatch(n -> n.contains(handler))) out.add(type.getSimpleName() + "#" + handler);
        return out;
    }

    private static boolean fabric() {
        return MixinApplyTest.class.getClassLoader().getResource("yggdrasil.fabric.mixins.json") != null;
    }

    @Test
    void everyHandlerIsAppliedToItsTarget() throws Exception {
        List<String> missing = new ArrayList<>();
        missing.addAll(missing("net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator", "yggdrasil$terrain"));
        missing.addAll(missing("net.minecraft.world.level.chunk.ChunkGenerator",
            "yggdrasil$keepBasin", "yggdrasil$tree", "yggdrasil$ridge"));
        missing.addAll(missing("net.minecraft.world.level.levelgen.structure.Structure", "yggdrasil$keepOut"));
        missing.addAll(missing("net.minecraft.world.level.levelgen.structure.StructureCheck", "yggdrasil$basin"));
        missing.addAll(missing("net.minecraft.world.entity.npc.villager.Villager",
            "yggdrasil$captureOffersBefore", "yggdrasil$expeditionMapTrade"));
        missing.addAll(missing("net.minecraft.world.entity.animal.fish.WaterAnimal", "yggdrasil$basinFish"));
        if (fabric()) {
            missing.addAll(missing("net.minecraft.server.MinecraftServer", "yggdrasil$initialSpawn"));
            missing.addAll(missing("net.minecraft.world.level.block.FireBlock", "yggdrasil$slowBurningCanBurn"));
        }
        assertTrue(missing.isEmpty(), "Mixin handlers not applied: " + missing);
    }

    @Test
    void noRedirectOrOverwriteInMixins() throws Exception {
        Path root = Path.of("").toAbsolutePath();
        while (root != null && !Files.isDirectory(root.resolve("ports/common-26.4/src/main/java/forest/yggdrasil/mixin"))) {
            root = root.getParent();
        }
        assertTrue(root != null, "Could not locate repository root for mixin scan");
        List<String> violations = new ArrayList<>();
        for (String rel : List.of(
                "src/main/java/forest/yggdrasil/mixin",
                "ports/common-26.4/src/main/java/forest/yggdrasil/mixin",
                "ports/fabric-1.21.1/src/main/java/forest/yggdrasil/fabric/mixin",
                "ports/fabric-26.4/src/main/java/forest/yggdrasil/fabric/mixin",
                "ports/neoforge-26.4/src/main/java/forest/yggdrasil/neoforge/mixin")) {
            Path dir = root.resolve(rel);
            if (!Files.isDirectory(dir)) continue;
            try (var files = Files.list(dir)) {
                for (Path f : files.filter(p -> p.toString().endsWith(".java")).toList()) {
                    String src = Files.readString(f);
                    if (src.contains("@Redirect") || src.contains("@Overwrite")) {
                        violations.add(rel + "/" + f.getFileName());
                    }
                }
            }
        }
        assertTrue(violations.isEmpty(), "Forbidden @Redirect/@Overwrite found in: " + violations);
    }
}
