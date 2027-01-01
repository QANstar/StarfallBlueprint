package cn.starfall.blueprint;

import java.util.*;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.enchantment.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredItem;

public final class NightKatana extends Item {
    public static final DeferredItem<NightKatana> SWORD = StarfallBlueprint.ITEMS.registerItem("blackdog_katana",NightKatana::new);
    public static final DeferredItem<Item> ICE = StarfallBlueprint.ITEMS.registerSimpleItem("rime_blade");
    public static final DeferredItem<Item> FIRE = StarfallBlueprint.ITEMS.registerSimpleItem("ember_blade");
    public static final DeferredItem<Item> HEAVY = StarfallBlueprint.ITEMS.registerSimpleItem("impact_grip");
    public static final DeferredItem<Item> LONG = StarfallBlueprint.ITEMS.registerSimpleItem("reach_grip");
    public static final DeferredItem<Item> LOOT = StarfallBlueprint.ITEMS.registerSimpleItem("plunder_grip");
    public static final DeferredItem<Item> SPIRIT = StarfallBlueprint.ITEMS.registerSimpleItem("lingdie_blade");
    static final ResourceKey<DamageType> DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE, StarfallBlueprint.id("katana"));
    private static final Map<Player,Chain> CHAINS = new WeakHashMap<>();
    private NightKatana(Properties props) { super(props.stacksTo(1)); }
    public static final int CAPACITY=60000, BASIC=100, SKILL=1000;
    public static int power(ItemStack sword){
        var data=CatalogueEquipment.getData(sword);
        // Existing swords and creative stacks predate the battery. Forged swords start empty.
        return data.contains("BladeFE") ? Math.clamp(data.getInt("BladeFE"),0,CAPACITY):CAPACITY;
    }
    static void setPower(ItemStack sword,int value){
        var data=CatalogueEquipment.getData(sword);
        data.putInt("BladeFE",Math.clamp(value,0,CAPACITY));
        if(value<BASIC)data.remove("SpiritActive");
        CatalogueEquipment.setData(sword,data);
    }
    static net.neoforged.neoforge.energy.IEnergyStorage battery(ItemStack sword){
        return new net.neoforged.neoforge.energy.IEnergyStorage(){
            public int getEnergyStored(){return power(sword);}
            public int getMaxEnergyStored(){return CAPACITY;}
            public boolean canReceive(){return true;}
            public boolean canExtract(){return false;}
            public int extractEnergy(int n,boolean simulate){return 0;}
            public int receiveEnergy(int n,boolean simulate){
                int before=power(sword),accepted=Math.clamp(n,0,Math.min(4000,CAPACITY-before));
                if(!simulate && accepted>0)setPower(sword,before+accepted);
                return accepted;
            }
        };
    }
    static boolean powered(ServerPlayer p,int cost){
        if(power(p.getMainHandItem())>=cost)return true;
        p.displayClientMessage(Component.literal("夜巡 · 电力不足 / 需要 "+cost+" FE").withColor(0xff8569),true);
        return false;
    }
    @Override public boolean isBarVisible(ItemStack stack) {return true;}
    @Override public int getBarWidth(ItemStack stack) {
        int remaining=power(stack);
        return remaining==0?0:Math.max(1,Math.round(13f*remaining/CAPACITY));
    }
    @Override public int getBarColor(ItemStack stack) {
        return power(stack)<SKILL?0xff7359:0x56e4ef;
    }
    @Override public boolean doesSneakBypassUse(ItemStack stack,net.minecraft.world.level.LevelReader level,
                                                net.minecraft.core.BlockPos pos,Player player) { return true; }
    @Override public boolean shouldCauseReequipAnimation(ItemStack old, ItemStack next, boolean changed) {
        return changed || !old.is(next.getItem());
    }

    @Override public int getEnchantmentLevel(ItemStack stack,Holder<Enchantment> enchantment) {
        int base=super.getEnchantmentLevel(stack,enchantment);
        if (!enchantment.is(Enchantments.LOOTING) || power(stack)<BASIC || !Build.read(stack).plunder()) return base;
        return Math.min(255,base+5+BladeTempering.rank(stack,2));
    }
    @Override public ItemEnchantments getAllEnchantments(ItemStack stack,HolderLookup.RegistryLookup<Enchantment> lookup) {
        var base=super.getAllEnchantments(stack,lookup);
        if (!Build.read(stack).plunder()) return base;
        var result=new ItemEnchantments.Mutable(base);
        var looting=lookup.getOrThrow(Enchantments.LOOTING);
        result.set(looting,getEnchantmentLevel(stack,looting));
        return result.toImmutable();
    }

    public enum Move {
        SHEATHE("收刀"), DRAW("居合"), FIRST("逆袈裟"), SECOND("横断"), THIRD("落月"),
        DASH("瞬步居合"), FROST("霜封"), BLAZE("烬轮"), BREAK("断岳"), WIND("长风"),
        CHARGE("居合·一线"), THUNDER("引雷"), WARD("铁壁"), WAVE("弦月剑气"), DRAIN("回生"), FLURRY("凋火瞬斩"),
        PURIFY("净心"), BUTTERFLY("蝶舞"), PETAL("蝶影连斩"), RETURN("归蝶");
        public final String title;
        Move(String title) { this.title=title; }
    }
    public enum Fitting {
        NONE(0,"",""),
        GALE(3,"gale_saya","逐风鞘"),
        FOCUS(3,"focus_saya","蓄势鞘"),
        STORM(4,"storm_tsuba","鸣雷镡"),
        IRON(4,"iron_tsuba","玄铁镡"),
        PURE(4,"pure_tsuba","净心镡"),
        MOON(5,"moon_knot","弦月绪"),
        LIFE(5,"life_knot","回生绪"),
        WITHER(5,"wither_knot","凋火绪");

        public final int slot;
        public final String id, label;
        final DeferredItem<Item> item;
        Fitting(int slot,String id,String label) {
            this.slot=slot; this.id=id; this.label=label;
            item=slot==0 ? null : StarfallBlueprint.ITEMS.registerSimpleItem(id);
        }
        public ItemStack stack() { return this==NONE ? ItemStack.EMPTY : new ItemStack(item.get()); }
        public static Fitting of(ItemStack stack) {
            for (var part:values()) if (part!=NONE && stack.is(part.item.get())) return part;
            return NONE;
        }
        static Fitting read(String id,int slot) {
            for (var part:values()) if (part.slot==slot && part.id.equals(id)) return part;
            return NONE;
        }
    }

    public record Technique(String keys,String name,String detail) {
        public String description() { return keys+"  "+name+(detail.isEmpty() ? "" : " · "+detail); }
    }

    public record Build(Item blade,Item grip,Fitting saya,Fitting guard,Fitting knot,Lingdie.Look look) {
        public Build(boolean fire,boolean reach,Fitting saya,Fitting guard,Fitting knot) {
            this(fire ? FIRE.get():ICE.get(),reach ? LONG.get():HEAVY.get(),saya,guard,knot,Lingdie.Look.NATIVE);
        }
        public Build(boolean fire,boolean reach) { this(fire,reach,Fitting.NONE,Fitting.NONE,Fitting.NONE); }
        public static Build read(ItemStack stack) {
            var tag=CatalogueEquipment.getData(stack);
            return new Build(tag.getBoolean("Lingdie")?SPIRIT.get():tag.getBoolean("Ember")?FIRE.get():ICE.get(),
                    tag.getBoolean("PhaseGrip")?PhaseBlade.GRIP.get():tag.getBoolean("Plunder")?LOOT.get():tag.getBoolean("Reach")?LONG.get():HEAVY.get(),
                    Fitting.read(tag.getString("Saya"),3),Fitting.read(tag.getString("Tsuba"),4),
                    Fitting.read(tag.getString("Knot"),5),Lingdie.Look.read(tag));
        }
        public Fitting fitting(int slot) {
            return switch(slot) { case 3 -> saya; case 4 -> guard; case 5 -> knot; default -> Fitting.NONE; };
        }
        void write(ItemStack sword) {
            var data=CatalogueEquipment.getData(sword);
            data.putBoolean("Ember",fire()); data.putBoolean("Reach",reach());
            data.putBoolean("Lingdie",spirit()); data.putBoolean("Plunder",plunder());
            data.putBoolean("PhaseGrip",phase());
            if (!phase()) { data.remove("PhaseChip"); data.remove("PhaseReady"); }
            (spirit()?look:Lingdie.Look.NATIVE).write(data);
            data.remove("SpiritActive");
            data.remove("FocusStart");
            Lingdie.clearTarget(data);
            if (!spirit()) data.remove("Souls");
            data.putString("Saya",saya.id); data.putString("Tsuba",guard.id); data.putString("Knot",knot.id);
            data.putBoolean("Drawn",false);
            data.remove("CutTime"); data.remove("Cut"); data.remove("CutVector");
            CatalogueEquipment.setData(sword,data);
        }
        public boolean fire() { return blade==FIRE.get(); }
        public boolean spirit() { return blade==SPIRIT.get(); }
        public boolean reach() { return grip==LONG.get(); }
        public boolean plunder() { return grip==LOOT.get(); }
        public boolean phase() { return grip==PhaseBlade.GRIP.get(); }
        int power(int rank) { return grip==HEAVY.get() ? 3+2*rank:0; }
        int slashBonus(ItemStack sword) {
            return BladeTempering.rank(sword,1)+power(BladeTempering.rank(sword,2));
        }
        public ItemStack component(int slot) {
            return switch(slot) {
                case 1 -> new ItemStack(blade());
                case 2 -> new ItemStack(grip());
                default -> fitting(slot).stack();
            };
        }
        public ItemStack model(boolean drawn) {
            var item=new ItemStack(SWORD.get());
            write(item);
            var tag=CatalogueEquipment.getData(item);
            tag.putBoolean("Drawn",drawn);
            CatalogueEquipment.setData(item,tag);
            return item;
        }
        public String parts() { return (spirit() ? "灵蝶 · 摄魂" : fire() ? "烬刃 · 点燃" : "霜刃 · 冻结") +
                (phase() ? "  /  相钥柄 · 换芯" : plunder() ? "  /  掠柄 · 抢夺 +5" : reach() ? "  /  延柄 · 范围 +1.5" : "  /  重柄 · 伤害 +3"); }
        Move element() { return spirit() ? Move.BUTTERFLY : fire() ? Move.BLAZE : Move.FROST; }
        Move finisher() { return reach() ? Move.WIND : Move.BREAK; }
        Move guardMove() { return guard==Fitting.PURE ? Move.PURIFY : guard==Fitting.STORM ? Move.THUNDER : Move.WARD; }
        Move knotMove() { return knot==Fitting.WITHER ? Move.FLURRY : knot==Fitting.MOON ? Move.WAVE : Move.DRAIN; }
        public List<Technique> techniques() {
            var lines=new ArrayList<>(List.of(
                    new Technique("右 / 左","收刀 / 居合","收刀后左键拔刀"),
                    new Technique("左左左","三段斩","出刀后逆袈裟 > 横断 > 落月"),
                    new Technique("右右左","瞬步居合",saya==Fitting.GALE ? "突进 7 格并加速" : "突进 5 格"),
                    new Technique("左右左",element().title,spirit() ? "环斩摄魂" : fire() ? "环形焚烧" : "前方群体冻结"),
                    new Technique("左左右",finisher().title,reach() ? "远距刀风收刀" : "重劈击退收刀")));
            if (saya==Fitting.FOCUS) lines.add(new Technique("长按右",Move.CHARGE.title,"蓄满 1.5 秒后松开，横斩前方 20 格"));
            if (guard!=Fitting.NONE) lines.add(new Technique("右左右",guardMove().title,guard==Fitting.PURE ? "灭火并解除中毒、凋零" : guard==Fitting.STORM ? "落雷轰击瞄准点" : "震退并获得抗性"));
            if (knot!=Fitting.NONE) lines.add(new Technique("右右右",knotMove().title,knot==Fitting.WITHER ? "向准星突进至多 18 格，五连斩点燃并凋零" : knot==Fitting.MOON ? "16 格贯穿" : "命中敌人回复生命"));
            if (spirit()) {
                lines.add(new Technique("长按中","刀灵", "按住 0.5 秒召唤或召回刀灵，获得抗性并协同斩击"));
                lines.add(new Technique("中键×3","归蝶","满能量时瞄准目标，瞬移连斩、归鞘并释放球形斩阵"));
            }
            return lines;
        }
        public List<String> chart() { return techniques().stream().map(Technique::description).toList(); }
    }

    public record Press(boolean right,boolean release) implements CustomPacketPayload {
        public Press(boolean right) { this(right,false); }
        static final Type<Press> TYPE = new Type<>(StarfallBlueprint.id("katana_press"));
        static final StreamCodec<RegistryFriendlyByteBuf,Press> CODEC = StreamCodec.of(
                (buf,msg) -> { buf.writeBoolean(msg.right); buf.writeBoolean(msg.release); },
                buf -> new Press(buf.readBoolean(),buf.readBoolean()));
        public Type<Press> type() { return TYPE; }
    }
    static void register(IEventBus bus) {
        Fitting.values(); // Register the fittings before the item registry closes.
        Lingdie.register(bus);
        ButterflyShrine.register(bus);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(NightKatana::tick);
        bus.addListener((RegisterPayloadHandlersEvent e) -> e.registrar("1").playToServer(Press.TYPE,Press.CODEC,
                (msg,ctx) -> ctx.enqueueWork(() -> {
                    if (ctx.player() instanceof ServerPlayer player) {
                        if (msg.release) release(player);
                        else press(player,msg.right);
                    }
                })));
    }
    static final class Chain {
        final Lingdie spirit=new Lingdie();
        private KatanaSkills.Flurry flurry;
        private long nextFlurry;
        private String keys="";
        private int stage;
        private long last=-100, ready;
        private ItemStack weapon;
        private long charging=-1;
        private KatanaSkills.Wave wave;
        Move next(ItemStack stack,boolean right,long now) {
            if (now<ready || now-last<2) return null;
            if (weapon!=stack || now-last>16) { keys=""; stage=0; weapon=stack; }
            last=now;
            keys+=right ? "R":"L";
            Build build=Build.read(stack);
            Move move;
            if (keys.endsWith("RRL")) move=Move.DASH;
            else if (keys.endsWith("LRL")) move=build.element();
            else if (keys.endsWith("LLR")) move=build.finisher();
            else if (keys.endsWith("RLR") && build.guard!=Fitting.NONE) move=build.guardMove();
            else if (keys.endsWith("RRR") && build.knot!=Fitting.NONE) move=build.knotMove();
            else if (right) move=Move.SHEATHE;
            else if (!CatalogueEquipment.getData(stack).getBoolean("Drawn")) move=Move.DRAW;
            else move=switch (stage++%3) { case 0 -> Move.FIRST; case 1 -> Move.SECOND; default -> Move.THIRD; };
            boolean special=move.ordinal()>=Move.DASH.ordinal();
            if (right || special || move==Move.DRAW) stage=0;
            keys=special ? "" : keys.substring(Math.max(0,keys.length()-2));
            ready=now+(special ? 12 : right ? 2 : 4);
            charging=move==Move.SHEATHE && build.saya==Fitting.FOCUS && power(stack)>=SKILL ? now : -1;
            return move;
        }
        int finishCharge(ItemStack stack,long now) {
            long duration=now-charging;
            boolean valid=charging>=0 && weapon==stack && duration>=30 && duration<=120 && Build.read(stack).saya==Fitting.FOCUS;
            cancelCharge();
            if (!valid) return 0;
            keys=""; stage=0; ready=now+15;
            return (int)Math.min(30,duration);
        }
        void cancelCharge(){
            if(charging<0)return;
            charging=-1;
            if(weapon==null || weapon.isEmpty())return;
            var tag=CatalogueEquipment.getData(weapon);
            tag.remove("FocusStart");
            CatalogueEquipment.setData(weapon,tag);
        }
    }

    static boolean armed(ServerPlayer p) {
        return p.getMainHandItem().is(SWORD.get()) && p.isAlive() && !p.isSpectator() &&
                !p.isUsingItem() && p.containerMenu==p.inventoryMenu;
    }
    private static void tick(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        Chain chain=CHAINS.get(p);
        if (chain==null && p.getMainHandItem().is(SWORD.get()) && CatalogueEquipment.getData(p.getMainHandItem()).getBoolean("SpiritActive"))
            chain=CHAINS.computeIfAbsent(p,k->new Chain());
        if (chain==null) return;
        chain.spirit.tick(p);
        if (chain.flurry!=null) {
            if(!armed(p) || p.getMainHandItem()!=chain.weapon){
                chain.flurry.cancel(p);
                chain.flurry=null;
            }else if(chain.flurry.tick(p))chain.flurry=null;
        }
        if (chain.wave!=null && chain.wave.tick(p)) chain.wave=null;
        if (chain.charging<0) return;
        long age=p.level().getGameTime()-chain.charging;
        if (!armed(p) || p.getMainHandItem()!=chain.weapon || age>120 || power(chain.weapon)<SKILL) { chain.cancelCharge(); return; }
        if (age>=4 && age%2==0) {
            int progress=(int)Math.min(15,age/2);
            p.displayClientMessage(Component.literal("居合·一线  "+"▰".repeat(progress)+"▱".repeat(15-progress))
                    .withColor(age>=30 ? 0xffce69 : age>=12 ? 0x6ceeff : 0xaaaaaa),true);
        }
    }
    static void release(ServerPlayer p) {
        Chain chain=CHAINS.get(p);
        if (chain==null) return;
        if (!armed(p)) { chain.cancelCharge(); return; }
        int charge=chain.finishCharge(p.getMainHandItem(),p.level().getGameTime());
        if (charge>0) perform(p,Move.CHARGE,charge);
    }
    static void press(ServerPlayer p,boolean right) {
        var stack=p.getMainHandItem();
        if (!armed(p)) return;
        long now=p.level().getGameTime();
        var chain=CHAINS.computeIfAbsent(p,k -> new Chain());
        if (chain.flurry!=null || chain.spirit.busy()) return;
        Move move=chain.next(stack,right,now);
        if (move==null) return;
        perform(p,move,0);
    }
    static void middle(ServerPlayer p,boolean down) {
        if (!armed(p) || !Build.read(p.getMainHandItem()).spirit()) return;
        var chain=CHAINS.computeIfAbsent(p,k->new Chain());
        if (chain.flurry==null && chain.spirit.middle(p,down)) {
            chain.cancelCharge();
            chain.keys="";
            chain.stage=0;
            chain.wave=null;
        }
    }
    private static void perform(ServerPlayer p,Move move,int charge) {
        var stack=p.getMainHandItem();
        Build build=Build.read(stack);
        boolean special=move.ordinal()>=Move.DASH.ordinal();
        if(special && !powered(p,SKILL))return;
        boolean weak=!special && move!=Move.SHEATHE && power(stack)<BASIC;
        if (move==Move.FLURRY) {
            var chain=CHAINS.get(p);
            long now=p.level().getGameTime();
            if (now<chain.nextFlurry) {
                p.displayClientMessage(Component.literal("凋火瞬斩 · 冷却 "+((chain.nextFlurry-now+19)/20)+"s"),true);
                return;
            }
            chain.flurry=KatanaSkills.Flurry.begin(p,KatanaSkills.aimed(p));
            if (chain.flurry==null) {
                p.displayClientMessage(Component.literal("凋火瞬斩 · 当前无法突进"),true);
                return;
            }
            chain.nextFlurry=now+flurryCooldown(stack);
        }
        if(move!=Move.SHEATHE && move!=Move.PURIFY && !weak)setPower(stack,power(stack)-(special?SKILL:BASIC));
        boolean sheathed=move==Move.SHEATHE || move==Move.BREAK || move==Move.WIND;
        if(move!=Move.SHEATHE && move!=Move.FLURRY)p.swing(net.minecraft.world.InteractionHand.MAIN_HAND,true);
        var data=CatalogueEquipment.getData(stack);
        data.putBoolean("Drawn",!sheathed);
        if(CHAINS.get(p).charging>=0)data.putLong("FocusStart",CHAINS.get(p).charging);
        else data.remove("FocusStart");
        data.putInt("Cut",(move==Move.FLURRY ? Move.DASH:move).ordinal());
        data.putLong("CutTime",p.level().getGameTime());
        data.remove("CutVector");
        data.remove("CutWidth");
        if (move==Move.CHARGE) {
            var path=KatanaSkills.line(p);
            data.putFloat("CutWidth",cutWidth(build,BladeTempering.rank(stack,2)));
            data.putIntArray("CutVector",new int[]{(int)(path.x*1024),(int)(path.y*1024),(int)(path.z*1024)});
        }
        if (move==Move.WAVE || move==Move.THUNDER) {
            var path=KatanaSkills.path(p,move==Move.THUNDER);
            data.putIntArray("CutVector",new int[]{(int)(path.x*1024),(int)(path.y*1024),(int)(path.z*1024)});
            if (move==Move.WAVE) CHAINS.get(p).wave=new KatanaSkills.Wave(p,path,build);
        }
        CatalogueEquipment.setData(stack,data);
        if(weak){
            p.displayClientMessage(Component.literal("夜巡 · 低电力 / 应急斩击").withColor(0xff8569),true);
            strike(p,build,move,0,true);
            return;
        }
        if (move==Move.THUNDER) KatanaSkills.thunder(p,KatanaSkills.path(p,true),build);
        p.displayClientMessage(Component.literal("夜巡 / "+move.title+(sheathed ? "  [鞘]" : "  [刃]")),true);
        p.level().playSound(null,p.blockPosition(),sheathed ? net.minecraft.sounds.SoundEvents.ARMOR_EQUIP_IRON.value()
                : net.minecraft.sounds.SoundEvents.TRIDENT_THROW.value(),p.getSoundSource(),0.65F,1.1F+move.ordinal()*0.06F);
        if (move!=Move.SHEATHE && move!=Move.THUNDER && move!=Move.WAVE && move!=Move.FLURRY) strike(p,build,move,charge);
    }

    static int flurryCooldown(ItemStack sword){return 60-4*BladeTempering.rank(sword,5);}
    private static float cutWidth(Build build,int grip){return build.reach()?5.5f+grip*.25f:4f;}
    public static Vec3 cutSide(Vec3 axis){
        Vec3 side=axis.cross(new Vec3(0,1,0));
        return side.lengthSqr()<1e-6 ? new Vec3(1,0,0):side.normalize();
    }

    // Project the target box onto the moving blade's three axes, independent of player yaw.
    private record Slice(Vec3 eye,Vec3 axis,Vec3 side,Vec3 up,double length,double width){
        static Slice of(LivingEntity p,float width){
            var path=KatanaSkills.line(p);
            var axis=path.normalize();
            var side=cutSide(axis);
            return new Slice(p.getEyePosition(),axis,side,side.cross(axis),path.length(),width);
        }
        private static double extent(AABB box,Vec3 direction){
            return .5*(Math.abs(direction.x)*box.getXsize()+Math.abs(direction.y)*box.getYsize()+Math.abs(direction.z)*box.getZsize());
        }
        boolean hits(AABB box){
            Vec3 offset=box.getCenter().subtract(eye);
            double depth=offset.dot(axis);
            return depth>0 && depth-extent(box,axis)<=length
                    && Math.abs(offset.dot(side))<=width+extent(box,side)
                    && Math.abs(offset.dot(up)+.24)<=.52+extent(box,up);
        }
    }

    static void strike(LivingEntity p,Build build,Move move,int charge) {
        strike(p,build,move,charge,false);
    }

    private static void strike(LivingEntity p,Build build,Move move,int charge,boolean weak) {
        var level=p.level();
        Vec3 forward=Vec3.directionFromRotation(0,p.getYRot());
        Vec3 start=p.position();
        var sword=p.getMainHandItem();
        int edge=BladeTempering.rank(sword,1),grip=BladeTempering.rank(sword,2),saya=BladeTempering.rank(sword,3);
        double dash=0;
        if (move==Move.DASH && !p.isPassenger()) {
            // Sweep the full player box, including thin collision shapes, before moving.
            boolean gale=build.saya==Fitting.GALE;
            if (gale) p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED,50,1));
            for (int i=1;i<=(gale ? 28+4*saya:20);i++) {
                var box=p.getBoundingBox().move(forward.scale(i*0.25));
                if (!level.getWorldBorder().isWithinBounds(box) || !level.noCollision(p,box)) break;
                dash=i*0.25;
            }
        }
        if (move==Move.PURIFY) {
            p.clearFire();
            p.removeEffect(MobEffects.POISON);
            p.removeEffect(MobEffects.WITHER);
            p.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE,60+20*BladeTempering.rank(sword,4)));
        }
        double range=weak?2.8:(build.reach() ? 4.8+grip*.5:3.3)+switch(move) {
            case WIND -> 5; case BLAZE,FROST,BUTTERFLY -> 2; default -> 0;
        };
        float damage=build.slashBonus(sword)+switch(move) {
            case DRAW,THIRD -> 10;
            case DASH,FROST,BLAZE,WIND,BUTTERFLY,DRAIN,WARD,PURIFY -> 14;
            case BREAK -> 20;
            case CHARGE -> 10+charge*(.8F+.2F*saya);
            default -> 7;
        };
        if (move==Move.WARD) p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE,60+20*BladeTempering.rank(sword,4),0));
        int drained=0;
        var phase=!weak && build.phase() && p instanceof ServerPlayer user ? PhaseBlade.active(user):null;
        if (phase==Esper.School.SPACE) PhaseBlade.slash((ServerPlayer)p,grip);
        boolean assisted=false;
        Slice slice=move==Move.CHARGE ? Slice.of(p,cutWidth(build,grip)):null;
        var area=slice!=null ? new AABB(slice.eye,slice.eye.add(slice.axis.scale(slice.length))).inflate(slice.width+1)
                :p.getBoundingBox().expandTowards(forward.scale(dash)).inflate(range);
        for (LivingEntity t:level.getEntitiesOfClass(LivingEntity.class,area)) {
            if (!KatanaSkills.target(p,t)) continue;
            Vec3 delta=t.getBoundingBox().getCenter().subtract(p.getBoundingBox().getCenter());
            double along=delta.dot(forward);
            if (slice!=null) {
                if(!slice.hits(t.getBoundingBox()))continue;
            } else {
                if (delta.subtract(forward.scale(Math.clamp(along,0,dash))).length()>range) continue;
                if (move!=Move.BLAZE && move!=Move.BUTTERFLY && move!=Move.WARD && along<delta.horizontalDistance()*(move==Move.WIND ? 0.92 : 0.18)) continue;
            }
            if(weak){
                t.hurt(KatanaSkills.source(p),2);
                continue;
            }
            if (!Lingdie.hit(p,t,damage)) continue;
            if (p instanceof ServerPlayer user && !assisted) {
                PhaseCombat.onWeapon(user,t,false,move);
                PhaseBlade.strike(user,t,phase,grip);
                assisted=true;
            }
            if (move==Move.DRAIN && drained++<3) p.heal(2+BladeTempering.rank(sword,5));
            if (move==Move.WARD) t.knockback(1.7,-delta.x,-delta.z);
            if (build.fire()) t.igniteForSeconds((move==Move.BLAZE ? 7:2)+edge);
            else if (!build.spirit() && t.canFreeze()) {
                t.setTicksFrozen(Math.max(t.getTicksFrozen(),t.getTicksRequiredToFreeze()+20*edge+(move==Move.FROST ? 120:20)));
                t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,20*edge+(move==Move.FROST ? 65:20),move==Move.FROST ? 6:1));
            }
            if (move==Move.BREAK) t.knockback(2,-forward.x,-forward.z);
        }
        if (dash>0) {
            Vec3 destination=start.add(forward.scale(dash));
            if (p instanceof ServerPlayer player) player.connection.teleport(destination.x,destination.y,destination.z,p.getYRot(),p.getXRot());
            else p.teleportTo(destination.x,destination.y,destination.z);
        }
    }
}
