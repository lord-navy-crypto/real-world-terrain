package org.realscale.neoforge;
import java.nio.*;
import java.nio.file.*;
import java.util.stream.*;
/** Export actual production shape kernels, on the DEM's 30m grid. */
public class GeoMorphBatchExport {
 public static void main(String[] args)throws Exception{
  Path out=Path.of(args[0]);Files.createDirectories(out);
  java.util.Arrays.stream(GeoMorphProfile.values()).parallel().forEach(p->{
   try{
    for(double af:new double[]{.65,1,1.35})for(double wf:new double[]{.7,1,1.4}){
     double amp=Math.min(540,p.amplitude*af),wave=Math.min(3000,p.wavelength*wf);
     for(int s=0;s<3;s++){
      double angle=.4+s*.9;
      var a=new GeoMorphMetric.Anchor(p,Math.cos(angle),Math.sin(angle),amp,wave,p.microAmplitude,GeoMorphMetric.resolveMicroWavelengthMeters(p.microWavelength,1),
        GeoMorphMetric.usesChannel(p.group,p.variant),GeoMorphMetric.usesSecondOctave(p.group,p.variant),
        GeoMorphMetric.usesRadial(p.group,p.variant),GeoMorphMetric.usesCellularRadial(p.group,p.variant),1234567L+7919L*s);
      var buf=ByteBuffer.allocate(64*64*4).order(ByteOrder.LITTLE_ENDIAN);
      for(int z=0;z<64;z++)for(int x=0;x<64;x++)
       buf.putFloat((float)GeoMorphMetric.shape(a,(x-32)*30,(z-32)*30));
      Files.write(out.resolve(p.id()+"__"+amp+"__"+wave+"__"+s+".f32"),buf.array());
     }
    }
   }catch(Exception e){throw new RuntimeException(e);}
  });
 }
}
