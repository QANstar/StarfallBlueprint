package cn.starfall.blueprint.mixin.client;

import cn.starfall.blueprint.client.PlayerRenderVisibility;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Suppress the whole hand pass before custom arms/items can bypass RenderHandEvent. */
@Mixin(value = GameRenderer.class, priority = 2000)
public abstract class GameRendererMixin {
    @Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true)
    private void starfall$hideHands(Camera camera, float partialTick, Matrix4f matrix, CallbackInfo ci) {
        if (PlayerRenderVisibility.hideHands()) ci.cancel();
    }
}
