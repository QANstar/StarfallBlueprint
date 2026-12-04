package cn.starfall.blueprint.client;

import cn.starfall.blueprint.StarfallBlueprint;
import cn.starfall.blueprint.WhiteDevil;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.resources.ResourceLocation;

final class WhiteDevilRenderer extends MobRenderer<WhiteDevil, WhiteDevilModel> {
    static final ModelLayerLocation LAYER = new ModelLayerLocation(StarfallBlueprint.id("white_devil"), "main");
    private static final ResourceLocation TEXTURE = StarfallBlueprint.id("textures/entity/white_devil.png");
    private static final RenderType GLOW = RenderType.eyes(StarfallBlueprint.id("textures/entity/white_devil_glow.png"));

    WhiteDevilRenderer(EntityRendererProvider.Context context) {
        super(context, new WhiteDevilModel(context.bakeLayer(LAYER)), 0.48F);
        addLayer(new ItemInHandLayer<>(this, context.getItemInHandRenderer()));
        addLayer(new EyesLayer<>(this) {
            @Override public RenderType renderType() { return GLOW; }
        });
    }

    @Override public ResourceLocation getTextureLocation(WhiteDevil entity) { return TEXTURE; }

    @Override protected float getFlipDegrees(WhiteDevil entity) { return 0; }
}
