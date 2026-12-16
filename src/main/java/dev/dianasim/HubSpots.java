package dev.dianasim;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.GZIPInputStream;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;

/** The blocks a burrow can be on, from SBO's scan of the Hub, inside the bounds burrows are dug in. */
final class HubSpots {
    static final List<BlockPos> ALL = load();

    private HubSpots() {}

    /** Min exclusive, max inclusive. */
    static boolean inBounds(BlockPos pos) {
        return pos.getX() > -282 && pos.getX() <= 204
            && pos.getY() > 70 && pos.getY() <= 101
            && pos.getZ() > -207 && pos.getZ() <= 193;
    }

    /** Whether a world is the recorded Hub, going by a few of the spots. */
    static boolean isHub(ServerLevel level) {
        for (int i = 0; i < ALL.size(); i += ALL.size() / 3) {
            if (!level.getBlockState(ALL.get(i)).is(Blocks.GRASS_BLOCK)) return false;
        }
        return true;
    }

    private static List<BlockPos> load() {
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(
            new GZIPInputStream(HubSpots.class.getResourceAsStream("/dianasim/hub_spots.bin.gz"))))) {
            int count = in.readInt();
            List<BlockPos> spots = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                BlockPos pos = new BlockPos(in.readShort(), in.readUnsignedByte(), in.readShort());
                if (inBounds(pos)) spots.add(pos);
            }
            return List.copyOf(spots);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
