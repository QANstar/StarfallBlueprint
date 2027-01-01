package cn.starfall.blueprint;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.*;
import net.minecraft.server.network.*;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("starfall_blueprint_esper")
@PrefixGameTestTemplate(false)
public final class EsperGameTests {
    @GameTest(template = "empty")
    public static void phase_solar_and_formation_motion(GameTestHelper h) {
        var l=h.getLevel();
        var p=player(h);
        var pos=Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(1,2,1)).atY(143));
        p.setPos(pos);
        p.setNoGravity(true);
        p.setXRot(0);
        p.setYRot(0);
        l.addNewPlayer(p);
        var t=net.minecraft.world.entity.EntityType.RAVAGER.create(l);
        t.moveTo(pos.add(0,0,10));
        t.setNoGravity(true);
        t.setNoAi(true);
        l.addFreshEntity(t);
        var d=Esper.data(p);
        Esper.activate(d,Esper.School.QUANTUM);
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,NightKatana.SWORD.toStack());
        var echo=PhaseEcho.spawn(p,pos.add(0,1,1),200,false);
        echo.form(t,0,1,160);
        h.assertTrue(echo.order(p,t,1,1),"Queue katana pass");
        for(int i=0;i<9;i++)echo.tick();
        h.assertTrue(Math.abs(echo.getX()-pos.x)>1.25,"Midpoint curves sideways");
        for(int i=0;i<11;i++)echo.tick();
        h.assertTrue(echo.cut()>=0 && t.getHealth()<t.getMaxHealth(),"Strike with synchronized move");
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new ItemStack(Items.BOW));
        p.startUsingItem(net.minecraft.world.InteractionHand.MAIN_HAND);
        for(int i=0;i<12;i++){p.doTick();echo.tick();}
        h.assertTrue(echo.isUsingItem() && echo.getUseItem()==echo.getMainHandItem()
                && echo.getTicksUsingItem()==p.getTicksUsingItem() && echo.getTicksUsingItem()>0,"Echo matches bow draw");
        p.stopUsingItem();
        echo.tick();
        h.assertTrue(!echo.isUsingItem(),"Echo drops draw on cancellation");
        var lead=new net.minecraft.world.entity.projectile.Arrow(l,p,new ItemStack(Items.ARROW),null);
        lead.shoot(0,0,1,3,0);
        l.addFreshEntity(lead);
        echo.tick();
        echo.tick();
        var arrows=l.getEntitiesOfClass(net.minecraft.world.entity.projectile.Arrow.class,p.getBoundingBox().inflate(20),
                a->a.getOwner()==p);
        h.assertTrue(arrows.size()==2 && arrows.stream().filter(a->a.getPersistentData().getBoolean("BaiwanVolley")).count()==1,
                "An arrow release yields one replica per echo, without recursion");
        arrows.forEach(net.minecraft.world.entity.Entity::discard);
        echo.discard();
        Esper.activate(d,Esper.School.THERMAL);
        d.putInt("Level_solar",4);
        d.putInt("Level_shock",1);
        d.putLong("GlacierUntil",l.getGameTime()+100);
        d.putInt("Heat",30);
        d.putBoolean("Mode",true);
        Esper.equip(p,Esper.Skill.SOLAR.ordinal(),0);
        float before=t.getHealth();
        long now=l.getGameTime();
        h.assertTrue(EsperChannel.begin(p,0,Esper.Skill.SOLAR,4,now),"Solar charge begins");
        for(int i=1;i<=60;i++){
            EsperChannel.hold(p,0,now+i);
            EsperChannel.tick(p,d,now+i);
        }
        h.assertTrue(!EsperChannel.active(p) && d.getInt("Heat")==0 && !d.contains("GlacierUntil"),"Solar launched with steam");
        h.runAfterDelay(14,()->{
            h.assertTrue(t.getHealth()<before-20,"Sun burst reaches the target");
            float after=t.getHealth();
            h.runAfterDelay(14,()->{
                h.assertTrue(t.getHealth()<after,"Steam updraft keeps dealing damage");
                t.discard();p.discard();h.succeed();
            });
        });
    }
    @GameTest(template = "empty")
    public static void phase_air_casts_and_combos(GameTestHelper h){
        var p=player(h);
        var l=h.getLevel();
        var origin=Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(1,2,1)).atY(207));
        p.moveTo(origin.x,origin.y,origin.z,0,0);
        var d=Esper.data(p);
        Esper.activate(d,Esper.School.QUANTUM);
        d.putInt("Coherence",50);
        h.assertTrue(PhaseCombat.cast(p,d,Esper.Skill.PROBE,1) && d.getInt("Coherence")==50,"No coherence on miss");
        for(var skill:java.util.List.of(Esper.Skill.INTERFERENCE,Esper.Skill.FISSION,Esper.Skill.RUPTURE))
            h.assertTrue(PhaseCombat.cast(p,d,skill,1),"Air cast "+skill);
        h.assertTrue(PhaseCombat.echoes(p).size()==2,"Place both echoes without a mob");
        PhaseCombat.clear(p);
        Esper.activate(d,Esper.School.THERMAL);
        d.putInt("Heat",0);
        for(var skill:java.util.List.of(Esper.Skill.FROSTBITE,Esper.Skill.GLACIER,Esper.Skill.EMBER,Esper.Skill.FLARE,Esper.Skill.INVERSION))
            h.assertTrue(PhaseCombat.cast(p,d,skill,1),"Air cast "+skill);
        h.assertTrue(d.getInt("Heat")==0,"Cannot farm heat from empty air");
        d.putInt("Level_shock",1);
        d.putInt("Level_cyclone",1);
        var first=target(l,origin.add(0,0,4));
        var last=target(l,origin.add(0,0,10));
        PhaseCombat.cast(p,d,Esper.Skill.SINK,2);
        PhaseCombat.cast(p,d,Esper.Skill.EMBER,2);
        h.assertTrue(first.isOnFire() && last.isOnFire() && !d.contains("SinkUntil"),"Jet pierces and consumes primer");
        PhaseCombat.cast(p,d,Esper.Skill.FLARE,2);
        PhaseCombat.cast(p,d,Esper.Skill.RIME,2);
        h.assertTrue(first.getDeltaMovement().z<0 && !first.isOnFire() && !d.contains("FlareUntil"),"Reverse vortex pulls inward");
        first.discard();last.discard();
        h.succeed();
    }
    @GameTest(template = "empty")
    public static void thermal_jet_rain_and_sword(GameTestHelper h) {
        var p=player(h);
        var l=h.getLevel();
        var pos=Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(2,2,2)).atY(165));
        p.moveTo(pos.x,pos.y,pos.z,0,0);
        p.setNoGravity(true);
        l.addNewPlayer(p);
        var d=Esper.data(p);
        Esper.activate(d,Esper.School.THERMAL);
        d.putBoolean("Mode",true);
        d.putInt("Level_flamethrower",2);
        d.putInt("Power",50);
        Esper.equip(p,Esper.Skill.FLAMETHROWER.ordinal(),0);
        var front=target(l,pos.add(0,0,4));
        var back=target(l,pos.add(0,0,10));
        var wall=BlockPos.containing(pos.add(0,1,7));
        l.setBlockAndUpdate(wall,Blocks.STONE.defaultBlockState());
        long now=l.getGameTime();
        h.assertTrue(EsperChannel.begin(p,0,Esper.Skill.FLAMETHROWER,2,now) && front.isOnFire()
                && !back.isOnFire(),"Jet hits first enemy but stops at wall");
        EsperChannel.tick(p,d,now+5);
        h.assertTrue(d.getInt("Power")==47 && EsperChannel.release(p,0,now+5) && !EsperChannel.active(p),"Jet upkeep and release");
        l.removeBlock(wall,false);
        front.discard();
        var rain=target(l,pos.add(-9,0,0));
        ThermalSkills.schedule(p,Esper.Skill.HAIL,rain.position(),3);
        p.setXRot(4);
        h.assertTrue(PhaseCombat.cast(p,d,Esper.Skill.GLACIER,1) && PhaseCombat.mark(back,now)<0,"Glacier marks aimed victim");
        h.assertTrue(PhaseCombat.cast(p,d,Esper.Skill.ICEBLADE,3),"Queue shatter");
        float before=back.getHealth();
        h.runAfterDelay(10,()->{
            h.assertTrue(PhaseCombat.mark(rain,l.getGameTime())<0 && back.getHealth()==before,"Rain pulses before sword landing");
            h.runAfterDelay(6,()->{
                h.assertTrue(back.getHealth()<before-30 && PhaseCombat.mark(back,l.getGameTime())==0,
                        "Shatter consumes frost: "+before+" -> "+back.getHealth()+" at "+back.position());
                rain.discard();back.discard();p.discard();h.succeed();
            });
        });
    }
    @GameTest(template="empty",timeoutTicks=340)
    public static void thermal_titan_guard(GameTestHelper h){
        var p=player(h);
        var l=h.getLevel();
        var base=h.absolutePos(new BlockPos(2,2,2)).atY(175);
        var pos=Vec3.atBottomCenterOf(base);
        p.moveTo(pos.x,pos.y,pos.z,0,0);
        p.setNoGravity(true);
        l.addNewPlayer(p);
        var d=Esper.data(p);
        Esper.activate(d,Esper.School.THERMAL);
        for(int x=-2;x<=2;x++)for(int z=1;z<=5;z++)l.setBlockAndUpdate(base.offset(x,-1,z),Blocks.STONE.defaultBlockState());
        h.assertTrue(PhaseCombat.cast(p,d,Esper.Skill.TITAN,1),"Summon on clear ground");
        var titan=l.getEntitiesOfClass(FrostTitan.class,p.getBoundingBox().inflate(6)).getFirst();
        h.assertTrue(!PhaseCombat.valid(p,titan),"Owner cannot freeze own guardian");
        var mob=net.minecraft.world.entity.EntityType.HUSK.create(l);
        mob.setNoAi(true);
        mob.setPos(titan.position().add(1.6,0,0));
        l.addFreshEntity(mob);
        h.runAfterDelay(12,()->{
            h.assertTrue(mob.getHealth()<mob.getMaxHealth(),"Guardian strikes hostile");
            mob.discard();
        });
        h.runAfterDelay(285,()->{
            h.assertTrue(titan.isRemoved(),"Guardian expires after 14s");
            for(int x=-2;x<=2;x++)for(int z=1;z<=5;z++)l.removeBlock(base.offset(x,-1,z),false);
            p.discard();h.succeed();
        });
    }
    @GameTest(template = "empty")
    public static void phase_boss_ultimates(GameTestHelper h){
        var p=player(h);
        var l=h.getLevel();
        var origin=Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(2,2,2)).atY(234));
        var boss=PhaseGear.BOSS.get().create(l);
        boss.setPos(origin);
        p.setPos(origin.add(0,0,15));
        l.addNewPlayer(p);
        for(int i=0;i<60;i++)p.tick(); // Vanilla spawn protection.
        h.assertTrue(boss.getScale()>1 && boss.beginUltimate(p)==Esper.Skill.STORM,"Distant target draws storm");
        for(int i=0;i<14;i++)boss.tickUltimate(l);
        h.assertTrue(p.getHealth()==20,"Telegraph does not hit");
        p.setPos(origin.add(4,0,15));
        boss.tickUltimate(l);
        h.assertTrue(p.getHealth()==20,"Old strike point can be dodged");
        for(int i=15;i<80;i++)boss.tickUltimate(l);
        h.assertTrue(p.getHealth()<20,"Following wave reacquires the target");
        p.setPos(origin.add(0,0,8));
        h.assertTrue(boss.beginUltimate(p)==Esper.Skill.SURGE,"Mid range thunder core");
        p.setPos(origin.add(0,0,3));
        h.assertTrue(boss.beginUltimate(p)==Esper.Skill.SANCTUM,"Close range domain");
        for(int i=0;i<20;i++)boss.tickUltimate(l);
        h.assertTrue(p.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN),"Domain pulse");
        p.discard();
        h.succeed();
    }
    @GameTest(template = "empty")
    public static void phase_stand_charge_and_return(GameTestHelper h){
        var level=h.getLevel();
        var pos=h.absolutePos(new BlockPos(2,2,2));
        var p=player(h);
        var hand=net.minecraft.world.InteractionHand.MAIN_HAND;
        var state=ChargeStand.BLOCK.get().defaultBlockState();
        level.setBlockAndUpdate(pos,state);
        var station=(ChargeStand.Station)level.getBlockEntity(pos);
        var port=level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK,pos,null);
        h.assertTrue(port!=null && port.receiveEnergy(6234,false)==6234,"Stand FE input");
        for(var s:java.util.List.of(PhaseGear.SUIT.get(1).toStack(),NightKatana.SWORD.toStack())){
            if (s.is(NightKatana.SWORD.get()))NightKatana.setPower(s,0);
            p.setItemInHand(hand,s);
            ChargeStand.BLOCK.get().useItemOn(s,state,level,pos,p,hand,null);
            h.assertTrue(p.getMainHandItem().isEmpty() && !station.item().isEmpty(),"Transfer device");
            station.charge();
            ChargeStand.BLOCK.get().useItemOn(ItemStack.EMPTY,state,level,pos,p,hand,null);
            h.assertTrue(station.item().isEmpty() && p.getMainHandItem().getCapability(
                    net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.ITEM).getEnergyStored()==
                    (p.getMainHandItem().is(NightKatana.SWORD.get())?2234:4000),"Return exactly the energy delivered");
        }
        h.assertTrue(port.getEnergyStored()==0,"No duplicated energy");
        h.succeed();
    }
    @GameTest(template = "empty")
    public static void phase_echo_formation_and_passive(GameTestHelper h){
        var p=player(h);
        var l=h.getLevel();
        p.setPos(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(2,2,2)).atY(200)));
        l.addNewPlayer(p);
        p.setNoGravity(true);
        var d=Esper.data(p);
        Esper.activate(d,Esper.School.QUANTUM);
        d.putInt("Level_echo",5);
        d.putInt("Rank_QUANTUM",7);
        d.putInt("Power",300);
        d.putBoolean("Mode",true);
        p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST,PhaseGear.SUIT.get(1).toStack());
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,NightKatana.SWORD.toStack());
        h.assertTrue(Esper.cast(p,0),"Hold ECHO");
        long start=l.getServer().overworld().getGameTime();
        for(int i=5;i<=105;i+=5) {
            EsperChannel.hold(p,0,start+i);
            EsperChannel.tick(p,d,start+i);
        }
        var list=PhaseCombat.echoes(p);
        h.assertTrue(list.size()==20 && d.getInt("Power")==191 && !EsperChannel.active(p),"20 copies, exact hold budget");
        h.assertTrue(list.stream().allMatch(e->e.getMainHandItem().is(NightKatana.SWORD.get()) &&
                e.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).is(PhaseGear.SUIT.get(1).get())),"Mirror gear");
        h.assertTrue(PhaseCombat.cast(p,d,Esper.Skill.CONVERGE,5) && list.stream().allMatch(PhaseEcho::formed),"Form arc");
        h.assertTrue(PhaseCombat.cast(p,d,Esper.Skill.CASCADE,4) && PhaseCombat.echoes(p).isEmpty(),"Consume echoes");
        h.assertTrue(PhaseCombat.cast(p,d,Esper.Skill.CONVERGE,3) && !PhaseCombat.echoes(p).isEmpty(),"Formation fallback");
        PhaseCombat.clear(p);p.discard();h.succeed();
    }
    @GameTest(template = "empty")
    public static void phase_electric_chain_and_water(GameTestHelper h) {
        var p=player(h);
        var l=h.getLevel();
        var pos=h.absolutePos(new BlockPos(2,2,2)).atY(180);
        p.setPos(Vec3.atBottomCenterOf(pos));
        var enemies=new java.util.ArrayList<net.minecraft.world.entity.monster.Zombie>();
        for(int i=0;i<4;i++) {
            var z=net.minecraft.world.entity.EntityType.ZOMBIE.create(l);
            z.moveTo(Vec3.atBottomCenterOf(pos.offset(i,0,3)));
            l.addFreshEntity(z);
            enemies.add(z);
        }
        PhaseBlade.strike(p,enemies.getFirst(),Esper.School.ELECTRIC,1);
        h.assertTrue(enemies.stream().allMatch(z->z.getHealth()<z.getMaxHealth()),"Chain reaches every nearby hostile");
        var d=Esper.data(p);
        Esper.activate(d,Esper.School.THERMAL);
        d.putInt("Level_cyclone",1);
        l.setBlockAndUpdate(pos.east().below(),Blocks.WATER.defaultBlockState());
        h.assertTrue(PhaseCombat.cast(p,d,Esper.Skill.RIME,3) && l.getBlockState(pos.east().below()).is(Blocks.FROSTED_ICE),"Frosted water");
        h.assertTrue(PhaseCombat.cast(p,d,Esper.Skill.FLARE,2) && !d.contains("RimeUntil"),"Consume Rime on cyclone");
        l.setBlockAndUpdate(pos.east().below(),Blocks.AIR.defaultBlockState());
        enemies.forEach(net.minecraft.world.entity.Entity::discard);
        h.succeed();
    }
    @GameTest(template = "empty")
    public static void phase_lab_structure_loot(GameTestHelper h) {
        var l=h.getLevel();
        var id=StarfallBlueprint.id("esper_laboratory");
        h.assertTrue(l.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE).containsKey(id),"Lab registered");
        var center=h.absolutePos(new BlockPos(2,2,2)).atY(245);
        var hall=new EsperLaboratory.Hall(center);
        var chunk=new net.minecraft.world.level.ChunkPos(center);
        var clip=net.minecraft.world.level.levelgen.structure.BoundingBox.fromCorners(center.offset(-16,-7,-14),center.offset(16,15,14));
        hall.postProcess(l,l.structureManager(),l.getChunkSource().getGenerator(),l.random,clip,chunk,center);
        var bosses=l.getEntitiesOfClass(RunawayEsper.class,new net.minecraft.world.phys.AABB(center).inflate(2));
        h.assertTrue(bosses.size()==1,"One boss in the lab");
        for(int x:new int[]{13,-13})for(int z:new int[]{-7,6}) {
            var chest=(net.minecraft.world.level.block.entity.ChestBlockEntity)l.getBlockEntity(center.offset(x,0,z));
            h.assertTrue(chest!=null && !chest.isEmpty(),"Cache resolves real loot");
        }
        bosses.forEach(net.minecraft.world.entity.Entity::discard);
        h.succeed();
    }
    @GameTest(template = "empty")
    public static void phase_boss_rewards_and_satellite(GameTestHelper h) {
        var p=player(h);
        var world=h.getLevel();
        var boss=h.spawn(PhaseGear.BOSS.get(),new BlockPos(2,2,2));
        h.assertTrue(boss.hurt(p.damageSources().playerAttack(p),5000),"Defeat runaway");
        var drops=world.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,boss.getBoundingBox().inflate(1));
        h.assertTrue(drops.stream().anyMatch(e->e.getItem().is(PhaseGear.CORE.get())) &&
                drops.stream().anyMatch(e->e.getItem().is(PhaseGear.SHARD.get())),"Core and clusters");
        var hand=net.minecraft.world.InteractionHand.MAIN_HAND;
        var helmet=PhaseGear.SUIT.getFirst().toStack();
        p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND,helmet);
        p.setItemInHand(hand,new ItemStack(PhaseGear.SHARD.get(),6));
        for(int i=0;i<3;i++) PhaseGear.SHARD.get().use(world,p,hand);
        h.assertTrue(PhaseGear.rank(helmet)==3 && p.getMainHandItem().isEmpty(),"Three tiers consume six clusters");
        p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND,ItemStack.EMPTY);
        p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD,helmet);
        p.setItemInHand(hand,Haijia.stack("hj_terminal",1));
        var fleet=OrbitalFleet.get(world).fleet(p);
        fleet.count[0]=1; fleet.active[0]=true; fleet.chargingEnabled=true; fleet.energy=2000;
        OrbitalFleet.playerTick(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(p));
        h.assertTrue(PhaseGear.energy(helmet)==200 && fleet.energy==1800,"Remote charging uses real satellite budget");
        h.succeed();
    }
    @GameTest(template = "empty")
    public static void phase_team_link(GameTestHelper h) {
        var p=player(h);
        var ally=player(h);
        var stranger=player(h);
        var world=h.getLevel();
        var board=world.getScoreboard();
        var team=board.addPlayerTeam("phase"+p.getId());
        for (var user:java.util.List.of(p,ally,stranger)) {
            world.addNewPlayer(user);
            user.setPos(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(1,2,1))));
            if (user!=stranger) board.addPlayerToTeam(user.getScoreboardName(),team);
        }
        try {
            var d=Esper.data(p);
            Esper.activate(d,Esper.School.QUANTUM);
            PhaseCombat.cast(p,d,Esper.Skill.LINK,1);
            PhaseCombat.cast(p,d,Esper.Skill.SHELTER,1);
            var resistance=net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE;
            h.assertTrue(ally.hasEffect(resistance) && ally.getEffect(resistance).getDuration()==220
                    && !stranger.hasEffect(resistance),"Linked guard extends for teammates only");
        } finally {
            board.removePlayerTeam(team);
            p.discard(); ally.discard(); stranger.discard();
        }
        h.succeed();
    }
    @GameTest(template = "empty")
    public static void phase_expansion_and_rotation(GameTestHelper h) {
        var p=player(h);
        var pos=h.absolutePos(new BlockPos(1,2,1));
        p.setPos(Vec3.atBottomCenterOf(pos.east()));
        h.getLevel().setBlockAndUpdate(pos,Esper.AWAKENER.get().defaultBlockState());
        var machine=EsperFacility.controller(h.getLevel(),pos);
        machine.energy.load(100000);
        var menu=new EsperMenu(1,p.getInventory(),ContainerLevelAccess.create(h.getLevel(),pos));
        p.containerMenu=menu;
        int awaken=menu.trainButton(Esper.Skill.ECHO);
        h.assertTrue(!menu.clickMenuButton(p,awaken) && machine.energy.getEnergyStored()==100000,"Phase II must be gated");
        var core=PhaseGear.CORE.toStack();
        Esper.AWAKENER.get().useItemOn(core,h.getLevel().getBlockState(pos),h.getLevel(),pos,p,
                net.minecraft.world.InteractionHand.MAIN_HAND,null);
        menu.broadcastChanges();
        h.assertTrue(core.isEmpty() && menu.expanded() && menu.clickMenuButton(p,awaken),"Install core then awaken");
        menu.broadcastChanges();
        Esper.award(Esper.data(p),100);
        h.assertTrue(menu.clickMenuButton(p,menu.trainButton(Esper.Skill.PROBE)),"Train quantum skill");
        h.assertTrue(menu.clickMenuButton(p,EsperMenu.SWITCH+Esper.School.THERMAL.ordinal()),"Switch to thermal");
        var active=java.util.EnumSet.noneOf(Esper.Skill.class);
        for (var row:RunawayEsper.ROTATIONS) active.addAll(java.util.List.of(row));
        for (var s:Esper.SKILLS) h.assertTrue(active.contains(s)!=s.passive(),"Rotation mismatch "+s);
        for (var school:Esper.School.values())
            h.assertTrue(EsperMenu.EQUIP+school.skills().size()*Esper.SLOTS<=EsperMenu.CLEAR,"Button overflow");
        h.succeed();
    }
    @GameTest(template = "empty")
    public static void phase_blade_inventory(GameTestHelper h) {
        var p=player(h);
        var b=new NightKatana.Build(NightKatana.ICE.get(),PhaseBlade.GRIP.get(),NightKatana.Fitting.NONE,
                NightKatana.Fitting.NONE,NightKatana.Fitting.NONE,Lingdie.Look.NATIVE);
        var sword=b.model(true);
        p.getInventory().setItem(0,sword);
        var box=PhaseBlade.CASE.toStack();
        box.set(net.minecraft.core.component.DataComponents.CONTAINER,
                net.minecraft.world.item.component.ItemContainerContents.fromItems(java.util.List.of(PhaseBlade.chip(3),PhaseBlade.chip(1))));
        p.getInventory().setItem(1,box);
        p.getInventory().setItem(3,PhaseBlade.chip(0));
        h.assertTrue(PhaseBlade.order(p).equals(java.util.List.of(3,1,0)) && !PhaseBlade.load(p,2),"Only carried keys");
        h.assertTrue(PhaseBlade.load(p,-1) && PhaseBlade.loaded(sword)==3 && PhaseBlade.active(p)==null,"Insertion delay");
        h.runAfterDelay(14,()->{
            h.assertTrue(PhaseBlade.active(p)==Esper.School.THERMAL,"Armed after insertion");
            p.getInventory().setItem(1,ItemStack.EMPTY);
            h.assertTrue(PhaseBlade.active(p)==null && PhaseBlade.load(p,-1) && PhaseBlade.loaded(sword)==0,"Removed case invalidates key");
            h.succeed();
        });
    }
    @GameTest(template = "empty")
    public static void phase_equipment_and_reactions(GameTestHelper h) {
        var p=player(h);
        var d=Esper.data(p);
        Esper.activate(d,Esper.School.THERMAL);
        for (var item:PhaseGear.SUIT) {
            var s=item.toStack();
            var port=s.getCapability(net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.ITEM);
            h.assertTrue(port!=null && port.receiveEnergy(80,false)==80,"FE capability");
            p.setItemSlot(item.get().getEquipmentSlot(),s);
        }
        Esper.refresh(p,d);
        h.assertTrue(d.getInt("Max")>=136 && d.getInt("Regen")>=8 && PhaseGear.cost(d,100)==88
                && PhaseGear.damage(p,100)>115,"All four powered stats");
        PhaseGear.drain(p);
        for (var s:p.getArmorSlots()) h.assertTrue(PhaseGear.energy(s)==40,"Exact draw");
        var cold=h.spawn(net.minecraft.world.entity.EntityType.COW,new BlockPos(1,2,2));
        var hot=h.spawn(net.minecraft.world.entity.EntityType.COW,new BlockPos(2,2,2));
        PhaseCombat.thermal(p,cold,false,1,false);
        PhaseCombat.thermal(p,cold,true,2,false);
        PhaseCombat.thermal(p,hot,true,1,false);
        PhaseCombat.thermal(p,hot,false,2,false);
        h.assertTrue(cold.getHealth()<hot.getHealth() && hot.hasEffect(net.minecraft.world.effect.MobEffects.WEAKNESS)
                && !hot.isOnFire(),"Ice-fire bursts; fire-ice weakens");
        h.succeed();
    }
    @GameTest(template = "empty")
    public static void phase_echo_orders(GameTestHelper h) {
        var p=player(h);
        p.setPos(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(1,2,1))));
        h.getLevel().addNewPlayer(p);
        Esper.activate(Esper.data(p),Esper.School.QUANTUM);
        var t=h.spawn(net.minecraft.world.entity.EntityType.COW,new BlockPos(2,2,2));
        p.getInventory().setItem(0,new ItemStack(Items.BOW));
        PhaseEcho.spawn(p,p.position(),100,false);
        h.assertTrue(PhaseCombat.assist(p,t,.5f) && Esper.data(p).getInt("Coherence")==72,"Dispatch and spend");
        h.runAfterDelay(4,()->{
            h.assertTrue(t.getHealth()<t.getMaxHealth(),"Echo hit");
            PhaseCombat.clear(p);
            p.discard();
            h.succeed();
        });
    }
    @GameTest(template = "empty")
    public static void portal_requires_trained_sling(GameTestHelper h) {
        var p = player(h);
        var pos = h.absolutePos(new BlockPos(1, 2, 1));
        h.getLevel().setBlockAndUpdate(pos, Esper.AWAKENER.get().defaultBlockState());
        var machine = EsperFacility.controller(h.getLevel(), pos);
        machine.energy.load(250000);
        var d = Esper.data(p);
        Esper.activate(d, Esper.School.SPACE);
        d.putInt("Rank_SPACE", 3);
        d.putInt("Level_sling", 1);
        d.putInt("Level_anchor", 1);
        Esper.award(d, 100);
        h.assertTrue(!Esper.train(p, Esper.Skill.PORTAL, machine) && Esper.xp(d) == 100
                && machine.energy.getEnergyStored() == 250000, "Sling I cannot unlock Portal");
        Esper.completeCast(d, Esper.Skill.SLING, 1, 0);
        h.assertTrue(Esper.mastery(d, Esper.Skill.SLING) == 1 && Esper.mastery(d, Esper.Skill.ANCHOR) == 1
                && Esper.mastery(d, Esper.Skill.BLINK) == 0, "Practice active and learned passive only");
        d.putInt("Level_sling", 2);
        h.assertTrue(Esper.train(p, Esper.Skill.PORTAL, machine), "Sling II unlocks Portal");
        h.succeed();
    }
    @GameTest(template = "empty")
    public static void hostile_kill_earns_ability_xp(GameTestHelper h) {
        var p = player(h);
        var data = Esper.data(p);
        int before = Esper.xp(data);
        var mob = h.spawn(net.minecraft.world.entity.EntityType.ZOMBIE, new BlockPos(2, 2, 2));
        mob.hurt(p.damageSources().playerAttack(p), 1000);
        h.assertTrue(Esper.xp(data) == before + 3, "Hostile kill grants three ability XP");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void ability_hud_packet_round_trip(GameTestHelper h) {
        var buf = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), h.getLevel().registryAccess());
        try {
            var preview = new EsperNetworking.StrataPreview(net.minecraft.core.Direction.WEST,
                    java.util.List.of(new BlockPos(-31, 64, 12), new BlockPos(-32, 65, 12)));
            EsperNetworking.StrataPreview.CODEC.encode(buf, preview);
            h.assertTrue(preview.equals(EsperNetworking.StrataPreview.CODEC.decode(buf)) && !buf.isReadable(),
                    "Uneven selection must round-trip with its face direction");
            var slots = java.util.List.of(new EsperNetworking.Slot(-1, 0, 0),
                    new EsperNetworking.Slot(Esper.Skill.PULL.ordinal(), 2, 12),
                    new EsperNetworking.Slot(Esper.Skill.STRATA.ordinal(), 4, 255),
                    new EsperNetworking.Slot(Esper.Skill.SANCTUM.ordinal(), 5, 800));
            for (int control = 0; control <= 2; control++) {
                var hud = new EsperNetworking.Hud(true, Esper.School.SPACE.ordinal(), 129, 256, 0, control, 25, 30, slots);
                EsperNetworking.Hud.CODEC.encode(buf, hud);
                h.assertTrue(hud.equals(EsperNetworking.Hud.CODEC.decode(buf)) && !buf.isReadable(),
                        "HUD must round-trip all four slots for control mode " + control);
            }
        } finally {
            buf.release();
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void progression_and_menu_permissions(GameTestHelper h) {
        ServerPlayer p = player(h);
        BlockPos pos = h.absolutePos(new BlockPos(1, 2, 1));
        p.setPos(Vec3.atBottomCenterOf(pos.east()));
        h.getLevel().setBlockAndUpdate(pos, Esper.AWAKENER.get().defaultBlockState());
        var menu = new EsperMenu(1, p.getInventory(), ContainerLevelAccess.create(h.getLevel(), pos));
        p.containerMenu = menu;
        var d = Esper.data(p);
        h.assertTrue(!menu.clickMenuButton(p, Esper.Skill.DOMAIN.ordinal()), "Rank B cannot be a starter");
        int slash = Esper.Skill.BLINK.ordinal();
        h.assertTrue(!menu.clickMenuButton(p, slash), "Unpowered awakener cannot train");
        var machine = EsperFacility.controller(h.getLevel(), pos);
        machine.energy.load(250000);
        h.assertTrue(menu.clickMenuButton(p, slash) && Esper.rank(d) == 1 && Esper.slot(d, 0) == slash,
                "A starter awakens the player and occupies the first slot");
        p.giveExperienceLevels(20);
        h.assertTrue(!menu.clickMenuButton(p, slash), "Missing ability XP and rank prevent an upgrade");
        h.assertTrue(!menu.clickMenuButton(p, EsperMenu.PROMOTE), "Vanilla levels cannot pay for promotion");
        Esper.award(d, Esper.rankPrice(1) + Esper.price(Esper.Skill.BLINK, 1));
        int compute = d.getInt("Power");
        h.assertTrue(menu.clickMenuButton(p, EsperMenu.PROMOTE) && !menu.clickMenuButton(p, slash),
                "Promotion does not bypass the mastery gate");
        d.putInt("Mastery_blink", Esper.practiceNeeded(1));
        h.assertTrue(menu.clickMenuButton(p, slash) && Esper.mastery(d, Esper.Skill.BLINK) == 0,
                "A successful upgrade consumes its required mastery");
        h.assertTrue(p.experienceLevel == 20
                && machine.energy.getEnergyStored() == 250000 - Esper.trainingEnergy(Esper.Skill.BLINK, 0, true)
                        - Esper.promotionEnergy(1) - Esper.trainingEnergy(Esper.Skill.BLINK, 1, false)
                && d.getInt("Power") == compute && Esper.xp(d) == 0
                && Esper.level(d, Esper.Skill.BLINK) == 2, "Exact XP and FE costs; player compute untouched");
        h.assertTrue(menu.clickMenuButton(p, EsperMenu.EQUIP + 4 * slash + 3)
                && Esper.slot(d, 0) == -1 && Esper.slot(d, 3) == slash, "Equipping moves the skill between the four slots");
        h.assertTrue(menu.clickMenuButton(p,EsperMenu.SWITCH+Esper.School.ELECTRIC.ordinal()) && Esper.rank(d)==1
                && menu.clickMenuButton(p,EsperMenu.SWITCH+Esper.School.SPACE.ordinal()) && Esper.rank(d)==2
                && Esper.slot(d,3)==slash && Esper.level(d,Esper.Skill.BLINK)==2,"Machine keeps separate school records");
        d.putInt("Rank_SPACE", 5);
        h.assertTrue(!menu.clickMenuButton(p, Esper.Skill.DOMAIN.ordinal()), "Rank cannot bypass prerequisites");
        var chip = new ItemStack(Esper.RETUNER.get(), 2);
        h.assertTrue(Esper.retune(p, pos, chip) && Esper.school(d) == Esper.School.ELECTRIC && chip.getCount() == 1,
                "Retuning unlocks only the other school's root and consumes a chip");
        h.assertTrue(Esper.rank(d) == 1 && Esper.slot(d, 0) == Esper.Skill.INDUCTION.ordinal()
                && !Esper.equip(p, slash, 1) && !Esper.train(p, Esper.Skill.STORAGE, machine), "Inactive school remains unavailable");
        h.assertTrue(Esper.retune(p, pos, chip) && chip.isEmpty() && Esper.rank(d) == 5
                && Esper.slot(d, 3) == slash, "Switching back restores rank and loadout");
        h.getLevel().setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        h.assertTrue(!menu.clickMenuButton(p, EsperMenu.CLEAR + 3), "Removed machine invalidates menu commands");
        h.succeed();
    }

    @GameTest(template = "empty", skyAccess = true)
    public static void compute_stacking_and_terminal_gate(GameTestHelper h) {
        ServerPlayer p = player(h);
        BlockPos pos = h.absolutePos(new BlockPos(1, 2, 1)).atY(295);
        p.setPos(Vec3.atBottomCenterOf(pos));
        activate(p, Esper.Skill.BLINK);
        var d = Esper.data(p);
        int base = d.getInt("Max"), regen = d.getInt("Regen");
        h.getLevel().setBlockAndUpdate(pos.east(), Esper.COMPUTE.get().defaultBlockState());
        h.getLevel().setBlockAndUpdate(pos.south(), Esper.COMPUTE.get().defaultBlockState());
        Esper.refresh(p, d);
        h.assertTrue(d.getInt("Max") == base + 16 && d.getInt("Regen") == regen + 2, "Local units stack");
        h.getLevel().removeBlock(pos.east(), false);
        var fleet = OrbitalFleet.get(h.getLevel()).fleet(p);
        fleet.compute = 2;
        fleet.computeEnabled = false;
        Esper.refresh(p, d);
        h.assertTrue(d.getInt("Max") == base + 8 && d.getInt("Online") == 0,
                "Orbit gives no passive capacity while the uplink is off");
        fleet.computeEnabled = true;
        Esper.refresh(p, d);
        h.assertTrue(d.getInt("Online") == 0, "Uplink requires a carried terminal");
        p.getInventory().setItem(0, Haijia.stack("hj_terminal", 1));
        Esper.refresh(p, d);
        h.assertTrue(d.getInt("Max") == base + 44 && d.getInt("Regen") == regen + 5,
                "Both satellites stack with the one remaining local unit");
        p.setPos(p.position().add(40, 0, 0));
        Esper.refresh(p, d);
        h.assertTrue(d.getInt("Local") == 0 && d.getInt("Online") == 2, "Only the terminal ignores distance");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void multiblock_power_port_and_teardown(GameTestHelper h) {
        var level = h.getLevel();
        var p = player(h);
        BlockPos pos = h.absolutePos(new BlockPos(1, 2, 1)).atY(280);
        var machine = Esper.AWAKENER.get();
        var root = machine.defaultBlockState().setValue(EsperFacility.PART, 1);
        level.setBlockAndUpdate(pos, root);
        machine.setPlacedBy(level, pos, root, p, new ItemStack(machine));
        var outer = pos.offset(1, 1, 1);
        var energy = level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK,
                outer, net.minecraft.core.Direction.UP);
        h.assertTrue(energy != null && energy.receiveEnergy(8000, false) == 8000
                && EsperFacility.controller(level, pos).energy.getEnergyStored() == 8000, "Shell port feeds the root");
        level.destroyBlock(outer, true);
        h.assertTrue(level.getBlockState(pos).isAir() && level.getBlockState(pos.east()).isAir(),
                "Removing the outer shell removes the entire structure");
        var drops = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                new net.minecraft.world.phys.AABB(pos).inflate(3), e -> e.getItem().is(machine.asItem()));
        h.assertTrue(drops.size() == 1 && drops.getFirst().getItem().getCount() == 1, "Only one device drops");
        h.succeed();
    }

    @GameTest(template = "empty", skyAccess = true)
    public static void compute_launch_and_terminal_use_shared_fleet(GameTestHelper h) {
        var world = h.getLevel();
        var p = player(h);
        var root = h.absolutePos(new BlockPos(2, 3, 2)).atY(310);
        var pad = Haijia.BLOCKS.get("launchpad").get();
        var state = pad.defaultBlockState();
        var definition = OrbitalStructure.of("launchpad");
        for (int i = 0; i < definition.parts(); i++)
            world.setBlockAndUpdate(root.offset(definition.offset(state.getValue(OrbitalBlock.FACING), i)),
                    state.setValue(OrbitalBlock.PART, i));
        var machine = OrbitalBlock.controller(world, root);
        for (int i = 0; i < 25; i++) machine.energy.receiveEnergy(8192, false);
        p.setPos(Vec3.atBottomCenterOf(root));
        p.getPersistentData().put("HaijiaKnowledge", new net.minecraft.nbt.CompoundTag());
        p.getPersistentData().getCompound("HaijiaKnowledge").putBoolean("orbit", true);
        p.getInventory().add(new ItemStack(Esper.SATELLITE.get()));
        p.getInventory().add(Haijia.stack("hj_launch_vehicle", 1));
        var launch = new OrbitalMenu(1, p.getInventory(), ContainerLevelAccess.create(world, root), 2);
        var fleet = OrbitalFleet.get(world).fleet(p);
        h.assertTrue(launch.clickMenuButton(p, OrbitalMenu.LAUNCH_COMPUTE) && fleet.compute == 1
                && machine.energy.getEnergyStored() == 4800, "Haijia launch consumes FE and records a compute satellite");
        h.assertTrue(!launch.clickMenuButton(p, OrbitalMenu.LAUNCH_COMPUTE) && fleet.compute == 1,
                "A launch cannot replay without the rocket and payload");
        p.getInventory().add(Haijia.stack("hj_terminal", 1));
        var terminal = new OrbitalMenu(2, p.getInventory(), ContainerLevelAccess.NULL, 4);
        h.assertTrue(terminal.clickMenuButton(p, OrbitalMenu.TOGGLE_COMPUTE) && !fleet.computeEnabled,
                "Existing terminal controls the fleet compute link");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 110)
    public static void collapse_aimed_growth_binding_and_detonation(GameTestHelper h) {
        var world = h.getLevel();
        var p = spacePlayer(h, 214);
        Vec3 focus = p.getEyePosition().add(0,0,13.5);
        BlockPos loose = BlockPos.containing(focus.add(2, 0, 0));
        BlockPos protectedBlock = loose.above();
        world.setBlockAndUpdate(loose, Blocks.DIRT.defaultBlockState());
        world.setBlockAndUpdate(protectedBlock, Blocks.BEDROCK.defaultBlockState());
        var victim = target(world, focus.add(0,-.5,0));
        var rear = target(world, p.position().add(0,0,-3));
        Esper.equip(p, Esper.Skill.COLLAPSE.ordinal(), 0);
        h.assertTrue(Esper.cast(p,0), "Collapse starts at the aimed location");
        keepChannel(h,p,0,84,victim);
        h.runAfterDelay(25, () -> {
            h.assertTrue(victim.getHealth()<100 && rear.getHealth()==100, "Remote sphere ticks damage without hitting behind caster: victim="+victim.getHealth()+", rear="+rear.getHealth()+", active="+EsperChannel.active(p));
            victim.setPos(victim.position().add(.75,0,0));
            EsperEffects.tickBinding(new net.neoforged.neoforge.event.tick.EntityTickEvent.Post(victim));
        });
        h.runAfterDelay(28, () -> h.assertTrue(Math.abs(victim.getX()-focus.x)<.1, "Sphere binds its victims"));
        h.runAfterDelay(84, () -> {
            h.assertTrue(!EsperChannel.active(p) && victim.getHealth()<60, "Maximum sphere explodes strongly and ends its channel: "+victim.getHealth()+", active="+EsperChannel.active(p));
            h.assertTrue(rear.getHealth()==100, "Caster location is not the explosion center");
            h.assertTrue(world.getBlockState(loose).isAir() && world.getBlockState(protectedBlock).is(Blocks.BEDROCK),
                    "Detonation breaks ordinary blocks inside the aimed sphere and preserves bedrock");
            victim.discard(); rear.discard(); p.discard(); h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 50)
    public static void slash_hits_visible_remote_targets_and_holds(GameTestHelper h) {
        var p=spacePlayer(h,220); var world=h.getLevel();
        var left=target(world,p.position().add(-3,0,15));
        var right=target(world,p.position().add(3,0,15));
        var rear=target(world,p.position().add(0,0,-3));
        var hidden=target(world,p.position().add(0,0,17));
        for (int x=-1;x<=1;x++) for(int y=0;y<4;y++)
            world.setBlockAndUpdate(p.blockPosition().offset(x,y,12),Blocks.STONE.defaultBlockState());
        Esper.equip(p,Esper.Skill.SLASH.ordinal(),0);
        h.assertTrue(Esper.cast(p,0) && left.getHealth()<100 && right.getHealth()<100
                && rear.getHealth()==100 && hidden.getHealth()==100, "Remote slash respects view cone and walls");
        keepChannel(h,p,0,24,left,right);
        h.runAfterDelay(25,()->{
            h.assertTrue(left.getHealth()<90 && right.getHealth()<90, "Holding repeats group slashes: "+left.getHealth()+" / "+right.getHealth()+", active="+EsperChannel.active(p));
            h.assertTrue(EsperChannel.release(p,0,world.getGameTime()) && !EsperChannel.active(p), "Release ends slashes");
            for(var e:java.util.List.of(left,right,rear,hidden,p))e.discard(); h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void volley_launches_only_real_items_and_recalls(GameTestHelper h) {
        var p=spacePlayer(h,230); var world=h.getLevel(); var data=Esper.data(p);
        Esper.equip(p,Esper.Skill.VOLLEY.ordinal(),0);
        var storage=new EsperStorage(p,1);
        storage.setItem(45,Items.DIAMOND_SWORD.getDefaultInstance());
        int power=data.getInt("Power");
        h.assertTrue(Esper.cast(p,0) && data.getInt("Power")==power,"Press reserves a channel without paying");
        h.assertTrue(EsperVolley.shotCount(1, 0) == 1 && EsperVolley.shotCount(1, 15) == 4,
                "A tap fires once and holding adds one shot per five ticks");
        h.runAfterDelay(2,()->{
            h.assertTrue(!EsperVolley.release(p,1,world.getGameTime()) && EsperVolley.release(p,0,world.getGameTime())
                    && !EsperVolley.release(p,0,world.getGameTime()),"Matching release fires once");
            var shots=world.getEntitiesOfClass(EsperProjectile.class,p.getBoundingBox().inflate(10));
            h.assertTrue(shots.size()==1 && shots.getFirst().getItem().is(Items.DIAMOND_SWORD),"No fake fallback projectiles");
            h.assertTrue(Math.abs(shots.getFirst().getX() - p.getX()) > .5, "The first shot spawns to the side");
            h.assertTrue(new EsperStorage(p,1).firstAmmo()<0,"Actual payload is in flight");
        });
        h.runAfterDelay(16,()->{
            for(var shot:world.getEntitiesOfClass(EsperProjectile.class,p.getBoundingBox().inflate(500)))
                for(int i=0;i<101&&!shot.isRemoved();i++)shot.tick();
            h.assertTrue(new EsperStorage(p,1).getItem(45).is(Items.DIAMOND_SWORD),"Payload returns to its ammo slot on timeout: "+new EsperStorage(p,1).getItem(45)+" shots="+world.getEntitiesOfClass(EsperProjectile.class,p.getBoundingBox().inflate(500)).stream().map(e->e.tickCount+"@"+e.position()+" removed="+e.isRemoved()+" owner="+e.getOwner()).toList());
            h.assertTrue(world.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,p.getBoundingBox().inflate(60), e->e.getItem().is(Items.DIAMOND_SWORD)).isEmpty(),
                    "No dropped payload is emitted");
            p.discard();h.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void passive_charge_cap_and_ionized_refunds(GameTestHelper h) {
        var p=player(h); activate(p,Esper.Skill.INDUCTION); var d=Esper.data(p);
        d.putInt("Level_capacitor",3); d.putInt("Level_recycling",2);d.putInt("Charge",35);
        p.tickCount=20; EsperElectric.tick(p,d,20);
        h.assertTrue(d.getInt("Charge")==36,"Passive accumulation cannot overshoot passive cap");
        EsperElectric.tick(p,d,40);h.assertTrue(d.getInt("Charge")==36,"Passive charge stops at cap");
        h.assertTrue(EsperElectric.cast(p,d,Esper.Skill.INDUCTION,1,40) && d.getInt("Charge")>36,"Active charge exceeds passive cap");
        var victim=target(h.getLevel(),p.position().add(0,0,3));
        victim.getPersistentData().putUUID("EsperIonOwner",p.getUUID());
        victim.getPersistentData().putLong("EsperIonUntil",h.getLevel().getGameTime()+100);
        d.putInt("Charge",10);EsperElectric.onHit(p,victim);EsperElectric.onHit(p,victim);
        h.assertTrue(d.getInt("Charge")==14,"Ionized refund is limited once per target per ten ticks");
        h.assertTrue(!Esper.equip(p,Esper.Skill.CAPACITOR.ordinal(),0),"Passives do not consume skill slots");
        victim.discard();p.discard();h.succeed();
    }

    @GameTest(template = "empty")
    public static void flight_drains_until_empty_and_barrier_only_pays_on_hit(GameTestHelper h) {
        var p=spacePlayer(h,240);var d=Esper.data(p);long now=h.getLevel().getGameTime();
        h.assertTrue(EsperEffects.cast(p,d,Esper.Skill.SHIFT,1)&&p.getAbilities().flying,"Flight starts immediately without a target");
        d.putInt("Power",3);
        for (int i = 0; i < 6; i++) EsperEffects.tickPlayer(p, d, now+i);
        EsperEffects.tickPlayer(p,d,now+6);
        h.assertTrue(!p.getAbilities().mayfly&&!p.getAbilities().flying&&!d.contains("Shift"),"Compute exhaustion revokes granted flight");
        d.putInt("Power",30);EsperEffects.cast(p,d,Esper.Skill.BARRIER,1);
        EsperEffects.tickPlayer(p,d,now+2000);
        h.assertTrue(d.contains("Barrier")&&d.getInt("Power")==30,"Idle barrier persists without drain");
        var attacker=target(h.getLevel(),p.position().add(0,0,4));
        var arrow=net.minecraft.world.entity.EntityType.ARROW.create(h.getLevel());
        arrow.setOwner(attacker);arrow.setPos(p.position().add(0,.96,2.5));arrow.setDeltaMovement(0,0,-1);
        h.getLevel().addFreshEntity(arrow);EsperEffects.tickPlayer(p,d,now+2001);
        h.assertTrue(arrow.isRemoved()&&d.getInt("Power")==25,"Approaching projectile is intercepted outside the player");
        var incoming=new net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent(p,
                new net.neoforged.neoforge.common.damagesource.DamageContainer(p.damageSources().mobAttack(attacker),4));
        EsperEffects.protect(p,incoming);
        h.assertTrue(incoming.isCanceled()&&d.getInt("Power")==17,"Actual melee event is blocked and charged once");
        h.assertTrue(!EsperEffects.barrierHit(p,d,40,p.position().add(0,0,4),true)&&d.getInt("Power")==17,"Insufficient compute cannot block for free");
        Esper.toggleMode(p);h.assertTrue(d.contains("Barrier"),"Leaving ability mode preserves the barrier");
        d.putInt("Power", 5);
        h.assertTrue(EsperEffects.barrierHit(p,d,5,p.position().add(0,0,4),false) && !d.contains("Barrier"),
                "The final paid interception shuts down an exhausted barrier");
        attacker.discard();p.discard();h.succeed();
    }

    @GameTest(template = "empty")
    public static void channel_timeout_and_early_release(GameTestHelper h) {
        var p=spacePlayer(h,250);var d=Esper.data(p);long now=h.getLevel().getGameTime();
        Esper.equip(p,Esper.Skill.COLLAPSE.ordinal(),0);
        h.assertTrue(Esper.cast(p,0),"Start channel");
        EsperChannel.tick(p,d,now+13);h.assertTrue(!EsperChannel.active(p),"Missing input heartbeat cancels channel");
        h.assertTrue(EsperChannel.begin(p,0,Esper.Skill.COLLAPSE,1,now+20),"Restart channel");
        EsperChannel.hold(p,0,now+30);EsperChannel.tick(p,d,now+30);
        h.assertTrue(EsperChannel.release(p,0,now+30)&&!EsperChannel.active(p),"Early release terminates and detonates once");
        p.discard();h.succeed();
    }

    @GameTest(template = "empty")
    public static void aimed_collapse_binds_immediately_and_cancels_cleanly(GameTestHelper h) {
        var p = spacePlayer(h, 245);
        var d = Esper.data(p);
        var world = h.getLevel();
        var selected = target(world, p.position().add(0, 0, 6));
        var distant = target(world, p.position().add(0, 0, 13));
        Vec3 anchor = selected.position();
        p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, selected.getBoundingBox().getCenter());
        Esper.equip(p, Esper.Skill.COLLAPSE.ordinal(), 0);
        h.assertTrue(Esper.cast(p, 0), "Aimed collapse starts");
        selected.setPos(anchor.add(1, 0, 0));
        EsperEffects.tickBinding(new net.neoforged.neoforge.event.tick.EntityTickEvent.Post(selected));
        h.assertTrue(selected.position().distanceToSqr(anchor) < .02, "The selected target is pinned before the first growth tick");
        long now = world.getGameTime() + 10;
        EsperChannel.hold(p, 0, now);
        EsperChannel.tick(p, d, now);
        h.assertTrue(selected.getHealth() < 100 && distant.getHealth() == 100, "The sphere grows at the nearest aimed target");
        EsperChannel.cancel(p);
        selected.setPos(anchor.add(1, 0, 0));
        EsperEffects.tickBinding(new net.neoforged.neoforge.event.tick.EntityTickEvent.Post(selected));
        h.assertTrue(selected.position().distanceToSqr(anchor) > .9, "Cancel releases the exact channel binding immediately");
        selected.discard();
        distant.discard();
        p.discard();
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void shift_takes_off_and_ends_on_landing(GameTestHelper h) {
        var p = spacePlayer(h, 247);
        var d = Esper.data(p);
        long now = h.getLevel().getGameTime();
        Esper.equip(p, Esper.Skill.SHIFT.ordinal(), 0);
        p.setOnGround(true);
        h.assertTrue(Esper.cast(p, 0) && p.getAbilities().flying && p.getDeltaMovement().y > 0,
                "Casting from the ground immediately enables flight and lifts the player");
        Esper.toggleMode(p);
        p.getAbilities().flying = false;
        EsperEffects.tickPlayer(p, d, now + 7);
        h.assertTrue(d.contains("Shift") && p.getAbilities().flying, "Airborne shift survives mode changes and vanilla flight toggles");
        p.setOnGround(true);
        EsperEffects.tickPlayer(p, d, now + 8);
        h.assertTrue(!d.contains("Shift") && !p.getAbilities().mayfly && !p.getAbilities().flying,
                "Landing removes the temporary flight ability");
        p.discard();
        h.succeed();
    }

    @GameTest(template="empty",timeoutTicks=70)
    public static void slice_breaks_three_blocks_and_protects_containers(GameTestHelper h) {
        var p=spacePlayer(h,260);var world=h.getLevel();
        BlockPos stone=BlockPos.containing(p.getEyePosition().add(0,0,5));
        BlockPos chest=stone.south(2),bedrock=stone.south(4);
        for (int i=-2;i<=2;i++) world.setBlockAndUpdate(stone.east(i),Blocks.STONE.defaultBlockState());
        world.setBlockAndUpdate(chest,Blocks.CHEST.defaultBlockState());
        world.setBlockAndUpdate(bedrock,Blocks.BEDROCK.defaultBlockState());
        var container=(net.minecraft.world.level.block.entity.ChestBlockEntity)world.getBlockEntity(chest);
        container.setItem(0,Items.EMERALD.getDefaultInstance());
        var victim=target(world,p.position().add(0,0,10));
        h.assertTrue(EsperWarp.cast(p,1)&&victim.getHealth()<100,"Slice damages along the line");
        h.runAfterDelay(60,()->{
            for (int i=-2;i<=2;i++) h.assertTrue(world.getBlockState(stone.east(i)).isAir() == (Math.abs(i)<=1),
                    "Initial slice must be exactly three blocks wide at offset "+i);
            h.assertTrue(world.getBlockState(bedrock).is(Blocks.BEDROCK)&&world.getBlockEntity(chest)==container
                    &&container.getItem(0).is(Items.EMERALD),"Unbreakable terrain and real inventory stay intact");
            victim.discard();p.discard();h.succeed();
        });
    }

    @GameTest(template="empty", timeoutTicks=280)
    public static void charged_core_orbits_and_bursts(GameTestHelper h) {
        var p=spacePlayer(h,275);
        activate(p,Esper.Skill.INDUCTION);
        var d=Esper.data(p);
        d.putInt("Rank_ELECTRIC",5);
        for (var skill : Esper.School.ELECTRIC.skills()) d.putInt("Level_"+skill.key,1);
        Esper.refresh(p,d);
        d.putInt("Power",d.getInt("Max"));
        d.putInt("Charge",60);
        var victim=target(h.getLevel(),p.position().add(0,.75,7));
        h.assertTrue(Esper.equip(p,Esper.Skill.SURGE.ordinal(),0) && Esper.cast(p,0),"Begin core channel");
        keepChannel(h,p,0,30);
        h.runAfterDelay(48,()->h.assertTrue(!EsperChannel.active(p) && victim.getHealth()<300,
                "Full charge auto-launches and shocks the target"));
        victim.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(300);
        victim.setHealth(300);
        h.runAfterDelay(105,()->{
            float before=victim.getHealth();
            h.runAfterDelay(19,()->h.assertTrue(victim.getHealth()<before,"Flight time does not shorten orbit"));
        });
        h.runAfterDelay(146,()->{
            float after=victim.getHealth();
            h.assertTrue(after<245,"Core keeps shocking and bursts, health "+after);
            h.runAfterDelay(32,()->{
                h.assertTrue(victim.getHealth()==after,"Core expires after the orbit");
                victim.discard();p.discard();h.succeed();
            });
        });
    }

    @GameTest(template="empty",timeoutTicks=210)
    public static void core_hovers_at_wall_and_range(GameTestHelper h) {
        var p=spacePlayer(h,248);
        activate(p,Esper.Skill.INDUCTION);
        var w=h.getLevel();
        var wall=BlockPos.containing(p.getEyePosition()).south(6);
        w.setBlockAndUpdate(wall,Blocks.STONE.defaultBlockState());
        EsperElectric.launchOrb(p,1,0);
        p.setYRot(90);
        EsperElectric.launchOrb(p,1,0);
        h.runAfterDelay(39,()->{
            var near=target(w,p.position().add(1,.5,5));
            h.runAfterDelay(17,()->{
                h.assertTrue(near.getHealth()<100,"Wall impact leaves a live field");
                near.discard();
            });
        });
        h.runAfterDelay(145,()->{
            var far=target(w,p.position().add(-26,.5,1));
            h.runAfterDelay(16,()->h.assertTrue(far.getHealth()<100,"A full flight still leaves time to hover"));
            h.runAfterDelay(40,()->{
                h.assertTrue(far.getHealth()<=88,"Uncharged core bursts after two seconds");
                far.discard();p.discard();h.succeed();
            });
        });
    }

    @GameTest(template="empty",timeoutTicks=90)
    public static void rail_bores_continuous_tunnel(GameTestHelper h) {
        var p=spacePlayer(h,310);
        activate(p,Esper.Skill.INDUCTION);
        p.setXRot(90);
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new ItemStack(Items.IRON_INGOT));
        var w=h.getLevel();
        var origin=BlockPos.containing(p.getEyePosition());
        for (int i=3;i<=161;i++) w.setBlock(origin.below(i),Blocks.STONE.defaultBlockState(),2);
        for(int x=-2;x<=2;x++) for(int z=-2;z<=2;z++)
            w.setBlock(origin.offset(x,-150,z),Blocks.STONE.defaultBlockState(),2);
        w.setBlock(origin.offset(3,-150,0),Blocks.STONE.defaultBlockState(),2);
        h.assertTrue(EsperElectric.cast(p,Esper.data(p),Esper.Skill.SCAN,5,0),"Fire max-level rail");
        h.runAfterDelay(60,()->{
            for (int i=3;i<=160;i++)
                h.assertTrue(w.getBlockState(origin.below(i)).isAir(),"Unbroken block at distance "+i);
            h.assertTrue(w.getBlockState(origin.below(161)).is(Blocks.STONE),"Stop at max range");
            for(int x=-2;x<=2;x++) for(int z=-2;z<=2;z++)
                h.assertTrue(w.getBlockState(origin.offset(x,-150,z)).isAir(),"Clear full 5x5 cross section");
            h.assertTrue(w.getBlockState(origin.offset(3,-150,0)).is(Blocks.STONE),"Preserve outer wall");
            p.discard(); h.succeed();
        });
    }

    @GameTest(template="empty")
    public static void nova_hits_full_sphere(GameTestHelper h) {
        var p=spacePlayer(h,265);
        var center=p.position().add(0,0,10);
        var victims=new java.util.ArrayList<net.minecraft.world.entity.LivingEntity>();
        for(int i=0;i<20;i++) victims.add(target(h.getLevel(),center.add(i%5-2,i/5-2,0)));
        var outside=target(h.getLevel(),center.add(4,4,0));
        EsperElectric.detonate(p,center,5,12);
        h.assertTrue(victims.stream().allMatch(e->e.getHealth()<100) && outside.getHealth()==100,
                "All twenty inside the sphere take damage, outside corner stays safe");
        victims.forEach(e->e.discard());
        outside.discard();p.discard();h.succeed();
    }

    @GameTest(template="empty")
    public static void satellites_and_rail(GameTestHelper h) {
        var p=spacePlayer(h,285);
        activate(p,Esper.Skill.INDUCTION);
        var d=Esper.data(p);
        var world=h.getLevel();
        var pos=BlockPos.containing(p.getEyePosition()).south(4);
        world.setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState());
        var neutral=target(world,p.position().add(2,0,0));
        var victim=net.minecraft.world.entity.EntityType.HUSK.create(world);
        victim.setPos(p.position().add(-2,0,0));
        victim.setNoAi(true);
        victim.setNoGravity(true);
        world.addFreshEntity(victim);
        var hand=net.minecraft.world.InteractionHand.MAIN_HAND;
        p.setItemInHand(hand,new ItemStack(Items.IRON_PICKAXE));
        h.assertTrue(!EsperElectric.cast(p,d,Esper.Skill.SCAN,1,0),"Reject equipment");
        p.setItemInHand(hand,new ItemStack(Items.IRON_INGOT,2));
        h.assertTrue(EsperElectric.cast(p,d,Esper.Skill.SCAN,1,0) && p.getMainHandItem().getCount()==1,"Consume one ingot");
        h.assertTrue(EsperElectric.cast(p,d,Esper.Skill.FEED,1,0),"Summon satellites");
        h.runAfterDelay(20,()->{
            h.assertTrue(world.getBlockState(pos).isAir(),"Beam breaks stone");
            h.assertTrue(victim.getHealth()<victim.getMaxHealth(),"Satellites attack nearby enemies");
            h.assertTrue(neutral.getHealth()==100,"Satellites ignore passive bystanders");
            neutral.discard();victim.discard();p.discard();h.succeed();
        });
    }

    @GameTest(template="empty")
    public static void spatial_zone_and_grasp(GameTestHelper h) {
        var p=spacePlayer(h,301);
        var enemy=target(h.getLevel(),p.position().add(0,.7,6));
        var d=Esper.data(p);
        h.assertTrue(SpatialControl.begin(p,Esper.Skill.PULL,1),"Capture visible target");
        SpatialControl.input(p,Esper.Cast.NEAR);
        SpatialControl.tick(p,d);
        h.assertTrue(p.distanceTo(enemy)<5.5,"Scroll pulls closer");
        SpatialControl.input(p,Esper.Cast.GRAB);
        h.assertTrue(p.distanceTo(enemy)<3 && SpatialControl.mode(p)==0,"Pull and release");
        h.assertTrue(SpatialControl.begin(p,Esper.Skill.SANCTUM,1),"Expand domain");
        float hp=p.getHealth();
        p.hurt(p.damageSources().magic(),5);
        SpatialControl.tick(p,d);
        h.assertTrue(p.getHealth()==hp && p.getAbilities().mayfly && enemy.getHealth()<100
                && enemy.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN),"Domain rules");
        p.setPos(p.position().add(18,0,0));
        SpatialControl.tick(p,d);
        h.assertTrue(!SpatialControl.inside(p) && !p.getAbilities().mayfly,"Flight ends at boundary");
        SpatialControl.clear(p);
        enemy.discard();p.discard();h.succeed();
    }

    @GameTest(template="empty")
    public static void spatial_strata_stops_before_obstacles(GameTestHelper h) {
        var p=spacePlayer(h,294);
        var w=h.getLevel();
        var pos=BlockPos.containing(p.getEyePosition()).south(8);
        w.setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState());
        w.setBlockAndUpdate(pos.north(2),Blocks.BEDROCK.defaultBlockState());
        var face=new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(pos),net.minecraft.core.Direction.NORTH,pos,false);
        w.setBlockAndUpdate(pos.east().south(),Blocks.STONE.defaultBlockState());
        w.setBlock(pos.east(),Blocks.SHORT_GRASS.defaultBlockState(),2);
        var selection=SpatialStrata.select(p,face,1,1);
        h.assertTrue(selection.faces().size()==2 && SpatialStrata.select(p,face,1,0).faces().size()==1,"Variable uneven selection");
        h.assertTrue(SpatialStrata.move(p,selection,1) && w.getBlockState(pos).isAir(),"Move out");
        var moved=selection.shift(1);
        h.assertTrue(!SpatialStrata.move(p,moved,1) && w.getBlockState(pos.north()).is(Blocks.STONE),"Stop before blocker");
        h.assertTrue(SpatialStrata.move(p,moved,-1) && w.getBlockState(pos).is(Blocks.STONE),"Return slab");
        p.setXRot(-45);
        h.assertTrue(EsperEffects.cast(p,Esper.data(p),Esper.Skill.PORTAL,1),"Portal can open in midair");
        p.discard();h.succeed();
    }

    private static void keepChannel(GameTestHelper h,ServerPlayer p,int slot,int ticks,net.minecraft.world.entity.LivingEntity... victims) {
        long start=h.getLevel().getGameTime();
        for(int i=1;i<=ticks;i++) {
            final int elapsed=i;
            h.runAfterDelay(i,()->{
                long now=start+elapsed;
                // Simulated players do not belong to the server connection tick list.
                // Advance channel time and the victims' hit immunity explicitly.
                if(elapsed%10==0)for(var victim:victims)victim.invulnerableTime=0;
                EsperChannel.hold(p,slot,now);EsperChannel.tick(p,Esper.data(p),now);
            });
        }
    }

    private static ServerPlayer spacePlayer(GameTestHelper h,int y) {
        var p=player(h);p.setPos(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(1,2,1)).atY(y)));
        p.setYRot(0);p.setXRot(0);p.setNoGravity(true);h.getLevel().addNewPlayer(p);
        activate(p,Esper.Skill.BLINK);var d=Esper.data(p);d.putInt("Rank_SPACE",7);
        for(var skill:Esper.School.SPACE.skills())d.putInt("Level_"+skill.key,1);
        Esper.refresh(p,d);d.putInt("Power",d.getInt("Max"));return p;
    }

    @GameTest(template = "empty")
    public static void storage_and_untargeted_cast(GameTestHelper h) {
        ServerPlayer p = player(h);
        p.setPos(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(1, 2, 1))));
        activate(p, Esper.Skill.INDUCTION);
        var d = Esper.data(p);
        d.putInt("Rank_ELECTRIC", 2);
        Esper.award(d, Esper.price(Esper.Skill.SPARK, 0));
        BlockPos machine = p.blockPosition().east();
        h.getLevel().setBlockAndUpdate(machine, Esper.AWAKENER.get().defaultBlockState());
        var controller = EsperFacility.controller(h.getLevel(), machine);
        controller.energy.load(60000);
        h.assertTrue(Esper.train(p, Esper.Skill.SPARK, controller) && Esper.equip(p, Esper.Skill.SPARK.ordinal(), 0),
                "Directed shock unlocks after induction");
        int power = d.getInt("Power");
        int charge = d.getInt("Charge");
        h.assertTrue(Esper.cast(p, 0) && d.getInt("Power") < power && d.getInt("Charge") < charge
                && Esper.xp(d) == 1, "Empty shock still completes a cast");
        var storage = new EsperStorage(p, 1);
        storage.setItem(45, new ItemStack(Items.TNT, 2));
        h.assertTrue(storage.store(new ItemStack(Items.QUARTZ, 12)).isEmpty(), "Cargo receives captured items");
        var restored = new EsperStorage(p, 1);
        h.assertTrue(restored.firstAmmo() == 45 && restored.getItem(0).getCount() == 12,
                "Storage and ammo stay distinct after reloading from NBT");
        restored.removeItem(45, 1);
        h.assertTrue(new EsperStorage(p, 1).getItem(45).getCount() == 1, "Ammo consumption is persisted");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void domain_return_and_remote_compute(GameTestHelper h) {
        var overworld = h.getLevel();
        ServerPlayer p = player(h);
        BlockPos start = h.absolutePos(new BlockPos(1, 3, 1));
        overworld.setBlockAndUpdate(start.below(), Blocks.STONE.defaultBlockState());
        p.setPos(Vec3.atBottomCenterOf(start));
        overworld.addNewPlayer(p);
        try {
            h.assertTrue(overworld.getServer().getLevel(EsperDomain.KEY) != null, "Datapack domain dimension is loaded");
            h.assertTrue(EsperDomain.move(p, p) && p.level().dimension().equals(EsperDomain.KEY),
                    "Owner travels to a safe platform in the private domain");
            BlockPos unit = p.blockPosition().east(2);
            p.serverLevel().setBlockAndUpdate(unit, Esper.COMPUTE.get().defaultBlockState());
            var ledger = EsperDomain.Ledger.get(p.serverLevel());
            h.assertTrue(ledger.remote(p) == 1 && ledger.local(p) == 0, "Domain computers are counted once");
            h.assertTrue(EsperDomain.move(p, p) && p.serverLevel() == overworld && p.blockPosition().equals(start),
                    "Domain return restores the original location");
            h.assertTrue(ledger.remote(p) == 1, "Domain computer is reachable across dimensions");
            overworld.getServer().getLevel(EsperDomain.KEY).setBlockAndUpdate(unit, Blocks.AIR.defaultBlockState());
            h.assertTrue(ledger.remote(p) == 0, "Remote index reflects removal");
        } finally { p.discard(); }
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 85)
    public static void electric_wave_expands_and_hits_once(GameTestHelper h) {
        var world = h.getLevel();
        ServerPlayer caster = player(h);
        BlockPos platform = h.absolutePos(new BlockPos(1, 3, 1)).atY(120);
        for (BlockPos pos : BlockPos.betweenClosed(platform.offset(-6, -1, -6), platform.offset(6, -1, 6)))
            world.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        caster.setPos(Vec3.atBottomCenterOf(platform));
        world.addNewPlayer(caster);
        var victim = net.minecraft.world.entity.EntityType.COW.create(world);
        victim.setNoAi(true);
        victim.setNoGravity(true);
        victim.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(100);
        victim.setHealth(100);
        victim.setPos(Vec3.atBottomCenterOf(platform.east(4)));
        world.addFreshEntity(victim);
        activate(caster, Esper.Skill.INDUCTION);
        var d = Esper.data(caster);
        d.putInt("Rank_ELECTRIC", 4);
        for (Esper.Skill unlocked : java.util.List.of(Esper.Skill.SPARK, Esper.Skill.BOOST, Esper.Skill.ARC,
                Esper.Skill.INSULATE, Esper.Skill.PULSE)) d.putInt("Level_" + unlocked.key, 1);
        Esper.equip(caster, Esper.Skill.PULSE.ordinal(), 0);
        h.assertTrue(Esper.cast(caster, 0) && d.getInt("Charge") == 16 && Esper.xp(d) == 1,
                "Electric blast consumes charge and earns ability XP");
        h.runAfterDelay(2, () -> h.assertTrue(victim.getHealth() == 100,
                "Distant victim is outside early rings; health " + victim.getHealth() + ", distance " + victim.distanceTo(caster)));
        h.runAfterDelay(26, () -> {
            h.assertTrue(Math.abs(100 - victim.getHealth() - 10.3F) < .1F,
                    "Exactly one hit from the expanding wave; health " + victim.getHealth());
            victim.discard();
            caster.discard();
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void thunder_barrage_hits_in_separate_waves(GameTestHelper h) {
        var world = h.getLevel();
        ServerPlayer caster = player(h);
        BlockPos platform = h.absolutePos(new BlockPos(1, 3, 1)).atY(150);
        for (BlockPos pos : BlockPos.betweenClosed(platform.offset(-2, -1, -2), platform.offset(2, -1, 12)))
            world.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        caster.setPos(Vec3.atBottomCenterOf(platform));
        caster.setYRot(0);
        caster.setXRot(3);
        world.addNewPlayer(caster);
        var victim = target(world, Vec3.atBottomCenterOf(platform.south(6)));
        activate(caster, Esper.Skill.INDUCTION);
        var d = Esper.data(caster);
        d.putInt("Rank_ELECTRIC", 5);
        d.putInt("Charge", 80);
        for (Esper.Skill unlocked : Esper.School.ELECTRIC.skills()) d.putInt("Level_" + unlocked.key, 1);
        Esper.equip(caster, Esper.Skill.STORM.ordinal(), 0);
        h.assertTrue(Esper.cast(caster, 0), "Aim at a mob to center the storm");
        h.runAfterDelay(8, () -> h.assertTrue(victim.getHealth() <= 95 && victim.getHealth() > 94,
                "First wave hits before the following waves; health " + victim.getHealth()));
        h.runAfterDelay(50, () -> {
            h.assertTrue(victim.getHealth() < 85, "Later waves deal repeated damage; health " + victim.getHealth());
            victim.discard();
            caster.discard();
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 85)
    public static void blink_behind_and_lock_a_target(GameTestHelper h) {
        var world = h.getLevel();
        ServerPlayer caster = player(h);
        BlockPos platform = h.absolutePos(new BlockPos(1, 3, 1)).atY(190);
        for (BlockPos pos : BlockPos.betweenClosed(platform.offset(-2, -1, -2), platform.offset(2, -1, 32)))
            world.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        caster.setPos(Vec3.atBottomCenterOf(platform));
        caster.setYRot(0);
        caster.setXRot(1);
        world.addNewPlayer(caster);
        var victim = target(world, Vec3.atBottomCenterOf(platform.south(26)));
        victim.setYRot(180);
        activate(caster, Esper.Skill.BLINK);
        var d = Esper.data(caster);
        d.remove("Mode");
        h.assertTrue(!Esper.cast(caster, 0), "Server rejects casts with ability mode off");
        d.putBoolean("Mode", true);
        h.runAfterDelay(12, () -> {
            caster.setPos(Vec3.atBottomCenterOf(platform));
            caster.setYRot(0);
            caster.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,victim.getEyePosition());
            victim.setYRot(180);
            assertBlinkAndLock(h, caster, platform, victim, d);
        });
    }

    private static void assertBlinkAndLock(GameTestHelper h, ServerPlayer caster, BlockPos platform,
            net.minecraft.world.entity.animal.Cow victim, net.minecraft.nbt.CompoundTag d) {
        h.assertTrue(Esper.cast(caster, 0), "Aim at a creature far beyond the free blink range");
        h.assertTrue(caster.getZ() > victim.getZ() + .8, "Blink lands beyond the back of the targeted creature; offset "
                + caster.position().subtract(victim.position()));
        h.assertTrue(caster.getLookAngle().dot(victim.getEyePosition().subtract(caster.getEyePosition()).normalize()) > .99,
                "Caster faces the creature after blinking");
        d.putInt("Rank_SPACE", 4);
        for (Esper.Skill unlocked : java.util.List.of(Esper.Skill.SLASH, Esper.Skill.PULL, Esper.Skill.LOCK))
            d.putInt("Level_" + unlocked.key, 1);
        Esper.equip(caster, Esper.Skill.LOCK.ordinal(), 1);
        h.runAfterDelay(5, () -> {
            caster.setPos(Vec3.atBottomCenterOf(platform.south(21)));
            caster.setYRot(0);
            caster.setXRot(5);
            h.assertTrue(Esper.cast(caster, 1), "Lock on an aimed creature");
            Vec3 anchor = victim.position();
            victim.setPos(anchor.add(.75, 0, 0));
            EsperEffects.tickBinding(new net.neoforged.neoforge.event.tick.EntityTickEvent.Post(victim));
            h.runAfterDelay(6, () -> {
                h.assertTrue(victim.position().distanceToSqr(anchor) < .02, "Locked creature stays at its anchor: "+victim.position().subtract(anchor)+", tick="+victim.tickCount);
                victim.discard();
                caster.discard();
                h.succeed();
            });
        });
    }

    @GameTest(template = "empty", timeoutTicks = 160)
    public static void projection_bounds_speed_and_body_anchor(GameTestHelper h) {
        ServerPlayer low = projectionPlayer(h, 1), high = projectionPlayer(h, 5);
        Vec3 body = low.position(), origin = low.getEyePosition(), highOrigin = high.getEyePosition();
        var chunk = new net.minecraft.world.level.ChunkPos(low.blockPosition());
        for (int z = -4; z <= 4; z++) h.getLevel().setChunkForced(chunk.x, chunk.z + z, true);
        h.assertTrue(Esper.cast(low, 0) && Esper.cast(high, 0), "Projection is an equipped, paid active skill");
        h.assertTrue(Esper.data(low).getInt("Power") == 184, "Activation spends 16 compute");
        EsperProjection.input(low, new EsperNetworking.ViewInput(new Vec3(Double.NaN, 0, 0), 0, 0));
        h.assertTrue(EsperProjection.eye(low).equals(origin), "Invalid network input cannot move the view");
        projectionWalk(h, low, high, 90, () -> {
            h.assertTrue(Math.abs(EsperProjection.eye(low).distanceTo(origin) - 16) < .01,
                    "Level one clamps at a 16-block sphere");
            h.assertTrue(Math.abs(EsperProjection.eye(high).distanceTo(highOrigin) - 48) < .01,
                    "Level five expands the sphere to 48 blocks");
            h.assertTrue(low.position().equals(body) && !low.isSpectator() && low.isNoGravity(),
                    "The real body stays vulnerable in its original game mode and location");
            EsperProjection.stop(low); EsperProjection.stop(high);
            h.assertTrue(!low.isNoGravity() && !Esper.data(low).contains("ProjectionNoGravity"), "Exit restores gravity");
            h.succeed();
        });
    }

    private static void projectionWalk(GameTestHelper h, ServerPlayer a, ServerPlayer b, int remaining, Runnable done) {
        h.runAfterDelay(1, () -> {
            Vec3 previous = EsperProjection.eye(a);
            for (ServerPlayer p : new ServerPlayer[]{a, b}) {
                EsperProjection.input(p, new EsperNetworking.ViewInput(new Vec3(0, 0, 100), 0, 0));
                EsperProjection.input(p, new EsperNetworking.ViewInput(new Vec3(100, 0, 0), 90, 0));
                EsperProjection.tick(p, Esper.data(p));
            }
            h.assertTrue(previous.distanceTo(EsperProjection.eye(a)) <= .60001, "Duplicate packets cannot increase movement speed");
            if (remaining == 1) done.run(); else projectionWalk(h, a, b, remaining - 1, done);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void projection_remote_slash_and_safe_blink(GameTestHelper h) {
        ServerPlayer p = projectionPlayer(h, 5);
        Vec3 body = p.position();
        h.assertTrue(Esper.cast(p, 0), "Enter projection");
        projectionWalk(h, p, p, 20, () -> {
            Vec3 remote = EsperProjection.feet(p);
            // The target lies outside the body's slash cone, but inside the remote view's cone.
            EsperProjection.input(p, new EsperNetworking.ViewInput(Vec3.ZERO, 90, 0));
            h.runAfterDelay(1, () -> {
                EsperProjection.input(p, new EsperNetworking.ViewInput(Vec3.ZERO, 90, 0));
                var victim = target(h.getLevel(), remote.add(-6, 0, 0));
                float health = victim.getHealth();
                h.assertTrue(Esper.cast(p, 3) && victim.getHealth() < health && p.position().equals(body),
                        "Slash uses the remote eye and direction without moving the body");
                EsperChannel.cancel(p);
                BlockPos solid = BlockPos.containing(remote);
                h.getLevel().setBlockAndUpdate(solid, Blocks.STONE.defaultBlockState());
                h.runAfterDelay(5, () -> {
                    h.assertTrue(!Esper.cast(p, 1) && EsperProjection.active(p) && p.position().equals(body),
                            "Blink into a solid block fails without exiting or moving the body");
                    h.getLevel().removeBlock(solid, false);
                    h.runAfterDelay(5, () -> {
                        h.assertTrue(Esper.cast(p, 1) && !EsperProjection.active(p) && p.position().distanceToSqr(remote) < .001,
                                "Blink takes the body exactly to the remote viewpoint and exits");
                        h.assertTrue(!p.isNoGravity(), "Blink restores the body's original gravity");
                        victim.discard(); h.succeed();
                    });
                });
            });
        });
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void projection_portal_links_body_and_floating_view(GameTestHelper h) {
        ServerPlayer p = projectionPlayer(h, 5);
        h.getLevel().addNewPlayer(p);
        h.assertTrue(Esper.cast(p, 0), "Enter projection");
        projectionWalk(h, p, p, 20, () -> {
            Vec3 remote = EsperProjection.feet(p), body = p.position();
            h.assertTrue(Esper.cast(p, 2) && EsperProjection.active(p) && p.position().equals(body),
                    "Portal can link the body's vicinity to a floating viewpoint without teleporting the caster");
            EsperProjection.stop(p);
            p.setPos(body.add(0, 0, 2.1));
            h.runAfterDelay(5, () -> {
                h.assertTrue(p.position().distanceToSqr(remote) < .01, "The created portal actually transports the real player to the remote endpoint");
                EsperEffects.endModeEffects(p, Esper.data(p)); p.discard(); h.succeed();
            });
        });
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void projection_hit_recast_and_disconnect_cleanup(GameTestHelper h) {
        ServerPlayer p = projectionPlayer(h, 5);
        h.assertTrue(Esper.cast(p, 0), "Enter projection");
        var incoming = new net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent(p,
                new net.neoforged.neoforge.common.damagesource.DamageContainer(p.damageSources().generic(), 1));
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(incoming);
        h.assertTrue(!EsperProjection.active(p) && !p.isNoGravity() && !incoming.isCanceled(),
                "Incoming damage immediately exits projection without making the body invulnerable");
        EsperProjection.begin(p, 5);
        h.runAfterDelay(5, () -> {
            h.assertTrue(Esper.cast(p, 0) && !EsperProjection.active(p), "Recast exits even while activation cooldown is running");
            EsperProjection.begin(p, 5);
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(
                    new net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent(p));
            h.assertTrue(!EsperProjection.active(p) && !p.isNoGravity(), "Logout clears the session and gravity flag");
            Esper.data(p).putBoolean("ProjectionNoGravity", false); p.setNoGravity(true);
            EsperProjection.restoreGravity(p);
            h.assertTrue(!p.isNoGravity(), "A save interrupted during projection cannot leave gravity disabled on login");
            Esper.data(p).putBoolean("Mode", true);
            EsperProjection.begin(p, 5);
            h.runAfterDelay(42, () -> {
                EsperProjection.tick(p, Esper.data(p));
                h.assertTrue(!EsperProjection.active(p), "Missing camera heartbeats expire the session");
                h.succeed();
            });
        });
    }

    private static ServerPlayer projectionPlayer(GameTestHelper h, int level) {
        ServerPlayer p = player(h);
        p.moveTo(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(2, 2, 2))).add(0, 270, 0));
        p.setYRot(0); p.setXRot(0);
        activate(p, Esper.Skill.BLINK);
        var d = Esper.data(p);
        d.putInt("Rank_SPACE", 7); d.putInt("Power", 200);
        for (Esper.Skill skill : Esper.School.SPACE.skills()) d.putInt("Level_" + skill.key, 5);
        d.putInt("Level_projection", level);
        Esper.equip(p, Esper.Skill.PROJECTION.ordinal(), 0); Esper.equip(p, Esper.Skill.BLINK.ordinal(), 1);
        Esper.equip(p, Esper.Skill.PORTAL.ordinal(), 2); Esper.equip(p, Esper.Skill.SLASH.ordinal(), 3);
        return p;
    }

    private static net.minecraft.world.entity.animal.Cow target(ServerLevel world, Vec3 position) {
        var victim = net.minecraft.world.entity.EntityType.COW.create(world);
        victim.setNoAi(true);
        victim.setNoGravity(true);
        victim.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(100);
        victim.setHealth(100);
        victim.setPos(position);
        world.addFreshEntity(victim);
        return victim;
    }

    private static void activate(ServerPlayer player, Esper.Skill skill) {
        var data = Esper.data(player);
        Esper.activate(data, skill.school);
        Esper.refresh(player, data);
        data.putInt("Power", data.getInt("Max"));
        data.putBoolean("Mode", true);
    }

    private static ServerPlayer player(GameTestHelper h) {
        var server = h.getLevel().getServer();
        var chunk = new net.minecraft.world.level.ChunkPos(h.absolutePos(BlockPos.ZERO));
        for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++)h.getLevel().setChunkForced(chunk.x+x,chunk.z+z,true);
        UUID id = UUID.randomUUID();
        var profile = new GameProfile(id, "Baiwan_" + id.toString().substring(0, 8));
        var player = new ServerPlayer(server, h.getLevel(), profile, ClientInformation.createDefault());
        var connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        player.connection = new ServerGamePacketListenerImpl(server, connection, player, CommonListenerCookie.createInitial(profile, false)) {
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet) {}
        };
        player.setGameMode(GameType.SURVIVAL);
        return player;
    }
    private EsperGameTests() {}
}
