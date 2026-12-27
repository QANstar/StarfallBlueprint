package cn.starfall.blueprint;

import java.util.*;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Each physical part owns two independent tracks. The watch caches their combined effects. */
public final class BlackDogTuning {
    public static final int SLOT=22, MAX=5;
    public enum Stat {
        ARMOR("装甲厚度",1," 护甲"), TOUGHNESS("结构韧性",1," 韧性"), STABILITY("抗冲击",4,"% 击退抗性"),
        CAPACITY("储能密度",10,"% 容量"), REGEN("回充功率",15,"% 回充"),
        SPEED("疾跑增幅",3,"% 移速"), JUMP("跃升推力",3," 跳跃力"),
        OPTICS("光学测距",20," 格交互距离"), DIVING("水下作业",16,"% 水下挖掘"),
        STEALTH("无声步伐",8,"% 潜行速度"),
        THRUST("矢量推进",5,"% 航速"), COOLING("武器散热",-5,"% 冷却"),
        SHIELD("护盾吸收",2,"% 吸收率"), LASER("激光聚焦",2," 伤害"),
        CANNON("贯穿增幅",3," 伤害"), MISSILE("战斗部",3," 直击伤害"),
        TURRET("浮游炮火力",1," 伤害"), SWARM("发射阵列",2," 枚飞弹"),
        BARRAGE("重弹挂架",2," 枚重弹"),
        EFFICIENCY("能源效率",-8,"% 能耗"), RESERVE("应急储能",2,"% 容量");

        public final String label;
        private final int step;
        private final String unit;
        Stat(String label,int step,String unit) { this.label=label; this.step=step; this.unit=unit; }
        public String bonus(int rank) {
            int value=rank*step;
            if (this==JUMP || this==OPTICS) return String.format(Locale.ROOT,"+%.2f",value*.01)+unit;
            return (value>0?"+":"")+value+unit;
        }
    }

    public static List<Stat> tracks(Lingchuan.Module part) {
        if (part==null || Lingchuan.legacy(part.key())) return List.of();
        if (part.ability().isEmpty()) return switch(part.slot()) {
            case 2 -> List.of(Stat.CAPACITY,Stat.REGEN);
            case 3 -> List.of(Stat.ARMOR,Stat.SPEED);
            case 4 -> List.of(Stat.ARMOR,Stat.JUMP);
            case 5 -> List.of(Stat.ARMOR,Stat.COOLING);
            case 6 -> List.of(Stat.ARMOR,Stat.RESERVE);
            case 7 -> List.of(Stat.ARMOR,Stat.STABILITY);
            default -> List.of(Stat.ARMOR,Stat.TOUGHNESS);
        };
        if (part.ability().equals("heavy")) return List.of(Stat.ARMOR,Stat.STABILITY);
        Stat function=switch(part.ability()) {
            case "night" -> Stat.OPTICS;
            case "breathing" -> Stat.DIVING;
            case "cloak" -> Stat.STEALTH;
            case "sprint" -> Stat.SPEED;
            case "jump" -> Stat.JUMP;
            case "flight" -> Stat.THRUST;
            case "shield" -> Stat.SHIELD;
            case "laser" -> Stat.LASER;
            case "missile" -> Stat.MISSILE;
            case "cannon" -> Stat.CANNON;
            case "turret" -> Stat.TURRET;
            case "swarm" -> Stat.SWARM;
            case "barrage" -> Stat.BARRAGE;
            default -> Stat.RESERVE;
        };
        return List.of(function,Stat.EFFICIENCY);
    }

    public record Cost(int alloy,int crystal,int boards,int power) {
        public Map<String,Integer> materials() {
            return Map.of("laminar_alloy",alloy,"laminar_crystal",crystal,"board",boards);
        }
    }
    public static Cost cost(Lingchuan.Module part,int next) {
        return new Cost(part.tier()+next-1,next,(next+1)/2,5000*part.tier()*next);
    }

