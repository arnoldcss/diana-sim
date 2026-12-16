package dev.dianasim;

import java.util.Set;
import net.minecraft.server.level.ServerPlayer;

/** Hub warps, at SBO's coordinates. */
public enum Warp {
    HUB(0.5, 77, -0.5),
    CASTLE(-250, 130, 45),
    WIZARD(44.5, 119, 93.5),
    CRYPT(-160.5, 62, -106.5),
    STONKS(-36.5, 70, -81.5),
    DA(91.5, 75, 173.5),
    TAYLOR(29.5, 73, -41.5),
    MUSEUM(29.5, 72, 1.5);

    public final double x;
    public final double y;
    public final double z;

    Warp(double x, double y, double z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    void send(ServerPlayer player) {
        player.teleportTo(player.level().getServer().overworld(), x, y, z, Set.of(), player.getYRot(), player.getXRot(), true);
    }
}
