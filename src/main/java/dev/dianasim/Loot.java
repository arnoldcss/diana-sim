package dev.dianasim;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;

/** What mythological mobs drop. */
final class Loot {
    /** Loot share gives a fifth of the normal chances [sbo]. */
    private static final double SHARE_FACTOR = 0.2;
    /** Hypixel's own symbol, as it is in the user's logs. */
    private static final String MAGIC_FIND_SYMBOL = "";
    private static final double DYE_PERCENT = 0.002;

    /** How the High Class Archfiend Helmet decides: by chance, 50/50 [wiki], or as a test asks. */
    enum ArchfiendRoll { RANDOM, DOUBLE, DELETE }

    /**
     * A drop with its chance before Magic Find for the lowest Griffin that can dig the mob out, and for a Mythic one
     * [wiki ranges, sbo for the rares]. Rarities in between get a share of the difference by their place [guess,
     * which matches SBO's figures for Epic to Mythic].
     *
     * @param announced false for the ones that only turn up in the inventory
     */
    private record Drop(String id, String name, double lowest, double mythic, SimMob.Kind kind, boolean announced) {}

    private static final List<Drop> DROPS = List.of(
        new Drop("HILT_OF_REVELATIONS", "§9Hilt of Revelations", 0.5, 5, SimMob.Kind.MINOS_HUNTER, false),
        new Drop("CROCHET_TIGER_PLUSHIE", "§2Crochet Tiger Plushie", 0.25, 1.5, SimMob.Kind.SIAMESE_LYNXES, true),
        new Drop("WASHED_UP_SOUVENIR", "§6Washed-up Souvenir", 0.5, 1.5, SimMob.Kind.STRANDED_NYMPH, true),
        new Drop("CRETAN_URN", "§2Cretan Urn", 0.5, 1.5, SimMob.Kind.CRETAN_BULL, true),
        new Drop("ANTIQUE_REMEDIES", "§2Antique Remedies", 0.75, 1.5, SimMob.Kind.HARPY, true),
        new Drop("DWARF_TURTLE_SHELMET", "§2Dwarf Turtle Shelmet", 0.75, 1.5, SimMob.Kind.GAIA_CONSTRUCT, true),
        new Drop("DAEDALUS_STICK", "§6Daedalus Stick", 0.3, 0.4, SimMob.Kind.MINOTAUR, true),
        new Drop("MINOS_RELIC", "§5Minos Relic", 0.05, 0.15, SimMob.Kind.MINOS_CHAMPION, true),
        new Drop("BRAIN_FOOD", "§5Brain Food", 0.5, 1, SimMob.Kind.SPHINX, true),
        new Drop("ENCHANTED_BOOK", "§dEnchanted Book (Looting 7)", 0.5, 0.5, SimMob.Kind.SPHINX, true),
        new Drop("ENCHANTED_BOOK", "§dEnchanted Book (Chimera 1)", 2, 2.5, SimMob.Kind.MINOS_INQUISITOR, true),
        new Drop("FATEFUL_STINGER", "§dFateful Stinger", 1.5, 1.5, SimMob.Kind.MANTICORE, true),
        new Drop("MANTI_CORE", "§cManti-core", 0.75, 0.75, SimMob.Kind.MANTICORE, true),
        new Drop("CROWN_OF_GREED", "§6Crown of Greed", 2.5, 2.5, SimMob.Kind.KING_MINOS, false),
        new Drop("SHIMMERING_WOOL", "§cShimmering Wool", 0.75, 0.75, SimMob.Kind.KING_MINOS, true));

    /** What goes into sacks, by name, with the id it has as an item. */
    static final Map<String, String> SACK_ITEMS = Map.of(
        "Ancient Claw", "ANCIENT_CLAW", "Enchanted Gold Ingot", "ENCHANTED_GOLD", "Enchanted Ancient Claw", "ENCHANTED_ANCIENT_CLAW");

    /** The chat lines and the items of one kill, and what of it goes into sacks. */
    record Result(List<String> lines, List<ItemStack> items, Map<String, Integer> sacks) {}

    private Loot() {}

    /**
     * @param share for helping with someone else's mob
     * @param everything drops all the mob has, to test without waiting for luck
     */
    static Result roll(SimMob.Kind kind, Loadout loadout, boolean share, boolean everything, Random random) {
        return roll(kind, loadout.griffin, loadout, share, everything, random);
    }

