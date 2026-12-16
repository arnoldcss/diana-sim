package dev.dianasim.test;

import dev.dianasim.BurrowType;
import dev.dianasim.Chain;
import dev.dianasim.SimMob;
import dev.dianasim.SimPlayer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** What SBO draws for mobs you dug out, its burrow rate, and how it saves pet swaps. Needs {@code -Psbo}. */
public class SboTest extends ChainTest {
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
        BlockPos spot = freeSpot();
        rateWithoutProfile(spot);
        command("sim profile");
        harpy(spot);
        preview();
        lynxes(spot);
        othersMobs();
        petSwaps();
        burrowRate();
    }

    /** Grass a burrow was on. */
    private BlockPos freeSpot() {
        BlockPos start = onServer(player -> SimPlayer.of(player).chains().stream()
            .filter(c -> c.type() == BurrowType.START).map(Chain::pos).findFirst().orElseThrow());
        standNextTo(start);
        dig(start);
        return start;
    }

    /** SBO doesn't know the profile yet, digging has to be enough. */
    private void rateWithoutProfile(BlockPos spot) {
        context.runOnClient(mc -> Sbo.showBurrowRate(false));
        for (int i = 0; i < 18; i++) { // Even, a treasure takes two digs
            standNextTo(spot);
            command("sim burrow treasure");
            context.waitTicks(40);
            dig(spot);
            context.waitTicks(20);
        }
        context.takeScreenshot("burrow-rate-digging");
        check(context.computeOnClient(mc -> Sbo.burrowRate()) != null, "no burrow rate without a profile");
    }

    /** The look of the box, in the settings and on a mob. */
    private void preview() {
        context.getInput().resizeWindow(1920, 1080);
        for (String[] look : new String[][] {{"FILLED_OUTLINE", "NEAREST"}, {"OUTLINE", "OFF"}, {"CORNERS", "ALL"}, {"FILLED_OUTLINE", "NEAREST"}}) {
            context.runOnClient(mc -> {
                Sbo.highlight(look[0], look[1]);
                Sbo.openHighlightSettings();
            });
            context.waitTicks(40);
            context.takeScreenshot("preview-" + look[0].toLowerCase());
            context.runOnClient(mc -> mc.gui.setScreen(null));
            context.waitTicks(5);
        }
        context.getInput().resizeWindow(854, 480);
    }

    /** Behind a wall and back: the box has to follow within a tick or two. */
    private void wall(int body) {
        Consumer<Boolean> build = up -> onServer(player -> {
            var mob = player.level().getEntity(body);
            Vec3 middle = player.getEyePosition().lerp(mob.getEyePosition(), 0.5);
            for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(middle).offset(-1, -3, -1), BlockPos.containing(middle).offset(1, 2, 1))) {
                var state = player.level().getBlockState(pos);
                if (up && state.isAir()) player.level().setBlock(pos.immutable(), Blocks.BARREL.defaultBlockState(), 2);
                if (!up && state.is(Blocks.BARREL)) player.level().setBlock(pos.immutable(), Blocks.AIR.defaultBlockState(), 2);
            }
            return true;
        });
        build.accept(true);
        context.waitTicks(3);
        context.takeScreenshot("bright-behind-a-wall");
        check(shown().isEmpty(), "a mob behind a wall has a box");
        build.accept(false);
        context.waitTicks(3);
        check(shown().equals(List.of(body)), "no box after the wall is gone");
    }

    /** Digs out a mob at the spot and returns its bodies, held in place so that the test can look at them. */
    private List<Integer> digOut(BlockPos spot, String mob) {
        standNextTo(spot);
        command("sim burrow mob");
        command("sim next " + mob);
        context.waitTicks(5);
        dig(spot);
        List<Integer> bodies = onServer(player -> {
            List<SimMob> mobs = SimPlayer.of(player).active().mobs();
            mobs.forEach(m -> m.freeze());
            return mobs.stream().map(m -> m.entity().getId()).toList();
        });
        check(!bodies.isEmpty(), "no " + mob);
        context.waitTicks(25);
        return bodies;
    }

    /** Away from the mob with nothing in between, looking at it. */
    void lookAt(int body, double distance, double up) {
        onServer(player -> {
            var mob = player.level().getEntity(body);
            Vec3 target = mob.getEyePosition();
            for (int turn = 0; turn < 16; turn++) {
                double angle = Math.PI * turn / 8;
                Vec3 at = mob.position().add(Math.cos(angle) * distance, up, Math.sin(angle) * distance);
                Vec3 eye = at.add(0, player.getEyeHeight(), 0);
                var hit = player.level().clip(new ClipContext(eye, target, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
                if (hit.getType() != HitResult.Type.MISS || !player.level().noCollision(player.getDimensions(player.getPose()).makeBoundingBox(at))) continue;
                Vec3 look = target.subtract(eye);
                float yaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z));
                float pitch = (float) -Math.toDegrees(Math.atan2(look.y, look.horizontalDistance()));
                player.teleportTo(player.level(), at.x, at.y, at.z, Set.of(), yaw, pitch, true);
                return true;
            }
            throw new AssertionError("no clear view of the mob");
        });
        context.waitTicks(15);
    }

    private void finish(BlockPos spot) {
        onServer(player -> {
            SimPlayer.of(player).active().mobs().forEach(m -> m.entity().kill(player.level()));
            return true;
        });
        context.waitTicks(10);
        command("sim clear");
        context.waitTicks(20);
        check(shown().isEmpty(), "a dead mob still has a box: " + shown());
    }

    /** The bodies of the mobs with a box. A name stand is made right after its mob here, as on Hypixel. */
    private List<Integer> shown() {
        return context.computeOnClient(mc -> Sbo.brightMobs().stream().map(stand -> stand - 1).toList());
    }

    private void harpy(BlockPos spot) {
        List<Integer> harpy = digOut(spot, "Harpy");
        lookAt(harpy.get(0), 5, 2);
        context.takeScreenshot("bright-harpy");
        check(shown().equals(harpy), "the harpy has no box: " + shown() + " instead of " + harpy + context.computeOnClient(mc -> Sbo.state()));
        wall(harpy.get(0));
        context.runOnClient(mc -> Sbo.highlight("CORNERS", "OFF"));
        context.waitTicks(3);
        context.takeScreenshot("bright-harpy-corners");
        context.runOnClient(mc -> Sbo.highlight("FILLED_OUTLINE", "NEAREST"));
        onServer(player -> {
            Mob mob = (Mob) player.level().getEntity(harpy.get(0));
            mob.setNoGravity(true);
            // As high as nothing is in between, the burrow may be under a tree
            for (int up = 14; up > 0; up--) {
                Vec3 at = mob.position().add(0, up, 0);
                var hit = player.level().clip(new ClipContext(player.getEyePosition(), at.add(0, 1, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
                if (hit.getType() != HitResult.Type.MISS) continue;
                mob.teleportTo(at.x, at.y, at.z);
                break;
            }
            return true;
        });
        context.waitTicks(20);
        check(shown().equals(harpy), "a harpy in the air lost its box");
        context.takeScreenshot("bright-harpy-above");
        finish(spot);
    }

    private void lynxes(BlockPos spot) {
        List<Integer> lynxes = digOut(spot, "Siamese Lynxes");
        check(lynxes.size() == 2, "lynxes: " + lynxes);
        lookAt(lynxes.get(0), 5, 2);
        check(shown().equals(List.of(lynxes.get(0))), "the black lynx is first: " + shown() + " of " + lynxes);
        context.takeScreenshot("bright-lynx");
        for (int turn = 0; turn < 4; turn++) {
            int hurt = lynxes.get(turn % 2);
            onServer(player -> {
                Mob mob = (Mob) player.level().getEntity(hurt);
                return dev.dianasim.Combat.hurt(mob, player.level().damageSources().playerAttack(player), dev.dianasim.Hit.exact(1000));
            });
            context.waitTicks(8);
            int next = lynxes.get((turn + 1) % 2);
            check(shown().equals(List.of(next)), "after hit " + (turn + 1) + ": " + shown() + " instead of " + next + " of " + lynxes);
        }
        finish(spot);
    }

    private void othersMobs() {
        command("sim mob Harpy");
        context.waitTicks(40);
        check(shown().isEmpty(), "someone else's harpy has a box");
        command("sim share Minos Inquisitor");
        context.waitTicks(40);
        int rare = onServer(player -> {
            SimMob mob = player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(300)).stream()
                .map(SimMob::of).filter(m -> m != null && m.title().contains("Inquisitor")).findFirst().orElseThrow();
            mob.freeze();
            // A party standing in it
            for (int i = 0; i < 6; i++) {
                var friend = EntityTypes.MANNEQUIN.create(player.level(), EntitySpawnReason.COMMAND);
                friend.snapTo(mob.entity().getX() + Math.cos(i) * 0.7, mob.entity().getY(), mob.entity().getZ() + Math.sin(i) * 0.7, i * 60, 0);
                player.level().addFreshEntity(friend);
            }
            return mob.entity().getId();
        });
        lookAt(rare, 6, 1);
        context.takeScreenshot("bright-inquisitor-in-a-crowd");
        check(shown().contains(rare), "a shared Inquisitor has no box: " + shown() + " instead of " + rare + context.computeOnClient(mc -> Sbo.state()));
        command("sim clear");
        context.waitTicks(30);
    }

    /** Autopet swaps twice per mob, and the file must not be written on the spot each time. */
    private void petSwaps() {
        Path file = FabricLoader.getInstance().getGameDir().resolve(".sbo/active-pet.json");
        try {
            context.waitTicks(80);
            Files.deleteIfExists(file);
            say("§cAutopet §eequipped your §7[Lvl 100] §6Griffin§e! §a§lVIEW RULE");
            context.waitTicks(5);
            check(!Files.exists(file), "a pet swap was written right away");
            say("§cAutopet §eequipped your §7[Lvl 200] §6Golden Dragon§e! §a§lVIEW RULE");
            for (int i = 0; i < 400 && !Files.exists(file); i++) {
                context.waitTick();
                Thread.sleep(20);
            }
            check(Files.exists(file), "the pet swap was never written");
            String saved = Files.readString(file);
            check(saved.contains("GOLDEN_DRAGON") && !saved.contains("GRIFFIN"), "not the last pet: " + saved);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (InterruptedException e) {
            throw new AssertionError(e);
        }
    }

    private void burrowRate() {
        context.runOnClient(mc -> {
            long at = System.currentTimeMillis() + 3_600_000;
            // Ten a minute for 40 minutes, then six
            for (int i = 0; i < 400; i++) Sbo.track(1, at += 6_000);
            for (int i = 0; i < 33; i++) Sbo.track(1, at += 10_000);
            Sbo.showBurrowRate(false);
        });
        context.waitTicks(20);
        context.takeScreenshot("burrow-rate");
        String after = context.computeOnClient(mc -> Sbo.burrowRate());
        check(after.matches("recent=3[4-8]\\d event=5\\d\\d"), "burrow rate: " + after);
        context.runOnClient(mc -> Sbo.showBurrowRate(true));
        context.waitTicks(20);
        context.takeScreenshot("burrow-rate-legacy");
    }

    private void say(String line) {
        onServer(player -> {
            player.sendSystemMessage(Component.literal(line));
            return true;
        });
    }
}
