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
        for(int ms:new int[]{7000,25000,43000,64000,83000}) {
            int cross=ms==25000?1:ms==83000?-1:0;
            SCORE.add(new Cue(ms-2450,jet,.42f,1.28f,-cross*34,18,cross==0?-36:10));
            SCORE.add(new Cue(ms-1380,rush,.68f,1.13f,0,16,0));
            SCORE.add(new Cue(ms+130,air,.49f,.76f,cross*28,20,cross==0?28:10));
        }
        for(int ms:new int[]{9000,18000,30000,41000,60000,70000,79000,94000}){
            SCORE.add(new Cue(ms+1000,THUMP,.46f,1.05f,-42,30,72));
            SCORE.add(new Cue(ms+2680,THUMP,.39f,.87f,49,26,-5));
            SCORE.add(new Cue(ms+4080,SPARK,.42f,.87f,-21,31,-42));
        }
        SCORE.add(new Cue(60000,THUMP,.86f,.65f,0,38,65));
        SCORE.add(new Cue(60450,SPARK,.58f,.85f,32,32,52));
        for(int side:new int[]{-1,1}){
            SCORE.add(new Cue(60080,RISE,.42f,1.16f,side*23,7,-8));
            SCORE.add(new Cue(60900,THUMP,.44f,.78f,side*17,20,-26));
            SCORE.add(new Cue(63250+(side+1)*1080,SPARK,.53f,.93f,side*12,33,-2));
        }
        SCORE.add(new Cue(64100,rain,.52f,1.12f,0,24,-9));
        SCORE.add(new Cue(82000,THUMP,.91f,.68f,0,4,75));
        SCORE.add(new Cue(82130,air,.5f,.84f,0,4,75));
        for(int ms:new int[]{15600,82000}){
            SCORE.add(new Cue(ms+3180,air,.55f,.72f,0,47,68));
            SCORE.add(new Cue(ms+5050,rush,.49f,.88f,0,37,7));
            SCORE.add(new Cue(ms+6860,SPARK,.45f,.76f,0,33,-22));
        }
        for(int ms:new int[]{4000,12000,19000,24000,33000,40000,64000,71000,85000,90000}){
            at(ms,RISE,.38f,1.16f,0,32);
            at(ms+1240,THUMP,.52f,.91f,0,54);
            at(ms+1650,SPARK,.38f,1.08f,0,54);
        }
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
        SCORE.add(new Cue(ms,sound,volume,pitch,lateral,height,90));
    }
    static void advance(GalaShow show,int previous,int now) {
        if(previous<0 || now<=previous) return;
        for(Cue c:SCORE) if(previous<c.ms && c.ms<=now && now-c.ms<300) {
            double yaw=Math.toRadians(show.getYRot());
            show.level().playLocalSound(show.getX()-c.forward*Math.sin(yaw)-c.lateral*Math.cos(yaw),show.getY()+c.height,
                    show.getZ()+c.forward*Math.cos(yaw)-c.lateral*Math.sin(yaw),
                    c.sound,SoundSource.AMBIENT,c.volume,c.pitch,false);
        }
    }
}
