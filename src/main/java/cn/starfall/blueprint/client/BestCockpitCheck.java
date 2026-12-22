package cn.starfall.blueprint.client;

import cn.starfall.blueprint.*;
import com.mojang.logging.LogUtils;
import java.nio.file.Files;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Exercises a real server mount, local camera transition and normal dismount in a copied world. */
@EventBusSubscriber(modid = StarfallBlueprint.ID, value = Dist.CLIENT)
public final class BestCockpitCheck {
    private static int phase, ticks, elapsed, index;
    private static final String[] PLATFORMS={BestMechProgression.ENGINEERING, BestMechProgression.COMBAT, BestMechProgression.UNIVERSAL};
    private static net.minecraft.world.phys.Vec3 launchPosition;
    private static boolean checkingFlight;
    private static double cruiseSpeed;
    private static BlockPos targetBlock;
    private static int diamondsBefore;
    private static net.minecraft.world.entity.animal.Cow targetCow;
    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) throws Exception {
        if (!Boolean.getBoolean("starfall.bestCockpitCheck")) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.getOverlay() != null) return;
        var dir = mc.gameDirectory.toPath().toAbsolutePath().normalize();
        if (!dir.endsWith("best-cockpit-review")) throw new IllegalStateException("Use an isolated review save");
        if (++elapsed > 1500) throw new IllegalStateException("Cockpit check timed out at phase " + phase);
        var server = mc.getSingleplayerServer();
        var id = mc.player.getUUID();
        if (phase == 1) {
            mc.player.setYRot(0);
            mc.player.setXRot(0);
        }
        if (phase == 0) {
            mc.setScreen(null);
            mc.options.pauseOnLostFocus = false;
            mc.options.hideGui = false;
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            server.execute(() -> {
                var p = server.getPlayerList().getPlayer(id);
                var level = p.serverLevel();
                p.stopRiding();
                for (var previous : level.getEntitiesOfClass(BestMechEntity.class, p.getBoundingBox().inflate(64))) previous.discard();
                p.setGameMode(GameType.CREATIVE);
                level.setDayTime(1000);
                var pos = new BlockPos(0, level.getMaxBuildHeight() - 90, 0);
                for (int x=-48;x<=48;x++) for (int z=-48;z<=48;z++)
                    level.setBlockAndUpdate(pos.offset(x,0,z), Blocks.SMOOTH_STONE.defaultBlockState());
                p.teleportTo(pos.getX()+.5, pos.getY()+1, pos.getZ()+.5);
                var mech = switch(index) {
                    case 0 -> BestMechs.TYPE.get().create(level);
                    case 1 -> BestMechs.COMBAT_TYPE.get().create(level);
                    default -> BestMechs.UNIVERSAL_TYPE.get().create(level);
                };
                mech.loadState(BestMechItem.state(BestMechItem.creativeStack(PLATFORMS[index])));
                for (int i=0;i<9;i++) mech.cargo().setItem(i,cn.starfall.blueprint.CatalogueContent.stack(cn.starfall.blueprint.BestPilotLayout.GEAR.get(i),1));
                int last = mech.cargoSlots() - 1;
                if (last < 26 || !mech.cargo().canPlaceItem(last, new net.minecraft.world.item.ItemStack(Blocks.STONE)))
                    throw new IllegalStateException("Last cargo cell inaccessible: " + last);
                mech.cargo().setItem(last, new net.minecraft.world.item.ItemStack(Blocks.STONE, 7));
                mech.loadState(mech.stateTag());
                if (mech.cargo().getItem(last).getCount() != 7) throw new IllegalStateException("Last cargo cell lost on reload");
                mech.moveTo(p.getX(),p.getY(),p.getZ(),p.getYRot(),0);
                level.addFreshEntity(mech);
                p.startRiding(mech, true);
            });
            phase++;
        } else if (phase == 1 && mc.player.getVehicle() instanceof BestMechEntity mech) {
            if (!checkingFlight && ticks == 0 && (!mech.onGround() || mech.tickCount < 20)) return;
            ++ticks;
            if (!checkingFlight && (ticks == 10 || ticks == 28)) {
                boolean expected = ticks == 28;
                if (mech.handToolsOut() != expected) throw new IllegalStateException("Wrong hand tool state before toggle: " + ticks);
                net.minecraft.client.KeyMapping.click(mc.options.keyHotbarSlots[ticks == 28 ? 0 : index == 1 ? 2 : 1].getKey());
            }
            if (!checkingFlight && ticks == 44 && mech.handToolsOut()) throw new IllegalStateException("Tools did not retract");
            if (!checkingFlight) {
                if (ticks == 2) {
                    original = mc.player.getInventory().selected;
                    var scroll = new net.neoforged.neoforge.client.event.InputEvent.MouseScrollingEvent(0,-1,false,false,false,0,0);
                    BestMechClient.scroll(scroll);
                    if (!scroll.isCanceled() || BestPilotBar.slot != 1 || original != mc.player.getInventory().selected)
                        throw new IllegalStateException("Pilot scroll leaked to inventory");
                    net.minecraft.client.KeyMapping.click(mc.options.keyHotbarSlots[8].getKey());
                }
                if (ticks == 4) {
                    if (BestPilotBar.slot != 8 || original != mc.player.getInventory().selected) throw new IllegalStateException("Slot key leaked");
                    net.minecraft.client.KeyMapping.click(mc.options.keyHotbarSlots[0].getKey());
                }
                if (ticks == 5 && BestPilotBar.slot != 0) throw new IllegalStateException("Pilot hotbar key failed");
                if (ticks == 6) mc.options.keyUp.setDown(true);
                if (ticks == 10 || ticks == 14 || ticks == 18)
                    Screenshot.grab(mc.gameDirectory,PLATFORMS[index]+"-stride-"+ticks+".png",mc.getMainRenderTarget(),msg -> {});
                if (ticks == 14) {
                    priorChoice = BestPilotBar.choice(mech, BestPilotBar.slot);
                    net.minecraft.client.KeyMapping.click(BestMechClient.CYCLE.getKey());
                    cruiseSpeed = server.submit(() -> server.getPlayerList().getPlayer(id).getVehicle().getDeltaMovement().horizontalDistance()).join();
                    mc.options.keyUp.setDown(false);
                }
                if (ticks == 17 && priorChoice == BestPilotBar.choice(mech,BestPilotBar.slot)) throw new IllegalStateException("Short cycle failed");
                if (ticks == 17 || ticks == 20) mc.options.keyUp.setDown(true);
                if (ticks == 18) mc.options.keyUp.setDown(false);
                if (ticks == 28) {
                    verifySprint(mc, cruiseSpeed, "双击前进");
                    mc.options.keyUp.setDown(false);
                }
                if (ticks == 32) { mc.options.keyUp.setDown(true); mc.options.keySprint.setDown(true); }
                if (ticks == 40) {
                    verifySprint(mc, cruiseSpeed, "地面疾跑键");
                    mc.options.keyUp.setDown(false); mc.options.keySprint.setDown(false);
                }
            } else {
                mc.options.keyRight.setDown(true);
                if (ticks >= 12) mc.options.keySprint.setDown(true);
                if (ticks == 2) mc.options.keyJump.setDown(false);
                if (ticks < 12) LogUtils.getLogger().info("flight test tick={} jump={} flight={} ground={} y={}", ticks,mc.options.keyJump.isDown(),mech.flying(),mech.onGround(),mech.getY());
                if (ticks == 4) mc.options.keyJump.setDown(true);
                if (ticks == 12) {
                    cruiseSpeed = server.submit(() -> server.getPlayerList().getPlayer(id).getVehicle().getDeltaMovement().horizontalDistance()).join();
                    mc.options.keySprint.setDown(true);
                }
                if (ticks == 21) verifySprint(mc, cruiseSpeed, "飞行疾跑键");
                if (ticks == 27) mc.options.keySprint.setDown(false);
            }
            if (ticks <= (checkingFlight ? 26 : 45)) return;
            if (!checkingFlight) {
                if (mc.options.getCameraType() != CameraType.THIRD_PERSON_BACK) throw new IllegalStateException("Mount did not default to third-person view");
                launchPosition = mech.position();
                checkingFlight = true;
                ticks = 0;
                Screenshot.grab(mc.gameDirectory,PLATFORMS[index]+"-third-person.png",mc.getMainRenderTarget(),msg -> LogUtils.getLogger().info("{}",msg.getString()));
                mc.options.keyJump.setDown(true);
                mc.options.keyRight.setDown(true);
                return;
            }
            mc.options.keyJump.setDown(false);
            mc.options.keyRight.setDown(false);
            var travel = mech.position().subtract(launchPosition);
            if (!mech.flying() || travel.y < .5 || travel.horizontalDistance() < 1.5) {
                throw new IllegalStateException("Side flight was not reached: " + travel);
            }
            Screenshot.grab(mc.gameDirectory,PLATFORMS[index]+"-flight.png",mc.getMainRenderTarget(),msg -> LogUtils.getLogger().info("{}",msg.getString()));
            if (index == 1) BestMechClient.DESCEND.setDown(true);
            else mc.options.keyJump.setDown(false);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            net.minecraft.client.KeyMapping.click(mc.options.keyHotbarSlots[index == 1 ? 2 : 1].getKey());
            phase=21; ticks=0;
        } else if (phase == 21 && mc.player.getVehicle() instanceof BestMechEntity mech) {
            ++ticks;
            if (index != 1) {
                if (ticks == 2 || ticks == 6) mc.options.keyJump.setDown(true);
                if (ticks == 4 || ticks == 8) mc.options.keyJump.setDown(false);
            }
            if (ticks > 14 && !mech.flying()) {
                BestMechClient.DESCEND.setDown(false); phase=2; ticks=0;
            }
        } else if (phase == 2 && mc.player.getVehicle() instanceof BestMechEntity mech && ++ticks > 55 && mech.onGround() && Math.abs(mech.getY()-mech.yo)<.01) {
            if (!mc.options.getCameraType().isFirstPerson()) throw new IllegalStateException("F5/first-person toggle was overridden");
            if (!mech.handToolsOut()) throw new IllegalStateException("Sight needs deployed tool");
            double height = mc.gameRenderer.getMainCamera().getPosition().y - mech.getY();
            if (Math.abs(height - BestMechSize.of(mech.platformType()).seatHeight() - mc.player.getEyeHeight()) > .18) throw new IllegalStateException("Unexpected mounted camera height " + height);
            Screenshot.grab(mc.gameDirectory,PLATFORMS[index]+"-optics.png",mc.getMainRenderTarget(),msg -> LogUtils.getLogger().info("{}",msg.getString()));
            if (index==2) { BestMechClient.CYCLE.setDown(true); phase=31; ticks=0; return; }
            if (index == 1) {
                BestPilotBar.select(0);
                server.submit(() -> {
                    var pilot = server.getPlayerList().getPlayer(id);
                    var knowledge = pilot.getPersistentData().getCompound("BestModuleKnowledge");
                    knowledge.putBoolean("combat_operation", true);
                    for (var key : BestMechAssembly.KNOWLEDGE) knowledge.putBoolean(key,true);
                    pilot.getPersistentData().put("BestModuleKnowledge",knowledge);
                    pilot.setGameMode(GameType.SURVIVAL);
                    diamondsBefore = pilot.getInventory().countItem(net.minecraft.world.item.Items.DIAMOND);
                    targetBlock = BlockPos.containing(pilot.getEyePosition().add(pilot.getLookAngle().scale(3)));
                    if (!((BestMechEntity)pilot.getVehicle()).qualifiedFor(pilot)) throw new IllegalStateException("Missing survival qualification");
                    for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++)
                        pilot.serverLevel().setBlockAndUpdate(targetBlock.offset(x,-1,z),Blocks.SMOOTH_STONE.defaultBlockState());
                    pilot.serverLevel().setBlockAndUpdate(targetBlock,Blocks.DIAMOND_ORE.defaultBlockState());
                }).join();
                mc.options.keyAttack.setDown(true); phase=22; ticks=0; return;
            }
            net.minecraft.client.KeyMapping.click(mc.options.keyInventory.getKey());
            phase = 19; ticks=0;
        } else if (phase == 22 && ++ticks > 20) {
            if (mc.player.isCreative()) throw new IllegalStateException("Survival HUD not active");
            Screenshot.grab(mc.gameDirectory,"survival-hud.png",mc.getMainRenderTarget(),msg -> {});
            mc.options.keyAttack.setDown(false);
            server.submit(() -> {
                var pilot=server.getPlayerList().getPlayer(id);
                var level=pilot.serverLevel();
                if (!level.getBlockState(targetBlock).isAir() || pilot.getInventory().countItem(net.minecraft.world.item.Items.DIAMOND) <= diamondsBefore && level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                        new net.minecraft.world.phys.AABB(targetBlock).inflate(6), e -> e.getItem().is(net.minecraft.world.item.Items.DIAMOND)).isEmpty())
                    throw new IllegalStateException("Survival ore harvest failed, remaining="+level.getBlockState(targetBlock)+" look="+pilot.getLookAngle()+" eye="+pilot.getEyePosition()+" block="+targetBlock);
                targetCow=net.minecraft.world.entity.EntityType.COW.create(level);
                var target=pilot.getEyePosition().add(pilot.getLookAngle().scale(3));
                targetCow.setNoAi(true); targetCow.setNoGravity(true); targetCow.moveTo(target.x,target.y-.5,target.z);
                level.addFreshEntity(targetCow);
            }).join();
            mc.options.keyAttack.setDown(true); phase=23; ticks=0;
        } else if (phase == 23 && ++ticks > 5) {
            mc.options.keyAttack.setDown(false);
            server.submit(() -> { if (targetCow.getHealth()!=2) throw new IllegalStateException("Unexpected post-hit health " +targetCow.getHealth()); targetCow.discard(); }).join();
            net.minecraft.client.KeyMapping.click(mc.options.keyInventory.getKey()); phase=19; ticks=0;
        } else if (phase == 31 && ++ticks == 10) {
            if (!(mc.screen instanceof BestGearWheel wheel)) throw new IllegalStateException("Hold did not open wheel");
            wheel.mouseMoved(wheel.width/2+59,wheel.height/2);
        } else if (phase == 31 && ticks > 12) {
            if (!(mc.screen instanceof BestGearWheel wheel)) throw new IllegalStateException("Hold did not open wheel");
            Screenshot.grab(mc.gameDirectory,"universal-wheel.png",mc.getMainRenderTarget(),msg -> {});
            BestMechClient.CYCLE.setDown(false);
            wheel.keyReleased(BestMechClient.CYCLE.getKey().getValue(),0,0);
            phase=33; ticks=0;
        } else if (phase == 33 && ++ticks > 8) {
            var active=(BestMechEntity)mc.player.getVehicle();
            if (!active.armOut() || !active.workArmKey().equals(cn.starfall.blueprint.BestMechArms.EXCAVATOR)) throw new IllegalStateException("Wheel selection did not synchronize");
            net.minecraft.client.KeyMapping.click(mc.options.keyInventory.getKey()); phase=19; ticks=0;
        } else if (phase == 19 && ++ticks > 12) {
            if (!(mc.screen instanceof BestMechLoadoutScreen)) throw new IllegalStateException("Inventory key did not open mech terminal: " + mc.screen);
            Screenshot.grab(mc.gameDirectory,PLATFORMS[index]+"-terminal.png",mc.getMainRenderTarget(),msg -> {});
            var screen=(BestMechLoadoutScreen)mc.screen;
            int x=screen.getGuiLeft(),y=screen.getGuiTop();
            screen.mouseClicked(x+64,y+211,0);
            screen.mouseClicked(x+145,y+35,0);
            screen.mouseClicked(x+(index==1?245:15),y+155,0);
            screen.mouseClicked(x+(index==1?15:75),y+(index==1?177:155),0);
            phase=32; ticks=0;
        } else if (phase==32 && ++ticks>10) {
            Screenshot.grab(mc.gameDirectory,PLATFORMS[index]+"-editor.png",mc.getMainRenderTarget(),msg -> {});
            if (Integer.bitCount(((BestMechEntity)mc.player.getVehicle()).pilotOptions(4))!=2) throw new IllegalStateException("Multi-slot edit failed");
            if (!mc.screen.keyPressed(256,0,0) || !(mc.screen instanceof BestMechLoadoutScreen))
                throw new IllegalStateException("Esc did not return to terminal");
            server.submit(() -> {
                var pilot=server.getPlayerList().getPlayer(id); var menu=(BestMechLoadoutMenu)pilot.containerMenu;
                var click=net.minecraft.world.inventory.ClickType.PICKUP;
                var vehicle = menu.mech();
                var saved=vehicle.stateTag();
                if (Integer.bitCount(saved.getCompound("PilotLayout").getIntArray("Slots")[4])!=2) throw new IllegalStateException("Pilot layout save failed");
                menu.clickMenuButton(pilot, BestMechLoadoutMenu.ACTION_TOGGLE_RACK);
                if (vehicle.engineeringCapable()) {
                    checkDroneStack(menu,pilot,menu.rackStart()+BestMechEntity.RACK_MAINT_DRONE,BestMechSupport.MAINTENANCE_DRONE,BestMechDrones.Kind.MAINTENANCE);
                    checkDroneStack(menu,pilot,menu.rackStart()+BestMechEntity.RACK_HEAL_DRONE,BestMechSupport.HEALING_DRONE,BestMechDrones.Kind.HEALING);
                }
                if (vehicle.combatCapable()) {
                    checkDroneStack(menu,pilot,menu.rackStart()+BestMechEntity.RACK_ATTACK_DRONE,BestMechCombatSystems.ATTACK_DRONE,BestMechDrones.Kind.ATTACK);
                    checkDroneStack(menu,pilot,menu.rackStart()+BestMechEntity.RACK_DEFENSE_DRONE,BestMechCombatSystems.DEFENSE_DRONE,BestMechDrones.Kind.DEFENSE);
                }
                menu.clickMenuButton(pilot, BestMechLoadoutMenu.ACTION_TOGGLE_RACK);
                int slot=BestMechLoadoutMenu.SLOT_FIRST_UPGRADE;
                while (slot < BestMechLoadoutMenu.HARDWARE_SLOTS && !menu.getSlot(slot).mayPickup(pilot)) slot++;
                if (slot == BestMechLoadoutMenu.HARDWARE_SLOTS) throw new IllegalStateException("No removable module");
                var installed=menu.getSlot(slot).getItem().copy();
                if (installed.isEmpty()) throw new IllegalStateException("Missing installed module");
                menu.clicked(slot,0,click,pilot);
                if (!menu.getSlot(slot).getItem().isEmpty() || !net.minecraft.world.item.ItemStack.matches(installed,menu.getCarried())) throw new IllegalStateException("Module removal failed");
                menu.clicked(slot,0,click,pilot);
                if (!menu.getCarried().isEmpty() || !net.minecraft.world.item.ItemStack.matches(installed,menu.getSlot(slot).getItem())) throw new IllegalStateException("Module insertion failed");
                int last=BestMechLoadoutMenu.HARDWARE_SLOTS+menu.cargoSlots()-1;
                var stone=menu.getSlot(last).getItem().copy();
                for (int cell=BestMechLoadoutMenu.HARDWARE_SLOTS;cell<=last;cell++) {
                    if (!menu.getSlot(cell).mayPlace(stone)) throw new IllegalStateException("Inaccessible cargo slot "+cell);
                }
                menu.clicked(last,1,click,pilot);
                if (menu.getCarried().getCount()!=4 || menu.getSlot(last).getItem().getCount()!=3) throw new IllegalStateException("Right-click split failed");
                menu.clicked(last,0,click,pilot);
                if (!menu.getCarried().isEmpty() || menu.getSlot(last).getItem().getCount()!=7) throw new IllegalStateException("Cargo merge failed");
                // A reused review world may have a full inventory. Stage a matching stack, then restore the slot.
                var destination=pilot.getInventory().getItem(35).copy();
                pilot.getInventory().setItem(35,new net.minecraft.world.item.ItemStack(Blocks.STONE,57));
                try {
                    int before=pilot.getInventory().countItem(Blocks.STONE.asItem());
                    if (index==0) menu.clicked(last,0,net.minecraft.world.inventory.ClickType.QUICK_MOVE,pilot);
                    else menu.clickMenuButton(pilot,BestMechLoadoutMenu.ACTION_TRANSFER_CARGO);
                    int moved=pilot.getInventory().countItem(Blocks.STONE.asItem())-before;
                    int remaining=menu.getSlot(last).getItem().getCount();
                    if (moved!=7 || remaining!=0 || !menu.getCarried().isEmpty()) throw new IllegalStateException("Cargo transfer moved="+moved+" remaining="+remaining+" carried="+menu.getCarried());
                } finally {
                    pilot.getInventory().setItem(35,destination);
                }
            }).join();
            mc.player.closeContainer();
            if (index == 2) mc.options.keyUse.setDown(true);
            mc.options.keyShift.setDown(true);
            phase = 20; ticks = 0;
        } else if (phase == 20) {
            ++ticks;
            if (ticks == (index == 1 ? 14 : 2)) mc.options.keyShift.setDown(false);
            if (ticks < 48) return;
            mc.options.keyUse.setDown(false);
            boolean clientMounted = mc.player.isPassenger();
            boolean serverMounted = server.submit(() -> server.getPlayerList().getPlayer(id).isPassenger()).join();
            LogUtils.getLogger().info("Shift check {} clientMounted={} serverMounted={}", PLATFORMS[index], clientMounted, serverMounted);
            if (clientMounted || serverMounted) throw new IllegalStateException("Shift dismount failed on " + PLATFORMS[index]);
            if (mc.player.getInventory().selected != original) throw new IllegalStateException("Changed player slot on exit");
            phase = 3; ticks=0;
        } else if (phase == 3 && mc.player.getVehicle()==null && ++ticks > 24) {
            if (mc.options.getCameraType()!=CameraType.FIRST_PERSON) throw new IllegalStateException("Prior view not restored");
            Screenshot.grab(mc.gameDirectory,PLATFORMS[index]+"-observer.png",mc.getMainRenderTarget(),msg -> LogUtils.getLogger().info("{}",msg.getString()));
            if (++index < PLATFORMS.length) { phase=0; ticks=0; checkingFlight=false; return; }
            var previewMech = BestMechs.COMBAT_TYPE.get().create(mc.level);
            previewMech.loadState(BestMechItem.state(BestMechItem.creativeStack(BestMechProgression.COMBAT)));
            var inventory = mc.player.getInventory();
            var menu = new BestMechLoadoutMenu(0, inventory, previewMech);
            mc.setScreen(new BestMechLoadoutScreen(menu, inventory, net.minecraft.network.chat.Component.translatable("menu.starfall_blueprint.best_mech_loadout")));
            phase++; ticks=0;
        } else if (phase == 4 && ++ticks > 20) {
            Screenshot.grab(mc.gameDirectory,"loadout-panel.png",mc.getMainRenderTarget(),msg -> LogUtils.getLogger().info("{}",msg.getString()));
            var terminal=(BestMechLoadoutScreen)mc.screen;
            terminal.mouseClicked(terminal.getGuiLeft()+203,terminal.getGuiTop()+135,0);
            if (!terminal.keyPressed(256,0,0) || mc.screen!=terminal) throw new IllegalStateException("Pack cancellation closed terminal");
            var inventory = mc.player.getInventory();
            var screen = new BestWorkbenchScreen(new BestWorkbenchMenu(0, inventory), inventory, net.minecraft.network.chat.Component.translatable("block.starfall_blueprint.best_workbench"));
            mc.setScreen(screen); screen.selectPage(1);
            screen.mouseClicked(screen.getGuiLeft()+55,screen.getGuiTop()+130,0);
            phase++; ticks=0;
        } else if (phase == 5 && ++ticks > 20) {
            Screenshot.grab(mc.gameDirectory,"workbench-panel.png",mc.getMainRenderTarget(),msg -> LogUtils.getLogger().info("{}",msg.getString()));
            var screen=(BestWorkbenchScreen)mc.screen;
            if (screen.selectedMechAction()!=55) throw new IllegalStateException("Fusion preview selection failed");
            screen.mouseClicked(screen.getGuiLeft()+235,screen.getGuiTop()+33,0);
            if (screen.page()!=5) throw new IllegalStateException("Upgrade tab did not open");
            screen.mouseScrolled(screen.getGuiLeft()+45,screen.getGuiTop()+88,0,-1);
            if (screen.selectedMechAction()!=46) throw new IllegalStateException("Upgrade page scroll failed");
            phase++; ticks=0;
        } else if (phase == 6 && ++ticks > 15) {
            Screenshot.grab(mc.gameDirectory,"workbench-upgrades.png",mc.getMainRenderTarget(),msg -> {});
            Files.writeString(dir.resolve("cockpit-result.txt"),"PASS: engineering, combat and universal each boarded, slot deployment, retraction, gear cycling, multi-gear configuration and wheel checked, lateral powered flight and third-person pose synchronized, first-person optics at cockpit height, dismounted, prior view restored, loadout and workbench screens rendered");
            phase++; mc.stop();
        }
    }
    private static void checkDroneStack(BestMechLoadoutMenu menu, net.minecraft.server.level.ServerPlayer pilot, int slot, String key, BestMechDrones.Kind kind) {
        var mech = menu.mech();
        var original = menu.getSlot(slot).getItem().copy();
        var pickup = net.minecraft.world.inventory.ClickType.PICKUP;
        menu.getSlot(slot).set(net.minecraft.world.item.ItemStack.EMPTY);
        menu.setCarried(CatalogueContent.stack(key, 10));
        menu.clicked(slot, 0, pickup, pilot);
        if (menu.getCarried().getCount() != 2 || menu.getSlot(slot).getItem().getCount() != 8) throw new IllegalStateException("Drone slot limit: " + key);
        mech.loadState(mech.stateTag());
        BestMechDrones.reconcile(mech);
        int builtin = index == 2 && (kind == BestMechDrones.Kind.ATTACK || kind == BestMechDrones.Kind.DEFENSE) ? 1 : 0;
        var formation = mech.level().getEntitiesOfClass(BestMechDrone.class, mech.getBoundingBox().inflate(10), d -> d.ownerId() == mech.getId() && d.kind() == kind);
        if (formation.stream().map(d -> d.position()).distinct().count() != 8 + builtin) throw new IllegalStateException("Drone formation: " + key);
        menu.setCarried(net.minecraft.world.item.ItemStack.EMPTY);
        menu.clicked(slot, 1, pickup, pilot);
        if (menu.getCarried().getCount() != 4 || menu.getSlot(slot).getItem().getCount() != 4) throw new IllegalStateException("Drone split: " + key);
        menu.clicked(slot, 0, pickup, pilot);
        if (!menu.getCarried().isEmpty() || menu.getSlot(slot).getItem().getCount() != 8) throw new IllegalStateException("Drone merge: " + key);
        menu.getSlot(slot).set(original);
        BestMechDrones.reconcile(mech);
    }
    private static void verifySprint(Minecraft mc, double cruise, String control) {
        var server = mc.getSingleplayerServer();
        var id = mc.player.getUUID();
        double boosted = server.submit(() -> server.getPlayerList().getPlayer(id).getVehicle().getDeltaMovement().horizontalDistance()).join();
        LogUtils.getLogger().info("{} {} cruise={} boosted={}", PLATFORMS[index], control, cruise, boosted);
        if (cruise <= 0 || boosted < cruise * 1.35 || boosted > cruise * 1.65) throw new IllegalStateException(control + " speed mismatch");
    }
    private static int original, priorChoice;
}
