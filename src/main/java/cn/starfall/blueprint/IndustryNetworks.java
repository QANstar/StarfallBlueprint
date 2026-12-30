package cn.starfall.blueprint;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.*;

/** Budgets belong to a connected loaded network, not each conduit segment. */
public final class IndustryNetworks {
    private record End(BlockPos pos,Direction side){}
    private static final Map<Level,TickState> STATES=new WeakHashMap<>();
    private static final class TickState{long tick;Set<BlockPos>seen=new HashSet<>();TickState(long t){tick=t;}}
    private static final Set<String> POWER=ConduitBlock.POWER,FLUID=ConduitBlock.FLUID,ITEM=Set.of("item_duct","item_extractor","item_router");
    public static void tick(IndustryBlockEntity be){
        if(be.generator()||be.kind().equals("s02"))directPower(be);
        Set<String>family=POWER.contains(be.kind())?POWER:FLUID.contains(be.kind())?FLUID:ITEM.contains(be.kind())?ITEM:null;
        if(family==null||be.redstoneStopped())return;
        Level level=be.getLevel();TickState state=STATES.get(level);if(state==null||state.tick!=level.getGameTime()){state=new TickState(level.getGameTime());STATES.put(level,state);}
        if(state.seen.contains(be.getBlockPos()))return;
        List<IndustryBlockEntity>nodes=new ArrayList<>();Set<BlockPos>visited=new HashSet<>();ArrayDeque<BlockPos>queue=new ArrayDeque<>();queue.add(be.getBlockPos());
        while(!queue.isEmpty()&&visited.size()<=4096){BlockPos p=queue.removeFirst();if(!visited.add(p)||!level.hasChunkAt(p))continue;
            if(!(level.getBlockEntity(p)instanceof IndustryBlockEntity n)||!family.contains(n.kind())||n.redstoneStopped())continue;nodes.add(n);
            for(Direction d:Direction.values())if(n.connectionOpen(d)){BlockPos next=p.relative(d);if(level.hasChunkAt(next)&&level.getBlockEntity(next)instanceof IndustryBlockEntity other&&family.contains(other.kind())&&other.connectionOpen(d.getOpposite()))queue.add(next);}
        }
        for(var n:nodes)state.seen.add(n.getBlockPos());if(visited.size()>4096)return;
        nodes.sort(Comparator.comparingLong(n->n.getBlockPos().asLong()));
        if(family==POWER)power(nodes,level);else if(family==FLUID)fluids(nodes,level);else if(level.getGameTime()%20==0)items(nodes,level);
    }
    private static List<End>ends(List<IndustryBlockEntity>nodes){Set<BlockPos>inside=new HashSet<>();nodes.forEach(n->inside.add(n.getBlockPos()));Set<End>ends=new LinkedHashSet<>();for(var n:nodes)for(Direction d:Direction.values())if(n.connectionOpen(d)&&!inside.contains(n.getBlockPos().relative(d))&&n.getLevel().hasChunkAt(n.getBlockPos().relative(d)))ends.add(new End(n.getBlockPos().relative(d),d.getOpposite()));return new ArrayList<>(ends);}
    private static void directPower(IndustryBlockEntity source){if(source.redstoneStopped())return;for(Direction d:Direction.values()){
        BlockPos p=source.getBlockPos().relative(d);if(!source.getLevel().hasChunkAt(p))continue;
        var target=source.getLevel().getCapability(Capabilities.EnergyStorage.BLOCK,p,d.getOpposite());if(target==null||!target.canReceive())continue;
        if(source.kind().equals("s02")&&reserve(source.getLevel(),p))continue;
        transfer(source.energyPort(d),target,source.generator()?Integer.MAX_VALUE:2048);
    }}
    private static int transfer(IEnergyStorage source,IEnergyStorage target,int budget){int offered=source.extractEnergy(budget,true),accepted=target.receiveEnergy(offered,true);if(accepted<=0)return 0;int removed=source.extractEnergy(accepted,false);int stored=target.receiveEnergy(removed,false);if(stored<removed)source.receiveEnergy(removed-stored,false);return stored;}
    private static boolean reserve(Level level,BlockPos pos){
        var entity=level.getBlockEntity(pos);
        return entity instanceof IndustryBlockEntity be && be.kind().equals("s02")
            || entity instanceof OrbitalBlockEntity orbital && orbital.array();
    }
    private static int rating(IndustryBlockEntity n){
        return switch(n.kind()){
            case "super_bus", "power_switch" -> GridStorage.ARRAY_RATE;
            case "hv_line" -> GridStorage.RELAY_RATE;
            case "busjoint" -> 32768;
            default -> 2048;
        };
    }
    private static void power(List<IndustryBlockEntity>nodes,Level level){
        var ends=ends(nodes);if(ends.isEmpty())return;Collections.rotate(ends,(int)(level.getGameTime()%ends.size()));
        // One shared allowance, bounded by the weakest segment in this connected grid.
        int budget=nodes.stream().mapToInt(IndustryNetworks::rating).min().orElse(0);
        int limit=budget,supply=0,load=0;
        dispatch: for(boolean reserve:new boolean[]{false,true})for(End source:ends){
            boolean battery=reserve(level,source.pos);if(battery!=reserve)continue;
            var from=level.getCapability(Capabilities.EnergyStorage.BLOCK,source.pos,source.side);if(from==null||!from.canExtract())continue;
            // Rotate reachable consumers too: rotating only sources can fill one large
            // idle buffer forever while other connected workstations receive no power.
            var targets=directedEnds(source,nodes,POWER);if(!targets.isEmpty())Collections.rotate(targets,(int)Math.floorMod(level.getGameTime(),targets.size()));
            // Preserve round-robin order within each group, but serve loads before charging reserves.
            targets.sort(java.util.Comparator.comparing(t->reserve(level,t.pos)));
            for(End target:targets){if(budget==0)break dispatch;if(source.pos.equals(target.pos))continue;
                if(reserve&&reserve(level,target.pos))continue;
                if(from instanceof GridStorage && level.getBlockEntity(source.pos) instanceof OrbitalBlockEntity outlet
                        && outlet.industrial() && level.getBlockEntity(target.pos) instanceof OrbitalBlockEntity inlet
                        && inlet.industrial())continue;
                var to=level.getCapability(Capabilities.EnergyStorage.BLOCK,target.pos,target.side);if(to==null||!to.canReceive())continue;
                int sent=transfer(from,to,budget);budget-=sent;
                if(!reserve)supply+=sent;
                if(!reserve(level,target.pos))load+=sent;
            }
        }
        GridReading reading=null;
        for(End e:ends){
            if(!(level.getBlockEntity(e.pos) instanceof IndustryBlockEntity m)||!m.kind().equals("grid_monitor")||m.facing().getOpposite()!=e.side||m.redstoneStopped())continue;
            if(reading==null){
                long stored=0,capacity=0;
                Set<Object> seen=new HashSet<>();
                for(End port:ends){
                    var bank=level.getCapability(Capabilities.EnergyStorage.BLOCK,port.pos,port.side);
                    if(bank==null||!seen.add(bank instanceof GridStorage?bank:FluidWorks.root(level,port.pos))||!reserve(level,port.pos))continue;
                    stored+=bank.getEnergyStored();capacity+=bank.getMaxEnergyStored();
                }
                boolean mixed=nodes.stream().anyMatch(n->rating(n)>limit);
                reading=new GridReading(level.getGameTime(),limit,nodes.size(),supply,load,limit-budget,stored,capacity,seen.size(),mixed);
            }
            m.reading=reading;
        }
    }
    private static void fluids(List<IndustryBlockEntity>nodes,Level level){
        var inputs=new ArrayList<>(sources(nodes,ports(nodes)));
        if(inputs.isEmpty())return;
        Collections.rotate(inputs,(int)(level.getGameTime()%inputs.size()));
        Set<BlockPos> upstream=new HashSet<>();
        for(var input:inputs)upstream.add(input.pos);
        int budget=FluidWorks.rate(nodes);FluidStack selected=FluidStack.EMPTY;
        String requested=nodes.stream().map(n->n.fluidFilter).filter(s->!s.isEmpty()).findFirst().orElse("");
        for(End source:inputs){
            boolean valve=nodes.stream().anyMatch(n->n.kind().equals("fluid_valve")&&n.getBlockPos().relative(n.facing().getOpposite()).equals(source.pos));
            if(level.getBlockEntity(source.pos)instanceof CampWaterBlockEntity water&&!water.getBlockState().is(StarfallBlueprint.RAIN_COLLECTOR.get())&&!valve)continue;
            var from=level.getCapability(Capabilities.FluidHandler.BLOCK,source.pos,source.side);if(from==null)continue;
            FluidStack offer=requested.isEmpty()?from.drain(budget,IFluidHandler.FluidAction.SIMULATE):from.drain(new FluidStack(CatalogueFluids.fluid(requested),budget),IFluidHandler.FluidAction.SIMULATE);if(offer.isEmpty())continue;
            if(!selected.isEmpty()&&!FluidStack.isSameFluidSameComponents(selected,offer))continue;
            String key=CatalogueFluids.key(offer.getFluid());if(nodes.stream().anyMatch(n->!n.fluidFilter.isEmpty()&&!n.fluidFilter.equals(key)))continue;
            FluidStack type=offer.copy();
            var targets=route(level,source,ItemStack.EMPTY,upstream,false).targets;
            if(!targets.isEmpty())Collections.rotate(targets,(int)(level.getGameTime()%targets.size()));
            for(End target:targets){if(budget==0)return;
                if(FluidWorks.sameTank(level,source.pos,target.pos))continue;
                var to=level.getCapability(Capabilities.FluidHandler.BLOCK,target.pos,target.side);if(to==null)continue;
                offer=from.drain(type.copyWithAmount(budget),IFluidHandler.FluidAction.SIMULATE);if(offer.isEmpty())break;
                int n=to.fill(offer,IFluidHandler.FluidAction.SIMULATE);if(n<=0)continue;
                FluidStack drained=from.drain(offer.copyWithAmount(Math.min(n,budget)),IFluidHandler.FluidAction.EXECUTE);
                int accepted=to.fill(drained,IFluidHandler.FluidAction.EXECUTE);if(accepted<drained.getAmount())from.fill(drained.copyWithAmount(drained.getAmount()-accepted),IFluidHandler.FluidAction.EXECUTE);
                if(accepted>0){selected=drained;budget-=accepted;}
            }
        }
    }
    private static void items(List<IndustryBlockEntity>nodes,Level level){
        var inputs=new ArrayList<>(sources(nodes,ports(nodes)));
        if(inputs.isEmpty())return;
        Collections.rotate(inputs,(int)(level.getGameTime()/20%inputs.size()));
        Set<BlockPos> sourcePositions=new HashSet<>();
        for(var input:inputs)sourcePositions.add(input.pos);
        int networkBudget=8;
        for(End input:inputs){
            if(networkBudget==0)return;
            BlockPos source=input.pos;
            var extractor=route(level,input,ItemStack.EMPTY,sourcePositions,false).head;
            var from=level.getCapability(Capabilities.ItemHandler.BLOCK,source,input.side);if(from==null)continue;int portBudget=Math.min(4,networkBudget);
            for(int slot=0;slot<from.getSlots()&&portBudget>0;slot++){
                ItemStack original=from.getStackInSlot(slot);if(original.isEmpty()||!extractor.acceptsFilter(original))continue;
                int total=0;for(int i=0;i<from.getSlots();i++)if(ItemStack.isSameItemSameComponents(from.getStackInSlot(i),original))total+=from.getStackInSlot(i).getCount();
                int allowed=Math.min(portBudget,Math.max(0,total-extractor.retain));if(allowed==0)continue;
                var targets=route(level,input,original,sourcePositions,false).targets;if(!targets.isEmpty())Collections.rotate(targets,extractor.rotationCursor++%targets.size());
                for(End target:targets){
                    var to=level.getCapability(Capabilities.ItemHandler.BLOCK,target.pos,target.side);if(to==null)continue;
                    ItemStack offered=from.extractItem(slot,allowed,true);if(offered.isEmpty())break;
                    int accepted=offered.getCount()-ItemHandlerHelper.insertItemStacked(to,offered,true).getCount();if(accepted==0)continue;
                    ItemStack extracted=from.extractItem(slot,accepted,false),left=ItemHandlerHelper.insertItemStacked(to,extracted,false);
                    if(!left.isEmpty()){ItemStack rollback=from.insertItem(slot,left,false);if(!rollback.isEmpty())net.minecraft.world.Containers.dropItemStack(level,source.getX()+.5,source.getY()+.5,source.getZ()+.5,rollback);}
                    int moved=extracted.getCount()-left.getCount();allowed-=moved;portBudget-=moved;networkBudget-=moved;extractor.setChanged();if(allowed==0)break;
                }
            }
        }
    }
    private record Route(IndustryBlockEntity head, End source, List<End> targets) {}

