package dev.mapdl;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.Lifecycle;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.chunk.storage.RegionFileStorage;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.PrimaryLevelData;
import net.minecraft.world.phys.Vec3;

/** Writes the world folder. Files are only touched on its own thread once the constructor is done. */
final class WorldWriter {
    /** Marks a folder as made by this mod, so a real world is never written into. */
    static final String MARKER = "mapdl.txt";

    /** A void overworld; the other two are vanilla's own. */
    private static final String DIMENSIONS = """
        {"minecraft:overworld":{type:"minecraft:overworld",generator:{type:"minecraft:flat",settings:{
            biome:"minecraft:the_void",layers:[{block:"minecraft:air",height:1}],lakes:0b,features:0b,structure_overrides:[]}}},
        "minecraft:the_nether":{type:"minecraft:the_nether",generator:{type:"minecraft:noise",settings:"minecraft:nether",
            biome_source:{type:"minecraft:multi_noise",preset:"minecraft:nether"}}},
        "minecraft:the_end":{type:"minecraft:the_end",generator:{type:"minecraft:noise",settings:"minecraft:end",
            biome_source:{type:"minecraft:the_end"}}}}""";

    private static final Set<String> VANILLA_BIOMES = vanillaBiomes();

    private final Path folder;
    private final RegionFileStorage chunks;
    private final RegionFileStorage entities;
    /** Entities that earlier recordings left in a chunk, read before this one first writes to it. */
    private final Map<ChunkPos, List<CompoundTag>> earlierEntities = new HashMap<>();
    private final ExecutorService io = Executors.newSingleThreadExecutor(r -> new Thread(r, "mapdl writer"));
    private volatile String problem;

    WorldWriter(String name, Path folder, BlockPos spawn, float yaw, long gameTime) throws IOException {
        this.folder = folder;
        Files.createDirectories(folder);
        Files.writeString(folder.resolve(MARKER), "Recorded by mapdl. Recording to this name again adds to this world.\n");
        if (!Files.exists(folder.resolve("level.dat"))) createWorld(name, spawn, yaw, gameTime);

        Path dimension = folder.resolve("dimensions/minecraft/overworld");
        chunks = new RegionFileStorage(new RegionStorageInfo(name, Level.OVERWORLD, "chunk"), dimension.resolve("region"), false);
        entities = new RegionFileStorage(new RegionStorageInfo(name, Level.OVERWORLD, "entities"), dimension.resolve("entities"), false);
    }

    private void createWorld(String name, BlockPos spawn, float yaw, long gameTime) throws IOException {
        LevelSettings settings = new LevelSettings(name, GameType.CREATIVE,
            new LevelSettings.DifficultySettings(Difficulty.NORMAL, false, false), true, WorldDataConfiguration.DEFAULT);
        PrimaryLevelData data = new PrimaryLevelData(settings, PrimaryLevelData.SpecialWorldProperty.FLAT, Lifecycle.stable());
        data.setSpawn(LevelData.RespawnData.of(Level.OVERWORLD, spawn, yaw, 0));
        data.setGameTime(gameTime);
        data.setInitialized(true);

        // Keep the map as it was recorded.
        GameRules rules = new GameRules(data.enabledFeatures());
        rules.set(GameRules.RANDOM_TICK_SPEED, 0, null);
        rules.set(GameRules.SPAWN_MOBS, false, null);
        rules.set(GameRules.ADVANCE_TIME, false, null);
        rules.set(GameRules.ADVANCE_WEATHER, false, null);
        rules.set(GameRules.MOB_GRIEFING, false, null);
        rules.set(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, 0, null);
        rules.set(GameRules.RESPAWN_RADIUS, 0, null);
        LevelStorageSource.writeGameRules(data, folder, rules);

        CompoundTag generation = new CompoundTag();
        generation.putLong("seed", 0);
        generation.putBoolean("generate_structures", false);
        generation.putBoolean("bonus_chest", false);
        try {
            generation.put("dimensions", TagParser.parseCompoundFully(DIMENSIONS));
        } catch (CommandSyntaxException e) {
            throw new IOException(e);
        }
        writeSavedData("world_gen_settings", generation);

        CompoundTag root = new CompoundTag();
        root.put("Data", data.createTag(null));
        NbtIo.writeCompressed(root, folder.resolve("level.dat"));
    }

