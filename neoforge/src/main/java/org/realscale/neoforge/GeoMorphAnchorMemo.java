package org.realscale.neoforge;

/** Tiny exact direct-mapped cache for anchors repeatedly touched by one
 * worldgen worker. Collisions only miss; they never approximate a key/value.
 * Instances are thread-confined by GeoMorphMetric.Engine's ThreadLocal.
 */
final class GeoMorphAnchorMemo {
    private static final int DEFAULT_CAPACITY=16;
    private final int mask;
    private final long[] keys;
    private final GeoMorphMetric.Anchor[] values;
    GeoMorphAnchorMemo(){this(DEFAULT_CAPACITY);}
    GeoMorphAnchorMemo(int capacity){
        if(capacity<1||(capacity&(capacity-1))!=0)
            throw new IllegalArgumentException("anchor memo capacity must be a power of two");
        mask=capacity-1;keys=new long[capacity];values=new GeoMorphMetric.Anchor[capacity];
    }
    private static long key(int x,int z){return ((long)x<<32)|(z&0xffffffffL);}
    private int slot(long key){
        long h=key;
        h^=h>>>33;h*=0xff51afd7ed558ccdL;
        h^=h>>>33;h*=0xc4ceb9fe1a85ec53L;
        h^=h>>>33;
        return (int)h&mask;
    }
    GeoMorphMetric.Anchor get(int x,int z){
        long k=key(x,z);int i=slot(k);
        return values[i]!=null&&keys[i]==k?values[i]:null;
    }
    void put(int x,int z,GeoMorphMetric.Anchor value){
        if(value==null)throw new NullPointerException("anchor");
        long k=key(x,z);int i=slot(k);keys[i]=k;values[i]=value;
    }
    int capacity(){return values.length;}
}
