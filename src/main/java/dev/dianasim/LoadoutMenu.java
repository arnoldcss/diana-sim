package dev.dianasim;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.component.DataComponents;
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
import net.minecraft.world.item.component.ItemLore;

/**
 * {@code /sim loadout}: pages with tabs along the top and the totals down the right, so a change shows what it does at
 * once. Nothing in it can be taken; a click changes the loadout and the chest is drawn again. The title is nothing SBO
 * reads menus by.
 */
final class LoadoutMenu extends ChestMenu {
    enum Page {
        PET("Pet, Spade & Weapon", Items.BONE), GEAR("Gear", Items.GOLDEN_CHESTPLATE), STATS("Stats", Items.PAPER),
        ATTRIBUTES("Attributes", Items.PRISMARINE_SHARD), BESTIARY("Bestiary", Items.WRITABLE_BOOK), PRESETS("Presets", Items.BOOK);

        final String label;
        final Item icon;

        Page(String label, Item icon) {
            this.label = label;
            this.icon = icon;
        }
    }

    private static final int ROWS = 6;
    private static final int SIZE = ROWS * 9;
    private static final int CLOSE = 8;
    /** The totals, down the right. */
    private static final int[] TOTALS = {17, 26, 35, 44, 53};

    // Pet, Spade & Weapon
    static final int GRIFFINS = 10;
    static final int SPADES = 19;
    private static final int ERUDITE = 23;
    private static final int SACKS = 24;
    private static final int COMPACTOR = 25;
    static final int WEAPONS = 28;
    private static final int FISH = 37;
    private static final int TAMING = 38;
    /** The pets that aren't Griffins, Legendary, holding nothing; then the Autopet rules. */
    static final int OTHER_PETS = 39;
    static final int AUTOPET = 43;
    private static final Item[] GRIFFIN_ICONS = {Items.BARRIER, Items.WOOL.white(), Items.WOOL.lime(), Items.WOOL.blue(),
        Items.WOOL.purple(), Items.WOOL.orange(), Items.WOOL.magenta()};

    // Gear: a column per slot, a row per choice, the last row empties the slot.
    private static final Gear.Slot[] GEAR_COLUMNS = {Gear.Slot.HELMET, Gear.Slot.CHESTPLATE, Gear.Slot.LEGGINGS, Gear.Slot.BOOTS,
        Gear.Slot.NECKLACE, Gear.Slot.CLOAK, Gear.Slot.BELT, Gear.Slot.BRACELET};
    private static final int NOTHING_ROW = 5;

    // Stats
    private static final Stat[] STAT_ORDER = {Stat.HEALTH, Stat.DEFENSE, Stat.STRENGTH, Stat.CRIT_CHANCE, Stat.CRIT_DAMAGE,
        Stat.ATTACK_SPEED, Stat.FEROCITY, Stat.INTELLIGENCE, Stat.HEALTH_REGEN, Stat.TRUE_DEFENSE, Stat.VITALITY};
    private static final int[] STAT_SLOTS = {9, 10, 11, 12, 13, 14, 15, 18, 19, 20, 21};
    private static final int MULTIPLIER = 22;
    private static final int TRACKING = 27;
    private static final int MAGIC_FIND = 28;
    private static final int CHARM = 29;
    private static final int GOD = 31;

    // Attributes
    static final int[] SHARD_SLOTS = {9, 10, 11, 12, 13, 14, 15, 18, 19, 20};
    private static final int RESET = 22;

    // Bestiary
    static final int[] BESTIARY_SLOTS = {9, 10, 11, 12, 13, 14, 15, 18, 19, 20, 21, 22};
    private static final int BESTIARY_MAX = 24;
    private static final int BESTIARY_NONE = 25;

    // Presets
    static final int[] PRESET_SLOTS = {11, 13, 15};

    private static final String CLICKS = "§eLeft §7+, §eright §7-, §eshift §7for bigger steps";

    private final SimPlayer sim;
    private final SimpleContainer box;
    private Page page;

