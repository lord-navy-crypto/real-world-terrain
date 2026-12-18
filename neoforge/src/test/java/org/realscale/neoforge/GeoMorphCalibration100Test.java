package org.realscale.neoforge;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
final class GeoMorphCalibration100Test {
 @Test void onlyTenProfilesChangedAndAllParametersBounded(){
  int changed=0;
  for(var p:GeoMorphProfile.values()){
   double a=GeoMorphCalibration100.amplitude(p),w=GeoMorphCalibration100.wavelength(p);
   assertTrue(a>0&&a<=540&&w>0&&w<=3000,p.id());
   if(a!=p.amplitude||w!=p.wavelength)changed++;
  }
  assertEquals(10,changed);
 }
 @Test void oldAndNewAnchorsSelectSameProfilesAndApplyOverrides(){
  var seen=java.util.EnumSet.noneOf(GeoMorphProfile.class);
  var climates=new GeoMorphMetric.Context[]{
   new GeoMorphMetric.Context(.08,0,0,0,0),new GeoMorphMetric.Context(.8,.6,0,0,0),
   new GeoMorphMetric.Context(.8,.2,0,0,0),new GeoMorphMetric.Context(.8,-.2,0,0,0),
   new GeoMorphMetric.Context(.8,.5,-.8,0,0),new GeoMorphMetric.Context(.8,-.5,-.8,0,0),
   new GeoMorphMetric.Context(.8,0,0,0,.9),new GeoMorphMetric.Context(.8,0,0,.4,-.9),
   new GeoMorphMetric.Context(.8,0,0,-.8,0)};
  for(var c:climates){
   var old=new GeoMorphMetric.Engine(4321,(x,z)->c,true,true);
   var next=new GeoMorphMetric.Engine(4321,(x,z)->c,true,true,true);
   for(int z=-12;z<12;z++)for(int x=-12;x<12;x++){
    var a=old.anchor(x,z);var b=next.anchor(x,z);var p=a.profile();seen.add(p);
    assertSame(p,b.profile());assertEquals(a.seed(),b.seed());
    assertEquals(a.amplitudeMeters()*GeoMorphCalibration100.amplitude(p)/p.amplitude,b.amplitudeMeters(),1e-9);
    assertEquals(a.wavelengthMeters()*GeoMorphCalibration100.wavelength(p)/p.wavelength,b.wavelengthMeters(),1e-9);
    assertEquals(a.microWavelengthMeters(),b.microWavelengthMeters());
    double h=next.heightAt(x*4096+1741,z*4096+2011);
    assertTrue(h>=GeoMorphMetric.MIN_Y&&h<=GeoMorphMetric.MAX_Y);
   }
  }
  assertEquals(100,seen.size());
 }
 @Test void noCalibrationOnLegacy72(){ assertThrows(IllegalArgumentException.class,
  ()->new GeoMorphMetric.Engine(1,(x,z)->new GeoMorphMetric.Context(.5,0,0,0,0),true,false,true)); }
}
