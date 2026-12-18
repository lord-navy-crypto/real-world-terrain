package org.realscale.neoforge.compat.season;

/** No Minecraft classes: startup decision is independently testable. */
public final class SeasonBridgePolicy {
    public static final String SUPPORTED = "10.1.0.9";
    public enum Mode { NATIVE, SERENE_BRIDGE, SERENE_UNVERIFIED }
    private SeasonBridgePolicy() {}
    public static Mode select(String installedVersion) {
        if (installedVersion == null) return Mode.NATIVE;
        return SUPPORTED.equals(installedVersion) ? Mode.SERENE_BRIDGE : Mode.SERENE_UNVERIFIED;
    }
    public static boolean nativeWeather(Mode mode) { return mode == Mode.NATIVE; }
    public static boolean bridge(Mode mode) { return mode == Mode.SERENE_BRIDGE; }
}
