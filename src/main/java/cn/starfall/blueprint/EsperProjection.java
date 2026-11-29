package cn.starfall.blueprint;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/** A server-owned viewpoint; the actual player never changes game mode or leaves their body. */
final class EsperProjection {
    private static final Map<ServerPlayer, View> VIEWS = new WeakHashMap<>();
    private static final class View {
        final ServerLevel world;
        final Vec3 body, origin;
        final boolean noGravity;
        final int level;
        Vec3 eye, movement = Vec3.ZERO;
        float yaw, pitch;
        long heartbeat, lastInput = Long.MIN_VALUE, lastTick = Long.MIN_VALUE;
        View(ServerPlayer p, int level) {
            world = p.serverLevel(); body = p.position(); origin = eye = p.getEyePosition();
            noGravity = p.isNoGravity(); this.level = level;
            yaw = p.getYRot(); pitch = p.getXRot(); heartbeat = world.getGameTime();
        }
    }

    static double range(int level) { return 8 + 8 * Math.clamp(level, 1, Esper.MAX_LEVEL); }
    static boolean active(ServerPlayer p) { return VIEWS.containsKey(p); }
    static Vec3 eye(ServerPlayer p) { var v = VIEWS.get(p); return v == null ? p.getEyePosition() : v.eye; }
    static Vec3 look(ServerPlayer p) {
        var v = VIEWS.get(p);
        return v == null ? p.getLookAngle() : Vec3.directionFromRotation(v.pitch, v.yaw);
    }
    static Vec3 feet(ServerPlayer p) { return eye(p).add(0, -p.getEyeHeight(), 0); }
    static float yaw(ServerPlayer p) { var v = VIEWS.get(p); return v == null ? p.getYRot() : v.yaw; }

    static boolean begin(ServerPlayer p, int level) {
        if (active(p) || !Esper.canCast(p)) return false;
        EsperEffects.stopShift(p, Esper.data(p));
        VIEWS.put(p, new View(p, level));
        Esper.data(p).putBoolean("ProjectionNoGravity", p.isNoGravity());
        p.setNoGravity(true);
        EsperEffects.push(p, Vec3.ZERO);
        sync(p);
        return true;
    }
    static void stop(ServerPlayer p) {
        View v = VIEWS.remove(p);
        if (v == null) return;
        p.setNoGravity(v.noGravity);
        Esper.data(p).remove("ProjectionNoGravity");
        EsperChannel.cancel(p);
        EsperVolley.cancel(p);
        sync(p);
    }
    static void input(ServerPlayer p, EsperNetworking.ViewInput input) {
        View v = VIEWS.get(p);
        if (v == null || !Float.isFinite(input.yaw()) || !Float.isFinite(input.pitch())
                || !Double.isFinite(input.movement().x) || !Double.isFinite(input.movement().y)
                || !Double.isFinite(input.movement().z)) return;
        long now = v.world.getGameTime();
        if (v.lastInput == now) return;
        v.lastInput = v.heartbeat = now;
        v.yaw = net.minecraft.util.Mth.wrapDegrees(input.yaw());
        v.pitch = Math.clamp(input.pitch(), -90, 90);
        Vec3 motion = input.movement();
        // Clients provide a direction, never an arbitrary camera position or speed.
        v.movement = motion.lengthSqr() > 1 ? motion.normalize() : motion;
    }
    static void tick(ServerPlayer p, CompoundTag d) {
        View v = VIEWS.get(p);
        if (v == null) return;
        long now = v.world.getGameTime();
        boolean equipped = false;
        for (int i = 0; i < Esper.SLOTS; i++) equipped |= Esper.slot(d, i) == Esper.Skill.PROJECTION.ordinal();
        if (!Esper.canCast(p) || !d.getBoolean("Mode") || Esper.school(d) != Esper.School.SPACE
                || !equipped || Esper.level(d, Esper.Skill.PROJECTION) != v.level
                || p.serverLevel() != v.world || p.position().distanceToSqr(v.body) > .25
                || now - v.heartbeat > 40 || d.getInt("Power") <= 0) {
            if (Boolean.getBoolean("starfall.projectionPlaytest")) org.slf4j.LoggerFactory.getLogger(EsperProjection.class)
                    .info("Projection invalid: canCast={} mode={} equipped={} distance={} heartbeat={} power={}",
                            Esper.canCast(p), d.getBoolean("Mode"), equipped, p.position().distanceTo(v.body),
                            now - v.heartbeat, d.getInt("Power"));
            stop(p); return;
        }
        if (v.lastTick == now) return;
        v.lastTick = now;
        if (p.position().distanceToSqr(v.body) > .000001) p.teleportTo(v.body.x, v.body.y, v.body.z);
        EsperEffects.push(p, Vec3.ZERO);
        p.resetFallDistance();
        Vec3 next = v.eye.add(now - v.heartbeat <= 12 ? v.movement.scale(.6) : Vec3.ZERO);
        Vec3 offset = next.subtract(v.origin);
        double range = range(v.level);
        if (offset.lengthSqr() > range * range) next = v.origin.add(offset.normalize().scale(range));
        BlockPos pos = BlockPos.containing(next);
        if (v.world.isInWorldBounds(pos) && v.world.hasChunkAt(pos)
                && v.world.getWorldBorder().isWithinBounds(pos) && EsperDomain.allows(v.world, p, next)) v.eye = next;
        if (now % 20 == 0) d.putInt("Power", Math.max(0, d.getInt("Power") - 2));
        sync(p);
    }
    static boolean blink(ServerPlayer p) {
        if (!active(p)) return false;
        Vec3 destination = feet(p);
        if (!EsperEffects.safe(p.serverLevel(), p, destination, false)
                || !EsperDomain.allows(p.serverLevel(), p, destination)) return false;
        float yaw = yaw(p), pitch = VIEWS.get(p).pitch;
        stop(p);
        p.teleportTo(destination.x, destination.y, destination.z);
        p.setYRot(yaw); p.setXRot(pitch);
        EsperEffects.push(p, Vec3.ZERO); p.resetFallDistance();
        return true;
    }
    private static void sync(ServerPlayer p) {
        View v = VIEWS.get(p);
        PacketDistributor.sendToPlayer(p, new EsperNetworking.ViewState(v != null,
                v == null ? p.getEyePosition() : v.eye, v == null ? 0 : (float) range(v.level)));
    }
    static void restoreGravity(ServerPlayer p) {
        var d = Esper.data(p);
        if (d.contains("ProjectionNoGravity")) {
            p.setNoGravity(d.getBoolean("ProjectionNoGravity"));
            d.remove("ProjectionNoGravity");
        }
    }
    static void sendRemoteFracture(ServerLevel world, EsperNetworking.Fracture effect) {
        VIEWS.forEach((player, view) -> {
            if (view.world == world && view.eye.distanceToSqr(effect.center()) < 72 * 72
                    && player.position().distanceToSqr(effect.center()) >= 72 * 72)
                PacketDistributor.sendToPlayer(player, effect);
        });
    }
    private EsperProjection() {}
}
