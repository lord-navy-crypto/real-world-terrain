package org.realscale.research.cubic;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/**
 * Bounded, synchronized coordinator. All worker work occurs OUTSIDE its lock.
 * Outstanding demand is a union of tickets and their strictly earlier-stage
 * dependencies. Cancellation never completes an absent cube as fake air.
 */
public final class CubeScheduler {
    public record Limits(int maxTickets,int maxTasks,int maxInFlight,int yWeight,int fairnessEvery) {
        public Limits {
            if(maxTickets<1||maxTasks<1||maxInFlight<1||maxInFlight>maxTasks
                    ||yWeight<1||yWeight>16||fairnessEvery<2)
                throw new IllegalArgumentException("invalid scheduler limits");
        }
    }
    public record Lease(CubeTask task,long token,Map<CubeTask,CubeData> inputs) {
        public Lease { inputs=Map.copyOf(inputs); }
    }
    public record Snapshot(int tickets,int desiredTasks,int residentTasks,int inFlight,
                           int eligible,int blocked,int failed,long dispatched,long discarded) {}
    /** Optional retention of pristine deterministic backend outputs, never player edits.
     * One scheduler must use one immutable world-generation identity for its lifetime.
     * Bytes are an accounting estimate, not a measured JVM heap footprint. */
    public record CacheLimits(int entries,long bytes) {
        public CacheLimits {
            if(entries<0||bytes<0)throw new IllegalArgumentException("negative cache limit");
        }
    }
    public record Efficiency(long graphsBuilt,long graphsReused,long readyChecks,
                             long cacheHits,long cacheEvictions,int cacheEntries,long cacheBytes,
                             long cachedPlanTasks) {}
    private record Plan(CubeTicket ticket,Map<CubeTask,Need> tasks) {}
    private record Need(int rank,long distance,long birth,List<CubeTask> deps) {}
    private record Candidate(CubeTask task,Need need) {}

    private static final Comparator<Candidate> PRIORITY =
            Comparator.comparingInt((Candidate c)->c.need.rank)
                    .thenComparingLong(c->c.need.distance)
                    .thenComparingLong(c->c.need.birth)
                    .thenComparing(Candidate::task);
    private static final Comparator<Candidate> OLDEST =
            Comparator.comparingLong((Candidate c)->c.need.birth)
                    .thenComparing(Candidate::task);

    private final Limits limits;
    private final CacheLimits cacheLimits;
    private Map<String,Plan> plans=Map.of();
    private Map<CubeTask,List<CubeTask>> dependents=Map.of();
    private final TreeSet<Candidate> priorityQueue=new TreeSet<>(PRIORITY);
    private final TreeSet<Candidate> oldestQueue=new TreeSet<>(OLDEST);
    private final LinkedHashMap<CubeTask,CubeData> cache=new LinkedHashMap<>(16,0.75f,true);
    private long cacheBytes,cacheHits,cacheEvictions,graphsBuilt,graphsReused,readyChecks,cachedPlanTasks;
    private final Map<String,CubeBounds> bounds;
    private Map<String,CubeTicket> tickets=new LinkedHashMap<>();
    private Map<CubeTask,Need> desired=new HashMap<>();
    private final Map<CubeTask,CubeData> completed=new HashMap<>();
    private final Map<CubeTask,Long> running=new HashMap<>();
    private final Map<CubeTask,String> failed=new HashMap<>();
    private long epoch, token, dispatched, discarded;

    public CubeScheduler(List<CubeBounds> worlds,Limits limits) {
        this(worlds,limits,new CacheLimits(0,0));
    }
    public CubeScheduler(List<CubeBounds> worlds,Limits limits,CacheLimits cacheLimits) {
        this.limits=Objects.requireNonNull(limits);
        this.cacheLimits=Objects.requireNonNull(cacheLimits);
        var b=new HashMap<String,CubeBounds>();
        for(CubeBounds world:worlds)if(b.putIfAbsent(world.dimension(),world)!=null)
            throw new IllegalArgumentException("duplicate dimension");
        if(b.isEmpty())throw new IllegalArgumentException("no dimensions");
        bounds=Map.copyOf(b);
    }

