package forest.yggdrasil;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.event.level.LevelEvent;

/** Record provenance at initial spawn creation only. Opening an existing save must never upgrade its birth version. */
final class ExpeditionWorldOrigin extends SavedData {
    static void initialSpawn(LevelEvent.CreateSpawnPosition event) {
        if (event.getLevel() instanceof ServerLevel level && level.dimension() == Level.OVERWORLD) {
            var origin = new ExpeditionWorldOrigin();
            origin.setDirty();
            level.getDataStorage().set("yggdrasil_world_origin", origin);
        }
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putString("version", "0.9.0");
        return tag;
    }
}
