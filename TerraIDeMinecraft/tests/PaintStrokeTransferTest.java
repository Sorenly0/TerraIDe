import ru.gravityforest.terrainmorph.core.PaintStrokeTransfer;

public final class PaintStrokeTransferTest {
    public static void main(String[] args) {
        check(PaintStrokeTransfer.MAX_STAMPS==32_768);
        check(PaintStrokeTransfer.CHUNK_SIZE==512);
        for(int n : new int[] {0,1,127,128,129,511,512,513,4096,4097,8192,32767,32768}) {
            int next=0;
            int packets=0;
            int ticks=0;
            while(next<n) {
                int burst=0;
                while(next<n && burst<PaintStrokeTransfer.MAX_PACKETS_PER_FLUSH) {
                    int end=PaintStrokeTransfer.chunkEnd(next,n);
                    check(end>next && end-next<=PaintStrokeTransfer.CHUNK_SIZE);
                    next=end;
                    packets++;
                    burst++;
                }
                ticks++;
            }
            check(next==n);
            check(packets==PaintStrokeTransfer.packetsFor(n));
            check(ticks==(packets+PaintStrokeTransfer.MAX_PACKETS_PER_FLUSH-1)
                    /PaintStrokeTransfer.MAX_PACKETS_PER_FLUSH);
        }
        check(PaintStrokeTransfer.packetsFor(32_768)==64);
        boolean invalid=false;
        try { PaintStrokeTransfer.packetsFor(32_769); } catch(IllegalArgumentException ex) {invalid=true;}
        check(invalid);
        System.out.println("PaintStrokeTransferTest passed");
    }
    private static void check(boolean value) { if(!value)throw new AssertionError(); }
}
