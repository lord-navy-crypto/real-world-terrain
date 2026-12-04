package org.realscale.neoforge;

/** Reusable thread-confined state: no per-voxel boxing, no per-cell
 * global atomic counter, and no retained chunk/world reference. */
public final class GeoMorphFillWork {
    private GeoMorphSolidCells plan;
    private int cellX=-1, skipped;
    private boolean solid;
    public void reset(){plan=null;cellX=-1;skipped=0;solid=false;}
    public void setPlan(GeoMorphSolidCells value){reset();plan=value;}
    public void advance(int x){cellX=x;solid=false;}
    public boolean select(int y,int z){
        solid=plan!=null&&plan.solid(cellX,y,z);
        if(solid)skipped++;
        return solid;
    }
    public boolean isSolid(){return solid;}
    public int skippedCells(){return skipped;}
}
