package org.realscale.neoforge;
import java.util.Random;
public class GeoMorphCave23Benchmark {
 static volatile double sink;
 static void eq(double a,double b){if(Double.doubleToLongBits(a)!=Double.doubleToLongBits(b))throw new AssertionError(a+" != "+b);}
 static double sample(int x,int y,int z,double frac,double shift,boolean refined){
   long mask=refined?GrandOverworldCaveNetwork.componentMaskForColumnAtHeight(x,y,z):GrandOverworldCaveNetwork.componentMaskForColumn(x,z);
   return mask==0?0:GrandOverworldCaveNetwork.strengthFromColumnWithMask(x,z,x+shift*6,y+frac+shift*2,z-shift*5,mask);
 }
 static void verify(){
   Random r=new Random(23);int[] edges={0,1,5,6,7,8,383,760,761,762,763,767};
   for(int i=0;i<600000;i++){
     int x=r.nextInt(200000)-100000,z=r.nextInt(200000)-100000,y=r.nextInt(1850)-60;
     if(i%3==0){x=Math.floorDiv(x,768)*768+edges[i%edges.length];z=Math.floorDiv(z,768)*768+edges[(i/3)%edges.length];}
     double f=r.nextDouble(),shift=i%5==0?-1:i%5==1?1:r.nextDouble()*2-1;
     eq(sample(x,y,z,f,shift,false),sample(x,y,z,f,shift,true));
   }
   for(int x=-800;x<=800;x+=37)for(int z=-800;z<=800;z+=43)for(int y=-43;y<=1703;y+=16){
     eq(sample(x,y,z,.999,1,false),sample(x,y,z,.999,1,true));
   }
   System.out.println("CAVE_PARITY_PASS random=600000 plus structured boundary sweep");
 }
 record Result(double sum,int candidates,int calls){}
 static Result run(boolean refined){
   double sum=0;int n=0,c=0;
   for(int region=0;region<5;region++)
    for(int x=region*1536;x<region*1536+768;x+=16)
     for(int z=region*-768;z<region*-768+768;z+=16)
      for(int y=-40;y<1700;y+=12){
       long mask=refined?GrandOverworldCaveNetwork.componentMaskForColumnAtHeight(x,y,z):GrandOverworldCaveNetwork.componentMaskForColumn(x,z);
       if(mask!=0){c++; double shift=Math.sin(x*.03+y*.01+z*.04);sum+=GrandOverworldCaveNetwork.strengthFromColumnWithMask(x,z,x+shift*6,y+shift*2,z-shift*5,mask);}
       n++;
      }
    return new Result(sum,c,n);
 }
 public static void main(String[] args){verify();for(int i=0;i<2;i++){sink=run(false).sum;sink=run(true).sum;}for(int i=0;i<5;i++){long t=System.nanoTime();var a=run(false);long u=System.nanoTime();var b=run(true);long v=System.nanoTime();eq(a.sum,b.sum);System.out.printf("old %.3f ms new %.3f ms candidates %d -> %d of %d checksum %.8f%n",(u-t)*1e-6,(v-u)*1e-6,a.candidates,b.candidates,a.calls,a.sum);}}
}
