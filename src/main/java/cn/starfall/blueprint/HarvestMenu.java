package cn.starfall.blueprint;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;

/** Terminal menu for the redesigned early-game light mech (and large mech excavation config). */
public final class HarvestMenu extends AbstractContainerMenu {
    public final boolean light;
    private final Entity unit;
    private final Player owner;
    private final SimpleContainerData values = new SimpleContainerData(14);
    private final int start;
    public boolean settingsPage; // Client presentation only; never grants server access.

    private boolean manages() {
        if (owner.level().isClientSide) return value(6) != 0;
        return access(owner, unit) && (!(unit instanceof IndustrialMech small) || small.manages(owner));
    }

    public static void open(Player p, Entity unit) {
        if (!(p instanceof ServerPlayer server) || !access(p, unit)) return;
        Component title = unit instanceof IndustrialMech
                ? Component.translatable("harvest.starfall_blueprint.light_title")
                : Component.translatable("harvest.starfall_blueprint.title");
        server.openMenu(new SimpleMenuProvider((id, inv, user) -> new HarvestMenu(id, inv, unit), title),
                buf -> buf.writeVarInt(unit.getId()));
    }

    private static boolean access(Player p, Entity unit) {
        if (unit == null || !unit.isAlive() || p.isSpectator() || !p.mayBuild() || p.level() != unit.level()
                || p.distanceToSqr(unit) > 64 || !p.level().mayInteract(p, unit.blockPosition())
                || (unit.isVehicle() && p.getVehicle() != unit)) return false;
        return (unit instanceof IndustrialMech small && small.manages(p))
                || (unit instanceof BestMechEntity m && m.canEditHardware(p));
    }

    public HarvestMenu(int id, Inventory inv, RegistryFriendlyByteBuf buf) {
        this(id, inv, inv.player.level().getEntity(buf.readVarInt()));
    }

    public HarvestMenu(int id, Inventory inv, Entity unit) {
        super(BestMechs.HARVEST.get(), id);
        this.unit = unit;
        owner = inv.player;
        light = unit instanceof IndustrialMech;
        var small = light ? (IndustrialMech) unit : null;
        var large = light ? null : (BestMechEntity) unit;
        boolean client = owner.level().isClientSide;
        if (light) {
            Container tools = client ? new SimpleContainer(2) : small.optics;
            Container supply = client ? new SimpleContainer(1) : small.supply;
            Container cargo = client ? new SimpleContainer(IndustrialMech.HOLD_SIZE) : small.cargo();
            // Slot 0: Tool upgrade (Best drill arm OR vanilla/modded pickaxe)
            addSlot(new Slot(tools, 0, 12, 30) {
                public boolean isActive() { return !settingsPage; }
                public boolean mayPickup(Player p) { return p == owner && manages(); }
                public boolean mayPlace(ItemStack stack) { return manages() && IndustrialMech.acceptsUpgrade(stack); }
                public int getMaxStackSize() { return 1; }
            });
            // Slot 1: Enchantment book (Fortune / Silk Touch)
            addSlot(new Slot(tools, 1, 64, 30) {
                public boolean isActive() { return !settingsPage; }
                public boolean mayPickup(Player p) { return p == owner && manages(); }
                public boolean mayPlace(ItemStack stack) { return manages() && MechHarvest.validBook(owner.level(), stack); }
                public int getMaxStackSize() { return 1; }
            });
            // Slot 2: Universal fuel / FE battery supply
            addSlot(new Slot(supply, 0, 116, 30) {
                public boolean isActive() { return !settingsPage; }
                public boolean mayPickup(Player p) { return p == owner && manages(); }
                public boolean mayPlace(ItemStack stack) { return manages() && IndustrialMech.acceptsPower(stack); }
                public int getMaxStackSize(ItemStack stack) {
                    return stack.getCapability(net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.ITEM) != null
                            || !stack.getCraftingRemainingItem().isEmpty() ? 1 : super.getMaxStackSize(stack);
                }
            });
            addSlot(new Slot(client ? new SimpleContainer(1) : small.building, 0, 168, 30) {
                public boolean isActive() { return !settingsPage; }
                public boolean mayPickup(Player p) { return p == owner && manages(); }
                public boolean mayPlace(ItemStack stack) { return manages() && IndustrialMech.acceptsBuilding(stack); }
            });
            // Cargo starts after the four dedicated slots.
            for (int i = 0; i < IndustrialMech.HOLD_SIZE; i++) {
                addSlot(new Slot(cargo, i, 32 + (i % 9) * 18, 114 + (i / 9) * 18) {
                    public boolean mayPickup(Player p) { return p == owner && manages(); }
                    public boolean mayPlace(ItemStack stack) { return manages(); }
                });
            }
        } else {
            Container tools = client ? new SimpleContainer(BestMechEntity.RACK_SIZE) : large.rack();
            Container books = client ? new SimpleContainer(2) : large.optics;
            addSlot(new Slot(tools, BestMechEntity.RACK_DRILL, 12, 30) {
                public boolean mayPickup(Player p) { return p == owner && manages(); }
                public boolean mayPlace(ItemStack stack) { return manages() && !BestMechArms.key(stack).isEmpty(); }
                public int getMaxStackSize() { return 1; }
            });
            addSlot(new Slot(books, 0, 116, 30) {
                public boolean mayPickup(Player p) { return p == owner && manages(); }
                public boolean mayPlace(ItemStack stack) { return manages() && MechHarvest.validBook(owner.level(), stack); }
                public int getMaxStackSize() { return 1; }
            });
        }
        start = slots.size();
        int invX = light ? 32 : 30;
        int invY = light ? 174 : 104;
        for (int i = 0; i < 36; i++) addSlot(new Slot(inv, (i + 9) % 36, invX + (i % 9) * 18, invY + (i / 9) * 18 + (i >= 27 ? 4 : 0)));
        sync();
        addDataSlots(values);
    }

