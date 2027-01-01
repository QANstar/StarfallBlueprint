package cn.starfall.blueprint.client;

import cn.starfall.blueprint.BladeBench;
import cn.starfall.blueprint.NightKatana;
import cn.starfall.blueprint.Lingdie;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.math.Axis;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

final class BladeScreen extends AbstractContainerScreen<BladeBench.Menu> {
    private static final int INK=0xff10151a, PANEL=0xff192128, LINE=0xff39464f,
            WHITE=0xffecf1f2, SUB=0xffa1b1bc, GOLD=0xfff6bc63, CYAN=0xff6fdfd2;
    private static final String[] PART={"成刀","刀身","刀柄","刀鞘","刀镡","刀绪"};
    private static final int ACTION=-1, SHOW_BLADE=-2, SHOW_SAYA=-3, APPLY=-4;
    private final Inventory inventory;
    private Tool apply, back, remove, spirit;
    private SpiritPicker picker;
    private final Tool[] variants=new Tool[4];
    private boolean drawn=true, modelDrawn, dragging;
    private float roll=22;
    private int selected, hover;
    private NightKatana.Build kit;
    private ItemStack model;
    private List<NightKatana.Technique> moves=List.of();

    BladeScreen(BladeBench.Menu menu,Inventory inventory,Component title) {
        super(menu,inventory,title);
        this.inventory=inventory;
        imageWidth=316;
        imageHeight=234;
    }

    private class Tool extends Button {
        private final int tint;
        private final int choice;
        Tool(int x,int y,int w,int h,String label,int tint,int choice,Runnable action) {
            super(leftPos+x,topPos+y,w,h,Component.literal(label),b -> action.run(),DEFAULT_NARRATION);
            this.tint=tint;
            this.choice=choice;
        }
        @Override protected void renderWidget(GuiGraphics g,int mx,int my,float partial) {
            int x=getX(),y=getY(),w=getWidth(),h=getHeight();
            boolean hot=isHoveredOrFocused() && active;
            boolean tab=choice==SHOW_BLADE && drawn || choice==SHOW_SAYA && !drawn;
            int color=hot || tab ? tint : active ? WHITE:SUB;
            g.fill(x,y,x+w,y+h,hot || tab ? 0xff34444b : 0xff232c34);
            if (choice>=0) {
                var item=BladeBench.Menu.option(selected,choice);
                boolean mounted=menu.mounted(selected).is(item.getItem());
                boolean pending=menu.getSlot(selected).getItem().is(item.getItem());
                int status=pending ? GOLD:mounted ? CYAN:color;
                g.renderItem(item,x+2,y+1);
                g.drawString(font,shortName(item),x+22,y+5,status,false);
                g.drawString(font,effect(item),x+55,y+5,SUB,false);
                String count=pending ? "待装" : mounted ? "已装" : "x"+available(item);
                g.drawString(font,count,x+w-5-font.width(count),y+5,status,false);
                if (mounted || pending || hot) g.fill(x,y,x+1,y+h,status);
            } else {
                if (choice==APPLY && active) {
                    g.fill(x,y,x+w,y+h,hot ? 0xffffd793:GOLD);
                    color=INK;
                } else if (tab || hot) g.fill(x,y+h-1,x+w,y+h,tint);
                g.drawString(font,getMessage(),x+(w-font.width(getMessage()))/2,y+(h-8)/2,color,false);
            }
        }
    }

    @Override protected void init() {
        super.init();
        if(picker!=null)picker.init(minecraft,width,height);
        spirit=addRenderableWidget(new Tool(92,126,111,17,"",CYAN,ACTION,()->{
            dragging=false;
            picker=new SpiritPicker(menu,kit,()->picker=null);
            picker.init(minecraft,width,height);
        }));
        addRenderableWidget(new Tool(143,6,32,17,"展刃",CYAN,SHOW_BLADE,() -> drawn=true));
        addRenderableWidget(new Tool(176,6,32,17,"入鞘",CYAN,SHOW_SAYA,() -> drawn=false));
        apply=addRenderableWidget(new Tool(232,5,75,19,"组装",GOLD,APPLY,() -> send(0)));
        back=addRenderableWidget(new Tool(263,154,44,14,"招式表",CYAN,ACTION,() -> selected=0));
        for (int i=0;i<variants.length;i++) {
            int option=i;
            variants[i]=addRenderableWidget(new Tool(182,171+i*20,125,18,"",GOLD,i,
                    () -> send(BladeBench.Menu.choose(selected,option))));
        }
        remove=addRenderableWidget(new Tool(182,211,125,16,"",GOLD,ACTION,
                () -> send(menu.getSlot(selected).hasItem() ? 20+selected : selected)));
    }

