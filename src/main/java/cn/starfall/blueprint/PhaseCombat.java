package cn.starfall.blueprint;

import java.util.*;
import net.minecraft.core.particles.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.*;
import static cn.starfall.blueprint.Esper.Skill.*;

final class PhaseCombat {
    static void register() {
        NeoForge.EVENT_BUS.addListener(PhaseCombat::weaponHit);
        NeoForge.EVENT_BUS.addListener(PhaseCombat::drops);
        NeoForge.EVENT_BUS.addListener(PhaseWeather::tick);
        NeoForge.EVENT_BUS.addListener(PhaseCombat::bowRelease);
        NeoForge.EVENT_BUS.addListener(PhaseCombat::arrowImpact);
    }
    static void regenerate(CompoundTag d) {
        if (Esper.school(d) == Esper.School.QUANTUM) gain(d,"Coherence",4);
    }
    private static void gain(CompoundTag d, String key, int amount) {
        d.putInt(key, Math.clamp(d.getInt(key)+amount, 0, 100));
    }
    static void clear(ServerPlayer p) {
        echoes(p).forEach(Entity::discard);
        Esper.data(p).remove("TemperUntil");
        Esper.data(p).remove("LinkUntil");
        Esper.data(p).remove("NextDuet");
        for (String key:List.of("RimeUntil","FlareUntil","SinkUntil","GlacierUntil")) Esper.data(p).remove(key);
    }
    static boolean valid(ServerPlayer p, Entity e) {
        return EsperEffects.canAffect(p,e) && !(e instanceof PhaseEcho) && e.isAttackable()
                && (!(e instanceof Player player) || !player.isCreative());
    }
    static List<LivingEntity> near(ServerPlayer p, Vec3 center, double radius) {
        return p.level().getEntitiesOfClass(LivingEntity.class,new AABB(center,center).inflate(radius),
                e -> valid(p,e) && e.distanceToSqr(center)<=radius*radius && p.hasLineOfSight(e));
    }
    static void line(ServerLevel world, Vec3 from, Vec3 to, ParticleOptions type) {
        int steps = Math.clamp((int)(from.distanceTo(to)*3),2,32);
        for (int i=0;i<=steps;i++) {
            var v=from.lerp(to,(double)i/steps);
            world.sendParticles(type,v.x,v.y,v.z,1,0,0,0,0);
        }
    }
    static boolean hit(ServerPlayer p, LivingEntity t, float amount) {
        return valid(p,t) && t.hurt(KatanaSkills.source(p),PhaseGear.damage(p, amount));
    }
    static List<PhaseEcho> echoes(ServerPlayer p) {
        return p.level().getEntitiesOfClass(PhaseEcho.class,p.getBoundingBox().inflate(48),e -> e.owned(p));
    }
    static int limit(CompoundTag d) { return Math.clamp(Esper.level(d,ECHO)*4,4,20); }
    static boolean randomEcho(ServerPlayer p,int n) {
        for(int attempt=0;attempt<10;attempt++) {
            double a=p.getRandom().nextDouble()*Math.TAU, r=2+p.getRandom().nextDouble()*4;
            var at=p.position().add(Math.cos(a)*r,p.getRandom().nextDouble()*4,Math.sin(a)*r);
            if(spawn(p,at,n)) return true;
        }
        return false;
    }
    private static boolean spawn(ServerPlayer p, Vec3 at, int n) {
        if (!EsperEffects.safe(p.serverLevel(),p,at,false)) return false;
        var list=echoes(p);
        if (list.size()>=limit(Esper.data(p))) Collections.max(list,Comparator.comparingInt(e->e.tickCount)).discard();
        PhaseEcho.spawn(p,at,480+80*n,false);
        return true;
    }
    static boolean swap(ServerPlayer p, boolean consume) {
        var echo=echoes(p).stream().filter(e -> EsperEffects.safe(p.serverLevel(),p,e.position(),false))
                .max(Comparator.comparingDouble(e->e.position().subtract(p.position()).normalize().dot(p.getLookAngle()))).orElse(null);
        if (echo==null || p.isPassenger() || p.isSleeping()) return false;
        var at=p.position();
        p.teleportTo(echo.getX(),echo.getY(),echo.getZ());
        p.resetFallDistance();
        p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING,45));
        if (consume) echo.discard();
        else echo.swapTo(at);
        line(p.serverLevel(),at,p.position(),ParticleTypes.PORTAL);
        return true;
    }
    static boolean evade(ServerPlayer p, LivingIncomingDamageEvent event) {
        if (!p.getPersistentData().contains(Esper.DATA) || !(event.getSource().getEntity() instanceof LivingEntity attacker)
                || !valid(p,attacker) || event.getAmount()<=0) return false;
        var d=Esper.data(p);
        int q=d.getInt("Coherence"), dodge=Esper.level(d,UNCERTAIN), reflex=Esper.level(d,REFLEX);
        if (Esper.school(d)!=Esper.School.QUANTUM || q<12 || dodge==0 || echoes(p).isEmpty()) return false;
        if (p.getRandom().nextInt(100)>=5+3*dodge+q/10
                && (reflex==0 || p.getRandom().nextInt(100)>=8+4*reflex || !swap(p,true))) return false;
        gain(d,"Coherence",-12);
        p.serverLevel().sendParticles(ParticleTypes.REVERSE_PORTAL,p.getX(),p.getY()+1,p.getZ(),28,.4,.7,.4,.1);
        return true;
    }
    private static void drops(LivingDropsEvent e) {
        if (!(e.getSource().getEntity() instanceof ServerPlayer p) || !(e.getEntity() instanceof Enemy)
                || !p.getPersistentData().contains(Esper.DATA) || e.getEntity().getMaxHealth()>100) return;
        var d=Esper.data(p);
        int n=Esper.level(d,FORTUNE);
        if (n==0 || Esper.school(d)!=Esper.School.QUANTUM ||
                p.getRandom().nextInt(100)>=n*4+d.getInt("Coherence")/10) return;
        // Only amplify ordinary, stackable vanilla materials, never equipment or progression tokens.
        var candidates=e.getDrops().stream().map(ItemEntity::getItem).filter(s->s.getMaxStackSize()==64
                && s.getComponentsPatch().isEmpty() && net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(s.getItem())
                .getNamespace().equals("minecraft")).toList();
        if (candidates.isEmpty()) return;
        var t=e.getEntity();
        var extra=candidates.get(p.getRandom().nextInt(candidates.size())).copyWithCount(1);
        e.getDrops().add(new ItemEntity(t.level(),t.getX(),t.getY(),t.getZ(),extra));
    }
    static boolean assist(ServerPlayer p, LivingEntity t, float factor) {
        return dispatch(p,t,factor,false,null,null,false);
    }
    private static boolean dispatch(ServerPlayer p,LivingEntity t,float factor,boolean ranged,
                                    NightKatana.Move move,Esper.Skill spell,boolean formationOnly) {
        var d=Esper.data(p);
        int q=d.getInt("Coherence");
        var list=echoes(p);
        boolean formed=list.stream().anyMatch(PhaseEcho::formed);
        if (formationOnly && !formed || !formed && q<8) return false;
        var tag=t.getPersistentData();
        boolean observed=observed(p,t);
        float scale=factor*(.6f+q*.006f)*(observed?1.6f:1)*(d.getBoolean("NextDuet")?1.4f:1);
        int count=0;
        for (var echo:list) {
            if (formationOnly && !echo.formed()) continue;
            int delay=ranged || p.getMainHandItem().getItem() instanceof ProjectileWeaponItem ? 1 : 1+(count/3)*4;
            if (echo.command(p,t,scale,delay,ranged,move,spell,false)) count++;
        }
        if (count==0) return false;
        d.remove("NextDuet");
        if (observed) tag.remove("PhaseProbeUntil");
        gain(d,"Coherence",formed?-2:-8);
        return true;
    }
    private static boolean observed(ServerPlayer p,LivingEntity t) {
        var data=t.getPersistentData();
        return data.getLong("PhaseProbeUntil")>p.level().getGameTime() && data.hasUUID("PhaseObserver")
                && p.getUUID().equals(data.getUUID("PhaseObserver"));
    }
    private static void bowRelease(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() || event.getLevel().isClientSide() || !(event.getEntity() instanceof net.minecraft.world.entity.projectile.AbstractArrow a)
                || a.getPersistentData().getBoolean("BaiwanVolley") || !(a.getOwner() instanceof ServerPlayer p)
                || !p.getPersistentData().contains(Esper.DATA) || Esper.school(Esper.data(p))!=Esper.School.QUANTUM) return;
        var echoes=echoes(p).stream().filter(PhaseEcho::formed).toList();
        if (echoes.isEmpty())return;
        a.getPersistentData().putBoolean("BaiwanLead",true);
        var data=Esper.data(p);
        if (data.getLong("VolleyGate")>p.level().getGameTime())return;
        data.putLong("VolleyGate",p.level().getGameTime()+4);
        Vec3 end=EsperEffects.trace(p,44);
        var target=EsperEffects.target(p,end,t->valid(p,t));
        if (target!=null) end=target.getBoundingBox().getCenter();
        for (var echo:echoes)echo.aimVolley(end,(float)Math.clamp(a.getDeltaMovement().length(),1.5,3.2));
    }
    private static void arrowImpact(net.neoforged.neoforge.event.entity.ProjectileImpactEvent event) {
        var arrow=event.getProjectile();
        if (!arrow.getPersistentData().getBoolean("BaiwanVolley") || !(arrow.getOwner() instanceof ServerPlayer p))return;
        if (event.getRayTraceResult() instanceof EntityHitResult hit && !valid(p,hit.getEntity())) {
            event.setCanceled(true);
            arrow.discard();
        }
    }
    private static void weaponHit(LivingDamageEvent.Post e) {
        if (e.getSource().getDirectEntity() instanceof net.minecraft.world.entity.projectile.AbstractArrow arrow
                && (arrow.getPersistentData().getBoolean("BaiwanVolley") || arrow.getPersistentData().getBoolean("BaiwanLead")))return;
        if (e.getEntity() instanceof ServerPlayer owner && e.getNewDamage()>0 && owner.isAlive()
                && e.getSource().getEntity() instanceof LivingEntity source && valid(owner,source)
                && owner.getPersistentData().contains(Esper.DATA)) {
            var tag=Esper.data(owner);
            int level=Esper.level(tag,AFTERIMAGE);
            if (Esper.school(tag)==Esper.School.QUANTUM && level>0 && owner.getRandom().nextInt(100)<15+level*7
                    && echoes(owner).size()<limit(tag)) randomEcho(owner,level);
        }
        if (!(e.getSource().getEntity() instanceof ServerPlayer p) || !p.getPersistentData().contains(Esper.DATA)
                || !(e.getSource().is(DamageTypes.PLAYER_ATTACK) || e.getSource().is(DamageTypes.ARROW))
                || !valid(p,e.getEntity()) || e.getNewDamage()<=0) return;
        onWeapon(p,e.getEntity(),e.getSource().is(DamageTypes.ARROW) || p.distanceToSqr(e.getEntity())>36,null);
    }
    static void onWeapon(ServerPlayer p, LivingEntity target,boolean ranged,NightKatana.Move move) {
        var d=Esper.data(p);
        long now=p.level().getGameTime();
        if (Esper.school(d)==Esper.School.QUANTUM && d.getLong("SupportAt")<=now
                && dispatch(p,target,.45f,ranged,move,null,false)) d.putLong("SupportAt",now+8);
        if (Esper.school(d)==Esper.School.THERMAL && d.getLong("TemperUntil")>now) {
            boolean fire=d.getBoolean("TemperFire");
            d.putBoolean("TemperFire",!fire);
            thermal(p,target,fire,2+Esper.level(d,TEMPER),false);
        }
    }
    private static void link(ServerPlayer p, CompoundTag d, int n, boolean guard) {
        long now=p.level().getGameTime();
        int duration=100+20*n+(guard && d.getLong("LinkUntil")>now?100:0);
        if (!guard) d.putLong("LinkUntil",now+duration);
        var sources=echoes(p);
        var allies=new HashSet<ServerPlayer>();
        allies.add(p);
        for (var t:p.serverLevel().players()) if (t.isAlive() && !t.isSpectator() && p.isAlliedTo(t)
                && (t.distanceToSqr(p)<=144 || sources.stream().anyMatch(e->e.distanceToSqr(t)<=144))) allies.add(t);
        for (var t:allies) {
            t.addEffect(new MobEffectInstance(guard?MobEffects.DAMAGE_RESISTANCE:MobEffects.MOVEMENT_SPEED,duration,n>=4?1:0));
            t.addEffect(new MobEffectInstance(guard?MobEffects.REGENERATION:MobEffects.DAMAGE_BOOST,duration,0));
            line(p.serverLevel(),p.getEyePosition(),t.getEyePosition(),ParticleTypes.END_ROD);
        }
    }
    static boolean cast(ServerPlayer p, CompoundTag d, Esper.Skill skill, int n) {
        var world=p.serverLevel();
        long now=world.getGameTime();
        var end=EsperEffects.trace(p,skill==ECHO?10:28);
        if (skill==GLACIER) end=world.clip(new net.minecraft.world.level.ClipContext(p.getEyePosition(),end,
                net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.SOURCE_ONLY,p)).getLocation();
        var target=(LivingEntity)EsperEffects.target(p,end,e->valid(p,e));
        var point=target==null?end:target.position();
        int heat=d.getInt("Heat");
        switch (skill) {
            case ECHO -> {
                var at=end.subtract(p.getLookAngle().scale(.45));
                for (int i=0;i<=3;i++) {
                    var ground=Vec3.atBottomCenterOf(net.minecraft.core.BlockPos.containing(at).below(i));
                    if (EsperEffects.safe(world,p,ground,true)) return spawn(p,ground,n);
                }
                return spawn(p,at,n) || spawn(p,p.position().add(p.getLookAngle().multiply(2,0,2)),n);
            }
            case SWAP -> {
                if (!swap(p,false)) return false;
                gain(d,"Coherence",18);
                d.putBoolean("NextDuet",true);
            }
            case FISSION -> {
                if (d.getInt("Coherence")<16) return false;
                var side=new Vec3(2,0,0).yRot((float)Math.toRadians(-p.getYRot()));
                var center=target==null?p.getEyePosition().lerp(end,.82):point;
                if (!(spawn(p,center.add(side),n) | spawn(p,center.subtract(side),n))) return false;
                gain(d,"Coherence",-16);
            }
            case DUET -> {
                if (target==null) target=near(p,p.position(),14).stream().filter(t->t instanceof Enemy)
                        .min(Comparator.comparingDouble(p::distanceToSqr)).orElse(null);
                if (target==null || d.getInt("Coherence")<8) return false;
                if(echoes(p).isEmpty()) randomEcho(p,n);
                return assist(p,target,.7f+n*.15f);
            }
            case CONVERGE -> {
                if (echoes(p).isEmpty()) for(int i=0;i<Math.min(4+n,limit(d));i++)randomEcho(p,n);
                var list=echoes(p);
                if(list.isEmpty())return false;
                for(int i=0;i<list.size();i++)list.get(i).form(target,i,list.size(),160+n*40);
                PhaseWeather.fx(p,EsperNetworking.Pattern.Q_FIELD,target==null?p.position():target.position(),7,36);
            }
            case CASCADE -> {
                var list=echoes(p);
                if(list.isEmpty())return false;
                var hits=new HashMap<LivingEntity,Integer>();
                for(var echo:list) {
                    for(var t:near(p,echo.position(),4+n*.4))hits.merge(t,1,Integer::sum);
                    PhaseWeather.fx(p,EsperNetworking.Pattern.Q_BURST,echo.getEyePosition(),4,16);
                    echo.discard();
                }
                hits.forEach((t,count)->hit(p,t,(9+2*n)*(float)Math.sqrt(count)));
                gain(d,"Coherence",list.size()*2);
            }
            case LINK, SHELTER -> link(p,d,n,skill==SHELTER);
            case PROBE -> {
                PhaseWeather.ray(p,p.getEyePosition(),target==null?end:target.getEyePosition());
                if (target==null) return true;
                dispatch(p,target,.6f,true,null,skill,true);
                target.getPersistentData().putUUID("PhaseObserver",p.getUUID());
                target.getPersistentData().putLong("PhaseProbeUntil",now+100);
                target.addEffect(new MobEffectInstance(MobEffects.GLOWING,100));
                gain(d,"Coherence",12);
                hit(p,target,4+n);
            }
            case INTERFERENCE, RUPTURE -> {
                int used=skill==RUPTURE?Math.min(40,d.getInt("Coherence")):0;
                if(target!=null) dispatch(p,target,.8f,true,null,skill,true);
                PhaseWeather.fx(p,EsperNetworking.Pattern.Q_BURST,point.add(0,.3,0),4+n*.4f,18);
                gain(d,"Coherence",-used);
                for (var t:near(p,point,4+n*.4)) {
                    var tag=t.getPersistentData();
                    boolean mark=skill==INTERFERENCE && observed(p,t);
                    if (mark) { assist(p,t,.7f); tag.remove("PhaseProbeUntil"); }
                    hit(p,t,(6+2*n+used*.5f)*(mark?2:1));
                }
                world.sendParticles(ParticleTypes.REVERSE_PORTAL,point.x,point.y+.6,point.z,90,1.5,1,1.5,.15);
            }
            case TEMPER -> { d.putLong("TemperUntil",now+120+n*30); d.putBoolean("TemperFire",false); }
            case HAIL, ICEBLADE -> ThermalSkills.schedule(p,skill,point,n);
            case TITAN -> {return FrostTitan.summon(p,n);}
            case SINK -> {
                d.putLong("SinkUntil",now+100);
                gain(d,"Heat",p.isOnFire()?45:15);
                p.clearFire();
                p.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE,100+n*40));
            }
            case FROSTBITE, EMBER, GLACIER, RIME, FLARE, INVERSION -> {
                boolean single=skill==FROSTBITE || skill==EMBER;
                Vec3 center=single || skill==GLACIER ? point : p.position();
                float radius=skill==INVERSION?9:single?1.5f:5+n*.5f;
                boolean jet=skill==EMBER && Esper.level(d,SHOCK)>0 && d.getLong("SinkUntil")>now;
                boolean snap=skill==RIME && Esper.level(d,CYCLONE)>0 && d.getLong("FlareUntil")>now;
                List<LivingEntity> targets;
                if (jet) {
                    d.remove("SinkUntil");
                    Vec3 from=p.getEyePosition(), stop=end;
                    targets=world.getEntitiesOfClass(LivingEntity.class,new AABB(from,stop).inflate(.85),
                            t->valid(p,t) && p.hasLineOfSight(t) && t.getBoundingBox().inflate(.85).clip(from,stop).isPresent());
                    line(world,from,stop,ParticleTypes.FLAME);
                    line(world,from,stop,ParticleTypes.SMALL_FLAME);
                    center=end;
                    EsperEffects.sound(world,from,net.minecraft.sounds.SoundEvents.FIRECHARGE_USE,.8f);
                } else if (single) {
                    targets=target==null?List.of():List.of(target);
                    line(world,p.getEyePosition(),target==null?end:target.getEyePosition(),skill==EMBER?ParticleTypes.FLAME:ParticleTypes.SNOWFLAKE);
                } else targets=near(p,center,radius);
                boolean hot=skill==EMBER || skill==FLARE;
                int spent=hot?Math.min(10,heat):0;
                int count=0,cyclone=Esper.level(d,CYCLONE);
                boolean twist=skill==FLARE && cyclone>0 && d.getLong("RimeUntil")>now;
                int ice=skill==RIME || skill==GLACIER?PhaseWeather.freeze(p,center,6+n):0;
                for (var t:targets) {
                    if (skill==FLARE && t.position().subtract(p.position()).normalize().dot(p.getLookAngle())<.35) continue;
                    boolean fire=skill==INVERSION?mark(t,now)<0:hot;
                    thermal(p,t,fire,(jet?9:single?4:skill==INVERSION?14:7)+n*2+spent*.45f,skill==GLACIER);
                    if(snap && t.isAlive()) {
                        EsperEffects.push(t,p.position().subtract(t.position()).multiply(.22,0,.22).add(0,.18,0));
                        t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,50,8));
                    }
                    if (skill==FLARE) t.knockback(.9,p.getX()-t.getX(),p.getZ()-t.getZ());
                    count++;
                }
                if(skill==GLACIER)d.putLong("GlacierUntil",now+100);
                if(snap) {
                    d.remove("FlareUntil");
                    PhaseWeather.fx(p,EsperNetworking.Pattern.ICE,center,radius*.55f,32);
                } else if(skill==RIME)d.putLong("RimeUntil",now+100);
                if(twist) {
                    d.remove("RimeUntil");
                    PhaseWeather.cyclone(p,p.position().lerp(point,Math.min(1,4/Math.max(.1,p.position().distanceTo(point)))),cyclone);
                } else if(skill==FLARE)d.putLong("FlareUntil",now+100);
                if(skill==FLARE)EsperNetworking.fracture(world,EsperNetworking.Pattern.FLAME_WAVE,center,p.getLookAngle(),radius,22);
                else PhaseWeather.fx(p,hot?EsperNetworking.Pattern.FLAME_WAVE:EsperNetworking.Pattern.ICE,center,radius,22);
                if(skill==INVERSION)PhaseWeather.fx(p,EsperNetworking.Pattern.FLAME_WAVE,center,radius,28);
                if(hot)gain(d,"Heat",-spent);
                else if (skill!=INVERSION && (count>0 || ice>0)) gain(d,"Heat",Math.min(24,8*count+2*n));
            }
            default -> { return false; }
        }
        return true;
    }
    static int mark(LivingEntity t,long now) {
        var tag=t.getPersistentData();
        return tag.getLong("BaiwanMarkUntil")>now?tag.getInt("BaiwanMark"):0;
    }
    static void thermal(ServerPlayer p, LivingEntity t, boolean fire, float base, boolean bind) {
        if (!valid(p,t)) return;
        var tag=t.getPersistentData();
        long now=p.level().getGameTime();
        boolean reaction=mark(t,now)==(fire?-1:1);
        if (reaction) {
            PhaseWeather.fx(p,fire?EsperNetworking.Pattern.SOLAR_FLARE:EsperNetworking.Pattern.ICE,t.position().add(0,.7,0),2,14);
            tag.remove("BaiwanMarkUntil");
            tag.remove("BaiwanMark");
            var d=Esper.data(p);
            int stress=Esper.school(d)==Esper.School.THERMAL?Esper.level(d,SHOCK):0;
            base*= (fire?2.2f:1.45f)+.1f*stress;
            d.putInt("Power",Math.min(d.getInt("Max"),d.getInt("Power")+2*stress));
            p.serverLevel().sendParticles(ParticleTypes.CLOUD,t.getX(),t.getY()+1,t.getZ(),22,.45,.55,.45,.08);
            if (!fire) {
                t.addEffect(new MobEffectInstance(MobEffects.WEAKNESS,80,1));
                if (bind) EsperEffects.bind(p,t,40);
            }
        } else {
            tag.putInt("BaiwanMark",fire?1:-1);
            tag.putLong("BaiwanMarkUntil",now+100);
        }
        if (fire) { t.setTicksFrozen(0); t.igniteForSeconds(4); }
        else {
            t.clearFire();
            if (t.canFreeze()) t.setTicksFrozen(t.getTicksRequiredToFreeze()+30);
            t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,80,reaction?5:1));
        }
        hit(p,t,base);
    }
}
