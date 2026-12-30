package cn.starfall.blueprint;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.*;
import net.neoforged.neoforge.event.tick.*;
import static cn.starfall.blueprint.BestAssaultBeacon.*;
import static cn.starfall.blueprint.BestAssaultWave.Unit;

/** Server-only, one durable encounter per beacon. No chunk tickets or global entity scans. */
@EventBusSubscriber(modid=StarfallBlueprint.ID)
public final class BestAssault extends SavedData {
    private static final String RUN="BestAssaultRun", SITE="BestAssaultSite", PUSH="BestCorePush", SCALE="BestEliteScale";
    static final int RADIUS=48;
    private final Map<Long,Run> active=new HashMap<>();
    private final Map<UUID,Integer> progress=new HashMap<>();
    static BestAssault get(ServerLevel w) {
        return w.getDataStorage().computeIfAbsent(new Factory<>(BestAssault::new,BestAssault::load),"best_assaults");
    }
    int cleared(ServerPlayer p) { return progress.getOrDefault(p.getUUID(),0); }
    static boolean eligible(ServerPlayer p) {
        return p.isAlive() && !p.isSpectator() && !p.isCreative() && !p.isInvulnerable() && !p.getAbilities().invulnerable;
    }
    private static final class Run {
        final UUID id,owner;
        final BlockPos center;
        final int tier;
        final long seed;
        final List<BestAssaultWave> plan;
        final Set<UUID> units=new HashSet<>(),contributors=new HashSet<>(),waveHits=new HashSet<>();
        final ServerBossEvent bar=new ServerBossEvent(Component.empty(),BossEvent.BossBarColor.BLUE,BossEvent.BossBarOverlay.NOTCHED_10);
        int index,cursor,core=100,ready=400,elapsed,absent,blocked,players=1,pauseBudget=2400;
        boolean paused;
        long confirmUntil;
        UUID cancelBy;
        Run(UUID id,UUID owner,BlockPos center,int tier,long seed) {
            this.id=id;this.owner=owner;this.center=center.immutable();this.tier=tier;this.seed=seed;plan=BestAssaultWave.plan(tier,seed);
        }
        boolean inside(Entity e) { return e.position().distanceToSqr(center.getCenter())<=RADIUS*RADIUS; }
        List<ServerPlayer> defenders(ServerLevel w) { return w.players().stream().filter(p->eligible(p) && inside(p)).toList(); }
        BestAssaultWave wave() { return plan.get(index); }
        void show(ServerLevel w,List<ServerPlayer> nearby) {
            for(var old:List.copyOf(bar.getPlayers())) if (!nearby.contains(old)) bar.removePlayer(old);
            for(var p:nearby) if (!bar.getPlayers().contains(p)) bar.addPlayer(p);
            bar.setProgress(core/100f);
            var status=paused?Component.translatable("assault.paused",(pauseBudget+19)/20):ready>0?Component.translatable("assault.ready",(ready+19)/20):
                    Component.translatable("assault.left",units.size()+wave().budget(tier,players).size()-cursor,(4800-elapsed)/20);
            bar.setName(Component.translatable("assault.bar",BestAssaultBeacon.tier(tier),index+1,plan.size(),wave().label(),core,status));
            if (w.getGameTime()%20!=0 || nearby.isEmpty()) return;
            Vec3 c=center.getCenter();
            for(var p:nearby) for(int i=0;i<48;i++) {
                double a=i*Math.PI/24;
                w.sendParticles(p,ParticleTypes.END_ROD,true,c.x+RADIUS*Math.cos(a),c.y+1,c.z+RADIUS*Math.sin(a),2,.05,.7,.05,.01);
            }
            w.sendParticles(ParticleTypes.ELECTRIC_SPARK,c.x,c.y+1.1,c.z,16,.5,.45,.5,.03);
        }
        boolean deploy(ServerLevel w,Unit unit) {
            double axis=(seed&255)*Math.PI/128+index*1.4;
            if (wave()==BestAssaultWave.FLANK || wave()==BestAssaultWave.FINAL) axis+=Math.PI*(cursor%2);
            for(int attempt=0;attempt<6;attempt++) {
                double angle=axis+(cursor%5-2)*.16+(attempt==0?0:(attempt+blocked/10)*2.4);
                int distance=unit==Unit.ART?39:unit==Unit.GUN || unit==Unit.BEE?32:26+cursor%4;
                var pos=BestAssaultWave.landing(w,center,angle,distance,unit);
                if (pos==null) continue;
                Mob mob=unit.type().create(w);if (mob==null) return false;
                if (mob instanceof FurnaceRepairDrone drone) drone.fieldMode();
                Vec3 at=Vec3.atBottomCenterOf(pos);mob.moveTo(at.x,at.y,at.z,(float)Math.toDegrees(angle)+90,0);
                mob.setPersistenceRequired();BestSquad.assign(mob,id,at);
                var tag=mob.getPersistentData();tag.putUUID(RUN,id);tag.putLong(SITE,center.asLong());
                tag.putBoolean(PUSH,unit.capture() && (cursor==0 || unit==Unit.SAPPER || unit==Unit.WALL || unit==Unit.SAW || unit==Unit.DRILL));
                if (unit==Unit.ELITE) tag.putInt(SCALE,BestAssaultWave.elitePercent(players));
                if (!w.addFreshEntity(mob)) return false;
                units.add(mob.getUUID());cursor++;return true;
            }
            return false;
        }
        // null = continue. Missing UUIDs are never treated as kills; a stalled wave times out.
        String tick(ServerLevel w) {
            if (w.getDifficulty()==Difficulty.PEACEFUL) return "cancelled";
            boolean loaded=w.hasChunkAt(center);
            if (loaded && !w.getBlockState(center).is(BLOCK.get())) return "cancelled";
            var nearby=defenders(w);show(w,nearby);
            if (!loaded || nearby.isEmpty()) { absent+=10;if (absent>=600) return "abandoned";return null; }
            absent=0;
            if (paused && (pauseBudget-=10)>0) return null;
            paused=false;
            if (ready>0) {
                ready-=10;
                if (ready>0) return null;
                players=Math.max(players,Math.min(10,nearby.size()));
                for(var p:nearby) tell(p,"wave",index+1,wave().label(),BestAssaultWave.percent(players));
            }
            elapsed+=10;if (elapsed>=4800) return "timeout";
            int large=0,pressure=0;
            for(var uuid:units) {
                if (!(w.getEntity(uuid) instanceof Mob m) || !m.isAlive()) continue;
                if (m instanceof BestLegion u && u.kind()==BestLegion.Kind.DELUGE) large++;
                if (!BestSquad.stunned(m) && m.getPersistentData().getBoolean(PUSH) && m.distanceToSqr(center.getCenter())<=16
                        && BestSquad.clear(m,m.getEyePosition(),center.above().getCenter())) pressure++;
            }
            if (pressure>0 && elapsed%20==0) {
                core=Math.max(0,core-Math.min(12,pressure*3));
                w.playSound(null,center,net.minecraft.sounds.SoundEvents.ANVIL_LAND,net.minecraft.sounds.SoundSource.HOSTILE,.6f,1.6f);
                if (core==0) return "lost";
            }
            var list=wave().budget(tier,players);
            if (cursor<list.size()) {
                Unit next=list.get(cursor);
                if (next==Unit.ELITE?large>=2:units.size()-large>=40) return null;
                if (deploy(w,next)) blocked=0;
                else if ((blocked+=10)>=400) return "blocked";
                return null;
            }
            if (!units.isEmpty()) return null;
            if (waveHits.isEmpty()) return "inactive";
            if (index+1==plan.size()) return "won";
            index++;elapsed=cursor=blocked=0;ready=200;waveHits.clear();return null;
        }
        CompoundTag save() {
            var t=new CompoundTag();t.putUUID("Id",id);t.putUUID("Owner",owner);t.putLong("Center",center.asLong());t.putLong("Seed",seed);
            t.putInt("Tier",tier);t.putInt("Wave",index);t.putInt("Cursor",cursor);t.putInt("Core",core);t.putInt("Players",players);
            t.putInt("Ready",ready);t.putInt("Elapsed",elapsed);t.putInt("Absent",absent);t.putInt("Blocked",blocked);
            t.putBoolean("Paused",paused);t.putInt("PauseBudget",pauseBudget);
            t.put("Units",ids(units));t.put("Contributors",ids(contributors));t.put("Hits",ids(waveHits));return t;
        }
        static Run read(CompoundTag t) {
            int tier=t.getInt("Tier");if (tier<1 || tier>3 || !t.hasUUID("Id") || !t.hasUUID("Owner")) return null;
            var r=new Run(t.getUUID("Id"),t.getUUID("Owner"),BlockPos.of(t.getLong("Center")),tier,t.getLong("Seed"));
            r.index=t.getInt("Wave");r.cursor=t.getInt("Cursor");r.core=t.getInt("Core");r.players=Math.clamp(t.getInt("Players"),1,10);
            if (r.index<0 || r.index>=r.plan.size() || r.cursor<0 || r.cursor>r.wave().budget(tier,r.players).size() || r.core<=0 || r.core>100) return null;
            r.ready=t.getInt("Ready");r.elapsed=t.getInt("Elapsed");r.absent=t.getInt("Absent");r.blocked=t.getInt("Blocked");
            r.paused=t.getBoolean("Paused");r.pauseBudget=t.getInt("PauseBudget");
            readIds(t,"Units",r.units);readIds(t,"Contributors",r.contributors);readIds(t,"Hits",r.waveHits);return r;
        }
    }
    void start(ServerLevel w,BlockPos pos,ServerPlayer p,int tier,long seed) {
        if (tier<1 || tier>3 || w.dimension()!=Level.OVERWORLD || p.serverLevel()!=w || !eligible(p) || !p.mayBuild() || !w.hasChunkAt(pos) || !w.mayInteract(p,pos)
                || w.getDifficulty()==Difficulty.PEACEFUL || p.distanceToSqr(pos.getCenter())>36 || !w.getBlockState(pos).is(BLOCK.get())) { tell(p,"denied");return; }
        if (cleared(p)<tier-1) { tell(p,"locked");return; }
        for(var other:active.values()) if (other.center.distSqr(pos)<=4*RADIUS*RADIUS || other.owner.equals(p.getUUID())) { tell(p,"overlap");return; }
        var r=new Run(UUID.randomUUID(),p.getUUID(),pos,tier,seed);
        boolean clear=false;
        for(int i=0;i<12;i++) if (BestAssaultWave.landing(w,pos,i*Math.PI/6,26,Unit.SAPPER)!=null) { clear=true;break; }
        if (!clear) { tell(p,"blocked");return; }
        if (!Lingchuan.consume(p,Map.of("common",tier*2),true)) { tell(p,"cost",tier*2);return; }
        r.players=Math.min(10,r.defenders(w).size());active.put(pos.asLong(),r);setDirty();tell(p,"started");
    }
    boolean control(ServerLevel w,BlockPos pos,ServerPlayer p) {
        var r=active.get(pos.asLong());if (r==null) return false;
        if (!r.owner.equals(p.getUUID()) && !p.hasPermissions(2)) { tell(p,"owner");return true; }
        if (p.isShiftKeyDown()) {
            if (p.getUUID().equals(r.cancelBy) && w.getGameTime()<r.confirmUntil) cancel(w,pos);
            else { r.confirmUntil=w.getGameTime()+100;r.cancelBy=p.getUUID();tell(p,"abort"); }
        } else {
            r.cancelBy=null;
            if (r.ready<=0 || r.pauseBudget<=0) tell(p,"busy");
            else { r.paused=!r.paused;setDirty();tell(p,r.paused?"hold":"resume"); }
        }
        return true;
    }
    void cancel(ServerLevel w,BlockPos pos) { var r=active.get(pos.asLong());if (r!=null) finish(w,r,"cancelled"); }
    private void finish(ServerLevel w,Run r,String reason) {
        if (!active.remove(r.center.asLong(),r)) return;
        setDirty();r.bar.removeAllPlayers();
        for(var id:r.units) {
            var e=w.getEntity(id);if (e!=null && tagged(e,r)) e.discard();
        }
        for(var p:r.defenders(w)) {
            tell(p,reason);
            if (!reason.equals("won") || !r.contributors.contains(p.getUUID())) continue;
            if (cleared(p)>=r.tier-1) progress.merge(p.getUUID(),r.tier,Math::max);
            BestSalvage.reward(p,r.tier);
        }
    }
    @SubscribeEvent public static void tick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel w) || w.dimension()!=Level.OVERWORLD || w.getGameTime()%10!=0) return;
        get(w).step(w);
    }
    void step(ServerLevel w) {
        if (active.isEmpty()) return;
        for(var r:List.copyOf(active.values())) {
            String reason=r.tick(w);if (reason!=null) finish(w,r,reason);
        }
        setDirty();
    }
    static boolean marked(Entity e) { return e.getPersistentData().hasUUID(RUN); }
    private static boolean tagged(Entity e,Run r) { return marked(e) && e.getPersistentData().getUUID(RUN).equals(r.id); }
    private static Run run(Entity e) {
        if (!(e.level() instanceof ServerLevel w) || !marked(e)) return null;
        Run r=get(w).active.get(e.getPersistentData().getLong(SITE));return r!=null && tagged(e,r)?r:null;
    }
    static void projectile(Entity from,Entity shot) {
        if (!marked(from)) return;
        var data=from.getPersistentData();shot.getPersistentData().putUUID(RUN,data.getUUID(RUN));shot.getPersistentData().putLong(SITE,data.getLong(SITE));
    }
    static float scale(BestLegion mob) { return Math.clamp(mob.getPersistentData().getInt(SCALE),100,200)/100f; }
    static boolean allowed(Mob m,LivingEntity victim) {
        if (!marked(m)) return true;
        var r=run(m);return r!=null && r.inside(victim);
    }
    static boolean advance(Mob m) {
        if (!m.getPersistentData().getBoolean(PUSH)) return false;
        var r=run(m);if (r==null) return false;
        Vec3 c=r.center.getCenter();double distance=m.distanceToSqr(c);
        if (distance<=9 || m.getTarget()!=null && m.distanceToSqr(m.getTarget())<=16) return false;
        m.setTarget(null);
        if ((m.tickCount+m.getId())%10==0 && BestMechMissile.chunksLoaded(m.level(),m.position(),c)) {
            Vec3 next=m.position().lerp(c,Math.min(1,12/Math.sqrt(distance)));
            m.getNavigation().moveTo(next.x,next.y+.5,next.z,1.15);
        }
        return true;
    }
    @SubscribeEvent public static void cleanup(EntityTickEvent.Pre event) {
        var e=event.getEntity();if (e.level().isClientSide || !(BestSquad.friendly(e) || e instanceof BestLegionRound || e instanceof net.minecraft.world.entity.projectile.Arrow) || !marked(e)) return;
        var r=run(e);
        if (r==null || e instanceof Mob && !r.units.contains(e.getUUID())) { e.discard();event.setCanceled(true);return; }
        if (!r.inside(e)) {
            if (e instanceof Mob mob) {
                Vec3 home=BestSquad.anchor(mob);
                if (home!=null && e.level().hasChunksAt(BlockPos.containing(home).offset(-2,0,-2),BlockPos.containing(home).offset(2,0,2)) && e.level().noCollision(mob,mob.getBoundingBox().move(home.subtract(mob.position())))) {
                    mob.setPos(home);mob.setTarget(null);mob.getNavigation().stop();mob.setDeltaMovement(Vec3.ZERO);
                } else event.setCanceled(true);
            } else { e.discard();event.setCanceled(true); }
        }
    }
    @SubscribeEvent public static void contribution(LivingDamageEvent.Post event) {
        var e=event.getEntity();if (event.getNewDamage()<=0 || !marked(e)) return;
        var r=run(e);if (r==null || !r.units.contains(e.getUUID())) return;
        var source=event.getSource().getEntity();
        var p=source instanceof ServerPlayer player?player:source!=null && source.getControllingPassenger() instanceof ServerPlayer pilot?pilot:null;
        if (p!=null && eligible(p) && r.inside(p)) { r.contributors.add(p.getUUID());r.waveHits.add(p.getUUID());get(p.serverLevel()).setDirty(); }
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void death(LivingDeathEvent event) { removed(event.getEntity()); }
    static void removed(LivingEntity e) {
        var r=run(e);if (r!=null && r.units.remove(e.getUUID())) get((ServerLevel)e.level()).setDirty();
    }
    private static ListTag ids(Set<UUID> ids) { var out=new ListTag();for(var id:ids) out.add(NbtUtils.createUUID(id));return out; }
    private static void readIds(CompoundTag t,String key,Set<UUID> set) { for(var id:t.getList(key,Tag.TAG_INT_ARRAY)) set.add(NbtUtils.loadUUID(id)); }
    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider lookup) {
        var runs=new ListTag();active.values().forEach(r->runs.add(r.save()));tag.put("Runs",runs);
        var done=new ListTag();progress.forEach((id,n)->{ var t=new CompoundTag();t.putUUID("Player",id);t.putInt("Tier",n);done.add(t); });tag.put("Progress",done);return tag;
    }
    static BestAssault load(CompoundTag tag,HolderLookup.Provider lookup) {
        var data=new BestAssault();
        for(var t:tag.getList("Runs",Tag.TAG_COMPOUND)) { var r=Run.read((CompoundTag)t);if (r!=null) data.active.put(r.center.asLong(),r); }
        for(var t:tag.getList("Progress",Tag.TAG_COMPOUND)) { var row=(CompoundTag)t;data.progress.put(row.getUUID("Player"),Math.clamp(row.getInt("Tier"),0,3)); }
        return data;
    }
}
