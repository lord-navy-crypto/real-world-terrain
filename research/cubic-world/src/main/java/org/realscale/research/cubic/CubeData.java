package org.realscale.research.cubic;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HexFormat;

/** Immutable synthetic block-id cube; uniform data needs one byte, not 4096. */
public final class CubeData {
    private final byte uniform;
    private final byte[] dense;
    private CubeData(byte uniform, byte[] dense){this.uniform=uniform;this.dense=dense;}
    public static CubeData uniform(byte id){return new CubeData(id,null);}
    public static CubeData from(byte[] values) {
        if(values.length!=CubeKey.VOLUME)throw new IllegalArgumentException("cube size");
        byte first=values[0];
        for(byte b:values)if(b!=first)return new CubeData((byte)0,values.clone());
        return uniform(first);
    }
    public boolean isUniform(){return dense==null;}
    public int encodedSize(){return isUniform()?1:CubeKey.VOLUME;}
    public byte at(int x,int y,int z){return atIndex(CubeKey.index(x,y,z));}
    public byte atIndex(int i) {
        if(i<0||i>=CubeKey.VOLUME)throw new IndexOutOfBoundsException();
        return dense==null?uniform:dense[i];
    }
    public byte[] toArray(){
        if(dense!=null)return dense.clone();
        byte[] result=new byte[CubeKey.VOLUME];Arrays.fill(result,uniform);return result;
    }
    public CubeData withBlock(int x,int y,int z,byte block){
        int i=CubeKey.index(x,y,z);
        if(atIndex(i)==block)return this;
        byte[] data=toArray();data[i]=block;return from(data);
    }
    /** Exact canonical semantic digest independent of compact representation. */
    public String digest(){
        try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(toArray()));}
        catch(NoSuchAlgorithmException impossible){throw new AssertionError(impossible);}
    }
}
