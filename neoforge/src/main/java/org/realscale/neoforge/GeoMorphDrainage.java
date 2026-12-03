package org.realscale.neoforge;

import java.util.Arrays;
import java.util.Comparator;
import java.util.PriorityQueue;

/** Bounded priority-flood regional drainage prototype.
 * Boundary cells are explicit provisional outlets, not a global watershed.
 * No chunk reads/writes; caller must reconcile boundary conditions before
 * routing/carving production rivers. */
public final class GeoMorphDrainage {
    private GeoMorphDrainage(){}
    private record Node(int index,double level){}
    public record Result(double[] spillHeight,int[] receiver,double[] accumulatedRunoff,double[] lakeDepth){}
    public static Result solve(int width,int height,double[] elevation,double[] runoff){
        long count=(long)width*height;
        if(width<3||height<3||count>65536||elevation.length!=count||runoff.length!=count)
            throw new IllegalArgumentException("bounded drainage grid");
        int n=(int)count;
        double[] level=elevation.clone(),flow=runoff.clone(),lake=new double[n];
        int[] receiver=new int[n],order=new int[n];
        boolean[] seen=new boolean[n];Arrays.fill(receiver,-1);
        var pq=new PriorityQueue<Node>(Comparator.comparingDouble(Node::level).thenComparingInt(Node::index));
        for(int i=0;i<n;i++){
            if(!Double.isFinite(level[i])||!Double.isFinite(flow[i])||flow[i]<0)throw new IllegalArgumentException("invalid sample");
            int x=i%width,z=i/width;
            if(x==0||z==0||x==width-1||z==height-1){seen[i]=true;pq.add(new Node(i,level[i]));}
        }
        int k=0;
        while(!pq.isEmpty()){
            Node p=pq.remove();int i=p.index(),x=i%width,z=i/width;order[k++]=i;
            for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++){
                if(dx==0&&dz==0)continue;
                int xx=x+dx,zz=z+dz;
                if(xx<0||zz<0||xx>=width||zz>=height)continue;
                int j=zz*width+xx;if(seen[j])continue;
                seen[j]=true;receiver[j]=i;level[j]=Math.max(elevation[j],level[i]);
                lake[j]=level[j]-elevation[j];pq.add(new Node(j,level[j]));
            }
        }
        for(int j=k-1;j>=0;j--){int i=order[j],r=receiver[i];if(r>=0){flow[r]+=flow[i];if(!Double.isFinite(flow[r]))throw new IllegalArgumentException("runoff overflow");}}
        return new Result(level,receiver,flow,lake);
    }
    /** Local stream-power proposal in meters; caller supplies physical calibration
     * and downstream-safe channel constraints before applying to a heightfield. */
    public static double erosionMeters(double runoff,double slope,double erodibility,double duration,double cap){
        for(double v:new double[]{runoff,slope,erodibility,duration,cap})if(!Double.isFinite(v)||v<0)throw new IllegalArgumentException("invalid erosion input");
        return Math.min(cap,erodibility*Math.sqrt(runoff)*slope*duration);
    }
}
