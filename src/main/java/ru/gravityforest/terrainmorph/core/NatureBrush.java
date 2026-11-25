package ru.gravityforest.terrainmorph.core;

import java.util.List;


public final class NatureBrush {
    private NatureBrush() { }

    public static boolean isNatureTool(String tool) {
        return switch (tool) {
            case "nature_cliff", "nature_forest", "nature_moss", "nature_shore", "nature_talus",
                    "nature_strata", "nature_transition", "nature_weather", "nature_grass" -> true;
            default -> false;
        };
    }

    public record Surface(double slopeDegrees, double concavity, double waterProximity,
                          int x, int y, int z) { }
    public record Choice(String role, int paletteIndex, boolean active) { }

    

    public record Context(double openness, double canopy, double nearbyStone,
                          double nearbySoil, double nearbyGrass, TerrainFeatureMap.Features terrain) {
        public Context(double openness,double canopy,double nearbyStone,double nearbySoil,double nearbyGrass) {
            this(openness,canopy,nearbyStone,nearbySoil,nearbyGrass,TerrainFeatureMap.Features.unknown());
        }
        public Context {
            if(terrain==null)terrain=TerrainFeatureMap.Features.unknown();
            openness = Math.clamp(openness, 0.0, 1.0);
            canopy = Math.clamp(canopy, 0.0, 1.0);
            nearbyStone = Math.clamp(nearbyStone, 0.0, 1.0);
            nearbySoil = Math.clamp(nearbySoil, 0.0, 1.0);
            nearbyGrass = Math.clamp(nearbyGrass, 0.0, 1.0);
        }
        public static Context neutral() { return new Context(0.55, 0.25, 0.2, 0.6, 0.2); }
    }

    
    public record Options(int cliffAngle, int moisture, int patchSize, int detail, int strength,
                          int minY, int maxY, int seed, int feather, int strataThickness, int strataTilt,
                          String grassMode) {
        public Options(int cliffAngle,int moisture,int patchSize,int detail,int strength,
                       int minY,int maxY,int seed,int feather,int strataThickness,int strataTilt) {
            this(cliffAngle,moisture,patchSize,detail,strength,minY,maxY,seed,feather,strataThickness,strataTilt,"natural");
        }
        public Options {
            cliffAngle = Math.clamp(cliffAngle, 0, 90);
            moisture = Math.clamp(moisture, 0, 100);
            patchSize = Math.clamp(patchSize, 3, 32);
            detail = Math.clamp(detail, 0, 100);
            strength = Math.clamp(strength, 0, 100);
            seed = Math.clamp(seed, 0, 9999);
            feather = Math.clamp(feather, 0, 30);
            strataThickness = Math.clamp(strataThickness, 2, 24);
            strataTilt = Math.clamp(strataTilt, -8, 8);
            if (!"mostly".equals(grassMode)) grassMode = "natural";
        }
    }

    public static boolean allowsHeight(int y, Options settings) {
        return settings.minY() <= y && y <= settings.maxY();
    }

    
    public static double rockWeight(double slope, int cliffAngle, int feather) {
        if (feather <= 0) return slope >= cliffAngle ? 1.0 : 0.0;
        double a = Math.clamp((slope - cliffAngle + feather) / (2.0 * feather), 0.0, 1.0);
        return a * a * (3.0 - 2.0 * a);
    }

    
    public static int layerIndex(int x, int y, int z, int thickness, int tilt, int seed, int layers) {
        int safeThickness = Math.max(2, thickness);
        double warp = (valueNoise(x + seed * 7, z - seed * 11, 20, 603_109L) - 0.5) * safeThickness * 0.85;
        double plane = y + (x * tilt + z * (tilt / 2.0)) / 16.0 + warp;
        return Math.floorMod((int)Math.floor(plane / safeThickness), Math.max(1,layers));
    }

    
    public static double valueNoise(int x, int z, int scale, long seed) {
        double fx = x / (double) Math.max(1, scale);
        double fz = z / (double) Math.max(1, scale);
        int ix = (int) Math.floor(fx), iz = (int) Math.floor(fz);
        double ax = fade(fx - ix), az = fade(fz - iz);
        double a = mix(hash(ix, iz, seed), hash(ix + 1, iz, seed), ax);
        double b = mix(hash(ix, iz + 1, seed), hash(ix + 1, iz + 1, seed), ax);
        return mix(a, b, az);
    }

