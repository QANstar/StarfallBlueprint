package cn.starfall.gala;

import cn.starfall.blueprint.StarfallBlueprint;

import java.util.List;
import java.util.UUID;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.registries.*;

/** One transient, server-timed projection. The performers never become game entities. */
public final class GalaShow extends Entity {
    public static final int DURATION=GalaClock.RESUME_UNTIL/1000;
    public static final int HOLD=GalaClock.HOLD_MS/1000;
    public static final List<Integer> SALVOS=List.of(78,85,89,93,HOLD,HOLD+4,HOLD+8);
    static final DeferredRegister<EntityType<?>> TYPES =
            DeferredRegister.create(Registries.ENTITY_TYPE, StarfallBlueprint.ID);
    public static final DeferredHolder<EntityType<?>, EntityType<GalaShow>> TYPE = TYPES.register(
            "gala_show", () -> EntityType.Builder.of(GalaShow::new, MobCategory.MISC)
                    .sized(.1f,.1f).clientTrackingRange(14).updateInterval(1)
                    .noSave().noSummon().fireImmune().build(StarfallBlueprint.id("gala_show").toString()));
    public static final DeferredItem<Item> REEL = GalaMod.ITEMS.register("gala_reel",
            () -> new Item(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC)) {
                @Override public void appendHoverText(ItemStack stack, TooltipContext context,
                                                      List<Component> lines, TooltipFlag flag) {
                    lines.add(Component.translatable("gala.controls"));
                    lines.add(Component.translatable("gala.schedule"));
                    lines.add(Component.translatable("gala.stage"));
                }

                @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
                    var stack = player.getItemInHand(hand);
                    if (!player.isCreative()) return InteractionResultHolder.fail(stack);
                    if (level instanceof net.minecraft.server.level.ServerLevel server) {
                        var director=GalaDirector.get(server);
                        var nearby = level.getEntitiesOfClass(GalaShow.class, new AABB(player.blockPosition()).inflate(160));
                        if (player.isShiftKeyDown()) {
                            if(director.stopOwned(server,player)) {
                                player.displayClientMessage(Component.translatable("gala.stopped"),true);
                                return InteractionResultHolder.consume(stack);
                            }
                            for (var show : nearby) if (player.getUUID().equals(show.owner)) {
                                show.discard();
                                player.displayClientMessage(Component.translatable("gala.stopped"),true);
                            }
                        } else if (!nearby.isEmpty() || director.near(player.position())) {
                            player.displayClientMessage(Component.translatable("gala.busy"), true);
                        } else if(hand==InteractionHand.OFF_HAND) {
                            if(GalaClock.scheduled(System.currentTimeMillis())>=0) {
                                player.displayClientMessage(Component.translatable("gala.missed"),true);
                                return InteractionResultHolder.fail(stack);
                            }
                            boolean ok=director.arm(server,player.position(),player.getYRot(),player.getUUID());
                            player.displayClientMessage(Component.translatable(ok?"gala.armed":"gala.busy"),false);
                        } else {
                            spawn(server,player.position(),player.getYRot(),player.getUUID(),0,false);
                        }
                    }
                    return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
                }
            });

    private static final EntityDataAccessor<Integer> ELAPSED =
            SynchedEntityData.defineId(GalaShow.class, EntityDataSerializers.INT);
    private final GalaClock clock = new GalaClock();
    private int lastAudio = -1;
    private UUID owner;
    private boolean scheduled;

    public GalaShow(EntityType<? extends GalaShow> type, Level level) {
        super(type, level);
        noPhysics = true;
        noCulling = true;
    }

    static GalaShow spawn(Level level,net.minecraft.world.phys.Vec3 pos,float yaw,UUID owner,int ms,boolean scheduled) {
        var show=new GalaShow(TYPE.get(),level);
        show.scheduled=scheduled;
        show.owner=owner;show.setPos(pos);show.setYRot(yaw);
        show.clock.sample(ms,System.nanoTime());
        show.entityData.set(ELAPSED,ms);
        return level.addFreshEntity(show)?show:null;
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) { builder.define(ELAPSED, GalaClock.WAITING); }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (ELAPSED.equals(key) && level().isClientSide && entityData.get(ELAPSED)!=GalaClock.WAITING)
            clock.sample(entityData.get(ELAPSED), System.nanoTime());
    }
    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}
    @Override public boolean shouldRenderAtSqrDistance(double distance) { return distance < 224 * 224; }

    public float seconds() {
        return clock.elapsed(System.nanoTime()) / 1000f;
    }

    @Override public void tick() {
        super.tick();
        int ms = scheduled ? GalaClock.playhead(System.currentTimeMillis()-GalaClock.PREMIERE)
                : clock.elapsed(System.nanoTime());
        if (level().isClientSide) {
            if (ms>=0) {
                GalaAudio.advance(this,lastAudio,ms);
                lastAudio=ms;
            }
            return;
        }
        if (ms == GalaClock.WAITING) discard();
        else entityData.set(ELAPSED, ms); // Also included in the spawn snapshot for late viewers.
    }
}
