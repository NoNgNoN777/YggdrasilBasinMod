package forest.yggdrasil.fabric;

import forest.yggdrasil.YggdrasilCommon;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.world.level.FoliageColor;

/** Fabric 1.21.1 client-only entrypoint. Never loaded on a dedicated server. */
public final class YggdrasilFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ColorProviderRegistry.BLOCK.register((state, level, pos, tint) -> level == null || pos == null
            ? FoliageColor.getDefaultColor() : BiomeColors.getAverageFoliageColor(level, pos), YggdrasilCommon.leaves());
        ColorProviderRegistry.ITEM.register((stack, tint) -> FoliageColor.getDefaultColor(), YggdrasilCommon.leaves());
    }
}
