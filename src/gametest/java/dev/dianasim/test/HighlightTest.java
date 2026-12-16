package dev.dianasim.test;

import com.mojang.authlib.GameProfile;
import dev.dianasim.BurrowType;
import dev.dianasim.Chain;
import dev.dianasim.SimMob;
import dev.dianasim.SimPlayer;
import dev.dianasim.TestMobs;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.CameraType;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Whose mobs Bright Highlight draws a box for, around what, and where. Needs {@code -Psbo}, run it with {@code -Ponly=HighlightTest}. */
public class HighlightTest extends SboTest {
    private static final SimMob.Kind HARPY = SimMob.Kind.HARPY;
    private final List<String> wrong = new ArrayList<>();

    @Override
    void checks() {
        if (!Sbo.PRESENT) return;
        context.waitFor(mc -> mc.gui.screen() == null, 1200);
        sboIsInTheHub();
        context.runOnClient(mc -> {
            mc.player.getInventory().setSelectedSlot(1);
            Sbo.highlightEverything();
            Sbo.hideLootTracker();
        });
        command("sim profile");
        BlockPos spot = onServer(player -> SimPlayer.of(player).chains().stream()
            .filter(c -> c.type() == BurrowType.START).map(Chain::pos).findFirst().orElseThrow());
        standNextTo(spot);
        dig(spot);

        step("lynxes", spot, () -> {
            List<Integer> mine = digOut(spot, "Siamese Lynxes", null);
            expect("both lynxes, on the cats", mine);
        });
        step("harpy next to a foreign one", spot, () -> {
            List<Integer> mine = digOut(spot, "Harpy", new Vec3(5, 0, 0));
            expect("only my harpy", mine);
        });
        step("two harpies in one place", spot, () -> {
            digOut(spot, "Harpy", new Vec3(1, 0, 0));
            expect("no box when they can't be told apart", List.of());
        });
        step("death", spot, () -> {
            List<Integer> mine = digOut(spot, "Harpy", null);
            expect("my harpy", mine);
            kill();
            context.waitTicks(30);
            int own = context.computeOnClient(mc -> Sbo.ownMobs());
            expect("no box on a dead mob", List.of());
            report(own == 0, "a dead mob is forgotten: " + own + " left");
        });
        step("cocoon", spot, () -> {
            List<Integer> mine = digOut(spot, "Harpy", null);
            expect("my harpy before the cocoon", mine);
            onServer(player -> TestMobs.foreign(player, HARPY, Vec3.atBottomCenterOf(spot.above()).add(2, 0, 0)));
            context.waitTicks(10);
            command("sim cocoon");
            context.waitTicks(5);
            kill();
            context.waitTicks(60);
            expect("not the harpy that was already there", List.of());
            context.waitTicks(180);
            List<Integer> hatched = onServer(player -> SimPlayer.of(player).active().mobs().stream()
                .filter(m -> m.entity().isAlive()).map(m -> m.entity().getId()).toList());
            report(hatched.size() == 1, "hatched: " + hatched);
            expect("the hatched harpy", hatched);
        });
        step("inquisitor next to a foreign one", spot, () -> {
            List<Integer> mine = digOut(spot, "Minos Inquisitor", new Vec3(5, 0, 0));
            expectOwnRare("only my inquisitor", mine);
        });
        step("inquisitor where one already was", spot, () -> {
            List<Integer> mine = digOut(spot, "Minos Inquisitor", new Vec3(1, 0, 0));
            expectOwnRare("not the one from before the dig", mine);
        });
        step("two inquisitors in one place", spot, () -> {
            digOut(spot, "Minos Inquisitor", new Vec3(1, 0, 0), true);
            expectOwnRare("no own inquisitor when they can't be told apart", List.of());
        });
        step("inquisitor cocoon", spot, () -> {
            List<Integer> mine = digOut(spot, "Minos Inquisitor", null);
            expectOwnRare("my inquisitor before the cocoon", mine);
            command("sim cocoon");
            context.waitTicks(5);
            kill();
            context.waitTicks(240);
            List<Integer> hatched = onServer(player -> SimPlayer.of(player).active().mobs().stream()
                .filter(m -> m.entity().isAlive()).map(m -> m.entity().getId()).toList());
            report(hatched.size() == 1, "hatched: " + hatched);
            expectOwnRare("the hatched inquisitor", hatched);
        });
        step("king", spot, () -> {
            int king = onServer(player -> TestMobs.named(player, "§5§l12 Hits", Vec3.atBottomCenterOf(spot.above()).add(3, 0, 0)));
            context.waitTicks(20);
            expect("a plate with only hits", List.of(king));
            onServer(player -> {
                player.level().getEntity(king).discard();
                player.level().getEntity(king + 1).discard();
                return true;
            });
        });
        covered();
        tracers();
        check(wrong.isEmpty(), String.join("; ", wrong));
    }

    private void step(String name, BlockPos spot, Runnable body) {
        System.out.println("[highlight] -- " + name);
        standNextTo(spot);
        body.run();
        context.takeScreenshot("highlight-" + name.replace(' ', '-'));
        kill();
        context.waitTicks(15);
        command("sim clear");
        context.waitTicks(25);
    }

    private void report(boolean ok, String what) {
        System.out.println("[highlight] " + (ok ? "ok   " : "WRONG ") + what);
        if (!ok) wrong.add(what);
    }

    /** The boxes have to be around exactly these mobs. */
    private void expect(String what, List<Integer> bodies) {
        Map<Integer, Integer> shown = context.computeOnClient(mc -> Sbo.brightBodies());
        boolean ok = shown.size() == bodies.size() && shown.values().containsAll(bodies);
        report(ok, what + ": stand=body " + shown + ", expected bodies " + bodies + (ok ? "" : context.computeOnClient(mc -> Sbo.state())));
    }

