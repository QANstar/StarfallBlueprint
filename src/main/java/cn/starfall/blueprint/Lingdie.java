package cn.starfall.blueprint;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.*;
import org.joml.Vector3f;

/** Server-owned input window, blade resonance and timed cuts. */
public final class Lingdie {
    private static final DeferredRegister<MobEffect> EFFECTS=DeferredRegister.create(Registries.MOB_EFFECT,StarfallBlueprint.ID);
    static final DeferredHolder<MobEffect,MobEffect> DRAIN=EFFECTS.register("soul_siphon",Siphon::new);
    static final DeferredHolder<MobEffect,MobEffect> WOUND=EFFECTS.register("soul_wound",()->new MobEffect(MobEffectCategory.HARMFUL,0x9464bd){}
            .addAttributeModifier(Attributes.ATTACK_DAMAGE,StarfallBlueprint.id("soul_wound"),-4,AttributeModifier.Operation.ADD_VALUE));
    private static final String OWNER="starfall_blueprint:siphon_owner";
    static final DustParticleOptions DUST=new DustParticleOptions(new Vector3f(.8f,.54f,1),1.1f);
    public static final int CAP=100, RETURN_TICKS=18, RADIUS=6;
    public static final int LEASH=16, FOLLOW_TICKS=100, ASSIST_INTERVAL=16;
    private static final int WINDOW=9;
    private static final class Siphon extends MobEffect {
        Siphon(){ super(MobEffectCategory.HARMFUL,0xd5a5ff); }
        @Override public boolean shouldApplyEffectTickThisTick(int duration,int amplifier){ return true; }
        @Override public boolean applyEffectTick(LivingEntity t,int amplifier) {
            if (!(t.level() instanceof ServerLevel level) || t.tickCount%20!=0) return true;
            var tag=t.getPersistentData();
            if (!tag.hasUUID(OWNER) || !(level.getEntity(tag.getUUID(OWNER)) instanceof ServerPlayer p)
                    || !p.isAlive() || p.isSpectator() || t.distanceToSqr(p)>32*32 || !KatanaSkills.target(p,t)) return true;
            float before=t.getHealth();
            if (t.hurt(KatanaSkills.source(p),2)) {
                float taken=Math.max(0,before-t.getHealth());
                if (taken>0) p.heal(taken);
                Vec3 from=t.getBoundingBox().getCenter(), to=p.getBoundingBox().getCenter();
                for(int i=0;i<12;i++) {
                    Vec3 v=from.lerp(to,i/12.).add(0,.4*Math.sin(i*Math.PI/12),0);
                    level.sendParticles(DUST,v.x,v.y,v.z,1,.02,.02,.02,0);
                }
            }
            return true;
        }
    }

    public record Middle(boolean down) implements CustomPacketPayload {
        static final Type<Middle> TYPE=new Type<>(StarfallBlueprint.id("lingdie_middle"));
        @Override public Type<Middle> type(){return TYPE;}
    }
    public record Look(String model,String texture) {
        public static final Look NATIVE=new Look("","");
        public boolean valid() {
            return equals(NATIVE) || validName(model) && validName(texture);
        }
        private static boolean validName(String name) {
            return !name.isBlank() && name.length()<=128 && !name.contains("..") && !name.startsWith("/")
                    && name.matches("[\\p{L}\\p{N} _./+()@-]+");
        }
        static Look read(net.minecraft.nbt.CompoundTag tag) {
            if(!tag.contains("SpiritModel"))return NATIVE;
            return new Look(tag.getString("SpiritModel"),tag.getString("SpiritSkin"));
        }
        void write(net.minecraft.nbt.CompoundTag tag) {
            tag.remove("SpiritYSM");
            if(equals(NATIVE)) {
                tag.remove("SpiritModel"); tag.remove("SpiritSkin");
            } else {
                tag.putString("SpiritModel",model); tag.putString("SpiritSkin",texture);
            }
        }
    }
    public record SelectLook(int menu,Look look) implements CustomPacketPayload {
        static final Type<SelectLook> TYPE=new Type<>(StarfallBlueprint.id("lingdie_look"));
        static final StreamCodec<RegistryFriendlyByteBuf,SelectLook> CODEC=StreamCodec.of(
                (buf,msg)->{buf.writeVarInt(msg.menu);buf.writeUtf(msg.look.model,128);buf.writeUtf(msg.look.texture,128);},
                buf->new SelectLook(buf.readVarInt(),new Look(buf.readUtf(128),buf.readUtf(128))));
        @Override public Type<SelectLook> type(){return TYPE;}
    }
    static void register(IEventBus bus) {
        EFFECTS.register(bus);
        bus.addListener((RegisterPayloadHandlersEvent e)->e.registrar("1").playBidirectional(SelectLook.TYPE,SelectLook.CODEC,
                (msg,ctx)->ctx.enqueueWork(()->{
                    if(!(ctx.player().containerMenu instanceof BladeBench.Menu bench)
                            || bench.containerId!=msg.menu || !msg.look.valid())return;
                    if(ctx.player() instanceof ServerPlayer p)bench.selectLook(p,msg.look);
                    else bench.wornLook=msg.look;
                })));
        bus.addListener((RegisterPayloadHandlersEvent e)->e.registrar("1").playToServer(Middle.TYPE,
                StreamCodec.<RegistryFriendlyByteBuf,Middle>of((b,m)->b.writeBoolean(m.down),b->new Middle(b.readBoolean())),(msg,ctx)->ctx.enqueueWork(()->{
                    if(ctx.player() instanceof ServerPlayer p) NightKatana.middle(p,msg.down);
                })));
    }

