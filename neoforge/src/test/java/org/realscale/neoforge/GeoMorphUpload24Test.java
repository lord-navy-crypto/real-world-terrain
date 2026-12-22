package org.realscale.neoforge;

import java.util.*;
import java.util.concurrent.ConcurrentLinkedQueue;
import org.junit.jupiter.api.Test;

class GeoMorphUpload24Test {
    private static void check(boolean ok){if(!ok)throw new AssertionError();}
    @Test void boundedThresholdDoesNotConsumeOrReorder(){
        for(int n:new int[]{0,1,31,63,64,65,256,2048,8192}){
            Queue<Integer> q=new ConcurrentLinkedQueue<>();
            for(int i=0;i<n;i++)q.add(i);
            check(ClientUploadQueueProbe24.countUpTo(q,64)==Math.min(n,64));
            check(q.size()==n);
            for(int i=0;i<n;i++)check(q.poll()==i);
        }
        // This queue would fail if size() or poll() was ever invoked.
        Queue<Integer> guarded=new AbstractQueue<>(){
            int visited;
            public int size(){throw new AssertionError("full length traversal");}
            public boolean offer(Integer x){throw new AssertionError();}
            public Integer poll(){throw new AssertionError();}
            public Integer peek(){throw new AssertionError();}
            public Iterator<Integer> iterator(){return new Iterator<>(){
                public boolean hasNext(){return true;}
                public Integer next(){if(++visited>64)throw new AssertionError("over budget");return visited;}
            };}
        };
        check(ClientUploadQueueProbe24.countUpTo(guarded,64)==64);
    }
    @Test void schedulerDirectPolicyMatchesOldFramePlan(){
        for(var mode:ClientChunkUploadBudget.VisibilityMode.values())
          for(int n=0;n<=256;n++)
            for(boolean pressure:new boolean[]{false,true}){
                var b=new ClientChunkUploadBudget(2_000_000L,8);
                var old=RealScaleDomainManager.framePlan(AdaptiveVisibilityBudget.Mode.valueOf(mode.name()),n,pressure);
                b.beginModeAwareFrame(true,mode,Math.min(n,64),pressure,true);
                check(b.active()==!old.failOpen());
                if(b.active()){
                    check(b.activeUploadMultiplier()==old.uploadMultiplier());
                    check(b.frameMaxTasks()==8*old.uploadMultiplier());
                    check(b.frameMaxNanos()==2_000_000L*old.uploadMultiplier());
                    check(b.canTakeTask());
                    b.completed(9_000_000L);
                    check(!b.canTakeTask());
                }
                b.endFrame();check(!b.canTakeTask());
            }
    }
    @Test void telemetryCadenceIsTimeBoundedAndResettable(){
        for(int fps:new int[]{30,60,144,240,1000}){
            var c=new ClientTelemetryCadence24();
            int n=0;
            for(int i=0;i<fps*30;i++)if(c.shouldSample(i*1_000_000_000L/fps))n++;
            check(n>=225&&n<=301);
            c.reset();check(c.shouldSample(1));check(!c.shouldSample(2));
            check(c.shouldSample(100_000_001L));
            check(c.shouldSample(0)); // monotonic clock anomaly fails open
        }
    }
    @Test void timeSlicedQueueCompletesEveryTaskInFifoOrder(){
        Queue<Integer> q=new ConcurrentLinkedQueue<>();for(int i=0;i<500;i++)q.add(i);
        var b=new ClientChunkUploadBudget(2_000_000L,8);
        int expected=0,frames=0;
        while(!q.isEmpty()){
            b.beginModeAwareFrame(true,ClientChunkUploadBudget.VisibilityMode.OPEN_SURFACE,
                    ClientUploadQueueProbe24.countUpTo(q,64),frames%3==0,true);
            while(b.canTakeTask()&&!q.isEmpty()){
                check(q.poll()==expected++);
                b.completed(expected%13==0?8_000_000L:400_000L);
            }
            if(!q.isEmpty())b.recordDeferred();
            b.endFrame();check(++frames<=500);
        }
        check(expected==500&&b.totalTasks()==500);
    }
}