    public int energy() { return unit instanceof IndustrialMech m ? m.energy() : 0; }
    public int value(int i) { return values.get(i); }

    private void sync() {
        if (owner.level().isClientSide) return;
        values.set(6, manages() ? 1 : 0);
        if (unit instanceof IndustrialMech m) {
            values.set(0, m.chainMode);
            values.set(1, Math.min(m.span, m.maxSpan()));
            values.set(2, m.chainLimit());
            values.set(3, m.maxSpan());
            values.set(4, m.toolTier());
            values.set(5, m.smeltProgress());
            values.set(7, m.autoSmeltOn() ? 1 : 0);
            values.set(8, m.headlampOn() ? 1 : 0);
            values.set(9, Math.round(m.getHealth()));
            values.set(10, m.magnet ? 1 : 0);
            values.set(11, m.rawOnly ? 1 : 0);
            values.set(12, m.reserveHeat() & 65535);
            values.set(13, m.reserveHeat() >>> 16);
        } else if (unit instanceof BestMechEntity m) {
            values.set(0, m.chainMode());
            values.set(1, m.digWidth());
            values.set(2, m.digLength());
            values.set(3, m.digLimit());
            values.set(4, m.effectiveArmTier());
            values.set(5, (int) (10 * m.workReach()));
        }
    }

    @Override public void broadcastChanges() { sync(); super.broadcastChanges(); }
    @Override public boolean stillValid(Player p) { return owner == p && (p.level().isClientSide || access(p, unit)); }

    @Override public boolean clickMenuButton(Player p, int action) {
        if (p.level().isClientSide || p.containerMenu != this || !stillValid(p) || !getCarried().isEmpty()) return false;
        sync();
        if (!manages()) return false;
        if (unit instanceof IndustrialMech m) {
            switch (action) {
                case 0 -> m.span = Math.min(m.span, m.maxSpan()) % m.maxSpan() + 1;
                case 3 -> m.chainMode = m.chainMode == MechHarvest.ON ? 1 : MechHarvest.ON;
                case 5 -> m.toggleAutoSmelt(p);
                case 6 -> m.toggleHeadlamp(p);
                case 8 -> m.magnet = !m.magnet;
                case 9 -> { m.toggleRawOnly(); }
                case 10 -> {
                    for (int i = 4; i < start; i++) quickMoveStack(p, i);
                }
                case 7 -> {
                    if (m.pack(p) && p instanceof ServerPlayer sp) sp.closeContainer();
                    return true;
                }
                default -> { return false; }
            }
            sync();
            return true;
        }
        if (action == 0 || action == 1) {
            ((BestMechEntity) unit).cycleDigSize(action == 0);
        } else if ((action == 2 && value(0) == 0) || (action == 3 && value(0) != 0)) {
            if (action == 2 && !p.isCreative()) {
                Item[] parts = {CatalogueContent.item("sensor"), CatalogueContent.item("board"), Items.DIAMOND, Items.AMETHYST_SHARD};
                int[] costs = {2, 4, 3, 8};
                var inv = p.getInventory();
                for (int i = 0; i < parts.length; i++) {
                    int count = 0;
                    for (var stack : inv.items) if (stack.is(parts[i])) count += stack.getCount();
                    if (count < costs[i]) {
                        p.displayClientMessage(Component.translatable("harvest.starfall_blueprint.missing"), true);
                        return false;
                    }
                }
                for (int i = 0; i < parts.length; i++)
                    for (var stack : inv.items)
                        if (costs[i] > 0 && stack.is(parts[i])) {
                            int amount = Math.min(stack.getCount(), costs[i]);
                            stack.shrink(amount);
                            costs[i] -= amount;
                        }
                inv.setChanged();
            }
            int next = value(0) == MechHarvest.ON ? 1 : MechHarvest.ON;
            ((BestMechEntity) unit).chainMode(next);
        } else if (action == 4 && unit instanceof BestMechEntity m) {
            BestMechLoadoutMenu.open(p, m);
        } else return false;
        sync();
        return true;
    }

    @Override public ItemStack quickMoveStack(Player p, int i) {
        if (!stillValid(p) || !manages() || i < 0 || i >= slots.size()) return ItemStack.EMPTY;
        var slot = slots.get(i);
        var stack = slot.getItem();
        var old = stack.copy();
        if (stack.isEmpty() || !slot.mayPickup(p)) return ItemStack.EMPTY;
        boolean moved;
        if (i < start) {
            moved = moveItemStackTo(stack, start, slots.size(), true);
        } else if (light) {
            if (IndustrialMech.acceptsUpgrade(stack)) moved = moveItemStackTo(stack, 0, 1, false);
            else if (MechHarvest.validBook(owner.level(), stack)) moved = moveItemStackTo(stack, 1, 2, false);
            else if (IndustrialMech.acceptsPower(stack)) moved = moveItemStackTo(stack, 2, 3, false);
            else moved = moveItemStackTo(stack, 4, start, false);
        } else {
            moved = moveItemStackTo(stack, 0, start, false);
        }
        if (!moved) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(p, stack);
        return old;
    }
}