    public static int energy(ItemStack sword){return Math.clamp(CatalogueEquipment.getData(sword).getInt("Souls"),0,CAP);}
    static boolean hit(LivingEntity attacker,LivingEntity t,float damage) {
        if (!t.hurt(KatanaSkills.source(attacker),damage)) return false;
        var sword=attacker.getMainHandItem();
        if (attacker instanceof ServerPlayer p && sword.is(NightKatana.SWORD.get()) && NightKatana.Build.read(sword).spirit()) {
            var data=CatalogueEquipment.getData(sword);
            data.putInt("Souls",Math.min(CAP,energy(sword)+10));
            if(data.getInt("SpiritTarget")!=t.getId()) {
                data.remove("AssistTime");
                data.remove("OrbitStart");
            }
            data.putInt("SpiritTarget",t.getId());
            data.putUUID("SpiritVictim",t.getUUID());
            data.putLong("SpiritHit",p.level().getGameTime());
            CatalogueEquipment.setData(sword,data);
            mark(p,t);
        }
        return true;
    }
    private static void mark(ServerPlayer p,LivingEntity t) {
        if(!t.isAlive())return;
        int duration=100+20*BladeTempering.rank(p.getMainHandItem(),1);
        t.getPersistentData().putUUID(OWNER,p.getUUID());
        t.addEffect(new MobEffectInstance(DRAIN,duration),p);
        t.addEffect(new MobEffectInstance(WOUND,duration),p);
    }

    private ItemStack weapon;
    private ServerLevel level;
    private int taps,age=-1;
    private long first,last=-100,nextAssist;
    private UUID victim;

