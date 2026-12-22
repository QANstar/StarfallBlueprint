package cn.starfall.blueprint.client;

import cn.starfall.blueprint.HarvestMenu;
import cn.starfall.blueprint.IndustrialMech;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public final class HarvestScreen extends AbstractContainerScreen<HarvestMenu> {
    private Button widthButton,lengthButton,chain,permissions;
    private static Component label(String key,Object... args) { return Component.translatable("harvest.starfall_blueprint."+key,args); }
    public HarvestScreen(HarvestMenu menu, Inventory inv, Component title) {
        super(menu,inv,title);
        imageWidth=220; imageHeight=menu.light ? 236 : 186;
    }
    private void send(int id) { minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id); }
    private Button button(int x,int y,int w,HangarGlyph icon,Runnable click) {
        var button = new HangarIcon(leftPos+x,topPos+y,w,icon,Component.empty(),b->click.run());
        button.setHeight(y==4 ? 18 : 20);
        return addRenderableWidget(button);
    }
    @Override protected void init() {
        super.init();
        widthButton=button(9,54,menu.light?96:47,menu.light?HangarGlyph.MINING:HangarGlyph.WIDTH,()->send(0));
        if (!menu.light) lengthButton=button(58,54,47,HangarGlyph.LENGTH,()->send(1));
        chain=button(108,54,103,HangarGlyph.CHAIN,()->send(menu.value(0)==0?2:3));
        if(menu.light) permissions=button(132,4,80,HangarGlyph.ACCESS,()->send(5));
        else button(157,4,55,HangarGlyph.BACK,()->send(4)).setMessage(label("back"));
    }
    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my) {
        int x=leftPos,y=topPos;
        g.fill(x,y,x+imageWidth,y+imageHeight,0xff101e2b);
        g.fill(x,y,x+imageWidth,y+2,0xff58ebd8);
        g.fill(x+8,y+26,x+212,y+50,0xff193448);
        boolean manager=menu.value(6)!=0;
        chain.active=manager;
        widthButton.active=manager || menu.value(7)!=0;
        if(menu.light) {
            g.fill(x+8,y+91,x+212,y+111,0xff193448);
            g.fill(x+10,y+91,x+30,y+111,0xff58b9b2);
            permissions.active=manager;
            permissions.setMessage(Component.translatable("harvest.starfall_blueprint."+(!manager ? "viewer" : menu.value(7)!=0 ? "shared" : "private")));
        }
        for (var slot:menu.slots) g.fill(x+slot.x-1,y+slot.y-1,x+slot.x+16,y+slot.y+16,0xff08141e);
        widthButton.setMessage(label(menu.light?"span":"width").copy().append(menu.value(1)+(menu.light?"×"+menu.value(1):"")));
        if (!menu.light) lengthButton.setMessage(label("length").copy().append(""+menu.value(2)));
        chain.setMessage(label(switch(menu.value(0)){case 0->"unlock";case 1->"off";default->"on";}));
    }
    @Override protected void renderLabels(GuiGraphics g,int mx,int my) {
        int cyan=0xff7ef6e6, pale=0xffc3d9e9;
        g.drawString(font,title,10,9,cyan,false);
        g.drawString(font,label("tool"),33,28,cyan,false);
        g.drawString(font,label("tier"+menu.value(4)).copy().append(" · "+menu.value(5)/10.0),33,39,pale,false);
        g.drawString(font,label("book"),138,28,cyan,false);
        g.drawString(font,label("effect"),138,39,pale,false);
        g.drawCenteredString(font,menu.value(0)==0?label("materials"):label("limit",menu.light?24:64,menu.value(3)),110,80,pale);
        if(menu.light) {
            int energy=menu.energy();
            g.drawString(font,label("supply"),34,93,cyan,false);
            String charge=energy+" / "+IndustrialMech.CAPACITY+" XH";
            g.drawString(font,charge,207-font.width(charge),93,pale,false);
            g.fill(34,105,207,108,0xff08141e);
            if (energy>0) g.fill(34,105,34+Math.max(1,173*energy/IndustrialMech.CAPACITY),108,cyan);
            g.drawString(font,label("cargo"),5,125,cyan,false);
        }
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        super.render(g,mx,my,partial); renderTooltip(g,mx,my);
        if (menu.light && isHovering(8,91,204,20,mx,my) && (hoveredSlot==null || !hoveredSlot.hasItem()))
            g.renderTooltip(font,font.split(label("supply_hint"),190),mx,my);
    }
}
