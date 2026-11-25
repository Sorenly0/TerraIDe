import ru.gravityforest.terrainmorph.core.IdentityDecisionMemo;

public final class IdentityDecisionMemoTest {
    public static void main(String[] args) {
        IdentityDecisionMemo<Object> memo = new IdentityDecisionMemo<>();
        Object context1 = new Object(), context2 = new Object();
        Object state1 = new Object(), state2 = new Object();
        if (memo.get(context1,state1) != null) throw new AssertionError("cold miss");
        memo.put(state1,false);
        memo.put(state2,true);
        if (!Boolean.FALSE.equals(memo.get(context1,state1))) throw new AssertionError("cached false");
        if (!Boolean.TRUE.equals(memo.get(context1,state2))) throw new AssertionError("cached true");
        if (memo.get(context1,new Object()) != null) throw new AssertionError("identity required");
        if (memo.size() != 2) throw new AssertionError("size");
        if (memo.get(context2,state1) != null) throw new AssertionError("context invalidation");
        if (memo.size() != 0) throw new AssertionError("context reset");
        memo.put(state1,true);
        memo.clear();
        if (memo.get(context2,state1) != null) throw new AssertionError("explicit clear");
        System.out.println("IdentityDecisionMemoTest OK");
    }
}
