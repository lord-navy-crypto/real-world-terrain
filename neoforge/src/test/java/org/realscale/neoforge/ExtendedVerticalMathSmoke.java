package org.realscale.neoforge;
public final class ExtendedVerticalMathSmoke {
    static void check(boolean value,String label) { if(!value)throw new AssertionError(label); }
    public static void main(String[] args) {
        check(ExtendedVerticalMath.HEIGHT==4064,"height");
        check(ExtendedVerticalMath.underground(1500,1800),"above sea but inside mountain");
        check(!ExtendedVerticalMath.underground(1500,1200),"above local ground");
        check(!ExtendedVerticalMath.underground(1800,1800),"surface boundary");
        check(ExtendedVerticalMath.underground(-2000,70),"deep underground");
        check(!ExtendedVerticalMath.underground(-2033,70),"world minimum");
        check(!ExtendedVerticalMath.safeCave(-2032,30),"bedrock margin");
        check(ExtendedVerticalMath.safeCave(-1700,10),"deep cave eligibility");
        check(!ExtendedVerticalMath.safeCave(1300,0.15),"protect thin roof");
        check(ExtendedVerticalMath.safeCave(1300,0.25),"high altitude cave");
        check(ExtendedVerticalMath.deepGalleryCandidate(-1700),"deep network");
        check(!ExtendedVerticalMath.deepGalleryCandidate(-40),"upper network independent");
        check(ExtendedVerticalMath.deepDry(-1400),"deep fluid policy");
        check(!ExtendedVerticalMath.deepDry(-2030),"bottom lava zone");
        check(!ExtendedVerticalMath.deepDry(63),"sea unaffected");
        System.out.println("ExtendedVerticalMath: 15 boundary checks passed");
    }
}
