package forest.yggdrasil.fabric.mixin;

import forest.yggdrasil.YggdrasilCommon;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.ServerLevelData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Records yggdrasil_world_origin ONLY when a brand-new world creates its initial spawn,
 * matching NeoForge's LevelEvent.CreateSpawnPosition. ServerWorldEvents.LOAD is never
 * used to stamp an origin, so existing saves without yggdrasil_world_origin keep LEGACY rules.
 */
@Mixin(MinecraftServer.class)
abstract class FabricInitialSpawnMixin {
    @Inject(method = "setInitialSpawn", at = @At("HEAD"))
    private static void yggdrasil$initialSpawn(ServerLevel level, ServerLevelData levelData,
                                               boolean bonusChest, boolean debug, CallbackInfo ci) {
        YggdrasilCommon.onInitialSpawn(level);
    }
}
