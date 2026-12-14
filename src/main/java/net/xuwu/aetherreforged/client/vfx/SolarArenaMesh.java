package net.xuwu.aetherreforged.client.vfx;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import it.unimi.dsi.fastutil.ints.IntArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LightChunk;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.lighting.LightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.lighting.QuadLighter;
import net.xuwu.aetherreforged.worldgen.sanctum.SolarSanctumArenaLoader;
import net.xuwu.aetherreforged.worldgen.sanctum.SolarSanctumManager;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** CPU-side arena geometry built against a private, read-only block and light view. */
final class SolarArenaMesh {
    private static final Direction[] SIDES = Direction.values();
    private static final int LIGHT_RANGE = 15;
    private static final int BLOCKS_PER_BATCH = 2048;

    private SolarArenaMesh() {}

    static Prepared build(BlockRenderDispatcher renderer, DimensionType dimension, Biome biome,
                          SolarShaderBridge.Materials materials) {
        SolarSanctumArenaLoader.ArenaData data = SolarSanctumArenaLoader.load();
        LongSet surfaces = new LongOpenHashSet();
        ArenaView view = new ArenaView(data, dimension, biome);
        Prepared prepared = new Prepared(data, view);
        Map<RenderType, LayerBuilder> layers = new LinkedHashMap<>();
        Map<RenderType, LayerBuilder> headroomLayers = new LinkedHashMap<>();
        RandomSource random = RandomSource.create();
        PoseStack poses = new PoseStack();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int blocksInBatch = 0;
        ModelBlockRenderer.enableCaching();
        try {
            for (int run = 0; run < data.runLen.length; run++) {
                int y = data.runY[run];
                int z = data.runRelZ[run];
                BlockState state = data.palette[data.runPalIdx[run]];
                FluidState fluid = state.getFluidState();
                boolean modelBlock = state.getRenderShape() == RenderShape.MODEL;
                if (!modelBlock && fluid.isEmpty()) continue;
                boolean headroom = y >= SolarSanctumManager.SHAFT_PORTAL_Y;
                Map<RenderType, LayerBuilder> target = headroom ? headroomLayers : layers;
                int end = data.runRelX[run] + data.runLen[run];
                for (int x = data.runRelX[run]; x < end; x++) {
                    if (modelBlock && fluid.isEmpty() && view.isBuried(x, y, z)) continue;
                    pos.set(x, y, z);
                    if (!fluid.isEmpty()) {
                        LayerBuilder layer = layer(target, ItemBlockRenderTypes.getRenderLayer(fluid));
                        if (materials != null) materials.begin(layer.vertices, fluid.createLegacyBlock(), pos, true);
                        renderer.renderLiquid(pos, view, layer.terrain.at(pos, surfaces, true), state, fluid);
                        if (materials != null) materials.end(layer.vertices);
                    }
                    if (modelBlock) {
                        var model = renderer.getBlockModel(state);
                        var modelData = model.getModelData(view, pos, state, ModelData.EMPTY);
                        random.setSeed(state.getSeed(pos));
                        poses.last().pose().translation(x, y, z);
                        for (RenderType type : model.getRenderTypes(state, random, modelData)) {
                            if (RenderType.chunkBufferLayers().contains(type)) {
                                LayerBuilder layer = layer(target, type);
                                if (materials != null) materials.begin(layer.vertices, state, pos, false);
                                renderer.renderBatched(state, pos, view, poses, layer.terrain.at(pos, surfaces, false),
                                        true, random, modelData, type);
                                if (materials != null) materials.end(layer.vertices);
                            }
                        }
                    }
                    if (++blocksInBatch >= BLOCKS_PER_BATCH) {
                        flush(layers, prepared, false);
                        flush(headroomLayers, prepared, true);
                        blocksInBatch = 0;
                    }
                }
            }
            flush(layers, prepared, false);
            flush(headroomLayers, prepared, true);
            // A section filled with buried stone or invisible light blocks can legitimately
            // compile to no layers. Only require non-empty buffers where a quad was emitted.
            prepared.surfaces = surfaces.longStream().mapToObj(key -> SectionPos.of(key).origin())
                    .sorted(Comparator.comparingInt(origin -> Math.abs(origin.getX() + 8) + Math.abs(origin.getZ() + 8)
                            + Math.abs(origin.getY() - SolarSanctumManager.ARENA_FLOOR_Y) / 4))
                    .toList();
            return prepared;
        } catch (RuntimeException | Error ex) {
            prepared.close();
            throw ex;
        } finally {
            layers.values().forEach(LayerBuilder::close);
            headroomLayers.values().forEach(LayerBuilder::close);
            ModelBlockRenderer.clearCache();
        }
    }

