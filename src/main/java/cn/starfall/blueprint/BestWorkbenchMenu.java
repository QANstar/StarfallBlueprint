package cn.starfall.blueprint;

import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

/** A view of a shared order. Only the server owns the machine and takes materials. */
public final class BestWorkbenchMenu extends AbstractContainerMenu {
    public static final int ALL=60, PAUSE=61, RESUME=62, CANCEL=63, TAKE=64, HAND=65, ROW=70;
    public static final int INV_X=80, INV_Y=151;
    private final ContainerLevelAccess access;
    private final Fabricator station;
    private final Inventory inventory;
    private final int[] data=new int[16];
    public BestWorkbenchMenu(int id,Inventory inventory){this(id,inventory,ContainerLevelAccess.NULL);}
    public BestWorkbenchMenu(int id,Inventory inventory,ContainerLevelAccess access){
        super(BestEngineering.MENU.get(),id);
        this.access=access;this.inventory=inventory;
        station=access.evaluate((l,p)->l.getBlockEntity(p) instanceof Fabricator f?f.root():null,null);
        for(int i=0;i<36;i++)addSlot(new Slot(inventory,(i+9)%36,INV_X+i%9*18,INV_Y+i/9*18+(i>=27?4:0)));
        for(int i=0;i<data.length;i++){
            final int index=i;
            addDataSlot(new DataSlot(){
                public int get(){return read(index);}
                public void set(int value){data[index]=value&65535;}
            });
        }
    }
    private int read(int index){
        if(station==null)return data[index];
        return switch(index){
            case 0 -> station.plan()==null?0:station.plan().action();
            case 1 -> station.status();
            case 2 -> station.power()&65535;
            case 3 -> station.power()>>>16;
            case 4 -> station.paid()&65535;
            case 5 -> station.paid()>>>16;
            case 6 -> station.rate();
            default -> station.count(index-7);
        };
    }
    public int action(){return read(0);}
    public int status(){return read(1);}
    public int power(){return read(2)|(read(3)<<16);}
    public int paid(){return read(4)|(read(5)<<16);}
    public int rate(){return read(6);}
    public int count(int i){return read(7+i);}
    public BestEngineering.Preview preview(int action){return BestEngineering.preview(inventory.player,action);}
    @Override public boolean stillValid(Player p){
        return p==inventory.player && access.evaluate((level,pos)->station!=null&&!station.isRemoved()
                &&level.getBlockEntity(pos)==station&&p.level()==level&&p.distanceToSqr(pos.getCenter())<=64,true);
    }
    private boolean submit(int row){
        boolean changed=false;
        for(int i=0;i<36;i++)changed|=station.deposit(inventory.getItem(i),row)>0;
        if(changed)inventory.setChanged();return changed;
    }
    @Override public boolean clickMenuButton(Player p,int id){
        if(p.level().isClientSide||station==null||!stillValid(p)||!p.isAlive()||p.isSpectator())return false;
        boolean success=switch(id){
            case ALL -> submit(-1);
            case PAUSE,RESUME -> station.pause(id==PAUSE);
            case CANCEL -> station.cancel();
            case TAKE -> station.take(p);
            case HAND -> station.deposit(getCarried(),-1)>0;
            case 29 -> p instanceof net.minecraft.server.level.ServerPlayer server && p.containerMenu==this
                    && BestMechEntity.serviceAtWorkbench(server,station.getBlockPos());
            case 4,7,15,16,30,31 -> BestEngineering.perform(p,id);
            default -> {
                if(id>=ROW&&id<ROW+9)yield submit(id-ROW);
                if(id>=100&&BestMechAssembly.handles(id))yield BestMechAssembly.perform(p,id);
                yield station.order(Fabrication.ALL.get(id));
            }
        };
        broadcastChanges();return success;
    }
    @Override public ItemStack quickMoveStack(Player p,int i){
        if(i<0||i>=36||station==null||p.level().isClientSide||!stillValid(p)||p.isSpectator())return ItemStack.EMPTY;
        var slot=slots.get(i);var s=slot.getItem();var original=s.copy();
        if(station.deposit(s,-1)==0)return ItemStack.EMPTY;
        if(s.isEmpty())slot.set(ItemStack.EMPTY);else slot.setChanged();
        return original;
    }
}
