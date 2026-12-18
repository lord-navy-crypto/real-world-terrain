package org.realscale.neoforge;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
/** Wide parameter sweep centered on the actual Test 17 settings. 
 * Each candidate uses the same independent seeds, orientations, location offsets and runtime-like jitter. */
public class GeoMorphWideExport {
 public static void main(String[] args)throws Exception{
  Path out=Path.of(args[0]);Files.createDirectories(out);
  Arrays.stream(GeoMorphProfile.values()).parallel().forEach(p->{
   try{
    double baseA=GeoMorphCalibration100.amplitude(p),baseW=GeoMorphCalibration100.wavelength(p);
    Set<String> done=new HashSet<>();
    for(double af:new double[]{.25,.5,.75,1,1.4,2,3.2})for(double wf:new double[]{.25,.45,.7,1,1.45,2.2,3.5}){
     double amp=Math.max(.25,Math.min(540,baseA*af)),wave=Math.max(12,Math.min(3000,baseW*wf));
     if(!done.add(amp+"__"+wave))continue;
     for(int s=0;s<5;s++){
      double angle=.31+s*1.09;
      double aj=.84+.08*s,wj=.84+.08*((s*3)%5);
      var a=new GeoMorphMetric.Anchor(p,Math.cos(angle),Math.sin(angle),amp*aj,wave*wj,p.microAmplitude*(.8+.05*s),GeoMorphMetric.resolveMicroWavelengthMeters(p.microWavelength,.9+.05*s),
       GeoMorphMetric.usesChannel(p.group,p.variant),GeoMorphMetric.usesSecondOctave(p.group,p.variant),
       GeoMorphMetric.usesRadial(p.group,p.variant),GeoMorphMetric.usesCellularRadial(p.group,p.variant),1234577L+7927L*s);
      var buf=ByteBuffer.allocate(64*64*4).order(ByteOrder.LITTLE_ENDIAN);
      for(int z=0;z<64;z++)for(int x=0;x<64;x++)buf.putFloat((float)GeoMorphMetric.shape(a,(x-32)*30+137*s,(z-32)*30-293*s));
      Files.write(out.resolve(p.id()+"__"+amp+"__"+wave+"__"+s+".f32"),buf.array());
     }
    }
   }catch(Exception e){throw new RuntimeException(e);}
  });
 }
}
