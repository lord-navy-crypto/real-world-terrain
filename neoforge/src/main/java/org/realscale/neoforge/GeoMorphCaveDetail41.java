package org.realscale.neoforge;
/** Original large speleothem and bedding field. Vertical detail is attached
 * to chamber roofs/floors, not floating point objects or per-block features. */
public final class GeoMorphCaveDetail41 {
    private GeoMorphCaveDetail41(){}
    public record Detail(double radial,double lowerRadial,double phase,double carbonate,double spring,boolean cascade){
        public double solid(double horizontal,double u,double depth,double headDelta){
            if(horizontal>=.94)return 0;
            double cone=0;
            if(radial<1||lowerRadial<1){
                double roof=Math.sqrt(Math.max(.02,1-horizontal)),v=u/roof;
                double top=GeoMorphMegaCaves40.ease((-v-.24)/.76),bottom=GeoMorphMegaCaves40.ease((v-.22)/.78);
                if(top>0&&radial<1)cone=Math.max(cone,GeoMorphMegaCaves40.ease((top-radial)/.14));
                if(bottom>0&&lowerRadial<1)cone=Math.max(cone,GeoMorphMegaCaves40.ease((bottom-lowerRadial)/.14));
            }
            // Carbonate ledges near water level, with an open central swimming/navigation area.
            double rim=.38*GeoMorphMegaCaves40.ease((horizontal-.43)/.38)
                *(1-GeoMorphMegaCaves40.ease(Math.abs(headDelta)/8));
            // Inclined bedding and resistant strata reveal irregular rock bands at walls.
            double layer=horizontal<=.34?0:.12*GeoMorphMegaCaves40.ease((horizontal-.34)/.52)
                *(.5+.5*Math.sin(depth/4.6+phase));
            return (1.25*carbonate*cone)+rim+layer;
        }
    }
    static double radial(int x,int z,int size,double phase){
        double tx=x+5*Math.sin(z/45.0+phase),tz=z+5*Math.sin(x/41.0-phase);
        double dx=tx-size*Math.floor(tx/size)-size*.5,dz=tz-size*Math.floor(tz/size)-size*.5;
        return Math.hypot(dx,dz)/(size*.29);
    }
    public static boolean springCandidate(int x,int z){
        return Math.abs(Math.floorMod(x,53)-26.5)<11&&Math.abs(Math.floorMod(z,53)-26.5)<11
            &&radial(x,z,53,.7)<.24;
    }
    static Detail detail(int x,int z,double karst,double fracture,double spring,boolean cascade){
        double phase=.7*Math.sin(x/180.0)+.7*Math.sin(z/220.0);
        return new Detail(radial(x,z,43,phase),radial(x+13,z-9,51,-phase),phase+fracture,
                .48+.52*karst,spring,cascade);
    }
}
