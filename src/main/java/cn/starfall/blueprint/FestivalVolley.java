package cn.starfall.blueprint;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.sounds.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** One non-colliding display per shot, never an explosive projectile. */
public final class FestivalVolley extends Entity {
    private static final EntityDataAccessor<Vector3f> OFFSET=SynchedEntityData.defineId(FestivalVolley.class,EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Boolean> RADIAL=SynchedEntityData.defineId(FestivalVolley.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Long> START=SynchedEntityData.defineId(FestivalVolley.class,EntityDataSerializers.LONG);

    FestivalVolley(EntityType<? extends FestivalVolley> type,Level level){
        super(type,level);
        noPhysics=noCulling=true;
    }
    static boolean ring(Player player){
        return spawn(player.level(),player.getEyePosition(),Vec3.ZERO,true);
    }
    static boolean shell(Level level,Vec3 start,Vec3 end){
        return spawn(level,start,end.subtract(start),false);
    }
    private static boolean spawn(Level level,Vec3 origin,Vec3 offset,boolean radial){
        if(level.isClientSide || !Double.isFinite(offset.lengthSqr()))return false;
        var volley=new FestivalVolley(BestMechMissiles.VOLLEY.get(),level);
        volley.setPos(origin);
        volley.entityData.set(OFFSET,offset.toVector3f());
        volley.entityData.set(RADIAL,radial);
        volley.entityData.set(START,level.getGameTime());
        if(!level.addFreshEntity(volley))return false;
        volley.sound(origin,SoundEvents.FIREWORK_ROCKET_LAUNCH,2);
        return true;
    }
    public boolean radial(){return entityData.get(RADIAL);}
    public Vec3 offset(){return new Vec3(entityData.get(OFFSET));}
    public int age(){return (int)(level().getGameTime()-entityData.get(START));}
    @Override public boolean shouldRenderAtSqrDistance(double distance){return distance<224*224;}
    @Override protected void defineSynchedData(SynchedEntityData.Builder b){
        b.define(OFFSET,new Vector3f());b.define(RADIAL,false);b.define(START,0L);
    }
    @Override protected void readAdditionalSaveData(CompoundTag tag){}
    @Override protected void addAdditionalSaveData(CompoundTag tag){}
    @Override public void tick(){
        super.tick();
        if(level().isClientSide)return;
        int age=age();
        if(age>=80){discard();return;}
        if(age==20 || age==29){
            Vec3 center=radial()?position().add(0,12,0):position().add(offset());
            sound(center,age==20?SoundEvents.FIREWORK_ROCKET_LARGE_BLAST:SoundEvents.FIREWORK_ROCKET_TWINKLE,8);
        }
    }
    private void sound(Vec3 pos,SoundEvent sound,float range){
        level().playSound(null,pos.x,pos.y,pos.z,sound,SoundSource.PLAYERS,range,1);
    }
}
