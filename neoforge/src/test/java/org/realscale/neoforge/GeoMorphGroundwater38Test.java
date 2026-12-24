package org.realscale.neoforge;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class GeoMorphGroundwater38Test {
 static long band(int b,int t){return ((long)b<<32)|(t&0xffffffffL);}
 @Test void wetKarstShaftJoinsSurfaceAndTube(){
   var w=new GeoMorphGeology37.Weights(1,0,0);
   var c=GeoMorphGeology37.column(0,0,500,63,w,band(498,510),0,true);
   assertTrue(c.recharge()>.9);
   for(int y=428;y<=499;y++){assertTrue(c.strength(y)>.12);assertTrue(c.flooded(y));}
   assertFalse(c.flooded(511));assertFalse(c.flooded(415));
 }
 @Test void dryAndLegacyRoofStayIntact(){
   var w=new GeoMorphGeology37.Weights(1,0,0);
   var dry=GeoMorphGeology37.column(0,0,500,63,w,0,0,true);
   var old=GeoMorphGeology37.column(0,0,500,63,w,band(498,510),0,false);
   var lava=GeoMorphGeology37.column(0,0,500,63,new GeoMorphGeology37.Weights(0,1,0),band(498,510),0,true);
   assertEquals(0,dry.strength(499));assertEquals(0,old.strength(499));assertEquals(0,lava.strength(499));
   assertEquals(0,GeoMorphGroundwater38.recharge(1,0,0,band(-1902,-1890),-1900,-1905));
 }
 @Test void signedCoordinatesAndModeShift(){
   var w=new GeoMorphGeology37.Weights(1,0,0);
   var a=GeoMorphGeology37.column(0,0,500,63,w,band(498,510),0,true);
   var b=GeoMorphGeology37.column(0,0,-1468,-1905,w,band(-1470,-1458),0,true);
   for(int d=0;d<=100;d++){
     assertEquals(a.strength(500-d),b.strength(-1468-d),1e-12);
     assertEquals(a.flooded(500-d),b.flooded(-1468-d));
   }
 }
 @Test void cacheIncludesFailedExactProbe(){
   var n=new java.util.concurrent.atomic.AtomicInteger();
   var p=RealScaleSpawnSearch.memoize((x,z)->{n.incrementAndGet();return x<0?null:200;});
   assertNull(p.dryHeight(-1,1));assertNull(p.dryHeight(-1,1));
   assertEquals(200,p.dryHeight(1,-1));assertEquals(200,p.dryHeight(1,-1));assertEquals(2,n.get());
 }
}
