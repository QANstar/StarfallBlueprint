package cn.starfall.blueprint.client;

import cn.starfall.blueprint.ExcaliburPro;
import cn.starfall.blueprint.WandererWeapons;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;

final class ExcaliburHands implements IClientItemExtensions {
    static final ExcaliburHands INSTANCE = new ExcaliburHands();
    private static final float SWING_TICKS = 5;
    private static final float RECOVER_TICKS = 9;

    private LocalPlayer player;
    private boolean cooling;
    private InteractionHand lastChargeHand;
    private InteractionHand releaseHand;
    private int releaseTick;
    private int lastChargeTicks;
    private float releaseChargeTime;

    void tick(ClientTickEvent.Post event) {
        LocalPlayer current = Minecraft.getInstance().player;
        if (current != player) {
            player = current;
            cooling = false;
            lastChargeHand = null;
            releaseHand = null;
            lastChargeTicks = 0;
        }
        if (player == null) return;
        var sword = WandererWeapons.SWORD.get();
        if (player.isUsingItem() && player.getUseItem().is(sword)) {
            lastChargeHand = player.getUsedItemHand();
            lastChargeTicks = player.getTicksUsingItem();
        }
        boolean onCooldown = player.getCooldowns().isOnCooldown(sword);
        // The server starts cooldown only after a beam fires.
        if (onCooldown && !cooling && lastChargeHand != null && player.getItemInHand(lastChargeHand).is(sword)) {
            releaseHand = lastChargeHand;
            releaseTick = player.tickCount;
            releaseChargeTime = lastChargeTicks;
            lastChargeHand = null;
        }
        cooling = onCooldown;
        if (releaseHand != null && (player.tickCount - releaseTick >= SWING_TICKS + RECOVER_TICKS
                || !player.getItemInHand(releaseHand).is(sword))) {
            releaseHand = null;
        }
    }

    @Override
    public boolean applyForgeHandTransform(PoseStack pose, LocalPlayer player, HumanoidArm arm, ItemStack stack,
                                          float partialTick, float equip, float swing) {
        int side = arm == HumanoidArm.RIGHT ? 1 : -1;
        InteractionHand hand = arm == player.getMainArm() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        float age = player.tickCount + partialTick;
        if (releaseHand == hand && player == this.player) {
            float elapsed = Math.max(0, age - releaseTick);
            if (elapsed < SWING_TICKS) {
                float cut = ease(elapsed / SWING_TICKS);
                float raise = chargeRaise(releaseChargeTime);
                swingPose(pose, side, raise, cut, equip);
            } else {
                float recover = ease((elapsed - SWING_TICKS) / RECOVER_TICKS);
                idleAnchor(pose, side, equip);
                followThrough(pose, side, 1 - recover);
            }
            return true;
        }
        if (player.isUsingItem() && player.getUsedItemHand() == hand) {
            chargingPose(pose, side, chargeTime(player, partialTick), age, equip);
            return true;
        }
        return false;
    }

    static float chargeTime(LocalPlayer player, float partialTick) {
        return player.getTicksUsingItem() + partialTick;
    }

    static void chargingPose(PoseStack pose, int side, float ticks, float age, float equip) {
        float raise = chargeRaise(ticks);
        float power = ExcaliburPro.charge((int) ticks);
        idleAnchor(pose, side, equip);
        pose.translate(-side * 0.24 * raise, 0.24 * raise + Mth.sin(age * 0.8F) * 0.012F * power, -0.22 * raise);
        pose.mulPose(Axis.ZP.rotationDegrees(side * 32 * raise));
        pose.mulPose(Axis.XP.rotationDegrees(19 * raise));
    }

    private static void swingPose(PoseStack pose, int side, float raise, float cut, float equip) {
        idleAnchor(pose, side, equip);
        float windup = raise * (1 - cut);
        pose.translate(-side * 0.24 * windup, 0.24 * windup, -0.22 * windup);
        pose.mulPose(Axis.ZP.rotationDegrees(side * 32 * windup));
        pose.mulPose(Axis.XP.rotationDegrees(19 * windup));
        followThrough(pose, side, cut);
    }

    private static void followThrough(PoseStack pose, int side, float cut) {
        pose.translate(-side * 0.44 * cut, -0.17 * cut, -0.17 * cut);
        pose.mulPose(Axis.YP.rotationDegrees(side * 29 * cut));
        pose.mulPose(Axis.XP.rotationDegrees(-29 * cut));
        pose.mulPose(Axis.ZP.rotationDegrees(side * 66 * cut));
    }

    private static void idleAnchor(PoseStack pose, int side, float equip) {
        pose.translate(side * 0.56, -0.52 - equip * 0.6, -0.72);
    }

    private static float chargeRaise(float ticks) {
        return ease(ticks / 9);
    }

    private static float ease(float time) {
        float t = Mth.clamp(time, 0, 1);
        return t * t * (3 - 2 * t);
    }
}
