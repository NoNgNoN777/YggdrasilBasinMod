package forest.yggdrasil;

import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.Logger;

/**
 * The mod version a world was created with, recorded at initial spawn creation only. Opening an existing save never
 * upgrades it. Minecraft 26.4 stores it under the mod's own namespace; a save made on 1.21.1 keeps it in a flat file,
 * which is read once and copied across (the old file is never changed).
 */
final class ExpeditionWorldOrigin extends SavedData {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Identifier KEY = Identifier.fromNamespaceAndPath("yggdrasil", "world_origin");
    /**
     * Where an older save may keep the record, relative to the world folder, in the order they are tried: the 1.21.1
     * flat file first, then places the game may move it to, then 26.4 test worlds made before the id was changed.
     */
    private static final List<String> LEGACY_FILES = List.of(
        "data/yggdrasil_world_origin.dat",
        "data/minecraft/yggdrasil_world_origin.dat",
        "dimensions/minecraft/overworld/data/yggdrasil_world_origin.dat",
        "dimensions/minecraft/overworld/data/minecraft/yggdrasil_world_origin.dat");
    static final int LANDINGS = code(0, 9, 1), JOURNALS = code(0, 9, 2), CANOPY = code(0, 9, 3), TOWNS = code(0, 9, 4),
        HEARTWOOD = code(1, 1, 0), MODPACK = code(1, 2, 0),
        RELEASE_1_3 = code(1, 3, 0);

    private static final Codec<ExpeditionWorldOrigin> CODEC = RecordCodecBuilder.create(i -> i.group(
        Codec.STRING.optionalFieldOf("version", "").forGetter(o -> o.version)
    ).apply(i, ExpeditionWorldOrigin::new));

    private static final SavedDataType<ExpeditionWorldOrigin> TYPE = new SavedDataType<>(
        KEY, () -> new ExpeditionWorldOrigin(YggdrasilCommon.VERSION), CODEC, null);

    private record Loaded(ServerLevel level, int origin, String version) {}
    private static volatile Loaded current;
    private final String version;

    private ExpeditionWorldOrigin(String version) { this.version = version; }

    static int code(int major, int minor, int patch) { return major * 1_000_000 + minor * 1_000 + patch; }

    static int parse(String version) {
        String[] parts = version == null ? new String[0] : version.split("[.]", -1);
        if (parts.length != 3) return -1;
        int[] n = new int[3];
        for (int i = 0; i < 3; i++) {
            if (parts[i].isEmpty() || parts[i].length() > 3 || !parts[i].chars().allMatch(Character::isDigit)) return -1;
            n[i] = Integer.parseInt(parts[i]);
        }
        return code(n[0], n[1], n[2]);
    }

    static boolean has(int origin, int featureVersion) { return origin >= 0 && origin >= featureVersion; }

    /** An older record found in a save; version is empty when the file could not be read. */
    record Legacy(Path file, String version) {}

    /** The first older record under this world folder. Only reads. */
    static Optional<Legacy> savedVersion(Path worldRoot) {
        for (String name : LEGACY_FILES) {
            Path file = worldRoot.resolve(name);
            if (!Files.isRegularFile(file)) continue;
            try {
                var tag = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
                return Optional.of(new Legacy(file, tag.getCompoundOrEmpty("data").getStringOr("version", "")));
            } catch (IOException | RuntimeException e) {
                LOGGER.error("Could not read the world origin record {}", file, e);
                return Optional.of(new Legacy(file, ""));
            }
        }
        return Optional.empty();
    }

    /** Copies an older save's record into this storage. A world without a readable record stays on the old rules. */
    private static ExpeditionWorldOrigin carryOver(ServerLevel level) {
        var found = savedVersion(level.getServer().getWorldPath(LevelResource.ROOT));
        if (found.isEmpty()) return null;
        Legacy old = found.get();
        if (parse(old.version()) < 0) {
            LOGGER.error("The world origin record {} holds no readable version ('{}'); using the old generation rules",
                old.file(), old.version());
            return null;
        }
        var origin = new ExpeditionWorldOrigin(old.version());
        origin.setDirty();
        level.getDataStorage().set(TYPE, origin);
        LOGGER.info("World was created with Yggdrasil Basin {} (read from {})", old.version(), old.file());
        return origin;
    }

    static void loaded(ServerLevel level) {
        var origin = level.getDataStorage().get(TYPE);
        if (origin == null) origin = carryOver(level);
        String ver = origin == null ? "" : origin.version;
        current = new Loaded(level, origin == null ? -1 : parse(ver), ver);
        BasinLayout.useRules(rules(current.origin));
        BasinLayout.useWaterRule(waterRule(current.origin));
    }

    private static boolean at(ServerLevel level, int feature) {
        Loaded c = current;
        return c != null && c.level == level && has(c.origin, feature);
    }

    static boolean landings(ServerLevel level) { return at(level, LANDINGS); }
    static boolean journals(ServerLevel level) { return at(level, JOURNALS); }
    static boolean rooted(ServerLevel level) { return at(level, code(0, 9, 6)); }
    static boolean spiral(ServerLevel level) { return at(level, code(0, 9, 5)); }
    static boolean canopy(ServerLevel level) { return at(level, CANOPY); }
    static boolean heartwood(ServerLevel level) { return at(level, HEARTWOOD); }
    static boolean modpack(ServerLevel level) { return at(level, MODPACK); }
    /** Branches and keepers inside basins, and the new Rootbank, arrived in 1.3. */
    static boolean fallen(ServerLevel level) { return at(level, RELEASE_1_3); }
    static boolean modpackOverworld() {
        Loaded c = current;
        return c != null && has(c.origin, MODPACK);
    }
    static String loadedVersion(ServerLevel level) {
        Loaded c = current;
        return c != null && c.level == level && c.origin >= 0 ? c.version : "legacy (<0.9.1)";
    }

    /** Town rules for a world born with this version: the new style, the 0.9.4 sizes and frequency, or the 0.8.x towns. */
    static VillageSite.Rules rules(int origin) {
        if (has(origin, RELEASE_1_3)) return VillageSite.Rules.REBORN;
        return has(origin, TOWNS) ? VillageSite.Rules.TOWNS : VillageSite.Rules.LEGACY;
    }

    static BasinLayout.WaterRule waterRule(int origin) { return has(origin, MODPACK) ? BasinLayout.WaterRule.TAGS : BasinLayout.WaterRule.PATH; }

    static void unloaded(ServerLevel level) {
        Loaded c = current;
        if (c != null && level == c.level) current = null;
    }

    static void initialSpawn(ServerLevel level) {
        if (level.dimension() == Level.OVERWORLD) {
            var origin = new ExpeditionWorldOrigin(YggdrasilCommon.VERSION);
            origin.setDirty();
            level.getDataStorage().set(TYPE, origin);
            current = new Loaded(level, parse(YggdrasilCommon.VERSION), YggdrasilCommon.VERSION);
            BasinLayout.useRules(rules(current.origin));
            BasinLayout.useWaterRule(waterRule(current.origin));
        }
    }
}
