package org.realscale.neoforge;
public interface GeoMorphHydrologyAccess29 {
    boolean realscale$hasHydrology29();
    default boolean realscale$groundwater37(int x,int y,int z){return false;}
    default boolean realscale$dynamicWater41(int x,int y,int z){return false;}
    long realscale$riverBand29(int x,int z);
}