    private static double fade(double v) { return v * v * (3.0 - 2.0 * v); }
    private static double mix(double a, double b, double t) { return a + (b - a) * t; }
    private static double hash(int x, int z, long seed) {
        long h = seed ^ ((long) x * 0x9E3779B97F4A7C15L) ^ ((long) z * 0xC2B2AE3D27D4EB4FL);
        h ^= h >>> 30; h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 27; h *= 0x94D049BB133111EBL;
        h ^= h >>> 31;
        return (h >>> 11) * 0x1.0p-53;
    }

    
    public static double patches(int x, int z, int patchSize, int detail) {
        return patches(x, z, patchSize, detail, 0);
    }
    public static double patches(int x, int z, int patchSize, int detail, int seed) {
        x += seed * 151; z -= seed * 97;
        int large = Math.max(3, patchSize);
        double base = valueNoise(x, z, large, 739_399L);
        double medium = valueNoise(x, z, Math.max(2, large / 3), 774_101L);
        double fine = valueNoise(x, z, 2, 417_047L);
        double fineWeight = Math.clamp(detail / 100.0, 0.0, 1.0) * 0.24;
        return (base * 0.66 + medium * (0.34 - fineWeight) + fine * fineWeight);
    }

    
    public static double slope(int[][] height, int row, int col, boolean sideFace) {
        if (sideFace) return 90.0;
        int center = height[row][col];
        double dx = (sample(height, row, col + 1, center) - sample(height, row, col - 1, center)) / 2.0;
        double dz = (sample(height, row + 1, col, center) - sample(height, row - 1, col, center)) / 2.0;
        return Math.toDegrees(Math.atan(Math.hypot(dx, dz)));
    }

    
    public static double slope(int[][] heights, boolean[][] valid, int row, int col, boolean sideFace) {
        if (sideFace) return 90.0;
        int center = heights[row][col];
        double dx = (sample(heights,valid,row,col+1,center)-sample(heights,valid,row,col-1,center))/2.0;
        double dz = (sample(heights,valid,row+1,col,center)-sample(heights,valid,row-1,col,center))/2.0;
        return Math.toDegrees(Math.atan(Math.hypot(dx,dz)));
    }
    public static double concavity(int[][] heights, boolean[][] valid, int row, int col) {
        int center = heights[row][col];
        double diff=(sample(heights,valid,row-1,col,center)+sample(heights,valid,row+1,col,center)
                +sample(heights,valid,row,col-1,center)+sample(heights,valid,row,col+1,center))/4.0-center;
        return Math.clamp(diff/4.0,-1.0,1.0);
    }
    private static int sample(int[][] heights, boolean[][] valid, int row, int col, int fallback) {
        return row < 0 || col < 0 || row >= heights.length || col >= heights[row].length
                || !valid[row][col] ? fallback : heights[row][col];
    }

    
    public static double concavity(int[][] height, int row, int col) {
        int center = height[row][col];
        double difference = (sample(height,row-1,col,center) + sample(height,row+1,col,center)
                + sample(height,row,col-1,center) + sample(height,row,col+1,center)) / 4.0 - center;
        return Math.clamp(difference / 4.0, -1.0, 1.0);
    }

