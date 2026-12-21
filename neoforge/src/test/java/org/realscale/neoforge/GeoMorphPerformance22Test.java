package org.realscale.neoforge;
import java.util.Random;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class GeoMorphPerformance22Test {
 static double refNoise(long seed,double x,double z){
  long i=(long)Math.floor(x),j=(long)Math.floor(z);
  double t=x-i,s=z-j,u=t*t*t*(t*(t*6.0-15.0)+10.0),v=s*s*s*(s*(s*6.0-15.0)+10.0);
  long hx0=GeoMorphMetric.mix(i*0x9e3779b97f4a7c15L),hx1=GeoMorphMetric.mix((i+1)*0x9e3779b97f4a7c15L);
  long hz0=GeoMorphMetric.mix(j*0xc2b2ae3d27d4eb4fL),hz1=GeoMorphMetric.mix((j+1)*0xc2b2ae3d27d4eb4fL);
  double a=2*GeoMorphMetric.unit(GeoMorphMetric.mix(seed^hx0^hz0))-1,b=2*GeoMorphMetric.unit(GeoMorphMetric.mix(seed^hx1^hz0))-1;
  double c=2*GeoMorphMetric.unit(GeoMorphMetric.mix(seed^hx0^hz1))-1,d=2*GeoMorphMetric.unit(GeoMorphMetric.mix(seed^hx1^hz1))-1;
  return (a+(b-a)*u)*(1-v)+(c+(d-c)*u)*v;
 }
 @Test void bitExactAcrossDomainsAndAllRegionalProfiles(){
  Random r=new Random(987);
  for(int i=0;i<100000;i++){long s=r.nextLong();double x=r.nextDouble()*1000-500,z=r.nextDouble()*1000-500;
   eq(refNoise(s,x,z),GeoMorphMetric.noise(s,x,z));eq(GeoMorphExtreme21Reference.field(s,x,z),GeoMorphExtreme21.field(s,x,z));}
  for(var p:GeoMorphExtreme21.Profile.values()) for(int i=0;i<4096;i++){
   double x=(r.nextDouble()-.5)*p.wavelength*5,z=(r.nextDouble()-.5)*p.wavelength*5,b=p.marine?-r.nextDouble()*10000:r.nextDouble()*6000;long s=r.nextLong();
   eq(GeoMorphExtreme21Reference.shape(GeoMorphExtreme21Reference.Profile.valueOf(p.name()),s,x,z,b),GeoMorphExtreme21.shape(p,s,x,z,b));}
  for(int s=0;s<8;s++){var a=new GeoMorphExtreme21Reference.Engine(s);var b=new GeoMorphExtreme21.Engine(s);
   for(int i=0;i<10000;i++){double x=r.nextDouble()*600000-300000,z=r.nextDouble()*600000-300000,c=r.nextDouble()*2-1,erosion=r.nextDouble()*2-1,t=r.nextDouble()*2-1,base=r.nextDouble()*5000;
    eq(a.land(x,z,base,c,erosion,t),b.land(x,z,base,c,erosion,t));eq(a.ocean(x,z,-base,c),b.ocean(x,z,-base,c));}}

 }
 static void eq(double a,double b){if(Double.doubleToLongBits(a)!=Double.doubleToLongBits(b))throw new AssertionError(a+" != "+b);}

 @Test void compactProfileAndForcedCollisionsStayExact(){
   var small=new GeoMorphLatticeMemo22(32);
   for(int i=0;i<40000;i++){
     long seed=i%257;double x=(i%101-50)*.25,z=(i%67-33)*.25;
     eq(refNoise(seed,x,z),small.sample(seed,x,z,false));
     eq(GeoMorphExtreme21Reference.field(seed,x,z),small.sample(seed,x,z,true));
   }
 }
 @Test void confinedCacheIsExactWithInterleavedWorkers() throws Exception {
   try(var workers=java.util.concurrent.Executors.newFixedThreadPool(4)){
     var tasks=new java.util.ArrayList<java.util.concurrent.Callable<Void>>();
     for(int worker=0;worker<8;worker++){
       final long seed=worker*10007L;
       tasks.add(()->{
         for(int i=0;i<12000;i++){
           double x=(i%251-125)*.03125,z=(i/251-24)*.0625;
           long s=seed+(i%17);
           eq(refNoise(s,x,z),GeoMorphMetric.noise(s,x,z));
           eq(GeoMorphExtreme21Reference.field(s,x,z),GeoMorphExtreme21.field(s,x,z));
         }
         return null;
       });
     }
     for(var f:workers.invokeAll(tasks))f.get();
   }
 }
}
