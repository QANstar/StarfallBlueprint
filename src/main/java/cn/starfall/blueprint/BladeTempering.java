package cn.starfall.blueprint;

import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.neoforged.neoforge.registries.DeferredHolder;

/** Loose parts and installed parts share one rank per socket. */
public final class BladeTempering {
    public static final int MAX=5;
    public static final DeferredHolder<MenuType<?>,MenuType<Menu>> MENU=StarfallBlueprint.MENUS.register("blade_tempering",
            ()->new MenuType<>((id,inv)->new Menu(id,inv,null),FeatureFlags.DEFAULT_FLAGS));
    static void initialize() {}

    public static int slot(ItemStack part) {
        if(part.isEmpty())return 0;
        if(part.is(NightKatana.SPIRIT.get()))return 1;
        if(part.is(NightKatana.LOOT.get()) || part.is(PhaseBlade.GRIP.get()))return 2;
        if(part.is(NightKatana.FIRE.get()) || part.is(NightKatana.ICE.get()))return 1;
        if(part.is(NightKatana.HEAVY.get()) || part.is(NightKatana.LONG.get()))return 2;
        return NightKatana.Fitting.of(part).slot;
    }
    public static int rank(ItemStack item,int slot) {
        if(item.isEmpty() || slot<1 || slot>5)return 0;
        return Math.clamp(CatalogueEquipment.getData(item).getInt("Temper"+slot),0,MAX);
    }
    static void set(ItemStack item,int slot,int rank) {
        var data=CatalogueEquipment.getData(item);
        if(rank==0)data.remove("Temper"+slot);
        else data.putInt("Temper"+slot,rank);
        CatalogueEquipment.setData(item,data);
    }
    public static ItemStack component(ItemStack item,int index) {
        if(index<1 || index>5)return ItemStack.EMPTY;
        if(!item.is(NightKatana.SWORD.get()))return slot(item)==index ? item:ItemStack.EMPTY;
        var part=NightKatana.Build.read(item).component(index);
        if(part.is(NightKatana.SPIRIT.get())){
            var data=CatalogueEquipment.getData(part);
            NightKatana.Build.read(item).look().write(data);
            CatalogueEquipment.setData(part,data);
        }
        int value=rank(item,index);
        if(!part.isEmpty() && value>0)set(part,index,value);
        return part;
    }
    public static String effect(ItemStack part,int n) {
        if(part.is(NightKatana.SPIRIT.get()))return "斩击 +"+n+"  /  摄魂 +"+n+" 秒";
        if(part.is(NightKatana.LOOT.get()))return "额外抢夺 +"+n;
        if(part.is(PhaseBlade.GRIP.get()))return "模组伤害 +"+n;
        if(part.is(NightKatana.FIRE.get()))return "斩击 +"+n+"  /  燃烧 +"+n+" 秒";
        if(part.is(NightKatana.ICE.get()))return "斩击 +"+n+"  /  冻结 +"+n+" 秒";
        if(part.is(NightKatana.HEAVY.get()))return "斩击伤害 +"+2*n;
        if(part.is(NightKatana.LONG.get()))return "斩击半径 +"+n*.5+" 格";
        return switch(NightKatana.Fitting.of(part)){
            case GALE -> "瞬步距离 +"+n+" 格";
            case FOCUS -> "满蓄伤害 +"+6*n;
            case STORM -> "落雷伤害 +"+4*n;
            case IRON -> "抗性持续 +"+n+" 秒";
            case PURE -> "抗火持续 +"+n+" 秒";
            case MOON -> "剑气伤害 +"+4*n;
            case LIFE -> "每次汲取 +"+n+" 生命";
            case WITHER -> "每斩 +"+n+"  /  冷却 -"+n*200+" ms";
            default -> "";
        };
    }
    public static ItemStack metal(int next) {
        return switch(next) {
            case 1 -> new ItemStack(Items.IRON_INGOT,4);
            case 2 -> new ItemStack(Items.GOLD_INGOT,4);
            case 3 -> new ItemStack(Items.AMETHYST_SHARD,8);
            case 4 -> new ItemStack(Items.DIAMOND,3);
            case 5 -> CatalogueContent.stack("laminar_alloy",2);
            default -> ItemStack.EMPTY;
        };
    }
    public static ItemStack catalyst(int slot,int next) {
        return new ItemStack(switch(slot) {
            case 1 -> Items.FLINT;
            case 2 -> Items.COPPER_INGOT;
            case 3 -> Items.LEATHER;
            case 4 -> Items.REDSTONE;
            default -> Items.LAPIS_LAZULI;
        },next*2);
    }
    private static int count(Inventory inv,ItemStack cost) {
        int count=0;
        for(var item:inv.items)if(item.is(cost.getItem()))count+=item.getCount();
        return count;
    }
    private static void spend(Inventory inv,ItemStack cost) {
        int left=cost.getCount();
        for(int i=0;i<inv.items.size() && left>0;i++)
            if(inv.getItem(i).is(cost.getItem()))left-=inv.removeItem(i,left).getCount();
    }
    public static final class Menu extends AbstractContainerMenu {
        private final BladeBench.Rack rack;
        private final DataSlot power;
        public int energy(){return power.get();}
        private final Inventory inventory;
        Menu(int id,Inventory inv,BladeBench.Rack rack){
            super(MENU.get(),id);
            this.rack=rack;
            power=addDataSlot(rack==null ? DataSlot.standalone():rack.meter());
            this.inventory=inv;
            addSlot(new Slot(rack==null ? new SimpleContainer(1):rack.display,0,14,32){
                @Override public int getMaxStackSize(){return 1;}
                @Override public boolean mayPlace(ItemStack item){return item.is(NightKatana.SWORD.get()) || slot(item)>0;}
            });
            for(int i=0;i<36;i++)addSlot(new Slot(inv,(i+9)%36,12+i%9*18,150+i/9*18+(i>=27?4:0)));
        }
        public ItemStack input(){return getSlot(0).getItem();}
        public int owned(ItemStack cost){return count(inventory,cost);}
        public boolean ready(int index){
            var part=component(input(),index);
            int next=rank(part,index)+1;
            if(part.isEmpty() || next>MAX || input().getCount()!=1 || energy()<BladeBench.COST)return false;
            var a=metal(next);
            var b=catalyst(index,next);
            return owned(a)>=a.getCount() && owned(b)>=b.getCount();
        }
        public int action(int index){
            var part=component(input(),index);
            return 100+Item.getId(part.getItem())*100+index*10+rank(part,index);
        }
        @Override public boolean clickMenuButton(Player p,int button){
            int index=button/10%10;
            if(p.level().isClientSide || p!=inventory.player || !stillValid(p) || !getCarried().isEmpty()
                    || !ready(index) || button!=action(index) || rack==null || !rack.operate())return false;
            int next=rank(input(),index)+1;
            var result=input().copy();
            set(result,index,next);
            spend(inventory,metal(next));
            spend(inventory,catalyst(index,next));
            getSlot(0).set(result);
            var state=rack.getBlockState();
            var impact=rack.getBlockPos().getCenter().add(0,.72,0);
            if(state.getValue(BladeBench.SIDE)==net.minecraft.world.level.block.state.properties.ChestType.LEFT)
                impact=impact.relative(state.getValue(BladeBench.FACING).getCounterClockWise(),.5);
            ((net.minecraft.server.level.ServerLevel)p.level()).sendParticles(net.minecraft.core.particles.ParticleTypes.LAVA,
                    impact.x,impact.y,impact.z,7,.18,.07,.18,.08);
            p.level().playSound(null,rack.getBlockPos(),net.minecraft.sounds.SoundEvents.ANVIL_USE,
                    net.minecraft.sounds.SoundSource.BLOCKS,.5f,1.1f+next*.06f);
            broadcastChanges();
            return true;
        }
        @Override public boolean stillValid(Player p){return rack==null || rack.valid(p,BladeBench.TEMPER.get());}
        @Override public ItemStack quickMoveStack(Player p,int index){
            var slot=getSlot(index);
            var item=slot.getItem();
            var copy=item.copy();
            if(item.isEmpty() || !(index==0?moveItemStackTo(item,1,37,true):moveItemStackTo(item,0,1,false)))return ItemStack.EMPTY;
            if(item.isEmpty())slot.setByPlayer(ItemStack.EMPTY);else slot.setChanged();
            slot.onTake(p,item);
            return copy;
        }
    }
}
