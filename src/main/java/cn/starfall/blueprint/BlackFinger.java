package cn.starfall.blueprint;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.*;
import static cn.starfall.blueprint.NightKatana.Move.*;

public final class BlackFinger extends BlackDogSoldier {
    public static final DeferredHolder<EntityType<?>,EntityType<BlackFinger>> TYPE=BestMechs.TYPES.register("black_finger",
            ()->EntityType.Builder.of(BlackFinger::new,MobCategory.MONSTER).sized(.78f,2.2f)
                    .updateInterval(1).clientTrackingRange(10).build(StarfallBlueprint.id("black_finger").toString()));
    static final DeferredItem<DeferredSpawnEggItem> EGG=StarfallBlueprint.ITEMS.registerItem("black_finger_spawn_egg",
            p->new DeferredSpawnEggItem(TYPE,0x16161d,0xff2538,p));
    static final DeferredItem<Item> CORE=StarfallBlueprint.ITEMS.registerItem("blackdog_core_siege",
            p->Lingchuan.moduleItem("blackdog_core_siege",p.fireResistant().rarity(Rarity.EPIC)));

    static void register(IEventBus bus) {
        LingchuanFront.register(bus);
        bus.addListener((EntityAttributeCreationEvent event)->{
            event.put(TYPE.get(),createMonsterAttributes().add(Attributes.MAX_HEALTH,640).add(Attributes.ARMOR,24)
                    .add(Attributes.MOVEMENT_SPEED,.34).add(Attributes.FOLLOW_RANGE,48).add(Attributes.STEP_HEIGHT,1.25)
                    .add(Attributes.KNOCKBACK_RESISTANCE,.9).add(Attributes.JUMP_STRENGTH,.64).build());
            event.put(BlackDogSoldier.TYPE.get(),createMonsterAttributes().add(Attributes.MAX_HEALTH,26).add(Attributes.ARMOR,8)
                    .add(Attributes.MOVEMENT_SPEED,.28).add(Attributes.FOLLOW_RANGE,42).add(Attributes.ATTACK_DAMAGE,5).build());
        });
    }

    private static final List<NightKatana.Move> CUTS=List.of(DRAW,FIRST,SECOND,THIRD,BLAZE,WARD,BREAK,
            DASH,FROST,DRAIN,WIND,CHARGE,THUNDER,WAVE);
    private final ServerBossEvent bar=new ServerBossEvent(Component.translatable("entity.starfall_blueprint.black_finger"),
            BossEvent.BossBarColor.RED,BossEvent.BossBarOverlay.NOTCHED_10);
    private final BlackDogDrone[] drones=new BlackDogDrone[2];
    private KatanaSkills.Flurry flurry;
    private KatanaSkills.Wave wave;
    BlockPos site;
    private boolean engaged;
    private int cooldown=25, cut, nextBlink=45, airTicks, shots, swarm, idle;
    private Vec3 footprint;

    BlackFinger(EntityType<? extends BlackFinger> type,Level level) {
        super(type,level);
        setPersistenceRequired();
        xpReward=100;
    }

    @Override public boolean canChangeDimensions(Level from,Level to) { return false; }
    @Override public void stopSeenByPlayer(ServerPlayer p) { super.stopSeenByPlayer(p); bar.removePlayer(p); }
    @Override public void remove(RemovalReason reason) {
        bar.removeAllPlayers();
        if (reason.shouldDestroy() && site!=null && level() instanceof ServerLevel level)
            LingchuanFront.release(level,site,getUUID());
        super.remove(reason);
    }

