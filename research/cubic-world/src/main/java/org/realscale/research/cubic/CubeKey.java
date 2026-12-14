package org.realscale.research.cubic;

import java.util.Objects;

/** 16^3 position. No lossy bit packing; signed int block endpoints must fit. */
public record CubeKey(String dimension, int x, int y, int z) implements Comparable<CubeKey> {
    private static final java.util.regex.Pattern DIMENSION_ID=java.util.regex.Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");
    public static final int SIZE = 16;
    public static final int VOLUME = SIZE * SIZE * SIZE;
    public static final int MIN_CUBE = Math.floorDiv(Integer.MIN_VALUE, SIZE);
    public static final int MAX_CUBE = Math.floorDiv(Integer.MAX_VALUE, SIZE);

    public CubeKey {
        Objects.requireNonNull(dimension);
        if (dimension.length() > 128 || !DIMENSION_ID.matcher(dimension).matches())
            throw new IllegalArgumentException("invalid dimension id");
        if (!valid(x) || !valid(y) || !valid(z))
            throw new IllegalArgumentException("cube outside signed block coordinate range");
    }

    public static boolean valid(long cube) { return cube >= MIN_CUBE && cube <= MAX_CUBE; }
    public static CubeKey atBlock(String dimension, int x, int y, int z) {
        return new CubeKey(dimension, Math.floorDiv(x,SIZE), Math.floorDiv(y,SIZE), Math.floorDiv(z,SIZE));
    }
    public static int local(int block) { return Math.floorMod(block,SIZE); }
    public static int index(int x, int y, int z) {
        if ((x|y|z) < 0 || x>=SIZE || y>=SIZE || z>=SIZE) throw new IndexOutOfBoundsException();
        return (y*SIZE+z)*SIZE+x;
    }
    public int blockX(int local) { return block(x,local); }
    public int blockY(int local) { return block(y,local); }
    public int blockZ(int local) { return block(z,local); }
    private static int block(int cube,int local) {
        if(local<0 || local>=SIZE)throw new IndexOutOfBoundsException();
        return Math.addExact(Math.multiplyExact(cube,SIZE),local);
    }
    public CubeKey offset(int dx,int dy,int dz) {
        return new CubeKey(dimension,Math.addExact(x,dx),Math.addExact(y,dy),Math.addExact(z,dz));
    }
    public long distance(CubeKey other, int yWeight) {
        if (!dimension.equals(other.dimension)) throw new IllegalArgumentException("different dimensions");
        if(yWeight<1 || yWeight>16)throw new IllegalArgumentException("invalid weight");
        return Math.abs((long)x-other.x) + Math.abs((long)y-other.y)*yWeight + Math.abs((long)z-other.z);
    }
    @Override public int compareTo(CubeKey other) {
        int c=dimension.compareTo(other.dimension);
        if(c==0)c=Integer.compare(x,other.x);
        if(c==0)c=Integer.compare(y,other.y);
        if(c==0)c=Integer.compare(z,other.z);
        return c;
    }
}
