import java.util.ArrayList;
import java.util.List;
import ru.gravityforest.terrainmorph.core.ChunkSectionBatch;

public final class ChunkSectionBatchTest {
    public static void main(String[] args) {
        ChunkSectionBatch<String> batches = new ChunkSectionBatch<>();
        long a=12L,b=13L,c=14L,d=15L;
        batches.add(-1,72,-1,a,"A");
        batches.add(16,72,-1,b,"B");
        batches.add(-16,76,-8,c,"C");
        batches.add(-1,72,-2,d,"D");
        assert batches.sections()==2 : batches.sections();
        assert batches.size()==4;
        List<String> seen = new ArrayList<>();
        batches.drain((pos, val)->seen.add(val));
        assert seen.equals(List.of("A","C","D","B")) : seen;
        assert batches.isEmpty() && batches.sections()==0;
        batches.add(0,-64,0,100L,"new");
        assert batches.size()==1 && batches.sections()==1;
        seen.clear();
        batches.drain((pos,val)->seen.add(val));
        assert seen.equals(List.of("new"));
        assert ChunkSectionBatch.sectionKey(-16,0,0) != ChunkSectionBatch.sectionKey(0,0,0);
        assert ChunkSectionBatch.sectionKey(0,-1,0) != ChunkSectionBatch.sectionKey(0,0,0);
        assert ChunkSectionBatch.sectionKey(0,15,0) == ChunkSectionBatch.sectionKey(0,0,0);
        assert ChunkSectionBatch.sectionKey(0,16,0) != ChunkSectionBatch.sectionKey(0,0,0);
        assert ChunkSectionBatch.sectionKey(-30_000_000,-64,30_000_000)
                != ChunkSectionBatch.sectionKey(-29_999_984,-64,30_000_000);
        // High-volume editing must preserve all positions, section order and reuse.
        for (int i=0; i<9_000; i++) {
            int x = (i % 120) - 60;
            int z = (i / 120) - 35;
            int y = 64 + ((i / 3600) * 16);
            batches.add(x,y,z,i,"v" + i);
        }
        assert batches.size()==9_000;
        final int[] number = {0};
        boolean[] seenPositions=new boolean[9_000];
        batches.drain((pos,value)->{
            int index=(int)pos;
            assert !seenPositions[index];
            seenPositions[index]=true;
            assert value.equals("v"+index);
            number[0]++;
        });
        assert number[0]==9_000 && batches.isEmpty();
        batches.add(0,0,0,1L,"fail");
        boolean caught = false;
        try { batches.drain((pos,val)->{throw new IllegalStateException("test");}); }
        catch (IllegalStateException ex) {caught=true;}
        assert caught && batches.isEmpty();
        System.out.println("ChunkSectionBatchTest OK");
    }
}
