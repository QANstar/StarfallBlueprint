package cn.starfall.blueprint;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;

/** Field salvage is kill-based. Assault loot is settled only at victory, never on aborted waves. */
@EventBusSubscriber(modid=StarfallBlueprint.ID)
public final class BestSalvage {
    private BestSalvage() {}
    static final String SCRAP="best_mechanical_scrap",SERVO="best_military_servo",PLATE="best_armor_fragment",
            FIRE="best_fire_control_fragment",CORE="best_command_core";
    static String material(LivingEntity e) {
        if (BestSquad.sapper(e)) return SCRAP;
        if (BestSquad.hammer(e)) return SERVO;
        if (e instanceof FurnaceRepairDrone drone && drone.fieldRepair()) return SERVO;
        if (!(e instanceof BestLegion u)) return null;
        return switch(u.kind()) {
            case SAW_SPIDER,THUNDER_MINE,RECON_WING -> SCRAP;
            case SLAG_THROWER -> SERVO;
            case RIVET_GUARD,SKYLANCER,SIEGE_CARRIER -> FIRE;
            case BASTION,BORER -> PLATE;
            case DELUGE -> CORE;
        };
    }
    @SubscribeEvent public static void drops(LivingDropsEvent event) {
        var e=event.getEntity();String key=material(e);
        if (key==null || BestAssault.marked(e) || !(event.getSource().getEntity() instanceof ServerPlayer p) || !BestAssault.eligible(p)) return;
        event.getDrops().add(new ItemEntity(e.level(),e.getX(),e.getY(),e.getZ(),CatalogueContent.stack(key,1)));
    }
    static void reward(ServerPlayer p,int tier) {
        var inv=p.getInventory();inv.placeItemBackInInventory(CatalogueContent.stack(SCRAP,4*tier));
        inv.placeItemBackInInventory(CatalogueContent.stack(SERVO,tier));
        if (tier>=2) {
            inv.placeItemBackInInventory(CatalogueContent.stack(PLATE,tier));
            inv.placeItemBackInInventory(CatalogueContent.stack(FIRE,tier));
        }
        if (tier==3) inv.placeItemBackInInventory(CatalogueContent.stack(CORE,1));
        BestAssaultBeacon.tell(p,"reward."+tier);
    }
}
