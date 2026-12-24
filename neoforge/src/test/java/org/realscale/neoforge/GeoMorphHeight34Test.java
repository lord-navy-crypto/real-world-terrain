package org.realscale.neoforge;
import org.junit.jupiter.api.Test;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;

class GeoMorphHeight34Test {
 @Test void everyShippedExtendedNoiseSettingUsesHeightGuard() throws Exception {
  Path dir=Path.of("src/main/resources/data/realscale/worldgen/noise_settings");
  int extended=0;
  try(var paths=Files.list(dir)){
   for(var p:paths.filter(x->x.toString().endsWith(".json")).toList()){
    var d=JsonParser.parseString(Files.readString(p)).getAsJsonObject();
    var n=d.getAsJsonObject("noise");
    String id="realscale:"+p.getFileName().toString().replace(".json","");
    boolean expected=n.get("min_y").getAsInt()==ExtendedVerticalMath.MIN_Y
       &&n.get("height").getAsInt()==ExtendedVerticalMath.HEIGHT
       &&d.get("sea_level").getAsInt()==ExtendedVerticalMath.SEA_LEVEL;
    assertEquals(expected,ExtendedVerticalMath.isSettingsId(id),id);
    if(expected)extended++;
   }
  }
  assertTrue(extended>=13);
  assertFalse(ExtendedVerticalMath.isSettingsId("foreign:geomorph_120_hydrology_v5_extended"));
 }
}
