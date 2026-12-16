package cn.starfall.blueprint.client;

import cn.starfall.blueprint.BestEngineering;
import cn.starfall.blueprint.BestMechAssembly;
import cn.starfall.blueprint.BestWorkbenchMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import static cn.starfall.blueprint.client.BestHangarTerminal.*;
import static cn.starfall.blueprint.client.HangarGlyph.*;

/** Recipe browsing is local. Only the confirmation control requests a server transaction. */
public final class BestWorkbenchScreen extends AbstractContainerScreen<BestWorkbenchMenu> {
    private static final String[] GROUPS = {"轻型工务", "机体装配", "配装部件", "成长组件"};
    private static final HangarGlyph[] GROUP_ICONS = {FRAME, ENGINEER, TOOLS, UPGRADE};
    private static final int[] START = {0,3,4,7,10};
    private static final String[] MODES = {"制造","整备","骨架","机体与整备","工臂","动力","战备","制造","安装","拆卸"};

    private static final HangarGlyph[] MODE_ICONS = {TOOLS,SERVICE,FRAME,ENGINEER,DRILL,CORE,BODY,CHIP,INSTALL,REMOVE};
    private static final int[][] ACTIONS = {
        {2,3,6,9,14}, {4,7,15,16,30,31}, {10,11,12}, {18,54,55,52,53,29},
        {21,22,27,28}, {24,25,19,20}, {23,49,50,51},
        {40,41,42,43,44,45,46,47,48}, {100,101,102,103,104,105,106,107,108},
        {120,121,122,123,124,125,126,127,128}
    };
    private static final int ROWS = 6;
    private int page, offset, selected = ACTIONS[0][0];
    private BestEngineering.Preview preview;
    private HangarIcon confirm;
    private final HangarIcon[] rows = new HangarIcon[ROWS];

    public BestWorkbenchScreen(BestWorkbenchMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 304;
        imageHeight = 236;
    }

