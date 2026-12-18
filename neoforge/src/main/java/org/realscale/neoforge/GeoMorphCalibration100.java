package org.realscale.neoforge;

/** Provisional DEM screen overrides, limited to new settings IDs. */
final class GeoMorphCalibration100 {
    private GeoMorphCalibration100(){}
    static double amplitude(GeoMorphProfile p){return switch(p){
        case DISSECTED_HILLS -> 94.5;
        case CUESTA_RIDGES -> 78.0;
        case WATERFALL_GORGE -> 148.5;
        case ARETE_HORN -> 445.50000000000006;
        case MORAINE_RIDGES -> 22.75;
        case STAR_DUNES -> 65.0;
        case INSELBERG -> 240.0;
        case ROCHE_MOUTONNEE -> 74.25;
        case MAAR_CRATERS -> 65.0;
        case SINKHOLE_CHAINS -> 40.0;
        default -> p.amplitude;
    };}
    static double wavelength(GeoMorphProfile p){return switch(p){
        case DISSECTED_HILLS -> 595.0;
        case CUESTA_RIDGES -> 1680.0;
        case WATERFALL_GORGE -> 700.0;
        case ARETE_HORN -> 979.9999999999999;
        case MORAINE_RIDGES -> 489.99999999999994;
        case STAR_DUNES -> 588.0;
        case INSELBERG -> 770.0;
        case ROCHE_MOUTONNEE -> 532.0;
        case MAAR_CRATERS -> 840.0;
        case SINKHOLE_CHAINS -> 350.0;
        default -> p.wavelength;
    };}
}
