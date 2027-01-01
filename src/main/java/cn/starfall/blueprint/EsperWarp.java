package cn.starfall.blueprint;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.*;
import net.minecraft.sounds.SoundEvents;

final class EsperWarp {
    static boolean cast(ServerPlayer p, int level) {
        var world = p.serverLevel();
        Vec3 from = EsperProjection.eye(p), axis = EsperProjection.look(p);
        Vec3 side = new Vec3(-axis.z, 0, axis.x).normalize();
        if (side.lengthSqr() < .01) side = new Vec3(1, 0, 0);
        int half = 1 + (level - 1) / 2;
        int length = 8 + level * 4;
        Set<BlockPos> cells = new LinkedHashSet<>();
        Vec3 end = from;
        // Half-block steps keep diagonal slices continuous. Preserve near-to-far excavation order.
        for (double d = 1; d <= length; d += .5) {
            Vec3 point = from.add(axis.scale(d));
            if (!world.hasChunkAt(BlockPos.containing(point)) || !world.isInWorldBounds(BlockPos.containing(point))) break;
            end = point;
            for (double offset = -half; offset <= half; offset += .5)
                cells.add(BlockPos.containing(point.add(side.scale(offset))));
        }
        if (cells.isEmpty()) return false;
        EsperCollapse.enqueueSlice(p, cells, level, true);
        Vec3 stop = end;
        // Test parallel strips instead of inflating the ray vertically as the ability grows.
        for (var target : world.getEntitiesOfClass(LivingEntity.class, new AABB(from, stop).inflate(half + 1),
                e -> EsperEffects.canAffect(p, e))) {
            var box = target.getBoundingBox().inflate(.5);
            for (int offset = -half; offset <= half; offset++) {
                Vec3 shift = side.scale(offset);
                if (!box.contains(from.add(shift)) && box.clip(from.add(shift), stop.add(shift)).isEmpty()) continue;
                target.hurt(p.damageSources().playerAttack(p), PhaseGear.damage(p,10 + level * 4));
                EsperNetworking.fracture(world, EsperNetworking.Pattern.TARGET_SLASH,
                        target.getBoundingBox().getCenter(), axis, 1.3F, 18);
                break;
            }
        }
        EsperNetworking.fracture(world, EsperNetworking.Pattern.WARP, from, axis, (float)from.distanceTo(end), 14 + half);
        EsperEffects.sound(world, from, SoundEvents.TRIDENT_RIPTIDE_3.value(), 1.55F);
        EsperEffects.sound(world, end, SoundEvents.GLASS_BREAK, .72F);
        return true;
    }
    private EsperWarp() {}
}