    static void redirect(IndustryBlockEntity start, net.minecraft.world.entity.player.Player player){
        Level level=start.getLevel();
        Set<String> family=ITEM.contains(start.kind())?ITEM:FLUID;
        var nodes=new ArrayList<IndustryBlockEntity>();
        var queue=new ArrayDeque<IndustryBlockEntity>();
        Set<BlockPos> seen=new HashSet<>();
        queue.add(start);
        while(!queue.isEmpty()){
            var node=queue.removeFirst();
            if(!seen.add(node.getBlockPos()))continue;
            if(seen.size()>4096||!level.mayInteract(player,node.getBlockPos()))return;
            nodes.add(node);
            for(Direction side:Direction.values()){
                BlockPos next=node.getBlockPos().relative(side);
                if(node.connectionOpen(side)&&level.hasChunkAt(next)
                        &&level.getBlockEntity(next) instanceof IndustryBlockEntity other
                        &&family.contains(other.kind())&&other.connectionOpen(side.getOpposite()))queue.add(other);
            }
        }
        nodes.sort(Comparator.comparingLong(n->n.getBlockPos().asLong()));
        var ports=ports(nodes);
        if(ports.size()<2){
            player.displayClientMessage(net.minecraft.network.chat.Component.literal("请先连接两端设备"),true);
            return;
        }
        if(player.isShiftKeyDown()){
            for(var node:nodes){
                node.selectedInlet=null;
                node.setChanged();
                FlowPipe.point(node,null);
            }
            player.displayClientMessage(net.minecraft.network.chat.Component.literal("已恢复自动选取管网输入端"),true);
            return;
        }
        var previous=sources(nodes,ports);
        int index=previous.isEmpty()?-1:ports.indexOf(previous.getFirst());
        End chosen=ports.get((index+1)%ports.size());
        for(var node:nodes){
            node.selectedInlet=node.getBlockPos().equals(chosen.pos.relative(chosen.side))?chosen.side.getOpposite():null;
            node.setChanged();
            FlowPipe.point(node,null);
        }
        route(level,chosen,ItemStack.EMPTY,Set.of(chosen.pos),true);
        player.displayClientMessage(net.minecraft.network.chat.Component.literal("管网输入端 "+chosen.pos.toShortString()),true);
    }

