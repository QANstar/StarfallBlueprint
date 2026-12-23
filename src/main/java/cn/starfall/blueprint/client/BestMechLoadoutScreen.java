package cn.starfall.blueprint.client;

import cn.starfall.blueprint.BestMechAssembly;
import cn.starfall.blueprint.BestMechEntity;
import cn.starfall.blueprint.BestMechLoadoutMenu;
import cn.starfall.blueprint.BestMechNetworking;
import cn.starfall.blueprint.BestMechProgression;
import cn.starfall.blueprint.BestPilotLayout;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import static cn.starfall.blueprint.client.BestHangarTerminal.*;
import static cn.starfall.blueprint.client.HangarGlyph.*;

public final class BestMechLoadoutScreen extends AbstractContainerScreen<BestMechLoadoutMenu> {
    private static final String[] SLOTS = {"机身", "动力核心", "行走部件", "无线充电"};
    private static final HangarGlyph[] SOCKETS = {BODY, CORE, LEGS, RADIO};
    private static final int[] ACTION_IDS = {0, 1, 2, 4, 5, 6};
    private static final String[] ACTION_NAMES = {"机械手", "全部工具", "全部武器", "采集模式", "飞行", "终端"};
    private static final String[] GEAR = {"采集器", "", "", "", "近战", "机枪", "狙击", "激光", "爆破", "轨道炮", "维修仪", "护盾"};
    private static final String[] RACK_LABELS = {
            "攻击", "防御", "维修", "医疗",
            "散热", "驱动",
            "相位", "", "", "",
            "近战", "机枪", "狙击", "激光", "爆破", "护盾"
    };
    private static final HangarGlyph[] RACK_GLYPHS = {
            ATTACK_DRONE, DEFENSE_DRONE, MAINTENANCE_DRONE, HEALING_DRONE,
            COOL, DRIVE,
            DRILL, SCOOP, HEAVY_DRILL, HEAVY_SCOOP,
            BLADE, BURST, SCOPE, BEAM, BLAST, SHIELD
    };
    private static final String[] DRONE_NAMES = {"攻击无人机", "防御无人机", "维护无人机", "治疗无人机"};
    private static final String[] DRONE_SHORT = {"攻击", "防御", "维护", "治疗"};
    private float previewYaw = 32f;
    private boolean draggingPreview, packing, lastRackMode, settings;
    private HangarIcon shieldAccess, friendly, terrain, hudStyle, collector;
    private final HangarIcon[] droneToggles = new HangarIcon[4];
    static boolean renderingPreview;
    private int editing = -1;
    private final HangarIcon[] choices = new HangarIcon[BestPilotLayout.EMPTY_ID];
    private final HangarIcon[] slots = new HangarIcon[9];

