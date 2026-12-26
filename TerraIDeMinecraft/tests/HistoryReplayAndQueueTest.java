import java.util.*;
import ru.gravityforest.terrainmorph.core.*;
public final class HistoryReplayAndQueueTest {
    static void check(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
    public static void main(String[] args){
        var log=new BoundedHistory<String>(100,300000);
        log.add("large",400000);
        log.pop();
        log.pushRedo("done",60000);
        log.pushUndo("left",340000);
        check("left".equals(log.peek()) && "done".equals(log.peekRedo())
                && log.blockCount()==400000,"lost interrupted undo");
        log.pop();
        log.pushRedo("rest",340000);
        check("rest".equals(log.popRedo()) && "done".equals(log.peekRedo()),"lost redo order");
        log.pushUndo("part",20000);
        log.pushRedo("rest",320000);
        check("rest".equals(log.peekRedo()) && "part".equals(log.peek()),"lost interrupted redo");
        log.add("new",290000);
        check(log.size()==1 && log.redoSize()==0 && log.blockCount()==290000,"weight limit after edit");
        var full=new BoundedHistory<String>(3,100);
        for(String item:List.of("a","b","c"))full.add(item,10);
        for(int i=0;i<2;i++)full.pushRedo(full.pop(),10);
        full.pop();
        full.pushRedo("a1",5);
        full.pushUndo("a2",5);
        check("a2".equals(full.peek()) && "a1".equals(full.peekRedo()) && full.redoSize()==2,
                "dropped the next action instead of the most distant one");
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
        var fullUndo=new HistoryReplay<>(journal,true);
        while(fullUndo.hasNext())fullUndo.complete(true);
        var reversed=fullUndo.completed();
        var roundTrip=new HistoryReplay<>(reversed,false);
        var partialRedo=new HistoryReplay<>(reversed,false);
        for(int i=0;i<10000;i++){
            check(roundTrip.coordinate()==i && roundTrip.expected()==i && roundTrip.target()==i+1,"full redo order");
            roundTrip.complete(true);
            if(i<1234)partialRedo.complete(i%2==0);
        }
        var restored=roundTrip.completed();
        var rest=partialRedo.remaining();
        var applied=partialRedo.completed();
        check(rest.size()==8766 && rest.coordinateAt(0)==9999 && rest.coordinateAt(8765)==1234,"reversed prefix");
        check(applied.size()==617 && applied.coordinateAt(616)==1232,"reversed subset");
        for(int i=0;i<10000;i++)check(restored.coordinateAt(i)==i,"round trip");
        Random random=new Random(8867);
        for(int t=0;t<200;t++){
            var input=t%2==0?journal:reversed;
            var replay=new HistoryReplay<>(input,t%2==0);
            int amount=random.nextInt(input.size()+1);
            ArrayList<Long> expected=new ArrayList<>();
            for(int i=0;i<amount;i++){
                boolean success=t%5==0 || random.nextBoolean();
                if(success)expected.add(input.coordinateAt(input.size()-1-i));
                replay.complete(success);
            }
            var output=replay.completed();
            check(output.size()==expected.size(),"subset size");
            for(int i=0;i<output.size();i++)check(output.coordinateAt(i)==expected.get(i),"subset order");
            var remaining=replay.remaining();
            check(remaining.size()+amount==input.size(),"remaining count");
            for(int i=0;i<remaining.size();i++)check(remaining.coordinateAt(i)==input.coordinateAt(i),"remaining order");
        }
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
