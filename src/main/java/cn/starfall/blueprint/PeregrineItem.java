package cn.starfall.blueprint;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;

public final class PeregrineItem extends Item {
    private final boolean creativeOnly;
    public PeregrineItem(Properties p){this(p,false);}
    public PeregrineItem(Properties p,boolean creativeOnly){super(p.stacksTo(1));this.creativeOnly=creativeOnly;}
    @Override public void appendHoverText(ItemStack s,TooltipContext context,java.util.List<net.minecraft.network.chat.Component> lines,TooltipFlag flag){
        super.appendHoverText(s,context,lines,flag);
        lines.add(Haijia.text("aircraft.deploy").copy().withStyle(net.minecraft.ChatFormatting.AQUA));
        if(ItemTooltips.shiftDown()){
            ItemTooltips.wrapped(lines,Haijia.text("ammo.controls"),net.minecraft.ChatFormatting.GRAY);
            ItemTooltips.wrapped(lines,Haijia.text("ammo.pack"),net.minecraft.ChatFormatting.DARK_GRAY);
        }else ItemTooltips.hintShift(lines);
    }
    public static void prepareCreative(ItemStack s){var t=CatalogueEquipment.getData(s);t.putBoolean("CreativeAircraft",true);t.putInt("FlightEnergy",2000000);t.putInt("Missiles",64);t.putInt("Bombs",64);t.putFloat("Hull",160);CatalogueEquipment.setData(s,t);}
    @Override public void inventoryTick(ItemStack s,net.minecraft.world.level.Level l,net.minecraft.world.entity.Entity e,int slot,boolean selected){if(!l.isClientSide&&creativeOnly&&e instanceof Player p&&p.isCreative()&&(CatalogueEquipment.getData(s).getInt("FlightEnergy")!=2000000||!CatalogueEquipment.getData(s).getBoolean("CreativeAircraft")))prepareCreative(s);}
    @Override public InteractionResult useOn(UseOnContext c){
        var p=c.getPlayer();if(p==null||creativeOnly&&!p.isCreative()||!Haijia.knows(p,"flight"))return InteractionResult.FAIL;var l=c.getLevel();var s=c.getItemInHand();if(creativeOnly&&!l.isClientSide)prepareCreative(s);
        if(p.isShiftKeyDown())return InteractionResult.PASS;
        if(l.isClientSide)return InteractionResult.SUCCESS;var pos=c.getClickedPos().relative(c.getClickedFace());if(!l.hasChunkAt(pos)||!l.mayInteract(p,pos))return InteractionResult.FAIL;
        var f=Haijia.FIGHTER.get().create(l);if(f==null)return InteractionResult.FAIL;f.setPos(pos.getX()+.5,pos.getY()+.1,pos.getZ()+.5);f.setYRot(p.getYRot());f.unpack(CatalogueEquipment.getData(s));
        if(!l.noCollision(f)||!l.addFreshEntity(f))return InteractionResult.FAIL;if(!p.isCreative())s.shrink(1);return InteractionResult.CONSUME;
    }
}
