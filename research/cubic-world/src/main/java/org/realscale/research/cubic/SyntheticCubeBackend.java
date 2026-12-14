package org.realscale.research.cubic;

import java.util.HashSet;
import java.util.Map;
import java.util.concurrent.atomic.LongAdder;

/**
 * Original synthetic terrain fixture, NOT RealScale's actual noise graph.
 * Each block belongs to exactly one cube; immutable neighbor reads only.
 * LIGHT and READY merely forward data to exercise the scheduler DAG.
 */
public final class SyntheticCubeBackend implements CubeBackend {
    public static final byte AIR=0, ROCK=1, WATER=2, BEDROCK=3, SURFACE=4, ORE=5;
    private final CubeBounds bounds;
    private final long seed;
    private final int seaLevel;
    private final LongAdder fastAir=new LongAdder(),blockEvaluations=new LongAdder();

    public SyntheticCubeBackend(CubeBounds bounds,long seed,int seaLevel) {
        if(seaLevel<bounds.minBlockY()||seaLevel>=bounds.maxBlockYExclusive())
            throw new IllegalArgumentException("sea outside world");
        this.bounds=bounds;this.seed=seed;this.seaLevel=seaLevel;
    }
    public long fastAirCubes(){return fastAir.sum();}
    public long evaluatedBlocks(){return blockEvaluations.sum();}

    @Override public CubeData execute(CubeTask task,Map<CubeTask,CubeData> inputs) {
        if(!bounds.contains(task.cube()) || !inputs.keySet().equals(new HashSet<>(task.dependencies(bounds))))
            throw new IllegalArgumentException("incomplete or unexpected DAG inputs");
        return switch(task.stage()) {
            case TERRAIN -> terrain(task.cube(),true);
            case FEATURES -> features(task.cube(),inputs);
            case LIGHT -> inputs.get(new CubeTask(task.cube(),CubeTask.Stage.FEATURES));
            case READY -> inputs.get(new CubeTask(task.cube(),CubeTask.Stage.LIGHT));
        };
    }
    /** Reference computes every block, including the guaranteed-air case. */
    public CubeData referenceTerrain(CubeKey key){return terrain(key,false);}
    private CubeData terrain(CubeKey key,boolean optimize) {
        if(!bounds.contains(key))throw new IllegalArgumentException("outside bounds");
        int[] heights=new int[256];int peak=Integer.MIN_VALUE;
        for(int z=0;z<16;z++)for(int x=0;x<16;x++) {
            int h=surface(key.blockX(x),key.blockZ(z));heights[z*16+x]=h;peak=Math.max(peak,h);
        }
        if(optimize && key.blockY(0)>Math.max(peak,seaLevel)) {
            fastAir.increment();return CubeData.uniform(AIR);
        }
        byte[] values=new byte[CubeKey.VOLUME];
        for(int y=0;y<16;y++)for(int z=0;z<16;z++)for(int x=0;x<16;x++) {
            int gx=key.blockX(x),gy=key.blockY(y),gz=key.blockZ(z),h=heights[z*16+x];
            byte b;
            if(gy==bounds.minBlockY())b=BEDROCK;
            else if(gy>h)b=gy<=seaLevel?WATER:AIR;
            else if((long)gy>=((long)bounds.minBlockY()+5) && (long)gy<((long)h-12)
                    && Math.floorMod(hash(Math.floorDiv(gx,4),Math.floorDiv(gy,4),Math.floorDiv(gz,4)),23)==0)
                b=(long)gy<(long)seaLevel-24?WATER:AIR;
            else b=ROCK;
            values[CubeKey.index(x,y,z)]=b;
        }
        blockEvaluations.add(CubeKey.VOLUME);
        return CubeData.from(values);
    }
    private int surface(int x,int z) {
        // Deterministic, piecewise smooth height from four lattice vertices.
        int cx=Math.floorDiv(x,64),cz=Math.floorDiv(z,64);
        int fx=Math.floorMod(x,64),fz=Math.floorMod(z,64);
        long a=lattice(cx,cz)*(64L-fx)+lattice(cx+1,cz)*(long)fx;
        long b=lattice(cx,cz+1)*(64L-fx)+lattice(cx+1,cz+1)*(long)fx;
        long elevation=(a*(64L-fz)+b*fz)/4096;
        return (int)Math.max((long)bounds.minBlockY()+1,
                Math.min((long)bounds.maxBlockYExclusive()-1,(long)seaLevel+elevation));
    }
    private int lattice(int x,int z){return Math.floorMod(hash(x,0,z),161)-40;}
    private CubeData features(CubeKey key,Map<CubeTask,CubeData> inputs) {
        CubeData self=inputs.get(new CubeTask(key,CubeTask.Stage.TERRAIN));
        if(self.isUniform() && self.atIndex(0)!=ROCK)return self;
        byte[] values=self.toArray();boolean changed=false;
        for(int y=0;y<16;y++)for(int z=0;z<16;z++)for(int x=0;x<16;x++) {
            int i=CubeKey.index(x,y,z);
            if(values[i]!=ROCK)continue;
            int gx=key.blockX(x),gy=key.blockY(y),gz=key.blockZ(z);
            // Above-boundary query is an immutable earlier-stage neighbor
            // read. At the configured world ceiling only, exterior is air.
            byte above;
            if(y<15)above=self.at(x,y+1,z);
            else if(key.y()==bounds.maxCubeY())above=AIR;
            else above=inputs.get(new CubeTask(key.offset(0,1,0),CubeTask.Stage.TERRAIN)).at(x,0,z);
            if(gy>=seaLevel&&above==AIR){values[i]=SURFACE;changed=true;}
            else if(Math.floorMod(hash(gx,gy,gz),131)==0){values[i]=ORE;changed=true;}
        }
        return changed?CubeData.from(values):self;
    }
    private long hash(int x,int y,int z) {
        long v=seed^((long)x*0x9e3779b97f4a7c15L)^((long)y*0xbf58476d1ce4e5b9L)^((long)z*0x94d049bb133111ebL);
        v=(v^(v>>>30))*0xbf58476d1ce4e5b9L;v=(v^(v>>>27))*0x94d049bb133111ebL;
        return v^(v>>>31);
    }
}