    boolean busy(){return age>=0;}
    private long heldSince=-1;
    boolean middle(ServerPlayer p,boolean down){
        if(busy())return false;
        if(down){
            if(heldSince<0){
                if(weapon!=p.getMainHandItem() || level!=p.level())taps=0;
                weapon=p.getMainHandItem();
                level=p.serverLevel();
                heldSince=level.getGameTime();
            }
        } else if(heldSince>=0){
            boolean valid=weapon==p.getMainHandItem() && level==p.level();
            boolean longPress=level.getGameTime()-heldSince>=10;
            heldSince=-1;
            if(valid && longPress)toggle(p);
            else if(valid)return press(p);
        }
        return false;
    }
    boolean press(ServerPlayer p) {
        long now=p.level().getGameTime();
        if(busy() || now==last) return false;
        if(weapon!=p.getMainHandItem() || level!=p.level() || now-first>WINDOW) taps=0;
        last=now;
        weapon=p.getMainHandItem();
        level=p.serverLevel();
        if(energy(weapon)<CAP) {
            taps=0;
            return false;
        }
        if(taps++==0) first=now;
        if(taps<3)return false;
        taps=0;
        LivingEntity t=KatanaSkills.aimed(p);
        Vec3 spot=t==null || p.isPassenger() || p.isFallFlying() ? null:landing(p,t);
        if(spot==null) {
            p.displayClientMessage(Component.literal("归蝶 · 未锁定目标或无安全落点"),true);
            return false;
        }
        if(!NightKatana.powered(p,NightKatana.SKILL))return false;
        NightKatana.setPower(weapon,NightKatana.power(weapon)-NightKatana.SKILL);
        victim=t.getUUID();
        p.connection.teleport(spot.x,spot.y,spot.z,p.getYRot(),p.getXRot());
        p.setDeltaMovement(Vec3.ZERO);
        p.hurtMarked=true;
        p.fallDistance=0;
        p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,t.getBoundingBox().getCenter());
        var data=CatalogueEquipment.getData(weapon);
        data.putInt("Souls",0);
        data.putInt("SpiritTarget",t.getId());
        data.putUUID("SpiritVictim",victim);
        data.putLong("SpiritHit",now);
        CatalogueEquipment.setData(weapon,data);
        age=0;
        return true;
    }

    private static Vec3 landing(ServerPlayer p,LivingEntity t) {
        var level=p.serverLevel();
        Vec3 dir=p.position().subtract(t.position()).multiply(1,0,1).normalize();
        if(dir.lengthSqr()<.1)dir=new Vec3(1,0,0);
        for (int i:new int[]{0,1,-1,2,-2,3,-3,4}) {
            Vec3 near=t.position().add(dir.yRot(i*(float)Math.PI/4).scale(1.25+t.getBbWidth()/2));
            for(int y:new int[]{0,1,-1}) {
                var v=near.add(0,y,0);
                var box=p.getBoundingBox().move(v.subtract(p.position()));
                var foot=BlockPos.containing(v.add(0,-.05,0));
                if(!level.hasChunkAt(foot) || !level.getWorldBorder().isWithinBounds(box)
                        || level.isOutsideBuildHeight(foot) || !level.noCollision(p,box) || level.containsAnyLiquid(box)
                        || !level.getBlockState(foot).isFaceSturdy(level,foot,net.minecraft.core.Direction.UP)
                        || level.getBlockState(foot).is(net.minecraft.world.level.block.Blocks.MAGMA_BLOCK)
                        || level.getBlockState(foot.above()).is(net.minecraft.tags.BlockTags.FIRE)) continue;
                var eye=v.add(0,p.getEyeHeight(),0);
                var ray=new net.minecraft.world.level.ClipContext(eye,t.getEyePosition(),net.minecraft.world.level.ClipContext.Block.COLLIDER,
                        net.minecraft.world.level.ClipContext.Fluid.NONE,p);
                if(level.clip(ray).getType()==HitResult.Type.MISS)return v;
            }
        }
        return null;
    }

    private void toggle(ServerPlayer p) {
        taps=0;
        var data=CatalogueEquipment.getData(weapon);
        boolean on=!data.getBoolean("SpiritActive");
        if(on && !NightKatana.powered(p,NightKatana.BASIC))return;
        data.putBoolean("SpiritActive",on);
        data.remove("OrbitStart");
        CatalogueEquipment.setData(weapon,data);
        level.playSound(null,p.blockPosition(),SoundEvents.AMETHYST_BLOCK_CHIME,SoundSource.PLAYERS,1,on?1.6f:.8f);
    }

    void tick(ServerPlayer p) {
        var stack=p.getMainHandItem();
        if(!NightKatana.armed(p) || !NightKatana.Build.read(stack).spirit()){
            taps=0; age=-1; heldSince=-1;
            return;
        }
        if(weapon!=stack || level!=p.level()){
            weapon=stack; level=p.serverLevel(); taps=0; age=-1; heldSince=-1;
        }
        long now=level.getGameTime();
        if(taps>0 && now-first>WINDOW)taps=0;
        if(heldSince>=0 && now-heldSince>=10){
            heldSince=-1;
            toggle(p);
        }
        var data=CatalogueEquipment.getData(stack);
        if(data.getBoolean("SpiritActive")){
            if(p.tickCount%10==0)p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE,16,0,true,false,true));
            if(data.contains("SpiritHit"))assist(p,data,now);
        }
        if(!busy())return;
        if(p.isPassenger()) {age=-1;return;}
        if(age<18 && age%3==0) {
            var target=level.getEntity(victim);
            var t=target instanceof LivingEntity e && p.distanceToSqr(e)<36 && KatanaSkills.target(p,e) ? e:null;
            var pos=t==null ? p.getEyePosition().add(p.getLookAngle().scale(1.5)):t.getBoundingBox().getCenter();
            cue(NightKatana.Move.PETAL,pos.subtract(p.getEyePosition()));
            p.swing(net.minecraft.world.InteractionHand.MAIN_HAND,true);
            slash(p,pos,9+BladeTempering.rank(stack,1),t);
        }
        if(age==18) cue(NightKatana.Move.RETURN,Vec3.ZERO);
        int pulse=age-18-RETURN_TICKS;
        if(pulse>=0 && pulse%4==0) {
            Vec3 center=p.getBoundingBox().getCenter();
            level.playSound(null,p.blockPosition(),SoundEvents.PLAYER_ATTACK_SWEEP,SoundSource.PLAYERS,1,1+pulse*.04f);
            for(var t:level.getEntitiesOfClass(LivingEntity.class,p.getBoundingBox().inflate(RADIUS))){
                if(t.getBoundingBox().distanceToSqr(center)<=RADIUS*RADIUS && KatanaSkills.target(p,t))
                    slash(p,t.getBoundingBox().getCenter(),10,t);
            }
        }
        if(++age>18+RETURN_TICKS+12)age=-1;
    }
    private void assist(ServerPlayer p,net.minecraft.nbt.CompoundTag data,long now) {
        long elapsed=now-data.getLong("SpiritHit");
        if(elapsed<0 || elapsed>=FOLLOW_TICKS || !data.hasUUID("SpiritVictim")
                || !(level.getEntity(data.getUUID("SpiritVictim")) instanceof LivingEntity t) || !t.isAlive()
                || p.distanceToSqr(t)>LEASH*LEASH || t.isSpectator() || p.isAlliedTo(t)) {
            clearTarget(data);
            CatalogueEquipment.setData(weapon,data);
            return;
        }
        boolean fresh=!data.contains("OrbitStart") || data.getInt("SpiritTarget")!=t.getId();
        if(fresh) {
            data.putLong("OrbitStart",now);
            data.putInt("SpiritTarget",t.getId());
        }
        // Only a player's own strikes renew SpiritHit. Assist cuts never sustain the lock.
        if(!busy() && now>=nextAssist && KatanaSkills.target(p,t)){
            nextAssist=now+ASSIST_INTERVAL;
            slash(p,t.getBoundingBox().getCenter(),6+BladeTempering.rank(weapon,1),t);
            data.putLong("AssistTime",now);
        }else if(!fresh)return;
        CatalogueEquipment.setData(weapon,data);
    }
    static void clearTarget(net.minecraft.nbt.CompoundTag data) {
        data.remove("SpiritVictim"); data.remove("SpiritHit"); data.remove("SpiritTarget");
        data.remove("AssistTime"); data.remove("OrbitStart");
    }
    private void cue(NightKatana.Move move,Vec3 offset) {
        var tag=CatalogueEquipment.getData(weapon);
        tag.putBoolean("Drawn",move==NightKatana.Move.PETAL);
        tag.putInt("Cut",move.ordinal());
        tag.putLong("CutTime",level.getGameTime());
        tag.putIntArray("CutVector",new int[]{(int)(offset.x*1024),(int)(offset.y*1024),(int)(offset.z*1024)});
        CatalogueEquipment.setData(weapon,tag);
    }
    private void slash(ServerPlayer p,Vec3 pos,float damage,LivingEntity target) {
        if(target!=null && target.hurt(KatanaSkills.source(p),damage)) mark(p,target);
        level.sendParticles(DUST,pos.x,pos.y,pos.z,9,.34,.42,.34,.03);
        level.playSound(null,pos.x,pos.y,pos.z,SoundEvents.PLAYER_ATTACK_SWEEP,SoundSource.PLAYERS,.6f,1.25f+level.random.nextFloat()*.45f);
    }
}
