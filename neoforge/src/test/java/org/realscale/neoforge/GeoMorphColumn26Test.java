package org.realscale.neoforge;

import java.util.Random;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;

class GeoMorphColumn26Test {
    static void check(int x,int y,int z,double f,double shift){
        long a=GeoMorphCave25Reference.componentMaskForColumn(x,z);
        long b=GrandOverworldCaveNetwork.componentMaskForColumn(x,z);
        if(a!=b)throw new AssertionError("horizontal mask "+x+","+z);
        long ha=GeoMorphCave25Reference.componentMaskForColumnAtHeight(x,y,z);
        long hb=GrandOverworldCaveNetwork.componentMaskForColumnAtHeight(x,y,z);
        if(ha!=hb)throw new AssertionError("height mask "+x+","+y+","+z);
        double wx=x+shift*6,wy=y+f+shift*2,wz=z-shift*5;
        double va=ha==0?0:GeoMorphCave25Reference.strengthFromColumnWithMask(x,z,wx,wy,wz,ha);
        double vb=hb==0?0:GrandOverworldCaveNetwork.strengthFromColumnWithMask(x,z,wx,wy,wz,hb);
        if(Double.doubleToLongBits(va)!=Double.doubleToLongBits(vb))
            throw new AssertionError("strength "+x+","+y+","+z);
    }
    @Test void hotAndColdRegionsPreserveMasksAndStrength(){
        Random r=new Random(25);
        for(int i=0;i<100000;i++){
            int x=r.nextInt(60000000)-30000000,z=r.nextInt(60000000)-30000000;
            check(x,r.nextInt(1900)-60,z,r.nextDouble(),r.nextDouble()*2-1);
        }
        // Dense raster crossing both positive and negative region boundaries,
        // many more columns than the old two-way cache can retain.
        for(int gx=-3;gx<=3;gx++)for(int gz=-3;gz<=3;gz++)
            for(int ix=0;ix<768;ix+=13)for(int iz=0;iz<768;iz+=11)
                check(gx*768+ix,r.nextInt(1900)-60,gz*768+iz,r.nextDouble(),(ix&1)==0?1:-1);
    }
    @Test void evictionAndParallelWorkersPreserveExactOutput() throws Exception{
        try(ExecutorService pool=Executors.newFixedThreadPool(4)){
            var jobs=new java.util.ArrayList<Future<?>>();
            for(int worker=0;worker<4;worker++){
                final int seed=worker;
                jobs.add(pool.submit(()->{
                    Random r=new Random(seed);
                    int[] edges={0,1,5,6,7,8,383,760,761,762,763,767};
                    for(int i=0;i<25000;i++){
                        int gx=(i/80)%23-11,gz=(i/80/23)%17-8;
                        int x=gx*768+(i%7==0?edges[i%edges.length]:r.nextInt(768));
                        int z=gz*768+(i%11==0?edges[i%edges.length]:r.nextInt(768));
                        check(x,r.nextInt(1900)-60,z,r.nextDouble(),r.nextDouble()*2-1);
                    }
                }));
            }
            for(Future<?> job:jobs)job.get();
        }
    }
    @Test void verticalHitsAndWarpFallbackMatchReference(){
        Random r=new Random(26);
        int[] edges={0,1,5,6,7,8,383,760,761,762,763,767};
        for(int k=0;k<1200;k++){
            int gx=r.nextInt(2000)-1000,gz=r.nextInt(2000)-1000;
            int x=gx*768+(k%3==0?edges[k%edges.length]:r.nextInt(768));
            int z=gz*768+(k%3==1?edges[k%edges.length]:r.nextInt(768));
            for(int y=-40;y<=1702;y+=8){
                // No preliminary column query: exercise exact recent hit directly.
                long a=GeoMorphCave25Reference.componentMaskForColumnAtHeight(x,y,z);
                long b=GrandOverworldCaveNetwork.componentMaskForColumnAtHeight(x,y,z);
                if(a!=b)throw new AssertionError("vertical mask");
                double shift=r.nextDouble()*2-1;
                double wx=x+shift*6,wy=y+shift*2,wz=z-shift*5;
                compare(x,z,wx,wy,wz,a,b);
                if(y%40==0){
                    compare(x,z,x+8,wy,z-7,a,b);
                    compare(x,z,x+768,wy,z-768,a,b);
                    compare(x,z,Double.NaN,wy,wz,a,b);
                    // Switch region between mask and strength; caller's mask remains valid.
                    GeoMorphCave25Reference.componentMaskForColumn(x+4096,z-4096);
                    GrandOverworldCaveNetwork.componentMaskForColumn(x+4096,z-4096);
                    compare(x,z,wx,wy,wz,a,b);
                }
            }
        }
    }
    static void compare(int x,int z,double wx,double wy,double wz,long a,long b){
        double va=GeoMorphCave25Reference.strengthFromColumnWithMask(x,z,wx,wy,wz,a);
        double vb=GrandOverworldCaveNetwork.strengthFromColumnWithMask(x,z,wx,wy,wz,b);
        if(Double.doubleToLongBits(va)!=Double.doubleToLongBits(vb))throw new AssertionError("warp fallback");
    }
}