    private LoadoutMenu(int id, Inventory inventory, SimPlayer sim, SimpleContainer box, Page page) {
        super(MenuType.GENERIC_9x6, id, inventory, box, ROWS);
        this.sim = sim;
        this.box = box;
        this.page = page;
        draw();
    }

    static void open(SimPlayer sim, ServerPlayer player) {
        open(sim, player, Page.PET);
    }

    static void open(SimPlayer sim, ServerPlayer player, Page page) {
        player.openMenu(new SimpleMenuProvider((id, inventory, who) -> new LoadoutMenu(id, inventory, sim, new SimpleContainer(SIZE), page),
            Component.literal("Diana Sim Loadout")));
    }

    Page page() {
        return page;
    }

    @Override
    public void clicked(int slot, int button, ContainerInput input, Player player) {
        if (slot >= 0 && slot < SIZE && (input == ContainerInput.PICKUP || input == ContainerInput.QUICK_MOVE)) {
            click(slot, button == 1, input == ContainerInput.QUICK_MOVE, (ServerPlayer) player);
            draw();
        }
        // Whatever the client thought it picked up goes back.
        setCarried(ItemStack.EMPTY);
        sendAllDataToRemote();
    }

    @Override
    public ItemStack quickMoveStack(Player player, int slot) {
        return ItemStack.EMPTY;
    }

    private void click(int slot, boolean right, boolean shift, ServerPlayer player) {
        if (slot == CLOSE) {
            player.closeContainer();
            return;
        }
        if (slot < Page.values().length) {
            page = Page.values()[slot];
            return;
        }
        String said = switch (page) {
            case PET -> clickPet(slot, right, shift);
            case GEAR -> clickGear(slot, right, shift);
            case STATS -> clickStats(slot, right, shift);
            case ATTRIBUTES -> clickAttributes(slot, right, shift);
            case BESTIARY -> clickBestiary(slot, right, shift);
            case PRESETS -> clickPresets(slot);
        };
        if (said != null) player.sendSystemMessage(Component.literal("§8[§dsim§8] §7" + said));
    }

    private String clickPet(int slot, boolean right, boolean shift) {
        Loadout loadout = sim.loadout();
        if (slot >= GRIFFINS && slot < GRIFFINS + Griffin.values().length) {
            String said = sim.setGriffin(Griffin.values()[slot - GRIFFINS]);
            sim.dressUp(); // the Daedalus Blade copies the pet
            return said;
        }
        if (slot >= SPADES && slot < SPADES + Spade.values().length) return sim.setSpade(Spade.values()[slot - SPADES]);
        Pet.Type[] others = otherPets();
        if (slot >= OTHER_PETS && slot < OTHER_PETS + others.length) {
            Pet.Type type = others[slot - OTHER_PETS];
            if (loadout.pet != null && loadout.pet.type() == type) {
                sim.summonPet(null);
                return "No pet out.";
            }
            return sim.summonPet(type, null, null);
        }
        if (slot == AUTOPET) {
            return loadout.rules.isEmpty() ? sim.autopetPreset(Autopet.RuleSet.DIANA) : sim.autopetClear();
        }
        List<Gear> weapons = Gear.of(Gear.Slot.WEAPON);
        if (slot >= WEAPONS && slot < WEAPONS + weapons.size()) return sim.wear(Gear.Slot.WEAPON, weapons.get(slot - WEAPONS));
        switch (slot) {
            case ERUDITE -> {
                return sim.setErudite(!loadout.erudite);
            }
            case SACKS -> loadout.sacks = !loadout.sacks;
            case COMPACTOR -> loadout.compactor = !loadout.compactor;
            case FISH -> {
                return sim.fish(!loadout.holdsFish());
            }
            case TAMING -> {
                loadout.taming = (int) Math.max(0, Math.min(60, loadout.taming + step(right, shift, 1, 10)));
                sim.dressUp();
            }
            default -> { }
        }
        return null;
    }

