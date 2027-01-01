package cn.starfall.blueprint;

import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.*;
import net.neoforged.neoforge.energy.*;
import net.neoforged.neoforge.registries.*;

public final class ChargeStand extends Block implements EntityBlock {
    static final DeferredBlock<ChargeStand> BLOCK=StarfallBlueprint.BLOCKS.register("charge_stand",ChargeStand::new);
    static final DeferredItem<BlockItem> ITEM=StarfallBlueprint.ITEMS.registerSimpleBlockItem(BLOCK);
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<Station>> TYPE=StarfallBlueprint.ENTITIES.register(
            "charge_stand",()->BlockEntityType.Builder.of(Station::new,BLOCK.get()).build(null));
    private static final VoxelShape SHAPE=box(0,0,0,16,12,16);
    private ChargeStand(){super(Properties.of().strength(3.5f).noOcclusion().lightLevel(s->6));}
    static void register(IEventBus bus) {
        bus.addListener((RegisterCapabilitiesEvent e)->e.registerBlockEntity(Capabilities.EnergyStorage.BLOCK,
                TYPE.get(),(station,side)->station.power));
    }
    @Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context){return SHAPE;}
    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state){return new Station(pos,state);}
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level world,BlockState state,BlockEntityType<T> type) {
        return world.isClientSide || type!=TYPE.get()?null:(l,p,s,be)->((Station)be).charge();
    }
    @Override protected ItemInteractionResult useItemOn(ItemStack held,BlockState state,Level world,BlockPos pos,
            Player player,InteractionHand hand,BlockHitResult result) {
        if (hand!=InteractionHand.MAIN_HAND || player.isSpectator()) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (!world.isClientSide && world.mayInteract(player,pos) && world.getBlockEntity(pos) instanceof Station station) {
            if (!station.item.isEmpty() && held.isEmpty()) {
                player.setItemInHand(hand,station.item);
                station.item=ItemStack.EMPTY;
                station.sync();
            } else if (station.item.isEmpty() && !held.isEmpty()) {
                var port=held.getCapability(Capabilities.EnergyStorage.ITEM);
                if (port!=null && port.canReceive()) {
                    station.item=held.split(1);
                    station.sync();
                } else player.displayClientMessage(Esper.label("stand_invalid"),true);
            }
            if (!station.item.isEmpty() || held.isEmpty()) player.displayClientMessage(station.status(),true);
        }
        return ItemInteractionResult.sidedSuccess(world.isClientSide);
    }
    @Override protected void onRemove(BlockState state,Level world,BlockPos pos,BlockState next,boolean moving) {
        if (!state.is(next.getBlock()) && !world.isClientSide && world.getBlockEntity(pos) instanceof Station station) {
            popResource(world,pos,station.item);
            station.item=ItemStack.EMPTY;
        }
        super.onRemove(state,world,pos,next,moving);
    }
    public static final class Station extends BlockEntity {
        private ItemStack item=ItemStack.EMPTY;
        public ItemStack item(){return item;}
        final Buffer power=new Buffer();
        final class Buffer extends EnergyStorage {
            Buffer(){super(250000,8192,0);}
            @Override public int receiveEnergy(int amount,boolean simulate) {
                int added=super.receiveEnergy(Math.max(0,amount),simulate);
                if (added>0 && !simulate) setChanged();
                return added;
            }
            void load(int value){energy=Math.clamp(value,0,capacity);}
        }
        Station(BlockPos pos,BlockState state){super(TYPE.get(),pos,state);}
        Component status(){
            var port=item.getCapability(Capabilities.EnergyStorage.ITEM);
            var label=Component.literal("FE  "+power.getEnergyStored()+" / "+power.getMaxEnergyStored());
            if (port!=null) label.append("   |   ").append(item.getHoverName()).append("  "+port.getEnergyStored()+" / "+port.getMaxEnergyStored());
            return label;
        }
        void charge() {
            if (item.isEmpty() || power.getEnergyStored()==0) return;
            var port=item.getCapability(Capabilities.EnergyStorage.ITEM);
            if (port==null || !port.canReceive()) return;
            int budget=Math.min(4000,power.getEnergyStored());
            int paid=Math.clamp(port.receiveEnergy(budget,false),0,budget);
            if (paid==0) return;
            power.load(power.getEnergyStored()-paid);
            if (level.getGameTime()%5==0 || port.getEnergyStored()>=port.getMaxEnergyStored() || power.getEnergyStored()==0) sync();
            else setChanged();
        }
        void sync() {
            setChanged();
            level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),Block.UPDATE_CLIENTS);
        }
        @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider registries) {
            super.saveAdditional(tag,registries);
            tag.putInt("FE",power.getEnergyStored());
            if (!item.isEmpty()) tag.put("Device",item.save(registries));
        }
        @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider registries) {
            super.loadAdditional(tag,registries);
            power.load(tag.getInt("FE"));
            item=ItemStack.parseOptional(registries,tag.getCompound("Device"));
        }
        @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup){return saveWithoutMetadata(lookup);}
        @Override public ClientboundBlockEntityDataPacket getUpdatePacket(){return ClientboundBlockEntityDataPacket.create(this);}
    }
}
