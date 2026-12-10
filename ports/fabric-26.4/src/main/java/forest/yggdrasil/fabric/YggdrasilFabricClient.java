package forest.yggdrasil.fabric;

import forest.yggdrasil.YggdrasilCommon;
import java.util.List;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.BlockColorRegistry;
import net.minecraft.client.color.block.BlockTintSources;

/** Fabric 26.4 client-only entrypoint. Never loaded on a dedicated server. */
public final class YggdrasilFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        BlockColorRegistry.register(List.of(BlockTintSources.foliage()), YggdrasilCommon.leaves());
    }
}
