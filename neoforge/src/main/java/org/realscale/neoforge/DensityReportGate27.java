package org.realscale.neoforge;

import java.util.concurrent.atomic.AtomicLong;

/** Rate-limit only intermediate diagnostic messages, never measurements.
 * Shutdown summary remains unconditional. Wrap-safe monotonic time difference. */
final class DensityReportGate27 {
    static final long INTERVAL_NANOS=30_000_000_000L;
    private final AtomicLong last=new AtomicLong(Long.MIN_VALUE);

    boolean tryAcquire(long now){
        long previous=last.get();
        if(previous!=Long.MIN_VALUE && now-previous<INTERVAL_NANOS)return false;
        return last.compareAndSet(previous,now);
    }
}
