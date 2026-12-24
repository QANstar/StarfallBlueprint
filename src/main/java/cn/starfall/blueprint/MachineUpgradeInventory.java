package cn.starfall.blueprint;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Manually serviced fixed 6-slot upgrade bay (1 module per slot). */
public final class MachineUpgradeInventory implements Container {
    public static final int SLOTS = 6;
    private final IndustryBlockEntity owner;
    private final List<ItemStack> extra = new ArrayList<>();
    private final int[] legacySlots;

    public MachineUpgradeInventory(IndustryBlockEntity owner) {
        this.owner = owner;
        legacySlots = !MachineUpgrades.supports(owner.kind()) ? new int[0]
                : owner.kind().equals("prep") ? new int[]{16, 17, 20, 21, 19}
                : owner.kind().equals("quarry") ? new int[]{16, 17, 20, 21, 18}
                : new int[]{16, 17, 20, 21};
    }

    private int[] legacy() { return legacySlots; }
    private int extraCap() { return Math.max(0, SLOTS - legacy().length); }

    @Override public int getContainerSize() { return MachineUpgrades.supports(owner.kind()) ? SLOTS : 0; }

    @Override public ItemStack getItem(int index) {
        int[] old = legacy();
        if (index < 0 || index >= getContainerSize()) return ItemStack.EMPTY;
        if (index < old.length) return owner.stock.get(old[index]);
        int offset = index - old.length;
        return offset < extra.size() ? extra.get(offset) : ItemStack.EMPTY;
    }

    @Override public void setItem(int index, ItemStack stack) {
        int[] old = legacy();
        if (index < 0 || index >= getContainerSize()) return;
        if (index < old.length) {
            owner.stock.set(old[index], stack);
        } else {
            int offset = index - old.length;
            while (extra.size() <= offset) extra.add(ItemStack.EMPTY);
            extra.set(offset, stack);
        }
        setChanged();
    }

    @Override public ItemStack removeItem(int index, int amount) {
        ItemStack current = getItem(index);
        if (current.isEmpty()) return ItemStack.EMPTY;
        ItemStack result = current.split(amount);
        if (current.isEmpty()) setItem(index, ItemStack.EMPTY);
        else setChanged();
        return result;
    }

    @Override public ItemStack removeItemNoUpdate(int index) {
        ItemStack result = getItem(index);
        if (!result.isEmpty()) setItem(index, ItemStack.EMPTY);
        return result;
    }

    @Override public boolean isEmpty() {
        for (int i = 0; i < getContainerSize(); i++) if (!getItem(i).isEmpty()) return false;
        return true;
    }

    public boolean extraIsEmpty() { return extra.stream().allMatch(ItemStack::isEmpty); }

    @Override public void clearContent() {
        for (int index : legacy()) owner.stock.set(index, ItemStack.EMPTY);
        extra.clear();
        setChanged();
    }

    @Override public void setChanged() { owner.refreshUpgradeCapacity(); owner.setChanged(); }
    @Override public boolean stillValid(Player player) { return owner.stillValid(player); }
    @Override public boolean canPlaceItem(int index, ItemStack stack) {
        return index >= 0 && index < getContainerSize() && getItem(index).isEmpty() && MachineUpgrades.accepts(owner, stack);
    }

    /** Fixed 6 slots always visible; no dynamic growth or pagination. */
    public List<Integer> displayedSlots() {
        int size = getContainerSize();
        List<Integer> result = new ArrayList<>(size);
        for (int i = 0; i < size; i++) result.add(i);
        return result;
    }

    public boolean insert(ItemStack stack) {
        int before = stack.getCount();
        for (int i = 0; i < getContainerSize() && !stack.isEmpty(); i++) {
            if (!getItem(i).isEmpty()) continue;
            if (!MachineUpgrades.accepts(owner, stack)) break;
            setItem(i, stack.split(1));
        }
        if (before != stack.getCount()) setChanged();
        return before != stack.getCount();
    }

    public ListTag save(HolderLookup.Provider provider) {
        ListTag items = new ListTag();
        for (ItemStack stack : extra) if (!stack.isEmpty()) items.add(stack.save(provider));
        return items;
    }

    public void load(ListTag items, HolderLookup.Provider provider) {
        extra.clear();
        int cap = extraCap();
        for (int i = 0; i < items.size() && extra.size() < cap; i++) {
            ItemStack stack = ItemStack.parseOptional(provider, items.getCompound(i));
            if (!stack.isEmpty()) extra.add(stack);
        }
    }
}
