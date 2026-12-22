package org.realscale.neoforge;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class GeoMorphSystem27Test {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    static void parity(int x,int y,int z,double warp){
        int a=GeoMorphCaveV2Reference27.componentMaskForColumn(x,z);
        int b=GrandOverworldCaveDesignV2.componentMaskForColumn(x,z);
        check(a==b);
        boolean aa=GeoMorphCaveV2Reference27.mayTouchColumn(x,y,z,a);
        boolean bb=GrandOverworldCaveDesignV2.mayTouchColumn(x,y,z,b);
        check(aa==bb);
        double wx=x+warp*6,wy=y+warp*2,wz=z-warp*5;
        double va=GeoMorphCaveV2Reference27.strengthFromColumn(x,z,wx,wy,wz,a);
        double vb=GrandOverworldCaveDesignV2.strengthFromColumn(x,z,wx,wy,wz,b);
        check(Double.doubleToLongBits(va)==Double.doubleToLongBits(vb));
    }
    @Test void expandedCaveColdHotAndBoundaryParity() throws Exception{
        try(var pool=Executors.newFixedThreadPool(4)){
            var futures=new ArrayList<Future<?>>();
            for(int i=0;i<4;i++){
                final int seed=i;
                futures.add(pool.submit(()->{
                    Random r=new Random(seed+27);
                    for(int k=0;k<20000;k++)
                        parity(r.nextInt(60000000)-30000000,r.nextInt(1615)-8,
                                r.nextInt(60000000)-30000000,r.nextDouble()*2-1);
                    for(int k=0;k<30;k++){
                        int gx=seed*30+k-60,gz=k-15;
                        int x=gx*768+384,z=gz*768+384;
                        // Many nearby columns heat the same region and activate masks.
                        for(int j=0;j<50;j++){
                            int a=x+r.nextInt(768)-384,b=z+r.nextInt(768)-384;
                            for(int y=-4;y<=1604;y+=13)parity(a,y,b,(j&1)==0?1:-1);
                        }
                    }
                }));
            }
            for(Future<?> f:futures)f.get();
        }
    }
    @Test void biomeCacheKeysAndInvalidationRemainExact(){
        for(int slots:new int[]{16,512,2048}){
            var a=new QuartBiomeResultCache<Integer>(slots);
            var old=new GeoMorphBiomeCacheReference27<Integer>(slots);
            Random r=new Random(27);
            for(int i=0;i<200000;i++){
                long key=GeoMorphSystem27Benchmark.key(r.nextInt(80)-40,r.nextInt(1024)-512,r.nextInt(80)-40);
                if(i%3==0)key=GeoMorphSystem27Benchmark.key(i%8,i%31,(i/8)%8);
                int v=GeoMorphSystem27Benchmark.value(key);
                Integer x=a.get(key),y=old.get(key);
                check(x==null||x==v);check(y==null||y==v);
                a.put(key,v);old.put(key,v);check(a.get(key)==v);
                if(i%2048==0){a.clear();old.clear();check(a.get(key)==null&&old.get(key)==null);}
            }
            check(a.capacity()==slots);
        }
    }
    @Test void rayPatternReducesConflictMisses(){
        long[] keys=GeoMorphSystem27Benchmark.keys(1);
        check(GeoMorphSystem27Benchmark.biomes(false,keys)<GeoMorphSystem27Benchmark.biomes(true,keys));
    }
    @Test void diagnosticGateKeepsOneReportPerInterval() throws Exception{
        var gate=new DensityReportGate27();check(gate.tryAcquire(100));
        check(!gate.tryAcquire(101));check(!gate.tryAcquire(100+DensityReportGate27.INTERVAL_NANOS-1));
        long next=100+DensityReportGate27.INTERVAL_NANOS;
        AtomicInteger allowed=new AtomicInteger();
        try(var pool=Executors.newFixedThreadPool(4)){
            var futures=new ArrayList<Future<?>>();
            for(int i=0;i<20;i++)futures.add(pool.submit(()->{if(gate.tryAcquire(next))allowed.incrementAndGet();}));
            for(Future<?> f:futures)f.get();
        }
        check(allowed.get()==1);
        check(gate.tryAcquire(next+DensityReportGate27.INTERVAL_NANOS));
        var wrap=new DensityReportGate27();
        check(wrap.tryAcquire(Long.MAX_VALUE-100));
        check(!wrap.tryAcquire(Long.MIN_VALUE+100));
        check(wrap.tryAcquire(Long.MIN_VALUE+DensityReportGate27.INTERVAL_NANOS));
    }
}
