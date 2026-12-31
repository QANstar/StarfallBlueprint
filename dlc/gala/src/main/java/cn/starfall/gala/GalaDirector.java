package cn.starfall.gala;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import net.minecraft.commands.*;
import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/** One scheduled stage per dimension. Only the booking survives a restart, never the projection. */
@EventBusSubscriber(modid=GalaMod.ID)
public final class GalaDirector extends SavedData {
    private static final TicketType<ChunkPos> TICKET=TicketType.create("starfall_gala",Comparator.comparingLong((ChunkPos c)->c.toLong()),100);
    private static final DateTimeFormatter TIME=DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss",Locale.ROOT).withZone(ZoneId.of("Asia/Shanghai"));
    private Vec3 origin;
    private float yaw;
    private UUID owner,actor;
    private boolean booked,announced;
    private ChunkPos ticket;

    static GalaDirector get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new Factory<>(GalaDirector::new,GalaDirector::load),"starfall_gala");
    }
    static GalaDirector load(CompoundTag tag,HolderLookup.Provider lookup) {
        var d=new GalaDirector();
        if(tag.getLong("Premiere")==GalaClock.PREMIERE && tag.hasUUID("Owner")) {
            d.origin=new Vec3(tag.getDouble("X"),tag.getDouble("Y"),tag.getDouble("Z"));
            d.yaw=tag.getFloat("Yaw");d.owner=tag.getUUID("Owner");d.booked=true;
        }
        return d;
    }
    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider lookup) {
        if(booked) {
            tag.putLong("Premiere",GalaClock.PREMIERE);tag.putUUID("Owner",owner);tag.putFloat("Yaw",yaw);
            tag.putDouble("X",origin.x);tag.putDouble("Y",origin.y);tag.putDouble("Z",origin.z);
        }
        return tag;
    }
    boolean near(Vec3 p){return origin!=null && new AABB(origin,origin).inflate(160).contains(p);}
    private static List<GalaShow> nearby(ServerLevel l,Vec3 p) {
        return l.getEntitiesOfClass(GalaShow.class,new AABB(p,p).inflate(160));
    }
    boolean arm(ServerLevel l,Vec3 p,float angle,UUID id) {
        return arm(l,p,angle,id,System.currentTimeMillis());
    }
    boolean arm(ServerLevel l,Vec3 p,float angle,UUID id,long now) {
        if(origin!=null || !nearby(l,p).isEmpty() || GalaClock.scheduled(now)>=0) return false;
        origin=p;yaw=angle;owner=id;booked=true;setDirty();return true;
    }
    boolean stopOwned(ServerLevel l,Player p){
        if(!near(p.position()) || !p.getUUID().equals(owner)) return false;
        clear(l);return true;
    }
    private void clear(ServerLevel l) {
        if(actor!=null && l.getEntity(actor) instanceof GalaShow show) show.discard();
        if(ticket!=null) l.getChunkSource().removeRegionTicket(TICKET,ticket,2,ticket);
        origin=null;ticket=null;actor=null;owner=null;booked=false;announced=false;setDirty();
    }
    private void protect(ServerLevel l) {
        if(ticket==null) ticket=new ChunkPos(BlockPos.containing(origin));
        l.getChunkSource().addRegionTicket(TICKET,ticket,2,ticket);
    }
    @SubscribeEvent public static void update(LevelTickEvent.Post e) {
        if(e.getLevel() instanceof ServerLevel l) get(l).advance(l,System.currentTimeMillis());
    }
    void advance(ServerLevel l,long now) {
        if(origin==null) return;
        int offset=GalaClock.scheduled(now);
        // Do not start a stale booking after a restart. A live finale runs until stopped.
        if(booked && offset>=GalaClock.RESUME_UNTIL && (actor==null || !(l.getEntity(actor) instanceof GalaShow))){
            clear(l);return;
        }
        if(booked && offset< -30_000) return;
        protect(l);
        if(booked && !announced && offset<0) {
            announced=true;
            for(var p:l.players()) if(near(p.position())) p.displayClientMessage(Component.literal("跨年晚会即将开演 · 请面向舞台，建议视距 12 区块以上"),false);
        }
        if(actor!=null && l.getEntity(actor) instanceof GalaShow show && !show.isRemoved()) return;
        if(!booked){clear(l);return;}
        if(offset< -10_000 || !l.hasChunkAt(BlockPos.containing(origin))) return;
        var created=GalaShow.spawn(l,origin,yaw,owner,offset,true);
        if(created!=null) actor=created.getUUID();
    }
    @SubscribeEvent public static void register(RegisterCommandsEvent event){
        var root=Commands.literal("gala").requires(s->s.hasPermission(2));
        for(String name:List.of("status","preview","arm","auto","stop","cancel","resume"))
            root.then(Commands.literal(name).executes(ctx->run(ctx.getSource(),name,0)));
        root.then(Commands.literal("play").executes(ctx->run(ctx.getSource(),"play",0))
                .then(Commands.argument("second",IntegerArgumentType.integer(0,GalaShow.DURATION-1))
                        .executes(ctx->run(ctx.getSource(),"play",IntegerArgumentType.getInteger(ctx,"second")))));
        event.getDispatcher().register(root.executes(ctx->run(ctx.getSource(),"status",0)));
    }
    private static int reply(CommandSourceStack s,String text){s.sendSuccess(()->Component.literal(text),false);return 1;}
    private static int fail(CommandSourceStack s,String text){s.sendFailure(Component.literal(text));return 0;}
    private static int run(CommandSourceStack s,String action,int second) {
        ServerLevel l=s.getLevel();return get(l).command(l,s,action,second);
    }
    private int command(ServerLevel l,CommandSourceStack s,String action,int second) {
        long now=System.currentTimeMillis();int elapsed=GalaClock.scheduled(now);
        Vec3 p=s.getPosition();float angle=s.getRotation().y;
        if(action.equals("status")) {
            String status=origin==null?(nearby(l,p).isEmpty()?"空闲":"附近有胶卷彩排"):
                    booked?(elapsed<0?"已布防，距开场 "+((-elapsed+999L)/1000)+" 秒":"首演中 "+elapsed/1000+" 秒"):"导演彩排";
            if(origin!=null) {
                status+=String.format(Locale.ROOT," · 锚点 %.1f %.1f %.1f · 朝向 %.1f° · %s",origin.x,origin.y,origin.z,yaw,ticket==null?"未预加载":"已申请加载");
                if(actor!=null && l.getEntity(actor) instanceof GalaShow show) status+=show.seconds()>=GalaShow.HOLD
                        ?" · 定格烟花中，/gala stop 结束":String.format(Locale.ROOT," · 投影 %.1f 秒",show.seconds());
                else if(booked && elapsed>=0) status+=" · 等待投影，检查锚点加载";
            }
            return reply(s,"北京时间 "+TIME.format(Instant.ofEpochMilli(now))+" · "+l.dimension().location()+" · "+status);
        }
        if(action.equals("preview")) {
            if(!(s.getEntity() instanceof ServerPlayer player)) return fail(s,"请在游戏内预览");
            return preview(l,s,player,origin==null?p:origin,origin==null?angle:yaw);
        }
        if(action.equals("cancel")) {
            if(!booked || elapsed>=0) return fail(s,"没有待开演的布防，停播请用 /gala stop");
            clear(l);return reply(s,"已解除布防");
        }
        if(action.equals("stop")) {
            if(booked && elapsed<0) return fail(s,"正式场尚未开演，解除请用 /gala cancel");
            if(origin!=null) clear(l);
            else {
                var shows=nearby(l,p);
                if(shows.size()!=1) return fail(s,"附近无唯一可停播的投影");
                shows.getFirst().discard();
            }
            return reply(s,"已停播并释放开播区块");
        }
        if(!(s.getEntity() instanceof ServerPlayer player)) return fail(s,"请在主看台执行定位指令");
        if(action.equals("auto")) {
            if(elapsed>=60_000) return fail(s,"北京时间已进入 2027 年，彩排请用 /gala play");
            action=elapsed<0?"arm":"resume";
        }
        if(action.equals("arm")) {
            if(elapsed>=0) return fail(s,"已过开场点，演出窗口内请用 /gala resume");
            return arm(l,p,angle,player.getUUID(),now)?reply(s,"已预约 · 北京时间 2026-12-31 23:59:00 开场，零点换年，定格后 /gala stop 结束"):fail(s,"已有布防或彩排，请先查看 /gala status");
        }
        if(action.equals("resume") && (elapsed<0 || elapsed>=GalaClock.RESUME_UNTIL)) return fail(s,"仅限首演 23:59:00 至 00:00:45 期间接续");
        if(origin!=null || !nearby(l,p).isEmpty()) return fail(s,"已有场次，不覆盖；请先查看 /gala status");
        booked=action.equals("resume");
        int ms=booked?elapsed:second*1000;
        var created=GalaShow.spawn(l,p,angle,player.getUUID(),ms,booked);
        if(created==null){booked=false;return fail(s,"创建投影失败");}
        origin=p;yaw=angle;owner=player.getUUID();actor=created.getUUID();protect(l);setDirty();
        return reply(s,(booked?"已按北京时间接续":"已启动彩排")+" · 第 "+ms/1000+" 秒 · 定格后 /gala stop 结束");
    }
    private static int preview(ServerLevel l,CommandSourceStack s,ServerPlayer player,Vec3 p,float yaw){
        double a=Math.toRadians(yaw);
        Vec3 forward=new Vec3(-Math.sin(a),0,Math.cos(a));
        Vec3 center=p.add(forward.scale(90)).add(0,3,0);
        Vec3 side=new Vec3(forward.z,0,-forward.x);
        for(int x=-60;x<=60;x+=3) for(int y:new int[]{0,60}) mark(l,player,center.add(side.scale(x)).add(0,y,0));
        for(int y=3;y<60;y+=3) for(int x:new int[]{-60,0,60}) mark(l,player,center.add(side.scale(x)).add(0,y,0));
        for(int i=1;i<=15;i++) mark(l,player,p.add(forward.scale(i*6)).add(0,3,0));
        return reply(s,"仅本人可见 · 舞台中轴 "+BlockPos.containing(center).toShortString()+" · 主画面宽 120 高 60 格，航线延伸至框外");
    }
    private static void mark(ServerLevel level,ServerPlayer p,Vec3 v){
        level.sendParticles(p,ParticleTypes.END_ROD,true,v.x,v.y,v.z,1,0,0,0,0);
    }
}
