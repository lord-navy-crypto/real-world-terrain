package org.realscale.neoforge;

import java.util.*;

/** V4: bounded natural lake footprints and locally descending spill outlets.
 * Uses the immutable V3 runoff graph; no global lake-volume or rerouted discharge claim. */
public final class GeoMorphHydrology32 {
    static final int STEP=GeoMorphHydrology31.STEP,TILE=GeoMorphHydrology31.TILE;
    static final int R=6,S=2*R+1,N=S*S,SCAN=3*R+3;
    static final double MAX_DEPTH=64,MIN_DEPTH=3;
    record Entry(int i,double level){}
    static final class Lake {
        final int x,z;final double level,bottom;
        final boolean[] wet;final int[] path;final double[] stage;
        Lake(int x,int z,double level,double bottom,boolean[] wet,int[] path,double[] stage){
            this.x=x;this.z=z;this.level=level;this.bottom=bottom;this.wet=wet;this.path=path;this.stage=stage;
        }
        int gx(int i){return x+i%S-R;}
        int gz(int i){return z+i/S-R;}
        boolean contains(int gx,int gz){
            int ix=gx-x+R,iz=gz-z+R;
            return ix>=0&&ix<S&&iz>=0&&iz<S&&wet[iz*S+ix];
        }
        double support(int gx,int gz,double fx,double fz){
            return (contains(gx,gz)?(1-fx)*(1-fz):0)+(contains(gx+1,gz)?fx*(1-fz):0)
                    +(contains(gx,gz+1)?(1-fx)*fz:0)+(contains(gx+1,gz+1)?fx*fz:0);
        }
    }
    static double raw(GeoMorphHydrology31.Plan p,int gx,int gz){return p.raw[p.node(gx,gz)];}
    static Lake candidate(GeoMorphHydrology31.Plan p,int gx,int gz){
        double base=raw(p,gx,gz);
        if(base<=0)return null;
        // Strict local minima only; unresolved broad flat/deep basins are left alone.
        for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++)
            if((dx!=0||dz!=0)&&raw(p,gx+dx,gz+dz)<=base)return null;
        double[] h=new double[N],cost=new double[N];int[] prev=new int[N];
        boolean[] seen=new boolean[N];
        Arrays.fill(cost,Double.POSITIVE_INFINITY);Arrays.fill(prev,-1);
        for(int z=0;z<S;z++)for(int x=0;x<S;x++)h[z*S+x]=raw(p,gx+x-R,gz+z-R);
        var pq=new PriorityQueue<Entry>(Comparator.comparingDouble(Entry::level).thenComparingInt(Entry::i));
        int center=R*S+R,exit=-1;cost[center]=base;pq.add(new Entry(center,base));
        double level=base;
        // Minimax escape to the perimeter, deterministic tie ordering.
        while(!pq.isEmpty()){
            var e=pq.remove();int i=e.i(),x=i%S,z=i/S;
            if(seen[i])continue;
            if(e.level()-base>MAX_DEPTH)return null;
            seen[i]=true;
            if(x==0||x==S-1||z==0||z==S-1){exit=i;level=e.level();break;}
            for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++){
                if(dx==0&&dz==0)continue;
                int j=(z+dz)*S+x+dx;
                double c=Math.max(e.level(),h[j]);
                if(!seen[j]&&c<cost[j]){cost[j]=c;prev[j]=i;pq.add(new Entry(j,c));}
            }
        }
        if(exit<0||level-base<MIN_DEPTH||h[exit]>=level-1)return null;
        // Connected sublevel footprint, separate from downstream land below the same contour.
        boolean[] wet=new boolean[N];int[] q=new int[N];int tail=1;q[0]=center;wet[center]=true;
        for(int head=0;head<tail;head++){
            int i=q[head],x=i%S,z=i/S;
            if(x==0||x==S-1||z==0||z==S-1||h[i]<=0||h[i]<base)return null;
            for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++){
                if(dx==0&&dz==0)continue;
                int j=(z+dz)*S+x+dx;
                if(!wet[j]&&h[j]<level){wet[j]=true;q[tail++]=j;}
            }
        }
        if(tail<2)return null;
        // Reconstruct the spill path, following only its first outlet descent.
        int[] reverse=new int[N];int len=0;
        for(int i=exit;i>=0;i=prev[i])reverse[len++]=i;
        int begin=-1,end=-1;
        for(int k=len-1;k>=1;k--){
            if(wet[reverse[k]]&&!wet[reverse[k-1]]){begin=k;break;}
        }
        if(begin<0)return null;
        for(int k=begin-1;k>=0;k--){
            if(wet[reverse[k]])return null;
            if(h[reverse[k]]<level-1){end=k;break;}
        }
        if(end<0)return null;
        int[] path=new int[begin-end+1];double[] stage=new double[path.length];
        double surface=level;
        for(int k=0;k<path.length;k++){
            path[k]=reverse[begin-k];
            if(k>0)surface=Math.min(surface,h[path[k]]);
            stage[k]=Math.max(0,surface);
        }
        return new Lake(gx,gz,level,base,wet,path,stage);
    }
    static boolean overlap(Lake a,Lake b){
        if(Math.abs(a.x-b.x)>2*R||Math.abs(a.z-b.z)>2*R)return false;
        for(int i=0;i<N;i++)if(a.wet[i]&&b.contains(a.gx(i),a.gz(i)))return true;
        // Do not cut a spill corridor through a competing higher-priority lake.
        for(int i:a.path)if(b.contains(a.gx(i),a.gz(i)))return true;
        for(int i:b.path)if(a.contains(b.gx(i),b.gz(i)))return true;
        return false;
    }
    static final Comparator<Lake> PRIORITY=Comparator.comparingDouble((Lake l)->l.level).reversed()
            .thenComparingInt(l->l.x).thenComparingInt(l->l.z);
    static final class Plan {
        final List<Lake> lakes;
        Plan(int tx,int tz,GeoMorphHydrology31.Plan base){
            int x0=tx*TILE,z0=tz*TILE;
            List<Lake> all=new ArrayList<>(),accepted=new ArrayList<>();
            for(int z=z0-SCAN;z<z0+TILE+SCAN;z++)for(int x=x0-SCAN;x<x0+TILE+SCAN;x++){
                Lake l=candidate(base,x,z);if(l!=null)all.add(l);
            }
            all.sort(PRIORITY);
            // Pairwise rejection against every higher-priority overlapping candidate,
            // even one itself rejected; this avoids recursive seam dependencies.
            for(int i=0;i<all.size();i++){
                Lake l=all.get(i);
                if(l.x<x0-R-1||l.x>x0+TILE+R+1||l.z<z0-R-1||l.z>z0+TILE+R+1)continue;
                boolean conflict=false;
                for(int j=0;j<i;j++)if(overlap(l,all.get(j))){conflict=true;break;}
                if(!conflict)accepted.add(l);
            }
            lakes=List.copyOf(accepted);
        }
    }
    public static final class Engine {
        private final GeoMorphHydrology31.Engine base;
        private final boolean erosion,sediment,regionalSediment,routedSediment;
        private final GeoMorphSingleFlight36<Plan> plans=new GeoMorphSingleFlight36<>(RealScalePerformanceProfile.hydrologyPlanSlots());
        private final ThreadLocal<Recent> recent=ThreadLocal.withInitial(Recent::new);
        private static final class Recent {long key;Plan plan;}
        public Engine(GeoMorphHydrology31.Heights h,GeoMorphHydrology31.Runoff q){this(h,q,false);}
        public Engine(GeoMorphHydrology31.Heights h,GeoMorphHydrology31.Runoff q,boolean erosion){this(h,q,erosion,false);}
        public Engine(GeoMorphHydrology31.Heights h,GeoMorphHydrology31.Runoff q,boolean erosion,boolean sediment){this(h,q,erosion,sediment,false);}
        public Engine(GeoMorphHydrology31.Heights h,GeoMorphHydrology31.Runoff q,boolean erosion,boolean sediment,boolean regionalSediment){this(h,q,erosion,sediment,regionalSediment,false);}
        public Engine(GeoMorphHydrology31.Heights h,GeoMorphHydrology31.Runoff q,boolean erosion,boolean sediment,boolean regionalSediment,boolean routedSediment){base=new GeoMorphHydrology31.Engine(h,q);this.erosion=erosion;this.sediment=sediment;this.regionalSediment=regionalSediment;this.routedSediment=routedSediment;}
        public Engine(GeoMorphHydrology31.Heights h){this(h,(x,z)->GeoMorphHydrology31.UNIT);}
        Plan plan(int tx,int tz){
            long key=((long)tx<<32)|(tz&0xffffffffL);var r=recent.get();
            if(r.plan!=null&&r.key==key)return r.plan;
            Plan p=plans.get(key,()->new Plan(tx,tz,base.plan(tx,tz)));
            r.key=key;r.plan=p;return p;
        }
        Lake lakeAt(int x,int z,double original){
            if(original<=0)return null;
            int gx=Math.floorDiv(x,STEP),gz=Math.floorDiv(z,STEP);
            double fx=Math.floorMod(x,STEP)/(double)STEP,fz=Math.floorMod(z,STEP)/(double)STEP;
            for(Lake l:plan(Math.floorDiv(gx,TILE),Math.floorDiv(gz,TILE)).lakes)
                if(original<l.level&&l.level-original<=MAX_DEPTH&&l.support(gx,gz,fx,fz)>.5)return l;
            return null;
        }
        public GeoMorphHydrology29.Sample sample(int x,int z,double original){
            if(original<=0)return new GeoMorphHydrology29.Sample(original,0,false);
            Lake lake=lakeAt(x,z,original);
            if(lake!=null)return new GeoMorphHydrology29.Sample(original,lake.level,true);
            int gx=Math.floorDiv(x,STEP),gz=Math.floorDiv(z,STEP);
            // Local spill corridor only; downstream V3 network remains unchanged.
            double best=0,bed=0,water=0;
            for(Lake l:plan(Math.floorDiv(gx,TILE),Math.floorDiv(gz,TILE)).lakes){
                if(Math.abs(gx-l.x)>R+1||Math.abs(gz-l.z)>R+1)continue;
                for(int k=1;k<l.path.length;k++){
                    int a=l.path[k-1],b=l.path[k];
                    double ax=l.gx(a)*(double)STEP,az=l.gz(a)*(double)STEP;
                    double vx=(l.gx(b)-l.gx(a))*(double)STEP,vz=(l.gz(b)-l.gz(a))*(double)STEP;
                    double dx=x-ax,dz=z-az,t=Math.max(0,Math.min(1,(dx*vx+dz*vz)/(vx*vx+vz*vz)));
                    double dist=Math.hypot(dx-t*vx,dz-t*vz);
                    double w=1-GeoMorphHydrology31.ease((dist-6)/12);
                    if(w<=best)continue;
                    double stage=GeoMorphHydrology31.mix(l.stage[k-1],l.stage[k],t);
                    // A coarse spill path must not dig an arbitrarily deep subgrid canyon.
                    double target=stage-3+3*GeoMorphHydrology31.ease(dist/6);
                    if(original-target>MAX_DEPTH||stage<=0)continue;
                    best=w;bed=Math.min(original,target);water=dist<6?stage:0;
                }
            }
            if(best<=0)return base.sample(x,z,original,erosion,sediment,regionalSediment,routedSediment);
            var river=base.sample(x,z,original);
            double terrain=Math.min(river.terrain(),GeoMorphHydrology31.mix(original,bed,best));
            if(water>0&&terrain<water)return new GeoMorphHydrology29.Sample(terrain,water,true);
            return new GeoMorphHydrology29.Sample(terrain,river.water(),river.wet()&&terrain<river.water());
        }
        double coastalDeposit(int x,int z,double original){return base.coastalDeposit(x,z,original);}
        public List<int[][]> auditLakes(int x,int z){
            int tx=Math.floorDiv(x,STEP*TILE),tz=Math.floorDiv(z,STEP*TILE);
            List<int[][]> out=new ArrayList<>();
            var terrain=base.plan(tx,tz);
            for(Lake l:plan(tx,tz).lakes){
                List<Integer> nodes=new ArrayList<>();
                for(int i=0;i<N;i++)if(l.wet[i])nodes.add(i);
                nodes.sort(Comparator.comparingDouble(i->raw(terrain,l.gx(i),l.gz(i))));
                List<int[]> points=new ArrayList<>();
                for(int i:nodes){
                    int xx=l.gx(i)*STEP,zz=l.gz(i)*STEP;
                    // Most deeply submerged centers first. Denser interior probes
                    // allow two separate chunks even in compact lakes.
                    points.add(new int[]{xx,zz});
                    for(int[] d:new int[][]{{32,0},{-32,0},{0,32},{0,-32}})
                        points.add(new int[]{xx+d[0],zz+d[1]});
                }
                if(points.size()>=2)out.add(points.toArray(int[][]::new));
            }
            return out;
        }

    }
}
