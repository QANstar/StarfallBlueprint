package cn.starfall.blueprint;

import com.mojang.authlib.GameProfile;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.*;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("starfall_blueprint_lingchuan")
@PrefixGameTestTemplate(false)
public final class BlackFingerGameTests {
    private static FakePlayer player(GameTestHelper h) {
        var p=FakePlayerFactory.get(h.getLevel(),new GameProfile(UUID.randomUUID(),"BlackFingerTest"));
        p.setGameMode(GameType.SURVIVAL);
        p.setPos(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(8,5,8))));
        p.setYRot(0);
        return p;
    }

    @GameTest(template="combat")
    public static void backLauncherDrivesControllerAndRecallStopsVolley(GameTestHelper h) {
        var p=player(h);
        var parts=new ArrayList<ItemStack>();
        for (int i=0;i<8;i++) parts.add(CatalogueContent.stack(Lingchuan.baseKey(i,3),1));
        h.assertFalse(BlackDogArmor.has(BlackDogArmor.build(parts),"barrage"),"Tier III does not unlock the trophy");
        var watch=BlackDogArmor.build(parts,List.of(CatalogueContent.stack("blackdog_component_barrage",1)));
        parts.set(2,BlackFinger.CORE.toStack());
        var bare=BlackDogArmor.build(parts);
        h.assertTrue(BlackDogArmor.capacity(bare)==2000000 && !BlackDogArmor.has(bare,"barrage"),"IV core alone grants no weapon");
        BlackDogArmor.setCharge(watch,200000);
        p.getInventory().setItem(1,watch);
        p.setItemInHand(InteractionHand.MAIN_HAND,CatalogueContent.stack("blackdog_fire_control",1));
        h.assertTrue(BlackDogArmor.toggle(p,watch) && BlackDogArmor.selectSystem(p,BlackDogArmor.SYSTEMS.indexOf("barrage")),"Controller exposes barrage");
        int energy=BlackDogArmor.charge(watch);
        p.getMainHandItem().use(p.level(),p,InteractionHand.MAIN_HAND);
        p.setXRot(-45);p.setYRot(0);
        var origin=p.getEyePosition();
        for (int i=0;i<10;i++){
            if(i==2){p.setYRot(180);p.setPos(p.position().add(1,0,0));}
            BlackDogBarrage.tick(p,watch);
        }
        h.assertTrue(BlackDogArmor.charge(watch)==energy-48000,"Salvo costs energy only once");
        BlackDogArmor.recall(p,watch);
        for (int i=0;i<72;i++) BlackDogBarrage.tick(p,watch);
        var missiles=h.getLevel().getEntitiesOfClass(BlackDogMissile.class,p.getBoundingBox().inflate(3),m->m.barrageTarget!=null);
        h.assertTrue(missiles.size()==4,"One launch per three ticks and no launches after recall");
        h.assertTrue(missiles.stream().filter(m->m.barrageTarget.z>origin.z).count()==1
                && missiles.stream().filter(m->m.position().distanceTo(p.getEyePosition())<.01 && m.barrageTarget.z<origin.z).count()==3,
                "New missiles must follow movement and aim without retargeting the first");
        h.assertTrue(missiles.stream().allMatch(m->m.getDeltaMovement().cross(m.barrageTarget.subtract(m.position())).length()>.01),
                "Barrage launched in a straight line");
        missiles.forEach(Entity::discard);
        h.succeed();
    }

    @GameTest(template="combat")
    public static void enhancedBarrageUsesItsOwnAmmoAndPowerTracks(GameTestHelper h) {
        var p=player(h);
        var parts=new ArrayList<ItemStack>();
        for(int i=0;i<8;i++)parts.add(CatalogueContent.stack(Lingchuan.baseKey(i,4),1));
        var rack=BlackDogTuning.upgraded(CatalogueContent.stack("blackdog_component_barrage",1),BlackDogTuning.Stat.BARRAGE);
        rack=BlackDogTuning.upgraded(rack,BlackDogTuning.Stat.EFFICIENCY);
        var watch=BlackDogArmor.build(parts,List.of(rack,CatalogueContent.stack("blackdog_component_flight",1),
                CatalogueContent.stack("blackdog_component_cloak",1)));
        BlackDogArmor.setCharge(watch,100000);
        h.assertTrue(BlackDogBarrage.start(p,watch),"Tier IV back fits launcher, flight and cloak");
        for(int i=0;i<100;i++)BlackDogBarrage.tick(p,watch);
        var missiles=h.getLevel().getEntitiesOfClass(BlackDogMissile.class,p.getBoundingBox().inflate(3),m->m.getOwner()==p);
        h.assertTrue(missiles.size()==26 && BlackDogArmor.charge(watch)==55840,"Two additional missiles and 8% less cost");
        missiles.forEach(Entity::discard);
        h.succeed();
    }

    @GameTest(template="combat")
    public static void heavyMissileEmitsOneExpandingRing(GameTestHelper h){
        var level=h.getLevel();
        var pad=h.absolutePos(new BlockPos(12,5,12));
        level.setBlockAndUpdate(pad,Blocks.BEDROCK.defaultBlockState());
        var missile=BlackDogWeapons.MISSILE.get().create(level);
        missile.setPos(pad.getCenter().add(0,2,0));
        missile.barrageTarget=pad.getCenter();
        missile.setDeltaMovement(0,-1.8,0);
        level.addFreshEntity(missile);
        missile.tick();
        var effects=level.getEntitiesOfClass(BlackDogBeam.class,new net.minecraft.world.phys.AABB(pad).inflate(1),
                b->b.style()==BlackDogBeam.BARRAGE_IMPACT);
        h.assertTrue(missile.isRemoved() && effects.size()==1,"One expanding wave on ground impact");
        var wave=effects.getFirst();
        h.runAfterDelay(10,()->h.assertFalse(wave.isRemoved(),"Wave remains visible while expanding"));
        h.runAfterDelay(19,()->{
            h.assertTrue(wave.isRemoved() && wave.tickCount==18,"Wave expires after 18 ticks");
            h.succeed();
        });
    }

    @GameTest(template="combat")
    public static void witherKnotRushesThenCutsFiveTimes(GameTestHelper h) {
        var p=player(h);
        var mob=h.spawn(EntityType.IRON_GOLEM,8,5,14);
        mob.setYRot(0);
        var sword=new NightKatana.Build(true,false,NightKatana.Fitting.NONE,NightKatana.Fitting.NONE,NightKatana.Fitting.WITHER).model(false);
        p.setItemInHand(InteractionHand.MAIN_HAND,sword);
        var chain=new NightKatana.Chain();
        chain.next(sword,true,100);
        chain.next(sword,true,104);
        h.assertTrue(chain.next(sword,true,108)==NightKatana.Move.FLURRY,"Knot maps triple right click to flurry");
        var wall=h.absolutePos(new BlockPos(8,6,11));
        h.getLevel().setBlockAndUpdate(wall,Blocks.STONE.defaultBlockState());
        h.getLevel().setBlockAndUpdate(wall.above(),Blocks.STONE.defaultBlockState());
        h.assertTrue(KatanaSkills.Flurry.begin(p,mob)==null,"No target lock through cover");
        var blocked=KatanaSkills.Flurry.begin(p,null);
        for(int i=0;i<10;i++){
            blocked.tick(p);
            p.move(MoverType.SELF,p.getDeltaMovement());
        }
        h.assertTrue(p.getBoundingBox().maxZ<=wall.getZ() && mob.getHealth()==mob.getMaxHealth(),"Free dash stops at wall");
        p.setPos(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(8,5,8))));
        h.getLevel().removeBlock(wall,false);
        h.getLevel().removeBlock(wall.above(),false);
        h.assertTrue(KatanaSkills.aimed(p)==mob,"Clear reticle acquires target");
        var attack=KatanaSkills.Flurry.begin(p,mob);
        double start=p.getZ();
        h.assertTrue(attack!=null && p.getZ()==start,"Casting does not teleport");
        float before=mob.getHealth();
        int ticks=0;
        while(!attack.tick(p) && ++ticks<30){
            p.move(MoverType.SELF,p.getDeltaMovement());
            if(ticks==1)h.assertTrue(p.getZ()>start && p.getZ()<=start+2.26,"Intermediate position");
        }
        h.assertTrue(ticks>=14 && ticks<30 && p.getZ()<mob.getZ(),"Stops in front before strikes");
        h.assertTrue(before-mob.getHealth()==35 && mob.isOnFire() && mob.hasEffect(MobEffects.WITHER),"Five hits inflict burn and wither");
        p.setXRot(-75);
        double y=p.getY();
        var ascent=KatanaSkills.Flurry.begin(p,null);
        for(int i=0;i<8;i++){
            ascent.tick(p);
            p.move(MoverType.SELF,p.getDeltaMovement());
        }
        h.assertTrue(p.getY()-y>16 && p.getY()-y<=18,"Aim into the sky without a target");
        p.setPos(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(8,5,8))));
        mob.setPos(p.position().add(0,9,9));
        var pursuit=KatanaSkills.Flurry.begin(p,mob);
        h.assertTrue(pursuit!=null,"Airborne enemy can be targeted from the ground");
        for(int i=0;i<8;i++){
            pursuit.tick(p);
            p.move(MoverType.SELF,p.getDeltaMovement());
        }
        h.assertTrue(p.distanceTo(mob)<2 && p.getY()>y+7,"Rush closes vertical and horizontal distance");
        h.succeed();
    }

    @GameTest(template="combat")
    public static void woundedCommanderAscendsThenBombards(GameTestHelper h) {
        var level=h.getLevel();
        var boss=h.spawn(BlackFinger.TYPE.get(),8,5,8);
        boss.tickCount=1;
        var t=h.spawn(EntityType.IRON_GOLEM,8,5,15);
        boss.setTarget(t);
        h.assertTrue(boss.getMainHandItem().is(NightKatana.SWORD.get()) && boss.getItemBySlot(EquipmentSlot.CHEST).getItem() instanceof BlackDogArmor.Projection,"Wears Black Dog and carries Night Watch");
        boss.setHealth(boss.getMaxHealth()/2);
        for (int i=0;i<32;i++) boss.customServerAiStep();
        var area=boss.getBoundingBox().inflate(20);
        h.assertTrue(boss.isNoGravity() && boss.getDeltaMovement().y>0 && level.getEntitiesOfClass(BlackDogMissile.class,area).isEmpty(),"Ascent precedes the first missile");
        for (int i=0;i<120;i++) boss.customServerAiStep();
        var missiles=level.getEntitiesOfClass(BlackDogMissile.class,area,m->m.barrageTarget!=null && m.getOwner()==boss);
        h.assertTrue(missiles.size()==40 && missiles.stream().map(Entity::getDeltaMovement).distinct().count()>30,"Opening barrage spreads forty missiles");
        missiles.forEach(Entity::discard);
        var tag=new CompoundTag();
        boss.addAdditionalSaveData(tag);
        var restored=BlackFinger.TYPE.get().create(level);
        restored.readAdditionalSaveData(tag);
        restored.setPos(boss.position());
        restored.tickCount=1;
        restored.setTarget(t);
        restored.customServerAiStep();
        h.assertTrue(restored.isNoGravity() && restored.getDeltaMovement().horizontalDistance()>0,"Reload resumes aerial pursuit");
        boss.discard();
        restored.discard();
        h.succeed();
    }

    @GameTest(template="combat")
    public static void openingSquadAndProtectedCover(GameTestHelper h) {
        var level=h.getLevel();
        var center=h.absolutePos(new BlockPos(16,6,16));
        for (int i=0;i<12;i++) {
            double a=i*Math.PI/6,r=i%2==0 ? 10:15;
            var pad=BlockPos.containing(Vec3.atBottomCenterOf(center).add(Math.cos(a)*r,0,Math.sin(a)*r));
            level.setBlockAndUpdate(pad.below(),Blocks.STONE.defaultBlockState());
        }
        var boss=h.spawn(BlackFinger.TYPE.get(),16,6,16);
        var t=h.spawn(EntityType.IRON_GOLEM,16,6,22);
        boss.tickCount=1;
        boss.setTarget(t);
        var wall=center.offset(0,1,3);
        for(int y=0;y<3;y++) {
            level.setBlockAndUpdate(wall.above(y),Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(wall.above(y).south(),Blocks.BEDROCK.defaultBlockState());
        }
        for(int i=0;i<30;i++) boss.customServerAiStep();
        var units=level.getEntitiesOfClass(BlackDogSoldier.class,boss.getBoundingBox().inflate(18),s->boss.getUUID().equals(s.commander));
        h.assertTrue(units.size()==12 && units.stream().allMatch(s->s.getTarget()==t),"One ground squad of twelve focuses the target");
        h.assertTrue(!level.getBlockState(wall).is(Blocks.STONE) || !level.getBlockState(wall.above()).is(Blocks.STONE),"Cannon removes ordinary cover");
        h.assertTrue(level.getBlockState(wall.south()).is(Blocks.BEDROCK) && t.getHealth()==t.getMaxHealth(),"Bedrock stops the cannon and damage");
        units.forEach(Entity::discard);
        level.getEntitiesOfClass(BlackDogMissile.class,boss.getBoundingBox().inflate(2),m->m.getOwner()==boss).forEach(Entity::discard);
        boss.discard();
        h.succeed();
    }

    @GameTest(template="combat")
    public static void naturalFrontlineIsOpenAndLevel(GameTestHelper h) {
        var level=h.getLevel();
        var access=level.registryAccess();
        long seed=20261226L;
        var gen=access.registryOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.NORMAL).createWorldDimensions().overworld();
        var noise=RandomState.create(access.registryOrThrow(Registries.NOISE_SETTINGS).getOrThrow(NoiseGeneratorSettings.OVERWORLD),
                access.lookupOrThrow(Registries.NOISE),seed);
        var id=StarfallBlueprint.id("lingchuan_frontline_base");
        var site=access.registryOrThrow(Registries.STRUCTURE).get(id);
        var set=access.registryOrThrow(Registries.STRUCTURE_SET).get(id);
        var placement=(RandomSpreadStructurePlacement)set.placement();
        for (int i=0;i<512;i++) {
            var chunk=placement.getPotentialStructureChunk(seed,(i%32-16)*placement.spacing(),(i/32-8)*placement.spacing());
            var ctx=new Structure.GenerationContext(access,gen,gen.getBiomeSource(),noise,level.getStructureManager(),seed,chunk,level,site.biomes()::contains);
            var point=site.findValidGenerationPoint(ctx);
            if (point.isEmpty()) continue;
            var box=point.get().getPiecesBuilder().build().calculateBoundingBox();
            h.assertTrue(box.getXSpan()==65 && box.getZSpan()==65 && box.getYSpan()==27,"Frontline bounds");
            for (int x=-24;x<=24;x++) for (int z=-24;z<=24;z++) {
                h.assertTrue(LingchuanFront.block(x,0,z)!=Blocks.AIR,"Continuous arena floor");
                for (int y=1;y<=20;y++) h.assertTrue(LingchuanFront.block(x,y,z)==Blocks.AIR,"Clear airspace");
            }
            h.succeed();
            return;
        }
        h.fail("No natural frontline on the normal overworld seed");
    }

    @GameTest(template="combat")
    public static void frontlineOneVictoryBeforeExtraction(GameTestHelper h) {
        var level=h.getLevel();
        var site=h.absolutePos(new BlockPos(8,5,8));
        var boss=LingchuanFront.begin(level,site);
        h.assertTrue(boss!=null && LingchuanFront.begin(level,site)==null,"One boss per base");
        var ground=boss.getBoundingBox().inflate(2);
        boss.hurt(level.damageSources().genericKill(),10000);
        var loot=level.getEntitiesOfClass(ItemEntity.class,ground);
        h.assertTrue(loot.size()==7 && loot.stream().noneMatch(d->d.getItem().is(BlackFinger.CORE.get()))
                && loot.stream().anyMatch(d->NightKatana.Fitting.of(d.getItem())==NightKatana.Fitting.WITHER),"Materials and fittings before flight");
        var supply=loot.stream().map(d->d.getItem().copy()).toList();
        var launcher=supply.stream().filter(s->s.is(CatalogueContent.item("blackdog_component_barrage"))).findFirst().orElseThrow();
        var bases=new ArrayList<ItemStack>();
        for(int i=0;i<8;i++)bases.add(CatalogueContent.stack(Lingchuan.baseKey(i,3),1));
        bases.set(2,BlackDogTuning.upgraded(bases.get(2),BlackDogTuning.Stat.CAPACITY));
        var recipes=level.getRecipeManager();
        // This order exercises both tiers of the reusable core.
        for(int i=0;i<8;i++){
            var key=Lingchuan.baseKey(i,4);
            var recipe=recipes.byKey(StarfallBlueprint.id(key)).orElseThrow().value();
            var grid=new ArrayList<ItemStack>();
            for(var ingredient:recipe.getIngredients()){
                if(grid.size()==4)grid.add(bases.get(i));
                else if(i!=2 && grid.size()==7)grid.add(bases.get(2));
                else {
                    var stack=supply.stream().filter(s->!s.isEmpty()&&ingredient.test(s)).findFirst().orElseThrow();
                    grid.add(stack.split(1));
                }
            }
            var input=CraftingInput.of(3,3,grid);
            var match=recipes.getRecipeFor(RecipeType.CRAFTING,input,level).orElseThrow().value();
            var remainder=match.getRemainingItems(input);
            h.assertTrue(remainder.get(4).isEmpty() && (i==2?remainder.get(7).isEmpty():ItemStack.matches(remainder.get(7),bases.get(2))),
                    "Consumes predecessor, returns only calibration core");
            bases.set(i,match.assemble(input,level.registryAccess()));
            h.assertTrue(bases.get(i).is(CatalogueContent.item(key)),"Crafted "+key+" from one victory");
        }
        var watch=BlackDogArmor.build(bases,List.of(launcher));
        h.assertTrue(BlackDogArmor.capacity(watch)==2200000 && BlackDogArmor.has(watch,"barrage"),"Full tuned IV suit and back launcher");
        for (int i=0;i<24;i++) boss.tick();
        h.assertTrue(!boss.isRemoved() && boss.getY()>site.getY()+20,"Commander climbs visibly before vanishing");
        for (int i=0;i<10;i++) boss.tick();
        h.assertTrue(boss.isRemoved() && LingchuanFront.begin(level,site)==null,"Cleared bases stay cleared");
        h.succeed();
    }
}
