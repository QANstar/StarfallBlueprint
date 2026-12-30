package cn.starfall.blueprint;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.*;
import org.joml.Vector3f;

public final class BlackDogBeam extends Entity {
    public static final int TRACER_MISS=11, TRACER_HIT=12, TRACER_BLOCK=13, BARRAGE_IMPACT=14;
    public boolean tracer() { return style() >= TRACER_MISS && style() <= TRACER_BLOCK; }
    public double flightTicks() { return Math.clamp(end().length()/12.0, 1.5, 4.5); }
    private static final EntityDataAccessor<Vector3f> END=SynchedEntityData.defineId(BlackDogBeam.class,EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Integer> STYLE=SynchedEntityData.defineId(BlackDogBeam.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> SHIELD_OWNER=SynchedEntityData.defineId(BlackDogBeam.class,EntityDataSerializers.INT);
    public BlackDogBeam(EntityType<? extends BlackDogBeam> type,Level level){super(type,level);noPhysics=true;}
    private static final EntityDataAccessor<Float> CONTACT=SynchedEntityData.defineId(BlackDogBeam.class,EntityDataSerializers.FLOAT);
    @Override protected void defineSynchedData(SynchedEntityData.Builder b){b.define(END,new Vector3f());b.define(STYLE,0);b.define(SHIELD_OWNER,-1);b.define(CONTACT,1f);}
    public void contact(float fraction){entityData.set(CONTACT,Math.clamp(fraction,0f,1f));}
    public float contact(){return entityData.get(CONTACT);}
    public void shieldOwner(int id){entityData.set(SHIELD_OWNER,id);}
    public int shieldOwner(){return entityData.get(SHIELD_OWNER);}
    public void configure(Vec3 end,int style){entityData.set(END,end.toVector3f());entityData.set(STYLE,style);}
    public Vec3 end(){return new Vec3(entityData.get(END));}
    public int style(){return entityData.get(STYLE);}
    public int lifetime(){return style()==BARRAGE_IMPACT?18:style()==10?34:style()==9?26:style()==7?20:style()==8?18:style()==6?16:style()==5?10:style()==1?16:style()==3?18:8;}
    @Override public void tick(){
        super.tick();
        if((!level().isClientSide || tracer()) && tickCount>=lifetime()) { discard(); return; }
        if(level().isClientSide && style()==BARRAGE_IMPACT && tickCount==1) {
            for(int i=0;i<18;i++){
                double angle=(i+random.nextDouble())*Math.PI/9;
                double speed=.3+random.nextDouble()*.35;
                level().addParticle(i%3==0 ? net.minecraft.core.particles.ParticleTypes.CAMPFIRE_COSY_SMOKE
                        : net.minecraft.core.particles.ParticleTypes.FLAME,getX(),getY()+.25,getZ(),
                        Math.cos(angle)*speed,.1+random.nextDouble()*.24,Math.sin(angle)*speed);
            }
        }
        if(!level().isClientSide || !tracer()) return;
        if(tickCount==3 || tickCount==6) level().addParticle(net.minecraft.core.particles.ParticleTypes.SMOKE,
                getX(),getY(),getZ(),0,.04,0);
        if(style()!=TRACER_BLOCK || tickCount!=Math.ceil(flightTicks())) return;
        Vec3 hit=position().add(end());
        var pos=net.minecraft.core.BlockPos.containing(hit.add(end().normalize().scale(.025)));
        var state=level().getBlockState(pos);
        if(state.isAir()) return;
        var chip=new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK,state);
        for(int i=0;i<5;i++) level().addParticle(chip,hit.x,hit.y,hit.z,
                (random.nextDouble()-.5)*.25,random.nextDouble()*.18,(random.nextDouble()-.5)*.25);
    }
    @Override public boolean shouldRenderAtSqrDistance(double distance){return distance<512d*512;}
    @Override public AABB getBoundingBoxForCulling(){return new AABB(position(),position().add(end())).inflate(style()>=6?16:3);}
    @Override protected void readAdditionalSaveData(CompoundTag d){}
    @Override protected void addAdditionalSaveData(CompoundTag d){}
}
