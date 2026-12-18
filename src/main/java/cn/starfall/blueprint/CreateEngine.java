package cn.starfall.blueprint;

import com.simibubi.create.content.kinetics.base.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.*;
import net.neoforged.neoforge.energy.EnergyStorage;
import net.neoforged.neoforge.registries.*;

public final class CreateEngine {
    public static final int BUFFER = 16384;
    public static final DeferredBlock<Motor> BLOCK = StarfallBlueprint.BLOCKS.register("electric_engine",
            () -> new Motor(Block.Properties.of().strength(4, 12).noOcclusion()));
    static final DeferredItem<BlockItem> ITEM = StarfallBlueprint.ITEMS.registerSimpleBlockItem(BLOCK);
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<Drive>> TYPE =
            StarfallBlueprint.ENTITIES.register("electric_engine", () -> BlockEntityType.Builder.of(Drive::new,BLOCK.get()).build(null));
    public static final DeferredHolder<MenuType<?>,MenuType<Menu>> MENU = StarfallBlueprint.MENUS.register("electric_engine",
            () -> new MenuType<>((id,inv) -> new Menu(id,inv,null), net.minecraft.world.flag.FeatureFlags.DEFAULT_FLAGS));

    static void register(IEventBus bus) {
        bus.addListener((RegisterCapabilitiesEvent e) -> e.registerBlockEntity(Capabilities.EnergyStorage.BLOCK,
                TYPE.get(), (drive, side) -> drive.port));
    }

    public static final class Motor extends DirectionalKineticBlock implements EntityBlock {
        Motor(Properties properties) { super(properties); }
        @Override public Direction.Axis getRotationAxis(BlockState state) { return state.getValue(FACING).getAxis(); }
        @Override public boolean hasShaftTowards(LevelReader l, BlockPos p, BlockState s, Direction face) {
            return s.getValue(FACING) == face;
        }
        @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new Drive(pos,state); }
        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState s, BlockEntityType<T> type) {
            return type == TYPE.get() ? (l,p,state,be) -> ((Drive)be).tick() : null;
        }
        @Override public InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (!level.isClientSide && level.getBlockEntity(pos) instanceof Drive drive)
                player.openMenu(new SimpleMenuProvider((id,inv,p) -> new Menu(id,inv,drive),getName()));
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        @Override public void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
            if (!state.is(next.getBlock()) && !moving && !level.isClientSide && level.getBlockEntity(pos) instanceof Drive drive)
                Containers.dropContents(level,pos,drive.cell);
            super.onRemove(state,level,pos,next,moving);
        }
    }

    public static final class Drive extends GeneratingKineticBlockEntity {
        private int rpm = 32, output;
        private final SimpleContainer cell = new SimpleContainer(1);
        private final Buffer port = new Buffer();
        private final class Buffer extends EnergyStorage {
            Buffer() { super(BUFFER, 2048, 0); }
            @Override public int receiveEnergy(int amount, boolean simulate) {
                int accepted = super.receiveEnergy(Math.max(amount,0),simulate);
                if (!simulate && accepted > 0) setChanged();
                return accepted;
            }
            void restore(int value) { energy = Math.clamp(value,0,BUFFER); }
        }
        public Drive(BlockPos pos, BlockState state) {
            super(TYPE.get(),pos,state);
            cell.addListener(c -> setChanged());
        }
        @Override public float getGeneratedSpeed() { return convertToDirection(output,getBlockState().getValue(Motor.FACING)); }
        @Override public float calculateAddedStressCapacity() { return lastCapacityProvided = 32; }
        @Override public float calculateStressApplied() { return lastStressApplied = 0; }
        @Override public void tick() {
            super.tick();
            if (level.isClientSide || isRemoved()) return;
            int cost = Math.abs(rpm);
            if (cost > 0 && port.getEnergyStored() < cost && PowerCell.accepts(cell.getItem(0))) {
                var battery = CatalogueEquipment.energy(cell.getItem(0));
                port.receiveEnergy(battery.extractEnergy(cost - port.getEnergyStored(),false),false);
            }
            int next = port.getEnergyStored() >= cost ? rpm : 0;
            if (next != 0) {
                port.restore(port.getEnergyStored()-cost);
                setChanged();
            }
            // Assembly can restore our requested output while Create clears the old shaft network.
            if (next != output || !hasSource() && getTheoreticalSpeed() != getGeneratedSpeed()) {
                output = next;
                updateGeneratedRotation();
                sendData();
                setChanged();
            }
        }
        @Override protected void write(CompoundTag t, HolderLookup.Provider lookup, boolean packet) {
            super.write(t,lookup,packet);
            t.putInt("RPM",rpm);
            t.putInt("Output",output);
            t.putInt("Buffer",port.getEnergyStored());
            if (!cell.isEmpty()) t.put("Cell",cell.getItem(0).save(lookup));
        }
        @Override protected void read(CompoundTag t, HolderLookup.Provider lookup, boolean packet) {
            super.read(t,lookup,packet);
            rpm = Math.clamp(t.getInt("RPM"),-256,256);
            output = Math.clamp(t.getInt("Output"),-256,256);
            port.restore(t.getInt("Buffer"));
            cell.setItem(0,ItemStack.parseOptional(lookup,t.getCompound("Cell")));
        }
    }

    public static final class Menu extends AbstractContainerMenu {
        private final Drive drive;
        private final ContainerData data = new SimpleContainerData(3);
        Menu(int id, Inventory inv, Drive drive) {
            super(MENU.get(),id);
            this.drive = drive;
            addDataSlots(data);
            addSlot(new Slot(drive == null ? new SimpleContainer(1) : drive.cell,0,10,38) {
                @Override public boolean mayPlace(ItemStack stack) { return PowerCell.accepts(stack); }
            });
            for (int i=0; i<27; i++) addSlot(new Slot(inv,i+9,8+i%9*18,97+i/9*18));
            for (int i=0; i<9; i++) addSlot(new Slot(inv,i,8+i*18,155));
            sync();
        }
        private void sync() {
            if (drive == null) return;
            data.set(0,drive.rpm);
            data.set(1,drive.isOverStressed() ? 0 : drive.output);
            data.set(2,drive.port.getEnergyStored());
        }
        @Override public void broadcastChanges() { sync(); super.broadcastChanges(); }
        public int rpm() { return data.get(0); }
        public int output() { return data.get(1); }
        public int energy() { return data.get(2); }
        @Override public boolean stillValid(Player player) {
            return drive == null || Container.stillValidBlockEntity(drive,player);
        }
        @Override public boolean clickMenuButton(Player player, int id) {
            if (drive == null || !stillValid(player) || !player.mayBuild() || !player.level().mayInteract(player,drive.getBlockPos())) return false;
            int rpm = drive.rpm;
            drive.rpm = Math.clamp(switch(id) {
                case 0 -> rpm-16;
                case 1 -> rpm-1;
                case 2 -> 0;
                case 3 -> rpm+1;
                case 4 -> rpm+16;
                case 5 -> -rpm;
                default -> rpm;
            },-256,256);
            drive.setChanged();
            broadcastChanges();
            return drive.rpm != rpm;
        }
        @Override public ItemStack quickMoveStack(Player player, int index) {
            Slot slot = slots.get(index);
            ItemStack stack = slot.getItem(), original = stack.copy();
            if (!(index == 0 ? moveItemStackTo(stack,1,37,true) : moveItemStackTo(stack,0,1,false))) return ItemStack.EMPTY;
            if (stack.isEmpty()) slot.set(ItemStack.EMPTY); else slot.setChanged();
            slot.onTake(player,stack);
            return original;
        }
    }
}
