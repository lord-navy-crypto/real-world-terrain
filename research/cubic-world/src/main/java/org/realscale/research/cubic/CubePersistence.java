package org.realscale.research.cubic;

import java.io.IOException;
import java.util.Objects;
import java.util.Optional;

/** Independent storage backend contract. Implementations must preserve revisions. */
public interface CubePersistence {
    record Saved(long revision,CubeData data) {
        public Saved {if(revision<0)throw new IllegalArgumentException("negative revision");Objects.requireNonNull(data);}
        public boolean edited(){return revision>0;}
    }
    Optional<Saved> read(CubeKey key)throws IOException;
    Saved writeGenerated(CubeKey key,CubeData data)throws IOException;
    Saved writeEdit(CubeKey key,long expectedRevision,CubeData data)throws IOException;
}
