package dev.dianasim.test;

import com.arnoldfill.managers.ClientSolver;
import dev.dianasim.BurrowType;
import dev.dianasim.Chain;
import dev.dianasim.SimMob;
import dev.dianasim.SimPlayer;
import dev.dianasim.Warp;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Function;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundPingPacket;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.apache.commons.io.FileUtils;

/**
 * Digs a whole chain in the recorded Hub through a real client, checking on the client's side of the
 * connection what ArnoldFill checks: particles, arrows, chat, and the spade trail with its own solver.
 */
public class ChainTest implements FabricClientGameTest {
    private static final String WORLD = "dianasim_test";

    final ConcurrentLinkedQueue<Packet<?>> received = new ConcurrentLinkedQueue<>();
    ClientGameTestContext context;

    @Override
    public void runTest(ClientGameTestContext testContext) {
        String only = System.getProperty("dianasim.only");
        if (only != null && !only.equals(getClass().getSimpleName())) return;
        context = testContext;
        // Every test starts from the default loadout, not what the last run saved.
        FileUtils.deleteQuietly(FabricLoader.getInstance().getGameDir().resolve("dianasim-players").toFile());
        context.runOnClient(mc -> {
            Path world = mc.getLevelSource().getBaseDir().resolve(WORLD);
            FileUtils.deleteQuietly(world.toFile());
            try {
                FileUtils.copyDirectory(new File(System.getProperty("dianasim.template")), world.toFile());
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            mc.createWorldOpenFlows().openWorld(WORLD, () -> {
                throw new AssertionError("the recorded Hub did not open");
            });
        });
        context.waitFor(mc -> mc.level != null && mc.player != null && mc.getSingleplayerServer() != null, 2400);
        context.runOnClient(mc -> mc.getConnection().getConnection().channel.pipeline()
            .addBefore("packet_handler", "dianasim_test", new ChannelInboundHandlerAdapter() {
                @Override
                public void channelRead(ChannelHandlerContext ctx, Object message) {
                    if (message instanceof Packet<?> packet) received.add(packet);
                    ctx.fireChannelRead(message);
                }
            }));
        context.waitTicks(60);

        SimPlayer.cocoonChance = 0;
        // A Gaia throwing the player up would move the eye between the click and the trail check.
        SimMob.specials = false;
        checks();

        Thread server = context.computeOnClient(mc -> mc.getSingleplayerServer().getRunningThread());
        context.runOnClient(mc -> mc.disconnectFromWorld(Component.literal("done")));
        context.waitFor(mc -> mc.level == null && !server.isAlive(), 1200);
        context.setScreen(TitleScreen::new);
    }

    void checks() {
        hubIsRecognised();
        warpsHaveGround();
        if (Sbo.PRESENT) sboIsInTheHub();
        mobsHaveTheirSkins();
        wholeChain();
        mobOdds();
        dyingLosesTheChain();
        ranOutChain();
        lobbySwap();
    }

    /** The player-shaped mobs in a row in front of the camera, for a look at their skins. */
    private void mobsHaveTheirSkins() {
        command("warp hub");
        context.waitTicks(40);
        List<Integer> ids = onServer(player -> {
            player.setYRot(180);
            player.setXRot(10);
            List<Integer> made = new ArrayList<>();
            SimMob.Kind[] kinds = {SimMob.Kind.STRANDED_NYMPH, SimMob.Kind.HARPY, SimMob.Kind.MINOTAUR, SimMob.Kind.MINOS_CHAMPION,
                SimMob.Kind.MINOS_INQUISITOR, SimMob.Kind.MANTICORE};
            for (int i = 0; i < kinds.length; i++) {
                double x = player.getX() - 5 + 2 * i;
                double z = player.getZ() - 4;
                // Standing room near the player's height: two free blocks on something solid.
                var level = player.level();
                for (int dy = 3; dy >= -3; dy--) {
                    BlockPos feet = BlockPos.containing(x, player.getY() + dy, z);
                    if (level.getBlockState(feet).isAir() && level.getBlockState(feet.above()).isAir()
                        && level.getBlockState(feet.below()).isSolid()) {
                        made.add(dev.dianasim.TestMobs.foreign(player, kinds[i], new Vec3(x, feet.getY(), z)));
                        break;
                    }
                }
            }
            return made;
        });
        context.runOnClient(mc -> {
            mc.player.setYRot(180);
            mc.player.setXRot(10);
        });
        context.waitTicks(60);
        context.takeScreenshot("mob_skins");
        check(ids.size() >= 3, "mobs made: " + ids);
        command("sim clear");
        context.waitTicks(5);
    }

    void sboIsInTheHub() {
        context.waitTicks(40);
        check(context.computeOnClient(mc -> Sbo.inHub() && Sbo.inSkyblock() && Sbo.hasSpade()), "SBO does not think it is in the Hub with a spade");
    }

    private void hubIsRecognised() {
        check(areaShown(), "no Area: Hub in the tab list");
        received.clear();
        context.waitTicks(40);
        long pings = received.stream().filter(p -> p instanceof ClientboundPingPacket ping && ping.getId() != 0).count();
        check(pings >= 35 && pings <= 45, "pings in 40 ticks: " + pings);
    }

    private boolean areaShown() {
        return context.computeOnClient(mc -> mc.getConnection().getOnlinePlayers().stream().anyMatch(p ->
            p.getTabListDisplayName() != null && p.getTabListDisplayName().getString().equals("Area: Hub")));
    }

    private void warpsHaveGround() {
        context.waitFor(mc -> mc.gui.screen() == null, 1200);
        for (Warp warp : Warp.values()) {
            command("warp " + warp.name().toLowerCase(Locale.ROOT));
            context.waitTicks(60);
            if (warp == Warp.HUB || warp == Warp.CASTLE) context.takeScreenshot(warp.name().toLowerCase(Locale.ROOT));
            Vec3 at = onServer(player -> player.onGround() ? player.position() : null);
            check(at != null && Math.abs(at.y - warp.y) < 6, "warp " + warp + " ended at " + at);
        }
    }

    private void wholeChain() {
        context.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(1));
        Chain first = onServer(player -> SimPlayer.of(player).chains().get(0));
        check(first.type() == BurrowType.START, "a fresh burrow is not a Start");

        Chain chain = first;
        for (int step = 1; step <= Chain.LENGTH; step++) {
            BlockPos burrow = chain.pos();
            BurrowType type = chain.type();
            standNextTo(burrow);
            received.clear();
            context.waitTicks(45);
            check(shows(burrow, type), step + ": no " + type + " particles at " + burrow);
            if (Sbo.PRESENT) {
                String marked = context.computeOnClient(mc -> Sbo.waypoint("burrow", burrow));
                check(marked != null && marked.equalsIgnoreCase(type.name()), step + ": SBO marks " + marked + " instead of " + type);
            }

            received.clear();
            dig(burrow);
            if (type != BurrowType.START) {
                check(chat().stream().anyMatch(l -> l.contains("§eYou dug out")), step + ": nothing dug out: " + chat());
                if (type == BurrowType.MOB) {
                    dig(burrow);
                    check(chat().stream().anyMatch(l -> l.contains("Defeat all the burrow defenders")), step + ": dug past a live mob");
                    onServer(player -> {
                        SimPlayer.of(player).active().mobs().forEach(m -> m.entity().kill(player.level()));
                        return true;
                    });
                }
                received.clear();
                dig(burrow);
            }
            check(particles(ParticleTypes.LARGE_SMOKE).stream().anyMatch(p -> block(p).equals(burrow)), step + ": no smoke");
            check(context.computeOnClient(mc -> mc.level.getBlockState(burrow).is(Blocks.GRASS_BLOCK)), step + ": the grass is gone");
            if (step == Chain.LENGTH) {
                check(chat().contains("§eYou finished the Griffin burrow chain! §7(10/10)"), "chain not finished: " + chat());
                check(onServer(player -> SimPlayer.of(player).active() == null), "the finished chain is still active");
                break;
            }
            check(chat().contains("§eYou dug out a Griffin Burrow! §7(" + step + "/10)"), step + ": not counted: " + chat());

            chain = onServer(player -> SimPlayer.of(player).active());
            BlockPos next = chain.pos();
            context.waitTicks(10);
            arrowPointsAt(burrow, next);
            spadePointsAt(next, step);
            if (Sbo.PRESENT) {
                check(context.computeOnClient(mc -> Sbo.waypoint("guess", next) != null || Sbo.waypoint("arrow", next) != null
                    || Sbo.waypoint("burrow", next) != null), step + ": SBO has no guess at " + next);
            }
        }
    }