    private static List<End> ports(List<IndustryBlockEntity> nodes){
        Map<BlockPos,IndustryBlockEntity> inside=new HashMap<>();
        for(var node:nodes)inside.put(node.getBlockPos(),node);
        var result=ends(nodes);
        result.removeIf(e->!FlowPipe.connected(inside.get(e.pos.relative(e.side)),e.side.getOpposite()));
        return result;
    }

    private static List<End> sources(List<IndustryBlockEntity> nodes,List<End> ports){
        Level level=nodes.getFirst().getLevel();
        List<End> inputs=new ArrayList<>();
        boolean merge=nodes.stream().anyMatch(n->FlowPipe.mode(n)==2);
        for(End port:ports){
            var head=(IndustryBlockEntity)level.getBlockEntity(port.pos.relative(port.side));
            if(head.selectedInlet==port.side.getOpposite())return List.of(port);
            if(FlowPipe.mode(head)==2){
                if(head.facing()!=port.side.getOpposite())inputs.add(port);
            }else if(head.kind().equals("item_extractor")||head.kind().equals("fluid_valve")||head.kind().equals("item_router")){
                if(head.facing()==port.side)inputs.add(port);
            }
        }
        // An unconfigured point-to-point duct can infer its source from the radio's
        // one-way socket. Never reinterpret a manual inlet, junction or extractor.
        if (inputs.isEmpty() && ports.size()==2 && nodes.stream().allMatch(n -> n.kind().equals("item_duct"))) {
            for (int i=0;i<2;i++) {
                if (level.getBlockEntity(ports.get(i).pos) instanceof WirelessPort.Port port && !port.key.isEmpty())
                    return List.of(ports.get(port.output ? i : 1-i));
            }
        }
        if(inputs.isEmpty()&&FLUID.contains(nodes.getFirst().kind())){
            for(End port:ports){
                var tank=level.getCapability(Capabilities.FluidHandler.BLOCK,port.pos,port.side);
                if(tank!=null&&!tank.drain(100,IFluidHandler.FluidAction.SIMULATE).isEmpty()
                        &&(!(level.getBlockEntity(port.pos) instanceof CampWaterBlockEntity water)
                        ||water.getBlockState().is(StarfallBlueprint.RAIN_COLLECTOR.get())))inputs.add(port);
            }
        }
        if(!merge&&inputs.size()>1)return List.of(inputs.getFirst());
        if(!merge&&inputs.size()==1&&FLUID.contains(nodes.getFirst().kind())){
            End source=inputs.getFirst();
            var node=(IndustryBlockEntity)level.getBlockEntity(source.pos.relative(source.side));
            if(node.getBlockState().hasProperty(FlowPipe.FLOW)&&ports.size()>=2){
                // Keep an emptied tank from becoming the next tick's destination.
                node.selectedInlet=source.side.getOpposite();
                node.setChanged();
            }
        }
        return inputs;
    }

