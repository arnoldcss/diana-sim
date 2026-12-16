package dev.dianasim;

import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.ChannelPromise;
import java.util.concurrent.TimeUnit;
import net.minecraft.server.level.ServerPlayer;

/** Extra latency: holds packets back both ways without changing their order. */
final class Lag extends ChannelDuplexHandler {
    /** Added to the round trip, half of it each way. */
    static volatile int roundTripMs;

    private long lastRead;
    private long lastWrite;

    static void install(ServerPlayer player) {
        ChannelPipeline pipeline = player.connection.connection.channel.pipeline();
        if (pipeline.get("packet_handler") != null && pipeline.get("dianasim_lag") == null) pipeline.addBefore("packet_handler", "dianasim_lag", new Lag());
    }

    private static long due(long last) {
        // Never before the one ahead of it, also when the lag was just turned down.
        return Math.max(last, System.nanoTime() + roundTripMs * 500_000L);
    }

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object message) {
        lastRead = due(lastRead);
        long wait = lastRead - System.nanoTime();
        if (wait <= 0) ctx.fireChannelRead(message);
        else ctx.executor().schedule(() -> ctx.fireChannelRead(message), wait, TimeUnit.NANOSECONDS);
    }

    @Override
    public void write(ChannelHandlerContext ctx, Object message, ChannelPromise promise) {
        lastWrite = due(lastWrite);
        long wait = lastWrite - System.nanoTime();
        if (wait <= 0) ctx.write(message, promise);
        else ctx.executor().schedule(() -> ctx.writeAndFlush(message, promise), wait, TimeUnit.NANOSECONDS);
    }
}
