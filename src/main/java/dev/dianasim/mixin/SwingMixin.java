package dev.dianasim.mixin;

import dev.dianasim.SimPlayer;
import net.minecraft.network.protocol.game.ServerboundSwingPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Left clicks. A click at nothing reaches the server as a swing and nothing else. */
@Mixin(ServerGamePacketListenerImpl.class)
public class SwingMixin {
    @Shadow
    public ServerPlayer player;

    @Inject(method = "handleAnimate", at = @At("TAIL"))
    private void dianasim$onSwing(ServerboundSwingPacket packet, CallbackInfo info) {
        SimPlayer sim = SimPlayer.of(player);
        if (sim != null) sim.leftClick();
    }
}
