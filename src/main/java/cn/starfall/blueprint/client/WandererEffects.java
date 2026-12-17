package cn.starfall.blueprint.client;

import cn.starfall.blueprint.FroststringArrow;
import cn.starfall.blueprint.StarfallBlueprint;
import cn.starfall.blueprint.WandererBurst;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

import static cn.starfall.blueprint.client.BlackDogBeamRenderer.ring;
import static cn.starfall.blueprint.client.BlackDogBeamRenderer.tube;

final class WandererEffects {
    private static final int SNOW = 0xffffff;
    private static final int FROST = 0xdce8f5;
    private static final int ICE = 0x91efff;
    private static final int WHITE = 0xf1faff;
    private static final int BLUE = 0x347bff;
    private static final ResourceLocation UNUSED_TEXTURE = StarfallBlueprint.id("textures/item/fusion_core.png");

    private record Frame(Vec3 axis, Vec3 right, Vec3 up) {
        static Frame facing(Vec3 direction) {
            Vec3 axis = direction.lengthSqr() > 1e-6 ? direction.normalize() : new Vec3(0, 0, -1);
            Vec3 right = axis.cross(Math.abs(axis.y) > 0.95 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
            return new Frame(axis, right, right.cross(axis));
        }

        Vec3 radial(double angle, double radius) {
            return right.scale(Math.cos(angle) * radius).add(up.scale(Math.sin(angle) * radius));
        }
    }

    static final class ShotRenderer extends EntityRenderer<FroststringArrow> {
        ShotRenderer(EntityRendererProvider.Context context) { super(context); }
        @Override public ResourceLocation getTextureLocation(FroststringArrow arrow) { return UNUSED_TEXTURE; }

        @Override
        public void render(FroststringArrow arrow, float yaw, float partialTick, PoseStack pose,
                           MultiBufferSource buffers, int light) {
            VertexConsumer vertices = buffers.getBuffer(BlackDogBeamRenderer.ADDITIVE_ENERGY);
            Frame frame = Frame.facing(arrow.getDeltaMovement());
            float charge = arrow.draw();
            boolean full = charge >= 1;
            double age = arrow.tickCount + partialTick;
            double tail = Math.min((age + 0.2) * 4, full ? 14 : 7);
            double width = full ? 0.29 : 0.11 + charge * 0.1;
            Vec3 shoulder = frame.axis.scale(-0.52);
            Vec3 tip = frame.axis.scale(full ? 1.18 : 0.62);
            for (int i = 0; i < 4; i++) {
                Vec3 edge = shoulder.add(frame.radial(i * Math.PI / 2, width));
                Vec3 next = shoulder.add(frame.radial((i + 1) * Math.PI / 2, width));
                prismFace(vertices, pose, tip, edge, next, SNOW, 0.98F);
                prismFace(vertices, pose, frame.axis.scale(-1.36), next, edge, FROST, 0.84F);
                Vec3 fin = frame.axis.scale(-1.85).add(frame.radial(i * Math.PI / 2, width * 1.75));
                prismFace(vertices, pose, shoulder, fin, frame.axis.scale(-2.5), SNOW, 0.8F);
            }
            for (int i = 0; i < 12; i++) {
                double t = i / 12.0, next = (i + 1) / 12.0;
                Vec3 from = frame.axis.scale(-tail * t), to = frame.axis.scale(-tail * next);
                float fade = (float) (1 - t);
                tube(vertices, pose, from, to, width * (0.16 + 0.42 * fade), SNOW, fade * 0.88F, 6);
                tube(vertices, pose, from, to, width * (0.3 + fade), FROST, fade * 0.26F, 8);
            }
            int pulse = arrow.getId() * 37 + (int) (age / 2.0) * 11;
            for (int i = 0; i < (full ? 3 : 2); i++) {
                double angle = i * 2.4 + age * 0.25;
                Vec3 start = frame.radial(angle, width);
                Vec3 end = frame.axis.scale(-tail * (1 - i * 0.16));
                lightning(vertices, pose, start, end, width * (full ? 2.7 : 1.4),
                        full ? 0.036 : 0.02, full ? 0.9F : 0.6F, pulse + i * 17);
            }
        }
    }

