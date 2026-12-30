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

/** Renders continuous mech laser beams, rectangular excavation previews, and deploy footprint previews. */
@EventBusSubscriber(modid = StarfallBlueprint.ID, value = Dist.CLIENT)
public final class BestMechOverlayRenderer {
    private static java.util.List<BlockPos> sonarPositions = java.util.List.of();
    private static java.util.List<Integer> sonarTiers = java.util.List.of();
    private static long sonarStart, sonarUntil;
    private static Vec3 sonarOrigin = Vec3.ZERO;

    /** X-ray translucent quad RenderType: renders vividly through stone walls on every GPU/driver without GL_LINES issues. */
    private static final RenderType SONAR_XRAY_QUADS = RenderType.create(
            "starfall_ore_sonar_quads",
            com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_COLOR,
            com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS,
            2097152,
            false,
            true,
            RenderType.CompositeState.builder()
                    .setShaderState(net.minecraft.client.renderer.RenderStateShard.POSITION_COLOR_SHADER)
                    .setTransparencyState(net.minecraft.client.renderer.RenderStateShard.LIGHTNING_TRANSPARENCY)
                    .setDepthTestState(net.minecraft.client.renderer.RenderStateShard.NO_DEPTH_TEST)
                    .setWriteMaskState(net.minecraft.client.renderer.RenderStateShard.COLOR_WRITE)
                    .setCullState(net.minecraft.client.renderer.RenderStateShard.NO_CULL)
                    .createCompositeState(false));

    public static void receiveOrePulse(java.util.List<BlockPos> positions, java.util.List<Integer> tiers) {
        var mc = Minecraft.getInstance();
        sonarPositions = java.util.List.copyOf(positions);
        sonarTiers = java.util.List.copyOf(tiers);
        long now = mc.level != null ? mc.level.getGameTime() : 0;
        sonarStart = now;
        sonarUntil = now + 140;
        sonarOrigin = mc.player != null ? mc.player.position().add(0, 1.0, 0) : Vec3.ZERO;
    }

