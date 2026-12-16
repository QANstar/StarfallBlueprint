package cn.starfall.blueprint;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class ExcaliburPro extends SwordItem {
    private static final int MIN_CHARGE = 10;
    private static final int FULL_CHARGE = 40;

    public static float charge(int ticks) {
        return Mth.clamp((float) ticks / FULL_CHARGE, 0, 1);
    }

    ExcaliburPro(Properties properties) {
        super(Tiers.NETHERITE, properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.getCooldowns().isOnCooldown(this)) return InteractionResultHolder.fail(stack);
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.SPEAR;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity user) {
        return 72000;
    }

    @Override
    public void onUseTick(Level level, LivingEntity user, ItemStack stack, int remaining) {
        int ticks = getUseDuration(stack, user) - remaining;
        if (level instanceof ServerLevel && user instanceof Player player && ticks == FULL_CHARGE) {
            BlackDogWeapons.sound(player, SoundEvents.BEACON_POWER_SELECT, 1.0F, 1.3F);
        }
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity user, int remaining) {
        if (!(level instanceof ServerLevel server) || !(user instanceof Player player)
                || player.getCooldowns().isOnCooldown(this)) return;
        int ticks = getUseDuration(stack, user) - remaining;
        if (ticks < MIN_CHARGE) return;
        float power = Mth.clamp((float) (ticks - MIN_CHARGE) / (FULL_CHARGE - MIN_CHARGE), 0, 1);
        fire(server, player, power);
        player.getCooldowns().addCooldown(this, 30 + Math.round(30 * power));
        InteractionHand hand = player.getUsedItemHand();
        player.swing(hand, true);
        stack.hurtAndBreak(2 + Math.round(3 * power), player, LivingEntity.getSlotForHand(hand));
    }

    static void fire(ServerLevel level, Player player, float power) {
        Vec3 from = player.getEyePosition();
        Vec3 direction = player.getLookAngle();
        double range = 24 + 32 * power;
        Vec3 limit = from;
        for (double distance = 0.5; distance <= range; distance += 0.5) {
            Vec3 sample = from.add(direction.scale(distance));
            BlockPos pos = BlockPos.containing(sample);
            if (!level.hasChunkAt(pos) || !level.getWorldBorder().isWithinBounds(pos)) break;
            limit = sample;
        }
        HitResult wall = level.clip(new ClipContext(from, limit, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        Vec3 end = wall.getLocation();
        double nearest = from.distanceToSqr(end);
        LivingEntity direct = null;
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, new AABB(from, end).inflate(0.6),
                candidate -> canHit(player, candidate))) {
            AABB bounds = target.getBoundingBox();
            Vec3 contact = bounds.contains(from) ? from : bounds.clip(from, end).orElse(null);
            if (contact == null || from.distanceToSqr(contact) >= nearest) continue;
            direct = target;
            nearest = from.distanceToSqr(contact);
        }
        if (direct != null) end = from.add(direction.scale(Math.sqrt(nearest)));

        Vec3 muzzle = from.add(direction.scale(Math.min(0.8, from.distanceTo(end))));
        WandererBurst.show(level, WandererBurst.Kind.SWORD_BEAM, muzzle, end.subtract(muzzle), power);
        BlackDogWeapons.sound(player, SoundEvents.WARDEN_SONIC_BOOM, 1.5F, 0.85F);
        if (direct == null) return;

        double radius = 4 + 3 * power;
        direct.hurt(level.damageSources().playerAttack(player), 12 + 20 * power);
        WandererBurst.show(level, WandererBurst.Kind.SWORD_IMPACT, end, direction, power);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, new AABB(end, end).inflate(radius),
                candidate -> canHit(player, candidate))) {
            if (target == direct) continue;
            Vec3 center = target.getBoundingBox().getCenter();
            double distance = end.distanceTo(center);
            if (distance > radius || level.clip(new ClipContext(end, center, ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, player)).getType() != HitResult.Type.MISS) continue;
            float splash = (float) ((8 + 14 * power) * (1 - 0.65 * distance / radius));
            target.hurt(level.damageSources().playerAttack(player), splash);
        }
    }

    private static boolean canHit(Player owner, LivingEntity target) {
        return target != owner && target.isAlive() && target.isPickable() && !target.isSpectator()
                && !owner.isAlliedTo(target) && (!(target instanceof Player other) || owner.canHarmPlayer(other));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        ItemTooltips.wrapped(tooltip, Component.translatable("item.starfall_blueprint.excalibur_pro.desc"), ChatFormatting.GRAY);
    }
}
