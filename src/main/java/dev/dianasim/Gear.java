package dev.dianasim;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.ItemLore;

/**
 * The Diana gear SBO's guide names, with the wiki's stats [wiki, read 2026-12-15]. Items carry Hypixel's custom data
 * (id, enchantments, modifier, rarity_upgrades), which is where SBO's GearScan looks. Their vanilla armor is taken off:
 * only the SkyBlock stats count.
 */
enum Gear {
    CROWN_OF_AVARICE(Slot.HELMET, "CROWN_OF_AVARICE", "Crown of Avarice", Items.GOLDEN_HELMET, 0,
        Map.of(Stat.HEALTH, 200.0, Stat.DEFENSE, 100.0), "ancient",
        "§6Ability: Overindulgence", "§7Mythological mobs deal §c1.5x §7damage.",
        "§7You gain §65x §7Coins from Griffin Burrows and", "§7Mythological mobs, but they are consumed by this helmet.",
        "§7+§b1 Magic Find §7and §c+0.015x §7Damage on", "§7Mythological mobs for each digit of Coins consumed."),
    HIGH_CLASS_ARCHFIEND_HELMET(Slot.HELMET, "HIGH_CLASS_ARCHFIEND_HELMET", "High Class Archfiend Helmet", Items.LEATHER_HELMET,
        0x8B0000, Map.of(), "ancient",
        "§6Ability: Double or Nothing", "§7While worn, Mob Drops have a §a50% §7chance to be",
        "§6§lDOUBLED§7, and a §a50% §7chance to be §c§lDELETED§7."),
    CRIMSON_HELMET(Slot.HELMET, "CRIMSON_HELMET", "Crimson Helmet", Items.LEATHER_HELMET, 0xE65300, Map.of(), "ancient"),
    MYTHOS_HELMET(Slot.HELMET, "MYTHOS_HELMET", "Mythos Helmet", Items.GOLDEN_HELMET, 0,
        mythos(100, 50, 20), "ancient"),
    CRIMSON_CHESTPLATE(Slot.CHESTPLATE, "CRIMSON_CHESTPLATE", "Crimson Chestplate", Items.LEATHER_CHESTPLATE, 0xFF6F0C, Map.of(), "ancient"),
    MYTHOS_CHESTPLATE(Slot.CHESTPLATE, "MYTHOS_CHESTPLATE", "Mythos Chestplate", Items.GOLDEN_CHESTPLATE, 0,
        mythos(160, 80, 50), "ancient"),
    CRIMSON_LEGGINGS(Slot.LEGGINGS, "CRIMSON_LEGGINGS", "Crimson Leggings", Items.LEATHER_LEGGINGS, 0xE66105, Map.of(), "ancient"),
    MYTHOS_LEGGINGS(Slot.LEGGINGS, "MYTHOS_LEGGINGS", "Mythos Leggings", Items.GOLDEN_LEGGINGS, 0,
        mythos(140, 70, 40), "ancient"),
    CRIMSON_BOOTS(Slot.BOOTS, "CRIMSON_BOOTS", "Crimson Boots", Items.LEATHER_BOOTS, 0xE65300, Map.of(), "ancient"),
    MYTHOS_BOOTS(Slot.BOOTS, "MYTHOS_BOOTS", "Mythos Boots", Items.GOLDEN_BOOTS, 0,
        mythos(80, 60, 10), "ancient"),
    MYTHOS_NECKLACE(Slot.NECKLACE, "MYTHOS_NECKLACE", "Mythos Necklace", Items.GOLD_NUGGET, 0, mythos(25, 15, 15), "strengthened"),
    MYTHOS_CLOAK(Slot.CLOAK, "MYTHOS_CLOAK", "Mythos Cloak", Items.FEATHER, 0, mythos(25, 15, 15), "strengthened"),
    GOLDEN_FLEECE(Slot.CLOAK, "GOLDEN_FLEECE", "Golden Fleece", Items.WOOL.yellow(), 0, Map.of(), "strengthened",
        "§7Grants §b+5 Magic Find §7on Mythological mobs", "§7and §a+15 Tracking§7."),
    MYTHOS_BELT(Slot.BELT, "MYTHOS_BELT", "Mythos Belt", Items.LEAD, 0, mythos(25, 15, 15), "bloodshot"),
    MYTHOS_BRACELET(Slot.BRACELET, "MYTHOS_BRACELET", "Mythos Bracelet", Items.GOLD_INGOT, 0, mythos(25, 15, 15), "strengthened"),
    DAEDALUS_BLADE(Slot.WEAPON, "DAEDALUS_AXE", "Daedalus Blade", Items.GOLDEN_AXE, 0, Map.of(), null,
        "§7Gains §c+4 Damage §7per Taming level and copies", "§7the base Combat stats of your active Pet."),
    FRAGGED_DAEDALUS_BLADE(Slot.WEAPON, "STARRED_DAEDALUS_AXE", "Daedalus Blade", Items.GOLDEN_AXE, 0, Map.of(), null,
        "§7Gains §c+5 Damage §7per Taming level and copies", "§7the base Combat stats of your active Pet."),
    SWORD_OF_REVELATIONS(Slot.WEAPON, "SWORD_OF_REVELATIONS", "Sword of Revelations", Items.GOLDEN_SWORD, 0,
        Map.of(Stat.DAMAGE, 180.0, Stat.STRENGTH, 50.0), "suspicious",
        "§7Deals §c1.5x §7damage to Mythological mobs", "§7and grants §b+5 Magic Find §7on them.");