    static final class BurstRenderer extends EntityRenderer<WandererBurst> {
        BurstRenderer(EntityRendererProvider.Context context) { super(context); }
        @Override public ResourceLocation getTextureLocation(WandererBurst burst) { return UNUSED_TEXTURE; }

        @Override
        public void render(WandererBurst burst, float yaw, float partialTick, PoseStack pose,
                           MultiBufferSource buffers, int light) {
            VertexConsumer vertices = buffers.getBuffer(BlackDogBeamRenderer.ADDITIVE_ENERGY);
            float age = burst.tickCount + partialTick;
            float time = Math.min(1, age / burst.duration());
            float strength = burst.power();
            Frame frame = Frame.facing(burst.vector());
            switch (burst.kind()) {
                case BOW_RELEASE -> {
                    ring(vertices, pose, Vec3.ZERO, frame.right, frame.up,
                            0.22 + time * (0.8 + strength), 0.028, FROST, (1 - time) * 0.65F);
                    lightningBurst(vertices, pose, frame, time, strength, 1.85, burst.getId());
                }
                case BOW_IMPACT -> impact(vertices, pose, frame, time, strength, false, burst.getId());
                case SWORD_IMPACT -> impact(vertices, pose, frame, time, strength, true, burst.getId());
                case SWORD_BEAM -> beam(vertices, pose, frame, burst.vector(), age, time, strength);
                case DAGGER_DASH -> daggerTrail(vertices, pose, frame, burst.vector(), time, burst.getId());
                case DAGGER_CUT -> daggerCut(vertices, pose, frame, time, burst.getId());
            }
        }
    }

    static void charge(PoseStack pose, MultiBufferSource buffers, float power, float age, boolean bow) {
        VertexConsumer vertices = buffers.getBuffer(BlackDogBeamRenderer.ADDITIVE_ENERGY);
        Frame frame = Frame.facing(new Vec3(0, 0, -1));
        int accent = bow ? FROST : BLUE;
        int light = bow ? SNOW : ICE;
        double width = 0.075 + 0.115 * power;
        float alpha = 0.22F + 0.55F * power;
        if (bow) {
            Vec3 top = frame.up.scale(width * 1.48);
            Vec3 lower = top.scale(-1);
            Vec3 forward = frame.axis.scale(width * 1.55);
            int pulse = (int) (age / 2);
            lightning(vertices, pose, top, forward, width * 0.38, 0.012, alpha, pulse * 13);
            lightning(vertices, pose, lower, forward, width * 0.4, 0.012, alpha, pulse * 17 + 29);
        } else {
            ring(vertices, pose, Vec3.ZERO, frame.right, frame.up, width, 0.008 + 0.005 * power, accent, alpha);
            glyph(vertices, pose, frame, Vec3.ZERO, width * 1.27, -age * 0.08, light, alpha);
        }
        for (int i = 0; i < 8; i++) {
            double angle = i * Math.PI / 4 + age * 0.07;
            double flow = (age * 0.08 + i * 0.18) % 1;
            Vec3 shard = frame.radial(angle, width * (1.85 - flow * 1.25)).add(0, 0, -0.15 * flow);
            if (bow) {
                lightning(vertices, pose, shard, shard.scale(0.25), width * 0.21, 0.009, alpha, (int) (age / 2) * 13 + i);
            } else {
                tube(vertices, pose, shard, shard.scale(0.72), 0.012, i % 2 == 0 ? light : accent, alpha, 4);
            }
        }
        if (!bow && power >= 0.99F) glyph(vertices, pose, frame, new Vec3(0, 0, 0.035),
                width * 1.62, -age * 0.12, accent, alpha * 0.75F);
    }

