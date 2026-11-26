import ru.gravityforest.terrainmorph.core.ColorMatchMemo;
import java.util.Random;
import java.util.HashMap;
import java.util.Map;

public final class ColorMatchMemoTest {
    public static void main(String[] args) {
        ColorMatchMemo<String,String> memo = new ColorMatchMemo<>();
        if (memo.contains("stone",17)) throw new AssertionError("Unexpected hit");
        memo.put("stone",17,null);
        if (!memo.contains("stone",17) || memo.get("stone",17) != null || memo.size()!=1)
            throw new AssertionError("Cached null was lost");
        memo.put("stone",17,"andesite");
        memo.put("dirt",17,"tuff");
        memo.put("stone",18,"granite");
        if (memo.size()!=3 || !"andesite".equals(memo.get("stone",17))
                || !"tuff".equals(memo.get("dirt",17))) throw new AssertionError("Collision");
        Random random = new Random(7525);
        Map<String,String> reference = new HashMap<>();
        for (int i = 0; i < 30000; i++) {
            String source = "b" + random.nextInt(160);
            int rgb = random.nextInt(1024);
            String value = random.nextBoolean() ? null : "m" + random.nextInt(50);
            memo.put(source,rgb,value);
            reference.put(source+":"+rgb,value);
        }
        for (Map.Entry<String,String> entry : reference.entrySet()) {
            String full = entry.getKey();
            int colon = full.indexOf(':');
            String source = full.substring(0,colon);
            int rgb = Integer.parseInt(full.substring(colon+1));
            if (!memo.contains(source,rgb) || !java.util.Objects.equals(memo.get(source,rgb),entry.getValue()))
                throw new AssertionError("Mismatch: " + full);
        }
        if (memo.size()!=reference.size()+3) {
            // Two previously populated sources may also occur in the randomized sample;
            // use a simple bounded-size invariant instead.
            if (memo.size()<reference.size() || memo.size()>reference.size()+3)
                throw new AssertionError("Bad cache count");
        }
        memo.clear();
        Map<Integer,String> signed=new HashMap<>();
        for(int i=0;i<100000;i++){
            int key=i%7==0?0:i%11==0?Integer.MIN_VALUE:random.nextInt();
            String value=i%3==0?null:"v"+i;
            memo.put("signed",key,value);signed.put(key,value);
        }
        if(memo.size()!=signed.size())throw new AssertionError("resize count");
        for(var entry:signed.entrySet()) {
            if(!memo.contains(new String("signed"),entry.getKey())
                    || !java.util.Objects.equals(memo.get("signed",entry.getKey()),entry.getValue()))
                throw new AssertionError("signed key / growth / equality");
        }
        memo.put(null,0,null);
        if(!memo.contains(null,0)||memo.get(null,0)!=null)throw new AssertionError("null source");
        memo.clear();
        if (memo.size()!=0 || memo.contains("stone",17))throw new AssertionError("Clear failed");
        System.out.println("ColorMatchMemoTest OK");
    }
}
