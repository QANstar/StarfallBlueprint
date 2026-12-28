package cn.starfall.blueprint;

import java.util.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

final class FusionController extends BlockEntity implements IEnergyStorage {
    static final int RATE=1<<20, BOOST_RATE=RATE*2, CAPACITY=1<<26, RUNNING=61;
    private static final Map<Level,Map<BlockPos,BlockPos>> claims=new WeakHashMap<>();
    private final Map<BlockPos,FusionPlant.Part> cells=new LinkedHashMap<>();
    private final List<BlockPos> ports=new ArrayList<>(2);
    private BlockPos low, high, center;
    private boolean claimed,dirty=true;
    private int stage,energy,exported,generated;
    private static final int PER_STONE=20*RATE, PER_MB=RATE/64, BOOST_PER_MB=BOOST_RATE/64;
    static final long PER_FUEL_CELL=2400L*BOOST_RATE;
    private int stoneCredit, waterCredit;
    private long fuelCellCredit;
    static boolean isFuelCell(ItemStack stack){
        return stack.is(CatalogueContent.item(BestMechPowerSystems.FUEL));
    }
    static boolean isStone(ItemStack stack){
        return stack.is(ItemTags.STONE_CRAFTING_MATERIALS) || stack.getItem() instanceof net.minecraft.world.item.BlockItem item
            && item.getBlock().defaultBlockState().is(net.minecraft.tags.BlockTags.BASE_STONE_OVERWORLD);
    }
    final ItemStackHandler fuel=new ItemStackHandler(1){
        @Override public boolean isItemValid(int slot,ItemStack stack){
            return isStone(stack) || isFuelCell(stack);
        }
        @Override protected void onContentsChanged(int slot){setChanged();}
    };
    final FluidTank water=new FluidTank(16000,s->s.is(Fluids.WATER)){
        @Override protected void onContentsChanged(){setChanged();}
        @Override public FluidStack drain(int amount,FluidAction action){return FluidStack.EMPTY;}
        @Override public FluidStack drain(FluidStack stack,FluidAction action){return FluidStack.EMPTY;}
    };
    private long meterTick=Long.MIN_VALUE;

