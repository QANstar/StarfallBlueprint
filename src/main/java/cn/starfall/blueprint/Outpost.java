package cn.starfall.blueprint;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.registries.*;

public final class Outpost extends Block {
    static final DeferredBlock<Outpost> BLOCK = StarfallBlueprint.BLOCKS.register("outpost_terminal",
            () -> new Outpost(Properties.of().strength(4, 12).pushReaction(PushReaction.BLOCK).noOcclusion()));
    static final DeferredItem<BlockItem> ITEM = StarfallBlueprint.ITEMS.registerSimpleBlockItem(BLOCK);
    public static final DeferredHolder<MenuType<?>,MenuType<Menu>> MENU = StarfallBlueprint.MENUS.register("outpost_terminal",
            () -> new MenuType<>((id, inv) -> new Menu(id, null, null), net.minecraft.world.flag.FeatureFlags.DEFAULT_FLAGS));

    private Outpost(Properties properties) { super(properties); }

    private static final class Zone {
        final BlockPos center;
        UUID owner;
        int radius = 32;
        boolean allow;
        Zone(BlockPos pos) { center = pos.immutable(); }
        boolean editable(Player player) {
            return player.mayBuild() && (owner == null || owner.equals(player.getUUID()) || player.hasPermissions(2));
        }
    }

    // Keep protection active across chunk boundaries without loading the terminal chunk.
    private static final class Zones extends SavedData {
        final Map<BlockPos, Zone> all = new HashMap<>();
        final Map<Long, List<Zone>> chunks = new HashMap<>();
        void rebuild() {
            chunks.clear();
            for (Zone z : all.values()) {
                if (z.allow) continue;
                int x = z.center.getX(), s = z.center.getZ(), r = z.radius;
                for (int i=(x-r)>>4; i<=(x+r)>>4; i++)
                    for (int j=(s-r)>>4; j<=(s+r)>>4; j++)
                        chunks.computeIfAbsent(ChunkPos.asLong(i,j), k -> new ArrayList<>()).add(z);
            }
            setDirty();
        }
        static Zones load(CompoundTag tag, HolderLookup.Provider lookup) {
            Zones data = new Zones();
            for (Tag entry : tag.getList("Zones", Tag.TAG_COMPOUND)) {
                CompoundTag t = (CompoundTag) entry;
                Zone z = new Zone(BlockPos.of(t.getLong("Center")));
                z.radius = Math.clamp(t.getInt("Radius"), 8, 128);
                z.allow = t.getBoolean("Allow");
                if (t.hasUUID("Owner")) z.owner = t.getUUID("Owner");
                data.all.put(z.center, z);
            }
            data.rebuild();
            return data;
        }
        @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
            ListTag list = new ListTag();
            for (Zone z : all.values()) {
                CompoundTag t = new CompoundTag();
                t.putLong("Center",z.center.asLong());
                t.putInt("Radius",z.radius);
                t.putBoolean("Allow",z.allow);
                if (z.owner != null) t.putUUID("Owner",z.owner);
                list.add(t);
            }
            tag.put("Zones",list);
            return tag;
        }
    }

    private static Zones zones(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new SavedData.Factory<>(Zones::new, Zones::load), "starfall_outposts");
    }

    public static boolean allows(Level level, BlockPos pos) {
        if (!(level instanceof ServerLevel server)) return true;
        var nearby = zones(server).chunks.get(ChunkPos.asLong(pos));
        if (nearby != null) for (Zone z : nearby)
            if (pos.distSqr(z.center) <= z.radius * z.radius) return false;
        return true;
    }

    @Override protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        super.onPlace(state,level,pos,old,moving);
        if (level instanceof ServerLevel server && !old.is(this)) {
            Zones data = zones(server);
            data.all.put(pos.immutable(),new Zone(pos));
            data.rebuild();
        }
    }

    @Override public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        if (level instanceof ServerLevel server && placer instanceof Player player) {
            Zones data = zones(server);
            data.all.computeIfAbsent(pos.immutable(),Zone::new).owner = player.getUUID();
            data.rebuild();
        }
    }

    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (level instanceof ServerLevel server && !next.is(this)) {
            Zones data = zones(server);
            data.all.remove(pos);
            data.rebuild();
        }
        super.onRemove(state,level,pos,next,moving);
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level instanceof ServerLevel server) {
            Zone z = zones(server).all.get(pos);
            if (z != null) player.openMenu(new SimpleMenuProvider((id,inv,p) -> menu(id,server,pos),getName()));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    static Menu menu(int id, ServerLevel level, BlockPos pos) {
        return new Menu(id,level,zones(level).all.get(pos));
    }

    public static final class Menu extends AbstractContainerMenu {
        private final ServerLevel level;
        private final Zone zone;
        private final ContainerData data = new SimpleContainerData(2);
        private Menu(int id, ServerLevel level, Zone zone) {
            super(MENU.get(),id);
            this.zone = zone;
            this.level = level;
            addDataSlots(data);
            sync();
        }
        private void sync() {
            if (zone == null) return;
            data.set(0,zone.radius);
            data.set(1,zone.allow ? 1 : 0);
        }
        @Override public void broadcastChanges() { sync(); super.broadcastChanges(); }
        public int radius() { return data.get(0); }
        public boolean allowed() { return data.get(1) != 0; }
        @Override public boolean stillValid(Player player) {
            return zone == null || player.level() == level && zones(level).all.get(zone.center) == zone
                    && player.canInteractWithBlock(zone.center, 1) && level.getBlockState(zone.center).is(BLOCK.get());
        }
        @Override public boolean clickMenuButton(Player player, int button) {
            if (zone == null || !stillValid(player) || !zone.editable(player) || !level.mayInteract(player,zone.center)) return false;
            switch (button) {
                case 0 -> zone.allow = !zone.allow;
                case 1,2 -> zone.radius = Math.clamp(zone.radius + (button == 1 ? -8 : 8), 8, 128);
                default -> { return false; }
            }
            zones(level).rebuild();
            broadcastChanges();
            return true;
        }
        @Override public ItemStack quickMoveStack(Player player, int slot) { return ItemStack.EMPTY; }
    }

    // Only explosions initiated by our missiles participate, including player-attributed air strikes.
    private static final ThreadLocal<net.minecraft.world.entity.Entity> SOURCE = new ThreadLocal<>();
    static void explode(Level level, net.minecraft.world.entity.Entity source, double x, double y, double z,
                        float strength, Level.ExplosionInteraction mode) {
        var old = SOURCE.get();
        SOURCE.set(source);
        try { level.explode(source,x,y,z,strength,mode); }
        finally { if (old == null) SOURCE.remove(); else SOURCE.set(old); }
    }
    static void register() {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(Outpost::detonate);
    }
    private static void detonate(ExplosionEvent.Detonate event) {
        if(SOURCE.get() instanceof BlackDogMissile missile && event.getExplosion().getDirectSourceEntity()==missile
                && missile.getOwner() instanceof BlackFinger boss){
            event.getAffectedEntities().removeIf(e->e instanceof BlackDogSoldier || e instanceof BlackDogMissile || e instanceof BlackDogDrone);
            event.getAffectedBlocks().removeIf(p->!boss.canBreach(p));
        }
        if (SOURCE.get() != null && event.getExplosion().getDirectSourceEntity() == SOURCE.get())
            event.getAffectedBlocks().removeIf(p -> !allows(event.getLevel(),p));
    }
}
