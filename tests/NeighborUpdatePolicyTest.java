import ru.gravityforest.terrainmorph.core.NeighborUpdatePolicy;

public class NeighborUpdatePolicyTest {
    public static void main(String[] args) {
        int normal = NeighborUpdatePolicy.flags(true);
        int protectedWrite = NeighborUpdatePolicy.flags(false);
        assert normal == 3 : "Normal editing must use vanilla neighbor/listener semantics";
        assert NeighborUpdatePolicy.sendsNeighborUpdates(normal);
        assert NeighborUpdatePolicy.runsNeighborShapeChecks(normal);
        assert !NeighborUpdatePolicy.sendsNeighborUpdates(protectedWrite);
        assert !NeighborUpdatePolicy.runsNeighborShapeChecks(protectedWrite)
                : "Without FORCE_STATE, plants can be destroyed by shape update even without notification";
        assert (protectedWrite & 2) != 0 : "Client must receive block changes";
        assert (protectedWrite & 32) != 0 : "Strict terrain edits must avoid item drops";
        assert (protectedWrite & 512) != 0 : "Strict terrain edits must avoid block-added side effects";
        System.out.println("NeighborUpdatePolicyTest OK");
    }
}
