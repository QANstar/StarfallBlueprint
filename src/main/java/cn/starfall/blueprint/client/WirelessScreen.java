package cn.starfall.blueprint.client;

import cn.starfall.blueprint.WirelessPort;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

final class WirelessScreen extends AbstractContainerScreen<WirelessPort.Menu> {
    private final Inventory inventory;
    private EditBox channel;
    private Button inputButton, outputButton;
    private boolean output;
    private int marker;
    private ItemStack icon = ItemStack.EMPTY;

    WirelessScreen(WirelessPort.Menu menu, Inventory inv, Component title) {
        super(menu,inv,title);
        inventory = inv;
        imageWidth = 190; imageHeight = 233;
        output = menu.output;
        marker = menu.key.startsWith("i:") ? -2 : -1;
        if (marker == -2) icon = BuiltInRegistries.ITEM.get(ResourceLocation.parse(menu.key.substring(2))).getDefaultInstance();
    }

    @Override protected void init() {
        super.init();
        String old = channel != null ? channel.getValue() : menu.key.startsWith("t:") ? menu.key.substring(2) : "";
        channel = addRenderableWidget(new EditBox(font,leftPos+14,topPos+51,162,18,Component.literal("文字频道")));
        channel.setMaxLength(40);
        channel.setValue(old);
        channel.setResponder(value -> marker = -1);
        inputButton=addRenderableWidget(Button.builder(Component.literal("输入 · 发送"), b -> output=false)
                .bounds(leftPos+14,topPos+24,79,20).build());
        outputButton=addRenderableWidget(Button.builder(Component.literal("输出 · 接收"), b -> output=true)
                .bounds(leftPos+97,topPos+24,79,20).build());
        addRenderableWidget(Button.builder(Component.literal("应用"), b -> PacketDistributor.sendToServer(
                new WirelessPort.Configure(menu.containerId,channel.getValue(),marker,output)))
                .bounds(leftPos+14,topPos+202,162,20).build());
    }
    private int slot(double x,double y) {
        int dx = (int)x-leftPos-14, dy = (int)y-topPos-101;
        return dx<0 || dx>=162 || dy<0 || dy>=72 ? -1 : ((dy/18+1)%4)*9+dx/18;
    }
    @Override public boolean mouseClicked(double x,double y,int b) {
        int i = slot(x,y);
        if (i>=0 && !inventory.getItem(i).isEmpty()) {
            icon = inventory.getItem(i).copyWithCount(1);
            marker = i;
            setFocused(null);
            return true;
        }
        if (channel.isMouseOver(x,y)) marker = -1;
        return super.mouseClicked(x,y,b);
    }
    @Override public boolean keyPressed(int k,int sc,int mods) {
        if (channel.isFocused() && k!=256) { channel.keyPressed(k,sc,mods); return true; }
        return super.keyPressed(k,sc,mods);
    }
    @Override protected void renderLabels(GuiGraphics g,int x,int y) {}
    @Override protected void renderBg(GuiGraphics g,float partial,int x,int y) {
        int l = leftPos, t = topPos;
        g.fill(l,t,l+190,t+214,0xff142127);
        g.fill(l,t,l+190,t+2,output ? 0xfff6a53c : 0xff49e4c6);
        g.drawString(font,title,l+14,t+10,0xffffff);
        g.drawString(font,"暂存 "+menu.cargo(),l+135,t+10,0xd1dee1);
        int line=l+(output ? 97:14);
        g.fill(line,t+44,line+79,t+46,output ? 0xfff6a53c : 0xff49e4c6);
        boolean changed=output!=menu.output || marker>=0 || (marker==-1 &&
                !(channel.getValue().isBlank() ? "" : "t:"+channel.getValue().strip()).equals(menu.key));
        boolean missing=!output && menu.receivers()==0;
        String status=changed ? "待应用 · "+(output ? "接收并向外输出":"收取并无线发送") :
                menu.key.isEmpty() ? "未设置频道" : output ? "输出端 · 接导管或下方容器" :
                missing ? "未找到同频道的已加载输出端" : "在线输出端: "+menu.receivers();
        g.drawString(font,status,l+14,t+184,changed || missing || menu.key.isEmpty() ? 0xffbb6a : 0x7beed3);
        if (marker == -1) g.drawString(font,"文字频道  /  点选下方物品作标记",l+14,t+80,0x9beadf);
        else {
            g.renderItem(icon,l+14,t+76);
            g.drawString(font,font.plainSubstrByWidth("标记: "+icon.getHoverName().getString(),142),l+35,t+80,0xffcc78);
        }
        for (int i=0;i<36;i++) {
            int sx=l+14+i%9*18, sy=t+101+((i/9+3)%4)*18;
            g.fill(sx,sy,sx+17,sy+17,i==marker ? 0xffc37b22 : slot(x,y)==i ? 0xff527481 : 0xff293942);
            g.renderItem(inventory.getItem(i),sx+1,sy+1);
        }
    }
    @Override public void render(GuiGraphics g,int x,int y,float partial) {
        inputButton.active=output;
        outputButton.active=!output;
        super.render(g,x,y,partial);
        int i = slot(x,y);
        if (i>=0 && !inventory.getItem(i).isEmpty()) g.renderTooltip(font,inventory.getItem(i),x,y);
    }
}
