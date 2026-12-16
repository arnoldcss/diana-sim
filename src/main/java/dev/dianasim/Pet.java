package dev.dianasim;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * One pet the player owns: its type, rarity, level and held item. The summoned one adds its stats; a summoned Griffin
 * also decides what burrows hold ({@link #griffin()}). Two pets of the same type and rarity are told apart by their
 * uuid, as on Hypixel.
 */
record Pet(Type type, Rarity rarity, int level, Held held, UUID uuid) {
    /** The pets Diana players swap between [sbo guide, user]. */
    enum Type {
        /** Level 100, every rarity: +50 Strength, +10 Crit Chance, +50 Crit Damage, +25 Attack Speed [wiki]. */
        GRIFFIN("Griffin", 100, Stats.GRIFFIN),
        /** Level 200, Legendary: +50 Strength, +50 Attack Speed [wiki]. Its other stats are left out [guess]. */
        GOLDEN_DRAGON("Golden Dragon", 200, Map.of(Stat.STRENGTH, 50.0, Stat.ATTACK_SPEED, 50.0)),
        /** Level 100, Legendary: +40 Attack Speed [wiki]; its +75 Speed is not a stat here. */
        BLACK_CAT("Black Cat", 100, Map.of(Stat.ATTACK_SPEED, 40.0)),
        /** Level 100, Legendary: +50 Strength, +10 Crit Chance, +50 Crit Damage [wiki]. */
        ENDER_DRAGON("Ender Dragon", 100, Map.of(Stat.STRENGTH, 50.0, Stat.CRIT_CHANCE, 10.0, Stat.CRIT_DAMAGE, 50.0)),
        /** Level 100, Legendary: +125 Health, +60 Strength, +25 Crit Damage [wiki]. For the guide's "On Throw Rod" rules. */
        RAT("Rat", 100, Map.of(Stat.HEALTH, 125.0, Stat.STRENGTH, 60.0, Stat.CRIT_DAMAGE, 25.0));

        final String label;
        final int level;
        /** At its usual level and Legendary; the sim gives every rarity the same [guess, except the Griffin: wiki]. */
        final Map<Stat, Double> stats;

        Type(String label, int level, Map<Stat, Double> stats) {
            this.label = label;
            this.level = level;
            this.stats = stats;
        }

        /** The rarity a pet of this type gets when none is named: Mythic for the Griffin, else Legendary. */
        Rarity usualRarity() {
            return this == GRIFFIN ? Rarity.MYTHIC : Rarity.LEGENDARY;
        }

        static Type byName(String name) {
            for (Type type : values()) {
                if (type.name().equalsIgnoreCase(name.replace(' ', '_')) || type.label.equalsIgnoreCase(name)) return type;
            }
            return null;
        }
    }

    /** The colour is how SBO reads the rarity from a pet's name: f, a, 9, 5, 6, d [sbo PetReader]. */
    enum Rarity {
        COMMON("§f"), UNCOMMON("§a"), RARE("§9"), EPIC("§5"), LEGENDARY("§6"), MYTHIC("§d");

        final String colour;

        Rarity(String colour) {
            this.colour = colour;
        }

        static Rarity of(Griffin griffin) {
            return griffin == Griffin.NONE ? null : valueOf(griffin.name());
        }
    }

    /** Pet items the Diana guide names [sbo diana.json]. */
    enum Held {
        /**
         * Griffin only: +5 Magic Find on mythological mobs and Griffin Burrows, 2,000 more coins a burrow [wiki,
         * read 2026-12-15].
         */
        FOUR_EYED_FISH("Four-Eyed Fish", "§5", Map.of()),
        /** The guide's "DPS" Griffin holds it. Its stats are a [guess]: +30 Strength, +30 Crit Damage. */
        HEPHAESTUS_RELIC("Hephaestus Relic", "§6", Map.of(Stat.STRENGTH, 30.0, Stat.CRIT_DAMAGE, 30.0));

        final String label;
        /** Its rarity colour [guess for the relic]. */
        final String colour;
        final Map<Stat, Double> stats;

        Held(String label, String colour, Map<Stat, Double> stats) {
            this.label = label;
            this.colour = colour;
            this.stats = stats;
        }

        static Held byName(String name) {
            for (Held held : values()) {
                if (held.name().equalsIgnoreCase(name.replace(' ', '_').replace('-', '_')) || held.label.equalsIgnoreCase(name)) return held;
            }
            return null;
        }
    }

    static Pet of(Type type, Rarity rarity, Held held) {
        return new Pet(type, rarity, type.level, held, UUID.randomUUID());
    }

    Pet holding(Held item) {
        return new Pet(type, rarity, level, item, uuid);
    }

    /** What it digs like: its rarity for a Griffin, none for any other pet [user]. */
    Griffin griffin() {
        return type == Type.GRIFFIN ? Griffin.valueOf(rarity.name()) : Griffin.NONE;
    }

    /** The pet's own stats, which the Daedalus Blade copies [wiki: "the pet's base stats"]. */
    Map<Stat, Double> baseStats() {
        return type.stats;
    }

    /** With the held item's. */
    Map<Stat, Double> stats() {
        Map<Stat, Double> all = new EnumMap<>(Stat.class);
        all.putAll(type.stats);
        if (held != null) held.stats.forEach((stat, value) -> all.merge(stat, value, Double::sum));
        return all;
    }

    boolean holdsFish() {
        return held == Held.FOUR_EYED_FISH;
    }

    /** "§7[Lvl 100] §dGriffin", as in chat, menus and the tab list [sbo PetReader]. */
    String name() {
        return "§7[Lvl " + level + "] " + rarity.colour + type.label;
    }

    /** "Mythic Griffin with Four-Eyed Fish", for the sim's own lines. */
    String label() {
        String rarityName = rarity.name().charAt(0) + rarity.name().substring(1).toLowerCase(Locale.ROOT);
        return rarity.colour + rarityName + " " + type.label + "§7" + (held == null ? "" : " with " + held.label);
    }

    /** A pet's experience at its level [guess: about what Hypixel's table gives]. */
    double exp() {
        return level >= 200 ? 210_255_385.0 : 25_353_230.0;
    }

    /** The custom data SBO reads pets by: {type, active, exp, tier, heldItem, uuid} [sbo PetReader]. */
    String petInfo(boolean active) {
        return "{\"type\":\"" + type.name() + "\",\"active\":" + active + ",\"exp\":" + exp() + ",\"tier\":\"" + rarity.name()
            + "\"" + (held != null ? ",\"heldItem\":\"" + held.name() + "\"" : "") + ",\"uuid\":\"" + uuid + "\"}";
    }
}
