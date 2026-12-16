package dev.mapdl.test;

import com.mojang.authlib.GameProfile;
import dev.mapdl.MapDownloader;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.phys.AABB;
import org.apache.commons.io.FileUtils;

/** Records a small scene twice, then opens the recording as a world and checks what is in it. */
public class DownloadTest implements FabricClientGameTest {
    private static final String NAME = "mapdl_test";

    @Override
    public void runTest(ClientGameTestContext context) {
        context.runOnClient(mc -> {
            Path old = mc.getLevelSource().getBaseDir().resolve(NAME);
            FileUtils.deleteQuietly(old.toFile());
        });

        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            for (String command : List.of(
                "tp @a 0 100 0",
                "fill -3 99 -3 12 99 12 minecraft:gold_block",
                "setblock 2 100 2 minecraft:oak_sign{front_text:{messages:[\"hello\",\"\",\"\",\"\"]}}",
                "summon minecraft:armor_stand 4 100 4 {CustomName:\"Hub Selector\",CustomNameVisible:1b,Invisible:1b,NoGravity:1b}",
                "summon minecraft:villager 6 100 6 {NoAI:1b}")) {
                world.getServer().runCommand(command);
            }
            context.runOnClient(mc -> {
                RemotePlayer npc = new RemotePlayer(mc.level, new GameProfile(new UUID(0x2000L, 0x8000000000000001L), "npc"));
                npc.setId(1_000_000);
                npc.snapTo(8.5, 100, 8.5, 90, 0);
                mc.level.addEntity(npc);
            });
            context.waitTicks(60);

            for (int i = 0; i < 2; i++) { // the second one resumes, and must not duplicate anything
                check(context.computeOnClient(mc -> MapDownloader.start(NAME)).contains("saves/" + NAME + "."), "recording did not start");
                context.waitTicks(100);
                context.runOnClient(mc -> MapDownloader.stop("Test stop."));
                context.waitFor(mc -> !MapDownloader.isWriting(), 600);
            }
        }

        context.runOnClient(mc -> mc.createWorldOpenFlows().openWorld(NAME, () -> {
            throw new AssertionError("the recorded world did not open");
        }));
        context.waitFor(mc -> mc.level != null && mc.player != null && mc.getSingleplayerServer() != null, 1200);
        context.waitTicks(100);
        context.takeScreenshot("recorded-world");

        // Waited for by ticking: client and server run in lockstep here, so blocking on it would hang.
        CompletableFuture<Void> checks = context.computeOnClient(mc -> mc.getSingleplayerServer().submit(() -> {
            ServerLevel level = mc.getSingleplayerServer().overworld();
            check(level.getBlockState(new BlockPos(5, 99, 5)).is(Blocks.GOLD_BLOCK), "the platform is missing");
            check(level.getBlockEntity(new BlockPos(2, 100, 2)) instanceof SignBlockEntity sign
                && sign.getFrontText().getMessage(0, false).getString().equals("hello"), "the sign text is missing");
            List<Entity> found = level.getEntities((Entity) null, new AABB(1, 98, 1, 12, 104, 12), e -> true);
            MapDownloader.LOGGER.info("Entities in the recorded world: {}", found);
            check(found.stream().filter(e -> e instanceof ArmorStand && e.isInvisible()
                && e.getCustomName() != null && e.getCustomName().getString().equals("Hub Selector")).count() == 1, "armor stand");
            check(found.stream().filter(e -> e instanceof Mob mob && mob.isNoAi()).count() == 1, "villager");
            check(found.stream().filter(e -> e instanceof Mannequin).count() == 1, "NPC mannequin");
        }));
        context.waitFor(mc -> checks.isDone(), 200);
        checks.join();

        Thread server = context.computeOnClient(mc -> mc.getSingleplayerServer().getRunningThread());
        context.runOnClient(mc -> mc.disconnectFromWorld(Component.literal("done")));
        context.waitFor(mc -> mc.level == null && !server.isAlive(), 600);
        context.setScreen(TitleScreen::new);
    }

    private static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }
}
