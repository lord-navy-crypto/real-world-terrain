package org.realscale.neoforge;

import java.util.Queue;

/** Optional bridge implemented by the existing vanilla upload mixin only.
 * The scheduler needs to distinguish <64 and >=64, never a full queue size.
 * Traversal is capped and does not remove or reorder any upload. */
public interface ClientUploadQueueProbe24 {
    int realscale$pendingUpTo(int limit);
    static int countUpTo(Queue<?> queue,int limit){
        if(limit<=0)return 0;
        int count=0;
        var iterator=queue.iterator();
        while(count<limit&&iterator.hasNext()){
            iterator.next();count++;
        }
        return count;
    }
}
