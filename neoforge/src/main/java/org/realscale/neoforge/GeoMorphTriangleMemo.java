package org.realscale.neoforge;

/** Thread-confined exact memo for the three regional anchors of a 4096m
 * interpolation triangle. It avoids three anchor-cache probes for every
 * height sample inside the same triangle. Collisions only replace a plan.
 */
final class GeoMorphTriangleMemo {
    record Plan(GeoMorphMetric.Anchor a,GeoMorphMetric.Anchor b,GeoMorphMetric.Anchor c) {}
    private final int mask;
    private final int[] xs,zs;
    private final boolean[] upper;
    private final Plan[] plans;
    GeoMorphTriangleMemo(){this(16);}
    GeoMorphTriangleMemo(int capacity){
        if(capacity<1||(capacity&(capacity-1))!=0)
            throw new IllegalArgumentException("triangle memo capacity must be a power of two");
        mask=capacity-1;xs=new int[capacity];zs=new int[capacity];
        upper=new boolean[capacity];plans=new Plan[capacity];
    }
    private int slot(int x,int z,boolean upperHalf){
        int h=x*0x9e3779b9^Integer.rotateLeft(z*0x85ebca6b,13)
                ^(upperHalf?0xc2b2ae35:0x27d4eb2f);
        h^=h>>>16;
        return h&mask;
    }
    Plan get(int x,int z,boolean upperHalf){
        int i=slot(x,z,upperHalf);
        return plans[i]!=null&&xs[i]==x&&zs[i]==z&&upper[i]==upperHalf
                ?plans[i]:null;
    }
    void put(int x,int z,boolean upperHalf,Plan plan){
        if(plan==null)throw new NullPointerException("plan");
        int i=slot(x,z,upperHalf);xs[i]=x;zs[i]=z;upper[i]=upperHalf;plans[i]=plan;
    }
    int capacity(){return plans.length;}
}
