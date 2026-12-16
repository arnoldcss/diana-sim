package dev.mapdl;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.shorts.ShortList;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.phys.Vec3;

/** One recording of one client level. Everything here runs on the client thread. */
final class DownloadSession {
    private static final int CHUNKS_PER_TICK = 8;
    /** Each entity is looked at once per this many ticks, spread out so no tick does them all. */
    private static final int ENTITY_INTERVAL = 40;
    private static final int ENTITY_WRITE_INTERVAL = 600;
    /** Ignores short-lived entities such as damage numbers. */
    private static final int MIN_ENTITY_AGE = 40;
    /** Within this range an entity that is gone has despawned, and isn't just out of tracking range. */
    private static final double DESPAWN_RANGE = 24;
    /** Covers the largest view distance when picking up chunks that were loaded before the start. */
    private static final int START_RADIUS = 40;

    private record SeenEntity(Vec3 pos, CompoundTag tag) {}

    final String name;
    final ClientLevel level;
    private final WorldWriter writer;
    private final Long2ObjectOpenHashMap<LevelChunk> loaded = new Long2ObjectOpenHashMap<>();
    private final Long2ObjectLinkedOpenHashMap<LevelChunk> pending = new Long2ObjectLinkedOpenHashMap<>();
    private final LongOpenHashSet saved = new LongOpenHashSet();
    private final Map<UUID, SeenEntity> entities = new HashMap<>();
    private final Set<MapId> maps = new HashSet<>();
    private int minX = Integer.MAX_VALUE;
    private int minZ = Integer.MAX_VALUE;
    private int maxX = Integer.MIN_VALUE;
    private int maxZ = Integer.MIN_VALUE;
    private int failures;
    private int ticks;

