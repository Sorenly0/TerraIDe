import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import ru.gravityforest.terrainmorph.core.ChunkSectionBatch;

public final class ChunkSectionBatchHotPathTest {
    public static void main(String[] args) {
        Random random=new Random(0x75177L);
        ChunkSectionBatch<Integer> batch=new ChunkSectionBatch<>();
        for (int pass=0;pass<120;pass++) {
            Map<Long,List<Integer>> reference=new LinkedHashMap<>();
            int count=pass%4==0?24000:4000;
            int xBase=random.nextInt(2048)-1024,zBase=random.nextInt(2048)-1024;
            for(int n=0;n<count;n++) {
                int x=xBase + (pass%3==0?n%16:random.nextInt(150)-75);
                int y=(pass%3==0 ? 70 : random.nextInt(500)-200);
                int z=zBase+(pass%3==0?n/500:random.nextInt(150)-75);
                int source=n;
                long key=ChunkSectionBatch.sectionKey(x,y,z);
                reference.computeIfAbsent(key,k->new ArrayList<>()).add(source);
                batch.add(x,y,z,n,source);
            }
            ArrayList<Integer> expected=new ArrayList<>();
            for(List<Integer> section:reference.values())expected.addAll(section);
            ArrayList<Integer> actual=new ArrayList<>();
            batch.drain((packed,value)->actual.add(value));
            assert expected.equals(actual):"Batch order changed on pass "+pass;
            assert batch.isEmpty();
        }
        System.out.println("ChunkSectionBatchHotPathTest passed");
    }
}