    /** Left click wears it. Right click on Crimson changes the tier, on the Crown its coins. */
    private String clickGear(int slot, boolean right, boolean shift) {
        int column = slot % 9;
        int row = slot / 9;
        if (column >= GEAR_COLUMNS.length) return null;
        Gear.Slot gearSlot = GEAR_COLUMNS[column];
        if (row == NOTHING_ROW) return sim.wear(gearSlot, null);
        List<Gear> choices = Gear.of(gearSlot);
        if (row - 1 >= choices.size()) return null;
        Gear piece = choices.get(row - 1);
        Loadout loadout = sim.loadout();
        if (right && piece.crimson()) {
            Gear.CrimsonTier[] tiers = Gear.CrimsonTier.values();
            int next = (loadout.crimsonTier.ordinal() + (shift ? tiers.length - 1 : 1)) % tiers.length;
            return sim.crimson(tiers[next]);
        }
        if (right && piece == Gear.CROWN_OF_AVARICE) {
            long coins = loadout.crownCoins;
            long next = shift ? 0 : coins >= Gear.CROWN_FULL ? 0 : coins < 100_000 ? 100_000 : coins * 10;
            return sim.crown(next);
        }
        return sim.wear(gearSlot, piece);
    }

    private String clickStats(int slot, boolean right, boolean shift) {
        Loadout loadout = sim.loadout();
        for (int i = 0; i < STAT_SLOTS.length; i++) {
            if (STAT_SLOTS[i] != slot) continue;
            Stat stat = STAT_ORDER[i];
            double[] steps = steps(stat);
            double value = loadout.profile(stat) + step(right, shift, steps[0], steps[1]);
            return sim.setStat(stat, Math.max(-stat.base, value));
        }
        switch (slot) {
            case MULTIPLIER -> loadout.damageMultiplier = Math.max(0.05,
                Math.round((loadout.damageMultiplier + step(right, shift, 0.05, 0.25)) * 100) / 100.0);
            case TRACKING -> loadout.tracking = (int) Math.max(0, loadout.tracking + step(right, shift, 1, 5));
            case MAGIC_FIND -> loadout.magicFind = (int) Math.max(0, loadout.magicFind + step(right, shift, 10, 50));
            case CHARM -> loadout.charmChance = (int) Math.max(0, Math.min(100, loadout.charmChance + step(right, shift, 1, 5)));
            case GOD -> {
                return sim.godPotion(!loadout.godPotion);
            }
            default -> { }
        }
        return null;
    }

    private static double[] steps(Stat stat) {
        return switch (stat) {
            case HEALTH -> new double[] {100, 1000};
            case CRIT_CHANCE, ATTACK_SPEED -> new double[] {5, 25};
            case FEROCITY, HEALTH_REGEN, TRUE_DEFENSE, VITALITY -> new double[] {10, 50};
            default -> new double[] {50, 250};
        };
    }

    private String clickAttributes(int slot, boolean right, boolean shift) {
        if (slot == RESET) {
            sim.loadout().shards.clear();
            return "No attributes.";
        }
        for (int i = 0; i < SHARD_SLOTS.length; i++) {
            if (SHARD_SLOTS[i] != slot) continue;
            Shard shard = Shard.values()[i];
            int level = sim.loadout().level(shard);
            return sim.setShard(shard, shift ? (right ? 0 : Shard.MAX_LEVEL) : level + (right ? -1 : 1));
        }
        return null;
    }

    private String clickBestiary(int slot, boolean right, boolean shift) {
        if (slot == BESTIARY_MAX) return sim.setBestiary(null, 20);
        if (slot == BESTIARY_NONE) return sim.setBestiary(null, 0);
        for (int i = 0; i < BESTIARY_SLOTS.length; i++) {
            if (BESTIARY_SLOTS[i] != slot) continue;
            SimMob.Kind kind = SimMob.Kind.values()[i];
            int tier = sim.loadout().tier(kind);
            return sim.setBestiary(kind, shift ? (right ? 0 : Bestiary.maxTier(kind)) : Math.max(0, tier + (right ? -1 : 1)));
        }
        return null;
    }

    private String clickPresets(int slot) {
        for (int i = 0; i < PRESET_SLOTS.length; i++) {
            if (PRESET_SLOTS[i] == slot) return sim.preset(Preset.values()[i]);
        }
        return null;
    }

