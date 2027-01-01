package cn.starfall.blueprint;

import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.registries.*;
import net.neoforged.neoforge.energy.EnergyStorage;

public final class BladeBench extends Block implements EntityBlock {
    public static final DirectionProperty FACING=BlockStateProperties.HORIZONTAL_FACING;
    public static final EnumProperty<ChestType> SIDE=EnumProperty.create("side",ChestType.class);
    static final DeferredBlock<BladeBench> TEMPER=StarfallBlueprint.BLOCKS.register("blade_tempering",BladeBench::new);
    static final DeferredItem<BlockItem> TEMPER_ITEM=StarfallBlueprint.ITEMS.registerSimpleBlockItem(TEMPER);
    static final DeferredBlock<BladeBench> BLOCK = StarfallBlueprint.BLOCKS.register("blade_bench",
            BladeBench::new);
    static final DeferredItem<BlockItem> ITEM = StarfallBlueprint.ITEMS.registerSimpleBlockItem(BLOCK);
    public static final DeferredHolder<MenuType<?>,MenuType<Menu>> MENU = StarfallBlueprint.MENUS.register("blade_bench",
            () -> new MenuType<>((id,inv) -> new Menu(id,inv,ContainerLevelAccess.NULL),FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<Rack>> RACK=StarfallBlueprint.ENTITIES.register(
            "blade_rack",()->BlockEntityType.Builder.of(Rack::new,BLOCK.get(),TEMPER.get()).build(null));
    static void initialize() { BladeTempering.initialize(); }
    private BladeBench() {
        super(Properties.of().strength(4,8).noOcclusion().pushReaction(PushReaction.BLOCK));
        registerDefaultState(defaultBlockState().setValue(FACING,Direction.SOUTH).setValue(SIDE,ChestType.SINGLE));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(FACING,SIDE);}
    public static boolean tempering(BlockState s){return s.is(TEMPER.get());}
    public static final int COST=500;
    static EnergyStorage port(Level level,BlockPos pos,BlockState s,BlockEntity be,Direction side){
        if(s.getValue(SIDE)==ChestType.RIGHT){
            var root=partner(s,pos);
            if(!level.hasChunkAt(root) || level.getBlockState(root)!=s.setValue(SIDE,ChestType.LEFT))return null;
            be=level.getBlockEntity(root);
        }
        return be instanceof Rack rack ? rack.power:null;
    }
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level,BlockState state,BlockEntityType<T> type){
        if(level.isClientSide || type!=RACK.get() || tempering(state))return null;
        return (world,pos,s,entity)->{
            if(world.getGameTime()%4==0)((Rack)entity).charge();
        };
    }
    private static BlockPos partner(BlockState s,BlockPos pos){
        var right=s.getValue(FACING).getCounterClockWise();
        return pos.relative(s.getValue(SIDE)==ChestType.LEFT ? right:right.getOpposite());
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context){
        var state=defaultBlockState().setValue(FACING,context.getHorizontalDirection().getOpposite()).setValue(SIDE,ChestType.LEFT);
        var other=partner(state,context.getClickedPos());
        var level=context.getLevel();
        return level.getWorldBorder().isWithinBounds(other) && level.getBlockState(other).isAir()
                && level.isUnobstructed(state,other,net.minecraft.world.phys.shapes.CollisionContext.empty()) ? state:null;
    }
    @Override public void setPlacedBy(Level level,BlockPos pos,BlockState s,net.minecraft.world.entity.LivingEntity placer,ItemStack item){
        if(s.getValue(SIDE)==ChestType.LEFT)level.setBlock(partner(s,pos),s.setValue(SIDE,ChestType.RIGHT),3);
    }
    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState s){
        return s.getValue(SIDE)==ChestType.RIGHT ? null:new Rack(pos,s);
    }
    @Override protected void onRemove(BlockState s,Level level,BlockPos pos,BlockState next,boolean moving){
        if(!s.is(next.getBlock()) && !level.isClientSide){
            if(level.getBlockEntity(pos) instanceof Rack rack)Containers.dropContents(level,pos,rack.display);
            if(s.getValue(SIDE)!=ChestType.SINGLE){
                var other=partner(s,pos);
                if(level.getBlockState(other)==s.setValue(SIDE,s.getValue(SIDE).getOpposite()))level.removeBlock(other,false);
            }
        }
        super.onRemove(s,level,pos,next,moving);
    }
    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        var root=state.getValue(SIDE)==ChestType.RIGHT ? partner(state,pos):pos;
        if (!level.isClientSide && level.getBlockEntity(root) instanceof Rack rack && rack.valid(player,this))
            player.openMenu(new SimpleMenuProvider((id,inv,p) -> tempering(state)
                    ? new BladeTempering.Menu(id,inv,rack):new Menu(id,inv,ContainerLevelAccess.create(level,root)),getName()));
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    public static final class Rack extends BlockEntity {
        final SimpleContainer display=new SimpleContainer(1);
        private final class Buffer extends EnergyStorage {
            Buffer(){super(30000,4000,0);}
            @Override public int receiveEnergy(int amount,boolean simulate){
                int accepted=super.receiveEnergy(Math.max(0,amount),simulate);
                if(!simulate && accepted>0)setChanged();
                return accepted;
            }
            void load(int value){energy=Math.clamp(value,0,capacity);}
            boolean spend(int amount){
                if(amount<=0 || amount>energy)return false;
                energy-=amount;
                setChanged();
                return true;
            }
        }
        private final Buffer power=new Buffer();
        DataSlot meter(){
            return new DataSlot(){
                public int get(){return power.getEnergyStored();}
                public void set(int value){}
            };
        }
        boolean operate(){return power.spend(COST);}
        void charge(){
            if(power.getEnergyStored()==0 || !item().is(NightKatana.SWORD.get()))return;
            int n=NightKatana.battery(item()).receiveEnergy(Math.min(1600,power.getEnergyStored()),false);
            if(power.spend(n))display.setChanged();
        }
        Rack(BlockPos pos,BlockState state){
            super(RACK.get(),pos,state);
            display.addListener(c->{
                if(level==null || level.isClientSide || isRemoved())return;
                setChanged();
                level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),Block.UPDATE_CLIENTS);
            });
        }
        boolean valid(Player p,Block block){
            return !isRemoved() && p.level()==level && getBlockState().is(block) && level.getBlockEntity(worldPosition)==this
                    && p.canInteractWithBlock(worldPosition,4);
        }
        public ItemStack item(){return display.getItem(0);}
        @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider lookup){
            super.saveAdditional(tag,lookup);
            tag.putInt("Energy",power.getEnergyStored());
            if(!item().isEmpty())tag.put("Workpiece",item().save(lookup));
        }
        @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider lookup){
            super.loadAdditional(tag,lookup);
            power.load(tag.getInt("Energy"));
            display.setItem(0,ItemStack.parseOptional(lookup,tag.getCompound("Workpiece")));
        }
        @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup){
            return saveWithoutMetadata(lookup);
        }
        @Override public net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket getUpdatePacket(){
            return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
        }
        @Override public void onDataPacket(net.minecraft.network.Connection connection,
                net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket packet,HolderLookup.Provider lookup){
            loadAdditional(packet.getTag(),lookup);
        }
    }

    public static final class Menu extends AbstractContainerMenu {
        // Slot order is shared by the wire protocol, the socket labels and quick moves.
        private static final int[] X={10,216,43,216,115,18};
        private static final int[] Y={7,38,38,126,38,126};
        private static final NightKatana.Build[] OPTIONS={
                new NightKatana.Build(false,false,NightKatana.Fitting.GALE,NightKatana.Fitting.STORM,NightKatana.Fitting.MOON),
                new NightKatana.Build(true,true,NightKatana.Fitting.FOCUS,NightKatana.Fitting.IRON,NightKatana.Fitting.LIFE)};
        public static ItemStack option(int part,int variant) {
            if (variant==3) return part==2?PhaseBlade.GRIP.toStack():ItemStack.EMPTY;
            if (variant<2) return OPTIONS[variant].component(part);
            return switch(part) {
                case 1 -> NightKatana.SPIRIT.toStack();
                case 2 -> NightKatana.LOOT.toStack();
                case 4 -> NightKatana.Fitting.PURE.stack();
                case 5 -> NightKatana.Fitting.WITHER.stack();
                default -> ItemStack.EMPTY;
            };
        }
        public static int choose(int part,int variant) { return variant==3 ? 36 : variant==2 ? 30+part : 10+(part-1)*2+variant; }
        private final ContainerLevelAccess access;
        private final SimpleContainer inputs=new SimpleContainer(6);
        private final SimpleContainer blade;
        private final Rack rack;
        private final DataSlot power;
        public int energy(){return power.get();}
        Menu(int id,Inventory inv,ContainerLevelAccess access) {
            super(MENU.get(),id);
            this.access=access;
            rack=access.evaluate((l,pos)->(Rack)l.getBlockEntity(pos)).orElse(null);
            power=addDataSlot(rack==null ? DataSlot.standalone():rack.meter());
            blade=rack==null ? new SimpleContainer(1):rack.display;
            for (int i=0;i<inputs.getContainerSize();i++) {
                int index=i;
                addSlot(new Slot(index==0 ? blade:inputs,index,X[i],Y[i]) {
                    @Override public int getMaxStackSize() { return 1; }
                    @Override public boolean mayPlace(ItemStack stack) {
                        return switch(index) {
                            case 0 -> stack.is(NightKatana.SWORD.get());
                            case 1,2 -> BladeTempering.slot(stack)==index;
                            default -> NightKatana.Fitting.of(stack).slot==index;
                        };
                    }
                });
            }
            for (int i=0;i<36;i++) addSlot(new Slot(inv,(i+9)%36,10+i%9*18,154+i/9*18+(i>=27 ? 4:0)));
        }
        public boolean hasSword() { return !blade.getItem(0).isEmpty(); }
        public ItemStack mounted(int part) { return BladeTempering.component(blade.getItem(0),part); }
        public ItemStack displayed(int part) {
            var pending=inputs.getItem(part);
            return pending.isEmpty() ? mounted(part) : pending;
        }
        public NightKatana.Build installed() { return NightKatana.Build.read(blade.getItem(0)); }
        public NightKatana.Build preview() { return build(0); }
        private NightKatana.Build build(int remove) {
            var base=NightKatana.Build.read(blade.getItem(0));
            ItemStack blade=inputs.getItem(1), grip=inputs.getItem(2);
            var parts=new NightKatana.Fitting[3];
            for (int i=3;i<6;i++) {
                var pending=inputs.getItem(i);
                parts[i-3]=remove==i ? NightKatana.Fitting.NONE :
                        remove==0 && !pending.isEmpty() ? NightKatana.Fitting.of(pending) : base.fitting(i);
            }
            boolean swap=remove==0 && !blade.isEmpty();
            return new NightKatana.Build(swap ? blade.getItem():base.blade(),
                    remove!=0 || grip.isEmpty() ? base.grip():grip.getItem(),parts[0],parts[1],parts[2],
                    swap ? Lingdie.Look.read(CatalogueEquipment.getData(blade)):base.look());
        }
        public boolean ready() {
            boolean blade=!inputs.getItem(1).isEmpty(), grip=!inputs.getItem(2).isEmpty();
            if (!hasSword()) return blade && grip;
            for (int i=1;i<6;i++) if (!inputs.getItem(i).isEmpty()) return true;
            return false;
        }
        public Lingdie.Look wornLook=Lingdie.Look.NATIVE;
        public boolean selectLook(Player p,Lingdie.Look look) {
            if(!stillValid(p) || p.level().isClientSide || !getCarried().isEmpty() || !preview().spirit() || !look.valid())return false;
            var target=inputs.getItem(1).isEmpty() ? blade.getItem(0):inputs.getItem(1);
            if(rack==null || !rack.operate())return false;
            var data=CatalogueEquipment.getData(target);
            look.write(data);
            CatalogueEquipment.setData(target,data);
            blade.setChanged();
            broadcastChanges();
            return true;
        }
        @Override public boolean clickMenuButton(Player p,int button) {
            if (!stillValid(p) || p.level().isClientSide || !getCarried().isEmpty()) return false;
            if(button==30 && preview().spirit() && p instanceof net.minecraft.server.level.ServerPlayer server){
                var type=net.neoforged.neoforge.registries.NeoForgeRegistries.ATTACHMENT_TYPES.get(
                        net.minecraft.resources.ResourceLocation.parse("yes_steve_model:model_id"));
                if(type!=null && p.getExistingDataOrNull(type) instanceof net.neoforged.neoforge.common.util.INBTSerializable<?> state
                        && state.serializeNBT(p.registryAccess()) instanceof CompoundTag saved) {
                    var look=new Lingdie.Look(saved.getString("model_id"),saved.getString("select_texture"));
                    if(!look.equals(Lingdie.Look.NATIVE) && look.valid()) {
                        net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(server,new Lingdie.SelectLook(containerId,look));
                        return true;
                    }
                }
                return false;
            }
            if (button>=10 && button<=20 || button>=31 && button<=36 && button!=33) {
                int part=button==36 ? 2 : button>=31 ? button-30 : button==20 ? 5 : 1+(button-10)/2;
                Item wanted=option(part,button==36 ? 3 : button>=20 ? 2 : button%2).getItem();
                if (displayed(part).is(wanted) || mounted(part).is(wanted)) return false;
                for (int i=0;i<36;i++) {
                    var inv=p.getInventory();
                    if (!inv.getItem(i).is(wanted)) continue;
                    ItemStack previous=inputs.getItem(part);
                    inputs.setItem(part,inv.removeItem(i,1));
                    if (!previous.isEmpty()) inv.placeItemBackInInventory(previous);
                    broadcastChanges();
                    return true;
                }
                return false;
            }
            if (button>=21 && button<=25) {
                ItemStack pending=inputs.removeItem(button-20,1);
                if (pending.isEmpty()) return false;
                p.getInventory().placeItemBackInInventory(pending);
                broadcastChanges();
                return true;
            }
            var sword=blade.getItem(0);
            var old=installed();
            if (button!=0) {
                if (button<3 || button>5 || !sword.is(NightKatana.SWORD.get()) || old.fitting(button)==NightKatana.Fitting.NONE) return false;
                var removed=mounted(button);
                if(rack==null || !rack.operate())return false;
                build(button).write(sword);
                BladeTempering.set(sword,button,0);
                blade.setChanged();
                p.getInventory().placeItemBackInInventory(removed);
                broadcastChanges();
                return true;
            }
            if (!ready() || rack==null || !rack.operate()) return false;
            var build=preview();
            boolean fresh=sword.isEmpty();
            if (fresh) {
                sword=new ItemStack(NightKatana.SWORD.get());
                NightKatana.setPower(sword,0);
            }
            for (int i=1;i<6;i++) {
                var next=inputs.removeItem(i,1);
                if(next.isEmpty())continue;
                if(i==1) {
                    var data=CatalogueEquipment.getData(sword);
                    data.remove("Souls");
                    CatalogueEquipment.setData(sword,data);
                }
                if(!fresh){
                    var back=mounted(i);
                    if(!back.isEmpty())p.getInventory().placeItemBackInInventory(back);
                }
                BladeTempering.set(sword,i,BladeTempering.rank(next,i));
            }
            build.write(sword);
            blade.setItem(0,sword);
            broadcastChanges();
            return true;
        }
        @Override public ItemStack quickMoveStack(Player p,int index) {
            Slot slot=slots.get(index);
            if (!slot.hasItem()) return ItemStack.EMPTY;
            ItemStack item=slot.getItem(), original=item.copy();
            if (!(index<6 ? moveItemStackTo(item,6,42,true) : moveItemStackTo(item,0,6,false))) return ItemStack.EMPTY;
            if (item.isEmpty()) slot.setByPlayer(ItemStack.EMPTY); else slot.setChanged();
            slot.onTake(p,item);
            return original;
        }
        @Override public boolean stillValid(Player p) { return rack!=null ? rack.valid(p,BLOCK.get()):access==ContainerLevelAccess.NULL; }
        @Override public void removed(Player p) {
            super.removed(p);
            access.execute((l,pos) -> clearContainer(p,inputs));
        }
    }
}
