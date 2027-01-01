package cn.starfall.blueprint;

import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.*;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.*;
import static cn.starfall.blueprint.StarfallBlueprint.ITEMS;
import static net.minecraft.world.item.ArmorItem.Type.*;

public final class PhaseGear {
    public static final DeferredHolder<EntityType<?>,EntityType<FrostTitan>> TITAN=Esper.PROJECTILES.register("frost_titan",()->
            EntityType.Builder.of(FrostTitan::new,MobCategory.MISC).sized(1.45f,3.35f).noSave().noSummon()
                    .clientTrackingRange(9).updateInterval(2).build("starfall_blueprint:frost_titan"));
    public static final DeferredHolder<EntityType<?>,EntityType<PhaseEcho>> ECHO = Esper.PROJECTILES.register("phase_echo",()->
            EntityType.Builder.of(PhaseEcho::new,MobCategory.MISC).sized(.6f,1.8f).noSave().noSummon()
                    .clientTrackingRange(8).updateInterval(1).build("starfall_blueprint:phase_echo"));
    public static final DeferredHolder<EntityType<?>,EntityType<RunawayEsper>> BOSS = Esper.PROJECTILES.register("runaway_esper",()->
            EntityType.Builder.of(RunawayEsper::new,MobCategory.MONSTER).sized(.64f,1.96f).clientTrackingRange(10)
                    .build("starfall_blueprint:runaway_esper"));
    private static final DeferredRegister<ArmorMaterial> MATERIALS=DeferredRegister.create(Registries.ARMOR_MATERIAL,StarfallBlueprint.ID);
    private static final DeferredHolder<ArmorMaterial,ArmorMaterial> WEAVE=MATERIALS.register("phase_weave",()->
            new ArmorMaterial(Map.of(HELMET,2,CHESTPLATE,6,LEGGINGS,5,BOOTS,2,BODY,4),18,
                    SoundEvents.ARMOR_EQUIP_DIAMOND,()->Ingredient.of(Items.AMETHYST_SHARD),
                    List.of(new ArmorMaterial.Layer(StarfallBlueprint.id("phase_weave"))),2,.05f));
    static final DeferredItem<Item> CORE=ITEMS.registerSimpleItem("phase_core");
    static final DeferredItem<Item> EGG=ITEMS.registerItem("runaway_esper_spawn_egg",
            p->new net.neoforged.neoforge.common.DeferredSpawnEggItem(BOSS,0x242336,0x68ffe9,p));
    public static Item[] armorItems(){return SUIT.stream().map(DeferredItem::get).toArray(Item[]::new);}
    static final DeferredItem<Item> SHARD=ITEMS.registerItem("phase_shard",Shard::new);
    static final DeferredItem<Item> BEACON=ITEMS.registerItem("phase_beacon",Beacon::new);
    static final List<DeferredItem<Suit>> SUIT=List.of(
            ITEMS.registerItem("phase_helmet",p->new Suit(HELMET,p)),
            ITEMS.registerItem("phase_chest",p->new Suit(CHESTPLATE,p)),
            ITEMS.registerItem("phase_legs",p->new Suit(LEGGINGS,p)),
            ITEMS.registerItem("phase_boots",p->new Suit(BOOTS,p)));
    static void register(IEventBus bus) {
        MATERIALS.register(bus);
        PhaseBlade.register(bus);
        bus.addListener((EntityAttributeCreationEvent e)->{
            e.put(ECHO.get(), Mob.createMobAttributes().build());
            e.put(TITAN.get(), FrostTitan.attributes().build());
            e.put(BOSS.get(), RunawayEsper.attributes().build());
        });
        bus.addListener((RegisterCapabilitiesEvent e)->{
            for (var item:SUIT) e.registerItem(Capabilities.EnergyStorage.ITEM,(s,c)->battery(s),item.get());
        });
    }
    static void tab(CreativeModeTab.Output out) {
        out.accept(BEACON.get()); out.accept(CORE.get()); out.accept(SHARD.get());
        out.accept(EGG.get());
        SUIT.forEach(i->out.accept(i.get()));
        PhaseBlade.tab(out);
    }
    static final class Beacon extends Item {
        Beacon(Properties props) { super(props); }
        @Override public InteractionResult useOn(net.minecraft.world.item.context.UseOnContext ctx) {
            var pos=ctx.getClickedPos().relative(ctx.getClickedFace());
            var level=ctx.getLevel();
            if (level.isClientSide) return InteractionResult.SUCCESS;
            if (!(ctx.getPlayer() instanceof ServerPlayer p) || p.isSpectator() || !level.mayInteract(p,pos)
                    || level.getDifficulty()==Difficulty.PEACEFUL || !level.getEntitiesOfClass(RunawayEsper.class,
                    new net.minecraft.world.phys.AABB(pos).inflate(64)).isEmpty()) return InteractionResult.FAIL;
            var boss=BOSS.get().create(level);
            var at=net.minecraft.world.phys.Vec3.atBottomCenterOf(pos);
            if (!EsperEffects.safe(p.serverLevel(),boss,at,true)) return InteractionResult.FAIL;
            boss.moveTo(at.x,at.y,at.z,0,0);
            if (!level.addFreshEntity(boss)) return InteractionResult.FAIL;
            ctx.getItemInHand().consume(1,p);
            return InteractionResult.CONSUME;
        }
    }
    static final class Shard extends Item {
        Shard(Properties props) { super(props); }
        @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand) {
            var stack=player.getItemInHand(hand);
            var suit=player.getOffhandItem();
            if (hand!=InteractionHand.MAIN_HAND || !(suit.getItem() instanceof Suit)) return InteractionResultHolder.pass(stack);
            int n=rank(suit);
            if (n>=3 || (stack.getCount()<=n && !player.isCreative())) return InteractionResultHolder.fail(stack);
            if (!level.isClientSide) {
                var tag=CatalogueEquipment.getData(suit);
                tag.putInt("Resonance",n+1);
                CatalogueEquipment.setData(suit,tag);
                stack.consume(n+1,player);
                player.displayClientMessage(Esper.label("calibrated",n+1),true);
            }
            return InteractionResultHolder.sidedSuccess(stack,level.isClientSide);
        }
    }
    static int rank(ItemStack s) { return Math.clamp(CatalogueEquipment.getData(s).getInt("Resonance"),0,3); }
    static final class Suit extends ArmorItem {
        Suit(Type t,Properties p) { super(WEAVE,t,p.stacksTo(1)); }
        @Override public boolean isBarVisible(ItemStack s) { return true; }
        @Override public int getBarWidth(ItemStack s) { return Math.round(13f*energy(s)/capacity(s)); }
        @Override public int getBarColor(ItemStack s) { return 0x56ecdd; }
        @Override public void appendHoverText(ItemStack s,TooltipContext context,List<Component> lines,TooltipFlag flag) {
            super.appendHoverText(s,context,lines,flag);
            lines.add(Component.literal(energy(s)+" / "+capacity(s)+" FE").withColor(0x56ecdd));
            lines.add(Esper.label("resonance",rank(s)));
            int scale=2+rank(s);
            lines.add(Esper.label("armor."+getEquipmentSlot().getName(),scale*multiplier(getEquipmentSlot())));
        }
    }
    private static int multiplier(EquipmentSlot slot) {
        return switch(slot) { case HEAD -> 18; case CHEST -> 2; case LEGS -> 6; default -> 8; };
    }
    private static int capacity(ItemStack s) { return 40000+20000*rank(s); }
    static int energy(ItemStack s) { return Math.clamp(CatalogueEquipment.getData(s).getInt("SuitFE"),0,capacity(s)); }
    static void setEnergy(ItemStack s,int value) {
        var tag=CatalogueEquipment.getData(s);
        tag.putInt("SuitFE",value);
        CatalogueEquipment.setData(s,tag);
    }
    static IEnergyStorage battery(ItemStack s) {
        return new IEnergyStorage() {
            public int receiveEnergy(int n,boolean simulate) {
                int before=energy(s), accepted=Math.clamp(n,0,Math.min(4000,capacity(s)-before));
                if (!simulate && accepted>0) setEnergy(s,before+accepted);
                return accepted;
            }
            public int extractEnergy(int n,boolean simulate) { return 0; }
            public boolean canExtract() { return false; }
            public boolean canReceive() { return true; }
            public int getEnergyStored() { return energy(s); }
            public int getMaxEnergyStored() { return capacity(s); }
        };
    }
    static void refresh(ServerPlayer p,CompoundTag d) {
        d.remove("PhaseSaving");
        d.remove("PhaseDamage");
        for (var s:p.getArmorSlots()) {
            if (!(s.getItem() instanceof Suit suit) || energy(s)<40) continue;
            var slot=suit.getEquipmentSlot();
            int value=(2+rank(s))*multiplier(slot);
            switch (slot) {
                case HEAD -> d.putInt("Max",d.getInt("Max")+value);
                case CHEST -> d.putInt("Regen",d.getInt("Regen")+value);
                case LEGS -> d.putInt("PhaseSaving",value);
                case FEET -> d.putInt("PhaseDamage",value);
            }
        }
    }
    static void drain(ServerPlayer p) {
        for (var s:p.getArmorSlots()) if (s.getItem() instanceof Suit && energy(s)>=40) setEnergy(s,energy(s)-40);
    }
    static int cost(CompoundTag d,int base) {
        return (base*(100-d.getInt("PhaseSaving"))+99)/100;
    }
    static float damage(Entity source,float base) {
        if (!(source instanceof ServerPlayer p) || !p.getPersistentData().contains(Esper.DATA)) return base;
        return base*(1+Esper.data(p).getInt("PhaseDamage")*.01f);
    }
}
