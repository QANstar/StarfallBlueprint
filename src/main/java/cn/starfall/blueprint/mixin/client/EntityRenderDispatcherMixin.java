package cn.starfall.blueprint.mixin.client;

import cn.starfall.blueprint.client.PlayerRenderVisibility;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Runs before model replacements (including YSM), shadows, names and debug hitboxes. */
@Mixin(value = EntityRenderDispatcher.class, priority = 2000)
public abstract class EntityRenderDispatcherMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void starfall$hidePlayer(Entity entity, double x, double y, double z, float yaw,
                                    float partialTick, PoseStack pose, MultiBufferSource buffers,
                                    int light, CallbackInfo ci) {
        if (PlayerRenderVisibility.hideEntity(entity)) {
            PlayerRenderVisibility.hidden(entity);
            ci.cancel();
        }
    }
}
