package org.realscale.neoforge;

import java.util.function.IntToDoubleFunction;

/** Exact shortcut for a strictly descending linear preliminary density.
 * Integer.MIN_VALUE requests the unmodified vanilla scan. */
public final class GeoMorphSurfaceScan {
    private GeoMorphSurfaceScan(){}
    private static final double THRESHOLD=.390625;
    public static int find(double height,int minY,int span,int step,IntToDoubleFunction density){
        if(!Double.isFinite(height)||step<=0||span<=0||span%step!=0
                ||height<minY||height>minY+(long)span)return Integer.MIN_VALUE;
        int top=minY+span;
        // The vanilla comparison is strict >, so an exact lattice crossing
        // belongs to the next lower cell. Verify with original arithmetic.
        int candidate=minY+(int)Math.floor((height-minY)/step)*step;
        for(int i=0;i<3&&candidate>=minY;i++,candidate-=step){
            double value=density.applyAsDouble(candidate);
            if(!Double.isFinite(value))return Integer.MIN_VALUE;
            if(value>THRESHOLD){
                if(candidate==top)return candidate;
                double above=density.applyAsDouble(candidate+step);
                return Double.isFinite(above)&&above<=THRESHOLD?candidate:Integer.MIN_VALUE;
            }
        }
        if(candidate<minY){
            double bottom=density.applyAsDouble(minY);
            if(Double.isFinite(bottom)&&bottom<=THRESHOLD)return Integer.MAX_VALUE;
        }
        return Integer.MIN_VALUE;
    }
}
