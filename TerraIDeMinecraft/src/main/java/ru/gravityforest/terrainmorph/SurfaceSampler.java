package ru.gravityforest.terrainmorph;

import ru.gravityforest.terrainmorph.core.SectionVoxelVisitSet;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.registry.Registries;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.Heightmap;
import ru.gravityforest.terrainmorph.core.BrushPlane;
import ru.gravityforest.terrainmorph.core.BrushVolume;
import ru.gravityforest.terrainmorph.core.BrushLayerStencil;
import ru.gravityforest.terrainmorph.core.LayerMatrixCache;
import ru.gravityforest.terrainmorph.core.LayerCapturePlan;
import ru.gravityforest.terrainmorph.core.LayerSamplingPolicy;
import ru.gravityforest.terrainmorph.core.MaterialVoteHistogram;
import ru.gravityforest.terrainmorph.core.NatureBrush;
import ru.gravityforest.terrainmorph.core.RgbFilter;
import ru.gravityforest.terrainmorph.core.MaskRules;
import ru.gravityforest.terrainmorph.core.PaintMask;
import ru.gravityforest.terrainmorph.core.SurfaceSamplePolicy;
import ru.gravityforest.terrainmorph.core.SourceBlockMask;

import static ru.gravityforest.terrainmorph.MaterialCandidateSelector.isUnsafe;

final class SurfaceSampler {
    private SurfaceSampler() { }
    static boolean brushSolid(ServerWorld world, BlockPos pos, BlockState state) {
        boolean fullCube = state.isFullCube(world, pos);
        // Most painted blocks are solid cubes; skip the tag lookup for them.
        return SurfaceSamplePolicy.brushSurface(fullCube, !fullCube && state.isIn(BlockTags.LEAVES));
    }

    static boolean openBrushNeighbor(ServerWorld world, BlockPos pos, BlockState state) {
        boolean fullCube = state.isFullCube(world, pos);
        return SurfaceSamplePolicy.openNeighbor(fullCube, !fullCube && state.isIn(BlockTags.LEAVES),
                state.getFluidState().isEmpty());
    }

    static boolean safeBrushAnchor(ServerWorld world, BlockPos pos, BlockState state) {
        return !isUnsafe(state.getBlock()) && !state.hasBlockEntity()
                && state.getFluidState().isEmpty() && brushSolid(world,pos,state);
    }

    static boolean editable(ServerWorld world, BlockPos pos, BlockState state, TerrainBrushSettings s) {
        if (!ru.gravityforest.terrainmorph.core.HeightRangeMask.allows(
                s.heightMaskEnabled, s.natureMinY, s.natureMaxY, pos.getY())) return false;
        return editableAnchor(world, pos, state, s);
    }

    /** The memo is owned by one paint job and caches only state-level checks.
     * Position-dependent collision and height predicates always run again. */
    static boolean editable(ServerWorld world, BlockPos pos, BlockState state,
                            TerrainBrushSettings settings, SourceEligibilityMemo memo) {
        if (!ru.gravityforest.terrainmorph.core.HeightRangeMask.allows(
                settings.heightMaskEnabled,settings.natureMinY,settings.natureMaxY,pos.getY())) return false;
        return memo.allows(state,settings) && brushSolid(world,pos,state);
    }

    // The clicked anchor is only a safe geometric starting point. Its material
    // must not reject an entire brush stroke: source restrictions apply per voxel.
    // A stroke may begin outside the Y-mask if part of its volume intersects it.
    static boolean editableAnchor(ServerWorld world, BlockPos pos, BlockState state, TerrainBrushSettings s) {
        if (!safeBrushAnchor(world, pos, state)) return false;
        String blockId = BlockIdCache.id(state.getBlock());
        return ru.gravityforest.terrainmorph.core.SourceBlockMask.allowsWithSource(
                s.sourceMask, s.sourceBlocks, blockId, s.source,
                ColorCatalog.isNatural(state.getBlock()));
    }

