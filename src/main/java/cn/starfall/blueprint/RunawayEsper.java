package cn.starfall.blueprint;

import java.util.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import static cn.starfall.blueprint.Esper.Skill.*;
import static cn.starfall.blueprint.EsperNetworking.Pattern.*;
import static cn.starfall.blueprint.Esper.Skill.COLLAPSE;
import static cn.starfall.blueprint.Esper.Skill.PORTAL;

/** Four independent rotations. Utility skills operate on the encounter, never on player inventories. */
public final class RunawayEsper extends Monster {
    static final Esper.Skill[][] ROTATIONS={
        {BLINK,SLASH,PULL,LOCK,Esper.Skill.COLLAPSE,STORAGE,VOLLEY,SHIFT,SLING,Esper.Skill.PORTAL,
                PROJECTION,STRATA,BARRIER,SANCTUM,DOMAIN},
        {INDUCTION,SPARK,BOOST,IONIZE,ARC,FEED,INSULATE,PARALYZE,LANCE,SCAN,PULSE,OVERDRIVE,STORM,SURGE},
        {ECHO,PROBE,DUET,LINK,FISSION,SWAP,INTERFERENCE,SHELTER,RUPTURE,CONVERGE,CASCADE},
        {FROSTBITE,EMBER,HAIL,SINK,RIME,FLARE,FLAMETHROWER,TEMPER,GLACIER,ICEBLADE,SOLAR,TITAN,INVERSION}
    };
    private final ServerBossEvent bar=new ServerBossEvent(getDisplayName(),BossEvent.BossBarColor.PURPLE,BossEvent.BossBarOverlay.PROGRESS);
    private final List<PhaseEcho> copies=new ArrayList<>();
    private int step, delay=35, shield, reserve, charge, temper, observed, ionized;
    private Vec3 aim, anchor;
    private Esper.Skill paired;
    private Esper.Skill ultimate;
    private int castAge, readyAt=45;
    private Vec3 field;
    private final List<Vec3> strikes=new ArrayList<>();
    RunawayEsper(EntityType<RunawayEsper> type,Level world) {
        super(type,world);
        setPersistenceRequired();
        xpReward=120;
    }
    static AttributeSupplier.Builder attributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH,480).add(Attributes.ARMOR,12)
                .add(Attributes.SCALE,1.16).add(Attributes.ATTACK_DAMAGE,6).add(Attributes.MOVEMENT_SPEED,.31)
                .add(Attributes.KNOCKBACK_RESISTANCE,.7).add(Attributes.FOLLOW_RANGE,42);
    }
    @Override protected void registerGoals() {
        goalSelector.addGoal(1,new MeleeAttackGoal(this,1,true));
        targetSelector.addGoal(1,new NearestAttackableTargetGoal<>(this,Player.class,true));
    }
    @Override public void startSeenByPlayer(ServerPlayer p){super.startSeenByPlayer(p);bar.addPlayer(p);}
    @Override public void stopSeenByPlayer(ServerPlayer p){super.stopSeenByPlayer(p);bar.removePlayer(p);}
    @Override public boolean hurt(DamageSource source,float amount) {
        if (source.getEntity()!=null && !level().isClientSide) {
            if (ultimate==SANCTUM && castAge>=20 && distanceToSqr(field)<49) amount*=.55f;
            if (shield>0) {
                shield--;
                fx(GUARD,position(),2);
                return false;
            }
            if (ultimate==null && !copies.isEmpty() && random.nextInt(8)==0) {
                exchange();
                return false;
            }
        }
        return super.hurt(source,amount);
    }
    private void exchange() {
        if (copies.isEmpty()) return;
        var e=copies.removeFirst();
        if (e.isAlive()) blink(e.position());
        e.discard();
    }
    private void blink(Vec3 pos) {
        if (EsperEffects.safe((ServerLevel)level(),this,pos,true)) {
            fx(RIFT,position(),2);
            teleportTo(pos.x,pos.y,pos.z);
            fx(RIFT,pos,2);
        }
    }
    private void fx(EsperNetworking.Pattern pattern,Vec3 pos,float size) {
        EsperNetworking.fracture((ServerLevel)level(),pattern,pos.add(0,1,0),new Vec3(0,1,0),size,14);
    }
    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        bar.setProgress(getHealth()/getMaxHealth());
        copies.removeIf(e->!e.isAlive());
        if(ultimate!=null) {
            tickUltimate((ServerLevel)level());
            return;
        }
        if (!(getTarget() instanceof ServerPlayer t) || !t.isAlive() || !hasLineOfSight(t)) {
            delay=28; aim=null; return;
        }
        if(aim==null && tickCount>=readyAt) {
            beginUltimate(t);
            return;
        }
        var skill=skillAt(step);
        if (--delay>12) return;
        if (aim==null) {
            aim=t.position();
            paired=getHealth()<=getMaxHealth()/2 ? skillAt(step+1) : null;
            var name=getDisplayName().copy().append(" / ").append(skill.title());
            if (paired!=null) name.append(" + ").append(paired.title());
            bar.setName(name);
            EsperEffects.sound((ServerLevel)level(),aim,SoundEvents.AMETHYST_BLOCK_CHIME,1.4f);
        }
        if (delay>0) {
            for (int i=0;i<12;i++) {
                double a=Math.PI*i/6+delay*.12;
                ((ServerLevel)level()).sendParticles(ParticleTypes.END_ROD,aim.x+2.8*Math.cos(a),aim.y+.16,
                        aim.z+2.8*Math.sin(a),1,0,0,0,0);
            }
            return;
        }
        execute(t,skill);
        if (paired!=null && t.isAlive()) execute(t,paired);
        step+=paired==null?1:2;
        delay=paired==null?24:20;
        aim=null;
    }
    private static Esper.Skill skillAt(int step) {
        var row=ROTATIONS[step%4];
        var next=row[(step/4)%row.length];
        // Ultimates run on the encounter clock instead of waiting for the end of a rotation.
        return switch(next) {case SANCTUM->SLASH; case STORM->ARC; case SURGE->LANCE; default->next;};
    }
    Esper.Skill beginUltimate(ServerPlayer target) {
        double distance=distanceToSqr(target);
        ultimate=distance<=36?SANCTUM:distance>=121?STORM:SURGE;
        field=ultimate==SANCTUM?position().add(0,1,0):target.position();
        castAge=0;
        bar.setName(getDisplayName().copy().append(" / ").append(ultimate.title()));
        EsperEffects.sound((ServerLevel)level(),field,SoundEvents.BEACON_ACTIVATE,.7f);
        return ultimate;
    }
    void tickUltimate(ServerLevel world) {
        castAge++;
        if(ultimate==SANCTUM){
            if(castAge==1 || castAge==11)fx(GRID,field.add(0,-1.8,0),7);
            if(castAge>=20 && castAge%10==0) {
                EsperNetworking.fracture(world,DOME,field,new Vec3(0,1,0),7,11);
                if(castAge%20==0)for(var p:world.players()) {
                    if(!canAttack(p) || !hasLineOfSight(p) || p.distanceToSqr(field)>49)continue;
                    p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,12,1));
                    EsperNetworking.fracture(world,TARGET_SLASH,p.getBoundingBox().getCenter(),
                            new Vec3(1,castAge%40==0?.6:-.6,0).normalize(),1.85f,12);
                    p.hurt(damageSources().mobAttack(this),5);
                }
            }
        } else if(ultimate==STORM) {
            // Commit to each location for 14 ticks, even if the player moves.
            if(castAge%20==1) {
                strikes.clear();
                for(var p:world.players())if(canAttack(p) && hasLineOfSight(p) && distanceToSqr(p)<=42*42) {
                    strikes.add(p.position());
                    EsperElectric.ring(world,p.position().add(0,.1,0),2.7);
                }
            }
            if(castAge%20==15 && !strikes.isEmpty()) {
                for(var at:strikes) {
                    for(int i=-1;i<=1;i++)EsperElectric.bolt(world,at.add(i*2,9,0),at.add(i*.65,0,0));
                    EsperElectric.flash(world,at);
                    burst(at,2.7,8);
                }
                EsperEffects.sound(world,strikes.getFirst(),SoundEvents.LIGHTNING_BOLT_IMPACT,.84f);
            }
        } else {
            if(castAge==1) EsperElectric.ring(world,field.add(0,.1,0),4);
            var core=getEyePosition().lerp(field.add(0,1,0),Math.min(1,castAge/30.));
            if(castAge%3==0)EsperNetworking.fracture(world,ORB,core,new Vec3(0,1,0),.85f,4);
            if(castAge>=30 && castAge%15==0) {
                EsperElectric.ring(world,field,4);
                for(var p:world.players())if(canAttack(p) && hasLineOfSight(p) && p.distanceToSqr(field)<16)
                    EsperElectric.bolt(world,core,p.getEyePosition());
                burst(field,4,castAge==75?10:4);
            }
        }
        if(castAge>=(ultimate==SURGE?75:80)) {
            strikes.clear();
            ultimate=null;
            bar.setName(getDisplayName());
            readyAt=tickCount+(getHealth()>getMaxHealth()/2?160:100);
            delay=26;
        }
    }
    private void copy(Vec3 pos) {
        if (copies.size()>=3) copies.removeFirst().discard();
        var echo=PhaseGear.ECHO.get().create(level());
        echo.hostile(this,pos);
        copies.add(echo);
    }
    private void burst(Vec3 center,double radius,float amount) {
        for (var p:((ServerLevel)level()).players())
            if (p.distanceToSqr(center)<radius*radius && canAttack(p) && hasLineOfSight(p))
                p.hurt(damageSources().mobAttack(this),amount);
    }
    private void execute(ServerPlayer t,Esper.Skill skill) {
        var world=(ServerLevel)level();
        var delta=aim.subtract(position()).normalize();
        boolean close=t.distanceToSqr(aim)<9;
        if (tickCount<temper && close) t.igniteForSeconds(2);
        charge=Math.min(60,charge+2);
        switch (skill) {
            case BLINK -> blink(aim.subtract(t.getLookAngle().multiply(2,0,2)));
            case PORTAL -> { anchor=position(); fx(EsperNetworking.Pattern.PORTAL,anchor,2); blink(aim.add(2,0,0)); }
            case DOMAIN -> { if (anchor!=null) blink(anchor); addEffect(new MobEffectInstance(MobEffects.INVISIBILITY,50)); heal(10); }
            case SHIFT -> { EsperEffects.push(this,delta.scale(.9).add(0,.6,0)); addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING,60)); }
            case SLASH, SLING, STRATA -> {
                fx(skill==STRATA?GRID:skill==SLING?WARP:SLICE,aim,3);
                burst(aim,3,skill==SLASH?9:7);
                if (close && skill!=SLASH) EsperEffects.push(t,skill==STRATA?new Vec3(0,.85,0):delta.scale(1.4));
            }
            case PULL, COLLAPSE -> {
                fx(EsperNetworking.Pattern.COLLAPSE,aim,4);
                if (close) EsperEffects.push(t,delta.scale(-1.4).add(0,.25,0));
                if (skill!=PULL) burst(aim,4,11);
            }
            case LOCK, PARALYZE -> {
                fx(BIND,aim,2);
                if (close) t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,40,skill==LOCK?8:3));
            }
            case PROJECTION -> { copy(aim.add(2,0,0)); fx(TARGET_SLASH,aim,2); burst(aim,3,7); }
            case STORAGE -> { reserve=5; fx(RIFT,position(),1); }
            case VOLLEY -> {
                for (int i=0;i<Math.max(2,reserve);i++) {
                    var arrow=new Arrow(world,this,new ItemStack(Items.ARROW),null);
                    arrow.pickup=net.minecraft.world.entity.projectile.AbstractArrow.Pickup.DISALLOWED;
                    arrow.shoot(delta.x,delta.y+.08,delta.z,1.7f,5);
                    world.addFreshEntity(arrow);
                }
                reserve=0;
            }
            case BARRIER, INSULATE -> { shield=skill==BARRIER?2:1; fx(GUARD,position(),2); }
            case INDUCTION, FEED, OVERDRIVE -> {
                charge=60;
                EsperElectric.ring(world,position(),2);
                if (skill==FEED) { shield++; for (var e:copies) EsperElectric.bolt(world,getEyePosition(),e.getEyePosition()); }
                if (skill==OVERDRIVE) addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST,120));
            }
            case BOOST -> { addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED,100,1)); EsperEffects.push(this,delta); }
            case SCAN, PROBE -> {
                t.addEffect(new MobEffectInstance(MobEffects.GLOWING,160));
                if (skill==PROBE) { observed=tickCount+160; burst(aim,3,4); }
            }
            case SPARK, ARC, LANCE, IONIZE, PULSE -> {
                if (skill==IONIZE) ionized=tickCount+160;
                var center=skill==PULSE?position():aim;
                EsperElectric.bolt(world,getEyePosition(),center.add(0,1,0));
                if (skill==PULSE && t.distanceToSqr(this)<36) EsperEffects.push(t,delta.scale(1.6));
                if (skill==PULSE) EsperElectric.ring(world,center,5);
                if (skill==LANCE) fx(RAIL,aim,4);
                burst(center,skill==ARC || skill==PULSE?6:2.5,(skill==LANCE?9:4)+(charge>=20?2:0));
                charge=Math.max(0,charge-12)+(tickCount<ionized?8:0);
            }
            case ECHO, FISSION -> { copy(aim.add(2,0,0)); if (skill==FISSION) copy(aim.add(-2,0,0)); }
            case SWAP -> exchange();
            case CASCADE -> {
                for (var echo:copies) {
                    fx(Q_BURST,echo.position(),4);
                    burst(echo.position(),4,9);
                    echo.discard();
                }
                copies.clear();
            }
            case DUET, CONVERGE, INTERFERENCE, RUPTURE -> {
                for (var e:copies) PhaseCombat.line(world,e.getEyePosition(),aim.add(0,1,0),ParticleTypes.CRIT);
                fx(NOVA,aim,3);
                burst(aim,3,5+copies.size()*(skill==CONVERGE?3:1)+(observed>tickCount?3:0)+(skill==RUPTURE?4:0));
                if (skill==CONVERGE) { copies.forEach(Entity::discard); copies.clear(); }
            }
            case LINK, SHELTER -> {
                for (var e:copies) PhaseCombat.line(world,getEyePosition(),e.getEyePosition(),ParticleTypes.END_ROD);
                addEffect(new MobEffectInstance(skill==LINK?MobEffects.MOVEMENT_SPEED:MobEffects.DAMAGE_RESISTANCE,120));
                heal(2*copies.size());
            }
            case SINK -> { clearFire(); addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE,120)); }
            case TEMPER -> temper=tickCount+140;
            case HAIL, ICEBLADE, FLAMETHROWER -> ThermalSkills.schedule(this,skill,aim,3);
            case TITAN -> FrostTitan.summon(this,2);
            case FROSTBITE, RIME, GLACIER, EMBER, FLARE, SOLAR, INVERSION -> {
                boolean fire=skill==EMBER || skill==FLARE || skill==SOLAR || (skill==INVERSION && !t.isOnFire());
                var center=skill==RIME || skill==FLARE?position():aim;
                PhaseCombat.line(world,getEyePosition(),center.add(0,1,0),fire?ParticleTypes.FLAME:ParticleTypes.SNOWFLAKE);
                if (t.distanceToSqr(center)<16) {
                    boolean combo=fire?t.hasEffect(MobEffects.MOVEMENT_SLOWDOWN):t.isOnFire();
                    if (fire) t.igniteForSeconds(6);
                    else { t.clearFire(); t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,120,combo?4:1)); }
                    burst(center,4,combo?11:6);
                }
            }
            default -> throw new IllegalStateException("Passive in rotation: "+skill);
        }
    }
    @Override protected void dropCustomDeathLoot(ServerLevel level,DamageSource source,boolean recentlyHit) {
        super.dropCustomDeathLoot(level,source,recentlyHit);
        spawnAtLocation(PhaseGear.CORE.get());
        spawnAtLocation(new ItemStack(PhaseGear.SHARD.get(),6+random.nextInt(4)));
        copies.forEach(Entity::discard);
    }
}
