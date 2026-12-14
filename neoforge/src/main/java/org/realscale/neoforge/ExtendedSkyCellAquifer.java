package org.realscale.neoforge;

/** Internal bridge to the existing exact Extended aquifer proof. */
public interface ExtendedSkyCellAquifer {
    boolean realscale$allAirFluidCell(int minX, int minY, int minZ, int width, int height);
    void realscale$clearFluidUpdate();
}
