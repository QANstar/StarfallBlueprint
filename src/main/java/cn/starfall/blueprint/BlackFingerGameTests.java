package cn.starfall.blueprint;

import com.mojang.authlib.GameProfile;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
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
    public static void siegeCoreDrivesControllerAndRecallStopsVolley(GameTestHelper h) {
        var p=player(h);
        var parts=new ArrayList<ItemStack>();
        for (int i=0;i<8;i++) parts.add(CatalogueContent.stack(Lingchuan.baseKey(i,3),1));
        h.assertFalse(BlackDogArmor.has(BlackDogArmor.build(parts),"barrage"),"Tier III does not unlock the trophy");
        parts.set(2,BlackFinger.CORE.toStack());
        var watch=BlackDogArmor.build(parts);
        h.assertTrue(BlackDogArmor.capacity(watch)==2000000 && BlackDogArmor.valid(watch),"IV core assembles in a regular watch");
        BlackDogArmor.setCharge(watch,200000);
        p.getInventory().setItem(1,watch);
        p.setItemInHand(InteractionHand.MAIN_HAND,CatalogueContent.stack("blackdog_fire_control",1));
        h.assertTrue(BlackDogArmor.toggle(p,watch) && BlackDogArmor.selectSystem(p,BlackDogArmor.SYSTEMS.indexOf("barrage")),"Controller exposes barrage");
        int energy=BlackDogArmor.charge(watch);
        p.getMainHandItem().use(p.level(),p,InteractionHand.MAIN_HAND);
        for (int i=0;i<10;i++) BlackDogBarrage.tick(p,watch);
        h.assertTrue(BlackDogArmor.charge(watch)==energy-48000,"Salvo costs energy only once");
        BlackDogArmor.recall(p,watch);
        for (int i=0;i<72;i++) BlackDogBarrage.tick(p,watch);
        var missiles=h.getLevel().getEntitiesOfClass(BlackDogMissile.class,p.getBoundingBox().inflate(3),m->m.barrageTarget!=null);
        h.assertTrue(missiles.size()==4,"One launch per three ticks and no launches after recall");
        missiles.forEach(Entity::discard);
        h.succeed();
    }

    @GameTest(template="combat")
    public static void witherKnotTeleportsToFrontAndCutsFiveTimes(GameTestHelper h) {
        // FakePlayer deliberately ignores teleport packets, so exercise the real server connection.
        var level=h.getLevel();
        var profile=new GameProfile(UUID.randomUUID(),"FlurryTest");
        var p=new ServerPlayer(level.getServer(),level,profile,ClientInformation.createDefault());
        var link=new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        var channel=new io.netty.channel.embedded.EmbeddedChannel(link);
        p.connection=new ServerGamePacketListenerImpl(level.getServer(),link,p,CommonListenerCookie.createInitial(profile,false));
        p.moveTo(h.absolutePos(new BlockPos(8,5,8)),0,0);
        var mob=h.spawn(EntityType.IRON_GOLEM,8,5,14);
        mob.setYRot(0);
        var sword=new NightKatana.Build(true,false,NightKatana.Fitting.NONE,NightKatana.Fitting.NONE,NightKatana.Fitting.WITHER).model(false);
        var chain=new NightKatana.Chain();
        chain.next(sword,true,100);
        chain.next(sword,true,104);
        h.assertTrue(chain.next(sword,true,108)==NightKatana.Move.FLURRY,"Knot maps triple right click to flurry");
        var wall=h.absolutePos(new BlockPos(8,6,11));
        h.getLevel().setBlockAndUpdate(wall,Blocks.STONE.defaultBlockState());
        h.getLevel().setBlockAndUpdate(wall.above(),Blocks.STONE.defaultBlockState());
        h.assertTrue(KatanaSkills.Flurry.begin(p,mob)==null,"No blink through cover");
        h.getLevel().removeBlock(wall,false);
        h.getLevel().removeBlock(wall.above(),false);
        h.assertTrue(KatanaSkills.aimed(p)==mob,"Clear reticle acquires target");
        var attack=KatanaSkills.Flurry.begin(p,mob);
        channel.finishAndReleaseAll();
        h.assertTrue(attack!=null && p.getZ()>mob.getZ(),"Blink lands on the facing side of the target");
        float before=mob.getHealth();
        for (int i=0;i<13;i++) h.assertTrue(attack.tick(p)==(i==12),"Flurry lasts thirteen ticks");
        h.assertTrue(before-mob.getHealth()==35 && mob.isOnFire() && mob.hasEffect(MobEffects.WITHER),"Five hits inflict burn and wither");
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
        h.assertTrue(loot.size()==6 && loot.stream().anyMatch(d->d.getItem().is(BlackFinger.CORE.get()))
                && loot.stream().anyMatch(d->NightKatana.Fitting.of(d.getItem())==NightKatana.Fitting.WITHER),"Six reward stacks before flight");
        for (int i=0;i<24;i++) boss.tick();
        h.assertTrue(!boss.isRemoved() && boss.getY()>site.getY()+20,"Commander climbs visibly before vanishing");
        for (int i=0;i<10;i++) boss.tick();
        h.assertTrue(boss.isRemoved() && LingchuanFront.begin(level,site)==null,"Cleared bases stay cleared");
        h.succeed();
    }
}
