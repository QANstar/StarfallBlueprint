package cn.starfall.blueprint.client;

import cn.starfall.blueprint.Lingdie.Look;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.vertex.PoseStack;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;

/** The spirit has a separate client animatable; the owner's model is never changed. */
final class SpiritModels {
    static final boolean AVAILABLE=ModList.get().isLoaded("yes_steve_model");
    record Entry(Look look,String label) {}
    static List<Entry> options(Look selected) {
        Map<Look,String> choices=new LinkedHashMap<>();
        choices.put(Look.NATIVE,"原生 · 灵蝶");
        for(String source:List.of("custom","builtin")){
            Path root=FMLPaths.CONFIGDIR.get().resolve("yes_steve_model").resolve(source);
            if(!Files.isDirectory(root))continue;
            try(var paths=Files.find(root,8,(p,a)->a.isRegularFile() && p.getFileName().toString().equals("ysm.json"))){
                paths.sorted().forEach(path->read(root,path,choices));
            }catch(IOException | java.io.UncheckedIOException ignored){}
        }
        if(selected.valid())choices.putIfAbsent(selected,selected.model()+" / "+selected.texture());
        return choices.entrySet().stream().map(e->new Entry(e.getKey(),e.getValue())).toList();
    }
    private static void read(Path root,Path path,Map<Look,String> choices) {
        try(var reader=Files.newBufferedReader(path)){
            var json=JsonParser.parseReader(reader).getAsJsonObject();
            var props=json.getAsJsonObject("properties");
            if(props!=null && props.has("free") && !props.get("free").getAsBoolean())return;
            var meta=json.getAsJsonObject("metadata");
            String id=root.relativize(path.getParent()).toString().replace('\\','/');
            String name=meta!=null && meta.has("name") ? meta.get("name").getAsString():id;
            var textures=json.getAsJsonObject("files").getAsJsonObject("player").getAsJsonArray("texture");
            for(var entry:textures) {
                String file=entry.isJsonObject()?entry.getAsJsonObject().get("uv").getAsString():entry.getAsString();
                String texture=file.substring(file.lastIndexOf('/')+1).replaceFirst("\\.png$","");
                var look=new Look(id,texture);
                if(look.valid())choices.putIfAbsent(look,name+(textures.size()>1?" / "+texture:""));
            }
        }catch(IOException | RuntimeException ignored){
            // Other YSM schemas can still be selected by snapshotting a worn model.
        }
    }

    static final class Avatar extends RemotePlayer {
        final Look look;
        final boolean configured;
        private long lastSwing=Long.MIN_VALUE;
        Avatar(ClientLevel level,UUID owner,Look look){
            super(level,new GameProfile(UUID.nameUUIDFromBytes(("lingdie:"+owner).getBytes(StandardCharsets.UTF_8)),"Lingdie"));
            this.look=look;
            getAbilities().mayfly=true;
            getAbilities().flying=true;
            setOnGround(false);
            setNoGravity(true);
            configured=bind();
        }
        private boolean bind(){
            var type=NeoForgeRegistries.ATTACHMENT_TYPES.get(ResourceLocation.parse("yes_steve_model:animatable"));
            if(type==null)return false;
            try {
                var animator=getData(type);
                // YSM 2.6.x obfuscates names. Only accept its unique public (model, texture) setter.
                var setters=Arrays.stream(animator.getClass().getMethods()).filter(m->m.getReturnType()==void.class
                        && !java.lang.reflect.Modifier.isStatic(m.getModifiers())
                        && Arrays.equals(m.getParameterTypes(),new Class<?>[]{String.class,String.class})).toList();
                if(setters.size()!=1)return false;
                setters.getFirst().invoke(animator,look.model(),look.texture());
                return true;
            } catch(ReflectiveOperationException | RuntimeException ex) {
                com.mojang.logging.LogUtils.getLogger().warn("YSM spirit model unavailable: {}",look.model(),ex);
                return false;
            }
        }
        void draw(PoseStack pose,MultiBufferSource buffers,ItemStack sword,Vec3 pos,float yaw,
                  long assist,float partial) {
            setPos(pos);
            xo=xOld=pos.x; yo=yOld=pos.y; zo=zOld=pos.z;
            setYRot(yaw);
            yRotO=yBodyRot=yBodyRotO=yHeadRot=yHeadRotO=yaw;
            setItemInHand(InteractionHand.MAIN_HAND,sword);
            tickCount=(int)level().getGameTime();
            long age=level().getGameTime()-assist;
            if(age>=0 && age<6 && lastSwing!=assist){
                lastSwing=assist;
                swing(InteractionHand.MAIN_HAND);
            }
            swinging=age>=0 && age<6;
            swingTime=swinging?(int)age:0;
            oAttackAnim=swingTime/6f;
            attackAnim=swinging?(swingTime+1)/6f:0;
            pose.scale(.74f,.74f,.74f);
            Minecraft.getInstance().getEntityRenderDispatcher().render(this,0,0,0,yaw,partial,pose,buffers,LightTexture.FULL_BRIGHT);
        }
    }
}
