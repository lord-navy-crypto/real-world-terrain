package org.realscale.neoforge;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class GeoMorphCoastGeology37Test {
 @Test void coastContinuityAndBounds(){
   for(int x=-3000;x<=3000;x+=173){
     double prev=GeoMorphCoast37.relief(0,-1,0.1,-.4,.4,.2,x,-x);
     for(int i=-999;i<=1000;i++){
       double c=i/1000.;
       double h=GeoMorphCoast37.relief(0,c,.1,-.4,.4,.2,x,-x);
       assertTrue(Double.isFinite(h));assertTrue(Math.abs(h-prev)<20);
       assertTrue(Math.abs(h)<900);
       if(c>=.25)assertEquals(0,h,1e-9);
       prev=h;
     }
   }
 }
 @Test void lithologyAndRoof(){
   var carbonate=GeoMorphGeology37.column(0,0,500,63,new GeoMorphGeology37.Weights(1,0,0),0,0);
   var volcanic=GeoMorphGeology37.column(0,0,500,63,new GeoMorphGeology37.Weights(0,1,0),0,0);
   var none=GeoMorphGeology37.column(0,0,500,63,new GeoMorphGeology37.Weights(0,0,0),0,0);
   assertTrue(carbonate.strength(428)>.9);assertTrue(volcanic.strength(451)>.9);
   assertEquals(0,none.strength(428));assertEquals(0,carbonate.strength(489));
   assertTrue(carbonate.flooded(425));assertFalse(volcanic.flooded(451));
   assertFalse(carbonate.flooded(480));
 }
 @Test void cacheNeverLeaks(){
   var cache=new GeoMorphGeology37.Memo();
   var a=cache.get(-1,-1,()->GeoMorphGeology37.column(0,0,500,63,new GeoMorphGeology37.Weights(1,0,0),0,0));
   assertSame(a,cache.get(-1,-1,()->{throw new AssertionError();}));
   var b=cache.get(255,-1,()->GeoMorphGeology37.column(0,0,600,63,new GeoMorphGeology37.Weights(0,1,0),0,0));
   assertNotSame(a,b);assertEquals(600,b.surface());
 }
 @Test void deltaOnlyAtRoutedMouth(){
   var e=new GeoMorphHydrology31.Engine((x,z)->-x/32.);
   double max=0;
   for(int x=0;x<240;x+=24)for(int z=-128;z<=128;z+=16)max=Math.max(max,e.coastalDeposit(x,z,-x/32.));
   assertTrue(max>0);assertTrue(max<=5);
   var dry=new GeoMorphHydrology31.Engine((x,z)->200+x/32.);
   assertEquals(0,dry.coastalDeposit(0,0,5));
 }
}
