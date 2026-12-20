package cn.starfall.blueprint;

import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.capabilities.*;
import net.neoforged.neoforge.energy.EnergyStorage;
import net.neoforged.neoforge.items.wrapper.InvWrapper;
import net.neoforged.neoforge.registries.*;

public final class AirWeapons {
    public enum Kind {
        PULSE("hj_pulse_laser",120,4),
        LANCE("hj_lance_laser",80000,100),
        LAUNCHER("hj_missile_launcher",240,20);

        public final String id;
        public final int cost, interval;
        Kind(String id,int cost,int interval) {
            this.id=id;
            this.cost=cost;
            this.interval=interval;
        }
    }

    static final DeferredBlock<Mount> PULSE = mount(Kind.PULSE);
    static final DeferredBlock<Mount> LANCE = mount(Kind.LANCE);
    static final DeferredBlock<Mount> LAUNCHER = mount(Kind.LAUNCHER);
    static final DeferredHolder<BlockEntityType<?>,BlockEntityType<Gun>> TYPE =
            StarfallBlueprint.ENTITIES.register("air_weapon", () -> BlockEntityType.Builder.of(Gun::new,
                    PULSE.get(),LANCE.get(),LAUNCHER.get()).build(null));
    public static final DeferredHolder<MenuType<?>, MenuType<Menu>> MENU = StarfallBlueprint.MENUS.register("air_weapon",
            () -> new MenuType<>((id,inv)->new Menu(id,inv,null), net.minecraft.world.flag.FeatureFlags.DEFAULT_FLAGS));

    private static DeferredBlock<Mount> mount(Kind kind) {
        var block=StarfallBlueprint.BLOCKS.register(kind.id,()->new Mount(kind));
        Haijia.ITEMS.put(kind.id,StarfallBlueprint.ITEMS.register(kind.id,()->new BlockItem(block.get(),new Item.Properties())));
        return block;
    }

