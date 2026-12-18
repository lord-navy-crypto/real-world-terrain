package org.realscale.neoforge;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
final class GeoMorphSpatialAudit100Test {
 @Test void profileOverridesAndAllRuntimeGuarded(){
  int macro=0,micro=0;
  for(var p:GeoMorphProfile.values()){
   double a=GeoMorphCalibration100V2.amplitude(p),w=GeoMorphCalibration100V2.wavelength(p);
   double ma=GeoMorphCalibration100V2.microAmplitude(p),mw=GeoMorphCalibration100V2.microWavelength(p);
   assertTrue(a>0&&a<=540&&w>0&&w<=3000,p.id());
   assertTrue(ma>0&&ma<=8&&mw>0&&mw<=96,p.id());
   if(a!=GeoMorphCalibration100.amplitude(p)||w!=GeoMorphCalibration100.wavelength(p))macro++;
   if(ma!=p.microAmplitude||mw!=p.microWavelength)micro++;
   double safe=GeoMorphResolutionPolicy.macroWavelength(p,w*.8);
   assertTrue(safe/GeoMorphResolutionPolicy.frequencyMultiplier(p)>=24-1e-10,p.id());
  }
  assertEquals(16,macro);assertEquals(1,micro);
 }
 @Test void sameSelectionNewBoundsAndSmoothSeams(){
  var seen=java.util.EnumSet.noneOf(GeoMorphProfile.class);
  var climates=new GeoMorphMetric.Context[]{
   new GeoMorphMetric.Context(.08,0,0,0,0),new GeoMorphMetric.Context(.8,.6,0,0,0),
   new GeoMorphMetric.Context(.8,.2,0,0,0),new GeoMorphMetric.Context(.8,-.2,0,0,0),
   new GeoMorphMetric.Context(.8,.5,-.8,0,0),new GeoMorphMetric.Context(.8,-.5,-.8,0,0),
   new GeoMorphMetric.Context(.8,0,0,0,.9),new GeoMorphMetric.Context(.8,0,0,.4,-.9),
   new GeoMorphMetric.Context(.8,0,0,-.8,0)};
  for(var c:climates)for(long seed:new long[]{4321,314159}){
   var old=new GeoMorphMetric.Engine(seed,(x,z)->c,true,true,true);
   var next=new GeoMorphMetric.Engine(seed,(x,z)->c,true,true,true,true);
   for(int z=-12;z<12;z++)for(int x=-12;x<12;x++){
    var a=old.anchor(x,z);var b=next.anchor(x,z);var p=a.profile();seen.add(p);
    assertSame(p,b.profile());assertEquals(a.seed(),b.seed());
    assertEquals(a.amplitudeMeters()*GeoMorphCalibration100V2.amplitude(p)/GeoMorphCalibration100.amplitude(p),b.amplitudeMeters(),1e-9);
    double target=GeoMorphResolutionPolicy.macroWavelength(p,a.wavelengthMeters()*GeoMorphCalibration100V2.wavelength(p)/GeoMorphCalibration100.wavelength(p));
    assertEquals(target,b.wavelengthMeters(),1e-9);
    assertTrue(b.microWavelengthMeters()>=24);
    double h=next.heightAt(x*4096+1741,z*4096+2011);
    assertTrue(h>=GeoMorphMetric.MIN_Y&&h<=GeoMorphMetric.MAX_Y);
    assertEquals(GeoMorphMetric.shape(b,x*4096,z*4096),next.offset(x*4096,z*4096),1e-8);
   }
  }
  assertEquals(100,seen.size());
 }
 @Test void strictOptIn(){assertThrows(IllegalArgumentException.class,()->new GeoMorphMetric.Engine(1,(x,z)->new GeoMorphMetric.Context(.5,0,0,0,0),true,true,false,true));}
}
