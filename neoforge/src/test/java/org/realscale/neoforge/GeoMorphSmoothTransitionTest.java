package org.realscale.neoforge;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class GeoMorphSmoothTransitionTest {
    private static double sample(double u,double v,double[] h,int[] g){
        double[] w=new double[4];GeoMorphSmoothTransition.weights(u,v,w);
        return GeoMorphSmoothTransition.blend(w,h,g);
    }
    @Test void all144OrderedFamilyPairsStayWithinTheirEnvelope(){
        for(int a=0;a<12;a++)for(int b=0;b<12;b++){
            int[] g={a,b,a,b};double[] h={-12,1200,-12,1200};
            double previous=-12;
            for(int i=0;i<=100;i++){
                double value=sample(i/100.0,.37,h,g);
                assertTrue(value>=-12-1e-9&&value<=1200+1e-9);
                assertTrue(value>=previous-1e-9,"nonmonotone pair "+a+","+b);
                previous=value;
            }
            assertEquals(-12,sample(0,.37,h,g),1e-9);
            assertEquals(1200,sample(1,.37,h,g),1e-9);
        }
    }
    @Test void intermediateTerrainActuallyChangesMixedHeight(){
        assertTrue(sample(.5,.5,new double[]{1000,0,1000,0},new int[]{0,2,0,2})<500);
        assertEquals(500,sample(.5,.5,new double[]{1000,0,1000,0},new int[]{0,0,0,0}),1e-9);
    }
    @Test void bothSidesShareEdgeValueSlopeAndCurvature(){
        double[] l={-10,520,800,1300},r={520,12,1300,940};
        int[] gl={0,1,2,4},gr={1,9,4,11};
        double d=.0001;
        for(int i=0;i<=100;i++){
            double v=i/100.0;
            double e=sample(1,v,l,gl);
            assertEquals(e,sample(0,v,r,gr),1e-10);
            double dl=(e-sample(1-d,v,l,gl))/d,dr=(sample(d,v,r,gr)-e)/d;
            assertEquals(dl,dr,.001);
            double ddl=(e-2*sample(1-d,v,l,gl)+sample(1-2*d,v,l,gl))/(d*d);
            double ddr=(sample(2*d,v,r,gr)-2*sample(d,v,r,gr)+e)/(d*d);
            assertEquals(ddl,ddr,40);
        }
    }
    @Test void coastlineBaseSlopeMatchesAndRejoinsOriginalLandCurve(){
        double d=1e-6;
        assertEquals(118,GeoMorphSmoothTransition.coastalRise(d)/d,1e-6);
        assertEquals(13.2,GeoMorphSmoothTransition.coastalRise(.12),1e-10);
        assertEquals(110,GeoMorphSmoothTransition.coastalRise(1),1e-10);
    }
    @Test void smoothEngineRetainsEveryProfileAtRegionalAnchors(){
        var seen=java.util.EnumSet.noneOf(GeoMorphProfile.class);
        var climates=new GeoMorphMetric.Context[]{
            new GeoMorphMetric.Context(.08,0,0,0,0),new GeoMorphMetric.Context(.8,.6,0,0,0),
            new GeoMorphMetric.Context(.8,.2,0,0,0),new GeoMorphMetric.Context(.8,-.2,0,0,0),
            new GeoMorphMetric.Context(.8,.5,-.8,0,0),new GeoMorphMetric.Context(.8,-.5,-.8,0,0),
            new GeoMorphMetric.Context(.8,0,0,0,.9),new GeoMorphMetric.Context(.8,0,0,.4,-.9),
            new GeoMorphMetric.Context(.8,0,0,-.8,0)
        };
        for(var c:climates){
            var engine=new GeoMorphMetric.Engine(4321,(x,z)->c,true);
            for(int az=-8;az<8;az++)for(int ax=-8;ax<8;ax++){
                var a=engine.anchor(ax,az);seen.add(a.profile());
                int x=ax*GeoMorphMetric.CELL,z=az*GeoMorphMetric.CELL;
                assertEquals(GeoMorphMetric.shape(a,x,z),engine.offset(x,z),1e-8);
                double h=engine.heightAt(x+1731,z+2037);
                assertTrue(h>=GeoMorphMetric.MIN_Y&&h<=GeoMorphMetric.MAX_Y);
            }
        }
        assertEquals(java.util.EnumSet.copyOf(java.util.Arrays.asList(GeoMorphProfile.values()).subList(0,72)),seen);
    }
    @Test void mixedClimateNegativeCoordinatesRemainDeterministic(){
        GeoMorphMetric.Environment env=(x,z)->new GeoMorphMetric.Context(.8,.6,0,0,x<0?-.8:.8);
        var a=new GeoMorphMetric.Engine(63,env,true);var b=new GeoMorphMetric.Engine(63,env,true);
        double[] expected=new double[1024];
        for(int i=0;i<expected.length;i++)expected[i]=a.offset(i*79-40000,i*47-24000);
        for(int i=expected.length-1;i>=0;i--)assertEquals(expected[i],b.offset(i*79-40000,i*47-24000),0);
    }
}