    public BestMechLoadoutScreen(BestMechLoadoutMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 304;
        imageHeight = 236;
    }
    private HangarIcon button(int x,int y,int w,HangarGlyph icon,String text,Runnable click) {
        return addRenderableWidget(new HangarIcon(leftPos+x,topPos+y,w,icon,Component.literal(text),b -> {
            if (menu.mech()!=null && menu.getCarried().isEmpty()) click.run();
        }));
    }
    private void view(int slot,boolean pack) {
        settings=false;
        editing=slot;
        packing=pack;
        hoveredSlot=null;
        draggingPreview=false;
        rebuildWidgets();
    }
    private boolean modal() { return editing>=0 || packing || settings; }
    @Override protected void init() {
        super.init();
        lastRackMode = menu.rackMode();
        java.util.Arrays.fill(choices, null);
        if (settings) {
            shieldAccess=button(118,32,94,SHIELD,"",()->send(BestMechLoadoutMenu.ACTION_SHIELD_ACCESS));
            friendly=button(216,32,64,TARGET,"友伤",()->send(BestMechLoadoutMenu.ACTION_FRIENDLY));
            terrain=button(216,58,64,BLAST,"地形",()->send(BestMechLoadoutMenu.ACTION_TERRAIN));
            hudStyle=button(216,84,64,GAUGE,BestPilotBar.styleLabel(),()->BestPilotBar.cycleStyle());
            button(216,110,64,GUIDE,"查看",()->BestMechClient.help(this));
            for (int i = 0; i < 4; i++) {
                final int idx = i;
                int bx = (i % 2 == 0) ? 24 : 156;
                int by = 152 + (i / 2) * 21;
                droneToggles[i] = button(bx, by, 124, RACK_GLYPHS[i], DRONE_NAMES[i], () -> send(BestMechLoadoutMenu.ACTION_DRONE_BASE + idx));
                droneToggles[i].setHeight(18);
            }
            collector=button(24,198,124,DRILL,"采集设置",()->send(26));
            button(156,198,124,BACK,"返回终端",()->view(-1,false)).selected=true;
        } else if (editing>=0) {
            for (int i=0;i<9;i++) {
                int id=i;
                slots[i]=button(9+i*32,25,29,EMPTY,"槽位 "+(i+1),() -> editing=id);
                slots[i].setHeight(25);
            }
            for (int i=0;i<GEAR.length;i++) {
                if (i >= 1 && i <= 3) continue;
                int gearId = 9 + i;
                int index = i==0 ? 0 : i-3;
                int row = index / 5, col = index % 5;
                int w = 55, step = 57;
                choices[gearId]=button(9+col*step,146+row*22,w,pilot(gearId),GEAR[i],() -> edit(gearId))
                        .hint(Component.translatable("item.starfall_blueprint."+BestPilotLayout.key(gearId)));
            }
            for (int i=0;i<ACTION_IDS.length;i++) {
                int actionId = ACTION_IDS[i];
                choices[actionId]=button(9+(i%3)*96,68+(i/3)*24,93,pilot(actionId),ACTION_NAMES[i],() -> edit(actionId));
            }
            button(9,209,74,CLEAR,"清空本槽",() -> edit(BestPilotLayout.EMPTY_ID));
            button(87,209,86,RESET,"恢复本槽默认",() -> edit(BestPilotLayout.RESET_ID));
            button(212,209,83,BACK,"返回终端",() -> view(-1,false)).selected=true;
        } else if (packing) {
            button(67,138,80,BACK,"取消",() -> view(-1,false));
            button(157,138,80,PACK,"确认收纳",() -> {
                view(-1,false);
                send(BestMechLoadoutMenu.ACTION_PACK_MECH);
            }).selected=true;
        } else if (menu.rackMode()) {
            button(8,204,118,BACK,"返回终端总览",() -> send(BestMechLoadoutMenu.ACTION_TOGGLE_RACK)).selected=true;
        } else {
            button(104,204,21,SETTINGS,"终端设置",()->{ settings=true; hoveredSlot=null; draggingPreview=false; rebuildWidgets(); })
                    .hint(Component.literal("终端设置 · 挖掘范围、战斗开关、无人机与仪表"));
            var rackBtn = button(7,204,47,CHIP,"扩展槽",() -> send(BestMechLoadoutMenu.ACTION_TOGGLE_RACK));
            rackBtn.hint(Component.literal("统一管理无人机、功能模块、采集器与武器挂载"));
            rackBtn.selected = menu.rackInstalledCount() > 0;
            button(55,204,48,BAR,"快捷栏",() -> view(BestPilotBar.slot,false)).hint(Component.literal("自定义驾驶快捷栏与装备轮盘"));
            button(134,126,51,SERVICE,"维修",() -> send(BestMechLoadoutMenu.ACTION_QUICK_SERVICE))
                    .hint(Component.literal("全员下车，停稳在干燥地面后点击\n按需从玩家背包消耗，每次最多：\n普通钢 ×1：结构 +5，磨损 −200\n水桶 ×1：热量 −400，返还空桶\n只带一种也可单独使用"));
            var pack=button(189,126,51,PACK,"收纳",() -> view(-1,true));
            pack.active=menu.mech()!=null && menu.mech().getPassengers().isEmpty();
            pack.hint(Component.literal(pack.active?"将机甲收纳为物品":"请先离舱再收纳机甲"));
            button(244,126,51,UNLOAD,"卸货",() -> send(BestMechLoadoutMenu.ACTION_TRANSFER_CARGO)).hint(Component.literal("将货舱物品转入背包"));
        }
    }
    @Override protected void containerTick() {
        super.containerTick();
        if (lastRackMode != menu.rackMode()) {
            lastRackMode = menu.rackMode();
            draggingPreview = false;
            rebuildWidgets();
        }
    }
    private void send(int action) {
        if (minecraft.gameMode!=null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId,action);
    }
    private void edit(int id) {
        PacketDistributor.sendToServer(new BestMechNetworking.Action(BestPilotLayout.EDIT+editing*32+id));
    }
    @Override public boolean mouseClicked(double mx,double my,int button) {
        if (modal()) {
            for (var child:children()) if (child.mouseClicked(mx,my,button)) return true;
            return true;
        }
        int x=(int)mx-leftPos, y=(int)my-topPos;
        if (!menu.rackMode() && button==0 && menu.getCarried().isEmpty() && x>=28 && x<104 && y>=32 && y<118) {
            draggingPreview=true;
            return true;
        }
        return super.mouseClicked(mx,my,button);
    }
    @Override public boolean mouseDragged(double mx,double my,int button,double dx,double dy) {
        if (modal()) return true;
        if (draggingPreview) { previewYaw-=(float)dx*1.4f; return true; }
        return super.mouseDragged(mx,my,button,dx,dy);
    }
    @Override public boolean mouseReleased(double mx,double my,int button) {
        if (modal()) return true;
        if (draggingPreview) { draggingPreview=false; return true; }
        return super.mouseReleased(mx,my,button);
    }
    @Override public boolean mouseScrolled(double x,double y,double dx,double dy) {
        if (!modal()) return super.mouseScrolled(x,y,dx,dy);
        if (editing>=0 && dy!=0) editing=Math.floorMod(editing+(dy>0?-1:1),9);
        return true;
    }
    @Override public boolean keyPressed(int key,int scan,int mods) {
        if (!modal()) return super.keyPressed(key,scan,mods);
        if (key==256 || minecraft.options.keyInventory.matches(key,scan)) view(-1,false);
        else {
            if (editing>=0) for (int i=0;i<9;i++) {
                if (minecraft.options.keyHotbarSlots[i].matches(key,scan)) { editing=i; return true; }
            }
            // Allow keyboard navigation without passing inventory shortcuts to hidden slots.
            if (key==258 || key==257 || key==335 || key==32 || key>=262 && key<=265) super.keyPressed(key,scan,mods);
        }
        return true;
    }
    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my) {
        int x=leftPos,y=topPos;
        var mech=menu.mech();
        if (menu.rackMode()) {
            frame(g,font,x,y,imageWidth,imageHeight,"BEST   /   扩展挂载槽");
            StarfallUi.card(g,x+8,y+24,138,56);
            StarfallUi.card(g,x+152,y+24,144,56);
            StarfallUi.card(g,x+8,y+86,138,56);
            StarfallUi.card(g,x+152,y+86,144,56);
            StarfallUi.divider(g,x+8,y+148,288);
            StarfallUi.card(g,x+8,y+155,118,44);
            int rackStart = menu.rackStart();
            for (int i = 0; i < menu.slots.size(); i++) {
                var slot = menu.slots.get(i);
                if (!slot.isActive()) continue;
                int sx = x + slot.x, sy = y + slot.y;
                well(g, sx, sy);
                if (i >= rackStart) {
                    int r = i - rackStart;
                    boolean supported = menu.rackSlotSupported(r);
                    if (!supported) {
                        g.fill(sx, sy, sx + 16, sy + 16, 0x88070d14);
                    } else if (!slot.hasItem()) {
                        RACK_GLYPHS[r].draw(g, sx, sy, true);
                        if (!menu.getCarried().isEmpty() && slot.mayPlace(menu.getCarried())) {
                            g.renderOutline(sx - 1, sy - 1, 18, 18, CYAN);
                        }
                    }
                }
            }
            return;
        }
        frame(g,font,x,y,imageWidth,imageHeight,"BEST   /   终端");
        g.fill(x+128,y+23,x+129,y+229,EDGE);
        StarfallUi.card(g,x+27,y+31,78,88,EDGE,0xff102337);
        for(int i=0;i<7;i++) g.fill(x+29,y+36+i*13,x+103,y+37+i*13,0xff173049);
        for(int i=0;i<6;i++) g.fill(x+33+i*13,y+32,x+34+i*13,y+118,0xff173049);
        StarfallUi.card(g,x+6,y+122,120,24);
        StarfallUi.card(g,x+6,y+150,120,49);
        StarfallUi.divider(g,x+134,y+150,162);
        for (var slot:menu.slots) {
            if (!slot.isActive()) continue;
            int sx=x+slot.x,sy=y+slot.y;
            well(g,sx,sy);
            if (slot.index>=BestMechLoadoutMenu.HARDWARE_SLOTS || mech==null) continue;
            if (!slot.hasItem()) {
                var glyph=slot.index<BestMechLoadoutMenu.SLOT_FIRST_UPGRADE?SOCKETS[slot.index]:upgrade(menu.upgradeIndex(slot.index));
                glyph.draw(g,sx,sy,true);
                if (!menu.getCarried().isEmpty() && slot.mayPlace(menu.getCarried())) g.renderOutline(sx-1,sy-1,18,18,CYAN);
            }
        }
        if (mech==null) return;
        float yaw=mech.getYRot(),body=mech.yBodyRot,head=mech.yHeadRot;
        Quaternionf rot=new Quaternionf().rotateZ((float)Math.PI).rotateY((float)Math.toRadians(previewYaw));
        float scale=BestMechProgression.UNIVERSAL.equals(mech.platformType())?7f:BestMechProgression.COMBAT.equals(mech.platformType())?8f:10f;
        g.enableScissor(x+28,y+32,x+104,y+117);
        renderingPreview=true;
        try {
            mech.setYRot(0); mech.yBodyRot=0; mech.yHeadRot=0;
            InventoryScreen.renderEntityInInventory(g,x+66f,y+110f,scale,new Vector3f(),rot,null,mech);
        } finally {
            renderingPreview=false;
            g.disableScissor();
            mech.setYRot(yaw); mech.yBodyRot=body; mech.yHeadRot=head;
        }
    }
    @Override protected void renderLabels(GuiGraphics g,int mx,int my) {
        var mech=menu.mech();
        BestMechClient.drawFit(g,mech==null?title:mech.getName(),10,6,173,WHITE);
        if (menu.rackMode()) {
            g.drawString(font,"无人机集群  ×8",13,28,CYAN,false);
            g.drawString(font,"功能模块",157,28,CYAN,false);
            g.drawString(font,"采集器挂载",13,90,CYAN,false);
            g.drawString(font,"武装挂载",157,90,CYAN,false);
            for (int r = 0; r < BestMechEntity.RACK_SIZE; r++) {
                boolean supported = menu.rackSlotSupported(r);
                int cx = BestMechLoadoutMenu.RACK_X[r] + 8;
                int ly = BestMechLoadoutMenu.RACK_Y[r] - 12;
                String lbl = RACK_LABELS[r];
                g.drawString(font, lbl, cx - font.width(lbl) / 2, ly, supported ? MUTED : 0xff465a6e, false);
            }
            g.drawString(font,"多模组同步生效",14,160,WHITE,false);
            g.drawString(font,"无人机×8  散热×4",14,172,MUTED,false);
            g.drawString(font,"驱动×2  臂武全接入",14,184,MUTED,false);
            return;
        }
        g.drawString(font,"底盘",8,22,CYAN,false);
        g.drawString(font,"拖动旋转",48,22,MUTED,false);
        g.drawString(font,"升级",10,130,MUTED,false);
        int used=0;
        for (int i=0;i<menu.cargoSlots();i++) if (menu.slots.get(i+BestMechLoadoutMenu.HARDWARE_SLOTS).hasItem()) used++;
        g.drawString(font,"货舱",134,22,CYAN,false);
        String count=used+" / "+menu.cargoSlots();
        g.drawString(font,count,294-font.width(count),22,MUTED,false);
        if (mech==null) return;
        int accent=BestPilotBar.accent(mech);
        BestPilotBar.gauge(g,10,154,52,mech.wrecked()?"损坏":"机体",mech.hullHealth()/mech.getMaxHealth(),accent);
        BestPilotBar.gauge(g,70,154,52,"电量",(double)mech.energy()/mech.capacity(),accent);
        BestPilotBar.gauge(g,10,176,52,"热量",(double)mech.heat()/BestMechEntity.MAX_HEAT,AMBER);
        BestPilotBar.gauge(g,70,176,52,"磨损",(double)mech.wear()/BestMechEntity.MAX_WEAR,AMBER);
    }
    private void submenu(GuiGraphics g,int mx,int my,float partial) {
        var mech=menu.mech();
        int x=leftPos,y=topPos;
        g.fill(0,0,width,height,0x99050c15);
        if (settings) {
            frame(g,font,x+14,y+10,276,216,"BEST   /   终端设置");
            boolean access=mech.getControllingPassenger()==null || mech.getControllingPassenger()==minecraft.player;
            friendly.active=terrain.active=access;
            shieldAccess.active=access && !mech.friendlyFireSynced();
            shieldAccess.setMessage(Component.translatable(!mech.friendlyFireSynced() && mech.allowsOtherShooters() ? "rill.shield_all" : "rill.shield_pilot"));
            shieldAccess.hint(Component.translatable("rill.shield_hint"));
            friendly.selected=mech.friendlyFireSynced();
            terrain.selected=mech.terrainDamageSynced();
            friendly.accent=terrain.accent=AMBER;
            friendly.setMessage(Component.literal(friendly.selected?"已开":"已关"));
            terrain.setMessage(Component.literal(terrain.selected?"已开":"已关"));
            hudStyle.accent=CYAN;
            hudStyle.setMessage(Component.literal(BestPilotBar.styleLabel()));
            var kinds = cn.starfall.blueprint.BestMechDrones.Kind.values();
            for (int i = 0; i < 4; i++) {
                var kind = kinds[i];
                int installed = mech.droneCountOf(kind);
                boolean on = mech.isDroneEnabled(kind);
                droneToggles[i].active = access;
                droneToggles[i].selected = on;
                droneToggles[i].accent = installed > 0 ? CYAN : AMBER;
                droneToggles[i].setMessage(Component.literal(DRONE_SHORT[i] + " · " + (on ? "已开" : "已关")));
                droneToggles[i].hint(Component.literal(DRONE_NAMES[i] + "（当前挂载 " + installed + " 架）· 点击切换启停"));
            }
            g.drawString(font,"友军伤害",x+24,y+32,WHITE,false);
            g.drawString(font,"开启时仅驾驶员穿盾",x+24,y+43,MUTED,false);
            StarfallUi.divider(g,x+24,y+54,256);
            g.drawString(font,"地形破坏",x+24,y+58,WHITE,false);
            g.drawString(font,"允许爆破弹与重型轨道炮破坏方块",x+24,y+69,MUTED,false);
            StarfallUi.divider(g,x+24,y+80,256);
            g.drawString(font,"仪表样式",x+24,y+84,WHITE,false);
            g.drawString(font,"切换驾驶舱左上角仪表显示",x+24,y+95,MUTED,false);
            StarfallUi.divider(g,x+24,y+106,256);
            g.drawString(font,"操作指南",x+24,y+110,WHITE,false);
            g.drawString(font,"查看全部机甲按键与说明",x+24,y+121,MUTED,false);
            StarfallUi.divider(g,x+24,y+134,256);
            g.drawString(font,"无人机开关",x+24,y+140,CYAN,false);
            g.drawString(font,"关闭后对应无人机收回停用",x+96,y+140,MUTED,false);
            collector.active=access;
            collector.setMessage(Component.literal("采集 "+mech.digWidth()+"×"+mech.digLength()));
            collector.hint(Component.literal("相位采集器 · 范围、共振扫描与附魔书"));
        } else if (packing) {
            frame(g,font,x+44,y+72,216,100,"BEST");
            g.drawString(font,"收纳机甲",x+54,y+78,WHITE,false);
            g.drawCenteredString(font,"确认将当前机甲收回背包？",x+152,y+108,AMBER);
        } else {
            frame(g,font,x,y,imageWidth,imageHeight,"快捷栏配置");
            int accent=BestPilotBar.accent(mech),mask=mech.pilotMask(editing);
            g.drawString(font,"机甲终端   /   槽位 "+(editing+1),x+9,y+6,WHITE,false);
            for(int i=0;i<9;i++) {
                slots[i].selected=i==editing;
                slots[i].accent=accent;
            }
            for(int i=0;i<choices.length;i++) {
                if (choices[i] == null) continue;
                choices[i].selected=(mask & (1<<i))!=0;
                choices[i].accent=accent;
                choices[i].active=i<9 || ((mech.availableGear()|mask)&(1<<i))!=0;
            }
            g.drawString(font,"功能   /   选择一项替换当前槽",x+9,y+54,accent,false);
            g.drawString(font,"指定装备   /   同类可多选，再次点击移除",x+9,y+134,accent,false);
            g.drawString(font,"灰色装备需要兼容机型，并装配或放入货舱",x+9,y+194,MUTED,false);
        }
        for (var child:children()) if (child instanceof HangarIcon icon) icon.render(g,mx,my,partial);
        if (packing || settings) return;
        for (int i=0;i<9;i++) {
            int sx=x+9+i*32;
            g.fill(sx+2,y+27,sx+27,y+48,i==editing?0xff204256:0xff182e42);
            g.drawString(font,""+(i+1),sx+4,y+29,i==editing?CYAN:WHITE,false);
            BestPilotBar.drawSlot(g,mech,i,sx+10,y+30);
        }
    }
    private int lastNotice;
    private long noticeUntil;
    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        if (modal() && menu.mech()!=null) { submenu(g,mx,my,partial); return; }
        super.render(g,mx,my,partial);
        long now=net.minecraft.Util.getMillis();
        if (lastNotice!=menu.serviceNotice()) {
            lastNotice=menu.serviceNotice();
            noticeUntil=now+3500;
        }
        if (lastNotice!=0 && now<noticeUntil && !menu.rackMode()) {
            var result=BestMechEntity.ServiceResult.values()[(lastNotice & 255)-1];
            int x=leftPos+imageWidth/2, y=topPos+5;
            g.fill(leftPos+4,y-2,leftPos+imageWidth-4,y+12,0xff0b2029);
            g.drawCenteredString(font,result.message,x,y+1,result.success?CYAN:0xffffbd72);
        }
        renderTooltip(g,mx,my);
        if (menu.getCarried().isEmpty() && hoveredSlot!=null && !hoveredSlot.hasItem() && menu.mech()!=null) {
            if (!menu.rackMode() && hoveredSlot.index<BestMechLoadoutMenu.HARDWARE_SLOTS) {
                int slot=hoveredSlot.index;
                String label=slot<BestMechLoadoutMenu.SLOT_FIRST_UPGRADE?SLOTS[slot]:BestMechAssembly.RECIPES.get(menu.upgradeIndex(slot)).title();
                g.renderTooltip(font,Component.literal("配装槽  /  "+label),mx,my);
            } else if (menu.rackMode() && hoveredSlot.index>=menu.rackStart()) {
                int r=hoveredSlot.index-menu.rackStart();
                if (r>=0 && r<BestMechEntity.RACK_SIZE) {
                    var itemName = Component.translatable("item.starfall_blueprint."+BestMechLoadoutMenu.RACK_KEYS[r]).getString();
                    boolean supported = menu.rackSlotSupported(r);
                    String tip = supported
                            ? itemName + "（上限 ×" + BestMechLoadoutMenu.RACK_LIMITS[r] + "）"
                            : itemName + "（当前机型不兼容）";
                    g.renderTooltip(font,Component.literal(tip),mx,my);
                }
            }
        } else if (!menu.rackMode() && menu.getCarried().isEmpty() && hoveredSlot==null && menu.mech()!=null) {
            int rx=mx-leftPos, ry=my-topPos;
            var mech=menu.mech();
            if (rx>=8 && rx<64 && ry>=152 && ry<174)
                g.renderTooltip(font,mech.wrecked()?Component.literal("下机后用贝斯特装配台整备，需要普通钢"):Component.literal(String.format(java.util.Locale.ROOT,"机体耐久：%.0f / %.0f",mech.hullHealth(),mech.getMaxHealth())),mx,my);
            else if (rx>=68 && rx<124 && ry>=152 && ry<174)
                g.renderTooltip(font,Component.literal(String.format(java.util.Locale.ROOT,"能量缓存：%,d / %,d XH",mech.energy(),mech.capacity())),mx,my);
            else if (rx>=8 && rx<64 && ry>=174 && ry<197)
                g.renderTooltip(font,Component.literal(String.format(java.util.Locale.ROOT,"当前热量：%d / %d",mech.heat(),BestMechEntity.MAX_HEAT)),mx,my);
            else if (rx>=68 && rx<124 && ry>=174 && ry<197)
                g.renderTooltip(font,Component.literal(String.format(java.util.Locale.ROOT,"结构磨损：%d / %d",mech.wear(),BestMechEntity.MAX_WEAR)),mx,my);
        }
    }
}
