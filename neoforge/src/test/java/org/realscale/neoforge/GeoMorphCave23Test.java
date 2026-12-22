package org.realscale.neoforge;
import java.util.Random;
import org.junit.jupiter.api.Test;
class GeoMorphCave23Test {
 static void eq(double a,double b){if(Double.doubleToLongBits(a)!=Double.doubleToLongBits(b))throw new AssertionError(a+" != "+b);}
 static double sample(int x,int y,int z,double frac,double shift,boolean refined){
   long mask=refined?GrandOverworldCaveNetwork.componentMaskForColumnAtHeight(x,y,z):GrandOverworldCaveNetwork.componentMaskForColumn(x,z);
   return mask==0?0:GrandOverworldCaveNetwork.strengthFromColumnWithMask(x,z,x+shift*6,y+frac+shift*2,z-shift*5,mask);
 }
 @Test void verticalPruningPreservesExactStrength(){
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

 }

 @Test void regionBoundaryFallbackAndNoStaleBandState(){
   for(int gx=-8;gx<=8;gx++)for(int gz=-8;gz<=8;gz++){
     int x=gx*768,z=gz*768+300;
     if(GrandOverworldCaveNetwork.componentMaskForColumnAtHeight(x,450,z)!=-1L)
       throw new AssertionError("cell boundary sentinel lost");
     for(int i=0;i<40;i++){
       int a=x+8+i*17,b=z-128+i*5,y=16+i*40;
       long old=GrandOverworldCaveNetwork.componentMaskForColumn(a,b);
       long now=GrandOverworldCaveNetwork.componentMaskForColumnAtHeight(a,y,b);
       if((now&~old)!=0)throw new AssertionError("refinement added candidate");
       eq(sample(a,y,b,.5,-1,false),sample(a,y,b,.5,-1,true));
     }
   }
 }
}
