package net.xuwu.aetherreforged.worldgen.sanctum;

import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.lighting.LightEngine;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.ticks.LevelChunkTicks;
import net.minecraft.world.phys.Vec3;
import net.xuwu.aetherreforged.AetherReforged;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import java.util.List;
import java.util.UUID;
import java.util.zip.GZIPInputStream;

/**
 * BossRush caldera, drop shaft and display scenery. Both sides read the same snapshot.
 */
public final class SolarSanctumArenaLoader {
    private static final String RESOURCE_PATH = "/data/aether_reforged/solar_sanctum/arena.bin.gz";
    private static final String DISPLAYS_PATH = "/data/aether_reforged/solar_sanctum/displays.nbt";

    private static volatile ArenaData cached;

    private SolarSanctumArenaLoader() {}

    public static final class ArenaData {
        // The snapshot worker decodes both resources together. Only entity construction
        // touches a live Level later, on its owning thread.
        final int displayCount = DisplayScenery.DATA.displays.size();
        public final BlockState[] palette;
        public final short[] runRelX;
        public final short[] runY;
        public final short[] runRelZ;
        public final short[] runPalIdx;
        public final int[] runLen;
        ArenaData(BlockState[] palette, short[] runRelX, short[] runY, short[] runRelZ, short[] runPalIdx, int[] runLen) {
            this.palette = palette;
            this.runRelX = runRelX;
            this.runY = runY;
            this.runRelZ = runRelZ;
            this.runPalIdx = runPalIdx;
            this.runLen = runLen;
        }

        public List<Display> createDisplays(Level level, int originX, int originZ) {
            List<Display> result = new ArrayList<>(displayCount);
            for (int i = 0; i < displayCount; i++) {
                result.add(createDisplay(level, originX, originZ, i));
            }
            return result;
        }
    }

    public static UUID displayId(int originX, int originZ, int index) {
        return UUID.nameUUIDFromBytes(("solar_sanctum/" + originX + "/" + originZ + "/" + index)
                .getBytes(StandardCharsets.UTF_8));
    }

    private static Display createDisplay(Level level, int originX, int originZ, int index) {
        var tag = DisplayScenery.DATA.displays.getCompound(index).copy();
        // The pupil is drawn 92 blocks from its entity position. Vanilla measures range from the entity.
        tag.putFloat("view_range", Math.max(4.0F, tag.getFloat("view_range")));
        if (!(EntityType.create(tag, level).orElseThrow() instanceof Display display)) {
            throw new IllegalStateException("Invalid Solar Sanctum display at index " + index);
        }
        display.setPos(display.getX() + originX, display.getY(), display.getZ() + originZ);
        display.setUUID(displayId(originX, originZ, index));
        return display;
    }

    // Some already generated slots had their original black-concrete display removed.
    // Only repair this UUID, after the core's entities have loaded, without re-pasting terrain.
    static void restorePupil(ServerLevel level, int originX, int originZ) {
        int index = DisplayScenery.DATA.pupilIndex;
        if (level.getEntity(displayId(originX, originZ, index)) == null) {
            level.addFreshEntity(createDisplay(level, originX, originZ, index));
        }
    }

    static void removePupil(ServerLevel level, int originX, int originZ) {
        if (level.getEntity(displayId(originX, originZ, DisplayScenery.DATA.pupilIndex)) instanceof Display pupil) {
            pupil.discard();
        }
    }

    public static Vec3 eyeAnchor(int originX, int originZ) {
        return DisplayScenery.DATA.pupilAnchor.add(originX, 0.0, originZ);
    }

    private record DisplayScenery(ListTag displays, int pupilIndex, Vec3 pupilAnchor) {
        private static final DisplayScenery DATA = read();

        private static DisplayScenery read() {
            try (InputStream entities = SolarSanctumArenaLoader.class.getResourceAsStream(DISPLAYS_PATH)) {
                if (entities == null) throw new IOException("Missing " + DISPLAYS_PATH);
                ListTag entries = NbtIo.readCompressed(entities, NbtAccounter.create(1 << 20))
                        .getList("Entities", Tag.TAG_COMPOUND);
                for (int i = 0; i < entries.size(); i++) {
                    var display = entries.getCompound(i);
                    if (!"minecraft:black_concrete".equals(display.getCompound("item").getString("id"))) continue;
                    ListTag pos = display.getList("Pos", Tag.TAG_DOUBLE);
                    ListTag translation = display.getCompound("transformation").getList("translation", Tag.TAG_FLOAT);
                    // This fixed item display has zero entity rotation. Its translation is already slot-local.
                    Vec3 anchor = new Vec3(pos.getDouble(0) + translation.getFloat(0),
                            pos.getDouble(1) + translation.getFloat(1), pos.getDouble(2) + translation.getFloat(2));
                    return new DisplayScenery(entries, i, anchor);
                }
                throw new IOException("Missing original Solar Sanctum pupil display");
            } catch (IOException exception) {
                throw new IllegalStateException("Could not read the Solar Sanctum display scenery", exception);
            }
        }
    }