    FusionController(BlockPos pos,BlockState state){ super(FusionPlant.ENTITY.get(),pos,state); }
    static void register(RegisterCapabilitiesEvent event){
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK,FusionPlant.ENTITY.get(),(be,side)->be.fuel);
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK,FusionPlant.ENTITY.get(),(be,side)->be.water);
        event.registerBlock(Capabilities.EnergyStorage.BLOCK,(level,pos,state,be,side)->{
            var owner=claims.getOrDefault(level,Map.of()).get(pos);
            if(owner==null || !level.hasChunkAt(owner))return null;
            return level.getBlockEntity(owner) instanceof FusionController controller ? controller : null;
        },FusionPlant.block(FusionPlant.Part.PORT));
    }
    static void changed(BlockEvent.NeighborNotifyEvent event){
        if(!(event.getLevel() instanceof ServerLevel level))return;
        var owner=claims.getOrDefault(level,Map.of()).get(event.getPos());
        if(owner!=null && level.hasChunkAt(owner) && level.getBlockEntity(owner) instanceof FusionController be) be.dirty=true;
    }
    private void geometry(){
        if(!cells.isEmpty())return;
        Direction front=getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING);
        FusionPlant.layout.forEach((cell,part)->{
            var pos=FusionPlant.world(worldPosition,front,cell);cells.put(pos,part);
            if(part==FusionPlant.Part.PORT)ports.add(pos);
            if(part==FusionPlant.Part.CORE)center=pos;
        });
        low=center.offset(-4,0,-4);high=center.offset(4,0,4);
    }
    private boolean loaded(){return level!=null && level.hasChunksAt(low,high);}
    private static Component msg(String key,Object... args){return Component.translatable("fusion.starfall_blueprint."+key,args);}
    private Component validate(){
        geometry();
        if(!loaded())return msg("paused");
        var owners=claims.computeIfAbsent(level,l->new HashMap<>());
        for(var entry:cells.entrySet()){
            var pos=entry.getKey();var part=entry.getValue();var state=level.getBlockState(pos);
            if(part==FusionPlant.Part.AIR ? !state.isAir() : !state.is(FusionPlant.block(part)))
                return msg("missing",pos.getY()-center.getY()+3,pos.getX()-center.getX(),pos.getZ()-center.getZ(),FusionPlant.block(part).getName());
            var owner=owners.get(pos);
            if(owner!=null && !owner.equals(worldPosition))return msg("overlap");
        }
        if(!claimed){
            cells.keySet().forEach(pos->owners.put(pos,worldPosition));claimed=true;
            ports.forEach(level::invalidateCapabilities);
        }
        dirty=false;return null;
    }
    private void release(){
        if(!claimed)return;
        var owners=claims.get(level);
        if(owners!=null)cells.keySet().forEach(pos->owners.remove(pos,worldPosition));
        claimed=false;dirty=true;ports.forEach(level::invalidateCapabilities);
    }
    @Override public void setRemoved(){release();super.setRemoved();}
    private void stop(){stage=0;release();setChanged();}
    Component interact(boolean shutdown){
        if(shutdown){stop();return msg("off");}
        Component error=validate();if(error!=null){if(loaded())stop();return error;}
        if(stage==0){stage=1;setChanged();sound(SoundEvents.BEACON_ACTIVATE,1);return msg("start");}
        resetMeter();
        return msg("status",stage==RUNNING?generated:0,energy,exported,fuel.getStackInSlot(0).getCount(),water.getFluidAmount());
    }
    private void sound(SoundEvent sound,float pitch){level.playSound(null,worldPosition,sound,SoundSource.BLOCKS,1,pitch);}
    private void effect(int layer){
        var server=(ServerLevel)level;
        if(layer==0)server.sendParticles(ParticleTypes.END_ROD,center.getX()+.5,center.getY()+.6,center.getZ()+.5,8,.4,.5,.4,.015);
        else for(int i=-3;i<=3;i++)for(int side:new int[]{-3,3}){
            spark(server,i,layer,side);if(Math.abs(i)<3)spark(server,side,layer,i);
        }
    }
    private void spark(ServerLevel server,int x,int y,int z){server.sendParticles(ParticleTypes.ELECTRIC_SPARK,center.getX()+x+.5,center.getY()+y+1.03,center.getZ()+z+.5,1,0,0,0,0);}
    private int exportLimit(){return fuelCellCredit>0 || generated>RATE ? BOOST_RATE : RATE;}
    // Debit both inputs against actual output, carrying sub-item and sub-mB balances across saves.
    private int generate(){
        ItemStack stack=fuel.getStackInSlot(0);
        boolean cellMode=fuelCellCredit>0 || (!stack.isEmpty() && isFuelCell(stack));
        if(cellMode){
            int target=Math.min(BOOST_RATE,CAPACITY-energy);
            if(target<=0)return 0;
            boolean hasCell=!stack.isEmpty() && isFuelCell(stack);
            if(!hasCell)target=(int)Math.min(target,fuelCellCredit);
            long waterAvail=(long)waterCredit+(long)water.getFluidAmount()*BOOST_PER_MB;
            target=(int)Math.min(target,waterAvail);
            if(target<=0)return 0;
            if(fuelCellCredit<target){
                fuel.extractItem(0,1,false);
                fuelCellCredit+=PER_FUEL_CELL;
            }
            if(waterCredit<target){
                int mb=Math.ceilDiv(target-waterCredit,BOOST_PER_MB);
                water.getFluid().shrink(mb);
                waterCredit+=mb*BOOST_PER_MB;
            }
            waterCredit-=target;
            fuelCellCredit-=target;
            energy+=target;
            setChanged();
            return target;
        }
        int target=Math.min(RATE,CAPACITY-energy);
        if(target<=0)return 0;
        boolean hasStone=!stack.isEmpty() && isStone(stack);
        if(!hasStone)target=Math.min(target,stoneCredit);
        long waterAvail=(long)waterCredit+(long)water.getFluidAmount()*PER_MB;
        target=(int)Math.min(target,waterAvail);
        if(target<=0)return 0;
        if(stoneCredit<target){
            fuel.extractItem(0,1,false);
            stoneCredit+=PER_STONE;
        }
        if(waterCredit<target){
            int mb=Math.ceilDiv(target-waterCredit,PER_MB);
            water.getFluid().shrink(mb);
            waterCredit+=mb*PER_MB;
        }
        waterCredit-=target;
        stoneCredit-=target;
        energy+=target;
        setChanged();
        return target;
    }
    void tick(){
        if(stage==0)return;
        geometry();if(!loaded()){dirty=true;return;}
        if((dirty || level.getGameTime()%40==0) && validate()!=null){stop();return;}
        if(stage<RUNNING){if(stage%20==1)effect(stage/20-1);stage++;setChanged();return;}
        generated=generate();
        if(generated>0 && level.getGameTime()%40==0)effect(0);
        if(generated>0 && level.getGameTime()%120==0)sound(SoundEvents.BEACON_AMBIENT,.65f);
        resetMeter();
        int limit=exportLimit();
        for(var port:ports)for(var side:Direction.values()){
            if(exported>=limit || energy==0)return;
            var next=port.relative(side);if(!level.hasChunkAt(next))continue;
            var target=level.getCapability(Capabilities.EnergyStorage.BLOCK,next,side.getOpposite());
            if(target==null || !target.canReceive())continue;
            int offered=Math.min(limit-exported,energy);
            int accepted=target.receiveEnergy(offered,false);
            if(accepted>0){int sent=Math.min(offered,accepted);energy-=sent;exported+=sent;setChanged();}
        }
    }
    private void resetMeter(){if(meterTick!=level.getGameTime()){meterTick=level.getGameTime();exported=0;}}
    @Override public int extractEnergy(int amount,boolean simulate){
        if(amount<=0||!canExtract())return 0;
        if(dirty && validate()!=null){stop();return 0;}
        resetMeter();int n=Math.min(amount,Math.min(energy,Math.max(0,exportLimit()-exported)));
        if(!simulate && n>0){energy-=n;exported+=n;setChanged();}return n;
    }
    @Override public boolean canExtract(){return !isRemoved() && claimed && stage==RUNNING && loaded();}
    @Override public boolean canReceive(){return false;}
    @Override public int receiveEnergy(int amount,boolean simulate){return 0;}
    @Override public int getEnergyStored(){return energy;}
    @Override public int getMaxEnergyStored(){return CAPACITY;}
    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider lookup){super.saveAdditional(tag,lookup);
        tag.put("Stone",fuel.serializeNBT(lookup));tag.putInt("Water",water.getFluidAmount());
        tag.putInt("StoneCredit",stoneCredit);tag.putLong("FuelCellCredit",fuelCellCredit);tag.putInt("WaterCredit",waterCredit);
        tag.putInt("Stage",stage);tag.putInt("Buffer",energy);tag.putInt("Generated",generated);tag.putLong("MeterTick",meterTick);tag.putInt("Exported",exported);}
    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider lookup){super.loadAdditional(tag,lookup);
        if(tag.contains("Stone"))fuel.deserializeNBT(lookup,tag.getCompound("Stone"));else fuel.setStackInSlot(0,ItemStack.EMPTY);
        water.setFluid(new FluidStack(Fluids.WATER,Math.clamp(tag.getInt("Water"),0,water.getCapacity())));
        stoneCredit=Math.clamp(tag.getInt("StoneCredit"),0,PER_STONE-1);
        fuelCellCredit=Math.clamp(tag.getLong("FuelCellCredit"),0L,PER_FUEL_CELL-1L);
        waterCredit=Math.clamp(tag.getInt("WaterCredit"),0,BOOST_PER_MB-1);
        stage=Math.clamp(tag.getInt("Stage"),0,RUNNING);energy=Math.clamp(tag.getInt("Buffer"),0,CAPACITY);
        generated=Math.clamp(tag.getInt("Generated"),0,BOOST_RATE);meterTick=tag.getLong("MeterTick");exported=Math.clamp(tag.getInt("Exported"),0,BOOST_RATE);dirty=true;}
}
