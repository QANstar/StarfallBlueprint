package cn.starfall.blueprint;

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
    static final DeferredRegister<EntityType<?>> TYPES =
            DeferredRegister.create(Registries.ENTITY_TYPE, StarfallBlueprint.ID);
    public static final DeferredHolder<EntityType<?>, EntityType<GalaShow>> TYPE = TYPES.register(
            "gala_show", () -> EntityType.Builder.of(GalaShow::new, MobCategory.MISC)
                    .sized(.1f,.1f).clientTrackingRange(14).updateInterval(20)
                    .noSave().noSummon().fireImmune().build(StarfallBlueprint.id("gala_show").toString()));
    public static final DeferredItem<Item> REEL = StarfallBlueprint.ITEMS.register("gala_reel",
            () -> new Item(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC)) {
                @Override public void appendHoverText(ItemStack stack, TooltipContext context,
                                                      List<Component> lines, TooltipFlag flag) {
                    lines.add(Component.translatable("gala.controls"));
                    lines.add(Component.translatable("gala.stage"));
                }

                @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
                    var stack = player.getItemInHand(hand);
                    if (!player.isCreative()) return InteractionResultHolder.fail(stack);
                    if (!level.isClientSide) {
                        var nearby = level.getEntitiesOfClass(GalaShow.class, new AABB(player.blockPosition()).inflate(160));
                        if (player.isShiftKeyDown()) {
                            for (var show : nearby) if (player.getUUID().equals(show.owner)) show.discard();
                        } else if (!nearby.isEmpty()) {
                            player.displayClientMessage(Component.translatable("gala.busy"), true);
                        } else {
                            var show = new GalaShow(TYPE.get(), level);
                            show.owner = player.getUUID();
                            show.setPos(player.position());
                            show.setYRot(player.getYRot());
                            show.entityData.set(START, level.getGameTime());
                            level.addFreshEntity(show);
                        }
                    }
                    return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
                }
            });

    private static final EntityDataAccessor<Long> START =
            SynchedEntityData.defineId(GalaShow.class, EntityDataSerializers.LONG);
    private UUID owner;

    public GalaShow(EntityType<? extends GalaShow> type, Level level) {
        super(type, level);
        noPhysics = true;
        noCulling = true;
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) { builder.define(START, 0L); }
    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}
    @Override public boolean shouldRenderAtSqrDistance(double distance) { return distance < 224 * 224; }

    public float seconds(float partial) {
        return Math.max(0, (level().getGameTime() - entityData.get(START) + partial) / 20f);
    }

    @Override public void tick() {
        super.tick();
        if (!level().isClientSide && seconds(0) >= 90) discard();
    }
}
