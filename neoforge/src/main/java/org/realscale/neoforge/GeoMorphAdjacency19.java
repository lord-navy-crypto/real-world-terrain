package org.realscale.neoforge;

/** Symmetric procedural process/scale prior. Not a mapped geologic adjacency dataset. */
final class GeoMorphAdjacency19 {
    private static final GeoMorphProfile[] P=GeoMorphProfile.values();
    private static final double[][] MASS=new double[P.length][P.length];
    private static final double[][] REDUCTION=new double[P.length][P.length];
    static {
        for(var a:P)for(var b:P){
            int i=a.ordinal(),j=b.ordinal();
            double wa=GeoMorphCalibration100V2.wavelength(a),wb=GeoMorphCalibration100V2.wavelength(b);
            double scale=Math.min(wa,wb)/Math.max(wa,wb);
            double compatibility=GeoMorphTransitionRules.compatibility(a.group,b.group);
            double mismatch=1-(.75*compatibility+.25*scale);
            MASS[i][j]=a.group==b.group?0:.35+.95*mismatch;
            REDUCTION[i][j]=a.group==b.group?0:Math.min(.28,GeoMorphSmoothTransition.reliefReduction(a.group,b.group)+.08*mismatch);
        }
    }
    private GeoMorphAdjacency19(){}
    static double mass(GeoMorphProfile a,GeoMorphProfile b){return MASS[a.ordinal()][b.ordinal()];}
    static double reduction(GeoMorphProfile a,GeoMorphProfile b){return REDUCTION[a.ordinal()][b.ordinal()];}
    /** Pairwise bridge uses only active vertices, preserving shared edges. */
    static double blend(double[] w,double[] h,GeoMorphMetric.Anchor[] a){
        double sum=0,value=0;
        for(int i=0;i<4;i++)if(w[i]>0){sum+=w[i];value+=w[i]*h[i];}
        for(int i=0;i<4;i++)if(w[i]>0)for(int j=i+1;j<4;j++)if(w[j]>0){
            var p=a[i].profile();var q=a[j].profile();
            double factor=mass(p,q);if(factor==0)continue;
            double d=h[i]-h[j],contrast=Math.sqrt(d*d+64)-8;
            double bridge=.5*(h[i]+h[j])-reduction(p,q)*contrast;
            double m=4*w[i]*w[j]*factor;
            sum+=m;value+=m*bridge;
        }
        return value/sum;
    }
}
