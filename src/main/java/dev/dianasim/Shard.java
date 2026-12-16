package dev.dianasim;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/**
 * The Hunting attributes that matter while digging, levels 1 to 10. The wiki gives only the value at level 1 and 10,
 * so every level adds a tenth of the most [guess, SBO counts Minotaur the same way].
 */
enum Shard {
    SPHINX("Sphinx", "Mythological Tracker", Rarity.EPIC, Items.SANDSTONE, "Tracking on burrows", 0.5),
    DODO("Dodo", "Tracking", Rarity.LEGENDARY, Items.FEATHER, "Tracking", 0.5),
    DOOMSPIRAL("Doomspiral", "Echo of Tracking", Rarity.LEGENDARY, Items.ECHO_SHARD, "% stronger Tracking attributes", 2),
    MINOTAUR("Minotaur", "Mythological Fortune", Rarity.RARE, Items.GOLDEN_AXE, "Magic Find on mythological mobs", 0.5),
    HIDEYHO("Hideyho", "Elusive Fortune", Rarity.RARE, Items.GOLD_NUGGET, "Magic Find on elusive mobs", 0.5),
    MINOS_HUNTER("Minos Hunter", "Mythological Ruler", Rarity.UNCOMMON, Items.IRON_SWORD, "% damage to mythological mobs", 3),
    QUEEN_ANT("Queen Ant", "Elusive Ruler", Rarity.UNCOMMON, Items.HONEYCOMB, "% damage to elusive mobs [guess]", 3),
    CRETAN_BULL("Cretan Bull", "Mythological Resistance", Rarity.COMMON, Items.LEATHER_CHESTPLATE, "Defense against mythological mobs", 4),
    KING_MINOS("King Minos", "King of Greed", Rarity.EPIC, Items.GOLD_INGOT, "% coins from burrows", 1),
    HARPY("Harpy", "Tree Lurker", Rarity.COMMON, Items.OAK_LEAVES, "% monsters from Tree Gifts (not Diana)", 5);

    static final int MAX_LEVEL = 10;

    enum Rarity {
        COMMON("§f"), UNCOMMON("§a"), RARE("§9"), EPIC("§5"), LEGENDARY("§6");

        final String colour;

        Rarity(String colour) {
            this.colour = colour;
        }
    }

    final String label;
    final String attribute;
    final Rarity rarity;
    final Item icon;
    final String effect;
    /** What one level gives. */
    final double perLevel;

    Shard(String label, String attribute, Rarity rarity, Item icon, String effect, double perLevel) {
        this.label = label;
        this.attribute = attribute;
        this.rarity = rarity;
        this.icon = icon;
        this.effect = effect;
        this.perLevel = perLevel;
    }

    double at(int level) {
        return perLevel * level;
    }

    /** The shard a mob gives when charmed or shared, or null for the six that have none [wiki]. */
    static Shard of(SimMob.Kind kind) {
        return switch (kind) {
            case MINOS_HUNTER -> MINOS_HUNTER;
            case CRETAN_BULL -> CRETAN_BULL;
            case HARPY -> HARPY;
            case MINOTAUR -> MINOTAUR;
            case SPHINX -> SPHINX;
            case KING_MINOS -> KING_MINOS;
            default -> null;
        };
    }

    static Shard byName(String name) {
        for (Shard shard : values()) {
            if (shard.name().equalsIgnoreCase(name.replace(' ', '_')) || shard.label.equalsIgnoreCase(name)) return shard;
        }
        return null;
    }
}
