package org.realscale.neoforge;

import java.util.Arrays;

/** Bounded priority-flood regional drainage prototype.
 * Boundary cells are explicit provisional outlets, not a global watershed.
 * No chunk reads/writes; caller must reconcile boundary conditions before
 * routing/carving production rivers. */
public final class GeoMorphDrainage {
    private GeoMorphDrainage(){}
    /** Primitive binary min-heap; each cell enters once, so no decrease-key is needed. */
    private static final class MinHeap {
        private final int[] heap;
        private final double[] priority;
        private int size;
        MinHeap(int capacity,double[] priority){this.heap=new int[capacity];this.priority=priority;}
        boolean isEmpty(){return size==0;}
        private boolean less(int a,int b){
            int order=Double.compare(priority[a],priority[b]);
            return order<0||(order==0&&a<b);
        }
        void add(int index){
            int position=size++;
            while(position>0){
                int parent=(position-1)>>>1;
                int parentIndex=heap[parent];
                if(!less(index,parentIndex))break;
                heap[position]=parentIndex;
                position=parent;
            }
            heap[position]=index;
        }
        int removeMin(){
            if(size==0)throw new IllegalStateException("empty drainage heap");
            int result=heap[0];
            int last=heap[--size];
            if(size>0){
                int position=0;
                while(true){
                    int left=(position<<1)+1;
                    if(left>=size)break;
                    int right=left+1;
                    int child=right<size&&less(heap[right],heap[left])?right:left;
                    if(!less(heap[child],last))break;
                    heap[position]=heap[child];
                    position=child;
                }
                heap[position]=last;
            }
            return result;
        }
    }
    public record Result(double[] spillHeight,int[] receiver,double[] accumulatedRunoff,double[] lakeDepth,int[] topologicalOrder){}
    public static Result solve(int width,int height,double[] elevation,double[] runoff){
        long count=(long)width*height;
        if(width<3||height<3||count>65536||elevation.length!=count||runoff.length!=count)
            throw new IllegalArgumentException("bounded drainage grid");
        int n=(int)count;
        boolean[] outlets=new boolean[n];double[] spill=new double[n];
        for(int i=0;i<n;i++){
            int x=i%width,z=i/width;
            outlets[i]=x==0||z==0||x==width-1||z==height-1;spill[i]=elevation[i];
        }
        return solve(width,height,elevation,runoff,spill,outlets);
    }
    /** Supply reconciled external spill levels for open edge cells. Non-outlet
     * entries may be NaN; neighboring tiles can share watershed boundary levels. */
    public static Result solve(int width,int height,double[] elevation,double[] runoff,
                               double[] externalSpillHeight,boolean[] openOutlet){
        long count=(long)width*height;
        if(width<3||height<3||count>65536||elevation.length!=count||runoff.length!=count
                ||externalSpillHeight.length!=count||openOutlet.length!=count)
            throw new IllegalArgumentException("bounded drainage grid");
        int n=(int)count;
        double[] level=elevation.clone(),flow=runoff.clone(),lake=new double[n];
        int[] receiver=new int[n],order=new int[n];
        boolean[] seen=new boolean[n];Arrays.fill(receiver,-1);
        var pq=new MinHeap(n,level);
        int outletCount=0;
        for(int i=0;i<n;i++){
            if(!Double.isFinite(level[i])||!Double.isFinite(flow[i])||flow[i]<0)
                throw new IllegalArgumentException("invalid sample");
            if(!openOutlet[i])continue;
            int x=i%width,z=i/width;
            if(x!=0&&z!=0&&x!=width-1&&z!=height-1)
                throw new IllegalArgumentException("outlets must lie on the tile boundary");
            if(!Double.isFinite(externalSpillHeight[i]))
                throw new IllegalArgumentException("open outlet requires finite external spill height");
            seen[i]=true;level[i]=Math.max(level[i],externalSpillHeight[i]);
            lake[i]=Math.max(0.0,level[i]-elevation[i]);
            pq.add(i);outletCount++;
        }
        if(outletCount==0)throw new IllegalArgumentException("at least one reconciled outlet is required");
        int k=0;
        while(!pq.isEmpty()){
            int i=pq.removeMin(),x=i%width,z=i/width;order[k++]=i;
            for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++){
                if(dx==0&&dz==0)continue;
                int xx=x+dx,zz=z+dz;
                if(xx<0||zz<0||xx>=width||zz>=height)continue;
                int j=zz*width+xx;if(seen[j])continue;
                seen[j]=true;receiver[j]=i;level[j]=Math.max(elevation[j],level[i]);
                lake[j]=Math.max(0.0,level[j]-elevation[j]);pq.add(j);
            }
        }
        for(int j=k-1;j>=0;j--){int i=order[j],r=receiver[i];if(r>=0){flow[r]+=flow[i];if(!Double.isFinite(flow[r]))throw new IllegalArgumentException("runoff overflow");}}
        return new Result(level,receiver,flow,lake,order);
    }
    /** Strahler stream order from the drainage tree, computed upstream-to-downstream. */
    public static int[] strahlerOrder(Result result){
        int n=result.receiver().length;
        if(result.topologicalOrder().length!=n)throw new IllegalArgumentException("invalid drainage topology");
        int[] order=new int[n],maxChild=new int[n],maxCount=new int[n];
        for(int k=n-1;k>=0;k--){
            int cell=result.topologicalOrder()[k];
            int value=maxChild[cell]==0?1:maxChild[cell]+(maxCount[cell]>=2?1:0);
            order[cell]=value;
            int parent=result.receiver()[cell];
            if(parent>=0){
                if(value>maxChild[parent]){maxChild[parent]=value;maxCount[parent]=1;}
                else if(value==maxChild[parent])maxCount[parent]++;
            }
        }
        return order;
    }
    /** Local stream-power proposal in meters; caller supplies physical calibration
     * and downstream-safe channel constraints before applying to a heightfield. */
    public static double erosionMeters(double runoff,double slope,double erodibility,double duration,double cap){
        if(!Double.isFinite(runoff)||runoff<0||!Double.isFinite(slope)||slope<0
                ||!Double.isFinite(erodibility)||erodibility<0||!Double.isFinite(duration)||duration<0
                ||!Double.isFinite(cap)||cap<0)throw new IllegalArgumentException("invalid erosion input");
        return Math.min(cap,erodibility*Math.sqrt(runoff)*slope*duration);
    }
}
