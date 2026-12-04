package org.realscale.neoforge;

import java.util.Arrays;

/** Local upper bounds for the exact linear 4x4x4 preview router. The existing
 * 32m halo contains every possible central aquifer probe: candidate X/Z
 * centers use floorDiv(block-5,16)+{0,1}, with offsets [0,9],
 * snapped down to the quart grid. The 64m vertical margin is conservative
 * for the vanilla early global-fluid return. No extra terrain samples. */
public final class GeoMorphAirCells {
    private static final int HALO=32, SIDE=21;
    private final double[] quart=new double[SIDE*SIDE];
    private final double[] coreMax=new double[16];
    private final boolean[] coreSeen=new boolean[256];
    private final int[] cutoff=new int[16];
    private boolean valid=true, sealed;
    public GeoMorphAirCells(){
        Arrays.fill(quart,Double.NaN);
        Arrays.fill(coreMax,Double.NEGATIVE_INFINITY);
    }
    public void observe(int x,int z,double h){
        if(sealed||!Double.isFinite(h)){valid=false;return;}
        if(x>=0&&x<16&&z>=0&&z<16){
            coreSeen[z*16+x]=true;
            int cell=(z>>2)*4+(x>>2);
            coreMax[cell]=Math.max(coreMax[cell],h);
        }
        if((x&3)==0&&(z&3)==0&&x>=-HALO&&x<=16+HALO&&z>=-HALO&&z<=16+HALO){
            int index=((z+HALO)>>2)*SIDE+((x+HALO)>>2);
            quart[index]=Double.isNaN(quart[index])?h:Math.max(quart[index],h);
        }
    }
    public void seal(int seaY){
        sealed=true;
        for(boolean seen:coreSeen)if(!seen)valid=false;
        for(double h:quart)if(!Double.isFinite(h))valid=false;
        if(!valid)return;
        for(int z=0;z<4;z++)for(int x=0;x<4;x++){
            int index=z*4+x;
            int lowX=Math.floorDiv(x*4-5,16)*16;
            int highX=(Math.floorDiv(x*4+3-5,16)+1)*16+8;
            int lowZ=Math.floorDiv(z*4-5,16)*16;
            int highZ=(Math.floorDiv(z*4+3-5,16)+1)*16+8;
            double upper=Math.max(seaY,coreMax[index]);
            for(int pz=lowZ;pz<=highZ;pz+=4)for(int px=lowX;px<=highX;px+=4)
                upper=Math.max(upper,quart[((pz+HALO)>>2)*SIDE+((px+HALO)>>2)]);
            cutoff[index]=(int)Math.ceil(upper+GeoMorphVerticalBand.AIR_GUARD_METERS+1.0);
        }
    }
    public boolean air(int cellX,int cellY,int cellZ,int minY){
        return valid&&sealed&&cellX>=0&&cellX<4&&cellZ>=0&&cellZ<4&&cellY>=0
                &&minY+4L*cellY>=cutoff[cellZ*4+cellX];
    }
}
