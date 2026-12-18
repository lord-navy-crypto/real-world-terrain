package org.realscale.neoforge;
import java.util.*;
public class TransitionBenchmark {
 static double reference(double[] w,double[] h,int[] g){
  double mass=0,value=0;
  for(int i=0;i<4;i++)if(w[i]>0){mass+=w[i];value+=w[i]*h[i];}
  for(int i=0;i<4;i++)if(w[i]>0)for(int j=i+1;j<4;j++)if(w[j]>0&&g[i]!=g[j]){
   double contrast=h[i]-h[j],gentleContrast=Math.sqrt(contrast*contrast+64)-8;
   double bridge=.5*(h[i]+h[j])-GeoMorphSmoothTransition.reliefReduction(g[i],g[j])*gentleContrast;
   double m=4*w[i]*w[j]*(.35+.65*(1-GeoMorphTransitionRules.compatibility(g[i],g[j])));
   mass+=m;value+=m*bridge;
  }return value/mass;
 }
 static volatile double blackhole;
 static double run(boolean optimized,double[][] w,double[][] h,int[][] g,int reps){
  long start=System.nanoTime();double s=0;
  for(int j=0;j<reps;j++)for(int i=0;i<w.length;i++)
   s+=optimized?GeoMorphSmoothTransition.blend(w[i],h[i],g[i]):reference(w[i],h[i],g[i]);
  blackhole=s;return (System.nanoTime()-start)/(double)(w.length*reps);
 }
 public static void main(String[] args){
  var r=new Random(312);int n=8192;double[][] w=new double[n][4],h=new double[n][4];int[][] g=new int[n][4];
  for(int i=0;i<n;i++){
   GeoMorphSmoothTransition.weights(r.nextDouble(),r.nextDouble(),w[i]);
   for(int j=0;j<4;j++){h[i][j]=r.nextDouble()*1650-10;g[i][j]=r.nextInt(12);}
   if(Double.doubleToLongBits(reference(w[i],h[i],g[i]))!=Double.doubleToLongBits(GeoMorphSmoothTransition.blend(w[i],h[i],g[i])))throw new AssertionError("not bit exact");
  }
  for(int i=0;i<4;i++){run(false,w,h,g,40);run(true,w,h,g,40);}
  double[] old=new double[7],now=new double[7];
  for(int i=0;i<7;i++){if(i%2==0){old[i]=run(false,w,h,g,128);now[i]=run(true,w,h,g,128);}else{now[i]=run(true,w,h,g,128);old[i]=run(false,w,h,g,128);}}
  Arrays.sort(old);Arrays.sort(now);
  System.out.printf(Locale.ROOT,"{\"bit_exact_samples\":%d,\"reference_median_ns\":%.3f,\"optimized_median_ns\":%.3f,\"speedup\":%.4f}%n",n,old[3],now[3],old[3]/now[3]);
 }
}
