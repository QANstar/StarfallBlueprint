package cn.starfall.blueprint.client;

import cn.starfall.blueprint.BladeBench;
import cn.starfall.blueprint.Lingdie;
import cn.starfall.blueprint.NightKatana;
import com.mojang.blaze3d.platform.Lighting;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

// Hosted by BladeScreen: switching Minecraft screens would close the workbench container.
final class SpiritPicker extends Screen {
    private static final int ROWS=7, INK=0xff10151a, WHITE=0xffecf1f2, LILAC=0xffdfc4ff, MINT=0xff6fdfd2;
    private final BladeBench.Menu menu;
    private final Runnable close;
    private final ItemStack sword;
    private final List<SpiritModels.Entry> options;
    private final UUID previewId=UUID.randomUUID();
    private final Choice[] rows=new Choice[ROWS];
    private List<SpiritModels.Entry> results;
    private SpiritModels.Entry selected;
    private SpiritModels.Avatar avatar;
    private EditBox search;
    private Button prev,next,apply,worn;
    private int left,top,page;
    private float yaw=-15,zoom=1;
    private boolean turning;

    SpiritPicker(BladeBench.Menu menu,NightKatana.Build kit,Runnable close) {
        super(Component.literal("刀灵外观"));
        this.menu=menu;
        this.close=close;
        sword=kit.model(true);
        results=options=SpiritModels.options(kit.look());
        selected=options.stream().filter(e->e.look().equals(kit.look())).findFirst().orElse(options.getFirst());
        page=options.indexOf(selected)/ROWS;
    }

    private Button button(int x,int y,int w,int h,String label,Runnable action) {
        return addRenderableWidget(new Choice(x,y,w,h,label,action));
    }

    private final class Choice extends Button {
        SpiritModels.Entry entry;
        Choice(int x,int y,int w,int h,String label,Runnable action) {
            super(left+x,top+y,w,h,Component.literal(label),b->action.run(),DEFAULT_NARRATION);
        }
        @Override protected void renderWidget(GuiGraphics g,int mx,int my,float partial) {
            int x=getX(),y=getY(),w=getWidth(),h=getHeight();
            boolean hot=active && isHoveredOrFocused(), pick=selected.equals(entry);
            int bg=this==apply && active?LILAC:hot?0xff394651:pick?0xff383049:0xff232c34;
            g.fill(x,y,x+w,y+h,bg);
            if(pick)g.fill(x,y,x+2,y+h,LILAC);
            int ink=!active?0xff83949f:this==apply?INK:pick?LILAC:hot?MINT:WHITE;
            var text=font.plainSubstrByWidth(getMessage().getString(),w-12);
            g.drawString(font,text,x+(entry!=null?6:(w-font.width(text))/2),y+(h-8)/2,ink,false);
        }
    }

    @Override protected void init() {
        left=(width-316)/2;
        top=(height-234)/2;
        String query=search==null?"":search.getValue();
        search=addRenderableWidget(new EditBox(font,left+151,top+29,156,17,Component.literal("搜索模型或皮肤")));
        search.setHint(Component.literal("搜索模型或皮肤"));
        search.setMaxLength(128);
        search.setValue(query);
        search.setResponder(value->{
            String key=value.strip().toLowerCase(Locale.ROOT);
            results=options.stream().filter(e->(e.label()+" "+e.look().model()+" "+e.look().texture())
                    .toLowerCase(Locale.ROOT).contains(key)).toList();
            changePage(0);
        });
        for(int i=0;i<ROWS;i++) {
            int row=i;
            rows[i]=addRenderableWidget(new Choice(151,50+i*18,156,17,"",()->select(rows[row].entry)));
        }
        prev=button(151,180,30,16,"<",()->changePage(page-1));
        next=button(277,180,30,16,">",()->changePage(page+1));
        worn=button(9,206,134,19,"试穿玩家外观",()->{
            var entry=options.stream().filter(e->e.look().equals(menu.wornLook)).findFirst();
            search.setValue("");
            entry.ifPresent(e->changePage(options.indexOf(e)/ROWS));
            select(entry.orElseGet(()->new SpiritModels.Entry(menu.wornLook,menu.wornLook.model()+" / "+menu.wornLook.texture())));
        });
        worn.active=false;
        if(menu.wornLook.equals(Lingdie.Look.NATIVE))minecraft.gameMode.handleInventoryButtonClick(menu.containerId,30);
        button(151,206,62,19,"返回",this::onClose);
        apply=button(217,206,90,19,"应用外观",()->{
            PacketDistributor.sendToServer(new Lingdie.SelectLook(menu.containerId,selected.look()));
            onClose();
        });
        select(selected);
        changePage(page);
    }

