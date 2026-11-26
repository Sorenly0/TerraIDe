import ru.gravityforest.terrainmorph.core.StringGridWorkspace;

public class StringGridWorkspaceTest {
    public static void main(String[] args) {
        StringGridWorkspace reuse = new StringGridWorkspace();
        String[][] first = reuse.prepare(33,33);
        first[0][0] = "minecraft:stone";
        first[32][32] = "minecraft:grass_block";
        String[][] second = reuse.prepare(33,33);
        if (second != first) throw new AssertionError("same dimensions should reuse backing array");
        for (String[] row : second) for (String value : row)
            if (value != null) throw new AssertionError("stale material ID after reuse");
        // Tonal neighborhood and local candidate filtering hold two separate
        // matrices simultaneously. Refreshing one must not clobber the other.
        StringGridWorkspace tonal = new StringGridWorkspace();
        second[2][3] = "minecraft:stone";
        String[][] families = tonal.prepare(33,33);
        families[2][3] = "natural_stone";
        if (families == second || !"minecraft:stone".equals(second[2][3]))
            throw new AssertionError("family matrix overwrote material IDs");
        tonal.prepare(33,33);
        if (!"minecraft:stone".equals(second[2][3]))
            throw new AssertionError("refreshing families overwrote smoothing IDs");
        String[][] resized = reuse.prepare(9,7);
        if (resized.length != 9 || resized[0].length != 7 || resized == second)
            throw new AssertionError("resize should create appropriately sized empty grid");
        if (reuse.prepare(9,7) != resized)
            throw new AssertionError("resized matrix should be reusable");
        try { reuse.prepare(0,7); throw new AssertionError("zero height accepted"); }
        catch (IllegalArgumentException expected) { }
        try { reuse.prepare(7,-1); throw new AssertionError("negative width accepted"); }
        catch (IllegalArgumentException expected) { }
        System.out.println("StringGridWorkspaceTest: OK");
    }
}