    private static LayerBuilder layer(Map<RenderType, LayerBuilder> layers, RenderType type) {
        return layers.computeIfAbsent(type, ignored -> new LayerBuilder());
    }

    private static void flush(Map<RenderType, LayerBuilder> layers, Prepared prepared, boolean headroom) {
        layers.forEach((type, builder) -> {
            MeshData mesh = builder.vertices.build();
            if (mesh == null) builder.close();
            else prepared.batches.add(new Batch(type, headroom, builder.storage, mesh));
        });
        layers.clear();
    }

    private static final class LayerBuilder implements AutoCloseable {
        final ByteBufferBuilder storage = new ByteBufferBuilder(65536);
        final BufferBuilder vertices = new BufferBuilder(storage, VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
        final TerrainVertices terrain = new TerrainVertices(vertices);

        @Override
        public void close() {
            storage.close();
        }
    }

    static final class Prepared implements AutoCloseable {
        final ArrayDeque<Batch> batches = new ArrayDeque<>();
        List<BlockPos> surfaces = List.of();
        private final SolarSanctumArenaLoader.ArenaData data;
        @Nullable
        private ArenaView view;
        @Nullable
        private int[] displayLights;

        Prepared(SolarSanctumArenaLoader.ArenaData data, ArenaView view) {
            this.data = data;
            this.view = view;
        }

        List<LitDisplay> createPreviewDisplays(ClientLevel level) {
            List<Display> templates = data.createDisplays(level, 0, 0);
            List<LitDisplay> displays = new ArrayList<>(templates.size());
            if (displayLights == null) {
                displayLights = new int[templates.size()];
                for (int i = 0; i < templates.size(); i++) {
                    BlockPos probe = BlockPos.containing(templates.get(i).getLightProbePosition(1.0F));
                    displayLights[i] = LightTexture.pack(view.getBrightness(LightLayer.BLOCK, probe),
                            view.getBrightness(LightLayer.SKY, probe));
                }
                view = null;
            }
            for (int i = 0; i < templates.size(); i++) {
                Display display = templates.get(i);
                display.setOldPosAndRot();
                display.tick();
                displays.add(new LitDisplay(display, displayLights[i]));
            }
            return displays;
        }

        @Override
        public void close() {
            batches.forEach(Batch::close);
            batches.clear();
        }
    }

    record LitDisplay(Display entity, int packedLight) {}

    record Batch(RenderType type, boolean headroom, ByteBufferBuilder storage, MeshData mesh) implements AutoCloseable {
        @Override
        public void close() {
            mesh.close();
            storage.close();
        }
    }

    // The fluid renderer emits section-local positions. Models already receive an arena-relative pose.
    private static final class TerrainVertices implements VertexConsumer {
        private final VertexConsumer delegate;
        private LongSet surfaces;
        private long section;
        private long lastSection = Long.MIN_VALUE;
        private int x;
        private int y;
        private int z;

        TerrainVertices(VertexConsumer delegate) {
            this.delegate = delegate;
        }

        TerrainVertices at(BlockPos pos, LongSet surfaces, boolean fluid) {
            this.surfaces = surfaces;
            this.section = SectionPos.asLong(pos);
            this.x = fluid ? pos.getX() & ~15 : 0;
            this.y = fluid ? pos.getY() & ~15 : 0;
            this.z = fluid ? pos.getZ() & ~15 : 0;
            return this;
        }

        private void recordSurface() {
            if (lastSection != section) {
                surfaces.add(section);
                lastSection = section;
            }
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            recordSurface();
            delegate.addVertex(x + this.x, y + this.y, z + this.z);
            return this;
        }

