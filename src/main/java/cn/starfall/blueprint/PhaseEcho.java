package cn.starfall.blueprint;

import java.util.*;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import static cn.starfall.blueprint.EsperNetworking.Pattern.*;

/** Equipment is visual only. Damage is credited to the original caster; echoes never drop their inventory. */
public final class PhaseEcho extends PathfinderMob {
    private static final EntityDataAccessor<Integer> OWNER=SynchedEntityData.defineId(PhaseEcho.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Long> CUT=SynchedEntityData.defineId(PhaseEcho.class,EntityDataSerializers.LONG);
    private UUID owner;
    private int lifetime,delay,travel,elapsed,formationEnd,slot,total,nextAttack;
    private LivingEntity victim,focus;
    private float strength;
    private boolean blade,ranged,ability,automatic;
    private Vec3 origin;
    private NightKatana.Move move;
    private Esper.Skill spell;
    private Vec3 volleyPoint;
    private float launchSpeed;

    PhaseEcho(EntityType<PhaseEcho> type,Level world) {
        super(type,world);
        setNoAi(true);
        setNoGravity(true);
        setInvulnerable(true);
        setSilent(true);
        for(var slot:EquipmentSlot.values()) if(slot!=EquipmentSlot.BODY)setDropChance(slot,0);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(OWNER,-1);
        b.define(CUT,-1L);
    }
    public int ownerId(){return entityData.get(OWNER);}
    public long cut(){return entityData.get(CUT);}
    @Override public boolean isAttackable(){return false;}
    @Override public boolean isPickable(){return false;}
    @Override public boolean isPushable(){return false;}
    @Override public boolean canBeLeashed(){return false;}
    @Override public boolean isAlliedTo(Entity other){return true;}
    @Override protected boolean shouldDropLoot(){return false;}

    void hostile(RunawayEsper boss,Vec3 at) {
        owner=boss.getUUID();
        entityData.set(OWNER,boss.getId());
        moveTo(at.x,at.y,at.z,boss.getYRot(),0);
        lifetime=300;
        level().addFreshEntity(this);
    }
    private void mirror(ServerPlayer player) {
        for (var s:EquipmentSlot.values()) {
            if (s==EquipmentSlot.BODY) continue;
            var worn=player.getItemBySlot(s);
            if (!ItemStack.matches(getItemBySlot(s),worn)) setItemSlot(s,worn.copy());
        }
        setLeftHanded(player.getMainArm()==HumanoidArm.LEFT);
    }
    // Mirror the active hand as well as the equipment. Only the owner's shot spawns arrows.
    private void mirrorDraw(ServerPlayer player) {
        var hand=player.getUsedItemHand();
        var item=player.getUseItem();
        boolean drawing=player.isUsingItem() && (item.getItem() instanceof BowItem || item.getItem() instanceof CrossbowItem);
        if (isUsingItem() && (!drawing || hand!=getUsedItemHand() || !ItemStack.isSameItemSameComponents(item,getUseItem())))
            stopUsingItem();
        if (!drawing) return;
        if (!isUsingItem()) {
            mirror(player);
            startUsingItem(hand);
        }
        if (isUsingItem()) useItemRemaining=player.getUseItemRemainingTicks();
    }
    static PhaseEcho spawn(ServerPlayer p,Vec3 pos,int life,boolean blade) {
        var echo=PhaseGear.ECHO.get().create(p.level());
        echo.owner=p.getUUID();
        echo.entityData.set(OWNER,p.getId());
        echo.moveTo(pos.x,pos.y,pos.z,p.getYRot(),0);
        echo.lifetime=life;
        echo.blade=blade;
        echo.nextAttack=12+echo.getId()%12;
        echo.mirror(p);
        p.level().addFreshEntity(echo);
        PhaseWeather.fx(p,QUANTUM,pos.add(0,.9,0),1.2f,14);
        return echo;
    }
    boolean owned(ServerPlayer p){return !blade && isAlive() && p.getUUID().equals(owner);}
    void swapTo(Vec3 pos){victim=null;teleportTo(pos.x,pos.y,pos.z);}
    void form(LivingEntity target,int index,int count,int duration) {
        victim=null;
        focus=target;
        slot=index;
        total=count;
        formationEnd=tickCount+duration;
        lifetime=Math.max(lifetime,formationEnd+60);
    }
    boolean formed(){return tickCount<formationEnd;}
    void aimVolley(Vec3 point,float speed) {
        volleyPoint=point;
        launchSpeed=speed;
    }
    private void fire(ServerPlayer p,ServerLevel level) {
        var aim=volleyPoint.subtract(getEyePosition());
        volleyPoint=null;
        var arrow=new net.minecraft.world.entity.projectile.Arrow(level,p,Items.ARROW.getDefaultInstance(),null);
        arrow.getPersistentData().putBoolean("BaiwanVolley",true);
        arrow.pickup=net.minecraft.world.entity.projectile.AbstractArrow.Pickup.DISALLOWED;
        arrow.setBaseDamage(1.25);
        arrow.setPos(getEyePosition());
        arrow.shoot(aim.x,aim.y+aim.length()*.025,aim.z,launchSpeed,.55f);
        level.addFreshEntity(arrow);
        swing(InteractionHand.MAIN_HAND);
        PhaseWeather.fx(p,QUANTUM,getEyePosition(),.36f,6);
    }
    boolean order(ServerPlayer p,LivingEntity target,float factor,int wait) {
        return command(p,target,factor,wait,false,null,null,false);
    }
    boolean command(ServerPlayer p,LivingEntity target,float factor,int wait,boolean distance,
                    NightKatana.Move technique,Esper.Skill skill,boolean autonomous) {
        if ((victim!=null && !automatic && !(formed() && distance)) || !hasLineOfSight(target))return false;
        mirror(p);
        var weapon=p.getMainHandItem().getItem();
        ability=skill!=null;
        ranged=distance || ability || weapon instanceof ProjectileWeaponItem || weapon instanceof TridentItem;
        if(distanceToSqr(target)>(ranged || formed()?48*48:18*18))return false;
        move=technique!=null?technique:NightKatana.Move.values()[NightKatana.Move.FIRST.ordinal()+getId()%3];
        strength=factor*(float)Math.clamp(p.getAttributeValue(Attributes.ATTACK_DAMAGE),1,24);
        automatic=autonomous;
        spell=skill;
        delay=wait;
        elapsed=0;
        travel=ranged?0:blade?5:14+getId()%5;
        victim=target;
        origin=position();
        lifetime=Math.max(lifetime,tickCount+wait+travel+4);
        return true;
    }
    private Vec3 station(ServerPlayer p) {
        double t=level().getGameTime()*.025;
        if(formed()) {
            double fraction=(slot+.5)/total;
            if(focus!=null && focus.isAlive() && focus.level()==level() && focus.distanceToSqr(p)<36*36) {
                // Fibonacci sphere: equal bands of surface area around the selected target.
                double y=1-2*fraction, angle=slot*2.399963+t*.36, radius=Math.sqrt(1-y*y);
                var at=focus.position().add(Math.cos(angle)*radius*7,1.5+y*6,Math.sin(angle)*radius*7);
                if (EsperEffects.safe(p.serverLevel(),this,at,false)) return at;
                return new Vec3(at.x,focus.getY()+.5+Math.abs(y)*5,at.z);
            }
            double angle=Math.toRadians(-p.getYRot())+(fraction-.5)*Math.PI;
            return p.position().add(new Vec3(0,1.4+slot%3*1.2,-4.8).yRot((float)angle));
        }
        focus=null;
        double angle=getId()*2.399963+t*.35;
        double r=2.8+getId()%4;
        return p.position().add(Math.cos(angle)*r,.12+Math.sin(angle*3+t)*.32+(getId()%3)*.62,Math.sin(angle)*r);
    }
    private void glide(ServerPlayer p,Vec3 pos) {
        if (!EsperEffects.safe(p.serverLevel(),this,pos,false)) return;
        setPos(pos);
    }
    private void idle(ServerPlayer p) {
        if (tickCount%5==0) mirror(p);
        if (!formed() && tickCount<12)return;
        var goal=station(p);
        var delta=goal.subtract(position());
        if (delta.lengthSqr()>24*24 && EsperEffects.safe(p.serverLevel(),this,goal,false)) teleportTo(goal.x,goal.y,goal.z);
        else {
            var next=position().add(delta.scale(formed()?.14:.082));
            if(!EsperEffects.safe(p.serverLevel(),this,next,false)) next=next.add(0,.4,0);
            glide(p,next);
        }
        if (formed() && focus!=null && focus.isAlive()) lookAt(focus,55,45);
        else { setYRot(p.getYRot()); setXRot(p.getXRot()); }
        yBodyRot=getYRot();
        yHeadRot=yBodyRot;
        if (isUsingItem() || formed() || tickCount<nextAttack)return;
        nextAttack=tickCount+36+getId()%17;
        var enemy=level().getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(12),
                t->t instanceof Enemy && PhaseCombat.valid(p,t) && t.distanceToSqr(p)<20*20 && hasLineOfSight(t))
                .stream().min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
        if (enemy!=null) command(p,enemy,.24f,1,false,null,null,true);
    }
    @Override public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel world)) {
            // Equipment packets can arrive after the use flag, including midway through a draw.
            if (level().getEntity(ownerId()) instanceof net.minecraft.world.entity.player.Player p) {
                var held=getItemInHand(p.getUsedItemHand());
                boolean draw=p.isUsingItem() && (held.getItem() instanceof BowItem || held.getItem() instanceof CrossbowItem)
                        && held.is(p.getUseItem().getItem());
                if(draw || isUsingItem()) {
                    setLivingEntityFlag(2,draw && p.getUsedItemHand()==InteractionHand.OFF_HAND);
                    setLivingEntityFlag(1,draw);
                    useItem=draw?held:ItemStack.EMPTY;
                    useItemRemaining=draw?p.getUseItemRemainingTicks():0;
                }
            }
            return;
        }
        if (owner==null || tickCount>=lifetime){discard();return;}
        if (world.getEntity(owner) instanceof RunawayEsper boss && boss.isAlive()) {
            if (boss.getTarget()!=null) lookAt(boss.getTarget(),90,90);
            return;
        }
        if (!(world.getEntity(owner) instanceof ServerPlayer p) || !p.isAlive() || p.isSpectator()
                || distanceToSqr(p)>64*64 || !blade && Esper.school(Esper.data(p))!=Esper.School.QUANTUM){
            discard();return;
        }
        setDeltaMovement(Vec3.ZERO);
        if (!blade) mirrorDraw(p);
        if (volleyPoint!=null && formed())fire(p,world);
        if (victim==null || isUsingItem()) {if (!blade) idle(p);return;}
        if (victim.level()!=world || !PhaseCombat.valid(p,victim) || distanceToSqr(victim)>48*48){
            victim=null;return;
        }
        lookAt(victim,90,90);
        yBodyRot=getYRot(); yHeadRot=yBodyRot;
        if (--delay>0)return;
        if (!ranged) {
            float u=Math.clamp(++elapsed/(float)travel,0,1);
            var axis=victim.position().subtract(origin).normalize();
            var side=axis.cross(new Vec3(0,1,0)).normalize().scale(getId()%2==0?1:-1);
            var arc=side.scale(2.8).add(0,1.25+getId()%3*.4,0).scale(Math.sin(Math.PI*u));
            var end=victim.position().add(side.scale(1.1));
            glide(p,origin.lerp(end,u*u*(3-2*u)).add(arc));
            if (elapsed==travel-3 && getMainHandItem().getItem() instanceof NightKatana)
                entityData.set(CUT,world.getGameTime()*64+move.ordinal());
            if (elapsed<travel)return;
        }
        var t=victim;
        victim=null;
        if(!hasLineOfSight(t) || !ranged && distanceToSqr(t)>16)return;
        swing(InteractionHand.MAIN_HAND);
        var weapon=getMainHandItem().getItem();
        float scale=automatic?.42f:formed()?.62f:1;
        if(ranged){
            PhaseWeather.ray(p,getEyePosition(),t.getEyePosition());
            if (ability && spell!=Esper.Skill.PROBE) PhaseWeather.fx(p,Q_BURST,t.getEyePosition(),1,8);
            PhaseCombat.hit(p,t,(ability?3:4+strength)*scale);
            if (weapon instanceof CrossbowItem) t.knockback(.35,getX()-t.getX(),getZ()-t.getZ());
        } else {
            boolean heavy=weapon instanceof AxeItem || weapon instanceof MaceItem;
            PhaseWeather.fx(p,TARGET_SLASH,t.getEyePosition(),1.8f,10);
            PhaseCombat.hit(p,t,(strength+(weapon instanceof NightKatana?6:heavy?4:2))*scale);
            if(heavy) for(var other:PhaseCombat.near(p,t.position(),2.5))
                if(other!=t) PhaseCombat.hit(p,other,(2+strength*.4f)*scale);
            if(weapon instanceof SwordItem) t.knockback(.15,getX()-t.getX(),getZ()-t.getZ());
        }
    }
}
