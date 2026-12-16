package cn.starfall.blueprint;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class FlashfangDagger extends SwordItem {
    private static final double RANGE = 12;
    private static final double STEP = 0.25;
    private static final int COOLDOWN = 26;
    private static final int HIT_COOLDOWN = 12;

    FlashfangDagger(Properties properties) {
        super(Tiers.DIAMOND, properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isSpectator() || player.isPassenger() || player.isFallFlying() || player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.fail(stack);
        }
        if (level instanceof ServerLevel server) {
            Dash route = trace(server, player);
            Vec3 start = player.position();
            if (start.equals(route.end()) && route.target() == null) return InteractionResultHolder.fail(stack);

            Vec3 effectOrigin = start.add(0, player.getBbHeight() * 0.53, 0);
            Vec3 travel = route.end().subtract(start);
            player.teleportTo(route.end().x, route.end().y, route.end().z);
            if (travel.lengthSqr() > 0.01) {
                WandererBurst.show(server, WandererBurst.Kind.DAGGER_DASH, effectOrigin, travel, 1);
            }
            LivingEntity target = route.target();
            boolean hit = target != null && target.hurt(server.damageSources().playerAttack(player), 12);
            if (hit) {
                WandererBurst.show(server, WandererBurst.Kind.DAGGER_CUT, target.getBoundingBox().getCenter(), route.direction(), 1);
                server.playSound(null, target.blockPosition(), SoundEvents.TRIDENT_HIT, SoundSource.PLAYERS, 0.8F, 1.58F);
            }
            server.playSound(null, player.blockPosition(), SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 0.65F, 1.45F);
            player.getCooldowns().addCooldown(this, hit ? HIT_COOLDOWN : COOLDOWN);
            player.swing(hand, true);
            stack.hurtAndBreak(hit ? 2 : 1, player, LivingEntity.getSlotForHand(hand));
        }
        return InteractionResultHolder.consume(stack);
    }

    private static Dash trace(ServerLevel level, Player player) {
        Vec3 direction = Vec3.directionFromRotation(0, player.getYRot());
        Vec3 start = player.position();
        AABB body = player.getBoundingBox();
        var targets = level.getEntitiesOfClass(LivingEntity.class, body.expandTowards(direction.scale(RANGE)).inflate(0.3),
                target -> target != player && target.isAlive() && target.isPickable() && !target.isSpectator()
                        && !player.isAlliedTo(target) && !target.isAlliedTo(player)
                        && (!(target instanceof Player other) || player.canHarmPlayer(other)));
        Vec3 lastSafe = start;
        for (double distance = STEP; distance <= RANGE; distance += STEP) {
            Vec3 offset = direction.scale(distance);
            AABB next = body.move(offset);
            if (!level.getWorldBorder().isWithinBounds(next) || !chunksLoaded(level, next) || !level.noBlockCollision(player, next)) break;

            Vec3 attackFrom = body.getCenter().add(lastSafe.subtract(start));
            LivingEntity closest = null;
            double closestDistance = Double.POSITIVE_INFINITY;
            for (LivingEntity target : targets) {
                AABB bounds = target.getBoundingBox();
                if (!next.inflate(0.24, 0, 0.24).intersects(bounds)) continue;
                Vec3 center = bounds.getCenter();
                double distanceToTarget = attackFrom.distanceToSqr(center);
                if (distanceToTarget < closestDistance && level.clip(new ClipContext(attackFrom, center,
                        ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS) {
                    closest = target;
                    closestDistance = distanceToTarget;
                }
            }
            if (closest != null) return new Dash(lastSafe, direction, closest);
            if (!level.noCollision(player, next)) break;
            lastSafe = start.add(offset);
        }
        return new Dash(lastSafe, direction, null);
    }

    private static boolean chunksLoaded(ServerLevel level, AABB box) {
        return level.hasChunkAt(BlockPos.containing(box.minX, box.minY, box.minZ))
                && level.hasChunkAt(BlockPos.containing(box.minX, box.minY, box.maxZ))
                && level.hasChunkAt(BlockPos.containing(box.maxX, box.minY, box.minZ))
                && level.hasChunkAt(BlockPos.containing(box.maxX, box.minY, box.maxZ));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        ItemTooltips.wrapped(tooltip, Component.translatable("item.starfall_blueprint.flashfang_dagger.desc"), ChatFormatting.GRAY);
    }

    private record Dash(Vec3 end, Vec3 direction, LivingEntity target) {}
}
