package dev.dianasim;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;

/**
 * Hypixel's menus that SBO's Diana guide reads, at the titles and with the lore its readers match [sbo:
 * BestiaryReader, StatsMenuReader, EquipmentReader, PetReader, PetRulesReader, and MenuGuide for the way through them]. Everything
 * in them comes from the player's {@link Loadout}. What is around those lines is a [guess] at Hypixel's look.
 */
public final class SkyblockMenu extends ChestMenu {
    public enum Page {
        STATS("Stats & Equipment"), BREAKDOWN("Your Stats Breakdown"),
        MAGIC_FIND("Stats ➜ Magic Find"), MAGIC_FIND_FLAT("Magic Find ➜ Flat Bonuses"),
        TRACKING("Stats ➜ Tracking"), TRACKING_FLAT("Tracking ➜ Flat Bonuses"),
        EQUIPMENT("Your Equipment and Stats"), BESTIARY("Bestiary"), MYTHOLOGICAL("Bestiary ➜ Mythological Creatures"),
        PETS("Pets"),
        /** SBO wants a title that starts with "Autopet" [sbo PetRulesReader]; the rest is a [guess]. */
        AUTOPET("Autopet Rules");

        final String title;

        Page(String title) {
            this.title = title;
        }
    }

    private static final int ROWS = 6;
    private static final int SIZE = ROWS * 9;
    private static final int GO_BACK = 48;
    private static final int CLOSE = 49;

