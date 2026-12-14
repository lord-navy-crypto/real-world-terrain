package org.realscale.research.cubic;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/** Avoid rebuilding the dependency graph every game tick within the same cube. */
public final class CubeInterestTracker {
    private final CubeScheduler scheduler;
    private final Map<String,CubeTicket> current=new HashMap<>();
    public CubeInterestTracker(CubeScheduler scheduler){this.scheduler=Objects.requireNonNull(scheduler);}
    /** Sole owner of these ticket IDs; returns true only when the graph changed. */
    public synchronized boolean update(String owner,String dimension,int x,int y,int z,
            int horizontal,int vertical,CubeTask.Stage goal,CubeTicket.Priority priority) {
        var ticket=new CubeTicket(owner,CubeKey.atBlock(dimension,x,y,z),horizontal,vertical,goal,priority);
        if(ticket.equals(current.get(owner)))return false;
        scheduler.putTicket(ticket);
        current.put(owner,ticket);return true;
    }
    public synchronized void remove(String owner) {
        if(!current.containsKey(owner))return;
        scheduler.removeTicket(owner);current.remove(owner);
    }
}