    public static ArenaData load() {
        ArenaData local = cached;
        if (local != null) {
            return local;
        }
        synchronized (SolarSanctumArenaLoader.class) {
            if (cached != null) {
                return cached;
            }
            cached = readFromClasspath();
            return cached;
        }
    }

    private static ArenaData readFromClasspath() {
        try (InputStream raw = SolarSanctumArenaLoader.class.getResourceAsStream(RESOURCE_PATH)) {
            if (raw == null) {
                throw new IllegalStateException("Missing Solar Sanctum arena binary: " + RESOURCE_PATH);
            }
            try (DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(raw)))) {
                byte[] magic = new byte[4];
                in.readFully(magic);
                String magicStr = new String(magic, StandardCharsets.US_ASCII);
                boolean signedY;
                if ("ARS3".equals(magicStr)) {
                    signedY = true;
                } else if ("ARS2".equals(magicStr)) {
                    signedY = false;
                } else {
                    throw new IllegalStateException("Invalid Solar Sanctum arena magic: " + magicStr);
                }

                int palCount = in.readUnsignedShort();
                BlockState[] palette = new BlockState[palCount];
                var blockLookup = BuiltInRegistries.BLOCK.asLookup();
                for (int i = 0; i < palCount; i++) {
                    int strLen = in.readUnsignedShort();
                    byte[] bytes = new byte[strLen];
                    in.readFully(bytes);
                    String stateStr = new String(bytes, StandardCharsets.UTF_8);
                    try {
                        palette[i] = BlockStateParser.parseForBlock(blockLookup, stateStr, false).blockState();
                    } catch (Exception ex) {
                        throw new IOException("Invalid Solar Sanctum block state " + stateStr, ex);
                    }
                }

                int runCount = in.readInt();
                short[] runRelX = new short[runCount];
                short[] runY = new short[runCount];
                short[] runRelZ = new short[runCount];
                short[] runPalIdx = new short[runCount];
                int[] runLen = new int[runCount];

                for (int i = 0; i < runCount; i++) {
                    runRelX[i] = in.readShort();
                    runY[i] = signedY ? in.readShort() : (short) in.readUnsignedByte();
                    runRelZ[i] = in.readShort();
                    runPalIdx[i] = (short) in.readUnsignedShort();
                    runLen[i] = in.readUnsignedShort();
                }
                AetherReforged.LOGGER.info("Loaded Solar Sanctum arena binary ({}): {} palette states, {} RLE runs.",
                        magicStr, palCount, runCount);
                return new ArenaData(palette, runRelX, runY, runRelZ, runPalIdx, runLen);
            }
        } catch (IOException e) {
            throw new RuntimeException("Failed to read Solar Sanctum arena binary", e);
        }
    }

    record ChunkTemplate(ChunkPos pos, short[][] sections) {}

    record PlacementPlan(ArenaData arena, List<ChunkTemplate> chunks) {}

    /** Expand the snapshot once into slot-local sections without accessing a live level. */
    static PlacementPlan preparePlacement(int minSection, int sectionCount) {
        ArenaData data = load();
        var chunks = new Long2ObjectLinkedOpenHashMap<short[][]>();
        for (int i = 0; i < data.runLen.length; i++) {
            int x = data.runRelX[i];
            int y = data.runY[i];
            int z = data.runRelZ[i];
            int section = SectionPos.blockToSectionCoord(y) - minSection;
            for (int end = x + data.runLen[i]; x < end;) {
                long key = ChunkPos.asLong(x >> 4, z >> 4);
                short[][] sections = chunks.get(key);
                if (sections == null) {
                    sections = new short[sectionCount][];
                    chunks.put(key, sections);
                }
                if (sections[section] == null) sections[section] = new short[4096];
                int offset = (y & 15) << 8 | (z & 15) << 4 | (x & 15);
                int count = Math.min(end - x, 16 - (x & 15));
                Arrays.fill(sections[section], offset, offset + count, (short) (data.runPalIdx[i] + 1));
                x += count;
            }
        }

        List<ChunkTemplate> templates = chunks.entrySet().stream()
                .map(entry -> new ChunkTemplate(new ChunkPos(entry.getKey()), entry.getValue()))
                .sorted(Comparator.comparingInt(template -> Math.max(Math.abs(template.pos().x), Math.abs(template.pos().z))))
                .toList();
        return new PlacementPlan(data, templates);
    }

    private static int[] gravityHeights(ServerLevel level, short[][] sections, BlockState[] palette) {
        int[] gravityTop = new int[256];
        Arrays.fill(gravityTop, level.getMinBuildHeight());
        for (int s = 0; s < sections.length; s++) {
            short[] wanted = sections[s];
            if (wanted == null) continue;
            for (int i = 0; i < wanted.length; i++) {
                int p = Short.toUnsignedInt(wanted[i]);
                if (p != 0 && palette[p - 1].getBlock() instanceof FallingBlock) {
                    gravityTop[i & 255] = (level.getSectionYFromSectionIndex(s) << 4) + (i >>> 8);
                }
            }
        }
        return gravityTop;
    }

    static boolean pasteChunk(ServerLevel level, LevelChunk chunk, short[][] sections, BlockState[] palette,
                                      int originX, int originZ, boolean repair, boolean defeated, boolean rematch) {
        ChunkPos cp = chunk.getPos();
        var lighting = level.getChunkSource().getLightEngine();
        var oldLight = lighting.getLayerListener(LightLayer.BLOCK);
        var pos = new BlockPos.MutableBlockPos();
        int[] gravityTop = repair && !rematch ? gravityHeights(level, sections, palette) : null;
        boolean changed = false;
        for (int s = 0; s < sections.length; s++) {
            short[] wanted = sections[s];
            LevelChunkSection section = chunk.getSection(s);
            boolean wasEmpty = section.hasOnlyAir();
            if (wanted == null && (!repair || wasEmpty
                    || !rematch && !section.maybeHas(SolarSanctumArenaLoader::isLooseTerrain))) continue;
            int sectionY = level.getSectionYFromSectionIndex(s);
            // Import bottom-up, like saved terrain. LevelChunk.setBlockState calls onPlace even
            // with UPDATE_KNOWN_SHAPE; it queues both gravity and lava ticks absent from the save.
            for (int i = 0; i < 4096; i++) {
                int p = wanted == null ? 0 : Short.toUnsignedInt(wanted[i]);
                int x = i & 15, y = i >>> 8, z = (i >>> 4) & 15;
                if (p == 0 && (!repair || wasEmpty)) continue;
                BlockState old = section.getBlockState(x, y, z);
                int worldY = (sectionY << 4) + y;
                if (p == 0 && rematch) {
                    int dx = cp.getBlockX(x) - originX, dz = cp.getBlockZ(z) - originZ;
                    if (old.isAir() || dx < -99 || dx > 99 || dz < -101 || dz > 99 || worldY < -13 || worldY > 192) continue;
                } else if (p == 0) {
                    if (!isLooseTerrain(old)) continue;
                    if (!old.is(Blocks.LAVA) && worldY >= gravityTop[i & 255]) continue;
                }
                BlockState next = p == 0 ? Blocks.AIR.defaultBlockState() : palette[p - 1];
                if (old == next || old.hasBlockEntity()) continue;
                pos.set(cp.getBlockX(x), worldY, cp.getBlockZ(z));
                if (defeated && isRewardPosition(pos, originX, originZ)) continue;
                section.setBlockState(x, y, z, next);
                if (repair && (!old.isAir() || oldLight.getLightValue(pos) > 0)
                        && LightEngine.hasDifferentLightProperties(chunk, pos, old, next)) {
                    lighting.checkBlock(pos);
                }
                changed = true;
            }
            if (wasEmpty != section.hasOnlyAir()) {
                lighting.updateSectionStatus(SectionPos.of(cp, sectionY), section.hasOnlyAir());
            }
        }
        if (repair) {
            // A saved legacy chunk can still have liquid ticks from the incomplete shell.
            chunk.unpackTicks(level.getGameTime());
            if (chunk.getFluidTicks() instanceof LevelChunkTicks<Fluid> ticks) {
                ticks.removeIf(tick -> tick.type().is(FluidTags.LAVA) && tick.pos().getY() <= 192);
            }
            chunk.setUnsaved(true);
        }
        if (!changed) return false;
        // primeHeightmaps leaves empty columns alone. Reset the old heights for columns
        // where a leaked lava stream or the old shaft cap was removed.
        var types = ChunkStatus.FULL.heightmapsAfter();
        for (Heightmap.Types type : types) {
            Arrays.fill(chunk.getOrCreateHeightmapUnprimed(type).getRawData(), 0L);
        }
        Heightmap.primeHeightmaps(chunk, types);
        chunk.initializeLightSources();
        chunk.setUnsaved(true);
        return true;
    }

    private static boolean isLooseTerrain(BlockState state) {
        return state.is(Blocks.SAND) || state.is(Blocks.GRAVEL)
                || (state.is(Blocks.LAVA) && !state.getFluidState().isSource());
    }

    private static boolean isRewardPosition(BlockPos pos, int originX, int originZ) {
        int dx = pos.getX() - originX, dz = pos.getZ() - originZ;
        int floor = SolarSanctumManager.ARENA_FLOOR_Y;
        return (pos.getY() == floor - 1 && Math.abs(dx) <= 2 && Math.abs(dz) <= 2)
                || (pos.getY() == floor && ((dz == 0 && (dx == 0 || dx == 2)) || (dx == 0 && dz == 3)));
    }
}
