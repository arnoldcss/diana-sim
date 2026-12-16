package dev.dianasim.test;

import dev.dianasim.Teleports;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Where the Aspect of the Void lands, without a client: {@code gradlew runGameTest}. */
public class TeleportTest {
    private static final BlockPos TARGET = new BlockPos(5, 1, 5);
    private static final Vec3 EYE = new Vec3(1.5, 4.5, 1.5);

    @GameTest
    public void etherwarpLandsOnTheBlock(GameTestHelper helper) {
        helper.setBlock(TARGET, Blocks.STONE);
        expect(helper, ether(helper), helper.absolutePos(TARGET).above());
        helper.succeed();
    }

    @GameTest
    public void etherwarpPassesPlantsAndHeads(GameTestHelper helper) {
        helper.setBlock(TARGET, Blocks.STONE);
        helper.setBlock(new BlockPos(3, 2, 3), Blocks.SHORT_GRASS);
        helper.setBlock(new BlockPos(3, 3, 3), Blocks.SKELETON_SKULL);
        expect(helper, ether(helper), helper.absolutePos(TARGET).above());
        helper.succeed();
    }

    @GameTest
    public void etherwarpStandsTwoUpOnAFence(GameTestHelper helper) {
        helper.setBlock(TARGET, Blocks.OAK_FENCE);
        expect(helper, ether(helper), helper.absolutePos(TARGET).above(2));
        helper.succeed();
    }

    @GameTest
    public void etherwarpNeedsRoom(GameTestHelper helper) {
        helper.setBlock(TARGET, Blocks.STONE);
        for (Block blocker : new Block[] {Blocks.STONE, Blocks.SKELETON_SKULL}) {
            helper.setBlock(TARGET.above(2), blocker);
            check(helper, ether(helper) == null, "landed under " + blocker);
        }
        helper.succeed();
    }

    @GameTest
    public void etherwarpHasARange(GameTestHelper helper) {
        helper.setBlock(TARGET, Blocks.STONE);
        Vec3 eye = helper.absoluteVec(EYE);
        Vec3 look = Vec3.atCenterOf(helper.absolutePos(TARGET)).subtract(eye).normalize();
        check(helper, Teleports.ether(helper.getLevel(), eye, look, 3) == null, "landed beyond its range");
        helper.succeed();
    }

    @GameTest
    public void transmissionStopsAtAWall(GameTestHelper helper) {
        for (int y = 1; y <= 4; y++) for (int z = 0; z <= 4; z++) helper.setBlock(new BlockPos(6, y, z), Blocks.STONE);
        Vec3 eye = helper.absoluteVec(new Vec3(1.5, 3.62, 2.5));
        Vec3 look = helper.absoluteVec(new Vec3(2.5, 3.62, 2.5)).subtract(eye);
        Vec3 landed = Teleports.instant(helper.getLevel(), eye, look, 12);
        check(helper, landed != null, "did not go anywhere");
        expect(helper, landed, helper.absolutePos(new BlockPos(5, 2, 2)));
        check(helper, landed.equals(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(5, 2, 2)))), "not in the middle of a block: " + landed);
        helper.succeed();
    }

    @GameTest
    public void transmissionNeedsSpaceInFront(GameTestHelper helper) {
        for (int y = 1; y <= 4; y++) helper.setBlock(new BlockPos(2, y, 2), Blocks.STONE);
        Vec3 eye = helper.absoluteVec(new Vec3(1.5, 3.62, 2.5));
        Vec3 look = helper.absoluteVec(new Vec3(2.5, 3.62, 2.5)).subtract(eye);
        check(helper, Teleports.instant(helper.getLevel(), eye, look, 12) == null, "went into the wall");
        helper.succeed();
    }

    private static Vec3 ether(GameTestHelper helper) {
        Vec3 eye = helper.absoluteVec(EYE);
        Vec3 look = Vec3.atCenterOf(helper.absolutePos(TARGET)).subtract(eye).normalize();
        return Teleports.ether(helper.getLevel(), eye, look, 61);
    }

    private static void expect(GameTestHelper helper, Vec3 landed, BlockPos feet) {
        check(helper, landed != null && BlockPos.containing(landed).equals(feet), "landed at " + landed + " instead of " + feet);
    }

    private static void check(GameTestHelper helper, boolean ok, String what) {
        if (!ok) throw helper.assertionException(Component.literal(what));
    }
}
