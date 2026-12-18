package org.realscale.neoforge.compat.season;

/** A synchronous, thread-confined context. Every enter must have a finally/restore. */
public final class ScopedClimateContext<T> {
    private final ThreadLocal<T> local = new ThreadLocal<>();
    public T current() { return local.get(); }
    public T enter(T value) {
        T previous = current();
        restore(value);
        return previous;
    }
    public void restore(T previous) {
        if (previous == null) local.remove();
        else local.set(previous);
    }
}
