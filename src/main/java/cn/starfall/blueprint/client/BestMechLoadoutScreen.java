package cn.starfall.blueprint.client;

import cn.starfall.blueprint.BestMechAssembly;
import cn.starfall.blueprint.BestMechEntity;
import cn.starfall.blueprint.BestMechLoadoutMenu;
import cn.starfall.blueprint.BestMechProgression;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Unified mech terminal screen: interactive 3D chassis preview, 8 hardware slots, upgrades, cargo and quick service. */
public final class BestMechLoadoutScreen extends AbstractContainerScreen<BestMechLoadoutMenu> {
    private static final String[] SLOT_LABELS = {"通用", "工臂", "机身", "核心", "行走", "武器", "僚机", "无线"};
    private float previewYaw = 32f;
    private boolean draggingPreview;
    static boolean renderingPreview;
    private int editing = -1;
    private static final String[] ACTIONS = {"机械手", "全部工具", "全部武器", "吊运", "采集模式", "飞行", "终端", "指南", "仪表"};
    public BestMechLoadoutScreen(BestMechLoadoutMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 304;
        imageHeight = 244;
        titleLabelX = 8;
        titleLabelY = 7;
        inventoryLabelX = 69;
        inventoryLabelY = 148;
    }

    @Override
    protected void init() {
        super.init();
        control(137, "best_service_kit", "维修机体并降温", BestMechLoadoutMenu.ACTION_QUICK_SERVICE).caption("维修");
        control(191, "best_mech", "将机甲收纳为物品", BestMechLoadoutMenu.ACTION_PACK_MECH).caption("收纳");
        control(245, "transfer_to_pack", "将货舱物资转入背包", BestMechLoadoutMenu.ACTION_TRANSFER_CARGO).caption("卸货");


    }

    private HangarIcon control(int x, String icon, String description, int action) {
        return addRenderableWidget(new HangarIcon(leftPos + x, topPos + 124, icon,
                Component.literal(description), b -> send(action), true));
    }