    static TerrainSnapshot capture(ColorCatalog catalog,ServerWorld world, int centerX, int centerZ, int radius, TerrainBrushSettings s) {
        int side = 2 * radius + 1;
        int[][] rgb = new int[side][side], heights = new int[side][side];
        BlockPos[][] positions = new BlockPos[side][side];
        BlockState[][] states = new BlockState[side][side];
        for (int row = 0; row < side; row++) for (int col = 0; col < side; col++) {
            int x = centerX + col - radius, z = centerZ + row - radius;
            rgb[row][col] = -1;
            if (!world.isChunkLoaded(x >> 4, z >> 4)) continue;
            int y = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
            if (y < world.getBottomY() || y > world.getTopYInclusive()) continue;
            BlockPos pos = new BlockPos(x, y, z);
            BlockState state = world.getBlockState(pos);
            positions[row][col] = pos;
            states[row][col] = state;
            heights[row][col] = y;
            if (editable(world, pos, state, s)) rgb[row][col] = catalog.color(state.getBlock(),Direction.UP);
        }
        return new TerrainSnapshot(new RgbFilter.Grid(rgb, heights), positions, states, radius, Direction.UP);
    }

    static TerrainSnapshot capturePlane(ColorCatalog catalog,ServerWorld world, BlockPos anchor, Direction face, int radius, TerrainBrushSettings s) {
        int side = radius * 2 + 1;
        int[][] rgb = new int[side][side];
        int[][] depths = new int[side][side];
        BlockPos[][] positions = new BlockPos[side][side];
        BlockState[][] states = new BlockState[side][side];
        for (int row = 0; row < side; row++) for (int col = 0; col < side; col++) {
            int du = col - radius;
            int dv = row - radius;
            char axis = face.getAxis().name().charAt(0);
            BrushPlane.V3 mapped = BrushPlane.at(new BrushPlane.V3(anchor.getX(), anchor.getY(), anchor.getZ()), axis, du, dv);
            BlockPos base = new BlockPos(mapped.x(), mapped.y(), mapped.z());
            rgb[row][col] = -1;
            
            
            for (int j = 0; j <= BrushVolume.nearOffset(s.maxSlope); j++) {
                int[] offsets = j == 0 ? new int[] { 0 } : new int[] { j, -j };
                boolean found = false;
                for (int depth : offsets) {
                    if (depth < BrushVolume.farOffset(s.maxSlope, s.depth)) continue;
                    BlockPos pos = base.offset(face, depth);
                    if (pos.getY() < world.getBottomY() || pos.getY() > world.getTopYInclusive()
                            || !world.isChunkLoaded(pos.getX() >> 4, pos.getZ() >> 4)) continue;
                    BlockPos ahead = pos.offset(face);
                    if (ahead.getY() < world.getBottomY() || ahead.getY() > world.getTopYInclusive()
                            || !world.isChunkLoaded(ahead.getX() >> 4, ahead.getZ() >> 4)) continue;
                    BlockState state = world.getBlockState(pos);
                    BlockState front = world.getBlockState(ahead);
                    if (!editable(world, pos, state, s)
                            || !openBrushNeighbor(world,ahead,front)) continue;
                    positions[row][col] = pos;
                    states[row][col] = state;
                    depths[row][col] = depth;
                    rgb[row][col] = catalog.color(state.getBlock(),face);
                    found = true;
                    break;
                }
                if (found) break;
            }
        }
        return new TerrainSnapshot(new RgbFilter.Grid(rgb, depths), positions, states, radius, face);
    }

