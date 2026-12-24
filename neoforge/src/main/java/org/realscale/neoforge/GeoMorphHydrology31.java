package org.realscale.neoforge;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Version 3: longer-horizon weighted runoff on conditioned D8 drainage.
 * Edges descend lexicographically in (conditioned height, outlet distance).
 * Finite halos make every requested route independent of tile/generation order.
 * Coordinates and elevations are sea-relative blocks, not physical Y.
 */
public final class GeoMorphHydrology31 {
    public static final int STEP=128, TILE=16, HORIZON=48;
    static final int SPILL_RADIUS=3, FLAT_HORIZON=8;
    static final double MAX_FILL=24;
    // Segment support + accumulation + flat search + spill stencil.
    private static final int HALO=HORIZON+FLAT_HORIZON+SPILL_RADIUS+5, SIDE=TILE+2*HALO;
    private static final double SQRT2=Math.sqrt(2);
    @FunctionalInterface public interface Heights { double at(int x,int z); }
    @FunctionalInterface public interface Runoff { int at(int x,int z); }
    static final int UNIT=1024;
    // Climate noise is a dimensionless proxy, not precipitation in mm/year.
    static int runoffUnits(double humidity,double temperature){
        if(!Double.isFinite(humidity)||!Double.isFinite(temperature))
            throw new IllegalArgumentException("non-finite climate proxy");
        double moisture=.5+.5*Math.max(-1,Math.min(1,humidity));
        double heat=Math.max(0,Math.min(1,temperature));
        return (int)Math.round(UNIT*Math.max(.25,Math.min(1.65,.45+1.15*moisture-.18*heat)));
    }
    static double ease(double x){x=Math.max(0,Math.min(1,x));return x*x*x*(x*(x*6-15)+10);}
    static double mix(double a,double b,double t){return a+(b-a)*t;}
    static double riverLevel(double h){return Math.max(0,h-2);}
    static double width(long flux){return Math.min(34,4+1.55*Math.sqrt(Math.max(.25,flux/(double)UNIT)));}
    static double depth(long flux){return Math.min(12,3+.9*Math.pow(Math.max(.25,flux/(double)UNIT),.40));}
    static int index(int x,int z){return z*SIDE+x;}
    static final class Plan {
        final int originX,originZ;
        final double[] raw=new double[SIDE*SIDE],height=new double[raw.length];
        final int[] next=new int[raw.length],count=new int[raw.length],flat=new int[raw.length];
        final int[] runoff=new int[raw.length];
        final long[] flux=new long[raw.length];
        private volatile float[] sedimentSupply;
        private volatile GeoMorphSediment42.Budget routedSediment;
        GeoMorphSediment42.Budget routed(){
            var b=routedSediment;
            return b==null?buildRouted():b;
        }
        private synchronized GeoMorphSediment42.Budget buildRouted(){
            if(routedSediment==null)routedSediment=GeoMorphSediment42.route(next,height,runoff,SIDE,STEP);
            return routedSediment;
        }
        float supply(int node){
            float[] supply=sedimentSupply;
            if(supply==null)supply=buildSupply();
            return supply[node];
        }
        private synchronized float[] buildSupply(){
            if(sedimentSupply!=null)return sedimentSupply;
            float[] supply=new float[next.length];
            for(int i=0;i<next.length;i++){
                int j=next[i];if(j<0)continue;
                double length=STEP*Math.hypot(gx(j)-gx(i),gz(j)-gz(i));
                if(length>0)supply[j]+=(float)GeoMorphSediment41.capacity(flux[i],Math.max(0,(height[i]-height[j])/length));
            }
            return sedimentSupply=supply;
        }
        Plan(int tx,int tz,Heights source,Runoff runoffSource){
            originX=tx*TILE-HALO;originZ=tz*TILE-HALO;
            java.util.Arrays.fill(next,-1);
            java.util.Arrays.fill(flat,-1);
            for(int z=0;z<SIDE;z++)for(int x=0;x<SIDE;x++){
                double h=source.at((originX+x)*STEP,(originZ+z)*STEP);
                if(!Double.isFinite(h))throw new IllegalStateException("non-finite hydrology DEM");
                int i=index(x,z);
                raw[i]=h;
                if(h>0){
                    int units=runoffSource.at((originX+x)*STEP,(originZ+z)*STEP);
                    if(units<0||units>2*UNIT)throw new IllegalArgumentException("invalid runoff units");
                    runoff[i]=units;
                }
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
            accumulate();
        }
        // Exact finite-horizon accumulation: schedule each source's expiry
        // HORIZON+1 steps downstream using binary lifting; then one DAG pass.
        // Fixed-point integer totals avoid operation-order floating-point drift.
        private void accumulate(){
            int n=next.length;
            int[] expire=new int[n],jump=next.clone(),tmp=new int[n];
            for(int i=0;i<n;i++)expire[i]=i;
            for(int bits=HORIZON+1;bits!=0;bits>>>=1){
                if((bits&1)!=0)for(int i=0;i<n;i++)
                    expire[i]=expire[i]<0?-1:jump[expire[i]];
                if(bits>1){
                    for(int i=0;i<n;i++)tmp[i]=jump[i]<0?-1:jump[jump[i]];
                    int[] swap=jump;jump=tmp;tmp=swap;
                }
            }
            int[] indegree=new int[n],queue=new int[n];int tail=0;
            for(int i=0;i<n;i++){
                if(next[i]>=0)indegree[next[i]]++;
                if(raw[i]<=0)continue;
                count[i]++;flux[i]+=runoff[i];
                int end=expire[i];
                if(end>=0){count[end]--;flux[end]-=runoff[i];}
            }
            for(int i=0;i<n;i++)if(indegree[i]==0)queue[tail++]=i;
            for(int head=0;head<tail;head++){
                int i=queue[head],j=next[i];
                if(count[i]<0||flux[i]<0)throw new IllegalStateException("negative drainage total");
                if(j>=0){
                    count[j]+=count[i];flux[j]+=flux[i];
                    if(--indegree[j]==0)queue[tail++]=j;
                }
            }
            if(tail!=n)throw new IllegalStateException("cyclic drainage graph");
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
        private final Runoff climate;
        private record RawTile(double[] height,int[] runoff){}
        private final GeoMorphSingleFlight36<RawTile> rawTiles=new GeoMorphSingleFlight36<>(RealScalePerformanceProfile.cacheSlots("geomorph_hydrology_raw",256));
        private final ThreadLocal<RawRecent> rawRecent=ThreadLocal.withInitial(RawRecent::new);
        private static final class RawRecent {long key;RawTile data;}
        private RawTile rawTile(int x,int z){
            int gx=Math.floorDiv(x,STEP),gz=Math.floorDiv(z,STEP);
            int tx=Math.floorDiv(gx,TILE),tz=Math.floorDiv(gz,TILE);
            long key=((long)tx<<32)|(tz&0xffffffffL);
            var r=rawRecent.get();
            RawTile a=r.key==key?r.data:null;
            if(a==null){
                a=rawTiles.get(key,()->{
                    double[] h=new double[TILE*TILE];int[] q=new int[h.length];
                    for(int iz=0;iz<TILE;iz++)for(int ix=0;ix<TILE;ix++){
                        int xx=(tx*TILE+ix)*STEP,zz=(tz*TILE+iz)*STEP,i=iz*TILE+ix;
                        h[i]=source.at(xx,zz);
                        if(h[i]>0)q[i]=climate.at(xx,zz);
                    }
                    return new RawTile(h,q);
                });
                r.key=key;r.data=a;
            }
            return a;
        }
        private int rawIndex(int x,int z){
            return Math.floorMod(Math.floorDiv(z,STEP),TILE)*TILE+Math.floorMod(Math.floorDiv(x,STEP),TILE);
        }
        private double cachedRaw(int x,int z){return rawTile(x,z).height()[rawIndex(x,z)];}
        private int cachedRunoff(int x,int z){return rawTile(x,z).runoff()[rawIndex(x,z)];}
        private final GeoMorphSingleFlight36<Plan> plans=new GeoMorphSingleFlight36<>(RealScalePerformanceProfile.hydrologyPlanSlots());
        private final ThreadLocal<Recent> recent=ThreadLocal.withInitial(Recent::new);
        private static final class Recent {int tx,tz;Plan plan;}
        public Engine(Heights source){this(source,(x,z)->UNIT);}
        public Engine(Heights source,Runoff climate){this.source=source;this.climate=climate;}
        Plan plan(int tx,int tz){
            Recent r=recent.get();
            if(r.plan!=null&&r.tx==tx&&r.tz==tz)return r.plan;
            long key=((long)tx<<32)|(tz&0xffffffffL);
            Plan p=plans.get(key,()->new Plan(tx,tz,this::cachedRaw,this::cachedRunoff));
            r.tx=tx;r.tz=tz;r.plan=p;return p;
        }
        /** Depositional fan supported only by a real routed land-to-sea
         * edge. Preserve the river center and bound marine shoaling. */
        double coastalDeposit(int x,int z,double original){
            int gx=Math.floorDiv(x,STEP),gz=Math.floorDiv(z,STEP);
            Plan p=plan(Math.floorDiv(gx,TILE),Math.floorDiv(gz,TILE));
            double deposit=0;
            for(int iz=gz-2;iz<=gz+2;iz++)for(int ix=gx-2;ix<=gx+2;ix++){
                int i=p.node(ix,iz),j=p.next[i];
                if(j<0||p.height[i]<=0||p.height[j]>0||p.count[i]<3)continue;
                double dx=(p.gx(j)-ix)*(double)STEP,dz=(p.gz(j)-iz)*(double)STEP;
                double len=Math.hypot(dx,dz);
                double px=x-(p.gx(j)*(double)STEP),pz=z-(p.gz(j)*(double)STEP);
                double along=(px*dx+pz*dz)/len,side=Math.abs(px*dz-pz*dx)/len;
                double fan=GeoMorphCoast37.window(along,-96,220,64)
                        *ease((side-12)/18)*(1-ease((side-35)/90));
                deposit=Math.max(deposit,fan*Math.min(5,1+Math.sqrt(p.count[i])*.4));
            }
            return Math.min(5,deposit)*(1-ease(Math.abs(original)/32));
        }
        public GeoMorphHydrology29.Sample sample(int x,int z,double original){return sample(x,z,original,false);}
        public GeoMorphHydrology29.Sample sample(int x,int z,double original,boolean erosion){return sample(x,z,original,erosion,false);}
        public GeoMorphHydrology29.Sample sample(int x,int z,double original,boolean erosion,boolean sediment){return sample(x,z,original,erosion,sediment,false);}
        public GeoMorphHydrology29.Sample sample(int x,int z,double original,boolean erosion,boolean sediment,boolean regionalSediment){return sample(x,z,original,erosion,sediment,regionalSediment,false);}
        public GeoMorphHydrology29.Sample sample(int x,int z,double original,boolean erosion,boolean sediment,boolean regionalSediment,boolean routedSediment){
            // Existing ocean profile is authoritative offshore.
            if(original<=0)return new GeoMorphHydrology29.Sample(original,0,false);
            int gx=Math.floorDiv(x,STEP),gz=Math.floorDiv(z,STEP);
            Plan p=plan(Math.floorDiv(gx,TILE),Math.floorDiv(gz,TILE));
            double terrainWeighted=0,terrainWeight=0,background=1,waterWeighted=0,waterWeight=0,cut=0,fill=0;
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
                double ww=j<0?Math.min(40,1.5*width(p.flux[i])):
                        mix(width(p.flux[i]),width(p.flux[j]),t);
                double dd=j<0?depth(p.flux[i]):mix(depth(p.flux[i]),depth(p.flux[j]),t);
                double reach=regionalSediment?GeoMorphSediment41.MAX_REACH:GeoMorphErosion33.MAX_REACH;
                if(erosion&&j>=0&&dx*dx+dz*dz<(ww+reach)*(ww+reach)){
                    double distance=Math.sqrt(dx*dx+dz*dz);
                    double stage=mix(riverLevel(p.height[i]),riverLevel(p.height[j]),t);
                    double length=STEP*Math.hypot(p.gx(j)-ix,p.gz(j)-iz);
                    double slope=Math.max(0,(p.height[i]-p.height[j])/length);
                    double flux=mix(p.flux[i],p.flux[j],t);
                    double delta;
                    if(regionalSediment){
                        int downstream=p.next[j];
                        double downstreamSlope=downstream<0?0:Math.max(0,(p.height[j]-p.height[downstream])/
                            (STEP*Math.hypot(p.gx(downstream)-p.gx(j),p.gz(downstream)-p.gz(j))));
                        if(routedSediment){
                            var budget=p.routed();
                            delta=GeoMorphSediment42.relief(original,stage,ww,distance,slope,flux,
                                mix(budget.received()[i],budget.received()[j],t),
                                mix(budget.retained()[i],budget.retained()[j],t),downstreamSlope);
                        }else{
                            double supply=p.supply(i);
                            delta=GeoMorphSediment41.relief(original,stage,ww,distance,slope,flux,supply,downstreamSlope);
                        }
                    }else delta=sediment?GeoMorphSediment40.relief(original,stage,ww,distance,slope,flux):GeoMorphErosion33.relief(original,stage,ww,distance,slope,flux);
                    cut=Math.min(cut,delta);fill=Math.max(fill,delta);
                }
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
            if(terrainWeight==0){
                var plain=new GeoMorphHydrology29.Sample(original,0,false);
                return erosion?GeoMorphErosion33.apply(plain,original,cut,fill):plain;
            }
            double terrain=(terrainWeighted+background*original)/(terrainWeight+background);
            double level=waterWeight>0?waterWeighted/waterWeight:0;
            terrain=Math.max(-9,terrain);
            var river=new GeoMorphHydrology29.Sample(terrain,level,waterWeight>0&&terrain<level&&level>0);
            return erosion?GeoMorphErosion33.apply(river,original,cut,fill):river;
        }
    }
}
