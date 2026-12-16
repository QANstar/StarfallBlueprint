package cn.starfall.blueprint;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.Vec3;

public final class WhiteDevilTrial extends Item {
    WhiteDevilTrial(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        var player = context.getPlayer();
        if (player == null || player.isSpectator()) return InteractionResult.PASS;
        if (!(context.getLevel() instanceof ServerLevel level)) return InteractionResult.SUCCESS;

        var ground = context.getClickedPos();
        var spawn = ground.above();
        if (level.getDifficulty() == Difficulty.PEACEFUL) return reject(context, "peaceful");
        if (!level.getEntitiesOfClass(WhiteDevil.class, player.getBoundingBox().inflate(48), WhiteDevil::isAlive).isEmpty()) {
            return reject(context, "active");
        }
        WhiteDevil boss = WandererWeapons.WHITE_DEVIL.get().create(level);
        if (boss == null) return InteractionResult.FAIL;
        Vec3 position = Vec3.atBottomCenterOf(spawn);
        boss.setPos(position);
        if (!level.getWorldBorder().isWithinBounds(boss.getBoundingBox()) || !level.mayInteract(player, ground)
                || !level.noCollision(boss) || level.containsAnyLiquid(boss.getBoundingBox())
                || !level.getBlockState(ground).isFaceSturdy(level, ground, net.minecraft.core.Direction.UP)) {
            return reject(context, "space");
        }

        boss.setYRot(player.getYRot() + 180);
        boss.setTarget(player);
        boss.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, WandererWeapons.DAGGER.get().getDefaultInstance());
        boss.setDropChance(net.minecraft.world.entity.EquipmentSlot.MAINHAND, 0);
        if (!level.addFreshEntity(boss)) return InteractionResult.FAIL;
        context.getItemInHand().consume(1, player);
        level.playSound(null, spawn, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.HOSTILE, 0.9F, 1.45F);
        WandererBurst.show(level, WandererBurst.Kind.BOW_IMPACT, position.add(0, 0.35, 0), new Vec3(0, 1, 0), 1);
        return InteractionResult.CONSUME;
    }

    private static InteractionResult reject(UseOnContext context, String reason) {
        context.getPlayer().displayClientMessage(Component.translatable("message.starfall_blueprint.white_devil_trial." + reason), true);
        return InteractionResult.FAIL;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        ItemTooltips.wrapped(tooltip, Component.translatable("item.starfall_blueprint.white_devil_trial.desc"), ChatFormatting.GRAY);
    }
}
