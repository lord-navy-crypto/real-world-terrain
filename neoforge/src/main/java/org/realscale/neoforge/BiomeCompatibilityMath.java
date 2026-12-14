package org.realscale.neoforge;

/** Pure deterministic regional weighting; no chunk loads, mutable random or mod classes. */
public final class BiomeCompatibilityMath {
    public enum Tier { EXTERNAL, VANILLA, REALSCALE }
    private BiomeCompatibilityMath() {}
    public static boolean validWeights(int externalPercent,int ownPercent) {
        return externalPercent>=0 && externalPercent<=100 && ownPercent>=0
            && ownPercent<=100 && externalPercent+ownPercent<=100;
    }
    public static Tier tier(int roll,int externalPercent,int ownPercent,boolean external,boolean own) {
        if(roll<externalPercent && external)return Tier.EXTERNAL;
        if(roll>=100-ownPercent && own)return Tier.REALSCALE;
        return Tier.VANILLA;
    }
    static long mix(long v) {
        v=(v^(v>>>30))*0xbf58476d1ce4e5b9L;
        v=(v^(v>>>27))*0x94d049bb133111ebL;
        return v^(v>>>31);
    }
    static int index(long v,int size){return (int)Long.remainderUnsigned(v,size);}
    /** Jittered Voronoi patches: irregular coherent regions, not per-quart white noise. */
    public static long patch(int x,int z,int size,long seed) {
        int gx=Math.floorDiv(x,size),gz=Math.floorDiv(z,size);
        long nearest=0,best=Long.MAX_VALUE;
        for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++) {
            int cx=gx+dx,cz=gz+dz;
            long hash=mix(seed^((long)cx*0x9e3779b97f4a7c15L)^((long)cz*0xd1b54a32d192ed03L));
            long px=(long)cx*size+size/4+index(hash,size/2);
            long pz=(long)cz*size+size/4+index(mix(hash),size/2);
            long ax=x-px,az=z-pz,d=ax*ax+az*az;
            if(d<best){best=d;nearest=hash;}
        }
        return nearest;
    }
    static long cavePatch(long horizontal,int quartY,int seaLevel) {
        // Surface patches stay column-coherent; caves get independent thick strata.
        return mix(horizontal^((long)Math.floorDiv(quartY*4-seaLevel,256)*0x94d049bb133111ebL));
    }
}