    /** Replace a player's demand atomically. A capacity failure leaves old state intact. */
    public synchronized void putTicket(CubeTicket ticket) {
        Objects.requireNonNull(ticket);
        if(ticket.equals(tickets.get(ticket.owner())))return;
        var copy=new LinkedHashMap<>(tickets);copy.put(ticket.owner(),ticket);
        reconcile(copy);
    }
    public synchronized void removeTicket(String owner) {
        if(!tickets.containsKey(owner))return;
        var copy=new LinkedHashMap<>(tickets);copy.remove(owner);
        reconcile(copy);
    }
    private void reconcile(Map<String,CubeTicket> next) {
        if(next.size()>limits.maxTickets)throw new IllegalStateException("ticket budget exceeded");
        var required=new HashMap<CubeTask,Need>();
        var nextPlans=new LinkedHashMap<String,Plan>();
        long birth=Math.incrementExact(epoch),built=0,reused=0,planTasks=0;
        for(CubeTicket ticket:next.values()) {
            Plan plan=plans.get(ticket.owner());
            if(plan==null||!plan.ticket.equals(ticket)) {
                plan=buildPlan(ticket);
                built++;
            } else reused++;
            // Bound the extra plan memory, even with many overlapping tickets.
            if(planTasks+plan.tasks.size()<=4L*limits.maxTasks) {
                nextPlans.put(ticket.owner(),plan);
                planTasks+=plan.tasks.size();
            }
            for(var entry:plan.tasks.entrySet()) {
                CubeTask task=entry.getKey();
                Need n=entry.getValue(),existing=required.get(task),prior=desired.get(task);
                if(existing==null||n.rank<existing.rank||n.rank==existing.rank&&n.distance<existing.distance) {
                    required.put(task,new Need(n.rank,n.distance,prior==null?birth:prior.birth,n.deps));
                    if(required.size()>limits.maxTasks)throw new IllegalStateException("dependency budget exceeded");
                }
            }
        }
        long orphanRunning=running.keySet().stream().filter(k->!required.containsKey(k)).count();
        if(required.size()+orphanRunning>limits.maxTasks)
            throw new IllegalStateException("running orphan + demand budget exceeded");
        // Commit only after the complete candidate union satisfies the bound.
        epoch=birth;tickets=next;desired=required;plans=nextPlans;
        graphsBuilt+=built;graphsReused+=reused;cachedPlanTasks=planTasks;
        var iter=completed.entrySet().iterator();
        while(iter.hasNext()) {
            var entry=iter.next();
            if(!desired.containsKey(entry.getKey())) {
                retain(entry.getKey(),entry.getValue());
                iter.remove();
            }
        }
        failed.keySet().retainAll(desired.keySet());
        rebuildQueues();
    }
    private Plan buildPlan(CubeTicket ticket) {
        CubeBounds world=bounds.get(ticket.center().dimension());
        if(world==null||!world.contains(ticket.center()))
            throw new IllegalArgumentException("ticket center not in registered bounds");
        if(ticket.upperBound()>limits.maxTasks)throw new IllegalStateException("ticket window budget exceeded");
        var tasks=new HashMap<CubeTask,Need>();
        long minX=Math.max(CubeKey.MIN_CUBE,(long)ticket.center().x()-ticket.horizontal());
        long maxX=Math.min(CubeKey.MAX_CUBE,(long)ticket.center().x()+ticket.horizontal());
        long minZ=Math.max(CubeKey.MIN_CUBE,(long)ticket.center().z()-ticket.horizontal());
        long maxZ=Math.min(CubeKey.MAX_CUBE,(long)ticket.center().z()+ticket.horizontal());
        long minY=Math.max(world.minCubeY(),(long)ticket.center().y()-ticket.vertical());
        long maxY=Math.min(world.maxCubeY(),(long)ticket.center().y()+ticket.vertical());
        for(long x=minX;x<=maxX;x++)for(long y=minY;y<=maxY;y++)for(long z=minZ;z<=maxZ;z++)
            addNeed(new CubeTask(new CubeKey(world.dimension(),(int)x,(int)y,(int)z),ticket.goal()),ticket,world,tasks);
        return new Plan(ticket,tasks);
    }
    private void addNeed(CubeTask task,CubeTicket ticket,CubeBounds world,Map<CubeTask,Need> tasks) {
        if(tasks.containsKey(task))return;
        Need prior=desired.get(task);
        List<CubeTask> deps=prior==null?task.dependencies(world):prior.deps;
        tasks.put(task,new Need(ticket.priority().ordinal(),task.cube().distance(ticket.center(),limits.yWeight),0,deps));
        if(tasks.size()>limits.maxTasks)throw new IllegalStateException("dependency budget exceeded");
        for(var dep:deps)addNeed(dep,ticket,world,tasks);
    }
    private void rebuildQueues() {
        priorityQueue.clear();oldestQueue.clear();
        var reverse=new HashMap<CubeTask,List<CubeTask>>();
        for(var entry:desired.entrySet())
            for(var dep:entry.getValue().deps)
                reverse.computeIfAbsent(dep,k->new ArrayList<>()).add(entry.getKey());
        dependents=reverse;
        for(var task:desired.keySet())offer(task);
    }
    private void offer(CubeTask task) {
        readyChecks++;
        Need need=desired.get(task);
        if(need==null||!eligible(task,need))return;
        // A cache hit follows exactly the same dependency barrier as worker completion.
        CubeData retained=cache.remove(task);
        if(retained!=null) {
            cacheBytes-=cost(retained);cacheHits++;
            publish(task,retained);
            return;
        }
        Candidate candidate=new Candidate(task,need);
        priorityQueue.add(candidate);oldestQueue.add(candidate);
    }
    private void publish(CubeTask task,CubeData data) {
        completed.put(task,data);
        for(var successor:dependents.getOrDefault(task,List.of()))offer(successor);
    }
    private static long cost(CubeData data){return 128L+data.encodedSize();}
    private void retain(CubeTask task,CubeData data) {
        if(cacheLimits.entries==0||cost(data)>cacheLimits.bytes)return;
        CubeData previous=cache.put(task,data);
        if(previous!=null)cacheBytes-=cost(previous);
        cacheBytes+=cost(data);
        while(cache.size()>cacheLimits.entries||cacheBytes>cacheLimits.bytes) {
            var first=cache.pollFirstEntry();
            cacheBytes-=cost(first.getValue());cacheEvictions++;
        }
    }
    public synchronized Efficiency efficiency() {
        return new Efficiency(graphsBuilt,graphsReused,readyChecks,cacheHits,cacheEvictions,
                cache.size(),cacheBytes,cachedPlanTasks);
    }
    private boolean eligible(CubeTask task,Need need) {
        return !completed.containsKey(task)&&!running.containsKey(task)&&!failed.containsKey(task)
                && completed.keySet().containsAll(need.deps);
    }

