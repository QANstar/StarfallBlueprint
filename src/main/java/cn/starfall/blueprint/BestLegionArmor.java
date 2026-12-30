package cn.starfall.blueprint;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Normalized chassis coordinates: width along X/Z, height along Y, nose toward +Z. */
final class BestLegionArmor {
    private record Plate(int capacity, AABB box) {}
    private static final List<Plate> SHIELD=List.of(new Plate(180,new AABB(-.86,.12,.27,.86,.89,.50)));
    private static final List<Plate> TANK=List.of(new Plate(12,new AABB(-.34,.4,-.52,.34,.86,-.24)));
    private static final AABB HYDRAULICS=new AABB(-.47,.31,-.5,.47,.72,-.16);
    private static final List<Plate> DRILL=List.of(new Plate(140,new AABB(-.49,.22,.21,.49,.68,.50)));
    private static final List<Plate> TURRET=List.of(new Plate(100,new AABB(-.38,.48,-.32,.38,.93,.38)));
    private static final List<Plate> TITAN=List.of(
            new Plate(200,new AABB(-.36,.59,.17,0,.82,.32)),
            new Plate(200,new AABB(0,.59,.17,.36,.82,.32)),
            new Plate(160,new AABB(-.50,.82,-.20,.50,.95,.16)),
            new Plate(160,new AABB(-.24,.62,-.50,.24,.94,-.24)));
    private static final AABB[] ARMS={new AABB(-.5,.38,-.14,-.36,.78,.28),new AABB(.36,.38,-.14,.5,.78,.28)};
    private static final AABB CORE=new AABB(-.13,.64,.12,.13,.78,.26);
    private final BestLegion unit;
    private final List<Plate> plates;
    private final float[] hp;

    BestLegionArmor(BestLegion unit, BestLegion.Kind kind) {
        this.unit=unit;
        plates=switch(kind) {
            case BASTION -> SHIELD;
            case SLAG_THROWER -> TANK;
            case BORER -> DRILL;
            case SIEGE_CARRIER -> TURRET;
            case DELUGE -> TITAN;
            default -> List.of();
        };
        hp=new float[plates.size()];
        for (int i=0;i<hp.length;i++) hp[i]=plates.get(i).capacity;
    }

    void save(CompoundTag tag) {
        if (hp.length==0) return;
        var data=new CompoundTag();
        for (int i=0;i<hp.length;i++) data.putFloat("Part"+i,hp[i]);
        tag.put("LegionPlates",data);
    }
    void load(CompoundTag tag) {
        var data=tag.getCompound("LegionPlates");
        for (int i=0;i<hp.length;i++) {
            int max=plates.get(i).capacity;
            float value=data.contains("Part"+i)?data.getFloat("Part"+i):max;
            hp[i]=Float.isFinite(value)?Math.clamp(value,0f,(float)max):0;
        }
        sync();
    }
    private void sync() {
        int broken=0;
        for (int i=0;i<hp.length;i++) if (hp[i]<=0) broken|=1<<i;
        unit.brokenPlates(broken);
    }
    private float angle() { return (float)Math.toRadians(unit.yBodyRot); }
    private Vec3 local(Vec3 world) {
        double w=unit.getBbWidth();
        return world.subtract(unit.position()).yRot(angle()).multiply(1/w,1d/unit.getBbHeight(),1/w);
    }
    private Vec3 world(Vec3 local) {
        return unit.position().add(local.multiply(unit.getBbWidth(),unit.getBbHeight(),unit.getBbWidth()).yRot(-angle()));
    }
    private boolean faces(Vec3 origin,Plate plate) {
        if (plates==SHIELD && (unit.staggered() || unit.preparing() || unit.recovering())) return false;
        if (plates==DRILL && unit.staggered()) return false;
        if (plates==TANK) return origin.z<-.25;
        if (plates==TURRET) return true;
        if (plates==TITAN) {
            if (plate==TITAN.get(3)) return unit.delugePhase()>=2 && origin.z<-.24;
            if (plate==TITAN.get(2)) return origin.y>.78 || origin.z>.16 || Math.abs(origin.x)>.5;
            if (unit.delugePhase()==3) return Math.abs(origin.x)>.36;
        }
        return origin.z>.18 && origin.z>Math.abs(origin.x)*.42 && origin.z>Math.abs(origin.y-.55)*.42;
    }
    static BestLegion cover(net.minecraft.world.entity.Mob victim,Vec3 from,Vec3 to) {
        BestLegion best=null;double distance=from.distanceToSqr(victim.getBoundingBox().getCenter());
        for (var guard:victim.level().getEntitiesOfClass(BestLegion.class,victim.getBoundingBox().inflate(8),
                e->e.kind()==BestLegion.Kind.BASTION && e.isAlive() && !e.plateBroken(0) && BestSquad.sameGroup(e,victim))) {
            var armor=guard.plates;Vec3 origin=armor.local(from);Plate shield=SHIELD.getFirst();
            if (!armor.faces(origin,shield) || armor.local(victim.position()).z>=0) continue;
            var contact=shield.box.clip(origin,armor.local(to));if (contact.isEmpty()) continue;
            double d=from.distanceToSqr(armor.world(contact.get()));
            if (d<distance) { best=guard;distance=d; }
        }
        return best;
    }
    private Vec3 aim(Vec3 from) {
        Vec3 origin=local(from), best=null;
        double distance=Double.MAX_VALUE;
        for (int i=0;i<hp.length;i++) {
            Plate plate=plates.get(i);
            if (plates==TITAN && i<2 && unit.delugePhase()==3) continue;
            if (unit.plateBroken(i) || !faces(origin,plate)) continue;
            Vec3 point=world(plate.box.getCenter());
            double d=from.distanceToSqr(point);
            if (d<distance) { best=point; distance=d; }
        }
        return best;
    }
    static Vec3 aimPoint(LivingEntity victim,Vec3 from,boolean ap) {
        if (ap && victim instanceof BestLegion unit) {
            Vec3 point=unit.plates.aim(from);
            if (point!=null) return point;
        }
        return victim.getBoundingBox().getCenter();
    }
    static int priority(LivingEntity victim,Vec3 from) {
        if (victim instanceof BestLegion unit && unit.plates.aim(from)!=null) return 0;
        return BestOrdnance.armored(victim)?1:2;
    }