    /**
     * One workspace per paint job. The snapshot is consumed synchronously before
     * the next capture; no layer outlives its mutable backing arrays.
     */
    static final class LayerWorkspace {
        final LoadedWorldChunkCache worldChunks = new LoadedWorldChunkCache();
        final LayerNeighborVisibilityCache layerNeighbors = new LayerNeighborVisibilityCache();
        // Enabled only for PaintJob, whose server-thread scheduler clears it
        // at the end of each processing pass. Legacy one-off snapshots still
        // release chunks at the end of each capture.
        boolean retainChunksForPass;
        void clearPass() {
            layerNeighbors.reset();
            worldChunks.clear();
        }
        long skippedCoveredLayers;
        // Sparse spatial sampling is useful after overlapping cursor stamps.
        // The first stamp is usually fresh, so avoid the planning overhead.
        boolean optimizeOverlapSamples;
        final LayerCapturePlan capturePlan = new LayerCapturePlan();
        final ru.gravityforest.terrainmorph.core.SingleBrushLayerPlan natureVisitPlan =
                new ru.gravityforest.terrainmorph.core.SingleBrushLayerPlan();
        // Batched non-gradient color tools never repaint a position already
        // recorded in their stroke. The RGB sample still has to be captured:
        // neighboring filters depend on its CURRENT color and height.
        java.util.function.LongPredicate alreadyPainted;
        final SourceEligibilityMemo eligibility = new SourceEligibilityMemo();
        final BlockPos.Mutable cursor = new BlockPos.Mutable();
        final BlockPos.Mutable neighborCursor = new BlockPos.Mutable();
        // Keep only the odd widths of a normal brush (radius 0..16). A
        // one-off oversized command must not grow the per-stroke cache.
        private final LayerBuffers[] byRadius = new LayerBuffers[17];

        LayerBuffers prepare(int side, boolean separateSamples) {
            int radius = side / 2;
            LayerBuffers buffers;
            if (radius >= byRadius.length || (side & 1) == 0) {
                buffers = new LayerBuffers(side);
            } else {
                buffers = byRadius[radius];
                if (buffers == null) byRadius[radius] = buffers = new LayerBuffers(side);
            }
            buffers.prepare(separateSamples);
            return buffers;
        }
    }

    // Each width owns its previous touched list. Never clear a matrix with
    // offsets from a differently sized intermediate slice.
    static final class LayerBuffers {
        final LayerMatrixCache matrices = new LayerMatrixCache();
        final BlockPos[][] positions;
        final BlockState[][] states;
        private final int side;
        private final int[] touched;
        private int touchedCount;
        // Only true destinations, in the same row-major order that the old
        // dense applySnapshot traversal used. Filter samples stay in matrices.
        private final int[] paintOffsets;
        private int paintCount;

        LayerBuffers(int side) {
            this.side = side;
            positions = new BlockPos[side][side];
            states = new BlockState[side][side];
            touched = new int[side * side];
            paintOffsets = new int[side * side];
        }

        void paintTarget(int row, int col) {
            paintOffsets[paintCount++] = row * side + col;
        }

        void touch(int row, int col) {
            // Each BrushLayerStencil voxel appears once within a layer.
            touched[touchedCount++] = row * side + col;
        }

        void prepare(boolean separateSamples) {
            matrices.prepareTouched(side, separateSamples, touched, touchedCount);
            for (int i = 0; i < touchedCount; i++) {
                int offset = touched[i];
                positions[offset / side][offset % side] = null;
                states[offset / side][offset % side] = null;
            }
            touchedCount = 0;
            paintCount = 0;
        }

        TerrainSnapshot snapshot(int halo, Direction face, boolean separateSamples) {
            RgbFilter.Grid grid = new RgbFilter.Grid(matrices.rgb(), matrices.heights());
            RgbFilter.Grid sampling = separateSamples
                    ? new RgbFilter.Grid(matrices.samples(), matrices.heights()) : grid;
            return new TerrainSnapshot(grid,positions,states,halo,face,sampling,
                    paintOffsets,paintCount,touchedCount,touched);
        }
    }

    static int volumeLayerExtent(TerrainBrushSettings settings, int normal) {
        return BrushVolume.layerExtent(settings.brushShape,settings.radius,settings.brushHeight,normal);
    }

