package org.realscale.neoforge;
import org.junit.jupiter.api.Test;
import java.nio.*;
import java.nio.file.*;
import static org.junit.jupiter.api.Assertions.*;
/** Sample actual Java shapes for the offline DEM fit, no mock model. */
final class GeoMorphCalibrationExportTest {
    @Test void exportPilotCandidates() throws Exception {
        if(!Boolean.getBoolean("realscale.geomorph.exportCalibration") &&
           !"1".equals(System.getenv("REALSCALE_GEOMORPH_EXPORT")))return;
        Path dir=Path.of("build","geomorph-calibration");Files.createDirectories(dir);
        for(var p:new GeoMorphProfile[]{GeoMorphProfile.EXFOLIATION_DOMES,GeoMorphProfile.TRIBUTARY_GORGES,GeoMorphProfile.LAVA_FLOW_LOBES,GeoMorphProfile.SAND_SHEETS}){
            for(double amp:new double[]{.65,1,1.35})for(double wave:new double[]{.7,1,1.4})
                for(int seed:new int[]{77,183,431}){
                    double baselineAmplitude=switch(p){
                        case EXFOLIATION_DOMES -> 230;case TRIBUTARY_GORGES -> 120;
                        case LAVA_FLOW_LOBES -> 45;case SAND_SHEETS -> 12;
                        default -> throw new AssertionError();
                    };
                    double baselineWavelength=switch(p){
                        case EXFOLIATION_DOMES -> 1050;case TRIBUTARY_GORGES -> 500;
                        case LAVA_FLOW_LOBES -> 900;case SAND_SHEETS -> 600;
                        default -> throw new AssertionError();
                    };
                    double a=Math.min(540,baselineAmplitude*amp),w=Math.min(3000,baselineWavelength*wave);
                    var anchor=new GeoMorphMetric.Anchor(p,Math.cos(.4),Math.sin(.4),a,w,p.microAmplitude,
                        GeoMorphMetric.resolveMicroWavelengthMeters(p.microWavelength,1),
                        GeoMorphMetric.usesChannel(p.group,p.variant),GeoMorphMetric.usesSecondOctave(p.group,p.variant),
                        GeoMorphMetric.usesRadial(p.group,p.variant),GeoMorphMetric.usesCellularRadial(p.group,p.variant),seed);
                    ByteBuffer buf=ByteBuffer.allocate(64*64*4).order(ByteOrder.LITTLE_ENDIAN);
                    for(int y=0;y<64;y++)for(int x=0;x<64;x++){
                        double h=GeoMorphMetric.shape(anchor,(x-32)*30,(y-32)*30);
                        assertTrue(Double.isFinite(h));buf.putFloat((float)h);
                    }
                    String file=String.format(java.util.Locale.ROOT,"%s__%.3f__%.3f__%d.f32",p.id(),a,w,seed);
                    Files.write(dir.resolve(file),buf.array());
                }
        }
    }
}