        @Override
        public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light,
                              float nx, float ny, float nz) {
            recordSurface();
            delegate.addVertex(x + this.x, y + this.y, z + this.z, color, u, v, overlay, light, nx, ny, nz);
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            delegate.setColor(r, g, b, a);
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            delegate.setUv(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            delegate.setUv1(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            delegate.setUv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            delegate.setNormal(x, y, z);
            return this;
        }
    }

    private static final class ArenaView implements BlockAndTintGetter, LightChunkGetter {
        private final DimensionType dimension;
        private final Biome biome;
        private final boolean constantAmbientLight;
        private final BlockState[] palette;
        private final int minX;
        private final int minY;
        private final int minZ;
        private final int sizeX;
        private final int sizeY;
        private final int sizeZ;
        private final int plane;
        private final int[] step;
        private final short[] blocks;
        private final byte[] blockLight;
        @Nullable
        private final byte[] skyLight;
        private final boolean[] fullOccluder;
        private final int[] opacity;
        private final VoxelShape[][] lightFaces;
        private final LevelLightEngine unusedLightEngine = new LevelLightEngine(this, false, false);

        ArenaView(SolarSanctumArenaLoader.ArenaData data, DimensionType dimension, Biome biome) {
            this.dimension = dimension;
            this.biome = biome;
            this.constantAmbientLight = DimensionSpecialEffects.forType(dimension).constantAmbientLight();
            palette = new BlockState[data.palette.length + 1];
            palette[0] = Blocks.AIR.defaultBlockState();
            System.arraycopy(data.palette, 0, palette, 1, data.palette.length);
            int x0 = Integer.MAX_VALUE, y0 = Integer.MAX_VALUE, z0 = Integer.MAX_VALUE;
            int x1 = Integer.MIN_VALUE, y1 = Integer.MIN_VALUE, z1 = Integer.MIN_VALUE;
            for (int i = 0; i < data.runLen.length; i++) {
                x0 = Math.min(x0, data.runRelX[i]);
                x1 = Math.max(x1, data.runRelX[i] + data.runLen[i] - 1);
                y0 = Math.min(y0, data.runY[i]);
                y1 = Math.max(y1, data.runY[i]);
                z0 = Math.min(z0, data.runRelZ[i]);
                z1 = Math.max(z1, data.runRelZ[i]);
            }
            minX = x0 - LIGHT_RANGE;
            minY = Math.max(dimension.minY(), y0 - LIGHT_RANGE);
            minZ = z0 - LIGHT_RANGE;
            sizeX = x1 + LIGHT_RANGE - minX + 1;
            sizeY = Math.min(dimension.minY() + dimension.height() - 1, y1 + LIGHT_RANGE) - minY + 1;
            sizeZ = z1 + LIGHT_RANGE - minZ + 1;
            plane = sizeX * sizeZ;
            step = new int[]{-plane, plane, -sizeX, sizeX, -1, 1};
            blocks = new short[plane * sizeY];
            blockLight = new byte[blocks.length];
            for (int i = 0; i < data.runLen.length; i++) {
                int start = index(data.runRelX[i], data.runY[i], data.runRelZ[i]);
                Arrays.fill(blocks, start, start + data.runLen[i], (short) (data.runPalIdx[i] + 1));
            }
            fullOccluder = new boolean[palette.length];
            opacity = new int[palette.length];
            lightFaces = new VoxelShape[palette.length][SIDES.length];
            int[] emission = new int[palette.length];
            for (int i = 0; i < palette.length; i++) {
                BlockState state = palette[i];
                fullOccluder[i] = state.isSolidRender(this, BlockPos.ZERO);
                emission[i] = state.getLightEmission();
                opacity[i] = state.getLightBlock(this, BlockPos.ZERO);
                for (Direction side : SIDES) {
                    lightFaces[i][side.ordinal()] = LightEngine.getOcclusionShape(this, BlockPos.ZERO, state, side);
                }
            }
            spreadBlockLight(data, emission);
            skyLight = dimension.hasSkyLight() ? spreadSkyLight() : null;
        }

        private int index(int x, int y, int z) {
            return (y - minY) * plane + (z - minZ) * sizeX + x - minX;
        }

        private int checkedIndex(BlockPos pos) {
            int x = pos.getX() - minX;
            int y = pos.getY() - minY;
            int z = pos.getZ() - minZ;
            if (x < 0 || x >= sizeX || y < 0 || y >= sizeY || z < 0 || z >= sizeZ) return -1;
            return y * plane + z * sizeX + x;
        }

        private boolean isBuried(int x, int y, int z) {
            int offset = index(x, y, z);
            for (int delta : step) {
                if (!fullOccluder[blocks[offset + delta]]) return false;
            }
            return true;
        }

        private static IntArrayFIFOQueue[] lightQueues() {
            IntArrayFIFOQueue[] levels = new IntArrayFIFOQueue[LIGHT_RANGE + 1];
            Arrays.setAll(levels, i -> new IntArrayFIFOQueue());
            return levels;
        }

        private void spreadBlockLight(SolarSanctumArenaLoader.ArenaData data, int[] emission) {
            var levels = lightQueues();
            for (int run = 0; run < data.runLen.length; run++) {
                int strength = emission[data.runPalIdx[run] + 1];
                if (strength == 0) continue;
                int start = index(data.runRelX[run], data.runY[run], data.runRelZ[run]);
                int end = start + data.runLen[run];
                for (int cell = start; cell < end; cell++) {
                    blockLight[cell] = (byte) strength;
                    // Solid sources still light their own face. Only enqueue sources with somewhere to spread.
                    for (int delta : step) {
                        if (opacity[blocks[cell + delta]] < strength) {
                            levels[strength].enqueue(cell);
                            break;
                        }
                    }
                }
            }
            spread(blockLight, levels);
        }

        private byte[] spreadSkyLight() {
            byte[] light = new byte[blocks.length];
            var levels = lightQueues();
            for (int column = 0; column < plane; column++) {
                int strength = LIGHT_RANGE;
                int above = 0;
                for (int cell = column + (sizeY - 1) * plane; cell >= 0; cell -= plane) {
                    int state = blocks[cell];
                    if (occluded(above, state, Direction.DOWN)) break;
                    int absorption = opacity[state];
                    strength -= absorption;
                    if (strength <= 0) break;
                    light[cell] = (byte) strength;
                    levels[strength].enqueue(cell);
                    if (absorption > 0) break;
                    above = state;
                }
            }
            spread(light, levels);
            return light;
        }

        private void spread(byte[] light, IntArrayFIFOQueue[] levels) {
            for (int strength = LIGHT_RANGE; strength > 1; strength--) {
                IntArrayFIFOQueue pending = levels[strength];
                while (!pending.isEmpty()) {
                    int cell = pending.dequeueInt();
                    if (light[cell] != strength) continue;
                    int x = cell % sizeX;
                    int z = (cell / sizeX) % sizeZ;
                    int y = cell / plane;
                    int from = blocks[cell];
                    for (Direction side : SIDES) {
                        int nx = x + side.getStepX();
                        int ny = y + side.getStepY();
                        int nz = z + side.getStepZ();
                        if (nx < 0 || nx >= sizeX || ny < 0 || ny >= sizeY || nz < 0 || nz >= sizeZ) continue;
                        int next = cell + step[side.ordinal()];
                        int to = blocks[next];
                        int value = strength - Math.max(1, opacity[to]);
                        if (value <= light[next] || occluded(from, to, side)) continue;
                        light[next] = (byte) value;
                        if (value > 1) levels[value].enqueue(next);
                    }
                }
            }
        }

        private boolean occluded(int from, int to, Direction side) {
            return Shapes.faceShapeOccludes(lightFaces[from][side.ordinal()], lightFaces[to][side.getOpposite().ordinal()]);
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            int cell = checkedIndex(pos);
            return palette[cell < 0 ? 0 : blocks[cell]];
        }

        @Override
        public FluidState getFluidState(BlockPos pos) {
            return getBlockState(pos).getFluidState();
        }

        @Override
        public int getBrightness(LightLayer layer, BlockPos pos) {
            int cell = checkedIndex(pos);
            if (layer == LightLayer.SKY) return skyLight == null ? 0 : cell < 0 ? LIGHT_RANGE : skyLight[cell];
            return cell < 0 ? 0 : blockLight[cell];
        }

        @Override
        public int getRawBrightness(BlockPos pos, int skyDarken) {
            return Math.max(getBrightness(LightLayer.BLOCK, pos), getBrightness(LightLayer.SKY, pos) - skyDarken);
        }

        @Override
        public float getShade(Direction side, boolean shade) {
            if (constantAmbientLight) return 0.9F;
            if (!shade) return 1.0F;
            return switch (side) {
                case DOWN -> 0.5F;
                case UP -> 1.0F;
                case NORTH, SOUTH -> 0.8F;
                case WEST, EAST -> 0.6F;
            };
        }

        @Override
        public float getShade(float x, float y, float z, boolean shade) {
            if (!shade) return constantAmbientLight ? 0.9F : 1.0F;
            return QuadLighter.calculateShade(x, y, z, constantAmbientLight);
        }

        @Override
        public int getBlockTint(BlockPos pos, ColorResolver resolver) {
            return resolver.getColor(biome, pos.getX(), pos.getZ());
        }

        @Override
        public LevelLightEngine getLightEngine() {
            return unusedLightEngine;
        }

        @Override
        public BlockGetter getLevel() {
            return this;
        }

        @Nullable
        @Override
        public LightChunk getChunkForLighting(int x, int z) {
            return null;
        }

        @Nullable
        @Override
        public BlockEntity getBlockEntity(BlockPos pos) {
            return null;
        }

        @Override
        public int getHeight() {
            return dimension.height();
        }

        @Override
        public int getMinBuildHeight() {
            return dimension.minY();
        }
    }
}
