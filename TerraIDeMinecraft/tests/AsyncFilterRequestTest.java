import java.util.*;
import java.util.concurrent.*;
import ru.gravityforest.terrainmorph.core.*;
public final class AsyncFilterRequestTest {
    static void check(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
    public static void main(String[] args) throws Exception {
        System.setProperty("terraide.compute.workers","3");
        CountDownLatch started=new CountDownLatch(1),release=new CountDownLatch(1);
        var task=FilterComputePool.trySubmit(()->{
            started.countDown();
            try {if(!release.await(5,TimeUnit.SECONDS))throw new AssertionError("release");}
            catch(InterruptedException e){throw new RuntimeException(e);}
            return 42;
        });
        check(task!=null&&started.await(5,TimeUnit.SECONDS)&&!task.isDone(),"nonblocking handoff");
        check(FilterComputePool.trySubmit(()->0)==null,"bounded admission");
        release.countDown();check(task.get(5,TimeUnit.SECONDS)==42,"result");
        Random random=new Random(771);
        long comparisons=0;
        for(int round=0;round<40;round++){
            int[][] rgb=new int[33][33],heights=new int[33][33];
            String[][] families=new String[33][33];
            for(int y=0;y<33;y++)for(int x=0;x<33;x++){
                rgb[y][x]=random.nextInt(8)==0?-1:random.nextInt(1<<24);
                heights[y][x]=random.nextInt(8);families[y][x]=random.nextBoolean()?"rock":"soil";
            }
            var grid=new RgbFilter.Grid(rgb,heights);
            var rgbRequest=DenseFilterRequest.rgb(grid,RgbFilter.Operation.CLOSE,3,75,4,true);
            var tonalRequest=DenseFilterRequest.tonal(grid,families,TonalNeighborhood.Mode.MEDIAN,3,75,4,true);
            int[][] expected=RgbFilter.applySequential(grid,RgbFilter.Operation.CLOSE,3,75,4,true);
            int[][] tone=TonalNeighborhood.applySequential(grid,families,TonalNeighborhood.Mode.MEDIAN,3,4,75,true);
            check(rgbRequest.matches(grid,null)&&tonalRequest.matches(grid,families),"fresh capture");
            int previous=rgb[0][0];rgb[0][0]^=1;
            check(!rgbRequest.matches(grid,null)&&!tonalRequest.matches(grid,families),"reject stale colors");
            check(Arrays.deepEquals(expected,rgbRequest.compute()),"owned RGB snapshot");
            check(Arrays.deepEquals(tone,tonalRequest.compute()),"owned tonal snapshot");
            rgb[0][0]=previous;heights[1][1]++;
            check(!rgbRequest.matches(grid,null),"reject changed heights");
            heights[1][1]--;families[1][1]="different";
            check(!tonalRequest.matches(grid,families),"reject changed families");
            check(rgbRequest.matches(grid,null),"RGB ignores families");
            comparisons+=2L*33*33;
        }
        CompletableFuture<Integer> failure=null;
        long until=System.nanoTime()+TimeUnit.SECONDS.toNanos(5);
        while(failure==null&&System.nanoTime()<until){failure=FilterComputePool.trySubmit(()->{throw new IllegalArgumentException("test");});Thread.yield();}
        check(failure!=null,"admission released");
        try {failure.join();throw new AssertionError("exception lost");}catch(CompletionException expected){}
        CompletableFuture<Integer> after=null;
        until=System.nanoTime()+TimeUnit.SECONDS.toNanos(5);
        while(after==null&&System.nanoTime()<until){after=FilterComputePool.trySubmit(()->7);Thread.yield();}
        check(after!=null&&after.get(5,TimeUnit.SECONDS)==7,"recovered after failure");
        System.out.println("AsyncFilterRequestTest OK: "+comparisons+" cells; nonblocking admission, stale inputs and failure recovery");
    }
}
