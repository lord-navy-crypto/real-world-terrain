package org.realscale.neoforge;

/** Authored procedural candidates, not DEM-calibrated. All 72 catalog slots
 * participate in a continuous, bounded regional blend atop the legacy six.
 * Height signal uses 128 blocks per density unit. */
final class UnifiedLandformMath {
    private static final double CELL=4096.0, TAU=2*Math.PI;
    record Profile(String id,int group,int variant,double amplitude,double wavelength,double micro,double microWave) {}
    static final Profile[] PROFILES={
        new Profile("fold_mountains", 0, 0, 180, 1800, 2.7, 5),
        new Profile("fault_block_mountains", 0, 1, 300, 2200, 4.5, 7.5),
        new Profile("sharp_alpine_ridges", 0, 2, 400, 1200, 6, 10),
        new Profile("rounded_old_mountains", 0, 3, 180, 2000, 2.7, 12.5),
        new Profile("dissected_hills", 0, 4, 70, 850, 1.05, 15),
        new Profile("cuesta_ridges", 0, 5, 120, 1200, 1.8, 17.5),
        new Profile("high_plateau", 1, 0, 180, 3000, 1.8, 6.5),
        new Profile("dissected_plateau", 1, 1, 190, 2400, 1.9, 9),
        new Profile("loess_plateau", 1, 2, 100, 850, 1, 11.5),
        new Profile("rift_basin", 1, 3, 160, 2500, 1.6, 14),
        new Profile("intermontane_basin", 1, 4, 90, 2200, 0.9, 16.5),
        new Profile("mesa_butte", 1, 5, 110, 650, 1.1, 19),
        new Profile("v_valley", 2, 0, 90, 450, 0.9, 8),
        new Profile("incised_canyon", 2, 1, 180, 700, 1.8, 10.5),
        new Profile("slot_canyon", 2, 2, 35, 95, 0.35, 13),
        new Profile("river_terraces", 2, 3, 45, 600, 0.45, 15.5),
        new Profile("waterfall_gorge", 2, 4, 110, 500, 1.1, 18),
        new Profile("meander_bedrock", 2, 5, 90, 950, 0.9, 20.5),
        new Profile("meander_floodplain", 3, 0, 8, 850, 0.2, 9.5),
        new Profile("braided_river", 3, 1, 7, 340, 0.2, 12),
        new Profile("alluvial_fan", 3, 2, 45, 950, 0.27, 14.5),
        new Profile("inland_delta", 3, 3, 10, 1200, 0.2, 17),
        new Profile("oxbow_lakes", 3, 4, 5, 450, 0.2, 19.5),
        new Profile("levee_backswamp", 3, 5, 4, 200, 0.2, 22),
        new Profile("u_valley", 4, 0, 160, 900, 1.92, 5),
        new Profile("fjord", 4, 1, 300, 1800, 3.6, 7.5),
        new Profile("cirque", 4, 2, 150, 550, 1.8, 10),
        new Profile("arete_horn", 4, 3, 330, 1400, 3.96, 12.5),
        new Profile("hanging_valley", 4, 4, 130, 600, 1.56, 15),
        new Profile("glacial_trough_lake", 4, 5, 55, 850, 0.66, 17.5),
        new Profile("moraine_ridges", 5, 0, 35, 350, 0.21, 6.5),
        new Profile("drumlin_field", 5, 1, 30, 220, 0.2, 9),
        new Profile("esker", 5, 2, 16, 180, 0.2, 11.5),
        new Profile("kettle_lakes", 5, 3, 12, 170, 0.2, 14),
        new Profile("outwash_plain", 5, 4, 10, 700, 0.2, 16.5),
        new Profile("kame_terrace", 5, 5, 28, 450, 0.2, 19),
        new Profile("shield_volcano", 6, 0, 310, 1700, 5.58, 8),
        new Profile("stratovolcano", 6, 1, 540, 1000, 8, 10.5),
        new Profile("caldera", 6, 2, 220, 1050, 3.96, 13),
        new Profile("cinder_cones", 6, 3, 95, 280, 1.71, 15.5),
        new Profile("lava_plateau", 6, 4, 85, 2000, 1.53, 18),
        new Profile("volcanic_neck", 6, 5, 160, 220, 2.88, 20.5),
        new Profile("tower_karst", 7, 0, 120, 190, 1.68, 9.5),
        new Profile("cone_karst", 7, 1, 100, 160, 1.4, 12),
        new Profile("doline_field", 7, 2, 35, 130, 0.49, 14.5),
        new Profile("polje", 7, 3, 45, 700, 0.63, 17),
        new Profile("karst_gorge", 7, 4, 95, 400, 1.33, 19.5),
        new Profile("pavement_karst", 7, 5, 12, 110, 0.2, 22),
        new Profile("linear_dunes", 8, 0, 30, 220, 0.2, 5),
        new Profile("barchan_dunes", 8, 1, 22, 160, 0.2, 7.5),
        new Profile("star_dunes", 8, 2, 65, 420, 0.26, 10),
        new Profile("transverse_dunes", 8, 3, 24, 100, 0.2, 12.5),
        new Profile("parabolic_dunes", 8, 4, 30, 250, 0.2, 15),
        new Profile("yardang_field", 8, 5, 17, 100, 0.2, 17.5),
        new Profile("badlands", 9, 0, 70, 190, 0.84, 6.5),
        new Profile("pediment", 9, 1, 25, 1300, 0.3, 9),
        new Profile("playa", 9, 2, 5, 1000, 0.2, 11.5),
        new Profile("desert_pavement", 9, 3, 6, 160, 0.2, 14),
        new Profile("inselberg", 9, 4, 240, 550, 2.88, 16.5),
        new Profile("wadi", 9, 5, 35, 450, 0.42, 19),
        new Profile("sea_cliffs", 10, 0, 60, 300, 0.2, 8),
        new Profile("sandy_beach", 10, 1, 8, 200, 0.2, 10.5),
        new Profile("barrier_island", 10, 2, 12, 380, 0.2, 13),
        new Profile("tidal_flat", 10, 3, 3, 450, 0.2, 15.5),
        new Profile("estuary", 10, 4, 20, 1000, 0.2, 18),
        new Profile("river_delta", 10, 5, 12, 600, 0.2, 20.5),
        new Profile("peat_bog", 11, 0, 3, 600, 0.2, 9.5),
        new Profile("fen", 11, 1, 4, 450, 0.2, 12),
        new Profile("thermokarst_lakes", 11, 2, 12, 200, 0.2, 14.5),
        new Profile("patterned_ground", 11, 3, 2, 20, 0.2, 17),
        new Profile("pingo", 11, 4, 35, 130, 0.2, 19.5),
        new Profile("coastal_lagoon", 11, 5, 8, 450, 0.2, 22)
    };
    private UnifiedLandformMath() {}
    private static double smooth(double x) { x=Math.max(0,Math.min(1,x)); return x*x*(3-2*x); }
    private static double gate(double a,double b,double x) { return smooth((x-a)/(b-a)); }
    private static double sq(double x){return x*x;}
    private static double ridge(double x){return 1-Math.abs(x);}
    private static double step(double x){return Math.tanh(4*x);}
    private static double ring(double r,double c,double w){return Math.exp(-sq((r-c)/w));}
    private static long hash(long x,long z){long h=x*0x9e3779b97f4a7c15L^z*0xc2b2ae3d27d4eb4fL; h=(h^(h>>>30))*0xbf58476d1ce4e5b9L; h=(h^(h>>>27))*0x94d049bb133111ebL; return h^(h>>>31);}
    static int index(long x,long z){return (int)Math.floorMod(hash(x,z),72L);}
    static double shape(Profile p,double x,double z){
        double u=x/p.wavelength(),v=z/p.wavelength(),a=Math.sin(TAU*u),b=Math.sin(TAU*v);
        double m=Math.sin(TAU*(u+0.18*b)), n=Math.sin(TAU*(v+0.21*a)), r=Math.hypot(a,b);
        double q=ridge(m), t=ridge(n), bowl=Math.exp(-5*r*r);
        return switch(p.group()*6+p.variant()){
            case 0 -> a; case 1 -> step(a)*(.65+.35*b); case 2 -> 2*q*q-1;
            case 3 -> .5*(a+b); case 4 -> a*.7+.3*Math.sin(3*TAU*u+b); case 5 -> Math.tanh(3*m)+.25*n;
            case 6 -> step(a+b)*.6; case 7 -> step(a+b)*.6-.4*q; case 8 -> .6*a-.4*t*t;
            case 9 -> -q*q+.2*b; case 10 -> -bowl; case 11 -> Math.pow(bowl,.25)*step(.55-r);
            case 12 -> -q; case 13 -> -Math.pow(q,3); case 14 -> -Math.pow(q,12);
            case 15 -> -q+.22*step(Math.sin(4*Math.PI*q)); case 16 -> -q*q*(.65+.35*b); case 17 -> -ridge(Math.sin(TAU*(u+.4*b)));
            case 18 -> -.5*q+.12*n; case 19 -> -.45*Math.max(q,t)+.15*a*b;
            case 20 -> bowl*(1-.35*q*t); case 21 -> -.35*Math.max(q,t)+.15*bowl;
            case 22 -> -ring(r,.6,.12)*.6; case 23 -> .3*ring(q,.7,.1)-.4*q*q;
            case 24 -> -gate(.05,.75,q); case 25 -> -gate(.15,.9,q)*(.7+.3*b);
            case 26 -> -bowl+.3*ring(r,.75,.15); case 27 -> q*q*t*t; case 28 -> -.6*q*q+.3*t; case 29 -> -bowl*.8;
            case 30 -> ring(q,.55,.15); case 31 -> Math.exp(-2*a*a-8*b*b); case 32 -> Math.pow(q,8);
            case 33 -> -Math.pow(bowl,2); case 34 -> .12*(a+b); case 35 -> .5*step(a)*t;
            case 36 -> Math.max(0,1-r/1.4); case 37 -> Math.pow(Math.max(0,1-r/1.4),2);
            case 38 -> .7*ring(r,.65,.22)-bowl; case 39 -> Math.pow(bowl,3)-.3*Math.pow(bowl,10);
            case 40 -> .6*step(a+b); case 41 -> Math.pow(bowl,6);
            case 42 -> Math.pow(bowl,.45); case 43 -> bowl; case 44 -> -bowl;
            case 45 -> -gate(.15,.65,bowl); case 46 -> -Math.pow(q,5); case 47 -> -.35*Math.max(Math.pow(q,10),Math.pow(t,10));
            case 48 -> .7*m+.3*Math.sin(2*TAU*u+.6); case 49 -> ring(r,.55,.2)*(.6+.4*a);
            case 50 -> (q*t+ridge(Math.sin(TAU*(u+v))))*.5; case 51 -> .7*a+.3*Math.sin(2*TAU*u);
            case 52 -> .65*Math.sin(TAU*(u+.35*b*b))+.25*b; case 53 -> Math.exp(-7*a*a-1.5*b*b);
            case 54 -> .4*a-.6*Math.pow(q*t,.5); case 55 -> .4*a; case 56 -> -gate(.15,.7,bowl);
            case 57 -> .12*a*b; case 58 -> Math.pow(bowl,4); case 59 -> -.6*Math.pow(q,4);
            case 60 -> .7*step(a); case 61 -> .16*a; case 62 -> .5*Math.pow(q,8);
            case 63 -> .08*(a+b); case 64 -> -.5*q*q; case 65 -> .2*bowl-.3*Math.max(q,t);
            case 66 -> -.12*bowl; case 67 -> .14*a*b; case 68 -> -Math.pow(bowl,2);
            case 69 -> .12*(Math.cos(TAU*u)+Math.cos(TAU*v)); case 70 -> Math.pow(bowl,4); case 71 -> -.5*bowl+.3*ring(r,.7,.15);
            default -> throw new IllegalArgumentException("unknown profile");
        };
    }
    private static double at(long ix,long iz,double x,double z,double continent,double temp,double wet,double original){
        Profile p=PROFILES[index(ix,iz)];
        double cold=1-gate(-.45,.35,temp), dry=1-gate(-.15,.55,wet);
        double high=gate(.1,1.2,original), low=1-gate(.15,.8,original);
        double coast=1-gate(.12,.5,Math.abs(continent));
        double suitability=switch(p.group()){
            case 0,1 -> .2+.8*high;
            case 2 -> .35+.65*high;
            case 3 -> low*(.2+.8*(1-dry));
            case 4,5 -> cold*(.25+.75*high);
            case 6 -> .65;
            case 7 -> .25+.75*(1-dry);
            case 8,9 -> dry*(.3+.7*(1-cold));
            case 10 -> coast;
            case 11 -> low*Math.max(cold,1-dry);
            default -> 0;
        };
        // Use authored amplitudes as bounded priors, not literal fitted heights.
        double macro=Math.min(32,p.amplitude()*.18)*Math.max(-1,Math.min(1,shape(p,x,z)));
        double micro=Math.min(1,p.micro()*.25)*Math.sin(TAU*x/p.microWave())*Math.sin(TAU*z/p.microWave());
        return suitability*(macro+micro)/128.0;
    }
    static double delta(double x,double z,double continent,double temp,double wet,double original){
        if(!Double.isFinite(x)||!Double.isFinite(z)||!Double.isFinite(continent)||!Double.isFinite(temp)||!Double.isFinite(wet)||!Double.isFinite(original))return 0;
        double land=gate(-.10,.22,continent);
        if(land==0)return 0;
        long ix=(long)Math.floor(x/CELL),iz=(long)Math.floor(z/CELL);
        double u=x/CELL-ix,v=z/CELL-iz;
        // Triangular interpolation: at most three profiles, shared vertices on
        // every boundary. Smooth barycentric weights vanish at their edges.
        long bx, bz; double a,b,c;
        if(u>=v){bx=ix+1;bz=iz;a=1-u;b=u-v;c=v;}
        else{bx=ix;bz=iz+1;a=1-v;b=v-u;c=u;}
        a=smooth(a);b=smooth(b);c=smooth(c);
        double d=0;
        if(a>0)d+=a*at(ix,iz,x,z,continent,temp,wet,original);
        if(b>0)d+=b*at(bx,bz,x,z,continent,temp,wet,original);
        if(c>0)d+=c*at(ix+1,iz+1,x,z,continent,temp,wet,original);
        return land*d/(a+b+c);
    }
}
