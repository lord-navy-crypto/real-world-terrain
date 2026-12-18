package org.realscale.neoforge;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.*;
import java.util.Properties;

/** Process-local preference for initial spawn of NEW RealScale worlds only.
 * Dedicated servers own their own config; clients never send spawn requests. */
public record RealScaleSpawnConfig(boolean targeted,int altitude) {
    public static final int MAX_ALTITUDE=3800;
    public static final RealScaleSpawnConfig DEFAULT=new RealScaleSpawnConfig(false,250);
    public static final Path PATH=Path.of("config","realscale-spawn.properties");
    public RealScaleSpawnConfig {
        if(altitude<0||altitude>MAX_ALTITUDE)throw new IllegalArgumentException("altitude outside 0..3800");
    }
    public static RealScaleSpawnConfig read(){return read(PATH);}
    static RealScaleSpawnConfig read(Path path){
        if(!Files.exists(path))return DEFAULT;
        try(Reader r=Files.newBufferedReader(path)){
            Properties p=new Properties();p.load(r);
            String mode=p.getProperty("mode","random");
            if(!mode.equals("random")&&!mode.equals("altitude"))throw new IllegalArgumentException("unknown mode");
            return new RealScaleSpawnConfig(mode.equals("altitude"),Integer.parseInt(p.getProperty("altitude","250")));
        }catch(IOException|IllegalArgumentException e){
            System.err.println("[RealScale] Invalid spawn preferences; using default: "+e.getMessage());
            return DEFAULT;
        }
    }
    public void save() throws IOException {save(PATH);}
    void save(Path path) throws IOException {
        Path absolute=path.toAbsolutePath(),dir=absolute.getParent();
        Files.createDirectories(dir);
        Path tmp=Files.createTempFile(dir,"realscale-spawn-",".tmp");
        try{
            Properties p=new Properties();p.setProperty("mode",targeted?"altitude":"random");p.setProperty("altitude",Integer.toString(altitude));
            try(Writer w=Files.newBufferedWriter(tmp)){p.store(w,"RealScale initial spawn preference (sea-relative game blocks)");}
            try{Files.move(tmp,absolute,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}
            catch(AtomicMoveNotSupportedException e){Files.move(tmp,absolute,StandardCopyOption.REPLACE_EXISTING);}
        }finally{Files.deleteIfExists(tmp);}
    }
}