    private record Contact(int index,Vec3 point,double distance) {}
    record Loss(int index,Vec3 point,float amount) {}
    record Result(float hull,List<Loss> losses,boolean stopped) {}
    Result resolve(Vec3 start,Vec3 end,BestOrdnance.Profile profile,float damage) {
        if (hp.length==0) return new Result(damage,List.of(),false);
        Vec3 from=local(start), to=local(end);
        if (plates==SHIELD && from.z<Math.abs(from.x)*.42 && HYDRAULICS.clip(from,to).isPresent()) damage*=1.4f;
        if (plates==DRILL && unit.staggered() && from.z>.2 && DRILL.getFirst().box.clip(from,to).isPresent()) damage*=1.5f;
        if (plates==TANK) {
            var tank=TANK.getFirst();var point=tank.box.clip(from,to);
            if (hp[0]>0 && profile!=BestOrdnance.Profile.BLAST && faces(from,tank) && point.isPresent())
                return new Result(damage,List.of(new Loss(0,world(point.get()),damage*profile.efficiency)),false);
            return new Result(damage,List.of(),false);
        }
        var path=new ArrayList<Contact>();
        for (int i=0;i<hp.length;i++) {
            Plate plate=plates.get(i);
            if (hp[i]<=0) continue;
            boolean arm=plates==TITAN && i<2;
            boolean exposed=faces(from,plate) && !(arm && unit.delugePhase()==3);
            Vec3 point=!exposed?null:plate.box.contains(from)?from:plate.box.clip(from,to).orElse(null);
            if (arm && (from.z>.18 || from.x*ARMS[i].getCenter().x>0)) {
                Vec3 limb=ARMS[i].clip(from,to).orElse(null);
                if (limb!=null && (point==null || from.distanceToSqr(limb)<from.distanceToSqr(point))) point=limb;
            }
            if (!exposed && point==null) continue;
            // Direct rays own one side of the seam; a strong blast may spend its budget on both.
            if (plates==TITAN && i==0 && point!=null && point.x==0 && to.x>=0
                    && (profile!=BestOrdnance.Profile.BLAST || damage<24)) continue;
            // Off-axis splash reaches only nearby exposed parts, not every plate on a secondary hull.
            if (point==null && profile==BestOrdnance.Profile.BLAST && damage>=24 && plates==TITAN
                    && start.distanceToSqr(world(plate.box.getCenter()))<=4
                    && BestSquad.clear(unit,start,world(plate.box.getCenter()))) point=plate.box.getCenter();
            if (point!=null) path.add(new Contact(i,point,from.distanceToSqr(point)));
        }
        path.sort(Comparator.comparingDouble(Contact::distance));
        if (plates==TITAN && path.isEmpty() && from.z>.25 && (unit.delugePhase()==3 || profile==BestOrdnance.Profile.SNIPER)) {
            var core=CORE.clip(from,to);
            if (core.isPresent() && (unit.delugePhase()==3 || hp[core.get().x<0?0:1]<=0)) damage*=1.5f;
        }
        // Only the absorbed share costs shot energy. Structural efficiency is not a hull multiplier.
        float remaining=damage;
        var losses=new ArrayList<Loss>();
        boolean stopped=false;
        if (profile==BestOrdnance.Profile.BLAST && path.size()>1) {
            float share=damage*profile.absorption*profile.efficiency/path.size();
            for (Contact hit:path) {
                float loss=Math.min(share,hp[hit.index]);remaining-=loss/profile.efficiency;
                losses.add(new Loss(hit.index,world(hit.point),loss));
            }
            return new Result(Math.max(0,remaining),losses,false);
        }
        for (Contact hit:path) {
            float loss=Math.min(hp[hit.index],remaining*profile.absorption*profile.efficiency);
            losses.add(new Loss(hit.index,world(hit.point),loss));
            remaining-=loss/profile.efficiency;
            stopped=loss<hp[hit.index];
            if (stopped || profile!=BestOrdnance.Profile.OVERLOAD) break;
        }
        return new Result(Math.max(0,remaining),losses,stopped);
    }
    void commit(Result result) {
        if (!(unit.level() instanceof ServerLevel server)) return;
        for (Loss loss:result.losses) {
            int i=loss.index;
            if (hp[i]<=0) continue;
            hp[i]=Math.max(0,hp[i]-loss.amount);
            Vec3 p=loss.point;
            server.sendParticles(ParticleTypes.CRIT,p.x,p.y,p.z,hp[i]>0?4:24,.18,.18,.18,.18);
            if (hp[i]==0) {
                if (unit.isAlive() && (plates==SHIELD || plates==TANK)) BestSquad.breakdown(unit);
                if (plates==TANK) BestLegionRound.burst(unit,p,3,9,false);
                unit.playSound(SoundEvents.IRON_GOLEM_DAMAGE,1.6f,.65f);
                server.sendParticles(ParticleTypes.ELECTRIC_SPARK,p.x,p.y,p.z,20,.3,.3,.3,.25);
            }
        }
        if (!result.losses.isEmpty()) sync();
    }
}
