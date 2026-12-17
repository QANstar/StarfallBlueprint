package cn.starfall.blueprint;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Unified live mech terminal: 8 hardware slots, upgrade chips, 27-45 cargo slots and quick service actions. */
public final class BestMechLoadoutMenu extends AbstractContainerMenu {
    public static final int SLOT_FIRST_UPGRADE = 8, HARDWARE_SLOTS = 11;
    public static final int SLOT_UTILITY = 0, SLOT_ARM = 1, SLOT_BODY = 2, SLOT_CORE = 3,
            SLOT_LEGS = 4, SLOT_WEAPON = 5, SLOT_DRONE = 6, SLOT_WIRELESS = 7;

    public static final int ACTION_TOGGLE_ISOLATION = 0;
    public static final int ACTION_QUICK_SERVICE = 1;
    public static final int ACTION_TRANSFER_CARGO = 2;
    public static final int ACTION_PACK_MECH = 3;
    public static final int ACTION_TOGGLE_RACK = 4;
    public static final int ACTION_FRIENDLY = 5, ACTION_TERRAIN = 6;
    public static final int ACTION_UPGRADE_BASE = 10; // 10..18 toggle install/remove upgrade index 0..8

    public static final int[] RACK_X = {
            18, 51, 84, 117,           // 0..3: drones
            164, 198, 232, 266,        // 4..7: utility modules
            18, 51, 84, 117,           // 8..11: engineering arms
            159, 186, 213, 240, 267    // 12..16: weapons
    };
    public static final int[] RACK_Y = {
            53, 53, 53, 53,
            53, 53, 53, 53,
            115, 115, 115, 115,
            115, 115, 115, 115, 115
    };
    public static final String[] RACK_KEYS = {
            BestMechCombatSystems.ATTACK_DRONE, BestMechCombatSystems.DEFENSE_DRONE,
            BestMechSupport.MAINTENANCE_DRONE, BestMechSupport.HEALING_DRONE,
            BestMechModules.RADIATOR, BestMechModules.DRIVE,
            BestMechSupport.REPAIR, BestMechSupport.FRIENDLY_REPAIR,
            BestMechArms.DRILL, BestMechArms.EXCAVATOR,
            BestMechArms.HEAVY_DRILL, BestMechArms.HEAVY_EXCAVATOR,
            BestMechCombatSystems.MELEE, BestMechCombatSystems.MACHINE_GUN,
            BestMechCombatSystems.SNIPER, BestMechCombatSystems.LASER, BestMechCombatSystems.EXPLOSIVE
    };
    public static final int[] RACK_LIMITS = {
            BestMechDrones.LIMIT, BestMechDrones.LIMIT, BestMechDrones.LIMIT, BestMechDrones.LIMIT,
            4, 2, 1, 1,
            1, 1, 1, 1,
            1, 1, 1, 1, 1
    };

    private final BestMechEntity mech;
    private final Player owner;
    private final int mechEntityId;
    private final int cargoSlots;
    private boolean rackMode;