    // Traverse only forward edges. A visited junction can never feed its own upstream branch.
    private static Route route(Level level,End source,ItemStack stack,Set<BlockPos> sources,boolean orient){
        BlockPos first=source.pos.relative(source.side);
        var head=(IndustryBlockEntity)level.getBlockEntity(first);
        var family=ITEM.contains(head.kind())?ITEM:FLUID;
        var queue=new ArrayDeque<Step>();
        Set<BlockPos> seen=new HashSet<>();
        Set<End> targets=new LinkedHashSet<>();
        queue.add(new Step(first,source.pos));
        while(!queue.isEmpty()&&seen.size()<4096){
            var step=queue.removeFirst();
            BlockPos pos=step.pos;
            if(!level.hasChunkAt(pos)||sources.contains(pos))continue;
            Direction travel=Direction.fromDelta(pos.getX()-step.from.getX(),pos.getY()-step.from.getY(),pos.getZ()-step.from.getZ());
            if(!(level.getBlockEntity(pos) instanceof IndustryBlockEntity node)||!family.contains(node.kind())){
                targets.add(new End(pos,travel.getOpposite()));
                continue;
            }
            if(node.redstoneStopped()||!node.connectionOpen(travel.getOpposite())
                    ||!stack.isEmpty()&&!node.acceptsFilter(stack))continue;
            List<Direction> outputs;
            if(node.getBlockState().hasProperty(FlowPipe.FLOW)){
                if(!seen.add(pos))continue;
                outputs=FlowPipe.outlet(node,step.from);
            }else{
                int mode=FlowPipe.mode(node);
                if(orient&&travel.getAxis().isHorizontal()&&mode!=2&&!seen.contains(pos)&&node.facing()!=travel)
                    level.setBlock(pos,node.getBlockState().setValue(IndustryBlock.FACING,travel),3);
                if(mode==2?travel==node.facing().getOpposite():travel!=node.facing())continue;
                if(!seen.add(pos))continue;
                if(mode!=1)outputs=List.of(node.facing());
                else if(node.kind().equals("item_router")&&!stack.isEmpty())outputs=routerOutputs(node,stack);
                else outputs=branches(node);
            }
            for(Direction d:outputs)if(FlowPipe.connected(node,d))queue.add(new Step(pos.relative(d),pos));
        }
        return new Route(head,source,new ArrayList<>(targets));
    }
    private static List<Direction> branches(IndustryBlockEntity node){
        return Arrays.stream(Direction.values()).filter(d->d!=node.facing().getOpposite()).toList();
    }
    private static List<Direction>routerOutputs(IndustryBlockEntity node,ItemStack stack){
        List<Direction>outs=List.of(node.facing().getCounterClockWise(),node.facing(),node.facing().getClockWise());
        boolean any=false;for(int row=0;row<3;row++){List<Direction>match=new ArrayList<>();for(int col=0;col<3;col++){var f=node.filters.getItem(row*3+col);if(!f.isEmpty()){any=true;if(node.filterMatches(f,stack))match.add(outs.get(col));}}if(!match.isEmpty()){Collections.rotate(match,node.rotationCursor++%match.size());return match;}}
        return any?List.of():branches(node);
    }
    private record Step(BlockPos pos,BlockPos from){}
    private static List<End>directedEnds(End source,List<IndustryBlockEntity>nodes,Set<String>family){
        Map<BlockPos,IndustryBlockEntity>inside=new HashMap<>();nodes.forEach(n->inside.put(n.getBlockPos(),n));Set<BlockPos>seen=new HashSet<>();Set<End>ends=new LinkedHashSet<>();ArrayDeque<Step>queue=new ArrayDeque<>();queue.add(new Step(source.pos.relative(source.side),source.pos));
        while(!queue.isEmpty()){var step=queue.removeFirst();var node=inside.get(step.pos);if(node==null)continue;
            if(node.kind().equals("energy_junction")&&!step.from.equals(node.getBlockPos().relative(node.facing().getOpposite())))continue;
            if(!seen.add(step.pos))continue;
            List<Direction>directions=node.kind().equals("energy_junction")?List.of(node.facing(),node.facing().getCounterClockWise(),node.facing().getClockWise()):List.of(Direction.values());
            for(Direction d:directions){if(!node.connectionOpen(d))continue;BlockPos next=step.pos.relative(d);if(!node.getLevel().hasChunkAt(next))continue;if(inside.containsKey(next)){if(inside.get(next).connectionOpen(d.getOpposite()))queue.add(new Step(next,step.pos));}else ends.add(new End(next,d.getOpposite()));}
        }
        return new ArrayList<>(ends);
    }
}