    private static int sample(int[][] heights, int row, int col, int fallback) {
        return row < 0 || col < 0 || row >= heights.length || col >= heights[row].length
                ? fallback : heights[row][col];
    }

    
    public static List<String> materials(String role) {
        return switch (role) {
            case "rock" -> List.of("minecraft:stone", "minecraft:andesite", "minecraft:tuff",
                    "minecraft:cobblestone", "minecraft:deepslate", "minecraft:calcite");
            case "soil" -> List.of("minecraft:podzol", "minecraft:coarse_dirt", "minecraft:rooted_dirt",
                    "minecraft:dirt");
            
            case "grassland", "grass_cover", "grass_dense" -> List.of("minecraft:grass_block", "minecraft:dirt", "minecraft:coarse_dirt", "minecraft:podzol");
            case "dry_soil" -> List.of("minecraft:coarse_dirt", "minecraft:dirt", "minecraft:rooted_dirt", "minecraft:podzol");
            case "damp_soil" -> List.of("minecraft:rooted_dirt", "minecraft:podzol", "minecraft:mud", "minecraft:dirt");
            case "rocky_soil" -> List.of("minecraft:coarse_dirt", "minecraft:stone", "minecraft:gravel", "minecraft:tuff");
            case "rock_shadow" -> List.of("minecraft:tuff", "minecraft:stone", "minecraft:andesite", "minecraft:deepslate");
            case "rock_highlight" -> List.of("minecraft:andesite", "minecraft:stone", "minecraft:calcite", "minecraft:tuff");
            case "moss" -> List.of("minecraft:moss_block", "minecraft:mossy_cobblestone",
                    "minecraft:rooted_dirt", "minecraft:podzol", "minecraft:tuff");
            
            
            
            case "moss_cliff" -> List.of("minecraft:mossy_cobblestone", "minecraft:moss_block",
                    "minecraft:stone", "minecraft:tuff");
            case "shore" -> List.of("minecraft:gravel", "minecraft:clay", "minecraft:mud",
                    "minecraft:stone", "minecraft:coarse_dirt", "minecraft:sand");
            case "talus" -> List.of("minecraft:gravel", "minecraft:tuff", "minecraft:cobblestone",
                    "minecraft:andesite", "minecraft:stone");
            case "strata" -> List.of("minecraft:stone", "minecraft:andesite", "minecraft:tuff",
                    "minecraft:deepslate", "minecraft:calcite", "minecraft:cobblestone");
            case "weather" -> List.of("minecraft:stone", "minecraft:tuff", "minecraft:andesite",
                    "minecraft:cobblestone", "minecraft:mossy_cobblestone");
            default -> List.of();
        };
    }

    
    public static Choice choose(String tool, Surface surface, int cliffAngle, int moisture,
                                int patchSize, int detail, int strength) {
        return choose(tool, surface, new Options(cliffAngle, moisture, patchSize, detail, strength,
                -64, 320, 0, 8, 7, 1));
    }

    public static Choice choose(String tool, Surface surface, Options options) {
        return choose(tool, surface, Context.neutral(), options);
    }

    

    public static Choice choose(String tool, Surface surface, Context context, Options options) {
        return choose(tool, surface, context, options, "taiga");
    }

    public static Choice choose(String tool, Surface surface, Context context, Options options,
                                String environment) {
        return choose(tool,surface,context,options,environment,null,null,"auto");
    }

    

    public static Choice choose(String tool, Surface surface, Context context, Options options,
                                String environment,String originalBlock,String nearbyRock) {
        return choose(tool,surface,context,options,environment,originalBlock,nearbyRock,"auto");
    }

    public static Choice choose(String tool, Surface surface, Context context, Options options,
                                String environment,String originalBlock,String nearbyRock,String geologyMode) {
        return choose(tool,surface,context,options,environment,originalBlock,nearbyRock,geologyMode,null);
    }

