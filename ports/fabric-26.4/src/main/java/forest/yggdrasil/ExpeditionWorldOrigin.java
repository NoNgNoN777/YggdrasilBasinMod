package forest.yggdrasil;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * Minecraft 26.4 SavedDataType/Codec port of ExpeditionWorldOrigin.
 * Preserves the exact saved data name ("yggdrasil_world_origin") and "version" field.
 */
final class ExpeditionWorldOrigin extends SavedData {
    private static final Identifier KEY = Identifier.withDefaultNamespace("yggdrasil_world_origin");
    static final int LANDINGS = code(0, 9, 1), JOURNALS = code(0, 9, 2), CANOPY = code(0, 9, 3), TOWNS = code(0, 9, 4);

    private static final Codec<ExpeditionWorldOrigin> CODEC = RecordCodecBuilder.create(i -> i.group(
        Codec.STRING.optionalFieldOf("version", "").forGetter(o -> o.version)
    ).apply(i, ExpeditionWorldOrigin::new));

    private static final SavedDataType<ExpeditionWorldOrigin> TYPE = new SavedDataType<>(
        KEY, () -> new ExpeditionWorldOrigin(YggdrasilCommon.VERSION), CODEC, null);

    private record Loaded(ServerLevel level, int origin) {}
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

    static void loaded(ServerLevel level) {
        var origin = level.getDataStorage().get(TYPE);
        current = new Loaded(level, origin == null ? -1 : parse(origin.version));
        BasinLayout.useRules(rules(current.origin));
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

    static VillageSite.Rules rules(int origin) { return has(origin, TOWNS) ? VillageSite.Rules.TOWNS : VillageSite.Rules.LEGACY; }

    static void unloaded(ServerLevel level) {
        Loaded c = current;
        if (c != null && level == c.level) current = null;
    }

    static void initialSpawn(ServerLevel level) {
        if (level.dimension() == Level.OVERWORLD) {
            var origin = new ExpeditionWorldOrigin(YggdrasilCommon.VERSION);
            origin.setDirty();
            level.getDataStorage().set(TYPE, origin);
            current = new Loaded(level, parse(YggdrasilCommon.VERSION));
            BasinLayout.useRules(rules(current.origin));
        }
    }
}