    enum Slot {
        HELMET(EquipmentSlot.HEAD, "HELMET"), CHESTPLATE(EquipmentSlot.CHEST, "CHESTPLATE"), LEGGINGS(EquipmentSlot.LEGS, "LEGGINGS"),
        BOOTS(EquipmentSlot.FEET, "BOOTS"), NECKLACE(null, "NECKLACE"), CLOAK(null, "CLOAK"), BELT(null, "BELT"),
        BRACELET(null, "BRACELET"), WEAPON(null, "SWORD");

        /** Where it is worn on the body; null for the equipment of /equipment and the weapon. */
        final EquipmentSlot body;
        final String type;

        Slot(EquipmentSlot body, String type) {
            this.body = body;
            this.type = type;
        }

        boolean equipment() {
            return this == NECKLACE || this == CLOAK || this == BELT || this == BRACELET;
        }

        String label() {
            return name().charAt(0) + name().substring(1).toLowerCase(Locale.ROOT);
        }
    }

    /** The five tiers of Crimson armor [wiki]. The name and id of a piece start with the tier. */
    enum CrimsonTier {
        BASIC(""), HOT("Hot"), BURNING("Burning"), FIERY("Fiery"), INFERNAL("Infernal");

        final String prefix;

        CrimsonTier(String prefix) {
            this.prefix = prefix;
        }

        /** Health, Defense, Strength, Crit Damage, Intelligence of each piece [wiki table]. */
        private static final int[][][] STATS = {
            {{160, 50, 30, 20, 15}, {230, 65, 30, 20, 5}, {205, 55, 30, 20, 5}, {130, 40, 30, 20, 5}},
            {{202, 63, 38, 25, 19}, {290, 82, 38, 25, 6}, {258, 69, 38, 25, 6}, {164, 50, 38, 25, 6}},
            {{254, 79, 48, 32, 24}, {365, 103, 48, 32, 8}, {325, 87, 48, 32, 8}, {206, 64, 48, 32, 8}},
            {{320, 100, 60, 40, 30}, {460, 130, 60, 40, 10}, {410, 110, 60, 40, 10}, {260, 80, 60, 40, 10}},
            {{403, 126, 76, 50, 38}, {580, 164, 76, 50, 13}, {517, 139, 76, 50, 13}, {328, 101, 76, 50, 13}}};

