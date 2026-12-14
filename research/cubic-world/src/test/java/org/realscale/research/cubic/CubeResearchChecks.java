package org.realscale.research.cubic;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.realscale.research.cubic.CubeTask.Stage.*;

public final class CubeResearchChecks {
    private static final CubeBounds B=CubeBounds.EXTENDED;
    private static final String DIM=B.dimension();
    private static void check(boolean b,String msg){if(!b)throw new AssertionError(msg);}
    @FunctionalInterface interface Throwing{void run()throws Exception;}
    private static void refused(Throwing work,String msg)throws Exception {
        try{work.run();}catch(IllegalArgumentException|IllegalStateException|ArithmeticException|IndexOutOfBoundsException|IOException expected){return;}
        throw new AssertionError("expected refusal: "+msg);
    }
    private static CubeScheduler scheduler(int maxTasks,int inflight) {
        return new CubeScheduler(List.of(B),new CubeScheduler.Limits(16,maxTasks,inflight,2,8));
    }
    private static CubeKey key(int x,int y,int z){return new CubeKey(DIM,x,y,z);}
    private static CubeTicket ticket(String user,CubeKey center,int h,int v,CubeTask.Stage goal,CubeTicket.Priority priority) {
        return new CubeTicket(user,center,h,v,goal,priority);
    }

    private static void coordinates()throws Exception {
        check(B.verticalCubeCount()==254,"extended count");
        check(CubeBounds.NATURAL.verticalCubeCount()==131,"natural count");
        Random r=new Random(42);
        int[] edge={Integer.MIN_VALUE,Integer.MIN_VALUE+1,-2033,-2032,-17,-16,-15,-1,0,1,15,16,2031,2032,Integer.MAX_VALUE};
        for(int b:edge) {
            CubeKey k=CubeKey.atBlock(DIM,b,b,b);
            check(k.blockX(CubeKey.local(b))==b&&k.blockY(CubeKey.local(b))==b&&k.blockZ(CubeKey.local(b))==b,"edge roundtrip");
        }
        for(int i=0;i<100_000;i++) {
            int x=r.nextInt(),y=r.nextInt(),z=r.nextInt();
            CubeKey k=CubeKey.atBlock(DIM,x,y,z);
            check(k.blockX(CubeKey.local(x))==x&&k.blockY(CubeKey.local(y))==y&&k.blockZ(CubeKey.local(z))==z,"roundtrip");
        }
        check(B.neighbors(key(0,B.minCubeY(),0)).size()==5,"bottom halo");
        check(B.neighbors(key(0,B.maxCubeY(),0)).size()==5,"top halo");
        check(B.neighbors(key(CubeKey.MAX_CUBE,0,0)).size()==5,"horizontal edge");
        refused(()->key(CubeKey.MAX_CUBE,0,0).offset(1,0,0),"overflow");
        refused(()->CubeKey.index(16,0,0),"bad local index");
        for(int i=0;i<100_000;i++) {
            CubeKey k=key(r.nextInt(-2_097_152,2_097_152),r.nextInt(-524_288,524_288),r.nextInt(-2_097_152,2_097_152));
            check(PackedCubeIndex.unpack(DIM,PackedCubeIndex.tryPack(k).orElseThrow()).equals(k),"packed roundtrip");
        }
        check(PackedCubeIndex.tryPack(key(CubeKey.MAX_CUBE,0,0)).isEmpty(),"checked full-range fallback");
        System.out.println("coordinates: 100000 block and 100000 packed round trips, finite borders PASS");
    }