    static TerrainSnapshot captureVolumeLayer(ColorCatalog catalog, ServerWorld world,
                                              BlockPos anchor, Direction face, int normal,
                                              int halo, TerrainBrushSettings settings) {
        return captureVolumeLayer(catalog,world,anchor,face,normal,halo,settings,null);
    }

    static TerrainSnapshot captureVolumeLayer(ColorCatalog catalog, ServerWorld world,
                                              BlockPos anchor, Direction face, int normal,
                                              int halo, TerrainBrushSettings settings,
                                              SectionVoxelVisitSet natureVisited) {
        BrushLayerStencil.Layer layer=BrushLayerStencil.cached(settings.brushShape,
                settings.radius,settings.brushHeight).layer(normal);
        return captureVolumeLayer(catalog,world,anchor,face,normal,layer,settings,natureVisited);
    }

    static TerrainSnapshot captureVolumeLayer(ColorCatalog catalog, ServerWorld world,
                                              BlockPos anchor, Direction face, int normal,
                                              BrushLayerStencil.Layer layer, TerrainBrushSettings settings,
                                              SectionVoxelVisitSet natureVisited) {
        return captureVolumeLayer(catalog, world, anchor, face, normal, layer, settings,
                natureVisited, new LayerWorkspace());
    }

    static TerrainSnapshot captureVolumeLayer(ColorCatalog catalog, ServerWorld world,
                                              BlockPos anchor, Direction face, int normal,
                                              BrushLayerStencil.Layer layer, TerrainBrushSettings settings,
                                              SectionVoxelVisitSet natureVisited, LayerWorkspace workspace) {
        if(layer.halo()<0 || layer.packedUv().length==0)return null;
        // Only a scheduler-owned, uninterrupted sequence of empty captures
        // is read-only. A returned snapshot can immediately cause writes.
        int axisIndex = face.getAxis() == Direction.Axis.X ? 0 : face.getAxis() == Direction.Axis.Y ? 1 : 2;
        workspace.layerNeighbors.beginLayer(axisIndex, workspace.retainChunksForPass && settings.radius >= 6);
        try {
            TerrainSnapshot result = captureReadOnly(catalog,world,anchor,face,normal,layer,settings,natureVisited,workspace);
            if (result != null) workspace.layerNeighbors.reset();
            return result;
        } finally {
            if (!workspace.retainChunksForPass) workspace.clearPass();
        }
    }

