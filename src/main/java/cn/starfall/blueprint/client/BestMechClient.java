package cn.starfall.blueprint.client;

import cn.starfall.blueprint.BestMechEntity;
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
            return mc.screen == null && mc.player != null && mc.player.getVehicle() instanceof BestMechEntity;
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
    static final KeyMapping GUIDANCE = new KeyMapping("key.starfall_blueprint.mech_guidance",MECH_PILOT,
            InputConstants.Type.KEYSYM,GLFW.GLFW_KEY_K,"key.categories.starfall_blueprint");
    static final KeyMapping PAYLOAD = new KeyMapping("key.starfall_blueprint.mech_payload",MECH_PILOT,
            InputConstants.Type.KEYSYM,GLFW.GLFW_KEY_R,"key.categories.starfall_blueprint");
    private static int lastSentBits = -1, inputHeartbeat;

    private BestMechClient() {}
    public static void keys(RegisterKeyMappingsEvent event) {
        event.register(GUIDANCE); event.register(PAYLOAD);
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
        if (piloting() && (event.getNewScreen() instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen
                || event.getNewScreen() instanceof net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen)) {
            event.setCanceled(true);
            PacketDistributor.sendToServer(new BestMechNetworking.Action(8));
        }
    }
    @SubscribeEvent public static void interaction(InputEvent.InteractionKeyMappingTriggered event) {
        if (piloting() || (suppressUse && event.isUseItem())) {
            tappedAttack |= event.isAttack();
            tappedUse |= event.isUseItem() && !suppressUse;
            event.setCanceled(true);
            event.setSwingHand(false);
        }
    }
    @SubscribeEvent public static void scroll(InputEvent.MouseScrollingEvent event) {
        if (!piloting() || event.getScrollDeltaY() == 0) return;
        BestPilotBar.select(Math.floorMod(BestPilotBar.slot + (event.getScrollDeltaY() > 0 ? -1 : 1), 9));
        event.setCanceled(true);
    }

    @SubscribeEvent public static void keysBeforeVanilla(ClientTickEvent.Pre event) {
        if (!piloting()) return;
        var options = Minecraft.getInstance().options;
        for (int i = 0; i < 9; i++) while (options.keyHotbarSlots[i].consumeClick()) BestPilotBar.select(i);
        while (options.keyDrop.consumeClick()) {}
        while (options.keySwapOffhand.consumeClick()) {}
    }

    static void help(net.minecraft.client.gui.screens.Screen parent) { Minecraft.getInstance().setScreen(new ControlsScreen(parent)); }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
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
        if (player != null && player.getVehicle() instanceof BestMechEntity
                && (event.getName().equals(net.neoforged.neoforge.client.gui.VanillaGuiLayers.VEHICLE_HEALTH)
                || event.getName().equals(net.neoforged.neoforge.client.gui.VanillaGuiLayers.HOTBAR)
                || event.getName().equals(net.neoforged.neoforge.client.gui.VanillaGuiLayers.SELECTED_ITEM_NAME))) {
            event.setCanceled(true);
        }
    }

    private static void render(GuiGraphics graphics) {
        Minecraft mc=Minecraft.getInstance();
        if(mc.options.hideGui || mc.player==null || !(mc.player.getVehicle() instanceof BestMechEntity mech))return;
        Snapshot sample = new Snapshot(mech.getHealth(), mech.getMaxHealth(), mech.energy(), mech.heat(), mech.wear(),
                mech.isAlive(), mech.isolated(), mech.thermalLocked(), mech.operatorQualified(), mech.drillCooldown(), mech.movementCost(), mech.engineeringCapable() ? mech.workArmKey() : "combat", mech.engineeringCapable() ? mech.workCost() : 12000, mech.capacity(), mech.supportsAreaTools(), mech.supportDeployed());
        if (mc.screen != null) return;
        BestPilotBar.draw(graphics, mech);
        var alert = status(sample);
        if (!alert.key().equals("ready")) drawFit(graphics, label(alert.key()), 9, 71, 130, alert.color());
        if (BestCockpitCamera.aimZoom() > 0.25f) renderSniperScope(graphics, mc, mech, BestCockpitCamera.aimZoom());
        else if (mech.handToolsOut() && mc.options.getCameraType().isFirstPerson()) renderToolSight(graphics, mech);
        renderTelemetry(graphics, mc, mech);
        if (mech.railgunCharging()) renderRailgunChargeBar(graphics, mc, mech.railgunChargeSynced());
    }

    private static void renderRailgunChargeBar(GuiGraphics g, Minecraft mc, int raw) {
        boolean over = raw > 100;
        float progress = Math.clamp((over ? raw - 100 : raw) / 100f, 0f, 1f);
        int cx = g.guiWidth() / 2, cy = g.guiHeight() / 2;
        double radius = over ? 10.5 : 9.5;
        int trackColor = 0x880a1522;
        int fillColor = over ? 0xffff6e30 : 0xff69dfff;
        int coreColor = 0xfffff4cc;
        int segments = 48;
        int litSegments = Math.max(1, Math.round(progress * segments));
        for (int i = 0; i < segments; i++) {
            double angle = -Math.PI / 2.0 + (i * Math.PI * 2.0 / segments);
            int px = cx + (int) Math.round(Math.cos(angle) * radius);
            int py = cy + (int) Math.round(Math.sin(angle) * radius);
            boolean filled = i < litSegments;
            if (filled) {
                int color = i >= litSegments - 2 ? coreColor : fillColor;
                g.fill(px - 1, py - 1, px + 2, py + 2, color);
            } else {
                g.fill(px - 1, py - 1, px + 1, py + 1, trackColor);
            }
        }
        g.drawCenteredString(mc.font, Math.round(progress * 100) + "%", cx, cy + 15, fillColor);
    }

    private static void renderTelemetry(GuiGraphics g, Minecraft mc, BestMechEntity m) {
        int x=g.guiWidth()/2, y=g.guiHeight()/2;
        if (m.thermalLocked()) g.drawString(mc.font,"冷却至 400 后恢复",9,82,0xffff935e);
        if (m.railgunCharging()) return;
        boolean alt = mc.options.keyUse.isDown();
        int cost = m.repairBeamOut() ? 1500 : m.railgunOut() ? (alt ? 6000 : 2500) : 0;
        if (m.weaponOut() && !m.railgunOut()) {
            boolean laser = m.visualWeaponKey().equals(cn.starfall.blueprint.BestMechCombatSystems.LASER);
            boolean upgraded = m.hasUpgrade(cn.starfall.blueprint.BestMechProgression.TIANPU);
            cost = upgraded ? (laser && alt ? 200 : 500) : laser ? (alt ? 2400 : 10000) : m.visualWeaponKey().equals(cn.starfall.blueprint.BestMechCombatSystems.MELEE) ? 1500 : 2000;
        }
        if (!mc.player.isCreative() && m.energy()<cost) g.drawCenteredString(mc.font,"缺少 "+(cost-m.energy())+" FE",x,y+32,0xffff955b);
        if (m.repairBeamOut()) {
            g.fill(x-6,y-1,x+7,y+2,0xff6dffc0); g.fill(x-1,y-6,x+2,y+7,0xff6dffc0);
            g.drawCenteredString(mc.font,"钢材 ×"+m.syncedAmmo(),x,y+15,0xff92fbd4);
            if (m.repairBeaming() && mc.level.getEntity(m.repairTarget()) instanceof BestMechEntity target) {
                int left=g.guiWidth()-118;
                g.fill(left-4,7,left+112,74,0xc00b2029);
                drawFit(g,target.getName(),left,11,108,0xff80ffdb);
                String[] labels={"结构","磨损","热量","能量"};
                float[] values={target.getHealth()/target.getMaxHealth(),target.wear()/(float)BestMechEntity.MAX_WEAR,
                        target.heat()/(float)BestMechEntity.MAX_HEAT,target.energy()/(float)target.capacity()};
                for (int i=0;i<4;i++) {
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
        }
    }

    private static void renderSniperScope(GuiGraphics g, Minecraft mc, BestMechEntity mech, float zoom) {
        int w = g.guiWidth(), h = g.guiHeight(), cx = w / 2, cy = h / 2;
        int alpha = (int) (Math.clamp((zoom - 0.25f) / 0.75f, 0f, 1f) * 210);
        int edge = (alpha << 24) | 0x050c14;
        int cyan = (alpha << 24) | 0x79f2dc;
        int dim  = ((alpha * 2 / 3) << 24) | 0x456e80;
        int r = Math.min(w, h) * 3 / 8;
        // Subtle framing bars at edges (unobtrusive tactical scope)
        g.fill(0, 0, Math.max(0, cx - r - 24), h, edge);
        g.fill(Math.min(w, cx + r + 24), 0, w, h, edge);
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
            var eye = mc.player.getEyePosition();
            var end = eye.add(mc.player.getLookAngle().scale(128.0));
            var hit = mc.level.clip(new net.minecraft.world.level.ClipContext(eye, end,
                    net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, mc.player));
            double dist = hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS ? 128.0 : eye.distanceTo(hit.getLocation());
            String rangeTxt = String.format(java.util.Locale.ROOT, "%.1fm", dist);
            g.drawString(mc.font, rangeTxt, cx + b + 6, cy - 4, cyan, false);
            String state = mech.weaponCooldownSynced() > 0 ? "装填中" : "瞄准就绪";
            g.drawString(mc.font, state, cx - b - 6 - mc.font.width(state), cy - 4,
                    mech.weaponCooldownSynced() > 0 ? WARNING : NORMAL, false);
        }
    }

    private static void renderToolSight(GuiGraphics g, BestMechEntity mech) {
        int x = g.guiWidth() / 2, y = g.guiHeight() / 2;
        if (mech.engineeringCapable() && !mech.workArmKey().isEmpty()) {
            String arm = mech.workArmKey();
            boolean scoop = arm.equals(BestMechArms.EXCAVATOR) || arm.equals(BestMechArms.HEAVY_EXCAVATOR);
            int spread = BestMechArms.areaWork(arm) ? 12 : 8;
            int tint = mech.drillCooldown() > 0 ? WARNING : NORMAL;
            for (int side : new int[]{-1, 1}) {
                int dx = x + side * spread;
                g.fill(dx, y + 5, dx + 1, y + (scoop ? 10 : 7), tint);
                g.fill(dx - (side > 0 ? 3 : 0), y + (scoop ? 9 : 5), dx + (side < 0 ? 4 : 1), y + (scoop ? 10 : 6), tint);
            }
        }
        if (!mech.combatCapable()) return;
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
            addRenderableWidget(new HangarIcon(width/2-33, (height-218)/2+193,66,HangarGlyph.BACK,
                    Component.translatable("gui.back"), b -> onClose()));
        }

        @Override public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            super.renderBackground(graphics,mouseX,mouseY,partialTick);
            int x = Math.max(4, (width - 260) / 2), y = (height - 218) / 2;
            int panelWidth = Math.min(260, width - 8);
            BestHangarTerminal.frame(graphics,font,x,y,panelWidth,218,"CTRL");
            HangarGlyph.GUIDE.draw(graphics,x+7,y+2,false);
            drawFit(graphics, title, x + 28, y + 6, panelWidth - 85, TEXT);
            KeyMapping[] keys = {CYCLE, FLIGHT, DESCEND, LOADOUT, GUIDANCE, PAYLOAD, LINGCHUAN_SUPPORT};
            for (int i = 0; i < keys.length; i++) {
                KeyMapping key = keys[i];
                if ((i & 1) == 0) graphics.fill(x+4,y+20+i*14,x+panelWidth-4,y+33+i*14,BestHangarTerminal.PANEL);
                drawFit(graphics,key.getTranslatedKeyMessage(),x+9,y+23+i*14,64,BestHangarTerminal.CYAN);
                drawFit(graphics,Component.translatable(key.getName()),x+79,y+23+i*14,panelWidth-87,TEXT);
            }
            int guideY = y + 126;
            StarfallUi.divider(graphics, x + 8, guideY - 4, panelWidth - 16);
            drawFit(graphics, Component.literal("鼠标左键：主攻击 / 挖掘 / 执行当前快捷槽"), x + 9, guideY + 2, panelWidth - 18, TEXT);
            drawFit(graphics, Component.literal("鼠标右键：机械手抓取 / 持续激光 / 狙击开镜 / 武器副攻击"), x + 9, guideY + 16, panelWidth - 18, TEXT);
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
