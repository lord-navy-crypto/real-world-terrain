package org.realscale.neoforge;
import java.util.*;
public class GeoMorphSystem27Benchmark {
 static volatile double sink;
 static double cave(boolean old,int mode){
  double sum=0;
  for(int c=0;c<4;c++)for(int a=0;a<48;a++)for(int b=0;b<48;b++)for(int k=0;k<64;k++){
   int x=c*768+a*16,z=-c*768+b*16,y=k*24;
   if(mode==1){x=c*768+b*16;z=-c*768+k%48*16;y=a*32;}
   int m=old?GeoMorphCaveV2Reference27.componentMaskForColumn(x,z):GrandOverworldCaveDesignV2.componentMaskForColumn(x,z);
   boolean hit=old?GeoMorphCaveV2Reference27.mayTouchColumn(x,y,z,m):GrandOverworldCaveDesignV2.mayTouchColumn(x,y,z,m);
   if(hit){double v=Math.sin(x*.03+y*.01+z*.04);sum+=old?GeoMorphCaveV2Reference27.strengthFromColumn(x,z,x+v*6,y+v*2,z-v*5,m):GrandOverworldCaveDesignV2.strengthFromColumn(x,z,x+v*6,y+v*2,z-v*5,m);}
  }return sum;
 }
 static long key(int x,int y,int z){return ((long)x&0x3ffffffL)<<38|((long)z&0x3ffffffL)<<12|((long)y&0xfffL);}
 static int value(long k){return (int)(k^(k>>>32));}
 static long[] keys(int mode){long[] a=new long[500000];Random r=new Random(27);for(int i=0;i<a.length;i++){
   int x,z,y;
   if(mode==0){int j=i%8192; x=j%32;z=(j/32)%32;y=j/1024; x+=(i/8192)%4*4;}
   else if(mode==1){int j=i/5; x=j%32+(i%5==1?1:i%5==2?-1:0);z=(j/32)%32+(i%5==3?1:i%5==4?-1:0); y=(j/1024)%64;}
   else{x=r.nextInt(64)-32;z=r.nextInt(64)-32;y=r.nextInt(16);}
   a[i]=key(x,y,z);
  }return a;}
 static int biomes(boolean old,long[] keys){int miss=0;var a=new GeoMorphBiomeCacheReference27<Integer>(2048);var b=new QuartBiomeResultCache<Integer>(2048);
  for(long k:keys){Integer v=old?a.get(k):b.get(k);int expected=value(k);if(v==null){miss++;if(old)a.put(k,expected);else b.put(k,expected);}else if(v!=expected)throw new AssertionError();}return miss;
 }
 public static void main(String[] args){
  Random r=new Random(27);
  for(int i=0;i<160000;i++){int x=r.nextInt(60000000)-30000000,z=r.nextInt(60000000)-30000000,y=r.nextInt(1610)-5;int a=GeoMorphCaveV2Reference27.componentMaskForColumn(x,z),b=GrandOverworldCaveDesignV2.componentMaskForColumn(x,z);if(a!=b||GeoMorphCaveV2Reference27.mayTouchColumn(x,y,z,a)!=GrandOverworldCaveDesignV2.mayTouchColumn(x,y,z,b))throw new AssertionError();}
  for(int mode=0;mode<2;mode++){for(int i=0;i<3;i++){sink=cave(true,mode);sink=cave(false,mode);}for(int i=0;i<6;i++){boolean first=i%2==0;long t=System.nanoTime();double a=cave(first,mode);long u=System.nanoTime();double b=cave(!first,mode);long v=System.nanoTime();if(Double.doubleToLongBits(a)!=Double.doubleToLongBits(b))throw new AssertionError();System.out.printf("cave %d %.3f %.3f%n",mode,(first?u-t:v-u)*1e-6,(first?v-u:u-t)*1e-6);}}
  for(int mode=0;mode<3;mode++){long[] k=keys(mode);for(int i=0;i<3;i++){biomes(true,k);biomes(false,k);}for(int i=0;i<6;i++){boolean first=i%2==0;long t=System.nanoTime();int a=biomes(first,k);long u=System.nanoTime();int b=biomes(!first,k);long v=System.nanoTime();System.out.printf("biome %d %.3f %.3f misses %d %d%n",mode,(first?u-t:v-u)*1e-6,(first?v-u:u-t)*1e-6,first?a:b,first?b:a);}}
 }
}
