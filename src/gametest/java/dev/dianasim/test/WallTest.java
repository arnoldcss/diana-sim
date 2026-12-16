package dev.dianasim.test;

import dev.dianasim.SimMob;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** A short look at a box half behind a wall. Needs {@code -Psbo}, run it alone with {@code -Ponly=WallTest}. */
public class WallTest extends SboTest {
    @Override
    void checks() {
        if (!Sbo.PRESENT) return;
        context.waitFor(mc -> mc.gui.screen() == null, 1200);
        sboIsInTheHub();
        context.runOnClient(mc -> {
            Sbo.highlightEverything();
            Sbo.hideLootTracker();
        });
        command("sim share Minos Inquisitor");
        context.waitTicks(40);
        int mob = onServer(player -> {
            Mob body = player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(300)).stream()
                .filter(m -> SimMob.of(m) != null && SimMob.of(m).title().contains("Inquisitor")).findFirst().orElseThrow();
            body.setNoAi(true);
            return body.getId();
        });
        lookAt(mob, 6, 1);
        context.takeScreenshot("wall-none");
        onServer(player -> {
            // A wall one block before the mob that ends in the middle of it
            Vec3 at = player.level().getEntity(mob).position();
            Vec3 to = player.position().subtract(at).multiply(1, 0, 1).normalize();
            Vec3 side = new Vec3(-to.z, 0, to.x);
            for (double out = 1; out <= 3; out += 0.5) for (int up = 0; up < 3; up++) {
                BlockPos pos = BlockPos.containing(at.add(to.scale(1.6)).add(side.scale(out)).add(0, up, 0));
                player.level().setBlock(pos, Blocks.STONE_BRICKS.defaultBlockState(), 2);
            }
            return true;
        });
        context.waitTicks(5);
        context.takeScreenshot("wall-half");
    }
}
