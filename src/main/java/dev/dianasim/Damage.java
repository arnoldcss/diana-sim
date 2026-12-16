package dev.dianasim;

import java.util.Random;

/** Hypixel's damage formulas, both ways [wiki, Damage Calculation, Defense, Health Regen, Attack Speed]. */
final class Damage {
    private Damage() {}

    /** Sharpness VII [wiki: +5, 10, 15, 20, 30, 40, 50]; the guide has it on the Daedalus Blade. */
    static final double SHARPNESS = 50;
    /** First Strike V: +125% on the first hit on a mob [wiki: +25 to 125]. */
    static final double FIRST_STRIKE = 125;
    /** Power VII [wiki: +8, 16, 24, 32, 40, 50, 65]; which level the Terminator has is a [guess]. */
    static final double POWER = 65;
    /** Wither Impact [wiki]. */
    static final double WITHER_IMPACT = 10_000;
    static final double WITHER_IMPACT_SCALING = 0.3;
    /** The Terminator divides Crit Chance by this [wiki]. */
    private static final double TERMINATOR_CRIT_DIVISOR = 4;

    /**
     * {@code (5 + Damage) × (1 + Strength/100) × (1 + Crit Damage/100 on a crit) × (1 + additive/100) × multiplicative},
     * rounded down.
     */
    static double weapon(Stats stats, double additive, double multiplier, boolean crit) {
        double initial = (5 + stats.get(Stat.DAMAGE)) * (1 + stats.get(Stat.STRENGTH) / 100)
            * (crit ? 1 + stats.get(Stat.CRIT_DAMAGE) / 100 : 1);
        return Math.floor(initial * (1 + additive / 100) * multiplier);
    }

    /** @param first the player's first hit on this mob, for First Strike */
    static Hit melee(Stats stats, Loadout loadout, SimMob.Kind kind, boolean first, Random random) {
        boolean crit = random.nextDouble() * 100 < stats.get(Stat.CRIT_CHANCE);
        return new Hit(meleeAmount(stats, loadout, kind, first, crit), crit, Hit.Kind.MELEE,
            stats.get(Stat.FEROCITY), meleeTicks(stats.get(Stat.ATTACK_SPEED)));
    }

    /** A melee hit, crit or not. Sharpness VII and First Strike V are on the Daedalus Blade [sbo guide]. */
    static double meleeAmount(Stats stats, Loadout loadout, SimMob.Kind kind, boolean first, boolean crit) {
        Gear weapon = stats.weapon() == SimItem.SWORD ? loadout.gear(Gear.Slot.WEAPON) : null;
        boolean daedalus = weapon != null && weapon.daedalus();
        double additive = loadout.rulerBonus(kind) + stats.additive()
            + (daedalus || stats.weapon() == SimItem.HYPERION ? SHARPNESS : 0) + (daedalus && first ? FIRST_STRIKE : 0)
            + (daedalus ? loadout.daedalusDamage() : 0);
        return weapon(stats, additive, loadout.damageMultiplier * stats.multiplier(), crit);
    }

    /** Whether a Terminator arrow crits: it divides Crit Chance by 4 [wiki]. */
    static boolean arrowCrits(Stats stats, Random random) {
        return random.nextDouble() * 100 < stats.get(Stat.CRIT_CHANCE) / TERMINATOR_CRIT_DIVISOR;
    }

    static Hit arrow(Stats stats, Loadout loadout, SimMob.Kind kind, boolean crit) {
        // Archery IV from the God Potion: +80% bow damage, additive [wiki].
        double archery = loadout.godPotion ? 80 : 0;
        double amount = weapon(stats, loadout.rulerBonus(kind) + POWER + archery + stats.additive(),
            loadout.damageMultiplier * stats.multiplier(), crit);
        return new Hit(amount, crit, Hit.Kind.ARROW, stats.get(Stat.FEROCITY), 0);
    }

    /** Salvation: it always crits [wiki]; that it does what an arrow would is a [guess]. */
    static Hit salvation(Stats stats, Loadout loadout, SimMob.Kind kind) {
        Hit arrow = arrow(stats, loadout, kind, true);
        return new Hit(arrow.amount(), true, Hit.Kind.MAGIC, 0, 0);
    }

    /** {@code base × (1 + Intelligence/100 × scaling)}. Abilities never crit, and Ferocity doesn't work on them [wiki]. */
    static Hit ability(Stats stats, double base, double scaling) {
        return new Hit(Math.floor(base * (1 + stats.get(Stat.INTELLIGENCE) / 100 * scaling)), false, Hit.Kind.MAGIC, 0, 0);
    }

    /** What is left of a hit after Defense (or True Defense against true damage). */
    static double taken(double damage, double defense) {
        return damage * 100 / (100 + Math.max(0, defense));
    }

    /** Health back each second: {@code (max/100 + 1.5) × Health Regen/100}. */
    static double regen(double maxHealth, double healthRegen) {
        return (maxHealth / 100 + 1.5) * healthRegen / 100;
    }

    /** How long a mob can't be hit in melee after a hit, by Attack Speed [wiki table]. */
    static int meleeTicks(double attackSpeed) {
        double[] upTo = {5.263, 17.647, 33.333, 53.846, 81.818, 122.222};
        double speed = Math.min(attackSpeed, 100);
        for (int i = 0; i < upTo.length; i++) if (speed < upTo[i]) return 10 - i;
        return 4;
    }

    /** Ticks between Terminator shots, by Attack Speed [wiki table]. */
    static int shortbowTicks(double attackSpeed) {
        if (attackSpeed < 12) return 9;
        if (attackSpeed < 41) return 7;
        if (attackSpeed < 67) return 5;
        return 4;
    }

    /** How many extra strikes Ferocity gives: one for each full 100, and the rest as a chance [wiki]. */
    static int ferocityStrikes(double ferocity, Random random) {
        double capped = Math.min(ferocity, 500);
        int sure = (int) (capped / 100);
        return sure + (random.nextDouble() * 100 < capped % 100 ? 1 : 0);
    }
}
