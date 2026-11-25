package ru.gravityforest.terrainmorph.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Voxel union of all brush footprints along a stroke. Only exterior faces are
 * exposed for rendering, so overlapping footprints become a single hollow shell.
 * This is a visual selection volume, not a simulation of server material rules.
 */
public final class BrushSweptVolume {
    public record Voxel(int x, int y, int z) { }
    public record Face(Voxel voxel, int side) { }

    // Direction order: down, up, north, south, west, east.
    private static final int[] DX = {0, 0, 0, 0, -1, 1};
    private static final int[] DY = {-1, 1, 0, 0, 0, 0};
    private static final int[] DZ = {0, 0, -1, 1, 0, 0};
    private static final int[] OPPOSITE = {1, 0, 3, 2, 5, 4};
    private static final int ALL_FACES = 0b111111;
    public static final int MAX_VOXELS = 120_000;

    private final Map<Voxel, Integer> surfaceMasks = new HashMap<>();
    private List<Face> surface = List.of();
    private boolean dirty;

    public void clear() {
        surfaceMasks.clear();
        surface = List.of();
        dirty = false;
    }

    public int size() { return surfaceMasks.size(); }
    public boolean contains(Voxel voxel) { return surfaceMasks.containsKey(voxel); }

    /**
     * Adds a complete stamp or leaves the union unchanged when the capacity
     * would be exceeded. Axis and sign reproduce BrushPlane.at + offset(face,n).
     */
    public boolean addStamp(int x, int y, int z, char axis, int sign,
                            String shape, int radius, int secondaryRadius) {
        return addStamp(x, y, z, axis, sign, shape, radius, secondaryRadius,
                Integer.MIN_VALUE, Integer.MAX_VALUE);
    }

    public boolean addStamp(int x, int y, int z, char axis, int sign,
                            String shape, int radius, int secondaryRadius, int minY, int maxY) {
        if (!BrushFootprint.valid(shape) || radius < 1 || secondaryRadius < 1
                || sign != -1 && sign != 1 || axis != 'X' && axis != 'Y' && axis != 'Z') return false;
        int halfV = BrushVolume.halfV(shape, radius, secondaryRadius);
        List<Voxel> additions = new ArrayList<>();
        for (int n = -radius; n <= radius; n++) {
            for (int v = -halfV; v <= halfV; v++) {
                for (int u = -radius; u <= radius; u++) {
                    if (!BrushVolume.contains(shape, u, v, n, radius, secondaryRadius)) continue;
                    Voxel pos = switch (axis) {
                        case 'Y' -> new Voxel(x + u, y + n * sign, z + v);
                        case 'Z' -> new Voxel(x + u, y + v, z + n * sign);
                        default -> new Voxel(x + n * sign, y + v, z + u);
                    };
                    if (pos.y() < minY || pos.y() > maxY) continue;
                    if (!surfaceMasks.containsKey(pos)) additions.add(pos);
                    if (additions.size() + surfaceMasks.size() > MAX_VOXELS) return false;
                }
            }
        }
        for (Voxel pos : additions) addVoxel(pos);
        return true;
    }

    private void addVoxel(Voxel pos) {
        int mask = ALL_FACES;
        for (int side = 0; side < 6; side++) {
            Voxel neighbor = new Voxel(pos.x + DX[side], pos.y + DY[side], pos.z + DZ[side]);
            Integer previousMask = surfaceMasks.get(neighbor);
            if (previousMask == null) continue;
            mask &= ~(1 << side);
            surfaceMasks.put(neighbor, previousMask & ~(1 << OPPOSITE[side]));
        }
        surfaceMasks.put(pos, mask);
        dirty = true;
    }

    /** Cache is rebuilt only when a new stamp expands the union. */
    public List<Face> surface() {
        if (!dirty) return surface;
        ArrayList<Face> result = new ArrayList<>();
        for (Map.Entry<Voxel, Integer> entry : surfaceMasks.entrySet()) {
            int mask = entry.getValue();
            for (int side = 0; side < 6; side++)
                if ((mask & (1 << side)) != 0) result.add(new Face(entry.getKey(), side));
        }
        surface = List.copyOf(result);
        dirty = false;
        return surface;
    }
}
