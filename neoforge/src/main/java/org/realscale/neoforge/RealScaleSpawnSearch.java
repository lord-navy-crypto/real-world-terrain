package org.realscale.neoforge;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;

/** Bounded, deterministic coarse-to-fine horizontal search. Coordinates are
 * chunk centers, so checking nearby cells within finalists never crosses a chunk.
 * No chunk loading in this phase; a server validates finalists separately. */
public final class RealScaleSpawnSearch {
    public static final int MAX_PROBES=105, MAX_PRELIMINARY_PROBES=1024, EXACT_SHORTLIST=24, FINALISTS=6, TOLERANCE=0;
    private static final int[][] DIRS={{1,0},{1,1},{0,1},{-1,1},{-1,0},{-1,-1},{0,-1},{1,-1}};
    private RealScaleSpawnSearch(){}
    public record Sample(int x,int y,int z,int altitude,long distanceSquared){}
    @FunctionalInterface public interface Probe {Integer dryHeight(int x,int z);}
    /** Search-local exact probe cache, including null/unsafe results. Cleared
     * once the search ends. No world-global or cross-seed state. */
    public static Probe memoize(Probe source){
        var values=new java.util.HashMap<Long,Integer>();
        return (x,z)->{
            long key=((long)x<<32)|(z&0xffffffffL);
            if(values.containsKey(key))return values.get(key);
            Integer v=source.dryHeight(x,z);
            values.put(key,v);return v;
        };
    }
    public static int target(int request,int sea,int maxExclusive){return Math.max(0,Math.min(request,maxExclusive-sea-2));}
    /** Preset caps apply to mapped altitude, never absolute Minecraft Y. */
    public static int presetCap(int sea){return sea==ExtendedVerticalMath.SEA_LEVEL?3800:1840;}
    public static int presetTarget(int request,int sea,int maxExclusive){
        return Math.min(presetCap(sea),target(request,sea,maxExclusive));
    }
    public static int physicalY(int altitude,int sea){return sea+altitude;}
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
    /** Wide cheap preliminary-height screen for the two versioned adaptive
     * graphs. Exact height probes only for the best predicted candidates. */
    public static List<Sample> searchWide(int originX,int originZ,int sea,int target,Probe estimate,Probe exact){
        return verifyWide(rankWide(originX,originZ,sea,target,estimate),originX,originZ,sea,target,exact);
    }
    public static List<Sample> rankWide(int originX,int originZ,int sea,int target,Probe estimate){
        var out=new ArrayList<Sample>();var seen=new HashSet<Long>();var order=order(target);
        int cx=(originX>>4)*16+8,cz=(originZ>>4)*16+8;
        for(int z=-11;z<=11;z++)for(int x=-11;x<=11;x++)
            add(out,seen,cx+8192*x,cz+8192*z,cx,cz,sea,estimate,MAX_PRELIMINARY_PROBES);
        for(int z=-5;z<=5;z++)for(int x=-5;x<=5;x++)
            add(out,seen,cx+32768*x,cz+32768*z,cx,cz,sea,estimate,MAX_PRELIMINARY_PROBES);
        // Additional distant highland coverage only when the initial region
        // has no promising match. Keep the global preliminary budget.
        if(out.stream().noneMatch(s->error(s.altitude,target)<=64))
            for(int z=-3;z<=3;z++)for(int x=-3;x<=3;x++)
                add(out,seen,cx+65536*x,cz+65536*z,cx,cz,sea,estimate,MAX_PRELIMINARY_PROBES);
        // Keep spatially distinct refinement centers so one deceptive valley
        // cannot consume the entire exact shortlist.
        var leaders=new ArrayList<Sample>();
        for(var s:out.stream().sorted(order).toList()){
            if(leaders.stream().noneMatch(l->Math.abs((long)l.x-s.x)<4096&&Math.abs((long)l.z-s.z)<4096))leaders.add(s);
            if(leaders.size()==8)break;
        }
        for(var lead:leaders){
            Sample best=lead;
            for(int radius:new int[]{1024,256,64,16}){
                int start=out.size();
                for(int[] d:DIRS)add(out,seen,best.x+radius*d[0],best.z+radius*d[1],cx,cz,sea,estimate,MAX_PRELIMINARY_PROBES);
                for(int i=start;i<out.size();i++)if(order.compare(out.get(i),best)<0)best=out.get(i);
            }
        }
        return out.stream().sorted(order).limit(EXACT_SHORTLIST).toList();
    }
    public static List<Sample> verifyWide(List<Sample> ranked,int originX,int originZ,int sea,int target,Probe exact){
        int cx=(originX>>4)*16+8,cz=(originZ>>4)*16+8;
        var order=order(target);
        var verified=new ArrayList<Sample>();var tested=new HashSet<Long>();
        for(var s:ranked){
            add(verified,tested,s.x,s.z,cx,cz,sea,exact,EXACT_SHORTLIST);
            if(tested.size()>=EXACT_SHORTLIST)break;
        }
        return verified.stream().sorted(order).limit(FINALISTS).toList();
    }
    /** Among exact matches the full verification ranks by distance, then X/Z.
     * Checking in that order can stop at the first exact match without changing
     * the winner. Caller must validate the generated chunk and fall back to
     * verifyWide with the same memoized probe if it cannot safely spawn there. */
    public static Sample firstExactWide(List<Sample> ranked,int sea,int target,Probe exact){
        var nearest=ranked.stream().limit(EXACT_SHORTLIST)
                .sorted(Comparator.comparingLong(Sample::distanceSquared)
                        .thenComparingInt(Sample::x).thenComparingInt(Sample::z)).toList();
        for(var s:nearest){
            Integer y=exact.dryHeight(s.x,s.z);
            if(y!=null&&y>=sea&&y-sea==target)return new Sample(s.x,y,s.z,target,s.distanceSquared);
        }
        return null;
    }
    private static void add(List<Sample> out,HashSet<Long> seen,int x,int z,int cx,int cz,int sea,Probe probe){
        add(out,seen,x,z,cx,cz,sea,probe,MAX_PROBES);
    }
    private static void add(List<Sample> out,HashSet<Long> seen,int x,int z,int cx,int cz,int sea,Probe probe,int limit){
        long key=((long)x<<32)^(z&0xffffffffL);
        if(seen.size()>=limit||!seen.add(key))return;
        Integer y=probe.dryHeight(x,z);
        if(y==null||y<sea)return;
        long dx=(long)x-cx,dz=(long)z-cz;
        out.add(new Sample(x,y,z,y-sea,dx*dx+dz*dz));
    }
}
