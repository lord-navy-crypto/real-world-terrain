package org.realscale.research.cubic;

import java.util.HashMap;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** Per-owner immutable-after-construction DAG. Counts roots plus incoming
 * edges from live vertices, not paths. Sliding changes only disjoint slabs. */
final class CubePlan {
    record Vertex(int references,List<CubeTask> dependencies) {}
    record Work(CubePlan plan,boolean sliding,long rootsAdded,long rootsRemoved,long expanded) {}
    private record Window(int x0,int x1,int y0,int y1,int z0,int z1) {
        static Window of(CubeTicket t,CubeBounds b) {
            var c=t.center();
            return new Window((int)Math.max(CubeKey.MIN_CUBE,(long)c.x()-t.horizontal()),
                    (int)Math.min(CubeKey.MAX_CUBE,(long)c.x()+t.horizontal()),
                    (int)Math.max(b.minCubeY(),(long)c.y()-t.vertical()),
                    (int)Math.min(b.maxCubeY(),(long)c.y()+t.vertical()),
                    (int)Math.max(CubeKey.MIN_CUBE,(long)c.z()-t.horizontal()),
                    (int)Math.min(CubeKey.MAX_CUBE,(long)c.z()+t.horizontal()));
        }
        boolean empty(){return x0>x1||y0>y1||z0>z1;}
        Window intersect(Window b){return new Window(Math.max(x0,b.x0),Math.min(x1,b.x1),
                Math.max(y0,b.y0),Math.min(y1,b.y1),Math.max(z0,b.z0),Math.min(z1,b.z1));}
        void visit(CubeTicket t,Consumer<CubeTask> f) {
            if(empty())return;
            for(int x=x0;x<=x1;x++)for(int y=y0;y<=y1;y++)for(int z=z0;z<=z1;z++)
                f.accept(new CubeTask(new CubeKey(t.center().dimension(),x,y,z),t.goal()));
        }
        void subtract(Window other,CubeTicket t,Consumer<CubeTask> f) {
            Window i=intersect(other);
            if(i.empty()){visit(t,f);return;}
            new Window(x0,i.x0-1,y0,y1,z0,z1).visit(t,f);
            new Window(i.x1+1,x1,y0,y1,z0,z1).visit(t,f);
            new Window(i.x0,i.x1,y0,i.y0-1,z0,z1).visit(t,f);
            new Window(i.x0,i.x1,i.y1+1,y1,z0,z1).visit(t,f);
            new Window(i.x0,i.x1,i.y0,i.y1,z0,i.z0-1).visit(t,f);
            new Window(i.x0,i.x1,i.y0,i.y1,i.z1+1,z1).visit(t,f);
        }
    }
    final CubeTicket ticket;
    final Map<CubeTask,Vertex> tasks;
    private final Window window;
    private CubePlan(CubeTicket ticket,Window window,Map<CubeTask,Vertex> tasks) {
        this.ticket=ticket;this.window=window;this.tasks=Collections.unmodifiableMap(tasks);
    }
    static Work update(CubePlan previous,CubeTicket ticket,CubeBounds bounds,int limit) {
        if(bounds==null||!bounds.contains(ticket.center()))
            throw new IllegalArgumentException("ticket center not in registered bounds");
        if(ticket.upperBound()>limit)throw new IllegalStateException("ticket window budget exceeded");
        Window next=Window.of(ticket,bounds);
        boolean slide=previous!=null&&previous.ticket.center().dimension().equals(ticket.center().dimension())
                &&previous.ticket.goal()==ticket.goal()&&!previous.window.intersect(next).empty();
        Builder b=new Builder(bounds,limit,slide?new HashMap<>(previous.tasks):new HashMap<>());
        if(slide) {
            previous.window.subtract(next,previous.ticket,b::removeRoot);
            next.subtract(previous.window,ticket,b::addRoot);
        } else next.visit(ticket,b::addRoot);
        return new Work(new CubePlan(ticket,next,b.tasks),slide,b.added,b.removed,b.expanded);
    }
    private static final class Builder {
        final CubeBounds bounds; final int limit;
        final Map<CubeTask,Vertex> tasks;
        long added,removed,expanded;
        Builder(CubeBounds bounds,int limit,Map<CubeTask,Vertex> tasks) {
            this.bounds=bounds;this.limit=limit;this.tasks=tasks;
        }
        void addRoot(CubeTask t){added++;add(t);}
        void removeRoot(CubeTask t){removed++;remove(t);}
        void add(CubeTask task) {
            Vertex v=tasks.get(task);
            if(v!=null){tasks.put(task,new Vertex(Math.incrementExact(v.references),v.dependencies));return;}
            List<CubeTask> deps=task.dependencies(bounds);
            tasks.put(task,new Vertex(1,deps));expanded++;
            if(tasks.size()>limit)throw new IllegalStateException("dependency budget exceeded");
            for(var d:deps)add(d);
        }
        void remove(CubeTask task) {
            Vertex v=tasks.get(task);
            if(v==null||v.references<=0)throw new IllegalStateException("unbalanced DAG references");
            if(v.references>1){tasks.put(task,new Vertex(v.references-1,v.dependencies));return;}
            tasks.remove(task);
            for(var d:v.dependencies)remove(d);
        }
    }
}
