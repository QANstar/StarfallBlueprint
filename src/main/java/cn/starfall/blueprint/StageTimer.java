package cn.starfall.blueprint;

import net.minecraft.nbt.CompoundTag;

/** Wall time for calendar cues and persistence, monotonic time for rehearsal intervals. */
final class StageTimer {
    enum State { READY, RUNNING, PAUSED, DONE, MISSED }
    static final int[] DELAY={60,5,41,55,65,71,77,10};
    static final int[] OFFSET={0,36,50,60,66,72};
    static final int[] HOLD={0,10,12};
    int preset, hold;
    boolean absolute;
    State state=State.READY;
    long target, remaining, deadline;
    private long untilTick, untilMs;

    long premiere(){return GalaClock.PREMIERE+OFFSET[preset]*1000L;}
    long left(long wall,long mono) {
        return switch(state) {
            case READY -> absolute?premiere()-wall:DELAY[preset]*1000L;
            case RUNNING -> absolute?target-wall:deadline-mono;
            case PAUSED -> remaining;
            default -> 0;
        };
    }
    void reset(){state=State.READY;untilTick=untilMs=0;}
    void start(long wall,long mono) {
        if(state!=State.READY && state!=State.PAUSED) return;
        remaining=left(wall,mono);
        if(remaining<=0){state=State.MISSED;return;}
        target=wall+remaining;
        deadline=mono+remaining;
        state=State.RUNNING;
    }
    void pause(long wall,long mono) {
        if(!absolute && state==State.RUNNING && left(wall,mono)>0) {
            remaining=left(wall,mono);state=State.PAUSED;
        }
    }
    void restore(long wall,long mono) {
        untilTick=untilMs=0;
        if(state!=State.RUNNING) return;
        if(target<=wall) state=State.MISSED;
        else deadline=mono+(target-wall);
    }
    boolean advance(long wall,long mono,long tick) {
        if(state==State.RUNNING && left(wall,mono)<=0) {
            state=State.DONE;
            if(hold==0) untilTick=tick+4;
            else untilMs=mono+HOLD[hold]*1000L;
        }
        return state==State.DONE && (hold==0?tick<untilTick:mono<untilMs);
    }
    String display(long wall,long mono) {
        if(state==State.MISSED) return "MISS";
        if(absolute && state==State.READY) return (char)('A'+preset)+" "+StageClock.TIME.format(java.time.Instant.ofEpochMilli(premiere()));
        long sec=(Math.max(0,left(wall,mono))+999)/1000;
        if(sec<=10) return Long.toString(sec);
        return (sec>=86400?sec/86400+"d ":"")+(sec>=3600?two(sec/3600%24)+":" : "")+two(sec/60%60)+":"+two(sec%60);
    }
    private static String two(long n){return n<10?"0"+n:Long.toString(n);}

    void save(CompoundTag n) {
        n.putBoolean("Absolute",absolute); n.putInt("Preset",preset); n.putInt("Hold",hold);
        n.putString("Phase",state.name()); n.putLong("Target",target); n.putLong("Remaining",remaining);
    }
    void load(CompoundTag n) {
        absolute=n.getBoolean("Absolute");
        preset=Math.floorMod(n.getInt("Preset"),absolute?OFFSET.length:DELAY.length);
        hold=Math.floorMod(n.getInt("Hold"),HOLD.length);
        try{state=State.valueOf(n.getString("Phase"));}catch(IllegalArgumentException ex){state=State.READY;}
        target=n.getLong("Target");remaining=n.getLong("Remaining");
    }
}
