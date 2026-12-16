package dev.dianasim;

import java.util.EnumMap;
import java.util.Map;

/**
 * A player's stats right now: the base everyone has, the "profile" from the loadout (everything not modelled one by
 * one: accessories, skills, potions), the gear, the summoned pet, the held weapon and the attributes. Also the damage
 * bonuses of the gear, additive and multiplicative, which aren't stats on Hypixel's stat sheet.
 */
final class Stats {
    /** A Griffin at level 100, whatever its rarity [wiki]. */
    static final Map<Stat, Double> GRIFFIN = Map.of(Stat.STRENGTH, 50.0, Stat.CRIT_CHANCE, 10.0, Stat.CRIT_DAMAGE, 50.0,
        Stat.ATTACK_SPEED, 25.0);
    /** Sacred Strength, Rare and up: +15% Strength above 85% health [wiki]. */
    private static final double SACRED_STRENGTH = 1.15;
    private static final double SACRED_ABOVE = 0.85;
    /**
     * The God Potion's stats [wiki, God Potion Effect]: Jerry Candy (+100 Health, +20 Strength, +2 Ferocity,
     * +100 Intelligence), Strength VIII, Critical IV and Spirit IV, Resistance VIII, True Resistance IV, Regeneration IX.
     */
    static final Map<Stat, Double> GOD_POTION = Map.of(Stat.HEALTH, 100.0, Stat.DEFENSE, 66.0, Stat.TRUE_DEFENSE, 20.0,
        Stat.STRENGTH, 98.75, Stat.CRIT_CHANCE, 25.0, Stat.CRIT_DAMAGE, 80.0, Stat.FEROCITY, 2.0, Stat.INTELLIGENCE, 100.0,
        Stat.HEALTH_REGEN, 31.5);

    private final Map<Stat, Double> values = new EnumMap<>(Stat.class);
    private final SimItem weapon;
    /** Additive damage from gear, in percent. */
    private double additive;
    /** Multiplicative damage from gear. */
    private double multiplier = 1;

    private Stats(SimItem weapon) {
        this.weapon = weapon;
    }

    /**
     * @param held what is in the main hand: only a weapon's stats count while it is held
     * @param health the part of their health the player has, for Sacred Strength
     * @param dominus stacks of the Crimson set's Dominus
     */
    static Stats of(Loadout loadout, SimItem held, double health, int dominus) {
        Stats stats = new Stats(held);
        for (Stat stat : Stat.values()) stats.values.put(stat, stat.base + loadout.profile(stat));
        if (loadout.pet != null) loadout.pet.stats().forEach(stats::add);
        if (loadout.godPotion) GOD_POTION.forEach(stats::add);
        if (held != null) held.stats(loadout).forEach(stats::add);
        // The weapon counts while held; the rest while worn.
        loadout.gear.forEach((slot, piece) -> {
            if (slot != Gear.Slot.WEAPON) piece.stats(loadout).forEach(stats::add);
        });
        if (loadout.crimsonPieces() >= 2) {
            stats.add(Stat.FEROCITY, dominus * loadout.crimsonTier.ferocity());
            stats.additive += dominus * loadout.crimsonTier.damage();
        }
        if (loadout.wears(Gear.CROWN_OF_AVARICE)) stats.multiplier *= Gear.crownDamage(loadout.crownCoins);
        stats.multiplier *= loadout.unearthed();
        if (held == SimItem.SWORD && loadout.gear(Gear.Slot.WEAPON) == Gear.SWORD_OF_REVELATIONS) stats.multiplier *= 1.5;
        // Every mob here is mythological, so Mythological Resistance always counts.
        stats.add(Stat.DEFENSE, loadout.attribute(Shard.CRETAN_BULL));
        // A Griffin's own perk: only while a Rare or better Griffin is out.
        if (loadout.griffin.ordinal() >= Griffin.RARE.ordinal() && health > SACRED_ABOVE) {
            stats.values.put(Stat.STRENGTH, stats.get(Stat.STRENGTH) * SACRED_STRENGTH);
        }
        return stats;
    }

    private void add(Stat stat, double amount) {
        values.merge(stat, amount, Double::sum);
    }

    /** For what mobs take away: a Harpy's arrows, King Minos. */
    void scale(Stat stat, double factor) {
        values.put(stat, get(stat) * factor);
    }

    double get(Stat stat) {
        return values.get(stat);
    }

    SimItem weapon() {
        return weapon;
    }

    double additive() {
        return additive;
    }

    double multiplier() {
        return multiplier;
    }

    double mana() {
        return 100 + get(Stat.INTELLIGENCE);
    }
}
