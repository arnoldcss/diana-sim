package dev.dianasim;

/**
 * One hit on a mob in SkyBlock numbers, worked out before the game decides whether it lands.
 *
 * @param ferocity the hitter's Ferocity, for the extra strikes of a melee hit or arrow
 * @param cooldown ticks the mob can't be hit in melee after this one, from Attack Speed
 */
public record Hit(double amount, boolean crit, Kind kind, double ferocity, int cooldown) {
    public enum Kind {
        MELEE, ARROW, MAGIC,
        /** A Ferocity strike, or a hit a test asked for: no cooldown and no Ferocity of its own. */
        EXTRA
    }

    /** A mob's melee hit on a player, which the God Potion's Dodge can make miss. */
    static Hit melee(double amount) {
        return new Hit(amount, false, Kind.MELEE, 0, 0);
    }

    /** Exactly this much, no crit: for tests and Ferocity. */
    public static Hit exact(double amount) {
        return new Hit(amount, false, Kind.EXTRA, 0, 0);
    }

    boolean ferocious() {
        return (kind == Kind.MELEE || kind == Kind.ARROW) && ferocity > 0;
    }

    Hit split(int ways) {
        return new Hit(Math.floor(amount / ways), crit, kind, ferocity, cooldown);
    }
}
