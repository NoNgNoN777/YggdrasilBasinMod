package forest.yggdrasil;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * The mod version a world was created with, recorded at initial spawn creation only. Opening an existing save never
 * upgrades it. Each expedition feature appears only in worlds born with the version that introduced it, so no
 * structure is ever generated half in old chunks and half in new ones.
 */
final class ExpeditionWorldOrigin extends SavedData {
    private static final String KEY = "yggdrasil_world_origin";
    /** First versions that generate each feature. */
    static final int LANDINGS = code(0, 9, 1), JOURNALS = code(0, 9, 2), CANOPY = code(0, 9, 3), TOWNS = code(0, 9, 4),
        HEARTWOOD = code(1, 1, 0), MODPACK = code(1, 2, 0),
        RELEASE_1_3 = code(1, 3, 0);
    private static final Factory<ExpeditionWorldOrigin> FACTORY = new Factory<>(
        () -> new ExpeditionWorldOrigin(YggdrasilCommon.VERSION),
        (tag, registries) -> new ExpeditionWorldOrigin(tag.getString("version")),
        null);

    /** The loaded Overworld and its birth version, swapped together so a reader never sees one without the other. */
    private record Loaded(ServerLevel level, int origin, String version) {}
    private static volatile Loaded current;
    private final String version;

    private ExpeditionWorldOrigin(String version) { this.version = version; }

    static int code(int major, int minor, int patch) { return major * 1_000_000 + minor * 1_000 + patch; }

    /** "major.minor.patch" as a comparable number, or -1 when it is not one. */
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

    /** Whether a world born with this version (parsed) generates the feature introduced at featureVersion. */
    static boolean has(int origin, int featureVersion) { return origin >= 0 && origin >= featureVersion; }

    static void loaded(ServerLevel level) {
        var origin = level.getDataStorage().get(FACTORY, KEY);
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
    static boolean rooted(ServerLevel level) { return at(level, code(0,9,6)); }
    static boolean spiral(ServerLevel level) { return at(level, code(0,9,5)); }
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

    /** Biome water detection rule for a world born with this version: biome tags (1.2+) or path names only. */
    static BasinLayout.WaterRule waterRule(int origin) { return has(origin, MODPACK) ? BasinLayout.WaterRule.TAGS : BasinLayout.WaterRule.PATH; }

    static void unloaded(ServerLevel level) {
        Loaded c = current;
        if (c != null && level == c.level) current = null;
    }

    static void initialSpawn(ServerLevel level) {
        if (level.dimension() == Level.OVERWORLD) {
            var origin = new ExpeditionWorldOrigin(YggdrasilCommon.VERSION);
            origin.setDirty();
            level.getDataStorage().set(KEY, origin);
            current = new Loaded(level, parse(YggdrasilCommon.VERSION), YggdrasilCommon.VERSION);
            // A new world: nothing has been generated yet, so its basins are planned with this version's rules.
            BasinLayout.useRules(rules(current.origin));
            BasinLayout.useWaterRule(waterRule(current.origin));
        }
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putString("version", version);
        return tag;
    }
}
