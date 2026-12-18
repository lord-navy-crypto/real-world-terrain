package org.realscale.neoforge;

/** Thread-confined exact memo for the three regional anchors of a 4096m
 * interpolation triangle. It avoids three anchor-cache probes for every
 * height sample inside the same triangle. Collisions only replace a plan.
 */
final class GeoMorphTriangleMemo {
    /** Lazy vertices avoid constructing a zero-weight neighbor at a triangle edge.
     * The containing memo is ThreadLocal, so these mutable references are confined. */
    static final class Plan {
        private final int ax,az,bx,bz,cx,cz;
        private GeoMorphMetric.Anchor a,b,c;
        Plan(int ax,int az,int bx,int bz,int cx,int cz){
            this.ax=ax;this.az=az;this.bx=bx;this.bz=bz;this.cx=cx;this.cz=cz;
        }
        GeoMorphMetric.Anchor a(GeoMorphMetric.Engine engine){
            if(a==null)a=engine.anchor(ax,az);return a;
        }
        GeoMorphMetric.Anchor b(GeoMorphMetric.Engine engine){
            if(b==null)b=engine.anchor(bx,bz);return b;
        }
        GeoMorphMetric.Anchor c(GeoMorphMetric.Engine engine){
            if(c==null)c=engine.anchor(cx,cz);return c;
        }
    }
    private final int bucketMask;
    private final int[] xs,zs;
    private final boolean[] upper;
    private final Plan[] plans;
    GeoMorphTriangleMemo(){this(16);}
    GeoMorphTriangleMemo(int capacity){
        if(capacity<2||(capacity&(capacity-1))!=0)
            throw new IllegalArgumentException("triangle memo capacity must be a power of two");
        bucketMask=(capacity>>>1)-1;xs=new int[capacity];zs=new int[capacity];
        upper=new boolean[capacity];plans=new Plan[capacity];
    }
    private int slot(int x,int z,boolean upperHalf){
        int h=x*0x9e3779b9^Integer.rotateLeft(z*0x85ebca6b,13)
                ^(upperHalf?0xc2b2ae35:0x27d4eb2f);
        h^=h>>>16;
        // Reserve one bank per half so the two triangles in one square can
        // never evict each other. Collisions remain confined to one bank.
        return ((h&bucketMask)<<1)|(upperHalf?1:0);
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
