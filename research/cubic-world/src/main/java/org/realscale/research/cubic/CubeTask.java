package org.realscale.research.cubic;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Prototype DAG only. LIGHT and READY do NOT mean Minecraft lighting/FULL. */
public record CubeTask(CubeKey cube, Stage stage) implements Comparable<CubeTask> {
    public enum Stage { TERRAIN, FEATURES, LIGHT, READY }

    public CubeTask { Objects.requireNonNull(cube); Objects.requireNonNull(stage); }
    public List<CubeTask> dependencies(CubeBounds bounds) {
        if(!bounds.contains(cube))throw new IllegalArgumentException("outside bounds");
        var list=new ArrayList<CubeTask>(7);
        switch(stage) {
            case TERRAIN -> {}
            case FEATURES -> {
                list.add(new CubeTask(cube,Stage.TERRAIN));
                for(var n:bounds.neighbors(cube))list.add(new CubeTask(n,Stage.TERRAIN));
            }
            case LIGHT -> {
                list.add(new CubeTask(cube,Stage.FEATURES));
                for(var n:bounds.neighbors(cube))list.add(new CubeTask(n,Stage.FEATURES));
            }
            case READY -> list.add(new CubeTask(cube,Stage.LIGHT));
        }
        return List.copyOf(list);
    }
    @Override public int compareTo(CubeTask other) {
        int c=cube.compareTo(other.cube);
        if(c==0)c=stage.compareTo(other.stage);
        return c;
    }
}