    DownloadSession(String name, Path folder, ClientLevel level, LocalPlayer player) throws IOException {
        this.name = name;
        this.level = level;
        this.writer = new WorldWriter(name, folder, player.blockPosition(), player.getYRot(), level.getGameTime());

        ChunkPos center = player.chunkPosition();
        for (int x = center.x() - START_RADIUS; x <= center.x() + START_RADIUS; x++) {
            for (int z = center.z() - START_RADIUS; z <= center.z() + START_RADIUS; z++) {
                LevelChunk chunk = level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false);
                if (chunk != null) onChunkLoad(chunk);
            }
        }
    }

    void onChunkLoad(LevelChunk chunk) {
        long key = chunk.getPos().pack();
        loaded.put(key, chunk);
        pending.put(key, chunk);
    }

    /** Saved again on the way out, to pick up block changes since it loaded. */
    void onChunkUnload(LevelChunk chunk) {
        long key = chunk.getPos().pack();
        if (loaded.get(key) == chunk) loaded.remove(key);
        pending.remove(key);
        saveChunk(chunk);
    }

    void tick(Minecraft mc) {
        ticks++;
        for (int i = 0; i < CHUNKS_PER_TICK && !pending.isEmpty(); i++) saveChunk(pending.removeFirst());

        for (Entity entity : level.entitiesForRendering()) {
            if (Math.floorMod(entity.getId() + ticks, ENTITY_INTERVAL) == 0 && entity.tickCount >= MIN_ENTITY_AGE) see(entity);
        }
        if (ticks % ENTITY_INTERVAL == 0 && mc.player != null) forgetDespawned(mc.player.position());
        if (ticks % ENTITY_WRITE_INTERVAL == 0) writer.writeEntities(entitiesByChunk());
    }

    void finish(Consumer<String> whenWritten) {
        pending.clear();
        for (LevelChunk chunk : loaded.values()) saveChunk(chunk);
        loaded.clear();
        for (Entity entity : level.entitiesForRendering()) {
            if (entity.tickCount >= MIN_ENTITY_AGE) see(entity);
        }
        writer.writeEntities(entitiesByChunk());
        writer.close(whenWritten);
    }

    boolean isWritten() {
        return writer.isClosed();
    }

    void awaitWritten() {
        writer.awaitClosed();
    }

    String describe() {
        String problems = failures == 0 ? "." : ", " + failures + " failures (see log).";
        if (saved.isEmpty()) return "no chunks yet" + problems;
        return saved.size() + " chunks, " + entities.size() + " entities, x " + minX * 16 + ".." + (maxX * 16 + 15)
            + ", z " + minZ * 16 + ".." + (maxZ * 16 + 15) + problems;
    }

    private void saveChunk(LevelChunk chunk) {
        ChunkPos pos = chunk.getPos();
        try {
            boolean empty = true;
            for (LevelChunkSection section : chunk.getSections()) empty &= section.hasOnlyAir();
            // A void chunk is what the world generates anyway, unless it replaces one with blocks.
            if (empty && !saved.contains(pos.pack())) return;

            writer.writeChunk(pos, snapshot(chunk));
            saved.add(pos.pack());
            minX = Math.min(minX, pos.x());
            minZ = Math.min(minZ, pos.z());
            maxX = Math.max(maxX, pos.x());
            maxZ = Math.max(maxZ, pos.z());
        } catch (Exception e) {
            failures++;
            MapDownloader.LOGGER.error("Could not save chunk {}", pos, e);
        }
    }

    /**
     * The client's version of {@link SerializableChunkData#copyOf}, which wants a server level.
     * Light and heightmaps are left out; the game works both out again when it loads the chunk.
     */
    private SerializableChunkData snapshot(LevelChunk chunk) {
        List<SerializableChunkData.SectionData> sections = new ArrayList<>();
        LevelChunkSection[] source = chunk.getSections();
        for (int i = 0; i < source.length; i++) {
            sections.add(new SerializableChunkData.SectionData(chunk.getSectionYFromSectionIndex(i), source[i].copy(), null, null));
        }
        List<CompoundTag> blockEntities = new ArrayList<>();
        for (BlockPos pos : chunk.getBlockEntitiesPos()) {
            try {
                CompoundTag tag = chunk.getBlockEntityNbtForSaving(pos, level.registryAccess());
                if (tag != null) blockEntities.add(tag);
            } catch (Exception e) {
                failures++;
                MapDownloader.LOGGER.error("Could not save the block entity at {}", pos, e);
            }
        }
        return new SerializableChunkData(
            level.palettedContainerFactory(), chunk.getPos(), chunk.getMinSectionY(), level.getGameTime(), 0L,
            ChunkStatus.FULL, null, null, UpgradeData.EMPTY, null, Map.of(),
            new ChunkAccess.PackedTicks(List.of(), List.of()), new ShortList[0],
            false, sections, List.of(), blockEntities, new CompoundTag());
    }

    private void see(Entity entity) {
        try {
            CompoundTag tag = EntitySnapshot.take(entity);
            if (tag == null) return;
            entities.put(entity.getUUID(), new SeenEntity(entity.position(), tag));
            if (entity instanceof ItemFrame frame) saveMap(frame);
        } catch (Exception e) {
            // Some entities' save code may expect a server; lose that one, not the recording.
            failures++;
            MapDownloader.LOGGER.error("Could not save entity {}", entity, e);
        }
    }

    /** The picture on a framed map, which the frame itself only refers to by number. */
    private void saveMap(ItemFrame frame) {
        MapId id = frame.getFramedMapId(frame.getItem());
        if (id == null || maps.contains(id)) return;
        MapItemSavedData data = level.getMapData(id);
        if (data == null) return;
        writer.writeMap(id, (CompoundTag) MapItemSavedData.CODEC
            .encodeStart(level.registryAccess().createSerializationContext(NbtOps.INSTANCE), data)
            .getOrThrow());
        maps.add(id);
    }

    private void forgetDespawned(Vec3 player) {
        entities.entrySet().removeIf(seen ->
            seen.getValue().pos.closerThan(player, DESPAWN_RANGE) && level.getEntity(seen.getKey()) == null);
    }

    private Map<ChunkPos, List<CompoundTag>> entitiesByChunk() {
        Map<ChunkPos, List<CompoundTag>> byChunk = new HashMap<>();
        for (SeenEntity seen : entities.values()) {
            byChunk.computeIfAbsent(ChunkPos.containing(BlockPos.containing(seen.pos)), p -> new ArrayList<>()).add(seen.tag);
        }
        return byChunk;
    }
}