        Map<Stat, Double> stats(Slot slot) {
            int[] s = STATS[ordinal()][slot.ordinal()];
            Map<Stat, Double> stats = new EnumMap<>(Stat.class);
            stats.put(Stat.HEALTH, (double) s[0]);
            stats.put(Stat.DEFENSE, (double) s[1]);
            stats.put(Stat.STRENGTH, (double) s[2]);
            stats.put(Stat.CRIT_DAMAGE, (double) s[3]);
            stats.put(Stat.INTELLIGENCE, (double) s[4]);
            return stats;
        }

        /** Dominus: Ferocity a stack [wiki]. */
        double ferocity() {
            return switch (this) {
                case BURNING -> 1;
                case FIERY, INFERNAL -> 2;
                default -> 0;
            };
        }

        /** Dominus: additive damage a stack, Infernal only [wiki]. */
        double damage() {
            return this == INFERNAL ? 10 : 0;
        }

        String label() {
            return this == BASIC ? "Basic" : prefix;
        }
    }

    /** The guide's enchants on the Daedalus Blade [sbo]; only Sharpness, First Strike, Looting and Chimera do anything here. */
    static final Map<String, Integer> DAEDALUS_ENCHANTS = enchants("ultimate_chimera", 5, "critical", 7, "fire_aspect", 3,
        "first_strike", 5, "giant_killer", 7, "looting", 7, "prosecute", 6, "scavenger", 6, "sharpness", 7, "smite", 7,
        "venomous", 7, "vicious", 5);
    private static final Map<String, Integer> ARMOR_ENCHANTS = enchants("ultimate_wisdom", 5, "growth", 7, "protection", 7,
        "rejuvenate", 5, "strong_vitality", 10);
    /** Crown of Avarice: full at 1B coins [wiki]. */
    static final long CROWN_FULL = 1_000_000_000L;

    final Slot slot;
    final String id;
    private final String name;
    private final Item item;
    private final int colour;
    private final Map<Stat, Double> stats;
    private final String reforge;
    private final List<String> ability;

    Gear(Slot slot, String id, String name, Item item, int colour, Map<Stat, Double> stats, String reforge, String... ability) {
        this.slot = slot;
        this.id = id;
        this.name = name;
        this.item = item;
        this.colour = colour;
        this.stats = stats;
        this.reforge = reforge;
        this.ability = List.of(ability);
    }

    private static Map<Stat, Double> mythos(double health, double defense, double strength) {
        return Map.of(Stat.HEALTH, health, Stat.DEFENSE, defense, Stat.STRENGTH, strength);
    }

