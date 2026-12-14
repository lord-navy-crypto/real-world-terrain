package org.realscale.research.cubic;

import java.util.Objects;

/** Absolute cube radii, independent of the world's total height. */
public record CubeTicket(String owner, CubeKey center, int horizontal, int vertical,
                         CubeTask.Stage goal, Priority priority) {
    public enum Priority { PLAYER, FORCED, PREFETCH }

    public CubeTicket {
        Objects.requireNonNull(owner); Objects.requireNonNull(center);
        Objects.requireNonNull(goal); Objects.requireNonNull(priority);
        if(owner.isBlank() || owner.length()>128 || horizontal<0 || vertical<0
                || horizontal>64 || vertical>64)
            throw new IllegalArgumentException("invalid ticket or radius");
    }
    public long upperBound() {
        return (2L*horizontal+1)*(2L*horizontal+1)*(2L*vertical+1);
    }
}
