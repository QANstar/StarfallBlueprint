package cn.starfall.blueprint;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.*;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

public class IndustryBlockEntity extends BlockEntity implements WorldlyContainer,MenuProvider {
    public CompoundTag blackDogDisplay=new CompoundTag();
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider provider){var tag=new CompoundTag();if(Lingchuan.isStation(kind()))tag.put("BlackDogDisplay",BlackDogWorkstations.preview(this));return tag;}
    @Override public net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket getUpdatePacket(){return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);}
    @Override public void handleUpdateTag(CompoundTag tag,HolderLookup.Provider provider){if(tag.contains("BlackDogDisplay"))blackDogDisplay=tag.getCompound("BlackDogDisplay");}
    @Override public void onDataPacket(net.minecraft.network.Connection connection,net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket packet,HolderLookup.Provider provider){
        // The gantry packet contains a display snapshot, not a complete machine save.
        if(packet.getTag().contains("BlackDogDisplay"))handleUpdateTag(packet.getTag(),provider);
        else super.onDataPacket(connection,packet,provider);
    }
    public static final int CRAFTING_SAMPLE=19;
    /** Sample is an owned item, outside all 54 consumable input slots. Empty keeps the last preset. */
    public void selectCraftingSample(){
        if(kind().equals("auto_stonecutter")){SpecialProcessing.selectSample(this);return;}
        if(!kind().equals("autocrafter")||level==null||level.isClientSide)return;
        var sample=stock.get(CRAFTING_SAMPLE);if(sample.isEmpty())return;
        var key=net.minecraft.resources.ResourceLocation.tryParse(template);
        var current=key==null?Optional.<net.minecraft.world.item.crafting.RecipeHolder<?>>empty():level.getRecipeManager().byKey(key);
        if(current.isPresent()&&AutomaticCrafting.isWorkbenchRecipe(current.get().value())&&current.get().value().getResultItem(level.registryAccess()).is(sample.getItem()))return;
        var choices=AutomaticCrafting.forResult(level,sample);String selected=choices.isEmpty()?"":choices.getFirst().id().toString();
        if(!template.equals(selected)){template=selected;setChanged();}
    }
    public NonNullList<ItemStack> stock=NonNullList.withSize(27,ItemStack.EMPTY),pending=NonNullList.withSize(4,ItemStack.EMPTY);
    public final List<ItemStack> pendingExtra=new ArrayList<>(),overflowOutputs=new ArrayList<>();
    private NonNullList<ItemStack> extraCraftingInputs=NonNullList.withSize(45,ItemStack.EMPTY);
    public final MachineUpgradeInventory upgrades=new MachineUpgradeInventory(this);
    /** Logical input indices; the original nine slots remain compatible with existing saves. */
    public int[] craftingInputSlots(){return java.util.stream.IntStream.concat(java.util.stream.IntStream.range(0,9),java.util.stream.IntStream.range(27,72)).toArray();}
    public final SimpleContainer filters=new SimpleContainer(9){public void setChanged(){super.setChanged();IndustryBlockEntity.this.setChanged();}};
    public final FluidTank[] tanks=new FluidTank[Set.of("bio_processor","bio_reactor","g05").contains(kind())?2:1];
    public FluidStack pendingFluid=FluidStack.EMPTY;
    public int progressTicks,processTicks=1,baseProcessTicks,status,faceMask=63,retain,filterMode,rotationCursor,peakTicks,peakCooldown;
    public long powerStored,processCost,baseProcessCost,processPaid,heatCredit;
    public int fuelRate=500, bioLayers;
    long lastFlowTick=Long.MIN_VALUE;
    public int fuelHeat,chargeRemainder;
    public float experience,pendingExperience;
    public boolean stopped,efficientCharge;
    public String activeRecipe="",template="",fluidFilter="";
    public CompoundTag miningSnapshot=new CompoundTag();
    private long inputTick=-1,outputTick=-1,peakCountedTick=-1;
    private int inputThisTick,outputThisTick;
    public static final List<String> KINDS=java.util.stream.Stream.concat(CatalogueContent.MACHINE_KEYS.stream(),java.util.stream.Stream.of("prep")).sorted().toList();
    private int templateNumber(){if(SpecialProcessing.supports(kind())&&level!=null)return SpecialProcessing.choices(level,kind()).stream().map(r->r.id().toString()).toList().indexOf(template);if(kind().equals("autocrafter")&&level!=null){var list=AutomaticCrafting.recipes(level).stream().map(r->r.id().toString()).toList();return list.indexOf(template);}return new ArrayList<>(CatalogueContent.RECIPES.keySet()).indexOf(template);}
    GridReading reading;
    public final ContainerData processData=new ContainerData(){
        public int get(int i){
            if(i!=8&&kind().equals("grid_monitor"))return reading!=null&&level!=null&&level.getGameTime()-reading.tick()<=1?reading.property(i):0;
            if(i==10&&FluidWorks.tank(kind()))return net.minecraft.core.registries.BuiltInRegistries.FLUID.getId(tanks[0].getFluid().getFluid());
            return switch(i){case 0->(int)(getPower()&65535);case 1->(int)(getPower()>>>16);case 2->progressTicks;case 3->processTicks;case 4->status;case 5->retain;case 6->stopped?1:0;case 7->filterMode;case 8->KINDS.indexOf(kind());case 9->tanks[0].getFluidAmount();case 10->tanks.length==2?tanks[1].getFluidAmount():0;case 12->kind().equals("g05")?bioLayers:kind().equals("g01")?fuelRate:templateNumber();case 13->faceMask;case 14->FluidWorks.FILTERS.indexOf(fluidFilter);default->0;};}
        public void set(int i,int v){} public int getCount(){return 15;}
    };
    public IndustryBlockEntity(BlockPos p,BlockState s){this(CatalogueContent.ENTITY.get(),p,s);}
    protected IndustryBlockEntity(BlockEntityType<?>type,BlockPos p,BlockState s){super(type,p,s);for(int i=0;i<tanks.length;i++)tanks[i]=new FluidTank(FluidWorks.capacity(kind(),4000)){protected void onContentsChanged(){setChanged();}};if(kind().equals("refiner"))stock.set(14,CatalogueContent.stack("head",1));}
    public String kind(){return getBlockState().getBlock()instanceof IndustryBlock b?b.kind:"prep";}
    public IndustryInventory workInventory(){return new IndustryInventory(this);}
    @Override public void onLoad(){
        super.onLoad();
        if(level!=null&&!level.isClientSide&&getBlockState().getBlock() instanceof ConduitBlock block)level.scheduleTick(worldPosition,block,1);
    }
    public Direction facing(){return getBlockState().hasProperty(IndustryBlock.FACING)?getBlockState().getValue(IndustryBlock.FACING):Direction.NORTH;}
    public long getPower(){return powerStored;}
    public void setPower(long value){powerStored=Math.clamp(value,0L,capacity());setChanged();}
    public int capacity(){return MachineUpgrades.capacity(this);}
    public int fluidCapacity(){return MachineUpgrades.fluidCapacity(this);}
    public void refreshUpgradeCapacity(){
        if(upgrades==null)return;
        int fCap=fluidCapacity();
        for(var tank:tanks)if(tank!=null){
            tank.setCapacity(fCap);
            if(tank.getFluidAmount()>fCap&&!tank.getFluid().isEmpty())tank.getFluid().setAmount(fCap);
        }
        int pCap=capacity();
        if(powerStored>pCap)powerStored=pCap;
        recalculateActiveWork();
    }
    protected void recalculateActiveWork(){
        if(level==null||level.isClientSide||activeRecipe.isEmpty())return;
        if(kind().equals("quarry"))MiningUpgrades.refreshActive(this);
        if(baseProcessTicks>0){
            int newTicks=MachineUpgrades.duration(this,baseProcessTicks);
            if(newTicks!=processTicks){
                progressTicks=(int)Math.clamp((long)progressTicks*newTicks/Math.max(1,processTicks),0,newTicks-1);
                processTicks=newTicks;
            }
            long newCost=MachineUpgrades.cost(this,baseProcessCost);
            processCost=Math.max(processPaid,newCost);
            if(MiningUpgrades.hasSnapshot(this))MiningUpgrades.lock(this);
        }
    }
    public boolean generator(){return Set.of("g01","g02","g03","g04","g05","g06","g07").contains(kind());}
    public boolean idle(){return activeRecipe.isEmpty()&&overflowOutputs.isEmpty();}
    Direction selectedInlet;
    public boolean connectionOpen(Direction side){
        return !(getBlockState().getBlock() instanceof ConduitBlock c)||c.open(getBlockState(),side);
    }
    public boolean hasItemFilter(){return Set.of("item_extractor","item_router","supply_crate").contains(kind());}
    public boolean hasFluidPort(){return FluidWorks.tank(kind())||Set.of("phase_extractor","prep","refiner","bio_processor","g05","bio_reactor","plant_cultivator","industrial_pump","pump","dew").contains(kind());}
    public boolean hasEnergyPort(){return !FluidWorks.passive(kind())&&!ConduitBlock.isConduit(kind())&&!Set.of("damper","supply_crate").contains(kind());}
    public boolean redstoneStopped(){if(stopped)return true;if(level==null)return false;if(AggregateMachines.large(kind()))for(int p=0;p<LargeMachineBlock.parts(kind());p++){var pos=worldPosition.offset(LargeMachineBlock.offset(facing(),p));if(level.hasChunkAt(pos)&&level.hasNeighborSignal(pos))return true;}return level.hasNeighborSignal(worldPosition);}
    public static void tick(Level level,BlockPos pos,BlockState state,IndustryBlockEntity be){
        if(Lingchuan.isStation(be.kind())){Lingchuan.tickStation(be);return;}
        if(be.redstoneStopped()) be.status=8;
        else if(state.getBlock() instanceof PowerSwitchBlock) be.status=1;
        else {IndustryEnergy.tick(be);IndustryProcessing.tick(be);}
        IndustryNetworks.tick(be);
        boolean lit=be.status==1;if(state.hasProperty(IndustryBlock.ACTIVE)&&state.getValue(IndustryBlock.ACTIVE)!=lit){if(AggregateMachines.large(be.kind()))AggregateMachines.syncActive(be,lit);else level.setBlock(pos,state.setValue(IndustryBlock.ACTIVE,lit),3);}
    }
    public IEnergyStorage energyPort(Direction side){return new IEnergyStorage(){
        private int receiveLimit(){int base=kind().equals("bio_reactor")?32768:kind().equals("s02")&&peakCooldown==0&&peakTicks<100?2000:kind().equals("s02")?1000:2048;return MachineUpgrades.receiveLimit(IndustryBlockEntity.this,base);}
        private int extractLimit(){
            if(kind().equals("s02"))return peakCooldown==0&&peakTicks<100?2000:1000;
            return IndustryEnergy.outputLimit(IndustryBlockEntity.this);
        }
        public int receiveEnergy(int max,boolean simulate){
            if(!canReceive()||max<=0)return 0;
            long now=level==null?0:level.getGameTime();int used=inputTick==now?inputThisTick:0;
            int efficiency=kind().equals("s02")?(efficientCharge?95:90):100;
            int n=(int)Math.min(Math.min(max,Math.max(0,receiveLimit()-used)),Math.max(0,(capacity()-getPower())*100/efficiency));
            if(!simulate&&n>0){if(inputTick!=now){inputTick=now;inputThisTick=0;}inputThisTick+=n;long total=(long)n*efficiency+chargeRemainder;setPower(getPower()+total/100);chargeRemainder=(int)(total%100);}
            return n;
        }
        public int extractEnergy(int max,boolean simulate){
            if(!canExtract()||max<=0)return 0;long now=level==null?0:level.getGameTime();int used=outputTick==now?outputThisTick:0;
            int n=(int)Math.min(Math.min(max,Math.max(0,extractLimit()-used)),getPower());
            if(!simulate&&n>0){if(outputTick!=now){outputTick=now;outputThisTick=0;}outputThisTick+=n;setPower(getPower()-n);if(kind().equals("s02")&&outputThisTick>1000&&peakCountedTick!=now){peakCountedTick=now;peakTicks++;if(peakTicks>=100)peakCooldown=200;}}
            return n;
        }
        public int getEnergyStored(){return (int)getPower();}public int getMaxEnergyStored(){return capacity();}
        public boolean canExtract(){return !redstoneStopped()&&(generator()||kind().equals("s02"));}
        public boolean canReceive(){return !redstoneStopped()&&!generator()&&!Set.of("power_switch","cable","pipe","item_duct","item_extractor","item_router","fluid_valve","energy_junction","supply_crate").contains(kind());}
    };}
    public IFluidHandler fluidPort(){return new IFluidHandler(){
        public int getTanks(){return tanks.length;}public FluidStack getFluidInTank(int i){return tanks[i].getFluid();}public int getTankCapacity(int i){return fluidCapacity();}
        public boolean isFluidValid(int i,FluidStack s){
            if(FluidWorks.tank(kind()))return i==0&&!s.isEmpty();
            if(kind().equals("g05"))return i==0&&s.is(CatalogueFluids.fluid("bio")) || i==1&&s.is(CatalogueFluids.fluid("water"));
            return i==0&&Set.of("phase_extractor","plant_cultivator","prep","refiner","bio_processor","bio_reactor").contains(kind())&&s.is(CatalogueFluids.fluid("water"));
        }
        public int fill(FluidStack s,FluidAction a){
            if(!FluidWorks.online(IndustryBlockEntity.this))return 0;
            for(int i=0;i<tanks.length;i++)if(isFluidValid(i,s))return tanks[i].fill(s,a);
            return 0;
        }
        public FluidStack drain(FluidStack s,FluidAction a){for(int i:outlets())if(FluidStack.isSameFluidSameComponents(tanks[i].getFluid(),s))return tanks[i].drain(s.getAmount(),a);return FluidStack.EMPTY;}
        public FluidStack drain(int n,FluidAction a){for(int i:outlets())if(!tanks[i].isEmpty())return tanks[i].drain(n,a);return FluidStack.EMPTY;}
        private int[]outlets(){if(kind().equals("g05")||!FluidWorks.online(IndustryBlockEntity.this))return new int[0];return FluidWorks.tank(kind())||Set.of("industrial_pump","pump","dew").contains(kind())?new int[]{0}:tanks.length==2?new int[]{1}:new int[0];}
    };}
    public boolean filterMatches(ItemStack f,ItemStack s){if(!f.is(s.getItem()))return false;var a=MaterialQuality.of(f);var b=MaterialQuality.of(s);return switch(filterMode){case 1->a.route().equals(b.route());case 2->b.purity()>=a.purity()&&b.integrity()>=a.integrity()&&b.contamination()<=a.contamination()&&(!a.continuous()||b.continuous());case 3->CatalogueEquipment.getData(f).getString("Origin").equals(CatalogueEquipment.getData(s).getString("Origin"));case 4->ItemStack.isSameItemSameComponents(f,s);case 5->b.contamination()<=a.contamination();default->true;};}
    public boolean acceptsFilter(ItemStack s){if(!hasItemFilter())return true;boolean any=false;for(int i=0;i<9;i++){ItemStack f=filters.getItem(i);if(f.isEmpty())continue;any=true;if(filterMatches(f,s))return true;}return !any;}
    public List<ItemStack> allPendingOutputs(){
        List<ItemStack> all=new ArrayList<>();
        for(ItemStack s:pending)if(!s.isEmpty())all.add(s);
        for(ItemStack s:pendingExtra)if(!s.isEmpty())all.add(s);
        return all;
    }
    public List<ItemStack> depositOutputs(List<ItemStack> outputs){
        List<ItemStack> leftovers=new ArrayList<>();
        boolean changed=false;
        for(ItemStack supplied:outputs){
            if(supplied.isEmpty())continue;
            ItemStack s=supplied.copy();
            for(int pass=0;pass<2&&!s.isEmpty();pass++)for(int i=0;i<4&&!s.isEmpty();i++){
                ItemStack current=stock.get(9+i);
                if(pass==0&&!current.isEmpty()&&ItemStack.isSameItemSameComponents(current,s)){
                    int n=Math.min(s.getCount(),current.getMaxStackSize()-current.getCount());
                    if(n>0){current.grow(n);s.shrink(n);changed=true;}
                }else if(pass==1&&current.isEmpty()){
                    int n=Math.min(s.getCount(),s.getMaxStackSize());
                    if(n>0){stock.set(9+i,s.copyWithCount(n));s.shrink(n);changed=true;}
                }
            }
            if(!s.isEmpty())leftovers.add(s);
        }
        if(changed)setChanged();
        return leftovers;
    }
    public boolean drainOverflow(){
        if(overflowOutputs.isEmpty())return true;
        List<ItemStack> remaining=depositOutputs(overflowOutputs);
        overflowOutputs.clear();
        overflowOutputs.addAll(remaining);
        setChanged();
        return overflowOutputs.isEmpty();
    }
    public boolean outputFits(List<ItemStack> outputs){return planOutputs(outputs,false);}
    public boolean planOutputs(List<ItemStack> outputs,boolean commit){
        NonNullList<ItemStack> simulated=NonNullList.withSize(4,ItemStack.EMPTY);for(int i=0;i<4;i++)simulated.set(i,stock.get(9+i).copy());
        for(ItemStack supplied:outputs){ItemStack s=supplied.copy();for(int pass=0;pass<2;pass++)for(int i=0;i<4&&!s.isEmpty();i++){
            ItemStack current=simulated.get(i);if(pass==0&&!current.isEmpty()&&ItemStack.isSameItemSameComponents(current,s)){int n=Math.min(s.getCount(),current.getMaxStackSize()-current.getCount());current.grow(n);s.shrink(n);}
            if(pass==1&&current.isEmpty()){int n=Math.min(s.getCount(),s.getMaxStackSize());simulated.set(i,s.copyWithCount(n));s.shrink(n);}
        }if(!s.isEmpty())return false;}
        if(commit){for(int i=0;i<4;i++)stock.set(9+i,simulated.get(i));setChanged();}return true;
    }
    protected void saveAdditional(CompoundTag tag,HolderLookup.Provider provider){
        super.saveAdditional(tag,provider);CompoundTag inv=new CompoundTag();ContainerHelper.saveAllItems(inv,stock,provider);tag.put("IndustryInventory",inv);
        if(ConduitBlock.FLUID.contains(kind()))tag.putString("PipeFilter",fluidFilter);
        if(selectedInlet!=null)tag.putString("SelectedInlet",selectedInlet.getName());
        CompoundTag extra=new CompoundTag();ContainerHelper.saveAllItems(extra,extraCraftingInputs,provider);tag.put("ExtraCraftingInputs",extra);
        CompoundTag output=new CompoundTag();ContainerHelper.saveAllItems(output,pending,provider);tag.put("IndustryPending",output);
        if(!pendingExtra.isEmpty()){ListTag list=new ListTag();for(ItemStack s:pendingExtra)if(!s.isEmpty())list.add(s.save(provider));tag.put("PendingExtra",list);}
        if(!overflowOutputs.isEmpty()){ListTag list=new ListTag();for(ItemStack s:overflowOutputs)if(!s.isEmpty())list.add(s.save(provider));tag.put("OverflowOutputs",list);}
        tag.putLong("Power",getPower());tag.putLong("Cost",processCost);tag.putLong("BaseCost",baseProcessCost);tag.putLong("Paid",processPaid);tag.putLong("HeatCredit",heatCredit);tag.putInt("FuelHeat",fuelHeat);tag.putInt("FuelRate",fuelRate);tag.putInt("ChargeRemainder",chargeRemainder);
        tag.putInt("WorkProgress",progressTicks);tag.putInt("Duration",processTicks);tag.putInt("BaseDuration",baseProcessTicks);tag.putString("ActiveRecipe",activeRecipe);tag.putString("Template",template);tag.putBoolean("Stopped",stopped);
        tag.putInt("FaceMask",faceMask);tag.putInt("Retain",retain);tag.putInt("FilterMode",filterMode);tag.putInt("Cursor",rotationCursor);tag.putInt("PeakTicks",peakTicks);tag.putInt("PeakCooldown",peakCooldown);tag.putBoolean("EfficientCharge",efficientCharge);tag.putString("FluidFilter",fluidFilter);
        tag.put("FilterItems",filters.createTag(provider));
        tag.put("ExtraMachineUpgrades",upgrades.save(provider));
        MiningUpgrades.save(this,tag);
        tag.putFloat("Experience",experience);tag.putFloat("PendingExperience",pendingExperience);
        for(int i=0;i<tanks.length;i++)tag.put("Fluid"+i,tanks[i].writeToNBT(provider,new CompoundTag()));
        tag.put("PendingFluid",pendingFluid.saveOptional(provider));
    }
    protected void loadAdditional(CompoundTag tag,HolderLookup.Provider provider){
        super.loadAdditional(tag,provider);stock=NonNullList.withSize(27,ItemStack.EMPTY);pending=NonNullList.withSize(4,ItemStack.EMPTY);pendingExtra.clear();overflowOutputs.clear();
        selectedInlet=Direction.byName(tag.getString("SelectedInlet"));
        ContainerHelper.loadAllItems(tag.getCompound("IndustryInventory"),stock,provider);ContainerHelper.loadAllItems(tag.getCompound("IndustryPending"),pending,provider);
        ListTag pe=tag.getList("PendingExtra",10);for(int i=0;i<pe.size();i++){ItemStack s=ItemStack.parseOptional(provider,pe.getCompound(i));if(!s.isEmpty())pendingExtra.add(s);}
        ListTag ov=tag.getList("OverflowOutputs",10);for(int i=0;i<ov.size();i++){ItemStack s=ItemStack.parseOptional(provider,ov.getCompound(i));if(!s.isEmpty())overflowOutputs.add(s);}
        extraCraftingInputs=NonNullList.withSize(45,ItemStack.EMPTY);ContainerHelper.loadAllItems(tag.getCompound("ExtraCraftingInputs"),extraCraftingInputs,provider);
        upgrades.load(tag.getList("ExtraMachineUpgrades",10),provider);refreshUpgradeCapacity();
        fuelRate=tag.contains("FuelRate")?Math.clamp(tag.getInt("FuelRate"),200,2000):500;
        powerStored=Math.clamp(tag.getLong("Power"),0L,capacity());processCost=Math.max(0L,tag.getLong("Cost"));baseProcessCost=tag.contains("BaseCost")?Math.max(0L,tag.getLong("BaseCost")):processCost;processPaid=Math.clamp(tag.getLong("Paid"),0L,processCost);heatCredit=Math.clamp(tag.getLong("HeatCredit"),0L,Math.max(10_000_000L,processCost));fuelHeat=Math.clamp(tag.getInt("FuelHeat"),0,kind().equals("g01")?Integer.MAX_VALUE:320000);chargeRemainder=Math.clamp(tag.getInt("ChargeRemainder"),0,99);
        processTicks=Math.clamp(tag.getInt("Duration"),1,Integer.MAX_VALUE);baseProcessTicks=tag.contains("BaseDuration")?Math.clamp(tag.getInt("BaseDuration"),0,Integer.MAX_VALUE):processTicks;progressTicks=Math.clamp(tag.getInt("WorkProgress"),0,processTicks-1);activeRecipe=tag.getString("ActiveRecipe");template=tag.getString("Template");stopped=tag.getBoolean("Stopped");faceMask=tag.contains("FaceMask")?tag.getInt("FaceMask")&63:63;
        retain=Math.clamp(tag.getInt("Retain"),0,64);filterMode=Math.clamp(tag.getInt("FilterMode"),0,5);rotationCursor=Math.max(0,tag.getInt("Cursor"));peakTicks=Math.clamp(tag.getInt("PeakTicks"),0,100);peakCooldown=Math.clamp(tag.getInt("PeakCooldown"),0,200);efficientCharge=tag.getBoolean("EfficientCharge");fluidFilter=tag.getString("FluidFilter");
        experience=Math.max(0,tag.getFloat("Experience"));pendingExperience=Math.max(0,tag.getFloat("PendingExperience"));
        filters.clearContent();filters.fromTag(tag.getList("FilterItems",10),provider);for(int i=0;i<tanks.length;i++)tanks[i].readFromNBT(provider,tag.getCompound("Fluid"+i));
        // Retire hidden configuration from older saves without touching reserved work or inventories.
        if(!(getBlockState().getBlock() instanceof PowerSwitchBlock)) stopped=false;
        faceMask=63;retain=0;filterMode=0;fluidFilter=FluidWorks.savedFilter(kind(),tag);
        pendingFluid=FluidStack.parseOptional(provider,tag.getCompound("PendingFluid"));
        if(activeRecipe.isEmpty()){progressTicks=0;processPaid=0;baseProcessTicks=0;baseProcessCost=0;pending=NonNullList.withSize(4,ItemStack.EMPTY);pendingExtra.clear();pendingFluid=FluidStack.EMPTY;}
        MiningUpgrades.load(this,tag);
    }
    public Component getDisplayName(){return Component.translatable("block.starfall_blueprint."+kind());}
    public AbstractContainerMenu createMenu(int id,Inventory inv,Player p){return Lingchuan.isStation(kind())?new LingchuanMenu(id,inv,this):new IndustryMenu(id,inv,this,processData);}
    public int getContainerSize(){return kind().equals("autocrafter")?72:27;}
    public boolean isEmpty(){return stock.stream().allMatch(ItemStack::isEmpty)&&extraCraftingInputs.stream().allMatch(ItemStack::isEmpty)&&upgrades.extraIsEmpty();}
    public ItemStack getItem(int i){return i<27?stock.get(i):extraCraftingInputs.get(i-27);}
    public ItemStack removeItem(int i,int n){ItemStack s=ContainerHelper.removeItem(i<27?stock:extraCraftingInputs,i<27?i:i-27,n);if(!s.isEmpty())setChanged();return s;}
    public ItemStack removeItemNoUpdate(int i){return ContainerHelper.takeItem(i<27?stock:extraCraftingInputs,i<27?i:i-27);}
    public void setItem(int i,ItemStack s){if(i<27)stock.set(i,s);else extraCraftingInputs.set(i-27,s);if(i==CRAFTING_SAMPLE)selectCraftingSample();setChanged();}
    public boolean stillValid(Player p){return Container.stillValidBlockEntity(this,p);}
    public void clearContent(){stock=NonNullList.withSize(27,ItemStack.EMPTY);extraCraftingInputs=NonNullList.withSize(45,ItemStack.EMPTY);pendingExtra.clear();overflowOutputs.clear();upgrades.clearContent();setChanged();}
    public static boolean nested(ItemStack s){return s.has(DataComponents.CONTAINER)||s.has(DataComponents.BUNDLE_CONTENTS)||s.getItem()instanceof BlockItem b&&b.getBlock()instanceof EntityBlock;}
    private boolean acceptsChargeItem(ItemStack s){return PowerCell.accepts(s)||s.getItem() instanceof BestMechItem&&(generator()||kind().equals("s02"));}
    public boolean canPlaceItem(int i,ItemStack s){
        return workCanPlace(i,s);
    }
    public boolean workCanPlace(int i,ItemStack s){
        if(Lingchuan.isStation(kind()))return Lingchuan.accepts(kind(),i,s);
        if(MachineUpgrades.isSlot(kind(),i))return MachineUpgrades.accepts(this,s);
        if(SpecialProcessing.supports(kind()))return i==18?s.is(CatalogueContent.item("s01")):kind().equals("auto_stonecutter")&&i==CRAFTING_SAMPLE||SpecialProcessing.accepts(this,i,s);
        if(kind().equals("press"))return i>=0&&i<9&&IndustryProcessing.available(this).stream()
                .filter(r->IndustryProcessing.pressRecipe(this,r))
                    .flatMap(r->java.util.stream.StreamSupport.stream(r.getAsJsonArray("inputs").spliterator(),false)).anyMatch(in->CatalogueContent.matches(CatalogueContent.key(in),s));
        if(kind().equals("quarry"))return i==18&&s.is(CatalogueContent.item("resonance_upgrade"));
        if(kind().equals("phase_extractor"))return false;
        if(FluidWorks.passive(kind()))return false;
        if(kind().equals("bio_reactor"))return i>=0&&i<9&&(CatalogueContent.matches("log",s)||s.is(Items.WHEAT)||s.is(Items.CARROT)||s.is(Items.POTATO));
        if(AggregateMachines.large(kind()))return kind().equals("crusher")&&i>=0&&i<9&&IndustryProcessing.available(this).stream().flatMap(r->java.util.stream.StreamSupport.stream(r.getAsJsonArray("inputs").spliterator(),false)).anyMatch(in->CatalogueContent.matches(CatalogueContent.key(in),s));
        if(kind().equals("autocrafter")&&i==CRAFTING_SAMPLE)return true;
        if(ConduitBlock.isConduit(kind())||kind().equals("damper"))return false;
        if(kind().equals("plant_cultivator"))return switch(i){case 0->idle()&&PlantCultivation.isEnvironment(s);case 1->idle()&&PlantCultivation.isSample(s);case 2->s.is(Items.WATER_BUCKET);case 18->s.is(CatalogueContent.item("s01"));default->false;};
        if(kind().equals("g01"))return i==13?GeneratorFuel.isFuel(s):i==18&&acceptsChargeItem(s);
        if(kind().equals("g06")||kind().equals("g07"))return i==18&&acceptsChargeItem(s);
        if(kind().equals("supply_crate"))return !nested(s)&&acceptsFilter(s);
        if(i==13)return PreparationBlockEntity.isFuel(s);
        if(i==14||i==15)return idle()&&CatalogueContent.TOOLS.stream().anyMatch(k->s.is(CatalogueContent.item(k)));
        if(i==18)return acceptsChargeItem(s);
        if(kind().equals("autocrafter"))return i>=0&&i<9||i>=27&&i<72;
        return i>=0&&i<9&&!nested(s);
    }
    public int[]getSlotsForFace(Direction d){return workSlots(d);}
    public int[] workSlots(Direction face){
        String k=kind();
        if(FluidWorks.passive(k)||Lingchuan.isStation(k)||ConduitBlock.isConduit(k)||Set.of("damper","terminal").contains(k))return new int[0];
        if(k.equals("bio_reactor"))return new int[]{0,1,2,3,4,5,6,7,8};
        if(k.equals("supply_crate"))return java.util.stream.IntStream.range(0,27).toArray();
        int[] output={9,10,11,12};
        if(k.equals("phase_extractor")||AggregateMachines.large(k)&&!k.equals("crusher"))return output;
        int[] inputs=switch(k){
            case "autocrafter" -> craftingInputSlots();
            case "auto_brewer" -> new int[]{0,1,2,3,4};
            case "auto_smith","plant_cultivator" -> new int[]{0,1,2};
            case "auto_stonecutter" -> new int[]{0};
            case "prep","auto_furnace" -> new int[]{13,0,1,2,3,4,5,6,7,8};
            default -> generator()?new int[]{13}:new int[]{0,1,2,3,4,5,6,7,8};
        };
        return java.util.stream.IntStream.concat(java.util.Arrays.stream(inputs),java.util.Arrays.stream(output)).toArray();
    }
    public boolean canPlaceItemThroughFace(int i,ItemStack s,Direction d){return !MachineUpgrades.isSlot(kind(),i)&&!redstoneStopped()&&canPlaceItem(i,s);}
    public boolean canTakeItemThroughFace(int i,ItemStack s,Direction d){return !redstoneStopped()&&(kind().equals("supply_crate")||i>=9&&i<=12);}
    public void awardExperience(Player player){if(player.level()instanceof net.minecraft.server.level.ServerLevel server&&experience>0){int amount=(int)experience;if(server.random.nextFloat()<experience-amount)amount++;experience=0;setChanged();if(amount>0)net.minecraft.world.entity.ExperienceOrb.award(server,player.position(),amount);}}
}
