package org.realscale.neoforge;

/** Bounded exact lattice-corner cache, never caches interpolated heights.
 * Keys include seed, full signed cell coordinates and hash domain.
 * A collision only recomputes four deterministic values. */
final class GeoMorphLatticeMemo22 {
    private final int mask;
    private final long[] seeds,xs,zs;
    private final byte[] domains;
    private final double[] corners;
    GeoMorphLatticeMemo22(){this(RealScalePerformanceProfile.cacheSlots("geomorph_noise_lattice",128));}
    GeoMorphLatticeMemo22(int slots){
        if(slots<16||slots>128||(slots&(slots-1))!=0)throw new IllegalArgumentException("invalid lattice cache size");
        mask=slots-1;seeds=new long[slots];xs=new long[slots];zs=new long[slots];
        domains=new byte[slots];corners=new double[slots*4];
    }
    private static final ThreadLocal<GeoMorphLatticeMemo22> LOCAL=ThreadLocal.withInitial(GeoMorphLatticeMemo22::new);
    static GeoMorphLatticeMemo22 local(){return LOCAL.get();}
    double sample(long seed,double x,double z,boolean regional){
        long i=(long)Math.floor(x),j=(long)Math.floor(z);
        double u=x-i,v=z-j;
        if(regional){u=GeoMorphExtreme21.ease(u);v=GeoMorphExtreme21.ease(v);}
        else{u=fade(u);v=fade(v);}
        int h=(int)seed^(int)(seed>>>32)^(int)i*0x9e3779b9^Integer.rotateLeft((int)j*0x85ebca6b,13);
        byte domain=(byte)(regional?2:1);
        int slot=(h^(h>>>16)^(domain*0x9e3779b9))&mask,p=slot*4;
        if(domains[slot]!=domain||seeds[slot]!=seed||xs[slot]!=i||zs[slot]!=j){
            long zMultiplier=regional?0xd1b54a32d192ed03L:0xc2b2ae3d27d4eb4fL;
            long hx0=GeoMorphMetric.mix(i*0x9e3779b97f4a7c15L),hx1=GeoMorphMetric.mix((i+1)*0x9e3779b97f4a7c15L);
            long hz0=GeoMorphMetric.mix(j*zMultiplier),hz1=GeoMorphMetric.mix((j+1)*zMultiplier);
            corners[p]=value(seed^hx0^hz0);corners[p+1]=value(seed^hx1^hz0);
            corners[p+2]=value(seed^hx0^hz1);corners[p+3]=value(seed^hx1^hz1);
            domains[slot]=domain;seeds[slot]=seed;xs[slot]=i;zs[slot]=j;
        }
        double a=corners[p],b=corners[p+1],c=corners[p+2],d=corners[p+3];
        double low=a+(b-a)*u,high=c+(d-c)*u;
        // Preserve the two historical interpolation expressions exactly.
        return regional?low+(high-low)*v:low*(1-v)+high*v;
    }
    private static double fade(double t){return t*t*t*(t*(t*6.0-15.0)+10.0);}
    private static double value(long hash){return 2*GeoMorphMetric.unit(GeoMorphMetric.mix(hash))-1;}
}
