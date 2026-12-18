package org.realscale.neoforge;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import java.util.Arrays;
import java.util.concurrent.*;
import java.util.stream.IntStream;
final class GeoMorphMetricTest {
    private static GeoMorphMetric.Environment environment(){return (x,z)->new GeoMorphMetric.Context(.8,.6,-.1,.1,.7);}
    @Test void all72AreReachableThroughRegionalSelectionAndHeightEvaluation(){
        var seen=java.util.EnumSet.noneOf(GeoMorphProfile.class);
        var climates=new GeoMorphMetric.Context[]{
            new GeoMorphMetric.Context(.08,0,0,0,0),
            new GeoMorphMetric.Context(.8,.6,0,0,0),
            new GeoMorphMetric.Context(.8,.2,0,0,0),
            new GeoMorphMetric.Context(.8,-.2,0,0,0),
            new GeoMorphMetric.Context(.8,.5,-.8,0,0),
            new GeoMorphMetric.Context(.8,-.5,-.8,0,0),
            new GeoMorphMetric.Context(.8,0,0,0,.9),
            new GeoMorphMetric.Context(.8,0,0,.4,-.9),
            new GeoMorphMetric.Context(.8,0,0,-.8,0)
        };
        for(var c:climates){
            var engine=new GeoMorphMetric.Engine(4321,(x,z)->c);
            for(int az=-8;az<8;az++)for(int ax=-8;ax<8;ax++){
                var a=engine.anchor(ax,az);
                seen.add(a.profile());
                int x=ax*GeoMorphMetric.CELL,z=az*GeoMorphMetric.CELL;
                assertEquals(GeoMorphMetric.shape(a,x,z),engine.offset(x,z),1e-7);
                double h=engine.heightAt(x,z);
                assertTrue(h>=GeoMorphMetric.MIN_Y && h<=GeoMorphMetric.MAX_Y);
            }
        }
        assertEquals(java.util.EnumSet.copyOf(Arrays.asList(GeoMorphProfile.values()).subList(0,72)),seen);
    }
    @Test void catalogAndDistinctShapes(){
        assertEquals(100,GeoMorphProfile.values().length);
        for(var p:GeoMorphProfile.values()){
            var a=new GeoMorphMetric.Anchor(p,Math.cos(.4),Math.sin(.4),p.amplitude*1.2,p.wavelength,p.microAmplitude,GeoMorphMetric.resolveMicroWavelengthMeters(p.microWavelength,.9),
                    GeoMorphMetric.usesChannel(p.group,p.variant),
                    GeoMorphMetric.usesSecondOctave(p.group,p.variant),
                    GeoMorphMetric.usesRadial(p.group,p.variant),GeoMorphMetric.usesCellularRadial(p.group,p.variant),77);
            double min=Double.POSITIVE_INFINITY,max=Double.NEGATIVE_INFINITY;
            for(int z=-800;z<=800;z+=31)for(int x=-800;x<=800;x+=31){
                double v=GeoMorphMetric.shape(a,x,z);assertTrue(Double.isFinite(v));
                min=Math.min(min,v);max=Math.max(max,v);assertTrue(v>=-a.microAmplitudeMeters()&&v<=2*a.amplitudeMeters()+a.microAmplitudeMeters());
            }
            assertTrue(max-min>0.01,p.id());
        }
    }
    @Test void everyProfileFitsTheActualGeoRealUltimateBuildHeight(){
        double maxAmplitude=Arrays.stream(GeoMorphProfile.values()).mapToDouble(p->p.amplitude).max().orElseThrow();
        double maxMicro=Arrays.stream(GeoMorphProfile.values()).mapToDouble(p->p.microAmplitude).max().orElseThrow();
        double theoreticalOceanFloor=GeoMorphMetric.SEA_Y-118;
        double theoreticalLandPeak=GeoMorphMetric.SEA_Y+110+330+2*maxAmplitude*1.2+maxMicro;
        assertEquals(-55,theoreticalOceanFloor,0);
        assertEquals(1807,theoreticalLandPeak,0);
        assertEquals(GeoMorphMetric.minimumPossibleHeightMeters(),theoreticalOceanFloor,0);
        assertEquals(GeoMorphMetric.maximumPossibleHeightMeters(),theoreticalLandPeak,0);
        assertTrue(theoreticalOceanFloor>=GeoMorphMetric.MIN_Y);
        assertTrue(theoreticalLandPeak<=GeoMorphMetric.MAX_Y);
        assertEquals(2031,GeoMorphMetric.MAX_Y);
    }
    @Test void minecraftDensitySamplingSpacingIsExplicit(){
        assertEquals(4,GeoMorphMetric.DENSITY_SAMPLE_SPACING_BLOCKS);
        assertEquals(6,GeoMorphMetric.MIN_RESOLVABLE_WAVELENGTH_SAMPLES);
        assertEquals(24.0,GeoMorphMetric.MIN_RESOLVABLE_WAVELENGTH_METERS,0);
        for(var p:GeoMorphProfile.values())
            assertTrue(GeoMorphMetric.resolveMicroWavelengthMeters(p.microWavelength,.9)>=24.0,p.id());
        assertEquals(24.0,GeoMorphMetric.resolveMicroWavelengthMeters(5.0,.9),0);
        assertEquals(28.8,GeoMorphMetric.resolveMicroWavelengthMeters(32.0,.9),1e-12);
    }
    @Test void valueNoiseHasFlatFirstDerivativeAtLatticeBoundaries(){
        double epsilon=1e-3;
        for(long seed:new long[]{1,7,99,Long.MIN_VALUE}){
            for(int boundary=-4;boundary<=4;boundary++){
                double left=GeoMorphMetric.noise(seed,boundary-epsilon,.371);
                double center=GeoMorphMetric.noise(seed,boundary,.371);
                double right=GeoMorphMetric.noise(seed,boundary+epsilon,.371);
                double leftSlope=(center-left)/epsilon;
                double rightSlope=(right-center)/epsilon;
                assertTrue(Math.abs(leftSlope)<.02,"left lattice slope="+leftSlope);
                assertTrue(Math.abs(rightSlope)<.02,"right lattice slope="+rightSlope);
            }
        }
    }
    @Test void microWavelengthRejectsInvalidInputs(){
        for(double value:new double[]{0,-1,Double.NaN,Double.POSITIVE_INFINITY})
            assertThrows(IllegalArgumentException.class,()->GeoMorphMetric.resolveMicroWavelengthMeters(value,1));
        assertThrows(IllegalArgumentException.class,()->GeoMorphMetric.resolveMicroWavelengthMeters(32,0));
        assertThrows(IllegalArgumentException.class,()->GeoMorphMetric.resolveMicroWavelengthMeters(32,Double.NaN));
    }
    @Test void everyAnchorPrecomputesTheExactProfileKernelFlags(){
        for(var p:GeoMorphProfile.values()){
            var a=new GeoMorphMetric.Anchor(p,1,0,p.amplitude,p.wavelength,
                    p.microAmplitude,p.microWavelength,
                    GeoMorphMetric.usesChannel(p.group,p.variant),
                    GeoMorphMetric.usesSecondOctave(p.group,p.variant),
                    GeoMorphMetric.usesRadial(p.group,p.variant),GeoMorphMetric.usesCellularRadial(p.group,p.variant),17);
            assertEquals(GeoMorphMetric.usesChannel(p.group,p.variant),a.needsChannel(),p.id());
            assertEquals(GeoMorphMetric.usesSecondOctave(p.group,p.variant),a.needsSecondOctave(),p.id());
            assertEquals(GeoMorphMetric.usesRadial(p.group,p.variant),a.needsRadial(),p.id());
            assertEquals(GeoMorphMetric.usesCellularRadial(p.group,p.variant),a.needsCellularRadial(),p.id());
        }
    }
    @Test void profileKernelFeatureGatesSkipUnusedExpensiveFields(){
        assertTrue(GeoMorphMetric.usesChannel(2,5));
        assertFalse(GeoMorphMetric.usesChannel(6,1));
        assertTrue(GeoMorphMetric.usesRadial(6,1));
        assertFalse(GeoMorphMetric.usesRadial(6,4));
        assertFalse(GeoMorphMetric.usesRadial(7,4));
        assertTrue(GeoMorphMetric.usesChannel(7,4));
        assertFalse(GeoMorphMetric.usesChannel(9,2));
        assertFalse(GeoMorphMetric.usesChannel(0,0));
        long channelVariants=Arrays.stream(GeoMorphProfile.values()).limit(72).filter(p->GeoMorphMetric.usesChannel(p.group,p.variant)).count();
        long radialVariants=Arrays.stream(GeoMorphProfile.values()).limit(72).filter(p->GeoMorphMetric.usesRadial(p.group,p.variant)).count();
        long secondOctaveVariants=Arrays.stream(GeoMorphProfile.values()).limit(72).filter(p->GeoMorphMetric.usesSecondOctave(p.group,p.variant)).count();
        assertEquals(25,channelVariants);
        assertEquals(21,radialVariants);
        assertEquals(15,secondOctaveVariants);
    }
    @Test void triangleDiagonalAndCellEdgesRemainContinuous(){
        var engine=new GeoMorphMetric.Engine(4321,environment());
        for(int x=257;x<GeoMorphMetric.CELL-257;x+=257){
            int z=GeoMorphMetric.CELL-x;
            double before=engine.offset(x-1,z-1);
            double edge=engine.offset(x,z);
            double after=engine.offset(x+1,z+1);
            assertTrue(Math.abs(edge-before)<40.0);
            assertTrue(Math.abs(after-edge)<40.0);
            assertTrue(Math.abs((edge-before)-(after-edge))<25.0);
        }
    }
    @Test void oneToOneHeightBudgetAcrossEnvironmentalExtremes(){
        var engine=new GeoMorphMetric.Engine(77,environment());
        for(double continent:new double[]{-1,-.5,-.01,0,.01,.13,.3,.7,1})
            for(double erosion:new double[]{-1,-.5,0,.5,1})
                for(double temperature:new double[]{-1,0,1})
                    for(double moisture:new double[]{-1,0,1})
                        for(double geology:new double[]{-1,0,1}){
                            var c=new GeoMorphMetric.Context(continent,erosion,temperature,moisture,geology);
                            double h=engine.height(1200,-2300,c);
                            assertTrue(Double.isFinite(h));
                            assertTrue(h>=GeoMorphMetric.MIN_Y&&h<=GeoMorphMetric.MAX_Y,"height="+h+" context="+c);
                        }
        assertTrue(engine.cachedAnchors()<=engine.anchorCacheCapacity());
    }
    @Test void sharedCellEdgesHaveNoHeightJump(){
        var engine=new GeoMorphMetric.Engine(1234,environment());
        for(int z=-3000;z<=3000;z+=257){
            double left=engine.offset(GeoMorphMetric.CELL-1,z),edge=engine.offset(GeoMorphMetric.CELL,z),right=engine.offset(GeoMorphMetric.CELL+1,z);
            assertTrue(Math.abs(edge-left)<100);assertTrue(Math.abs(right-edge)<100);
            assertTrue(Math.abs((edge-left)-(right-edge))<100);
        }
    }
    @Test void orderAndCacheAreDeterministic(){
        var env=environment();var a=new GeoMorphMetric.Engine(77,env);var b=new GeoMorphMetric.Engine(77,env);
        for(int z=-25000;z<=25000;z+=997)for(int x=-25000;x<=25000;x+=991){
            double h=a.height(x,z,env.at(x,z));assertTrue(h>=-64&&h<=2031);
        }
        assertTrue(a.cachedAnchors()<=a.anchorCacheCapacity());
        for(int x=30000;x>=-30000;x-=431)assertEquals(a.offset(x,-123),b.offset(x,-123),0);
    }
    @Test void concurrentCacheCollisionsRemainDeterministic() throws Exception {
        var shared=new GeoMorphMetric.Engine(991,environment());double[] expected=new double[2048];
        for(int i=0;i<expected.length;i++)expected[i]=shared.offset(i*37-30000,i*71-50000);
        ExecutorService pool=Executors.newFixedThreadPool(8);
        try{
            var futures=IntStream.range(0,8).mapToObj(worker->pool.submit(()->{
                for(int i=worker;i<expected.length;i+=8)assertEquals(expected[i],shared.offset(i*37-30000,i*71-50000),0);
            })).toList();
            for(var f:futures)f.get();
        }finally{pool.shutdownNow();}
        assertTrue(shared.cachedAnchors()<=shared.anchorCacheCapacity());
    }
    @Test void cellularLandformCentersAreIrregularAndContinuous(){
        double min=Double.POSITIVE_INFINITY,max=Double.NEGATIVE_INFINITY;
        for(int z=-20;z<=20;z++)for(int x=-20;x<=20;x++){
            double d=GeoMorphMetric.cellularRadius(99,x*.13,z*.13);
            assertTrue(Double.isFinite(d)&&d>=0&&d<2.0);
            min=Math.min(min,d);max=Math.max(max,d);
        }
        assertTrue(max-min>.2);
        for(double edge:new double[]{-3.0,-1.0,0.0,1.0,3.0}){
            double a=GeoMorphMetric.cellularRadius(99,edge-1e-6,.37);
            double b=GeoMorphMetric.cellularRadius(99,edge+1e-6,.37);
            assertTrue(Math.abs(a-b)<1e-3);
        }
    }
    private static double uncachedCellularRadius(long seed,double x,double z){
        long ix=(long)Math.floor(x),iz=(long)Math.floor(z);
        double nearest=Double.POSITIVE_INFINITY;
        for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++){
            long cx=ix+dx,cz=iz+dz;
            long h=GeoMorphMetric.mix(seed
                    ^GeoMorphMetric.mix(cx*0x9e3779b97f4a7c15L)
                    ^GeoMorphMetric.mix(cz*0xc2b2ae3d27d4eb4fL));
            double sx=cx+.2+.6*GeoMorphMetric.unit(h);
            double sz=cz+.2+.6*GeoMorphMetric.unit(GeoMorphMetric.mix(h+1));
            double ox=x-sx,oz=z-sz;
            double distance=ox*ox+oz*oz;
            if(distance<nearest)nearest=distance;
        }
        return Math.sqrt(nearest)*1.7;
    }
    @Test void cellularSiteMemoIsRawBitExactAcrossSeedsAndEvictions(){
        long[] seeds={0,1,99,Long.MIN_VALUE,0x123456789abcdef0L};
        for(long seed:seeds)for(int i=-90;i<=90;i++){
            double x=i*.137+(i%3)*.003,z=(i%47)*.219-(i%5)*.007;
            assertEquals(Double.doubleToRawLongBits(uncachedCellularRadius(seed,x,z)),
                    Double.doubleToRawLongBits(GeoMorphMetric.cellularRadius(seed,x,z)),
                    "cellular output changed seed="+seed+" x="+x+" z="+z);
        }
    }
    @Test void cellularSiteMemoCapacityFollowsMemoryProfile(){
        var memo=new GeoMorphCellularSiteMemo();
        assertEquals(RealScalePerformanceProfile.cacheSlots("geomorph_cellular_sites",128),memo.capacity());
        assertTrue(memo.capacity()>=16);
        assertTrue((memo.capacity()&(memo.capacity()-1))==0);
    }
    @Test void branchingDrainageProxyIsBoundedAndNonPeriodic(){
        double min=1,max=0;double first=GeoMorphMetric.drainageChannel(7,0,0);
        boolean changed=false;
        for(int z=-80;z<=80;z++)for(int x=-80;x<=80;x++){
            double v=GeoMorphMetric.drainageChannel(7,x*.17,z*.17);
            assertTrue(v>=0&&v<=1);min=Math.min(min,v);max=Math.max(max,v);
            if(Math.abs(v-first)>.05)changed=true;
        }
        assertTrue(max-min>.1);assertTrue(changed);
    }
    @Test void anchorCacheCapacityFollowsTheActiveMemoryProfile(){
        var engine=new GeoMorphMetric.Engine(1,environment());
        assertEquals(RealScalePerformanceProfile.cacheSlots("geomorph_anchor",GeoMorphMetric.CACHE_LIMIT),engine.anchorCacheCapacity());
        assertTrue(engine.anchorCacheCapacity()>=16);
        assertTrue((engine.anchorCacheCapacity()&(engine.anchorCacheCapacity()-1))==0);
    }
    @Test void workerLocalTrianglePlanMemoKeysBothTriangleHalvesExactly(){
        var memo=new GeoMorphTriangleMemo(4);
        var lower=new GeoMorphTriangleMemo.Plan(-3,7,-2,7,-3,8);
        var upper=new GeoMorphTriangleMemo.Plan(-2,8,-3,8,-2,7);
        memo.put(-3,7,false,lower);
        memo.put(-3,7,true,upper);
        assertSame(lower,memo.get(-3,7,false));
        assertSame(upper,memo.get(-3,7,true));
        assertNull(memo.get(3,7,false));
        assertEquals(4,memo.capacity());
    }
    @Test void triangleMemoCollisionsEvictOnlyWithinTheirHalfBank(){
        var memo=new GeoMorphTriangleMemo(2);
        var lowerA=new GeoMorphTriangleMemo.Plan(0,0,1,0,0,1);
        var lowerB=new GeoMorphTriangleMemo.Plan(1,1,2,1,1,2);
        var upper=new GeoMorphTriangleMemo.Plan(1,1,0,1,1,0);
        memo.put(0,0,false,lowerA);
        memo.put(0,0,true,upper);
        memo.put(1,1,false,lowerB);
        assertNull(memo.get(0,0,false));
        assertSame(lowerB,memo.get(1,1,false));
        assertSame(upper,memo.get(0,0,true));
    }
    @Test void triangleMemoPreservesBitExactOffsetsAcrossDifferentTraversalOrders(){
        var forward=new GeoMorphMetric.Engine(991,environment());
        var reverse=new GeoMorphMetric.Engine(991,environment());
        int[][] points=new int[180][2];
        for(int i=0;i<points.length;i++){
            points[i][0]=(i%15-7)*683+(i%3==0?4095:0);
            points[i][1]=(i%12-6)*911+(i%4==0?-4096:0);
        }
        double[] expected=new double[points.length];
        for(int i=0;i<points.length;i++)expected[i]=forward.offset(points[i][0],points[i][1]);
        for(int i=points.length-1;i>=0;i--)
            assertEquals(Double.doubleToRawLongBits(expected[i]),
                    Double.doubleToRawLongBits(reverse.offset(points[i][0],points[i][1])),
                    "offset differs at index "+i);
    }
    @Test void workerLocalAnchorMemoIsExactAndCollisionOnlyEvicts(){
        var memo=new GeoMorphAnchorMemo(4);
        var a=new GeoMorphMetric.Anchor(GeoMorphProfile.FOLD_MOUNTAINS,1,0,100,1800,2,24,false,false,false,false,11);
        var b=new GeoMorphMetric.Anchor(GeoMorphProfile.FJORD,0,1,200,900,3,30,false,false,false,false,12);
        assertNull(memo.get(1,2));
        memo.put(1,2,a);assertSame(a,memo.get(1,2));
        long key=((long)1<<32)|2L;
        long h=key;h^=h>>>33;h*=0xff51afd7ed558ccdL;
        h^=h>>>33;h*=0xc4ceb9fe1a85ec53L;h^=h>>>33;
        int target=(int)h&3,cx=0,cz=0;boolean found=false;
        for(int i=0;i<10000;i++){
            long candidate=((long)i<<32)|((-i)&0xffffffffL);
            long q=candidate;q^=q>>>33;q*=0xff51afd7ed558ccdL;
            q^=q>>>33;q*=0xc4ceb9fe1a85ec53L;q^=q>>>33;
            if(((int)q&3)==target&&(i!=1||-i!=2)){cx=i;cz=-i;found=true;break;}
        }
        assertTrue(found);
        memo.put(cx,cz,b);
        assertSame(b,memo.get(cx,cz));
        assertNull(memo.get(1,2));
        memo.put(1,2,a);assertSame(a,memo.get(1,2));
        assertEquals(4,memo.capacity());
    }
    @Test void oceanColumnsBypassAllMorphologyAnchors(){
        var engine=new GeoMorphMetric.Engine(1,(x,z)->{throw new AssertionError("ocean must not sample regional anchors");});
        var ocean=new GeoMorphMetric.Context(-1,0,0,0,0);
        assertEquals(GeoMorphMetric.SEA_Y-118,engine.height(0,0,ocean),0);
        var sea=new GeoMorphMetric.Context(0,0,0,0,0);
        assertEquals(GeoMorphMetric.SEA_Y,engine.height(0,0,sea),0);
        assertEquals(0,engine.cachedAnchors());
    }
    @Test void hotTransitionSupportMatchesPublicCompatibilityMatrix(){
        double[] weights={0,.0001,.05,.25,.5,.75,1};
        for(int group=0;group<12;group++)for(int a=0;a<12;a++)for(int b=0;b<12;b++)
            for(double wa:weights)for(double wb:weights){
                double expected=(wa+wb)<=0?1.0:
                        ((wa>0?wa*GeoMorphTransitionRules.compatibility(group,a):0)
                        +(wb>0?wb*GeoMorphTransitionRules.compatibility(group,b):0))/(wa+wb);
                assertEquals(expected,GeoMorphTransitionRules.support(group,a,wa,b,wb),1e-15);
            }
        assertEquals(1.0,GeoMorphTransitionRules.support(2,-1,0,-1,0),0);
    }
    @Test void transitionCompatibilityIsSymmetricAndProcessAware(){
        for(int a=0;a<12;a++){
            assertEquals(1.0,GeoMorphTransitionRules.compatibility(a,a),0);
            for(int b=0;b<12;b++){
                double value=GeoMorphTransitionRules.compatibility(a,b);
                assertTrue(value>=0&&value<=1);
                assertEquals(value,GeoMorphTransitionRules.compatibility(b,a),0);
            }
        }
        assertTrue(GeoMorphTransitionRules.compatibility(2,3)>
                GeoMorphTransitionRules.compatibility(2,6));
        assertTrue(GeoMorphTransitionRules.compatibility(4,5)>
                GeoMorphTransitionRules.compatibility(4,8));
    }
    @Test void erosionAndDepositionConserveSedimentMass(){
        int width=5,n=25;double[] elevation=new double[n],runoff=new double[n],erodibility=new double[n];
        Arrays.fill(runoff,1);Arrays.fill(erodibility,.01);
        for(int z=0;z<5;z++)for(int x=0;x<5;x++)elevation[z*5+x]=z*10+x*2;
        var drainage=GeoMorphDrainage.solve(5,5,elevation,runoff);
        var plan=new GeoMorphHydrologyPlanner.Plan(5,5,10,elevation,drainage,GeoMorphDrainage.strahlerOrder(drainage));
        var result=GeoMorphErosionModel.simulate(plan,erodibility,1,.2,0,.5);
        assertTrue(result.totalErodedM3()>0);
        assertTrue(result.totalDepositedM3()>=0);
        assertTrue(result.sedimentExportM3()>=0);
        assertEquals(result.totalErodedM3(),
                result.totalDepositedM3()+result.sedimentExportM3(),1e-9);
        double[] candidate=GeoMorphErosionModel.applyToHeightfield(plan,result);
        assertEquals(24,elevation[12],0);
        assertEquals(elevation[12]-result.erosionDepthMeters()[12]+result.depositionDepthMeters()[12],candidate[12],1e-12);
        for(double d:result.erosionDepthMeters())assertTrue(d>=0&&d<=.2);
        for(double d:result.depositionDepthMeters())assertTrue(d>=0);
    }
    @Test void waterBalanceUsesMetricEventVolumes(){
        double[] rain={20,5,0},snow={0,0,4},infiltration={5,4,1},evap={5,2,1};
        double[] runoff=GeoMorphWaterBalance.runoffVolumeM3(rain,snow,infiltration,evap,10);
        assertEquals(1.0,runoff[0],1e-12);
        assertEquals(0.0,runoff[1],1e-12);
        assertEquals(.2,runoff[2],1e-12);
        assertThrows(IllegalArgumentException.class,
                ()->GeoMorphWaterBalance.runoffVolumeM3(rain,snow,infiltration,evap,0));
    }
    @Test void hydrologyPlannerSamplesMetricTerrainAndReturnsStreamOrder(){
        var terrain=new GeoMorphMetric.Engine(555,environment());
        double[] runoff=new double[25];Arrays.fill(runoff,1.0);
        var plan=GeoMorphHydrologyPlanner.plan(terrain,-64,128,5,5,32,runoff);
        assertEquals(25,plan.elevationMeters().length);
        assertEquals(25,plan.strahlerOrder().length);
        assertEquals(32,plan.sampleSpacingMeters());
        for(double h:plan.elevationMeters())assertTrue(h>=GeoMorphMetric.MIN_Y&&h<=GeoMorphMetric.MAX_Y);
        for(int order:plan.strahlerOrder())assertTrue(order>=1);
    }
    @Test void primitivePriorityFloodHeapIsDeterministicOnEqualLevels(){
        double[] h=new double[81],runoff=new double[81];
        Arrays.fill(h,12.0);Arrays.fill(runoff,1.0);h[40]=3.0;
        var a=GeoMorphDrainage.solve(9,9,h,runoff);
        var b=GeoMorphDrainage.solve(9,9,h,runoff);
        assertArrayEquals(a.receiver(),b.receiver());
        assertArrayEquals(a.topologicalOrder(),b.topologicalOrder());
        assertArrayEquals(a.spillHeight(),b.spillHeight(),0.0);
        assertArrayEquals(a.accumulatedRunoff(),b.accumulatedRunoff(),0.0);
    }
    @Test void drainageConservesRunoff(){
        double[] h=new double[49],r=new double[49];Arrays.fill(h,10);Arrays.fill(r,1);h[24]=1;
        var result=GeoMorphDrainage.solve(7,7,h,r);assertEquals(9,result.lakeDepth()[24],0);
        double total=0;for(int i=0;i<49;i++)if(result.receiver()[i]<0)total+=result.accumulatedRunoff()[i];
        assertEquals(49,total,1e-9);
    }
    @Test void reconciledBoundaryUsesOnlyDeclaredOutlet(){
        int n=25;double[] h=new double[n],runoff=new double[n],spill=new double[n];
        Arrays.fill(h,5);Arrays.fill(runoff,1);Arrays.fill(spill,Double.NaN);
        boolean[] outlet=new boolean[n];outlet[2]=true;spill[2]=7;
        var result=GeoMorphDrainage.solve(5,5,h,runoff,spill,outlet);
        assertEquals(7,result.spillHeight()[12],0);assertEquals(2,result.lakeDepth()[2],0);assertEquals(25,result.accumulatedRunoff()[2],0);
        for(int i=0;i<n;i++)if(i!=2)assertTrue(result.receiver()[i]>=0);
    }
    @Test void drainageRejectsMissingOutlet(){
        double[] h=new double[25],r=new double[25],s=new double[25];Arrays.fill(s,Double.NaN);
        assertThrows(IllegalArgumentException.class,()->GeoMorphDrainage.solve(5,5,h,r,s,new boolean[25]));
    }
}