    private static double step(boolean right, boolean shift, double small, double big) {
        return (right ? -1 : 1) * (shift ? big : small);
    }

    private void draw() {
        for (int i = 0; i < SIZE; i++) box.setItem(i, pane());
        for (Page each : Page.values()) {
            box.setItem(each.ordinal(), chosen(item(each.icon, (each == page ? "§a" : "§e") + each.label,
                List.of(each == page ? "§7This page" : "§eClick §7to open")), each == page));
        }
        box.setItem(CLOSE, item(Items.BARRIER, "§cClose", List.of()));
        drawTotals();
        switch (page) {
            case PET -> drawPet();
            case GEAR -> drawGear();
            case STATS -> drawStats();
            case ATTRIBUTES -> drawAttributes();
            case BESTIARY -> drawBestiary();
            case PRESETS -> drawPresets();
        }
        broadcastChanges();
    }

    private void drawTotals() {
        Stats stats = sim.stats();
        Loadout loadout = sim.loadout();
        box.setItem(TOTALS[0], item(Items.DYE.red(), "§cSurvival", List.of(
            line(stats, Stat.HEALTH), line(stats, Stat.DEFENSE), line(stats, Stat.TRUE_DEFENSE), line(stats, Stat.HEALTH_REGEN),
            line(stats, Stat.VITALITY), loadout.wears(Gear.CROWN_OF_AVARICE) ? "§7Mobs deal §c1.5x §7(Crown)" : "")));
        box.setItem(TOTALS[1], item(Items.BLAZE_POWDER, "§cDamage stats", List.of(
            line(stats, Stat.STRENGTH), line(stats, Stat.CRIT_CHANCE), line(stats, Stat.CRIT_DAMAGE), line(stats, Stat.ATTACK_SPEED),
            line(stats, Stat.FEROCITY), line(stats, Stat.INTELLIGENCE), "§7With what you hold now.")));
        box.setItem(TOTALS[2], item(Items.ANVIL, "§6Damage bonuses", List.of(
            "§7Gear, additive: §c+" + fmt(stats.additive()) + "%" + (sim.dominus() > 0 ? " §7(" + sim.dominus() + " Dominus)" : ""),
            "§7Gear, multiplicative: §cx" + fmt(stats.multiplier()),
            "§7Ruler attributes: §c+" + fmt(loadout.rulerBonus(SimMob.Kind.MINOS_HUNTER)) + "%",
            "§7Everything else: §cx" + fmt(loadout.damageMultiplier))));
        box.setItem(TOTALS[3], item(Items.RABBIT_FOOT, "§bLuck", List.of(
            "§7Magic Find §b" + fmt(loadout.magicFind(SimMob.Kind.MINOS_HUNTER)) + "§7, on elusive §b"
                + fmt(loadout.magicFind(SimMob.Kind.SPHINX)),
            "§7Tracking §a" + fmt(loadout.tracking(1)) + "§7 to §a" + fmt(loadout.tracking(Chain.LENGTH)) + "§7 in a chain",
            "§7Burrow coins §6x" + fmt(loadout.burrowCoins()) + "§7, mob coins §6x" + fmt(loadout.greed()))));
        box.setItem(TOTALS[4], item(Items.IRON_SWORD, "§eOne hit on a Minos Hunter", sim.statLines().subList(
            sim.statLines().size() - 2, sim.statLines().size())));
    }

    private static String line(Stats stats, Stat stat) {
        boolean percent = stat == Stat.CRIT_CHANCE || stat == Stat.CRIT_DAMAGE || stat == Stat.ATTACK_SPEED;
        return stat.colour + stat.symbol + " §7" + stat.label + " §f" + String.format(Locale.US, "%,d", Math.round(stats.get(stat)))
            + (percent ? "%" : "");
    }

