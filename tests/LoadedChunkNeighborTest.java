import ru.gravityforest.terrainmorph.core.LoadedChunkNeighbor;

public final class LoadedChunkNeighborTest {
    public static void main(String[] args) {
        for (int x = -65; x <= 65; x++) for (int z = -65; z <= 65; z++) {
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                boolean expected = (x >> 4) != ((x + dx) >> 4)
                        || (z >> 4) != ((z + dz) >> 4);
                if (LoadedChunkNeighbor.needsChunkCheck(x,z,x+dx,z+dz) != expected)
                    throw new AssertionError("Neighbor chunk mismatch");
            }
        }
        System.out.println("LoadedChunkNeighborTest OK");
    }
}
