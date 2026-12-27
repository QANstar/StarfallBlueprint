package cn.starfall.blueprint;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.registries.DeferredHolder;

public class BlackDogSoldier extends Monster {
    public static final DeferredHolder<EntityType<?>,EntityType<BlackDogSoldier>> TYPE=BestMechs.TYPES.register("blackdog_soldier",
            ()->EntityType.Builder.of(BlackDogSoldier::new,MobCategory.MONSTER).sized(.62f,1.9f)
                    .build(StarfallBlueprint.id("blackdog_soldier").toString()));
    UUID commander;
    private int orphanTicks;

    BlackDogSoldier(EntityType<? extends BlackDogSoldier> type,Level level) {
        super(type,level);
        if (level.isClientSide) return;
        boolean elite=this instanceof BlackFinger;
        var data=new CompoundTag();
        data.putIntArray("ChassisTiers",elite ? new int[]{3,3,4,3,3,3,3,3}:new int[]{1,1,1,1,1,1,1,1});
        data.putInt("Abilities",elite ? (1<<Lingchuan.ABILITIES.size())-1:0);
        for (var slot:new EquipmentSlot[]{EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET}) {
            var armor=CatalogueContent.stack("blackdog_armor_"+slot.getName(),1);
            CatalogueEquipment.setData(armor,data.copy());
            setItemSlot(slot,armor);
            setDropChance(slot,0);
        }
        var blade=elite ? new NightKatana.Build(true,false,NightKatana.Fitting.GALE,NightKatana.Fitting.STORM,NightKatana.Fitting.WITHER)
                : new NightKatana.Build(false,false);
        setItemSlot(EquipmentSlot.MAINHAND,blade.model(true));
        setDropChance(EquipmentSlot.MAINHAND,0);
    }

    @Override protected void registerGoals() {
        if (this instanceof BlackFinger) return;
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new MeleeAttackGoal(this,1.12,true));
        targetSelector.addGoal(1,new NearestAttackableTargetGoal<>(this,Player.class,false));
    }

    @Override public boolean isAlliedTo(Entity e) { return e instanceof BlackDogSoldier || super.isAlliedTo(e); }
    @Override public void tick() {
        super.tick();
        if (commander!=null && level() instanceof ServerLevel level) {
            var owner=level.getEntity(commander);
            if (owner!=null && owner.isAlive() && distanceToSqr(owner)<72*72) orphanTicks=0;
            else if (++orphanTicks>40) discard();
        }
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (commander!=null) tag.putUUID("Commander",commander);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("Commander")) commander=tag.getUUID("Commander");
    }
}
