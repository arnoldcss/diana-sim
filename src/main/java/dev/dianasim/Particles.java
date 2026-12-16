package dev.dianasim;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** The particles the client reads burrows from. It compares the numbers, so they have to be exact. */
final class Particles {
    private static final double STEP_LENGTH = 1.8875;
    private static final int PIECES = 19;
    private static final int TRAIL_POINTS = 15;

    private static final int SHAFT_POINTS = 20;
    private static final double SHAFT_STEP = 0.1;
    private static final double HEAD_OFFSET = 0.08;

    private Particles() {}

    static void burrow(ServerPlayer player, BlockPos pos, BurrowType type) {
        Vec3 at = new Vec3(pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5);
        switch (type) {
            case START -> send(player, ParticleTypes.ENCHANTED_HIT, at, 0.5f, 0.1f, 0.5f, 0.01f, 4);
            case MOB -> send(player, ParticleTypes.CRIT, at, 0.5f, 0.1f, 0.5f, 0.01f, 3);
            case TREASURE -> send(player, ParticleTypes.DRIPPING_LAVA, at, 0.35f, 0.1f, 0.35f, 0.01f, 2);
        }
        send(player, ParticleTypes.ENCHANT, at, 0.5f, 0.4f, 0.5f, 0.05f, 5);
        send(player, ParticleTypes.CRIT, at, 0.05f, 0f, 0.05f, 0f, 1);
    }

    static void finished(ServerPlayer player, BlockPos pos) {
        Vec3 at = new Vec3(pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5);
        send(player, ParticleTypes.LARGE_SMOKE, at, 0, 0, 0, 0.01f, 2);
    }

    static void trail(ServerPlayer player, Vec3 point) {
        send(player, ParticleTypes.DRIPPING_LAVA, point, 0, 0, 0, -0.5f, 2);
    }

    /** The look for a rotation, not from the game's sine table, which is too coarse for the curve. */
    static Vec3 look(float yRot, float xRot) {
        double y = Math.toRadians(yRot);
        double x = Math.toRadians(xRot);
        return new Vec3(-Math.sin(y) * Math.cos(x), -Math.sin(x), Math.cos(y) * Math.cos(x));
    }

    /** The first points of the spade's curve from the eyes to the top of the burrow. */
    static List<Vec3> trailPoints(Vec3 eye, Vec3 look, BlockPos burrow) {
        Vec3 p0 = eye.add(look);
        Vec3 p1 = p0.add(look.scale(4)).add(0, 3, 0);
        Vec3 p3 = new Vec3(burrow.getX() + 0.5, burrow.getY() + 1, burrow.getZ() + 0.5);
        Vec3 p2 = p3.add(0, 3, 0);

        double length = 0;
        Vec3 last = p0;
        for (int i = 1; i <= PIECES; i++) {
            Vec3 next = bezier(p0, p1, p2, p3, i * 0.05);
            length += next.distanceTo(last);
            last = next;
        }
        double n = length / STEP_LENGTH;
        List<Vec3> points = new ArrayList<>();
        for (int i = 0; i < TRAIL_POINTS && i <= n; i++) points.add(toFloats(bezier(p0, p1, p2, p3, i / n)));
        return points;
    }

    private static Vec3 bezier(Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, double t) {
        double u = 1 - t;
        return p0.scale(u * u * u).add(p1.scale(3 * u * u * t)).add(p2.scale(3 * u * t * t)).add(p3.scale(t * t * t));
    }

    /** The arrow over a dug block: a shaft toward the next burrow, two more points near its tip. */
    static void arrow(ServerPlayer player, BlockPos from, BlockPos to) {
        Vec3 direction = Vec3.atLowerCornerOf(to.subtract(from)).normalize();
        Vec3 start = new Vec3(from.getX() + 0.5, from.getY() + 2.0, from.getZ() + 0.5);
        Vec3 side = new Vec3(-direction.z, 0, direction.x).normalize().scale(HEAD_OFFSET);
        Vec3 neck = start.add(direction.scale(SHAFT_STEP * (SHAFT_POINTS - 2)));

        List<Vec3> points = new ArrayList<>();
        for (int i = 0; i < SHAFT_POINTS; i++) points.add(start.add(direction.scale(SHAFT_STEP * i)));
        points.add(neck.add(side));
        points.add(neck.subtract(side));

        // With count 0 the offsets are the colour, which says how far the burrow is.
        double distance = Math.sqrt(from.distSqr(to));
        float red = distance > 115 ? 255 : 0;
        float green = distance > 281.5 ? 0 : distance > 115 ? 255 : 128;
        int colour = (int) red << 16 | (int) green << 8;
        for (Vec3 point : points) {
            send(player, new DustParticleOptions(colour, 1), toFloats(point), red, green, 0, 1, 0);
        }
    }

    private static Vec3 toFloats(Vec3 v) {
        return new Vec3((float) v.x, (float) v.y, (float) v.z);
    }

    private static void send(ServerPlayer player, ParticleOptions particle, Vec3 at,
                             float dx, float dy, float dz, float speed, int count) {
        player.connection.send(new ClientboundLevelParticlesPacket(
            particle, true, false, at.x, at.y, at.z, dx, dy, dz, speed, count));
    }
}
