package org.realscale.neoforge;

/** Bounded, thread-confined cache of exact jittered cellular feature sites.
 * Adjacent 4m terrain samples commonly query the same 3x3 neighborhood.
 * Collisions only recompute a site; the original hash and floating-point
 * construction are preserved byte-for-byte on cache misses.
 */
final class GeoMorphCellularSiteMemo {
    private final int mask;
    private final long[] seeds,cellXs,cellZs;
    private final double[] siteXs,siteZs;
    private final boolean[] occupied;
    private double siteX,siteZ;

    GeoMorphCellularSiteMemo(){
        this(RealScalePerformanceProfile.cacheSlots("geomorph_cellular_sites",128));
    }
    GeoMorphCellularSiteMemo(int capacity){
        if(capacity<16||(capacity&(capacity-1))!=0)
            throw new IllegalArgumentException("cellular-site capacity must be a power of two >= 16");
        mask=capacity-1;
        seeds=new long[capacity];cellXs=new long[capacity];cellZs=new long[capacity];
        siteXs=new double[capacity];siteZs=new double[capacity];occupied=new boolean[capacity];
    }
    /** Loads the site into reusable result fields; returns true on exact-key hit. */
    boolean load(long seed,long cellX,long cellZ){
        int h=(int)seed^(int)(seed>>>32)
                ^(int)cellX*0x9e3779b9
                ^Integer.rotateLeft((int)cellZ*0x85ebca6b,13);
        h^=h>>>16;
        int slot=h&mask;
        if(occupied[slot]&&seeds[slot]==seed
                &&cellXs[slot]==cellX&&cellZs[slot]==cellZ){
            siteX=siteXs[slot];siteZ=siteZs[slot];
            return true;
        }
        long mixed=GeoMorphMetric.mix(seed
                ^GeoMorphMetric.mix(cellX*0x9e3779b97f4a7c15L)
                ^GeoMorphMetric.mix(cellZ*0xc2b2ae3d27d4eb4fL));
        double sx=cellX+.2+.6*GeoMorphMetric.unit(mixed);
        double sz=cellZ+.2+.6*GeoMorphMetric.unit(GeoMorphMetric.mix(mixed+1));
        occupied[slot]=true;seeds[slot]=seed;cellXs[slot]=cellX;cellZs[slot]=cellZ;
        siteXs[slot]=sx;siteZs[slot]=sz;siteX=sx;siteZ=sz;
        return false;
    }
    double siteX(){return siteX;}
    double siteZ(){return siteZ;}
    int capacity(){return siteXs.length;}
}