    private static void beam(VertexConsumer vertices, PoseStack pose, Frame frame, Vec3 end,
                             float age, float time, float power) {
        if (end.lengthSqr() < 0.01) return;
        float alpha = (float) Math.pow(1 - time, 1.35);
        double pulse = 0.84 + 0.16 * Math.cos(age * 1.15);
        double width = (0.42 + power * 0.67) * (0.43 + 0.57 * alpha) * pulse;
        tube(vertices, pose, Vec3.ZERO, end, width * 1.9, BLUE, alpha * 0.25F, 12);
        tube(vertices, pose, Vec3.ZERO, end, width, 0x4bbdff, alpha * 0.8F, 10);
        tube(vertices, pose, Vec3.ZERO, end, width * 0.53, WHITE, alpha, 8);
        rails(vertices, pose, frame, end.length(), width * 1.29, age, 4, ICE, alpha * 0.85F);
        for (int i = 0; i < 6; i++) {
            double distance = time * 20 + i * end.length() / 6;
            Vec3 center = frame.axis.scale(distance);
            if (distance > end.length()) break;
            ring(vertices, pose, center, frame.right, frame.up, width * (1.32 + i * 0.12), 0.045, ICE, alpha * 0.7F);
        }
        release(vertices, pose, frame, time, power, BLUE, ICE);
    }

    private static void release(VertexConsumer vertices, PoseStack pose, Frame frame, float time,
                                float power, int accent, int light) {
        double radius = (0.27 + 1.7 * time) * (0.5 + power * 0.5);
        float alpha = 1 - time;
        ring(vertices, pose, Vec3.ZERO, frame.right, frame.up, radius, 0.065 * alpha + 0.012, accent, alpha);
        glyph(vertices, pose, frame, frame.axis.scale(-0.10), radius * 1.16, 0.6 + time, light, alpha * 0.8F);
        for (int i = 0; i < 8; i++) {
            Vec3 ray = frame.radial(i * Math.PI / 4, radius);
            tube(vertices, pose, ray.scale(0.55), ray.scale(1.48).add(frame.axis.scale(time)), 0.03, light, alpha, 4);
        }
    }

    private static void impact(VertexConsumer vertices, PoseStack pose, Frame frame, float time,
                               float power, boolean sword, int seed) {
        double expansion = 1 - Math.pow(1 - time, 2);
        double reach = sword ? 4 + 3 * power : 0.8 + 3.5 * power * power;
        double spread = 0.22 + reach * expansion;
        float alpha = (1 - time) * (0.52F + 0.48F * power);
        int accent = sword ? BLUE : FROST;
        int light = sword ? ICE : SNOW;
        ring(vertices, pose, Vec3.ZERO, frame.right, frame.up, spread, 0.12 * alpha + 0.015, accent, alpha);
        ring(vertices, pose, frame.axis.scale(-0.25), frame.right, frame.up,
                spread * 0.78, 0.05 * alpha + 0.01, light, alpha);
        ring(vertices, pose, Vec3.ZERO, new Vec3(1, 0, 0), new Vec3(0, 0, 1),
                spread * 0.96, 0.085 * alpha + 0.015, accent, alpha);
        if (sword) glyph(vertices, pose, frame, Vec3.ZERO, spread * 0.57, time * 2, light, alpha);
        if (time < 0.47F) {
            Vec3 pillar = new Vec3(0, (sword ? 5.5 : 3.5) * (0.45 + power * .55) * expansion, 0);
            tube(vertices, pose, Vec3.ZERO, pillar, 0.18 + 0.5 * alpha, accent, alpha * 0.7F, 8);
            tube(vertices, pose, Vec3.ZERO, pillar, 0.085 + 0.13 * alpha, WHITE, alpha, 6);
        }
        if (!sword) {
            lightningBurst(vertices, pose, frame, time, power, reach, seed);
            return;
        }
        for (int i = 0; i < 22; i++) {
            double angle = (seed % 11) * 0.32 + i * 2.3999632;
            double speed = 0.58 + 0.054 * (i % 11);
            Vec3 out = frame.radial(angle, 1).add(frame.axis.scale(-0.54 + 0.11 * (i % 7))).normalize();
            Vec3 front = out.scale(spread * speed);
            Vec3 back = out.scale(Math.max(0, spread * speed - 0.12 - 1.26 * (1 - time)));
            tube(vertices, pose, back, front, 0.021 + 0.047 * alpha, i % 3 == 0 ? WHITE : light, alpha, 4);
        }
    }

