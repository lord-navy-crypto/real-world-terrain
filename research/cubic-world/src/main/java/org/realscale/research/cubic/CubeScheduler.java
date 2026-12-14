package org.realscale.research.cubic;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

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
    private final Map<String,CubeBounds> bounds;
    private Map<String,CubeTicket> tickets=new LinkedHashMap<>();
    private Map<CubeTask,Need> desired=new HashMap<>();
    private final Map<CubeTask,CubeData> completed=new HashMap<>();
    private final Map<CubeTask,Long> running=new HashMap<>();
    private final Map<CubeTask,String> failed=new HashMap<>();
    private long epoch, token, dispatched, discarded;

    public CubeScheduler(List<CubeBounds> worlds,Limits limits) {
        this.limits=Objects.requireNonNull(limits);
        var b=new HashMap<String,CubeBounds>();
        for(CubeBounds world:worlds)if(b.putIfAbsent(world.dimension(),world)!=null)
            throw new IllegalArgumentException("duplicate dimension");
        if(b.isEmpty())throw new IllegalArgumentException("no dimensions");
        bounds=Map.copyOf(b);
    }

    /** Replace a player's demand atomically. A capacity failure leaves old state intact. */
    public synchronized void putTicket(CubeTicket ticket) {
        Objects.requireNonNull(ticket);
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
        long birth=Math.incrementExact(epoch);
        for(CubeTicket ticket:next.values()) {
            CubeBounds world=bounds.get(ticket.center().dimension());
            if(world==null||!world.contains(ticket.center()))
                throw new IllegalArgumentException("ticket center not in registered bounds");
            if(ticket.upperBound()>limits.maxTasks)throw new IllegalStateException("ticket window budget exceeded");
            Set<CubeTask> seen=new HashSet<>();
            long minX=Math.max(CubeKey.MIN_CUBE,(long)ticket.center().x()-ticket.horizontal());
            long maxX=Math.min(CubeKey.MAX_CUBE,(long)ticket.center().x()+ticket.horizontal());
            long minZ=Math.max(CubeKey.MIN_CUBE,(long)ticket.center().z()-ticket.horizontal());
            long maxZ=Math.min(CubeKey.MAX_CUBE,(long)ticket.center().z()+ticket.horizontal());
            long minY=Math.max(world.minCubeY(),(long)ticket.center().y()-ticket.vertical());
            long maxY=Math.min(world.maxCubeY(),(long)ticket.center().y()+ticket.vertical());
            for(long x=minX;x<=maxX;x++)for(long y=minY;y<=maxY;y++)for(long z=minZ;z<=maxZ;z++)
                addNeed(new CubeTask(new CubeKey(world.dimension(),(int)x,(int)y,(int)z),ticket.goal()),
                        ticket,world,seen,required,birth);
        }
        long orphanRunning=running.keySet().stream().filter(k->!required.containsKey(k)).count();
        if(required.size()+orphanRunning>limits.maxTasks)
            throw new IllegalStateException("running orphan + demand budget exceeded");
        // Commit only after the complete candidate union satisfies the bound.
        epoch=birth;tickets=next;desired=required;
        completed.keySet().retainAll(desired.keySet());
        failed.keySet().retainAll(desired.keySet());
    }
    private void addNeed(CubeTask task,CubeTicket ticket,CubeBounds world,
                         Set<CubeTask> seen,Map<CubeTask,Need> required,long birth) {
        if(!seen.add(task))return;
        Need prior=desired.get(task),existing=required.get(task);
        int rank=ticket.priority().ordinal();
        long distance=task.cube().distance(ticket.center(),limits.yWeight);
        List<CubeTask> deps=existing==null?task.dependencies(world):existing.deps;
        if(existing==null || rank<existing.rank || rank==existing.rank&&distance<existing.distance) {
            required.put(task,new Need(rank,distance,prior==null?birth:prior.birth,deps));
            if(required.size()>limits.maxTasks)throw new IllegalStateException("dependency budget exceeded");
        }
        for(var dep:deps)addNeed(dep,ticket,world,seen,required,birth);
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
        List<Candidate> candidates=new ArrayList<>();
        for(var entry:desired.entrySet())
            if(eligible(entry.getKey(),entry.getValue()))candidates.add(new Candidate(entry.getKey(),entry.getValue()));
        candidates.sort(PRIORITY);
        var oldest=new ArrayList<>(candidates);oldest.sort(OLDEST);
        var selected=new HashSet<CubeTask>();
        var result=new ArrayList<Lease>(Math.min(cap,candidates.size()));
        int p=0,o=0;
        while(result.size()<cap && selected.size()<candidates.size()) {
            boolean fair=(dispatched+1)%limits.fairnessEvery==0;
            Candidate c;
            if(fair) {
                while(selected.contains(oldest.get(o).task))o++;
                c=oldest.get(o++);
            } else {
                while(selected.contains(candidates.get(p).task))p++;
                c=candidates.get(p++);
            }
            selected.add(c.task);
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
        completed.put(lease.task,data);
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
        return failed.remove(task)!=null;
    }
    public synchronized Optional<String> failure(CubeTask task){return Optional.ofNullable(failed.get(task));}
    public synchronized Optional<CubeData> ready(CubeKey cube) {
        return Optional.ofNullable(completed.get(new CubeTask(cube,CubeTask.Stage.READY)));
    }
    public synchronized Set<CubeTask> desiredTasks(){return Set.copyOf(desired.keySet());}
    public synchronized int inFlightCount(){return running.size();}
    public synchronized Snapshot snapshot() {
        int eligible=0,blocked=0;
        for(var entry:desired.entrySet()) {
            CubeTask t=entry.getKey();
            if(completed.containsKey(t)||running.containsKey(t)||failed.containsKey(t))continue;
            if(eligible(t,entry.getValue()))eligible++;else blocked++;
        }
        return new Snapshot(tickets.size(),desired.size(),completed.size(),running.size(),
                eligible,blocked,failed.size(),dispatched,discarded);
    }
}
