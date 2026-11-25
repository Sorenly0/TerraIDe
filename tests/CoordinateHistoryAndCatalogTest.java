import java.util.*;
import ru.gravityforest.terrainmorph.core.*;
public final class CoordinateHistoryAndCatalogTest {
    static void check(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
    public static void main(String[] args){
        var cursor=new HistoryBatchCursor(10000);
        int consumed=0;
        while(cursor.hasNext()){
            int i=cursor.peek();
            check(cursor.peek()==i && cursor.processed()==consumed,"waiting must not consume");
            check(cursor.take()==i,"order");consumed++;
        }
        check(consumed==10000&&cursor.percent()==100,"completion");
        Random r=new Random(773);
        var entries=new ArrayList<BlockSearchIndex.Entry>();
        for(int i=0;i<2000;i++)entries.add(new BlockSearchIndex.Entry(
                (i%3==0?"mod":"minecraft")+":block_"+i,"Блок "+r.nextInt(100),i%3!=0));
        var index=new BlockSearchIndex(entries,(group,id)->group.equals("all")||id.startsWith(group+":"));
        int comparisons=0;
        for(String group:List.of("all","minecraft","mod"))for(int q=0;q<100;q++){
            String query=q%2==0?""+q:"блок "+q;
            var expected=entries.stream().filter(e->group.equals("all")||e.id().startsWith(group+":"))
                    .filter(e->e.id().contains(query)||e.label().toLowerCase(Locale.ROOT).contains(query))
                    .sorted(Comparator.comparing(BlockSearchIndex.Entry::label).thenComparing(BlockSearchIndex.Entry::id))
                    .map(BlockSearchIndex.Entry::id).toList();
            var actual=index.search(group,query);
            check(expected.equals(actual),"catalog ordering/search");
            check(actual==index.search(group,query),"cached result");
            comparisons+=actual.size();
        }
        check(index.group("all").size()==1333,"group excludes mod blocks");
        System.out.println("CoordinateHistoryAndCatalogTest OK: "+consumed+" cursor entries; 300 searches, "+comparisons+" results");
    }
}
