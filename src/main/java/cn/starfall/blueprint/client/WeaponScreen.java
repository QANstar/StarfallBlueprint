package cn.starfall.blueprint.client;

import cn.starfall.blueprint.AirWeapons;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

final class WeaponScreen extends FieldScreens<AirWeapons.Menu> {
    private Button fire;
    WeaponScreen(AirWeapons.Menu menu,Inventory inv,Component title) { super(menu,inv,title,180); }
    @Override protected void init() {
        super.init();
        fire=button(99,59,69,"",0);
        fire.setMessage(Component.translatable("hj.weapon.fire"));
    }
    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my) {
        super.renderBg(g,partial,mx,my);
        int x=leftPos,y=topPos;
        for (var slot:menu.slots) if (slot.isActive()) {
            g.fill(x+slot.x-1,y+slot.y-1,x+slot.x+17,y+slot.y+17,0xff708892);
            g.fill(x+slot.x,y+slot.y,x+slot.x+16,y+slot.y+16,0xff121d26);
        }
        fire.active=menu.ready();
        g.drawString(font,menu.energy()+" / "+AirWeapons.CAPACITY+" XH",x+9,y+26,0xffd6f5ff);
        g.fill(x+9,y+40,x+139,y+45,0xff101921);
        g.fill(x+9,y+40,x+9+130*menu.energy()/AirWeapons.CAPACITY,y+45,0xff56eac7);
        g.drawString(font,Component.translatable("hj.weapon.cost",menu.kind().cost),x+9,y+53,0xffffcc8c);
        g.drawString(font,Component.translatable("hj.weapon.cooldown",menu.cooldown()),x+9,y+67,0xffbad4de);
        g.drawString(font,playerInventoryTitle,x+8,y+85,0xffc6dee5);
    }
}
