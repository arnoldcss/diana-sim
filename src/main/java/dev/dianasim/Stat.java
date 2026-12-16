package dev.dianasim;

import java.util.Locale;

/** The SkyBlock stats fights use, with what everyone has without any gear [wiki]. */
enum Stat {
    HEALTH("Health", "§c", "❤", 100),
    /** Only weapons have it. */
    DAMAGE("Damage", "§c", "❁", 0),
    DEFENSE("Defense", "§a", "❈", 0),
    STRENGTH("Strength", "§c", "❁", 0),
    CRIT_CHANCE("Crit Chance", "§9", "☣", 30),
    CRIT_DAMAGE("Crit Damage", "§9", "☠", 50),
    FEROCITY("Ferocity", "§c", "⫽", 0),
    ATTACK_SPEED("Bonus Attack Speed", "§e", "⚔", 0),
    INTELLIGENCE("Intelligence", "§b", "✎", 0),
    HEALTH_REGEN("Health Regen", "§c", "❣", 100),
    TRUE_DEFENSE("True Defense", "§f", "❂", 0),
    VITALITY("Vitality", "§4", "♨", 100);

    final String label;
    final String colour;
    final String symbol;
    final double base;

    Stat(String label, String colour, String symbol, double base) {
        this.label = label;
        this.colour = colour;
        this.symbol = symbol;
        this.base = base;
    }

    static Stat byName(String name) {
        for (Stat stat : values()) {
            if (stat.name().equalsIgnoreCase(name.replace(' ', '_')) || stat.label.equalsIgnoreCase(name)) return stat;
        }
        return switch (name.toLowerCase(Locale.ROOT)) {
            case "hp" -> HEALTH;
            case "def" -> DEFENSE;
            case "str" -> STRENGTH;
            case "cc" -> CRIT_CHANCE;
            case "cd" -> CRIT_DAMAGE;
            case "as" -> ATTACK_SPEED;
            case "int" -> INTELLIGENCE;
            case "fero" -> FEROCITY;
            default -> null;
        };
    }
}
