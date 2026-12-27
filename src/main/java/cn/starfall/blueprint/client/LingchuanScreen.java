package cn.starfall.blueprint.client;

import cn.starfall.blueprint.*;
import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

public final class LingchuanScreen extends AbstractContainerScreen<LingchuanMenu> {
    private static final int INK=0xff10151a, PANEL=0xff192128, LINE=0xff39464f, WHITE=0xffecf1f2,
            SUB=0xffa1b1bc, GOLD=0xfff6bc63, CYAN=0xff6fdfd2, RED=0xfffc8675;
    private static final int[] PINS={59,88,91,129,159,119,75,79};
    private static final String[] TIERS={"","I","II","III","IV"};
    private final Inventory inventory;
    private String shownKind="";
    private float modelYaw=160,uiScale=1;
    private boolean rotating;
    private BlackDogArmorModel model;
    private Button assemble,refit,enhance;
    private int selected;
    private ItemStack previous=ItemStack.EMPTY;
    private final NonNullList<ItemStack> mounted=NonNullList.withSize(8,ItemStack.EMPTY);
    private final NonNullList<ItemStack> attachments=NonNullList.withSize(Lingchuan.ABILITIES.size(),ItemStack.EMPTY);
    private ItemStack lastWatch=ItemStack.EMPTY;

