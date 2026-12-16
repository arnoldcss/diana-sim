package dev.dianasim;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * What a player brings to the ritual: pets, spade, stats and Hunting attributes. Set with {@code /sim loadout} or
 * the commands next to it. The defaults are a Griffin of each rarity holding a Four-Eyed Fish with the Mythic one out,
 * a Deific Spade with Erudite, no Autopet rules and no attributes.
 */
final class Loadout {
    /**
     * Together with Ancient Earth's 1 to 10 this makes the rares about as common as in the user's logs, which had 60
     * [guess].
     */
    static final int DEFAULT_TRACKING = 35;
    /**
     * Magic Find from /stats besides gear and the Bestiary [guess]. By default the gear adds 45 more, a maxed
     * Bestiary 45 to 60 against the mob and the fragged Daedalus Blade 46: about 360 on a Minos Hunter, as before.
     */
    static final int DEFAULT_MAGIC_FIND = 200;
    /** How often a mob with a shard is charmed [guess]: the wiki has no number. */
    static final int DEFAULT_CHARM = 20;

    /** The pets owned, in the order /pets shows them. */
    final List<Pet> pets = new ArrayList<>();
    /** The summoned pet, null for none. Change it with {@link #summon}. */
    Pet pet;
    /**
     * The summoned Griffin's rarity, or NONE with another pet or none: what a burrow dug now holds and names its mobs
     * after. Kept in step with {@link #pet} by {@link #summon}; read it, don't set it.
     */
    Griffin griffin = Griffin.MYTHIC;
    /** Autopet's rules, in order: the first that fits wins. */
    final List<Autopet.Rule> rules = new ArrayList<>();
    Spade spade = Spade.DEIFIC;
    boolean erudite = true;
    /** Tracking from everything that isn't gear, an attribute or the Griffin: Brain Food, mayor, Carnival. */
    int tracking = DEFAULT_TRACKING;
    /** Magic Find from /stats, besides the gear and the Bestiary. */
    int magicFind = DEFAULT_MAGIC_FIND;
    int charmChance = DEFAULT_CHARM;
    /** Claws and gold go to sacks; without, they land in the inventory. */
    boolean sacks = true;
    /** Sacks turn 160 Ancient Claws into an Enchanted one. */
    boolean compactor = true;
    final Map<Shard, Integer> shards = new EnumMap<>(Shard.class);

    /**
     * Stats on top of the base, standing for everything the sim doesn't model one by one: accessories, skills,
     * reforges, stars, potions [guess]. Chosen with {@link #damageMultiplier} and the max preset's gear so that a
     * Terminator kills about as fast as the user did in their logs: commons in about a second, an Inquisitor in half a
     * minute. With that gear it adds up to 5,000 Health, 1,000 Defense, 1,400 Strength and 2,200 Crit Damage.
     */
    static final Map<Stat, Double> DEFAULT_PROFILE = Map.of(Stat.HEALTH, 3_125.0, Stat.DEFENSE, 406.0,
        Stat.STRENGTH, 1_082.0, Stat.CRIT_CHANCE, 120.0, Stat.CRIT_DAMAGE, 2_050.0, Stat.ATTACK_SPEED, 30.0,
        Stat.INTELLIGENCE, 961.0, Stat.HEALTH_REGEN, 100.0);
    /** With a full Crown's ×1.15, as much as the ×2 before there was gear. */
    static final double DEFAULT_MULTIPLIER = 1.74;
    final Map<Stat, Double> profile = new EnumMap<>(DEFAULT_PROFILE);
    /**
     * Every multiplicative damage bonus the sim doesn't model one by one [guess]. The Ruler attributes, Sharpness and
     * Power are counted on their own.
     */
    double damageMultiplier = DEFAULT_MULTIPLIER;
    /** For the Daedalus Blade's Damage. */
    int taming = 60;

    /** What is worn, by slot; a slot without an entry is empty. Starts as the max preset. */
    final Map<Gear.Slot, Gear> gear = new EnumMap<>(Gear.Slot.class);
    Gear.CrimsonTier crimsonTier = Gear.CrimsonTier.INFERNAL;
    long crownCoins = Gear.CROWN_FULL;
    /** A God Potion is active: its stats, healing, absorption, dodge, Archery and Magic Find [wiki]. */
    boolean godPotion = true;
    /** Magic Find IV [wiki]. */
    static final double GOD_POTION_MAGIC_FIND = 10;

