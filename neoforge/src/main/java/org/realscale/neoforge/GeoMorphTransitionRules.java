package org.realscale.neoforge;

/** Process-compatibility weights for blending neighboring regional landforms.
 * This is a procedural transition prior, not a claim about measured lithology. */
public final class GeoMorphTransitionRules {
    private static final int GROUPS=12;
    private static final double[][] COMPATIBILITY=new double[GROUPS][GROUPS];
    static {
        for(int i=0;i<GROUPS;i++)for(int j=0;j<GROUPS;j++)
            COMPATIBILITY[i][j]=i==j?1.0:0.16;
        connect(0,1,.94); connect(0,2,.88); connect(0,4,.92); connect(0,6,.72); connect(0,7,.62);
        connect(1,2,.82); connect(1,3,.66); connect(1,6,.76); connect(1,9,.74);
        connect(2,3,.96); connect(2,4,.68); connect(2,7,.86); connect(2,11,.55);
        connect(3,7,.72); connect(3,10,.96); connect(3,11,.94);
        connect(4,5,.97); connect(4,11,.62); connect(5,10,.70); connect(5,11,.90);
        connect(6,9,.68); connect(7,0,.62);
        connect(8,9,.97); connect(8,10,.78); connect(8,3,.45);
        connect(9,10,.86); connect(10,11,.94);
    }
    private GeoMorphTransitionRules(){}
    private static void connect(int a,int b,double value){
        COMPATIBILITY[a][b]=value;COMPATIBILITY[b][a]=value;
    }
    public static double compatibility(int a,int b){
        if(a<0||a>=GROUPS||b<0||b>=GROUPS)throw new IllegalArgumentException("unknown geomorph group");
        return COMPATIBILITY[a][b];
    }
    /** Weighted compatibility of one vertex against the other active vertices.
     * Zero-weight vertices are ignored, preserving shared-edge continuity. */
    static double support(int group,int otherA,double weightA,int otherB,double weightB){
        double total=weightA+weightB;
        if(total<=0)return 1.0;
        double score=0;
        if(weightA>0)score+=weightA*COMPATIBILITY[group][otherA];
        if(weightB>0)score+=weightB*COMPATIBILITY[group][otherB];
        return score/total;
    }
}
