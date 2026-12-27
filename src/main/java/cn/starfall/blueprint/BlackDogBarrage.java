package cn.starfall.blueprint;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** A salvo keeps its original footprint even if the operator changes aim. */
final class BlackDogBarrage {
    private static final Map<Player,BlackDogBarrage> ACTIVE=new WeakHashMap<>();
    private final ItemStack watch;
    private final ResourceKey<Level> dimension;
    private final Vec3 center;
    private final int duration;
    private int age;

    private BlackDogBarrage(ItemStack watch,ResourceKey<Level> dimension,Vec3 center) {
        this.watch=watch;
        this.dimension=dimension;
        this.center=center;
        duration=3*(24+BlackDogTuning.bonus(CatalogueEquipment.getData(watch),BlackDogTuning.Stat.BARRAGE));
    }

    static boolean start(Player p,ItemStack watch) {
        if (!p.isAlive() || p.isSpectator() || ACTIVE.containsKey(p)
                || !BlackDogArmor.has(watch,"barrage")) return false;
        int cost=BlackDogTuning.energy(CatalogueEquipment.getData(watch),"barrage",48000);
        if (BlackDogArmor.charge(watch)<=cost) return Lingchuan.fail(p,"lc.power_missing");
        var eye=p.getEyePosition();
        var hit=p.level().clip(new ClipContext(eye,eye.add(p.getLookAngle().scale(64)),
                ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p));
        BlackDogArmor.spend(watch,cost);
        ACTIVE.put(p,new BlackDogBarrage(watch,p.level().dimension(),hit.getLocation()));
        return true;
    }

    static void cancel(Player p) { ACTIVE.remove(p); }

    static void tick(Player p,ItemStack watch) {
        var volley=ACTIVE.get(p);
        if (volley==null) return;
        if (!p.isAlive() || p.isSpectator() || p.level().dimension()!=volley.dimension || watch!=volley.watch
                || !BlackDogArmor.has(watch,"barrage") || BlackDogArmor.charge(watch)==0) {
            cancel(p);
            return;
        }
        if (volley.age%3==0) launch(p,volley.center,10);
        if (++volley.age>=volley.duration) cancel(p);
    }

    static void launch(LivingEntity shooter,Vec3 center,double radius) {
        var level=(ServerLevel)shooter.level();
        var missile=BlackDogWeapons.MISSILE.get().create(level);
        if (missile==null) return;
        double angle=shooter.getRandom().nextDouble()*Math.PI*2;
        double r=radius*Math.sqrt(shooter.getRandom().nextDouble());
        Vec3 aim=center.add(Math.cos(angle)*r,0,Math.sin(angle)*r);
        Vec3 from=shooter.getEyePosition();
        Vec3 direction=aim.subtract(from).normalize();
        missile.barrageTarget=aim;
        missile.setOwner(shooter);
        missile.setPos(from);
        missile.setDeltaMovement(direction.scale(1.8));
        level.addFreshEntity(missile);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK,aim.x,aim.y+.25,aim.z,6,.35,.1,.35,.05);
        shooter.playSound(SoundEvents.FIREWORK_ROCKET_LAUNCH,.65f,.85f);
    }
}