    private static TerrainSnapshot captureReadOnly(ColorCatalog catalog, ServerWorld world,
            BlockPos anchor, Direction face, int normal, BrushLayerStencil.Layer layer,
            TerrainBrushSettings settings, SectionVoxelVisitSet natureVisited, LayerWorkspace workspace) {
        if(natureVisited!=null)return captureNatureVolumeLayer(
                catalog,world,anchor,face,normal,layer,settings,natureVisited,workspace);
        int halo=layer.halo();
        if(halo<0)return null;
        // If every voxel in the stencil has already been changed by an earlier
        // portion of this non-gradient stroke, no destination exists. Skip the
        // full chunk scan, all six-neighbor exposure tests and RGB filtering.
        // Partially covered layers preserve the neighborhood of every new
        // destination; samples outside all dependency halos can be omitted.
        int minY=world.getBottomY(),maxY=world.getTopYInclusive();
        int eligibleMinY = settings.heightMaskEnabled ? Math.max(minY,settings.natureMinY) : minY;
        int eligibleMaxY = settings.heightMaskEnabled ? Math.min(maxY,settings.natureMaxY) : maxY;
        // A horizontal X/Z-facing slice spans anchorY +/- halo; a Y-facing
        // slice has a single Y. Reject layers wholly outside the allowed
        // range before planning, allocating matrices or reading a chunk.
        int layerCenterY = anchor.getY() + (face.getAxis() == Direction.Axis.Y
                ? normal * face.getOffsetY() : 0);
        int layerVerticalSpan = face.getAxis() == Direction.Axis.Y ? 0 : halo;
        if (layerCenterY + layerVerticalSpan < eligibleMinY
                || layerCenterY - layerVerticalSpan > eligibleMaxY) return null;
        int influence = workspace.alreadyPainted == null ? -1
                : LayerSamplingPolicy.influenceRadius(settings.studioTool,settings.operation,settings.kernel);
        boolean retainCenter = LayerSamplingPolicy.needsCenter(settings.studioTool,settings.anchor);
        int planning = LayerCapturePlan.DENSE;
        int[] uvToCapture = layer.packedUv();
        int uvCount = uvToCapture.length;
        if (workspace.alreadyPainted != null) {
            int faceAxis = switch (face.getAxis()) {
                case X -> 0;
                case Y -> 1;
                case Z -> 2;
            };
            int sign = face.getOffsetX()+face.getOffsetY()+face.getOffsetZ();
            if (workspace.optimizeOverlapSamples && influence >= 0) {
                planning = workspace.capturePlan.prepare(layer,
                        anchor.getX(),anchor.getY(),anchor.getZ(),normal,faceAxis,sign,
                        eligibleMinY,eligibleMaxY,influence,retainCenter,
                        (x,y,z)->workspace.alreadyPainted.test(BlockPos.asLong(x,y,z)));
                if (planning == LayerCapturePlan.SKIP) {
                    workspace.skippedCoveredLayers++;
                    return null;
                }
                if (planning == LayerCapturePlan.SPARSE) {
                    uvToCapture = workspace.capturePlan.compactUv();
                    uvCount = workspace.capturePlan.compactLength();
                }
            } else if (ru.gravityforest.terrainmorph.core.LayerPaintCoverage.fullyCovered(
                    layer.packedUv(),anchor.getX(),anchor.getY(),anchor.getZ(),normal,
                    faceAxis,sign,eligibleMinY,eligibleMaxY,
                    (x,y,z)->workspace.alreadyPainted.test(BlockPos.asLong(x,y,z)))) {
                workspace.skippedCoveredLayers++;
                return null;
            }
        }
        int side=2*halo+1;
        // Air and buried slices with no usable samples need no matrices.
        LayerBuffers buffers=null;
        boolean checkBeforeRead = planning == LayerCapturePlan.DENSE
                && influence == 0 && workspace.optimizeOverlapSamples;
        Direction.Axis axis=face.getAxis();
        int faceStep=face.getOffsetX()+face.getOffsetY()+face.getOffsetZ();
        int ax=anchor.getX(),ay=anchor.getY(),az=anchor.getZ();
        BlockPos.Mutable cursor=workspace.cursor;
        BlockPos.Mutable neighborCursor=workspace.neighborCursor;
        boolean hasPaintTarget=false;
        // When a source filter is active, the cheap per-state memo can reject
        // blocks before the expensive six-neighbor surface visibility probe.
        // With the default unrestricted mask, preserve the cheaper fast path.
        boolean restrictedSources = SourceBlockMask.isSelective(
                settings.sourceMask,settings.sourceBlocks,settings.source);
        for(int uvIndex=0;uvIndex<uvCount;uvIndex++) {
            int packed=uvToCapture[uvIndex];
            int u=BrushLayerStencil.u(packed),v=BrushLayerStencil.v(packed);
            int row=v+halo,col=u+halo;
            int x=ax,y=ay,z=az;
            switch(axis) {
                case X -> {x+=normal*faceStep;y+=v;z+=u;}
                case Y -> {x+=u;y+=normal*faceStep;z+=v;}
                case Z -> {x+=u;y+=v;z+=normal*faceStep;}
            }
            if(y<eligibleMinY || y>eligibleMaxY)continue;
            // Neighborhood filters only need a halo around new destinations.
            // Pointwise tools need no old samples at all, except a possible
            // central harmony/tone anchor. The world itself is never cached.
            boolean painted = checkBeforeRead && workspace.alreadyPainted.test(BlockPos.asLong(x,y,z));
            if (painted && (!retainCenter || u != 0 || v != 0)) continue;
            cursor.set(x,y,z);
            BlockState state=workspace.layerNeighbors.readCenter(world,cursor,workspace.worldChunks);
            if(state==null)continue;
            // Most voxels in a large brush are buried. Avoid registry lookups
            // and mask evaluation until the surface test has passed.
            if(state.isAir())continue;
            if (restrictedSources && !workspace.eligibility.allows(state,settings)) continue;
            // A block is a surface block if any of its six neighbors is open.
            // Buried blocks may contribute to a neighborhood filter only when
            // explicitly enabled. They are NEVER paint destinations here.
            boolean exposed=SurfaceExposure.isExposed(world,x,y,z,minY,maxY,neighborCursor,face,
                    workspace.worldChunks,workspace.layerNeighbors);
            if (!SurfaceSamplePolicy.includeSample(exposed,settings.internalBlocksInfluence))continue;
            if(!editable(world,cursor,state,settings,workspace.eligibility))continue;
            if(buffers==null) buffers=workspace.prepare(side,settings.internalBlocksInfluence);
            if (SurfaceSamplePolicy.canPaint(exposed)) {
                if (!checkBeforeRead && workspace.alreadyPainted != null) {
                    painted = planning == LayerCapturePlan.SPARSE
                            ? !workspace.capturePlan.isFresh(u,v,halo)
                            : workspace.alreadyPainted.test(BlockPos.asLong(x,y,z));
                }
                if (!painted) {
                    buffers.positions[row][col]=new BlockPos(x,y,z);
                    buffers.paintTarget(row,col);
                    hasPaintTarget=true;
                }
            }
            buffers.touch(row,col);
            buffers.states[row][col]=state;
            int surfaceColor=catalog.color(state.getBlock(),face);
            buffers.matrices.rgb()[row][col]=surfaceColor;
            int samplingColor=surfaceColor;
            if(exposed && settings.internalBlocksInfluence) {
                // The block directly behind the painted surface contributes to
                // the sample, but is never itself a paint destination.
                int bx=x-face.getOffsetX(),by=y-face.getOffsetY(),bz=z-face.getOffsetZ();
                if(by>=minY && by<=maxY) {
                    neighborCursor.set(bx,by,bz);
                    BlockState under=workspace.worldChunks.read(world,neighborCursor);
                    if(under!=null && editable(world,neighborCursor,under,settings,workspace.eligibility)
                            && under.isFullCube(world,neighborCursor))
                        samplingColor=SurfaceSamplePolicy.blendColor(surfaceColor,
                                catalog.color(under.getBlock(),face));
                }
            }
            if(settings.internalBlocksInfluence) buffers.matrices.samples()[row][col]=samplingColor;
        }
        // Do not run a potentially expensive neighborhood filter for an empty layer.
        return hasPaintTarget ? buffers.snapshot(halo,face,settings.internalBlocksInfluence) : null;
    }

