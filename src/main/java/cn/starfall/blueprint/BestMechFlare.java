package cn.starfall.blueprint;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/** Impact rings perpendicular to the action, including vertical drilling and overhead shots. */
final class BestMechFlare {
    static void rings(ServerLevel level, Vec3 hit, Vec3 normal, int tier) {
        if (tier <= 0) return;
        Vec3 axis = normal.normalize();
        Vec3 reference = Math.abs(axis.y) > .9 ? new Vec3(1,0,0) : new Vec3(0,1,0);
        Vec3 tangent = axis.cross(reference).normalize();
        Vec3 bitangent = axis.cross(tangent);
        for (int ring = 1; ring <= tier; ring++) {
            int count = ring == 1 ? 8 : 12;
            for (int i = 0; i < count; i++) {
                double angle = Math.PI * 2 * (i + .25 * ring) / count;
                Vec3 radial = tangent.scale(Math.cos(angle)).add(bitangent.scale(Math.sin(angle)));
                Vec3 at = hit.add(radial.scale(.65 * ring)).add(axis.scale(.14 * ring));
                Vec3 drift = radial.scale(.10 * ring).add(axis.scale(.04));
                level.sendParticles(ring == 1 ? ParticleTypes.ELECTRIC_SPARK : ParticleTypes.END_ROD,
                        at.x, at.y, at.z, 0, drift.x, drift.y, drift.z, 1);
            }
        }
    }
    private BestMechFlare() {}
}
