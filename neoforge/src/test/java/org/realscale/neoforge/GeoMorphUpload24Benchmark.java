package org.realscale.neoforge;
import java.util.*;
import java.util.concurrent.ConcurrentLinkedQueue;
public class GeoMorphUpload24Benchmark {
 static volatile long sink;
 static long oldQueue(Queue<Integer> q,int n){long s=0;for(int i=0;i<n;i++)s+=Math.min(64,q.size());return s;}
 static long newQueue(Queue<Integer> q,int n){long s=0;for(int i=0;i<n;i++)s+=ClientUploadQueueProbe24.countUpTo(q,64);return s;}
 static void benchQueue(){for(int n:new int[]{32,256,2048,8192}){Queue<Integer> q=new ConcurrentLinkedQueue<>();for(int i=0;i<n;i++)q.add(i);for(int k=0;k<3;k++){sink=oldQueue(q,5000);sink=newQueue(q,5000);}for(int k=0;k<5;k++){long t=System.nanoTime();long a=oldQueue(q,20000);long u=System.nanoTime();long b=newQueue(q,20000);long v=System.nanoTime();if(a!=b)throw new AssertionError();System.out.printf("queue %d %.3f -> %.3f ms%n",n,(u-t)*1e-6,(v-u)*1e-6);}}}
 public static void main(String[] args){benchQueue();}
}