    private void select(SpiritModels.Entry entry) {
        selected=entry;
        avatar=entry.look().equals(Lingdie.Look.NATIVE)?null:new SpiritModels.Avatar(minecraft.level,previewId,entry.look());
        apply.active=avatar==null || avatar.configured;
    }

    private void changePage(int index) {
        page=Mth.clamp(index,0,Math.max(0,(results.size()-1)/ROWS));
        prev.active=page>0;
        next.active=(page+1)*ROWS<results.size();
        for(int i=0;i<ROWS;i++) {
            int n=page*ROWS+i;
            var row=rows[i];
            row.visible=n<results.size();
            if(row.visible){
                var entry=results.get(n);
                row.entry=entry;
                row.setMessage(Component.literal(entry.label()));
                row.setTooltip(font.width(entry.label())>144?Tooltip.create(Component.literal(entry.label())):null);
            }
        }
    }

    @Override public void renderBackground(GuiGraphics g,int mx,int my,float partial) {
        g.fill(0,0,width,height,0xa0101115);
        int x=left,y=top;
        g.fill(x,y,x+316,y+234,INK);
        g.fill(x+9,y+26,x+143,y+196,0xff242333);
        g.drawString(font,title,x+10,y+10,LILAC,false);
        g.drawString(font,"模型与皮肤",x+151,y+10,WHITE,false);
        if(results.isEmpty())g.drawCenteredString(font,"无匹配外观",x+229,y+103,WHITE);
        g.drawCenteredString(font,(results.isEmpty()?0:page+1)+" / "+((results.size()+ROWS-1)/ROWS),x+229,y+184,WHITE);
        worn.active=!menu.wornLook.equals(Lingdie.Look.NATIVE);
        if(worn.active)worn.setTooltip(null);
        else if(worn.getTooltip()==null)worn.setTooltip(Tooltip.create(Component.literal("未读取到玩家的 YSM 外观")));
        var lines=font.split(Component.literal(selected.label()),126);
        for(int i=0;i<Math.min(2,lines.size());i++)
            g.drawCenteredString(font,lines.get(i),x+76,y+(lines.size()>1?174:180)+i*10,LILAC);
        if(apply.active)preview(g);
        else g.drawCenteredString(font,"外观不可用",x+76,y+99,WHITE);
    }

    private void preview(GuiGraphics g) {
        g.flush();
        g.enableScissor(left+9,top+26,left+143,top+172);
        var pose=g.pose();
        var dispatcher=minecraft.getEntityRenderDispatcher();
        float partial=minecraft.getTimer().getGameTimeDeltaPartialTick(false);
        float time=minecraft.player.tickCount+partial;
        float scale=84*zoom;
        pose.pushPose();
        Lighting.setupForEntityInInventory();
        dispatcher.setRenderShadow(false);
        try {
            pose.translate(left+76,top+100+scale*.68f+2*Mth.sin(.13f*time),150);
            pose.scale(scale,-scale,scale);
            if(avatar==null)
                LingdieRenderer.draw(pose,g.bufferSource(),minecraft.player,sword,yaw,time,0,.34f);
            else
                avatar.draw(pose,g.bufferSource(),sword,minecraft.player.position(),yaw,-100,partial);
            g.flush();
        } finally {
            dispatcher.setRenderShadow(true);
            pose.popPose();
            Lighting.setupFor3DItems();
            g.disableScissor();
        }
    }

    private boolean portrait(double x,double y) {
        return x>=left+9 && x<left+143 && y>=top+26 && y<top+196;
    }
    @Override public boolean mouseClicked(double x,double y,int button) {
        turning=button==0 && portrait(x,y);
        if(portrait(x,y)){
            if(button==1){yaw=-15;zoom=1;}
            setFocused(null);
            return true;
        }
        return super.mouseClicked(x,y,button);
    }
    @Override public boolean mouseDragged(double x,double y,int b,double dx,double dy) {
        if(turning){yaw-=(float)dx*1.8f;return true;}
        return super.mouseDragged(x,y,b,dx,dy);
    }
    @Override public boolean mouseReleased(double x,double y,int b) {
        turning=false;
        return super.mouseReleased(x,y,b);
    }
    @Override public boolean mouseScrolled(double x,double y,double dx,double dy) {
        if(portrait(x,y))zoom=Mth.clamp(zoom+(float)dy*.1f,.45f,2.5f);
        else changePage(page-(int)Math.signum(dy));
        return true;
    }
    @Override public void onClose(){close.run();}
}
