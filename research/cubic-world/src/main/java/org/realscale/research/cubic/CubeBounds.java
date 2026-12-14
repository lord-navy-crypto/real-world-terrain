package org.realscale.research.cubic;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** The current experiment is finite; dimensions may be registered separately. */
public record CubeBounds(String dimension, int minBlockY, int maxBlockYExclusive) {
    private static final int[][] FACES={{-1,0,0},{1,0,0},{0,-1,0},{0,1,0},{0,0,-1},{0,0,1}};
    public static final CubeBounds EXTENDED = new CubeBounds("minecraft:overworld",-2032,2032);
    public static final CubeBounds NATURAL = new CubeBounds("minecraft:overworld",-64,2032);

    public CubeBounds {
        Objects.requireNonNull(dimension);
        new CubeKey(dimension,0,0,0);
        if(minBlockY>=maxBlockYExclusive || minBlockY%16!=0 || maxBlockYExclusive%16!=0)
            throw new IllegalArgumentException("height must be nonempty and aligned");
    }
    public int minCubeY(){return Math.floorDiv(minBlockY,16);}
    public int maxCubeY(){return Math.floorDiv(maxBlockYExclusive-1,16);}
    public long verticalCubeCount(){return (long)maxCubeY()-minCubeY()+1;}
    public boolean contains(CubeKey key){
        return dimension.equals(key.dimension()) && key.y()>=minCubeY() && key.y()<=maxCubeY();
    }
    public List<CubeKey> neighbors(CubeKey key) {
        if(!contains(key))throw new IllegalArgumentException("outside dimension");
        var out=new ArrayList<CubeKey>(6);
        for(int[] d:FACES) {
            long x=(long)key.x()+d[0],y=(long)key.y()+d[1],z=(long)key.z()+d[2];
            if(CubeKey.valid(x)&&CubeKey.valid(y)&&CubeKey.valid(z)) {
                CubeKey n=new CubeKey(dimension,(int)x,(int)y,(int)z);
                if(contains(n))out.add(n);
            }
        }
        return List.copyOf(out);
    }
}
