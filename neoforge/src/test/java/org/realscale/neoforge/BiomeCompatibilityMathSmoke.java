package org.realscale.neoforge;

public final class BiomeCompatibilityMathSmoke {
    private static void test(boolean condition,String label){if(!condition)throw new AssertionError(label);}
    public static void main(String[] args){
        int[] count=new int[3];
        for(int i=0;i<100;i++)count[BiomeCompatibilityMath.tier(i,65,5,true,true).ordinal()]++;
        test(count[0]==65&&count[1]==30&&count[2]==5,"65/30/5");
        for(int i=0;i<95;i++)test(BiomeCompatibilityMath.tier(i,65,5,false,true)==BiomeCompatibilityMath.Tier.VANILLA,"missing mods");
        for(int i=65;i<100;i++)test(BiomeCompatibilityMath.tier(i,65,5,true,false)==BiomeCompatibilityMath.Tier.VANILLA,"missing own");
        for(int i=0;i<100;i++)test(BiomeCompatibilityMath.tier(i,65,5,false,false)==BiomeCompatibilityMath.Tier.VANILLA,"no candidates");
        long p=BiomeCompatibilityMath.patch(-21,7,128,123);
        test(p==BiomeCompatibilityMath.patch(-21,7,128,123),"seeded deterministic");
        int same=0;
        for(int i=-30;i<30;i++)if(p==BiomeCompatibilityMath.patch(i,7,128,123))same++;
        test(same>8,"regional coherence");
        test(BiomeCompatibilityMath.patch(-21,7,128,456)!=p,"different world seed");
        test(BiomeCompatibilityMath.cavePatch(p,-450,-1905)==BiomeCompatibilityMath.cavePatch(p,42,63),"sea-relative cave patch");
        test(BiomeCompatibilityMath.cavePatch(p,42,63)!=BiomeCompatibilityMath.cavePatch(p,106,63),"cave vertical strata");
        System.out.println("BiomeCompatibilityMath weighting, fallback and regional checks passed");
    }
}