    public int page() { return page; }
    public void selectPage(int target) { browse(target,0); }
    public int selectedMechAction() { return selected; }
    public void selectMechAction(int action) {
        for (int p=3;p<ACTIONS.length;p++) {
            for (int i=0;i<ACTIONS[p].length;i++) {
                if (ACTIONS[p][i]!=action) continue;
                browse(p,i/ROWS*ROWS);
                selected=action;
                if (minecraft!=null) refresh();
                return;
            }
        }
        throw new IllegalArgumentException("Unknown mech recipe "+action);
    }
    public void selectArmAction(int action) {
        if (action!=21 && action!=22 && action!=24 && action!=25 && action!=27 && action!=28)
            throw new IllegalArgumentException("Unknown arm or part "+action);
        selectMechAction(action);
    }
    private void browse(int target,int start) {
        if (target < 0 || target >= ACTIONS.length) throw new IllegalArgumentException("Unknown workbench page");
        page = target;
        offset = start;
        selected = ACTIONS[page][offset];
        if (minecraft != null) rebuildWidgets();
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("ui.starfall_blueprint.best_" + key, args);
    }
    private static Component name(int a) {
        if (a == 30) return Component.literal("升至钻石级");
        if (a == 31) return Component.literal("升至下界合金级");
        return BestMechAssembly.handles(a) ? BestMechAssembly.label(a) : text("action_"+a);
    }
    private static HangarGlyph icon(int a) {
        if (a>=100) return upgrade(a%20);
        if (a>=40 && a<=51) return upgrade(a-40);
        return switch (a) {
            case 2 -> FRAME; case 3 -> TOOLS; case 4,6,29 -> SERVICE; case 7,19 -> COOL;
            case 9 -> FLIGHT; case 10 -> INSTALL; case 11,25 -> LEGS; case 12 -> REMOVE;
            case 14 -> SCAN; case 15 -> OFF; case 16 -> ON; case 18 -> ENGINEER; case 20 -> DRIVE;
            case 21 -> DRILL; case 22 -> SCOOP; case 23 -> BODY; case 24 -> CORE;
            case 27 -> HEAVY_DRILL; case 28 -> HEAVY_SCOOP; case 30,31 -> UPGRADE; case 52 -> BUS; case 53 -> COMBAT_BUS;
            case 54 -> COMBAT; case 55 -> UNIVERSAL;
            default -> throw new IllegalArgumentException("Unknown workbench action "+a);
        };
    }
    private HangarIcon button(int x,int y,int w,HangarGlyph icon,Component name,Runnable click) {
        return addRenderableWidget(new HangarIcon(leftPos+x,topPos+y,w,icon,name,b -> click.run()));
    }
    @Override protected void init() {
        super.init();
        int group = page<3 ? 0 : page==3 ? 1 : page<7 ? 2 : 3;
        for (int i=0; i<4; i++) {
            int start=START[i];
            button(8+i*66,24,64,GROUP_ICONS[i],Component.literal(GROUPS[i]),() -> selectPage(start)).selected=i==group;
        }
        var growth=ProgressionInventoryTab.text("open");
        button(273,24,23,GUIDE,growth,() -> { if (menu.getCarried().isEmpty()) ProgressionInventoryTab.open(); }).hint(growth);
        int count=START[group+1]-START[group];
        for (int i=0; count>1 && i<count; i++) {
            int p=START[group]+i;
            button(8+i*40,49,38,MODE_ICONS[p],Component.literal(MODES[p]),() -> selectPage(p)).selected=p==page;
        }
        for (int i=0; i<ROWS && offset+i<ACTIONS[page].length; i++) {
            int a=ACTIONS[page][offset+i];
            rows[i]=button(8,74+i*23,118,icon(a),name(a),() -> { selected=a; refresh(); });
            if (a==4 || a==7 || a==10 || a==11 || a==12) rows[i].hint(text("detail_"+a));
            if (a==29) rows[i].hint(text("service_detail"));
            if (a==30) rows[i].hint(Component.literal("主手持铁级钻切器、采样镐、助力骨架或工程臂，升级至钻石级"));
            if (a==31) rows[i].hint(Component.literal("主手持钻石级钻切器、采样镐、助力骨架或工程臂，升级至下界合金级"));
        }
        if (ACTIONS[page].length>ROWS) {
            button(8,210,25,BACK,Component.literal("上一页"),() -> browse(page,0)).active=offset>0;
            button(101,210,25,NEXT,Component.literal("下一页"),() -> browse(page,ROWS)).active=offset==0;
        }
        confirm=button(221,125,74,APPLY,Component.literal("确认制造"),this::execute);
        confirm.selected=true;
        confirm.accent=StarfallUi.GREEN;
        refresh();
    }
    private void refresh() {
        for (int i=0;i<ROWS && offset+i<ACTIONS[page].length;i++) rows[i].selected=ACTIONS[page][offset+i]==selected;
        preview=selected==29 ? null : menu.preview(selected);
        confirm.active=menu.getCarried().isEmpty() && (preview==null || preview.executable());
        String verb=selected==29?"确认整备":page==8?"确认安装":page==9?"确认拆卸":page==1||page==2?"确认执行":"确认制造";
        if (!verb.equals(confirm.getMessage().getString())) confirm.setMessage(Component.literal(verb));
    }
    private Component reason() {
        if (!menu.getCarried().isEmpty()) return Component.literal("请先放下手中的物品");
        if (preview==null) return Component.literal("整备附近机甲");
        if (!preview.executable()) return preview.reason();
        return Component.literal("准备就绪");
    }
    private void execute() {
        refresh();
        if (confirm.active && minecraft.gameMode!=null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId,selected);
    }
    @Override protected void containerTick() { super.containerTick(); refresh(); }
    @Override public boolean mouseScrolled(double x,double y,double dx,double dy) {
        if (x>=leftPos+8 && x<leftPos+126 && y>=topPos+74 && y<topPos+230 && ACTIONS[page].length>ROWS && dy!=0) {
            if ((dy<0)==(offset==0)) browse(page,dy<0?ROWS:0);
            return true;
        }
        return super.mouseScrolled(x,y,dx,dy);
    }
    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my) {
        int x=leftPos,y=topPos;
        frame(g,font,x,y,imageWidth,imageHeight,"BEST   /   FAB");
        g.fill(x+129,y+49,x+130,y+230,EDGE);
        StarfallUi.card(g,x+133,y+49,164,61);
        StarfallUi.divider(g,x+134,y+146,162);
        for (var slot:menu.slots) well(g,x+slot.x,y+slot.y);
    }
    @Override protected void renderLabels(GuiGraphics g,int mx,int my) {
        BestMechClient.drawFit(g,title,10,6,184,WHITE);
        if (page==3) {
            g.drawString(font,MODES[3],10,55,MUTED,false);
            g.fill(62,59,125,60,EDGE);
        }
        if (ACTIONS[page].length>ROWS) g.drawCenteredString(font,offset==0?"1 / 2":"2 / 2",67,216,MUTED);
        icon(selected).draw(g,136,50,false);
        BestMechClient.drawFit(g,name(selected),155,54,138,WHITE);
        if (preview!=null && !preview.materials().isEmpty()) {
            for (int i=0; i<preview.materials().size(); i++) {
                var m=preview.materials().get(i);
                int x=138+i%6*26,y=68+i/6*21;
                boolean enough=m.available()>=m.required();
                g.fill(x-1,y-1,x+23,y+17,enough?0xff2d5457:0xff5a3136);
                g.fill(x,y,x+22,y+16,INK);
                g.renderItem(m.item(),x,y);
                g.pose().pushPose(); g.pose().translate(0,0,200);
                String need=""+m.required();
                g.drawString(font,need,x+23-font.width(need),y+9,enough?CYAN:0xffff9684,true);
                g.pose().popPose();
            }
        } else {
            var detail=preview==null?text("service_detail"):page>=8?Component.literal("主手持收纳机甲，组件从背包取用或返还至背包。"):text("no_materials");
            g.drawWordWrap(font,detail,139,71,152,MUTED);
        }
        var reason=reason();
        String status=font.width(reason)>161 ? font.plainSubstrByWidth(reason.getString(),152)+"…" : reason.getString();
        g.drawString(font,status,134,113,confirm.active && selected!=55?CYAN:AMBER,false);
        g.drawString(font,playerInventoryTitle,135,134,MUTED,false);
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        super.render(g,mx,my,partial);
        renderTooltip(g,mx,my);
        if (!menu.getCarried().isEmpty()) return;
        int x=mx-leftPos-137,y=my-topPos-67;
        if (preview!=null && x>=0 && x<156 && y>=0 && y<42) {
            int i=x/26+y/21*6;
            if (i<preview.materials().size()) {
                var m=preview.materials().get(i);
                g.renderTooltip(font,m.item().getHoverName().copy().append("  "+m.available()+" / "+m.required()),mx,my);
            }
        }
        if (mx>=leftPos+134 && mx<leftPos+296 && my>=topPos+111 && my<topPos+124 && font.width(reason())>161)
            g.renderTooltip(font,font.split(reason(),200),mx,my);
    }
}
