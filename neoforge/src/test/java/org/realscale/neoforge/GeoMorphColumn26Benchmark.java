package org.realscale.neoforge;
import java.util.*;
public class GeoMorphColumn26Benchmark {
 static volatile double sink;
 static double run(boolean old,int mode){
  double sum=0;
  for(int cell=0;cell<5;cell++)
   for(int a=0;a<48;a++)for(int b=0;b<48;b++)
    for(int iy=0;iy<64;iy++){
     int x=cell*1536+a*16,z=-cell*768+b*16,y=-40+iy*24;
     if(mode==1){x=cell*1536+b*16;z=-cell*768+iy%48*16;y=-40+a*32;}
     long mask=old?GeoMorphCave25Reference.componentMaskForColumnAtHeight(x,y,z):GrandOverworldCaveNetwork.componentMaskForColumnAtHeight(x,y,z);
     if(mask!=0){double shift=Math.sin(x*.03+y*.01+z*.04);sum+=old?GeoMorphCave25Reference.strengthFromColumnWithMask(x,z,x+shift*6,y+shift*2,z-shift*5,mask):GrandOverworldCaveNetwork.strengthFromColumnWithMask(x,z,x+shift*6,y+shift*2,z-shift*5,mask);}
    }
  return sum;
 }
 public static void main(String[] args){
  for(int mode=0;mode<2;mode++){
   for(int k=0;k<3;k++){sink=run(true,mode);sink=run(false,mode);}
   for(int k=0;k<6;k++){
    boolean oldFirst=k%2==0;
    long t=System.nanoTime();double a=run(oldFirst,mode);long u=System.nanoTime();double b=run(!oldFirst,mode);long v=System.nanoTime();
    if(Double.doubleToLongBits(a)!=Double.doubleToLongBits(b))throw new AssertionError();
    double old=(oldFirst?u-t:v-u)*1e-6,now=(oldFirst?v-u:u-t)*1e-6;
    System.out.printf("full mode %d old %.3f now %.3f checksum %.6f%n",mode,old,now,a);
   }
  }
 }
}


