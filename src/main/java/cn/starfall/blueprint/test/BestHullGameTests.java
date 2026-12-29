package cn.starfall.blueprint.test;

import cn.starfall.blueprint.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.entity.EntityType;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("starfall_blueprint_hull")
@PrefixGameTestTemplate(false)
public final class BestHullGameTests {
    @GameTest(template="empty")
    public static void chassisArmorAndHealth(GameTestHelper h) {
        check(h,BestMechs.TYPE.get(),0,180,17);
        check(h,BestMechs.COMBAT_TYPE.get(),0,320,16);
        check(h,BestMechs.COMBAT_TYPE.get(),BestMechProgression.ARMOR,480,13);
        check(h,BestMechs.UNIVERSAL_TYPE.get(),0,600,15);
        check(h,BestMechs.UNIVERSAL_TYPE.get(),BestMechProgression.ZHENYUAN,800,13);
        h.assertTrue(BestMechItem.state(BestMechItem.starterEngineeringStack()).getFloat("Health")==180,"Factory hull starts full");
        h.succeed();
    }

    private static void check(GameTestHelper h, EntityType<BestMechEntity> type, int mask, int hp, int lost) {
        var m=type.create(h.getLevel());
        if (mask==0) h.assertTrue(m.getHealth()==hp,"Registered chassis health: "+type);
        var state=new net.minecraft.nbt.CompoundTag();
        state.putInt(BestMechProgression.STATE,mask);
        m.loadState(state);
        h.assertTrue(m.getMaxHealth()==hp && m.getHealth()==hp,"Configured chassis health: "+type+"/"+mask);
        m.hurt(m.damageSources().generic(),20);
        h.assertTrue(m.getHealth()==hp-lost,"Flat armor is applied once: "+type+"/"+mask+" hp="+m.getHealth());
        var copy=type.create(h.getLevel());
        copy.loadState(m.stateTag());
        h.assertTrue(copy.getHealth()==hp-lost && copy.getMaxHealth()==hp,"Reload cannot heal a damaged hull");
    }
}