    private void send(int button) {
        if (menu.getCarried().isEmpty()) minecraft.gameMode.handleInventoryButtonClick(menu.containerId,button);
    }

    private static String shortName(ItemStack item) {
        if (item.is(NightKatana.SPIRIT.get())) return "灵蝶";
        if (item.is(NightKatana.LOOT.get())) return "掠柄";
        if (item.is(cn.starfall.blueprint.PhaseBlade.GRIP.get())) return "相钥柄";
        if (item.is(NightKatana.FIRE.get())) return "烬刃";
        if (item.is(NightKatana.ICE.get())) return "霜刃";
        if (item.is(NightKatana.LONG.get())) return "延柄";
        if (item.is(NightKatana.HEAVY.get())) return "重柄";
        return NightKatana.Fitting.of(item).label;
    }

    private static String effect(ItemStack item) {
        if (item.is(NightKatana.SPIRIT.get())) return "摄魂";
        if (item.is(NightKatana.LOOT.get())) return "抢夺 V";
        if (item.is(cn.starfall.blueprint.PhaseBlade.GRIP.get())) return "换芯";
        if (item.is(NightKatana.FIRE.get())) return "点燃";
        if (item.is(NightKatana.ICE.get())) return "冻结";
        if (item.is(NightKatana.LONG.get())) return "增距";
        if (item.is(NightKatana.HEAVY.get())) return "增伤";
        return switch (NightKatana.Fitting.of(item)) {
            case GALE -> "加速";
            case FOCUS -> "一线";
            case PURE -> "净化";
            case STORM -> "引雷";
            case IRON -> "抗性";
            case MOON -> "剑气";
            case LIFE -> "吸血";
            case WITHER -> "瞬斩";
            default -> "";
        };
    }

    private int available(ItemStack item) {
        int count=0;
        for (var stack:inventory.items) if (stack.is(item.getItem())) count+=stack.getCount();
        return count;
    }

    private void refresh() {
        var next=menu.preview();
        if (!next.equals(kit) || modelDrawn!=drawn) {
            kit=next;
            modelDrawn=drawn;
            model=kit.model(drawn);
            moves=kit.techniques();
        }
        boolean powered=menu.energy()>=BladeBench.COST;
        apply.active=powered && menu.ready() && menu.getCarried().isEmpty();
        apply.setMessage(Component.literal(!powered?"需 500 FE":menu.hasSword() ? menu.ready() ? "应用改装" : "已装配" : "组装太刀"));
        back.visible=selected!=0;
        spirit.visible=kit.spirit() && SpiritModels.AVAILABLE;
        spirit.active=powered && menu.getCarried().isEmpty();
        spirit.setMessage(Component.literal(kit.look().equals(Lingdie.Look.NATIVE)?"刀灵：原生灵蝶 >":"刀灵：YSM >"));
        for (int i=0;i<variants.length;i++) {
            var option=variants[i];
            option.visible=selected!=0 && (i<2 || i==2 && selected!=3 || selected==2);
            option.setY(topPos+(selected==2?169+i*16:171+i*20));
            option.setHeight(selected==2?16:18);
            if (!option.visible) continue;
            var item=BladeBench.Menu.option(selected,i);
            option.active=!menu.displayed(selected).is(item.getItem()) && !menu.mounted(selected).is(item.getItem())
                    && available(item)>0 && menu.getCarried().isEmpty();
            option.setMessage(item.getHoverName());
        }
        remove.visible=selected!=0 && (menu.getSlot(selected).hasItem() || selected>=3 && !menu.mounted(selected).isEmpty());
        remove.active=(powered || selected>0 && menu.getSlot(selected).hasItem()) && menu.getCarried().isEmpty();
        remove.setY(topPos+(selected!=3 ? 153 : 211));
        remove.setWidth(selected!=3 ? 77 : 125);
        if (remove.visible) remove.setMessage(Component.literal(menu.getSlot(selected).hasItem() ? "撤回待装件" : "拆下"+PART[selected]));
    }

    private int socketAt(double x,double y) {
        for (int i=1;i<=5;i++) {
            var slot=menu.getSlot(i);
            if (x>=slot.x-4 && x<slot.x+66 && y>=slot.y-4 && y<slot.y+20) return i;
        }
        return 0;
    }