    /** For tests: whether the High Class Archfiend Helmet doubles, deletes, or leaves it to chance. */
    Loot.ArchfiendRoll archfiend = Loot.ArchfiendRoll.RANDOM;
    /** The last drops it doubled and deleted, newest first, for its tooltip. */
    final List<String> archfiendDoubled = new ArrayList<>();
    final List<String> archfiendDeleted = new ArrayList<>();
    private static final int ARCHFIEND_KEPT = 3;

    /** Kills of each mob, for the Bestiary. Starts maxed, as an experienced player's. */
    final Map<SimMob.Kind, Integer> kills = new EnumMap<>(SimMob.Kind.class);

    Loadout() {
        Preset.MAX.apply(this);
        defaultPets();
        for (SimMob.Kind kind : SimMob.Kind.values()) kills.put(kind, Bestiary.killsFor(kind, Bestiary.maxTier(kind)));
    }

    /** A Griffin of each rarity, each with a Four-Eyed Fish, the Mythic one out: what the sim had before pets. */
    void defaultPets() {
        pets.clear();
        rules.clear();
        for (Pet.Rarity rarity : Pet.Rarity.values()) pets.add(Pet.of(Pet.Type.GRIFFIN, rarity, Pet.Held.FOUR_EYED_FISH));
        summon(pets.getLast());
    }

    /** Puts this pet out (null for none), and the Griffin that digging goes by with it. */
    void summon(Pet next) {
        pet = next;
        griffin = next == null ? Griffin.NONE : next.griffin();
    }

    Pet owned(UUID uuid) {
        for (Pet each : pets) if (each.uuid().equals(uuid)) return each;
        return null;
    }

    /** An owned pet of this type, rarity and held item; a new one if there is none. */
    Pet own(Pet.Type type, Pet.Rarity rarity, Pet.Held held) {
        for (Pet each : pets) if (each.type() == type && each.rarity() == rarity && each.held() == held) return each;
        Pet made = Pet.of(type, rarity, held);
        pets.add(made);
        return made;
    }

    /** A pet in the list replaced by a changed copy of it (same uuid), also when it is out. */
    void replace(Pet changed) {
        for (int i = 0; i < pets.size(); i++) if (pets.get(i).uuid().equals(changed.uuid())) pets.set(i, changed);
        if (pet != null && pet.uuid().equals(changed.uuid())) summon(changed);
    }

    /** The summoned pet holds a Four-Eyed Fish: +5 Magic Find, 2,000 more coins a burrow [wiki]. */
    boolean holdsFish() {
        return pet != null && pet.holdsFish();
    }

    int tier(SimMob.Kind kind) {
        return Bestiary.tier(kind, kills.getOrDefault(kind, 0));
    }

    /** All Mythological Bestiary tiers together, for the Daedalus Blade. */
    int bestiaryTiers() {
        int tiers = 0;
        for (SimMob.Kind kind : SimMob.Kind.values()) tiers += tier(kind);
        return tiers;
    }

    /** Daedalus Blade: +0.1 Magic Find (fragged 0.2) on mythological mobs a Bestiary tier [wiki, 0.27.3]. */
    double daedalusMagicFind() {
        Gear weapon = gear(Gear.Slot.WEAPON);
        if (weapon == null || !weapon.daedalus()) return 0;
        return (weapon == Gear.FRAGGED_DAEDALUS_BLADE ? 0.2 : 0.1) * bestiaryTiers();
    }

    /** Daedalus Blade: +1% damage (fragged 1.5%) on mythological mobs a Bestiary tier [wiki]; additive [guess]. */
    double daedalusDamage() {
        Gear weapon = gear(Gear.Slot.WEAPON);
        if (weapon == null || !weapon.daedalus()) return 0;
        return (weapon == Gear.FRAGGED_DAEDALUS_BLADE ? 1.5 : 1) * bestiaryTiers();
    }

