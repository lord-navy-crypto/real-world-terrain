package org.realscale.neoforge;

/** Finite, deterministic sediment routing in dimensionless mass units.
 * Every pass accounts for retained, exported and still mobile material.
 * Local source and capacity do not depend on distant accumulated flux. */
public final class GeoMorphSediment42 {
    static final int ROUNDS=12;
    private GeoMorphSediment42(){}
    record Budget(float[] received,float[] retained,double generated,double deposited,double exported,double mobile){}
    static Budget route(int[] next,double[] height,int[] runoff,int side,int step){
        int n=next.length;
        double[] current=new double[n],future=new double[n],capacity=new double[n];
        float[] received=new float[n],retained=new float[n];
        double generated=0,deposited=0,exported=0;
        for(int i=0;i<n;i++){
            int j=next[i];
            if(height[i]<=0||j<0)continue;
            double distance=step*((i%side!=j%side&&i/side!=j/side)?Math.sqrt(2):1);
            double grade=Math.max(0,(height[i]-height[j])/distance);
            double moisture=runoff[i]/(double)GeoMorphHydrology31.UNIT;
            current[i]=Math.min(3,moisture*grade*1.8);
            generated+=current[i];
            capacity[i]=.08+4.5*Math.sqrt(Math.min(2,grade))*Math.sqrt(moisture);
        }
        for(int r=0;r<ROUNDS;r++){
            for(int i=0;i<n;i++){
                double amount=current[i];
                if(amount<=0)continue;
                if(height[i]<=0){exported+=amount;continue;}
                int j=next[i];
                if(r>0)received[i]+=(float)amount;
                double transfer=j<0?0:Math.min(amount*.94,capacity[i]);
                double deposit=amount-transfer;
                retained[i]+=(float)deposit;deposited+=deposit;
                if(j>=0)future[j]+=transfer;
            }
            double[] t=current;current=future;future=t;
            java.util.Arrays.fill(future,0);
        }
        double mobile=0;for(double v:current)mobile+=v;
        return new Budget(received,retained,generated,deposited,exported,mobile);
    }
    static double relief(double original,double stage,double width,double distance,double slope,double flux,
                         double received,double retained,double downstreamSlope){
        double base=GeoMorphSediment41.relief(original,stage,width,distance,slope,flux,received,downstreamSlope);
        if(original<=stage+.5||stage<=0||distance<=width+4||distance>=width+90)return base;
        double d=distance-width-4;
        double support=GeoMorphSediment41.ease(d/10)*(1-GeoMorphSediment41.ease(d/84));
        if(base<0)return base;
        double deposition=18*GeoMorphSediment41.ease(retained/.65)*(1-GeoMorphSediment41.ease(slope/.08))*support;
        return Math.max(base,Math.min(deposition,Math.max(0,stage+18-original)*support));
    }
}
