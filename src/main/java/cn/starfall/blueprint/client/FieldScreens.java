package cn.starfall.blueprint.client;

import cn.starfall.blueprint.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.neoforged.neoforge.client.event.*;

abstract class FieldScreens<T extends AbstractContainerMenu> extends AbstractContainerScreen<T> {
    FieldScreens(T menu, Inventory inv, Component title, int height) {
        super(menu,inv,title);
        imageHeight = height;
    }
    Button button(int x,int y,int width,String label,int id) {
        return addRenderableWidget(Button.builder(Component.literal(label),
                b -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id))
                .bounds(leftPos+x,topPos+y,width,18).build());
    }
    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my) {
        int x=leftPos,y=topPos;
        g.fill(x-1,y-1,x+177,y+imageHeight+1,0xff101a20);
        g.fill(x,y,x+176,y+imageHeight,0xff24323a);
        g.fill(x,y,x+176,y+2,0xff66eac5);
        g.drawString(font,title,x+9,y+9,0xfff5fcfa);
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        super.render(g,mx,my,partial);
        renderTooltip(g,mx,my);
    }
    @Override protected void renderLabels(GuiGraphics g,int mx,int my) {}

    static final class Terminal extends FieldScreens<Outpost.Menu> {
        private Button toggle;
        Terminal(Outpost.Menu menu, Inventory inv, Component title) { super(menu,inv,title,84); }
        @Override protected void init() {
            super.init();
            toggle=button(9,26,158,"",0);
            button(9,53,30,"-8",1);
            button(137,53,30,"+8",2);
        }
        @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my) {
            super.renderBg(g,partial,mx,my);
            toggle.setMessage(Component.translatable(menu.allowed() ? "outpost.allow" : "outpost.deny"));
            g.drawCenteredString(font,Component.translatable("outpost.radius",menu.radius()),leftPos+88,topPos+58,0xff88efd3);
        }
    }

    static final class Engine extends FieldScreens<CreateEngine.Menu> {
        static void screens(RegisterMenuScreensEvent e) { e.register(CreateEngine.MENU.get(),Engine::new); }
        static void renderers(EntityRenderersEvent.RegisterRenderers e) {
            e.registerBlockEntityRenderer(CreateEngine.TYPE.get(),com.simibubi.create.content.kinetics.base.ShaftRenderer::new);
        }
        Engine(CreateEngine.Menu menu, Inventory inv, Component title) { super(menu,inv,title,180); }
        @Override protected void init() {
            super.init();
            String[] labels={"-16","-1","0","+1","+16","<>"};
            for (int i=0;i<labels.length;i++) button(8+i*27,60,25,labels[i],i);
        }
        @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my) {
            super.renderBg(g,partial,mx,my);
            int x=leftPos,y=topPos;
            for (var s : menu.slots) {
                g.fill(x+s.x-1,y+s.y-1,x+s.x+17,y+s.y+17,0xff526670);
                g.fill(x+s.x,y+s.y,x+s.x+16,y+s.y+16,0xff121d26);
            }
            g.drawString(font,menu.rpm()+" RPM",x+9,y+24,0xffffd48c);
            g.drawString(font,Math.abs(menu.output())*32+" SU",x+103,y+24,0xff88efd3);
            g.drawString(font,menu.energy()+" / "+CreateEngine.BUFFER+" XH",x+36,y+37,0xffc6dee5);
            g.fill(x+36,y+49,x+166,y+53,0xff111c24);
            g.fill(x+36,y+49,x+36+130*menu.energy()/CreateEngine.BUFFER,y+53,0xff55e0be);
            g.drawString(font,playerInventoryTitle,x+8,y+85,0xffc6dee5);
        }
    }
}
