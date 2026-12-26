package cn.starfall.blueprint;

import com.mojang.serialization.MapCodec;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.items.*;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.*;

public final class WirelessPort extends BaseEntityBlock {
    static final DeferredBlock<WirelessPort> BLOCK = StarfallBlueprint.BLOCKS.register("wireless_port",
            () -> new WirelessPort(Properties.of().strength(3, 8)));
    static final DeferredItem<BlockItem> ITEM = StarfallBlueprint.ITEMS.registerSimpleBlockItem(BLOCK);
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<Port>> ENTITY = StarfallBlueprint.ENTITIES.register(
            "wireless_port", () -> BlockEntityType.Builder.of(Port::new, BLOCK.get()).build(null));
    public static final DeferredHolder<MenuType<?>,MenuType<Menu>> MENU = StarfallBlueprint.MENUS.register(
            "wireless_port", () -> IMenuTypeExtension.create((id, inv, buf) ->
                    new Menu(id, null, buf.readUtf(128), buf.readBoolean())));

    static void register(IEventBus bus) {
        bus.addListener((RegisterPayloadHandlersEvent e) -> e.registrar("1").playToServer(
                Configure.TYPE, Configure.CODEC, (msg, ctx) -> ctx.enqueueWork(() -> {
                    Player p = ctx.player();
                    if (!(p.containerMenu instanceof Menu m) || m.containerId != msg.id || !m.stillValid(p)) return;
                    String key = msg.marker == -2 ? m.key : channel(msg.text, msg.marker, p.getInventory());
                    if (key == null || (msg.marker == -2 && !key.startsWith("i:"))) return;
                    m.port.configure(key, msg.output);
                    p.closeContainer();
                })));
    }

    static String channel(String text, int marker, Inventory inv) {
        if (marker == -1) {
            String name = text.strip();
            if (name.isEmpty()) return "";
            return name.length() <= 40 && net.minecraft.util.StringUtil.filterText(name).equals(name) ? "t:" + name : null;
        }
        if (marker < 0 || marker >= 36 || inv.getItem(marker).isEmpty()) return null;
        return "i:" + BuiltInRegistries.ITEM.getKey(inv.getItem(marker).getItem());
    }

    public record Configure(int id, String text, int marker, boolean output) implements CustomPacketPayload {
        static final Type<Configure> TYPE = new Type<>(StarfallBlueprint.id("wireless_config"));
        static final StreamCodec<RegistryFriendlyByteBuf,Configure> CODEC = StreamCodec.of((buf, m) -> {
            buf.writeVarInt(m.id); buf.writeUtf(m.text,40); buf.writeInt(m.marker); buf.writeBoolean(m.output);
        }, buf -> new Configure(buf.readVarInt(), buf.readUtf(40), buf.readInt(), buf.readBoolean()));
        public Type<Configure> type() { return TYPE; }
    }

