package cn.starfall.blueprint;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("starfall_blueprint_legion")
@PrefixGameTestTemplate(false)
public final class BestB05GameTests {
    private static BestLegion unit(GameTestHelper h,BestLegion.Kind kind,Vec3 pos) {
        var m=BestLegion.ENTITIES.get(kind).get().create(h.getLevel());
        m.setPos(pos);h.getLevel().addFreshEntity(m);return m;
    }
    private static void step(BestLegion mob,int ticks) {
        for(int i=0;i<ticks;i++) { mob.tickCount++;mob.squad.tick(); }
    }
    @GameTest(template="combat_arena",batch="b05_spawn")
    public static void squadCommand(GameTestHelper h) {
        var world=h.getLevel();var server=world.getServer();
        var pos=h.absolutePos(new BlockPos(7,10,7));var box=new AABB(pos).inflate(7);
        for(int x=-5;x<=5;x++) for(int z=-3;z<=3;z++) world.setBlockAndUpdate(pos.offset(x,-1,z),Blocks.STONE.defaultBlockState());
        var src=server.createCommandSourceStack().withLevel(world).withPosition(Vec3.atBottomCenterOf(pos)).withSuppressedOutput();
        world.setBlockAndUpdate(pos.offset(2,0,0),Blocks.STONE.defaultBlockState());
        server.getCommands().performPrefixedCommand(src,"best_squad ~ ~ ~");
        h.assertTrue(world.getEntitiesOfClass(Mob.class,box,BestSquad::member).isEmpty(),"obstruction rejects entire group");
        world.removeBlock(pos.offset(2,0,0),false);
        for(int n:new int[]{3,6}) {
            server.getCommands().performPrefixedCommand(src,"best_squad ~ ~ ~"+(n==3?"":" 6"));
            var group=world.getEntitiesOfClass(Mob.class,box,BestSquad::member);
            h.assertTrue(group.size()==n+4 && group.stream().allMatch(m->BestSquad.sameGroup(m,group.getFirst()) && BestSquad.anchor(m)!=null),"complete squad "+n+" got "+group.size());
            h.assertTrue(group.stream().anyMatch(BestSquad::hammer) && group.stream().anyMatch(BestSquad::sapper),"legacy members present");
            group.forEach(Mob::discard);
        }
        h.succeed();
    }
    @GameTest(template="combat_arena",batch="b05_scout")
    public static void reconIsNotSight(GameTestHelper h) {
        var at=h.absoluteVec(new Vec3(5.5,10,4.5));var level=h.getLevel();
        var wing=unit(h,BestLegion.Kind.RECON_WING,at.add(0,5,6));
        var gun=unit(h,BestLegion.Kind.RIVET_GUARD,at);
        var target=EntityType.IRON_GOLEM.create(level);target.setPos(at.add(0,0,9));level.addFreshEntity(target);
        for(int y=0;y<4;y++) level.setBlockAndUpdate(gun.blockPosition().offset(0,y,3),Blocks.STONE.defaultBlockState());
        var id=UUID.randomUUID();BestSquad.assign(wing,id,wing.position());BestSquad.assign(gun,UUID.randomUUID(),at);
        step(wing,6);step(gun,12);
        h.assertTrue(wing.getTarget()==target && !gun.searching() && gun.getTarget()==null,"no cross-squad report or wall lock");
        BestSquad.assign(gun,id,at);step(gun,10);
        h.assertTrue(gun.searching() && gun.getTarget()==null,"only coordinates shared");
        wing.discard();step(gun,1);
        h.assertTrue(!gun.searching() && gun.getNavigation().isDone(),"scout removal revokes path");
        h.assertTrue(!BestSquad.valid(gun,h.makeMockPlayer(GameType.SPECTATOR)) && !BestSquad.valid(gun,h.makeMockPlayer(GameType.CREATIVE)),"spectator and creative excluded");
        for(int y=0;y<4;y++) level.removeBlock(gun.blockPosition().offset(0,y,3),false);
        target.setInvisible(true);step(gun,10);h.assertTrue(gun.getTarget()==null,"no invisible lock");
        target.setInvisible(false);step(gun,10);h.assertTrue(gun.getTarget()==target,"visible target reacquired");
        gun.discard();target.discard();h.succeed();
    }
    @GameTest(template="combat_arena",batch="b05_volley")
    public static void rivetCadenceAndCover(GameTestHelper h) {
        var at=h.absoluteVec(new Vec3(4.5,10,3.5));var world=h.getLevel();
        var gun=unit(h,BestLegion.Kind.RIVET_GUARD,at);
        var target=EntityType.IRON_GOLEM.create(world);target.setPos(at.add(0,0,10));world.addFreshEntity(target);
        gun.setTarget(target);
        for(int i=0;i<25 && !gun.preparing();i++) step(gun,1);
        h.assertTrue(gun.preparing(),"brace before burst");
        var area=gun.getBoundingBox().inflate(4);
        java.util.function.IntSupplier shots=()->world.getEntitiesOfClass(Arrow.class,area,a->a.getOwner()==gun).size();
        step(gun,13);h.assertTrue(shots.getAsInt()==0,"warning duration");
        for(int i=1;i<=5;i++) { step(gun,i==1?1:3);h.assertTrue(shots.getAsInt()==i,"burst round "+i); }
        step(gun,43);h.assertTrue(gun.recovering() && shots.getAsInt()==5,"reload");
        var ally=SalvageBot.SAPPER.get().create(world);ally.setPos(at.add(0,0,3));world.addFreshEntity(ally);
        step(gun,27);h.assertTrue(shots.getAsInt()==5 && !BestSquad.valid(gun,ally),"sapper blocks firing lane");
        world.getEntitiesOfClass(Arrow.class,area).forEach(Arrow::discard);
        ally.discard();target.discard();gun.discard();h.succeed();
    }
    @GameTest(template="combat_arena",batch="b05_interrupt")
    public static void pounceAndStagger(GameTestHelper h) {
        var at=h.absoluteVec(new Vec3(4.5,10,3.5));var world=h.getLevel();
        var saw=unit(h,BestLegion.Kind.SAW_SPIDER,at);saw.setOnGround(true);
        var target=EntityType.IRON_GOLEM.create(world);target.setPos(at.add(0,0,3));world.addFreshEntity(target);saw.setTarget(target);
        for(int i=0;i<40 && !saw.preparing();i++) step(saw,1);
        h.assertTrue(saw.preparing(),"saw telegraphs");
        step(saw,10);h.assertTrue(saw.acting() && saw.getDeltaMovement().z>0,"saw launches");
        saw.setPos(at.add(0,0,2));step(saw,1);
        h.assertTrue(saw.recovering() && target.getHealth()<target.getMaxHealth(),"contact and retreat");
        BestSquad.impact(saw,65);h.assertTrue(!saw.staggered(),"below threshold");
        BestSquad.impact(saw,35);h.assertTrue(saw.staggered() && saw.getTarget()==null,"interrupt at threshold");
        var saved=new net.minecraft.nbt.CompoundTag();saw.addAdditionalSaveData(saved);
        h.assertTrue(saved.getInt("ShieldStagger")==60,"saw duration");
        saved.putInt("ShieldStagger",0);saw.readAdditionalSaveData(saved);BestSquad.impact(saw,100);
        h.assertTrue(!saw.staggered(),"repeat control resisted");
        target.discard();saw.discard();h.succeed();
    }
}