    /**
     * One bounded dispatch batch. Near/player demand normally wins. Every
     * fairnessEvery dispatches the oldest eligible task wins, preventing
     * permanent starvation by a stream of newly arriving higher-tier work.
     */
    public synchronized List<Lease> dispatch(int requested) {
        if(requested<0)throw new IllegalArgumentException("negative dispatch count");
        int cap=Math.min(requested,limits.maxInFlight-running.size());
        if(cap<=0)return List.of();
        var result=new ArrayList<Lease>(Math.min(cap,priorityQueue.size()));
        while(result.size()<cap&&!priorityQueue.isEmpty()) {
            boolean fair=(dispatched+1)%limits.fairnessEvery==0;
            Candidate c=fair?oldestQueue.first():priorityQueue.first();
            priorityQueue.remove(c);oldestQueue.remove(c);
            var inputs=new HashMap<CubeTask,CubeData>();
            for(var dep:c.need.deps)inputs.put(dep,completed.get(dep));
            long id=Math.incrementExact(token);token=id;
            running.put(c.task,id);dispatched++;
            result.add(new Lease(c.task,id,inputs));
        }
        return List.copyOf(result);
    }

    /** Returns false for a duplicate/stale lease or an outcome no longer demanded. */
    public synchronized boolean complete(Lease lease,CubeData data) {
        Objects.requireNonNull(data);
        if(!takeLease(lease))return false;
        publish(lease.task,data);
        return true;
    }
    public synchronized boolean fail(Lease lease,Throwable error) {
        Objects.requireNonNull(error);
        if(!takeLease(lease))return false;
        String msg=error.getClass().getSimpleName()+": "+String.valueOf(error.getMessage());
        failed.put(lease.task,msg.substring(0,Math.min(msg.length(),512)));
        return true;
    }
    private boolean takeLease(Lease lease) {
        Long current=running.get(lease.task);
        if(current==null||current.longValue()!=lease.token)return false;
        running.remove(lease.task);
        Need need=desired.get(lease.task);
        if(need==null||!completed.keySet().containsAll(need.deps)){discarded++;return false;}
        return true;
    }
    public synchronized boolean retry(CubeTask task) {
        if(failed.remove(task)==null)return false;
        offer(task);return true;
    }
    public synchronized Optional<String> failure(CubeTask task){return Optional.ofNullable(failed.get(task));}
    public synchronized Optional<CubeData> ready(CubeKey cube) {
        return Optional.ofNullable(completed.get(new CubeTask(cube,CubeTask.Stage.READY)));
    }
    public synchronized Set<CubeTask> desiredTasks(){return Set.copyOf(desired.keySet());}
    public synchronized int inFlightCount(){return running.size();}
    public synchronized Snapshot snapshot() {
        int eligible=priorityQueue.size(),activeRunning=0;
        for(var t:running.keySet())if(desired.containsKey(t))activeRunning++;
        int blocked=desired.size()-completed.size()-activeRunning-failed.size()-eligible;
        return new Snapshot(tickets.size(),desired.size(),completed.size(),running.size(),
                eligible,blocked,failed.size(),dispatched,discarded);
    }
}
