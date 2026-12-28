package forest.yggdrasil;

import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.npc.VillagerModel;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.VillagerRenderState;
import net.minecraft.resources.Identifier;

/** Client only: the villager's shape with the keeper's own texture. Loader client code is the only thing that names it. */
public final class BranchKeeperRenderer extends MobRenderer<BranchKeeper, VillagerRenderState, VillagerModel> {
    private static final Identifier TEXTURE =
        Identifier.fromNamespaceAndPath("yggdrasil", "textures/entity/branch_keeper.png");

    public BranchKeeperRenderer(EntityRendererProvider.Context context) {
        super(context, new VillagerModel(context.bakeLayer(ModelLayers.VILLAGER)), 0.5F);
    }

    @Override
    public VillagerRenderState createRenderState() { return new VillagerRenderState(); }

    @Override
    public Identifier getTextureLocation(VillagerRenderState state) { return TEXTURE; }
}
