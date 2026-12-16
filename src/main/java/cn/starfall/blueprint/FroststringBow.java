package cn.starfall.blueprint;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class FroststringBow extends Item {
    private static final int FULL_DRAW = 32;

    FroststringBow(Properties properties) {
        super(properties);
    }

    public static float charge(int ticks) {
        return Mth.clamp((float) ticks / FULL_DRAW, 0, 1);
    }

    static float launchSpeed(float power) {
        return 3.2F + 3.6F * power;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(player.getItemInHand(hand));
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BOW;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity user) {
        return 72000;
    }

    @Override
    public void onUseTick(Level level, LivingEntity user, ItemStack stack, int remaining) {
        if (!(user instanceof Player player)) return;
        Vec3 velocity = player.getDeltaMovement();
        if (!player.onGround() && !player.isPassenger() && !player.isFallFlying()
                && !player.isInWater() && !player.isInLava() && !player.onClimbable()
                && !player.getAbilities().flying && velocity.y < 0) {
            player.setDeltaMovement(velocity.x, Math.max(-0.10, velocity.y), velocity.z);
            player.resetFallDistance();
        }
        int ticks = getUseDuration(stack, user) - remaining;
        if (level instanceof ServerLevel server && ticks == FULL_DRAW) {
            server.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.9F, 1.7F);
        }
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity user, int remaining) {
        if (!(level instanceof ServerLevel server) || !(user instanceof Player player)) return;
        int ticks = getUseDuration(stack, user) - remaining;
        if (ticks < 4) return;
        float power = charge(ticks);
        FroststringArrow arrow = new FroststringArrow(server, player, power);
        Vec3 direction = player.getLookAngle();
        arrow.shoot(direction.x, direction.y, direction.z, launchSpeed(power), 0);
        if (!server.addFreshEntity(arrow)) return;
        Vec3 muzzle = arrow.position().add(direction.scale(0.9));
        WandererBurst.show(server, WandererBurst.Kind.BOW_RELEASE, muzzle, direction, power);
        stack.hurtAndBreak(power == 1 ? 3 : 1, player, LivingEntity.getSlotForHand(player.getUsedItemHand()));
        server.playSound(null, player.blockPosition(), power == 1 ? SoundEvents.TRIDENT_THUNDER.value() : SoundEvents.ARROW_SHOOT,
                SoundSource.PLAYERS, power == 1 ? 0.8F : 1.0F, power == 1 ? 1.65F : 0.9F + power * 0.35F);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        ItemTooltips.wrapped(tooltip, Component.translatable("item.starfall_blueprint.froststring_bow.desc"), ChatFormatting.GRAY);
    }
}
