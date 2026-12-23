package cn.starfall.blueprint.client;

import cn.starfall.blueprint.BestMechEntity;
import cn.starfall.blueprint.IndustrialMech;
import cn.starfall.blueprint.BestMechArms;
import cn.starfall.blueprint.BestMechNetworking;
import cn.starfall.blueprint.StarfallBlueprint;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.IKeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;


/** Presentation only: all operation permission and resource costs are server authoritative. */
@EventBusSubscriber(modid=StarfallBlueprint.ID,value=Dist.CLIENT)
public final class BestMechClient {
    private static final IKeyConflictContext MECH_PILOT = new IKeyConflictContext() {
        @Override public boolean isActive() {
            Minecraft mc = Minecraft.getInstance();
            return mc.screen == null && mc.player != null
                    && (mc.player.getVehicle() instanceof BestMechEntity || mc.player.getVehicle() instanceof IndustrialMech);
        }
        @Override public boolean conflicts(IKeyConflictContext other) { return other == this; }
    };
    private static final KeyMapping LOADOUT = new KeyMapping("key.starfall_blueprint.mech_loadout",MECH_PILOT,
            InputConstants.Type.KEYSYM,GLFW.GLFW_KEY_I,"key.categories.starfall_blueprint");
    static final KeyMapping CYCLE = new KeyMapping("key.starfall_blueprint.mech_cycle", MECH_PILOT,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Z, "key.categories.starfall_blueprint");
    private static final KeyMapping LINGCHUAN_SUPPORT = new KeyMapping("key.starfall_blueprint.mech_lingchuan_support",MECH_PILOT,
            InputConstants.Type.KEYSYM,GLFW.GLFW_KEY_UNKNOWN,"key.categories.starfall_blueprint");
    private static final KeyMapping FLIGHT = new KeyMapping("key.starfall_blueprint.mech_flight", MECH_PILOT,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_C, "key.categories.starfall_blueprint");
    static final KeyMapping DESCEND = new KeyMapping("key.starfall_blueprint.mech_descend", MECH_PILOT,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_LEFT_ALT, "key.categories.starfall_blueprint");
    private static BestMechEntity lastVehicle;
    private static IndustrialMech lastLightVehicle;
    static final KeyMapping GUIDANCE = new KeyMapping("key.starfall_blueprint.mech_guidance",MECH_PILOT,
            InputConstants.Type.KEYSYM,GLFW.GLFW_KEY_K,"key.categories.starfall_blueprint");
    static final KeyMapping PAYLOAD = new KeyMapping("key.starfall_blueprint.mech_payload",MECH_PILOT,
            InputConstants.Type.KEYSYM,GLFW.GLFW_KEY_V,"key.categories.starfall_blueprint");
    static final KeyMapping FIRE_MODE = new KeyMapping("key.starfall_blueprint.mech_fire_mode",MECH_PILOT,
            InputConstants.Type.KEYSYM,GLFW.GLFW_KEY_R,"key.categories.starfall_blueprint");
    private static int lastSentBits = -1, inputHeartbeat;

