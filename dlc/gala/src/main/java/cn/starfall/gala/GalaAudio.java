package cn.starfall.gala;

import net.minecraft.resources.ResourceLocation;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

/** One local cue per wave, not per actor. Never replay a backlog on joining or resuming. */
final class GalaAudio {
    private record Cue(int ms, SoundEvent sound, float volume, float pitch,int lateral,int height,int forward) {}
    private static final java.util.List<Cue> SCORE=new java.util.ArrayList<>();
    private static final SoundEvent RISE=effect("rise"), THUMP=effect("thump"), SPARK=effect("spark");
    private static SoundEvent effect(String id) {
        return SoundEvent.createFixedRangeEvent(ResourceLocation.fromNamespaceAndPath(GalaMod.ID,"gala_"+id),224);
    }
    static {
        SoundEvent tick=effect("tick");
        for(int ms=50_000;ms<60_000;ms+=1000) at(ms,tick,.18f,1,0,6);
        cue(60_000,effect("bell"),.32f,1);
        for(int ms:new int[]{9000,18000,30000,41000,60000}){
            SCORE.add(new Cue(ms+1000,THUMP,.9f,1.05f,-42,30,72));
            SCORE.add(new Cue(ms+2680,THUMP,.82f,.87f,49,26,-5));
            SCORE.add(new Cue(ms+4080,SPARK,.78f,.87f,-21,31,-42));
        }
        cue(60_000,THUMP,1.45f,.73f);
        cue(60_450,SPARK,1,.85f);
        cue(61_000,effect("rain"),.82f,1);
        for(int ms:new int[]{4000,12000,19000,24000,33000,40000,71000}){
            at(ms,RISE,.78f,1.16f,0,32);
            at(ms+1240,THUMP,1.2f,.91f,0,54);
            at(ms+1650,SPARK,.86f,1.08f,0,54);
        }
        for(int second:GalaShow.SALVOS) {
            int ms=1000*second;
            at(ms,RISE,.95f,1,0,8);
            at(ms+1100,THUMP,1.5f,.79f,-26,44);
            at(ms+1380,THUMP,1.25f,.94f,26,39);
            at(ms+1650,SPARK,1,.92f,0,42);
        }
    }
    private static void cue(int ms,SoundEvent sound,float volume,float pitch) {
        at(ms,sound,volume,pitch,0,23);
    }
    private static void at(int ms,SoundEvent sound,float volume,float pitch,int lateral,int height) {
        SCORE.add(new Cue(ms,sound,volume,pitch,lateral,height,90));
    }
    static void advance(GalaShow show,int previous,int now) {
        if(previous<0) return;
        if(previous>now && now>=GalaClock.HOLD_MS) previous=GalaClock.HOLD_MS-1;
        for(Cue c:SCORE) if(previous<c.ms && c.ms<=now && now-c.ms<300) {
            double yaw=Math.toRadians(show.getYRot());
            show.level().playLocalSound(show.getX()-c.forward*Math.sin(yaw)-c.lateral*Math.cos(yaw),show.getY()+c.height,
                    show.getZ()+c.forward*Math.cos(yaw)-c.lateral*Math.sin(yaw),
                    c.sound,SoundSource.AMBIENT,c.volume,c.pitch,false);
        }
    }
}
