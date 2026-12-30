package cn.starfall.blueprint;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/** A hit selects one provider. Interception consumes the shot before passive mitigation. */
@EventBusSubscriber(modid=StarfallBlueprint.ID)
public final class BestDefense {
    private BestDefense() {}
    private static final int[] PERCENT={0,22,35,45,53,59,64,68,71,74};
    public static int percent(int count) { return PERCENT[Math.clamp(count,0,9)]; }
    static final int LIGHT=2, MISSILE=5, HEAVY=8;
    private static int radius(int n) { return n>=9?16:n>=7?13:n>=4?10:8; }
    record Guard(BestMechEntity provider,int count,int cost,int delay,double distance) {
        float reduce(float amount) { return amount*(100-percent(count))/100f; }
        boolean betterThan(Guard other) {
            if (other==null || count!=other.count) return other==null || count>other.count;
            return distance<other.distance || distance==other.distance && provider.getId()<other.provider.getId();
        }
        void commit(Vec3 point) {
            provider.spend(cost);
            if (delay>0) provider.defenseDelay(delay);
            Vec3 start=provider.getEyePosition();
            var drone=BestMechDrones.dispatch(provider,BestMechDrones.Kind.DEFENSE,start.lerp(point,.45),12);
            provider.combatSystems().beam(drone==null?start:drone.position(),point);
        }
    }
    static Guard guard(BestMechEntity target,LivingEntity enemy,int tier,Vec3 point) {
        Guard best=null;
        for (var hull:target.level().getEntitiesOfClass(BestMechEntity.class,target.getBoundingBox().inflate(16))) {
            int n=BestMechDrones.count(hull,BestMechDrones.Kind.DEFENSE);
            if (n==0 || n<tier || tier>0 && hull.defenseDelay()>0 || !(hull.getControllingPassenger() instanceof Player pilot)) continue;
            int cost=tier==0?2500*n:tier==LIGHT?2500:tier==MISSILE?5000:9000;
            if (tier==0) {
                while (n>0 && !hull.ready(2500*n)) n--;
                if (n==0) continue;
                cost=2500*n;
            }
            double distance=hull.distanceToSqr(target);
            var system=hull.combatSystems();
            if (distance>radius(n)*radius(n) || !system.active(pilot,cost) || !system.hostile(pilot,enemy)
                    || !BestMechSupport.isFriendly(hull,target) || !hull.level().mayInteract(pilot,target.blockPosition())
                    || !system.visible(hull.getEyePosition(),target.getEyePosition())) continue;
            if (point!=null && (hull.getEyePosition().distanceToSqr(point)>radius(n)*radius(n)
                    || !hull.level().mayInteract(pilot,BlockPos.containing(point)) || !system.visible(hull.getEyePosition(),point))) continue;
            int delay=tier==0?0:n==9?3:n>=6?6:n>=3?10:16;
            Guard next=new Guard(hull,n,cost,delay,distance);
            if (next.betterThan(best)) best=next;
        }
        return best;
    }

    // Segment ends at cover/impact. A cannon uses its actual piercing trace, not the telegraph.
    static Vec3 intercept(LivingEntity enemy,Vec3 from,Vec3 end,int tier,float damage) {
        return intercept(enemy,from,end,tier,damage,false);
    }
    static Vec3 intercept(LivingEntity enemy,Vec3 from,Vec3 end,int tier,float damage,boolean inFlight) {
        if (enemy.level().isClientSide || enemy instanceof Player || from.distanceToSqr(end)<1e-8) return null;
        Vec3 dir=end.subtract(from).normalize();
        var targets=enemy.level().getEntitiesOfClass(BestMechEntity.class,new AABB(from,end).inflate(6),m->!m.wrecked() && m.isAlive());
        targets.sort(java.util.Comparator.comparingDouble(m->from.distanceToSqr(m.getBoundingBox().getCenter())));
        for (var hull:targets) {
            Vec3 center=hull.getBoundingBox().getCenter();
            double ahead=center.subtract(from).dot(dir);
            if (ahead<=0) continue;
            var body=hull.getBoundingBox().inflate(tier==HEAVY?.55:.35);
            Vec3 point=body.contains(from)?from:body.clip(from,end).orElse(null);
            // Never extend a terminated ray through cover or a different entity. Only predict
            // a free-flying round to its first visible intersection with the protected hull.
            if (point==null && inFlight && end.distanceToSqr(center)<36) {
                Vec3 future=body.clip(from,from.add(dir.scale(ahead+1))).orElse(null);
                if (future!=null && BestMechMissile.chunksLoaded(hull.level(),end,future)
                        && hull.combatSystems().visible(end,future)) point=end;
            }
            // Sweep the wider shield even when the projectile would miss the narrower hull.
            if (hull.shielding() && hull.getControllingPassenger() instanceof Player pilot && hull.combatSystems().hostile(pilot,enemy)
                    && hull.level().mayInteract(pilot,hull.blockPosition())) {
                Vec3 front=Vec3.directionFromRotation(0,hull.getYRot());
                double inward=-front.dot(dir);
                double width=hull.getBbWidth(),depth=front.dot(from.subtract(center));
                if (inward>0 && depth>0) {
                    double t=(depth-width*1.1)/inward;
                    Vec3 entry=from.add(dir.scale(Math.max(0,t)));
                    double side=Math.abs(entry.subtract(center).dot(new Vec3(-front.z,0,front.x)));
                    if (t<=from.distanceTo(end) && (t>=0 || point!=null) && side<=width*1.32
                            && Math.abs(entry.y-center.y)<=hull.getBbHeight()*.62
                            && hull.level().hasChunkAt(BlockPos.containing(entry)) && hull.level().mayInteract(pilot,BlockPos.containing(entry))
                            && hull.tryBlock(from,damage)) return entry;
                }
            }
            if (point==null || !hull.level().hasChunkAt(BlockPos.containing(point))) continue;
            Vec3 contact=point.subtract(dir.scale(Math.min(2,from.distanceTo(point))));
            var guard=guard(hull,enemy,tier,contact);
            if (guard!=null) { guard.commit(contact); return contact; }
            if (tier!=HEAVY) break;
        }
        return null;
    }
    @SubscribeEvent
    public static void arrow(EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof AbstractArrow arrow) || arrow instanceof ThrownTrident || arrow.level().isClientSide
                || !(arrow.getOwner() instanceof LivingEntity owner) || owner instanceof Player || arrow.getDeltaMovement().lengthSqr()<.001) return;
        Vec3 from=arrow.position(),end=from.add(arrow.getDeltaMovement());
        if (!BestMechMissile.chunksLoaded(arrow.level(),from,end)) return;
        var hit=arrow.level().clip(new net.minecraft.world.level.ClipContext(from,end,net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE,arrow));
        boolean free=hit.getType()==HitResult.Type.MISS;
        if (intercept(owner,from,free?end:hit.getLocation(),LIGHT,(float)(arrow.getBaseDamage()*arrow.getDeltaMovement().length()),free)!=null) {
            arrow.discard(); event.setCanceled(true);
        }
    }
}
