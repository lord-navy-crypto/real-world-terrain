package org.realscale.neoforge;

/** A conservative per-horizontal-cell proof for the linear preview router.
 * Every column is sampled, not just the four corners. No cave density or
 * structure contribution is permitted by the caller. A two-meter margin
 * excludes exact crossings and floating-point rounding at the surface.
 */
public final class GeoMorphSolidCells {
    private final int width, cells, minY, verticalStep;
    private final double[] floors;
    private final int[] solidThroughCellY;
    private boolean prepared;
    private boolean valid=true;
    public GeoMorphSolidCells(int width,int minY,int verticalStep){
        if(width<=0||16%width!=0||verticalStep<=0||verticalStep>16)
            throw new IllegalArgumentException("invalid noise cell shape");
        this.width=width;this.cells=16/width;this.minY=minY;this.verticalStep=verticalStep;
        floors=new double[cells*cells];java.util.Arrays.fill(floors,Double.POSITIVE_INFINITY);
        solidThroughCellY=new int[cells*cells];java.util.Arrays.fill(solidThroughCellY,-1);
    }
    private final boolean[] seen=new boolean[256];
    private int observed;
    public void observe(int localX,int localZ,double height){
        prepared=false;
        if(localX<0||localX>=16||localZ<0||localZ>=16||!Double.isFinite(height)){valid=false;return;}
        int index=localZ*16+localX;
        if(!seen[index]){seen[index]=true;observed++;}
        int cell=(localZ/width)*cells+localX/width;
        floors[cell]=Math.min(floors[cell],height);
    }
    private void prepareCutoffs(){
        // The sentinel is one cell above the dimension's highest possible cell,
        // and therefore cannot be solid. Binary search uses the original exact
        // long-to-double comparison, avoiding a rounded inverse formula.
        int high=Math.max(1,Math.floorDiv(GeoMorphMetric.MAX_Y-minY,verticalStep)+1);
        for(int i=0;i<floors.length;i++){
            int low=-1,upper=high;
            while(low+1<upper){
                int mid=low+(upper-low)/2;
                double top=minY+(mid+1L)*verticalStep-1;
                if(top<=floors[i]-2.0)low=mid;
                else upper=mid;
            }
            solidThroughCellY[i]=low;
        }
        prepared=true;
    }
    public boolean solid(int cellX,int cellY,int cellZ){
        if(!valid||cellX<0||cellZ<0||cellX>=cells||cellZ>=cells||cellY<0)return false;
        if(!prepared){
            if(observed!=256)return false;
            prepareCutoffs();
        }
        return cellY<=solidThroughCellY[cellZ*cells+cellX];
    }
}
