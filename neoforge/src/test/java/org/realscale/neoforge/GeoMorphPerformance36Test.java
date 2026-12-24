package org.realscale.neoforge;
import org.junit.jupiter.api.Test;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

class GeoMorphPerformance36Test {
 @Test void coalescesConcurrentMissesAndEvicts() throws Exception{
  var cache=new GeoMorphSingleFlight36<Integer>(2);
  var calls=new AtomicInteger();
  var ready=new CountDownLatch(8);var start=new CountDownLatch(1);
  try(var workers=Executors.newFixedThreadPool(8)){
   var futures=new java.util.ArrayList<Future<Integer>>();
   for(int i=0;i<8;i++)futures.add(workers.submit(()->{
    ready.countDown();start.await();
    return cache.get(7,()->{calls.incrementAndGet();try{Thread.sleep(20);}catch(InterruptedException e){Thread.currentThread().interrupt();throw new RuntimeException(e);}return 13;});
   }));
   assertTrue(ready.await(3,TimeUnit.SECONDS));start.countDown();
   for(var f:futures)assertEquals(13,f.get(3,TimeUnit.SECONDS));
  }
  assertEquals(1,calls.get());
  cache.get(8,()->8);cache.get(9,()->9);assertEquals(2,cache.size());
  assertEquals(14,cache.get(7,()->{calls.incrementAndGet();return 14;}));
  assertEquals(2,calls.get());
  assertThrows(IllegalStateException.class,()->cache.get(10,()->{throw new IllegalStateException();}));
  assertEquals(10,cache.get(10,()->10));
 }
 @Test void sharedHydrologyPlanSameIdentity() throws Exception{
   var calls=new AtomicInteger();var e=new GeoMorphHydrology31.Engine((x,z)->{calls.incrementAndGet();return 4000+x/128.;});
   var ready=new CountDownLatch(4);var start=new CountDownLatch(1);
   try(var workers=Executors.newFixedThreadPool(4)){
    var futures=new java.util.ArrayList<Future<GeoMorphHydrology31.Plan>>();
    for(int i=0;i<4;i++)futures.add(workers.submit(()->{ready.countDown();start.await();return e.plan(0,0);}));
    assertTrue(ready.await(3,TimeUnit.SECONDS));start.countDown();
    var first=futures.get(0).get(10,TimeUnit.SECONDS);
    for(var f:futures)assertSame(first,f.get(10,TimeUnit.SECONDS));
   }
   var referenceCalls=new AtomicInteger();var reference=new GeoMorphHydrology31.Engine((x,z)->{referenceCalls.incrementAndGet();return 4000+x/128.;});
   reference.plan(0,0);assertEquals(referenceCalls.get(),calls.get());
 }
 @Test void columnBandNeverLeaksAcrossTileCollision(){
   var memo=new GeoMorphColumnMemo(4);
   assertFalse(memo.lookup(-1,-1));memo.store(2.0,0x123456789abcdef0L);
   assertTrue(memo.lookup(-1,-1));assertEquals(0x123456789abcdef0L,memo.band());
   assertFalse(memo.lookup(-2,-1));memo.store(3.0,0);
   assertTrue(memo.lookup(-2,-1));assertEquals(0L,memo.band());
   for(int i=0;i<100;i++){memo.lookup(i*16,0);memo.store(4.0,0);}
   assertFalse(memo.lookup(-1,-1));memo.store(5.0,0);assertEquals(0L,memo.band());
 }
}
