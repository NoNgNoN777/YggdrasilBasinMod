package forest.yggdrasil;

import java.util.List;
import java.util.stream.Stream;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.RegistryDataLoader;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.tags.TagLoader;

/** The vanilla registries as a server loads them, without starting a server. */
final class TestWorld {
    private static RegistryAccess.Frozen access;

    static synchronized RegistryAccess.Frozen registries() {
        if (access == null) {
            SharedConstants.tryDetectVersion();
            Bootstrap.bootStrap();
            // A loader may leave the built-in registries open until its own start-up; tags can only be bound when frozen.
            BuiltInRegistries.REGISTRY.forEach(net.minecraft.core.Registry::freeze);
            var resources = new MultiPackResourceManager(PackType.SERVER_DATA,
                List.of(ServerPacksSource.createVanillaPackSource().fullResources()));
            RegistryAccess.Frozen builtIn = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
            var tags = TagLoader.loadTagsForExistingRegistries(resources, builtIn);
            var world = RegistryDataLoader.load(resources, TagLoader.buildUpdatedLookups(builtIn, tags),
                RegistryDataLoader.WORLD_REGISTRIES, Runnable::run).join();
            tags.forEach(net.minecraft.core.Registry.PendingTags::apply);
            access = new RegistryAccess.ImmutableRegistryAccess(
                Stream.concat(builtIn.registries(), world.registries()).map(RegistryAccess.RegistryEntry::value).toList()).freeze();
            // Items get their default components only now; without them an ItemStack cannot be made.
            BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(access).forEach(pending -> pending.apply());
        }
        return access;
    }
}
