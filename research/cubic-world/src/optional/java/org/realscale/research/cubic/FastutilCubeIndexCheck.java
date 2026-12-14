package org.realscale.research.cubic;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Objects;
import java.util.Random;

public final class FastutilCubeIndexCheck {
    private static void check(boolean b){if(!b)throw new AssertionError("primitive index parity");}
    public static void main(String[] args) {
        String dim="minecraft:overworld";
        var actual=new FastutilCubeIndex<Integer>(dim);
        var expected=new HashMap<CubeKey,Integer>();
        var keys=new ArrayList<CubeKey>();
        var rng=new Random(42);
        for(int i=0;i<100_000;i++) {
            CubeKey k=new CubeKey(dim,rng.nextInt(-1_875_000,1_875_001),rng.nextInt(-127,127),rng.nextInt(-1_875_000,1_875_001));
            keys.add(k);check(Objects.equals(actual.put(k,i),expected.put(k,i)));
        }
        for(CubeKey k:keys)check(Objects.equals(actual.get(k),expected.get(k)));
        var out=new CubeKey(dim,CubeKey.MAX_CUBE,0,CubeKey.MIN_CUBE);
        check(actual.put(out,-1)==null);check(actual.fallbackSize()==1);check(actual.get(out)==-1);
        for(int i=0;i<keys.size();i+=2){
            CubeKey k=keys.get(i);check(Objects.equals(actual.remove(k),expected.remove(k)));
        }
        check(actual.remove(out)==-1);check(actual.fallbackSize()==0);check(actual.size()==expected.size());
        try{actual.put(new CubeKey("minecraft:the_nether",0,0,0),1);throw new AssertionError("cross-dimension key accepted");}
        catch(IllegalArgumentException expectedFailure){}
        System.out.println("FASTUTIL_OPTIONAL_INDEX_PASS: 100000 keys, lookup/removal parity, full-coordinate fallback, dimension isolation");
    }
}