    /** Nature tools need only real, exposed, natural surfaces, not a full
     *  array of air/solid interior samples for every overlapping volume layer.
     *  Allocate the output grid only when a paintable surface is found.
     */
    private static TerrainSnapshot captureNatureVolumeLayer(ColorCatalog catalog,ServerWorld world,
            BlockPos anchor,Direction face,int normal,BrushLayerStencil.Layer layer,
            TerrainBrushSettings settings,SectionVoxelVisitSet visited,LayerWorkspace workspace) {
        int halo=layer.halo();
        if(halo<0)return null;
        int side=2*halo+1;
        LayerBuffers buffers=null;
        int ax=anchor.getX(),ay=anchor.getY(),az=anchor.getZ();
        int minY=world.getBottomY(),maxY=world.getTopYInclusive();
        Direction.Axis axis=face.getAxis();
        int faceStep=face.getOffsetX()+face.getOffsetY()+face.getOffsetZ();
        int eligibleMinY = settings.heightMaskEnabled ? Math.max(minY,settings.natureMinY) : minY;
        int eligibleMaxY = settings.heightMaskEnabled ? Math.min(maxY,settings.natureMaxY) : maxY;
        int centerY = ay + (axis == Direction.Axis.Y ? normal * faceStep : 0);
        int verticalSpan = axis == Direction.Axis.Y ? 0 : halo;
        if (centerY + verticalSpan < eligibleMinY || centerY - verticalSpan > eligibleMaxY)
            return null;
        BlockPos.Mutable cursor=workspace.cursor;
        BlockPos.Mutable neighborCursor=workspace.neighborCursor;
        int faceAxis = axis == Direction.Axis.X ? 0 : axis == Direction.Axis.Y ? 1 : 2;
        int planned = workspace.natureVisitPlan.prepare(layer,visited,ax,ay,az,normal,
                faceAxis,faceStep,eligibleMinY,eligibleMaxY,1_600_000);
        boolean sparse = planned >= 0;
        int[] uv = sparse ? workspace.natureVisitPlan.offsets() : layer.packedUv();
        int count = sparse ? planned : uv.length;
        for(int i=0;i<count;i++) {
            int packed=uv[i];
            int u=BrushLayerStencil.u(packed),v=BrushLayerStencil.v(packed);
            int row=v+halo,col=u+halo;
            int x=ax,y=ay,z=az;
            switch(axis) {
                case X -> {x+=normal*faceStep;y+=v;z+=u;}
                case Y -> {x+=u;y+=normal*faceStep;z+=v;}
                case Z -> {x+=u;y+=v;z+=normal*faceStep;}
            }
            if(y<eligibleMinY || y>eligibleMaxY)continue;
            // Overlapping stamps frequently revisit the same voxel: skip before
            // reading chunk state. A position is marked only after chunk checks.
            if(!sparse && visited.contains(x,y,z))continue;
            cursor.set(x,y,z);
            BlockState state=workspace.layerNeighbors.readCenter(world,cursor,workspace.worldChunks);
            if(state==null)continue;
            if(visited.size()<1_600_000)visited.add(x,y,z);
            if(!ColorCatalog.isNatural(state.getBlock()))continue;
            boolean exposed=SurfaceExposure.isExposed(world,x,y,z,minY,maxY,neighborCursor,face,
                    workspace.worldChunks,workspace.layerNeighbors);
            if(!exposed || !editable(world,cursor,state,settings,workspace.eligibility))continue;
            if(buffers==null) buffers=workspace.prepare(side,false);
            buffers.touch(row,col);
            buffers.positions[row][col]=new BlockPos(x,y,z);
            buffers.paintTarget(row,col);
            buffers.states[row][col]=state;
            buffers.matrices.rgb()[row][col]=catalog.color(state.getBlock(),face);
        }
        return buffers==null ? null : buffers.snapshot(halo,face,false);
    }

    private static final ThreadLocal<MaterialVoteHistogram<Block>> MEDIAN_FREQUENCIES =
            ThreadLocal.withInitial(MaterialVoteHistogram::new);

    static Block materialMedian(TerrainSnapshot snap, int row, int col, int radius, int maxSlope, boolean square) {
        MaterialVoteHistogram<Block> frequencies = MEDIAN_FREQUENCIES.get();
        frequencies.clear();
        int baseHeight = snap.grid().heights()[row][col];
        for (int dy=-radius; dy<=radius; dy++) for (int dx=-radius; dx<=radius; dx++) {
            if (!square && dx*dx+dy*dy>radius*radius) continue;
            int r=row+dy, c=col+dx;
            if (r<0 || c<0 || r>=snap.grid().height() || c>=snap.grid().width()
                    || snap.states()[r][c] == null || Math.abs(snap.grid().heights()[r][c]-baseHeight)>maxSlope) continue;
            frequencies.add(snap.states()[r][c].getBlock());
        }
        return frequencies.winner(snap.states()[row][col].getBlock());
    }
}
