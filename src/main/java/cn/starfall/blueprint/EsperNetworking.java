package cn.starfall.blueprint;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class EsperNetworking {
    public record Slot(int skill, int rank, int ticks) {}

    public record ViewInput(Vec3 movement, float yaw, float pitch) implements CustomPacketPayload {
        static final Type<ViewInput> TYPE = new Type<>(StarfallBlueprint.id("esper_view_input"));
        static final StreamCodec<RegistryFriendlyByteBuf, ViewInput> CODEC = StreamCodec.of((buf, msg) -> {
            writeVec(buf, msg.movement); buf.writeFloat(msg.yaw).writeFloat(msg.pitch);
        }, buf -> new ViewInput(readVec(buf), buf.readFloat(), buf.readFloat()));
        @Override public Type<ViewInput> type() { return TYPE; }
    }
    public record ViewState(boolean enabled, Vec3 eye, float range) implements CustomPacketPayload {
        static final Type<ViewState> TYPE = new Type<>(StarfallBlueprint.id("esper_view_state"));
        static final StreamCodec<RegistryFriendlyByteBuf, ViewState> CODEC = StreamCodec.of((buf, msg) -> {
            buf.writeBoolean(msg.enabled); writeVec(buf, msg.eye); buf.writeFloat(msg.range);
        }, buf -> new ViewState(buf.readBoolean(), readVec(buf), buf.readFloat()));
        @Override public Type<ViewState> type() { return TYPE; }
    }

    public record Hud(boolean enabled, int school, int power, int capacity, int charge, int control, int xp, int goal, List<Slot> slots)
            implements CustomPacketPayload {
        static final Type<Hud> TYPE = new Type<>(StarfallBlueprint.id("esper_hud"));
        static final StreamCodec<RegistryFriendlyByteBuf, Hud> CODEC = StreamCodec.of((buf, msg) -> {
            buf.writeBoolean(msg.enabled).writeByte(msg.school);
            buf.writeVarInt(msg.power).writeVarInt(msg.capacity).writeVarInt(msg.charge);
            buf.writeByte(msg.control);
            buf.writeVarInt(msg.xp).writeVarInt(msg.goal);
            for (Slot slot : msg.slots) buf.writeByte(slot.skill).writeByte(slot.rank).writeShort(slot.ticks);
        }, buf -> {
            boolean enabled = buf.readBoolean();
            int school = buf.readByte(), power = buf.readVarInt(), capacity = buf.readVarInt(), charge = buf.readVarInt();
            int control = buf.readByte(), xp = buf.readVarInt(), goal = buf.readVarInt();
            List<Slot> slots = new ArrayList<>(Esper.SLOTS);
            for (int i = 0; i < Esper.SLOTS; i++) slots.add(new Slot(buf.readByte(), buf.readUnsignedByte(), buf.readUnsignedShort()));
            return new Hud(enabled, school, power, capacity, charge, control, xp, goal, List.copyOf(slots));
        });
        @Override public Type<Hud> type() { return TYPE; }
    }

    public enum Pattern { RIFT, SLICE, SHATTER, PORTAL, GUARD, BIND, WAKE, COLLAPSE, BUBBLE_IMPACT, LIGHTNING, ELECTRIC_RING, ELECTRIC_HIT, SINGULARITY, DETONATION, TARGET_SLASH, WARP, GUARD_MELEE, ORB, RAIL, DOME, GRID, NOVA,
        QUANTUM, Q_RAY, Q_FIELD, Q_BURST, SUN, SOLAR_FLARE, ICE, VORTEX, FLAME_WAVE, FIRE_JET, ICE_RAIN, FROST_SWORD }

    public record StrataPreview(net.minecraft.core.Direction normal, List<net.minecraft.core.BlockPos> faces)
            implements CustomPacketPayload {
        static final Type<StrataPreview> TYPE = new Type<>(StarfallBlueprint.id("strata_preview"));
        static final StreamCodec<RegistryFriendlyByteBuf,StrataPreview> CODEC = StreamCodec.of((buf,msg)->{
            buf.writeEnum(msg.normal);
            buf.writeCollection(msg.faces,(b,pos)->b.writeBlockPos(pos));
        },buf->new StrataPreview(buf.readEnum(net.minecraft.core.Direction.class),buf.readList(b->b.readBlockPos())));
        @Override public Type<StrataPreview> type() { return TYPE; }
    }

    public record Fracture(Pattern pattern, Vec3 center, Vec3 normal, float radius, int life, long seed)
            implements CustomPacketPayload {
        static final Type<Fracture> TYPE = new Type<>(StarfallBlueprint.id("esper_fracture"));
        static final StreamCodec<RegistryFriendlyByteBuf, Fracture> CODEC = StreamCodec.of((buf, msg) -> {
            buf.writeEnum(msg.pattern);
            writeVec(buf, msg.center);
            writeVec(buf, msg.normal);
            buf.writeFloat(msg.radius).writeByte(msg.life).writeLong(msg.seed);
        }, buf -> new Fracture(buf.readEnum(Pattern.class), readVec(buf), readVec(buf),
                buf.readFloat(), buf.readUnsignedByte(), buf.readLong()));
        @Override public Type<Fracture> type() { return TYPE; }
    }

    public record Aura(int entity, int kind, int amount, int life) implements CustomPacketPayload {
        private static final Type<Aura> TYPE = new Type<>(StarfallBlueprint.id("esper_aura"));
        private static final StreamCodec<RegistryFriendlyByteBuf, Aura> CODEC = StreamCodec.of(
                (buf, msg) -> buf.writeVarInt(msg.entity).writeByte(msg.kind).writeByte(msg.amount).writeByte(msg.life),
                buf -> new Aura(buf.readVarInt(), buf.readUnsignedByte(), buf.readUnsignedByte(), buf.readUnsignedByte()));
        public static final int GUARD = 0, VOLLEY = 1, CHARGING = 2;
        @Override public Type<Aura> type() { return TYPE; }
    }

    static void register(RegisterPayloadHandlersEvent event) {
        var registry = event.registrar("2");
        registry.playToServer(ViewInput.TYPE, ViewInput.CODEC, (msg, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer p) EsperProjection.input(p, msg);
        }));
        registry.playToClient(ViewState.TYPE, ViewState.CODEC, (msg, ctx) -> ctx.enqueueWork(() ->
                cn.starfall.blueprint.client.EsperProjectionClient.receive(msg)));
        registry.playToServer(Esper.Cast.TYPE, Esper.Cast.CODEC, (msg, ctx) -> ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer p)) return;
            if (msg.slot() == Esper.Cast.TOGGLE) Esper.toggleMode(p);
            else if (msg.slot()>=Esper.Cast.GRAB && msg.slot()<=Esper.Cast.FAR) {
                SpatialControl.input(p,msg.slot());
                sync(p,Esper.data(p),p.serverLevel().getServer().overworld().getGameTime());
            }
            else if (msg.slot() == Esper.Cast.CANCEL_CHARGE) { EsperVolley.cancel(p); EsperChannel.cancel(p); }
            else if (msg.slot() >= Esper.Cast.HOLD && msg.slot() < Esper.Cast.HOLD + Esper.SLOTS) {
                long now = p.serverLevel().getServer().overworld().getGameTime();
                EsperChannel.hold(p, msg.slot() - Esper.Cast.HOLD, now);
                EsperVolley.hold(p, msg.slot() - Esper.Cast.HOLD, now);
            }
            else if (msg.slot() >= Esper.Cast.RELEASE && msg.slot() < Esper.Cast.RELEASE + Esper.SLOTS) {
                long now = p.serverLevel().getServer().overworld().getGameTime();
                if (EsperChannel.release(p, msg.slot() - Esper.Cast.RELEASE, now)
                        || EsperVolley.release(p, msg.slot() - Esper.Cast.RELEASE, now)) sync(p, Esper.data(p), now);
            }
            else if (Esper.cast(p, msg.slot())) sync(p, Esper.data(p), p.serverLevel().getServer().overworld().getGameTime());
        }));
        registry.playToClient(Hud.TYPE, Hud.CODEC, (msg, ctx) -> ctx.enqueueWork(() ->
                cn.starfall.blueprint.client.EsperClient.receive(msg)));
        registry.playToClient(StrataPreview.TYPE,StrataPreview.CODEC,(msg,ctx)->ctx.enqueueWork(()->
                cn.starfall.blueprint.client.EsperFractureRenderer.previewStrata(msg)));
        registry.playToClient(Fracture.TYPE, Fracture.CODEC, (msg, ctx) -> ctx.enqueueWork(() ->
                cn.starfall.blueprint.client.EsperFractureRenderer.receive(msg)));
        registry.playToClient(Aura.TYPE, Aura.CODEC, (msg, ctx) -> ctx.enqueueWork(() ->
                cn.starfall.blueprint.client.EsperFractureRenderer.receiveAura(msg)));
    }

    static void sync(ServerPlayer p, CompoundTag data, long now) {
        var school = Esper.school(data);
        List<Slot> slots = new ArrayList<>(Esper.SLOTS);
        for (int i = 0; i < Esper.SLOTS; i++) {
            int index = Esper.slot(data, i);
            if (index < 0 || index >= Esper.SKILLS.length) slots.add(new Slot(-1, 0, 0));
            else {
                var skill = Esper.SKILLS[index];
                slots.add(new Slot(index, Esper.level(data, skill),
                        (int) Math.clamp(data.getLong("Ready_" + skill.key) - now, 0, 65535)));
            }
        }
        PacketDistributor.sendToPlayer(p, new Hud(data.getBoolean("Mode"), school == null ? -1 : school.ordinal(),
                data.getInt("Power"), data.getInt("Max"), data.getInt(school == Esper.School.QUANTUM ? "Coherence"
                        : school == Esper.School.THERMAL ? "Heat" : "Charge"), SpatialControl.mode(p),
                Esper.xp(data), Esper.rank(data) < Esper.MAX_RANK ? Esper.rankPrice(Esper.rank(data)) : 0, List.copyOf(slots)));
    }

    static void fracture(ServerLevel level, Pattern pattern, Vec3 center, Vec3 normal, float size, int life) {
        var effect = new Fracture(pattern, center, normal, size, life, level.random.nextLong());
        PacketDistributor.sendToPlayersNear(level, null, center.x, center.y, center.z, 72,
                effect);
        EsperProjection.sendRemoteFracture(level, effect);
    }
    static void aura(ServerPlayer player, int kind, int count, int life) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new Aura(player.getId(), kind, count, life));
    }

    private static void writeVec(RegistryFriendlyByteBuf buf, Vec3 vec) {
        buf.writeDouble(vec.x).writeDouble(vec.y).writeDouble(vec.z);
    }
    private static Vec3 readVec(RegistryFriendlyByteBuf buf) {
        return new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
    }
    private EsperNetworking() {}
}
