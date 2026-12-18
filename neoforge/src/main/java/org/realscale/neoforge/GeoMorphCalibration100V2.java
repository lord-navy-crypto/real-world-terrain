package org.realscale.neoforge;

/** Provisional spatial- and LiDAR-screened settings. Versioned separately from Test 17. */
final class GeoMorphCalibration100V2 {
    private GeoMorphCalibration100V2(){}
    static double amplitude(GeoMorphProfile p){return switch(p){
        case ROUNDED_OLD_MOUNTAINS -> 540.0;
        case DISSECTED_PLATEAU -> 380.0;
        case LOESS_PLATEAU -> 200.0;
        case INCISED_CANYON -> 540.0;
        case U_VALLEY -> 512.0;
        case CIRQUE -> 480.0;
        case HANGING_VALLEY -> 416.0;
        case MORAINE_RIDGES -> 45.5;
        case ESKER -> 51.2;
        case SHIELD_VOLCANO -> 77.5;
        case KARST_GORGE -> 304.0;
        case LINEAR_DUNES -> 22.5;
        case TRIBUTARY_GORGES -> 518.4;
        case GLACIAL_TRUNCATED_SPURS -> 464.0;
        case INLAND_DELTA -> 10.0;
        case OXBOW_LAKES -> 10.0;
        default -> GeoMorphCalibration100.amplitude(p);
    };}
    static double wavelength(GeoMorphProfile p){return switch(p){
        case ROUNDED_OLD_MOUNTAINS -> 1400.0;
        case DISSECTED_PLATEAU -> 1080.0;
        case LOESS_PLATEAU -> 382.5;
        case INCISED_CANYON -> 489.99999999999994;
        case U_VALLEY -> 225.0;
        case CIRQUE -> 1925.0;
        case HANGING_VALLEY -> 600.0;
        case MORAINE_RIDGES -> 1714.9999999999998;
        case ESKER -> 261.0;
        case SHIELD_VOLCANO -> 3000.0;
        case KARST_GORGE -> 400.0;
        case LINEAR_DUNES -> 770.0;
        case TRIBUTARY_GORGES -> 770.0000000000001;
        case GLACIAL_TRUNCATED_SPURS -> 495.0;
        case INLAND_DELTA -> 300.0;
        case OXBOW_LAKES -> 315.0;
        default -> GeoMorphCalibration100.wavelength(p);
    };}
    static double microAmplitude(GeoMorphProfile p){return switch(p){
        case SINKHOLE_CHAINS -> 0.3;
        default -> p.microAmplitude;
    };}
    static double microWavelength(GeoMorphProfile p){return switch(p){
        case SINKHOLE_CHAINS -> 72.0;
        default -> p.microWavelength;
    };}
}
