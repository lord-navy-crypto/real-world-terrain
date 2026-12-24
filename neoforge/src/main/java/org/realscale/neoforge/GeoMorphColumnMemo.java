package org.realscale.neoforge;

/** Thread-confined exact column cache. A complete 16x16 tile stays resident
 * together: no per-column hash collision can evict a column in that tile.
 * Tile collisions only cause recomputation, never approximate heights. */
final class GeoMorphColumnMemo {
    private final int mask;
    private final long[] tags,valid;
    private final boolean[] occupied;
    private final double[] values;
    private long[] bands;
    private long hotTag;
    private int hotSlot=-1,lastIndex;
    GeoMorphColumnMemo(){
        this(RealScalePerformanceProfile.cacheSlots("geomorph_column_tiles",32));
    }
    GeoMorphColumnMemo(int tiles){
        if(tiles<4||tiles>1024||(tiles&(tiles-1))!=0)
            throw new IllegalArgumentException("invalid tile cache capacity");
        mask=tiles-1;tags=new long[tiles];occupied=new boolean[tiles];
        valid=new long[tiles*4];values=new double[tiles*256];
    }
    boolean lookup(int x,int z){
        int cx=x>>4,cz=z>>4;
        long tag=((long)cx<<32)|(cz&0xffffffffL);
        if(hotSlot<0||hotTag!=tag){
            int hash=cx*0x9e3779b9^Integer.rotateLeft(cz*0x85ebca6b,13);
            int slot=(hash^(hash>>>16))&mask;
            if(!occupied[slot]||tags[slot]!=tag){
                occupied[slot]=true;tags[slot]=tag;
                int b=slot*4;valid[b]=valid[b+1]=valid[b+2]=valid[b+3]=0L;
            }
            hotSlot=slot;hotTag=tag;
        }
        int local=((z&15)<<4)|(x&15);
        lastIndex=(hotSlot<<8)|local;
        return (valid[lastIndex>>>6]&(1L<<(lastIndex&63)))!=0;
    }
    double value(){return values[lastIndex];}
    long band(){return bands==null?0:bands[lastIndex];}
    void store(double value,long band){
        if(bands==null&&band!=0)bands=new long[values.length];
        if(bands!=null)bands[lastIndex]=band;
        storeValue(value);
    }
    void store(double value){store(value,0);}
    private void storeValue(double value){
        values[lastIndex]=value;
        valid[lastIndex>>>6]|=1L<<(lastIndex&63);
    }
    int capacity(){return values.length;}
}