    @Override public boolean mouseClicked(double x,double y,int button) {
        if(picker!=null){picker.mouseClicked(x,y,button);return true;}
        double u=x-leftPos,v=y-topPos;
        int part=socketAt(u,v);
        if (menu.getCarried().isEmpty()) {
            if (part!=0 && (button==0 || button==1)) {
                var s=menu.getSlot(part);
                // Real staged stacks still support ordinary pickup and shift-click.
                if (!s.hasItem() || u<s.x || u>=s.x+16 || v<s.y || v>=s.y+16 || button==1) {
                    selected=selected==part ? 0 : part;
                    return true;
                }
            }
            if (u>=6 && u<310 && v>=59 && v<121) {
                if (button==1) roll=22;
                dragging=button==0;
                return true;
            }
        }
        return super.mouseClicked(x,y,button);
    }
    @Override public boolean mouseDragged(double x,double y,int b,double dx,double dy) {
        if(picker!=null)return picker.mouseDragged(x,y,b,dx,dy);
        if (dragging) { roll+=(float)(dy*2+dx*.6); return true; }
        return super.mouseDragged(x,y,b,dx,dy);
    }
    @Override public boolean mouseReleased(double x,double y,int b) {
        if(picker!=null)return picker.mouseReleased(x,y,b);
        if (dragging) { dragging=false; return true; }
        return super.mouseReleased(x,y,b);
    }
    @Override public boolean mouseScrolled(double x,double y,double dx,double dy) {
        if(picker!=null)return picker.mouseScrolled(x,y,dx,dy);
        return super.mouseScrolled(x,y,dx,dy);
    }
    @Override public boolean charTyped(char c,int mods) {
        if(picker!=null)return picker.charTyped(c,mods);
        return super.charTyped(c,mods);
    }
    @Override public boolean keyPressed(int key,int scan,int mods) {
        if(picker!=null){picker.keyPressed(key,scan,mods);return true;}
        if (key==256 && selected!=0) { selected=0; return true; }
        return super.keyPressed(key,scan,mods);
    }

    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my) {
        g.pose().pushPose();
        g.pose().translate(leftPos,topPos,0);
        g.fill(0,0,imageWidth,imageHeight,INK);
        g.fill(0,0,imageWidth,28,PANEL);
        g.fill(0,0,imageWidth,1,LINE);
        g.fill(0,28,imageWidth,29,GOLD);
        g.fillGradient(1,29,315,149,0xff18222b,0xff11191f);
        for (int i=8;i<316;i+=12) g.fill(i,30,i+1,149,0x0b94b9d6);
        for (int i=40;i<149;i+=12) g.fill(1,i,315,i+1,0x0b94b9d6);
        g.fill(0,149,316,150,LINE);
        g.fill(176,152,177,230,LINE);
        for (int i=0;i<=5;i++) socket(g,i);
        for (int i=6;i<42;i++) {
            var s=menu.getSlot(i);
            boolean match=selected!=0 && s.hasItem() && menu.getSlot(selected).mayPlace(s.getItem());
            g.fill(s.x-1,s.y-1,s.x+16,s.y+16,match ? 0xff38554f:i>=33?0xff2b343d:0xff212a32);
            if (match) g.fill(s.x-1,s.y+15,s.x+16,s.y+16,CYAN);
        }
        renderModel(g);
        g.pose().popPose();
    }

    private void socket(GuiGraphics g,int i) {
        var s=menu.getSlot(i);
        boolean pending=i!=0 && s.hasItem();
        boolean active=i!=0 && (selected==i || hover==i);
        boolean match=!menu.getCarried().isEmpty() && s.mayPlace(menu.getCarried());
        var display=i==0 ? s.getItem() : menu.displayed(i);
        int edge=active || pending ? GOLD : match || !display.isEmpty() ? CYAN : 0xff596b79;
        g.fill(s.x-3,s.y-3,s.x+19,s.y+19,edge);
        g.fill(s.x-2,s.y-2,s.x+18,s.y+18,active || match ? 0xff394853:INK);
        if (display.isEmpty()) {
            g.fill(s.x+4,s.y+7,s.x+12,s.y+8,edge);
            g.fill(s.x+7,s.y+4,s.x+8,s.y+12,edge);
        } else if (!s.hasItem()) {
            // Mounted icons are read-only projections, never container stacks.
            g.renderItem(display,s.x,s.y);
        }
        if (i==0) return;
        g.drawString(font,PART[i],s.x+23,s.y-2,active ? GOLD:SUB,false);
        if (pending) g.drawString(font,"待装",s.x+45,s.y-2,GOLD,false);
        String label=display.isEmpty() ? i<=2 ? "必选" : "未装" : shortName(display);
        g.drawString(font,label,s.x+23,s.y+9,display.isEmpty() ? SUB : pending ? GOLD:WHITE,false);
        int endX=switch(i) {
            case 1 -> 245; case 2 -> kit.reach()?82:92; case 3 -> 198; case 4 -> 123;
            default -> kit.reach()?20:40;
        };
        int endY=switch(i) {
            case 1 -> drawn?71:78; case 2 -> drawn?92:100; case 3 -> drawn?103:84; case 4 -> drawn?87:95;
            default -> drawn?101:109;
        };
        int sy=s.y+(s.y<90?19:-4),sx=s.x+8;
        int mid=(sy+endY)/2, color=active || pending ? GOLD:0xff607782;
        g.vLine(sx,Math.min(sy,mid),Math.max(sy,mid),color);
        g.hLine(Math.min(sx,endX),Math.max(sx,endX),mid,color);
        g.vLine(endX,Math.min(mid,endY),Math.max(mid,endY),color);
        g.fill(endX-2,endY-2,endX+2,endY+2,edge);
    }

    private void renderModel(GuiGraphics g) {
        g.flush();
        Lighting.setupFor3DItems();
        var pose=g.pose();
        // The guard is the common pivot for the hand model, the scabbard and the socket leaders.
        for (int i=0;i<(drawn ? 2:1);i++) {
            pose.pushPose();
            pose.translate(i==1 ? 132:123,i==1 ? 112:drawn?87:95,100);
            pose.scale(110,-110,110);
            pose.mulPose(Axis.ZP.rotationDegrees(-82));
            pose.mulPose(Axis.YP.rotationDegrees(roll));
            if (i==1) KatanaMotion.renderSaya(model,pose,g.bufferSource(),LightTexture.FULL_BRIGHT);
            else KatanaMotion.renderSword(model,drawn,minecraft.player,pose,g.bufferSource(),LightTexture.FULL_BRIGHT);
            pose.popPose();
        }
        g.flush();
        Lighting.setupForFlatItems();
    }

    @Override protected void renderLabels(GuiGraphics g,int x,int y) {
        g.drawString(font,"刀匠台",34,4,GOLD,false);
        g.drawString(font,menu.energy()+" FE",78,4,menu.energy()>=BladeBench.COST?CYAN:0xfffc866d,false);
        var custom=menu.getSlot(0).getItem().get(net.minecraft.core.component.DataComponents.CUSTOM_NAME);
        String name=custom!=null ? custom.getString() : menu.hasSword() ? "黑狗 · 夜巡太刀" : "新刀组装";
        if (font.width(name)>102) name=font.plainSubstrByWidth(name,92)+"...";
        g.drawString(font,name,34,16,WHITE,false);
        if (!spirit.visible && (menu.hasSword() || menu.ready())) {
            String stats=(kit.spirit()?"摄魂":kit.fire()?"点燃":"冻结")+" / "+(kit.phase()?"相钥换芯":kit.plunder()?"抢夺 V":kit.reach()?"范围 +1.5":"伤害 +3");
            g.drawCenteredString(font,stats,145,131,kit.spirit()?0xd4adff:kit.fire()?0xffac73:0x93daee);
        } else if (!spirit.visible) {
            g.drawCenteredString(font,"基础样式预览",145,131,SUB);
        }
        if (selected==0) {
            int row=154,step=moves.size()>8 ? 8:9;
            for (var move:moves) {
                boolean over=x>=leftPos+181 && x<leftPos+308 && y>=topPos+row && y<topPos+row+9;
                if (over) g.fill(181,row-1,308,row+9,0xff303d47);
                g.drawString(font,move.keys(),184,row,row>=199?GOLD:CYAN,false);
                g.drawString(font,move.name(),230,row,WHITE,false);
                row+=step;
            }
        } else {
            if (selected==3 || !remove.visible) g.drawString(font,PART[selected]+" / 选件",183,157,GOLD,false);
        }
    }

    @Override public void render(GuiGraphics g,int x,int y,float partial) {
        if(picker!=null && !menu.preview().spirit())picker=null;
        if(picker!=null){picker.render(g,x,y,partial);return;}
        hover=socketAt(x-leftPos,y-topPos);
        refresh();
        super.render(g,x,y,partial);
        renderTooltip(g,x,y);
        if (!menu.getCarried().isEmpty()) return;
        if (!menu.hasSword() && hoveredSlot==menu.getSlot(0))
            g.renderTooltip(font,Component.literal("成刀 / 夜巡太刀"),x,y);
        if (hover>0 && !menu.getSlot(hover).hasItem()) {
            var installed=menu.mounted(hover);
            if (!installed.isEmpty()) g.renderTooltip(font,installed,x,y);
        }
        if (selected==0 && x>=leftPos+181 && x<leftPos+308 && y>=topPos+154) {
            int row=(y-topPos-154)/(moves.size()>8 ? 8:9);
            if (row<moves.size()) g.renderTooltip(font,Component.literal(moves.get(row).description()),x,y);
        }
        if (selected!=0) for (int i=0;i<variants.length;i++) if (variants[i].visible && variants[i].isMouseOver(x,y))
            g.renderTooltip(font,BladeBench.Menu.option(selected,i),x,y);
    }
}
