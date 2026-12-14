package org.realscale.neoforge;

import java.util.*;
import java.util.concurrent.TimeUnit;
import org.realscale.research.cubic.*;

public final class RealScaleCubeDensityChecks {
    private static final CubeBounds B=CubeBounds.EXTENDED;
    private static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);}
    private static CubeKey key(int x,int y,int z){return new CubeKey(B.dimension(),x,y,z);}
    /** Synthetic input fields ONLY; the production morphology consumes them. */
    private static RealScaleCubeDensityProbe probe(int cache) {
        return new RealScaleCubeDensityProbe((x,z)->new RealScaleCubeDensityProbe.Signals(
                7+3*Math.sin(x/370.0)*Math.cos(z/510.0),0.6,
                Math.sin(z/257.0),Math.sin((x+z)/1300.0),Math.cos(x/800.0),Math.sin(z/560.0)),cache);
    }
    private static void kernelParity() {
        var p=probe(2);var r=new Random(5412);
        int carved=0,highCave=0;
        for(int i=0;i<24000;i++) {
            int x=r.nextInt(-800,801),z=r.nextInt(-800,801),y=r.nextInt(B.minBlockY(),B.maxBlockYExclusive());
            double altitude=p.normalizedAltitude(x,z),base=RealScaleCubeDensityProbe.base(altitude,y);
            double indexed=RealScaleCubeDensityProbe.density(base,x,y,z,true);
            double direct=RealScaleCubeDensityProbe.density(base,x,y,z,false);
            check(Double.doubleToLongBits(indexed)==Double.doubleToLongBits(direct),"indexed/direct density parity at "+x+","+y+","+z);
            check(indexed<=base,"cave can only subtract");
            if(base>0&&indexed<=0){carved++;if(y>ExtendedVerticalMath.SEA_LEVEL)highCave++;}
            int top=RealScaleCubeDensityProbe.uncarvedSurface(altitude);
            check(top==B.minBlockY()-1||RealScaleCubeDensityProbe.base(altitude,top)>0,"surface solid");
            check(top==B.maxBlockYExclusive()-1||RealScaleCubeDensityProbe.base(altitude,top+1)<=0,"surface top");
            if(y<top&&y>ExtendedVerticalMath.SEA_LEVEL)
                check(ExtendedVerticalMath.underground(y,top),"local highland underground");
        }
        check(carved>0&&highCave>0,"fixture includes real cave topology above sea");
        System.out.printf("PRODUCTION_KERNEL_PARITY samples=24000 carved=%d aboveSeaCarved=%d%n",carved,highCave);
    }
    private static void cubes() {
        var p=probe(4);
        var keys=new ArrayList<CubeKey>();
        for(int x:new int[]{-49,-48,-1,0,47,48})
            for(int y:new int[]{B.minCubeY(),-116,-102,-75,B.maxCubeY()})
                keys.add(key(x,y,-1));
        Collections.shuffle(keys,new Random(123));
        for(var k:keys)check(p.terrain(k,true).digest().equals(p.terrain(k,false).digest()),"cube digest parity "+k);
        var column=key(0,0,0);
        var before=p.metrics();
        int solid=0,mixed=0,air=0;
        long start=System.nanoTime();
        for(int y=B.minCubeY();y<=B.maxCubeY();y++){
            var d=p.terrain(key(column.x(),y,column.z()),true);
            if(!d.isUniform())mixed++;else if(d.atIndex(0)==RealScaleCubeDensityProbe.VOID)air++;else solid++;
        }
        var after=p.metrics();
        check(after.columnsBuilt()-before.columnsBuilt()==1,"one shared column evaluation");
        check(after.columnHits()-before.columnHits()==253,"reuse horizontal morphology across altitude layers");
        long skipped=after.uniformVoid()-before.uniformVoid();
        check(skipped>0&&mixed>0,"column contains void and cave/surface variation");
        System.out.printf("PRODUCTION_CUBES parity=%d verticalLayers=254 solid=%d mixed=%d void=%d provenVoid=%d evaluatedVoxels=%d columnReuses=253 wallMs=%d%n",
                keys.size(),solid,mixed,air,skipped,after.visitedVoxels()-before.visitedVoxels(),
                TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start));
    }
    private static Map<CubeKey,String> scheduled(int threads)throws Exception {
        var p=probe(8);
        var s=new CubeScheduler(List.of(B),new CubeScheduler.Limits(8,1024,8,2,8),new CubeScheduler.CacheLimits(1024,8L*1024*1024));
        var t=new CubeTicket("probe",key(0,-104,0),1,0,CubeTask.Stage.READY,CubeTicket.Priority.PLAYER);
        s.putTicket(t);
        try(var executor=new CubeExecutor(s,p,threads)) {
            long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(60);
            while(s.snapshot().residentTasks()!=s.snapshot().desiredTasks()) {
                check(s.snapshot().failed()==0,"worker failure");
                check(System.nanoTime()<deadline,"worker timeout");
                if(executor.pump(threads)==0)executor.awaitProgress(100);
            }
            long jobs=s.snapshot().dispatched();
            s.removeTicket(t.owner());s.putTicket(t);
            check(s.snapshot().residentTasks()==s.snapshot().desiredTasks()&&s.snapshot().dispatched()==jobs,"cached revisit");
        }
        var result=new TreeMap<CubeKey,String>();
        for(var task:s.desiredTasks())if(task.stage()==CubeTask.Stage.READY)
            result.put(task.cube(),s.ready(task.cube()).orElseThrow().digest());
        return result;
    }
    private static void verticalFlight()throws Exception {
        var p=probe(16);
        var s=new CubeScheduler(List.of(B),new CubeScheduler.Limits(8,2048,8,2,8),new CubeScheduler.CacheLimits(2048,16L*1024*1024));
        int maxLayers=0,maxTasks=0,verified=0;
        try(var executor=new CubeExecutor(s,p,4)) {
            s.putTicket(new CubeTicket("flight",key(0,0,0),1,0,CubeTask.Stage.READY,CubeTicket.Priority.PLAYER));
            for(int y:new int[]{100,99,-100,-101,-116,-127,-126,-100,100}) {
                // The first transition can leave old work in flight. A
                // running orphan still consumes capacity until return.
                executor.pump(4);
                s.putTicket(new CubeTicket("flight",key(0,y,0),1,0,CubeTask.Stage.READY,CubeTicket.Priority.PLAYER));
                var tasks=s.desiredTasks();
                int layers=(int)tasks.stream().map(t->t.cube().y()).distinct().count();
                check(layers<=5,"only local vertical halo");
                maxLayers=Math.max(maxLayers,layers);maxTasks=Math.max(maxTasks,tasks.size());
                long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(60);
                while(s.snapshot().residentTasks()!=tasks.size()||s.inFlightCount()!=0) {
                    check(s.snapshot().failed()==0&&System.nanoTime()<deadline,"flight drain");
                    if(executor.pump(4)==0)executor.awaitProgress(100);
                }
                for(var task:tasks)if(task.stage()==CubeTask.Stage.READY) {
                    var k=task.cube();
                    check(s.ready(k).orElseThrow().digest().equals(p.terrain(k,false).digest()),"flight density digest "+k);
                    verified++;
                }
            }
        }
        System.out.printf("PRODUCTION_VERTICAL_FLIGHT windows=9 readyDigests=%d maxVerticalLayers=%d maxTasks=%d cacheHits=%d%n",
                verified,maxLayers,maxTasks,s.efficiency().cacheHits());
    }
    public static void main(String[] args)throws Exception {
        kernelParity();cubes();
        var serial=scheduled(1);check(serial.equals(scheduled(4)),"production kernel parallel parity");
        System.out.printf("PRODUCTION_SCHEDULER ready=%d serialFourWorkerParity=true warmRevisit=true%n",serial.size());
        verticalFlight();
        System.out.println("REAL_SCALE_CUBIC_DENSITY_CHECKS_PASS");
    }
}
