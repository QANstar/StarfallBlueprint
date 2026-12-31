package cn.starfall.blueprint;

/** Elapsed time only: never exchange wall clocks or JVM-specific nanoTime origins. */
final class GalaClock {
    static final int END_MS = 105_000;
    static final int WAITING = Integer.MIN_VALUE;
    static final long PREMIERE = java.time.ZonedDateTime.of(2026,12,31,23,59,0,0,
            java.time.ZoneId.of("Asia/Shanghai")).toInstant().toEpochMilli();

    static int scheduled(long epochMs) {
        return (int)Math.clamp(epochMs-PREMIERE, WAITING+1, END_MS);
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
        return (int)Math.clamp(Math.floorDiv(now-origin,1_000_000L), WAITING+1, END_MS);
    }
}
