package org.realscale.neoforge;

/** Versioned, bounded four-corner transition surface. The quintic partition
 * has zero first and second weight derivatives at cell boundaries. This
 * removes triangle diagonals without smoothing away intentional cliffs in
 * an individual landform. Intermediates are procedural, not fitted geology. */
final class GeoMorphSmoothTransition {
    static final int MAX_ACTIVE=4;
    private GeoMorphSmoothTransition(){}
    private static final double[][] REDUCTION=new double[12][12], MASS_FACTOR=new double[12][12];
    static {
        for(int a=0;a<12;a++)for(int b=0;b<12;b++){
            REDUCTION[a][b]=reliefReduction(a,b);
            MASS_FACTOR[a][b]=.35+.65*(1-GeoMorphTransitionRules.compatibility(a,b));
        }
    }
    static double ease(double t){
        if(t<=0)return 0;
        if(t>=1)return 1;
        return t*t*t*(t*(t*6-15)+10);
    }
    // Sea and land share a slope of 118m per unit of continentalness at zero.
    // Rejoin the original 110m land curve smoothly by continentalness .12.
    static double coastalRise(double c){
        return c*(110+8*(1-ease(c/.12)));
    }
    static void weights(double u,double v,double[] w){
        double a=ease(u),b=ease(v);
        w[0]=(1-a)*(1-b);w[1]=a*(1-b);w[2]=(1-a)*b;w[3]=a*b;
    }
    /** Pair-specific relief reduction for intermediate terrain: gentle
     * foothills, outwash, floodplain/delta, dune pediment and wetland margins.
     * Values are dimensionless and keep each pair surface inside its envelope. */
    static double reliefReduction(int a,int b){
        if(a==b)return 0;
        int lo=Math.min(a,b),hi=Math.max(a,b);
        if(lo==0 && (hi==1||hi==2||hi==3||hi==4))return .20;
        if((lo==2||lo==3) && (hi==10||hi==11))return .24;
        if((lo==4||lo==5) && (hi==10||hi==11))return .23;
        if(lo==4&&hi==5)return .18;
        if(lo==8&&hi==9)return .17;
        if(lo==10&&hi==11)return .22;
        return .10+.10*(1-GeoMorphTransitionRules.compatibility(a,b));
    }
    /** Positive normalized weights create a convex combination of the
     * original models and actual pair-intermediate heights. No overshoot.
     * A zero-weight corner never influences its neighboring cell. */
    static double blend(double[] w,double[] h,int[] g){
        double mass=0,value=0;
        for(int i=0;i<4;i++)if(w[i]>0){mass+=w[i];value+=w[i]*h[i];}
        if(g[0]==g[1]&&g[0]==g[2]&&g[0]==g[3])return value/mass;
        for(int i=0;i<4;i++)if(w[i]>0)for(int j=i+1;j<4;j++)if(w[j]>0&&g[i]!=g[j]){
            double contrast=h[i]-h[j];
            double gentleContrast=Math.sqrt(contrast*contrast+64)-8;
            double bridge=.5*(h[i]+h[j])-REDUCTION[g[i]][g[j]]*gentleContrast;
            // Most active near an equal-weight boundary. Incompatible pairs
            // receive a wider/stronger transition, not winner-take-all selection.
            double m=4*w[i]*w[j]*MASS_FACTOR[g[i]][g[j]];
            mass+=m;value+=m*bridge;
        }
        return value/mass;
    }
    /** Thread-confined reusable arrays and lazy exact cell anchors; any
     * cache miss changes cost only, never the calculated height. */
    static final class Cell {
        private final double[] w=new double[4],h=new double[4];
        private final int[] g=new int[4];
        private final GeoMorphMetric.Anchor[] a=new GeoMorphMetric.Anchor[4];
        private int ix,iz;
        private boolean initialized;
        double sample(GeoMorphMetric.Engine engine,int ax,int az,double u,double v,int x,int z){
            return sample(engine,ax,az,u,v,x,z,false);
        }
        double sample(GeoMorphMetric.Engine engine,int ax,int az,double u,double v,int x,int z,boolean adaptive){
            if(!initialized||ix!=ax||iz!=az){
                initialized=true;ix=ax;iz=az;java.util.Arrays.fill(a,null);
            }
            weights(u,v,w);
            for(int i=0;i<4;i++)if(w[i]>0){
                if(a[i]==null)a[i]=engine.anchor(ax+(i&1),az+(i>>>1));
                h[i]=GeoMorphMetric.shape(a[i],x,z);g[i]=a[i].profile().group;
            }
            return adaptive?GeoMorphAdjacency19.blend(w,h,a):blend(w,h,g);
        }
    }
}