    public LingchuanScreen(LingchuanMenu menu,Inventory inventory,Component title){
        super(menu,inventory,title);
        this.inventory=inventory;
        imageWidth=460;
        imageHeight=294;
    }
    private static Component text(String key,Object...args){return Component.translatable("lc.workshop."+key,args);}
    private static String power(int amount){return String.format(Locale.ROOT,"%,d XH",amount);}
    private void send(int action){minecraft.gameMode.handleInventoryButtonClick(menu.containerId,action);}
    private boolean assembly(){return shownKind.equals("lc_armor_assembler");}
    private boolean tuning(){return shownKind.equals("lc_parts_fabricator");}
    private ItemStack input(){return menu.getSlot(BlackDogTuning.SLOT).getItem();}
    private Button button(Component label,int x,int y,int w,Runnable action){
        return addRenderableWidget(new Button(leftPos+x,topPos+y,w,19,label,b->action.run(),s->s.get()){
            @Override protected void renderWidget(GuiGraphics g,int mx,int my,float partial){
                int color=!active?0xff273138:isHoveredOrFocused()?0xffffda9b:GOLD;
                g.fill(getX(),getY(),getX()+getWidth(),getY()+height,color);
                g.drawString(font,getMessage(),getX()+(getWidth()-font.width(getMessage()))/2,getY()+5,active?INK:SUB,false);
            }
        });
    }
    @Override protected void init(){
        super.init();
        uiScale=Math.min(1,Math.min((width-12)/460f,(height-12)/294f));
        leftPos=(int)((width/uiScale-imageWidth)/2);
        topPos=(int)((height/uiScale-imageHeight)/2);
        shownKind=menu.kind();
        model=new BlackDogArmorModel(minecraft.getEntityModels().bakeLayer(BlackDogArmorModel.LAYER));
        assemble=refit=enhance=null;
        if(assembly()){
            assemble=button(text("assemble"),332,253,55,()->send(menu.watch().isEmpty()?50:52));
            refit=button(text("refit"),393,253,55,()->send(51));
            assemble.setTooltip(Tooltip.create(Component.translatable("lc.assemble")));
            refit.setTooltip(Tooltip.create(Component.translatable("lc.refit")));
        }else if(tuning()){
            enhance=button(text("enhance"),329,253,119,this::applyTuning);
        }else if(shownKind.equals("lc_alloy_forge")){
            button(Component.translatable("lc.forge_crystal"),20,60,180,()->send(40));
            button(Component.translatable("lc.forge_alloy"),20,95,180,()->send(41));
        }else if(shownKind.equals("lc_research_station")){
            button(ProgressionInventoryTab.text("open"),100,80,260,ProgressionInventoryTab::open);
        }
        refresh();
    }
    private void applyTuning(){
        var part=Lingchuan.module(input());
        var tracks=BlackDogTuning.tracks(part);
        if(tracks.isEmpty())return;
        int rank=BlackDogTuning.rank(input(),tracks.get(selected));
        if(rank<BlackDogTuning.MAX)send(BlackDogTuning.action(part,selected,rank));
    }
    @Override protected void containerTick(){
        super.containerTick();
        if(!shownKind.equals(menu.kind()))rebuildWidgets();
        else refresh();
    }
    private void refresh(){
        if(assemble!=null){
            boolean existing=menu.watch().getItem() instanceof BlackDogArmor.Watch;
            var caption=existing?Component.translatable("lc.dismantle"):text("assemble");
            if(!assemble.getMessage().equals(caption)){
                assemble.setMessage(caption);
                assemble.setTooltip(Tooltip.create(Component.translatable(existing?"lc.dismantle_hint":"lc.assemble")));
            }
            assemble.active=menu.getSlot(9).getItem().isEmpty()&&menu.power()>=10000;
            if(existing){
                if(menu.watch().getItem() instanceof BlackDogArmor.ArmedWatch)assemble.active=false;
                for(int i=0;i<22;i++)if(i!=8&&menu.getSlot(i).hasItem())assemble.active=false;
            }
            refit.active=existing&&menu.power()>=5000;
            var watch=existing?menu.watch():menu.getSlot(9).getItem();
            if(!ItemStack.matches(lastWatch,watch)){
                lastWatch=watch.copy();
                mounted.clear();attachments.clear();
                if(watch.getItem() instanceof BlackDogArmor.Watch){
                    var data=CatalogueEquipment.getData(watch);
                    var registry=inventory.player.registryAccess();
                    ContainerHelper.loadAllItems(data.getCompound("Modules"),mounted,registry);
                    ContainerHelper.loadAllItems(data.getCompound("Components"),attachments,registry);
                }
            }
        }
        if(enhance==null)return;
        if(!ItemStack.isSameItem(previous,input()))selected=0;
        previous=input().copy();
        var part=Lingchuan.module(input());
        var tracks=BlackDogTuning.tracks(part);
        enhance.active=false;
        enhance.setMessage(text("enhance"));
        if(tracks.isEmpty())return;
        int rank=BlackDogTuning.rank(input(),tracks.get(selected));
        if(rank>=BlackDogTuning.MAX){enhance.setMessage(text("max"));return;}
        var price=BlackDogTuning.cost(part,rank+1);
        boolean paid=price.materials().entrySet().stream().allMatch(e->count(e.getKey())>=e.getValue());
        enhance.active=paid&&menu.power()>=price.power();
        if(!enhance.active)enhance.setMessage(text(paid?"low_power":"missing"));
    }
    private int count(String key){
        int sum=0;
        for(var stack:inventory.items)if(CatalogueContent.matches(key,stack))sum+=stack.getCount();
        return sum;
    }
    private boolean contains(double mx,double my,int x,int y,int w,int h){
        return mx>=leftPos+x&&mx<leftPos+x+w&&my>=topPos+y&&my<topPos+y+h;
    }
    private void label(GuiGraphics g,Component value,int x,int y,int max,int color){
        g.drawString(font,font.plainSubstrByWidth(value.getString(),max),leftPos+x,topPos+y,color,false);
    }
    private void line(GuiGraphics g,String value,int x,int y,int color){
        g.drawString(font,value,leftPos+x,topPos+y,color,false);
    }
    private void fill(GuiGraphics g,int x,int y,int w,int h,int color){
        g.fill(leftPos+x,topPos+y,leftPos+x+w,topPos+y+h,color);
    }
    private void box(GuiGraphics g,int x,int y,int w,int h,int edge,int bg){
        fill(g,x-1,y-1,w+2,h+2,edge);fill(g,x,y,w,h,bg);
    }
    private void bar(GuiGraphics g,int x,int y,int w,int used,int max,int color){
        fill(g,x,y,w,2,LINE);
        fill(g,x,y,(int)(w*Math.clamp(used/(double)Math.max(1,max),0,1)),2,used>max?RED:color);
    }
    private void wire(GuiGraphics g,int x1,int y1,int x2,int y2,int color){
        int steps=Math.max(1,Math.max(Math.abs(x2-x1),Math.abs(y2-y1)));
        for(int i=0;i<=steps;i++)fill(g,x1+Math.round((x2-x1)*i/(float)steps),y1+Math.round((y2-y1)*i/(float)steps),1,1,color);
    }
    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my){
        box(g,0,0,460,294,LINE,INK);
        fill(g,0,0,460,24,PANEL);fill(g,0,0,3,24,GOLD);
        label(g,title,12,8,260,WHITE);
        var charge=power(menu.power());
        line(g,charge,447-font.width(charge),8,CYAN);
        bar(g,331,21,116,menu.power(),2000000,CYAN);
        fill(g,8,197,444,1,LINE);
        for(var slot:menu.slots)if(slot.isActive())box(g,slot.x,slot.y,16,16,slot.index<23?0xff53616a:LINE,PANEL);
        if(assembly())assembly(g,mx,my);
        else if(tuning())tuning(g,mx,my);
        else if(shownKind.equals("lc_armor_charger"))charger(g);
        else if(shownKind.equals("lc_research_station"))label(g,ProgressionInventoryTab.text("station_hint"),20,44,420,SUB);
        else if(shownKind.equals("lc_alloy_forge")){
            label(g,Component.translatable("lc.forge_crystal_cost"),220,65,222,SUB);
            label(g,Component.translatable("lc.forge_alloy_cost"),220,100,222,SUB);
        }
        if(!shownKind.equals("lc_research_station"))label(g,playerInventoryTitle,150,201,160,SUB);
        if(menu.getSlot(8).isActive())label(g,Component.translatable("lc.watch_slot"),372,207,42,SUB);
        if(menu.getSlot(9).isActive())label(g,Component.translatable("lc.output_slot"),416,207,36,SUB);
    }
    private ItemStack attachment(int index){
        var item=CatalogueContent.item(Lingchuan.attachment(index).key());
        for(var stack:attachments)if(stack.is(item))return stack;
        if(menu.watch().isEmpty())for(int i=10;i<22;i++)if(menu.getSlot(i).getItem().is(item))return menu.getSlot(i).getItem();
        return ItemStack.EMPTY;
    }
    private void assembly(GuiGraphics g,int mx,int my){
        var data=menu.preview();
        var tiers=data.getIntArray("ChassisTiers");
        var carried=Lingchuan.module(menu.getCarried());
        int focus=-1;
        for(int i=0;i<8;i++){
            int y=BlackDogWorkstations.PART_Y[i];
            if(contains(mx,my,BlackDogWorkstations.PART_X[i]<200?10:288,y-7,162,32))focus=i;
        }
        if(carried!=null)focus=carried.slot();
        for(int i=0;i<8;i++){
            int x=BlackDogWorkstations.PART_X[i],y=BlackDogWorkstations.PART_Y[i];
            boolean left=x<200;
            int tier=tiers[i],edge=focus==i?GOLD:tier>0?CYAN:LINE;
            int pin=switch(i){case 0,1->216;case 2,3,4->242;default->left?205:255;};
            wire(g,left?166:294,y+8,pin,PINS[i],edge);
            fill(g,pin-1,PINS[i]-1,3,3,edge);
            int bx=left?11:289;
            fill(g,bx,y-7,160,31,focus==i?0xff29353b:PANEL);
            fill(g,left?bx:bx+158,y-7,2,31,edge);
            box(g,x-1,y-1,18,18,edge,INK);
            if(menu.getSlot(i).getItem().isEmpty()&&!mounted.get(i).isEmpty())g.renderItem(mounted.get(i),leftPos+x,topPos+y);
            int nx=left?40:371;
            label(g,Component.translatable("lc.part."+Lingchuan.PARTS.get(i)),nx,y-2,51,WHITE);
            int used=i==2?data.getInt("Load"):BlackDogWorkstations.interfaceLoad(data,i);
            int cap=tier==0?0:i==2?BlackDogArmor.budget(tier):Lingchuan.interfaces(tier);
            line(g,tier==0?"-":TIERS[tier]+"  "+used+"/"+cap,nx,y+9,used>cap?RED:tier>0?CYAN:SUB);
            bar(g,nx,y+19,45,used,cap,CYAN);
        }
        for(int i=0;i<Lingchuan.ABILITIES.size();i++){
            var part=Lingchuan.attachment(i);
            int x=BlackDogWorkstations.optionX(i),y=BlackDogWorkstations.optionY(i);
            var stack=attachment(i);
            boolean active=!stack.isEmpty(),hot=contains(mx,my,x-2,y-2,20,20);
            boolean match=carried!=null&&carried.equals(part);
            box(g,x-1,y-1,18,18,hot||match?GOLD:active?CYAN:LINE,INK);
            g.renderItem(active?stack:CatalogueContent.stack(part.key(),1),leftPos+x,topPos+y);
            if(!active&&!hot&&!match){
                g.pose().pushPose();g.pose().translate(0,0,200);
                fill(g,x,y,16,16,count(part.key())>0?0x7810151a:0xc010151a);
                g.pose().popPose();
            }
        }
        int load=data.getInt("Load"),budget=BlackDogArmor.budget(tiers[2]);
        BlackDogStationRenderer.assemblyPreview(g,model,data,leftPos+230,topPos+169,65,modelYaw);
        label(g,text("load",load,budget),181,178,106,load>budget?RED:WHITE);
        bar(g,181,190,98,load,budget,GOLD);
        label(g,text("staging"),12,205,131,SUB);
        label(g,text("rotation_hint"),12,276,126,SUB);
        line(g,"10k XH",340,278,SUB);line(g,"5k XH",404,278,SUB);
    }
    private void tuning(GuiGraphics g,int mx,int my){
        var stack=input();
        var part=Lingchuan.module(stack);
        var tracks=BlackDogTuning.tracks(part);
        fill(g,164,34,1,151,LINE);
        label(g,text("workpiece"),14,35,137,GOLD);
        for(int s:new int[]{-1,1})for(int t:new int[]{-1,1}){
            fill(g,85+s*27-(s==1?9:0),87+t*27,10,1,GOLD);
            fill(g,85+s*27,87+t*27-(t==1?9:0),1,10,GOLD);
        }
        box(g,72,74,26,26,stack.isEmpty()?LINE:GOLD,INK);
        if(stack.isEmpty())line(g,"+",82,83,SUB);
        label(g,stack.isEmpty()?text("empty"):stack.getHoverName(),14,129,144,WHITE);
        if(part!=null){
            label(g,Component.translatable("lc.part."+Lingchuan.PARTS.get(part.slot())),14,146,83,SUB);
            line(g,TIERS[part.tier()],119,146,CYAN);
        }
        label(g,text("attributes"),179,35,134,GOLD);
        label(g,text("materials"),12,204,124,GOLD);
        if(tracks.isEmpty()){
            label(g,text("accepts"),180,78,259,SUB);
            for(int i=0;i<8;i++)g.renderItem(CatalogueContent.stack(Lingchuan.baseKey(i,1),1),leftPos+182+i*29,topPos+106);
            return;
        }
        for(int i=0;i<tracks.size();i++){
            var stat=tracks.get(i);
            int rank=BlackDogTuning.rank(stack,stat),y=53+i*54;
            boolean hot=contains(mx,my,179,y,267,45);
            box(g,179,y,267,45,selected==i?GOLD:hot?CYAN:LINE,hot?0xff253238:PANEL);
            line(g,stat.label,189,y+7,selected==i?GOLD:WHITE);
            for(int n=0;n<BlackDogTuning.MAX;n++)fill(g,348+17*n,y+9,14,4,n<rank?CYAN:n==rank&&selected==i?GOLD:LINE);
            line(g,stat.bonus(rank),189,y+26,SUB);
            line(g,">",302,y+26,LINE);
            line(g,rank==BlackDogTuning.MAX?text("max").getString():stat.bonus(rank+1),324,y+26,CYAN);
        }
        int rank=BlackDogTuning.rank(stack,tracks.get(selected));
        if(rank==BlackDogTuning.MAX){label(g,text("max"),180,172,254,CYAN);return;}
        var cost=BlackDogTuning.cost(part,rank+1);
        line(g,tracks.get(selected).label+"   "+rank+" > "+(rank+1),180,172,WHITE);
        line(g,power(cost.power()),445-font.width(power(cost.power())),172,menu.power()>=cost.power()?CYAN:RED);
        int row=0;
        for(String key:List.of("laminar_alloy","laminar_crystal","board")){
            int y=218+22*row++;
            var material=CatalogueContent.stack(key,1);
            int have=count(key),need=cost.materials().get(key);
            g.renderItem(material,leftPos+12,topPos+y);
            label(g,material.getHoverName(),34,y+4,62,SUB);
            line(g,Math.min(999,have)+"/"+need,98,y+4,have>=need?CYAN:RED);
        }
        if(!menu.getSlot(9).hasItem()){
            label(g,text("after"),329,211,112,SUB);
            String balance=power(Math.max(0,menu.power()-cost.power()));
            line(g,balance,329,228,menu.power()>=cost.power()?WHITE:RED);
        }
    }
    private void charger(GuiGraphics g){
        var data=menu.preview();
        BlackDogStationRenderer.preview(g,model,data,leftPos+155,topPos+176,68,modelYaw);
        int max=BlackDogArmor.capacity(menu.watch()),charge=data.getInt("Energy");
        label(g,text(menu.watch().isEmpty()?"insert_watch":"charging"),262,53,182,WHITE);
        label(g,Component.literal(String.format(Locale.ROOT,"%,d / %,d XH",charge,max)),262,85,182,CYAN);
        bar(g,262,104,175,charge,max,CYAN);
        label(g,Component.translatable("lc.charger_rate"),262,124,180,SUB);
        label(g,text("rotation_hint"),262,151,180,SUB);
    }
    @Override protected void renderLabels(GuiGraphics g,int mx,int my){}
    @Override public void render(GuiGraphics g,int mx,int my,float partial){
        mx=(int)(mx/uiScale);my=(int)(my/uiScale);
        g.pose().pushPose();g.pose().scale(uiScale,uiScale,1);
        super.render(g,mx,my,partial);renderTooltip(g,mx,my);
        if(assembly()&&menu.getCarried().isEmpty()){
            for(int i=0;i<8;i++)if(!menu.getSlot(i).hasItem()&&!mounted.get(i).isEmpty()
                    &&contains(mx,my,BlackDogWorkstations.PART_X[i],BlackDogWorkstations.PART_Y[i],16,16))
                g.renderTooltip(font,mounted.get(i),mx,my);
            for(int i=0;i<Lingchuan.ABILITIES.size();i++)if(contains(mx,my,BlackDogWorkstations.optionX(i)-2,BlackDogWorkstations.optionY(i)-2,20,20)){
                var item=attachment(i);
                if(!item.isEmpty())g.renderTooltip(font,item,mx,my);
                else{
                    var m=Lingchuan.attachment(i);
                    g.renderComponentTooltip(font,List.of(m.name(),Component.translatable("lc.module_spec",Component.translatable("lc.part."+Lingchuan.PARTS.get(m.slot())),m.tier(),m.load()),text("component_hint",count(m.key()))),mx,my);
                }
            }
        }
        g.pose().popPose();
    }
    @Override public boolean mouseClicked(double mx,double my,int button){
        mx/=uiScale;my/=uiScale;
        if(tuning()&&button==0&&menu.getCarried().isEmpty()&&!input().isEmpty()){
            for(int i=0;i<2;i++)if(contains(mx,my,179,53+i*54,267,45)){selected=i;refresh();return true;}
        }
        if(assembly()){
            var carried=Lingchuan.module(menu.getCarried());
            for(int i=0;i<Lingchuan.ABILITIES.size();i++){
                if(!contains(mx,my,BlackDogWorkstations.optionX(i)-2,BlackDogWorkstations.optionY(i)-2,20,20))continue;
                if(button==1&&menu.getCarried().isEmpty()&&!attachment(i).isEmpty())send(200+i);
                if(button==0&&attachment(i).isEmpty()&&(menu.getCarried().isEmpty()||Lingchuan.attachment(i).equals(carried)))send(300+i);
                return true;
            }
            if(button==0&&carried!=null&&!carried.ability().isEmpty()){
                int i=carried.slot();
                if(contains(mx,my,BlackDogWorkstations.PART_X[i]<200?11:368,BlackDogWorkstations.PART_Y[i]-7,81,31)){
                    send(300+Lingchuan.ABILITIES.indexOf(carried.ability()));return true;
                }
            }
        }
        if(button==0&&menu.getCarried().isEmpty()&&(assembly()&&contains(mx,my,177,30,106,143)
                ||shownKind.equals("lc_armor_charger")&&contains(mx,my,65,35,170,155))){rotating=true;return true;}
        return super.mouseClicked(mx,my,button);
    }
    @Override public boolean mouseDragged(double mx,double my,int button,double dx,double dy){
        if(rotating){modelYaw+=(float)(dx/uiScale)*1.5f;return true;}
        return super.mouseDragged(mx/uiScale,my/uiScale,button,dx/uiScale,dy/uiScale);
    }
    @Override public boolean mouseReleased(double mx,double my,int button){
        if(rotating){rotating=false;return true;}
        return super.mouseReleased(mx/uiScale,my/uiScale,button);
    }
    void reviewConnect(int ability){
        int part=Lingchuan.attachment(ability).slot();
        for(var slot:menu.slots)if(slot.index>=23&&slot.getItem().is(CatalogueContent.item(Lingchuan.attachment(ability).key()))){
            minecraft.gameMode.handleInventoryMouseClick(menu.containerId,slot.index,0,net.minecraft.world.inventory.ClickType.PICKUP,minecraft.player);break;
        }
        mouseClicked((leftPos+BlackDogWorkstations.PART_X[part]+8)*uiScale,(topPos+BlackDogWorkstations.PART_Y[part]+8)*uiScale,0);
    }
    void reviewDetach(int ability){mouseClicked((leftPos+BlackDogWorkstations.optionX(ability)+8)*uiScale,(topPos+BlackDogWorkstations.optionY(ability)+8)*uiScale,1);}
    void reviewEnhance(){enhance.onPress();}
}
