package cn.starfall.blueprint.test;

import cn.starfall.blueprint.*;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.*;
import net.minecraft.server.network.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("starfall_blueprint_mech_assembly")
@PrefixGameTestTemplate(false)
public final class BestMechAssemblyGameTests {
    private static ServerPlayer player(GameTestHelper h){
        var profile=new GameProfile(UUID.randomUUID(),"AssemblyTest");var p=new ServerPlayer(h.getLevel().getServer(),h.getLevel(),profile,ClientInformation.createDefault());
        var connection=new Connection(PacketFlow.SERVERBOUND);new EmbeddedChannel(connection);
        p.connection=new ServerGamePacketListenerImpl(h.getLevel().getServer(),connection,p,CommonListenerCookie.createInitial(profile,false)){@Override public void send(net.minecraft.network.protocol.Packet<?> packet){}};
        p.setGameMode(GameType.SURVIVAL);p.getPersistentData().putBoolean("BestMechOperation",true);p.getInventory().selected=0;return p;
    }
    private static ItemStack packed(String id,int energy,float health,int mask){var s=CatalogueContent.stack(id,1);var t=new CompoundTag();t.putBoolean("Isolated",true);t.putInt("Energy",energy);t.putFloat("Health",health);t.putInt("Wear",90);t.putInt("UpgradeMask",mask);t.putUUID("MechId",UUID.randomUUID());BestMechItem.setState(s,t);return s;}
    private static void grant(ServerPlayer p,String...keys){var t=p.getPersistentData().getCompound("BestModuleKnowledge").copy();for(String k:keys)t.putBoolean(k,true);p.getPersistentData().put("BestModuleKnowledge",t);}
    private static void materials(ServerPlayer p,int recipe){for(var c:BestMechAssembly.RECIPES.get(recipe).cost().entrySet())p.getInventory().add(CatalogueContent.stack(c.getKey(),c.getValue()));}
    private static int count(ServerPlayer p,String key){return p.getInventory().items.stream().filter(s->CatalogueContent.matches(key,s)).mapToInt(ItemStack::getCount).sum();}
    private static ItemStack craft(GameTestHelper h, String output, ItemStack... stacks) {
        var slots = new ArrayList<>(Arrays.asList(stacks));
        while (slots.size() < 9) slots.add(ItemStack.EMPTY);
        var input = CraftingInput.of(3, 3, slots);
        var recipes = h.getLevel().getRecipeManager().getRecipesFor(RecipeType.CRAFTING, input, h.getLevel());
        h.assertTrue(recipes.size() == 1, "Unique workbench recipe for " + output);
        var result = recipes.getFirst().value().assemble(input, h.getLevel().registryAccess());
        h.assertTrue(CatalogueContent.matches(output, result) && result.getCount()==1, "Single output: " + output);
        return result;
    }
    @GameTest(template="empty")
    public static void firstRawMeteorStartsEngineeringAndAllChassisCoexist(GameTestHelper h) {
        var p = player(h);
        p.getPersistentData().remove("BestMechOperation");
        var inv = p.getInventory();
        for (int i=0;i<9;i++) inv.add(craft(h,"board",new ItemStack(Items.GLASS),new ItemStack(Items.COPPER_INGOT),
                new ItemStack(Items.REDSTONE),new ItemStack(Items.PAPER)));
        var bench = craft(h,"best_workbench",inv.getItem(0).split(1),new ItemStack(Items.CRAFTING_TABLE),
                new ItemStack(Items.COPPER_INGOT),new ItemStack(Items.COPPER_INGOT),new ItemStack(Items.IRON_INGOT),
                new ItemStack(Items.IRON_INGOT),new ItemStack(Items.IRON_INGOT),new ItemStack(Items.IRON_INGOT));
        h.setBlock(new net.minecraft.core.BlockPos(1,1,1),((net.minecraft.world.item.BlockItem)bench.getItem()).getBlock());
        inv.add(new ItemStack(Items.IRON_BLOCK,12));
        inv.add(new ItemStack(Items.COPPER_BLOCK,6));
        inv.add(new ItemStack(Items.REDSTONE_BLOCK,2));
        inv.add(new ItemStack(Items.PISTON,4));
        h.assertTrue(!BestEngineering.perform(p,18) && count(p,"minecraft:iron_block")==12,"No chassis without raw meteor");
        inv.add(new ItemStack(StarfallBlueprint.RAW.get()));
        h.assertTrue(BestEngineering.perform(p,18) && count(p,"best_mech")==1 && inv.items.stream().filter(s->!s.isEmpty()).count()==1,"One raw meteor and starter materials suffice");
        h.assertTrue(!BestEngineering.perform(p,54),"Combat requires advanced parts");
        materials(p,14);
        h.assertTrue(BestEngineering.perform(p,54) && count(p,"best_combat_mech")==1,"Combat assembly");
        h.assertTrue(!BestEngineering.perform(p,55),"Two chassis cannot substitute for materials");
        materials(p,15);
        h.assertTrue(BestEngineering.perform(p,55) && count(p,"best_universal_mech")==1 && count(p,"best_mech")==1 && count(p,"best_combat_mech")==1,"Both previous chassis remain");
        h.succeed();
    }
    @GameTest(template="empty",timeoutTicks=100)
    public static void universalUsesOnlyListedMaterials(GameTestHelper h) {
        var p = player(h);
        materials(p,15);
        var preview = BestEngineering.preview(p,55);
        h.assertTrue(preview.executable() && preview.materials().size()==9, "Only nine materials required");
        h.assertTrue(BestEngineering.perform(p,55), "Build directly without either chassis");
        h.assertTrue(count(p,"best_universal_mech")==1 && p.getInventory().items.stream().filter(s->!s.isEmpty()).count()==1, "Exactly one output and no leftover inputs");
        h.assertTrue(!BestEngineering.perform(p,55), "Cannot reuse the materials");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void universalPreservesExistingChassisAndRollsBackMissingParts(GameTestHelper h) {
        var p = player(h);
        var inv = p.getInventory();
        var engineering = packed("best_mech",1000,50,1);
        var combat = packed("best_combat_mech",2000,100,8);
        inv.setItem(0,engineering.copy());
        inv.setItem(1,combat.copy());
        materials(p,15);
        var missing = inv.items.stream().filter(s->CatalogueContent.matches("best_combat_confluence",s)).findFirst().orElseThrow().split(1);
        var before = inv.items.stream().map(ItemStack::copy).toList();
        h.assertTrue(!BestEngineering.perform(p,55), "Missing confluence assembly blocks manufacturing");
        for(int i=0;i<36;i++) h.assertTrue(ItemStack.matches(before.get(i),inv.getItem(i)), "No partial payment");
        inv.add(missing);
        h.assertTrue(BestEngineering.perform(p,55), "Restoring the assembly enables manufacturing");
        h.assertTrue(ItemStack.matches(engineering,inv.getItem(0)) && ItemStack.matches(combat,inv.getItem(1)), "Existing mechs keep their identity and equipment");
        var out = inv.items.stream().filter(s->CatalogueContent.matches("best_universal_mech",s)).findFirst().orElseThrow();
        var state = BestMechItem.state(out);
        h.assertTrue(state.getInt("Energy")==0 && state.getInt("Wear")==0 && state.getInt("UpgradeMask")==0, "Fresh chassis inherits no state");
        h.succeed();
    }

    @GameTest(template="empty",timeoutTicks=100)
    public static void finalsRequireKnowledgeAndConsumeRealIngredients(GameTestHelper h){
        for(int i=6;i<9;i++){
            var p=player(h);materials(p,i);
            var before=p.getInventory().items.stream().map(ItemStack::copy).toList();
            h.assertTrue(!BestMechAssembly.perform(p,40+i),"Final recipe requires its own knowledge");
            for(int slot=0;slot<36;slot++)h.assertTrue(ItemStack.matches(before.get(slot),p.getInventory().getItem(slot)),"Failure preserves all ingredients");
            grant(p,BestMechAssembly.KNOWLEDGE.get(i));
            h.assertTrue(BestMechAssembly.perform(p,40+i),"Final recipe accepts actual materials");
            h.assertTrue(count(p,BestMechAssembly.MODULES.get(i))==1,"Craft yields exactly one final component");
            h.assertTrue(!BestMechAssembly.perform(p,40+i),"Inputs cannot be consumed twice");
        }
        h.succeed();
    }
    @GameTest(template="empty",timeoutTicks=100)
    public static void finalsInstallIndependentlyAndPreserveState(GameTestHelper h){
        var p=player(h);grant(p,"zhenyuan","tianpu","changchuan");
        p.getInventory().setItem(0,packed("best_universal_mech",1000,250,0));
        for(int i=6;i<9;i++)p.getInventory().add(CatalogueContent.stack(BestMechAssembly.MODULES.get(i),1));
        for(int i=6;i<9;i++)h.assertTrue(BestMechAssembly.perform(p,100+i),"Each final component installs separately");
        var t=BestMechItem.state(p.getInventory().getItem(0));
        h.assertTrue(t.getInt("UpgradeMask")==448 && t.getInt("Energy")==1000 && t.getFloat("Health")==250 && t.getInt("Wear")==90,"Installing all finals preserves damage, energy and wear");
        h.assertTrue(!BestMechAssembly.perform(p,106),"Duplicate install fails");
        for(int i=8;i>=6;i--)h.assertTrue(BestMechAssembly.perform(p,120+i),"Each component can be removed independently");
        t=BestMechItem.state(p.getInventory().getItem(0));h.assertTrue(t.getInt("UpgradeMask")==0 && t.getInt("Energy")==1000 && t.getFloat("Health")<=250 && t.getInt("Wear")==90,"Removal cannot heal or reset resources");
        for(int i=6;i<9;i++)h.assertTrue(count(p,BestMechAssembly.MODULES.get(i))==1,"Each physical component is returned once");
        h.succeed();
    }

    @GameTest(template="empty",timeoutTicks=100)
    public static void full_health_armor_removal_and_reinstall_never_heals(GameTestHelper h){
        var p=player(h);grant(p,"combat_armor");p.getInventory().setItem(0,packed("best_combat_mech",0,350,16));
        h.assertTrue(BestMechAssembly.perform(p,124),"Full health armor may be removed");
        h.assertTrue(BestMechItem.state(p.getInventory().getItem(0)).getFloat("Health")==200,"Health scales down with reduced maximum");
        h.assertTrue(BestMechAssembly.perform(p,104),"Returned armor can be reinstalled");
        h.assertTrue(BestMechItem.state(p.getInventory().getItem(0)).getFloat("Health")==200,"Installing armor never heals absolute health");
        h.assertTrue(BestMechAssembly.perform(p,124),"Second removal succeeds");
        h.assertTrue(BestMechItem.state(p.getInventory().getItem(0)).getFloat("Health")<=200,"Repeated cycle cannot heal");h.succeed();
    }

}
