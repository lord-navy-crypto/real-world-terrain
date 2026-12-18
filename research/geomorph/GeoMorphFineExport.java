package org.realscale.neoforge;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
/** Export actual 4m spacing runtime shapes for USGS 1m bare-earth pilot. */
public class GeoMorphFineExport {
 public static void main(String[] args)throws Exception{
  Path out=Path.of(args[0]);Files.createDirectories(out);
  for(String line:Files.readAllLines(Path.of(args[1]))){
   String[] f=line.split(",");GeoMorphProfile p=GeoMorphProfile.valueOf(f[0].toUpperCase(Locale.ROOT));
   double a0=Double.parseDouble(f[1]),w0=Double.parseDouble(f[2]);
   Set<String> done=new HashSet<>();
   for(double af:new double[]{.25,.5,1,2,4})for(double mw:new double[]{p.microWavelength,24,32,48,72,96}){
    double ma=Math.max(.05,Math.min(8,p.microAmplitude*af));
    if(!done.add(ma+"__"+mw))continue;
    for(int s=0;s<5;s++){
     double angle=.31+s*1.09;
     var a=new GeoMorphMetric.Anchor(p,Math.cos(angle),Math.sin(angle),a0*(.84+.08*s),w0*(.84+.08*((s*3)%5)),ma*(.8+.05*s),GeoMorphMetric.resolveMicroWavelengthMeters(mw,.9+.05*s),
      GeoMorphMetric.usesChannel(p.group,p.variant),GeoMorphMetric.usesSecondOctave(p.group,p.variant),GeoMorphMetric.usesRadial(p.group,p.variant),GeoMorphMetric.usesCellularRadial(p.group,p.variant),9234577L+7927L*s);
     var buf=ByteBuffer.allocate(64*64*4).order(ByteOrder.LITTLE_ENDIAN);
     for(int z=0;z<64;z++)for(int x=0;x<64;x++)
      buf.putFloat((float)GeoMorphMetric.shape(a,(x-32)*4+113*s,(z-32)*4-271*s));
     Files.write(out.resolve(p.id()+"__"+ma+"__"+mw+"__"+s+".f32"),buf.array());
    }
   }
  }
 }
}
