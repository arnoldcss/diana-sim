package dev.dianasim;

/**
 * The three spades [wiki]. They differ in cooldown, chain length and treasure. Clients treat them alike apart from
 * the id. The treasure weights are the wiki's percentages times 100, the Deific's are its own weights.
 */
enum Spade {
    ANCESTRAL("ANCESTRAL_SPADE", "§9Ancestral Spade", 3000, 4,
        new int[][] {{1562, 2_500}, {1042, 5_000}, {521, 10_000}, {208, 25_000}}, 6667, 0, 0),
    ARCHAIC("ARCHAIC_SPADE", "§5Archaic Spade", 2000, 6,
        new int[][] {{1689, 5_000}, {676, 10_000}, {338, 25_000}, {169, 50_000}, {84, 100_000}, {34, 250_000}}, 6334, 676, 0),
    DEIFIC("DEIFIC_SPADE", "§6Deific Spade", 1000, 8,
        new int[][] {{500, 10_000}, {200, 25_000}, {100, 50_000}, {50, 100_000}, {25, 250_000}, {15, 500_000}, {10, 1_000_000}},
        2020, 300, 1);

    /** Erudite and Daedalus' Notes make every chain 2 longer [wiki]. */
    static final int ERUDITE = 2;

    final String id;
    final String label;
    final long cooldownMs;
    final int chain;
    /** Weight, then coins. */
    final int[][] coins;
    final int feathers;
    final int fragments;
    final int braided;

    Spade(String id, String label, long cooldownMs, int chain, int[][] coins, int feathers, int fragments, int braided) {
        this.id = id;
        this.label = label;
        this.cooldownMs = cooldownMs;
        this.chain = chain;
        this.coins = coins;
        this.feathers = feathers;
        this.fragments = fragments;
        this.braided = braided;
    }

    static Spade byId(String id) {
        for (Spade spade : values()) if (spade.id.equals(id)) return spade;
        return null;
    }

    static Spade byName(String name) {
        for (Spade spade : values()) if (spade.name().equalsIgnoreCase(name)) return spade;
        return null;
    }
}
