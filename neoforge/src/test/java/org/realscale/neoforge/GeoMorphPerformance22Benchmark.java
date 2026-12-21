package org.realscale.neoforge;
import java.util.*;
public class GeoMorphPerformance22Benchmark {
 static volatile double sink;
 static double refNoise(long seed,double x,double z){
  long i=(long)Math.floor(x),j=(long)Math.floor(z);
  double t=x-i,s=z-j,u=t*t*t*(t*(t*6.0-15.0)+10.0),v=s*s*s*(s*(s*6.0-15.0)+10.0);
  long hx0=GeoMorphMetric.mix(i*0x9e3779b97f4a7c15L),hx1=GeoMorphMetric.mix((i+1)*0x9e3779b97f4a7c15L);
  long hz0=GeoMorphMetric.mix(j*0xc2b2ae3d27d4eb4fL),hz1=GeoMorphMetric.mix((j+1)*0xc2b2ae3d27d4eb4fL);
  double a=2*GeoMorphMetric.unit(GeoMorphMetric.mix(seed^hx0^hz0))-1,b=2*GeoMorphMetric.unit(GeoMorphMetric.mix(seed^hx1^hz0))-1;
  double c=2*GeoMorphMetric.unit(GeoMorphMetric.mix(seed^hx0^hz1))-1,d=2*GeoMorphMetric.unit(GeoMorphMetric.mix(seed^hx1^hz1))-1;
  return (a+(b-a)*u)*(1-v)+(c+(d-c)*u)*v;
 }
 static double region(boolean old,int n){
  var r=new GeoMorphExtreme21Reference.Engine(8128); var e=new GeoMorphExtreme21.Engine(8128);
  double sum=0;
  for(int k=0;k<n;k++){
   int i=k&511,j=(k>>9)&511,region=k>>18;
   double x=i*4+region*16384-8192,z=j*4-region*17777;
   sum+=old?r.land(x,z,500,.8,.3,-.8):e.land(x,z,500,.8,.3,-.8);
   sum+=old?r.ocean(x,z,-5000,-.8):e.ocean(x,z,-5000,-.8);
  }return sum;
 }
 static double noise(boolean old,int n,boolean random){double sum=0;Random rng=new Random(42);for(int k=0;k<n;k++){
   double x=random?rng.nextDouble()*10000:(k>>5)%512*.015,z=random?rng.nextDouble()*10000:(k>>14)*.015;long seed=(k&31)*971;
   sum+=old?refNoise(seed,x,z):GeoMorphLatticeMemo22.local().sample(seed,x,z,false);
 }return sum;}
 static void verify(){
  Random r=new Random(987);
  for(int i=0;i<100000;i++){long s=r.nextLong();double x=r.nextDouble()*1000-500,z=r.nextDouble()*1000-500;
   eq(refNoise(s,x,z),GeoMorphLatticeMemo22.local().sample(s,x,z,false));eq(GeoMorphExtreme21Reference.field(s,x,z),GeoMorphExtreme21.field(s,x,z));}
  for(var p:GeoMorphExtreme21.Profile.values()) for(int i=0;i<4096;i++){
   double x=(r.nextDouble()-.5)*p.wavelength*5,z=(r.nextDouble()-.5)*p.wavelength*5,b=p.marine?-r.nextDouble()*10000:r.nextDouble()*6000;long s=r.nextLong();
   eq(GeoMorphExtreme21Reference.shape(GeoMorphExtreme21Reference.Profile.valueOf(p.name()),s,x,z,b),GeoMorphExtreme21.shape(p,s,x,z,b));}
  for(int s=0;s<8;s++){var a=new GeoMorphExtreme21Reference.Engine(s);var b=new GeoMorphExtreme21.Engine(s);
   for(int i=0;i<10000;i++){double x=r.nextDouble()*600000-300000,z=r.nextDouble()*600000-300000,c=r.nextDouble()*2-1,erosion=r.nextDouble()*2-1,t=r.nextDouble()*2-1,base=r.nextDouble()*5000;
    eq(a.land(x,z,base,c,erosion,t),b.land(x,z,base,c,erosion,t));eq(a.ocean(x,z,-base,c),b.ocean(x,z,-base,c));}}
  System.out.println("Exact verification 441920 comparisons passed");
 }
 static void eq(double a,double b){if(Double.doubleToLongBits(a)!=Double.doubleToLongBits(b))throw new AssertionError(a+" != "+b);}
 public static void main(String[] args){verify();for(int k=0;k<3;k++){sink=region(true,524288);sink=region(false,524288);sink=noise(true,1000000,false);sink=noise(false,1000000,false);}
  for(int k=0;k<5;k++){
   long t=System.nanoTime();double a=region(true,1048576);long u=System.nanoTime();double b=region(false,1048576);long v=System.nanoTime();eq(a,b);System.out.printf("regional %.3f / %.3f ms%n",(u-t)*1e-6,(v-u)*1e-6);
   for(boolean r:new boolean[]{false,true}){t=System.nanoTime();a=noise(true,2000000,r);u=System.nanoTime();b=noise(false,2000000,r);v=System.nanoTime();eq(a,b);System.out.printf("noise random=%s %.3f / %.3f ms%n",r,(u-t)*1e-6,(v-u)*1e-6);}
  }
 }
}