    /** Exact same nature decision as the standard overload, but reuse the
     * immutable geology palette throughout a frozen server-side stroke. */
    public static Choice choose(String tool, Surface surface, Context context, Options options,
                                String environment,String originalBlock,String nearbyRock,String geologyMode,
                                NaturePaletteMemo palettes) {
        if (!NatureEnvironment.valid(environment) || NatureEnvironment.AUTO.equals(environment))
            environment = "forest";
        if (!isNatureTool(tool) || !allowsHeight(surface.y(), options))
            return new Choice("", 0, false);
        int cliffAngle=options.cliffAngle(), moisture=options.moisture(), patchSize=options.patchSize();
        int detail=options.detail(), strength=options.strength(), seed=options.seed();
        
        double patch = patches(surface.x(),surface.z(),patchSize,detail,seed) * 0.46
                + patches(surface.x(),surface.y(),patchSize,detail,seed) * 0.27
                + patches(surface.z(),surface.y(),patchSize,detail,seed) * 0.27;
        double variation = (patch - 0.5) * 17.0;
        double steepness = surface.slopeDegrees();
        double concavity = surface.concavity();
        
        TerrainFeatureMap.Features terrain = context.terrain();
        boolean measured = terrain.confidence() > 0.5;
        double landscapeWetness = measured ? terrain.wetnessPotential() : 0.0;
        double wet = Math.clamp(0.19 + surface.waterProximity() * 0.58 + Math.max(0, concavity) * 0.26
                + context.canopy() * 0.13 + (1.0 - context.openness()) * 0.10 + landscapeWetness*0.28
                + (valueNoise(surface.x() + seed * 73, surface.z() - seed * 37, 18, 183_153L) - 0.5) * 0.13
                + NatureEnvironment.moistureBias(environment), 0.0, 1.0);
        double wetThreshold = 0.68 - Math.clamp(moisture / 100.0, 0.0, 1.0) * 0.52;
        String role;
        double density;
        switch (tool) {
            case "nature_cliff" -> {
                if (steepness + variation >= cliffAngle || context.nearbyStone() > 0.62) {
                    
                    role = (concavity > 0.28 || measured && terrain.tpiLocal() < -0.18)
                                && context.openness() < 0.68 ? "rock_shadow"
                            : (concavity < -0.24 || measured && terrain.position()==TerrainFeatureMap.Position.RIDGE)
                                && context.openness() > 0.76 && patch > 0.57
                                ? "rock_highlight" : "rock";
                } else {
                    role = groundRole(surface, context, wet, patch, moisture, cliffAngle, environment);
                }
                density = 0.96;
            }
            case "nature_forest" -> {
                
                
                role = groundRole(surface, context, wet, patch, moisture, cliffAngle, environment);
                density = 0.96;
            }
            case "nature_moss" -> {
                
                
                
                
                double mossPotential = wet + 0.16 * Math.max(0, concavity)
                        - 0.13 * Math.max(0, -concavity)
                        + (0.5 - patch) * -0.16;
                boolean exposedRock = steepness > 55 && context.nearbyStone() > 0.28
                        && (mossPotential < wetThreshold + 0.24 || patch < 0.43);
                role = NatureEnvironment.supportsMoss(environment) ? "moss" : "damp_soil";
                density = !NatureEnvironment.supportsMoss(environment)
                        ? Math.clamp((wet - wetThreshold) * 1.4,0,1)
                        : exposedRock ? Math.clamp(0.58 + (0.5-patch)*0.3,0.25,0.85)
                        : Math.clamp((mossPotential-wetThreshold+0.31+context.canopy()*0.11)*1.47,0,1);
            }
            case "nature_grass" -> {
                
                
                
                boolean suitable = steepness < 38 && (context.nearbyStone() < 0.89 || steepness < 18);
                role = suitable ? (options.grassMode().equals("mostly") ? "grass_dense" : "grass_cover") : "rock";
                density = suitable ? 0.96 : 0.0;
            }
            case "nature_shore" -> {
                role = "shore";
                density = Math.clamp((surface.waterProximity()-0.10) * 1.48, 0.0, 1.0);
            }
            case "nature_talus" -> {
                
                boolean parentRock=context.nearbyStone()>0.24;
                boolean foot=measured && (terrain.position()==TerrainFeatureMap.Position.FOOT_SLOPE
                        || terrain.position()==TerrainFeatureMap.Position.VALLEY);
                role = "talus";
                density = !parentRock || (steepness > 76 && !foot) ? 0.0 : foot ? 0.82
                        : measured && (terrain.position()==TerrainFeatureMap.Position.RIDGE
                                || terrain.position()==TerrainFeatureMap.Position.UPPER_SLOPE) ? 0.07
                        : Math.clamp(0.34 + (steepness - 25.0)/140.0,0.0,0.65);
            }
            case "nature_strata" -> {
                role = "strata";
                density = 0.98;
            }
            case "nature_transition" -> {
                double rock = rockWeight(steepness + variation * 0.5
                                + Math.clamp((context.nearbyStone() - context.nearbySoil()) * 9,-7,7),
                        cliffAngle, options.feather());
                double threshold = 0.5 * valueNoise(surface.x()+seed*37,surface.z()-seed*13,Math.max(3,patchSize),380_161L)
                        + 0.5 * valueNoise(surface.x()+seed*37,surface.y()-seed*13,Math.max(3,patchSize),380_191L);
                role = threshold < rock ? "rock" : groundRole(surface, context, wet, patch, moisture, cliffAngle, environment);
                density = 0.95;
            }
            case "nature_weather" -> {
                double old = 0.55 * wet + 0.45 * patch;
                role = NatureEnvironment.supportsMoss(environment) && old > 0.65
                        && (context.canopy() > 0.36 || context.openness() < 0.38)
                        && concavity > -0.14 ? "moss" : "weather";
                density = context.nearbyStone() < 0.18 ? 0.0 : 0.9;
            }
            default -> { return new Choice("", 0, false); }
        }
        
        
        
        if ("moss".equals(role) && steepness >= 52.0)
            role = "moss_cliff";
        double select = 0.46 * valueNoise(surface.x()+37+seed*29,surface.z()-19,Math.max(2,patchSize/3),531_097L)
                + 0.27 * valueNoise(surface.x()+13+seed*47,surface.y()-17,Math.max(2,patchSize/3),430_277L)
                + 0.27 * valueNoise(surface.z()+23+seed*53,surface.y()+31,Math.max(2,patchSize/3),935_071L);
        List<String> colors = originalBlock==null
                ? NatureEnvironment.materials(role,environment)
                : palettes == null
                    ? GeologyProfile.compatible(role,environment,originalBlock,nearbyRock,geologyMode)
                    : palettes.compatible(role,environment,originalBlock,nearbyRock,geologyMode);
        
        double materialValue=Math.clamp(0.60*select
                + 0.40*valueNoise(surface.x()+seed*19,surface.z()-seed*13,Math.max(3,patchSize/2),100_129L),
                0.0,0.999999);
        int materialIndex = NatureMaterialWeights.index(role,materialValue,colors.size());
        if (tool.equals("nature_strata")) {
            materialIndex = layerIndex(surface.x(),surface.y(),surface.z(),options.strataThickness(),
                    options.strataTilt(),seed,colors.size());
        }
        
        double coverage = 0.75 * patches(surface.x(),surface.z(), Math.max(4,patchSize/2),
                        Math.min(detail,35),seed+413)
                + 0.25 * hash(surface.x() + surface.y()*11, surface.z() - surface.y()*7, 4_713_773L+seed);
        return new Choice(role, materialIndex, coverage < density * Math.clamp(strength / 100.0,0.0,1.0));
    }

    