    public BestMechLoadoutMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(id, inventory, resolveClientMech(inventory.player, buffer.readVarInt()), buffer.readVarInt());
    }

    public BestMechLoadoutMenu(int id, Inventory inventory, BestMechEntity mech) {
        this(id, inventory, mech, mech.cargoSlots());
    }

    private static BestMechEntity resolveClientMech(Player player, int entityId) {
        Entity e = player != null && player.level() != null ? player.level().getEntity(entityId) : null;
        return e instanceof BestMechEntity m ? m : null;
    }

    private BestMechLoadoutMenu(int id, Inventory inventory, BestMechEntity mech, int cargoSize) {
        super(BestMechs.LOADOUT_MENU.get(), id);
        this.mech = mech;
        this.owner = inventory.player;
        this.mechEntityId = mech == null ? -1 : mech.getId();
        this.cargoSlots = BestMechCargoMenu.checkedSize(cargoSize);

        Container hardware = owner.level().isClientSide ? new SimpleContainer(HARDWARE_SLOTS) : new HardwareContainer();
        // 8 hardware slots arranged in two 4-row vertical columns flanking the 3D preview on the left.
        int[] hx = {8, 8, 8, 8, 108, 108, 108, 108, 38, 63, 88};
        int[] hy = {32, 54, 76, 98, 32, 54, 76, 98, 126, 126, 126};
        for (int i = 0; i < HARDWARE_SLOTS; i++) {
            final int slotIdx = i;
            addSlot(new Slot(hardware, i, hx[i], hy[i]) {
                @Override public boolean isActive() { return !rackMode; }
                @Override public int getMaxStackSize() {
                    return slotIdx == SLOT_DRONE || slotIdx == SLOT_UTILITY ? BestMechDrones.LIMIT : 1;
                }
                @Override public int getMaxStackSize(ItemStack stack) {
                    if (slotIdx == SLOT_UTILITY && !BestMechDrones.supportDrone(BestMechModules.key(stack))) return 1;
                    return Math.min(getMaxStackSize(), stack.getMaxStackSize());
                }
                @Override public boolean mayPlace(ItemStack stack) { return !rackMode && canInsertHardware(slotIdx, stack); }
                @Override public boolean mayPickup(Player player) { return !rackMode && canRemoveHardware(slotIdx, player); }
            });
        }

        SimpleContainer cargo = mech == null ? new SimpleContainer(this.cargoSlots) : mech.cargo();
        for (int i = 0; i < this.cargoSlots; i++) {
            // Slot.index includes the hardware slots. Cargo validates its own zero-based index.
            final int cargoIndex = i;
            addSlot(new Slot(cargo, i, 134 + (i % 9) * 18, 32 + (i / 9) * 18) {
                @Override public boolean isActive() { return !rackMode; }
                @Override public boolean mayPlace(ItemStack stack) {
                    return !rackMode && !(stack.getItem() instanceof BestMechItem) && cargo.canPlaceItem(cargoIndex, stack);
                }
                @Override public boolean mayPickup(Player player) { return !rackMode && stillValid(player); }
            });
        }

        int invTop = 155;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inventory, 9 + row * 9 + col, 134 + col * 18, invTop + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inventory, col, 134 + col * 18, invTop + 58));
        }

        SimpleContainer rack = mech == null ? new SimpleContainer(BestMechEntity.RACK_SIZE) : mech.rack();
        for (int i = 0; i < BestMechEntity.RACK_SIZE; i++) {
            final int rackIdx = i;
            addSlot(new Slot(rack, i, RACK_X[i], RACK_Y[i]) {
                @Override public boolean isActive() { return rackMode; }
                @Override public int getMaxStackSize() { return RACK_LIMITS[rackIdx]; }
                @Override public int getMaxStackSize(ItemStack stack) { return Math.min(RACK_LIMITS[rackIdx], stack.getMaxStackSize()); }
                @Override public boolean mayPlace(ItemStack stack) { return rackMode && canInsertRack(rackIdx, stack); }
                @Override public boolean mayPickup(Player player) { return rackMode && canEditRack(player); }
            });
        }

        addDataSlot(new DataSlot() {
            @Override public int get() { return rackMode ? 1 : 0; }
            @Override public void set(int value) { rackMode = value != 0; }
        });
    }

    public static void open(Player player, BestMechEntity mech) {
        if (player instanceof ServerPlayer server && mech.canAccessLoadout(player)) {
            server.openMenu(new SimpleMenuProvider(
                    (id, inv, user) -> new BestMechLoadoutMenu(id, inv, mech),
                    Component.translatable("menu.starfall_blueprint.best_mech_loadout")),
                    buf -> { buf.writeVarInt(mech.getId()); buf.writeVarInt(mech.cargoSlots()); });
        }
    }

    public BestMechEntity mech() { return mech; }
    public int mechEntityId() { return mechEntityId; }
    public int cargoSlots() { return cargoSlots; }
    public boolean rackMode() { return rackMode; }
    public int rackStart() { return HARDWARE_SLOTS + cargoSlots + 36; }

    public int upgradeIndex(int slot) { return mech.upgradeIndex(slot); }

    public boolean hardwareEditable() {
        return mech != null && mech.isAlive();
    }

    public boolean rackSlotSupported(int rackIdx) {
        if (mech == null || rackIdx < 0 || rackIdx >= BestMechEntity.RACK_SIZE) return false;
        return switch (rackIdx) {
            case BestMechEntity.RACK_ATTACK_DRONE, BestMechEntity.RACK_DEFENSE_DRONE -> mech.combatCapable();
            case BestMechEntity.RACK_MAINT_DRONE, BestMechEntity.RACK_HEAL_DRONE,
                 BestMechEntity.RACK_REPAIR, BestMechEntity.RACK_FRIENDLY_REPAIR -> mech.engineeringCapable();
            case BestMechEntity.RACK_RADIATOR, BestMechEntity.RACK_DRIVE -> true;
            case BestMechEntity.RACK_DRILL, BestMechEntity.RACK_EXCAVATOR -> mech.engineeringCapable();
            case BestMechEntity.RACK_HEAVY_DRILL, BestMechEntity.RACK_HEAVY_EXCAVATOR -> mech.engineeringCapable() && mech.supportsAreaTools();
            case BestMechEntity.RACK_MELEE, BestMechEntity.RACK_MACHINE_GUN,
                 BestMechEntity.RACK_SNIPER, BestMechEntity.RACK_LASER, BestMechEntity.RACK_EXPLOSIVE -> mech.combatCapable();
            default -> false;
        };
    }

    private boolean canEditRack(Player player) {
        if (mech == null || !stillValid(player)) return false;
        if (!player.level().isClientSide && !mech.canEditHardware(player)) return false;
        return !player.level().isClientSide || hardwareEditable();
    }

    private boolean canInsertRack(int rackIdx, ItemStack stack) {
        if (stack.isEmpty() || !canEditRack(owner) || !rackSlotSupported(rackIdx)) return false;
        return stack.is(CatalogueContent.item(RACK_KEYS[rackIdx]));
    }

    public int rackInstalledCount() {
        if (mech == null) return 0;
        int total = 0;
        int start = rackStart();
        for (int i = 0; i < BestMechEntity.RACK_SIZE && start + i < slots.size(); i++) {
            if (slots.get(start + i).hasItem()) total++;
        }
        return total;
    }

    private boolean canInsertHardware(int slot, ItemStack stack) {
        if (mech == null || stack.isEmpty() || !stillValid(owner)) return false;
        if (!owner.level().isClientSide && !mech.canEditHardware(owner)) return false;
        if (owner.level().isClientSide && !hardwareEditable()) return false;
        if (slot >= SLOT_FIRST_UPGRADE) {
            int index = mech.upgradeIndex(slot);
            return stack.is(CatalogueContent.item(BestMechAssembly.MODULES.get(index)))
                    && (owner.level().isClientSide || owner.isCreative() || BestMechAssembly.knows(owner, BestMechAssembly.KNOWLEDGE.get(index)));
        }
        return switch (slot) {
            case SLOT_UTILITY -> {
                String key = BestMechModules.key(stack);
                yield !key.isEmpty() && (!BestMechSupport.isModule(key) || mech.engineeringCapable());
            }
            case SLOT_ARM -> {
                String key = BestMechArms.key(stack);
                yield mech.engineeringCapable() && !key.isEmpty() && (mech.supportsAreaTools() || !BestMechArms.areaWork(key));
            }
            case SLOT_BODY -> mech.supportsBody() && !BestMechBodies.key(stack).isEmpty();
            case SLOT_CORE -> {
                String key = BestMechCores.key(stack);
                yield !key.isEmpty() && (!BestMechCores.FUSION.equals(key) || BestMechProgression.UNIVERSAL.equals(mech.platformType()));
            }
            case SLOT_LEGS -> !BestMechLegs.key(stack).isEmpty();
            case SLOT_WEAPON -> mech.combatCapable() && !BestMechCombatSystems.weaponKey(stack).isEmpty();
            case SLOT_DRONE -> mech.combatCapable() && !BestMechCombatSystems.droneKey(stack).isEmpty();
            case SLOT_WIRELESS -> stack.is(CatalogueContent.item(BestMechPowerSystems.WIRELESS));
            default -> false;
        };
    }

    private boolean canRemoveHardware(int slot, Player player) {
        if (mech == null || !stillValid(player)) return false;
        if (!player.level().isClientSide && !mech.canEditHardware(player)) return false;
        if (player.level().isClientSide && !hardwareEditable()) return false;
        if (slot >= SLOT_FIRST_UPGRADE) return mech.canRemoveUpgrade(mech.upgradeIndex(slot), player);
        if (slot == SLOT_CORE && (mech.coreFuelTicks() > 0 || !mech.powerSystems().fusionCanRemove())) return false;
        if (slot == SLOT_BODY) {
            if (mech.energy() > BestMechEntity.CAPACITY || mech.getHealth() > 100) return false;
            for (int i = mech.hasExpandedCargo() ? mech.cargoSlots() : BestMechBodies.BASE_CARGO; i < mech.cargoSlots(); i++) if (!mech.cargo().getItem(i).isEmpty()) return false;
        }
        return true;
    }

    @Override
    public boolean stillValid(Player player) {
        if (player.level().isClientSide) return true;
        return mech != null && !mech.isRemoved() && mech.cargoSlots() == cargoSlots && mech.canAccessLoadout(player);
    }

    @Override
    public void clicked(int index, int button, ClickType type, Player player) {
        if (!stillValid(player)) return;
        super.clicked(index, button, type, player);
        if (player instanceof ServerPlayer server && player.containerMenu == this && mech.cargoSlots() != cargoSlots) {
            // Finish the vanilla cursor/shift transaction before rebuilding the slot layout.
            BestMechLoadoutMenu.open(server, mech);
        }
    }

    @Override
    public boolean clickMenuButton(Player player, int action) {
        if (!(player instanceof ServerPlayer server) || player instanceof net.neoforged.neoforge.common.util.FakePlayer
                || player.level().isClientSide || player != owner || player.containerMenu != this || !stillValid(player)) {
            return false;
        }
        if (action == ACTION_FRIENDLY || action == ACTION_TERRAIN) {
            if (rackMode || !getCarried().isEmpty() || !mech.hasUpgrade(BestMechProgression.TIANPU)
                    || !mech.qualifiedFor(player) || player.isSpectator()
                    || mech.getControllingPassenger()!=null && mech.getControllingPassenger()!=player) return false;
            var combat=mech.combatSystems();
            if (action==ACTION_FRIENDLY) combat.setFriendlyFire(!combat.friendlyFire());
            else combat.setTerrainDamage(!combat.terrainDamage());
            return true;
        }
        if (action == ACTION_TOGGLE_RACK) {
            rackMode = !rackMode;
            broadcastChanges();
            return true;
        }
        if (action == ACTION_QUICK_SERVICE) {
            boolean ok = mech.quickServiceFromPlayer(server);
            broadcastChanges();
            return ok;
        }
        if (action == ACTION_TRANSFER_CARGO) {
            for (int i = HARDWARE_SLOTS; i < HARDWARE_SLOTS + cargoSlots; i++) quickMoveStack(player, i);
            broadcastChanges();
            return true;
        }
        if (action == ACTION_PACK_MECH) {
            if (!mech.getPassengers().isEmpty()) {
                server.displayClientMessage(Component.literal("请先下车再收纳机甲"), true);
                return false;
            }
            if (mech.pack(server)) {
                server.closeContainer();
                server.displayClientMessage(Component.literal("机甲已收纳至背包"), true);
                return true;
            }
            server.displayClientMessage(Component.literal("无法收纳：请确认停稳在地面、不在水中且背包有空位"), true);
            return false;
        }

        return false;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (!stillValid(player) || index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (!slot.isActive() || !slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem(), original = stack.copy();
        int cargoStart = HARDWARE_SLOTS;
        int invStart = HARDWARE_SLOTS + cargoSlots;
        int invEnd = invStart + 36;
        int rackStart = invEnd;
        if (index < HARDWARE_SLOTS) {
            if (!moveItemStackTo(stack, invStart, invEnd, true)) return ItemStack.EMPTY;
        } else if (index < invStart) {
            if (!moveItemStackTo(stack, invStart, invEnd, true)) return ItemStack.EMPTY;
        } else if (index >= rackStart) {
            if (!moveItemStackTo(stack, invStart, invEnd, true)) return ItemStack.EMPTY;
        } else if (rackMode) {
            boolean moved = false;
            for (int i = 0; i < BestMechEntity.RACK_SIZE; i++) {
                if (canInsertRack(i, stack)) {
                    int before = stack.getCount();
                    slots.get(rackStart + i).safeInsert(stack);
                    if (stack.getCount() != before) { moved = true; break; }
                }
            }
            if (!moved) return ItemStack.EMPTY;
        } else {
            // Try matching hardware slot first if editable, otherwise move into cargo.
            boolean moved = false;
            if (hardwareEditable()) {
                for (int i = 0; i < HARDWARE_SLOTS; i++) {
                    if (canInsertHardware(i, stack)) {
                        int before = stack.getCount();
                        slots.get(i).safeInsert(stack);
                        if (stack.getCount() != before) { moved = true; break; }
                    }
                }
            }
            if (!moved && (stack.getItem() instanceof BestMechItem || !moveItemStackTo(stack, cargoStart, invStart, false))) {
                return ItemStack.EMPTY;
            }
        }
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY); else if (index < HARDWARE_SLOTS) slot.setByPlayer(stack); else slot.setChanged();
        slot.onTake(player, stack);
        return original;
    }

    private final class HardwareContainer implements Container {
        @Override public int getContainerSize() { return HARDWARE_SLOTS; }
        @Override public boolean isEmpty() {
            for (int i = 0; i < HARDWARE_SLOTS; i++) if (!getItem(i).isEmpty()) return false;
            return true;
        }
        @Override public ItemStack getItem(int slot) {
            if (mech == null) return ItemStack.EMPTY;
            String key = switch (slot) {
                case SLOT_UTILITY -> mech.moduleKey();
                case SLOT_ARM -> mech.armKey();
                case SLOT_BODY -> mech.bodyKey();
                case SLOT_CORE -> mech.coreKey();
                case SLOT_LEGS -> mech.legsKey();
                case SLOT_WEAPON -> mech.combatSystems().installedWeaponRaw();
                case SLOT_DRONE -> mech.combatSystems().installedDroneRaw();
                case SLOT_WIRELESS -> mech.visualWirelessInstalled() ? BestMechPowerSystems.WIRELESS : "";
                default -> mech.hasUpgrade(1 << mech.upgradeIndex(slot)) ? BestMechAssembly.MODULES.get(mech.upgradeIndex(slot)) : "";
            };
            int count = slot == SLOT_DRONE ? mech.combatSystems().droneCount() : slot == SLOT_UTILITY ? mech.utilityCount() : 1;
            if (key.isEmpty()) return ItemStack.EMPTY;
            ItemStack result = CatalogueContent.stack(key, count);
            if (slot == SLOT_ARM && mech.armTier() > ToolTierUpgrades.IRON) {
                ToolTierUpgrades.applyTier(result, mech.armTier());
            }
            return result;
        }
        @Override public ItemStack removeItem(int slot, int amount) {
            if (amount <= 0) return ItemStack.EMPTY;
            ItemStack remaining = getItem(slot);
            ItemStack removed = remaining.split(amount);
            setItem(slot, remaining);
            return removed;
        }
        @Override public ItemStack removeItemNoUpdate(int slot) {
            ItemStack current = getItem(slot);
            if (current.isEmpty() || mech == null) return ItemStack.EMPTY;
            if (!owner.level().isClientSide) {
                mech.guiSetHardwareSlot(slot, "", 0, owner);

            }
            return current;
        }
        @Override public void setItem(int slot, ItemStack stack) {
            if (mech == null || owner.level().isClientSide) return;
            String key = switch (slot) {
                case SLOT_UTILITY -> BestMechModules.key(stack);
                case SLOT_ARM -> BestMechArms.key(stack);
                case SLOT_BODY -> BestMechBodies.key(stack);
                case SLOT_CORE -> BestMechCores.key(stack);
                case SLOT_LEGS -> BestMechLegs.key(stack);
                case SLOT_WEAPON -> BestMechCombatSystems.weaponKey(stack);
                case SLOT_DRONE -> BestMechCombatSystems.droneKey(stack);
                case SLOT_WIRELESS -> stack.is(CatalogueContent.item(BestMechPowerSystems.WIRELESS)) ? BestMechPowerSystems.WIRELESS : "";
                default -> BestMechAssembly.MODULES.get(mech.upgradeIndex(slot));
            };
            mech.guiSetHardwareSlot(slot, stack.isEmpty() ? "" : key, stack.getCount(), owner);
            if (slot == SLOT_ARM) {
                mech.setArmTier(stack.isEmpty() ? ToolTierUpgrades.IRON : ToolTierUpgrades.tier(stack));
            }
        }
        @Override public int getMaxStackSize() { return 1; }
        @Override public void setChanged() {}
        @Override public boolean stillValid(Player player) { return BestMechLoadoutMenu.this.stillValid(player); }
        @Override public void clearContent() {}
    }
}
