package forest.yggdrasil;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.event.level.LevelEvent;

/** Record provenance at initial spawn creation only. Opening an existing save must never upgrade its birth version. */
final class ExpeditionWorldOrigin extends SavedData {
    private static final String KEY = "yggdrasil_world_origin";
    private static final Factory<ExpeditionWorldOrigin> FACTORY = new Factory<>(
        () -> new ExpeditionWorldOrigin("0.9.1"), (tag, registries) -> new ExpeditionWorldOrigin(tag.getString("version")));
    private static volatile ServerLevel eligibleLevel;
    private final String version;

    private ExpeditionWorldOrigin(String version) { this.version = version; }

    static void loaded(ServerLevel level) {
        var origin = level.getDataStorage().get(FACTORY, KEY);
        eligibleLevel = origin != null && origin.version.startsWith("0.9.") ? level : null;
    }

    static boolean eligible(ServerLevel level) { return eligibleLevel == level; }

    static void initialSpawn(LevelEvent.CreateSpawnPosition event) {
        if (event.getLevel() instanceof ServerLevel level && level.dimension() == Level.OVERWORLD) {
            var origin = new ExpeditionWorldOrigin("0.9.1");
            origin.setDirty();
            level.getDataStorage().set(KEY, origin);
            eligibleLevel = level;
        }
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putString("version", version);
        return tag;
    }
}
