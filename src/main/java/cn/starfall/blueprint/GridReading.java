package cn.starfall.blueprint;

/** Transient last dispatch, never persisted or used as a power source. */
record GridReading(long tick,int limit,int segments,int supply,int load,int transfer,long stored,long capacity,int devices,boolean mixed){
    // The shared menu splits 2,3,9,10,11 into int halves. Reserve totals need 48 bits.
    int property(int i){
        return switch(i){
            case 0 -> devices;
            case 1 -> mixed?1:0;
            case 2 -> limit;
            case 3 -> segments;
            case 9 -> supply;
            case 10 -> load;
            case 11 -> transfer;
            case 5,6,7 -> (int)(capacity>>>(16*(i-5)))&65535;
            case 12,13,14 -> (int)(stored>>>(16*(i-12)))&65535;
            default -> 0;
        };
    }
}
