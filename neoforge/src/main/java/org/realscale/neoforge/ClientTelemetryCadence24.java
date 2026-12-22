package org.realscale.neoforge;

/** Exact measurements at bounded time intervals; no allocation per frame.
 * First active frame samples immediately; transitions reset cadence. */
final class ClientTelemetryCadence24 {
    static final long INTERVAL_NANOS=100_000_000L;
    private boolean valid;
    private long last;
    boolean shouldSample(long now){
        if(!valid||now-last>=INTERVAL_NANOS||now-last<0){
            valid=true;last=now;return true;
        }
        return false;
    }
    void reset(){valid=false;}
}
