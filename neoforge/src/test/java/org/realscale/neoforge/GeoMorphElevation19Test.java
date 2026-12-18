package org.realscale.neoforge;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class GeoMorphElevation19Test {
 @Test void boundedMonotoneAndC2(){
  for(int mode:new int[]{1,2}){
   double prev=-112;
   for(int i=-12000;i<=12000;i++){
    double h=GeoMorphElevation19.map(i,mode);
    assertTrue(Double.isFinite(h)&&h>=prev&&h>=-111&&h<=GeoMorphElevation19.landCap(mode));
    prev=h;
   }
   for(double x:new double[]{-12,0,GeoMorphElevation19.landThreshold(mode)}){
    double e=.01,f=GeoMorphElevation19.map(x,mode),l=GeoMorphElevation19.map(x-e,mode),r=GeoMorphElevation19.map(x+e,mode);
    assertEquals(1,(f-l)/e,1e-6);assertEquals(1,(r-f)/e,1e-6);
    assertEquals(0,(r-2*f+l)/(e*e),1e-4);
   }
   assertTrue(GeoMorphElevation19.map(-11000,mode)<GeoMorphElevation19.map(-6000,mode));
   assertEquals(150,GeoMorphElevation19.map(150,mode));
  }
  assertEquals(8849,GeoMorphElevation19.map(8849,0));assertEquals(-11000,GeoMorphElevation19.map(-11000,0));
  assertEquals(63-(-64),ExtendedVerticalMath.SEA_LEVEL-ExtendedVerticalMath.MIN_Y);
  assertTrue(ExtendedVerticalMath.isSettingsId("realscale:geomorph_100_adaptive_extended"));
 }
 @Test void allPairsAndSharedEdges(){
  var p=GeoMorphProfile.values();
  assertEquals(100,p.length);
  for(var x:p)for(var y:p){
   double mass=GeoMorphAdjacency19.mass(x,y),r=GeoMorphAdjacency19.reduction(x,y);
   assertEquals(mass,GeoMorphAdjacency19.mass(y,x),1e-12);
   assertEquals(r,GeoMorphAdjacency19.reduction(y,x),1e-12);
   assertTrue(mass>=0&&mass<=1.30&&r>=0&&r<=.28);
  }
  var e=new GeoMorphMetric.Engine(314159,(x,z)->new GeoMorphMetric.Context(.8,.2,0,0,0),true,true,true,true,true);
  var l=new GeoMorphMetric.Anchor[]{e.anchor(0,0),e.anchor(1,0),e.anchor(0,1),e.anchor(1,1)};
  var r=new GeoMorphMetric.Anchor[]{l[1],e.anchor(2,0),l[3],e.anchor(2,1)};
  for(int i=0;i<=100;i++){
   double[] w=new double[4],v=new double[4];double t=i/100.;
   GeoMorphSmoothTransition.weights(1,t,w);GeoMorphSmoothTransition.weights(0,t,v);
   double a=GeoMorphAdjacency19.blend(w,new double[]{-500,30,800,170},l);
   double b=GeoMorphAdjacency19.blend(v,new double[]{30,2000,170,-2000},r);
   assertEquals(a,b,1e-10);assertTrue(a>=30&&a<=170);
  }
 }
 @Test void allProfilesRuntime(){
  var seen=java.util.EnumSet.noneOf(GeoMorphProfile.class);
  var climates=new GeoMorphMetric.Context[]{
   new GeoMorphMetric.Context(.08,0,0,0,0),new GeoMorphMetric.Context(.8,.6,0,0,0),
   new GeoMorphMetric.Context(.8,.2,0,0,0),new GeoMorphMetric.Context(.8,-.2,0,0,0),
   new GeoMorphMetric.Context(.8,.5,-.8,0,0),new GeoMorphMetric.Context(.8,-.5,-.8,0,0),
   new GeoMorphMetric.Context(.8,0,0,0,.9),new GeoMorphMetric.Context(.8,0,0,.4,-.9),new GeoMorphMetric.Context(.8,0,0,-.8,0)};
  for(var c:climates)for(long seed:new long[]{4321,314159}){
   var old=new GeoMorphMetric.Engine(seed,(x,z)->c,true,true,true,true);
   var next=new GeoMorphMetric.Engine(seed,(x,z)->c,true,true,true,true,true);
   for(int z=-12;z<12;z++)for(int x=-12;x<12;x++){
    var a=old.anchor(x,z);var b=next.anchor(x,z);seen.add(b.profile());assertEquals(a,b);
    assertEquals(GeoMorphMetric.shape(b,x*4096,z*4096),next.offset(x*4096,z*4096),1e-8);
    double raw=next.heightAt(x*4096+1741,z*4096+2011)-GeoMorphMetric.SEA_Y+GeoMorphElevation19.highlandDatum(c.continent(),c.erosion());
    for(int mode:new int[]{1,2})assertTrue(GeoMorphElevation19.map(raw,mode)<=GeoMorphElevation19.landCap(mode));
   }
  }
  assertEquals(100,seen.size());
 }
}
