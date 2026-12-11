package forest.yggdrasil.fabric.mixin;

import forest.yggdrasil.ExpeditionMap;
import forest.yggdrasil.ExpeditionTrade;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Minecraft 26.4 journeyman (level 3) cartographer trade hook for ExpeditionMap.
 */
@Mixin(Villager.class)
abstract class FabricVillagerTradeMixin {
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

        ExpeditionTrade.replaceOne(self.getOffers(), before, self.getRandom(),
            () -> ExpeditionMap.createOffer(self, self.getRandom()));
    }
}
