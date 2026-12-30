package cn.starfall.blueprint;

import net.minecraft.network.chat.Component;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class BestMechNetworking {
    /** No entity id or target position is accepted from the client. */
    public record Action(int action) implements CustomPacketPayload {
        public static final Type<Action> TYPE = new Type<>(StarfallBlueprint.id("best_mech_action"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Action> CODEC = StreamCodec.of(
                (buf, value) -> buf.writeVarInt(value.action), buf -> new Action(buf.readVarInt()));
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }
    /** Continuous piloting input state (jump, sprint, primary/secondary hold, descent). Server validates authority. */
    public record PilotInput(int bits) implements CustomPacketPayload {
        public static final Type<PilotInput> TYPE = new Type<>(StarfallBlueprint.id("best_mech_pilot_input"));
        public static final StreamCodec<RegistryFriendlyByteBuf, PilotInput> CODEC = StreamCodec.of(
                (buf, value) -> buf.writeVarInt(value.bits), buf -> new PilotInput(buf.readVarInt()));
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }
    /** S2C ore sonar pulse results for the early-game light mech's 3D wireframe scanner overlay. */
    public record OrePulse(java.util.List<net.minecraft.core.BlockPos> positions, java.util.List<Integer> tiers) implements CustomPacketPayload {
        public static final Type<OrePulse> TYPE = new Type<>(StarfallBlueprint.id("industrial_ore_pulse"));
        public static final StreamCodec<RegistryFriendlyByteBuf, OrePulse> CODEC = StreamCodec.of(
                (buf, val) -> {
                    int n = Math.min(val.positions.size(), val.tiers.size());
                    buf.writeVarInt(n);
                    for (int i = 0; i < n; i++) {
                        buf.writeBlockPos(val.positions.get(i));
                        buf.writeByte(val.tiers.get(i));
                    }
                },
                buf -> {
                    int n = Math.clamp(buf.readVarInt(), 0, 256);
                    var pos = new java.util.ArrayList<net.minecraft.core.BlockPos>(n);
                    var tiers = new java.util.ArrayList<Integer>(n);
                    for (int i = 0; i < n; i++) {
                        pos.add(buf.readBlockPos());
                        tiers.add((int) buf.readByte());
                    }
                    return new OrePulse(pos, tiers);
                });
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }
    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(OrePulse.TYPE, OrePulse.CODEC, (payload, context) -> context.enqueueWork(() -> {
            if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) {
                cn.starfall.blueprint.client.BestMechOverlayRenderer.receiveOrePulse(payload.positions(), payload.tiers());
            }
        }));
        event.registrar("1").playToServer(PilotInput.TYPE, PilotInput.CODEC, (payload, context) -> context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer server && server.getVehicle() instanceof BestMechEntity mech) {
                mech.setPilotInput(server, payload.bits());
            } else if (context.player() instanceof ServerPlayer player && player.getVehicle() instanceof IndustrialMech light) {
                light.input(player, payload.bits());
            }
        }));
        event.registrar("1").playToServer(Action.TYPE, Action.CODEC, (payload, context) -> context.enqueueWork(() -> {
            if (payload.action >= BestPilotLayout.EDIT && context.player().containerMenu instanceof BestMechLoadoutMenu menu) {
                int edit = payload.action - BestPilotLayout.EDIT;
                if (menu.stillValid(context.player())) menu.mech().editPilotSlot(context.player(), edit / 32, edit % 32);
            } else if (context.player().getVehicle() instanceof IndustrialMech light) {
                if (payload.action == 8) HarvestMenu.open(context.player(), light);
                else if (payload.action == 12) light.togglePlaceMode(context.player());
                else if (payload.action >= 200 && payload.action <= 202) light.selectMode(context.player(), payload.action - 200);
            } else if (context.player().getVehicle() instanceof BestMechEntity mech) {
                if (payload.action >= BestPilotLayout.SELECT) {
                    int selection = payload.action - BestPilotLayout.SELECT;
                    mech.selectGear(context.player(), selection / 32, selection % 32);
                } else if (payload.action == 0) mech.work(context.player());
                else if (payload.action == 1) mech.toggleSupport(context.player());
                else if (payload.action == 14) mech.combatSystems().linkedSalvo(context.player());
                else if (payload.action == 13) mech.sweep(context.player());
                else if (payload.action == 2) mech.fireWeapon(context.player());
                else if (payload.action == 7) BestMechLifting.toggle(mech, context.player());
                else if (payload.action == 9) mech.toggleFlight(context.player());
                else if (payload.action == 10 || payload.action == 11) mech.combatSystems().cycleMissiles(context.player(),payload.action==11);
                else if (payload.action == 12) mech.toggleWeaponMode(context.player());
                else if (payload.action == 8) BestMechLoadoutMenu.open(context.player(), mech);
                else if (payload.action == 3 && mech.toggleCollectionMode(context.player()))
                    context.player().displayClientMessage(Component.translatable(mech.silkCollection()
                            ? "message.starfall_blueprint.mech_mining_silk" : "message.starfall_blueprint.mech_mining_fortune"), true);
                else if (payload.action == 6 && !mech.level().isClientSide
                        && mech.isAlive() && mech.getControllingPassenger() == context.player() && mech.qualifiedFor(context.player())) {
                    boolean enabled;
                    String key;
                    if (mech.hasUpgrade(BestMechProgression.CHANGCHUAN)) {
                        enabled = !BestMechSupport.isChangchuanEnabled(mech);
                        BestMechSupport.setChangchuanEnabled(mech, enabled);
                        key = "message.starfall_blueprint.mech_changchuan_support";
                    } else return;
                    context.player().displayClientMessage(Component.translatable(key, Component.translatable(enabled
                            ? "message.starfall_blueprint.mech_toggle_on" : "message.starfall_blueprint.mech_toggle_off")), true);
                }
            }
        }));
    }
    private BestMechNetworking() {}
}
