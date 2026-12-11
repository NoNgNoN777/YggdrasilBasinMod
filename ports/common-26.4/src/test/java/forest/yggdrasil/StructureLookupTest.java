package forest.yggdrasil;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Optional;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** The structure check may hand the mod a lookup that is not a full registry access. */
class StructureLookupTest {
    private static final HolderGetter.Provider NARROW = new HolderGetter.Provider() {
        @Override
        public <T> Optional<? extends HolderGetter<T>> lookup(ResourceKey<? extends Registry<? extends T>> key) {
            return Optional.empty();
        }
    };

    @AfterEach
    void restore() {
        Worldgen.overworldRegistries = null;
    }

    @Test
    void theHolderIsStillFoundThroughTheOverworldRegistries() {
        var access = TestWorld.registries();
        var stronghold = access.lookupOrThrow(Registries.STRUCTURE).getOrThrow(BuiltinStructures.STRONGHOLD).value();
        Worldgen.overworldRegistries = null;
        assertNull(Worldgen.findStructureHolder(NARROW, stronghold));
        Worldgen.overworldRegistries = access;
        assertEquals(Optional.of(BuiltinStructures.STRONGHOLD),
            Worldgen.findStructureHolder(NARROW, stronghold).unwrapKey());
    }
}
