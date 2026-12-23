package cn.starfall.blueprint;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.component.ItemAttributeModifiers;

/** Collectors stop at diamond. Zhenyuan grants netherite to the mech, never to its removable arm. */
public final class ToolTierUpgrades {
    public static final String KEY = "StarfallToolTier";
    public static final int IRON = 0, DIAMOND = 1, NETHERITE = 2;

    private static final ResourceLocation FRAME_ARMOR_ID = StarfallBlueprint.id("best_frame_tier_armor");
    private static final ResourceLocation FRAME_TOUGH_ID = StarfallBlueprint.id("best_frame_tier_toughness");
    private static final ResourceLocation FRAME_KB_ID = StarfallBlueprint.id("best_frame_tier_kb");

    private ToolTierUpgrades() {}

    public static boolean supports(ItemStack stack) {
        if (stack.isEmpty()) return false;
        return stack.is(CatalogueContent.item("best_cutter"))
                || stack.is(CatalogueContent.item("sample_pick"))
                || !BestMechArms.key(stack).isEmpty();
    }

    public static int baseTier(ItemStack stack) {
        return BestMechArms.HEAVY_DRILL.equals(BestMechArms.key(stack)) ? DIAMOND : IRON;
    }

    private static int maxTier(ItemStack stack) {
        return BestMechArms.key(stack).isEmpty() ? NETHERITE : DIAMOND;
    }

    public static int tier(ItemStack stack) {
        if (!supports(stack)) return IRON;
        int stored = CatalogueEquipment.getData(stack).getInt(KEY);
        return Math.clamp(stored, baseTier(stack), maxTier(stack));
    }

    public static boolean canUpgradeTo(ItemStack stack, int targetTier) {
        if (!supports(stack) || targetTier > maxTier(stack)) return false;
        int current = tier(stack);
        return (targetTier == DIAMOND && current == IRON) || (targetTier == NETHERITE && current == DIAMOND);
    }

    public static ItemStack upgrade(ItemStack original, int targetTier) {
        if (!canUpgradeTo(original, targetTier)) return ItemStack.EMPTY;
        ItemStack out = original.copyWithCount(1);
        applyTier(out, targetTier);
        return out;
    }

    public static void applyTier(ItemStack stack, int targetTier) {
        int clamped = Math.clamp(targetTier, baseTier(stack), maxTier(stack));
        var data = CatalogueEquipment.getData(stack);
        data.putInt(KEY, clamped);
        CatalogueEquipment.setData(stack, data);

        Tiers vanillaTier = clamped >= NETHERITE ? Tiers.NETHERITE : clamped == DIAMOND ? Tiers.DIAMOND : Tiers.IRON;
        if (stack.is(CatalogueContent.item("best_cutter"))) {
            stack.set(DataComponents.TOOL, vanillaTier.createToolProperties(BlockTags.MINEABLE_WITH_PICKAXE));
        } else if (stack.is(CatalogueContent.item("sample_pick"))) {
            stack.set(DataComponents.TOOL, vanillaTier.createToolProperties(BlockTags.MINEABLE_WITH_PICKAXE));
            int newMax = clamped >= NETHERITE ? 2031 : clamped == DIAMOND ? 1561 : 300;
            int oldMax = Math.max(1, stack.getMaxDamage());
            int damage = stack.getDamageValue();
            stack.set(DataComponents.MAX_DAMAGE, newMax);
            stack.setDamageValue(Math.clamp(damage * newMax / oldMax, 0, newMax - 1));
        } else if (stack.is(CatalogueContent.item("best_frame"))) {
            var builder = ItemAttributeModifiers.builder();
            if (clamped >= DIAMOND) {
                double armor = clamped >= NETHERITE ? 6.0 : 4.0;
                double tough = clamped >= NETHERITE ? 2.0 : 1.0;
                builder.add(Attributes.ARMOR, new AttributeModifier(FRAME_ARMOR_ID, armor, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.LEGS);
                builder.add(Attributes.ARMOR_TOUGHNESS, new AttributeModifier(FRAME_TOUGH_ID, tough, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.LEGS);
                if (clamped >= NETHERITE) {
                    builder.add(Attributes.KNOCKBACK_RESISTANCE, new AttributeModifier(FRAME_KB_ID, 0.1, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.LEGS);
                }
            }
            stack.set(DataComponents.ATTRIBUTE_MODIFIERS, builder.build());
        }
    }

    public static ItemStack mechToolFor(String armKey, int armTier, boolean zhenyuan) {
        int effective = zhenyuan ? NETHERITE : Math.clamp(armTier, BestMechArms.HEAVY_DRILL.equals(armKey) ? DIAMOND : IRON, DIAMOND);
        boolean excavator = BestMechArms.EXCAVATOR.equals(armKey) || BestMechArms.HEAVY_EXCAVATOR.equals(armKey);
        if (excavator) {
            return new ItemStack(effective >= NETHERITE ? Items.NETHERITE_SHOVEL
                    : effective == DIAMOND ? Items.DIAMOND_SHOVEL : Items.IRON_SHOVEL);
        }
        return new ItemStack(effective >= NETHERITE ? Items.NETHERITE_PICKAXE
                : effective == DIAMOND ? Items.DIAMOND_PICKAXE : Items.IRON_PICKAXE);
    }

    public static int cutterCost(ItemStack stack) {
        int t = tier(stack);
        return t >= NETHERITE ? 128 : t == DIAMOND ? 192 : 256;
    }

    public static Component tierBadge(int tier) {
        return switch (tier) {
            case NETHERITE -> Component.literal("材质等级：下界合金级").withStyle(ChatFormatting.LIGHT_PURPLE);
            case DIAMOND -> Component.literal("材质等级：钻石级").withStyle(ChatFormatting.AQUA);
            default -> Component.literal("材质等级：铁级（可在锻造台/装配台升级）").withStyle(ChatFormatting.GRAY);
        };
    }

    public static void appendTierLine(ItemStack stack, List<Component> lines) {
        if (supports(stack)) lines.add(tierBadge(tier(stack)));
    }
}