    void writeChunk(ChunkPos pos, SerializableChunkData data) {
        run("chunk " + pos, () -> {
            CompoundTag tag = data.write();
            replaceCustomBiomes(tag);
            chunks.write(pos, tag);
        });
    }

    void writeMap(MapId id, CompoundTag data) {
        run("map " + id.id(), () -> writeSavedData(id.key(), data));
    }

    /** Writes the entities of this recording so far, over whatever it wrote before. */
    void writeEntities(Map<ChunkPos, List<CompoundTag>> byChunk) {
        run("entities", () -> {
            Set<ChunkPos> all = new HashSet<>(byChunk.keySet());
            all.addAll(earlierEntities.keySet());
            for (ChunkPos pos : all) {
                List<CompoundTag> earlier = earlierEntities.get(pos);
                if (earlier == null) {
                    CompoundTag old = entities.read(pos);
                    earlier = old == null ? List.of() : old.getListOrEmpty("Entities").compoundStream().toList();
                    earlierEntities.put(pos, earlier);
                }
                ListTag merged = new ListTag();
                merged.addAll(merge(earlier, byChunk.getOrDefault(pos, List.of())));
                CompoundTag tag = NbtUtils.addCurrentDataVersion(new CompoundTag());
                tag.put("Entities", merged);
                tag.store("Position", ChunkPos.CODEC, pos);
                entities.write(pos, tag);
            }
        });
    }

    /**
     * UUIDs differ between lobbies, so an earlier entity counts as the same one when its type and
     * place match. Mobs wander: one sighting of a chunk's entities replaces all its earlier mobs.
     */
    private static List<CompoundTag> merge(List<CompoundTag> earlier, List<CompoundTag> now) {
        if (now.isEmpty()) return earlier;
        List<CompoundTag> result = new ArrayList<>(now);
        for (CompoundTag old : earlier) {
            if (old.getBooleanOr("NoAI", false)) continue;
            Vec3 place = position(old);
            boolean seenAgain = now.stream().anyMatch(tag ->
                tag.getStringOr("id", "").equals(old.getStringOr("id", "")) && position(tag).closerThan(place, 0.2));
            if (!seenAgain) result.add(old);
        }
        return result;
    }

    private static Vec3 position(CompoundTag entity) {
        return entity.read("Pos", Vec3.CODEC).orElse(Vec3.ZERO);
    }

    /** Biomes only the server defines don't exist in a normal world, and would fail to load there. */
    private static void replaceCustomBiomes(CompoundTag chunk) {
        chunk.getListOrEmpty("sections").compoundStream().forEach(section -> {
            ListTag palette = section.getCompoundOrEmpty("biomes").getListOrEmpty("palette");
            for (int i = 0; i < palette.size(); i++) {
                if (!VANILLA_BIOMES.contains(palette.getStringOr(i, ""))) palette.set(i, StringTag.valueOf("minecraft:plains"));
            }
        });
    }

    private static Set<String> vanillaBiomes() {
        Set<String> names = new HashSet<>();
        for (Field field : Biomes.class.getFields()) {
            try {
                if (field.get(null) instanceof ResourceKey<?> key) names.add(key.identifier().toString());
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }
        return names;
    }

    private void writeSavedData(String name, CompoundTag data) throws IOException {
        CompoundTag root = NbtUtils.addCurrentDataVersion(new CompoundTag());
        root.put("data", data);
        Path file = folder.resolve("data/minecraft/" + name + ".dat");
        Files.createDirectories(file.getParent());
        NbtIo.writeCompressed(root, file);
    }

    /** Closes the files after everything queued so far; the argument gets the last problem, or null. */
    void close(Consumer<String> whenDone) {
        io.execute(() -> {
            try {
                chunks.close();
                entities.close();
            } catch (IOException e) {
                fail("the region files", e);
            }
            whenDone.accept(problem);
        });
        io.shutdown();
    }

    boolean isClosed() {
        return io.isTerminated();
    }

    void awaitClosed() {
        try {
            if (!io.awaitTermination(60, TimeUnit.SECONDS)) MapDownloader.LOGGER.error("Gave up waiting for the world to be written");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private interface IoTask {
        void run() throws Exception;
    }

    private void run(String what, IoTask task) {
        io.execute(() -> {
            try {
                task.run();
            } catch (Exception e) {
                fail(what, e);
            }
        });
    }

    private void fail(String what, Exception e) {
        problem = what + ": " + e;
        MapDownloader.LOGGER.error("Could not write {}", what, e);
    }
}
