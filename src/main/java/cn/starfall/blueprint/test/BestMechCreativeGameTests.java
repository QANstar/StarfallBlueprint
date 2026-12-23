package cn.starfall.blueprint.test;

import cn.starfall.blueprint.*;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.Tag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("starfall_blueprint_mech_three")
@PrefixGameTestTemplate(false)
public final class BestMechCreativeGameTests {
    private static int fortune(GameTestHelper h, net.minecraft.nbt.CompoundTag data) {
        var registries = h.getLevel().registryAccess();
        var book = ItemStack.parseOptional(registries, data);
        var enchantment = registries.registryOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                .getHolderOrThrow(net.minecraft.world.item.enchantment.Enchantments.FORTUNE);
        return book.getOrDefault(net.minecraft.core.component.DataComponents.STORED_ENCHANTMENTS,
                net.minecraft.world.item.enchantment.ItemEnchantments.EMPTY).getLevel(enchantment);
    }

    @GameTest(template = "combat_arena", batch = "industrial_presets")
    public static void industrialPresets(GameTestHelper h) {
        var level = h.getLevel();
        var player = creativePilot(h);
        var floor = h.absolutePos(new BlockPos(5,0,5));
        level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
        player.moveTo(Vec3.atCenterOf(floor).add(4,1,0));
        var hit = new BlockHitResult(Vec3.atCenterOf(floor).add(0,.5,0), Direction.UP, floor, false);
        var preset = IndustrialMech.Deployer.creativeStack();
        for (var stack : List.of(preset, preset, CatalogueContent.stack("best_industrial_mech",1))) {
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            var ctx = new UseOnContext(player, InteractionHand.MAIN_HAND, hit);
            h.assertTrue(stack.getItem().useOn(ctx).consumesAction(), "Industrial deployment succeeds");
            h.assertTrue(stack.getCount()==1, "Creative deploy is reusable");
            var live = level.getEntitiesOfClass(IndustrialMech.class, new AABB(floor).inflate(4));
            h.assertTrue(live.size()==1, "One industrial mech per deployment");
            var mech = live.getFirst();
            var state = new net.minecraft.nbt.CompoundTag();
            mech.addAdditionalSaveData(state);
            h.assertTrue(player.getUUID().equals(state.getUUID("HarvestOwner")), "Deployer owns the mech");
            var arm = ItemStack.parseOptional(level.registryAccess(), state.getCompound("Arm"));
            if (stack == preset) {
                h.assertTrue(state.getInt("Energy")==IndustrialMech.CAPACITY && state.getInt("Span")==5 && state.getInt("ChainMode")==2,
                        "Full charge, maximum area and vein mining");
                h.assertTrue(BestMechArms.HEAVY_DRILL.equals(BestMechArms.key(arm)) && ToolTierUpgrades.tier(arm)==ToolTierUpgrades.DIAMOND && mech.toolTier()==ToolTierUpgrades.DIAMOND
                        && fortune(h,state.getCompound("Book"))==3, "Diamond heavy drill and Fortune III");
                var hold = new net.minecraft.world.SimpleContainer(IndustrialMech.HOLD_SIZE);
                hold.fromTag(state.getList("Hold",Tag.TAG_COMPOUND), level.registryAccess());
                var reserve=ItemStack.parseOptional(level.registryAccess(),state.getCompound("Supply"));
                h.assertTrue(hold.isEmpty() && reserve.is(Items.COAL) && reserve.getCount()==64, "Reserve coal occupies no cargo space");
            } else h.assertTrue(state.getInt("Energy")==IndustrialMech.CAPACITY / 4 && arm.isEmpty() && state.getCompound("Book").isEmpty()
                    && state.getList("Hold",Tag.TAG_COMPOUND).isEmpty(), "Ordinary deployer ships with 25% starter charge and empty slots");
            mech.discard();
        }
        h.succeed();
    }

