package cn.starfall.blueprint;

import java.util.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ItemContainerContents;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import static cn.starfall.blueprint.StarfallBlueprint.ITEMS;

public final class PhaseBlade {
    public static final DeferredItem<Item> GRIP=ITEMS.registerSimpleItem("phase_grip");
    public static final DeferredItem<Item> CASE=ITEMS.registerItem("phase_case",Case::new);
    private static final List<DeferredItem<Item>> CHIPS=Arrays.stream(Esper.School.values())
            .map(s->ITEMS.registerSimpleItem("phase_chip_"+s.name().toLowerCase(Locale.ROOT))).toList();
    public static ItemStack chip(int id) { return CHIPS.get(id).toStack(); }
    private static int index(ItemStack stack) {
        for (int i=0;i<CHIPS.size();i++) if (stack.is(CHIPS.get(i).get())) return i;
        return -1;
    }
    static void tab(CreativeModeTab.Output out) {
        out.accept(GRIP.get()); out.accept(CASE.get());
        CHIPS.forEach(item->out.accept(item.get()));
    }
    private static List<ItemStack> contents(ItemStack box) {
        return box.getOrDefault(DataComponents.CONTAINER,ItemContainerContents.EMPTY).stream().filter(s->index(s)>=0).toList();
    }
    private static final class Case extends Item {
        Case(Properties p) { super(p.stacksTo(1)); }
        @Override public boolean overrideOtherStackedOnMe(ItemStack box,ItemStack carried,Slot slot,
                ClickAction action,Player player,SlotAccess cursor) {
            if (action!=ClickAction.SECONDARY || !slot.allowModification(player)) return false;
            var list=new ArrayList<>(contents(box));
            if (carried.isEmpty()) {
                if (list.isEmpty() || !cursor.set(list.removeLast())) return false;
            } else {
                if (index(carried)<0 || list.size()>=CHIPS.size() || list.stream().anyMatch(s->s.is(carried.getItem()))) return false;
                list.add(carried.split(1));
            }
            box.set(DataComponents.CONTAINER,ItemContainerContents.fromItems(list));
            slot.setChanged();
            return true;
        }
        @Override public void appendHoverText(ItemStack s,TooltipContext context,List<Component> lines,TooltipFlag flag) {
            lines.add(Esper.label("case_hint"));
            contents(s).forEach(item->lines.add(item.getHoverName()));
        }
    }
    public static List<Integer> order(Player p) {
        var result=new LinkedHashSet<Integer>();
        for (var stack:p.getInventory().items) {
            if (stack.isEmpty()) continue;
            if (stack.is(CASE.get())) for (var chip:contents(stack)) result.add(index(chip));
            else if (index(stack)>=0) result.add(index(stack));
        }
        return List.copyOf(result);
    }
    public static boolean equipped(Player player) {
        var s=player.getMainHandItem();
        return s.is(NightKatana.SWORD.get()) && NightKatana.Build.read(s).phase();
    }
    public static int loaded(ItemStack s) {
        int id=CatalogueEquipment.getData(s).getInt("PhaseChip")-1;
        return id>=0 && id<CHIPS.size()?id:-1;
    }
    public static long ready(ItemStack s) { return CatalogueEquipment.getData(s).getLong("PhaseReady"); }
    public record Load(int id) implements CustomPacketPayload {
        static final Type<Load> TYPE=new Type<>(StarfallBlueprint.id("phase_load"));
        static final StreamCodec<RegistryFriendlyByteBuf,Load> CODEC=StreamCodec.of(
                (buf,msg)->buf.writeByte(msg.id),buf->new Load(buf.readByte()));
        public Type<Load> type() { return TYPE; }
    }
    static void register(IEventBus bus) {
        bus.addListener((RegisterPayloadHandlersEvent event)->event.registrar("1").playToServer(Load.TYPE,Load.CODEC,
                (msg,ctx)->ctx.enqueueWork(()->{
                    if (ctx.player() instanceof ServerPlayer p) load(p,msg.id);
                })));
    }
    static boolean load(ServerPlayer p,int id) {
        if (!equipped(p) || !Esper.canCast(p)) return false;
        var sword=p.getMainHandItem();
        var list=order(p);
        long now=p.level().getGameTime();
        if (list.isEmpty() || now<ready(sword)) return false;
        if (id==-1) id=list.get((list.indexOf(loaded(sword))+1)%list.size());
        if (!list.contains(id)) return false;
        var tag=CatalogueEquipment.getData(sword);
        tag.putInt("PhaseChip",id+1);
        tag.putLong("PhaseReady",now+12);
        CatalogueEquipment.setData(sword,tag);
        p.displayClientMessage(chip(id).getHoverName(),true);
        EsperEffects.sound(p.serverLevel(),p.position(),SoundEvents.CROSSBOW_LOADING_END.value(),1.4f);
        return true;
    }
    static Esper.School active(ServerPlayer p) {
        int id=loaded(p.getMainHandItem());
        return id<0 || ready(p.getMainHandItem())>p.level().getGameTime() || !order(p).contains(id)
                ? null:Esper.School.values()[id];
    }
    static void slash(ServerPlayer p,int rank) {
        var hit=EsperEffects.target(p,EsperEffects.trace(p,22),e->PhaseCombat.valid(p,e));
        if (hit instanceof LivingEntity target && p.distanceToSqr(target)>16) {
            EsperNetworking.fracture(p.serverLevel(),EsperNetworking.Pattern.TARGET_SLASH,target.getEyePosition(),
                    p.getLookAngle(),2,10);
            PhaseCombat.hit(p,target,10+rank);
        }
    }
    static void strike(ServerPlayer p,LivingEntity target,Esper.School mode,int rank) {
        if (mode==null || !PhaseCombat.valid(p,target)) return;
        switch (mode) {
            case SPACE -> { }
            case ELECTRIC -> {
                EsperElectric.bolt(p.serverLevel(),p.getEyePosition(),target.getEyePosition());
                PhaseCombat.hit(p,target,4+rank);
                var previous=target.getEyePosition();
                for (var other:PhaseCombat.near(p,target.position(),7+rank*.6)) {
                    if (other==target || !(other instanceof net.minecraft.world.entity.monster.Enemy)) continue;
                    EsperElectric.bolt(p.serverLevel(),previous,other.getEyePosition());
                    EsperElectric.flash(p.serverLevel(),other.getEyePosition());
                    PhaseCombat.hit(p,other,5+rank);
                    previous=other.getEyePosition();
                }
            }
            case THERMAL -> {
                boolean fire=PhaseCombat.mark(target,p.level().getGameTime())<0;
                PhaseCombat.line(p.serverLevel(),p.getEyePosition(),target.getEyePosition(),fire?ParticleTypes.FLAME:ParticleTypes.SNOWFLAKE);
                PhaseCombat.thermal(p,target,fire,4+rank,false);
            }
            case QUANTUM -> {
                var axis=p.getLookAngle().cross(new net.minecraft.world.phys.Vec3(0,1,0)).normalize().scale(2);
                for (int i=0;i<2;i++) {
                    var at=target.position().add(axis.scale(i==0?1:-1));
                    if (!EsperEffects.safe(p.serverLevel(),p,at,false)) at=p.position();
                    PhaseEcho.spawn(p,at,16,true).order(p,target,.6f+rank*.15f,2+i*4);
                }
            }
        }
    }
}
