package org.realscale.neoforge;

/** Sea-relative coastal processes. Continentalness is a continuous signed proxy,
 * not distance in metres. Amplitudes are provisional before the existing C2 map. */
public final class GeoMorphCoast37 {
    private GeoMorphCoast37(){}
    static double ease(double x){x=Math.max(0,Math.min(1,x));return x*x*x*(x*(6*x-15)+10);}
    static double window(double x,double lo,double hi,double fade){
        return ease((x-lo)/fade)*ease((hi-x)/fade);
    }
    public static double relief(double h,double c,double erosion,double temp,double moisture,double selector,int x,int z){
        // Shared land/sea field: valley axes persist on both sides of zero.
        double axis=(x+0.61*z)/530.0+selector*2;
        double trough=1-ease(Math.abs(Math.sin(axis))/.40);
        double cold=ease((-temp+.18)/.65);
        double rocky=ease((erosion+.05)/.65);
        double wet=ease((moisture+.35)/.8);
        double fjord=-(24+105*cold+28*rocky)*trough*window(c,-.24,.22,.065);
        double cliff=27*rocky*ease(c/.035)*window(c,0,.15,.05);
        // depositional apron with distributary lows; sand barrier and lagoon
        // occupy the same alongshore envelope, with distinct cross-shore zones.
        double sediment=wet*(1-rocky)*window(c,-.10,.12,.035);
        double fan=12*sediment*(1-trough)-4*sediment*trough;
        double dune=(1-rocky)*(1-.65*wet)*window(c,-.018,.065,.019)
                *(.5+.5*Math.sin((x-.35*z)/38.0+selector*4))*8;
        double lagoon=-9*(1-rocky)*wet*window(c,.015,.095,.022)*(1-trough);
        double ocean=-c;
        // Shelf incision grows downslope, then disappears smoothly in abyssal basin.
        double canyon=-420*trough*window(ocean,.08,.70,.12);
        double basin=-370*ease((ocean-.67)/.27)*(.5+.5*Math.sin((x+z*.38)/2470+selector));
        return h+fjord+cliff+fan+dune+lagoon+canyon+basin;
    }
}