    public static String groundRole(Surface surface, Context context, double wet, double patch,
                                    int moisture, int cliffAngle) {
        return groundRole(surface,context,wet,patch,moisture,cliffAngle,"taiga");
    }
    public static String groundRole(Surface surface, Context context, double wet, double patch,
                                    int moisture, int cliffAngle, String environment) {
        double slope = surface.slopeDegrees();
        if (slope > cliffAngle + 8 && context.nearbyStone() > 0.33) return "rock";
        if (slope > 23 && context.nearbyStone() > 0.27) return "rocky_soil";
        if (slope < 18 && context.nearbyStone() > 0.46 && context.nearbySoil() < 0.19)
            return "rocky_soil";
        TerrainFeatureMap.Features terrain = context.terrain();
        if(terrain.confidence()>0.5) {
            
            if((terrain.position()==TerrainFeatureMap.Position.VALLEY
                    || terrain.position()==TerrainFeatureMap.Position.FOOT_SLOPE)
                    && wet>0.47 && terrain.wetnessPotential()>0.24)return "damp_soil";
            if(terrain.position()==TerrainFeatureMap.Position.RIDGE && slope>18
                    && context.nearbyStone()>0.2)return "rocky_soil";
        }
        if (surface.concavity() > 0.23 && wet > 0.40) return "damp_soil";
        if (NatureEnvironment.supportsMoss(environment) && wet > 0.57 - moisture * 0.0012 && patch > 0.68 &&
                (context.canopy() > 0.35 || context.openness() < 0.38)) return "moss";
        if (context.canopy() > 0.42 || context.openness() < 0.35) return "soil";
        
        if (environment.equals("desert") || environment.equals("badlands") || environment.equals("coast"))
            return slope > 19 ? "rocky_soil" : "dry_soil";
        if (environment.equals("plains") && slope < 20 && context.openness() > 0.55)
            return "grassland";
        if (context.openness() > 0.68 && context.nearbyGrass() > 0.25 && slope < 28)
            return "grassland";
        if (slope > 19 && context.openness() > 0.59) return "dry_soil";
        return "soil";
    }
}
