package dev.dianasim;

import java.util.Locale;

/**
 * The gear of the steps of SBO's guide [sbo diana.json]. Only gear: the profile stats, the pets, the spade and the
 * attributes stay as they are.
 */
enum Preset {
    /** "Start setup": Mythos everything, a plain Daedalus Blade. */
    EARLY("Mythos armor and equipment, Daedalus Blade"),
    /** "Crown of Avarice": a plain crown that levels, 10M in. */
    MID("Crown of Avarice (10M), Mythos armor and equipment, Daedalus Blade"),
    /** "Infernal Crimson and Fleece" and "Minmax". */
    MAX("1B Crown, Infernal Crimson, Mythos equipment, Golden Fleece, fragged Daedalus Blade");

    final String what;

    Preset(String what) {
        this.what = what;
    }

    void apply(Loadout loadout) {
        loadout.gear.clear();
        loadout.crimsonTier = Gear.CrimsonTier.INFERNAL;
        for (Gear piece : new Gear[] {Gear.MYTHOS_NECKLACE, Gear.MYTHOS_CLOAK, Gear.MYTHOS_BELT, Gear.MYTHOS_BRACELET}) {
            loadout.gear.put(piece.slot, piece);
        }
        switch (this) {
            case EARLY, MID -> {
                for (Gear piece : new Gear[] {Gear.MYTHOS_HELMET, Gear.MYTHOS_CHESTPLATE, Gear.MYTHOS_LEGGINGS, Gear.MYTHOS_BOOTS}) {
                    loadout.gear.put(piece.slot, piece);
                }
                loadout.gear.put(Gear.Slot.WEAPON, Gear.DAEDALUS_BLADE);
                if (this == MID) {
                    loadout.gear.put(Gear.Slot.HELMET, Gear.CROWN_OF_AVARICE);
                    loadout.crownCoins = 10_000_000;
                }
            }
            case MAX -> {
                loadout.gear.put(Gear.Slot.HELMET, Gear.CROWN_OF_AVARICE);
                loadout.crownCoins = Gear.CROWN_FULL;
                loadout.gear.put(Gear.Slot.CHESTPLATE, Gear.CRIMSON_CHESTPLATE);
                loadout.gear.put(Gear.Slot.LEGGINGS, Gear.CRIMSON_LEGGINGS);
                loadout.gear.put(Gear.Slot.BOOTS, Gear.CRIMSON_BOOTS);
                loadout.gear.put(Gear.Slot.CLOAK, Gear.GOLDEN_FLEECE);
                loadout.gear.put(Gear.Slot.WEAPON, Gear.FRAGGED_DAEDALUS_BLADE);
            }
        }
    }

    String label() {
        return name().charAt(0) + name().substring(1).toLowerCase(Locale.ROOT);
    }

    static Preset byName(String name) {
        for (Preset preset : values()) if (preset.name().equalsIgnoreCase(name)) return preset;
        return null;
    }
}
