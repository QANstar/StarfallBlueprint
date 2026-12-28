package cn.starfall.blueprint.client;

import cn.starfall.blueprint.*;
import com.mojang.math.Axis;
import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import static cn.starfall.blueprint.BestWorkbenchMenu.*;

public final class BestWorkbenchScreen extends AbstractContainerScreen<BestWorkbenchMenu> {
    private static final int INK=0xff0b141e,PANEL=0xff142535,LINE=0xff294459,WHITE=0xffe4eff1,
            MUTED=0xff92adbb,CYAN=0xff67eee8,GOLD=0xffffa043,GREEN=0xff7ceed0;
    private static final String[] GROUPS={"工务","整机","机体","战斗","汇流","专精","维护","装拆"};
    private static final int[][] IDS={{3,6,9,14},{2,18,54,55},{19,20,21,23,24,25},{49,50,51},{52,53},
            {40,41,42,43,44,45,46,47,48},{29,4,7,15,16,30,31},{100,101,102,103,104,105,106,107,108,120,121,122,123,124,125,126,127,128}};
    private static final int ROWS=7;
    private final Map<Integer,ItemStack> icons=new HashMap<>();
    private EditBox search;
    private int selected=2,group=1,offset,previous=-1,confirmTicks;
    private boolean enough,dragging,auto=true,whole;
    private float yaw=158,pitch=13,zoom=1;
    private long lastFrame;
    private Component tip;
    private List<Integer> visible=List.of();
    public BestWorkbenchScreen(BestWorkbenchMenu menu,Inventory inventory,Component title){
        super(menu,inventory,title);imageWidth=320;imageHeight=232;
    }
    @Override protected void init(){
        super.init();String previousText=search==null?"":search.getValue();
        search=addRenderableWidget(new EditBox(font,leftPos+9,topPos+43,62,11,Component.literal("搜索制造项目")));
        search.setBordered(false);search.setHint(Component.literal("搜索物品…"));search.setMaxLength(30);
        search.setValue(previousText);search.setResponder(q->{offset=0;filter();});filter();syncOrder();
    }
    private void syncOrder(){
        if(previous==menu.action())return;
        previous=menu.action();confirmTicks=0;whole=false;
        if(previous!=0)selectMechAction(previous);
    }
    public int page(){return group;}
    public int selectedMechAction(){return selected;}
    public void selectPage(int page){
        if(page<0||page>=IDS.length)return;
        group=page;offset=0;selected=IDS[group][0];search.setValue("");filter();
    }
    public void selectMechAction(int action){
        for(int i=0;i<IDS.length;i++)for(int j=0;j<IDS[i].length;j++)if(IDS[i][j]==action){
            enough=false;selectPage(i);selected=action;offset=j/ROWS*ROWS;return;
        }
    }
    public void selectArmAction(int action){selectMechAction(action);}
    private ItemStack icon(int id){return icons.computeIfAbsent(id,key->{
        var job=Fabrication.ALL.get(key);if(job!=null)return job.product();
        if(key>=100)return Fabrication.ALL.get(40+key%20).product();
        return new ItemStack(BestEngineering.WORKBENCH_ITEM.get());
    });}
    private String name(int id){
        if(Fabrication.ALL.containsKey(id))return icon(id).getHoverName().getString().replace("贝斯特 · ","");
        if(id>=100)return BestMechAssembly.label(id).getString();
        return switch(id){case 29->"现场整备";case 4->"维修主手";case 7->"冷却主手";case 15->"隔离电池";case 16->"接通电池";case 30->"钻石升阶";default->"下界合金升阶";};
    }
    private int available(Fabrication job,String key){int total=0;for(var slot:menu.slots){var stack=slot.getItem();if(job.accepts(key,stack))total+=stack.getCount();}return total;}
    private void filter(){
        String q=search.getValue().trim().toLowerCase(Locale.ROOT);var list=new ArrayList<Integer>();
        for(int i=0;i<IDS.length;i++)if(i==group||!q.isEmpty())for(int id:IDS[i]){
            var job=Fabrication.ALL.get(id);
            if(!q.isEmpty()&&!name(id).toLowerCase(Locale.ROOT).contains(q)&&(job==null||!job.output().contains(q)))continue;
            if(enough&&job!=null&&job.cost().entrySet().stream().anyMatch(e->available(job,e.getKey())<e.getValue()))continue;
            list.add(id);
        }
        visible=list;offset=Math.min(offset,Math.max(0,(list.size()-1)/ROWS*ROWS));
        if(!list.isEmpty()&&!list.contains(selected))selected=list.get(0);
    }
    @Override protected void containerTick(){super.containerTick();syncOrder();if(confirmTicks>0)confirmTicks--;if(enough)filter();}
    private void send(int action){if(minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,action);confirmTicks=0;}
    private static String fmt(int n){return n>=1000000?String.format(Locale.ROOT,"%.2fM",n/1e6):n>=10000?String.format(Locale.ROOT,"%.1fk",n/1e3):""+n;}
    private static boolean in(double x,double y,int ax,int ay,int w,int h){return x>=ax&&x<ax+w&&y>=ay&&y<ay+h;}
    private void text(GuiGraphics g,String s,int x,int y,int width,int color){
        float scale=Math.min(1f,width/(float)Math.max(1,font.width(s)));var p=g.pose();p.pushPose();p.translate(x,y+(1-scale)*4,0);p.scale(scale,scale,1);g.drawString(font,s,0,0,color,false);p.popPose();
    }
    private void button(GuiGraphics g,int x,int y,int w,String s,boolean active){
        g.fill(x,y,x+w,y+15,active?GOLD:LINE);text(g,s,x+4,y+4,w-8,active?INK:WHITE);
    }
    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my){
        var p=g.pose();p.pushPose();p.translate(leftPos,topPos,0);
        g.fill(-2,-2,322,234,LINE);g.fill(0,0,320,232,INK);g.fill(0,0,320,2,GOLD);
        g.fill(5,39,75,227,PANEL);g.fill(7,40,73,54,INK);g.fill(210,39,315,146,PANEL);
        g.fillGradient(78,39,207,126,0xff102636,0xff09131f);
        for(int i=0;i<11;i++)g.vLine(82+12*i,39,125,0xff183143);
        for(int i=0;i<7;i++)g.hLine(78,206,44+i*12,0xff183143);
        for(var slot:menu.slots){int x=slot.x,y=slot.y;g.fill(x-1,y-1,x+17,y+17,LINE);g.fill(x,y,x+16,y+16,PANEL);}
        p.popPose();
    }
    @Override protected void renderLabels(GuiGraphics g,int mx,int my){
        int x=mx-leftPos,y=my-topPos;var job=Fabrication.ALL.get(selected);
        int state=menu.status();boolean current=menu.action()==selected;
        text(g,"BEST  /  FAB-02",7,7,88,GOLD);text(g,"精密装配台",96,7,64,WHITE);
        text(g,Fabricator.LABELS[state],169,7,52,state==Fabricator.DONE?GREEN:GOLD);
        text(g,fmt(menu.power())+" / 4M XH",229,6,84,CYAN);g.fill(228,16,314,18,LINE);g.fill(228,16,228+menu.power()*86/Fabricator.CAPACITY,18,CYAN);
        for(int i=0;i<8;i++)button(g,5+i*39,21,37,GROUPS[i],group==i);
        button(g,7,56,66,enough?"✓ 仅齐料":"全部材料状态",enough);
        for(int i=0;i<ROWS&&offset+i<visible.size();i++){
            int id=visible.get(offset+i),v=74+19*i;boolean hover=in(x,y,6,v,68,18);
            if(hover||selected==id)g.fill(6,v,74,v+18,selected==id?0xff365066:LINE);
            if(selected==id)g.fill(6,v,8,v+18,GOLD);
            g.renderItem(icon(id),9,v+1);text(g,name(id),26,v+5,46,selected==id?WHITE:MUTED);
            if(hover)tip=Component.literal(name(id));
        }
        if(visible.isEmpty())text(g,"无匹配项目",10,89,60,MUTED);
        text(g,"‹   "+(offset/ROWS+1)+" / "+Math.max(1,(visible.size()+ROWS-1)/ROWS)+"   ›",14,213,55,MUTED);
        if(job!=null){
            drawPreview(g,job,current);
            text(g,"T"+job.grade()+"   "+name(selected),82,42,119,WHITE);
            text(g,whole?"完整预览":"打印视图",81,115,45,CYAN);text(g,auto?"自转":"静止",148,115,25,MUTED);text(g,"复位",182,115,24,MUTED);
            text(g,current?"提交 / 需求":"背包 / 需求",214,43,79,CYAN);
            int row=0;
            for(var e:job.cost().entrySet()){
                int y0=55+row*10,have=current&&state==Fabricator.DONE?e.getValue():current?menu.count(row):available(job,e.getKey());
                var item=CatalogueContent.stack(e.getKey(),1);boolean hover=in(x,y,210,y0,105,10);
                if(hover){g.fill(211,y0,314,y0+10,LINE);tip=Component.literal(item.getHoverName().getString()+"  缺 "+Math.max(0,e.getValue()-have)+(current?" · 点击提交":""));}
                var p=g.pose();p.pushPose();p.translate(212,y0,0);p.scale(.58f,.58f,1);g.renderItem(item,0,0);p.popPose();
                text(g,item.getHoverName().getString(),223,y0+1,57,WHITE);text(g,have+"/"+e.getValue(),282,y0+1,31,have>=e.getValue()?GREEN:GOLD);row++;
            }
            float pct=current?menu.paid()/(float)job.total():0;
            g.fill(78,128,207,130,LINE);g.fill(78,128,78+(int)(129*pct),130,CYAN);
            int rate=current?menu.rate():job.watts();
            String duration=current&&rate>0?"余 "+(int)Math.ceil((job.total()-menu.paid())/(20.0*rate))+"s":job.seconds()+"s";
            text(g,(current?(int)(100*pct)+"%  ":"额定  ")+duration+"   "+fmt(job.watts())+" XH/t",79,134,125,WHITE);
            text(g,"预算 XH",246,151,65,MUTED);text(g,fmt(job.total()),246,162,65,CYAN);
            text(g,current?"已用 "+fmt(menu.paid()):"单件制造",246,174,66,WHITE);
            text(g,current?"实时 "+fmt(rate)+"/t":"共享订单",246,185,66,MUTED);
        }else{
            text(g,"SERVICE  /  维护",84,46,113,CYAN);text(g,name(selected),84,63,112,WHITE);
            var preview=selected==29?null:menu.preview(selected);
            text(g,preview==null?"将机甲停靠在工位附近":preview.reason().getString(),84,85,116,GOLD);
            text(g,"独立维护 · 不占打印队列",83,113,119,MUTED);
            text(g,"主手设备",215,44,80,CYAN);g.renderItem(getMinecraft().player==null?ItemStack.EMPTY:getMinecraft().player.getMainHandItem(),216,57);
            int i=0;for(var e:BestEngineering.cost(selected).entrySet())text(g,CatalogueContent.stack(e.getKey(),1).getHoverName().getString()+" ×"+e.getValue(),216,79+12*i++,92,WHITE);
        }
        String action=job==null?"执行维护":switch(state){case Fabricator.IDLE->"确认订单";case Fabricator.RETURN->"领取退料";default->!current?"返回订单":switch(state){case Fabricator.LOADING->menu.getCarried().isEmpty()?"一键提交":"提交手持";case Fabricator.DONE->"领取成品";case Fabricator.PAUSED->"继续打印";default->"暂停打印";};};
        boolean empty=visible.isEmpty()&&state==Fabricator.IDLE;
        button(g,245,196,70,empty?"无匹配":action,!empty);
        if(state>0&&state<Fabricator.DONE)button(g,245,213,70,confirmTicks>0?"确认取消?":"取消订单",false);
        else if(state!=0)button(g,245,213,70,"当前订单",false);
        if(in(x,y,245,212,70,16)&&state>0&&state<Fabricator.DONE)tip=Component.literal("退回已交材料，已用电量不返还。所有人均可领取。");
    }
    private void drawPreview(GuiGraphics g,Fabrication job,boolean current){
        var mesh=PrintMesh.of(job);var p=g.pose();
        g.enableScissor(leftPos+79,topPos+52,leftPos+207,topPos+114);g.flush();p.pushPose();p.translate(143,83,90);
        long now=net.minecraft.Util.getMillis();
        if(auto&&lastFrame!=0)yaw=(yaw+Math.min(100,now-lastFrame)*.02f)%360;
        lastFrame=now;
        p.scale(57*zoom,-57*zoom,57*zoom);p.mulPose(Axis.XP.rotationDegrees(pitch));p.mulPose(Axis.YP.rotationDegrees(yaw));
        p.translate(0,-mesh.height*.5f,0);
        float h=current&&!whole?FabricatorRenderer.fraction(menu.paid(),job.total()):1;
        mesh.draw(p,g.bufferSource(),h,LightTexture.FULL_BRIGHT,true);g.flush();p.popPose();g.disableScissor();
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partial){tip=null;super.render(g,mx,my,partial);renderTooltip(g,mx,my);if(tip!=null)g.renderTooltip(font,tip,mx,my);}
    private void flip(int direction){int target=offset+direction*ROWS;if(target>=0&&target<visible.size()){offset=target;selected=visible.get(offset);}}
    @Override public boolean mouseClicked(double mx,double my,int key){
        double x=mx-leftPos,y=my-topPos;
        if(search.isMouseOver(mx,my))return super.mouseClicked(mx,my,key);
        search.setFocused(false);
        if(in(x,y,5,21,312,15)){selectPage((int)(x-5)/39);return true;}
        if(in(x,y,6,56,68,16)){enough=!enough;offset=0;filter();return true;}
        if(in(x,y,6,74,68,133)){int i=offset+(int)(y-74)/19;if(i<visible.size())selected=visible.get(i);return true;}
        if(in(x,y,6,210,68,18)){flip(x<40?-1:1);return true;}
        if(in(x,y,78,39,129,87)){
            if(key==1||y>=114&&x>175){yaw=158;pitch=13;zoom=1;auto=false;}
            else if(y>=114){if(x<144)whole=!whole;else auto=!auto;}
            else{dragging=true;auto=false;}
            return true;
        }
        if(in(x,y,210,55,105,90)&&selected==menu.action()&&menu.status()==Fabricator.LOADING){if(menu.getCarried().isEmpty())send(ROW+(int)(y-55)/10);return true;}
        if(in(x,y,245,196,70,15)){
            if(visible.isEmpty()&&menu.status()==Fabricator.IDLE)return true;
            if(!Fabrication.ALL.containsKey(selected))send(selected);
            else if(menu.status()==Fabricator.IDLE)send(selected);
            else if(menu.status()==Fabricator.RETURN)send(TAKE);
            else if(selected!=menu.action())selectMechAction(menu.action());
            else send(switch(menu.status()){case Fabricator.LOADING->menu.getCarried().isEmpty()?ALL:HAND;case Fabricator.DONE->TAKE;case Fabricator.PAUSED->RESUME;default->PAUSE;});
            return true;
        }
        if(in(x,y,245,213,70,15)&&menu.status()>0){
            if(menu.status()>=Fabricator.DONE){if(menu.status()==Fabricator.RETURN)send(TAKE);else selectMechAction(menu.action());}
            else if(confirmTicks>0)send(CANCEL);else confirmTicks=60;
            return true;
        }
        return super.mouseClicked(mx,my,key);
    }
    @Override public boolean mouseDragged(double x,double y,int key,double dx,double dy){
        if(dragging){yaw+=dx*1.7f;pitch=Mth.clamp(pitch+(float)dy,-75,75);return true;}
        return super.mouseDragged(x,y,key,dx,dy);
    }
    @Override public boolean mouseReleased(double x,double y,int key){
        boolean deposit=!dragging&&key==0&&in(x-leftPos,y-topPos,210,55,105,90)
                &&menu.status()==Fabricator.LOADING&&menu.action()==selected&&!menu.getCarried().isEmpty();
        dragging=false;
        boolean handled=super.mouseReleased(x,y,key);
        if(deposit&&!menu.getCarried().isEmpty())send(HAND);
        return handled||deposit;
    }
    @Override public boolean mouseScrolled(double x,double y,double dx,double dy){
        if(in(x-leftPos,y-topPos,78,39,129,87)){zoom=Mth.clamp(zoom+(float)dy*.13f,.45f,2.5f);return true;}
        if(in(x-leftPos,y-topPos,6,54,69,175)){flip(dy<0?1:-1);return true;}
        return super.mouseScrolled(x,y,dx,dy);
    }
    @Override public boolean keyPressed(int key,int scan,int mods){
        if(search.isFocused()&&key!=256){search.keyPressed(key,scan,mods);return true;}
        return super.keyPressed(key,scan,mods);
    }
}
