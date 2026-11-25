package ru.gravityforest.terrainmorph;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.Heightmap;
import ru.gravityforest.terrainmorph.core.NatureBrush;
import ru.gravityforest.terrainmorph.core.NatureEnvironment;
import ru.gravityforest.terrainmorph.core.MaterialFamily;
import ru.gravityforest.terrainmorph.core.GeologyProfile;
import ru.gravityforest.terrainmorph.core.TerrainFeatureMap;

/** Server-owned environmental sampling; never accessed by compute workers. */
final class TerrainProbe implements ru.gravityforest.terrainmorph.core.NatureWallScan.Probe {
    private record Column(int height, String family, boolean grass, boolean leaves) { }
    record Observation(NatureBrush.Surface surface, NatureBrush.Context context,
                               String nearbyRockId) { }
    private final ServerWorld world;
    private NatureBrush.Options preparedNatureOptions;
    NatureBrush.Options options(TerrainBrushSettings s) {
        if (preparedNatureOptions == null)
            preparedNatureOptions = new NatureBrush.Options(s.natureCliffAngle,
                    s.natureMoisture, s.naturePatchSize, s.natureDetail, s.strength,
                    s.heightMaskEnabled ? s.natureMinY : world.getBottomY(),
                    s.heightMaskEnabled ? s.natureMaxY : world.getTopYInclusive(),
                    s.natureSeed, s.natureFeather,
                    s.natureStrataThickness, s.natureStrataTilt, s.natureGrassMode);
        return preparedNatureOptions;
    }
    // Borrowed only from this scheduler pass. The owner clears references
    // at tick boundaries, so this observer cannot pin unloaded chunks.
    private final LoadedWorldChunkCache chunks;
    // Reuse exact world reads during the observation phase only. All nature
    // observations are collected before the layer begins mutating blocks.
    // Reset on each observationGrid() call, not between adjacent pixels.
    private final ru.gravityforest.terrainmorph.core.LayerReadCache<BlockPos,BlockState> observationReads =
            new ru.gravityforest.terrainmorph.core.LayerReadCache<>(this::readDirect);
    private boolean observationPhase;
    private final BlockPos.Mutable biomeCursor = new BlockPos.Mutable();
    private final BlockPos.Mutable columnCursor = new BlockPos.Mutable();
    private final BlockPos.Mutable scanCursor = new BlockPos.Mutable();
    private final BlockPos.Mutable outsideCursor = new BlockPos.Mutable();
    private final BlockPos.Mutable waterCursor = new BlockPos.Mutable();
    private final ru.gravityforest.terrainmorph.core.BiomeEnvironmentCache<
            net.minecraft.registry.RegistryKey<net.minecraft.world.biome.Biome>> biomeEnvironments;
    private Observation[][] reusableObservations;
    private int[] previousObservationOffsets = new int[0];
    private int previousObservationCount;
    private boolean observationGridFullyDirty;
    Observation[][] observationGrid(int rows,int columns,int[] offsets,int count) {
        // Between layers the previous one may have changed the terrain.
        // Never carry a cached state into a second capture.
        observationReads.reset();
        observationPhase = true;
        if(reusableObservations==null || reusableObservations.length!=rows
                || reusableObservations[0].length!=columns) {
            reusableObservations=new Observation[rows][columns];
            previousObservationCount=0;
            observationGridFullyDirty=false;
        } else if(offsets==null || observationGridFullyDirty
                || previousObservationCount*2>=rows*columns) {
            for(Observation[] row:reusableObservations)java.util.Arrays.fill(row,null);
        } else {
            for(int i=0;i<previousObservationCount;i++) {
                int offset=previousObservationOffsets[i];
                reusableObservations[offset/columns][offset%columns]=null;
            }
        }
        if(offsets==null) {
            // Legacy dense captures may write anywhere in the grid.
            previousObservationCount=0;
            observationGridFullyDirty=true;
        } else {
            if(previousObservationOffsets.length<count)
                previousObservationOffsets=new int[Math.max(count,previousObservationOffsets.length*2+8)];
            System.arraycopy(offsets,0,previousObservationOffsets,0,count);
            previousObservationCount=count;
            observationGridFullyDirty=false;
        }
        return reusableObservations;
    }
    private final it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<Column> columns =
            new it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<>();
    private final it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap waterTiles =
            new it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap();
    private final it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<TerrainFeatureMap.Features> features =
            new it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<>();
    private final ru.gravityforest.terrainmorph.core.RockVoteCounter rockVotes =
            new ru.gravityforest.terrainmorph.core.RockVoteCounter();
    private final ru.gravityforest.terrainmorph.core.ChunkReadCache waterScanChunks =
            new ru.gravityforest.terrainmorph.core.ChunkReadCache();
    private final ru.gravityforest.terrainmorph.core.ChunkReadCache.Probe waterChunkLoader;
    TerrainProbe(ServerWorld world) { this(world,null); }
    TerrainProbe(ServerWorld world, LoadedWorldChunkCache chunks) {
        this.world=world;
        this.chunks=chunks;
        this.waterChunkLoader=world::isChunkLoaded;
        this.biomeEnvironments=new ru.gravityforest.terrainmorph.core.BiomeEnvironmentCache<>(
                (x,y,z) -> world.getBiome(biomeCursor.set(x,y,z)).getKey().orElse(null),
                key -> NatureEnvironment.fromBiome(key == null
                        ? "minecraft:plains" : key.getValue().toString()));
    }

