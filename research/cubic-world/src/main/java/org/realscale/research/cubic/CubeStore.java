package org.realscale.research.cubic;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.zip.CRC32C;

/**
 * Disposable research sidecar, one record per cube. No .mca access, no
 * conversion, no production durability claim. Single cooperating writer lock,
 * bounded decoding, checked identity/CRC and atomic replacement.
 */
public final class CubeStore implements CubePersistence,AutoCloseable {
    private static final int MAGIC=0x52534342, VERSION=1, MAX_BYTES=8192;
    public record Identity(UUID world,long seed,String generator) {
        public Identity {
            Objects.requireNonNull(world);Objects.requireNonNull(generator);
            if(!generator.matches("[a-zA-Z0-9_.-]{1,96}"))throw new IllegalArgumentException("generator id");
        }
        String manifest(){return world+"\n"+seed+"\n"+generator+"\n";}
    }
    private final Path root;
    private final Identity identity;
    private final FileChannel lockChannel;
    private final FileLock lock;
    private boolean closed;

    public CubeStore(Path root,Identity identity) throws IOException {
        this.root=root.toAbsolutePath();this.identity=Objects.requireNonNull(identity);
        Files.createDirectories(this.root);
        // Avoid even touching known native worlds.
        if(Files.exists(this.root.resolve("level.dat"))||Files.exists(this.root.resolve("region")))
            throw new IOException("refusing native Minecraft world directory");
        lockChannel=FileChannel.open(this.root.resolve(".cube-research.lock"),
                StandardOpenOption.CREATE,StandardOpenOption.WRITE);
        FileLock acquired=null;
        try {
            acquired=lockChannel.tryLock();
            if(acquired==null)throw new IOException("sidecar already locked");
            Path manifest=this.root.resolve("cube-research.identity");
            byte[] expected=identity.manifest().getBytes(StandardCharsets.UTF_8);
            if(Files.exists(manifest)) {
                if(!java.util.Arrays.equals(expected,readBounded(manifest)))throw new IOException("wrong world/seed/generator");
            } else {
                // Do not adopt records whose identity manifest disappeared.
                if(Files.exists(this.root.resolve("cubes")))throw new IOException("missing existing sidecar manifest");
                atomicWrite(manifest,expected);
            }
        } catch(IOException|RuntimeException failure) {
            if(acquired!=null)acquired.release();
            lockChannel.close();throw failure;
        }
        lock=acquired;
    }
    private void checkOpen(){if(closed)throw new IllegalStateException("store closed");}
    public Path location(CubeKey key) {
        return root.resolve("cubes").resolve(sha(key.dimension())).resolve(key.x()+"_"+key.y()+"_"+key.z()+".rsc");
    }
    private static String sha(String s) {
        try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));}
        catch(NoSuchAlgorithmException e){throw new AssertionError(e);}
    }
    @Override public synchronized Optional<Saved> read(CubeKey key)throws IOException {
        checkOpen();Path file=location(key);
        // Missing is distinct from permission failures, corrupt bytes or IO errors.
        try{return Optional.of(decode(key,readBounded(file)));}
        catch(java.nio.file.NoSuchFileException absent){return Optional.empty();}
    }
    /** Never overwrite edited data or silently accept a different seed output. */
    @Override public synchronized Saved writeGenerated(CubeKey key,CubeData data)throws IOException {
        checkOpen();Objects.requireNonNull(data);
        var old=read(key);
        if(old.isPresent()) {
            Saved saved=old.get();
            if(!saved.edited()&&!saved.data().digest().equals(data.digest()))
                throw new IOException("non-deterministic generated contents");
            return saved;
        }
        Saved result=new Saved(0,data);atomicWrite(location(key),encode(key,result));return result;
    }
    /** Compare-and-set revision; failed/stale edits cannot overwrite saved blocks. */
    @Override public synchronized Saved writeEdit(CubeKey key,long expectedRevision,CubeData data)throws IOException {
        checkOpen();
        Saved old=read(key).orElseThrow(()->new IOException("cannot edit absent cube"));
        if(old.revision()!=expectedRevision)throw new IOException("stale edit revision");
        Saved result=new Saved(Math.incrementExact(expectedRevision),data);
        atomicWrite(location(key),encode(key,result));return result;
    }
    private byte[] encode(CubeKey key,Saved saved)throws IOException {
        var buffer=new ByteArrayOutputStream();
        try(var out=new DataOutputStream(buffer)) {
            out.writeInt(MAGIC);out.writeInt(VERSION);
            out.writeUTF(identity.manifest());out.writeUTF(key.dimension());
            out.writeInt(key.x());out.writeInt(key.y());out.writeInt(key.z());
            out.writeLong(saved.revision());
            out.writeBoolean(saved.data().isUniform());
            if(saved.data().isUniform())out.writeByte(saved.data().atIndex(0));
            else out.write(saved.data().toArray());
            out.flush();
            CRC32C crc=new CRC32C();crc.update(buffer.toByteArray());out.writeInt((int)crc.getValue());
        }
        return buffer.toByteArray();
    }
    private Saved decode(CubeKey key,byte[] bytes)throws IOException {
        if(bytes.length<4)throw new IOException("truncated cube record");
        int length=bytes.length-4;CRC32C crc=new CRC32C();crc.update(bytes,0,length);
        if((int)crc.getValue()!=ByteBuffer.wrap(bytes,length,4).getInt())throw new IOException("cube CRC mismatch");
        try(var in=new DataInputStream(new ByteArrayInputStream(bytes,0,length))) {
            if(in.readInt()!=MAGIC||in.readInt()!=VERSION||!identity.manifest().equals(in.readUTF()))
                throw new IOException("unknown cube format/identity");
            if(!key.dimension().equals(in.readUTF())||key.x()!=in.readInt()||key.y()!=in.readInt()||key.z()!=in.readInt())
                throw new IOException("cube key mismatch");
            long revision=in.readLong();if(revision<0)throw new IOException("invalid revision");
            CubeData data;
            if(in.readBoolean())data=CubeData.uniform(in.readByte());
            else {
                byte[] raw=in.readNBytes(CubeKey.VOLUME);
                if(raw.length!=CubeKey.VOLUME)throw new IOException("truncated dense payload");
                data=CubeData.from(raw);
            }
            if(in.read()!=-1)throw new IOException("unexpected trailing record bytes");
            return new Saved(revision,data);
        }
    }
    private static byte[] readBounded(Path path)throws IOException {
        try(var in=Files.newInputStream(path)) {
            byte[] bytes=in.readNBytes(MAX_BYTES+1);
            if(bytes.length>MAX_BYTES)throw new IOException("oversize record");
            return bytes;
        }
    }
    private static void atomicWrite(Path target,byte[] bytes)throws IOException {
        Files.createDirectories(target.getParent());
        Path temp=Files.createTempFile(target.getParent(),".pending-",".tmp");
        try {
            try(var channel=FileChannel.open(temp,StandardOpenOption.WRITE)) {
                ByteBuffer b=ByteBuffer.wrap(bytes);while(b.hasRemaining())channel.write(b);
                channel.force(true);
            }
            // Fail rather than use a non-atomic fallback if the FS does not support this.
            Files.move(temp,target,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            // Directory fsync is best effort; full power-loss durability needs platform testing.
            try(var dir=FileChannel.open(target.getParent(),StandardOpenOption.READ)){dir.force(true);}
            catch(IOException|UnsupportedOperationException ignored){}
        } finally {Files.deleteIfExists(temp);}
    }
    @Override public synchronized void close()throws IOException {
        if(closed)return;closed=true;
        try{lock.release();}finally{lockChannel.close();}
    }
}
