package cn.starfall.blueprint;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.network.PacketDistributor;

final class SpatialStrata {
    static BlockHitResult aim(ServerPlayer p,int level) {
        Vec3 eye=p.getEyePosition();
        var hit=p.serverLevel().clip(new ClipContext(eye,eye.add(p.getLookAngle().scale(28+6*level)),
                ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p));
        return hit.getType()==HitResult.Type.BLOCK ? hit : null;
    }
    record Selection(Direction normal, Map<BlockPos,BlockState> blocks, List<BlockPos> faces) {
        Selection shift(int step) {
            Map<BlockPos,BlockState> moved=new LinkedHashMap<>();
            blocks.forEach((pos,state)->moved.put(pos.relative(normal,step),state));
            return new Selection(normal,moved,faces.stream().map(pos->pos.relative(normal,step)).toList());
        }
    }

    static int drag(ServerPlayer p, Direction face, float pitch, float yaw, int level) {
        double vertical=pitch-p.getXRot();
        double horizontal=net.minecraft.util.Mth.wrapDegrees(p.getYRot()-yaw);
        // Project the outward normal onto the player's initial screen-right axis.
        double angle=Math.toRadians(yaw);
        double right=-Math.cos(angle)*face.getStepX()-Math.sin(angle)*face.getStepZ();
        double lateral=horizontal*(Math.abs(right)<.15 ? 1 : Math.signum(right));
        double amount=face.getAxis().isVertical() ? vertical*face.getStepY()
                : Math.abs(lateral)>Math.abs(vertical) ? lateral : vertical;
        int limit=8+level*4;
        return Math.clamp((int)Math.round(amount*.45),-limit,limit);
    }

    static void highlight(ServerPlayer p,Selection selection) {
        if (selection==null) return;
        PacketDistributor.sendToPlayer(p,new EsperNetworking.StrataPreview(selection.normal,selection.faces));
    }

    private static boolean clear(BlockState state) {
        return state.isAir() || state.is(Blocks.SHORT_GRASS) || state.is(Blocks.FERN);
    }

    static Selection select(ServerPlayer p,BlockHitResult face,int level,int radius) {
        if (face==null || !p.mayBuild() || !PlayerManual.allows(p,PlayerManual.ESPER)) return null;
        var w=p.serverLevel();
        Direction normal=face.getDirection();
        Direction u=normal.getAxis()==Direction.Axis.X ? Direction.SOUTH : Direction.EAST;
        Direction v=normal.getAxis()==Direction.Axis.Y ? Direction.SOUTH : Direction.UP;
        Map<BlockPos,BlockState> source=new LinkedHashMap<>();
        List<BlockPos> faces=new ArrayList<>();
        // Trace each column independently so steps and gaps do not invalidate the whole footprint.
        for (int i=-radius;i<=radius;i++) for(int j=-radius;j<=radius;j++) {
            var base=face.getBlockPos().relative(u,i).relative(v,j);
            int depth=0;
            for(int k=(i==0 && j==0 ? 0 : 2);k>=-2-level;k--) {
                var pos=base.relative(normal,k);
                if (!allowed(p,pos)) break;
                var state=w.getBlockState(pos);
                if (depth==0 && clear(state)) continue;
                if (state.isAir() || state.hasBlockEntity() || !state.getFluidState().isEmpty()
                        || state.getDestroySpeed(w,pos)<0 || !state.isCollisionShapeFullBlock(w,pos)
                        || state.getPistonPushReaction()!=net.minecraft.world.level.material.PushReaction.NORMAL) break;
                if (depth==0) {
                    var dest=pos.relative(normal);
                    if (!allowed(p,dest) || !clear(w.getBlockState(dest))
                            || !w.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,new AABB(dest)).isEmpty()) break;
                    faces.add(pos);
                }
                source.put(pos,state);
                if (++depth>=1+level) break;
            }
        }
        return source.isEmpty() ? null : new Selection(normal,source,faces);
    }

    static boolean move(ServerPlayer p,Selection selection,int step) {
        if (selection==null || !p.mayBuild() || !PlayerManual.allows(p,PlayerManual.ESPER)) return false;
        var w=p.serverLevel();
        var source=selection.blocks;
        Direction along=step>0 ? selection.normal : selection.normal.getOpposite();
        for(var pos:source.keySet()) if(!allowed(p,pos) || pos.distSqr(p.blockPosition())>96*96
                || w.getBlockState(pos)!=source.get(pos)) return false;
        // Validate both footprints before moving overlapping rows, then notify neighbours once.
        Map<BlockPos,BlockState> after=new LinkedHashMap<>();
        for(var pos:source.keySet()) after.put(pos,Blocks.AIR.defaultBlockState());
        for(var entry:source.entrySet()) {
            var dest=entry.getKey().relative(along);
            if (!allowed(p,dest) || !source.containsKey(dest) && (!clear(w.getBlockState(dest))
                    || !w.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,new AABB(dest)).isEmpty())) return false;
            after.put(dest,entry.getValue());
        }
        for (var entry:source.entrySet())
            if(NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(w,entry.getKey(),entry.getValue(),p)).isCanceled()) return false;
        for(var pos:after.keySet()) if(source.containsKey(pos) ? w.getBlockState(pos)!=source.get(pos) : !clear(w.getBlockState(pos))) return false;
        for(var entry:after.entrySet()) w.setBlock(entry.getKey(),entry.getValue(),2|16);
        after.forEach((pos,state)->w.updateNeighborsAt(pos,state.getBlock()));
        return true;
    }
    private static boolean allowed(ServerPlayer p,BlockPos pos) {
        var w=p.serverLevel();
        return w.hasChunkAt(pos) && w.isInWorldBounds(pos) && w.getWorldBorder().isWithinBounds(pos)
                && Outpost.allows(w,pos) && w.mayInteract(p,pos) && EsperDomain.allows(w,p,Vec3.atCenterOf(pos));
    }
}
