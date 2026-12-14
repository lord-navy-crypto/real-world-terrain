package org.realscale.neoforge;

public final class BiomeCompatibilityMathSmoke {
    private static void test(boolean condition,String label){if(!condition)throw new AssertionError(label);}
    public static void main(String[] args){
        test(BiomeCompatibilityMath.validWeights(40,30),"new weights valid");
        test(BiomeCompatibilityMath.validWeights(65,5),"legacy weights valid");
        test(BiomeCompatibilityMath.validWeights(100,0)&&BiomeCompatibilityMath.validWeights(0,100),"boundary weights valid");
        test(!BiomeCompatibilityMath.validWeights(80,30)&&!BiomeCompatibilityMath.validWeights(-1,30)
            &&!BiomeCompatibilityMath.validWeights(0,101),"invalid weights rejected");
        int[][] expected={{40,30,30},{0,70,30},{40,60,0},{0,100,0}};
        boolean[][] available={{true,true},{false,true},{true,false},{false,false}};
        for(int group=0;group<available.length;group++){
            int[] count=new int[3];
            for(int i=0;i<100;i++)count[BiomeCompatibilityMath.tier(i,40,30,available[group][0],available[group][1]).ordinal()]++;
            test(java.util.Arrays.equals(count,expected[group]),"exact weights and missing candidate fallback "+group);
        }
        int[] legacy=new int[3];
        for(int i=0;i<100;i++)legacy[BiomeCompatibilityMath.tier(i,65,5,true,true).ordinal()]++;
        test(legacy[0]==65&&legacy[1]==30&&legacy[2]==5,"legacy source compatibility");
        long p=BiomeCompatibilityMath.patch(-21,7,128,123);
        test(p==BiomeCompatibilityMath.patch(-21,7,128,123),"seeded deterministic");
        int same=0;
        for(int i=-30;i<30;i++)if(p==BiomeCompatibilityMath.patch(i,7,128,123))same++;
        test(same>8,"regional coherence");
        test(BiomeCompatibilityMath.patch(-21,7,128,456)!=p,"different world seed");
        test(BiomeCompatibilityMath.cavePatch(p,-450,-1905)==BiomeCompatibilityMath.cavePatch(p,42,63),"sea-relative cave patch");
        test(BiomeCompatibilityMath.cavePatch(p,42,63)!=BiomeCompatibilityMath.cavePatch(p,106,63),"cave vertical strata");
        int external=0,own=0,total=0;
        for(int x=-50;x<50;x++)for(int z=-50;z<50;z++){
            long hash=BiomeCompatibilityMath.patch(x*128+64,z*128+64,128,123);
            var tier=BiomeCompatibilityMath.tier(BiomeCompatibilityMath.index(hash,100),40,30,true,true);
            if(tier==BiomeCompatibilityMath.Tier.EXTERNAL)external++;
            if(tier==BiomeCompatibilityMath.Tier.REALSCALE)own++;
            total++;
        }
        test(external>total*0.37&&external<total*0.43,"weighted region distribution");
        test(own>total*0.27&&own<total*0.33,"own region distribution");
        int vanilla=total-external-own;
        test(vanilla>total*0.27&&vanilla<total*0.33,"vanilla region distribution");
        System.out.println("BiomeCompatibilityMath weighting, fallback and regional checks passed: external="+external+", vanilla="+vanilla+", own="+own+", patches="+total);
    }
}