    private static Map<String, Integer> enchants(Object... pairs) {
        Map<String, Integer> map = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) map.put((String) pairs[i], (Integer) pairs[i + 1]);
        return map;
    }

    boolean crimson() {
        return name.startsWith("Crimson");
    }

    boolean mythos() {
        return name.startsWith("Mythos");
    }

    boolean daedalus() {
        return this == DAEDALUS_BLADE || this == FRAGGED_DAEDALUS_BLADE;
    }

    /** The stats it gives, Mythos' Might already doubled: the sim is always the Hub during the ritual. */
    Map<Stat, Double> stats(Loadout loadout) {
        Map<Stat, Double> stats = new EnumMap<>(Stat.class);
        if (crimson()) stats.putAll(loadout.crimsonTier.stats(slot));
        else stats.putAll(this.stats);
        if (mythos()) stats.replaceAll((stat, value) -> value * 2);
        if (daedalus()) {
            stats.put(Stat.DAMAGE, (this == FRAGGED_DAEDALUS_BLADE ? 5.0 : 4.0) * loadout.taming);
            // It copies the summoned pet's base stats, without its held item [guess]; Chimera adds 20% of them a level
            // [guess: "up to 200%"].
            double copies = 1 + 0.2 * DAEDALUS_ENCHANTS.get("ultimate_chimera");
            if (loadout.pet != null) loadout.pet.baseStats().forEach((stat, value) -> stats.merge(stat, value * copies, Double::sum));
        }
        return stats;
    }

    Map<String, Integer> enchantments() {
        if (daedalus()) return DAEDALUS_ENCHANTS;
        if (slot.body != null) {
            Map<String, Integer> armor = new LinkedHashMap<>(ARMOR_ENCHANTS);
            if (slot == Slot.LEGGINGS) armor.put("smarty_pants", 5);
            if (slot == Slot.BOOTS) {
                armor.put("depth_strider", 3);
                armor.put("feather_falling", 10);
                armor.put("sugar_rush", 3);
            }
            return armor;
        }
        if (this == MYTHOS_NECKLACE) return Map.of("ultimate_the_one", 5);
        return Map.of();
    }

    /** The item, as Hypixel would send it. */
    ItemStack stack(Loadout loadout) {
        String fullName = crimson() ? (loadout.crimsonTier == CrimsonTier.BASIC ? name : loadout.crimsonTier.prefix + " " + name) : name;
        String fullId = crimson() && loadout.crimsonTier != CrimsonTier.BASIC
            ? loadout.crimsonTier.name() + "_" + id : id;
        CompoundTag tag = new CompoundTag();
        tag.putString("id", fullId);
        CompoundTag enchants = new CompoundTag();
        enchantments().forEach(enchants::putInt);
        if (!enchants.isEmpty()) tag.put("enchantments", enchants);
        if (reforge != null) tag.putString("modifier", reforge);
        tag.putInt("rarity_upgrades", 1);
        if (this == CROWN_OF_AVARICE) tag.putLong("collected_coins", loadout.crownCoins);

        ItemStack stack = new ItemStack(item);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        String reforgeName = reforge == null ? "" : Character.toUpperCase(reforge.charAt(0)) + reforge.substring(1) + " ";
        stack.set(DataComponents.CUSTOM_NAME, plain(rarityColour() + reforgeName + fullName));
        stack.set(DataComponents.LORE, new ItemLore(lore(loadout).stream().<Component>map(Gear::plain).toList()));
        stack.set(DataComponents.UNBREAKABLE, Unit.INSTANCE);
        stack.set(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        if (colour != 0) stack.set(DataComponents.DYED_COLOR, new DyedItemColor(colour));
        return stack;
    }

    private List<String> lore(Loadout loadout) {
        List<String> lore = new ArrayList<>();
        Map<Stat, Double> stats = stats(loadout);
        for (Stat stat : Stat.values()) {
            Double value = stats.get(stat);
            if (value == null || value == 0) continue;
            boolean red = stat == Stat.DAMAGE || stat == Stat.STRENGTH || stat == Stat.CRIT_CHANCE || stat == Stat.CRIT_DAMAGE
                || stat == Stat.ATTACK_SPEED || stat == Stat.FEROCITY;
            boolean percent = stat == Stat.CRIT_CHANCE || stat == Stat.CRIT_DAMAGE || stat == Stat.ATTACK_SPEED;
            lore.add("§7" + stat.label + ": " + (red ? "§c" : "§a") + "+" + number(value) + (percent ? "%" : ""));
        }
        Map<String, Integer> enchants = enchantments();
        if (!enchants.isEmpty()) {
            lore.add("");
            List<String> names = new ArrayList<>();
            enchants.forEach((enchant, level) -> names.add((enchant.startsWith("ultimate_") ? "§d§l" : "§9") + enchantName(enchant)
                + " " + roman(level)));
            for (int i = 0; i < names.size(); i += 3) lore.add(String.join("§9, ", names.subList(i, Math.min(names.size(), i + 3))));
        }
        if (!ability.isEmpty()) {
            lore.add("");
            lore.addAll(ability);
        }
        if (this == CROWN_OF_AVARICE) {
            lore.add("");
            lore.add("§7Coins Consumed: §6" + String.format(Locale.US, "%,d", loadout.crownCoins));
            // SBO reads this line for the crown's Magic Find [sbo GearScan].
            lore.add("§7+" + digits(loadout.crownCoins) + "✯ Magic Find");
            lore.add("§7Damage: §cx" + number(crownDamage(loadout.crownCoins)));
        }
        if (daedalus()) {
            boolean fragged = this == FRAGGED_DAEDALUS_BLADE;
            int tiers = loadout.bestiaryTiers();
            lore.add("");
            lore.add("§7Grants §c+" + (fragged ? "1.5" : "1") + "% Damage §7and §b+" + (fragged ? "0.2" : "0.1") + " Magic Find");
            lore.add("§7on Mythological mobs per Bestiary tier.");
            lore.add("§7Mythological Bestiary tiers: §a" + tiers);
            // SBO reads the crown's and this one's own Magic Find from a line that starts with the number [sbo GearScan].
            lore.add("§7+" + number((fragged ? 0.2 : 0.1) * tiers) + "✯ Magic Find");
            lore.add("§7+" + number((fragged ? 1.5 : 1.0) * tiers) + "% Damage");
        }
        if (this == HIGH_CLASS_ARCHFIEND_HELMET) {
            lore.add("");
            lore.add("§7Doubled: " + (loadout.archfiendDoubled.isEmpty() ? "§8nothing yet" : String.join("§7, ", loadout.archfiendDoubled)));
            lore.add("§7Deleted: " + (loadout.archfiendDeleted.isEmpty() ? "§8nothing yet" : String.join("§7, ", loadout.archfiendDeleted)));
        }
        if (mythos()) {
            lore.add("");
            lore.add("§6Ability: Mythos' Might");
            lore.add("§7Grants §a2x §7this " + (slot.equipment() ? "equipment's" : "armor's") + " stats while in The Hub");
            lore.add("§7during Diana's Mythological Ritual.");
        }
        lore.add("");
        // Recombobulated, as the guide wants: one rarity up.
        lore.add(this == SWORD_OF_REVELATIONS ? "§6§l§ka§r §6§lLEGENDARY " + slot.type + " §6§l§ka"
            : "§d§l§ka§r §d§lMYTHIC " + slot.type + " §d§l§ka");
        return lore;
    }

    private String rarityColour() {
        return this == SWORD_OF_REVELATIONS ? "§6" : "§d";
    }

    static int digits(long coins) {
        return coins <= 0 ? 0 : String.valueOf(Math.min(coins, CROWN_FULL)).length();
    }

    /** ×(1 + 0.015 × digits of coins consumed) [wiki]. */
    static double crownDamage(long coins) {
        return 1 + 0.015 * digits(coins);
    }

    static String enchantName(String id) {
        String[] words = id.replace("ultimate_", "").split("_");
        StringBuilder name = new StringBuilder();
        for (String word : words) {
            if (!name.isEmpty()) name.append(' ');
            name.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return name.toString();
    }

    static String roman(int number) {
        String[] romans = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
        return number >= 0 && number < romans.length ? romans[number] : String.valueOf(number);
    }

    private static String number(double value) {
        return value == Math.rint(value) ? String.format(Locale.US, "%,d", (long) value) : String.format(Locale.US, "%.3f", value).replaceAll("0+$", "");
    }

    private static Component plain(String text) {
        return Component.literal(text).withStyle(style -> style.withItalic(false));
    }

    static Gear byId(String id) {
        for (Gear gear : values()) if (gear.id.equals(id) || id.endsWith("_" + gear.id) && gear.crimson()) return gear;
        return null;
    }

    static List<Gear> of(Slot slot) {
        return Arrays.stream(values()).filter(gear -> gear.slot == slot).toList();
    }
}
