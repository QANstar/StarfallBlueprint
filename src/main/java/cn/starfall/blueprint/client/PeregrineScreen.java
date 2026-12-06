package cn.starfall.blueprint.client;

import cn.starfall.blueprint.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public final class PeregrineScreen extends AbstractContainerScreen<PeregrineMenu> {
    private final Button[] weaponButtons=new Button[3];
    public PeregrineScreen(PeregrineMenu menu,Inventory inv,Component title){super(menu,inv,title);imageWidth=230;imageHeight=240;inventoryLabelY=144;}
    @Override protected void init(){
        super.init();
        for(int i=0;i<3;i++){final int action=i;weaponButtons[i]=addRenderableWidget(Button.builder(Haijia.text("aircraft.select."+i),b->minecraft.gameMode.handleInventoryButtonClick(menu.containerId,action)).bounds(leftPos+12+i*70,topPos+120,66,18).build());}
        addRenderableWidget(Button.builder(Haijia.text("aircraft.pack"),b->minecraft.gameMode.handleInventoryButtonClick(menu.containerId,3)).bounds(leftPos+166,topPos+6,56,18).tooltip(net.minecraft.client.gui.components.Tooltip.create(Haijia.text("aircraft.pack_hint"))).build());
    }
    @Override protected void containerTick(){super.containerTick();for(int i=0;i<3;i++)weaponButtons[i].active=menu.data.get(3)!=i;}
    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my){
        int x=leftPos,y=topPos;g.fill(x-1,y-1,x+231,y+241,0xff41647c);g.fill(x,y,x+230,y+240,0xff101e31);g.fill(x,y,x+230,y+3,0xff77d7ef);
        g.drawString(font,Haijia.text("aircraft.hull",menu.data.get(2)),x+12,y+30,0xffdcecf5,false);
        g.fill(x+108,y+31,x+216,y+37,0xff293e53);g.fill(x+108,y+31,x+108+108*Math.clamp(menu.data.get(2),0,160)/160,y+37,0xff83d6ae);
        g.drawString(font,Haijia.text("aircraft.energy",menu.energy()),x+12,y+44,0xff8bdcff,false);
        g.drawString(font,Haijia.text("aircraft.motion",menu.data.get(4)/10f,menu.data.get(5)),x+12,y+58,0xff99adbf,false);
        for(int i=0;i<2;i++){
            int card=x+20+i*108;g.fill(card,y+76,card+82,y+114,0xff1a3046);
            g.drawString(font,Haijia.text("aircraft.slot",i+1),card+5,y+79,0xffdcecf5,false);
            g.fill(x+41+i*108,y+91,x+59+i*108,y+109,0xff507085);g.fill(x+42+i*108,y+92,x+58+i*108,y+108,0xff091521);
            g.drawString(font,menu.slots.get(i).getItem().getCount()+"/64",card+44,y+96,0xff8bdcff,false);
        }
        for(int i=2;i<38;i++){var slot=menu.slots.get(i);g.fill(x+slot.x-1,y+slot.y-1,x+slot.x+17,y+slot.y+17,0xff31495b);g.fill(x+slot.x,y+slot.y,x+slot.x+16,y+slot.y+16,0xff0a1725);}
    }
    @Override protected void renderLabels(GuiGraphics g,int mx,int my){g.drawString(font,title,10,11,0xffeef7ff,false);g.drawString(font,playerInventoryTitle,34,144,0xff9fb4c6,false);}
    @Override public void render(GuiGraphics g,int mx,int my,float partial){super.render(g,mx,my,partial);renderTooltip(g,mx,my);if(isHovering(20,76,190,38,mx,my)&&hoveredSlot==null)g.renderTooltip(font,Haijia.text("aircraft.ammo_hint"),mx,my);}
}
