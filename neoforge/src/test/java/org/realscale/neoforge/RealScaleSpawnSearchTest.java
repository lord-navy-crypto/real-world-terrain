package org.realscale.neoforge;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import java.nio.file.Files;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

final class RealScaleSpawnSearchTest {
 @Test void settingsPersistence(@TempDir Path dir)throws Exception {
  Path p=dir.resolve("spawn.properties");
  assertEquals(RealScaleSpawnConfig.DEFAULT,RealScaleSpawnConfig.read(p));
  var c=new RealScaleSpawnConfig(true,1200);c.save(p);assertEquals(c,RealScaleSpawnConfig.read(p));
  Files.writeString(p,"mode=altitude\naltitude=99999\n");assertEquals(RealScaleSpawnConfig.DEFAULT,RealScaleSpawnConfig.read(p));
  assertThrows(IllegalArgumentException.class,()->new RealScaleSpawnConfig(true,-1));
 }
 @Test void seaRelativeAndBounded(){
  assertEquals(1500,RealScaleSpawnSearch.target(1500,63,2032));
  assertEquals(3800,RealScaleSpawnSearch.target(3800,-1905,2032));
  for(int sea:new int[]{63,-1905}){
   AtomicInteger calls=new AtomicInteger();
   var sites=RealScaleSpawnSearch.search(0,0,sea,500,(x,z)->{calls.incrementAndGet();return sea+Math.abs(x)/2;});
   assertFalse(sites.isEmpty());assertTrue(calls.get()<=RealScaleSpawnSearch.MAX_PROBES);
   assertTrue(sites.size()<=RealScaleSpawnSearch.FINALISTS);
   assertTrue(Math.abs(sites.get(0).altitude()-500)<=16);
   assertEquals(sites,RealScaleSpawnSearch.search(0,0,sea,500,(x,z)->sea+Math.abs(x)/2));
  }
 }
 @Test void unavailableOrUnreachable(){
  assertTrue(RealScaleSpawnSearch.search(0,0,63,500,(x,z)->null).isEmpty());
  assertTrue(RealScaleSpawnSearch.search(0,0,63,500,(x,z)->62).isEmpty());
  var sites=RealScaleSpawnSearch.search(0,0,63,3800,(x,z)->200);
  assertEquals(137,sites.get(0).altitude());assertEquals(3663,RealScaleSpawnSearch.error(137,3800));
 }
}
