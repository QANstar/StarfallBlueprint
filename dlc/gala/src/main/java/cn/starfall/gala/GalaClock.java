package cn.starfall.gala;

/** Elapsed time only: never exchange wall clocks or JVM-specific nanoTime origins. */
final class GalaClock {
    static final int RESUME_UNTIL = 105_000;
    static final int HOLD_MS = 97_000;
    static final int LOOP_MS = 12_000;
    static final int WAITING = Integer.MIN_VALUE;
    static final long PREMIERE = java.time.ZonedDateTime.of(2026,12,31,23,59,0,0,
            java.time.ZoneId.of("Asia/Shanghai")).toInstant().toEpochMilli();

    static int scheduled(long epochMs) {
        return (int)Math.clamp(epochMs-PREMIERE, WAITING+1, Integer.MAX_VALUE);
    }

    // Keep the three finale volleys phase-locked without losing precision overnight.
    static int playhead(long ms) {
        return ms<HOLD_MS ? (int)Math.max(WAITING+1,ms) : HOLD_MS+(int)((ms-HOLD_MS)%LOOP_MS);
    }
    private long origin;
    private boolean ready;

    void sample(int elapsedMs, long now) {
        // Prefer the least delayed sample. A queued packet must never replay a cue.
        long candidate = now - elapsedMs * 1_000_000L;
        if (!ready || elapsedMs<0 || candidate - origin < 0) origin = candidate;
        ready = true;
    }

    int elapsed(long now) {
        if (!ready) return WAITING;
        return playhead(Math.floorDiv(now-origin,1_000_000L));
    }
}