    private WirelessPort(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(BlockStateProperties.POWERED, false));
    }
    @Override protected MapCodec<? extends BaseEntityBlock> codec() { return simpleCodec(WirelessPort::new); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(BlockStateProperties.POWERED); }
    @Override protected RenderShape getRenderShape(BlockState s) { return RenderShape.MODEL; }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState s) { return new Port(pos,s); }
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l, BlockState s, BlockEntityType<T> t) {
        return l.isClientSide ? null : createTickerHelper(t, ENTITY.get(), (level,pos,state,port) -> {
            if (level.getGameTime() % 8 == 0) port.transfer();
        });
    }
    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player p, BlockHitResult hit) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof Port port && p.mayBuild())
            p.openMenu(new SimpleMenuProvider((id,inv,player) -> new Menu(id, port, port.key, port.output), getName()),
                    buf -> { buf.writeUtf(port.key,128); buf.writeBoolean(port.output); });
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
    @Override protected void onRemove(BlockState state, Level l, BlockPos pos, BlockState next, boolean moving) {
        if (!state.is(next.getBlock()) && l.getBlockEntity(pos) instanceof Port port)
            Containers.dropItemStack(l,pos.getX(),pos.getY(),pos.getZ(),port.buffer.getStackInSlot(0));
        super.onRemove(state,l,pos,next,moving);
    }

    public static final class Menu extends AbstractContainerMenu {
        final Port port;
        public final String key;
        public final boolean output;
        private final DataSlot cargo = DataSlot.standalone();
        private final DataSlot receivers = DataSlot.standalone();
        Menu(int id, Port port, String key, boolean output) {
            super(MENU.get(),id);
            this.port = port; this.key = key; this.output = output;
            addDataSlot(cargo);
            addDataSlot(receivers);
        }
        public int cargo() { return cargo.get(); }
        public int receivers() { return receivers.get(); }
        @Override public void broadcastChanges() {
            if (port!=null) {
                cargo.set(port.buffer.getStackInSlot(0).getCount());
                receivers.set(Port.RECEIVERS.getOrDefault(port.getLevel(),Map.of()).getOrDefault(key,Set.of()).size());
            }
            super.broadcastChanges();
        }
        @Override public boolean stillValid(Player p) {
            return port == null || (p.mayBuild() && !port.isRemoved() && key.equals(port.key) && output==port.output && p.level() == port.getLevel()
                    && p.canInteractWithBlock(port.getBlockPos(), 4));
        }
        @Override public ItemStack quickMoveStack(Player p,int slot) { return ItemStack.EMPTY; }
    }

    public static final class Port extends BlockEntity {
        // Only loaded receivers are indexed. Coordinates never retain a closed world.
        static final Map<Level,Map<String,Set<BlockPos>>> RECEIVERS = new WeakHashMap<>();
        String key = "";
        boolean output;
        int cursor;
        final ItemStackHandler buffer = new ItemStackHandler(1) {
            @Override protected void onContentsChanged(int slot) { setChanged(); }
        };
        final IItemHandler access = new IItemHandler() {
            public int getSlots() { return 1; }
            public int getSlotLimit(int slot) { return buffer.getSlotLimit(slot); }
            public ItemStack getStackInSlot(int slot) { return buffer.getStackInSlot(slot); }
            public boolean isItemValid(int slot, ItemStack stack) { return !output && !key.isEmpty(); }
            public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                return isItemValid(slot,stack) ? buffer.insertItem(slot,stack,simulate) : stack;
            }
            public ItemStack extractItem(int slot, int amount, boolean simulate) {
                return output ? buffer.extractItem(slot,amount,simulate) : ItemStack.EMPTY;
            }
        };

        Port(BlockPos pos, BlockState state) { super(ENTITY.get(), pos, state); }
        public String channelKey() { return key; }
        public boolean receiving() { return output; }
        // Only the display belongs on the wire. Cargo and routing remain server-side.
        @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup) {
            var tag=new CompoundTag();
            tag.putString("Channel",key);
            tag.putBoolean("Output",output);
            return tag;
        }
        @Override public net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket getUpdatePacket() {
            return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
        }
        @Override public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider lookup) {
            key=tag.getString("Channel");
            output=tag.getBoolean("Output");
        }
        void configure(String channel, boolean receive) {
            index(false);
            key = channel; output = receive;
            level.setBlockAndUpdate(worldPosition, getBlockState().setValue(BlockStateProperties.POWERED, output));
            index(true);
            setChanged();
            level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),Block.UPDATE_CLIENTS);
        }
        private void index(boolean add) {
            if (!(level instanceof ServerLevel) || !output || key.isEmpty()) return;
            var map = RECEIVERS.computeIfAbsent(level, l -> new HashMap<>());
            if (add) map.computeIfAbsent(key, k -> new LinkedHashSet<>()).add(worldPosition);
            else if (map.containsKey(key) && map.get(key).remove(worldPosition) && map.get(key).isEmpty()) map.remove(key);
        }
        @Override public void onLoad() { super.onLoad(); index(true); }
        @Override public void setRemoved() { index(false); super.setRemoved(); }
        @Override public void onChunkUnloaded() { index(false); super.onChunkUnloaded(); }
        @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
            super.saveAdditional(tag,lookup);
            tag.putString("Channel",key); tag.putBoolean("Output",output);
            tag.put("Cargo",buffer.serializeNBT(lookup));
        }
        @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
            super.loadAdditional(tag,lookup);
            key = tag.getString("Channel"); output = tag.getBoolean("Output");
            if (tag.contains("Cargo")) buffer.deserializeNBT(lookup,tag.getCompound("Cargo"));
        }

        void transfer() {
            if (key.isEmpty() || level.hasNeighborSignal(worldPosition)) return;
            var below = worldPosition.below();
            var storage = level.getBlockEntity(below) instanceof Port ? null :
                    level.getCapability(Capabilities.ItemHandler.BLOCK, below, Direction.UP);
            ItemStack cargo = buffer.getStackInSlot(0);
            if (output) {
                if (storage != null && !cargo.isEmpty())
                    buffer.setStackInSlot(0,ItemHandlerHelper.insertItemStacked(storage,cargo.copy(),false));
                return;
            }
            var peers = RECEIVERS.getOrDefault(level,Map.of()).get(key);
            if (peers == null || peers.isEmpty()) return;
            var positions = new ArrayList<>(peers);
            for (int i=0; i<positions.size(); i++) {
                int n = (cursor+i) % positions.size();
                BlockPos pos = positions.get(n);
                if (!level.hasChunkAt(pos) || !(level.getBlockEntity(pos) instanceof Port dest)
                        || !dest.output || !dest.key.equals(key) || level.hasNeighborSignal(pos)) continue;
                if (cargo.isEmpty() && storage != null) {
                    for (int slot=0; slot<storage.getSlots(); slot++) {
                        var offer = storage.extractItem(slot,16,true);
                        if (offer.isEmpty()) continue;
                        int count = offer.getCount()-dest.buffer.insertItem(0,offer,true).getCount();
                        if (count <= 0) continue;
                        cargo = storage.extractItem(slot,count,false);
                        buffer.setStackInSlot(0,cargo);
                        break;
                    }
                }
                if (cargo.isEmpty()) continue;
                var part = cargo.copyWithCount(Math.min(cargo.getCount(),16));
                int sent = part.getCount()-dest.buffer.insertItem(0,part,false).getCount();
                if (sent > 0) {
                    buffer.extractItem(0,sent,false);
                    cursor = (n+1)%positions.size();
                    return;
                }
            }
        }
    }
}