    private void expectOwnRare(String what, List<Integer> bodies) {
        List<Integer> own = context.computeOnClient(mc -> Sbo.ownRareBodies());
        report(own.equals(bodies), what + ": " + own + ", expected " + bodies + ", boxes " + context.computeOnClient(mc -> Sbo.brightBodies())
            + "," + context.computeOnClient(mc -> Sbo.rareTiming()));
    }

    private void kill() {
        onServer(player -> {
            Chain active = SimPlayer.of(player).active();
            if (active != null) active.mobs().stream().filter(m -> m.entity().isAlive()).forEach(m -> m.entity().kill(player.level()));
            return true;
        });
    }

    /** Digs out a mob, with somebody else's of the kind showing up that far away right before it. */
    private List<Integer> digOut(BlockPos spot, String mob, Vec3 foreign) {
        return digOut(spot, mob, foreign, false);
    }

    private List<Integer> digOut(BlockPos spot, String mob, Vec3 foreign, boolean foreignAfter) {
        command("sim burrow mob");
        command("sim next " + mob);
        context.waitTicks(15);
        SimMob.Kind kind = mob.equals("Minos Inquisitor") ? SimMob.Kind.MINOS_INQUISITOR : HARPY;
        if (foreign != null && !foreignAfter) onServer(player -> TestMobs.foreign(player, kind, Vec3.atBottomCenterOf(spot.above()).add(foreign)));
        context.runOnClient(mc -> {
            mc.gameMode.startDestroyBlock(spot, Direction.UP);
            mc.gameMode.stopDestroyBlock();
        });
        if (foreignAfter) {
            context.waitTick();
            onServer(player -> TestMobs.foreign(player, kind, Vec3.atBottomCenterOf(spot.above()).add(foreign)));
        }
        context.waitTicks(3);
        List<Integer> bodies = onServer(player -> {
            List<SimMob> mobs = SimPlayer.of(player).active().mobs();
            mobs.forEach(m -> m.freeze());
            return mobs.stream().map(m -> m.entity().getId()).toList();
        });
        report(!bodies.isEmpty(), "dug out " + mob + " " + bodies);
        // The frames of the test are faster than its ticks, and SBO waits by the clock
        long until = System.nanoTime() + 1_200_000_000L;
        while (System.nanoTime() < until) context.waitTick();
        return bodies;
    }

    /** A player before a mob, in the open and with a wall before the lower half of it. */
    private void covered() {
        System.out.println("[highlight] -- covered");
        int mob = onServer(player -> TestMobs.foreign(player, SimMob.Kind.MINOS_INQUISITOR, player.position()));
        context.waitTicks(40);
        lookAt(mob, 6, 0.5);
        context.takeScreenshot("covered-1-open");
        int friend = context.computeOnClient(mc -> {
            Entity body = mc.level.getEntity(mob);
            Vec3 at = body.position().lerp(mc.player.position(), 0.3);
            RemotePlayer other = new RemotePlayer(mc.level, new GameProfile(UUID.randomUUID(), "Friend"));
            other.setId(-4711);
            other.snapTo(at.x, body.getY(), at.z, 0, 0);
            mc.level.addEntity(other);
            return other.getId();
        });
        context.waitTicks(3);
        context.takeScreenshot("covered-2-player");
        onServer(player -> {
            Vec3 at = player.level().getEntity(mob).position();
            Vec3 to = player.position().subtract(at).multiply(1, 0, 1).normalize();
            Vec3 side = new Vec3(-to.z, 0, to.x);
            for (double out = -2; out <= 2; out += 0.5) {
                player.level().setBlock(BlockPos.containing(at.add(to.scale(3.2)).add(side.scale(out)).add(0, 0.1, 0)), Blocks.STONE_BRICKS.defaultBlockState(), 2);
            }
            return true;
        });
        context.waitTicks(5);
        context.takeScreenshot("covered-3-player-and-low-wall");
        context.runOnClient(mc -> mc.level.removeEntity(friend, Entity.RemovalReason.DISCARDED));
        context.waitTicks(3);
        context.takeScreenshot("covered-4-low-wall");
        command("sim clear");
        context.waitTicks(25);
    }

    /** One mob right next to the player and one farther away: the only tracer goes to the second. */
    private void tracers() {
        System.out.println("[highlight] -- tracers");
        context.runOnClient(mc -> Sbo.highlight("OUTLINE", "NEAREST"));
        // Not the simulator's mobs, those hit and push the player away
        int far = onServer(player -> TestMobs.named(player, "§2✿ §cEmpyrean Minos Inquisitor §a80M§f/§a80M§c❤", player.position()));
        context.waitTicks(30);
        lookAt(far, 12, 1);
        onServer(player -> {
            Vec3 look = player.getLookAngle().multiply(1, 0, 1).normalize();
            Vec3 side = new Vec3(-look.z, 0, look.x);
            return TestMobs.named(player, "§2✿ §cEmpyrean Manticore §a125M§f/§a125M§c❤", player.position().add(look.scale(1.7)).add(side.scale(1.2)));
        });
        // Away from the crosshair, a line that ends in it can't be seen
        context.runOnClient(mc -> mc.player.setYRot(mc.player.getYRot() + 20));
        context.waitTicks(120); // until the titles are gone
        context.takeScreenshot("tracer-first-person");
        context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
        context.waitTicks(5);
        context.takeScreenshot("tracer-third-person");
        context.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
    }
}
