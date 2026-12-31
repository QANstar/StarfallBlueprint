package cn.starfall.blueprint;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

/** One local cue per wave, not per actor. Never replay a backlog on joining or resuming. */
final class GalaAudio {
    private record Cue(int ms, SoundEvent sound, float volume, float pitch,int lateral,int height) {}
    private static final java.util.List<Cue> SCORE=new java.util.ArrayList<>();
    private static final SoundEvent RISE=effect("rise"), THUMP=effect("thump"), SPARK=effect("spark");
    private static SoundEvent effect(String id) {
        return SoundEvent.createFixedRangeEvent(StarfallBlueprint.id("gala_"+id),224);
    }
    static {
        SoundEvent jet=effect("jet"),rush=effect("rush"),air=effect("air"),pop=effect("pop"),servo=effect("servo");
        SoundEvent tick=effect("tick"),bell=effect("bell"),rain=effect("rain");
        for(int ms:new int[]{500,6_500,13_500,20_000,70_000,77_500}) {
            at(ms,jet,.54f,.93f,-32,38);
            at(ms+550,jet,.48f,1.04f,32,38);
        }
        for(int ms:new int[]{20_000,23_000}) at(ms,air,.72f,1,ms==20_000?-24:40,25);
        for(int ms:new int[]{27_300,28_750,30_300,31_750,33_100}) at(ms,pop,.48f,1,ms%1000==750?-36:36,21);
        for(int ms:new int[]{36_400,40_400,44_400,74_000,81_000}) {
            at(ms,rush,.55f,1.05f,-27,19);at(ms+180,rush,.54f,.98f,27,19);
        }
        for(int ms=50_000;ms<60_000;ms+=1000) at(ms,tick,ms<57_000?.56f:.74f,1,0,6);
        cue(60_000,bell,1,1);
        for(int ms:new int[]{64_400,65_400,66_400,76_400,84_300,95_000}) at(ms,servo,.62f,1,0,6);
        for(int ms:new int[]{31_300,32_400,33_500,38_500,42_500,46_500}) cue(ms,SPARK,.55f,1.1f);
        cue(60_150,RISE,.45f,.62f);
        cue(62_000,THUMP,1,.83f);
        cue(62_100,SPARK,.7f,.8f);
        cue(65_100,SPARK,.5f,.65f);
        for(int ms:new int[]{66_000,67_000,68_000,78_000}) {
            cue(ms,RISE,.55f,1.15f);
            cue(ms+1000,THUMP,ms==78_000?1:.72f,.95f);
            cue(ms+1600,SPARK,.65f,1.05f);
        }
        for(int ms=72_000;ms<=82_000;ms+=2000) {
            if(ms==78_000) continue; // one shared transient with the six cannons
            cue(ms,RISE,.48f,1.08f);
            cue(ms+1100,THUMP,.54f,1.15f);
            cue(ms+1280,SPARK,.54f,.92f);
        }
        cue(85_000,rain,.57f,1);
        for(int n=0;n<3;n++) {
            int ms=91_500+1250*n;
            at(ms,RISE,.46f,.88f,0,25);
            at(ms+1300,THUMP,.68f,1-.08f*n,0,40);
        }
        cue(97_000,rain,.88f,.87f);
    }
    private static void cue(int ms,SoundEvent sound,float volume,float pitch) {
        at(ms,sound,volume,pitch,0,23);
    }
    private static void at(int ms,SoundEvent sound,float volume,float pitch,int lateral,int height) {
        SCORE.add(new Cue(ms,sound,volume,pitch,lateral,height));
    }
    static void advance(GalaShow show,int previous,int now) {
        if(previous<0 || now<=previous) return;
        for(Cue c:SCORE) if(previous<c.ms && c.ms<=now && now-c.ms<300) {
            double yaw=Math.toRadians(show.getYRot());
            show.level().playLocalSound(show.getX()-90*Math.sin(yaw)-c.lateral*Math.cos(yaw),show.getY()+c.height,
                    show.getZ()+90*Math.cos(yaw)-c.lateral*Math.sin(yaw),
                    c.sound,SoundSource.AMBIENT,c.volume,c.pitch,false);
        }
    }
}
