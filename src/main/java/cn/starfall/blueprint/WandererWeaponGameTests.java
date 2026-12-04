package cn.starfall.blueprint;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("starfall_blueprint_fusion")
@PrefixGameTestTemplate(false)
public final class WandererWeaponGameTests {
    @GameTest(template = "combat_arena")
    public static void froststringDrawScalesDamageAndSlowsFalls(GameTestHelper h) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(3, 3, 2))));
        var bow = WandererWeapons.BOW.get();
        var stack = bow.getDefaultInstance();
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        bow.use(h.getLevel(), player, InteractionHand.MAIN_HAND);
        int duration = bow.getUseDuration(stack, player);
        player.setDeltaMovement(0.2, -0.8, 0.1);
        player.fallDistance = 5;
        bow.onUseTick(h.getLevel(), player, stack, duration - 8);
        h.assertTrue(player.getDeltaMovement().equals(new Vec3(0.2, -0.1, 0.1)) && player.fallDistance == 0,
                "Drawing a bow only brakes vertical motion and resets accumulated fall distance");

        AABB search = player.getBoundingBox().inflate(6);
        player.setDeltaMovement(Vec3.ZERO);
        bow.releaseUsing(stack, h.getLevel(), player, duration - 3);
        h.assertTrue(h.getLevel().getEntitiesOfClass(FroststringArrow.class, search).isEmpty(),
                "Tapping the bow below minimum draw must not spawn an arrow");
        bow.releaseUsing(stack, h.getLevel(), player, duration - 16);
        var half = h.getLevel().getEntitiesOfClass(FroststringArrow.class, search).getFirst();
        double halfDamage = half.getBaseDamage() * half.getDeltaMovement().length();
        half.discard();
        bow.releaseUsing(stack, h.getLevel(), player, duration - 32);
        var full = h.getLevel().getEntitiesOfClass(FroststringArrow.class, search).getFirst();
        h.assertTrue(full.getBaseDamage() * full.getDeltaMovement().length() > 3 * halfDamage,
                "Full draw deals more than triple the raw impact damage of a half draw");
        full.discard();
        h.succeed();
    }

    @GameTest(template = "combat_arena")
    public static void froststringFullDrawStaysFlatPast120Blocks(GameTestHelper h) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(3, 75, 2))));
        var arrow = new FroststringArrow(h.getLevel(), player, 1);
        arrow.shoot(0, 0, 1, FroststringBow.launchSpeed(1), 0);
        Vec3 start = arrow.position();
        for (int i = 0; i < 23; i++) arrow.tick();
        h.assertTrue(!arrow.isRemoved() && arrow.getZ() - start.z > 120 && Math.abs(arrow.getY() - start.y) < 0.01,
                "A level full draw should travel beyond 120 blocks without dropping");
        arrow.discard();
        h.succeed();
    }

    @GameTest(template = "combat_arena")
    public static void flashfangStopsAtWallsAndRewardsHits(GameTestHelper h) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        Vec3 start = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(4, 2, 1)));
        player.setPos(start);
        var dagger = WandererWeapons.DAGGER.get();
        var stack = dagger.getDefaultInstance();
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var target = h.spawn(EntityType.COW, 4, 2, 5);
        target.setNoAi(true);
        var second = h.spawn(EntityType.COW, 4, 2, 6);
        h.setBlock(new BlockPos(4, 2, 3), Blocks.STONE);
        h.setBlock(new BlockPos(4, 3, 3), Blocks.STONE);
        dagger.use(h.getLevel(), player, InteractionHand.MAIN_HAND);
        h.assertTrue(player.getZ() - start.z < 1.5 && target.isAlive() && player.getCooldowns().isOnCooldown(dagger),
                "The wall stops the dash and protects the target");
        h.setBlock(new BlockPos(4, 2, 3), Blocks.AIR);
        h.setBlock(new BlockPos(4, 3, 3), Blocks.AIR);
        player.setPos(start);
        dagger.use(h.getLevel(), player, InteractionHand.MAIN_HAND);
        h.assertTrue(player.position().equals(start), "Cooldown prevents a second dash");
        for (int i = 0; i < 25; i++) player.getCooldowns().tick();
        h.assertTrue(player.getCooldowns().isOnCooldown(dagger), "The dash can be used again after 26 ticks");
        player.getCooldowns().tick();
        dagger.use(h.getLevel(), player, InteractionHand.MAIN_HAND);
        h.assertTrue(player.getZ() - start.z > 2 && player.getZ() < target.getZ() && !target.isAlive()
                && second.getHealth() == second.getMaxHealth(), "A clear dash hits only the first target and stops before it");
        for (int i = 0; i < 11; i++) player.getCooldowns().tick();
        h.assertTrue(player.getCooldowns().isOnCooldown(dagger), "A hit consumes the first 11 cooldown ticks");
        player.getCooldowns().tick();
        h.assertTrue(!player.getCooldowns().isOnCooldown(dagger), "A hit reduces cooldown to 12 ticks");

        Vec3 clear = start.add(0, 75, 0);
        player.setPos(clear);
        dagger.use(h.getLevel(), player, InteractionHand.MAIN_HAND);
        h.assertTrue(player.position().distanceTo(clear.add(0, 0, 12)) < 0.01,
                "An unobstructed dash travels 12 blocks");
        h.succeed();
    }

    @GameTest(template = "combat_arena")
    public static void excaliburDamagesImpactAreaWithoutPassingWalls(GameTestHelper h) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(3, 2, 1))));
        var direct = h.spawn(EntityType.COW, 3, 2, 5);
        var exposed = h.spawn(EntityType.COW, 5, 2, 5);
        var covered = h.spawn(EntityType.COW, 1, 2, 5);
        direct.setNoAi(true);
        for (int y = 2; y <= 4; y++) {
            h.setBlock(new BlockPos(3, y, 3), Blocks.STONE);
            for (int z = 3; z <= 6; z++) h.setBlock(new BlockPos(2, y, z), Blocks.STONE);
        }
        Vec3 aim = direct.getBoundingBox().getCenter().subtract(player.getEyePosition());
        player.setYRot((float) Math.toDegrees(Math.atan2(-aim.x, aim.z)));
        player.setXRot((float) -Math.toDegrees(Math.atan2(aim.y, aim.horizontalDistance())));
        ExcaliburPro.fire(h.getLevel(), player, 1);
        h.assertTrue(direct.getHealth() == direct.getMaxHealth() && exposed.getHealth() == exposed.getMaxHealth(),
                "A wall blocks the shot and prevents a shockwave");
        for (int y = 2; y <= 4; y++) h.setBlock(new BlockPos(3, y, 3), Blocks.AIR);

        var sword = WandererWeapons.SWORD.get();
        var stack = sword.getDefaultInstance();
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        sword.use(h.getLevel(), player, InteractionHand.MAIN_HAND);
        int duration = sword.getUseDuration(stack, player);
        sword.releaseUsing(stack, h.getLevel(), player, duration - 9);
        h.assertTrue(direct.getHealth() == direct.getMaxHealth(), "An early release leaves targets unharmed");
        sword.releaseUsing(stack, h.getLevel(), player, duration - 40);
        h.assertTrue(!direct.isAlive() && exposed.getHealth() < exposed.getMaxHealth()
                && covered.getHealth() == covered.getMaxHealth() && player.getCooldowns().isOnCooldown(sword),
                "Full charge damages direct and exposed targets, respects cover and starts cooldown");
        h.succeed();
    }
}
