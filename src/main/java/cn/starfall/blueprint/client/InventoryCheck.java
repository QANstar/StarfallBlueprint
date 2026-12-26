package cn.starfall.blueprint.client;

import cn.starfall.blueprint.CatalogueEquipment;
import cn.starfall.blueprint.NightKatana;
import cn.starfall.blueprint.StarfallBlueprint;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.ArrayList;
import java.util.List;

/** Opt-in, world-free sprite source and GUI contact sheet for tools/inventory_art.py. */
final class InventoryCheck extends Screen {
    private final List<ItemStack> items = new ArrayList<>();
    private int page, frames;
    private boolean captured;

    private InventoryCheck() {
        super(Component.literal("Inventory"));
        BuiltInRegistries.ITEM.keySet().stream()
                .filter(id -> id.getNamespace().equals(StarfallBlueprint.ID)).sorted()
                .map(id -> new ItemStack(BuiltInRegistries.ITEM.get(id))).forEach(items::add);
        org.slf4j.LoggerFactory.getLogger(InventoryCheck.class).info("Inventory keys: {}", items.stream()
                .map(s -> BuiltInRegistries.ITEM.getKey(s.getItem()).getPath()).toList());
        for (int form = 1; form < 8; form++) {
            var sword = new ItemStack(NightKatana.SWORD.get());
            var data = new CompoundTag();
            data.putBoolean("Reach", (form & 1) != 0);
            data.putBoolean("Ember", (form & 2) != 0);
            data.putBoolean("Drawn", (form & 4) != 0);
            CatalogueEquipment.setData(sword, data);
            items.add(sword);
        }
        for (String key : List.of("best_industrial_mech", "best_mech", "best_combat_mech", "best_universal_mech")) {
            var mech = new ItemStack(BuiltInRegistries.ITEM.get(StarfallBlueprint.id(key)));
            mech.set(DataComponents.ITEM_NAME, Component.translatable("item.starfall_blueprint.creative_mech"));
            items.add(mech);
        }
    }

    static void check(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getOverlay() != null) return;
        if (mc.screen instanceof TitleScreen) mc.setScreen(new InventoryCheck());
        if (!(mc.screen instanceof InventoryCheck view) || view.frames < 5 || view.captured) return;
        view.captured = true;
        Screenshot.grab(mc.gameDirectory, "inventory-" + view.page + ".png", mc.getMainRenderTarget(),
                message -> mc.execute(() -> {
                    if (++view.page > 1 + (view.items.size() - 1) / view.capacity()) mc.stop();
                    view.frames = 0;
                    view.captured = false;
                }));
    }

    private int capacity() {
        return (width / 20) * (height / 20);
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, width, height, page == 0 ? 0xffff00ff : 0xffc6c6c6);
        if (page == 0) {
            for (int cell = 0; cell < 14; cell++) entity(g, cell);
        } else {
            int first = (page - 1) * capacity();
            for (int i = 0; i < capacity() && first + i < items.size(); i++) {
                int x = i % (width / 20) * 20 + 2, y = i / (width / 20) * 20 + 2;
                g.fill(x, y, x + 16, y + 16, 0xff8b8b8b);
                g.renderItem(items.get(first + i), x, y);
            }
        }
        g.flush();
        frames++;
    }

    // Five columns by three rows. Keep in sync with the entity keys in the art tool.
    private void entity(GuiGraphics g, int cell) {
        var layers = minecraft.getEntityModels();
        var pose = g.pose();
        var buffers = g.bufferSource();
        g.flush();
        Lighting.setupFor3DItems();
        pose.pushPose();
        pose.translate((cell % 5 + .5f) * width / 5, (cell / 5 + .5f) * height / 3, 180);
        float unit = Math.min(width / 5f, height / 3f);
        int light = 15728880, overlay = OverlayTexture.NO_OVERLAY;
        if (cell < 9) {
            var armor = new BlackDogArmorModel(layers.bakeLayer(BlackDogArmorModel.LAYER));
            var data = new CompoundTag();
            if (cell < 4) {
                armor.prepare(new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST,
                        EquipmentSlot.LEGS, EquipmentSlot.FEET}[cell], data);
                armor.young = false;
            } else {
                int[] tiers = new int[8];
                tiers[new int[]{0, 1, 5, 7, 2}[cell - 4]] = 3;
                data.putIntArray("ChassisTiers", tiers);
                armor.workstation(data);
            }
            armor.leftLeg.x += 1.6f;
            armor.rightLeg.x -= 1.6f;
            if (cell == 7) {
                armor.leftArm.x -= 1.7f;
                armor.rightArm.x += 1.7f;
            }
            if (cell == 3) {
                armor.leftLeg.getChild("shin").visible = true;
                armor.rightLeg.getChild("shin").visible = true;
            }
            float scale = unit * new float[]{.95f,.60f,.72f,.85f,.95f,.95f,.6f,.6f,2.3f}[cell];
            pose.scale(scale, scale, scale);
            pose.mulPose(Axis.XP.rotationDegrees(-15));
            pose.mulPose(Axis.YP.rotationDegrees(cell == 4 ? 208 : cell == 2 || cell == 3 ? 166 : 157));
            pose.translate(0, new float[]{.26f,-.34f,-.98f,-1.45f,.26f,-.34f,-.34f,-.12f,-.24f}[cell], cell == 8 ? .24f : 0);
            armor.renderToBuffer(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(
                    StarfallBlueprint.id("textures/models/armor/blackdog_exosuit.png"))), light, overlay);
        } else if (cell == 13) {
            pose.scale(unit / 8, unit / 8, unit / 8);
            pose.mulPose(Axis.XP.rotationDegrees(-62));
            pose.mulPose(Axis.YP.rotationDegrees(140));
            PeregrineModel.render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(PeregrineRenderer.TEXTURE)), light, false);
        } else {
            float scale = unit * (cell == 12 ? .36f : .15f);
            if (cell != 12) pose.translate(0, unit * .055f, 0);
            pose.scale(scale, scale, scale);
            pose.mulPose(Axis.XP.rotationDegrees(-12));
            pose.mulPose(Axis.YP.rotationDegrees(151));
            if (cell == 12) {
                pose.translate(0, -.6f, 0);
                var model = new IndustrialRenderer.Model(layers.bakeLayer(IndustrialRenderer.LAYER));
                model.renderToBuffer(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(BestMechModel.PALETTE_TEXTURE)), light, overlay);
            } else {
                var model = new BestMechModel(layers.bakeLayer(BestMechModel.LAYER));
                model.posePreview(BestMechModel.Platform.values()[cell - 9], 0);
                model.render(pose, buffers, light, overlay);
            }
        }
        g.flush();
        pose.popPose();
        Lighting.setupForFlatItems();
    }
}