    private void arrowPointsAt(BlockPos from, BlockPos to) {
        List<ClientboundLevelParticlesPacket> dust = particles(ParticleTypes.DUST);
        Set<Vec3> points = dust.stream().map(p -> new Vec3(p.getX(), p.getY(), p.getZ())).collect(Collectors.toSet());
        check(points.size() == 22, "arrow points: " + points.size());
        Vec3 start = new Vec3(from.getX() + 0.5, from.getY() + 2, from.getZ() + 0.5);
        Vec3 direction = Vec3.atLowerCornerOf(to.subtract(from)).normalize();
        for (int i = 0; i < 20; i++) {
            Vec3 expected = start.add(direction.scale(i * 0.1));
            check(points.stream().anyMatch(p -> p.closerThan(expected, 0.005)), "no arrow point " + i);
        }
        double distance = Math.sqrt(from.distSqr(to));
        ClientboundLevelParticlesPacket p = dust.get(0);
        boolean inRange = p.getXDist() == 0 && p.getYDist() == 128 ? distance <= 117
            : p.getXDist() == 255 && p.getYDist() == 255 ? distance >= 112 && distance <= 282
            : p.getXDist() == 255 && p.getYDist() == 0 && distance >= 281 && distance <= 600;
        check(inRange, "wrong arrow colour for " + distance);
        check(p.getCount() == 0 && p.getMaxSpeed() == 1, "arrow particle numbers");
    }

