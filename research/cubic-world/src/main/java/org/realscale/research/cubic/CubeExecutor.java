package org.realscale.research.cubic;

import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** Fixed workers, bounded leases, no Minecraft access or blocking dependency waits. */
public final class CubeExecutor implements AutoCloseable {
    private final CubeScheduler scheduler;
    private final CubeBackend backend;
    private final ExecutorService workers;
    private final int parallelism;
    private boolean closed;
    private final Object progressMonitor=new Object();
    private boolean progress;

    public CubeExecutor(CubeScheduler scheduler,CubeBackend backend,int parallelism) {
        if(parallelism<1||parallelism>64)throw new IllegalArgumentException("worker count");
        this.scheduler=Objects.requireNonNull(scheduler);this.backend=Objects.requireNonNull(backend);
        this.parallelism=parallelism;
        workers=Executors.newFixedThreadPool(parallelism,Thread.ofPlatform().name("cube-research-",0).factory());
    }
    /** Caller controls cadence/budget. No unbounded producer or queue. */
    public synchronized int pump(int budget) {
        if(closed)throw new IllegalStateException("closed");
        if(budget<0)throw new IllegalArgumentException("negative budget");
        int available=Math.max(0,parallelism-scheduler.inFlightCount());
        var leases=scheduler.dispatch(Math.min(budget,available));
        for(var lease:leases) {
            try {
                workers.execute(()->{
                    try {scheduler.complete(lease,backend.execute(lease.task(),lease.inputs()));}
                    catch(Throwable error){scheduler.fail(lease,error);if(error instanceof Error fatal)throw fatal;}
                    finally{signalProgress();}
                });
            } catch(RuntimeException error){scheduler.fail(lease,error);signalProgress();}
        }
        return leases.size();
    }
    private void signalProgress() {
        synchronized(progressMonitor){progress=true;progressMonitor.notifyAll();}
    }
    /** Single coordinator waits for a coalesced completion event, no 1-ms polling. */
    public boolean awaitProgress(long timeoutMillis)throws InterruptedException {
        if(timeoutMillis<1||timeoutMillis>60_000)throw new IllegalArgumentException("timeout");
        long deadline=System.nanoTime()+TimeUnit.MILLISECONDS.toNanos(timeoutMillis);
        synchronized(progressMonitor) {
            while(!progress) {
                long remaining=deadline-System.nanoTime();
                if(remaining<=0)return false;
                TimeUnit.NANOSECONDS.timedWait(progressMonitor,remaining);
            }
            progress=false;return true;
        }
    }
    @Override public synchronized void close() {
        if(closed)return;
        closed=true;workers.shutdown();
        try {
            if(!workers.awaitTermination(30,TimeUnit.SECONDS)) {
                workers.shutdownNow();
                throw new IllegalStateException("cube worker shutdown timed out; no completion assumed");
            }
        } catch(InterruptedException error) {
            workers.shutdownNow();Thread.currentThread().interrupt();
            throw new IllegalStateException("cube shutdown interrupted",error);
        }
    }
}
