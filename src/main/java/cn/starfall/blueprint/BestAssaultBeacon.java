package cn.starfall.blueprint;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.registries.*;

/** Empty hand: server-issued preview, then confirmation. Sneak cycles tiers or arms cancellation. */
final class BestAssaultBeacon extends Block {
    static final DeferredBlock<BestAssaultBeacon> BLOCK=StarfallBlueprint.BLOCKS.register("best_assault_beacon",BestAssaultBeacon::new);
    static final DeferredItem<BlockItem> ITEM=StarfallBlueprint.ITEMS.registerSimpleBlockItem(BLOCK);
    static void register() {}
    private BestAssaultBeacon() { super(Properties.of().strength(4,30).lightLevel(s->10).pushReaction(PushReaction.BLOCK)); }
    private record Preview(BlockPos pos,int tier,long seed,long until) {}
    private static final Map<ServerPlayer,Preview> previews=new WeakHashMap<>();
    static Component tier(int n) { return Component.translatable("assault.tier."+n); }
    static void tell(ServerPlayer player,String key,Object... args) { player.sendSystemMessage(Component.translatable("assault."+key,args)); }
    private static void preview(ServerPlayer p,BlockPos pos,int tier) {
        var w=p.serverLevel();long seed=w.random.nextLong();var plan=BestAssaultWave.plan(tier,seed);
        previews.put(p,new Preview(pos.immutable(),tier,seed,w.getGameTime()+300));
        var order=Component.empty();var types=new LinkedHashSet<BestAssaultWave.Unit>();
        for(var wave:plan) {
            if (!types.isEmpty()) order.append(" → ");order.append(wave.label());types.addAll(wave.roster(tier));
        }
        var names=Component.empty();int i=0;
        for(var type:types) { if (i++>0) names.append(" / ");names.append(type.type().getDescription()); }
        tell(p,"preview",tier(tier),plan.size(),tier*2,BestAssault.get(w).cleared(p),order,names);
        tell(p,"reward."+tier);tell(p,"confirm");
    }
    @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit) {
        if (player instanceof ServerPlayer p && level instanceof ServerLevel w) {
            if (w.dimension()!=Level.OVERWORLD || !p.mayBuild() || !w.mayInteract(p,pos)) { tell(p,"denied");return InteractionResult.FAIL; }
            var data=BestAssault.get(w);var menu=previews.get(p);
            if (data.control(w,pos,p)) { previews.remove(p);return InteractionResult.SUCCESS; }
            boolean fresh=menu!=null && menu.pos.equals(pos) && w.getGameTime()<menu.until;
            if (!fresh || p.isShiftKeyDown()) preview(p,pos,fresh?menu.tier%3+1:1);
            else { previews.remove(p);data.start(w,pos,p,menu.tier,menu.seed); }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
    @Override protected void onRemove(BlockState state,Level level,BlockPos pos,BlockState next,boolean moving) {
        if (level instanceof ServerLevel w && !next.is(this)) BestAssault.get(w).cancel(w,pos);
        super.onRemove(state,level,pos,next,moving);
    }
}