    private void start(ServerLevel level,LivingEntity target) {
        engaged=true;
        for (int i=0;i<12;i++) {
            double angle=i*Math.PI/6, r=i%2==0 ? 10:15;
            var soldier=BlackDogSoldier.TYPE.get().create(level);
            if (soldier==null) continue;
            BlockPos spawn=BlockPos.containing(position().add(Math.cos(angle)*r,0,Math.sin(angle)*r));
            for (int dy=3;dy>=-3;dy--) {
                var pos=spawn.above(dy);
                if (!level.hasChunkAt(pos) || !level.getBlockState(pos.below()).isSolidRender(level,pos.below())) continue;
                soldier.setPos(Vec3.atBottomCenterOf(pos));
                if (!level.noCollision(soldier)) continue;
                soldier.commander=getUUID();
                soldier.setPersistenceRequired();
                soldier.setTarget(target);
                level.addFreshEntity(soldier);
                break;
            }
        }
        playSound(SoundEvents.RAID_HORN.value(),2,1.35f);
    }

    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        var level=(ServerLevel)level();
        if (!isAlive()) return;
        if (site!=null && distanceToSqr(Vec3.atBottomCenterOf(site))>56*56) {
            teleportTo(site.getX()+.5,site.getY()+(airTicks>0 ? 14:0),site.getZ()+.5);
            getNavigation().stop();
        }
        if (tickCount%10==1) {
            bar.setName(Component.translatable(airTicks>0 ? "boss.black_finger.air":"boss.black_finger.ground"));
            for (var p:level.players()) {
                if (!p.isSpectator() && distanceToSqr(p)<=64*64) bar.addPlayer(p);
                else bar.removePlayer(p);
            }
        }
        bar.setProgress(getHealth()/getMaxHealth());
        LivingEntity t=getTarget();
        if (!CombatTargets.allowed(this,t) || distanceToSqr(t)>48*48 || tickCount%20==0) {
            t=level.getNearestPlayer(this,48);
            if (!CombatTargets.allowed(this,t)) t=CombatTargets.nearest(level,this,this,48,false);
            setTarget(t);
        }
        if (t==null) {
            getNavigation().stop();
            if (airTicks>0) setDeltaMovement(Vec3.ZERO);
            if (site!=null && ++idle>300) discard();
            return;
        }
        idle=0;
        if (!engaged) start(level,t);
        if (tickCount%100==1) {
            addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION,300,0,false,false));
            addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING,300,0,false,false));
        }
        for (int i=0;i<2;i++) if (drones[i]==null || drones[i].isRemoved()) {
            var drone=BlackDogWeapons.DRONE.get().create(level);
            if (drone==null) continue;
            drone.configure(this,i);
            drone.setPos(drone.anchor(this,1));
            if (level.addFreshEntity(drone)) drones[i]=drone;
        }
        lookAt(t,360,180);
        setYHeadRot(getYRot());
        if (wave!=null && wave.tick(this)) wave=null;
        if (airTicks==0 && getHealth()<=getMaxHealth()*.5f) {
            airTicks=1;
            footprint=t.position();
            flurry=null;
            getNavigation().stop();
            setSprinting(false);
            setNoGravity(true);
            setItemSlot(EquipmentSlot.MAINHAND,CatalogueContent.stack("blackdog_fire_control",1));
            playSound(SoundEvents.ELYTRA_FLYING,2,1.3f);
            bar.setColor(BossEvent.BossBarColor.PURPLE);
        }
        if (airTicks>0) fly(level,t);
        else ground(level,t);
    }

    private void ground(ServerLevel level,LivingEntity t) {
        if (flurry!=null) {
            if (flurry.tick(this)) flurry=null;
            return;
        }
        double distance=distanceTo(t);
        setSprinting(distance>6);
        if (distance>2.6 && tickCount%5==0) getNavigation().moveTo(t,distance>6 ? 1.28:1);
        if (distance<=2.6) getNavigation().stop();
        if (horizontalCollision && onGround()) jumpFromGround();
        --cooldown;
        --nextBlink;
        if (!hasLineOfSight(t)) { breach(level,t); return; }
        if (nextBlink==12) {
            addEffect(new MobEffectInstance(MobEffects.INVISIBILITY,12,0,false,false));
            FurnaceBattle.ring(level,t.position(),1.8,ParticleTypes.FLAME);
        }
        if (nextBlink<=0 && distance<=18) {
            nextBlink=105;
            flurry=KatanaSkills.Flurry.begin(this,t);
            if (flurry!=null) {
                getNavigation().stop();
                cooldown=28;
                return;
            }
        }
        if (cooldown>0) return;
        if (distance>16) { laser(level,t); cooldown=36; return; }
        var move=distance>8 ? WAVE : distance>4 ? DASH : CUTS.get(cut++%CUTS.size());
        var build=new NightKatana.Build(move!=FROST,move==WIND,NightKatana.Fitting.GALE,
                NightKatana.Fitting.STORM,NightKatana.Fitting.WITHER);
        swing(InteractionHand.MAIN_HAND);
        playSound(SoundEvents.TRIDENT_THROW.value(),1,1.3f);
        if (move==WAVE || move==THUNDER) {
            Vec3 path=KatanaSkills.path(this,move==THUNDER);
            FurnaceBattle.beam(level,getEyePosition(),getEyePosition().add(path),ParticleTypes.ELECTRIC_SPARK);
            if (move==WAVE) wave=new KatanaSkills.Wave(this,path,build);
            else KatanaSkills.thunder(this,path,build);
        } else {
            level.sendParticles(ParticleTypes.SWEEP_ATTACK,getX(),getY()+1,getZ(),3,.6,.35,.6,0);
            NightKatana.strike(this,build,move,24);
        }
        cooldown=move==FIRST || move==SECOND ? 8:24;
    }

    private void fly(ServerLevel level,LivingEntity t) {
        int age=airTicks++;
        fallDistance=0;
        level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,getX(),getY(),getZ(),4,.25,.12,.25,.06);
        if (age<=32) {
            setDeltaMovement(0,.55,0);
            if (verticalCollision && age>2) bore(level,getEyePosition().add(0,4,0));
            return;
        }
        if (age<=152) {
            setDeltaMovement(Vec3.ZERO);
            if (age%40==0 && !hasLineOfSight(t)) cannon(level,t);
            if (age%20==13) FurnaceBattle.ring(level,footprint,14,ParticleTypes.FLAME);
            if (age%3==0) BlackDogBarrage.launch(this,footprint,14);
            return;
        }
        double a=age*.032;
        var anchor=t.position().add(14*Math.cos(a),11+3*Math.sin(2*a),14*Math.sin(a));
        Vec3 direction=anchor.subtract(position());
        setDeltaMovement(direction.normalize().scale(Math.min(.8,direction.length()*.16)));
        --cooldown;
        if (!hasLineOfSight(t)) { swarm=0; breach(level,t); return; }
        if (swarm>0) {
            if (age%3==0) { missile(t,true); swarm--; }
            return;
        }
        if (cooldown>0) return;
        switch (shots++%5) {
            case 0,2 -> laser(level,t);
            case 1 -> missile(t,false);
            case 3 -> swarm=16;
            default -> cannon(level,t);
        }
        cooldown=shots%5==4 ? 72:27;
    }

    private void missile(LivingEntity t,boolean tracking) {
        var missile=BlackDogWeapons.MISSILE.get().create(level());
        if (missile==null) return;
        missile.setOwner(this);
        missile.setPos(getEyePosition());
        var aim=t.getBoundingBox().getCenter().subtract(getEyePosition()).normalize();
        if (tracking) {
            missile.track(t);
            aim=aim.add(aim.cross(new Vec3(0,1,0)).scale(swarm%2==0 ? .85:-.85)).normalize();
        }
        missile.setDeltaMovement(aim.scale(1.6));
        level().addFreshEntity(missile);
        playSound(SoundEvents.FIREWORK_ROCKET_LAUNCH,1,.85f);
    }

    private void laser(ServerLevel level,LivingEntity t) {
        BlackDogWeapons.beam(level,getEyePosition(),t.getEyePosition(),0);
        playSound(SoundEvents.WARDEN_SONIC_BOOM,.7f,1.8f);
        t.hurt(damageSources().mobAttack(this),12);
    }
    private void breach(ServerLevel level,LivingEntity t) {
        if (cooldown>0) return;
        cannon(level,t);
        if (!hasLineOfSight(t)) missile(t,false);
        cooldown=32;
    }
    private void cannon(ServerLevel level,LivingEntity t) {
        bore(level,t.getEyePosition());
        if (hasLineOfSight(t)) t.hurt(damageSources().mobAttack(this),24);
    }
    private void bore(ServerLevel level,Vec3 end) {
        Vec3 from=getEyePosition();
        var ray=new ClipContext(from,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this);
        var hit=level.clip(ray);
        for (int i=0;i<12 && hit.getType()!=HitResult.Type.MISS;i++) {
            var pos=hit.getBlockPos();
            if (!canBreach(pos) || !level.destroyBlock(pos,false,this)) break;
            hit=level.clip(ray);
        }
        BlackDogWeapons.beam(level,from,hit.getLocation(),1);
        playSound(SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(),1.4f,.7f);
    }
    boolean canBreach(BlockPos pos) {
        var level=(ServerLevel)level();
        if (!level.hasChunkAt(pos) || !level.getWorldBorder().isWithinBounds(pos) || !Outpost.allows(level,pos)
                || !level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING) || !EventHooks.canEntityGrief(level,this)) return false;
        var state=level.getBlockState(pos);
        return !state.isAir() && !state.hasBlockEntity() && state.getDestroySpeed(level,pos)>=0
                && state.canEntityDestroy(level,pos,this) && EventHooks.onEntityDestroyBlock(this,pos,state)
                && level.getBlockState(pos)==state;
    }

    @Override public boolean hurt(DamageSource source,float amount) {
        if (source.getEntity() instanceof BlackDogSoldier) return false;
        if (engaged && tickCount%140<40 && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            amount*=.5f;
            if (level() instanceof ServerLevel level)
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK,getX(),getY()+1,getZ(),22,.65,.9,.65,.1);
            playSound(SoundEvents.SHIELD_BLOCK,.7f,1.6f);
        }
        return super.hurt(source,amount);
    }

    @Override public void die(DamageSource source) {
        if (dead) return;
        super.die(source);
        if (!dead || !(level() instanceof ServerLevel level)) return;
        bar.removeAllPlayers();
        if (site!=null && !LingchuanFront.victory(level,site,getUUID())) return;
        if (level.getGameRules().getBoolean(GameRules.RULE_DOMOBLOOT)) {
            for (var stack:List.of(CatalogueContent.stack("blackdog_component_barrage",1),
                    CatalogueContent.stack("blackdog_siege_matrix",9),CatalogueContent.stack("laminar_alloy",32),
                    CatalogueContent.stack("laminar_crystal",16),NightKatana.Fitting.WITHER.stack(),
                    NightKatana.FIRE.toStack(),NightKatana.HEAVY.toStack())) {
                ItemEntity drop=spawnAtLocation(stack);
                if (drop!=null) { drop.setGlowingTag(true); drop.setInvulnerable(true); }
            }
        }
        setNoGravity(true);
        removeEffect(MobEffects.INVISIBILITY);
        playSound(SoundEvents.FIREWORK_ROCKET_LAUNCH,2,.55f);
    }

    @Override protected void tickDeath() {
        deathTime++;
        if (!(level() instanceof ServerLevel level)) return;
        noPhysics=true;
        setDeltaMovement(0,Math.min(3.6,deathTime*.17),0);
        level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,getX(),getY()-.5,getZ(),24,.35,1,.35,.12);
        level.sendParticles(ParticleTypes.CLOUD,getX(),getY()-1,getZ(),10,.45,.8,.45,.08);
        if (deathTime<=8) FurnaceBattle.ring(level,position(),deathTime*.65,ParticleTypes.FLAME);
        if (deathTime>=34) {
            level.sendParticles(ParticleTypes.FLASH,getX(),getY(),getZ(),1,0,0,0,0);
            level.sendParticles(ParticleTypes.END_ROD,getX(),getY(),getZ(),85,.8,.8,.8,.4);
            remove(RemovalReason.KILLED);
        }
    }

    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (site!=null) tag.putLong("Site",site.asLong());
        tag.putBoolean("Engaged",engaged);
        tag.putInt("AirTicks",airTicks);
        if (footprint!=null) tag.putLong("Footprint",BlockPos.containing(footprint).asLong());
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Site")) site=BlockPos.of(tag.getLong("Site"));
        engaged=tag.getBoolean("Engaged");
        airTicks=tag.getInt("AirTicks");
        if (airTicks>0) {
            footprint=BlockPos.of(tag.getLong("Footprint")).getCenter();
            setNoGravity(true);
            bar.setColor(BossEvent.BossBarColor.PURPLE);
        }
    }
}
