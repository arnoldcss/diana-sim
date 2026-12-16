package dev.dianasim;

import java.util.List;

/**
 * The Mythological Creatures family of the Bestiary: kills per tier by bracket [wiki, Bestiary], Magic Find a tier
 * against that mob [sbo: the guide's 3, "Sphinx XVIII … +54"], and the mob types [sbo guide data].
 */
final class Bestiary {
    private Bestiary() {}

    static final double MAGIC_FIND_PER_TIER = 3;

    /** Kills to reach each tier, cumulative, for brackets 5 to 8. */
    private static final int[][] BRACKETS = {
        {1, 2, 3, 5, 7, 10, 15, 20, 25, 30, 60, 120, 200, 300, 400, 500, 600, 720, 860, 1000},
        {1, 2, 3, 5, 7, 9, 12, 16, 20, 25, 50, 80, 125, 175, 250, 325, 425, 525, 625, 750},
        {1, 2, 3, 5, 7, 9, 11, 14, 17, 20, 30, 40, 55, 75, 100, 150, 200, 275, 375, 500},
        {1, 2, 3, 4, 5, 8, 11, 14, 17, 20, 25, 30, 35, 40, 50}};

    private static int[] table(SimMob.Kind kind) {
        return BRACKETS[switch (kind) {
            case MINOS_HUNTER, SIAMESE_LYNXES, STRANDED_NYMPH, CRETAN_BULL -> 0;
            case GAIA_CONSTRUCT, HARPY -> 1;
            case MINOS_CHAMPION, MINOS_INQUISITOR, MINOTAUR, SPHINX -> 2;
            case KING_MINOS, MANTICORE -> 3;
        }];
    }

    static int maxTier(SimMob.Kind kind) {
        return table(kind).length;
    }

    static int tier(SimMob.Kind kind, int kills) {
        int[] table = table(kind);
        int tier = 0;
        while (tier < table.length && kills >= table[tier]) tier++;
        return tier;
    }

    /** The kills a tier takes. */
    static int killsFor(SimMob.Kind kind, int tier) {
        return tier <= 0 ? 0 : table(kind)[Math.min(tier, maxTier(kind)) - 1];
    }

    /** As the Bestiary names it: one lynx. */
    static String name(SimMob.Kind kind) {
        return kind == SimMob.Kind.SIAMESE_LYNXES ? "Siamese Lynx" : kind.label;
    }

    /** Mob types [sbo guide data]. The Elusive ones are the four rares. */
    static List<String> types(SimMob.Kind kind) {
        return switch (kind) {
            case MINOS_HUNTER, MINOS_CHAMPION -> List.of("Mythological", "Humanoid");
            case SIAMESE_LYNXES, CRETAN_BULL -> List.of("Mythological", "Animal");
            case STRANDED_NYMPH -> List.of("Mythological", "Aquatic", "Humanoid");
            case HARPY, MINOTAUR -> List.of("Mythological", "Humanoid", "Animal");
            case GAIA_CONSTRUCT -> List.of("Mythological", "Construct");
            case MINOS_INQUISITOR, SPHINX, KING_MINOS -> List.of("Mythological", "Humanoid", "Elusive");
            case MANTICORE -> List.of("Mythological", "Animal", "Elusive");
        };
    }
}