    /**
     * The helmet's tooltip lists the most valuable drops it doubled and deleted [wiki]; without prices here it keeps
     * the last few [guess].
     */
    void rememberArchfiend(boolean doubled, String item) {
        List<String> list = doubled ? archfiendDoubled : archfiendDeleted;
        list.add(0, item);
        if (list.size() > ARCHFIEND_KEPT) list.remove(ARCHFIEND_KEPT);
    }

    Gear gear(Gear.Slot slot) {
        return gear.get(slot);
    }

    boolean wears(Gear piece) {
        return gear.get(piece.slot) == piece;
    }

    long count(Predicate<Gear> which) {
        return gear.values().stream().filter(which).count();
    }

    /** Unearthed, from 2 Mythos pieces: +0, 10, 20, 30% damage to mythological mobs by 2, 4, 6, 8 pieces [guess]. */
    double unearthed() {
        long pieces = count(Gear::mythos);
        return pieces < 2 ? 1 : 1 + 0.1 * (pieces / 2 - 1);
    }

    /** Mythological Greed, from 2 Mythos equipment: +10, 15, 20% coins from mythological mobs by 2, 3, 4 [guess]. */
    double greed() {
        long pieces = count(piece -> piece.mythos() && piece.slot.equipment());
        return pieces < 2 ? 1 : 1 + 0.05 * (pieces);
    }

    /** Crimson pieces worn, for Dominus: 2 or more count. */
    int crimsonPieces() {
        return (int) count(Gear::crimson);
    }

    /** Magic Find the gear gives on mythological mobs [wiki, sbo]. */
    double gearMagicFind() {
        double found = 0;
        if (wears(Gear.CROWN_OF_AVARICE)) found += Gear.digits(crownCoins);
        if (wears(Gear.GOLDEN_FLEECE)) found += 5;
        Gear weapon = gear(Gear.Slot.WEAPON);
        if (weapon != null && weapon.daedalus()) found += 25; // Looting VII [sbo]
        if (weapon == Gear.SWORD_OF_REVELATIONS) found += 5;
        if (holdsFish()) found += 5;
        return found;
    }

    double profile(Stat stat) {
        return profile.getOrDefault(stat, 0.0);
    }

    int level(Shard shard) {
        return shards.getOrDefault(shard, 0);
    }

    void setLevel(Shard shard, int level) {
        level = Math.max(0, Math.min(Shard.MAX_LEVEL, level));
        if (level == 0) shards.remove(shard);
        else shards.put(shard, level);
    }

    double attribute(Shard shard) {
        return shard.at(level(shard));
    }

    int chainLength() {
        return spade.chain + (erudite ? Spade.ERUDITE : 0);
    }

    /**
     * Tracking while digging burrow {@code step} of a chain. Echo of Tracking makes the Tracking attributes stronger,
     * Ancient Earth adds the burrow's place in the chain [wiki].
     */
    double tracking(int step) {
        double attributes = (attribute(Shard.SPHINX) + attribute(Shard.DODO)) * (1 + attribute(Shard.DOOMSPIRAL) / 100);
        return tracking + attributes + griffin.ancientEarth(step) + (wears(Gear.GOLDEN_FLEECE) ? 15 : 0);
    }

    /** Magic Find for a mob's drops. */
    double magicFind(SimMob.Kind kind) {
        double found = magicFind + (godPotion ? GOD_POTION_MAGIC_FIND : 0) + griffin.magicFind() + attribute(Shard.MINOTAUR) + gearMagicFind() + daedalusMagicFind()
            + Bestiary.MAGIC_FIND_PER_TIER * tier(kind);
        return kind.rare() ? found + attribute(Shard.HIDEYHO) : found;
    }

    /** The Ruler attributes: additive damage, in percent [wiki: "+3 per level, max +30", additive]. */
    double rulerBonus(SimMob.Kind kind) {
        return attribute(Shard.MINOS_HUNTER) + (kind != null && kind.rare() ? attribute(Shard.QUEEN_ANT) : 0);
    }

    double burrowCoins() {
        return 1 + attribute(Shard.KING_MINOS) / 100;
    }
}
