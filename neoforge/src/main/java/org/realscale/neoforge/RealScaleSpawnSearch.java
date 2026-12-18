package org.realscale.neoforge;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;

/** Bounded, deterministic coarse-to-fine horizontal search. Coordinates are
 * chunk centers, so checking nearby cells within finalists never crosses a chunk.
 * No chunk loading in this phase; a server validates finalists separately. */
public final class RealScaleSpawnSearch {
    public static final int MAX_PROBES=105, FINALISTS=3, TOLERANCE=16;
    private static final int[][] DIRS={{1,0},{1,1},{0,1},{-1,1},{-1,0},{-1,-1},{0,-1},{1,-1}};
    private RealScaleSpawnSearch(){}
    public record Sample(int x,int y,int z,int altitude,long distanceSquared){}
    @FunctionalInterface public interface Probe {Integer dryHeight(int x,int z);}
    public static int target(int request,int sea,int maxExclusive){return Math.max(0,Math.min(request,maxExclusive-sea-2));}
    public static int error(int altitude,int target){return Math.abs(altitude-target);}
    private static Comparator<Sample> order(int target){
        return Comparator.comparingInt((Sample a)->error(a.altitude,target))
                .thenComparingLong(Sample::distanceSquared).thenComparingInt(Sample::x).thenComparingInt(Sample::z);
    }
    public static List<Sample> search(int originX,int originZ,int sea,int target,Probe probe){
        var out=new ArrayList<Sample>();var seen=new HashSet<Long>();var order=order(target);
        int cx=(originX>>4)*16+8,cz=(originZ>>4)*16+8;
        add(out,seen,cx,cz,cx,cz,sea,probe);
        for(int radius:new int[]{256,1024,4096,16384,32768}){
            for(int[] d:DIRS)add(out,seen,cx+radius*d[0],cz+radius*d[1],cx,cz,sea,probe);
            if(out.stream().anyMatch(s->error(s.altitude,target)<=TOLERANCE))break;
        }
        // Refine at the best two distinct sites; no runaway world exploration.
        var leaders=out.stream().sorted(order).limit(2).toList();
        for(var lead:leaders)for(int radius:new int[]{128,32})
            for(int[] d:DIRS)add(out,seen,lead.x+radius*d[0],lead.z+radius*d[1],cx,cz,sea,probe);
        return out.stream().sorted(order).limit(FINALISTS).toList();
    }
    private static void add(List<Sample> out,HashSet<Long> seen,int x,int z,int cx,int cz,int sea,Probe probe){
        long key=((long)x<<32)^(z&0xffffffffL);
        if(seen.size()>=MAX_PROBES||!seen.add(key))return;
        Integer y=probe.dryHeight(x,z);
        if(y==null||y<sea)return;
        long dx=(long)x-cx,dz=(long)z-cz;
        out.add(new Sample(x,y,z,y-sea,dx*dx+dz*dz));
    }
}
