package dev.dianasim;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Unit;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;

/** What everyone gets, in hotbar order. Clients know the items by the id in their custom data. No ability costs mana. */
enum SimItem {
    /** The loadout's weapon: a Daedalus Blade or a Sword of Revelations ({@link Gear}). */
    SWORD(Items.GOLDEN_AXE, "DAEDALUS_AXE", "§6Daedalus Blade", tag -> {}),
    SPADE(Items.GOLDEN_SHOVEL, "DEIFIC_SPADE", "§6Deific Spade", tag -> {}, "§7Right-click: §atrail to a burrow"),
    AOTV(Items.DIAMOND_SHOVEL, "ASPECT_OF_THE_VOID", "§5Aspect of the Void", tag -> {
        tag.putInt("ethermerge", 1);
        tag.putInt("tuned_transmission", SimItem.TUNERS);
    }, "§7Right-click: §ateleport 12 blocks", "§7Sneak + right-click: §aetherwarp, 61 blocks"),
    HYPERION(Items.IRON_SWORD, "HYPERION", "§dHyperion", tag -> {},
        "§7Right-click: §ateleport 10 blocks and hit mobs around you"),
    SHURIKEN(Items.NETHER_STAR, "EXTREMELY_REAL_SHURIKEN", "§5Extremely Real Shuriken", tag -> {},
        "§7Right-click: §astar the mob you look at"),
    // Without arrows in the inventory the client never draws the bow, so holding the button keeps shooting.
    TERMINATOR(Items.BOW, "TERMINATOR", "§6Terminator", tag -> {},
        "§7Click: §ashoot 3 arrows", "§7Left-click after 3 hits: §aSalvation beam", "§7Arrows: §a/sim arrows explosive§7 or §aplain");

    static final int TUNERS = 4;

    /** The stats it gives while held [wiki]. */
    Map<Stat, Double> stats(Loadout loadout) {
        Map<Stat, Double> stats = new EnumMap<>(Stat.class);
        switch (this) {
            case SWORD -> {
                Gear weapon = loadout.gear(Gear.Slot.WEAPON);
                if (weapon != null) stats.putAll(weapon.stats(loadout));
            }
            case HYPERION -> {
                stats.put(Stat.DAMAGE, 260.0);
                stats.put(Stat.STRENGTH, 150.0);
                stats.put(Stat.FEROCITY, 30.0);
                stats.put(Stat.INTELLIGENCE, 350.0);
            }
            case TERMINATOR -> {
                stats.put(Stat.DAMAGE, 310.0);
                stats.put(Stat.STRENGTH, 50.0);
                stats.put(Stat.CRIT_DAMAGE, 250.0);
                stats.put(Stat.ATTACK_SPEED, 40.0);
            }
            default -> { }
        }
        return stats;
    }

    private final Item item;
    private final String id;
    private final String name;
    private final Consumer<CompoundTag> extra;
    private final List<String> lore;

    SimItem(Item item, String id, String name, Consumer<CompoundTag> extra, String... lore) {
        this.item = item;
        this.id = id;
        this.name = name;
        this.extra = extra;
        this.lore = List.of(lore);
    }

    /** The name without colours. */
    String label() {
        return name.replaceAll("§.", "");
    }

    ItemStack stack() {
        return stack(id, name);
    }

    /**
     * The spade of a tier: the item, name and id change, the rest is the same. Erudite is a reforge, and the guide wants
     * a Sapphire Power Scroll on it [sbo].
     */
    static ItemStack spade(Spade spade, boolean erudite) {
        ItemStack stack = SPADE.stack(spade.id, erudite ? spade.label.replaceFirst("(§.)", "$1Erudite ") : spade.label);
        CompoundTag tag = stack.get(DataComponents.CUSTOM_DATA).copyTag();
        if (erudite) tag.putString("modifier", "erudite");
        tag.putString("power_ability_scroll", "SAPPHIRE_POWER_SCROLL");
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return stack;
    }

    private ItemStack stack(String id, String name) {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", id);
        extra.accept(tag);
        ItemStack stack = new ItemStack(item);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        stack.set(DataComponents.LORE, new ItemLore(lore.stream().<Component>map(Component::literal).toList()));
        stack.set(DataComponents.UNBREAKABLE, Unit.INSTANCE);
        return stack;
    }

    /** Null for anything else. */
    static SimItem of(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return null;
        String id = data.copyTag().getStringOr("id", "");
        if (Spade.byId(id) != null) return SPADE;
        Gear gear = Gear.byId(id);
        if (gear != null && gear.slot == Gear.Slot.WEAPON) return SWORD;
        return Arrays.stream(values()).filter(item -> item.id.equals(id)).findFirst().orElse(null);
    }
}
