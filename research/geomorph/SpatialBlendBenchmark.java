package org.realscale.neoforge;
import java.util.*;
public class SpatialBlendBenchmark {
 static final double[][] A=new double[12][12],B=new double[12][12];
 static{for(int i=0;i<12;i++)for(int j=0;j<12;j++){A[i][j]=GeoMorphSmoothTransition.reliefReduction(i,j);B[i][j]=.35+.65*(1-GeoMorphTransitionRules.compatibility(i,j));}}
 static double old(double[] w,double[] h,int[] g){
  double mass=0,value=0;
  for(int i=0;i<4;i++)if(w[i]>0){mass+=w[i];value+=w[i]*h[i];}
  for(int i=0;i<4;i++)if(w[i]>0)for(int j=i+1;j<4;j++)if(w[j]>0&&g[i]!=g[j]){
   double contrast=h[i]-h[j];double gentle=Math.sqrt(contrast*contrast+64)-8;
   double bridge=.5*(h[i]+h[j])-A[g[i]][g[j]]*gentle;
   double m=4*w[i]*w[j]*B[g[i]][g[j]];mass+=m;value+=m*bridge;
  }
  return value/mass;
 }
 static volatile double sink;
 static double run(boolean next,double[][] w,double[][] h,int[][] g){
  double s=0;long start=System.nanoTime();
  for(int n=0;n<180;n++)for(int i=0;i<w.length;i++)s+=next?GeoMorphSmoothTransition.blend(w[i],h[i],g[i]):old(w[i],h[i],g[i]);
  sink=s;return (System.nanoTime()-start)/(180.0*w.length);
 }
 public static void main(String[] args){
  int n=16384;Random r=new Random(20261218);double[][] w=new double[n][4],h=new double[n][4];int[][] g=new int[n][4];
  for(int i=0;i<n;i++){
   GeoMorphSmoothTransition.weights(i%23==0?0:r.nextDouble(),i%29==0?1:r.nextDouble(),w[i]);
   int group=r.nextInt(12);
   for(int j=0;j<4;j++){h[i][j]=r.nextDouble()*1400-10;g[i][j]=i%2==0?group:r.nextInt(12);}
   if(Double.doubleToLongBits(old(w[i],h[i],g[i]))!=Double.doubleToLongBits(GeoMorphSmoothTransition.blend(w[i],h[i],g[i])))throw new AssertionError(i);
  }
  for(int i=0;i<4;i++){run(false,w,h,g);run(true,w,h,g);}
  double[] a=new double[7],b=new double[7];
  for(int i=0;i<7;i++){if(i%2==0){a[i]=run(false,w,h,g);b[i]=run(true,w,h,g);}else{b[i]=run(true,w,h,g);a[i]=run(false,w,h,g);}}
  Arrays.sort(a);Arrays.sort(b);System.out.printf(Locale.ROOT,"{\"bit_exact_samples\":%d,\"old_ns\":%.3f,\"new_ns\":%.3f,\"speedup\":%.4f,\"homogeneous_fraction\":0.5}%n",n,a[3],b[3],a[3]/b[3]);
 }
}
