package org.realscale.neoforge;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Version 2: bounded minimax spill conditioning and flat-outlet routing.
 * Edges descend lexicographically in (conditioned height, outlet distance).
 * Finite halos make every requested route independent of tile/generation order.
 * Coordinates and elevations are sea-relative blocks, not physical Y.
 */
public final class GeoMorphHydrology30 {
    public static final int STEP=128, TILE=16, HORIZON=16;
    static final int SPILL_RADIUS=3, FLAT_HORIZON=8;
    static final double MAX_FILL=24;
    // Segment support + accumulation + flat search + spill stencil.
    private static final int HALO=HORIZON+FLAT_HORIZON+SPILL_RADIUS+5, SIDE=TILE+2*HALO;
    private static final double SQRT2=Math.sqrt(2);
    @FunctionalInterface public interface Heights { double at(int x,int z); }
    static double ease(double x){x=Math.max(0,Math.min(1,x));return x*x*x*(x*(x*6-15)+10);}
    static double mix(double a,double b,double t){return a+(b-a)*t;}
    static double riverLevel(double h){return Math.max(0,h-2);}
    static double width(int n){return Math.min(20,4+1.55*Math.sqrt(Math.max(1,n)));}
    static double depth(int n){return Math.min(9,3+.75*Math.sqrt(Math.max(1,n)));}
    static int index(int x,int z){return z*SIDE+x;}
    static final class Plan {
        final int originX,originZ;
        final double[] raw=new double[SIDE*SIDE],height=new double[raw.length];
        final int[] next=new int[raw.length],count=new int[raw.length],flat=new int[raw.length];
        Plan(int tx,int tz,Heights source){
            originX=tx*TILE-HALO;originZ=tz*TILE-HALO;
            java.util.Arrays.fill(next,-1);
            java.util.Arrays.fill(flat,-1);
            for(int z=0;z<SIDE;z++)for(int x=0;x<SIDE;x++){
                double h=source.at((originX+x)*STEP,(originZ+z)*STEP);
                if(!Double.isFinite(h))throw new IllegalStateException("non-finite hydrology DEM");
                raw[index(x,z)]=h;
            }
            System.arraycopy(raw,0,height,0,raw.length);
            // Every node conditions its own fixed world-aligned stencil, never
            // a tile boundary. Ocean is untouched; deep basins remain natural.
            double[] cost=new double[(2*SPILL_RADIUS+1)*(2*SPILL_RADIUS+1)];
            boolean[] done=new boolean[cost.length];
            for(int z=SPILL_RADIUS;z<SIDE-SPILL_RADIUS;z++)
                for(int x=SPILL_RADIUS;x<SIDE-SPILL_RADIUS;x++){
                    int i=index(x,z);
                    if(raw[i]>0)height[i]=spill(x,z,cost,done);
                }
            int[] queue=new int[height.length];int tail=0;
            for(int z=1;z<SIDE-1;z++)for(int x=1;x<SIDE-1;x++){
                int i=index(x,z);if(height[i]<=0)continue;
                double best=0;
                for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++){
                    if(dx==0&&dz==0)continue;
                    int j=index(x+dx,z+dz);
                    double slope=(height[i]-height[j])/((dx!=0&&dz!=0)?SQRT2:1);
                    if(slope>best){best=slope;next[i]=j;}
                }
                if(next[i]>=0){flat[i]=0;queue[tail++]=i;}
            }
            // Multi-source breadth first search: exact distance to a lower
            // outlet along an equal-height path, capped to a finite horizon.
            for(int head=0;head<tail;head++){
                int i=queue[head],x=i%SIDE,z=i/SIDE;
                if(flat[i]>=FLAT_HORIZON||x==0||z==0||x==SIDE-1||z==SIDE-1)continue;
                for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++){
                    if(dx==0&&dz==0)continue;
                    int j=index(x+dx,z+dz);
                    if(height[j]==height[i]&&flat[j]<0){
                        flat[j]=flat[i]+1;queue[tail++]=j;
                    }
                }
            }
            // Pick from the distance field, not BFS insertion order, so ties
            // cannot depend on which tile or thread was generated first.
            for(int z=1;z<SIDE-1;z++)for(int x=1;x<SIDE-1;x++){
                int i=index(x,z);
                if(next[i]>=0||flat[i]<=0)continue;
                outer: for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++){
                    if(dx==0&&dz==0)continue;
                    int j=index(x+dx,z+dz);
                    if(height[j]==height[i]&&flat[j]==flat[i]-1){next[i]=j;break outer;}
                }
            }
            // One unit of potential runoff per terrestrial lattice node.
            // Count exact contributions within HORIZON edges, including self.
            for(int i=0;i<height.length;i++){
                if(raw[i]<=0)continue;
                int j=i;
                for(int k=0;k<=HORIZON&&j>=0;k++){count[j]++;j=next[j];}
            }
        }
        // Small-window minimax path to the perimeter. This is a local
        // priority-flood equivalent, not a claim of global depression filling.
        double spill(int x,int z,double[] cost,boolean[] done){
            double base=raw[index(x,z)];
            // A ray staying below the center proves a zero-cost escape.
            for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++){
                if(dx==0&&dz==0)continue;
                int k=1;
                while(k<=SPILL_RADIUS&&raw[index(x+k*dx,z+k*dz)]<=base)k++;
                if(k>SPILL_RADIUS)return base;
            }
            int side=2*SPILL_RADIUS+1;
            java.util.Arrays.fill(cost,Double.POSITIVE_INFINITY);
            java.util.Arrays.fill(done,false);
            cost[SPILL_RADIUS*side+SPILL_RADIUS]=base;
            for(int k=0;k<cost.length;k++){
                int i=-1;double best=Double.POSITIVE_INFINITY;
                for(int j=0;j<cost.length;j++)if(!done[j]&&cost[j]<best){best=cost[j];i=j;}
                if(i<0||best-base>MAX_FILL)return base;
                int ix=i%side,iz=i/side;
                if(ix==0||iz==0||ix==side-1||iz==side-1)return best;
                done[i]=true;
                for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++){
                    if(dx==0&&dz==0)continue;
                    int j=(iz+dz)*side+ix+dx;
                    double candidate=Math.max(best,raw[index(x+ix+dx-SPILL_RADIUS,z+iz+dz-SPILL_RADIUS)]);
                    if(!done[j]&&candidate<cost[j])cost[j]=candidate;
                }
            }
            return base;
        }
        int node(int gx,int gz){return index(gx-originX,gz-originZ);}
        int gx(int i){return originX+i%SIDE;}
        int gz(int i){return originZ+i/SIDE;}
    }
    public static final class Engine {
        private final Heights source;
        private final Map<Long,double[]> rawTiles=new LinkedHashMap<>(64,.75f,true);
        private static final int RAW_TILES=96;
        private final ThreadLocal<RawRecent> rawRecent=ThreadLocal.withInitial(RawRecent::new);
        private static final class RawRecent {long key;double[] data;}
        private double cachedRaw(int x,int z){
            int gx=Math.floorDiv(x,STEP),gz=Math.floorDiv(z,STEP);
            int tx=Math.floorDiv(gx,TILE),tz=Math.floorDiv(gz,TILE);
            long key=((long)tx<<32)|(tz&0xffffffffL);
            var r=rawRecent.get();
            double[] a=r.key==key?r.data:null;
            if(a==null){
                synchronized(rawTiles){a=rawTiles.get(key);}
                if(a==null){
                    double[] fresh=new double[TILE*TILE];
                    for(int iz=0;iz<TILE;iz++)for(int ix=0;ix<TILE;ix++)
                        fresh[iz*TILE+ix]=source.at((tx*TILE+ix)*STEP,(tz*TILE+iz)*STEP);
                    synchronized(rawTiles){
                        a=rawTiles.get(key);
                        if(a==null){
                            a=fresh;rawTiles.put(key,a);
                            if(rawTiles.size()>RAW_TILES)rawTiles.remove(rawTiles.keySet().iterator().next());
                        }
                    }
                }
                r.key=key;r.data=a;
            }
            return a[Math.floorMod(gz,TILE)*TILE+Math.floorMod(gx,TILE)];
        }
        private final Map<Long,Plan> plans=new LinkedHashMap<>(8,.75f,true);
        private final ThreadLocal<Recent> recent=ThreadLocal.withInitial(Recent::new);
        private static final class Recent {int tx,tz;Plan plan;}
        public Engine(Heights source){this.source=source;}
        Plan plan(int tx,int tz){
            Recent r=recent.get();
            if(r.plan!=null&&r.tx==tx&&r.tz==tz)return r.plan;
            long key=((long)tx<<32)|(tz&0xffffffffL);
            Plan p;
            synchronized(plans){p=plans.get(key);}
            if(p==null){
                Plan fresh=new Plan(tx,tz,this::cachedRaw);
                synchronized(plans){
                    p=plans.get(key);
                    if(p==null){
                        p=fresh;plans.put(key,p);
                        if(plans.size()>8)plans.remove(plans.keySet().iterator().next());
                    }
                }
            }
            r.tx=tx;r.tz=tz;r.plan=p;return p;
        }
        public GeoMorphHydrology29.Sample sample(int x,int z,double original){
            // Existing ocean profile is authoritative offshore.
            if(original<=0)return new GeoMorphHydrology29.Sample(original,0,false);
            int gx=Math.floorDiv(x,STEP),gz=Math.floorDiv(z,STEP);
            Plan p=plan(Math.floorDiv(gx,TILE),Math.floorDiv(gz,TILE));
            double terrainWeighted=0,terrainWeight=0,background=1,waterWeighted=0,waterWeight=0;
            // Every segment is at most one lattice diagonal long; support < STEP.
            // This shared absolute neighborhood yields the same answer across plan seams.
            for(int iz=gz-1;iz<=gz+2;iz++)for(int ix=gx-1;ix<=gx+2;ix++){
                int i=p.node(ix,iz);
                if(p.height[i]<=0||p.count[i]<2)continue;
                int j=p.next[i];
                double dx=x-(double)ix*STEP,dz=z-(double)iz*STEP,t=0;
                if(j>=0){
                    double vx=(p.gx(j)-ix)*STEP,vz=(p.gz(j)-iz)*STEP;
                    t=Math.max(0,Math.min(1,(dx*vx+dz*vz)/(vx*vx+vz*vz)));
                    dx-=t*vx;dz-=t*vz;
                }
                double ww=j<0?Math.min(26,1.5*width(p.count[i])):
                        mix(width(p.count[i]),width(p.count[j]),t);
                double dd=j<0?depth(p.count[i]):mix(depth(p.count[i]),depth(p.count[j]),t);
                double outer=ww+24;
                double q=(dx*dx+dz*dz)/(outer*outer);
                if(q>=1)continue;
                double distance=Math.sqrt(dx*dx+dz*dz);
                double level=j<0?riverLevel(p.height[i]):mix(riverLevel(p.height[i]),riverLevel(p.height[j]),t);
                // The cross-section rises smoothly through the bank; overlapping
                // tributaries blend rather than switching to a nearest winner.
                double target,weight;
                if(distance<=ww){
                    target=level-dd*(1-ease((distance/ww-.55)/.45));
                    weight=1;
                }else if(distance<=ww+4){
                    target=level+2*ease((distance-ww)/4);
                    weight=1;
                }else{
                    target=level+2;
                    weight=1-ease((distance-ww-4)/20);
                }
                terrainWeighted+=weight*target;terrainWeight+=weight;background*=1-weight;
                if(distance<ww && level>0){
                    double wetWeight=ease((ww-distance)/2);
                    waterWeighted+=wetWeight*level;waterWeight+=wetWeight;
                }
            }
            if(terrainWeight==0)return new GeoMorphHydrology29.Sample(original,0,false);
            double terrain=(terrainWeighted+background*original)/(terrainWeight+background);
            double level=waterWeight>0?waterWeighted/waterWeight:0;
            terrain=Math.max(-9,terrain);
            return new GeoMorphHydrology29.Sample(terrain,level,waterWeight>0&&terrain<level&&level>0);
        }
    }
}
