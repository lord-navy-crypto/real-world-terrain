package org.realscale.neoforge;
import java.util.*;
public class NoiseBenchmark {
 static double fade(double t){return t*t*t*(t*(t*6.0-15.0)+10.0);}
 static double value(long seed,long x,long z){return 2*GeoMorphMetric.unit(GeoMorphMetric.mix(seed^GeoMorphMetric.mix(x*0x9e3779b97f4a7c15L)^GeoMorphMetric.mix(z*0xc2b2ae3d27d4eb4fL)))-1;}
 static double ref(long seed,double x,double z){
  long i=(long)Math.floor(x),j=(long)Math.floor(z);
  double u=fade(x-i),v=fade(z-j);
  double a=value(seed,i,j),b=value(seed,i+1,j),c=value(seed,i,j+1),d=value(seed,i+1,j+1);
  return (a+(b-a)*u)*(1-v)+(c+(d-c)*u)*v;
 }
 static volatile double blackhole;
 static double run(boolean opt,long[] seed,double[] x,double[] z){
  double s=0;long start=System.nanoTime();
  for(int j=0;j<120;j++)for(int i=0;i<x.length;i++)s+=opt?GeoMorphMetric.noise(seed[i],x[i],z[i]):ref(seed[i],x[i],z[i]);
  blackhole=s;return (System.nanoTime()-start)/(120.0*x.length);
 }
 public static void main(String[] args){
  int n=32768;var r=new Random(1122);var seed=new long[n];var x=new double[n];var z=new double[n];
  for(int i=0;i<n;i++){seed[i]=r.nextLong();x[i]=r.nextDouble()*20000-10000;z[i]=r.nextDouble()*20000-10000;
   if(Double.doubleToLongBits(ref(seed[i],x[i],z[i]))!=Double.doubleToLongBits(GeoMorphMetric.noise(seed[i],x[i],z[i])))throw new AssertionError(i);
  }
  for(int i=0;i<4;i++){run(false,seed,x,z);run(true,seed,x,z);}
  double[] a=new double[9],b=new double[9];for(int i=0;i<9;i++){if(i%2==0){a[i]=run(false,seed,x,z);b[i]=run(true,seed,x,z);}else{b[i]=run(true,seed,x,z);a[i]=run(false,seed,x,z);}}
  Arrays.sort(a);Arrays.sort(b);
  System.out.printf(Locale.ROOT,"{\"bit_exact_samples\":%d,\"old_median_ns\":%.3f,\"new_median_ns\":%.3f,\"speedup\":%.4f}%n",n,a[4],b[4],a[4]/b[4]);
 }
}
