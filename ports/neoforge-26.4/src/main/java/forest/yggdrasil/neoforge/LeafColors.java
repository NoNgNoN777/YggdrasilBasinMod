package forest.yggdrasil.neoforge;

import forest.yggdrasil.BranchKeeper;
import forest.yggdrasil.BranchKeeperRenderer;
import forest.yggdrasil.YggdrasilCommon;
import java.util.List;
import net.minecraft.client.color.block.BlockTintSources;
import net.minecraft.client.core.registries.ClientRegistries;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.registries.RegisterEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

/** NeoForge 26.4 client-only foliage tint registration. Never loaded on a dedicated server. */
@EventBusSubscriber(modid = YggdrasilCommon.MOD_ID, value = Dist.CLIENT)
public final class LeafColors {
    @SubscribeEvent
    public static void renderers(RegisterEvent event) {
        event.register(ClientRegistries.ENTITY_RENDERER,
            Identifier.fromNamespaceAndPath(YggdrasilCommon.MOD_ID, "branch_keeper"),
            () -> (EntityRendererProvider<BranchKeeper>) BranchKeeperRenderer::new);
    }

    @SubscribeEvent
    public static void blockTintSources(RegisterColorHandlersEvent.BlockTintSources event) {
        event.register(List.of(BlockTintSources.foliage()), YggdrasilCommon.leaves());
    }
}