    private static void drain(CubeScheduler s,CubeBackend backend,Random random)throws Exception {
        int loops=0;
        while(true) {
            var jobs=new ArrayList<>(s.dispatch(16));
            if(jobs.isEmpty()) {
                var snap=s.snapshot();
                check(snap.inFlight()==0 && snap.failed()==0 && snap.blocked()==0
                        && snap.residentTasks()==snap.desiredTasks(),"DAG incomplete "+snap);
                return;
            }
            Collections.shuffle(jobs,random);
            for(var j:jobs) {
                check(j.inputs().keySet().equals(Set.copyOf(j.task().dependencies(B))),"dependency set");
                check(s.complete(j,backend.execute(j.task(),j.inputs())),"valid completion");
                check(!s.complete(j,CubeData.uniform((byte)99)),"duplicate completion");
            }
            check(++loops<100_000,"stalled graph");
        }
    }

    private static void scheduling()throws Exception {
        CubeScheduler s=scheduler(1024,4);
        var far=ticket("far",key(20,0,20),0,0,TERRAIN,CubeTicket.Priority.PREFETCH);
        s.putTicket(far);
        s.putTicket(ticket("player",key(0,0,0),1,1,TERRAIN,CubeTicket.Priority.PLAYER));
        var jobs=s.dispatch(4);
        check(jobs.size()==4&&jobs.getFirst().task().cube().equals(key(0,0,0)),"near player first");
        check(s.dispatch(100).isEmpty(),"in-flight hard cap");
        for(var j:jobs)s.complete(j,CubeData.uniform((byte)0));
        var more=s.dispatch(4);
        check(more.stream().anyMatch(j->j.task().cube().equals(far.center())),"old ticket fairness");
        for(var j:more)s.complete(j,CubeData.uniform((byte)0));

        CubeScheduler shared=scheduler(2048,8);
        var a=ticket("a",key(0,-119,0),1,1,READY,CubeTicket.Priority.PLAYER);
        shared.putTicket(a);int single=shared.snapshot().desiredTasks();
        shared.putTicket(ticket("b",a.center(),1,1,READY,CubeTicket.Priority.PLAYER));
        check(shared.snapshot().desiredTasks()==single,"overlap deduplicated");
        shared.removeTicket("a");check(shared.snapshot().desiredTasks()==single,"remaining player retains demand");
        shared.removeTicket("b");check(shared.snapshot().desiredTasks()==0,"last player releases demand");

        CubeScheduler cancel=scheduler(32,1);
        var t=ticket("a",key(0,0,0),0,0,TERRAIN,CubeTicket.Priority.PLAYER);
        cancel.putTicket(t);var stale=cancel.dispatch(1).getFirst();
        cancel.removeTicket("a");
        check(!cancel.complete(stale,CubeData.uniform((byte)5))&&cancel.snapshot().discarded()==1,"orphan discarded");
        cancel.putTicket(t);var next=cancel.dispatch(1).getFirst();
        check(!cancel.complete(stale,CubeData.uniform((byte)5)),"stale lease rejected");
        check(cancel.fail(next,new IOException("expected")),"explicit failure");
        check(cancel.dispatch(1).isEmpty()&&cancel.snapshot().failed()==1,"no retry storm");
        check(cancel.retry(next.task()),"explicit retry");
        check(cancel.complete(cancel.dispatch(1).getFirst(),CubeData.uniform((byte)7)),"retry succeeds");

        CubeScheduler cap=scheduler(20,1);cap.putTicket(t);
        Set<CubeTask> old=cap.desiredTasks();
        refused(()->cap.putTicket(ticket("b",key(1,1,1),1,1,READY,CubeTicket.Priority.PLAYER)),"ticket cap");
        check(old.equals(cap.desiredTasks())&&cap.snapshot().tickets()==1,"atomic refusal");
        refused(()->cap.putTicket(ticket("x",key(0,0,0),0,0,READY,CubeTicket.Priority.PLAYER)),"dependency closure cap");
        check(old.equals(cap.desiredTasks()),"closure refusal atomic");

        // Reattach an orphaned stage before completion: its dependency data
        // was evicted; discard stale result and regenerate dependencies first.
        CubeScheduler re=scheduler(128,16);
        var feature=ticket("a",key(0,0,0),0,0,FEATURES,CubeTicket.Priority.PLAYER);
        re.putTicket(feature);
        for(var j:re.dispatch(16))re.complete(j,CubeData.uniform((byte)1));
        var orphan=re.dispatch(1).getFirst();check(orphan.task().stage()==FEATURES,"feature lease");
        re.removeTicket("a");re.putTicket(feature);
        check(!re.complete(orphan,CubeData.uniform((byte)1)),"lost dependencies invalidate orphan result");
        drain(re,new SyntheticCubeBackend(B,42,-1905),new Random(1));
        CubeBounds nether=new CubeBounds("minecraft:the_nether",0,256);
        var dimensions=new CubeScheduler(List.of(B,nether),new CubeScheduler.Limits(8,256,4,2,8));
        var tracker=new CubeInterestTracker(dimensions);
        check(tracker.update("player",DIM,-1,0,0,0,0,TERRAIN,CubeTicket.Priority.PLAYER),"first interest");
        check(!tracker.update("player",DIM,-16,15,15,0,0,TERRAIN,CubeTicket.Priority.PLAYER),"same cube no rebuild");
        check(tracker.update("player",DIM,0,0,0,0,0,TERRAIN,CubeTicket.Priority.PLAYER),"cross zero boundary");
        check(tracker.update("player",nether.dimension(),0,0,0,0,0,TERRAIN,CubeTicket.Priority.PLAYER),"dimension change");
        check(dimensions.desiredTasks().size()==1&&dimensions.desiredTasks().iterator().next().cube().dimension().equals(nether.dimension()),"old dimension released");
        tracker.remove("player");check(dimensions.desiredTasks().isEmpty(),"tracker releases ticket");
        System.out.println("scheduler: priority, fairness, dedup, cancellation, capacity, errors, retry, interest movement PASS");
    }
    private static Map<CubeKey,String> generateOrder(int seed,boolean reverse,boolean parallel)throws Exception {
        var s=scheduler(4096,16);var backend=new SyntheticCubeBackend(B,seed,-1905);
        List<CubeTicket> tickets=new ArrayList<>(List.of(
                ticket("a",key(-1,-119,0),1,1,READY,CubeTicket.Priority.PLAYER),
                ticket("b",key(1,-118,-1),1,1,READY,CubeTicket.Priority.PLAYER),
                ticket("sky",key(0,100,0),0,0,READY,CubeTicket.Priority.PREFETCH)));
        if(reverse)Collections.reverse(tickets);
        for(var t:tickets)s.putTicket(t);
        var desired=s.desiredTasks();
        if(parallel) {
            try(var pool=new CubeExecutor(s,backend,4)) {
                long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(30);
                while(s.snapshot().residentTasks()!=desired.size()) {
                    check(System.nanoTime()<deadline,"parallel timeout "+s.snapshot());
                    check(s.snapshot().failed()==0,"parallel failure");
                    if(pool.pump(4)==0)pool.awaitProgress(50);
                }
            }
        } else drain(s,backend,new Random(reverse?19:7));
        Map<CubeKey,String> result=new HashMap<>();
        for(var task:desired)if(task.stage()==READY)result.put(task.cube(),s.ready(task.cube()).orElseThrow().digest());
        return result;
    }
    private static void determinism()throws Exception {
        var a=generateOrder(42,false,false);
        check(a.equals(generateOrder(42,true,false)),"different ticket order");
        check(a.equals(generateOrder(42,true,true)),"four worker parity");
        check(!a.equals(generateOrder(43,false,false)),"different seed");
        System.out.println("determinism: "+a.size()+" READY cube digests match across order and four workers PASS");
    }
    private static void slidingPlans()throws Exception {
        // Independent full graph expansion is the oracle; compare incoming
        // reference counts as well as membership after every movement.
        var random=new Random(84321);
        var s=scheduler(6000,8);
        CubePlan plan=null;
        long expanded=0,full=0,rootAdds=0,rootRemoves=0;
        for(int i=0;i<180;i++) {
            int x=i<40?i:random.nextInt(-5,6);
            int y=i<40?-118:i%3==0?B.minCubeY():i%3==1?B.maxCubeY():random.nextInt(-125,126);
            int z=i<40?0:random.nextInt(-5,6);
            if(i==178)x=CubeKey.MIN_CUBE;
            if(i==179)x=CubeKey.MIN_CUBE+1;
            var t=ticket("slider",key(x,y,z),i<40?3:random.nextInt(4),i<40?2:random.nextInt(3),
                    i<40?READY:CubeTask.Stage.values()[random.nextInt(4)],CubeTicket.Priority.PLAYER);
            var w=CubePlan.update(plan,t,B,6000);plan=w.plan();
            Map<CubeTask,Integer> counts=new HashMap<>();
            for(long ix=Math.max(CubeKey.MIN_CUBE,(long)x-t.horizontal());ix<=Math.min(CubeKey.MAX_CUBE,(long)x+t.horizontal());ix++)
                for(int iy=Math.max(B.minCubeY(),y-t.vertical());iy<=Math.min(B.maxCubeY(),y+t.vertical());iy++)
                    for(long iz=Math.max(CubeKey.MIN_CUBE,(long)z-t.horizontal());iz<=Math.min(CubeKey.MAX_CUBE,(long)z+t.horizontal());iz++)
                        referenceAdd(new CubeTask(key((int)ix,iy,(int)iz),t.goal()),counts);
            check(plan.tasks.keySet().equals(counts.keySet()),"sliding DAG membership "+i);
            for(var e:counts.entrySet())check(plan.tasks.get(e.getKey()).references()==e.getValue(),"sliding refcount "+i);
            s.putTicket(t);check(s.desiredTasks().equals(counts.keySet()),"integrated plan parity "+i);
            if(i>0&&i<40){expanded+=w.expanded();full+=counts.size();rootAdds+=w.rootsAdded();rootRemoves+=w.rootsRemoved();}
        }
        check(expanded<full/3,"slide dependency construction reduction");
        check(rootAdds==39*35&&rootRemoves==39*35,"one slab per step");
        System.out.printf("SLIDING_PLAN steps=39 entering=%d leaving=%d fullVertices=%d expandedVertices=%d randomParity=180%n",
                rootAdds,rootRemoves,full,expanded);
        // A refused candidate must not mutate a previously retained plan.
        var small=scheduler(32,1);
        var a=ticket("a",key(0,0,0),1,1,TERRAIN,CubeTicket.Priority.PLAYER);
        small.putTicket(a);var before=small.desiredTasks();
        refused(()->small.putTicket(ticket("a",key(1,0,0),2,1,TERRAIN,CubeTicket.Priority.PLAYER)),"oversized replacement");
        check(small.desiredTasks().equals(before),"failed slide transaction");
        small.putTicket(ticket("a",key(1,0,0),1,1,TERRAIN,CubeTicket.Priority.PLAYER));
        check(small.snapshot().desiredTasks()==27&&small.efficiency().graphsSlid()==1,"old graph still reusable");
    }
    private static void referenceAdd(CubeTask task,Map<CubeTask,Integer> counts) {
        Integer old=counts.putIfAbsent(task,1);
        if(old!=null){counts.put(task,old+1);return;}
        for(var d:task.dependencies(B))referenceAdd(d,counts);
    }
    private static void smartScheduling()throws Exception {
        var limits=new CubeScheduler.Limits(16,4096,16,2,8);
        var warm=new CubeScheduler(List.of(B),limits,new CubeScheduler.CacheLimits(4096,32L*1024*1024));
        var cold=new CubeScheduler(List.of(B),limits);
        var backend=new SyntheticCubeBackend(B,42,-1905);
        var t=ticket("a",key(0,-119,0),1,1,READY,CubeTicket.Priority.PLAYER);
        warm.putTicket(t);cold.putTicket(t);
        drain(warm,backend,new Random(3));drain(cold,backend,new Random(4));
        long work=warm.snapshot().dispatched();
        var original=readyDigests(warm);
        warm.removeTicket("a");cold.removeTicket("a");
        check(warm.efficiency().cacheEntries()==work,"unloaded stage retention");
        check(warm.ready(t.center()).isEmpty(),"retention is not active demand");
        warm.putTicket(t);cold.putTicket(t);
        drain(warm,backend,new Random(5));drain(cold,backend,new Random(6));
        check(warm.snapshot().dispatched()==work&&warm.efficiency().cacheHits()==work,"zero worker jobs warm revisit");
        check(cold.snapshot().dispatched()==2*work,"cold revisit baseline");
        check(readyDigests(warm).equals(original)&&original.equals(readyDigests(cold)),"revisit exact digests");
        System.out.printf("SMART_REVISIT requested=%d coldJobs=%d warmJobs=0 cacheHits=%d%n",original.size(),work,warm.efficiency().cacheHits());

        var b=ticket("b",key(3,-119,0),1,0,READY,CubeTicket.Priority.PLAYER);
        warm.putTicket(b);cold.putTicket(b);
        long built=warm.efficiency().graphsBuilt(),reused=warm.efficiency().graphsReused();
        warm.putTicket(b);
        check(warm.efficiency().graphsBuilt()==built&&warm.efficiency().graphsReused()==reused,"unchanged ticket no-op");
        var shifted=ticket("a",key(1,-119,0),1,1,READY,CubeTicket.Priority.PLAYER);
        warm.putTicket(shifted);cold.putTicket(shifted);
        check(warm.efficiency().graphsBuilt()==built+1&&warm.efficiency().graphsReused()==reused+1,"only changed owner graph rebuilt");

        // Small cache forces stage-level partial hits and evictions. Compare all
        // READY payloads with a no-cache reference after overlapping movements.
        var small=new CubeScheduler(List.of(B),limits,new CubeScheduler.CacheLimits(48,8192));
        Random random=new Random(830);
        for(int i=0;i<20;i++) {
            String owner=i%2==0?"a":"b";
            if(i%5==4) {small.removeTicket(owner);warm.removeTicket(owner);cold.removeTicket(owner);}
            else {
                var move=ticket(owner,key(random.nextInt(-2,3),-119+random.nextInt(3),random.nextInt(-2,3)),
                    1,0,READY,CubeTicket.Priority.PLAYER);
                small.putTicket(move);warm.putTicket(move);cold.putTicket(move);
            }
            // Align initial ticket sets on all three schedulers.
            if(i==0){warm.removeTicket("b");cold.removeTicket("b");}
            drain(small,backend,random);drain(warm,backend,random);drain(cold,backend,random);
            check(readyDigests(small).equals(readyDigests(cold))&&readyDigests(warm).equals(readyDigests(cold)),"moving cache parity "+i);
            var e=small.efficiency();
            check(e.cacheEntries()<=48&&e.cacheBytes()<=8192,"retention budgets");
            check(small.snapshot().eligible()==0&&small.snapshot().blocked()==0,"queue fully drained");
            check(e.cachedPlanTasks()<=4L*limits.maxTasks(),"graph memory budget");
        }
        check(small.efficiency().cacheEvictions()>0,"tiny cache evicts");
        var partial=new CubeScheduler(List.of(B),limits,new CubeScheduler.CacheLimits(8,1024*2));
        var sky=ticket("sky",key(0,100,0),1,1,READY,CubeTicket.Priority.PLAYER);
        partial.putTicket(sky);drain(partial,backend,random);
        long skyJobs=partial.snapshot().dispatched();
        var skyDigests=readyDigests(partial);
        partial.removeTicket("sky");partial.putTicket(sky);drain(partial,backend,random);
        check(partial.efficiency().cacheHits()==8&&partial.snapshot().dispatched()==2*skyJobs-8,"bounded partial cache reuse");
        check(readyDigests(partial).equals(skyDigests),"partial stage cache digest parity");

        var queue=scheduler(6000,1);
        queue.putTicket(ticket("queue",key(0,100,0),2,2,READY,CubeTicket.Priority.PLAYER));
        long count=queue.snapshot().desiredTasks(),oldChecks=0;
        while(true) {
            oldChecks+=count; // Phase 1 scans all desired entries on each single-job dispatch.
            var batch=queue.dispatch(1);
            if(batch.isEmpty())break;
            var j=batch.getFirst();
            check(queue.complete(j,backend.execute(j.task(),j.inputs())),"queue completion");
        }
        check(queue.snapshot().residentTasks()==count,"queue fixture drained");
        long checks=queue.efficiency().readyChecks();
        check(checks<oldChecks/10,"indexed queue avoids repeated full scans");
        System.out.printf("SMART_QUEUE tasks=%d phase1FullScanEntries=%d indexedReadyChecks=%d%n",count,oldChecks,checks);
        System.out.printf("SMART_MOVEMENT steps=20 smallHits=%d smallEvictions=%d fullHits=%d graphsBuilt=%d graphsReused=%d readyChecks=%d%n",
                small.efficiency().cacheHits(),small.efficiency().cacheEvictions(),warm.efficiency().cacheHits(),
                warm.efficiency().graphsBuilt(),warm.efficiency().graphsReused(),warm.efficiency().readyChecks());
    }
    private static Map<CubeKey,String> readyDigests(CubeScheduler s) {
        var result=new HashMap<CubeKey,String>();
        for(var task:s.desiredTasks())if(task.stage()==READY)result.put(task.cube(),s.ready(task.cube()).orElseThrow().digest());
        return result;
    }
    private static void airProof() {
        var fast=new SyntheticCubeBackend(B,42,-1905);
        var reference=new SyntheticCubeBackend(B,42,-1905);
        int cubes=0;
        for(int[] col:new int[][]{{-8,-2},{0,0},{11,8}})
            for(int y=B.minCubeY();y<=B.maxCubeY();y++){
                CubeKey k=key(col[0],y,col[1]);
                CubeData a=fast.execute(new CubeTask(k,TERRAIN),Map.of());
                CubeData b=reference.referenceTerrain(k);
                check(a.digest().equals(b.digest()),"air proof "+k);cubes++;
            }
        check(fast.fastAirCubes()>0,"fast path exercised");
        check(reference.evaluatedBlocks()==(long)cubes*4096,"reference evaluations");
        check(fast.evaluatedBlocks()==(cubes-fast.fastAirCubes())*4096,"exact avoided evaluations");
        System.out.println("synthetic air proof: "+cubes+" cubes, "+fast.fastAirCubes()+" uniform-air skips, "
                +fast.evaluatedBlocks()+"/"+reference.evaluatedBlocks()+" evaluated block positions PASS");
    }
    private static void storage()throws Exception {
        Path root=Files.createTempDirectory("realscale-cube-check");
        var identity=new CubeStore.Identity(UUID.fromString("083bc6ca-e0b9-4dd9-8b5a-a943dac211ce"),42,"fixture-v1");
        CubeKey k=key(-1,-127,0);var zero=CubeData.uniform((byte)0);
        var edited=zero.withBlock(15,0,3,(byte)99);
        Path file;
        try {
            try(var store=new CubeStore(root,identity)) {
                refused(()->{try(var other=new CubeStore(root,identity)){other.read(k);}}, "exclusive writer");
                check(store.read(k).isEmpty(),"absent not air");
                refused(()->store.writeEdit(k,0,edited),"absent edit");
                check(store.writeGenerated(k,zero).revision()==0,"generated");
                refused(()->store.writeGenerated(k,edited),"generation mismatch");
                check(store.writeEdit(k,0,edited).revision()==1,"edit");
                refused(()->store.writeEdit(k,0,zero),"stale edit");
                check(store.writeGenerated(k,zero).data().digest().equals(edited.digest()),"regeneration preserves edit");
                var loader=new CubeReadyLoader(store);
                var calls=new java.util.concurrent.atomic.AtomicInteger();
                check(loader.loadOrGenerate(k,()->{calls.incrementAndGet();return zero;}).data().digest().equals(edited.digest()),"persisted edited load");
                check(calls.get()==0,"stored cube avoids generation");
                CubeKey missing=key(-2,-127,0);
                try(var pool=java.util.concurrent.Executors.newFixedThreadPool(4)) {
                    var futures=new ArrayList<java.util.concurrent.Future<?>>();
                    for(int i=0;i<12;i++)futures.add(pool.submit(()->{
                        try {
                            var found=loader.loadOrGenerate(missing,()->{calls.incrementAndGet();return zero;});
                            check(found.data().isUniform(),"loaded uniform cube");
                        }catch(IOException e){throw new java.io.UncheckedIOException(e);}
                    }));
                    for(var f:futures)f.get(5,TimeUnit.SECONDS);
                }
                check(calls.get()==1,"12 simultaneous loads generate once");
                file=store.location(k);
            }
            try(var store=new CubeStore(root,identity)) {
                var saved=store.read(k).orElseThrow();
                check(saved.edited()&&saved.revision()==1&&saved.data().at(15,0,3)==99,"reopen preserves edit");
                byte[] bytes=Files.readAllBytes(file);bytes[bytes.length/2]^=42;Files.write(file,bytes);
                refused(()->store.read(k),"corruption");
                refused(()->store.writeGenerated(k,zero),"no overwrite corrupted record");
            }
            refused(()->{try(var wrong=new CubeStore(root,new CubeStore.Identity(identity.world(),43,"fixture-v1"))){wrong.read(k);}}, "seed mismatch");
            Path nativeWorld=root.resolve("native");Files.createDirectories(nativeWorld);Files.writeString(nativeWorld.resolve("level.dat"),"fixture");
            refused(()->{try(var bad=new CubeStore(nativeWorld,identity)){bad.read(k);}}, "native world guard");
        } finally {
            try(var walk=Files.walk(root)){for(var p:walk.sorted(java.util.Comparator.reverseOrder()).toList())Files.deleteIfExists(p);}
        }
        System.out.println("storage: exclusive writer, revision CAS, corruption detection, edit preservation, deduplicated read-through PASS");
    }

