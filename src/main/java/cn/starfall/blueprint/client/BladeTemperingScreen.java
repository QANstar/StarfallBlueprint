package cn.starfall.blueprint.client;

import cn.starfall.blueprint.*;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.math.Axis;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

final class BladeTemperingScreen extends AbstractContainerScreen<BladeTempering.Menu> {
    private static final int INK=0xff101419, PANEL=0xff1a2129, LINE=0xff39454d, GOLD=0xffffbd64,
            PEARL=0xfff4eee3, SUB=0xff94a5b0, JADE=0xff67dfcc;
    private static final String[] LABEL={"","刀身","刀柄","刀鞘","刀镡","刀绪"};
    private int selected=1;
    private Button apply;
    private ItemStack last=ItemStack.EMPTY,model=ItemStack.EMPTY;
    BladeTemperingScreen(BladeTempering.Menu menu,Inventory inv,Component title){
        super(menu,inv,title);
        imageWidth=316;
        imageHeight=232;
    }
    @Override protected void init(){
        super.init();
        apply=addRenderableWidget(new Button(leftPos+188,topPos+201,116,21,Component.literal("确认淬炼"),
                b->minecraft.gameMode.handleInventoryButtonClick(menu.containerId,menu.action(selected)),s->s.get()){
            @Override protected void renderWidget(GuiGraphics g,int x,int y,float partial){
                int l=getX(),t=getY();
                g.fill(l,t,l+width,t+height,!active?LINE:isHoveredOrFocused()?0xffffdb94:GOLD);
                g.drawCenteredString(font,getMessage(),l+width/2,t+6,active?INK:SUB);
            }
        });
        refresh();
    }
    private void refresh(){
        var item=menu.input();
        if(!ItemStack.matches(item,last)){
            last=item.copy();
            if(BladeTempering.component(item,selected).isEmpty())selected=Math.max(1,BladeTempering.slot(item));
            model=item.is(NightKatana.SWORD.get()) ? NightKatana.Build.read(item).model(true):ItemStack.EMPTY;
        }
        apply.active=menu.ready(selected);
    }
    @Override protected void containerTick(){super.containerTick();refresh();}
    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my){
        g.pose().pushPose();
        g.pose().translate(leftPos,topPos,0);
        g.fill(0,0,imageWidth,imageHeight,INK);
        g.fill(0,0,imageWidth,23,PANEL);
        g.fill(0,0,3,23,GOLD);
        g.fill(10,28,178,99,PANEL);
        g.fill(10,103,178,129,0xff251f1c);
        g.fill(10,103,12,129,GOLD);
        for(var s:menu.slots){
            int x=s.x,y=s.y;
            g.fill(x-1,y-1,x+17,y+17,s.index==0?GOLD:LINE);
            g.fill(x,y,x+16,y+16,s.index==0?INK:PANEL);
        }
        g.pose().popPose();
    }
    private void cost(GuiGraphics g,ItemStack stack,int x){
        int count=menu.owned(stack);
        g.renderItem(stack,x,169);
        g.drawString(font,Math.min(999,count)+"/"+stack.getCount(),x+19,174,count>=stack.getCount()?JADE:0xfffc866d,false);
    }
    @Override protected void renderLabels(GuiGraphics g,int mx,int my){
        g.drawString(font,"岭川  /  刀匠强化台",11,8,GOLD,false);
        g.drawString(font,menu.energy()+" FE  /  500 FE",188,8,menu.energy()>=BladeBench.COST?JADE:0xfffc866d,false);
        var item=menu.input();
        var part=BladeTempering.component(item,selected);
        var name=item.isEmpty()?"待淬炼":item.getHoverName().getString();
        g.drawString(font,font.plainSubstrByWidth(name,136),36,36,PEARL,false);
        if(!model.isEmpty()){
            g.flush();
            Lighting.setupFor3DItems();
            var pose=g.pose();
            pose.pushPose();
            boolean reach=NightKatana.Build.read(model).reach();
            pose.translate(reach?75:69,80,100);
            float size=reach?60:65;
            pose.scale(size,-size,size);
            pose.mulPose(Axis.ZP.rotationDegrees(-81));
            pose.mulPose(Axis.YP.rotationDegrees(20));
            KatanaMotion.renderSword(model,true,minecraft.player,pose,g.bufferSource(),LightTexture.FULL_BRIGHT);
            pose.popPose();
            g.flush();
            Lighting.setupForFlatItems();
        }else if(!part.isEmpty()){
            g.pose().pushPose();
            g.pose().translate(69,53,0);
            g.pose().scale(2.5f,2.5f,1);
            g.renderItem(part,0,0);
            g.pose().popPose();
        }else{
            for(int i=1;i<=5;i++)g.renderItem(BladeBench.Menu.option(i,0),22+(i-1)*31,64);
        }
        for(int i=1;i<=5;i++){
            int y=28+(i-1)*23;
            var piece=BladeTempering.component(item,i);
            boolean hot=isHovering(188,y,116,21,mx,my)&&!piece.isEmpty();
            boolean current=i==selected&&!piece.isEmpty();
            g.fill(188,y,304,y+21,hot?0xff33434a:current?0xff3a3025:PANEL);
            g.fill(188,y,190,y+21,current?GOLD:LINE);
            g.drawString(font,LABEL[i],212,y+7,piece.isEmpty()?SUB:current?GOLD:PEARL,false);
            if(!piece.isEmpty())g.renderItem(piece,193,y+2);
            for(int j=0;j<5;j++)g.fill(240+j*12,y+9,249+j*12,y+13,j<BladeTempering.rank(piece,i)?GOLD:LINE);
        }
        g.drawString(font,playerInventoryTitle,12,136,SUB,false);
        if(part.isEmpty()){
            g.drawString(font,"太刀  /  独立部件",18,112,SUB,false);
            return;
        }
        int rank=BladeTempering.rank(part,selected);
        g.drawString(font,"淬炼  "+rank+" / 5",18,108,GOLD,false);
        g.drawString(font,BladeTempering.effect(part,rank),18,119,PEARL,false);
        if(rank==5)g.drawString(font,"淬炼已满",189,155,JADE,false);
        else{
            g.drawString(font,"下一阶",188,148,GOLD,false);
            g.drawString(font,BladeTempering.effect(part,rank+1),188,159,JADE,false);
            cost(g,BladeTempering.metal(rank+1),188);
            cost(g,BladeTempering.catalyst(selected,rank+1),247);
        }
    }
    @Override public boolean mouseClicked(double x,double y,int button){
        if(button==0)for(int i=1;i<=5;i++)if(isHovering(188,28+(i-1)*23,116,21,x,y)
                && !BladeTempering.component(menu.input(),i).isEmpty()){
            selected=i;
            refresh();
            return true;
        }
        return super.mouseClicked(x,y,button);
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partial){
        super.render(g,mx,my,partial);
        renderTooltip(g,mx,my);
        for(int i=1;i<=5;i++)if(isHovering(188,28+(i-1)*23,116,21,mx,my)){
            var part=BladeTempering.component(menu.input(),i);
            if(!part.isEmpty())g.renderTooltip(font,part,mx,my);
        }
        int next=BladeTempering.rank(menu.input(),selected)+1;
        if(next<=5&&!menu.input().isEmpty()){
            if(isHovering(188,169,16,16,mx,my))g.renderTooltip(font,BladeTempering.metal(next),mx,my);
            if(isHovering(247,169,16,16,mx,my))g.renderTooltip(font,BladeTempering.catalyst(selected,next),mx,my);
        }
    }
}
