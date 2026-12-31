package cn.starfall.blueprint;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.BlockHitResult;

public final class StageClock extends BaseEntityBlock {
    public static final DirectionProperty FACE=BlockStateProperties.HORIZONTAL_FACING;
    private static final ZoneId ZONE=ZoneId.of("Asia/Shanghai");
    static final DateTimeFormatter TIME=DateTimeFormatter.ofPattern("HH:mm:ss",Locale.ROOT).withZone(ZONE);
    private static final DateTimeFormatter[] FORMATS={TIME,DateTimeFormatter.ofPattern("uuuu-MM-dd",Locale.ROOT).withZone(ZONE),
            DateTimeFormatter.ofPattern("uuuu",Locale.ROOT).withZone(ZONE)};
    private record Sample(long tick,long wall,long mono) {}
    private static final Map<Level,Sample> SAMPLES=new WeakHashMap<>();
    private static Sample now(Level level) {
        long tick=level.getGameTime();
        Sample s=SAMPLES.get(level);
        if(s==null || s.tick!=tick) {
            s=new Sample(tick,System.currentTimeMillis(),System.nanoTime()/1_000_000);
            SAMPLES.put(level,s);
        }
        return s;
    }
    private final boolean timer;
    StageClock(Properties properties,boolean timer) {
        super(properties);this.timer=timer;
        registerDefaultState(defaultBlockState().setValue(FACE,Direction.NORTH));
    }
    @Override protected com.mojang.serialization.MapCodec<? extends BaseEntityBlock> codec(){return simpleCodec(p->new StageClock(p,timer));}
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(FACE);}
    @Override public BlockState getStateForPlacement(BlockPlaceContext c){return defaultBlockState().setValue(FACE,c.getHorizontalDirection().getOpposite());}
    @Override protected RenderShape getRenderShape(BlockState state){return RenderShape.MODEL;}
    @Override public BlockEntity newBlockEntity(BlockPos p,BlockState s){return new Panel(p,s);}
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level,BlockState state,BlockEntityType<T> type){
        return level.isClientSide?null:createTickerHelper(type,StarfallBlueprint.CLOCK_ENTITY.get(),(l,p,s,be)->be.tick(now(l)));
    }
    @Override protected boolean isSignalSource(BlockState state){return timer;}
    @Override public boolean canConnectRedstone(BlockState state,BlockGetter world,BlockPos pos,Direction side){
        return timer && side!=null && side.getAxis().isHorizontal() && side!=state.getValue(FACE).getOpposite();
    }
    @Override protected int getSignal(BlockState state,BlockGetter world,BlockPos pos,Direction side){
        return timer && side.getAxis().isHorizontal() && side.getAxis()!=state.getValue(FACE).getAxis()
                && world.getBlockEntity(pos) instanceof Panel p && p.high?15:0;
    }
    @Override protected void onRemove(BlockState state,Level level,BlockPos pos,BlockState next,boolean moved){
        super.onRemove(state,level,pos,next,moved);
        if(timer && !next.is(this)) level.updateNeighborsAt(pos,this);
    }
    @Override public void appendHoverText(ItemStack stack,Item.TooltipContext context,List<Component> lines,TooltipFlag flag){
        lines.add(Component.translatable(timer?"gala.timer_tip":"gala.clock_tip"));
    }
    @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit){
        if(!player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
        if(!level.isClientSide && level.getBlockEntity(pos) instanceof Panel panel && player.mayBuild() && level.mayInteract(player,pos))
            panel.control(player,ItemStack.EMPTY);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
    @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState state,Level level,BlockPos pos,Player player,InteractionHand hand,BlockHitResult hit){
        if(!timer || !(stack.is(Items.STICK)||stack.is(Items.CLOCK)||stack.is(Items.REDSTONE))) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if(!level.isClientSide && level.getBlockEntity(pos) instanceof Panel panel && player.mayBuild() && level.mayInteract(player,pos))
            panel.control(player,stack);
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    public static final class Panel extends BlockEntity {
        final StageTimer program=new StageTimer();
        private int mode;
        private boolean rear,high,restoring;
        private long second=Long.MIN_VALUE;
        public String text="";
        public boolean running,paused;
        Panel(BlockPos pos,BlockState state){super(StarfallBlueprint.CLOCK_ENTITY.get(),pos,state);}
        private boolean input(){
            Direction back=getBlockState().getValue(FACE).getOpposite();
            return level.hasSignal(worldPosition.relative(back),back);
        }
        private void control(Player player,ItemStack stack){
            Sample s=now(level);
            if(!getBlockState().is(StarfallBlueprint.STAGE_TIMER.get())) {mode=(mode+1)%3;second=Long.MIN_VALUE;}
            else if(stack.isEmpty()) {
                if(player.isShiftKeyDown()) {program.reset();rear=input();}
                else if(program.state==StageTimer.State.RUNNING) program.pause(s.wall,s.mono);
                else program.start(s.wall,s.mono);
            } else if(program.state==StageTimer.State.READY) {
                if(stack.is(Items.REDSTONE)) program.hold=(program.hold+1)%StageTimer.HOLD.length;
                else {
                    boolean absolute=stack.is(Items.CLOCK);
                    program.preset=absolute==program.absolute?(program.preset+1)%(absolute?StageTimer.OFFSET.length:StageTimer.DELAY.length):0;
                    program.absolute=absolute;
                }
            } else {player.displayClientMessage(Component.translatable("gala.locked"),true);return;}
            setChanged();tick(s);
            if(getBlockState().is(StarfallBlueprint.STAGE_TIMER.get()))
                player.displayClientMessage(Component.translatable("gala.timer_status",text,
                        Component.translatable("gala.phase."+program.state.name().toLowerCase(Locale.ROOT)),
                        program.hold==0?"4t":StageTimer.HOLD[program.hold]+"s"),true);
        }
        private void tick(Sample s){
            String next;
            if(getBlockState().is(StarfallBlueprint.STAGE_TIMER.get())) {
                boolean signal=input();
                var previous=program.state;
                if(restoring){program.restore(s.wall,s.mono);rear=signal;restoring=false;}
                if(signal && !rear && !program.absolute && program.state==StageTimer.State.READY) program.start(s.wall,s.mono);
                rear=signal;
                boolean outgoing=program.advance(s.wall,s.mono,s.tick);
                if(previous!=program.state) setChanged();
                if(outgoing!=high){high=outgoing;level.updateNeighborsAt(worldPosition,getBlockState().getBlock());}
                next=program.display(s.wall,s.mono);
            } else {
                if(second==s.wall/1000) return;
                second=s.wall/1000;next=FORMATS[mode].format(Instant.ofEpochMilli(s.wall));
            }
            boolean run=program.state==StageTimer.State.RUNNING, pause=program.state==StageTimer.State.PAUSED;
            if(!text.equals(next) || running!=run || paused!=pause){
                text=next;running=run;paused=pause;
                level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),UPDATE_CLIENTS);
            }
        }
        @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup){
            var tag=new CompoundTag();tag.putString("Text",text);tag.putBoolean("Run",running);tag.putBoolean("Pause",paused);return tag;
        }
        @Override public ClientboundBlockEntityDataPacket getUpdatePacket(){return ClientboundBlockEntityDataPacket.create(this);}
        @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider lookup){
            super.saveAdditional(tag,lookup);tag.putInt("Mode",mode);program.save(tag);
        }
        @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider lookup){
            super.loadAdditional(tag,lookup);
            if(tag.contains("Text")){text=tag.getString("Text");running=tag.getBoolean("Run");paused=tag.getBoolean("Pause");return;}
            mode=Math.floorMod(tag.getInt("Mode"),3);program.load(tag);restoring=true;
        }
    }
}