    public static int rank(ItemStack stack,Stat stat) {
        return Math.clamp(CatalogueEquipment.getData(stack).getCompound("Tuning").getInt(stat.name()),0,MAX);
    }
    public static ItemStack upgraded(ItemStack stack,Stat stat) {
        var result=stack.copyWithCount(1);
        var data=CatalogueEquipment.getData(result);
        var tuning=data.getCompound("Tuning");
        tuning.putInt(stat.name(),Math.min(MAX,rank(stack,stat)+1));
        data.put("Tuning",tuning);
        CatalogueEquipment.setData(result,data);
        return result;
    }
    static void inherit(ItemStack source,ItemStack result) {
        var tuning=new CompoundTag();
        for (var stat:tracks(Lingchuan.module(result))) {
            int value=rank(source,stat);
            if (value>0) tuning.putInt(stat.name(),value);
        }
        if (!tuning.isEmpty()) {
            var data=CatalogueEquipment.getData(result);
            data.put("Tuning",tuning);
            CatalogueEquipment.setData(result,data);
        }
    }
    static void tooltip(ItemStack stack,Lingchuan.Module part,List<Component> lines) {
        for (var stat:tracks(part)) {
            int value=rank(stack,stat);
            if (value>0) lines.add(Component.literal(stat.label+"  "+value+"/"+MAX+"  "+stat.bonus(value)).withStyle(ChatFormatting.GOLD));
        }
    }

    static void aggregate(CompoundTag watch,List<ItemStack> bases,List<ItemStack> components) {
        var bonuses=new CompoundTag();
        for (var items:List.of(bases,components)) for (var item:items) {
            var part=Lingchuan.module(item);
            for (var stat:tracks(part)) {
                int value=rank(item,stat)*stat.step;
                if (value==0) continue;
                String key=stat==Stat.EFFICIENCY ? "Cost_"+part.ability():stat.name();
                bonuses.putInt(key,bonuses.getInt(key)+value);
            }
        }
        watch.put("Bonuses",bonuses);
    }
    public static int bonus(CompoundTag data,Stat stat) { return data.getCompound("Bonuses").getInt(stat.name()); }
    public static int energy(CompoundTag data,String ability,int base) {
        return base*(100+data.getCompound("Bonuses").getInt("Cost_"+ability))/100;
    }
    public static int cooldown(ItemStack watch,int ticks) {
        return Math.max(1,ticks*(100+bonus(CatalogueEquipment.getData(watch),Stat.COOLING))/100);
    }

    // Encode the displayed part and rank so a second viewer cannot spend on a swapped item or a stale price.
    public static int action(Lingchuan.Module part,int track,int rank) {
        int index=Lingchuan.MODULES.indexOf(part);
        return 1000+(index*2+track)*MAX+rank;
    }
    static boolean enhance(Player player,IndustryBlockEntity station,int action) {
        var item=station.getItem(SLOT);
        if (!station.kind().equals("lc_parts_fabricator") || item.getCount()!=1 || !Lingchuan.accepts(station.kind(),SLOT,item)) return false;
        var part=Lingchuan.module(item);
        int track=((action-1000)/MAX)%2;
        var stat=tracks(part).get(track);
        int current=rank(item,stat);
        if (current>=MAX || action!=action(part,track,current)) return false;
        var cost=cost(part,current+1);
        if (station.getPower()<cost.power()) return Lingchuan.fail(player,"lc.power_missing");
        if (!Lingchuan.consume(player,cost.materials(),true)) return Lingchuan.fail(player,"lc.materials_missing");
        station.setItem(SLOT,upgraded(item,stat));
        station.setPower(station.getPower()-cost.power());
        station.setChanged();
        station.getLevel().playSound(null,station.getBlockPos(),net.minecraft.sounds.SoundEvents.SMITHING_TABLE_USE,
                net.minecraft.sounds.SoundSource.BLOCKS,.65f,1+.08f*current);
        return true;
    }
    private BlackDogTuning() {}
}
