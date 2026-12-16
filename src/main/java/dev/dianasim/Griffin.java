package dev.dianasim;

import java.util.Locale;

/**
 * The rarity of the Griffin out when a burrow is dug, or none (also with any other pet out, see {@link Pet}). Each
 * rarity adds two mobs to what burrows can hold [wiki], and names the mobs it digs out with its own prefix. Without a
 * Griffin, burrows hold what a Common one gets [guess].
 */
public enum Griffin {
    NONE("§7", "Blessed", null),
    COMMON("§f", "Blessed", SimMob.Kind.SIAMESE_LYNXES),
    UNCOMMON("§a", "Stalwart", SimMob.Kind.STRANDED_NYMPH),
    RARE("§9", "Venerable", SimMob.Kind.GAIA_CONSTRUCT),
    EPIC("§5", "Runic", SimMob.Kind.MINOS_CHAMPION),
    LEGENDARY("§6", "Exalted", SimMob.Kind.SPHINX),
    MYTHIC("§d", "Empyrean", SimMob.Kind.KING_MINOS);

    /** The rarity colour, which is how SBO reads the rarity from a pet name. */
    final String colour;
    /**
     * Mythic is Empyrean and Legendary Exalted [wiki]. The rest follow SBO's and ArnoldFill's list of prefixes in
     * order [guess].
     */
    final String prefix;
    /** The last mob of {@link SimMob.Kind} it can dig out; they are in the order they unlock. */
    private final SimMob.Kind last;

    Griffin(String colour, String prefix, SimMob.Kind last) {
        this.colour = colour;
        this.prefix = prefix;
        this.last = last;
    }

    boolean unlocks(SimMob.Kind kind) {
        return kind.ordinal() <= (last == null ? SimMob.Kind.SIAMESE_LYNXES : last).ordinal();
    }

    String label() {
        return this == NONE ? "No Griffin" : name().charAt(0) + name().substring(1).toLowerCase(Locale.ROOT) + " Griffin";
    }

    /** Only Mythic and Legendary have King of Kings: +0.1 Magic Find a level on mythological mobs [wiki, after 2026-11-17]. */
    double magicFind() {
        return this == MYTHIC || this == LEGENDARY ? 10 : 0;
    }

    /** Ancient Earth: +1 Tracking for each burrow dug in the chain, up to 10. Mythic only [wiki]. */
    int ancientEarth(int step) {
        return this == MYTHIC ? Math.min(10, Math.max(1, step)) : 0;
    }

    static Griffin byName(String name) {
        for (Griffin griffin : values()) if (griffin.name().equalsIgnoreCase(name)) return griffin;
        return null;
    }
}
