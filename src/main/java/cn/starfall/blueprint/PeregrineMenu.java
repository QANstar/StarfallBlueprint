package cn.starfall.blueprint;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

/** Each interaction refreshes from and commits to the live aircraft on the server thread. */
public final class PeregrineMenu extends AbstractContainerMenu {
    public static final int BATTERY_SLOT = 38;
    private final PeregrineEntity aircraft;
    private final Player owner;
    private final SimpleContainer ammunition=new SimpleContainer(2);
    public final ContainerData data;
    private boolean editing;
    public PeregrineMenu(int id,Inventory inv,RegistryFriendlyByteBuf buffer){this(id,inv,inv.player.level().getEntity(buffer.readVarInt()) instanceof PeregrineEntity f?f:null);}
    public PeregrineMenu(int id,Inventory inv,PeregrineEntity aircraft){
        super(Haijia.AIRCRAFT_MENU.get(),id);this.aircraft=aircraft;owner=inv.player;
        data=owner.level().isClientSide?new SimpleContainerData(6):new ContainerData(){
            public int getCount(){return 6;}public void set(int i,int value){}
            public int get(int i){if(aircraft==null)return 0;return switch(i){case 0->aircraft.energy()&65535;case 1->aircraft.energy()>>>16;case 2->Math.round(aircraft.health());case 3->aircraft.weapon();case 4->(int)(aircraft.getDeltaMovement().length()*200);case 5->(int)(aircraft.throttle()*100);default->0;};}
        };addDataSlots(data);refresh();
        for(int i=0;i<2;i++)addSlot(new Slot(ammunition,i,42+i*108,92){
            @Override public boolean mayPlace(ItemStack s){return PeregrineEntity.ammoType(s)>0&&ItemStack.isSameItemSameComponents(s,new ItemStack(s.getItem()));}
            @Override public boolean mayPickup(Player p){return stillValid(p);}
            @Override public int getMaxStackSize(){return 64;}
        });
        for(int row=0;row<3;row++)for(int col=0;col<9;col++)addSlot(new Slot(inv,9+row*9+col,34+col*18,156+row*18));
        for(int col=0;col<9;col++)addSlot(new Slot(inv,col,34+col*18,214));
        var cell = owner.level().isClientSide || aircraft==null ? new SimpleContainer(1) : aircraft.battery;
        addSlot(new Slot(cell,0,194,46){
            @Override public boolean mayPlace(ItemStack stack){return PowerCell.accepts(stack);}
            @Override public boolean mayPickup(Player p){return stillValid(p);}
            @Override public int getMaxStackSize(){return 1;}
        });
    }
    public static void open(Player p,PeregrineEntity f){if(p instanceof ServerPlayer server&&f.canAccessTerminal(p))server.openMenu(new SimpleMenuProvider((id,inv,user)->new PeregrineMenu(id,inv,f),Haijia.text("aircraft.title")),b->b.writeVarInt(f.getId()));}
    private void refresh(){if(!owner.level().isClientSide&&aircraft!=null)for(int i=0;i<2;i++)ammunition.setItem(i,aircraft.ammoCount(i+1)==0?ItemStack.EMPTY:Haijia.stack(PeregrineEntity.ammoKey(aircraft.ammoType(i+1)),aircraft.ammoCount(i+1)));}
    private void commit(){if(!owner.level().isClientSide&&stillValid(owner))for(int i=0;i<2;i++)aircraft.setAmmoSlot(i+1,ammunition.getItem(i));}
    @Override public boolean stillValid(Player p){return aircraft!=null&&aircraft.canAccessTerminal(p);}
    @Override public void broadcastChanges(){if(!editing)refresh();super.broadcastChanges();}
    @Override public void clicked(int slot,int button,ClickType type,Player p){
        if(!stillValid(p))return;refresh();editing=true;try{super.clicked(slot,button,type,p);commit();}finally{editing=false;}
    }
    @Override public ItemStack quickMoveStack(Player p,int index){
        if(!stillValid(p)||index<0||index>=slots.size())return ItemStack.EMPTY;
        boolean outer=!editing;if(outer)refresh();var slot=slots.get(index);if(!slot.hasItem())return ItemStack.EMPTY;
        var stack=slot.getItem();var original=stack.copy();
        if(index<2 || index==BATTERY_SLOT){if(!moveItemStackTo(stack,2,BATTERY_SLOT,true))return ItemStack.EMPTY;}
        else if(PowerCell.accepts(stack)){if(!moveItemStackTo(stack,BATTERY_SLOT,BATTERY_SLOT+1,false))return ItemStack.EMPTY;}
        else if(PeregrineEntity.ammoType(stack)==0||!moveItemStackTo(stack,0,2,false))return ItemStack.EMPTY;
        if(stack.isEmpty())slot.set(ItemStack.EMPTY);else slot.setChanged();slot.onTake(p,stack);if(outer)commit();return original;
    }
    @Override public boolean clickMenuButton(Player p,int action){if(!stillValid(p))return false;return action==3?aircraft.packFromTerminal(p):aircraft.terminalSelect(p,action);}
    public int energy(){return (data.get(0)&65535)|((data.get(1)&65535)<<16);}
}
