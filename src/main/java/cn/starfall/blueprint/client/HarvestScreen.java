package cn.starfall.blueprint.client;

import cn.starfall.blueprint.HarvestMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public final class HarvestScreen extends AbstractContainerScreen<HarvestMenu> {
    private Button widthButton,lengthButton,chain;
    public HarvestScreen(HarvestMenu menu, Inventory inv, Component title) {
        super(menu,inv,title);
        imageWidth=220; imageHeight=menu.light ? 222 : 186;
    }
    private void send(int id) { minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id); }
    private Button button(int x,int w,Runnable click) {
        return addRenderableWidget(Button.builder(Component.empty(),b->click.run()).bounds(leftPos+x,topPos+54,w,19).build());
    }
    @Override protected void init() {
        super.init();
        widthButton=button(9,menu.light?96:47,()->send(0));
        if (!menu.light) lengthButton=button(58,47,()->send(1));
        chain=button(108,103,()->send(menu.value(0)==0?2:3));
        if (!menu.light) addRenderableWidget(Button.builder(Component.literal("返回"),b->send(4)).bounds(leftPos+174,topPos+4,38,17).build());
    }
    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my) {
        int x=leftPos,y=topPos;
        g.fill(x,y,x+imageWidth,y+imageHeight,0xff101e2b);
        g.fill(x,y,x+imageWidth,y+2,0xff58ebd8);
        g.fill(x+8,y+26,x+212,y+50,0xff193448);
        for (var slot:menu.slots) g.fill(x+slot.x-1,y+slot.y-1,x+slot.x+16,y+slot.y+16,0xff08141e);
        widthButton.setMessage(Component.literal(menu.light?"范围 "+menu.value(1)+"×"+menu.value(1):"宽 "+menu.value(1)));
        if (!menu.light) lengthButton.setMessage(Component.literal("长 "+menu.value(2)));
        chain.setMessage(Component.literal(switch(menu.value(0)){case 0->"解锁共振扫描";case 1->"连锁  /  关";default->"连锁  /  开";}));
    }
    @Override protected void renderLabels(GuiGraphics g,int mx,int my) {
        int cyan=0xff7ef6e6, pale=0xffc3d9e9;
        g.drawString(font,title,10,9,cyan,false);
        g.drawString(font,"相位采集器",33,28,cyan,false);
        String tier=switch(menu.value(4)){case 1->"钻石";case 2->"下界合金";default->"铁";};
        g.drawString(font,tier+" · "+menu.value(5)/10.0+"格",33,39,pale,false);
        g.drawString(font,"附魔书槽",138,28,cyan,false);
        g.drawString(font,"时运 / 精准",138,39,pale,false);
        g.drawCenteredString(font,menu.value(0)==0?"传感器×2 控制板×4 钻石×3 紫水晶碎片×8":"同种矿石和原木 · 最多 "+(menu.light?24:64)+" 块 · 范围上限 "+menu.value(3),110,80,pale);
        if(menu.light) g.drawString(font,"货舱",5,111,cyan,false);
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        super.render(g,mx,my,partial); renderTooltip(g,mx,my);
    }
}