    private static void benchmark()throws Exception {
        int h=2,v=2;
        for(int workers:new int[]{1,4}) {
            var s=scheduler(6000,8);
            var backend=new SyntheticCubeBackend(B,42,-1905);
            s.putTicket(ticket("bench",key(0,-119,0),h,v,READY,CubeTicket.Priority.PLAYER));
            int tasks=s.snapshot().desiredTasks();
            long start=System.nanoTime();
            try(var pool=new CubeExecutor(s,backend,workers)) {
                long deadline=start+TimeUnit.SECONDS.toNanos(30);
                while(s.snapshot().residentTasks()!=tasks) {
                    check(System.nanoTime()<deadline,"benchmark timeout");
                    check(s.snapshot().failed()==0,"benchmark failure");
                    if(pool.pump(workers)==0)pool.awaitProgress(50);
                }
            }
            long ms=TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start);
            System.out.printf("CUBIC_FIXTURE_BENCH workers=%d requested=%d dependencyTasks=%d wallMs=%d fastAir=%d evaluatedBlocks=%d%n",
                    workers,(2*h+1)*(2*h+1)*(2*v+1),tasks,ms,backend.fastAirCubes(),backend.evaluatedBlocks());
        }
    }
    public static void main(String[] args)throws Exception {
        coordinates();scheduling();determinism();slidingPlans();smartScheduling();airProof();storage();
        if(List.of(args).contains("--bench"))benchmark();
        System.out.println("CUBIC_RESEARCH_CHECKS_PASS");
    }
}
