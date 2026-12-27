package cn.starfall.blueprint;

import net.minecraft.core.BlockPos;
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

public final class BladeBench extends Block {
    static final DeferredBlock<BladeBench> BLOCK = StarfallBlueprint.BLOCKS.register("blade_bench",
            () -> new BladeBench(Properties.of().strength(4,8).noOcclusion()));
    static final DeferredItem<BlockItem> ITEM = StarfallBlueprint.ITEMS.registerSimpleBlockItem(BLOCK);
    public static final DeferredHolder<MenuType<?>,MenuType<Menu>> MENU = StarfallBlueprint.MENUS.register("blade_bench",
            () -> new MenuType<>((id,inv) -> new Menu(id,inv,ContainerLevelAccess.NULL),FeatureFlags.DEFAULT_FLAGS));
    static void initialize() {}
    private BladeBench(Properties properties) { super(properties); }
    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide) player.openMenu(new SimpleMenuProvider((id,inv,p) ->
                new Menu(id,inv,ContainerLevelAccess.create(level,pos)),getName()));
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    public static final class Menu extends AbstractContainerMenu {
        // Slot order is shared by the wire protocol, the socket labels and quick moves.
        private static final int[] X={10,216,43,216,115,18};
        private static final int[] Y={7,38,38,126,38,126};
        private static final NightKatana.Build[] OPTIONS={
                new NightKatana.Build(false,false,NightKatana.Fitting.GALE,NightKatana.Fitting.STORM,NightKatana.Fitting.MOON),
                new NightKatana.Build(true,true,NightKatana.Fitting.FOCUS,NightKatana.Fitting.IRON,NightKatana.Fitting.LIFE)};
        public static ItemStack option(int part,int variant) {
            return part==5 && variant==2 ? NightKatana.Fitting.WITHER.stack() : OPTIONS[variant].component(part);
        }
        public static int choose(int part,int variant) { return 10+(part-1)*2+variant; }
        private final ContainerLevelAccess access;
        private final SimpleContainer inputs=new SimpleContainer(6);
        Menu(int id,Inventory inv,ContainerLevelAccess access) {
            super(MENU.get(),id);
            this.access=access;
            for (int i=0;i<inputs.getContainerSize();i++) {
                int index=i;
                addSlot(new Slot(inputs,index,X[i],Y[i]) {
                    @Override public int getMaxStackSize() { return 1; }
                    @Override public boolean mayPlace(ItemStack stack) {
                        return switch(index) {
                            case 0 -> stack.is(NightKatana.SWORD.get());
                            case 1 -> stack.is(NightKatana.ICE.get()) || stack.is(NightKatana.FIRE.get());
                            case 2 -> stack.is(NightKatana.HEAVY.get()) || stack.is(NightKatana.LONG.get());
                            default -> NightKatana.Fitting.of(stack).slot==index;
                        };
                    }
                });
            }
            for (int i=0;i<36;i++) addSlot(new Slot(inv,(i+9)%36,10+i%9*18,154+i/9*18+(i>=27 ? 4:0)));
        }
        public boolean hasSword() { return !inputs.getItem(0).isEmpty(); }
        public ItemStack mounted(int part) { return hasSword() ? installed().component(part) : ItemStack.EMPTY; }
        public ItemStack displayed(int part) {
            var pending=inputs.getItem(part);
            return pending.isEmpty() ? mounted(part) : pending;
        }
        public NightKatana.Build installed() { return NightKatana.Build.read(inputs.getItem(0)); }
        public NightKatana.Build preview() { return build(0); }
        private NightKatana.Build build(int remove) {
            var base=NightKatana.Build.read(inputs.getItem(0));
            ItemStack blade=inputs.getItem(1), grip=inputs.getItem(2);
            var parts=new NightKatana.Fitting[3];
            for (int i=3;i<6;i++) {
                var pending=inputs.getItem(i);
                parts[i-3]=remove==i ? NightKatana.Fitting.NONE :
                        remove==0 && !pending.isEmpty() ? NightKatana.Fitting.of(pending) : base.fitting(i);
            }
            return new NightKatana.Build(remove!=0 || blade.isEmpty() ? base.fire() : blade.is(NightKatana.FIRE.get()),
                    remove!=0 || grip.isEmpty() ? base.reach() : grip.is(NightKatana.LONG.get()),parts[0],parts[1],parts[2]);
        }
        public boolean ready() {
            boolean blade=!inputs.getItem(1).isEmpty(), grip=!inputs.getItem(2).isEmpty();
            if (inputs.getItem(0).isEmpty()) return blade && grip;
            for (int i=1;i<6;i++) if (!inputs.getItem(i).isEmpty()) return true;
            return false;
        }
        @Override public boolean clickMenuButton(Player p,int button) {
            if (!stillValid(p) || p.level().isClientSide || !getCarried().isEmpty()) return false;
            if (button>=10 && button<=20) {
                int part=button==20 ? 5 : 1+(button-10)/2;
                Item wanted=option(part,button==20 ? 2 : button%2).getItem();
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
            var sword=inputs.getItem(0);
            var old=installed();
            if (button!=0) {
                if (button<3 || button>5 || !sword.is(NightKatana.SWORD.get()) || old.fitting(button)==NightKatana.Fitting.NONE) return false;
                build(button).write(sword);
                p.getInventory().placeItemBackInInventory(old.fitting(button).stack());
                broadcastChanges();
                return true;
            }
            if (!ready()) return false;
            var build=preview();
            boolean fresh=sword.isEmpty();
            if (fresh) sword=new ItemStack(NightKatana.SWORD.get());
            for (int i=1;i<6;i++) if (!inputs.removeItem(i,1).isEmpty() && !fresh) {
                var back=old.component(i);
                if (!back.isEmpty()) p.getInventory().placeItemBackInInventory(back);
            }
            build.write(sword);
            inputs.setItem(0,sword);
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
        @Override public boolean stillValid(Player p) { return stillValid(access,p,BLOCK.get()); }
        @Override public void removed(Player p) {
            super.removed(p);
            access.execute((l,pos) -> clearContainer(p,inputs));
        }
    }
}