    /**
     * @param dugWith the Griffin the mob was dug out with, which its drop chances go by [guess: the wiki gives them by
     *     Griffin rarity]; Magic Find is the loadout's now, at the kill
     */
    static Result roll(SimMob.Kind kind, Griffin dugWith, Loadout loadout, boolean share, boolean everything, Random random) {
        List<String> lines = new ArrayList<>();
        List<ItemStack> items = new ArrayList<>();
        long magicFind = Math.round(loadout.magicFind(kind));
        for (Drop drop : DROPS) {
            if (drop.kind != kind || share && !drop.announced) continue;
            double chance = percent(drop, dugWith) / 100 * (1 + magicFind / 100.0) * (share ? SHARE_FACTOR : 1);
            if (!everything && random.nextDouble() >= chance) continue;
            if (drop.announced) {
                lines.add("§6§lRARE DROP! " + drop.name + " §b(+§b" + magicFind + " " + MAGIC_FIND_SYMBOL + " Magic Find)");
            }
            int copies = 1;
            if (loadout.wears(Gear.HIGH_CLASS_ARCHFIEND_HELMET)) {
                boolean doubled = archfiendDoubles(loadout, random);
                copies = doubled ? 2 : 0;
                lines.add(archfiendLine(doubled, drop.name));
                loadout.rememberArchfiend(doubled, drop.name);
            }
            for (int i = 0; i < copies; i++) items.add(stack(drop.id, drop.name, Items.PAPER, 1));
        }
        Map<String, Integer> sacks = new LinkedHashMap<>();
        sacks.put("Ancient Claw", kind.claws);
        if (everything || random.nextBoolean()) sacks.put("Enchanted Gold Ingot", kind.claws);
        // 2 from the rares that give 32 claws, 4 from the ones that give 64.
        if (kind.rare() && (everything || random.nextBoolean())) sacks.put("Enchanted Ancient Claw", kind.claws / 16);
        return new Result(lines, items, sacks);
    }

    /** Double or Nothing: a mob drop is doubled or deleted, 50% each [wiki]. Claws and gold are not "drops" here [guess]. */
    static boolean archfiendDoubles(Loadout loadout, Random random) {
        return switch (loadout.archfiend) {
            case DOUBLE -> true;
            case DELETE -> false;
            case RANDOM -> random.nextBoolean();
        };
    }

    /**
     * After the drop line [guess on the order]. The words are the wiki's; the colours are a [guess]: neither client
     * reads these lines yet.
     */
    static String archfiendLine(boolean doubled, String item) {
        return doubled ? "§6§lJACKPOT! §eYou just §6§lDOUBLED §ea " + item + "§e!"
            : "§c§lWOMP WOMP! §eYou just §c§lDELETED §ea " + item + "§e!";
    }

    /** The second line of a dye find when its finder wears the helmet [wiki]. */
    static String archfiendDyeLine(boolean doubled) {
        return doubled ? "§eMiraculously, this item was §6§lDOUBLED §eby their High Class Archfiend Helmet!"
            : "§eTragically, this item was §c§lDELETED §eby their High Class Archfiend Helmet!";
    }

    private static double percent(Drop drop, Griffin griffin) {
        int first = 0;
        while (!Griffin.values()[first].unlocks(drop.kind)) first++;
        first = Math.max(first, Griffin.COMMON.ordinal());
        int at = Math.max(griffin.ordinal(), first);
        if (first >= Griffin.MYTHIC.ordinal()) return drop.mythic;
        return drop.lowest + (drop.mythic - drop.lowest) * (at - first) / (Griffin.MYTHIC.ordinal() - first);
    }

    /** The one in 50,000 from an Inquisitor, which Hypixel tells the whole lobby. Null most of the time. */
    static String dye(SimMob.Kind kind, String finder, boolean everything, Random random) {
        if (kind != SimMob.Kind.MINOS_INQUISITOR || !everything && random.nextDouble() >= DYE_PERCENT / 100) return null;
        return "§d§lWOW! §b[MVP§c+§b] " + finder + " §6found a §2Mythological Dye§6!";
    }

    /**
     * A charmed mob's shard [wiki]. Sphinx and King Minos always give theirs, the others by Charm Chance. Null for no
     * shard. How many is [guess]: one.
     */
    static String charm(SimMob.Kind kind, String title, int charmChance, boolean everything, Random random) {
        Shard shard = Shard.of(kind);
        if (shard == null) return null;
        boolean elusive = kind.rare();
        if (!elusive && !everything && random.nextInt(100) >= charmChance) return null;
        return "§b§lCHARM! §7You charmed the §c§2" + title + " §7and received §a1 " + shard.rarity.colour + shard.label + " Shard§7!";
    }

    /**
     * The shards a rare gives for helping, as a chat line, or null for a rare without one. Both clients want a number
     * and "Shards" also for one [client, sbo].
     */
    static String shareShards(SimMob.Kind kind, String owner, Random random) {
        Shard shard = Shard.of(kind);
        if (shard == null) return null;
        int count = 1 + random.nextInt(2);
        return "§e§lLOOT SHARE §fYou received §b" + count + " " + shard.rarity.colour + shard.label + " §fShards for assisting §b" + owner + "§f!";
    }

    /** A sack item as it is in the inventory, when sacks are off. */
    static ItemStack sackItem(String name, int count) {
        Item looks = name.contains("Gold") ? Items.GOLD_INGOT : Items.FLINT;
        String colour = name.startsWith("Enchanted") ? "§a" : "§f";
        return stack(SACK_ITEMS.get(name), colour + name, looks, count);
    }

    private static ItemStack stack(String id, String name, Item looks, int count) {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", id);
        ItemStack stack = new ItemStack(looks, count);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        return stack;
    }
}
