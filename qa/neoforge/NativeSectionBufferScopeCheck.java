import org.realscale.neoforge.NativeSectionBufferScope;

public class NativeSectionBufferScopeCheck {
    private static void check(boolean condition) {
        if (!condition) throw new AssertionError("native section scope");
    }
    public static void main(String[] args) throws Exception {
        check(NativeSectionBufferScope.supports("realscale:realism_max_overworld", -64, 2096));
        check(NativeSectionBufferScope.supports("realscale:extended_terrain_overworld", -2032, 4064));
        check(!NativeSectionBufferScope.supports("minecraft:overworld", -64, 384));
        check(!NativeSectionBufferScope.supports("other:overworld", -2032, 4064));
        check(!NativeSectionBufferScope.supports("realscale:extended_terrain_overworld", -64, 4064));
        check(!NativeSectionBufferScope.supports(null, -2032, 4064));
        check(!NativeSectionBufferScope.active());
        boolean outer = NativeSectionBufferScope.enter();
        try {
            check(NativeSectionBufferScope.active());
            boolean inner = NativeSectionBufferScope.enter();
            try {
                check(inner);
                var task = new java.util.concurrent.FutureTask<Boolean>(NativeSectionBufferScope::active);
                new Thread(task).start();
                check(!task.get());
            } finally { NativeSectionBufferScope.restore(inner); }
            check(NativeSectionBufferScope.active());
        } finally { NativeSectionBufferScope.restore(outer); }
        check(!NativeSectionBufferScope.active());
        try {
            boolean previous = NativeSectionBufferScope.enter();
            try { throw new IllegalArgumentException(); }
            finally { NativeSectionBufferScope.restore(previous); }
        } catch (IllegalArgumentException expected) {}
        check(!NativeSectionBufferScope.active());
        System.out.println("native section scope: PASS");
    }
}
