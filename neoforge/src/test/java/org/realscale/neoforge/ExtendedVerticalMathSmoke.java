package org.realscale.neoforge;
public final class ExtendedVerticalMathSmoke {
    static void check(boolean value,String label) { if(!value)throw new AssertionError(label); }
    public static void main(String[] args) {
        check(ExtendedVerticalMath.HEIGHT==4064,"height");
        check(ExtendedVerticalMath.SEA_LEVEL==-1905,"sea");
        check(ExtendedVerticalMath.SEA_LEVEL-ExtendedVerticalMath.MIN_Y==127,"unchanged seabed capacity");
        check(ExtendedVerticalMath.MAX_Y_EXCLUSIVE-ExtendedVerticalMath.SEA_LEVEL==3937,"new surface capacity");
        check(ExtendedVerticalMath.translateLegacyY(63)==-1905,"absolute anchor sea");
        check(ExtendedVerticalMath.translateLegacyY(-64)==-2032,"absolute anchor bottom");
        check(ExtendedVerticalMath.translateLegacyY(128)==-1840,"ore anchor");
        check(ExtendedVerticalMath.LAVA_LEVEL==-2022,"lava table follows sea");
        check(ExtendedVerticalMath.expandedElevation(-100)==-100,"ocean unchanged");
        check(ExtendedVerticalMath.expandedElevation(256)==256,"lowland unchanged");
        check(ExtendedVerticalMath.expandedElevation(1000)>1700,"higher mountain");
        check(ExtendedVerticalMath.expandedElevation(5000)==3872,"summit headroom");
        check(Math.abs(ExtendedVerticalMath.canonicalCaveY(-641)-(63+736))<1.0,"highland inverse");
        check(ExtendedVerticalMath.canonicalCaveY(-1905)==63,"sea-relative cave network");
        check(ExtendedVerticalMath.underground(1500,1800),"above sea but inside mountain");
        check(!ExtendedVerticalMath.underground(1500,1200),"above local ground");
        check(!ExtendedVerticalMath.underground(-1800,-1800),"surface boundary");
        check(ExtendedVerticalMath.underground(-2000,-1850),"below sea underground");
        check(!ExtendedVerticalMath.underground(-2033,-1850),"world minimum");
        check(!ExtendedVerticalMath.safeCave(-2032,30),"bedrock margin");
        check(!ExtendedVerticalMath.safeCave(1300,0.15),"protect thin roof");
        check(ExtendedVerticalMath.safeCave(1300,0.25),"high altitude cave");
        check(ExtendedVerticalMath.legacyY(-1905)==63,"runtime sea conversion");
        check(ExtendedVerticalMath.legacyY(-1928)==40,"slime underground boundary");
        check(ExtendedVerticalMath.legacyY(-1917)==51,"swamp lower boundary");
        check(ExtendedVerticalMath.legacyY(-1899)==69,"swamp upper boundary");
        check(ExtendedVerticalMath.legacyY(-900)==1068,"highland temperature uses altitude");
        for(int y=ExtendedVerticalMath.MIN_Y;y<ExtendedVerticalMath.MAX_Y_EXCLUSIVE;y++)
            check(ExtendedVerticalMath.translateLegacyY(ExtendedVerticalMath.legacyY(y))==y,"round trip "+y);
        System.out.println("ExtendedVerticalMath: boundary and 4064 round-trip checks passed");
    }
}
