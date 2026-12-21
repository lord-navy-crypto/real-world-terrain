package org.realscale.neoforge;

/** Procedural process/scale compatibility, not an observed adjacency census. */
final class GeoMorphAdjacency21 {
    private static final int[] GROUP={2,2,2,2,0,1,1,0,1,4,4,0,6,6,12,12,12,12,12,12};
    private static final double[][] SCORE=new double[120][120];
    static {
        var local=GeoMorphProfile.values();
        var regional=GeoMorphExtreme21.Profile.values();
        if(local.length!=100 || regional.length!=20)throw new IllegalStateException("catalog size");
        for(int i=0;i<120;i++)for(int j=i;j<120;j++){
            int a=i<100?local[i].group:GROUP[i-100];
            int b=j<100?local[j].group:GROUP[j-100];
            double wa=i<100?GeoMorphCalibration100V2.wavelength(local[i]):regional[i-100].wavelength;
            double wb=j<100?GeoMorphCalibration100V2.wavelength(local[j]):regional[j-100].wavelength;
            double v=i==j?1:a==12||b==12?(a==b?.7+.3*Math.min(wa,wb)/Math.max(wa,wb):0):
                    .75*GeoMorphTransitionRules.compatibility(a,b)+.25*Math.min(wa,wb)/Math.max(wa,wb);
            SCORE[i][j]=SCORE[j][i]=v;
        }
    }
    private GeoMorphAdjacency21(){}
    static double score(int a,int b){return SCORE[a][b];}
    static double score(GeoMorphExtreme21.Profile a,GeoMorphExtreme21.Profile b){return score(100+a.ordinal(),100+b.ordinal());}
}
