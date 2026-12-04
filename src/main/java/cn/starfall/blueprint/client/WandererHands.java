package cn.starfall.blueprint.client;

import cn.starfall.blueprint.ExcaliburPro;
import cn.starfall.blueprint.FroststringBow;
import cn.starfall.blueprint.WandererWeapons;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;

final class WandererHands implements IClientItemExtensions {
    @Override
    public boolean applyForgeHandTransform(PoseStack pose, LocalPlayer player, HumanoidArm arm, ItemStack stack,
                                           float partialTick, float equip, float swing) {
        int side = arm == HumanoidArm.RIGHT ? 1 : -1;
        boolean using = player.isUsingItem() && player.getUseItem() == stack;
        float age = player.tickCount + partialTick;
        float charge = using ? FroststringBow.charge(player.getTicksUsingItem()) : 0;
        float raise = using ? Mth.clamp((player.getTicksUsingItem() + partialTick) / 7F, 0, 1) : 0;
        raise = raise * raise * (3 - 2 * raise);
        float swingArc = Mth.sin(Mth.sqrt(swing) * Mth.PI);
        float tension = using ? Mth.sin(age * 0.84F) * 0.011F * charge * charge : 0;
        pose.translate(side * (0.52 - raise * 0.24), -0.49 + raise * 0.22 - equip * 0.52 + tension, -0.76 + raise * 0.03);
        pose.mulPose(Axis.ZP.rotationDegrees(side * (-12 + raise * 10)));
        pose.mulPose(Axis.YP.rotationDegrees(side * -17 * (1 - raise) - raise * 76));
        pose.mulPose(Axis.XP.rotationDegrees(-9 + raise * 7 + swingArc * 13));
        return true;
    }

    static void chargeEffect(RenderHandEvent event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || !player.isUsingItem() || player.getUsedItemHand() != event.getHand()) return;
        ItemStack item = event.getItemStack();
        boolean bow = item.is(WandererWeapons.BOW.get());
        if (!bow && !item.is(WandererWeapons.SWORD.get())) return;
        float strength = charge(bow, player.getTicksUsingItem());
        if (strength < 0.1F) return;
        HumanoidArm arm = event.getHand() == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
        int side = arm == HumanoidArm.RIGHT ? 1 : -1;
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        if (bow) {
            pose.translate(side * 0.19, -0.21, -0.94);
        } else {
            ExcaliburHands.chargingPose(pose, side, ExcaliburHands.chargeTime(player, event.getPartialTick()),
                    player.tickCount + event.getPartialTick(), event.getEquipProgress());
            pose.translate(side * 0.03, 0.58, -0.28);
        }
        WandererEffects.charge(pose, event.getMultiBufferSource(), strength, player.tickCount + event.getPartialTick(), bow);
        pose.popPose();
    }

    private static float charge(boolean bow, int ticks) {
        return bow ? FroststringBow.charge(ticks) : ExcaliburPro.charge(ticks);
    }
}
