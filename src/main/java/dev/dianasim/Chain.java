package dev.dianasim;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;

/** A burrow chain: how far it is, and the one burrow of it that can be dug now. */
public final class Chain {
    /** With a Deific Spade and Erudite, the longest there is. */
    public static final int LENGTH = 10;

    /** Burrows counted so far; 0 while the Start burrow is still waiting. */
    int step;
    BlockPos pos;
    BurrowType type;
    /** The current burrow was dug once and waits for its second dig. */
    boolean opened;
    /** What came out of the current burrow. */
    final List<SimMob> mobs = new ArrayList<>();
    long lastDigMs;
    /** Burrows in it, with the start one: set by the spade it was started with. */
    final int length;

    Chain(BlockPos pos, BurrowType type, int step, int length) {
        this.pos = pos;
        this.type = type;
        this.step = step;
        this.length = length;
    }

    boolean running() {
        return step > 0 || opened;
    }

    public BlockPos pos() {
        return pos;
    }

    public BurrowType type() {
        return type;
    }

    public int length() {
        return length;
    }

    public int step() {
        return step;
    }

    public List<SimMob> mobs() {
        return mobs;
    }
}
