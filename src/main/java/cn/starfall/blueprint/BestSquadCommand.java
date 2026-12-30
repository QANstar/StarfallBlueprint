package cn.starfall.blueprint;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import java.util.ArrayList;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** Operator-only staging. No placement rules, loot, world features or automatic reinforcements. */
@EventBusSubscriber(modid=StarfallBlueprint.ID)
public final class BestSquadCommand {
    private BestSquadCommand() {}
    @SubscribeEvent public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("best_squad").requires(source->source.hasPermission(2))
                .then(Commands.argument("origin",BlockPosArgument.blockPos())
                        .executes(ctx->spawn(ctx.getSource(),BlockPosArgument.getLoadedBlockPos(ctx,"origin"),3))
                        .then(Commands.argument("saws",IntegerArgumentType.integer(3,6))
                                .executes(ctx->spawn(ctx.getSource(),BlockPosArgument.getLoadedBlockPos(ctx,"origin"),IntegerArgumentType.getInteger(ctx,"saws"))))));
    }
    private record Slot(EntityType<? extends Mob> type,int x,int y,int z) {}
    private static int fail(CommandSourceStack src) {
        src.sendFailure(Component.translatable("commands.starfall_blueprint.squad.failed"));return 0;
    }
    private static int spawn(CommandSourceStack src,BlockPos origin,int count) {
        var level=src.getLevel();
        if (level.getDifficulty()==Difficulty.PEACEFUL) return fail(src);
        var slots=new ArrayList<Slot>();
        slots.add(new Slot(SalvageBot.SAPPER.get(),-2,0,0));
        slots.add(new Slot(VaultGuard.HAMMER.get(),2,0,0));
        slots.add(new Slot(BestLegion.ENTITIES.get(BestLegion.Kind.RIVET_GUARD).get(),0,0,-3));
        slots.add(new Slot(BestLegion.ENTITIES.get(BestLegion.Kind.RECON_WING).get(),0,4,0));
        for(int i=0;i<count;i++) slots.add(new Slot(BestLegion.ENTITIES.get(BestLegion.Kind.SAW_SPIDER).get(),2*i-count+1,0,3));
        var group=UUID.randomUUID();
        var members=new ArrayList<Mob>();
        for(var slot:slots) {
            BlockPos pos=origin.offset(slot.x,slot.y,slot.z);
            if (!level.hasChunksAt(pos.offset(-1,-1,-1),pos.offset(1,2,1)) || level.isOutsideBuildHeight(pos.below())
                    || level.isOutsideBuildHeight(pos.above()) || !level.getWorldBorder().isWithinBounds(pos)
                    || src.getPlayer()!=null && !level.mayInteract(src.getPlayer(),pos)) return fail(src);
            if (slot.y==0 && !level.getBlockState(pos.below()).isFaceSturdy(level,pos.below(),Direction.UP)) return fail(src);
            var unit=slot.type.create(level);
            if (unit==null) return fail(src);
            Vec3 at=Vec3.atBottomCenterOf(pos);unit.moveTo(at.x,at.y,at.z,0,0);
            var box=unit.getBoundingBox();
            if (!level.noCollision(unit,box) || level.containsAnyLiquid(box) || !level.getEntities(unit,box,e->!e.isSpectator()).isEmpty()) return fail(src);
            BestSquad.assign(unit,group,at);members.add(unit);
        }
        int added=0;
        for(var unit:members) {
            if (!level.addFreshEntity(unit)) {
                for(int i=0;i<added;i++) members.get(i).discard();
                return fail(src);
            }
            added++;
        }
        src.sendSuccess(()->Component.translatable("commands.starfall_blueprint.squad.spawned",members.size(),count),true);
        return added;
    }
}
