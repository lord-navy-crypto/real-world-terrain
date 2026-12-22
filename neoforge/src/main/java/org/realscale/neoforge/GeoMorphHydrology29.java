package org.realscale.neoforge;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Version 1 regional drainage graph over the uncarved, mapped elevation.
 * Global lattice nodes choose the steepest strictly downhill D8 edge. Finite
 * upstream paths make accumulation independent of generation order and tile
 * boundaries. Not a global depression-filled or climate-calibrated watershed.
 * Coordinates and elevations are sea-relative blocks, not physical Y.
 */
public final class GeoMorphHydrology29 {
    public static final int STEP=128, TILE=16, HORIZON=16;
    private static final int HALO=HORIZON+4, SIDE=TILE+2*HALO;
    private static final double SQRT2=Math.sqrt(2);
    @FunctionalInterface public interface Heights { double at(int x,int z); }
    public record Sample(double terrain,double water,boolean wet) {
        public long band(int sea) {
            if(!wet || water<=0)return 0;
            int top=sea+(int)Math.ceil(water)-1;
            int bottom=Math.max(sea+1,sea+(int)Math.floor(terrain)-2);
            return top<bottom?0:((long)bottom<<32)|(top&0xffffffffL);
        }
    }
    static double ease(double x){x=Math.max(0,Math.min(1,x));return x*x*x*(x*(x*6-15)+10);}
    static double mix(double a,double b,double t){return a+(b-a)*t;}
    static double riverLevel(double h){return Math.max(0,h-2);}
    static double width(int n){return Math.min(20,4+1.55*Math.sqrt(Math.max(1,n)));}
    static double depth(int n){return Math.min(9,3+.75*Math.sqrt(Math.max(1,n)));}
    static int index(int x,int z){return z*SIDE+x;}
    static final class Plan {
        final int originX,originZ;
        final double[] height=new double[SIDE*SIDE];
        final int[] next=new int[height.length],count=new int[height.length];
        Plan(int tx,int tz,Heights source){
            originX=tx*TILE-HALO;originZ=tz*TILE-HALO;
            java.util.Arrays.fill(next,-1);
            for(int z=0;z<SIDE;z++)for(int x=0;x<SIDE;x++){
                double h=source.at((originX+x)*STEP,(originZ+z)*STEP);
                if(!Double.isFinite(h))throw new IllegalStateException("non-finite hydrology DEM");
                height[index(x,z)]=h;
            }
            for(int z=1;z<SIDE-1;z++)for(int x=1;x<SIDE-1;x++){
                int i=index(x,z);if(height[i]<=0)continue;
                double best=0;
                for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++){
                    if(dx==0&&dz==0)continue;
                    int j=index(x+dx,z+dz);
                    double slope=(height[i]-height[j])/((dx!=0&&dz!=0)?SQRT2:1);
                    if(slope>best){best=slope;next[i]=j;}
                }
            }
            // One unit of potential runoff per terrestrial lattice node.
            // Count exact contributions within HORIZON edges, including self.
            for(int i=0;i<height.length;i++){
                if(height[i]<=0)continue;
                int j=i;
                for(int k=0;k<=HORIZON&&j>=0;k++){count[j]++;j=next[j];}
            }
        }
        int node(int gx,int gz){return index(gx-originX,gz-originZ);}
        int gx(int i){return originX+i%SIDE;}
        int gz(int i){return originZ+i/SIDE;}
    }
    public static final class Engine {
        private final Heights source;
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
                Plan fresh=new Plan(tx,tz,source);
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
        public Sample sample(int x,int z,double original){
            // Existing ocean profile is authoritative offshore.
            if(original<=0)return new Sample(original,0,false);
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
            if(terrainWeight==0)return new Sample(original,0,false);
            double terrain=(terrainWeighted+background*original)/(terrainWeight+background);
            double level=waterWeight>0?waterWeighted/waterWeight:0;
            terrain=Math.max(-9,terrain);
            return new Sample(terrain,level,waterWeight>0&&terrain<level&&level>0);
        }
    }
}
