package cn.starfall.blueprint;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.*;
import static cn.starfall.blueprint.BestSalvage.*;

@GameTestHolder("starfall_blueprint_legion")
@PrefixGameTestTemplate(false)
public final class BestB08GameTests {
    @GameTest(template="combat_arena",batch="b08_industry")
    public static void recycling(GameTestHelper h) {
        cn.starfall.blueprint.test.CatalogueGameTests.everyIndustrialProcessSurvivesReloadAndConservesInputs(h);
    }
    @GameTest(template="combat_arena",batch="b08_budget")
    public static void formations(GameTestHelper h) {
        var seen=EnumSet.noneOf(BestAssaultWave.class);
        for(int seed=0;seed<32;seed++) for(int tier=1;tier<=3;tier++) {
            var waves=BestAssaultWave.plan(tier,seed);seen.addAll(waves);
            h.assertTrue(waves.size()==tier*2+1 && waves.equals(BestAssaultWave.plan(tier,seed)),"Stable preview");
            for(var wave:waves) {
                var list=wave.budget(tier,20);
                h.assertTrue(list.size()==4*wave.roster(tier).size() && list.size()<=40 && Collections.frequency(list,BestAssaultWave.Unit.ELITE)<=2,"Deployment limits");
            }
        }
        h.assertTrue(seen.size()==9 && BestAssaultWave.percent(2)==155 && BestAssaultWave.percent(3)==205 && BestAssaultWave.percent(4)==250 && BestAssaultWave.elitePercent(10)==200,"Scaling");
        h.succeed();
    }
    private static int count(ServerPlayer p,String key) { return p.getInventory().countItem(CatalogueContent.item(key)); }
    @GameTest(template="combat_arena",batch="b08_field")
    public static void fieldSalvage(GameTestHelper h) {
        var w=h.getLevel();var c=h.absolutePos(new BlockPos(5,3,5));
        var recipe=(CraftingRecipe)w.getRecipeManager().byKey(StarfallBlueprint.id("best_assault_beacon")).orElseThrow().value();
        var grid=CraftingInput.of(3,3,List.of(new ItemStack(Items.GLASS),new ItemStack(Items.REDSTONE_TORCH),new ItemStack(Items.GLASS),
                CatalogueContent.stack("board",1),new ItemStack(Items.COMPASS),CatalogueContent.stack("board",1),
                CatalogueContent.stack("steel",1),CatalogueContent.stack("steel",1),CatalogueContent.stack("steel",1)));
        h.assertTrue(recipe.matches(grid,w) && recipe.assemble(grid,w.registryAccess()).is(BestAssaultBeacon.ITEM.get()),"Beacon crafting");
        var p=defender(h,c);
        try {
            var units=BestAssaultWave.Unit.values();
            var expected=List.of(SCRAP,FIRE,SCRAP,SERVO,SCRAP,SCRAP,SERVO,FIRE,PLATE,PLATE,FIRE,SERVO,CORE);
            for(int i=0;i<units.length;i++) {
                var m=units[i].type().create(w);m.setPos(c.getCenter());
                if(m instanceof FurnaceRepairDrone bee) { h.assertTrue(material(bee)==null,"Boss drone excluded");bee.fieldMode(); }
                w.addFreshEntity(m);m.hurt(p.damageSources().playerAttack(p),100000);
                var drops=w.getEntitiesOfClass(ItemEntity.class,m.getBoundingBox().inflate(2));var key=expected.get(i);
                h.assertTrue(drops.stream().filter(e->e.getItem().is(CatalogueContent.item(key))).mapToInt(e->e.getItem().getCount()).sum()==1,"Field drop "+units[i]);
                drops.forEach(ItemEntity::discard);m.discard();
            }
        } finally { p.discard(); }
        h.succeed();
    }
    private static CompoundTag run(ServerLevel w) {
        var rows=BestAssault.get(w).save(new CompoundTag(),w.registryAccess()).getList("Runs",Tag.TAG_COMPOUND);
        return rows.isEmpty()?null:rows.getCompound(0);
    }
    private static ServerPlayer defender(GameTestHelper h,BlockPos c) {
        var p=net.neoforged.neoforge.common.util.FakePlayerFactory.get(h.getLevel(),new com.mojang.authlib.GameProfile(UUID.randomUUID(),"Defender"));
        p.setGameMode(GameType.SURVIVAL);p.setInvulnerable(false);p.getAbilities().invulnerable=false;p.getInventory().clearContent();
        p.setPos(c.getCenter().add(0,1,0));p.getInventory().add(CatalogueContent.stack("common",24));
        h.getLevel().addNewPlayer(p);
        h.assertTrue(BestAssault.eligible(p),"Eligible survival defender");
        h.assertTrue(h.getLevel().players().contains(p),"Defender in level");return p;
    }
    // Isolated landing ring above the template. Advance only the encounter clock, not combat AI.
    private static void arena(GameTestHelper h,boolean victory) {
        var w=h.getLevel();var c=h.absolutePos(new BlockPos(8,32,8));var floor=new ArrayList<BlockPos>();
        var p=defender(h,c);var q=defender(h,c);var away=c.getCenter().add(50,0,0);q.setPos(away);
        var data=BestAssault.get(w);
        try {
            for(int x=-40;x<=40;x++) for(int z=-40;z<=40;z++) {
                int d=x*x+z*z;var b=c.offset(x,-1,z);
                if (d>=625 && d<=1600 && w.hasChunkAt(b) && w.isEmptyBlock(b)) { w.setBlock(b,Blocks.STONE.defaultBlockState(),2);floor.add(b); }
            }
            var beacon=BestAssaultBeacon.BLOCK.get();var state=beacon.defaultBlockState();w.setBlockAndUpdate(c,state);
            data.start(w,c,p,2,0);data.start(w,c,p,4,0);
            beacon.useWithoutItem(state,w,c,p,null);
            h.assertTrue(run(w)==null && count(p,"common")==24,"Locked tier, T4 and preview free");
            beacon.useWithoutItem(state,w,c,p,null);data.start(w,c,p,1,0);
            h.assertTrue(run(w)!=null && count(p,"common")==22,"Single charge on confirmation");
            data.control(w,c,p);data.step(w);h.assertTrue(run(w).getInt("Ready")==400 && run(w).getInt("PauseBudget")==2390,"Pause");data.control(w,c,p);
            if (!victory) {
                for(int i=0;i<40;i++) data.step(w);
                var mob=(Mob)w.getEntity(NbtUtils.loadUUID(run(w).getList("Units",Tag.TAG_INT_ARRAY).get(0)));
                mob.setPos(c.getCenter().add(2,0,0));data.step(w);
                h.assertTrue(run(w).getInt("Core")==97,"Core capture");
                for(int i=0;i<70;i++) data.step(w);
                h.assertTrue(run(w)==null && mob.isRemoved() && w.getBlockState(c).is(beacon),"Core loss cleans units, preserves beacon");
                data.start(w,c,p,1,1);p.setShiftKeyDown(true);data.control(w,c,p);h.assertTrue(run(w)!=null,"Abort confirmation");data.control(w,c,p);p.setShiftKeyDown(false);
                h.assertTrue(run(w)==null,"Aborted");data.start(w,c,p,1,2);p.setPos(away);
                for(int i=0;i<60;i++) data.step(w);
                h.assertTrue(run(w)==null && data.cleared(p)==0 && count(p,SCRAP)==0,"Abandon without rewards");
                p.setPos(c.getCenter().add(0,1,0));data.start(w,c,p,1,3);
                for(int i=0;i<40;i++) data.step(w);
                var missing=NbtUtils.loadUUID(run(w).getList("Units",Tag.TAG_INT_ARRAY).get(0));w.getEntity(missing).discard();
                for(int i=0;i<478;i++) data.step(w);
                h.assertTrue(run(w).getInt("Elapsed")==4790 && run(w).getList("Units",Tag.TAG_INT_ARRAY).contains(NbtUtils.createUUID(missing)),"Unresolved unit retained until timeout");
                data.step(w);h.assertTrue(run(w)==null && count(p,SCRAP)==0,"Timeout without payout");
            } else {
                for(int tier=1;tier<=3;tier++) {
                    if(tier>1) { data.start(w,c,p,tier,7);q.setPos(p.position()); }
                    int kills=0;
                    for(int i=0;i<450 && run(w)!=null;i++) {
                        data.step(w);var row=run(w);if(row==null) break;
                        for(var id:row.getList("Units",Tag.TAG_INT_ARRAY)) {
                            var m=(Mob)w.getEntity(NbtUtils.loadUUID(id));
                            h.assertTrue(m!=null && BestAssault.marked(m) && material(m)!=null,"Registered assault unit");
                            if(m instanceof BestLegion u && u.kind()==BestLegion.Kind.DELUGE) h.assertTrue(BestAssault.scale(u)==1.2f,"Elite scale");
                            var attacker=tier>1 && kills%2==1?q:p;
                            m.hurt(attacker.damageSources().playerAttack(attacker),100000);h.assertTrue(!m.isAlive(),"Kill "+m);
                            h.assertTrue(w.getEntitiesOfClass(ItemEntity.class,m.getBoundingBox().inflate(2),e->e.getItem().is(CatalogueContent.item(material(m)))).isEmpty(),"No field salvage during assault");
                            m.discard();kills++;
                            if(kills==2) {
                                q.setPos(away);p.setPos(away);data.step(w);
                                var saved=data.save(new CompoundTag(),w.registryAccess());data=BestAssault.load(saved,w.registryAccess());w.getDataStorage().set("best_assaults",data);
                                h.assertTrue(run(w).getInt("Absent")==10 && run(w).getInt("Players")==Math.min(tier,2),"Roster high water on reload");
                                p.setPos(c.getCenter().add(0,1,0));if(tier>1) q.setPos(p.position());
                            }
                        }
                    }
                    data.step(w);h.assertTrue(data.cleared(p)==tier && run(w)==null,"Clear T"+tier+" kills="+kills);
                    q.setPos(away);
                }
                h.assertTrue(count(p,"common")==12 && count(p,SCRAP)==24 && count(p,SERVO)==6 && count(p,PLATE)==5 && count(p,FIRE)==5 && count(p,CORE)==1,"Exact settlement");
                h.assertTrue(count(q,SCRAP)==20 && count(q,CORE)==1 && data.cleared(q)==0,"Contributor cannot skip T1");
            }
        } finally {
            BestAssault.get(w).cancel(w,c);w.removeBlock(c,false);for(var b:floor) w.removeBlock(b,false);p.discard();q.discard();
        }
        h.succeed();
    }
    @GameTest(template="combat_arena",batch="b08_win") public static void victory(GameTestHelper h) { arena(h,true); }
    @GameTest(template="combat_arena",batch="b08_loss") public static void defeat(GameTestHelper h) { arena(h,false); }
}
