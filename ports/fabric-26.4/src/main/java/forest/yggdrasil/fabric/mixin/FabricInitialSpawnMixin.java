package forest.yggdrasil.fabric.mixin;

import forest.yggdrasil.YggdrasilCommon;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.progress.LevelLoadListener;
import net.minecraft.world.level.storage.ServerLevelData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Minecraft 26.4 initial spawn hook: stamps yggdrasil_world_origin only on brand-new world creation. */
@Mixin(MinecraftServer.class)
abstract class FabricInitialSpawnMixin {
    @Inject(method = "setInitialSpawn", at = @At("HEAD"))
    private static void yggdrasil$initialSpawn(ServerLevel level, ServerLevelData levelData,
                                               boolean bonusChest, boolean debug,
                                               LevelLoadListener loadListener, CallbackInfo ci) {
        YggdrasilCommon.onInitialSpawn(level);
    }
}