    private BestMechOverlayRenderer() {}

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_WEATHER) {
            renderOreSonar(event, mc);
            return;
        }
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            renderMechEnergyEffects(event, mc);
            return;
        }
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        if (mc.options.hideGui) return;
        BestMissileHud.project(event,mc);
        if (mc.player.getVehicle() instanceof BestMechEntity mech && mech.isAlive() && mech.armOut() && !mech.repairBeamOut()) {
            renderExcavationPreview(event.getPoseStack(), mc, mech);
        } else if (mc.player.getVehicle() instanceof cn.starfall.blueprint.IndustrialMech light && light.isAlive()
                && light.mode() == cn.starfall.blueprint.IndustrialMech.MODE_MINE) {
            renderLightExcavationPreview(event.getPoseStack(), mc, light);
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
        java.util.List<BestMechEntity> shields = null;

        for (var entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof BestMechEntity mech) || !mech.isAlive()) continue;
            double distance = cam.distanceTo(mech.position());
            if (distance > 128) continue;
            if (mech.shieldRaised()) {
                if (shields == null) shields = new java.util.ArrayList<>();
                shields.add(mech);
            }
            boolean detailed = distance < 32 && mc.options.particles().get() == net.minecraft.client.ParticleStatus.ALL;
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
                Vec3 impact = mech.laserEnd();
                if (impact.distanceToSqr(muzzle) >= 0.04) {
                    if (!detailed) BlackDogBeamRenderer.tube(buffer, pose, muzzle, impact, .075, 0x30cfff, .88f, distance < 64 ? 6 : 3);
                    else renderLaserBeam(buffer, pose, mech, muzzle, impact, time);
                }
            }

            if (repairOn) {
                Vec3 muzzle = mech.getPosition(partial).add(rig.repairOffset(bodyYaw, viewPitch));
                Vec3 targetPos = mech.repairEnd();
                boolean hideFirstPersonSelf = mc.player.getVehicle() == mech && mc.options.getCameraType().isFirstPerson()
                        && targetPos.distanceToSqr(mech.getPosition(partial).add(0, mech.getBbHeight() * 0.55, 0)) < 2.25;
                if (!hideFirstPersonSelf && targetPos.distanceToSqr(muzzle) >= 0.04) {
                    if (mc.level.getEntity(mech.repairTarget()) instanceof BestMechEntity ally && cn.starfall.blueprint.BestMechSupport.transfer(mech,ally,
                            mech.getControllingPassenger() instanceof net.minecraft.world.entity.player.Player driver && driver.isCreative())>0)
                        BlackDogBeamRenderer.tube(buffer, pose, muzzle, targetPos, .125, 0x339aff, .62f, 5);
                    if (!detailed) BlackDogBeamRenderer.tube(buffer, pose, muzzle, targetPos, .06, 0x72ffd6, .8f, 4);
                    else renderRepairBeam(buffer, pose, muzzle, targetPos, time);
                }
            }

            if (railChargeRaw > 0) {
                boolean overcharge = railChargeRaw > 100;
                float frac = Math.min(1f, (overcharge ? railChargeRaw - 100 : railChargeRaw) / 100f);
                Vec3 muzzle = mech.getPosition(partial).add(rig.railgunOffset(bodyYaw, viewPitch));
                Vec3 forward = Vec3.directionFromRotation(viewPitch, bodyYaw).normalize();
                if (!detailed) BlackDogBeamRenderer.filledSphere(buffer, pose, muzzle, .12 + frac*.35, overcharge ? 0xff6128 : 0x62e4ff, .85f);
                else renderRailgunCharge(buffer, pose, muzzle, forward, frac, overcharge, time);
            }
        }
        if (buffer != null) {
            pose.popPose();
            buffers.endBatch(BlackDogBeamRenderer.ADDITIVE_ENERGY);
        }
        if (shields != null) {
            pose.pushPose();
            pose.translate(-cam.x, -cam.y, -cam.z);
            var shieldAlpha = buffers.getBuffer(BlackDogBeamRenderer.ALPHA_ENERGY);
            for (var mech : shields) {
                boolean fp = mc.player.getVehicle() == mech && mc.options.getCameraType().isFirstPerson();
                renderUnifiedShieldBody(shieldAlpha, pose, mech, partial, fp, time);
            }
            buffers.endBatch(BlackDogBeamRenderer.ALPHA_ENERGY);
            var shieldTrim = buffers.getBuffer(BlackDogBeamRenderer.ADDITIVE_ENERGY);
            for (var mech : shields) {
                boolean fp = mc.player.getVehicle() == mech && mc.options.getCameraType().isFirstPerson();
                renderUnifiedShieldTrim(shieldTrim, pose, mech, partial, fp, time);
            }
            pose.popPose();
            buffers.endBatch(BlackDogBeamRenderer.ADDITIVE_ENERGY);
        }
    }

    private static double shieldForwardBase(BestMechEntity mech, float partial) {
        int pulse = mech.shieldPulseSynced();
        int chargeRaw = mech.shieldChargeSynced();
        double lunge = 0.0;
        if (pulse > 0 && chargeRaw<=100) {
            double t = Mth.clamp(1.0 - (pulse - partial) / 10.0, 0.0, 1.0);
            lunge = Math.sin(Math.pow(t, 0.55) * Math.PI) * 1.65;
        }
        double rushPush = chargeRaw > 100 ? 0.55 : chargeRaw > 0 ? -0.22 * (chargeRaw / 100.0) : 0.0;
        return mech.getBbWidth() * 0.86 + lunge + rushPush;
    }

    private static Vec3 shieldArcPoint(Vec3 origin, Vec3 fwd, Vec3 right, double f, double fwdBase, double bowDepth, double halfW) {
        double a = f * (Math.PI * 0.5);
        return origin.add(fwd.scale(fwdBase + Math.cos(a) * bowDepth)).add(right.scale(Math.sin(a) * halfW));
    }

    /** Wide & tall seamless curved Aegis energy barrier surface (double width, raised crown, zero seams). */
    private static void renderUnifiedShieldBody(VertexConsumer buf, PoseStack pose, BestMechEntity mech,
                                                float partial, boolean firstPerson, double time) {
        Vec3 origin = mech.getPosition(partial);
        float yaw = Mth.rotLerp(partial, mech.yRotO, mech.getYRot());
        Vec3 fwd = Vec3.directionFromRotation(0, yaw).normalize();
        Vec3 right = new Vec3(-fwd.z, 0, fwd.x);
        double w = mech.getBbWidth(), h = mech.getBbHeight();
        double halfW = w * 1.32;
        double bowDepth = w * 0.36;
        double fwdBase = shieldForwardBase(mech, partial);
        int chargeRaw = mech.shieldChargeSynced();
        int pulse = mech.shieldPulseSynced();
        boolean rushing = chargeRaw > 100;
        float chargeFrac = rushing ? 1f : chargeRaw / 100f;
        float bashFlash = pulse > 0 ? Math.min(1f, pulse / 10f) : 0f;
        float blockFlash = pulse < 0 ? Math.min(1f, -pulse / 6f) : 0f;
        float flash = Math.max(bashFlash, blockFlash);

        float baseAlpha = firstPerson ? 0.11f : 0.26f;
        if (mech.energy()<3500 && !(mech.getControllingPassenger() instanceof net.minecraft.world.entity.player.Player pilot && pilot.isCreative()))
            baseAlpha *= .72f+.28f*(float)Math.sin(time*.56);
        float bodyAlpha = Math.min(firstPerson ? 0.28f : 0.52f, baseAlpha + chargeFrac * 0.10f + flash * 0.22f);
        float edgeAlpha = Math.min(firstPerson ? 0.36f : 0.62f, bodyAlpha * 1.42f);
        int coreColor = bashFlash > 0.25f ? 0x9cf8ff : rushing ? 0x62ecff : blockFlash > 0.2f ? 0x7ef2ff : 0x2aa8ef;
        int rimTint = bashFlash > 0.25f ? 0xd2fdff : rushing ? 0x9cf7ff : 0x1d7ed1;

        final int segments = 24;
        var matrix = pose.last().pose();
        for (int i = 0; i < segments; i++) {
            double f0 = -1.0 + 2.0 * i / segments;
            double f1 = -1.0 + 2.0 * (i + 1) / segments;
            double u0 = Math.abs(f0), u1 = Math.abs(f1);
            Vec3 p0 = shieldArcPoint(origin, fwd, right, f0, fwdBase, bowDepth, halfW);
            Vec3 p1 = shieldArcPoint(origin, fwd, right, f1, fwdBase, bowDepth, halfW);
            double b0 = h * (0.00 + 0.09 * u0 * u0), t0 = h * (1.16 - 0.14 * u0 * u0);
            double b1 = h * (0.00 + 0.09 * u1 * u1), t1 = h * (1.16 - 0.14 * u1 * u1);
            double m0 = (b0 + t0) * 0.5, m1 = (b1 + t1) * 0.5;
            shieldQuad(buf, matrix, p0.add(0, b0, 0), p1.add(0, b1, 0), p1.add(0, m1, 0), p0.add(0, m0, 0),
                    rimTint, edgeAlpha, coreColor, bodyAlpha);
            shieldQuad(buf, matrix, p0.add(0, m0, 0), p1.add(0, m1, 0), p1.add(0, t1, 0), p0.add(0, t0, 0),
                    coreColor, bodyAlpha, rimTint, edgeAlpha);
        }
    }

    /** Continuous glowing perimeter rim, holographic scan band, bash shockwave arcs, and rush wake ribbons. */
    private static void renderUnifiedShieldTrim(VertexConsumer buf, PoseStack pose, BestMechEntity mech,
                                                float partial, boolean firstPerson, double time) {
        Vec3 origin = mech.getPosition(partial);
        float yaw = Mth.rotLerp(partial, mech.yRotO, mech.getYRot());
        Vec3 fwd = Vec3.directionFromRotation(0, yaw).normalize();
        Vec3 right = new Vec3(-fwd.z, 0, fwd.x);
        double w = mech.getBbWidth(), h = mech.getBbHeight();
        double halfW = w * 1.32;
        double bowDepth = w * 0.36;
        double fwdBase = shieldForwardBase(mech, partial) + 0.02;
        int chargeRaw = mech.shieldChargeSynced();
        int pulse = mech.shieldPulseSynced();
        boolean rushing = chargeRaw > 100;
        float chargeFrac = rushing ? 1f : chargeRaw / 100f;
        float bashFlash = pulse > 0 ? Math.min(1f, pulse / 10f) : 0f;
        float blockFlash = pulse < 0 ? Math.min(1f, -pulse / 6f) : 0f;
        float flash = Math.max(bashFlash, blockFlash);
        float shimmer = 0.88f + 0.12f * (float) Math.sin(time * (rushing ? 0.95 : 0.32));

        float rimAlpha = Math.min(1f, (firstPerson ? 0.48f : 0.84f) * shimmer + chargeFrac * 0.16f + flash * 0.30f);
        int rimColor = rushing || flash > 0.25f ? 0xe4feff : chargeFrac > 0.35f ? 0xaaf5ff : 0x6ee6ff;
        double rimThick = rushing || bashFlash > 0.2f ? 0.14 : 0.095;

        final int segments = 24;
        var matrix = pose.last().pose();
        double waveH = 0.12 + ((time * (rushing ? 0.08 : 0.025)) % 0.76);
        if (blockFlash>0) {
            int hit=mech.shieldHit();
            double x=((hit&2047)/1000d-1)*halfW, y=((hit>>>11)&1023)*h/1000d;
            double radius=(.26+1-blockFlash)*((hit&(1<<21))!=0 ? 1.9 : 1);
            Vec3[] ring=new Vec3[6];
            for(int i=0;i<6;i++) {
                double a=i*Math.PI/3;
                double side=Math.clamp((x+radius*Math.cos(a))/halfW,-.99,.99);
                ring[i]=shieldArcPoint(origin,fwd,right,Math.asin(side)*2/Math.PI,fwdBase,bowDepth,halfW)
                        .add(0,Math.clamp(y+radius*Math.sin(a),.1*h,h),0);
            }
            for(int i=0;i<6;i++) {
                Vec3 p=ring[i], q=ring[(i+1)%6];
                Vec3 normal=q.subtract(p).cross(fwd).normalize().scale(.09);
                shieldQuad(buf,matrix,p,q,q.add(normal),p.add(normal),0xffffff,blockFlash,0x82eaff,.14f*blockFlash);
            }
        }
        float waveAlpha = Math.min(0.75f, (firstPerson ? 0.12f : 0.24f) + chargeFrac * 0.24f + flash * 0.35f);

        for (int i = 0; i < segments; i++) {
            double f0 = -1.0 + 2.0 * i / segments;
            double f1 = -1.0 + 2.0 * (i + 1) / segments;
            double u0 = Math.abs(f0), u1 = Math.abs(f1);
            Vec3 p0 = shieldArcPoint(origin, fwd, right, f0, fwdBase, bowDepth, halfW);
            Vec3 p1 = shieldArcPoint(origin, fwd, right, f1, fwdBase, bowDepth, halfW);
            double b0 = h * (0.00 + 0.09 * u0 * u0), t0 = h * (1.16 - 0.14 * u0 * u0);
            double b1 = h * (0.00 + 0.09 * u1 * u1), t1 = h * (1.16 - 0.14 * u1 * u1);

            // Continuous top & bottom glowing borders
            shieldQuad(buf, matrix, p0.add(0, t0 - rimThick, 0), p1.add(0, t1 - rimThick, 0),
                    p1.add(0, t1, 0), p0.add(0, t0, 0), rimColor, rimAlpha * 0.32f, rimColor, rimAlpha);
            shieldQuad(buf, matrix, p0.add(0, b0, 0), p1.add(0, b1, 0),
                    p1.add(0, b1 + rimThick, 0), p0.add(0, b0 + rimThick, 0), rimColor, rimAlpha, rimColor, rimAlpha * 0.32f);

            // Smooth upward-sweeping holographic energy contour band
            double w0 = Mth.lerp(waveH, b0 + 0.10, t0 - 0.10);
            double w1 = Mth.lerp(waveH, b1 + 0.10, t1 - 0.10);
            shieldQuad(buf, matrix, p0.add(0, w0 - 0.06, 0), p1.add(0, w1 - 0.06, 0),
                    p1.add(0, w1 + 0.06, 0), p0.add(0, w0 + 0.06, 0), 0x8ef4ff, 0f, 0x8ef4ff, waveAlpha);

            // Left & right continuous vertical edge trims
            if (i == 0) {
                Vec3 inner = shieldArcPoint(origin, fwd, right, f0 + 0.055, fwdBase, bowDepth, halfW);
                shieldQuad(buf, matrix, p0.add(0, b0, 0), inner.add(0, b0, 0), inner.add(0, t0, 0), p0.add(0, t0, 0),
                        rimColor, rimAlpha, rimColor, rimAlpha * 0.22f);
            } else if (i == segments - 1) {
                Vec3 inner = shieldArcPoint(origin, fwd, right, f1 - 0.055, fwdBase, bowDepth, halfW);
                shieldQuad(buf, matrix, inner.add(0, b1, 0), p1.add(0, b1, 0), p1.add(0, t1, 0), inner.add(0, t1, 0),
                        rimColor, rimAlpha * 0.22f, rimColor, rimAlpha);
            }
        }

        // Dramatic expanding curved holographic shockwave arcs on Left-Click Shield Bash (clearly visible in 1st & 3rd person!)
        if (pulse > 0) {
            double bashT = Mth.clamp(1.0 - (pulse - partial) / 10.0, 0.0, 1.0);
            for (int wave = 0; wave < 2; wave++) {
                double wt = Mth.clamp(bashT * 1.25 - wave * 0.22, 0.0, 1.0);
                if (wt <= 0.0 || wt >= 1.0) continue;
                float aFade = (float) ((1.0 - wt) * (1.0 - wt)) * (wave == 0 ? 0.95f : 0.65f);
                double waveFwd = fwdBase + 0.35 + wt * (wave == 0 ? 4.4 : 2.9);
                double waveHalfW = halfW * (0.96 + wt * 0.34);
                double waveBow = bowDepth * (1.1 + wt * 0.45);
                double bandH = (wave == 0 ? 0.52 : 0.34) * (1.0 - wt * 0.45);
                int wCol = wave == 0 ? 0xe6feff : 0x5eeaff;
                for (int i = 0; i < segments; i++) {
                    double f0 = -1.0 + 2.0 * i / segments;
                    double f1 = -1.0 + 2.0 * (i + 1) / segments;
                    double u0 = Math.abs(f0), u1 = Math.abs(f1);
                    Vec3 q0 = shieldArcPoint(origin, fwd, right, f0, waveFwd, waveBow, waveHalfW);
                    Vec3 q1 = shieldArcPoint(origin, fwd, right, f1, waveFwd, waveBow, waveHalfW);
                    double cy0 = h * (0.58 - 0.08 * u0 * u0);
                    double cy1 = h * (0.58 - 0.08 * u1 * u1);
                    // Expanding central kinetic shockwave ribbon
                    shieldQuad(buf, matrix, q0.add(0, cy0 - bandH, 0), q1.add(0, cy1 - bandH, 0),
                            q1.add(0, cy1, 0), q0.add(0, cy0, 0), wCol, 0f, wCol, aFade);
                    shieldQuad(buf, matrix, q0.add(0, cy0, 0), q1.add(0, cy1, 0),
                            q1.add(0, cy1 + bandH, 0), q0.add(0, cy0 + bandH, 0), wCol, aFade, wCol, 0f);
                }
            }
        }

        // High-speed plasma ram wake ribbons while charging forward
        if (rushing) {
            Vec3 prow = origin.add(fwd.scale(fwdBase + bowDepth + 0.12));
            for (int side : new int[]{-1, 1}) {
                Vec3 tipMid = prow.add(right.scale(side * 0.25)).add(0, h * 0.56, 0);
                Vec3 wingMid = origin.add(fwd.scale(fwdBase - 0.4)).add(right.scale(side * (halfW + 0.35))).add(0, h * 0.44, 0);
                BlackDogBeamRenderer.tube(buf, pose, tipMid, wingMid, 0.07, 0xd8fcff, firstPerson ? 0.42f : 0.85f, 5);
                Vec3 tipHi = prow.add(right.scale(side * 0.25)).add(0, h * 0.88, 0);
                Vec3 wingHi = origin.add(fwd.scale(fwdBase - 0.4)).add(right.scale(side * (halfW + 0.25))).add(0, h * 0.78, 0);
                BlackDogBeamRenderer.tube(buf, pose, tipHi, wingHi, 0.055, 0x6eeeff, firstPerson ? 0.35f : 0.72f, 5);
                Vec3 tipLo = prow.add(right.scale(side * 0.25)).add(0, h * 0.22, 0);
                Vec3 wingLo = origin.add(fwd.scale(fwdBase - 0.4)).add(right.scale(side * (halfW + 0.25))).add(0, h * 0.18, 0);
                BlackDogBeamRenderer.tube(buf, pose, tipLo, wingLo, 0.055, 0x6eeeff, firstPerson ? 0.35f : 0.72f, 5);
            }
        }
    }

    private static void shieldQuad(VertexConsumer buf, org.joml.Matrix4f m, Vec3 a, Vec3 b, Vec3 c, Vec3 d,
                                   int col1, float a1, int col2, float a2) {
        int r1 = (col1 >> 16) & 255, g1 = (col1 >> 8) & 255, b1 = col1 & 255, al1 = Math.clamp(Math.round(a1 * 255), 0, 255);
        int r2 = (col2 >> 16) & 255, g2 = (col2 >> 8) & 255, b2 = col2 & 255, al2 = Math.clamp(Math.round(a2 * 255), 0, 255);
        buf.addVertex(m, (float) a.x, (float) a.y, (float) a.z).setColor(r1, g1, b1, al1);
        buf.addVertex(m, (float) b.x, (float) b.y, (float) b.z).setColor(r1, g1, b1, al1);
        buf.addVertex(m, (float) c.x, (float) c.y, (float) c.z).setColor(r2, g2, b2, al2);
        buf.addVertex(m, (float) d.x, (float) d.y, (float) d.z).setColor(r2, g2, b2, al2);
    }

    private static void renderOreSonar(RenderLevelStageEvent event, Minecraft mc) {
        long now = mc.level.getGameTime();
        if (now >= sonarUntil) {
            if (!sonarPositions.isEmpty()) { sonarPositions = java.util.List.of(); sonarTiers = java.util.List.of(); }
            return;
        }
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(true);
        double elapsed = Math.max(0.0, (now - sonarStart) + partial);
        float remaining = Math.max(0f, (sonarUntil - now - partial) / 140f);
        float fade = Math.min(1f, remaining * 3.0f);
        float pulse = 0.78f + 0.22f * Mth.sin((now + partial) * 0.42f);
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        var buffers = mc.renderBuffers().bufferSource();
        VertexConsumer quads = buffers.getBuffer(SONAR_XRAY_QUADS);
        pose.pushPose();
        pose.translate(-cam.x, -cam.y, -cam.z);
        var m = pose.last().pose();

        // Expanding 3D sonar pulse wave ring during the first 1.2 seconds (24 ticks)
        if (elapsed < 24.0) {
            double r = 1.5 + (elapsed / 24.0) * 16.0;
            float ringAlpha = (float) (1.0 - elapsed / 24.0) * 0.75f;
            BlackDogBeamRenderer.ring(quads, pose, sonarOrigin, new Vec3(1, 0, 0), new Vec3(0, 0, 1), r, 0.22, 0x52ecff, ringAlpha);
        }

        // X-ray glowing translucent ore cubes + crisp outer wireframe bars (visible through stone!)
        for (int i = 0; i < sonarPositions.size(); i++) {
            BlockPos pos = sonarPositions.get(i);
            // Reveal ores progressively as the sonar wave sweeps past them
            double dist = Math.sqrt(pos.distToCenterSqr(sonarOrigin));
            if (elapsed < 24.0 && dist > 1.5 + (elapsed / 24.0) * 17.0) continue;
            int tier = i < sonarTiers.size() ? sonarTiers.get(i) : 0;
            int rgb = tier == 2 ? 0xffc838 : tier == 1 ? 0x4eeeff : 0x58e0a8;
            float faceA = (tier == 2 ? 0.30f : tier == 1 ? 0.22f : 0.14f) * fade * pulse;
            float edgeA = (tier == 2 ? 0.92f : tier == 1 ? 0.78f : 0.56f) * fade * pulse;
            drawXrayOreBox(quads, m, pos.getX(), pos.getY(), pos.getZ(), rgb, faceA, edgeA);
        }
        pose.popPose();
        buffers.endBatch(SONAR_XRAY_QUADS);
    }

    private static void drawXrayOreBox(VertexConsumer buf, org.joml.Matrix4f m, int bx, int by, int bz, int rgb, float faceAlpha, float edgeAlpha) {
        float x0 = bx + 0.06f, y0 = by + 0.06f, z0 = bz + 0.06f;
        float x1 = bx + 0.94f, y1 = by + 0.94f, z1 = bz + 0.94f;
        int r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
        int fa = Math.clamp(Math.round(faceAlpha * 255), 0, 255);
        int ea = Math.clamp(Math.round(edgeAlpha * 255), 0, 255);
        // 6 translucent glowing inner faces
        quad(buf, m, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, r, g, b, fa);
        quad(buf, m, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, r, g, b, fa);
        quad(buf, m, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0, r, g, b, fa);
        quad(buf, m, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, r, g, b, fa);
        quad(buf, m, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, r, g, b, fa);
        quad(buf, m, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1, r, g, b, fa);
        // Crisp glowing horizontal frame strips on top & bottom so silhouette pops cleanly
        float t = 0.055f;
        float ox0 = bx + 0.02f, oy0 = by + 0.02f, oz0 = bz + 0.02f;
        float ox1 = bx + 0.98f, oy1 = by + 0.98f, oz1 = bz + 0.98f;
        for (float yy : new float[]{oy0, oy1 - t}) {
            quad(buf, m, ox0, yy, oz0, ox1, yy, oz0, ox1, yy + t, oz0, ox0, yy + t, oz0, r, g, b, ea);
            quad(buf, m, ox0, yy, oz1, ox1, yy, oz1, ox1, yy + t, oz1, ox0, yy + t, oz1, r, g, b, ea);
            quad(buf, m, ox0, yy, oz0, ox0, yy, oz1, ox0, yy + t, oz1, ox0, yy + t, oz0, r, g, b, ea);
            quad(buf, m, ox1, yy, oz0, ox1, yy, oz1, ox1, yy + t, oz1, ox1, yy + t, oz0, r, g, b, ea);
        }
        // 4 glowing vertical corner pillars
        for (float xx : new float[]{ox0, ox1 - t}) {
            for (float zz : new float[]{oz0, oz1 - t}) {
                quad(buf, m, xx, oy0, zz, xx + t, oy0, zz, xx + t, oy1, zz, xx, oy1, zz, r, g, b, ea);
                quad(buf, m, xx, oy0, zz, xx, oy0, zz + t, xx, oy1, zz + t, xx, oy1, zz, r, g, b, ea);
            }
        }
    }

    private static void quad(VertexConsumer buf, org.joml.Matrix4f m,
                             float x0, float y0, float z0, float x1, float y1, float z1,
                             float x2, float y2, float z2, float x3, float y3, float z3,
                             int r, int g, int b, int a) {
        buf.addVertex(m, x0, y0, z0).setColor(r, g, b, a);
        buf.addVertex(m, x1, y1, z1).setColor(r, g, b, a);
        buf.addVertex(m, x2, y2, z2).setColor(r, g, b, a);
        buf.addVertex(m, x3, y3, z3).setColor(r, g, b, a);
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
        // Crisp lens-flare emitter disc (no sphere!).
        BlackDogBeamRenderer.disc(buffer, pose, muzzle, right, up, 0.24 * pulse, 10, coreTint, 0.72f, outerColor, 0f);
        BlackDogBeamRenderer.flareSpike(buffer, pose, muzzle, right, up, 0.34 * pulse, 0.04, 0xffffff, 0.90f);
        BlackDogBeamRenderer.flareSpike(buffer, pose, muzzle, up, right, 0.34 * pulse, 0.04, 0xffffff, 0.90f);

        // Crisp non-spherical plasma impact flare, hexagonal shockwave & ricochet streaks.
        BlackDogBeamRenderer.laserImpact(buffer, pose, impact, axis, right, up, (float) time, 1.0f, outerColor, coreTint, true);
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

        int outer = overcharge ? 0xff6a1a : 0x53cfff;
        int core = overcharge ? 0xffe885 : 0xe5fcff;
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
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        var buffers = mc.renderBuffers().bufferSource();
        VertexConsumer lines = buffers.getBuffer(RenderType.lines());
        pose.pushPose();
        pose.translate(-cam.x, -cam.y, -cam.z);

        for (BlockPos pos : mech.digPlane(mc.player, hit)) {
            boolean inReach = new net.minecraft.world.phys.AABB(pos).distanceToSqr(from) <= reach * reach;
            drawBlockBox(pose, lines, mc.level, pos, inReach);
        }
        pose.popPose();
        buffers.endBatch(RenderType.lines());
    }

    private static void renderLightExcavationPreview(PoseStack pose, Minecraft mc, cn.starfall.blueprint.IndustrialMech mech) {
        Vec3 from = mc.player.getEyePosition(mc.getTimer().getGameTimeDeltaPartialTick(true));
        double reach = mech.mineReach();
        BlockHitResult hit = mc.level.clip(new ClipContext(from, from.add(mc.player.getLookAngle().scale(reach)),
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, mc.player));
        if (hit.getType() != HitResult.Type.BLOCK) return;
        boolean chain = mech.isChainTarget(mc.player, hit.getBlockPos());
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        var buffers = mc.renderBuffers().bufferSource();
        VertexConsumer lines = buffers.getBuffer(RenderType.lines());
        pose.pushPose();
        pose.translate(-cam.x, -cam.y, -cam.z);
        double maxDist = reach + 1.5;
        for (BlockPos pos : mech.digPreview(mc.player, hit)) {
            var state = mc.level.getBlockState(pos);
            if (state.isAir()) continue;
            boolean inReach = new AABB(pos).distanceToSqr(from) <= maxDist * maxDist;
            boolean valid = inReach && mech.canPreviewMine(state);
            if (chain && valid) {
                LevelRenderer.renderLineBox(pose, lines, new AABB(pos).inflate(0.005), 1.0f, 0.80f, 0.25f, 0.92f);
            } else if (valid) {
                LevelRenderer.renderLineBox(pose, lines, new AABB(pos).inflate(0.004), 0.35f, 0.92f, 0.85f, 0.85f);
            } else {
                LevelRenderer.renderLineBox(pose, lines, new AABB(pos).inflate(0.004), 0.92f, 0.35f, 0.35f, 0.45f);
            }
        }
        pose.popPose();
        buffers.endBatch(RenderType.lines());
    }

    private static void drawBlockBox(PoseStack pose, VertexConsumer lines, Level level, BlockPos pos, boolean inReach) {
        var state = level.getBlockState(pos);
        if (state.isAir()) return;
        boolean valid = inReach && !state.hasBlockEntity() && level.getFluidState(pos).isEmpty()
                && state.getDestroySpeed(level, pos) >= 0;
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