    private void drawPet() {
        Loadout loadout = sim.loadout();
        box.setItem(GRIFFINS - 1, item(Items.BONE, "§6Griffin", List.of("§7Which mobs can come out,", "§7their prefix and drop chances.")));
        for (Griffin griffin : Griffin.values()) {
            box.setItem(GRIFFINS + griffin.ordinal(), chosen(item(GRIFFIN_ICONS[griffin.ordinal()], griffin.colour + griffin.label(),
                griffinLore(griffin)), loadout.griffin == griffin && (griffin != Griffin.NONE || loadout.pet == null)));
        }
        box.setItem(SPADES - 1, item(Items.GOLDEN_SHOVEL, "§6Spade", List.of("§7Cooldown, chain length and treasure.")));
        for (Spade spade : Spade.values()) {
            box.setItem(SPADES + spade.ordinal(), chosen(item(Items.GOLDEN_SHOVEL, spade.label, List.of(
                "§7Cooldown: §a" + spade.cooldownMs / 1000.0 + "s", "§7Chain: §a" + spade.chain + " §7burrows, +" + Spade.ERUDITE + " with Erudite")),
                loadout.spade == spade));
        }
        box.setItem(ERUDITE, toggle(Items.WRITABLE_BOOK, "§9Erudite + Daedalus' Notes", loadout.erudite, "§7+2 burrows a chain."));
        box.setItem(SACKS, toggle(Items.CHEST, "§aSacks", loadout.sacks, "§7Off: claws and gold land in the inventory."));
        box.setItem(COMPACTOR, toggle(Items.DROPPER, "§aSack compactor", loadout.compactor, "§7160 Ancient Claws make an Enchanted one."));

        box.setItem(WEAPONS - 1, item(Items.GOLDEN_AXE, "§6Weapon", List.of("§7In the first hotbar slot.")));
        List<Gear> weapons = Gear.of(Gear.Slot.WEAPON);
        for (int i = 0; i < weapons.size(); i++) {
            box.setItem(WEAPONS + i, gearItem(weapons.get(i), "§eClick §7to use it"));
        }
        box.setItem(FISH - 1, item(Items.NAME_TAG, "§6Pet item and Taming", List.of()));
        box.setItem(FISH, toggle(Items.TROPICAL_FISH, "§5Four-Eyed Fish", loadout.holdsFish(),
            "§7On the Griffin out: +5 Magic Find, +2,000 coins a burrow."));
        box.setItem(TAMING, item(Items.LEAD, "§aTaming " + loadout.taming, List.of("§7The Daedalus Blade's Damage:",
            "§7+4 a level, +5 fragged.", "§eLeft §7+1, §eright §7-1, §eshift §7by 10")));
        Pet.Type[] others = otherPets();
        Item[] icons = {Items.GOLD_BLOCK, Items.WOOL.black(), Items.DRAGON_EGG, Items.RABBIT_HIDE};
        for (int i = 0; i < others.length; i++) {
            Pet.Type type = others[i];
            List<String> lore = new ArrayList<>();
            lore.add("§7Level " + type.level + ", Legendary");
            type.stats.forEach((stat, value) -> lore.add("§7" + stat.label + ": §c+" + fmt(value)));
            lore.add("§7Digs like no Griffin while out.");
            lore.add("§eClick §7to summon or despawn");
            box.setItem(OTHER_PETS + i, chosen(item(icons[i], Pet.Rarity.LEGENDARY.colour + type.label, lore),
                loadout.pet != null && loadout.pet.type() == type));
        }
        List<String> rules = new ArrayList<>(Autopet.list(loadout));
        rules.add(loadout.rules.isEmpty() ? "§eClick §7for the guide's rules" : "§eClick §7to clear them");
        rules.add("§7Switch them one by one in /pets ➜ Autopet.");
        box.setItem(AUTOPET, chosen(item(Items.REDSTONE, "§aAutopet", rules), !loadout.rules.isEmpty()));
    }

    private static Pet.Type[] otherPets() {
        return Arrays.stream(Pet.Type.values()).filter(type -> type != Pet.Type.GRIFFIN).toArray(Pet.Type[]::new);
    }

