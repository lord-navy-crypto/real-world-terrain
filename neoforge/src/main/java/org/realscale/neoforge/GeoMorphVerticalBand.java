package org.realscale.neoforge;

import java.util.function.DoubleBinaryOperator;

/** Conservative sky culling for the linear, metre-native GeoMorph preview.
 * Does not change dimension height, the bottom of the noise fill, or any block.
 * Bounds are derived from actual columns rather than a fixed world-wide cap.
 */
public final class GeoMorphVerticalBand {
    private GeoMorphVerticalBand(){}
    public static final int AIR_GUARD_METERS=64;
    // The 12 candidate aquifer centers lie in adjacent 16x12x16 cells.
    // A 32m halo covers their quart-snapped central surface probes. For
    // skipped Y, the 64m guard makes each center take the vanilla early
    // global-fluid return at its own probe, before other offsets are used.
    public static final int AQUIFER_HALO_METERS=32;

    /** Sample the complete core and quart-aligned halo. NaN means no proof. */
    public static double upperSurface(int x,int z,int minY,int maxY,
            DoubleBinaryOperator heightAt){
        double upper=Double.NEGATIVE_INFINITY;
        for(int dz=0;dz<16;dz++)for(int dx=0;dx<16;dx++){
            double h=heightAt.applyAsDouble(x+dx,z+dz);
            if(!Double.isFinite(h)||h<=minY||h>maxY)return Double.NaN;
            upper=Math.max(upper,h);
        }
        for(int dz=-AQUIFER_HALO_METERS;dz<=16+AQUIFER_HALO_METERS;dz+=4)
            for(int dx=-AQUIFER_HALO_METERS;dx<=16+AQUIFER_HALO_METERS;dx+=4){
                if(dx>=0&&dx<16&&dz>=0&&dz<16)continue; // already sampled exactly
                double h=heightAt.applyAsDouble(x+dx,z+dz);
                if(!Double.isFinite(h)||h<=minY||h>maxY)return Double.NaN;
                upper=Math.max(upper,h);
            }
        return upper;
    }

    /** Return the number of original cells to visit, rounded UP to a whole
     * cell. Never remove the bottom cells or shorten the world itself. */
    public static int retainedCells(int minY,int cellHeight,int originalCount,
            int seaY,double upperSurface){
        if(cellHeight<=0||originalCount<=0||!Double.isFinite(upperSurface))
            return originalCount;
        double requiredTop=Math.max(seaY,upperSurface)+AIR_GUARD_METERS+1;
        double count=Math.ceil((requiredTop-minY)/cellHeight);
        if(count>=originalCount)return originalCount;
        return Math.max(1,(int)count);
    }
}
