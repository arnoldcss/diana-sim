package dev.dianasim;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Hypixel's Autopet: rules that equip a pet when something happens. The rule menu (/pets, then Autopet) is drawn in
 * {@link SkyblockMenu}; the rules fire from {@link SimPlayer}. A rule swap only says
 * {@code §cAutopet §eequipped your <pet>§e! §a§lVIEW RULE}, no summon line [sbo PetReader, SboTest].
 */
final class Autopet {
    /** Swaps at least this many ticks apart [wiki talk page, unconfirmed]. A rule within it waits, see {@link SimPlayer}. */
    static final int COOLDOWN_TICKS = 2;

    /**
     * What a rule waits for: the item name, and the "When:" line [guess on the wording]. SBO's guide only looks for
     * "Griffin Burrow", "Mythological Mob", "enter combat" and "fishing hook" in it [sbo diana.json].
     */
    enum Trigger {
        DIG_BURROW("On Dig Burrow", "You dig a Griffin Burrow."),
        KILL_MOB("On Kill Mythological Mob", "You kill a Mythological Mob."),
        ENTER_COMBAT("On Enter Combat", "You enter combat."),
        /** The sim has no rod, so this never fires; it is here for the menu SBO reads. */
        THROW_ROD("On Throw Rod", "You throw a fishing hook.");

        final String label;
        final String condition;

        Trigger(String label, String condition) {
            this.label = label;
            this.condition = condition;
        }
    }

    /**
     * @param pet the uuid of an owned pet
     * @param except no swap while a pet of this type is out, or null; the menu says "Except if:" then "Rat is equipped."
     */
    record Rule(Trigger trigger, UUID pet, Pet.Type except, boolean enabled) {
        Rule toggled() {
            return new Rule(trigger, pet, except, !enabled);
        }
    }

    /** Ready-made rule sets for {@code /sim autopet preset}. */
    enum RuleSet {
        /**
         * SBO's guide, "Two Griffins": a Mythic Griffin with a Four-Eyed Fish on dig and on kill, one with a Hephaestus
         * Relic on enter combat [sbo diana.json]. A Golden Dragon to swap to by hand comes with it [user].
         */
        DIANA,
        /** SBO's guide, "Rat cheese buff": on throw rod a Griffin unless one is out, a Rat unless one is out [sbo]. */
        RAT
    }

    private Autopet() {}

    /** Adds what is missing for the preset and puts its rules in place: DIANA replaces every rule, RAT adds two. */
    static String apply(RuleSet preset, Loadout loadout) {
        Pet fish = loadout.own(Pet.Type.GRIFFIN, Pet.Rarity.MYTHIC, Pet.Held.FOUR_EYED_FISH);
        switch (preset) {
            case DIANA -> {
                Pet dps = loadout.own(Pet.Type.GRIFFIN, Pet.Rarity.MYTHIC, Pet.Held.HEPHAESTUS_RELIC);
                loadout.own(Pet.Type.GOLDEN_DRAGON, Pet.Rarity.LEGENDARY, null);
                loadout.rules.clear();
                loadout.rules.add(new Rule(Trigger.DIG_BURROW, fish.uuid(), null, true));
                loadout.rules.add(new Rule(Trigger.KILL_MOB, fish.uuid(), null, true));
                loadout.rules.add(new Rule(Trigger.ENTER_COMBAT, dps.uuid(), null, true));
                return "Autopet: the Four-Eyed Griffin on dig and kill, the DPS Griffin on enter combat; a Golden Dragon to swap to.";
            }
            case RAT -> {
                Pet rat = loadout.own(Pet.Type.RAT, Pet.Rarity.LEGENDARY, null);
                loadout.rules.add(new Rule(Trigger.THROW_ROD, fish.uuid(), Pet.Type.GRIFFIN, true));
                loadout.rules.add(new Rule(Trigger.THROW_ROD, rat.uuid(), Pet.Type.RAT, true));
                return "Autopet: the rod rules for the Rat. The sim has no rod, so they never fire.";
            }
        }
        return null;
    }

    /** The first enabled rule for this that would change the pet, and its pet; null for none. */
    static Pet pick(Loadout loadout, Trigger trigger) {
        for (Rule rule : loadout.rules) {
            if (!rule.enabled() || rule.trigger() != trigger) continue;
            if (rule.except() != null && loadout.pet != null && loadout.pet.type() == rule.except()) continue;
            Pet pet = loadout.owned(rule.pet());
            if (pet != null && !pet.equals(loadout.pet)) return pet;
        }
        return null;
    }

    /** One line per rule, for {@code /sim autopet list}. */
    static List<String> list(Loadout loadout) {
        List<String> lines = new ArrayList<>();
        int number = 1;
        for (Rule rule : loadout.rules) {
            Pet pet = loadout.owned(rule.pet());
            lines.add("§7#" + number++ + " §e" + rule.trigger().label + "§7: " + (pet == null ? "§ca pet you no longer have" : pet.label())
                + (rule.except() != null ? "§7, except with a " + rule.except().label + " out" : "") + (rule.enabled() ? "" : " §c(disabled)"));
        }
        if (lines.isEmpty()) lines.add("No Autopet rules. /sim autopet preset diana sets up the guide's.");
        return lines;
    }

    /** "On Dig Burrow" with SBO's lines: Autopet Rule #n, When:, Except if:, Equip:, Held Item:, RULE IS DISABLED [sbo PetRulesReader]. */
    static List<String> lore(Rule rule, int number, Pet pet) {
        List<String> lore = new ArrayList<>();
        lore.add("§8Autopet Rule #" + number);
        lore.add("");
        lore.add("§7When:");
        lore.add("§f" + rule.trigger().condition);
        if (rule.except() != null) {
            lore.add("");
            lore.add("§7Except if:");
            lore.add("§f" + rule.except().label + " is equipped.");
        }
        lore.add("");
        lore.add("§7Equip: " + (pet == null ? "§cNothing" : pet.name()));
        if (pet != null && pet.held() != null) lore.add("§7Held Item: " + pet.held().colour + pet.held().label);
        lore.add("");
        if (!rule.enabled()) {
            lore.add("§c§lRULE IS DISABLED");
            lore.add("");
        }
        lore.add(rule.enabled() ? "§eClick to disable!" : "§eClick to enable!");
        return lore;
    }
}