    private BestMechClient() {}
    public static void keys(RegisterKeyMappingsEvent event) {
        event.register(FIRE_MODE); event.register(GUIDANCE); event.register(PAYLOAD);
        event.register(FLIGHT); event.register(DESCEND); event.register(LOADOUT);
        event.register(CYCLE); event.register(LINGCHUAN_SUPPORT);
    }
    public static void layers(RegisterGuiLayersEvent event) {
        event.registerAboveAll(ResourceLocation.fromNamespaceAndPath(StarfallBlueprint.ID,"mech_status"),(graphics,delta)->{
            BestMissileHud.render(graphics);
            render(graphics);
        });
    }
    private static boolean piloting() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && mc.screen == null && !mc.isPaused() && mc.player.getVehicle() instanceof BestMechEntity;
    }
    private static boolean pilotingLight() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && mc.screen == null && !mc.isPaused() && mc.player.getVehicle() instanceof IndustrialMech;
    }
    private static int lightCaptionTicks, lightLastMode = -1;
    private static boolean jumpDown, suppressUse, tappedAttack, tappedUse;
    private static int jumpWindow, forwardWindow;
    private static boolean forwardDown, forwardSprint;

    private static boolean isKeyHeld(Minecraft mc, KeyMapping key) {
        if (key.isDown()) return true;
        if (!mc.isWindowActive()) return false;
        var bound = key.getKey();
        return bound.getType() == InputConstants.Type.KEYSYM
                && bound.getValue() != GLFW.GLFW_KEY_UNKNOWN
                && InputConstants.isKeyDown(mc.getWindow().getWindow(), bound.getValue());
    }
    private static boolean sprintRequested(Minecraft mc) {
        boolean forward = mc.options.keyUp.isDown();
        if (forward && !forwardDown) {
            forwardSprint = forwardWindow > 0;
            forwardWindow = forwardSprint ? 0 : 8;
        }
        if (forwardWindow > 0) forwardWindow--;
        forwardDown = forward;
        boolean sprintKey = mc.options.keySprint.isDown();
        forwardSprint = forward && (forwardSprint || sprintKey);
        return forwardSprint || sprintKey;
    }

    @SubscribeEvent public static void inventory(net.neoforged.neoforge.client.event.ScreenEvent.Opening event) {
        if ((piloting() || Minecraft.getInstance().player != null && Minecraft.getInstance().player.getVehicle() instanceof cn.starfall.blueprint.IndustrialMech) && (event.getNewScreen() instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen
                || event.getNewScreen() instanceof net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen)) {
            event.setCanceled(true);
            PacketDistributor.sendToServer(new BestMechNetworking.Action(8));
        }
    }
    @SubscribeEvent public static void interaction(InputEvent.InteractionKeyMappingTriggered event) {
        if (Minecraft.getInstance().player != null && Minecraft.getInstance().player.getVehicle() instanceof cn.starfall.blueprint.IndustrialMech) {
            tappedAttack |= event.isAttack();
            tappedUse |= event.isUseItem();
            event.setCanceled(true);
            event.setSwingHand(false);
            return;
        }
        if (piloting() || (suppressUse && event.isUseItem())) {
            tappedAttack |= event.isAttack();
            tappedUse |= event.isUseItem() && !suppressUse;
            event.setCanceled(true);
            event.setSwingHand(false);
        }
    }
    @SubscribeEvent public static void scroll(InputEvent.MouseScrollingEvent event) {
        if (event.getScrollDeltaY() == 0) return;
        if (pilotingLight() && Minecraft.getInstance().player.getVehicle() instanceof IndustrialMech light) {
            int next = Math.floorMod(light.mode() + (event.getScrollDeltaY() > 0 ? -1 : 1), 3);
            PacketDistributor.sendToServer(new BestMechNetworking.Action(200 + next));
            lightCaptionTicks = 55;
            event.setCanceled(true);
            return;
        }
        if (!piloting()) return;
        BestPilotBar.select(Math.floorMod(BestPilotBar.slot + (event.getScrollDeltaY() > 0 ? -1 : 1), 9));
        event.setCanceled(true);
    }

    @SubscribeEvent public static void keysBeforeVanilla(ClientTickEvent.Pre event) {
        if (pilotingLight()) {
            var options = Minecraft.getInstance().options;
            for (int i = 0; i < 3; i++) while (options.keyHotbarSlots[i].consumeClick()) {
                PacketDistributor.sendToServer(new BestMechNetworking.Action(200 + i));
                lightCaptionTicks = 55;
            }
            for (int i = 3; i < 9; i++) while (options.keyHotbarSlots[i].consumeClick()) {}
            while (options.keyDrop.consumeClick()) {}
            while (options.keySwapOffhand.consumeClick()) {}
            return;
        }
        if (!piloting()) return;
        var options = Minecraft.getInstance().options;
        for (int i = 0; i < 9; i++) while (options.keyHotbarSlots[i].consumeClick()) BestPilotBar.select(i);
        while (options.keyDrop.consumeClick()) {}
        while (options.keySwapOffhand.consumeClick()) {}
    }

    static void help(net.minecraft.client.gui.screens.Screen parent) { Minecraft.getInstance().setScreen(new ControlsScreen(parent)); }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        Minecraft game = Minecraft.getInstance();
        if (game.player != null && game.player.getVehicle() instanceof IndustrialMech light) {
            if (!game.options.keyUse.isDown()) suppressUse = false;
            if (light != lastLightVehicle) {
                lastLightVehicle = light;
                suppressUse = game.options.keyUse.isDown();
                lastSentBits = -1;
                inputHeartbeat = 0;
                lightLastMode = light.mode();
                lightCaptionTicks = 55;
            }
            if (lightCaptionTicks > 0) lightCaptionTicks--;
            if (light.mode() != lightLastMode) { lightLastMode = light.mode(); lightCaptionTicks = 55; }
            if (game.screen == null && !game.isPaused()) {
                int input = (game.options.keyAttack.isDown() || tappedAttack ? BestMechEntity.INPUT_PRIMARY : 0)
                        | (!suppressUse && (game.options.keyUse.isDown() || tappedUse) ? BestMechEntity.INPUT_SECONDARY : 0)
                        | (game.options.keyJump.isDown() ? BestMechEntity.INPUT_JUMP : 0)
                        | (sprintRequested(game) ? BestMechEntity.INPUT_SPRINT : 0);
                if (input != lastSentBits || (input != 0 && ++inputHeartbeat >= 4)) {
                    PacketDistributor.sendToServer(new BestMechNetworking.PilotInput(input));
                    lastSentBits = input;
                    inputHeartbeat = 0;
                }
                while (CYCLE.consumeClick()) {}
                while (FLIGHT.consumeClick()) PacketDistributor.sendToServer(new BestMechNetworking.Action(9));
                while (FIRE_MODE.consumeClick()) {
                    if (light.mode() == IndustrialMech.MODE_MINE) {
                        PacketDistributor.sendToServer(new BestMechNetworking.Action(12));
                        lightCaptionTicks = 45;
                    }
                }
                while (LOADOUT.consumeClick()) PacketDistributor.sendToServer(new BestMechNetworking.Action(8));
            } else if (lastSentBits > 0) {
                PacketDistributor.sendToServer(new BestMechNetworking.PilotInput(0));
                lastSentBits = 0;
            }
            tappedUse = tappedAttack = false;
            return;
        }
        if (lastLightVehicle != null) {
            lastLightVehicle = null;
            lastSentBits = -1;
            inputHeartbeat = 0;
        }
        Minecraft mc = Minecraft.getInstance();
        BestMechEntity mech = mc.player != null && mc.player.getVehicle() instanceof BestMechEntity vehicle ? vehicle : null;
        if (!mc.options.keyUse.isDown()) suppressUse = false;
        if (mech != lastVehicle) {
            BestPilotBar.reset(mech);
            suppressUse = mc.options.keyUse.isDown();
            jumpWindow = 0; jumpDown = mc.options.keyJump.isDown();
            forwardWindow = 0; forwardSprint = false; forwardDown = mc.options.keyUp.isDown();
            lastVehicle = mech; lastSentBits = -1; inputHeartbeat = 0;
        }
        BestPilotBar.cycleKey(mech, mc);
        if (mech == null || mc.screen != null || mc.isPaused()) {
            jumpWindow = 0; jumpDown = mc.options.keyJump.isDown();
            forwardWindow = 0; forwardSprint = false; forwardDown = mc.options.keyUp.isDown();
            if (mech != null && lastSentBits > 0) {
                PacketDistributor.sendToServer(new BestMechNetworking.PilotInput(0));
                lastSentBits = 0;
            }
            if (mech == null) return;
        }
        if (mc.screen == null && !mc.isPaused()) {
            // Drain single-press clicks so vanilla/other handlers never leak them; holding drives continuous input.
            while (DESCEND.consumeClick()) {}
            int bits = isKeyHeld(mc, DESCEND) ? BestMechEntity.INPUT_DESCEND : 0;
            boolean jump = mc.options.keyJump.isDown();
            if (jump && !jumpDown) {
                if (jumpWindow > 0) { PacketDistributor.sendToServer(new BestMechNetworking.Action(9)); jumpWindow = 0; }
                else jumpWindow = 8;
            }
            if (jumpWindow > 0) jumpWindow--;
            jumpDown = jump;
            if (jump) bits |= BestMechEntity.INPUT_JUMP;
            if (sprintRequested(mc)) bits |= BestMechEntity.INPUT_SPRINT;
            bits |= BestPilotBar.input(mech, tappedAttack || mc.options.keyAttack.isDown(), !suppressUse && (tappedUse || mc.options.keyUse.isDown()));
            if (bits != lastSentBits || (bits != 0 && ++inputHeartbeat >= 4)) {
                PacketDistributor.sendToServer(new BestMechNetworking.PilotInput(bits));
                lastSentBits = bits;
                inputHeartbeat = 0;
            }
        }
        tappedAttack = tappedUse = false;

        toggleClicks(FLIGHT, 9, mech, mc);
        toggleClicks(FIRE_MODE, 12, mech, mc);
        toggleClicks(GUIDANCE, 10, mech, mc);
        toggleClicks(PAYLOAD, 11, mech, mc);
        toggleClicks(LOADOUT, 8, mech, mc);
        toggleClicks(LINGCHUAN_SUPPORT, 6, mech, mc);
    }

    private static void toggleClicks(KeyMapping key, int action, BestMechEntity mech, Minecraft mc) {
        while (key.consumeClick()) {
            if (mech != null && mc.screen == null && !mc.isPaused())
                PacketDistributor.sendToServer(new BestMechNetworking.Action(action));
        }
    }

    private static final int TEXT = 0xffe6efeb, MUTED = 0xff9aafb5;
    private static final int NORMAL = 0xff75d9c0, WARNING = 0xffefb45f;
    private static final int DANGER = 0xfff16f70, ISOLATED = 0xffb0a0ed, WORN = 0xffd88b61;
    private static final String PANEL_KEY = "hud.starfall_blueprint.mech.panel.";

    /** Immutable synchronized inputs. requestTicks is only the local request throttle, never drill cooldown. */
    static record Snapshot(float health, float maxHealth, int energy, int heat, int wear,
                           boolean alive, boolean isolated, boolean thermalLocked, boolean qualified,
                           int requestTicks, int movementCost, String armKey, int workCost, int capacity, boolean areaTools, boolean supportDeployed) {
        Snapshot(float health, float maxHealth, int energy, int heat, int wear,
                 boolean alive, boolean isolated, boolean thermalLocked, boolean qualified,
                 int requestTicks, int movementCost, String armKey, int workCost, int capacity, boolean areaTools) {
            this(health, maxHealth, energy, heat, wear, alive, isolated, thermalLocked, qualified,
                    requestTicks, movementCost, armKey, workCost, capacity, areaTools, false);
        }
        Snapshot(float health, float maxHealth, int energy, int heat, int wear,
                 boolean alive, boolean isolated, boolean thermalLocked, boolean qualified,
                 int requestTicks, int movementCost, String armKey, int workCost, int capacity) {
            this(health, maxHealth, energy, heat, wear, alive, isolated, thermalLocked, qualified,
                    requestTicks, movementCost, armKey, workCost, capacity, false);
        }
        Snapshot(float health, float maxHealth, int energy, int heat, int wear,
                 boolean alive, boolean isolated, boolean thermalLocked, boolean qualified,
                 int requestTicks, int movementCost, String armKey, int workCost) {
            this(health, maxHealth, energy, heat, wear, alive, isolated, thermalLocked, qualified,
                    requestTicks, movementCost, armKey, workCost, BestMechEntity.CAPACITY);
        }
        Snapshot(float health, float maxHealth, int energy, int heat, int wear,
                 boolean alive, boolean isolated, boolean thermalLocked, boolean qualified,
                 int requestTicks, int movementCost) {
            this(health, maxHealth, energy, heat, wear, alive, isolated, thermalLocked, qualified,
                    requestTicks, movementCost, BestMechArms.DRILL, 32000);
        }
        Snapshot(float health, float maxHealth, int energy, int heat, int wear,
                 boolean alive, boolean isolated, boolean thermalLocked, boolean qualified, int requestTicks) {
            this(health, maxHealth, energy, heat, wear, alive, isolated, thermalLocked, qualified, requestTicks, 400);
        }
    }

    @SubscribeEvent
    public static void hideVehicleHearts(net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre event) {
        var player = Minecraft.getInstance().player;
        if (player != null && (player.getVehicle() instanceof BestMechEntity || player.getVehicle() instanceof IndustrialMech)
                && (event.getName().equals(net.neoforged.neoforge.client.gui.VanillaGuiLayers.VEHICLE_HEALTH)
                || event.getName().equals(net.neoforged.neoforge.client.gui.VanillaGuiLayers.HOTBAR)
                || event.getName().equals(net.neoforged.neoforge.client.gui.VanillaGuiLayers.SELECTED_ITEM_NAME))) {
            event.setCanceled(true);
        }
    }

    private static void render(GuiGraphics graphics) {
        Minecraft mc=Minecraft.getInstance();
        if(mc.options.hideGui || mc.player==null || mc.screen!=null)return;
        if (mc.player.getVehicle() instanceof IndustrialMech light) {
            renderIndustrial(graphics,mc,light);
            return;
        }
        if (!(mc.player.getVehicle() instanceof BestMechEntity mech)) return;
        Snapshot sample = new Snapshot(mech.hullHealth(), mech.getMaxHealth(), mech.energy(), mech.heat(), mech.wear(),
                mech.isAlive(), mech.isolated(), mech.thermalLocked(), mech.operatorQualified(), mech.drillCooldown(), BestMechEntity.actionEnergy(mech.movementCost()), mech.engineeringCapable() ? mech.workArmKey() : "combat", BestMechEntity.actionEnergy(mech.engineeringCapable() ? mech.workCost() : 12000), mech.capacity(), mech.supportsAreaTools(), mech.supportDeployed());
        BestPilotBar.draw(graphics, mech);
        var alert = status(sample);
        if (!alert.key().equals("ready")) drawFit(graphics, label(alert.key()), 9, 71, 130, alert.color());
        if (BestCockpitCamera.aimZoom() > 0.25f && mc.options.getCameraType() != net.minecraft.client.CameraType.THIRD_PERSON_FRONT) renderSniperScope(graphics, mc, mech, BestCockpitCamera.aimZoom());
        else if (mech.handToolsOut() && mc.options.getCameraType().isFirstPerson()) renderToolSight(graphics, mech);
        renderTelemetry(graphics, mc, mech);
        if (mech.railgunCharging()) renderRailgunChargeBar(graphics, mc, mech.railgunChargeSynced());
        else if (mech.shieldChargeSynced() > 0) renderShieldChargeHud(graphics, mc, mech.shieldChargeSynced());
    }

    private static void renderIndustrial(GuiGraphics g, Minecraft mc, IndustrialMech mech) {
        int energy = mech.energy(), capacity = IndustrialMech.CAPACITY;
        boolean creative = mc.player != null && mc.player.isCreative();
        boolean low = energy < IndustrialMech.WORK_COST && !creative;
        int color = low ? 0xffff8477 : 0xff78e5cd;
        int amber = 0xffffc44d;
        int w = g.guiWidth(), h = g.guiHeight(), center = w / 2;

        // Top-left compact Best Engineering telemetry card (unified with BestPilotBar)
        int hudH = 66;
        g.fill(4, 4, 141, 5 + hudH, 0xff365066);
        g.fill(5, 5, 140, 4 + hudH, 0xde0c1824);
        g.fill(5, 5, 140, 21, 0xe8183044);
        g.fill(5, 21, 140, 22, 0xff273d50);
        g.fill(5, 5, 7, 21, color);
        HangarGlyph.ENGINEER.draw(g, 9, 5, false);
        drawFit(g, Component.translatable("rill.name"), 27, 9, 76, 0xffeef9fa);
        String badge = Component.translatable(low ? "rill.low" : mech.smeltProgress() > 0 ? "rill.furnace" : "rill.ready").getString();
        g.drawString(mc.font, badge, 136 - mc.font.width(badge), 9, low ? 0xffff8477 : mech.smeltProgress() > 0 ? amber : color, false);
        BestPilotBar.gauge(g, 11, 24, 56, Component.translatable("rill.hull").getString(), mech.getHealth() / mech.getMaxHealth(), mech.getHealth() < mech.getMaxHealth() * 0.3f ? 0xffff8477 : color);
        BestPilotBar.gauge(g, 78, 24, 56, Component.translatable("rill.power").getString(), (double) energy / capacity, low ? 0xffff8477 : energy < capacity / 8 ? amber : color);
        g.drawString(mc.font, "Y " + mech.getBlockY(), 11, 44, 0xffb3c9d8, false);
        drawFit(g, Component.translatable("rill.cargo", mech.cargoUsed()), 75, 44, 60,
                mech.cargoUsed() >= IndustrialMech.HOLD_SIZE - 2 ? amber : color);
        if (mech.mode() == IndustrialMech.MODE_MINE && mech.placeBlockMode()) {
            var stack = mech.buildStack();
            drawFit(g, stack.isEmpty() ? Component.translatable("rill.empty") : Component.translatable("rill.stack", stack.getHoverName(), stack.getCount()), 11, 56, 123, amber);
        } else if (mech.mode() == IndustrialMech.MODE_SCAN && mech.cooldownSynced() > 0) {
            drawFit(g, Component.translatable("rill.cooldown", (mech.cooldownSynced() + 19) / 20), 11, 56, 123, amber);
        } else {
            drawFit(g, Component.translatable("rill.area", mech.spanSynced(), mech.spanSynced()), 11, 56, 58, color);
            drawFit(g, Component.translatable("rill.chain", Component.translatable(mech.chainSynced() ? "rill.on" : "rill.off")), 75, 56, 60, color);
        }

        // Bottom-center 3-slot compact mode bar matching BestPilotBar industrial aesthetic
        int barW = 64, barH = 22, barX = center - barW / 2, barY = h - 22;
        g.fill(barX - 1, barY, barX + barW + 1, barY + barH, 0x6602060c);
        g.fill(barX, barY, barX + barW, barY + barH, 0xff365066);
        g.fill(barX + 1, barY + 1, barX + barW - 1, barY + barH - 1, 0xde0c1824);
        g.fill(barX, barY + 4, barX + 2, barY + barH - 4, color);
        g.fill(barX + barW - 2, barY + 4, barX + barW, barY + barH - 4, color);

        int armType = mech.armTypeSynced();
        HangarGlyph mineGlyph = switch (armType) {
            case IndustrialMech.ARM_PHASE, IndustrialMech.ARM_HEAVY_PHASE -> HangarGlyph.DRILL;
            case IndustrialMech.ARM_EXCAVATOR -> HangarGlyph.SCOOP;
            default -> HangarGlyph.HEAVY_DRILL;
        };
        HangarGlyph[] glyphs = {mineGlyph, HangarGlyph.SCAN, HangarGlyph.BLADE};
        int active = mech.mode();
        for (int i = 0; i < 3; i++) {
            int sx = barX + 2 + i * 20, sy = barY + 1;
            if (i > 0) g.fill(sx, sy + 1, sx + 1, sy + 19, 0x99253a4d);
            g.fill(sx + 1, sy + 1, sx + 19, sy + 19, 0x6608111a);
            if (i == active) {
                int selX = sx - 1, selY = barY - 1;
                g.fill(selX, selY, selX + 22, selY + 24, color);
                g.fill(selX + 1, selY + 1, selX + 21, selY + 23, 0xff1c364b);
                g.fill(selX + 2, selY + 2, selX + 20, selY + 22, 0xee132738);
                g.fill(selX + 5, selY - 1, selX + 17, selY, color);
            }
            glyphs[i].draw(g, sx + 2, sy + 2, false);
            if (i == active && mech.cooldownSynced() > 0) g.fill(sx + 2, sy + 17, sx + 18, sy + 19, amber);
            g.pose().pushPose();
            g.pose().translate(sx + 2.5f, sy + 2.0f, 0);
            g.pose().scale(0.65f, 0.65f, 1.0f);
            g.drawString(mc.font, String.valueOf(i + 1), 0, 0, i == active ? color : 0xb0a6bdce, true);
            g.pose().popPose();
        }

        // Auto-fading mode caption (only visible briefly after switching modes)
        if (lightCaptionTicks > 0) {
            String title = Component.translatable(switch (active) {
                case IndustrialMech.MODE_SCAN -> "rill.scan_hint";
                case IndustrialMech.MODE_DEFEND -> "rill.guard_hint";
                default -> mech.hasPhaseHarvester() ? "rill.phase_hint" : "rill.mine_hint";
            }, Component.translatable(mech.placeBlockMode() ? "rill.blocks" : "rill.torches")).getString();
            float fade = Math.min(1f, lightCaptionTicks / 12f);
            int alpha = Math.max(8, (int) (fade * 255));
            int half = Math.min(w / 2 - 8, mc.font.width(title) / 2 + 7);
            int labelY = creative ? h - 38 : h - 59;
            g.fill(center - half - 1, labelY - 1, center + half + 1, labelY + 13, ((int) (fade * 0x77) << 24) | 0x2a4356);
            g.fill(center - half, labelY, center + half, labelY + 12, ((int) (fade * 0xde) << 24) | 0x0c1824);
            drawFit(g, Component.literal(title), center - half + 7, labelY + 2, half * 2 - 12, (alpha << 24) | 0xeef9fa);
        }
    }

    /** Futuristic dual-rail converging electromagnetic accelerator HUD (replaces the old pixel circle). */
    private static void renderRailgunChargeBar(GuiGraphics g, Minecraft mc, int raw) {
        boolean over = raw > 100;
        float progress = Math.clamp((over ? raw - 100 : raw) / 100f, 0f, 1f);
        float time = (mc.level != null ? mc.level.getGameTime() : 0) + mc.getTimer().getGameTimeDeltaPartialTick(true);
        int cx = g.guiWidth() / 2, cy = g.guiHeight() / 2;

        // Palette: cryo-cyan -> ice-white (standard); molten-amber -> crimson -> gold-white (overcharge)
        int accent = over ? 0xffff6a22 : 0xff4ee6ff;
        int deep = over ? 0xff7a1d0b : 0xff0d3c52;
        int hot = over ? 0xfffff0b8 : 0xffe8feff;
        int glow = over ? 0x55ff4d1a : 0x4442e0ff;
        int frame = over ? 0xcc9e3e1c : 0xcc2c6c88;
        int bg = 0xd8050d17;
        float nearFull = Math.clamp((progress - 0.72f) / 0.28f, 0f, 1f);
        int pulseAlpha = (int) (Math.clamp(0.45f + 0.55f * Math.sin(time * (over ? 1.1f : 0.75f)), 0f, 1f) * 255);
        int pulseColor = (pulseAlpha << 24) | (hot & 0x00ffffff);

        // 1. Converging left/right electromagnetic lock-on rail brackets around the crosshair.
        int span = Math.round(42 - progress * (over ? 24 : 21));
        int bH = over ? 14 : 11;
        for (int side : new int[]{-1, 1}) {
            int bx = cx + side * span;
            // Outer energy bloom line when nearing peak capacitor charge
            if (nearFull > 0.05f) {
                int ga = (int) (nearFull * 130) << 24;
                g.fill(bx - 1, cy - bH - 1, bx + 2, cy + bH + 2, ga | (accent & 0x00ffffff));
            }
            // Main vertical rail bar + inward top/bottom angled lips
            g.fill(bx, cy - bH, bx + 1, cy + bH + 1, progress > 0.9f ? pulseColor : accent);
            int lip = side < 0 ? 1 : -1;
            g.fill(Math.min(bx, bx + lip * 6), cy - bH, Math.max(bx, bx + lip * 6) + 1, cy - bH + 1, accent);
            g.fill(Math.min(bx, bx + lip * 6), cy + bH, Math.max(bx, bx + lip * 6) + 1, cy + bH + 1, accent);
            // Secondary converging chevron tick
            int cx2 = bx + lip * 3;
            g.fill(cx2, cy - 4, cx2 + 1, cy - 1, deep | 0xff000000);
            g.fill(cx2, cy + 2, cx2 + 1, cy + 5, deep | 0xff000000);
            g.fill(bx - lip * 3, cy, bx - lip * 1, cy + 1, hot);
        }
        // Subtle vertical alignment ticks above/below center
        g.fill(cx, cy - 9, cx + 1, cy - 5, (0x99 << 24) | (accent & 0x00ffffff));
        g.fill(cx, cy + 6, cx + 1, cy + 10, (0x99 << 24) | (accent & 0x00ffffff));

        // 2. Main segmented plasma capacitor bar centered below the crosshair.
        int segs = over ? 24 : 20;
        int segW = 5, gap = 1;
        int innerW = segs * (segW + gap) - gap;
        int barX = cx - innerW / 2;
        int barY = cy + 22;
        int barH = 5;

        // Soft outer halo when charging high
        if (nearFull > 0.05f) {
            int ha = (int) (nearFull * 110) << 24;
            g.fill(barX - 4, barY - 3, barX + innerW + 4, barY + barH + 5, ha | (accent & 0x00ffffff));
        }
        // Housing plate + corner L-brackets
        g.fill(barX - 3, barY - 2, barX + innerW + 3, barY + barH + 4, bg);
        g.fill(barX - 3, barY - 2, barX + innerW + 3, barY - 1, frame);
        g.fill(barX - 3, barY + barH + 3, barX + innerW + 3, barY + barH + 4, frame);
        // Bright corner ticks
        g.fill(barX - 3, barY - 2, barX + 5, barY - 1, accent);
        g.fill(barX + innerW - 5, barY - 2, barX + innerW + 3, barY - 1, accent);
        g.fill(barX - 3, barY - 2, barX - 2, barY + barH + 4, accent);
        g.fill(barX + innerW + 2, barY - 2, barX + innerW + 3, barY + barH + 4, accent);

        // Segmented cells with glowing leading head
        float exactLit = progress * segs;
        int fullLit = (int) exactLit;
        for (int i = 0; i < segs; i++) {
            int sx = barX + i * (segW + gap);
            float frac = (float) i / Math.max(1, segs - 1);
            if (i < fullLit) {
                int cellColor;
                if (i >= fullLit - 2) {
                    cellColor = hot;
                } else if (over) {
                    cellColor = frac > 0.7f ? 0xffff3814 : frac > 0.35f ? 0xffff6a22 : 0xffff9e38;
                } else {
                    cellColor = frac > 0.7f ? 0xff9cf5ff : accent;
                }
                g.fill(sx, barY, sx + segW, barY + barH, cellColor);
                g.fill(sx, barY, sx + segW, barY + 1, 0x66ffffff);
            } else if (i == fullLit && progress > 0f) {
                int pw = Math.max(1, Math.round((exactLit - fullLit) * segW));
                g.fill(sx, barY, sx + segW, barY + barH, deep);
                g.fill(sx, barY, sx + pw, barY + barH, hot);
            } else {
                g.fill(sx, barY, sx + segW, barY + barH, deep);
            }
        }
        // Continuous smooth sub-pixel hairline directly under the segments + 25/50/75% notches
        int smoothW = Math.round(progress * innerW);
        g.fill(barX, barY + barH + 1, barX + innerW, barY + barH + 2, 0x88142636);
        if (smoothW > 0) g.fill(barX, barY + barH + 1, barX + smoothW, barY + barH + 2, glow | 0xff000000);
        for (int q = 1; q <= 3; q++) {
            int qx = barX + innerW * q / 4;
            g.fill(qx, barY - 3, qx + 1, barY - 2, progress >= q * 0.25f ? hot : frame);
        }

        // 3. Compact futuristic telemetry readout above/below bar (scaled for crisp sci-fi look).
        String tag = over ? "OVER // 过载攻城" : "RAIL // 常规穿透";
        String pct = String.format(java.util.Locale.ROOT, "%03d%%", Math.round(progress * 100));
        g.pose().pushPose();
        g.pose().scale(0.75f, 0.75f, 1f);
        int tx = Math.round((barX - 2) / 0.75f);
        int ty = Math.round((barY + barH + 6) / 0.75f);
        int rx = Math.round((barX + innerW + 2) / 0.75f) - mc.font.width(pct);
        g.drawString(mc.font, tag, tx, ty, progress > 0.9f ? pulseColor : accent, true);
        g.drawString(mc.font, pct, rx, ty, progress > 0.85f ? hot : TEXT, true);
        g.pose().popPose();
    }

    /** High-tech text-free Aegis kinetic capacitor & converging wing-bracket HUD around the crosshair. */
    private static void renderShieldChargeHud(GuiGraphics g, Minecraft mc, int raw) {
        boolean rushing = raw > 100;
        float progress = Math.clamp((rushing ? raw - 100 : raw) / 100f, 0f, 1f);
        float time = (mc.level != null ? mc.level.getGameTime() : 0) + mc.getTimer().getGameTimeDeltaPartialTick(true);
        int cx = g.guiWidth() / 2, cy = g.guiHeight() / 2;

        boolean primed = rushing || progress >= 0.35f;
        int accent = rushing ? 0xff7ef4ff : primed ? 0xff46e4ff : 0xff2b93c4;
        int hot = rushing ? 0xfff0feff : 0xffd2fbff;
        int deep = 0xff0b2c3f;
        int frame = primed ? 0xcc2c7899 : 0xaa1d4d66;
        int bg = 0xd4040c16;
        float pulse = 0.55f + 0.45f * (float) Math.sin(time * (rushing ? 1.15f : 0.7f));
        int pulseHot = (Math.clamp(Math.round((0.55f + 0.45f * pulse) * 255), 0, 255) << 24) | (hot & 0x00ffffff);

        // 1. Converging left/right stepped Aegis wing-brackets around the crosshair.
        int span = rushing ? 20 + Math.round(pulse * 2f) : Math.round(38 - progress * 17f);
        int bH = rushing ? 13 : 11;
        for (int side : new int[]{-1, 1}) {
            int bx = cx + side * span;
            int in = -side;
            // Soft outer kinetic bloom when primed or rushing
            if (primed) {
                int ga = Math.round((rushing ? 0.45f : (progress - 0.35f) * 0.55f) * 255) << 24;
                g.fill(bx - 1, cy - bH - 1, bx + 2, cy + bH + 2, ga | (accent & 0x00ffffff));
            }
            // Main armored vertical spine + stepped outer fin
            g.fill(bx, cy - bH, bx + 1, cy + bH + 1, rushing || progress > 0.9f ? pulseHot : accent);
            g.fill(bx - in * 2, cy - (bH - 4), bx - in * 2 + 1, cy + (bH - 4) + 1, deep | 0xff000000);
            g.fill(bx - in * 2, cy - (bH - 5), bx - in * 2 + 1, cy + (bH - 5) + 1, primed ? accent : frame);
            // Angled top/bottom shield bevel lips
            for (int k = 1; k <= 5; k++) {
                int lx = bx + in * k;
                int dy = k <= 2 ? 0 : 1;
                g.fill(lx, cy - bH - dy, lx + 1, cy - bH - dy + 1, accent);
                g.fill(lx, cy + bH + dy, lx + 1, cy + bH + dy + 1, accent);
            }
            // Center kinetic thrust chevron pointing inward/forward
            int midCol = rushing ? hot : accent;
            g.fill(bx + in * 3, cy - 2, bx + in * 4, cy + 3, midCol);
            g.fill(bx + in * 4, cy - 1, bx + in * 5, cy + 2, hot);
        }

        // 2. Mirrored center-out segmented kinetic capacitor bar below the crosshair (no text).
        int halfSegs = 10;
        int segW = 4, gap = 1;
        int halfW = halfSegs * (segW + gap);
        int innerW = halfW * 2 + 2;
        int barX = cx - innerW / 2;
        int barY = cy + 20;
        int barH = 4;

        // Outer halo glow when primed/rushing
        if (primed) {
            int ha = Math.round((rushing ? 0.38f : (progress - 0.35f) * 0.45f) * 255) << 24;
            g.fill(barX - 4, barY - 3, barX + innerW + 4, barY + barH + 5, ha | (accent & 0x00ffffff));
        }
        // Armored bezel + sharp corner L-brackets
        g.fill(barX - 3, barY - 2, barX + innerW + 3, barY + barH + 4, bg);
        g.fill(barX - 3, barY - 2, barX + innerW + 3, barY - 1, frame);
        g.fill(barX - 3, barY + barH + 3, barX + innerW + 3, barY + barH + 4, frame);
        g.fill(barX - 3, barY - 2, barX + 5, barY - 1, accent);
        g.fill(barX + innerW - 5, barY - 2, barX + innerW + 3, barY - 1, accent);
        g.fill(barX - 3, barY - 2, barX - 2, barY + barH + 4, accent);
        g.fill(barX + innerW + 2, barY - 2, barX + innerW + 3, barY + barH + 4, accent);
        // Center emitter core diamond
        g.fill(cx - 1, barY - 1, cx + 1, barY + barH + 1, primed ? hot : accent);

        // Mirrored wings filling from center outward
        float exactLit = progress * halfSegs;
        int fullLit = (int) exactLit;
        for (int i = 0; i < halfSegs; i++) {
            int offset = 2 + i * (segW + gap);
            float frac = (float) i / Math.max(1, halfSegs - 1);
            int cellColor;
            if (i < fullLit) {
                cellColor = i >= fullLit - 1 ? hot : rushing ? 0xff98f6ff : frac > 0.65f ? 0xff80efff : accent;
            } else {
                cellColor = deep;
            }
            for (int side : new int[]{-1, 1}) {
                int sx = side < 0 ? cx - offset - segW : cx + offset;
                if (i < fullLit) {
                    g.fill(sx, barY, sx + segW, barY + barH, cellColor);
                    g.fill(sx, barY, sx + segW, barY + 1, 0x66ffffff);
                } else if (i == fullLit && progress > 0f) {
                    int pw = Math.max(1, Math.round((exactLit - fullLit) * segW));
                    g.fill(sx, barY, sx + segW, barY + barH, deep);
                    int px0 = side < 0 ? sx + segW - pw : sx;
                    g.fill(px0, barY, px0 + pw, barY + barH, hot);
                } else {
                    g.fill(sx, barY, sx + segW, barY + barH, deep);
                }
            }
        }
        // Continuous smooth mirrored hairline directly under segments + 35% ready-threshold ticks
        int smoothHalf = Math.round(progress * halfW);
        g.fill(barX, barY + barH + 1, barX + innerW, barY + barH + 2, 0x88102232);
        if (smoothHalf > 0) g.fill(cx - smoothHalf, barY + barH + 1, cx + smoothHalf, barY + barH + 2, accent);
        int threshDx = Math.round(0.35f * halfW);
        int tickCol = primed ? hot : frame;
        g.fill(cx - threshDx, barY - 3, cx - threshDx + 1, barY - 1, tickCol);
        g.fill(cx + threshDx, barY - 3, cx + threshDx + 1, barY - 1, tickCol);
    }

    private static void renderTelemetry(GuiGraphics g, Minecraft mc, BestMechEntity m) {
        int x=g.guiWidth()/2, y=g.guiHeight()/2;
        if (m.thermalLocked()) g.drawString(mc.font,"冷却至 400 后恢复",9,82,0xffff935e);
        if (m.railgunCharging()) return;
        String activeKey = m.railgunOut() ? cn.starfall.blueprint.BestMechCombatSystems.RAILGUN : m.visualWeaponKey();
        if (m.shieldSelected()) return;
        boolean alt = m.isWeaponAltMode(activeKey);
        int cost = m.repairBeamOut() ? 1500 : m.railgunOut() ? (alt ? 6000 : 2500) : 0;
        if (m.weaponOut() && !m.railgunOut()) {
            boolean laser = activeKey.equals(cn.starfall.blueprint.BestMechCombatSystems.LASER);
            boolean upgraded = m.hasUpgrade(cn.starfall.blueprint.BestMechProgression.TIANPU);
            cost = upgraded ? (laser && alt ? 200 : 500) : laser ? (alt ? 2400 : 10000) : activeKey.equals(cn.starfall.blueprint.BestMechCombatSystems.MELEE) ? 1500 : 2000;
        }
        if (!mc.player.isCreative() && m.energy()<cost) g.drawCenteredString(mc.font,"缺少 "+(cost-m.energy())+" FE",x,y+32,0xffff955b);
        if (m.repairBeamOut()) {
            g.fill(x-6,y-1,x+7,y+2,0xff6dffc0); g.fill(x-1,y-6,x+2,y+7,0xff6dffc0);
            g.drawCenteredString(mc.font,"钢材 ×"+m.syncedAmmo(),x,y+15,0xff92fbd4);
            var inspected = m.repairBeaming() && mc.level.getEntity(m.repairTarget()) instanceof net.minecraft.world.entity.LivingEntity active
                    ? active : cn.starfall.blueprint.BestMechSupport.inspectRepairTarget(m,mc.player);
            if (inspected != null) {
                int left=g.guiWidth()-118;
                float[] values=inspected instanceof BestMechEntity target
                        ? new float[]{target.hullHealth()/target.getMaxHealth(),target.wear()/(float)BestMechEntity.MAX_WEAR,
                            target.heat()/(float)BestMechEntity.MAX_HEAT,target.energy()/(float)target.capacity()}
                        : new float[]{inspected.getHealth()/inspected.getMaxHealth()};
                int statusY=24+values.length*12;
                g.fill(left-4,7,left+112,statusY+13,0xc00b2029);
                drawFit(g,inspected.getName(),left,11,108,0xff80ffdb);
                boolean needs=cn.starfall.blueprint.BestMechSupport.needsService(inspected);
                g.drawString(mc.font,!needs?"状态完好":m.repairBeaming()?"正在维修":"按住左键维修",left,statusY,0xff80ffdb);
                String[] labels={values.length==1?"生命":"结构","磨损","热量","能量"};
                for (int i=0;i<values.length;i++) {
                    int row=24+i*12, color=i==0?0xff60ffc1:i==3?0xff74cfff:0xffffaf58;
                    g.drawString(mc.font,labels[i],left,row,color);
                    g.fill(left+24,row+2,left+76,row+6,0xff314957);
                    g.fill(left+24,row+2,left+24+Math.round(52*values[i]),row+6,color);
                    g.drawString(mc.font,Math.round(values[i]*100)+"%",left+80,row,color);
                }
            }
        } else if (m.weaponOut() && m.visualWeaponKey().equals(cn.starfall.blueprint.BestMechCombatSystems.EXPLOSIVE)) {
            int ammo=m.syncedAmmo(), spent=m.firedTubes();
            for (int i=0;i<6;i++) {
                int a=x-11+8*(i%3), b=y+14+6*(i/3);
                boolean loaded=mc.player.isCreative() || ammo<0 || ammo>i-Integer.bitCount(spent & ((1<<i)-1));
                g.fill(a-1,b-1,a+7,b+5,0xc0121c29);
                g.fill(a,b,a+6,b+4,(spent&(1<<i))!=0?0xff465865:loaded?0xff68f5dc:0xffec694a);
            }
            drawModeBadge(g, mc, x, y + 29, alt ? "六联" : "单发", alt ? WARNING : 0xff7ae8d8);
        } else if (m.weaponOut()) {
            String badge = switch (activeKey) {
                case cn.starfall.blueprint.BestMechCombatSystems.MACHINE_GUN -> alt ? "速射" : "连射";
                case cn.starfall.blueprint.BestMechCombatSystems.LASER -> alt ? "光束" : "脉冲";
                case cn.starfall.blueprint.BestMechCombatSystems.RAILGUN -> alt ? "过载" : "常规";
                default -> "";
            };
            if (!badge.isEmpty()) {
                int col = activeKey.equals(cn.starfall.blueprint.BestMechCombatSystems.RAILGUN)
                        ? (alt ? 0xffff7a38 : 0xff5ce6ff)
                        : (alt ? WARNING : 0xff8ad8f0);
                drawModeBadge(g, mc, x, y + 16, badge, col);
            }
        }
    }

    private static void drawModeBadge(GuiGraphics g, Minecraft mc, int cx, int y, String text, int color) {
        g.pose().pushPose();
        g.pose().scale(0.75f, 0.75f, 1f);
        int w = mc.font.width(text);
        int sx = Math.round(cx / 0.75f) - w / 2;
        int sy = Math.round(y / 0.75f);
        g.fill(sx - 3, sy - 1, sx + w + 3, sy + mc.font.lineHeight, 0x9906111c);
        g.drawString(mc.font, text, sx, sy, color, false);
        g.pose().popPose();
    }

    private static void renderSniperScope(GuiGraphics g, Minecraft mc, BestMechEntity mech, float zoom) {
        int w = g.guiWidth(), h = g.guiHeight(), cx = w / 2, cy = h / 2;
        int rangedId = BestPilotBar.activeRangedId(mech);
        boolean heavyOptic = rangedId == 15 || rangedId == 18;
        boolean railOver = rangedId == 18 && mech.isWeaponAltMode(cn.starfall.blueprint.BestMechCombatSystems.RAILGUN);
        int alpha = (int) (Math.clamp((zoom - 0.25f) / 0.75f, 0f, 1f) * (heavyOptic ? 210 : 165));
        int edge = (alpha << 24) | 0x050c14;
        int accentRgb = railOver ? 0xff7a38 : rangedId == 18 ? 0x5ce6ff : 0x79f2dc;
        int cyan = (alpha << 24) | accentRgb;
        int dim  = ((alpha * 2 / 3) << 24) | 0x456e80;
        int r = Math.min(w, h) * 3 / 8;
        // Side framing bars only for high-power optics (sniper & railgun); other ranged weapons keep an open tactical FOV.
        if (heavyOptic) {
            g.fill(0, 0, Math.max(0, cx - r - 24), h, edge);
            g.fill(Math.min(w, cx + r + 24), 0, w, h, edge);
        }
        // Precision crosshair lines with open center gap
        g.fill(cx - r, cy, cx - 8, cy + 1, dim);
        g.fill(cx + 9, cy, cx + r, cy + 1, dim);
        g.fill(cx, cy - r + 14, cx + 1, cy - 8, dim);
        g.fill(cx, cy + 9, cx + 1, cy + r - 14, dim);
        // Fine range ticks
        for (int t : new int[]{18, 36, 54}) {
            g.fill(cx - t, cy - 2, cx - t + 1, cy + 3, cyan);
            g.fill(cx + t, cy - 2, cx + t + 1, cy + 3, cyan);
            g.fill(cx - 2, cy + t, cx + 3, cy + t + 1, dim);
        }
        // Corner reticle brackets
        int b = 26;
        g.fill(cx - b, cy - b, cx - b + 8, cy - b + 1, cyan); g.fill(cx - b, cy - b, cx - b + 1, cy - b + 8, cyan);
        g.fill(cx + b - 8, cy - b, cx + b, cy - b + 1, cyan); g.fill(cx + b - 1, cy - b, cx + b, cy - b + 8, cyan);
        g.fill(cx - b, cy + b - 1, cx - b + 8, cy + b, cyan); g.fill(cx - b, cy + b - 8, cx - b + 1, cy + b, cyan);
        g.fill(cx + b - 8, cy + b - 1, cx + b, cy + b, cyan); g.fill(cx + b - 1, cy + b - 8, cx + b, cy + b, cyan);
        // Center dot
        g.fill(cx, cy, cx + 1, cy + 1, 0xffffc17b);
        // Rangefinder readout
        if (mc.player != null && mc.level != null) {
            double maxRange = rangedId == 18 ? 160.0 : rangedId == 15 ? 128.0 : 96.0;
            var eye = mc.player.getEyePosition();
            var end = eye.add(mc.player.getLookAngle().scale(maxRange));
            var hit = mc.level.clip(new net.minecraft.world.level.ClipContext(eye, end,
                    net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, mc.player));
            double dist = hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS ? maxRange : eye.distanceTo(hit.getLocation());
            String rangeTxt = String.format(java.util.Locale.ROOT, "%.1fm", dist);
            g.drawString(mc.font, rangeTxt, cx + b + 6, cy - 4, cyan, false);
            String state = mech.weaponCooldownSynced() > 0 ? "装填中" : "瞄准就绪";
            g.drawString(mc.font, state, cx - b - 6 - mc.font.width(state), cy - 4,
                    mech.weaponCooldownSynced() > 0 ? WARNING : NORMAL, false);
        }
    }

    private static void renderToolSight(GuiGraphics g, BestMechEntity mech) {
        int x = g.guiWidth() / 2, y = g.guiHeight() / 2;
        if (mech.armOut()) {
            int spread = 8;
            int tint = mech.drillCooldown() > 0 ? WARNING : NORMAL;
            for (int side : new int[]{-1, 1}) {
                int dx = x + side * spread;
                g.fill(dx, y + 5, dx + 1, y + 7, tint);
                g.fill(dx - (side > 0 ? 3 : 0), y + 5, dx + (side < 0 ? 4 : 1), y + 6, tint);
            }
        }
        if (mech.shieldSelected()) return;
        String weapon = mech.visualWeaponKey();
        int tint = mech.weaponCooldownSynced() > 0 ? WARNING : 0xff9edaff;
        int span = switch (weapon) {
            case cn.starfall.blueprint.BestMechCombatSystems.SNIPER -> 7;
            case cn.starfall.blueprint.BestMechCombatSystems.EXPLOSIVE -> 15;
            case cn.starfall.blueprint.BestMechCombatSystems.MELEE -> 9;
            default -> 11;
        };
        if (weapon.isEmpty()) return;
        for (int side : new int[]{-1, 1}) {
            int dx = x + side * span;
            g.fill(dx, y - 4, dx + 1, y - 1, tint);
            if (weapon.equals(cn.starfall.blueprint.BestMechCombatSystems.LASER)) g.fill(dx, y + 1, dx + 1, y + 4, tint);
            else g.fill(dx - (side > 0 ? 3 : 0), y - 4, dx + (side < 0 ? 4 : 1), y - 3, tint);
        }
    }

    /** Compact readout. The same readout is used in both cameras and in the HUD fixture. */
    static void renderPanel(GuiGraphics graphics, int x, int y, Snapshot sample) {
        var font = Minecraft.getInstance().font;
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.pose().scale(.8f, .8f, 1);
        graphics.fill(-5, -2, -4, 6, NORMAL);
        graphics.fill(-5, -2, 3, -1, NORMAL);
        graphics.fill(5, -2, 8, -1, WARNING);
        var hull = label("health").append(" " + percent(sample.health(), sample.maxHealth()));
        var power = label("energy").append(" " + percent(sample.energy(), sample.capacity()));
        graphics.drawString(font, hull, 0, 0, sample.health() <= sample.maxHealth() * .25f ? DANGER : TEXT, true);
        graphics.drawString(font, power, font.width(hull) + 8, 0, sample.energy() < sample.capacity() / 10 ? WARNING : TEXT, true);
        var alert = status(sample);
        if (!alert.key().equals("ready")) {
            graphics.drawString(font, label(alert.key()), 0, font.lineHeight + 2, alert.color(), true);
        }
        graphics.pose().popPose();
    }

    private static String percent(double current, double maximum) {
        return (maximum > 0 ? (int) Math.round(100 * Math.clamp(current / maximum, 0, 1)) : 0) + "%";
    }

    /** Shows the current bindings, including keys changed in the controls settings. */
    private static final class ControlsScreen extends net.minecraft.client.gui.screens.Screen {
        private final net.minecraft.client.gui.screens.Screen parent;
        private ControlsScreen(net.minecraft.client.gui.screens.Screen parent) {
            super(Component.translatableWithFallback("ui.starfall_blueprint.mech_controls_title", "机甲操作 / Mech controls"));
            this.parent = parent;
        }

        @Override public boolean isPauseScreen() { return false; }

        @Override public void onClose() {
            if (minecraft != null) minecraft.setScreen(parent);
        }

        @Override public void tick() {
            if (minecraft == null || minecraft.player == null || !minecraft.player.isAlive()) super.onClose();
        }

        @Override protected void init() {
            addRenderableWidget(new HangarIcon(width/2-33, (height-234)/2+208,66,HangarGlyph.BACK,
                    Component.translatable("gui.back"), b -> onClose()));
        }

        @Override public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            super.renderBackground(graphics,mouseX,mouseY,partialTick);
            int x = Math.max(4, (width - 260) / 2), y = (height - 234) / 2;
            int panelWidth = Math.min(260, width - 8);
            BestHangarTerminal.frame(graphics,font,x,y,panelWidth,234,"CTRL");
            HangarGlyph.GUIDE.draw(graphics,x+7,y+2,false);
            drawFit(graphics, title, x + 28, y + 6, panelWidth - 85, TEXT);
            KeyMapping[] keys = {CYCLE, FLIGHT, DESCEND, LOADOUT, FIRE_MODE, GUIDANCE, PAYLOAD, LINGCHUAN_SUPPORT};
            for (int i = 0; i < keys.length; i++) {
                KeyMapping key = keys[i];
                if ((i & 1) == 0) graphics.fill(x+4,y+20+i*14,x+panelWidth-4,y+33+i*14,BestHangarTerminal.PANEL);
                drawFit(graphics,key.getTranslatedKeyMessage(),x+9,y+23+i*14,64,BestHangarTerminal.CYAN);
                drawFit(graphics,Component.translatable(key.getName()),x+79,y+23+i*14,panelWidth-87,TEXT);
            }
            int guideY = y + 140;
            StarfallUi.divider(graphics, x + 8, guideY - 4, panelWidth - 16);
            drawFit(graphics, Component.literal("鼠标左键：主攻击 / 蓄力 / 挖掘 / 执行当前快捷槽"), x + 9, guideY + 2, panelWidth - 18, TEXT);
            drawFit(graphics, Component.literal("鼠标右键：远程瞄准 / 机械手抓取 / 近战横扫 / 能量盾蓄力冲锋"), x + 9, guideY + 16, panelWidth - 18, TEXT);
            drawFit(graphics, Component.literal("滚轮或数字键选槽 · 双击跳跃飞行 · 背包键打开终端"), x + 9, guideY + 32, panelWidth - 18, MUTED);
        }
    }

    private record PanelStatus(String key, int color) {}

    /** System readiness only; no claim of movement, a valid work target, or a successful request. */
    private static PanelStatus status(Snapshot sample) {
        if(!sample.alive() || sample.health() <= 0) return new PanelStatus("destroyed", DANGER);
        if(sample.isolated()) return new PanelStatus("isolated", ISOLATED);
        if(sample.thermalLocked() || sample.heat() >= BestMechEntity.MAX_HEAT) return new PanelStatus("thermal_locked", DANGER);
        if(sample.wear() >= BestMechEntity.MAX_WEAR) return new PanelStatus("worn_out", WORN);
        if(!sample.qualified()) return new PanelStatus("unqualified", ISOLATED);
        if(sample.energy() < sample.movementCost()) return new PanelStatus("no_power", DANGER);
        if(sample.armKey().isEmpty()) return new PanelStatus("no_arm", WARNING);
        if(BestMechArms.areaWork(sample.armKey()) && !sample.areaTools()) return new PanelStatus("incompatible_arm", WARNING);
        if(sample.energy() < sample.workCost()) return new PanelStatus("work_power", WARNING);
        if(sample.heat() >= 800) return new PanelStatus("hot", WARNING);
        if(sample.energy() < sample.capacity() / 10) return new PanelStatus("low_power", WARNING);
        if(sample.wear() >= 2160) return new PanelStatus("worn", WARNING);
        return new PanelStatus("ready", NORMAL);
    }

    static void drawFit(GuiGraphics graphics, Component text, int x, int y, int width, int color) {
        Minecraft mc = Minecraft.getInstance();
        float scale = Math.min(1.0f, (float) width / Math.max(1, mc.font.width(text)));
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.pose().scale(scale, scale, 1);
        graphics.drawString(mc.font, text, 0, 0, color, false);
        graphics.pose().popPose();
    }

    private static net.minecraft.network.chat.MutableComponent label(String key, Object... args) {
        return Component.translatable(PANEL_KEY + key, args);
    }

}
