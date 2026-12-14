package org.realscale.neoforge;
import java.util.Random;
public final class ExtendedSkyMathSmoke {
    private static void check(boolean ok,String msg) {if(!ok)throw new AssertionError(msg);}
    private static int scan(double altitude,int step) {
        for(int y=ExtendedVerticalMath.MAX_Y_EXCLUSIVE;y>=ExtendedVerticalMath.MIN_Y;y-=step)
            if(ExtendedSkyMath.preliminary(altitude,y)>0.390625)return y;
        return Integer.MAX_VALUE;
    }
    private static void compare(double altitude,int step) {
        check(scan(altitude,step)==ExtendedSkyMath.preliminaryY(altitude,ExtendedVerticalMath.MIN_Y,ExtendedVerticalMath.HEIGHT,step),"surface parity "+altitude+" step="+step);
    }
    public static void main(String[] args) {
        Random rng=new Random(192L);
        int samples=0;
        for(int i=0;i<30000;i++) {
            double h=rng.nextDouble(-12.0,45.0);
            double altitude=ExtendedSkyMath.normalizedHeight(h);
            compare(altitude,4); samples++;
        }
        for(int y=-2032;y<=2032;y+=4) {
            double h=(y-ExtendedVerticalMath.SEA_LEVEL)/128.0;
            compare(h,4);compare(Math.nextUp(h),4);compare(Math.nextDown(h),4);samples+=3;
        }
        for(double x:new double[]{Double.NaN,Double.NEGATIVE_INFINITY,Double.POSITIVE_INFINITY,0,30.25}){compare(x,4);samples++;}
        check(ExtendedSkyMath.preliminaryY(-100,-2032,4064,4)==Integer.MAX_VALUE,"sentinel");
        check(ExtendedSkyMath.preliminaryY(100,-2032,4064,4)==2032,"top");
        for(int x=-65;x<=65;x++) {
            int grid=ExtendedSkyMath.aquiferGridXZ(x);
            for(int dx=0;dx<2;dx++)for(int offset=0;offset<10;offset++) {
                int center=(grid+dx)*16+offset,quart=Math.floorDiv(center,4)*4;
                boolean found=false;
                for(int i=0;i<6;i++)found|=quart==ExtendedSkyMath.centerQuart(grid,i);
                check(found,"quart center coverage");
            }
        }
        for(int y=-2032;y<2032;y++) {
            int base=Math.floorDiv(y+1,12);
            int min=ExtendedSkyMath.minCenterY(y),max=ExtendedSkyMath.maxCenterY(y);
            for(int dy=-1;dy<=1;dy++)for(int off=0;off<9;off++) {
                int center=(base+dy)*12+off;
                check(center>=min&&center<=max,"vertical center bounds");
            }
            if(ExtendedSkyMath.skyAquiferSafe(y,min-21)) {
                check(min>ExtendedVerticalMath.SEA_LEVEL && max<=2047 && min>=-2048,"packed and sea guard");
                check(!ExtendedSkyMath.skyAquiferSafe(y,min-20),"strict surface guard");
            }
        }
        check(!ExtendedSkyMath.skyAquiferSafe(0,Integer.MAX_VALUE),"unknown surface fails closed");
        check(!ExtendedSkyMath.skyAquiferSafe(2031,-1900),"packed boundary fails closed");
        check(!ExtendedSkyMath.skyAquiferSafe(-1905,-2000),"sea vicinity fails closed");
        check(ExtendedSkyMath.skyAquiferSafe(-1000,-1500),"open sky shortcut");
        System.out.println("ExtendedSkyMath: "+samples+" linear/binary parity cases, exhaustive Y bounds and negative X/Z quart coverage passed");
    }
}
