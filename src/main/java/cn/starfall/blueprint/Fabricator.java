package cn.starfall.blueprint;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.sounds.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.energy.IEnergyStorage;

/** One public escrow and energy budget per machine. The seven shells only route interactions. */
public final class Fabricator extends BlockEntity {
    public static final int CAPACITY=4_000_000, INPUT=32_768;
    public static final int IDLE=0, LOADING=1, STARVED=2, PRINTING=3, PAUSED=4, SIGNAL=5, DONE=6, RETURN=7;
    public static final String[] LABELS={"待命","等待材料","等待供电","激光成型","手动暂停","红石暂停","等待领取","等待退料"};
    private final List<ItemStack> escrow=new ArrayList<>();
    private final int[] counts=new int[9];
    private Fabrication plan;
    private int power, paid, status, rate, received;
    private long inputTick=Long.MIN_VALUE;
    private boolean paused;
    private int lastSignal;
    public long syncTime;
    Fabricator dismantled;

    public Fabricator(BlockPos pos,BlockState state){super(BestEngineering.FABRICATOR.get(),pos,state);}
    public Fabrication plan(){return plan;}
    public int power(){return power;}
    public int paid(){return paid;}
    public int rate(){return rate;}
    public int status(){return status;}
    public int count(int i){return counts[i];}
    public int signal(){return status==DONE?15:plan==null?0:1+(int)(13L*paid/plan.total());}
    public Fabricator root(){
        if(getBlockState().getValue(BestWorkbenchBlock.PART)==0)return this;
        return level==null?null:BestWorkbenchBlock.controller(level,worldPosition,getBlockState());
    }
    public IEnergyStorage port(Direction face){
        if(face==Direction.UP||face==getBlockState().getValue(BestWorkbenchBlock.FACING))return null;
        Fabricator f=root();return f==null?null:f.input;
    }
    private final IEnergyStorage input=new IEnergyStorage(){
        public int receiveEnergy(int max,boolean simulate){
            if(level==null || level.isClientSide || isRemoved() || max<=0)return 0;
            long now=level.getGameTime();
            int used=inputTick==now?received:0;
            int n=Math.min(max,Math.min(INPUT-used,CAPACITY-power));
            if(!simulate&&n>0){inputTick=now;received=used+n;power+=n;setChanged();}
            return n;
        }
        public int extractEnergy(int n,boolean simulate){return 0;}
        public int getEnergyStored(){return power;}
        public int getMaxEnergyStored(){return CAPACITY;}
        public boolean canReceive(){return !isRemoved();}
        public boolean canExtract(){return false;}
    };
    public boolean order(Fabrication next){
        if(next==null||status!=IDLE||!escrow.isEmpty())return false;
        plan=next;status=LOADING;refresh();return true;
    }
    public int deposit(ItemStack stack,int row){
        if(status!=LOADING||plan==null||stack.isEmpty())return 0;
        int i=0;
        for(var entry:plan.cost().entrySet()){
            int missing=entry.getValue()-counts[i];
            if((row<0||i==row)&&missing>0&&plan.accepts(entry.getKey(),stack)){
                int n=Math.min(stack.getCount(),missing);
                escrow.add(stack.split(n));counts[i]+=n;
                if(complete())status=STARVED;
                refresh();return n;
            }
            i++;
        }
        return 0;
    }
    private boolean complete(){
        int i=0;
        for(int required:plan.cost().values())if(counts[i++]!=required)return false;
        return true;
    }
    public boolean pause(boolean stop){
        if(status<STARVED||status> SIGNAL||paused==stop)return false;
        paused=stop;rate=0;status=stop?PAUSED:STARVED;refresh();return true;
    }
    public boolean cancel(){
        if(status==IDLE||status>=DONE)return false;
        plan=null;paid=rate=0;paused=false;Arrays.fill(counts,0);
        status=escrow.isEmpty()?IDLE:RETURN;refresh();return true;
    }
    public boolean take(Player player){
        if(status!=DONE&&status!=RETURN)return false;
        boolean changed=false;
        for(var it=escrow.iterator();it.hasNext();){
            ItemStack stack=it.next();int before=stack.getCount();
            // Inventory.add can void excess in creative. Insert only into real space.
            for(int pass=0;pass<2&&!stack.isEmpty();pass++)for(int i=0;i<36&&!stack.isEmpty();i++){
                var inv=player.getInventory();var dest=inv.getItem(i);
                if(pass==0&&!dest.isEmpty()&&ItemStack.isSameItemSameComponents(dest,stack)){
                    int n=Math.min(stack.getCount(),dest.getMaxStackSize()-dest.getCount());
                    if(n>0){dest.grow(n);stack.shrink(n);}
                }else if(pass==1&&dest.isEmpty())inv.setItem(i,stack.split(stack.getCount()));
            }
            changed|=stack.getCount()!=before;
            if(stack.isEmpty())it.remove();
        }
        if(escrow.isEmpty()){plan=null;status=IDLE;paid=0;Arrays.fill(counts,0);}
        if(changed){player.getInventory().setChanged();refresh();}
        return changed;
    }
    public void tick(){
        if(status<STARVED||status>SIGNAL||paused||plan==null)return;
        int old=status;
        boolean stop=false;
        for(int i=0;i<8;i++){
            var pos=BestWorkbenchBlock.partPos(worldPosition,getBlockState(),i);
            if(!level.hasChunkAt(pos)||level.getBlockState(pos)!=getBlockState().setValue(BestWorkbenchBlock.PART,i)) {stop=true;break;}
            if(level.hasNeighborSignal(pos))stop=true;
        }
        rate=stop?0:Math.min(Math.min(power,plan.watts()),plan.total()-paid);
        status=stop?SIGNAL:rate==0?STARVED:PRINTING;
        if(rate>0){
            power-=rate;paid+=rate;setChanged();
            if(paid==plan.total()){
                escrow.clear();escrow.add(plan.product());status=DONE;rate=0;
                level.playSound(null,worldPosition,SoundEvents.BEACON_ACTIVATE,SoundSource.BLOCKS,.45f,1.5f);
            }else if(level.getGameTime()%40==0)level.playSound(null,worldPosition,SoundEvents.BEACON_AMBIENT,SoundSource.BLOCKS,.22f,1.6f);
        }
        if(status!=old||rate>0&&level.getGameTime()%5==0)refresh();
    }
    private void refresh(){
        setChanged();
        if(level==null||level.isClientSide)return;
        level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),2);
        if(lastSignal!=signal()){
            lastSignal=signal();
            for(int i=0;i<8;i++)level.updateNeighbourForOutputSignal(BestWorkbenchBlock.partPos(worldPosition,getBlockState(),i),getBlockState().getBlock());
        }
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries){
        var t=new CompoundTag();if(plan!=null)t.putString("Product",plan.output());
        t.putInt("Paid",paid);t.putInt("Status",status);t.putInt("Rate",rate);return t;
    }
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket(){return ClientboundBlockEntityDataPacket.create(this);}
    @Override protected void saveAdditional(CompoundTag t,HolderLookup.Provider registries){
        super.saveAdditional(t,registries);t.merge(getUpdateTag(registries));t.putInt("Power",power);
        var list=new ListTag();for(var s:escrow)if(!s.isEmpty())list.add(s.save(registries));t.put("Escrow",list);
    }
    @Override protected void loadAdditional(CompoundTag t,HolderLookup.Provider registries){
        super.loadAdditional(t,registries);
        plan=Fabrication.ALL.values().stream().filter(p->p.output().equals(t.getString("Product"))).findFirst().orElse(null);
        paid=plan==null?0:Math.clamp(t.getInt("Paid"),0,plan.total());
        status=Math.clamp(t.getInt("Status"),IDLE,RETURN);rate=t.getInt("Rate");paused=status==PAUSED;
        syncTime=level==null?0:level.getGameTime();
        if(!t.contains("Escrow"))return;
        power=Math.clamp(t.getInt("Power"),0,CAPACITY);escrow.clear();Arrays.fill(counts,0);
        for(var tag:t.getList("Escrow",Tag.TAG_COMPOUND))ItemStack.parse(registries,tag).ifPresent(escrow::add);
        if(plan==null){status=escrow.isEmpty()?IDLE:RETURN;return;}
        if(status==DONE)return;
        int i=0;
        for(String key:plan.cost().keySet()){
            for(var stack:escrow)if(plan.accepts(key,stack))counts[i]+=stack.getCount();
            i++;
        }
        if(!complete()){status=LOADING;paused=false;rate=0;}
    }
}
