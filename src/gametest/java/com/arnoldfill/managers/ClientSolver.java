package com.arnoldfill.managers;

import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/** Opens ArnoldFill's package-private spade solver to the test. */
public final class ClientSolver {
    private ClientSolver() {}

    /** The block the trail ends on, or null when the solver finds none that fits exactly. */
    public static BlockPos solve(Vec3 look, List<Vec3> points, Predicate<BlockPos> canHold) {
        SpadeCurve.Fit fit = new SpadeCurve(points.get(0), look).solve(points, canHold);
        return fit == null || fit.error() > SpadeCurve.MAX_ERROR ? null : fit.block();
    }
}