    private BlockState readDirect(BlockPos pos) {
        return chunks==null ? world.getBlockState(pos) : chunks.read(world,pos);
    }

    private BlockState read(BlockPos pos) {
        return observationPhase
                ? observationReads.read(pos.asLong(),pos)
                : readDirect(pos);
    }

    String environment(BlockPos pos,String selected) {
        return biomeEnvironments.resolve(pos.getX(),pos.getY(),pos.getZ(),selected);
    }

    private Column column(int x,int z) {
        long key=ru.gravityforest.terrainmorph.core.NatureObservationKeys.column(x,z);
        Column cached=columns.get(key);
        if(cached!=null || columns.containsKey(key))return cached;
        Column result=null;
        if(world.isChunkLoaded(x>>4,z>>4)) {
            int y=world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES,x,z)-1;
            if(y>=world.getBottomY() && y<=world.getTopYInclusive()) {
                columnCursor.set(x,y,z);
                BlockState topState=read(columnCursor);
                if(topState==null) {
                    columns.put(key,null);
                    return null;
                }
                Block block=topState.getBlock();
                String id=BlockIdCache.id(block);
                int canopyY=world.getTopY(Heightmap.Type.WORLD_SURFACE,x,z)-1;
                boolean leaves=false;
                if(canopyY>=y+2 && canopyY<=world.getTopYInclusive()) {
                    columnCursor.set(x,canopyY,z);
                    BlockState canopy=read(columnCursor);
                    leaves=canopy!=null && BlockIdCache.id(canopy.getBlock()).endsWith("_leaves");
                }
                result=new Column(y,MaterialFamily.of(id),id.endsWith(":grass_block"),leaves);
            }
        }
        columns.put(key,result);
        return result;
    }

    private int localOr(int x,int z,int y,int fallback) {
        Integer result=localSurfaceHeight(x,z,y);
        return result==null?fallback:result;
    }

    private double water(BlockPos pos) {
        
        int tx=pos.getX() & ~3, ty=pos.getY() & ~3, tz=pos.getZ() & ~3;
        long key=BlockPos.asLong(tx,ty,tz);
        if(waterTiles.containsKey(key))return waterTiles.get(key);
        scanCursor.set(tx+2,pos.getY(),tz+2);
        double result=waterProximity(world,scanCursor,true,
                waterScanChunks,waterChunkLoader,chunks,waterCursor);
        waterTiles.put(key,result);
        return result;
    }

    Observation observe(BlockPos pos,Direction face) {
        boolean vertical=face.getAxis()!=Direction.Axis.Y;
        Column center=column(pos.getX(),pos.getZ());
        int y=pos.getY();
        double slope=90.0,concavity=vertical?wallConcavity(pos,face):0.0;
        boolean underOverhang=!vertical && center!=null && center.height-y>6;
        if(!vertical) {
            int x=pos.getX(), z=pos.getZ();
            int reference=underOverhang?y:center==null?y:center.height;
            int west=underOverhang?localOr(x-2,z,y,reference):height(x-2,z,reference);
            int east=underOverhang?localOr(x+2,z,y,reference):height(x+2,z,reference);
            int north=underOverhang?localOr(x,z-2,y,reference):height(x,z-2,reference);
            int south=underOverhang?localOr(x,z+2,y,reference):height(x,z+2,reference);
            slope=Math.toDegrees(Math.atan(Math.hypot((east-west)/4.0,(south-north)/4.0)));
            double average=(west+east+north+south)/4.0;
            concavity=Math.clamp((average-reference)/5.0,-1.0,1.0);
        }
        double stone=0,soil=0,grass=0,canopy=0,total=0;
        String parentRock="minecraft:stone";
        rockVotes.clear();
        
        for(int dv=-1;dv<=1;dv++)for(int du=-1;du<=1;du++) {
            
            
            int x=pos.getX()+(face.getAxis()==Direction.Axis.X ? 0 : du);
            int z=pos.getZ()+(face.getAxis()==Direction.Axis.Z ? 0 : dv);
            int sampleY=vertical ? y+(face.getAxis()==Direction.Axis.X ? du : dv) : y;
            Column c=column(x,z);
            if(c==null)continue;
            String family=c.family;
            boolean isGrass=c.grass;
            // A vertical sample previously fetched the SAME state twice for
            // rocky materials. Keep one observation per voxel, then reuse its ID.
            String sampledId=null;
            if(vertical) {
                scanCursor.set(x,sampleY,z);
                BlockState sampled=read(scanCursor);
                if(sampled==null)continue;
                sampledId=BlockIdCache.id(sampled.getBlock());
                family=MaterialFamily.of(sampledId);
                isGrass=sampledId.endsWith(":grass_block");
            }
            if(family.equals("natural_stone") || family.equals("sand")
                    || family.equals("terracotta")) {
                if(family.equals("natural_stone"))stone++;
                if (!vertical) scanCursor.set(x,c.height,z);
                BlockState nearby=vertical?null:read(scanCursor);
                String nearbyId=vertical ? sampledId
                        : nearby==null ? null : BlockIdCache.id(nearby.getBlock());
                if(nearbyId!=null && GeologyProfile.looksRock(nearbyId))rockVotes.accept(nearbyId);
            }
            if(family.equals("soil") || family.equals("mud") || family.equals("moss"))soil++;
            if(isGrass)grass++;
            if(c.leaves)canopy++;
            total++;
        }
        if(total<=0)total=1;
        parentRock=rockVotes.winnerOr(parentRock);
        
        int centerX=ru.gravityforest.terrainmorph.core.NatureObservationKeys.featureCenter(pos.getX());
        int centerZ=ru.gravityforest.terrainmorph.core.NatureObservationKeys.featureCenter(pos.getZ());
        long featureKey=ru.gravityforest.terrainmorph.core.NatureObservationKeys.column(centerX,centerZ);
        TerrainFeatureMap.Features terrain;
        if(underOverhang)terrain=TerrainFeatureMap.Features.unknown();
        else {
            terrain=features.get(featureKey);
            if(terrain==null) {
                terrain=TerrainFeatureMap.compute((px,pz)->{
                    Column sampled=column(px,pz);
                    return sampled==null?null:sampled.height;
                },centerX,centerZ);
                features.put(featureKey,terrain);
            }
        }
        
        outsideCursor.set(pos.getX(),pos.getY()+1,pos.getZ());
        double openness=world.isSkyVisible(outsideCursor) ? 1.0 : (vertical ? 0.32 : 0.18);
        NatureBrush.Context context=new NatureBrush.Context(openness,canopy/total,stone/total,
                soil/total,grass/total,terrain);
        NatureBrush.Surface surface=new NatureBrush.Surface(slope,concavity,water(pos),
                pos.getX(),pos.getY(),pos.getZ());
        return new Observation(surface,context,parentRock);
    }

    


    private Integer localSurfaceHeight(int x,int z,int referenceY) {
        if(!world.isChunkLoaded(x>>4,z>>4))return null;
        int upper=Math.min(world.getTopYInclusive()-1,referenceY+4);
        int lower=Math.max(world.getBottomY(),referenceY-6);
        for(int height=upper;height>=lower;height--) {
            scanCursor.set(x,height,z);
            BlockState state=read(scanCursor);
            if(state!=null && state.isFullCube(world,scanCursor)) {
                outsideCursor.set(x,height+1,z);
                BlockState aboveState=read(outsideCursor);
                if(aboveState!=null && !aboveState.isFullCube(world,outsideCursor)
                        && aboveState.getFluidState().isEmpty())return height;
            }
        }
        return null;
    }

    
    private double wallConcavity(BlockPos center,Direction face) {
        return ru.gravityforest.terrainmorph.core.NatureWallScan.concavity(
                center.getX(),center.getY(),center.getZ(),
                face.getOffsetX(),face.getOffsetY(),face.getOffsetZ(),
                world.getBottomY(),world.getTopYInclusive(),this);
    }

    // Called synchronously by the scanner on the server thread. No temporary
    // BlockPos is allocated; the loaded-chunk cache is shared with capture.
    @Override
    public boolean exposedWallPair(int x,int y,int z,int ox,int oy,int oz) {
        if(chunks==null && (!world.isChunkLoaded(x>>4,z>>4)
                || !world.isChunkLoaded(ox>>4,oz>>4)))return false;
        scanCursor.set(x,y,z);
        outsideCursor.set(ox,oy,oz);
        BlockState inside=read(scanCursor);
        BlockState outside=read(outsideCursor);
        return inside!=null && outside!=null
                && inside.isFullCube(world,scanCursor)
                && !outside.isFullCube(world,outsideCursor);
    }

    private int height(int x,int z,int fallback) {
        Column col=column(x,z);
        return col==null ? fallback : col.height;
    }
    private static double waterProximity(ServerWorld world, BlockPos surface, boolean fullScan,
            ru.gravityforest.terrainmorph.core.ChunkReadCache chunkChecks,
            ru.gravityforest.terrainmorph.core.ChunkReadCache.Probe chunkLoader,
            LoadedWorldChunkCache directChunks, BlockPos.Mutable fluidCursor) {
        if (!fullScan) return 0.0;
        // A water tile samples up to 49 columns, normally in 1–4 chunks.
        // Reset between tile scans to avoid using stale loaded status.
        chunkChecks.reset();
        double nearest = 0.0;
        int minY = world.getBottomY(), maxY = world.getTopYInclusive();
        for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) {
            int dist2 = dx * dx + dz * dz;
            if (dist2 > 16) continue;
            int x = surface.getX() + dx, z = surface.getZ() + dz;
            if (!chunkChecks.isLoaded(x,z,chunkLoader)) continue;
            for (int dy = -2; dy <= 1; dy++) {
                int y=surface.getY()+dy;
                if (y < minY || y > maxY) continue;
                fluidCursor.set(x,y,z);
                // Server-side nature jobs already have a loaded-chunk cache.
                // A block's fluid state is its BlockState#getFluidState; this
                // avoids a second World.getChunk lookup for every water probe.
                // One-off/preview probes retain the vanilla API fallback.
                boolean water;
                if (directChunks == null) {
                    water = world.getFluidState(fluidCursor).isIn(FluidTags.WATER);
                } else {
                    BlockState state = directChunks.read(world,fluidCursor);
                    water = state != null && state.getFluidState().isIn(FluidTags.WATER);
                }
                if (water) {
                    nearest = Math.max(nearest, 1.0 - Math.sqrt(dist2) / 5.0);
                    break;
                }
            }
        }
        return nearest;
    }
}
