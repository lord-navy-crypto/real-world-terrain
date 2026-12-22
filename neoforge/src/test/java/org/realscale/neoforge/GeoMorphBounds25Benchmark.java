package org.realscale.neoforge;
import java.util.*;
public class GeoMorphBounds25Benchmark{
 static volatile long sink;
 static long run(boolean old,int pattern,int n){
  Random r=new Random(42);long sum=0;
  for(int i=0;i<n;i++){
   int x,z;
   if(pattern==0){x=(i/48)%48*16+(i/2304)%5*1536;z=i%48*16;}
   else if(pattern==1){x=(i/64)%48*16;z=(i/64/48)%48*16;}
   else {x=r.nextInt(200000)-100000;z=r.nextInt(200000)-100000;}
   long m=old?GeoMorphCave24Reference.componentMaskForColumn(x,z):GrandOverworldCaveNetwork.componentMaskForColumn(x,z);
   sum+=m;
  }
  return sum;
 }
 public static void main(String[] args){
  Random r=new Random(25);
  for(int i=0;i<300000;i++){int x=r.nextInt(200000)-100000,z=r.nextInt(200000)-100000;long a=GeoMorphCave24Reference.componentMaskForColumn(x,z),b=GrandOverworldCaveNetwork.componentMaskForColumn(x,z);if(a!=b)throw new AssertionError(x+","+z);}
  System.out.println("300000 exact masks PASS");
  for(int p=0;p<3;p++){int n=p==2?80000:1000000;for(int k=0;k<7;k++){long t=System.nanoTime(),a=run(true,p,n),u=System.nanoTime(),b=run(false,p,n),v=System.nanoTime();if(a!=b)throw new AssertionError();sink=a;System.out.printf("pattern %d %.3f -> %.3f ms%n",p,(u-t)*1e-6,(v-u)*1e-6);}}
 }
}