    // Stats & Equipment
    private static final int[] ARMOR_SLOTS = {10, 19, 28, 37};
    private static final int[] EQUIPMENT_SLOTS = {11, 20, 29, 38};
    private static final int PET_SLOT = 47;
    private static final int COMBAT_STATS = 15;
    static final int MISC_STATS = 16;
    // Your Stats Breakdown
    static final int BREAKDOWN_MAGIC_FIND = 20;
    static final int BREAKDOWN_TRACKING = 22;
    // Stat pages
    static final int FLAT_BONUSES = 22;
    private static final int GROUP_BY_CATEGORY = 50;
    private static final int FLATTEN = 51;
    private static final int OVERVIEW_SHOWN = 5;
    // Bestiary
    static final int FAMILY = 22;
    static final int[] MOB_SLOTS = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23};
    // Pets: 28 a page, as on Hypixel; more than that are left out [guess on the layout].
    static final int[] PET_SLOTS = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34,
        37, 38, 39, 40, 41, 42, 43};
    static final int AUTOPET = 4;
    // Autopet: a rule a slot, in order.
    static final int[] RULE_SLOTS = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25};

    private final SimPlayer sim;
    private final SimpleContainer box;
    private final Page page;

    private SkyblockMenu(int id, Inventory inventory, SimPlayer sim, SimpleContainer box, Page page) {
        super(MenuType.GENERIC_9x6, id, inventory, box, ROWS);
        this.sim = sim;
        this.box = box;
        this.page = page;
        draw();
    }

    static void open(SimPlayer sim, ServerPlayer player, Page page) {
        player.openMenu(new SimpleMenuProvider((id, inventory, who) -> new SkyblockMenu(id, inventory, sim, new SimpleContainer(SIZE), page),
            Component.literal(page.title)));
    }

    Page page() {
        return page;
    }

    @Override
    public void clicked(int slot, int button, ContainerInput input, Player player) {
        if (slot >= 0 && slot < SIZE && (input == ContainerInput.PICKUP || input == ContainerInput.QUICK_MOVE)) {
            click(slot, (ServerPlayer) player);
        }
        setCarried(ItemStack.EMPTY);
        sendAllDataToRemote();
    }

    @Override
    public ItemStack quickMoveStack(Player player, int slot) {
        return ItemStack.EMPTY;
    }

    private void click(int slot, ServerPlayer player) {
        if (slot == CLOSE) {
            player.closeContainer();
            return;
        }
        Page next = switch (page) {
            case STATS -> slot == MISC_STATS ? Page.BREAKDOWN : null;
            case BREAKDOWN -> slot == BREAKDOWN_MAGIC_FIND ? Page.MAGIC_FIND : slot == BREAKDOWN_TRACKING ? Page.TRACKING
                : slot == GO_BACK ? Page.STATS : null;
            case MAGIC_FIND -> slot == FLAT_BONUSES ? Page.MAGIC_FIND_FLAT : slot == GO_BACK ? Page.BREAKDOWN : null;
            case TRACKING -> slot == FLAT_BONUSES ? Page.TRACKING_FLAT : slot == GO_BACK ? Page.BREAKDOWN : null;
            case MAGIC_FIND_FLAT -> slot == GO_BACK ? Page.MAGIC_FIND : null;
            case TRACKING_FLAT -> slot == GO_BACK ? Page.TRACKING : null;
            case BESTIARY -> slot == FAMILY ? Page.MYTHOLOGICAL : null;
            case MYTHOLOGICAL -> slot == GO_BACK ? Page.BESTIARY : null;
            case EQUIPMENT -> null;
            case PETS -> {
                if (slot == AUTOPET) yield Page.AUTOPET;
                clickPet(slot, player);
                yield null;
            }
            case AUTOPET -> {
                if (slot == GO_BACK) yield Page.PETS;
                for (int i = 0; i < RULE_SLOTS.length; i++) {
                    if (RULE_SLOTS[i] == slot) {
                        sim.toggleRule(i);
                        draw();
                    }
                }
                yield null;
            }
        };
        if (next != null) open(sim, player, next);
    }

    /** A click on a pet summons it, or despawns the summoned one, with the chat lines SBO reads. */
    private void clickPet(int slot, ServerPlayer player) {
        List<Pet> pets = sim.loadout().pets;
        for (int i = 0; i < PET_SLOTS.length && i < pets.size(); i++) {
            if (PET_SLOTS[i] != slot) continue;
            Pet pet = pets.get(i);
            sim.summonPet(pet.equals(sim.loadout().pet) ? null : pet);
            player.closeContainer();
        }
    }

    private void draw() {
        for (int i = 0; i < SIZE; i++) box.setItem(i, item(Items.STAINED_GLASS_PANE.black(), " ", List.of()));
        box.setItem(CLOSE, item(Items.BARRIER, "§cClose", List.of()));
        switch (page) {
            case STATS -> drawStats();
            case BREAKDOWN -> drawBreakdown();
            case MAGIC_FIND -> drawOverview("Magic Find", "§b", "✯", magicFindSources());
            case TRACKING -> drawOverview("Tracking", "§a", "⚚", trackingSources());
            case MAGIC_FIND_FLAT -> drawFlat("§b", "✯", magicFindSources());
            case TRACKING_FLAT -> drawFlat("§a", "⚚", trackingSources());
            case EQUIPMENT -> drawEquipment();
            case BESTIARY -> box.setItem(FAMILY, item(Items.ENCHANTED_BOOK, "§aMythological Creatures", List.of(
                "§7Diana's mythological mobs.", "", "§eClick to view!")));
            case MYTHOLOGICAL -> drawMythological();
            case PETS -> drawPets();
            case AUTOPET -> drawAutopet();
        }
        if (page != Page.STATS && page != Page.EQUIPMENT && page != Page.BESTIARY && page != Page.PETS) {
            box.setItem(GO_BACK, item(Items.ARROW, "§aGo Back", List.of()));
        }
        broadcastChanges();
    }

    private void drawStats() {
        drawWorn(ARMOR_SLOTS, EQUIPMENT_SLOTS);
        Stats stats = sim.stats();
        List<String> combat = new ArrayList<>();
        for (Stat stat : Stat.values()) {
            if (stat == Stat.DAMAGE) continue;
            boolean percent = stat == Stat.CRIT_CHANCE || stat == Stat.CRIT_DAMAGE || stat == Stat.ATTACK_SPEED;
            combat.add(stat.colour + stat.symbol + " " + stat.label + " §f" + number(stats.get(stat)) + (percent ? "%" : ""));
        }
        box.setItem(COMBAT_STATS, item(Items.DIAMOND_SWORD, "§cCombat Stats", combat));
        // SBO reads the totals here: a line ending in "Magic Find 101.5" and one in "Tracking 65.5" [sbo].
        box.setItem(MISC_STATS, item(Items.CHEST, "§dMiscellaneous Stats", List.of(
            "§b✯ Magic Find §f" + number(total(magicFindSources())),
            "§a⚚ Tracking §f" + number(total(trackingSources())),
            "", "§eClick to view!")));
    }

    private void drawWorn(int[] armorSlots, int[] equipmentSlots) {
        Loadout loadout = sim.loadout();
        Gear.Slot[] armor = {Gear.Slot.HELMET, Gear.Slot.CHESTPLATE, Gear.Slot.LEGGINGS, Gear.Slot.BOOTS};
        Gear.Slot[] equipment = {Gear.Slot.NECKLACE, Gear.Slot.CLOAK, Gear.Slot.BELT, Gear.Slot.BRACELET};
        for (int i = 0; i < 4; i++) {
            Gear worn = loadout.gear(armor[i]);
            box.setItem(armorSlots[i], worn != null ? worn.stack(loadout) : item(Items.STAINED_GLASS_PANE.gray(),
                "§7Empty " + armor[i].label() + " Slot", List.of()));
            Gear piece = loadout.gear(equipment[i]);
            box.setItem(equipmentSlots[i], piece != null ? piece.stack(loadout) : item(Items.STAINED_GLASS_PANE.gray(),
                "§7Empty " + equipment[i].label() + " Slot", List.of()));
        }
        box.setItem(PET_SLOT, loadout.pet == null ? item(Items.BONE, "§7No pet selected", List.of()) : pet(loadout.pet, true));
    }

    private void drawBreakdown() {
        box.setItem(BREAKDOWN_MAGIC_FIND, item(Items.RABBIT_FOOT, "§b✯ Magic Find", List.of(
            "§7Value: §b" + number(total(magicFindSources())), "", "§eClick to view!")));
        box.setItem(BREAKDOWN_TRACKING, item(Items.COMPASS, "§a⚚ Tracking", List.of(
            "§7Value: §a" + number(total(trackingSources())), "", "§eClick to view!")));
        box.setItem(GO_BACK, item(Items.ARROW, "§aGo Back", List.of()));
    }

    /** "Adds up to: +X" and the biggest sources as "+X★ Name", the rest hidden [sbo StatsMenuReader]. */
    private void drawOverview(String stat, String colour, String symbol, Map<String[], Double> sources) {
        List<String> lore = new ArrayList<>();
        lore.add("§7Adds up to: " + colour + "+" + number(total(sources)) + symbol);
        lore.add("");
        List<Map.Entry<String[], Double>> biggest = sources.entrySet().stream()
            .sorted((a, b) -> Double.compare(b.getValue(), a.getValue())).toList();
        for (int i = 0; i < Math.min(OVERVIEW_SHOWN, biggest.size()); i++) {
            lore.add(colour + "+" + number(biggest.get(i).getValue()) + symbol + " §f" + biggest.get(i).getKey()[0]);
        }
        if (biggest.size() > OVERVIEW_SHOWN) lore.add("§8And " + (biggest.size() - OVERVIEW_SHOWN) + " more...");
        lore.add("");
        lore.add("§eClick to view!");
        box.setItem(FLAT_BONUSES, item(Items.PAPER, "§aFlat Bonuses", lore));
        box.setItem(4, item(Items.BOOK, colour + symbol + " " + stat, List.of("§7Where your " + stat + " comes from.")));
    }

    /** One item per source: its category, then "Value: +X★" [sbo StatsMenuReader]. Group By Category is off. */
    private void drawFlat(String colour, String symbol, Map<String[], Double> sources) {
        int slot = 10;
        for (Map.Entry<String[], Double> source : sources.entrySet()) {
            if (slot % 9 == 8) slot += 2;
            if (slot >= 44) break;
            String[] name = source.getKey();
            box.setItem(slot++, item(Items.PAPER, "§a" + name[0], List.of("§8" + name[1], "", "§7Value: " + colour + "+"
                + number(source.getValue()) + symbol)));
        }
        box.setItem(GROUP_BY_CATEGORY, item(Items.CHEST, "§aGroup By Category", List.of("§7Enabled: §cOFF")));
        box.setItem(FLATTEN, item(Items.HOPPER, "§aFlatten Stats Menu", List.of("§7Enabled: §cOFF")));
    }

    private void drawEquipment() {
        drawWorn(new int[] {10, 19, 28, 37}, new int[] {11, 20, 29, 38});
    }

    /**
     * One item per mob: "Sphinx XVIII", its mob types, "+54 ✯ Magic Find", and "(MAX!)" or "Capped at Tier 20"
     * [sbo BestiaryReader].
     */
    private void drawMythological() {
        Loadout loadout = sim.loadout();
        for (int i = 0; i < MOB_SLOTS.length; i++) {
            SimMob.Kind kind = SimMob.Kind.values()[i];
            int tier = loadout.tier(kind);
            int max = Bestiary.maxTier(kind);
            int kills = loadout.kills.getOrDefault(kind, 0);
            List<String> lore = new ArrayList<>();
            lore.add("§7Kills: §a" + String.format(Locale.US, "%,d", kills));
            lore.add("");
            List<String> types = new ArrayList<>();
            for (String type : Bestiary.types(kind)) types.add(typeSymbol(type) + " " + type);
            lore.add("§7Mob Types: " + String.join("§7, ", types));
            lore.add("");
            lore.add("§7Bonuses:");
            lore.add("§7+" + number(Bestiary.MAGIC_FIND_PER_TIER * tier) + " §b✯ Magic Find");
            lore.add("");
            if (tier == max) lore.add("§a§l(MAX!)");
            else {
                lore.add("§7Progress to Tier " + SimPlayer.roman(tier + 1) + ": §e" + kills + "§6/§e" + Bestiary.killsFor(kind, tier + 1));
                lore.add("§8Capped at Tier " + max);
            }
            ItemStack stack = item(Items.PLAYER_HEAD, "§a" + Bestiary.name(kind) + (tier == 0 ? "" : " " + SimPlayer.roman(tier)), lore);
            box.setItem(MOB_SLOTS[i], stack);
        }
    }

    private static String typeSymbol(String type) {
        return switch (type) {
            case "Mythological" -> "§2✿";
            case "Humanoid" -> "§e✰";
            case "Animal" -> "§a☮";
            case "Construct" -> "§7⚙";
            case "Aquatic" -> "§3⚓";
            case "Elusive" -> "§d✧";
            default -> "§7?";
        };
    }

    private void drawPets() {
        Loadout loadout = sim.loadout();
        for (int i = 0; i < PET_SLOTS.length && i < loadout.pets.size(); i++) {
            Pet pet = loadout.pets.get(i);
            box.setItem(PET_SLOTS[i], pet(pet, pet.equals(loadout.pet)));
        }
        long on = loadout.rules.stream().filter(Autopet.Rule::enabled).count();
        box.setItem(AUTOPET, item(Items.REDSTONE, "§aAutopet", List.of("§7Equip pets automatically when", "§7something happens.", "",
            "§7Active rules: §a" + on, "", "§eClick to view!")));
    }

    /** One item per rule, its name the trigger, with the lines SBO reads; a click switches it [sbo PetRulesReader]. */
    private void drawAutopet() {
        Loadout loadout = sim.loadout();
        for (int i = 0; i < RULE_SLOTS.length && i < loadout.rules.size(); i++) {
            Autopet.Rule rule = loadout.rules.get(i);
            box.setItem(RULE_SLOTS[i], item(rule.enabled() ? Items.DYE.lime() : Items.DYE.gray(), (rule.enabled() ? "§a" : "§c")
                + rule.trigger().label, Autopet.lore(rule, i + 1, loadout.owned(rule.pet()))));
        }
        if (loadout.rules.isEmpty()) {
            box.setItem(22, item(Items.BARRIER, "§cNo Rules", List.of("§7/sim autopet preset diana", "§7sets up the guide's.")));
        }
    }

    /**
     * A pet as the Pets menu shows it: "[Lvl 100] Griffin" in its rarity colour, with petInfo, its stats and "Held
     * Item:" in the lore, and "Click to despawn!" on the summoned one [sbo PetReader].
     */
    private ItemStack pet(Pet pet, boolean summoned) {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", "PET");
        tag.putString("petInfo", pet.petInfo(summoned));
        tag.putString("uuid", pet.uuid().toString());
        List<String> lore = new ArrayList<>();
        lore.add("§8Combat Pet");
        lore.add("");
        for (Map.Entry<Stat, Double> stat : pet.stats().entrySet()) {
            lore.add("§7" + stat.getKey().label + ": §c+" + number(stat.getValue()));
        }
        if (pet.held() != null) {
            lore.add("");
            lore.add("§6Held Item: " + pet.held().colour + pet.held().label);
        }
        lore.add("");
        lore.add(summoned ? "§cClick to despawn!" : "§eClick to summon!");
        ItemStack stack = item(Items.PLAYER_HEAD, pet.name(), lore);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return stack;
    }

    /**
     * /stats Magic Find: what counts everywhere. Magic Find only against mythological or elusive mobs (Crown, Fleece,
     * King of Kings, the fish, the Bestiary, the Daedalus tiers, attributes) isn't in it [sbo: those sources have a
     * scope]. The profile's number is split into the guide's sources at the guide's values, the rest as accessories.
     */
    private Map<String[], Double> magicFindSources() {
        Loadout loadout = sim.loadout();
        Map<String[], Double> sources = new LinkedHashMap<>();
        double left = loadout.magicFind;
        Object[][] known = {{"Combat Skill", "Skills", 20.0}, {"Pet Score", "Pets", 13.0}, {"Booster Cookie", "Booster Cookie", 10.0},
            {"Magic Find", "Community Shop", 5.0}, {"Divine Gift", "Accessories", 5.0}, {"Four-leaf Clover", "Accessories", 4.0},
            {"Pulse Ring", "Accessories", 2.0}, {"Anguish Artifact", "Accessories", 1.5}, {"Bestiary Talisman", "Accessories", 1.0},
            {"Diana's Bookshelf", "Museum", 1.0}, {"Necron's Ladder", "Museum", 1.0}};
        for (Object[] source : known) {
            double value = Math.min(left, (double) source[2]);
            if (value <= 0) break;
            sources.put(new String[] {(String) source[0], (String) source[1]}, value);
            left -= value;
        }
        if (left > 0) sources.put(new String[] {"Accessory Power", "Accessories"}, left);
        if (loadout.godPotion) sources.put(new String[] {"Magic Find Effect", "Potion"}, Loadout.GOD_POTION_MAGIC_FIND);
        Gear weapon = loadout.gear(Gear.Slot.WEAPON);
        if (weapon != null && weapon.daedalus()) sources.put(new String[] {"Daedalus Blade", "Looting VII"}, 25.0);
        return sources;
    }

    /** /stats Tracking: the Golden Fleece, the Tracking attributes and the profile's number, split like Magic Find. */
    private Map<String[], Double> trackingSources() {
        Loadout loadout = sim.loadout();
        Map<String[], Double> sources = new LinkedHashMap<>();
        if (loadout.wears(Gear.GOLDEN_FLEECE)) sources.put(new String[] {"Golden Fleece", "Equipment"}, 15.0);
        double attributes = loadout.tracking(0) - loadout.tracking - (loadout.wears(Gear.GOLDEN_FLEECE) ? 15 : 0)
            - loadout.griffin.ancientEarth(0);
        if (attributes > 0) sources.put(new String[] {"Tracking", "Attribute"}, attributes);
        double left = loadout.tracking;
        Object[][] known = {{"Brain Food", "Consumable", 5.0}, {"Enderman Slayer", "Slayer", 5.0}, {"Elusive Hunter", "Carnival", 5.0},
            {"Bestiary Talisman", "Accessories", 2.0}, {"Diana's Bookshelf", "Museum", 1.0}, {"Future Calories Talisman", "Accessories", 0.5}};
        for (Object[] source : known) {
            double value = Math.min(left, (double) source[2]);
            if (value <= 0) break;
            sources.put(new String[] {(String) source[0], (String) source[1]}, value);
            left -= value;
        }
        if (left > 0) sources.put(new String[] {"Other", "Misc"}, left);
        return sources;
    }

    private static double total(Map<String[], Double> sources) {
        return sources.values().stream().mapToDouble(Double::doubleValue).sum();
    }

    private static String number(double value) {
        return value == Math.rint(value) ? String.format(Locale.US, "%,d", (long) value)
            : String.format(Locale.US, "%,.1f", value);
    }

    private static ItemStack item(Item icon, String name, List<String> lore) {
        ItemStack stack = new ItemStack(icon);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(name).withStyle(style -> style.withItalic(false)));
        stack.set(DataComponents.LORE, new ItemLore(lore.stream()
            .<Component>map(line -> Component.literal(line).withStyle(style -> style.withItalic(false))).toList()));
        return stack;
    }
}
