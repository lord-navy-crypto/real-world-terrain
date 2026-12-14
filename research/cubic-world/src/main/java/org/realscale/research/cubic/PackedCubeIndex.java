package org.realscale.research.cubic;

import java.util.OptionalLong;

/**
 * Optional DIMENSION-LOCAL primitive index for future fastutil maps.
 * 22 signed bits X, 22 Z, 20 Y. Minecraft's +/-30M block horizontal
 * domain fits; full signed-int block domain does not. No truncation fallback.
 */
public final class PackedCubeIndex {
    private static final int XZ=22,Y=20;
    private static final long XZ_MASK=(1L<<XZ)-1,Y_MASK=(1L<<Y)-1;
    private PackedCubeIndex(){}
    private static boolean fits(int n,int bits){return n>=-(1<<(bits-1))&&n<(1<<(bits-1));}
    public static OptionalLong tryPack(CubeKey k) {
        if(!fits(k.x(),XZ)||!fits(k.z(),XZ)||!fits(k.y(),Y))return OptionalLong.empty();
        return OptionalLong.of(((k.x()&XZ_MASK)<<(XZ+Y))|((k.z()&XZ_MASK)<<Y)|(k.y()&Y_MASK));
    }
    private static int signed(long n,int bits) {
        int shift=64-bits;
        return (int)((n<<shift)>>shift);
    }
    public static CubeKey unpack(String dimension,long index) {
        return new CubeKey(dimension,signed(index>>>(XZ+Y),XZ),signed(index,Y),signed(index>>>Y,XZ));
    }
}
