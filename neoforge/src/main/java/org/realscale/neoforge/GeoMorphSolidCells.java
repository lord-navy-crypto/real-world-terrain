package org.realscale.neoforge;

/** A conservative per-horizontal-cell proof for the linear preview router.
 * Every column is sampled, not just the four corners. No cave density or
 * structure contribution is permitted by the caller. A two-meter margin
 * excludes exact crossings and floating-point rounding at the surface.
 */
public final class GeoMorphSolidCells {
    private final int width, cells, minY, verticalStep;
    private final double[] floors;
    private boolean valid=true;
    public GeoMorphSolidCells(int width,int minY,int verticalStep){
        if(width<=0||16%width!=0||verticalStep<=0||verticalStep>16)
            throw new IllegalArgumentException("invalid noise cell shape");
        this.width=width;this.cells=16/width;this.minY=minY;this.verticalStep=verticalStep;
        floors=new double[cells*cells];java.util.Arrays.fill(floors,Double.POSITIVE_INFINITY);
    }
    private final boolean[] seen=new boolean[256];
    private int observed;
    public void observe(int localX,int localZ,double height){
        if(localX<0||localX>=16||localZ<0||localZ>=16||!Double.isFinite(height)){valid=false;return;}
        int index=localZ*16+localX;
        if(!seen[index]){seen[index]=true;observed++;}
        int cell=(localZ/width)*cells+localX/width;
        floors[cell]=Math.min(floors[cell],height);
    }
    public boolean solid(int cellX,int cellY,int cellZ){
        if(!valid||observed!=256||cellX<0||cellZ<0||cellX>=cells||cellZ>=cells||cellY<0)return false;
        double top=minY+(long)(cellY+1)*verticalStep-1;
        return top<=floors[cellZ*cells+cellX]-2.0;
    }
}