    private static void daggerTrail(VertexConsumer vertices, PoseStack pose, Frame frame, Vec3 end, float time, int seed) {
        float fade = 1 - time;
        int flicker = seed + (int) (time * 8) * 97;
        double length = end.length();
        int segments = Math.max(1, (int) Math.ceil(length / 2.5));
        Vec3 lastKnot = Vec3.ZERO;
        for (int i = 1; i <= segments; i++) {
            double fraction = (double) i / segments;
            Vec3 nextKnot = end.scale(fraction);
            if (i < segments) {
                nextKnot = nextKnot.add(frame.radial(i * 2.4, 0.18 + noise(seed + i) * 0.24));
            }
            float alpha = fade * (0.55F + 0.45F * (float) fraction);
            lightning(vertices, pose, lastKnot, nextKnot, 0.24, 0.054, alpha, flicker + i * 31);
            if (i < segments) {
                Vec3 spark = nextKnot.add(frame.radial(i * 2.4 + 0.8, 0.52 + time * 0.4))
                        .subtract(frame.axis.scale(Math.min(0.45, length / segments)));
                lightning(vertices, pose, nextKnot, spark, 0.14, 0.029, alpha * 0.75F, flicker + i * 43);
            }
            lastKnot = nextKnot;
        }
    }

    private static void daggerCut(VertexConsumer vertices, PoseStack pose, Frame frame, float time, int seed) {
        Vec3 diagonal = frame.right.add(frame.up.scale(0.74)).normalize();
        double radius = 0.48 + time * 1.15;
        Vec3 previous = null;
        for (int i = 0; i <= 10; i++) {
            double t = i / 10.0;
            Vec3 edge = diagonal.scale((t * 2 - 1) * radius)
                    .add(frame.axis.scale(Math.sin(t * Math.PI) * radius * 0.48));
            if (previous != null) {
                double thickness = Math.sin(t * Math.PI) * 0.08 + 0.018;
                tube(vertices, pose, previous, edge, thickness, SNOW, 1 - time, 5);
                tube(vertices, pose, previous, edge, thickness * 2.8, FROST, (1 - time) * 0.25F, 6);
            }
            previous = edge;
        }
        lightning(vertices, pose, diagonal.scale(-radius * 0.85), diagonal.scale(radius),
                0.16, 0.024, (1 - time) * 0.86F, seed + (int) (time * 6) * 17);
    }

    private static void lightningBurst(VertexConsumer vertices, PoseStack pose, Frame frame, float time,
                                       float power, double reach, int seed) {
        double spread = (0.2 + (1 - Math.pow(1 - time, 2)) * reach) * (0.55 + power * 0.45);
        float alpha = (1 - time) * (0.55F + power * 0.45F);
        for (int i = 0; i < 5 + Math.round(power * 6); i++) {
            double angle = seed * 0.27 + i * 2.3999632;
            double length = spread * (0.6 + (i % 4) * 0.17);
            Vec3 end = frame.radial(angle, length).add(frame.axis.scale(length * (i % 3 - 1) * 0.48));
            Vec3 start = end.scale(time * 0.48);
            lightning(vertices, pose, start, end, length * 0.18, 0.023 + 0.042 * alpha, alpha,
                    seed + i * 31 + (int) (time * 8) * 17);
        }
    }

