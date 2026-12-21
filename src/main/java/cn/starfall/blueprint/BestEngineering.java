package cn.starfall.blueprint;

import java.util.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.*;

/** First Best engineering loop. Final assemblies require an actual, qualified operator. */
public final class BestEngineering {
    public static final DeferredBlock<BestWorkbenchBlock> WORKBENCH=StarfallBlueprint.BLOCKS.register("best_workbench",()->new BestWorkbenchBlock(BlockBehaviour.Properties.of().noOcclusion().strength(3f).requiresCorrectToolForDrops()));
    public static final DeferredItem<BlockItem> WORKBENCH_ITEM=StarfallBlueprint.ITEMS.registerSimpleBlockItem(WORKBENCH);
    public static final DeferredHolder<MenuType<?>,MenuType<BestWorkbenchMenu>> MENU=StarfallBlueprint.MENUS.register("best_workbench",()->new MenuType<>(BestWorkbenchMenu::new,net.minecraft.world.flag.FeatureFlags.DEFAULT_FLAGS));
    private static final String RESEARCH="BestEngineeringResearch";
    private static final String LIGHT_MOBILITY="BestLightMobility";
    private static final String DIAGNOSTICS="BestDiagnostics";
    private static final ResourceLocation ASSIST=StarfallBlueprint.id("best_walking_assist");
    private static final ResourceLocation STRIDE_ASSIST=StarfallBlueprint.id("best_stride_assist");
    public static void initialize(){}
    public static int researchLevel(Player player){return 3;}
    public static boolean hasLightMobility(Player player){return true;}
    public static boolean hasDiagnostics(Player player){return true;}
    public static boolean hasMechOperation(Player player){return true;}
    public static void clonePlayer(PlayerEvent.Clone event){
        event.getEntity().getPersistentData().put("BestModuleKnowledge",event.getOriginal().getPersistentData().getCompound("BestModuleKnowledge").copy());
        event.getEntity().getPersistentData().putInt(RESEARCH,researchLevel(event.getOriginal()));
        event.getEntity().getPersistentData().putBoolean(LIGHT_MOBILITY,hasLightMobility(event.getOriginal()));
        event.getEntity().getPersistentData().putBoolean(DIAGNOSTICS,hasDiagnostics(event.getOriginal()));
        event.getEntity().getPersistentData().putBoolean("BestMechOperation",hasMechOperation(event.getOriginal()));
    }
    public static Component actionLabelComponent(int action){if(action==26)return Component.translatable("ui.starfall_blueprint.best_unavailable");if(action==30)return Component.literal("升至钻石级");if(action==31)return Component.literal("升至下界合金级");if(BestMechAssembly.handles(action))return BestMechAssembly.label(action);return action>=13&&action<=28?Component.translatable("message.starfall_blueprint.best_action_"+action):Component.literal(actionLabel(action));}
    public static Component actionCostComponent(int action){if(action==26)return Component.translatable("ui.starfall_blueprint.best_unavailable");return action>=13&&action<=28?Component.translatable("message.starfall_blueprint."+switch(action){case 13->"best_diagnostics_cost";case 14->"best_diagnostic_tool_cost";case 15->"best_isolate_cost";case 16->"best_connect_cost";case 17->"best_mech_learning_cost";case 19->"best_mech_radiator_cost";case 20->"best_mech_drive_cost";case 21->"best_mech_drill_arm_cost";case 22->"best_mech_excavator_arm_cost";case 23->"best_mech_reinforced_body_cost";case 24->"best_mech_generator_core_cost";case 25->"best_mech_cruise_wheels_cost";case 27->"best_mech_heavy_drill_arm_cost";case 28->"best_mech_heavy_excavator_arm_cost";default->"best_mech_assembly_cost";}):Component.literal(actionCost(action));}
    public static String actionLabel(int action){if(action>=13&&action<=28)return actionLabelComponent(action).getString();return switch(action){case 0->"基础工务";case 1->"工程钻切";case 2->"装配轻型助力骨架";case 3->"装配工程钻切器";case 4->"维修主手装备";case 5->"野外整备";case 6->"装配便携整备包";case 7->"冷却主手装备";case 8->"轻载通行";case 9->"装配跨步组件";case 10->"安装主手骨架组件";case 11->"切换主手骨架跨步档";case 12->"拆回主手骨架组件";default->"未知操作";};}
    public static String actionCost(int action){if(action>=13&&action<=28)return actionCostComponent(action).getString();return switch(action){case 0->"普通钢×2、基础控制板×1";case 1->"承相结构嵌材×1、导相铜复材板×1";case 2->"普通钢×4、承相结构嵌材×2、基础控制板×1、钢制固定件×2";case 3->"普通钢×3、导相铜复材板×2、钻石磨头×1、基础控制板×1";case 4->"普通钢×1，恢复主手装备200点工务耐久";case 5->"承相结构嵌材×2、导相铜复材板×1、基础控制板×1";case 6->"普通钢×3、钢制固定件×2、陶瓷护套×1、基础控制板×1";case 7->"水桶×1，返还空桶；主手装备降温400";case 8->"承相结构嵌材×2、导相铜复材板×1、基础控制板×1；在工位装配、安装、切档与拆回";case 9->"普通钢×4、承相结构嵌材×2、钢制固定件×2、基础控制板×1";case 10->"跨步组件×1；主手持未安装骨架，安装后默认关闭";case 11->"免费；主手持已安装骨架；持续地面跨步档站立也耗能";case 12->"返还跨步组件×1；主手持已安装骨架，需背包空间";default->"";};}
    public static Map<String,Integer> cost(int action){return switch(action){case 0->Map.of("steel",2,"board",1);case 1->Map.of("load",1,"conductor",1);case 2->Map.of("steel",4,"load",2,"board",1,"steel_fix",2);case 3->Map.of("steel",3,"conductor",2,"head",1,"board",1);case 4->Map.of("steel",1);case 5->Map.of("load",2,"conductor",1,"board",1);case 6->Map.of("steel",3,"steel_fix",2,"sheath",1,"board",1);case 7->Map.of("minecraft:water_bucket",1);case 8->Map.of("load",2,"conductor",1,"board",1);case 9->Map.of("steel",4,"load",2,"steel_fix",2,"board",1);case 10->Map.of("best_stride_module",1);case 13->Map.of("load",1,"conductor",2,"board",1);case 14->Map.of("steel",2,"conductor",1,"sensor",1,"board",1,"sheath",1);case 17->Map.of("load",4,"conductor",4,"sensor",2,"board",2);case 18->Map.of("ore",1,"minecraft:iron_block",12,"minecraft:copper_block",6,"board",8,"minecraft:piston",4,"minecraft:redstone_block",2);case 19->Map.of("steel",6,"conductor",4,"sheath",4,"steel_fix",4);case 20->Map.of("steel",8,"load",4,"conductor",4,"board",2,"steel_fix",4);case 21->Map.of("steel",8,"conductor",4,"head",2,"board",1,"steel_fix",4);case 22->Map.of("steel",8,"load",4,"conductor",2,"steel_fix",4,"sheath",2);case 23->Map.of("steel",24,"load",12,"conductor",8,"steel_fix",16,"sheath",8);case 24->Map.of("steel",16,"load",8,"conductor",8,"board",4,"sheath",8,"steel_fix",8);case 25->Map.of("steel",12,"load",6,"conductor",4,"steel_fix",8,"sheath",4);case 28->Map.of("steel",16,"load",8,"conductor",4,"steel_fix",8,"sheath",4,"head",2);case 27->Map.of("steel",24,"load",12,"conductor",8,"head",8,"board",4,"steel_fix",12,"sheath",8);case 30->Map.of("minecraft:diamond",3,"steel",2);case 31->Map.of("minecraft:netherite_ingot",1,"load",2);default->Map.of();};}
    private static boolean diagnosticFail(Player player,String key){player.displayClientMessage(Component.translatable("message.starfall_blueprint."+key),true);return false;}
    private static boolean fail(Player player,String text){player.displayClientMessage(Component.literal(text),true);return false;}
    public record Knowledge(int researchLevel, boolean lightMobility, boolean diagnostics, boolean mechOperation) {

