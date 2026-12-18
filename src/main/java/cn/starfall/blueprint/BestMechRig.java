package cn.starfall.blueprint;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Foundry skeleton in model pixels. Shared by the render layer and world-space effects. */
public record BestMechRig(float width, float height) {
    public static final BestMechRig COMBAT = new BestMechRig(1.14f, 1.20f);
    public static final BestMechRig UNIVERSAL = new BestMechRig(1.27f, 1.34f);
    public static final float HULL = -8 * Mth.DEG_TO_RAD;
    public static final float HALF_PI = Mth.PI / 2;
    public static final float AXIS = 13.6f;
    public float shoulder() { return 12.5f * width; }
    public float rail() { return 3 * width + 2.35f; }
    public float carriage() { return 8 * height; }
    public static float upper(float pitch) { return -.48f + .46f * pitch; }
    public static float elbow(float pitch) { return pitch - HALF_PI - upper(pitch); }

    public enum Socket {
        LASER(13.5f, 4.4f), REPEATER(13.75f, 11.4f), LONG(13.35f, 17.6f), POD(13.5f, 8.1f), BLADE(13.6f, 34.5f);
        public final float y, reach;
        Socket(float y, float reach) { this.y = y; this.reach = reach; }
        public static Socket of(String key) {
            return switch (key) {
                case BestMechCombatSystems.MACHINE_GUN -> REPEATER;
                case BestMechCombatSystems.SNIPER -> LONG;
                case BestMechCombatSystems.EXPLOSIVE -> POD;
                case BestMechCombatSystems.MELEE -> BLADE;
                default -> LASER;
            };
        }
    }

    public Vec3 effectOffset(float yawDegrees, float pitchDegrees, Socket socket) {
        float pitch = pitchDegrees * Mth.DEG_TO_RAD;
        // MobRenderer's origin is 1.501 blocks above the feet before model scaling.
        Vector3f p = new Matrix4f().rotateY(Mth.PI - yawDegrees * Mth.DEG_TO_RAD)
                .scale(-BestMechSize.PIXEL, -BestMechSize.PIXEL, BestMechSize.PIXEL)
                .translate(0, 24 - 1.501f * 16 - 33.5f * height, 0).rotateX(HULL)
                .translate(shoulder(), -10 * height, 0).rotateX(upper(pitch) - HULL)
                .translate(0, 8 * height, 0).rotateX(elbow(pitch))
                .translate(rail(), carriage(), 0).rotateX(HALF_PI)
                .transformPosition(new Vector3f(0, socket.y - AXIS, -socket.reach));
        return new Vec3(p.x, p.y, p.z);
    }

    public static final float POD_PITCH = -.52f;
    public static float tubeX(int index) { return (index % 3 - 1) * 3.1f; }
    public static float tubeY(int index) { return index < 3 ? -1.55f : 1.55f; }
    public Vec3 tubeOffset(float yaw, int index) {
        Vector3f p = new Matrix4f().rotateY(Mth.PI - yaw * Mth.DEG_TO_RAD)
                .scale(-BestMechSize.PIXEL, -BestMechSize.PIXEL, BestMechSize.PIXEL)
                .translate(0, 24 - 1.501f * 16 - 33.5f * height, 0).rotateX(HULL)
                .translate(-13 * width, -20 * height, 5 * width).rotateX(POD_PITCH - HULL)
                .transformPosition(new Vector3f(tubeX(index), tubeY(index), -9));
        return new Vec3(p.x, p.y, p.z);
    }

    /** World-space muzzle offset of the dorsal-left shoulder heavy railgun turret. */
    public Vec3 railgunOffset(float yawDegrees, float pitchDegrees) {
        float pitch = pitchDegrees * Mth.DEG_TO_RAD;
        Vector3f p = new Matrix4f().rotateY(Mth.PI - yawDegrees * Mth.DEG_TO_RAD)
                .scale(-BestMechSize.PIXEL, -BestMechSize.PIXEL, BestMechSize.PIXEL)
                .translate(0, 24 - 1.501f * 16 - 33.5f * height, 0).rotateX(HULL)
                .translate(13.0f * width, -18.2f * height - 3.5f, 1.5f * width)
                .rotateX(pitch - HULL)
                .transformPosition(new Vector3f(0, 0, -37.2f));
        return new Vec3(p.x, p.y, p.z);
    }

    /** World-space nozzle offset of the right engineering arm (port_arm -> ram -> slide -> coupler tip). */
    public Vec3 repairOffset(float yawDegrees, float pitchDegrees) {
        float pitch = pitchDegrees * Mth.DEG_TO_RAD;
        float armRoll = 8 * Mth.DEG_TO_RAD;
        float ramRest = -18 * Mth.DEG_TO_RAD;
        Vector3f p = new Matrix4f().rotateY(Mth.PI - yawDegrees * Mth.DEG_TO_RAD)
                .scale(-BestMechSize.PIXEL, -BestMechSize.PIXEL, BestMechSize.PIXEL)
                .translate(0, 24 - 1.501f * 16 - 33.5f * height, 0).rotateX(HULL)
                .translate(-shoulder(), -10 * height, 0).rotateZ(armRoll).rotateX(HULL - .32f + .32f * pitch)
                .translate(0, 8 * height, -width).rotateX(ramRest - .52f + .68f * pitch)
                .translate(-(4 * width + 2.8f), carriage(), 0).rotateX(HALF_PI)
                .transformPosition(new Vector3f(0, 14.0f - AXIS, -8.8f));
        return new Vec3(p.x, p.y, p.z);
    }
}