    static void register(IEventBus bus) {
        bus.addListener((RegisterCapabilitiesEvent event)->{
            event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK,TYPE.get(),(gun,side)->gun.input);
            event.registerBlockEntity(Capabilities.ItemHandler.BLOCK,TYPE.get(),(gun,side)->
                    gun.kind()==Kind.LAUNCHER ? new InvWrapper(gun.magazine) : null);
        });
    }

    public static final class Mount extends Block implements EntityBlock {
        static final DirectionProperty FACING=BlockStateProperties.FACING;
        final Kind kind;
        Mount(Kind kind) {
            super(Properties.of().strength(5,15).noOcclusion());
            this.kind=kind;
            registerDefaultState(defaultBlockState().setValue(FACING,Direction.NORTH));
        }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) { builder.add(FACING); }
        @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) {
            return defaultBlockState().setValue(FACING,ctx.getNearestLookingDirection().getOpposite());
        }
        @Override protected BlockState rotate(BlockState state, Rotation rotation) {
            return state.setValue(FACING,rotation.rotate(state.getValue(FACING)));
        }
        @Override protected BlockState mirror(BlockState state,Mirror mirror) {
            return rotate(state,mirror.getRotation(state.getValue(FACING)));
        }
        @Override public BlockEntity newBlockEntity(BlockPos p,BlockState s) { return new Gun(p,s); }
        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l,BlockState s,BlockEntityType<T> type) {
            return !l.isClientSide && type==TYPE.get() ? (level,pos,state,be)->((Gun)be).tick((ServerLevel)level) : null;
        }
        @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit) {
            if (!level.isClientSide && level.getBlockEntity(pos) instanceof Gun gun)
                player.openMenu(new SimpleMenuProvider((id,inv,p)->new Menu(id,inv,gun),getName()));
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        @Override protected void onRemove(BlockState state,Level level,BlockPos pos,BlockState next,boolean moving) {
            if (!next.is(this) && !moving && !level.isClientSide && level.getBlockEntity(pos) instanceof Gun gun)
                Containers.dropContents(level,pos,gun.magazine);
            super.onRemove(state,level,pos,next,moving);
        }
    }

    public static final int CAPACITY=160000;
    static final class Gun extends BlockEntity {
        final SimpleContainer magazine = new SimpleContainer(1) {
            @Override public boolean canPlaceItem(int slot,ItemStack stack) { return isMissile(stack); }
        };
        private final class Input extends EnergyStorage {
            Input() { super(CAPACITY,2048,0); }
            @Override public int receiveEnergy(int amount,boolean simulate) {
                int n=super.receiveEnergy(Math.max(0,amount),simulate);
                if (n>0 && !simulate) setChanged();
                return n;
            }
            void set(int value) { energy=Math.clamp(value,0,CAPACITY); }
        }
        private final Input input=new Input();
        private int cooldown;
        private AirWeaponShot.Bore bore;
        Gun(BlockPos pos,BlockState state) {
            super(TYPE.get(),pos,state);
            magazine.addListener(c->setChanged());
        }
        Kind kind() { return ((Mount)getBlockState().getBlock()).kind; }
        void tick(ServerLevel level) {
            if (cooldown>0) {
                cooldown--;
                setChanged();
            }
            if (bore!=null && bore.advance(level)) bore=null;
            if (cooldown==0 && level.hasNeighborSignal(worldPosition)) fire(level);
        }
        boolean fire(ServerLevel level) {
            Kind kind=kind();
            if (cooldown>0 || bore!=null || input.getEnergyStored()<kind.cost || isRemoved()) return false;
            Vec3 center=Vec3.atCenterOf(worldPosition);
            Vec3 axis=Vec3.atLowerCornerOf(getBlockState().getValue(Mount.FACING).getNormal());
            var ray=ModList.get().isLoaded("sable") ? Airframe.ray(level,center,axis) : new AirWeaponShot(center,axis);
            if (!ray.valid(level)) return false;
            switch (kind) {
                case PULSE -> ray.pulse(level);
                case LANCE -> bore=ray.lance(level);
                case LAUNCHER -> {
                    if (!isMissile(magazine.getItem(0)) || !ray.launch(level)) return false;
                    magazine.removeItem(0,1);
                }
            }
            cooldown=kind.interval;
            input.set(input.getEnergyStored()-kind.cost);
            setChanged();
            return true;
        }
        @Override protected void saveAdditional(CompoundTag t,HolderLookup.Provider lookup) {
            super.saveAdditional(t,lookup);
            t.putInt("Energy",input.getEnergyStored());
            t.putInt("Cooldown",cooldown);
            if (!magazine.isEmpty()) t.put("Missiles",magazine.getItem(0).save(lookup));
        }
        @Override protected void loadAdditional(CompoundTag t,HolderLookup.Provider lookup) {
            super.loadAdditional(t,lookup);
            input.set(t.getInt("Energy"));
            cooldown=Math.clamp(t.getInt("Cooldown"),0,kind().interval);
            var stack=ItemStack.parseOptional(lookup,t.getCompound("Missiles"));
            if (kind()==Kind.LAUNCHER && isMissile(stack)) magazine.setItem(0,stack);
        }
    }

    // Only resolve Sable classes when the optional mod is present. Two points transform
    // both the origin and the forward vector, even for a rolling or inverted airframe.
    private static final class Airframe {
        static AirWeaponShot ray(Level level,Vec3 center,Vec3 axis) {
            var helper=dev.ryanhcode.sable.Sable.HELPER;
            var origin=helper.projectOutOfSubLevel(level,center);
            var next=helper.projectOutOfSubLevel(level,center.add(axis));
            return new AirWeaponShot(origin,next.subtract(origin).normalize());
        }
    }

    static boolean isMissile(ItemStack stack) { return stack.is(Haijia.item(PeregrineEntity.ammoKey(1))); }

    public static final class Menu extends AbstractContainerMenu {
        private final Gun gun;
        private final ContainerData data=new SimpleContainerData(5);
        Menu(int id,Inventory inv,Gun gun) {
            super(MENU.get(),id);
            this.gun=gun;
            addDataSlots(data);
            addSlot(new Slot(gun==null ? new SimpleContainer(1) : gun.magazine,0,150,30) {
                @Override public boolean isActive() { return kind()==Kind.LAUNCHER; }
                @Override public boolean mayPlace(ItemStack s) { return isActive() && isMissile(s); }
            });
            for (int i=0;i<27;i++) addSlot(new Slot(inv,i+9,8+i%9*18,97+i/9*18));
            for (int i=0;i<9;i++) addSlot(new Slot(inv,i,8+i*18,155));
            sync();
        }
        private void sync() {
            if (gun==null) return;
            int energy=gun.input.getEnergyStored();
            data.set(0,gun.kind().ordinal());
            data.set(1,energy&65535);
            data.set(2,energy>>>16);
            data.set(3,gun.cooldown);
            data.set(4,gun.bore==null ? 0 : 1);
        }
        @Override public void broadcastChanges() { sync(); super.broadcastChanges(); }
        public Kind kind() { return Kind.values()[data.get(0)]; }
        public int energy() { return (data.get(1)&65535) | (data.get(2)<<16); }
        public int cooldown() { return data.get(3); }
        public boolean ready() {
            return cooldown()==0 && data.get(4)==0 && energy()>=kind().cost
                    && (kind()!=Kind.LAUNCHER || isMissile(getSlot(0).getItem()));
        }
        @Override public boolean stillValid(Player p) { return gun==null || Container.stillValidBlockEntity(gun,p); }
        @Override public boolean clickMenuButton(Player p,int button) {
            if (button!=0 || gun==null || !stillValid(p) || !p.mayBuild() || !(p.level() instanceof ServerLevel l)
                    || !l.mayInteract(p,gun.getBlockPos())) return false;
            boolean fired=gun.fire(l);
            broadcastChanges();
            return fired;
        }
        @Override public ItemStack quickMoveStack(Player p,int index) {
            Slot slot=slots.get(index);
            ItemStack stack=slot.getItem(), original=stack.copy();
            if (index==0 ? !moveItemStackTo(stack,1,37,true) : !getSlot(0).mayPlace(stack) || !moveItemStackTo(stack,0,1,false))
                return ItemStack.EMPTY;
            if (stack.isEmpty()) slot.set(ItemStack.EMPTY); else slot.setChanged();
            slot.onTake(p,stack);
            return original;
        }
    }
}
