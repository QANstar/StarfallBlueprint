package cn.starfall.blueprint;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.level.BlockEvent;

record AirWeaponShot(Vec3 center, Vec3 axis) {
    private Vec3 muzzle() { return center.add(axis.scale(0.56)); }
    private static boolean loaded(ServerLevel l,BlockPos p) {
        return !l.isOutsideBuildHeight(p) && l.getWorldBorder().isWithinBounds(p) && l.hasChunkAt(p);
    }
    boolean valid(ServerLevel l) {
        return axis.lengthSqr()>0.99 && loaded(l,BlockPos.containing(muzzle()));
    }

    private Vec3 visibleEnd(ServerLevel l,int range) {
        var start=muzzle();
        Vec3 end=start;
        for (int i=1;i<=range;i++) {
            var point=start.add(axis.scale(i));
            if (!loaded(l,BlockPos.containing(point))) break;
            end=point;
        }
        return l.clip(new ClipContext(start,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,
                net.minecraft.world.phys.shapes.CollisionContext.empty())).getLocation();
    }

    void pulse(ServerLevel l) {
        var start=muzzle();
        Vec3 end=visibleEnd(l,96);
        Entity target=null;
        for (Entity e:l.getEntities((Entity)null,new AABB(start,end).inflate(0.35),Entity::isPickable)) {
            var bounds=e.getBoundingBox().inflate(0.3);
            var hit=bounds.contains(start) ? start : bounds.clip(start,end).orElse(null);
            if (hit!=null && (target==null || start.distanceToSqr(hit)<start.distanceToSqr(end))) {
                end=hit;
                target=e;
            }
        }
        if (target!=null) target.hurt(l.damageSources().magic(),7);
        BlackDogWeapons.beam(l,start,end,5);
        l.sendParticles(ParticleTypes.ELECTRIC_SPARK,end.x,end.y,end.z,4,0.12,0.12,0.12,0.04);
        l.playSound(null,BlockPos.containing(start),HaijiaSounds.LASER.get(),SoundSource.BLOCKS,0.45F,1.65F);
    }

    boolean launch(ServerLevel l) {
        var shot=Haijia.STRIKE.get().create(l);
        if (shot==null) return false;
        Vec3 start=muzzle(), end=visibleEnd(l,96);
        LivingEntity lock=null;
        double nearest=96*96;
        for (var e:l.getEntitiesOfClass(LivingEntity.class,new AABB(start,end).inflate(9),e->e instanceof Enemy && e.isAlive())) {
            var aim=e.getBoundingBox().getCenter();
            var delta=aim.subtract(start);
            double distance=delta.lengthSqr();
            if (distance>=nearest || delta.normalize().dot(axis)<0.996) continue;
            if (l.clip(new ClipContext(start,aim,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,shot)).getType()!=HitResult.Type.MISS) continue;
            nearest=distance;
            lock=e;
        }
        shot.configure(2,null,1);
        shot.projectileSource(null,lock);
        shot.setPos(start);
        shot.setDeltaMovement(axis.scale(3.2));
        if (!l.addFreshEntity(shot)) return false;
        l.playSound(null,BlockPos.containing(start),HaijiaSounds.MISSILE.get(),SoundSource.BLOCKS,0.85F,0.8F);
        return true;
    }

    Bore lance(ServerLevel l) {
        var start=muzzle();
        l.playSound(null,BlockPos.containing(start),HaijiaSounds.LASER.get(),SoundSource.BLOCKS,2.1F,0.55F);
        l.sendParticles(ParticleTypes.FLASH,start.x,start.y,start.z,1,0,0,0,0);
        return new Bore();
    }

    // Advance a disk of parallel rays in the world frame captured at ignition.
    // A protected cell stops its own ray, so an intact wall shadows the area behind it.
    final class Bore {
        private final Vec3 step;
        private final int layers;
        private final List<Vec3> offsets=new ArrayList<>();
        private final BitSet stopped=new BitSet();
        private final Set<UUID> hit=new HashSet<>();
        private int depth=1, cursor;
        private Vec3 drawn=muzzle();
        Bore() {
            // Slice on the dominant world axis. Rotating a square grid of samples
            // directly would skip voxels at oblique angles.
            double major=Math.max(Math.abs(axis.x),Math.max(Math.abs(axis.y),Math.abs(axis.z)));
            step=axis.scale(1/major);
            layers=(int)Math.floor(80*major);
            Vec3 right=Math.abs(axis.x)==major ? new Vec3(0,1,0) : new Vec3(1,0,0);
            Vec3 up=Math.abs(axis.z)==major && Math.abs(axis.x)!=major && Math.abs(axis.y)!=major
                    ? new Vec3(0,1,0) : new Vec3(0,0,1);
            offsets.add(Vec3.ZERO);
            for (int i=-6;i<=6;i++) for (int j=-6;j<=6;j++) {
                var offset=right.scale(i).add(up.scale(j));
                if ((i!=0 || j!=0) && offset.cross(axis).lengthSqr()<=16.00001) offsets.add(offset);
            }
        }

        boolean advance(ServerLevel l) {
            var budget=OrbitalTerrainBudget.get(l.getServer());
            var actor=FakePlayerFactory.getMinecraft(l);
            long started=System.nanoTime();
            int limit=Math.min(layers,depth+7);
            try {
                while (depth<=limit && budget.available(started)) {
                    int ray=cursor++;
                    if (!stopped.get(ray)) {
                        Vec3 point=center.add(step.scale(depth)).add(offsets.get(ray).scale(Math.min(1,depth/5.0)));
                        BlockPos p=BlockPos.containing(point);
                        budget.scans--;
                        if (!loaded(l,p) || !Outpost.allows(l,p) || !l.mayInteract(actor,p)) stopped.set(ray);
                        else {
                            var state=l.getBlockState(p);
                            if (!state.isAir()) {
                                float hardness=state.getDestroySpeed(l,p);
                                if (hardness<0 || hardness>100 || state.hasBlockEntity() || !state.getFluidState().isEmpty()
                                        || NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(l,p,state,actor)).isCanceled()) {
                                    stopped.set(ray);
                                } else {
                                    budget.blocks--;
                                    if (!l.setBlock(p,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL)) stopped.set(ray);
                                }
                            }
                        }
                        if (stopped.get(0)) return true;
                    }
                    if (cursor==offsets.size()) {
                        cursor=0;
                        depth++;
                    }
                }
            } finally {
                budget.spent+=System.nanoTime()-started;
                if (depth>1) draw(l,center.add(step.scale(depth-1)));
            }
            return depth>layers;
        }

        private void draw(ServerLevel l,Vec3 end) {
            if (end.distanceToSqr(drawn)<0.01) return;
            BlackDogWeapons.beam(l,drawn,end,1);
            for (var e:l.getEntities((Entity)null,new AABB(drawn,end).inflate(2.5),Entity::isPickable)) {
                var bounds=e.getBoundingBox().inflate(2);
                if ((bounds.contains(drawn) || bounds.clip(drawn,end).isPresent()) && hit.add(e.getUUID()))
                    e.hurt(l.damageSources().magic(),90);
            }
            l.sendParticles(ParticleTypes.END_ROD,end.x,end.y,end.z,9,0.85,0.85,0.85,0.12);
            drawn=end;
        }
    }
}