    private void drawGear() {
        Loadout loadout = sim.loadout();
        for (int column = 0; column < GEAR_COLUMNS.length; column++) {
            Gear.Slot slot = GEAR_COLUMNS[column];
            List<Gear> choices = Gear.of(slot);
            for (int i = 0; i < choices.size() && i < NOTHING_ROW - 1; i++) {
                Gear piece = choices.get(i);
                List<String> hint = new ArrayList<>();
                hint.add("§eClick §7to wear it");
                if (piece.crimson()) hint.add("§eRight-click §7for the next tier (" + loadout.crimsonTier.label() + ")");
                if (piece == Gear.CROWN_OF_AVARICE) hint.add("§eRight-click §7for 10x the coins, §eshift §7for none");
                box.setItem((i + 1) * 9 + column, gearItem(piece, hint.toArray(String[]::new)));
            }
            box.setItem(NOTHING_ROW * 9 + column, chosen(item(Items.BARRIER, "§cNo " + slot.label().toLowerCase(Locale.ROOT), List.of(
                "§eClick §7to take it off")), loadout.gear(slot) == null));
        }
    }

    /** The real item, as worn, with a line about the click; it glows when worn. */
    private ItemStack gearItem(Gear piece, String... hint) {
        ItemStack stack = piece.stack(sim.loadout());
        List<Component> lore = new ArrayList<>(stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines());
        lore.add(Component.empty());
        for (String line : hint) lore.add(Component.literal(line).withStyle(style -> style.withItalic(false)));
        stack.set(DataComponents.LORE, new ItemLore(lore));
        return chosen(stack, sim.loadout().wears(piece));
    }

    private void drawStats() {
        Loadout loadout = sim.loadout();
        Stats stats = sim.stats();
        for (int i = 0; i < STAT_SLOTS.length; i++) {
            Stat stat = STAT_ORDER[i];
            box.setItem(STAT_SLOTS[i], item(Items.PAPER, stat.colour + stat.symbol + " " + stat.label + " §f+" + fmt(loadout.profile(stat)),
                List.of("§7From the profile: what isn't modelled", "§7one by one (accessories, skills, ...).",
                    "§7In all now: §f" + fmt(stats.get(stat)), CLICKS)));
        }
        box.setItem(MULTIPLIER, item(Items.ANVIL, "§cOther damage §fx" + fmt(loadout.damageMultiplier), List.of(
            "§7Every multiplicative bonus not modelled", "§7one by one.", CLICKS)));
        box.setItem(TRACKING, item(Items.COMPASS, "§aTracking: §f" + loadout.tracking, List.of(
            "§7From Brain Food, the mayor, Carnival perks.", "§7Besides gear, Griffin and attributes.", CLICKS)));
        box.setItem(MAGIC_FIND, item(Items.RABBIT_FOOT, "§bMagic Find: §f" + loadout.magicFind, List.of(
            "§7From /stats and the bestiary,", "§7besides gear, Griffin and attributes.", CLICKS)));
        box.setItem(GOD, toggle(Items.POTION, "§cGod Potion", loadout.godPotion, "§7Stats, 45 Health/s, 375 absorption, 56% dodge."));
        box.setItem(CHARM, item(Items.LEAD, "§dCharm Chance: §f" + loadout.charmChance + "%", List.of(
            "§7How often a mob with a shard is charmed.", "§7Sphinx and King Minos always are.", CLICKS)));
    }

    private void drawAttributes() {
        Loadout loadout = sim.loadout();
        for (int i = 0; i < SHARD_SLOTS.length; i++) {
            Shard shard = Shard.values()[i];
            int level = loadout.level(shard);
            ItemStack stack = chosen(item(shard.icon, shard.rarity.colour + shard.label + " Shard", List.of(
                "§7" + shard.attribute + ": §a" + level + "§7/" + Shard.MAX_LEVEL,
                "§7+" + fmt(shard.at(level)) + " " + shard.effect, "§8+" + fmt(shard.perLevel) + " a level",
                "§eLeft §7+1, §eright §7-1, §eshift §7max / off")), level > 0);
            stack.setCount(Math.max(1, level));
            box.setItem(SHARD_SLOTS[i], stack);
        }
        box.setItem(RESET, item(Items.TNT, "§cNo attributes", List.of("§7Every attribute back to 0.")));
    }

