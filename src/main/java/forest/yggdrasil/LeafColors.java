package forest.yggdrasil;

import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.world.level.FoliageColor;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

@EventBusSubscriber(modid = "yggdrasil", value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class LeafColors {
    @SubscribeEvent
    public static void blocks(RegisterColorHandlersEvent.Block event) {
        event.register((state, level, pos, tint) -> level == null || pos == null
            ? FoliageColor.getDefaultColor() : BiomeColors.getAverageFoliageColor(level, pos), Yggdrasil.LEAVES.get());
    }

    @SubscribeEvent
    public static void items(RegisterColorHandlersEvent.Item event) {
        event.register((stack, tint) -> FoliageColor.getDefaultColor(), Yggdrasil.LEAVES.get());
    }
}