    private static void lightning(VertexConsumer vertices, PoseStack pose, Vec3 start, Vec3 end,
                                  double deviation, double width, float alpha, int seed) {
        double length = start.distanceTo(end);
        if (length < 0.015 || alpha <= 0) return;
        Frame frame = Frame.facing(end.subtract(start));
        int segments = Math.max(3, Math.min(16, (int) Math.ceil(length * 3)));
        Vec3 previous = start;
        for (int step = 1; step <= segments; step++) {
            double t = (double) step / segments;
            double noise = noise(seed + step * 101);
            Vec3 next = start.lerp(end, t);
            if (step < segments) {
                next = next.add(frame.radial(noise * Math.PI * 2, deviation * (0.4 + 0.6 * noise)));
            }
            float fade = alpha * (1 - (float) t * 0.58F);
            tube(vertices, pose, previous, next, width * 2.7, FROST, fade * 0.23F, 4);
            tube(vertices, pose, previous, next, width, SNOW, fade, 4);
            if (step % 4 == 2 && step < segments) {
                Vec3 branch = next.add(frame.radial(noise * Math.PI * 2 + 0.7, deviation * 1.2))
                        .add(frame.axis.scale(length / segments * 0.9));
                Vec3 tip = branch.add(frame.radial(noise * Math.PI * 2 - 0.4, deviation * 0.72))
                        .add(frame.axis.scale(length / segments * 0.42));
                tube(vertices, pose, next, branch, width * 0.64, SNOW, fade * 0.8F, 4);
                tube(vertices, pose, branch, tip, width * 0.42, FROST, fade * 0.6F, 4);
            }
            previous = next;
        }
    }

    private static double noise(int seed) {
        int bits = seed * 0x45d9f3b;
        bits = (bits ^ (bits >>> 16)) * 0x45d9f3b;
        return ((bits ^ (bits >>> 16)) & 0xffff) / 65535.0;
    }

    private static void rails(VertexConsumer vertices, PoseStack pose, Frame frame, double length,
                              double radius, double age, int count, int color, float alpha) {
        int steps = Math.max(2, Math.min(190, (int) Math.ceil(Math.abs(length) * 4)));
        for (int rail = 0; rail < count; rail++) {
            Vec3 previous = null;
            for (int step = 0; step <= steps; step++) {
                double progress = (double) step / steps;
                double distance = length * progress;
                double angle = distance * 1.65 - age * 0.67 + rail * Math.PI * 2 / count;
                double taper = length < 0 ? 1 - progress * 0.63 : 0.82 + 0.18 * Math.sin(distance * 0.61);
                Vec3 point = frame.axis.scale(distance).add(frame.radial(angle, radius * taper));
                if (previous != null) tube(vertices, pose, previous, point, 0.038 * taper, color,
                        alpha * (length < 0 ? 1 - (float) progress * 0.85F : 1), 4);
                previous = point;
            }
        }
    }

    private static void glyph(VertexConsumer vertices, PoseStack pose, Frame frame, Vec3 center,
                              double radius, double phase, int color, float alpha) {
        for (int i = 0; i < 6; i++) {
            double start = phase + i * Math.PI / 3;
            Vec3 a = center.add(frame.radial(start, radius));
            Vec3 b = center.add(frame.radial(start + Math.PI / 6, radius * 0.64));
            Vec3 c = center.add(frame.radial(start + Math.PI / 3, radius));
            tube(vertices, pose, a, b, 0.012 + radius * 0.012, color, alpha, 4);
            tube(vertices, pose, b, c, 0.012 + radius * 0.012, color, alpha, 4);
        }
    }

    private static void prismFace(VertexConsumer vertices, PoseStack pose, Vec3 a, Vec3 b, Vec3 c, int rgb, float alpha) {
        vertex(vertices, pose, a, rgb, alpha);
        vertex(vertices, pose, b, rgb, alpha);
        vertex(vertices, pose, c, rgb, alpha);
        vertex(vertices, pose, c, rgb, alpha);
    }

    private static void vertex(VertexConsumer vertices, PoseStack pose, Vec3 point, int rgb, float alpha) {
        vertices.addVertex(pose.last().pose(), (float) point.x, (float) point.y, (float) point.z)
                .setColor((rgb >> 16 & 255) / 255F, (rgb >> 8 & 255) / 255F, (rgb & 255) / 255F, alpha);
    }

    private WandererEffects() {}
}
