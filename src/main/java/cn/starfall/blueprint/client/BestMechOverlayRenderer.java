package cn.starfall.blueprint.client;

import cn.starfall.blueprint.BestMechArms;
import cn.starfall.blueprint.BestMechEntity;
import cn.starfall.blueprint.BestMechItem;
import cn.starfall.blueprint.BestMechProgression;
import cn.starfall.blueprint.BestMechRig;
import cn.starfall.blueprint.StarfallBlueprint;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** Renders continuous mech laser beams, 3x3 area-excavation previews, and deploy footprint previews. */
@EventBusSubscriber(modid = StarfallBlueprint.ID, value = Dist.CLIENT)
public final class BestMechOverlayRenderer {
    private BestMechOverlayRenderer() {}

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            renderMechEnergyEffects(event, mc);
            return;
        }
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        if (mc.options.hideGui) return;
        BestMissileHud.project(event,mc);
        if (mc.player.getVehicle() instanceof BestMechEntity mech && mech.isAlive() && mech.armOut() && !mech.repairBeamOut()) {
            renderExcavationPreview(event.getPoseStack(), mc, mech);
        } else if (!mc.player.isPassenger() && mc.player.getMainHandItem().getItem() instanceof BestMechItem item && !mc.player.isShiftKeyDown()) {
            renderDeployPreview(event.getPoseStack(), mc, item);
        }
    }

    private static void renderMechEnergyEffects(RenderLevelStageEvent event, Minecraft mc) {
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(true);
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        var buffers = mc.renderBuffers().bufferSource();
        VertexConsumer buffer = null;
        double time = mc.level.getGameTime() + partial;

        for (var entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof BestMechEntity mech) || !mech.isAlive()) continue;
            boolean laserOn = mech.laserBeaming();
            boolean repairOn = mech.repairBeaming();
            int railChargeRaw = mech.railgunChargeSynced();
            if (!laserOn && !repairOn && railChargeRaw <= 0) continue;

            var rig = BestMechProgression.UNIVERSAL.equals(mech.platformType()) ? BestMechRig.UNIVERSAL
                    : BestMechProgression.COMBAT.equals(mech.platformType()) ? BestMechRig.COMBAT
                    : new BestMechRig(1.05f, 1.02f);
            float bodyYaw = Mth.rotLerp(partial, mech.yBodyRotO, mech.yBodyRot);
            float viewPitch = mech.getControllingPassenger() instanceof LivingEntity driver ? driver.getViewXRot(partial) : 0f;

            if (buffer == null) {
                buffer = buffers.getBuffer(BlackDogBeamRenderer.ADDITIVE_ENERGY);
                pose.pushPose();
                pose.translate(-cam.x, -cam.y, -cam.z);
            }

            if (laserOn) {
                Vec3 muzzle = mech.getPosition(partial).add(rig.effectOffset(bodyYaw, viewPitch, BestMechRig.Socket.LASER));
                Vec3 impact = mc.player.getVehicle() == mech
                        ? clientLaserImpact(mc, mech, partial)
                        : mech.laserEnd();
                if (impact.distanceToSqr(muzzle) >= 0.04) {
                    renderLaserBeam(buffer, pose, mech, muzzle, impact, time);
                }
            }

            if (repairOn) {
                Vec3 muzzle = mech.getPosition(partial).add(rig.repairOffset(bodyYaw, viewPitch));
                Vec3 targetPos = mech.repairEnd();
                boolean hideFirstPersonSelf = mc.player.getVehicle() == mech && mc.options.getCameraType().isFirstPerson()
                        && targetPos.distanceToSqr(mech.getPosition(partial).add(0, mech.getBbHeight() * 0.55, 0)) < 2.25;
                if (!hideFirstPersonSelf && targetPos.distanceToSqr(muzzle) >= 0.04) {
                    renderRepairBeam(buffer, pose, muzzle, targetPos, time);
                }
            }

            if (railChargeRaw > 0) {
                boolean overcharge = railChargeRaw > 100;
                float frac = Math.min(1f, (overcharge ? railChargeRaw - 100 : railChargeRaw) / 100f);
                Vec3 muzzle = mech.getPosition(partial).add(rig.railgunOffset(bodyYaw, viewPitch));
                Vec3 forward = Vec3.directionFromRotation(viewPitch, bodyYaw).normalize();
                renderRailgunCharge(buffer, pose, muzzle, forward, frac, overcharge, time);
            }
        }
        if (buffer != null) {
            pose.popPose();
            buffers.endBatch(BlackDogBeamRenderer.ADDITIVE_ENERGY);
        }
    }

    private static Vec3 clientLaserImpact(Minecraft mc, BestMechEntity mech, float partial) {
        Vec3 eye = mc.player.getEyePosition(partial);
        Vec3 look = mc.player.getViewVector(partial);
        double range = mech.hasUpgrade(BestMechProgression.FIRE_CONTROL) || mech.hasUpgrade(BestMechProgression.TIANPU) ? 76 : 52;
        Vec3 end = eye.add(look.scale(range));
        var block = mc.level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.player));
        if (block.getType() != HitResult.Type.MISS) end = block.getLocation();
        double nearest = eye.distanceToSqr(end);
        Vec3 impact = end;
        for (var target : mc.level.getEntitiesOfClass(LivingEntity.class, new AABB(eye, end).inflate(.35),
                e -> e != mech && e != mc.player && e.isAlive())) {
            var hit = target.getBoundingBox().inflate(.15).clip(eye, end);
            if (hit.isPresent() && eye.distanceToSqr(hit.get()) < nearest) {
                nearest = eye.distanceToSqr(hit.get());
                impact = hit.get();
            }
        }
        return impact;
    }

    private static void renderLaserBeam(VertexConsumer buffer, PoseStack pose, BestMechEntity mech, Vec3 muzzle, Vec3 impact, double time) {
        double pulse = 1.0 + 0.05 * Math.sin(time * 0.9);
        int outerColor = mech.hasUpgrade(BestMechProgression.TIANPU) ? 0x52f5ff : 0x30cfff;
        int coreTint = mech.hasUpgrade(BestMechProgression.TIANPU) ? 0xc2feff : 0x8ef2ff;
        BlackDogBeamRenderer.tube(buffer, pose, muzzle, impact, 0.25 * pulse, outerColor, 0.22f, 10);
        BlackDogBeamRenderer.tube(buffer, pose, muzzle, impact, 0.105 * pulse, coreTint, 0.85f, 8);
        BlackDogBeamRenderer.tube(buffer, pose, muzzle, impact, 0.042, 0xffffff, 0.98f, 6);

        Vec3 diff = impact.subtract(muzzle);
        double len = diff.length();
        Vec3 axis = diff.scale(1.0 / len);
        Vec3 right = axis.cross(new Vec3(0, 1, 0));
        if (right.lengthSqr() < 0.01) right = new Vec3(1, 0, 0);
        else right = right.normalize();
        Vec3 up = right.cross(axis).normalize();

        // Smooth traveling focus rings along the beam.
        double phase = (time * 0.9) % 4.5;
        for (double d = phase; d < len - 0.6; d += 4.5) {
            BlackDogBeamRenderer.ring(buffer, pose, muzzle.add(axis.scale(d)), right, up, 0.20 * pulse, 0.022, coreTint, 0.50f);
        }
        // Smooth volumetric emitter glow (no wireframe sphere!).
        BlackDogBeamRenderer.filledSphere(buffer, pose, muzzle, 0.18 * pulse, coreTint, 0.55f);
        BlackDogBeamRenderer.filledSphere(buffer, pose, muzzle, 0.09, 0xffffff, 0.92f);

        // Smooth incandescent thermal burn bloom + expanding surface plasma ripples at impact.
        Vec3 burnSpot = impact.subtract(axis.scale(0.06));
        BlackDogBeamRenderer.filledSphere(buffer, pose, burnSpot, 0.46 * pulse, outerColor, 0.30f);
        BlackDogBeamRenderer.filledSphere(buffer, pose, burnSpot, 0.24 * pulse, coreTint, 0.72f);
        BlackDogBeamRenderer.filledSphere(buffer, pose, burnSpot, 0.12, 0xffffff, 0.96f);
        for (int k = 0; k < 2; k++) {
            double rip = ((time * 0.14) + k * 0.5) % 1.0;
            float ripAlpha = (float) ((1.0 - rip) * 0.78);
            double ripR = 0.14 + rip * 0.88;
            BlackDogBeamRenderer.ring(buffer, pose, burnSpot, right, up, ripR, 0.036 * (1.0 - rip * 0.5), outerColor, ripAlpha);
        }
        // Dynamic plasma spray streaks flicking back from the burn spot.
        int seed = (int) (time * 1.4);
        for (int i = 0; i < 5; i++) {
            double ang = i * (Math.PI * 2 / 5) + seed * 0.9 + Math.sin(time * 0.6 + i) * 0.4;
            double spread = 0.35 + ((i * 7 + seed) % 5) * 0.09;
            Vec3 flareDir = right.scale(Math.cos(ang)).add(up.scale(Math.sin(ang))).scale(spread).subtract(axis.scale(0.28));
            BlackDogBeamRenderer.tube(buffer, pose, burnSpot, burnSpot.add(flareDir), 0.022, coreTint, 0.72f, 4);
        }
    }

    private static void renderRepairBeam(VertexConsumer buffer, PoseStack pose, Vec3 muzzle, Vec3 targetPos, double time) {
        double pulse = 1.0 + 0.08 * Math.sin(time * 0.8);
        int emerald = 0x4effb2, teal = 0x8affdc;
        BlackDogBeamRenderer.tube(buffer, pose, muzzle, targetPos, 0.20 * pulse, emerald, 0.24f, 8);
        BlackDogBeamRenderer.tube(buffer, pose, muzzle, targetPos, 0.085 * pulse, teal, 0.80f, 6);
        BlackDogBeamRenderer.tube(buffer, pose, muzzle, targetPos, 0.035, 0xf2fff8, 0.95f, 6);

        Vec3 diff = targetPos.subtract(muzzle);
        double len = diff.length();
        Vec3 axis = diff.scale(1.0 / len);
        Vec3 right = axis.cross(new Vec3(0, 1, 0));
        if (right.lengthSqr() < 0.01) right = new Vec3(1, 0, 0);
        else right = right.normalize();
        Vec3 up = right.cross(axis).normalize();

        double phase = (time * 0.65) % 2.4;
        for (double d = phase; d < len - 0.3; d += 2.4) {
            BlackDogBeamRenderer.ring(buffer, pose, muzzle.add(axis.scale(d)), right, up, 0.22, 0.02, emerald, 0.60f);
        }
        BlackDogBeamRenderer.filledSphere(buffer, pose, muzzle, 0.14 * pulse, teal, 0.75f);
        BlackDogBeamRenderer.filledSphere(buffer, pose, targetPos, 0.42 * pulse, emerald, 0.34f);
        BlackDogBeamRenderer.filledSphere(buffer, pose, targetPos, 0.20 * pulse, 0xeafff6, 0.85f);
        double rip = (time * 0.12) % 1.0;
        BlackDogBeamRenderer.ring(buffer, pose, targetPos, new Vec3(1, 0, 0), new Vec3(0, 0, 1), 0.3 + rip * 1.1, 0.035, emerald, (float) ((1.0 - rip) * 0.8));
    }

    private static void renderRailgunCharge(VertexConsumer buffer, PoseStack pose, Vec3 muzzle, Vec3 forward, float frac, boolean overcharge, double time) {
        Vec3 right = forward.cross(new Vec3(0, 1, 0));
        if (right.lengthSqr() < 0.01) right = new Vec3(1, 0, 0);
        else right = right.normalize();
        Vec3 up = right.cross(forward).normalize();

        int outer = overcharge ? 0xff6a1a : 0xffaa33;
        int core = overcharge ? 0xffe885 : 0xfff3b8;
        double orbR = (overcharge ? 0.22 : 0.16) + frac * (overcharge ? 0.62 : 0.42);
        BlackDogBeamRenderer.filledSphere(buffer, pose, muzzle, orbR * 1.55, outer, 0.25f + 0.30f * frac);
        BlackDogBeamRenderer.filledSphere(buffer, pose, muzzle, orbR, core, 0.65f + 0.30f * frac);
        BlackDogBeamRenderer.filledSphere(buffer, pose, muzzle, orbR * 0.48, 0xffffff, 0.95f);

        // 3 converging electromagnetic compression rings pulling inward into the barrel muzzle.
        for (int k = 0; k < 3; k++) {
            double pull = 1.0 - (((time * (overcharge ? 0.18 : 0.14)) + k / 3.0) % 1.0);
            Vec3 ringCenter = muzzle.add(forward.scale(pull * (overcharge ? 3.2 : 2.2)));
            double ringR = 0.22 + pull * (overcharge ? 1.5 : 1.05) * (0.4 + 0.6 * frac);
            float rAlpha = (float) ((1.0 - pull * 0.7) * (0.35 + 0.6 * frac));
            BlackDogBeamRenderer.ring(buffer, pose, ringCenter, right, up, ringR, 0.04 + 0.04 * frac, k == 0 ? core : outer, rAlpha);
        }

        // Crackling high-voltage arcs jumping inward toward the charging core.
        int seed = (int) (time * 2.0);
        int arcs = overcharge ? 6 : 4;
        for (int i = 0; i < arcs; i++) {
            double ang = i * (Math.PI * 2 / arcs) + seed * 0.85;
            double reach = (0.55 + frac * (overcharge ? 1.35 : 0.9)) * (0.8 + 0.2 * Math.sin(time + i));
            Vec3 start = muzzle.add(right.scale(Math.cos(ang) * reach)).add(up.scale(Math.sin(ang) * reach)).subtract(forward.scale(0.35 + (i % 2) * 0.45));
            Vec3 mid = start.lerp(muzzle, 0.5).add(right.scale(Math.sin(seed + i * 3.1) * 0.22)).add(up.scale(Math.cos(seed + i * 2.7) * 0.22));
            BlackDogBeamRenderer.tube(buffer, pose, start, mid, 0.025 + 0.02 * frac, core, 0.88f, 4);
            BlackDogBeamRenderer.tube(buffer, pose, mid, muzzle, 0.025 + 0.02 * frac, 0xffffff, 0.95f, 4);
        }
    }

    private static void renderExcavationPreview(PoseStack pose, Minecraft mc, BestMechEntity mech) {
        Vec3 from = mc.player.getEyePosition(mc.getTimer().getGameTimeDeltaPartialTick(true));
        double reach = Math.max(mech.workReach(), mc.player.blockInteractionRange());
        BlockHitResult hit = mc.level.clip(new ClipContext(from, from.add(mc.player.getLookAngle().scale(reach)),
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, mc.player));
        if (hit.getType() != HitResult.Type.BLOCK) return;
        BlockPos center = hit.getBlockPos();
        boolean area = !mc.player.isShiftKeyDown() && mech.areaEngineeringCapable();
        boolean excavator = BestMechArms.EXCAVATOR.equals(mech.workArmKey()) || BestMechArms.HEAVY_EXCAVATOR.equals(mech.workArmKey());

        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        var buffers = mc.renderBuffers().bufferSource();
        VertexConsumer lines = buffers.getBuffer(RenderType.lines());
        pose.pushPose();
        pose.translate(-cam.x, -cam.y, -cam.z);

        if (!area) {
            drawBlockBox(pose, lines, mc.level, center, excavator, true);
        } else {
            Direction.Axis axis = hit.getDirection().getAxis();
            for (int row = -1; row <= 1; row++) {
                for (int col = -1; col <= 1; col++) {
                    BlockPos pos = switch (axis) {
                        case X -> center.offset(0, col, row);
                        case Y -> center.offset(col, 0, row);
                        case Z -> center.offset(col, row, 0);
                    };
                    double x = Mth.clamp(from.x, pos.getX(), pos.getX() + 1.0);
                    double y = Mth.clamp(from.y, pos.getY(), pos.getY() + 1.0);
                    double z = Mth.clamp(from.z, pos.getZ(), pos.getZ() + 1.0);
                    boolean inReach = from.distanceToSqr(x, y, z) <= reach * reach;
                    drawBlockBox(pose, lines, mc.level, pos, excavator, inReach);
                }
            }
        }
        pose.popPose();
        buffers.endBatch(RenderType.lines());
    }

    private static void drawBlockBox(PoseStack pose, VertexConsumer lines, Level level, BlockPos pos, boolean excavator, boolean inReach) {
        var state = level.getBlockState(pos);
        if (state.isAir()) return;
        boolean valid = inReach && !state.hasBlockEntity() && level.getFluidState(pos).isEmpty()
                && state.getDestroySpeed(level, pos) >= 0 && (!excavator || state.is(BlockTags.MINEABLE_WITH_SHOVEL));
        AABB box = new AABB(pos).inflate(0.004);
        if (valid) {
            LevelRenderer.renderLineBox(pose, lines, box, 0.35f, 0.92f, 0.85f, 0.85f);
        } else {
            LevelRenderer.renderLineBox(pose, lines, box, 0.92f, 0.35f, 0.35f, 0.45f);
        }
    }

    private static void renderDeployPreview(PoseStack pose, Minecraft mc, BestMechItem item) {
        if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return;
        BlockPos pos = hit.getBlockPos().relative(hit.getDirection());
        var size = cn.starfall.blueprint.BestMechSize.of(item.platformType());
        float width = size.width(), height = size.height();
        double cx = pos.getX() + 0.5, cy = pos.getY(), cz = pos.getZ() + 0.5;
        AABB box = new AABB(cx - width / 2.0, cy, cz - width / 2.0, cx + width / 2.0, cy + height, cz + width / 2.0);
        boolean clear = mc.level.noCollision(box);
        if (clear) {
            for (BlockPos cell : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY, box.minZ),
                    BlockPos.containing(box.maxX - 1e-6, box.maxY - 1e-6, box.maxZ - 1e-6))) {
                if (!mc.level.getFluidState(cell).isEmpty()) { clear = false; break; }
            }
        }
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        var buffers = mc.renderBuffers().bufferSource();
        VertexConsumer lines = buffers.getBuffer(RenderType.lines());
        pose.pushPose();
        pose.translate(-cam.x, -cam.y, -cam.z);
        if (clear) LevelRenderer.renderLineBox(pose, lines, box, 0.38f, 0.92f, 0.76f, 0.85f);
        else LevelRenderer.renderLineBox(pose, lines, box, 0.95f, 0.32f, 0.32f, 0.85f);
        pose.popPose();
        buffers.endBatch(RenderType.lines());
    }
}