    private void send(int action) {
        if (minecraft != null && minecraft.gameMode != null) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int x = (int)mouseX - leftPos, y = (int)mouseY - topPos;
        if (editing >= 0) {
            if (button != 0) return true;
            if (y >= 25 && y < 52 && x >= 9 && x < 297) editing = (x-9)/32;
            if (y >= 70 && y < 130 && x >= 9 && x < 294) edit((y-70)/20*3+(x-9)/95);
            if (x >= 9 && x < 294 && y >= 150 && y < 194) {
                int id = (y-150)/22*5+(x-9)/57+9;
                if (id < 18 && ((menu.mech().availableGear() | menu.mech().pilotMask(editing)) & (1 << id)) != 0) edit(id);
            }
            if (y >= 216 && y < 237) {
                if (x >= 9 && x < 83) edit(18);
                if (x >= 88 && x < 172) edit(19);
                if (x >= 210 && x < 295) editing = -1;
            }
            return true;
        }
        if (button == 0 && x >= 235 && x < 299 && y >= 156 && y < 175 && menu.mech() != null && menu.getCarried().isEmpty()) {
            editing = BestPilotBar.slot;
            hoveredSlot = null;
            return true;
        }
        if (button == 0 && mouseX >= leftPos + 28 && mouseX <= leftPos + 104 && mouseY >= topPos + 28 && mouseY <= topPos + 118) {
            draggingPreview = true;
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        if (editing >= 0) return true;
        if (draggingPreview) {
            previewYaw -= (float) dx * 1.4f;
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (editing >= 0) return true;
        draggingPreview = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = leftPos, y = topPos;
        BestHangarTerminal.frame(graphics, font, x, y, imageWidth, imageHeight, "机甲终端");
        // Left 3D preview well
        graphics.fill(x + 28, y + 28, x + 104, y + 118, 0xff0b151c);
        graphics.fill(x + 28, y + 28, x + 104, y + 29, BestHangarTerminal.EDGE);
        graphics.fill(x + 28, y + 117, x + 104, y + 118, BestHangarTerminal.EDGE);
        graphics.fill(x + 5, y + 122, x + 299, y + 146, BestHangarTerminal.PANEL);
        // Right cargo background
        graphics.fill(x + 131, y + 30, x + 298, y + 32 + 18 * (menu.cargoSlots() / 9), BestHangarTerminal.PANEL);
        for (var slot : menu.slots) {
            BestHangarTerminal.well(graphics, x + slot.x, y + slot.y);
        }
        BestMechEntity mech = menu.mech();
        if (mech != null) {
            float oldYRot = mech.getYRot(), oldBody = mech.yBodyRot, oldHead = mech.yHeadRot;
            mech.setYRot(0); mech.yBodyRot = 0; mech.yHeadRot = 0;
            Quaternionf rot = new Quaternionf().rotateZ((float) Math.PI).rotateY((float) Math.toRadians(previewYaw));
            float scale = BestMechProgression.UNIVERSAL.equals(mech.platformType()) ? 7f
                    : BestMechProgression.COMBAT.equals(mech.platformType()) ? 8f : 10f;
            graphics.enableScissor(x + 28, y + 32, x + 104, y + 117);
            renderingPreview = true;
            try {
                InventoryScreen.renderEntityInInventory(graphics, x + 66f, y + 110f, scale, new Vector3f(), rot, null, mech);
            } finally {
                renderingPreview = false;
                graphics.disableScissor();
                mech.setYRot(oldYRot); mech.yBodyRot = oldBody; mech.yHeadRot = oldHead;
            }
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        BestMechEntity mech = menu.mech();
        graphics.drawString(font, mech != null ? mech.getName() : title, titleLabelX, titleLabelY, 0xffedf4eb, false);
        boolean editable = menu.hardwareEditable();
        Component lockHint = Component.literal(editable ? "拖放换装  /  拖动旋转" : "配装锁定  /  拖动旋转");
        drawFit(graphics, lockHint, 8, 22, 118, editable ? 0xff75d9c0 : 0xffefb45f);
        graphics.drawString(font, "组件", 8, 130, BestHangarTerminal.CYAN, false);
        String cargoHeader = "货舱 (" + menu.cargoSlots() + "格)";
        if (mech != null) {
            int accent = BestPilotBar.accent(mech);
            BestPilotBar.gauge(graphics, 8, 161, 54, "机体", mech.getHealth()/mech.getMaxHealth(), accent);
            BestPilotBar.gauge(graphics, 8, 179, 54, "电量", (double)mech.energy()/mech.capacity(), accent);
            BestPilotBar.gauge(graphics, 8, 197, 54, "热量", (double)mech.heat()/BestMechEntity.MAX_HEAT, 0xffffbe78);
            BestPilotBar.gauge(graphics, 8, 215, 54, "磨损", (double)mech.wear()/BestMechEntity.MAX_WEAR, 0xffffbe78);
            graphics.fill(235,156,299,175,0xff284551);
            graphics.renderOutline(235,156,64,19,accent);
            drawFit(graphics, Component.literal("快捷栏配置 >"), 239, 161, 56, accent);
            String[] tips = {"滚轮切换", "左键使用", "双击跳跃飞行", "潜行离舱"};
            for (int i = 0; i < tips.length; i++) drawFit(graphics, Component.literal(tips[i]), 238, 178 + 14*i, 60, BestHangarTerminal.WHITE);
        }
        drawFit(graphics, Component.literal(cargoHeader), 134, 22, 162, 0xffbed4d9);
        // Tiny label next to each hardware slot when empty
        int[] lx = {8, 8, 8, 8, 108, 108, 108, 108};
        int[] ly = {32, 54, 76, 98, 32, 54, 76, 98};
        for (int i = 0; i < SLOT_LABELS.length; i++) {
            if (menu.slots.get(i).getItem().isEmpty()) {
                drawFit(graphics, Component.literal(SLOT_LABELS[i]), lx[i] + 1, ly[i] + 5, 14, 0xff6b848e);
            }
        }
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 0xff85e0d1, false);
    }

    private void drawFit(GuiGraphics g, Component text, int x, int y, int width, int color) {
        float s = Math.min(1f, (float) width / Math.max(1, font.width(text)));
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(s, s, 1);
        g.drawString(font, text, 0, 0, color, false);
        g.pose().popPose();
    }

    private void edit(int id) {
        net.neoforged.neoforge.network.PacketDistributor.sendToServer(new cn.starfall.blueprint.BestMechNetworking.Action(
                cn.starfall.blueprint.BestPilotLayout.EDIT + editing * 32 + id));
    }

    @Override public boolean keyPressed(int key, int scan, int mods) {
        if (editing < 0) return super.keyPressed(key,scan,mods);
        if (key == 256 || minecraft.options.keyInventory.matches(key,scan)) editing = -1;
        else if (key >= 49 && key <= 57) editing = key-49;
        return true;
    }

    private void cell(GuiGraphics g, int x, int y, int w, String label, boolean selected, int color) {
        g.fill(x,y,x+w,y+18,selected ? 0xff325560 : 0xff192e3b);
        if (selected) g.renderOutline(x,y,w,18,color);
        drawFit(g, Component.literal(label),x+4,y+5,w-8,color);
    }

    private void renderEditor(GuiGraphics g, int mx, int my) {
        BestMechEntity m = menu.mech();
        int accent = BestPilotBar.accent(m), white = 0xffe3eff2, mask = m.pilotMask(editing);
        g.pose().pushPose();
        g.pose().translate(leftPos,topPos,0);
        BestHangarTerminal.frame(g,font,0,0,imageWidth,imageHeight,"快捷栏配置");
        g.drawString(font,"机甲终端   /   槽位 " + (editing+1),9,7,white,false);
        for (int i=0;i<9;i++) {
            int x=9+32*i;
            g.fill(x,25,x+29,51,i==editing ? 0xff325560 : 0xff192e3b);
            if (i==editing) g.renderOutline(x,25,29,26,accent);
            g.drawString(font,""+(i+1),x+2,28,white,false);
            int id = BestPilotBar.choice(m,i);
            if (id!=18) g.renderItem(BestPilotBar.icon(id),x+9,31);
            else g.drawString(font,"-",x+14,35,white,false);
        }
        g.drawString(font,"功能   /   选择一项替换当前槽",9,57,accent,false);
        for (int i=0;i<9;i++) cell(g,9+i%3*95,70+i/3*20,92,ACTIONS[i],mask==(1<<i),mask==(1<<i)?accent:white);
        g.drawString(font,"指定装备   /   同类可多选，再次点击移除",9,136,accent,false);
        for (int i=0;i<9;i++) {
            int x=9+i%5*57, y=150+i/5*22, bit=1<<(9+i);
            boolean selected=(mask & bit)!=0, available=(m.availableGear() & bit)!=0;
            int color=available ? selected ? accent : white : 0xff738997;
            cell(g,x,y,54,"",selected,color);
            var stack=BestPilotBar.icon(i+9);
            g.renderItem(stack,x+1,y+1);
            drawFit(g,stack.getHoverName(),x+18,y+5,34,color);
        }
        g.drawString(font,"灰色装备需要装配或放入货舱，并符合机型要求",9,199,0xffaec4cd,false);
        cell(g,9,217,74,"清空本槽",false,white);
        cell(g,88,217,84,"恢复本槽默认",false,white);
        cell(g,210,217,85,"返回终端  <",true,accent);
        g.pose().popPose();
        int x=mx-leftPos-9,y=my-topPos-150;
        if (x>=0 && x<285 && y>=0 && y<44 && x/57+y/22*5<9)
            g.renderTooltip(font,BestPilotBar.icon(9+x/57+y/22*5),mx,my);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (editing >= 0 && menu.mech()!=null) { renderEditor(graphics,mouseX,mouseY); return; }
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
        if (hoveredSlot != null && hoveredSlot.index < SLOT_LABELS.length && !hoveredSlot.hasItem()) {
            graphics.renderTooltip(font, Component.literal("配装槽位：" + SLOT_LABELS[hoveredSlot.index]), mouseX, mouseY);
        }
    }
}