    private void spadePointsAt(BlockPos burrow, int step) {
        context.waitTicks(60); // cooldown
        Vec3 look = context.computeOnClient(mc -> {
            mc.player.setYRot(37.3f * step);
            mc.player.setXRot(-12.5f + step * 3);
            double y = Math.toRadians(mc.player.getYRot());
            double x = Math.toRadians(mc.player.getXRot());
            return new Vec3(-Math.sin(y) * Math.cos(x), -Math.sin(x), Math.cos(y) * Math.cos(x));
        });
        context.waitTicks(3);
        received.clear();
        context.runOnClient(mc -> mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND));
        context.waitTicks(35);
        List<Vec3> points = new ArrayList<>();
        for (ClientboundLevelParticlesPacket p : particles(ParticleTypes.DRIPPING_LAVA)) {
            if (p.getMaxSpeed() == -0.5f && p.getCount() == 2) points.add(new Vec3(p.getX(), p.getY(), p.getZ()));
        }
        check(points.size() >= 10, "trail points: " + points.size());
        Vec3 eye = context.computeOnClient(mc -> mc.player.getEyePosition());
        check(points.get(0).closerThan(eye.add(look), 0.001), "the trail starts at " + points.get(0) + ", eye " + eye);
        for (int size : new int[] {2, 4, points.size()}) {
            BlockPos solved = ClientSolver.solve(look, points.subList(0, size), pos -> true);
            // Two points can fit a block beside it just as well; from a few on it has to be the one.
            if (size > 2) check(burrow.equals(solved), "from " + size + " points: " + solved + " instead of " + burrow);
        }
    }

    private void mobOdds() {
        Random random = new Random();
        int hunters = 0;
        for (int i = 0; i < 10_000; i++) {
            if (SimMob.Kind.roll(random, dev.dianasim.Griffin.MYTHIC, 55) == SimMob.Kind.MINOS_HUNTER) hunters++;
        }
        check(hunters > 1_550 && hunters < 1_930, "Minos Hunters in 10000 mobs: " + hunters);
        for (int i = 0; i < 1_000; i++) {
            SimMob.Kind kind = SimMob.Kind.roll(random, dev.dianasim.Griffin.COMMON, 55);
            check(kind == SimMob.Kind.MINOS_HUNTER || kind == SimMob.Kind.SIAMESE_LYNXES, "a Common Griffin dug out " + kind);
        }
    }

    /** Digs a fresh Start burrow and returns the next burrow of its chain. */
    private BlockPos startChain() {
        BlockPos start = onServer(player -> SimPlayer.of(player).chains().stream()
            .filter(c -> c.step() == 0).findFirst().orElseThrow().pos());
        standNextTo(start);
        dig(start);
        return onServer(player -> SimPlayer.of(player).active().pos());
    }

    private void dyingLosesTheChain() {
        Chain chain = null;
        for (int i = 0; chain == null || chain.type() != BurrowType.MOB; i++) {
            check(i < 7, "seven chains without a mob");
            startChain();
            chain = onServer(player -> SimPlayer.of(player).active());
        }
        standNextTo(chain.pos());
        dig(chain.pos());
        Chain lost = chain;
        received.clear();
        onServer(player -> {
            var source = player.level().damageSources().mobAttack(lost.mobs().get(0).entity());
            return dev.dianasim.Combat.hurt(player, source, dev.dianasim.Hit.exact(1e9));
        });
        context.waitTicks(5);
        check(chat().stream().anyMatch(l -> l.matches("^§c ☠ §7You .+$")), "no death line: " + chat());
        check(onServer(player -> player.isAlive() && !SimPlayer.of(player).chains().contains(lost)
            && SimPlayer.of(player).chains().size() == 7), "the chain survived the death");
    }

    /** The spade shows where the next burrow was once, and the nearest one after that. */
    private void ranOutChain() {
        BlockPos old = startChain();
        command("sim expire");
        context.waitTicks(5);
        check(onServer(player -> SimPlayer.of(player).chains().stream().noneMatch(c -> c.pos().equals(old))), "it did not run out");
        spadePointsAt(old, 1);
        BlockPos nearest = onServer(player -> SimPlayer.of(player).chains().stream().map(Chain::pos)
            .min(Comparator.comparingDouble(p -> p.distToCenterSqr(player.position()))).orElseThrow());
        spadePointsAt(nearest, 2);
    }

    private void lobbySwap() {
        var before = context.computeOnClient(mc -> mc.level);
        command("sim lobby");
        context.waitTicks(60);
        check(context.computeOnClient(mc -> mc.level != before && mc.level.dimension() == Level.OVERWORLD),
            "no new world after a lobby swap");
        check(areaShown(), "no Area: Hub after a lobby swap");
    }

    void standNextTo(BlockPos burrow) {
        onServer(player -> {
            player.setNoGravity(true); // there may be a drop beside it
            player.teleportTo(player.level(), burrow.getX() + 0.5, burrow.getY() + 1, burrow.getZ() + 0.5, Set.of(), 0, 60, true);
            SimPlayer.of(player).heal();
            return true;
        });
        context.waitTicks(10);
    }

    void dig(BlockPos pos) {
        context.waitTicks(8);
        context.runOnClient(mc -> {
            mc.gameMode.startDestroyBlock(pos, Direction.UP);
            mc.gameMode.stopDestroyBlock();
        });
        context.waitTicks(5);
    }

    private boolean shows(BlockPos pos, BurrowType type) {
        return switch (type) {
            case START -> has(pos, ParticleTypes.ENCHANTED_HIT, 4, 0.01f, 0.5f, 0.1f);
            case MOB -> has(pos, ParticleTypes.CRIT, 3, 0.01f, 0.5f, 0.1f);
            case TREASURE -> has(pos, ParticleTypes.DRIPPING_LAVA, 2, 0.01f, 0.35f, 0.1f);
        } && has(pos, ParticleTypes.ENCHANT, 5, 0.05f, 0.5f, 0.4f) && has(pos, ParticleTypes.CRIT, 1, 0f, 0.05f, 0f);
    }

    private boolean has(BlockPos pos, ParticleType<?> type, int count, float speed, float side, float up) {
        return particles(type).stream().anyMatch(p -> block(p).equals(pos) && p.getCount() == count && p.getMaxSpeed() == speed
            && p.getXDist() == side && p.getYDist() == up && p.getZDist() == side);
    }

    private static BlockPos block(ClientboundLevelParticlesPacket p) {
        return BlockPos.containing(p.getX(), p.getY(), p.getZ()).below();
    }

    private List<ClientboundLevelParticlesPacket> particles(ParticleType<?> type) {
        List<ClientboundLevelParticlesPacket> found = new ArrayList<>();
        for (Packet<?> packet : received) {
            if (packet instanceof ClientboundLevelParticlesPacket p && p.getParticle().getType() == type) found.add(p);
        }
        return found;
    }

    private List<String> chat() {
        List<String> lines = new ArrayList<>();
        for (Packet<?> packet : received) {
            if (packet instanceof ClientboundSystemChatPacket p) lines.add(p.content().getString());
        }
        return lines;
    }

    void command(String command) {
        context.runOnClient(mc -> mc.getConnection().sendCommand(command));
    }

    /** Waited for by ticking: client and server run in lockstep here, so blocking on it would hang. */
    <T> T onServer(Function<ServerPlayer, T> action) {
        CompletableFuture<T> result = context.computeOnClient(mc -> {
            var server = mc.getSingleplayerServer();
            return server.submit(() -> action.apply(server.getPlayerList().getPlayers().get(0)));
        });
        context.waitFor(mc -> result.isDone(), 200);
        return result.join();
    }

    static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }
}
