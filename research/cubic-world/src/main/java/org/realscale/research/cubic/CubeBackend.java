package org.realscale.research.cubic;

import java.util.Map;

/** Side-effect-free worker contract. A backend must not query or mutate Minecraft. */
@FunctionalInterface
public interface CubeBackend {
    CubeData execute(CubeTask task, Map<CubeTask,CubeData> dependencies) throws Exception;
}
