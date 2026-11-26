import java.util.*;
import ru.gravityforest.terrainmorph.core.*;
public final class HistoryReplayAndQueueTest {
    static void check(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
    public static void main(String[] args){
        var queue=new HistoryRequestQueue<String>(3);
        check(queue.offer("world",HistoryAction.UNDO),"queue undo");
        check(queue.offer("world",HistoryAction.REDO),"queue redo");
        check(queue.offer("other",HistoryAction.CLEAR),"queue clear");
        check(!queue.offer("world",HistoryAction.UNDO),"bounded");
        for(int i=0;i<1000;i++)check(queue.pollReady("world",true)==null&&queue.size()==3,"busy preserves FIFO");
        check(queue.pollReady("world",false)==HistoryAction.UNDO,"undo first");
        check(queue.pollReady("world",false)==HistoryAction.REDO,"redo second");
        check(queue.pollReady("world",false)==null&&queue.isEmpty(),"dimension safety");
        check(HistoryAction.shortcut('Z',true,false)==HistoryAction.UNDO,"ctrl z");
        check(HistoryAction.shortcut('Y',true,false)==HistoryAction.REDO,"ctrl y");
        check(HistoryAction.shortcut('Z',true,true)==HistoryAction.REDO,"ctrl shift z");
        check(HistoryAction.shortcut('Z',false,false)==null,"plain z");
        var builder=new CompactChangeLog.Builder<Integer>(10000);
        for(int i=0;i<10000;i++)builder.add(i,i,i+1);
        var journal=builder.build();
        var undo=new HistoryReplay<>(journal,true);
        for(int i=9999;i>=5000;i--){
            check(undo.coordinate()==i&&undo.expected()==i+1&&undo.target()==i,"undo order");
            check(undo.coordinate()==i,"waiting retains position");
            undo.complete(i%7!=0);
        }
        check(undo.remaining().size()==5000&&undo.processed()==5000,"partial replay");
        var redo=new HistoryReplay<>(undo.completed(),false);
        int previous=-1;
        while(redo.hasNext()){
            int coordinate=(int)redo.coordinate();
            check(coordinate>previous&&coordinate%7!=0&&redo.expected()==coordinate&&redo.target()==coordinate+1,"redo exact successful subset");
            previous=coordinate;redo.complete(true);
        }
        check(redo.changed()==undo.changed()&&undo.skipped()+undo.changed()==5000,"counts");
        System.out.println("HistoryReplayAndQueueTest OK: ordered shortcuts, queued requests, 10000 journal entries and partial replay");
    }
}
