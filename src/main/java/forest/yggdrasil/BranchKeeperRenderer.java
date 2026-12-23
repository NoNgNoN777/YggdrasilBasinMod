package forest.yggdrasil;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.VillagerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

/** Client only: the villager's shape with the keeper's own texture. Loader client code is the only thing that names it. */
public final class BranchKeeperRenderer extends MobRenderer<BranchKeeper, VillagerModel<BranchKeeper>> {
    private static final ResourceLocation TEXTURE =
        ResourceLocation.fromNamespaceAndPath("yggdrasil", "textures/entity/branch_keeper.png");

    public BranchKeeperRenderer(EntityRendererProvider.Context context) {
        super(context, new VillagerModel<>(context.bakeLayer(ModelLayers.VILLAGER)), 0.5F);
    }

    @Override
    public ResourceLocation getTextureLocation(BranchKeeper keeper) { return TEXTURE; }

    @Override
    protected void scale(BranchKeeper keeper, PoseStack pose, float partialTick) { pose.scale(0.9375F, 0.9375F, 0.9375F); }
}
