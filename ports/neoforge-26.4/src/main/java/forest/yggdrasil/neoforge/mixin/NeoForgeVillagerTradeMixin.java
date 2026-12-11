package forest.yggdrasil.neoforge.mixin;

import forest.yggdrasil.ExpeditionMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.trading.MerchantOffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Minecraft 26.4 journeyman (level 3) cartographer trade hook for ExpeditionMap (NeoForge 26.4).
 * Exact parity with Fabric 26.4 and 1.21.1: 2/4 (50%) chance to replace one newly added level-3 offer.
 */
@Mixin(Villager.class)
abstract class NeoForgeVillagerTradeMixin {
    @Unique
    private int yggdrasil$offersBefore = -1;

    @Inject(method = "updateTrades", at = @At("HEAD"))
    private void yggdrasil$captureOffersBefore(ServerLevel level, CallbackInfo ci) {
        Villager self = (Villager) (Object) this;
        this.yggdrasil$offersBefore = self.getOffers().size();
    }

    @Inject(method = "updateTrades", at = @At("RETURN"))
    private void yggdrasil$expeditionMapTrade(ServerLevel level, CallbackInfo ci) {
        int before = this.yggdrasil$offersBefore;
        this.yggdrasil$offersBefore = -1;
        if (before < 0) return;

        Villager self = (Villager) (Object) this;
        var data = self.getVillagerData();
        if (data.level() != 3 || !data.profession().is(VillagerProfession.CARTOGRAPHER)) return;

        int added = self.getOffers().size() - before;
        if (added <= 0) return;

        var expectedName = Component.translatable("item.yggdrasil.expedition_map");
        for (MerchantOffer existing : self.getOffers()) {
            if (expectedName.equals(existing.getResult().get(DataComponents.ITEM_NAME))) return;
        }

        if (self.getRandom().nextInt(4) >= 2) return;

        MerchantOffer offer = ExpeditionMap.createOffer(self, self.getRandom());
        if (offer != null) {
            int slot = before + self.getRandom().nextInt(added);
            self.getOffers().set(slot, offer);
        }
    }
}