    private static ServerPlayer creativePilot(GameTestHelper h) {
        var profile = new GameProfile(UUID.randomUUID(), "CreativeMechTest");
        var p = new ServerPlayer(h.getLevel().getServer(), h.getLevel(), profile, ClientInformation.createDefault());
        var connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        p.connection = new ServerGamePacketListenerImpl(h.getLevel().getServer(), connection, p, CommonListenerCookie.createInitial(profile, false)) {
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet) {}
        };
        p.setGameMode(GameType.CREATIVE);
        return p;
    }

    @GameTest(template = "combat_arena")
    public static void creativePresetsDeployAndDriveWithoutKnowledge(GameTestHelper h) {
        for (int x = 0; x < 12; x++) for (int z = 0; z < 12; z++)
            h.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
        var p = creativePilot(h);
        var origin = h.absolutePos(new BlockPos(1, 1, 1));
        p.moveTo(origin.getX() + .5, origin.getY(), origin.getZ() + .5, 0, 0);
        var floor = h.absolutePos(new BlockPos(5, 0, 5));
        try {
            for (String type : List.of(BestMechProgression.ENGINEERING, BestMechProgression.COMBAT, BestMechProgression.UNIVERSAL)) {
                int mask = type.equals(BestMechProgression.ENGINEERING) ? 7 : type.equals(BestMechProgression.COMBAT) ? 56 : 448;
                var ordinary = CatalogueContent.stack(BestMechProgression.itemKey(type), 1);
                h.assertTrue(BestMechItem.energy(ordinary).getEnergyStored() == 0, type + " ordinary item starts empty");
                var stack = BestMechItem.creativeStack(type, h.getLevel().registryAccess());
                var tag = BestMechItem.state(stack);
                int expectedRack = type.equals(BestMechProgression.ENGINEERING) ? 6 : type.equals(BestMechProgression.COMBAT) ? 10 : 13;
                h.assertTrue(BestMechProgression.type(stack).equals(type) && stack.getCount() == 1, type + " uses its own item");
                h.assertTrue(BestMechProgression.mask(tag) == mask, type + " has every compatible upgrade");
                h.assertTrue(BestMechItem.energy(stack).getEnergyStored() == BestMechItem.energy(stack).getMaxEnergyStored()
                        && tag.getFloat("Health") == BestMechProgression.maxHealth(type, tag), type + " starts at full energy and health");
                h.assertTrue(!tag.hasUUID("MechId"), type + " preset must not carry a fixed identity");
                h.assertTrue(!BestMechCores.read(tag).isEmpty() && !BestMechLegs.read(tag).isEmpty()
                        && tag.getBoolean(BestMechPowerSystems.WIRELESS_STATE), type + " has core, legs and wireless");
                h.assertTrue(tag.getList("Rack", Tag.TAG_COMPOUND).size() == expectedRack,
                        type + " rack has all " + expectedRack + " compatible slots filled, got " + tag.getList("Rack", Tag.TAG_COMPOUND).size());
                h.assertTrue(!tag.getList("Cargo", Tag.TAG_COMPOUND).isEmpty(), type + " cargo is preloaded with supplies");
                if (type.equals(BestMechProgression.ENGINEERING))
                    h.assertTrue(BestMechBodies.REINFORCED.equals(BestMechBodies.read(tag)), "engineering has reinforced body");
                h.assertTrue(BestMechItem.energy(ordinary).getEnergyStored() == 0, type + " ordinary item remains uncharged after preset creation");
                p.moveTo(origin.getX() + .5, origin.getY(), origin.getZ() + .5, 0, 0);
                p.setItemInHand(InteractionHand.MAIN_HAND, stack);
                var result = stack.getItem().useOn(new UseOnContext(p, InteractionHand.MAIN_HAND,
                        new BlockHitResult(Vec3.atCenterOf(floor).add(0, .5, 0), Direction.UP, floor, false)));
                h.assertTrue(result.consumesAction() && stack.getCount()==1 && BestMechItem.state(stack).equals(tag), type + " reusable creative deployment");
                var live = h.getLevel().getEntitiesOfClass(BestMechEntity.class, new AABB(floor).inflate(5), e -> !e.isRemoved());
                h.assertTrue(live.size() == 1, type + " deployment creates exactly one mech");
                var mech = live.getFirst();
                try {
                    h.assertTrue(mech.cargo().countItem(CatalogueContent.item("steel"))==128, "Two stacks of repair steel");
                    if (mech.engineeringCapable()) {
                        h.assertTrue(mech.digWidth()==9 && mech.digLength()==9 && tag.getInt("ChainMode")==2
                                && BestMechArms.HEAVY_DRILL.equals(BestMechArms.key(mech.rack().getItem(BestMechEntity.RACK_DRILL))), "Unified heavy drill");
                        for (String key : List.of(BestMechArms.DRILL, BestMechArms.EXCAVATOR, BestMechArms.HEAVY_EXCAVATOR))
                            h.assertTrue(mech.cargo().countItem(CatalogueContent.item(key))==0, "No spare " + key);
                        var book = mech.stateTag().getCompound("HarvestBook");
                        h.assertTrue(mech.combatCapable() ? book.isEmpty() : fortune(h,book)==3, "Preserve built-in collection switch or install Fortune III");
                    }
                    if (mech.combatCapable()) {
                        var bullet = CatalogueContent.item(BestMechCombatSystems.BULLET);
                        h.assertTrue(mech.cargo().countItem(bullet)==4*new ItemStack(bullet).getMaxStackSize(), "Four stacks of bullets");
                        for (var round : BestMissileMode.Round.values()) h.assertTrue(mech.cargo().countItem(round.item())>0, round.label);
                    }
                    h.assertTrue(mech.platformType().equals(type) && mech.upgradeMask() == mask
                            && mech.energy() == mech.capacity() && mech.getHealth() == mech.getMaxHealth()
                            && mech.radiatorCount() == 4 && mech.driveCount() == 2, type + " deployed entity retains type, upgrades, maxed rack and full balances");
                    if (!type.equals(BestMechProgression.COMBAT)) {
                        h.assertTrue(mech.droneCountOf(BestMechDrones.Kind.MAINTENANCE) == BestMechDrones.LIMIT
                                && mech.droneCountOf(BestMechDrones.Kind.HEALING) == BestMechDrones.LIMIT
                                && mech.effectiveArmTier() == (mech.hasUpgrade(BestMechProgression.ZHENYUAN) ? ToolTierUpgrades.NETHERITE : ToolTierUpgrades.DIAMOND), type + " engineering rack is maxed");
                    }
                    if (!type.equals(BestMechProgression.ENGINEERING)) {
                        int builtin = type.equals(BestMechProgression.UNIVERSAL) ? 1 : 0;
                        h.assertTrue(mech.droneCountOf(BestMechDrones.Kind.ATTACK) == BestMechDrones.LIMIT + builtin
                                && mech.droneCountOf(BestMechDrones.Kind.DEFENSE) == BestMechDrones.LIMIT + builtin, type + " combat drones are maxed");
                    }
                    p.setItemInHand(InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY);
                    h.assertTrue(mech.interact(p, InteractionHand.MAIN_HAND).consumesAction() && p.getVehicle() == mech,
                            type + " creative player mounts without knowledge");
                    mech.setOnGround(true);
                    double startZ = mech.getZ();
                    p.setPlayerInput(0, 1, false, false);
                    mech.tick();
                    h.assertTrue(mech.getZ() > startZ, type + " creative player drives without knowledge");
                } finally { p.stopRiding(); mech.discard(); }
            }
        } finally { p.stopRiding(); p.getInventory().clearContent(); }
        h.succeed();
    }
}
