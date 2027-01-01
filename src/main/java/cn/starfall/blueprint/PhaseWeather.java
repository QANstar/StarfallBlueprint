package cn.starfall.blueprint;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.*;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import static cn.starfall.blueprint.EsperNetworking.Pattern.*;

/** Transient fields stop with their caster, without loading terrain or making water changes permanent. */
final class PhaseWeather {
    private static final Vec3 UP=new Vec3(0,1,0);
    private static final Map<ServerLevel,List<Field>> FIELDS=new WeakHashMap<>();
    private static final class Field {
        final UUID owner;
        final Vec3 velocity;
        float radius;
        final int rank;
        Vec3 center;
        int ticks;
        boolean steam, flying;
        Field(ServerPlayer p,Vec3 center,Vec3 velocity,float radius,int rank,int ticks){
            this.owner=p.getUUID();this.center=center;this.velocity=velocity;
            this.radius=radius;this.rank=rank;this.ticks=ticks;
        }
    }
    static void fx(ServerPlayer p,EsperNetworking.Pattern type,Vec3 at,float size,int ticks){
        EsperNetworking.fracture(p.serverLevel(),type,at,UP,size,ticks);
        if(type==ICE || type==FLAME_WAVE || type==SOLAR_FLARE) {
            double spread=size*.38;
            p.serverLevel().sendParticles(type==ICE?ParticleTypes.SNOWFLAKE:ParticleTypes.FLAME,
                    at.x,at.y+.45,at.z,24,spread,.42,spread,.085);
            if(type==ICE) {
                p.serverLevel().sendParticles(ParticleTypes.CLOUD,at.x,at.y+.18,at.z,12,spread,.04,spread,.03);
                EsperEffects.sound(p.serverLevel(),at,SoundEvents.GLASS_BREAK,1.55f);
            }
        }
    }
    static void ray(ServerPlayer p,Vec3 from,Vec3 to){
        EsperNetworking.fracture(p.serverLevel(),Q_RAY,from,to.subtract(from).normalize(),(float)from.distanceTo(to),8);
    }
    private static Vec3 origin(ServerPlayer p,float size) {
        Vec3 eye=p.getEyePosition();
        var block=p.level().clip(new ClipContext(eye,eye.add(0,size+1.1,0),ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p));
        return eye.lerp(block.getLocation(),.95);
    }
    static void sun(ServerPlayer p,float progress) {
        float size=.55f+progress*2.85f;
        fx(p,SUN,origin(p,size),size,4);
    }
    static void launch(ServerPlayer p,int n,float progress) {
        var d=Esper.data(p);
        int heat=Math.min(d.getInt("Heat"),30);
        d.putInt("Heat",d.getInt("Heat")-heat);
        float size=.65f+2.75f*progress+heat*.015f;
        var start=origin(p,size);
        var end=EsperEffects.trace(p,48);
        var aimed=EsperEffects.target(p,end,t->PhaseCombat.valid(p,t));
        if(aimed!=null) end=aimed.getBoundingBox().getCenter();
        Vec3 velocity=end.subtract(start).normalize().scale(1.5);
        var sun=new Field(p,start,velocity,size,n,34);
        sun.flying=true;
        sun.steam=Esper.level(d,Esper.Skill.SHOCK)>0 && d.getLong("GlacierUntil")>p.level().getGameTime();
        if(sun.steam)d.remove("GlacierUntil");
        FIELDS.computeIfAbsent(p.serverLevel(),l->new ArrayList<>()).add(sun);
        EsperEffects.sound(p.serverLevel(),start,SoundEvents.FIRECHARGE_USE,.65f);
    }
    static void cyclone(ServerPlayer p,Vec3 pos,int n){
        float r=4.5f+n*.5f;
        FIELDS.computeIfAbsent(p.serverLevel(),l->new ArrayList<>()).add(new Field(p,pos,Vec3.ZERO,r,n,60));
        fx(p,VORTEX,pos,r,60);
        EsperEffects.sound(p.serverLevel(),pos,SoundEvents.TRIDENT_RIPTIDE_3.value(),.72f);
    }
    static void tick(LevelTickEvent.Post e){
        if(!(e.getLevel() instanceof ServerLevel level))return;
        ThermalSkills.tick(level);
        var list=FIELDS.get(level);
        if(list==null)return;
        list.removeIf(field->{
            if(!(level.getEntity(field.owner) instanceof ServerPlayer p) || !p.isAlive() || p.isSpectator()
                    || Esper.school(Esper.data(p))!=Esper.School.THERMAL || !level.hasChunkAt(BlockPos.containing(field.center)))return true;
            field.ticks--;
            if(field.flying)return fly(level,p,field);
            if(field.steam) {
                if(field.ticks%3==0)level.sendParticles(ParticleTypes.CLOUD,field.center.x,field.center.y+.5,field.center.z,
                        14,field.radius*.43,.48,field.radius*.43,.09);
                if(field.ticks%12==0) for(var t:PhaseCombat.near(p,field.center,field.radius)){
                    PhaseCombat.hit(p,t,2+field.rank*.6f);
                    EsperEffects.push(t,t.getDeltaMovement().add(0,.36,0));
                }
                return field.ticks<=0;
            }
            if(field.ticks%4==0) for(var t:PhaseCombat.near(p,field.center,field.radius+1)){
                Vec3 delta=field.center.subtract(t.position()).multiply(1,0,1);
                var spin=delta.normalize().cross(UP).scale(.54);
                EsperEffects.push(t,delta.scale(.12).add(spin).add(0,t.getY()<field.center.y+3?.38:-.2,0));
                if(field.ticks%12==0)PhaseCombat.hit(p,t,2+field.rank*.65f);
            }
            return field.ticks<=0;
        });
        if(list.isEmpty())FIELDS.remove(level);
    }
    private static boolean fly(ServerLevel level,ServerPlayer p,Field f){
        Vec3 next=f.center.add(f.velocity);
        if(!level.hasChunkAt(BlockPos.containing(next)) || !level.getWorldBorder().isWithinBounds(BlockPos.containing(next)))return true;
        var block=level.clip(new ClipContext(f.center,next,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p));
        f.center=block.getLocation();
        var area=new AABB(f.center,f.center).inflate(Math.max(.8,f.radius*.7));
        boolean impact=block.getType()==HitResult.Type.BLOCK || f.ticks<=0
                || !level.getEntitiesOfClass(LivingEntity.class,area,t->PhaseCombat.valid(p,t)).isEmpty();
        if(!impact){
            EsperNetworking.fracture(level,SUN,f.center,f.velocity,f.radius,2);
            return false;
        }
        float radius=3+f.radius*1.65f;
        fx(p,SOLAR_FLARE,f.center,radius,26);
        EsperEffects.sound(level,f.center,SoundEvents.GENERIC_EXPLODE.value(),.78f);
        for(var t:PhaseCombat.near(p,f.center,radius))
            PhaseCombat.thermal(p,t,true,8+f.rank*2+f.radius*5,false);
        if(f.steam) {
            f.flying=false;
            f.radius=radius;
            f.ticks=48;
            EsperEffects.sound(level,f.center,SoundEvents.FIRE_EXTINGUISH,.68f);
            return false;
        }
        return true;
    }
    static int freeze(ServerPlayer p,Vec3 at,int radius){
        if(!PlayerManual.allows(p,PlayerManual.ESPER))return 0;
        var world=p.serverLevel();
        var base=BlockPos.containing(at);
        int changed=0;
        for(int x=-radius;x<=radius;x++)for(int z=-radius;z<=radius;z++){
            if(x*x+z*z>radius*radius)continue;
            for(int y=1;y>=-3;y--){
                var pos=base.offset(x,y,z);
                if(!world.hasChunkAt(pos) || !world.isInWorldBounds(pos) || !world.getWorldBorder().isWithinBounds(pos))break;
                var state=world.getBlockState(pos);
                if(!state.is(Blocks.WATER) || !state.getFluidState().isSource() || !world.isEmptyBlock(pos.above()))continue;
                if(!Outpost.allows(world,pos) || !world.mayInteract(p,pos) || !EsperDomain.allows(world,p,Vec3.atCenterOf(pos)))break;
                var ice=Blocks.FROSTED_ICE.defaultBlockState();
                if (!ice.canSurvive(world,pos) || !world.isUnobstructed(ice,pos,net.minecraft.world.phys.shapes.CollisionContext.empty()))break;
                if(world.setBlockAndUpdate(pos,ice)){
                    world.scheduleTick(pos,Blocks.FROSTED_ICE,100+world.random.nextInt(60));
                    changed++;
                }
                break;
            }
        }
        return changed;
    }
}
