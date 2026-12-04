package org.realscale.neoforge;

/** Reusable thread-confined fast-path state. No retained world/chunk references. */
public final class GeoMorphFillWork {
    private GeoMorphSolidCells plan;
    private GeoMorphAirCells airPlan;
    private int minY,cellX=-1,skipped,airSkipped;
    private boolean solid,air;
    public void reset(){plan=null;airPlan=null;cellX=-1;skipped=0;airSkipped=0;solid=false;air=false;}
    public void setPlan(GeoMorphSolidCells value){setPlan(value,null,0);}
    public void setPlan(GeoMorphSolidCells value,GeoMorphAirCells airValue,int bottom){
        reset();plan=value;airPlan=airValue;minY=bottom;
    }
    public void advance(int x){cellX=x;solid=false;air=false;}
    public boolean select(int y,int z){
        solid=plan!=null&&plan.solid(cellX,y,z);
        air=!solid&&airPlan!=null&&airPlan.air(cellX,y,z,minY);
        if(solid)skipped++;
        if(air)airSkipped++;
        return solid||air;
    }
    public boolean isSolid(){return solid;}
    public boolean isAir(){return air;}
    public boolean isFast(){return solid||air;}
    public int skippedCells(){return skipped;}
    public int airSkippedCells(){return airSkipped;}
}
