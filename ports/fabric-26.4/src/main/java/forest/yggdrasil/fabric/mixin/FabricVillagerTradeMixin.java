package forest.yggdrasil.fabric.mixin;

import forest.yggdrasil.ExpeditionMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.trading.MerchantOffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Minecraft 26.4 journeyman (level 3) cartographer trade hook for ExpeditionMap.
 * Guards against duplicate offers when trades are refreshed or reloaded.
 */
@Mixin(Villager.class)
abstract class FabricVillagerTradeMixin {
    @Inject(method = "updateTrades", at = @At("RETURN"))
    private void yggdrasil$expeditionMapTrade(ServerLevel level, CallbackInfo ci) {
        Villager self = (Villager) (Object) this;
        var data = self.getVillagerData();
        if (data.level() != 3 || !data.profession().is(VillagerProfession.CARTOGRAPHER)) return;
        var expectedName = Component.translatable("item.yggdrasil.expedition_map");
        for (MerchantOffer existing : self.getOffers()) {
            if (expectedName.equals(existing.getResult().get(DataComponents.ITEM_NAME))) return;
        }
        MerchantOffer offer = ExpeditionMap.createOffer(self, self.getRandom());
        if (offer != null) self.getOffers().add(offer);
    }
}
