package ru.gravityforest.terrainmorph.core;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Predicate;







public final class BlendScatter {
    private BlendScatter() { }

    



    public static String choose(String[][] ids, int[][] depths, int row, int col,
                                int radius, int maxSlope, int strength,
                                long worldX, long worldY, long worldZ,
                                Predicate<String> allowedTarget) {
        if (strength <= 0 || radius < 1 || ids.length == 0 || ids[row][col] == null)
            return null;
        String current = ids[row][col];
        int depth = depths[row][col];
        Map<String, Double> neighbors = new LinkedHashMap<>();
        double total = 0.0;
        double others = 0.0;
        int height = ids.length;
        int width = ids[row].length;
        int minY = Math.max(0, row - radius);
        int maxY = Math.min(height - 1, row + radius);
        for (int y = minY; y <= maxY; y++) {
            for (int x = Math.max(0, col - radius); x <= Math.min(width - 1, col + radius); x++) {
                String candidate = ids[y][x];
                int dx = x - col, dy = y - row, d2 = dx * dx + dy * dy;
                if (candidate == null || d2 > radius * radius ||
                        Math.abs(depths[y][x] - depth) > maxSlope) continue;
                if (!candidate.equals(current) && !allowedTarget.test(candidate)) continue;
                
                double weight = 1.0 / (1.0 + d2);
                total += weight;
                if (!candidate.equals(current)) {
                    neighbors.merge(candidate, weight, Double::sum);
                    others += weight;
                }
            }
        }
        if (others <= 0 || total <= 0) return null;
        
        
        double chance = Math.min(0.48, (others / total) * 0.84 * Math.min(100, strength) / 100.0);
        long seed = hash(worldX, worldY, worldZ);
        if (unit(seed) >= chance) return null;
        double target = unit(hash(seed, 12345L, 67890L)) * others;
        for (Map.Entry<String, Double> entry : neighbors.entrySet()) {
            target -= entry.getValue();
            if (target < 0) return entry.getKey();
        }
        return neighbors.keySet().iterator().next();
    }

    private static long hash(long a, long b, long c) {
        long v = a * 0x9E3779B97F4A7C15L ^
                b * 0xC2B2AE3D27D4EB4FL ^
                c * 0x165667B19E3779F9L;
        v ^= v >>> 30;
        v *= 0xBF58476D1CE4E5B9L;
        v ^= v >>> 27;
        v *= 0x94D049BB133111EBL;
        return v ^ (v >>> 31);
    }

    private static double unit(long bits) {
        return (bits >>> 11) * 0x1.0p-53;
    }
}
