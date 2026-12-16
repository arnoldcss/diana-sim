package dev.mapdl;

import com.mojang.brigadier.arguments.StringArgumentType;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Client commands and event wiring. Sends nothing to the server. */
public class MapDownloader implements ClientModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("mapdl");

    private static DownloadSession session;
    /** The last session that was stopped; its files may still be being written. */
    private static DownloadSession finishing;

    @Override
    public void onInitializeClient() {
        ClientChunkEvents.CHUNK_LOAD.register((level, chunk) -> {
            if (session != null && session.level == level) session.onChunkLoad(chunk);
        });
        ClientChunkEvents.CHUNK_UNLOAD.register((level, chunk) -> {
            if (session != null && session.level == level) session.onChunkUnload(chunk);
        });
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (session == null) return;
            if (mc.level != session.level) {
                // Another lobby or island: never mix its chunks into this world.
                stop("World changed, recording stopped. Run the same start command to continue.");
            } else {
                session.tick(mc);
            }
        });
        ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> {
            stop(null);
            if (finishing != null) finishing.awaitWritten();
        });

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) -> dispatcher.register(
            ClientCommands.literal("mapdl")
                .executes(c -> {
                    say(status());
                    return 1;
                })
                .then(ClientCommands.literal("start")
                    .then(ClientCommands.argument("name", StringArgumentType.word())
                        .executes(c -> {
                            say(start(StringArgumentType.getString(c, "name")));
                            return 1;
                        })))
                .then(ClientCommands.literal("stop").executes(c -> {
                    if (session == null) say("Not recording.");
                    else stop("Recording stopped.");
                    return 1;
                }))
                .then(ClientCommands.literal("status").executes(c -> {
                    say(status());
                    return 1;
                }))));
    }

    /** Starts recording into {@code saves/<name>}, adding to it if an earlier recording made it. */
    public static String start(String name) {
        Minecraft mc = Minecraft.getInstance();
        if (session != null) return "Already recording " + session.name + ".";
        if (isWriting()) return "Still writing the previous recording, try again in a moment.";
        if (mc.level == null || mc.player == null) return "Join a world first.";
        if (!name.matches("[A-Za-z0-9_-]{1,64}")) return "Use only letters, digits, - and _ in the name.";

        Path folder = mc.getLevelSource().getBaseDir().resolve(name);
        boolean resume = Files.exists(folder.resolve(WorldWriter.MARKER));
        if (Files.exists(folder) && !resume) return "saves/" + name + " is not a mapdl world, pick another name.";
        if (mc.getSingleplayerServer() != null && resume) {
            Path open = mc.getSingleplayerServer().getWorldPath(LevelResource.ROOT);
            if (open.toAbsolutePath().normalize().equals(folder.toAbsolutePath().normalize())) {
                return "saves/" + name + " is the world you are in.";
            }
        }
        try {
            session = new DownloadSession(name, folder, mc.level, mc.player);
        } catch (Exception e) {
            LOGGER.error("Could not start recording", e);
            return "Could not start: " + e;
        }
        return (resume ? "Continuing " : "Recording to ") + "saves/" + name + ". Move around, then /mapdl stop.";
    }

    public static void stop(String message) {
        if (session == null) return;
        DownloadSession done = session;
        session = null;
        finishing = done;
        done.finish(problem -> Minecraft.getInstance().execute(() ->
            say(problem == null ? "saves/" + done.name + " is written." : "Writing had errors, see the log: " + problem)));
        if (message != null) say(message + " " + done.describe());
    }

    public static boolean isWriting() {
        return finishing != null && !finishing.isWritten();
    }

    public static String status() {
        return session == null ? "Not recording. /mapdl start <name>" : "Recording " + session.name + ": " + session.describe();
    }

    private static void say(String message) {
        LOGGER.info(message);
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) mc.player.sendSystemMessage(Component.literal("§b[mapdl]§r " + message));
    }
}