        public static Knowledge of(Player player) { return new Knowledge(BestEngineering.researchLevel(player), hasLightMobility(player), hasDiagnostics(player), hasMechOperation(player)); }
    }
    public enum Status { READY, ALREADY_LEARNED, PREREQUISITE, MATERIALS, TARGET, SPACE, INVALID }
    public record MaterialRequirement(ItemStack item, int required, int available) {}
    public record Preview(Status status, Component reason, List<MaterialRequirement> materials) {
        public boolean executable() { return status == Status.READY; }
    }
    private record Plan(Preview preview, List<ItemStack> inventory, int nextLevel) {}
    /** Read-only: all inventory/equipment simulation uses copies; never learns, commits or sends messages. */
    public static Preview preview(Player player, int action) { if(BestMechAssembly.handles(action))return BestMechAssembly.preview(player,action,BestMechAssembly.knowledgeMask(player)); return preview(player, action, Knowledge.of(player)); }
    /** Client menus pass their synchronized knowledge; the server always derives its own knowledge. */
    public static Preview preview(Player player, int action, Knowledge knowledge) { return preview(player.getInventory(), action, knowledge); }
    public static Preview preview(Inventory inventory, int action, Knowledge knowledge) { if(BestMechAssembly.handles(action))return BestMechAssembly.preview(inventory.player,action,BestMechAssembly.knowledgeMask(inventory.player)); return plan(inventory, action, knowledge).preview(); }
    private static Plan rejected(Status status, String reason, List<MaterialRequirement> materials) {
        return new Plan(new Preview(status, Component.translatable("ui.starfall_blueprint.best_" + reason), materials), List.of(), 0);
    }
    private static Plan plan(Inventory inventory, int action, Knowledge knowledge) {
        List<MaterialRequirement> materials = new ArrayList<>();
        for (var input : cost(action).entrySet().stream().sorted(Map.Entry.comparingByKey()).toList()) {
            int available = 0;
            for (int i = 0; i < 36; i++) {
                ItemStack stack = inventory.getItem(i);
                if (CatalogueContent.matches(input.getKey(), stack) && usableMaterial(stack)) available += stack.getCount();
            }
            materials.add(new MaterialRequirement(CatalogueContent.stack(input.getKey(), 1), input.getValue(), available));
        }
        materials = List.copyOf(materials);
        if(action<0||action>31||action==26||action==29)return rejected(Status.INVALID,"unavailable",materials);
        knowledge=new Knowledge(3,true,true,true);
        int learned=knowledge.researchLevel();
        int nextLevel=switch(action){case 0->1;case 1->2;case 5->3;default->0;};
        if((nextLevel>0&&learned>=nextLevel)||(action==8&&knowledge.lightMobility())
                ||(action==13&&knowledge.diagnostics())||(action==17&&knowledge.mechOperation()))
            return rejected(Status.ALREADY_LEARNED,"already_learned",materials);
        if(action>=17&&(learned<3||!knowledge.diagnostics()||!knowledge.lightMobility()||(action>=18&&!knowledge.mechOperation())))
            return rejected(Status.PREREQUISITE,action>=18?"requires_mech":"requires_mech_basics",materials);
        int required=switch(action){case 1,2,4,7->1;case 3,5->2;case 6,8,9,10,11,12,13,14,15,16->3;default->0;};
        if(learned<required)return rejected(Status.PREREQUISITE,"requires_research_"+required,materials);
        if(action>=9&&action<=12&&!knowledge.lightMobility())return rejected(Status.PREREQUISITE,"requires_light",materials);
        if(action>=14&&!knowledge.diagnostics())return rejected(Status.PREREQUISITE,"requires_diagnostics",materials);
        ItemStack held=inventory.getItem(inventory.selected);

        if(action==30||action==31){
            int targetTier=action==30?ToolTierUpgrades.DIAMOND:ToolTierUpgrades.NETHERITE;
            if(!ToolTierUpgrades.canUpgradeTo(held,targetTier))
                return new Plan(new Preview(Status.TARGET,Component.literal(action==30?"主手需持铁级钻切器、采样镐、骨架或工程臂":"主手需持钻石级钻切器、采样镐、骨架或工程臂"),materials),List.of(),0);
        }
        if(action==15||action==16){
            if(!BestEquipment.isEquipment(held))return rejected(Status.TARGET,"target_equipment",materials);
            if(action==15&&BestEquipment.isIsolated(held))return rejected(Status.TARGET,"already_isolated",materials);
            if(action==16&&!BestEquipment.isIsolated(held))return rejected(Status.TARGET,"already_connected",materials);
        }
        if(action>=10&&action<=12){
            if(!held.is(CatalogueContent.item("best_frame")))return rejected(Status.TARGET,"target_frame",materials);
            boolean installed=BestEquipment.strideInstalled(held);
            if(action==10&&installed)return rejected(Status.TARGET,"already_installed",materials);
            if(action!=10&&!installed)return rejected(Status.TARGET,"not_installed",materials);
        }
        if(action==4&&(!BestEquipment.isEquipment(held)||BestEquipment.wear(held)==0))return rejected(Status.TARGET,"target_worn",materials);
        if(action==7&&(!BestEquipment.isEquipment(held)||BestEquipment.heat(held)==0))return rejected(Status.TARGET,"target_hot",materials);
        if((action==4||action==7)&&held.is(CatalogueContent.item("best_cutter"))&&learned<2)return rejected(Status.PREREQUISITE,"requires_research_2",materials);
        List<ItemStack> plan=new ArrayList<>();for(int i=0;i<36;i++)plan.add(inventory.getItem(i).copy());
        for(var input:cost(action).entrySet()){
            int need=input.getValue();
            for(ItemStack stack:plan)if(CatalogueContent.matches(input.getKey(),stack)&&usableMaterial(stack)){
                int n=Math.min(need,stack.getCount());stack.shrink(n);need-=n;if(need==0)break;
            }
            if(need>0)return rejected(Status.MATERIALS,"missing_materials",materials);
        }

        if(action==2||action==3||action==6||action==9||action==14||(action>=18&&action<=28)){
            String output=switch(action){case 2->"best_frame";case 3->"best_cutter";case 6->"best_service_kit";case 9->"best_stride_module";case 14->"best_diagnostic_tool";case 19->"best_mech_radiator";case 20->"best_mech_drive";case 21->"best_mech_drill_arm";case 22->"best_mech_excavator_arm";case 23->"best_mech_reinforced_body";case 24->"best_mech_generator_core";case 25->"best_mech_cruise_wheels";case 27->"best_mech_heavy_drill_arm";case 28->"best_mech_heavy_excavator_arm";default->"best_mech";};
            ItemStack out=action==18?BestMechItem.starterEngineeringStack():CatalogueContent.stack(output,1);
            if(!insert(plan,out))return rejected(Status.SPACE,"space_output",materials);
        }
        if(action==4){ItemStack repaired=plan.get(inventory.selected);BestEquipment.setWear(repaired,Math.max(0,BestEquipment.wear(repaired)-200));}
        if(action==7){
            if(!insert(plan,new ItemStack(Items.BUCKET)))return rejected(Status.SPACE,"space_bucket",materials);
            BestEquipment.cool(plan.get(inventory.selected),400);
        }
        if(action==12&&!insert(plan,CatalogueContent.stack("best_stride_module",1)))return rejected(Status.SPACE,"space_module",materials);
        if(action>=10&&action<=12){
            ItemStack changed=plan.get(inventory.selected);
            var data=CatalogueEquipment.getData(changed);
            data.putBoolean("BestStrideInstalled",action!=12);
            data.putBoolean("BestStrideEnabled",action==11&&!data.getBoolean("BestStrideEnabled"));
            CatalogueEquipment.setData(changed,data);
        }
        if(action==30||action==31){
            int targetTier=action==30?ToolTierUpgrades.DIAMOND:ToolTierUpgrades.NETHERITE;
            if(!ToolTierUpgrades.canUpgradeTo(held,targetTier))
                return new Plan(new Preview(Status.TARGET,Component.literal(action==30?"主手需持铁级钻切器、采样镐、骨架或工程臂":"主手需持钻石级钻切器、采样镐、骨架或工程臂"),materials),List.of(),0);
        }
        if(action==15||action==16){
            ItemStack changed=plan.get(inventory.selected);
            var data=CatalogueEquipment.getData(changed);data.putBoolean("BestBatteryIsolated",action==15);CatalogueEquipment.setData(changed,data);
        }
        if(action==30||action==31){
            ToolTierUpgrades.applyTier(plan.get(inventory.selected),action==30?ToolTierUpgrades.DIAMOND:ToolTierUpgrades.NETHERITE);
        }
        return new Plan(new Preview(Status.READY,Component.translatable("ui.starfall_blueprint.best_ready"),materials),plan,nextLevel);
    }
    /** Server-authoritative validation and atomic commit of the same plan used by previews. */
    public static boolean perform(Player player,int action){
        if(BestMechAssembly.handles(action))return BestMechAssembly.perform(player,action);
        if(player.level().isClientSide||action<0||action>31||action==26||action==29)return false;
        String progression=Progression.bestId(action);
        if(progression!=null)return Progression.learn(player,progression);
        Inventory inventory=player.getInventory();
        Plan transaction=plan(inventory,action,Knowledge.of(player));
        if(!transaction.preview().executable()){
            player.displayClientMessage(transaction.preview().reason(),true);
            return false;
        }
        List<ItemStack> plan=transaction.inventory();
        int nextLevel=transaction.nextLevel();
        for(int i=0;i<36;i++)inventory.setItem(i,plan.get(i));
        if(nextLevel>0)player.getPersistentData().putInt(RESEARCH,nextLevel);
        if(action==8)player.getPersistentData().putBoolean(LIGHT_MOBILITY,true);
        if(action==13)player.getPersistentData().putBoolean(DIAGNOSTICS,true);
        if(action==17)player.getPersistentData().putBoolean("BestMechOperation",true);
        inventory.setChanged();player.inventoryMenu.broadcastChanges();player.containerMenu.broadcastChanges();
        if(action==30||action==31){player.displayClientMessage(Component.literal(action==30?"主手装备已升级至钻石级":"主手装备已升级至下界合金级"),true);return true;}
        if(action>=13){player.displayClientMessage(Component.translatable("message.starfall_blueprint."+switch(action){case 13->"best_diagnostics_learned";case 14->"best_diagnostic_assembled";case 15->"best_battery_isolated";case 16->"best_battery_connected";case 17->"best_mech_learned";case 19->"best_mech_radiator_assembled";case 20->"best_mech_drive_assembled";case 21->"best_mech_drill_arm_assembled";case 22->"best_mech_excavator_arm_assembled";case 23->"best_mech_reinforced_body_assembled";case 24->"best_mech_generator_core_assembled";case 25->"best_mech_cruise_wheels_assembled";case 27->"best_mech_heavy_drill_arm_assembled";case 28->"best_mech_heavy_excavator_arm_assembled";default->"best_mech_assembled";}),true);return true;}
        player.displayClientMessage(Component.literal(nextLevel>0||action==8?"已掌握："+actionLabel(action).replace("",""):action==4?"维修完成；电量与温度保持原状":action==7?"冷却完成；已返还空桶":action==6?"整备包装配完成；主手持包、副手持受损装备右键维修":action==9?"跨步组件装配完成":action==10?"组件安装完成；跨步档已关闭":action==11?"持续地面跨步档："+(BestEquipment.strideEnabled(player.getMainHandItem())?"开启，站立也耗能":"关闭"):action==12?"组件已拆回；骨架电热与耐久保持原状":"装配完成；请用已充电的工具能匣补能"),true);
        return true;
    }
    private static boolean insert(List<ItemStack> plan,ItemStack output){
        for(ItemStack stack:plan)if(ItemStack.isSameItemSameComponents(stack,output)&&stack.getCount()<stack.getMaxStackSize()){
            int count=Math.min(output.getCount(),stack.getMaxStackSize()-stack.getCount());stack.grow(count);output.shrink(count);if(output.isEmpty())return true;
        }
        for(int i=0;i<plan.size();i++)if(plan.get(i).isEmpty()){plan.set(i,output);return true;}
        return false;
    }
    private static boolean usableMaterial(ItemStack stack){
        if(stack.isDamageableItem()&&stack.getDamageValue()>=stack.getMaxDamage())return false;
        return !stack.has(CatalogueContent.QUALITY.get())||MaterialQuality.of(stack).contamination()==0;
    }
    public static void playerTick(PlayerTickEvent.Post event){tickPlayer(event.getEntity());}
    public static void tickPlayer(Player player){
        if(player.level().isClientSide)return;
        ItemStack frame=player.getItemBySlot(EquipmentSlot.LEGS);
        boolean strideMode=BestEquipment.strideEnabled(frame);
        boolean stride=strideMode&&hasLightMobility(player)&&researchLevel(player)>=3&&player.isAlive()&&!player.isSpectator()&&player.onGround()&&!player.isInWater()&&!player.isInLava()&&!player.isPassenger()&&!player.getAbilities().flying&&!player.isFallFlying()&&!player.isShiftKeyDown()&&!player.isSprinting()&&BestEquipment.ready(frame,24);
        var stepHeight=player.getAttribute(Attributes.STEP_HEIGHT);
        if(stride){
            BestEquipment.spend(frame,24,4);
            recordFrameWork(frame);
            if(BestEquipment.ready(frame,24)){
                if(stepHeight!=null&&!stepHeight.hasModifier(STRIDE_ASSIST))stepHeight.addTransientModifier(new AttributeModifier(STRIDE_ASSIST,0.4,AttributeModifier.Operation.ADD_VALUE));
            }else if(stepHeight!=null)stepHeight.removeModifier(STRIDE_ASSIST);
        }else if(stepHeight!=null)stepHeight.removeModifier(STRIDE_ASSIST);
        boolean assist=!strideMode&&frame.is(CatalogueContent.item("best_frame"))&&researchLevel(player)>=1&&player.isSprinting()&&player.onGround()&&!player.isInWater()&&!player.isPassenger()&&!player.getAbilities().flying&&BestEquipment.ready(frame,16);
        var speed=player.getAttribute(Attributes.MOVEMENT_SPEED);
        if(assist){
            BestEquipment.spend(frame,16,6);
            recordFrameWork(frame);
            if(speed!=null&&!speed.hasModifier(ASSIST))speed.addTransientModifier(new AttributeModifier(ASSIST,0.15,AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }else if(speed!=null)speed.removeModifier(ASSIST);
        if(player.tickCount%20==0){
            ItemStack shown=BestEquipment.isEquipment(player.getMainHandItem())?player.getMainHandItem():frame;
            if(BestEquipment.isEquipment(shown)){
                String knowledge="";
                player.displayClientMessage(Component.literal(BestEquipment.status(shown)+knowledge),true);
            }
        }
    }
    private static void recordFrameWork(ItemStack frame){
        var data=CatalogueEquipment.getData(frame);int ticks=data.getInt("BestWorkTicks")+1;
        if(ticks>=100){ticks=0;BestEquipment.setWear(frame,BestEquipment.wear(frame)+1);data=CatalogueEquipment.getData(frame);}
        data.putInt("BestWorkTicks",ticks);CatalogueEquipment.setData(frame,data);
    }
    public static void breakSpeed(PlayerEvent.BreakSpeed event){
        var player=event.getEntity();var stack=player.getMainHandItem();
        if(stack.is(CatalogueContent.item("best_cutter"))&&(researchLevel(player)<2||!BestEquipment.ready(stack,256)))event.setNewSpeed(0);
    }
    public static void breakBlock(BlockEvent.BreakEvent event){
        var player=event.getPlayer();if(player==null)return;
        if(player.getMainHandItem().is(CatalogueContent.item("best_cutter"))&&(researchLevel(player)<2||!BestEquipment.ready(player.getMainHandItem(),256))){event.setCanceled(true);fail(player,"钻切器未就绪：请检查电量、温度与耐久");}
    }
}