    private void drawBestiary() {
        Loadout loadout = sim.loadout();
        for (int i = 0; i < BESTIARY_SLOTS.length; i++) {
            SimMob.Kind kind = SimMob.Kind.values()[i];
            int tier = loadout.tier(kind);
            int max = Bestiary.maxTier(kind);
            ItemStack stack = chosen(item(Items.BOOK, "§a" + Bestiary.name(kind) + " " + (tier == 0 ? "0" : SimPlayer.roman(tier)), List.of(
                "§7Tier §a" + tier + "§7/" + max + ", " + String.format(Locale.US, "%,d", loadout.kills.getOrDefault(kind, 0)) + " kills",
                "§7+" + fmt(Bestiary.MAGIC_FIND_PER_TIER * tier) + " §bMagic Find §7against it",
                "§7" + String.join(", ", Bestiary.types(kind)),
                "§eLeft §7+1, §eright §7-1, §eshift §7max / 0")), tier == max);
            stack.setCount(Math.max(1, tier));
            box.setItem(BESTIARY_SLOTS[i], stack);
        }
        box.setItem(BESTIARY_MAX, item(Items.ENCHANTED_BOOK, "§aAll maxed", List.of("§7" + loadout.bestiaryTiers() + " tiers now.",
            "§7The Daedalus Blade: §c+" + fmt(loadout.daedalusDamage()) + "% §7damage, §b+" + fmt(loadout.daedalusMagicFind()) + " §7Magic Find")));
        box.setItem(BESTIARY_NONE, item(Items.TNT, "§cAll at 0", List.of("§7As a new player.")));
    }

    private void drawPresets() {
        Item[] icons = {Items.GOLDEN_CHESTPLATE, Items.GOLDEN_HELMET, Items.LEATHER_CHESTPLATE};
        for (int i = 0; i < PRESET_SLOTS.length; i++) {
            Preset preset = Preset.values()[i];
            box.setItem(PRESET_SLOTS[i], item(icons[i], "§6" + preset.label(), List.of("§7" + preset.what,
                "§7Gear only: stats, Griffin, spade", "§7and attributes stay.", "§eClick §7to wear it")));
        }
    }

    private static List<String> griffinLore(Griffin griffin) {
        List<String> lore = new ArrayList<>();
        lore.add("§7Mobs are §c" + griffin.prefix);
        StringBuilder mobs = new StringBuilder("§7");
        for (SimMob.Kind kind : SimMob.Kind.values()) if (griffin.unlocks(kind)) mobs.append(mobs.length() > 2 ? ", " : "").append(kind.label);
        lore.add(mobs.toString());
        if (griffin != Griffin.NONE) lore.add("§7+50 Strength, +10% Crit Chance, +50% Crit Damage, +25% Attack Speed");
        if (griffin.ordinal() >= Griffin.RARE.ordinal()) lore.add("§7Sacred Strength: §c+15% Strength §7above 85% health");
        if (griffin.magicFind() > 0) lore.add("§7King of Kings: §b+" + fmt(griffin.magicFind()) + " Magic Find");
        if (griffin == Griffin.MYTHIC) lore.add("§7Ancient Earth: §a+1 Tracking §7a burrow in the chain");
        return lore;
    }

    private static String fmt(double value) {
        return String.format(Locale.ROOT, "%.2f", value).replaceAll("\\.?0+$", "");
    }

    private static ItemStack toggle(Item icon, String name, boolean on, String what) {
        return chosen(item(icon, name + ": " + (on ? "§aon" : "§coff"), List.of(what, "§eClick §7to switch")), on);
    }

    private static ItemStack chosen(ItemStack stack, boolean chosen) {
        stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, chosen);
        return stack;
    }

    private static ItemStack pane() {
        return item(Items.STAINED_GLASS_PANE.gray(), " ", List.of());
    }

    private static ItemStack item(Item icon, String name, List<String> lore) {
        ItemStack stack = new ItemStack(icon);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(name).withStyle(style -> style.withItalic(false)));
        stack.set(DataComponents.LORE, new ItemLore(lore.stream().filter(line -> !line.isEmpty())
            .<Component>map(line -> Component.literal(line).withStyle(style -> style.withItalic(false))).toList()));
        return stack;
    }
}
