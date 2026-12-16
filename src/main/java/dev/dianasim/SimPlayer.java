package dev.dianasim;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** One player's ritual: their burrows, chains, spade and purse. Nobody else sees these burrows. */
public final class SimPlayer {
    private static final int MAX_CHAINS = 7;
    private static final long CHAIN_MS = 30 * 60 * 1000;
    /** The server looks at the hand this often, and shows burrows or not until the next look. */
    private static final int LOOK_TICKS = 22;
    private static final double SHOW_RANGE = 32;
    private static final double BURROW_SPACING = 30;
    /** A little under the spade's cooldown, so that jitter never eats a click the client counts as ready. */
    private static final long SPADE_SLACK_MS = 100;
    private static final int DIG_COOLDOWN_TICKS = 5;
    /** Hearts shown for SkyBlock health: 10, up to 20 as it grows [wiki]; one more per 100 Health is a [guess]. */
    private static final int MIN_HEARTS = 10;
    private static final int MAX_HEARTS = 20;
    private static final int REGEN_TICKS = 20;
    /** Crown of Avarice: mobs deal 1.5x [wiki]. */
    private static final double CROWN_TAKEN = 1.5;
    /** Four-Eyed Fish: 2,000 more coins for each burrow dug [wiki]. */
    private static final long FISH_COINS = 2_000;
    /** Dominus: a stack every 1.5s, 1s, 0.5s and one lost after 4s, 7s, 10s without one, by 2, 3, 4 pieces [wiki]. */
    private static final int[] DOMINUS_GAIN_TICKS = {30, 20, 10};
    private static final int[] DOMINUS_LOSE_TICKS = {80, 140, 200};
    private static final int DOMINUS_MAX = 10;
    /** A Harpy's arrow takes this much of max Intelligence and Vitality [guess], up to half [wiki], until it dies. */
    private static final double HARPY_CUT = 0.1;
    private static final double HARPY_MOST = 0.5;
    /** "While fighting King Minos, your Vitality is halved" [wiki]; fighting means near a live one [guess]. */
    private static final double KING_RANGE = 32;
    /** Mana back each second [guess: Hypixel's usual 2%], Vitality 5% [wiki]. */
    private static final double MANA_REGEN = 0.02;
    private static final double VITALITY_REGEN = 0.05;
    /** Wither Impact: 300 mana, halved by Ultimate Wise V [guess: what Hyperions carry] [wiki for the 300]. */
    private static final double IMPACT_MANA = 150;
    /** Its Wither Shield: 50 Vitality for (600 + 16 × Catacombs level) absorption for 5s, 10% less damage [wiki]. */
    private static final double SHIELD_VITALITY = 50;
    private static final int CATACOMBS = 50;
    private static final int SHIELD_TICKS = 100;
    private static final double SHIELD_REDUCTION = 0.9;
    /** God Potion [wiki]: Healing IX 45 Health a second, Mana VIII 8 mana a second, Absorption VIII 375. */
    private static final double GOD_HEALING = 45;
    private static final double GOD_MANA = 8;
    private static final double GOD_ABSORPTION = 375;
    /** Dodge IV and Agility IV together: the wiki's total, marked unconfirmed there. Mob melee only [guess]. */
    private static final double GOD_DODGE = 0.56;
    /**
     * Jump Boost IV with Rabbit VI: 4.92 blocks in all [wiki]. The jump strength that reaches that high, against vanilla's
     * 0.42 for 1.25 blocks, worked out with the game's gravity and drag.
     */
    private static final double GOD_JUMP_STRENGTH = 0.9016;
    private static final double JUMP_STRENGTH = 0.42;
    /** Where the Crown of Avarice speaks up, and what it says [wiki]; the line around it is a [guess]. */
    private static final long[] CROWN_STEPS = {100_000, 1_000_000, 10_000_000, 100_000_000, Gear.CROWN_FULL};
    private static final String[] CROWN_WORDS = {"HUNGRY!", "STARVING!", "FAMISHED!", "RAVENOUS!", "SATIATED!"};
    private static final int ACTION_BAR_TICKS = 5;

    private static final double TRANSMISSION_RANGE = 8;
    private static final double ETHERWARP_RANGE = 57;
    private static final double IMPACT_TELEPORT = 10;
    /** Wither Impact hits everything within 6 blocks [wiki]. */
    private static final double IMPACT_RADIUS = 6;
    private static final double SHURIKEN_RANGE = 30;

    private static final float SIDE_ARROW_DEGREES = 5;
    private static final int SALVATION_HITS = 3;
    private static final int SALVATION_TICKS = 5;
    private static final double SALVATION_RANGE = 32;
    private static final int SALVATION_TARGETS = 5;

    /**
     * Of every mob killed, about as often as in the user's logs: 5 in 419 mobs. The client test turns it off, a
     * cocooned mob keeps its burrow shut for a while.
     */
    public static double cocoonChance = 0.012;
    private static final int COCOON_TICKS = 200;
    /** The part of a rare's health that has to be yours for loot share. */
    private static final float SHARE_THRESHOLD = 0.01f;
    /** Claws and gold go into the sacks, which report this often. */
    private static final int SACK_TICKS = 100;
    private static final int SPHINX_ASKS_AFTER = 10;
    private static final int SPHINX_WAITS = 600;
    /** Stands in for a party member when testing alone. */
    private static final String PARTNER = "SimPartner";
    private static final int CLAWS_PER_ENCHANTED = 160;

    /** At this many stacks the Minotaur stops throwing and runs [wiki]. */
    static final int BLEED_FLEE = 27;
    private static final int BLEED_TICKS = 40;
    private static final int BLEED_RESET_TICKS = 100;
    /** Kill the Manticore within this after its sting, or die [RitualPractice; the wiki only says "a timer"]. */
    private static final int STING_TICKS = 45 * 20;
    /**
     * A hit on or from a mythological mob after this long without one counts as entering combat, for Autopet [guess:
     * Hypixel doesn't say how long].
     */
    static final int COMBAT_TICKS = 100;

    private static final Map<UUID, SimPlayer> PLAYERS = new HashMap<>();

    private record Task(int tick, Runnable action) {}

    private final ServerPlayer player;
    private final Random random = new Random();
    final Loadout loadout = new Loadout();
    private final List<Chain> chains = new ArrayList<>();
    /** Spawned by command, so no burrow waits for them. */
    private final List<SimMob> looseMobs = new ArrayList<>();
    /** The loose ones that count as a party member's. */
    private final Set<SimMob> partnerMobs = new HashSet<>();
    private final List<Task> tasks = new ArrayList<>();
    private long purse = 1_000_000;
    /** Where the loadout is kept over a restart; null for test players. */
    private Path dataFile;
    private static final int SAVE_TICKS = 1200;
    private int tick;

    private boolean showing;
    private int nextParticles;
    /** The chain dug last, which the spade follows. Null before any dig and after a finished chain. */
    private Chain active;
    /** Where the next burrow of a chain that ran out was: the spade points there once more. */
    private BlockPos ranOutAt;
    private long lastSpadeMs;
    private int lastDigTick;
    private int lastAbilityTick;
    private int lastShotTick = -100;
    private int lastSalvationTick = -SALVATION_TICKS;
    /** Arrows landed since the last Salvation, up to what it takes. */
    private int arrowHits;
    private boolean explosiveArrows = true;

    private SimMob sphinx;
    private SphinxQuestion question;
    private final Map<String, Integer> sacks = new LinkedHashMap<>();
    private boolean cocoonNext;
    /** What the next mob burrow holds, null for a random mob. */
    private SimMob.Kind nextKind;
    private boolean dropEverything;
    /** Ancient Claws in the sacks, for the compactor. */
    private int sackClaws;

    private int bleedStacks;
    private int lastBleedTick;
    /** Bleed ticks on its own 2s clock from the first stack; new stacks don't push it back. */
    private int nextBleedTick;
    private SimMob bleeder;
    private SimMob stungBy;
    private int stingEnds;
    /** SkyBlock health; the vanilla hearts only follow it. */
    private double health = Stat.HEALTH.base;
    private double maxHealth = Stat.HEALTH.base;
    /** A mob's hit the game is deciding on, after Defense. */
    private double pendingDamage;
    private double mana = -1;
    private double vitality = -1;
    /** Wither Shield's absorption left, the most it had, and when it ends. */
    private double absorption;
    private double shieldMax;
    /** The God Potion's Absorption VIII: taken after the shield's, back in full after death [guess]. */
    private double potionAbsorption;
    private int shieldUntil;
    /** What a Harpy's arrows took, and which Harpy: it comes back when that one dies. */
    private double harpyCut;
    private SimMob harpy;
    private int dominus;
    private int lastDominusGain = -1000;
    private int lastDominusChange;
    private Vec3 trappedAt;
    private int trappedUntil;
    /** Autopet's last swap, and the pet a rule wants while its cooldown runs. */
    private int lastAutopetTick = -1000;
    private Pet pendingAutopet;
    /** The last hit on or from a mythological mob, for "On Enter Combat". */
    private int lastFightTick = -1000;
    /** The Griffin out when each mob was dug out: its drop chances go by that one [guess]. */
    private final Map<SimMob, Griffin> dugWith = new HashMap<>();

    SimPlayer(ServerPlayer player) {
        this.player = player;
    }

    public static SimPlayer of(ServerPlayer player) {
        return PLAYERS.get(player.getUUID());
    }

    static Iterable<SimPlayer> all() {
        return PLAYERS.values();
    }

    static void join(ServerPlayer player) {
        if (!HubSpots.isHub(player.level().getServer().overworld())) {
            DianaSim.LOGGER.warn("This world is not the recorded Hub, so there are no burrows in it");
            return;
        }
        SimPlayer sim = new SimPlayer(player);
        sim.dataFile = PlayerData.file(player.level().getServer().getServerDirectory(), player.getUUID());
        long purse = PlayerData.load(sim.dataFile, sim.loadout);
        if (purse >= 0) sim.purse = purse;
        sim.register();
        HubLook.show(player, sim.purse, sim.loadout.pet);
        sim.refill();
        sim.heal();
        sim.later(1, () -> {
            sim.giveItems();
            Warp.HUB.send(player);
        });
    }

    void register() {
        PLAYERS.put(player.getUUID(), this);
    }

    static void leave(ServerPlayer player) {
        SimPlayer sim = PLAYERS.remove(player.getUUID());
        if (sim == null) return;
        sim.removeMobs();
        sim.save();
    }

    /** Only players who joined the real way have a file; test players don't. */
    void save() {
        if (dataFile != null) PlayerData.save(dataFile, loadout, purse);
    }

    private void giveItems() {
        player.getInventory().clearContent();
        for (SimItem item : SimItem.values()) {
            player.getInventory().setItem(item.ordinal(), item == SimItem.SPADE ? SimItem.spade(loadout.spade, loadout.erudite) : item.stack());
        }
        dressUp();
    }

    /** The gear of the loadout on the body and in the weapon's slot. Called after every change to it. */
    void dressUp() {
        for (Gear.Slot slot : Gear.Slot.values()) dress(slot);
        maxHealth = stats().get(Stat.HEALTH);
        health = Math.min(health, maxHealth);
    }

    private void dress(Gear.Slot slot) {
        Gear piece = loadout.gear(slot);
        if (slot.body != null) {
            player.setItemSlot(slot.body, piece == null ? ItemStack.EMPTY : piece.stack(loadout));
        } else if (slot == Gear.Slot.WEAPON) {
            for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                if (SimItem.of(player.getInventory().getItem(i)) == SimItem.SWORD) {
                    player.getInventory().setItem(i, piece == null ? SimItem.SWORD.stack() : piece.stack(loadout));
                }
            }
        }
    }

    /** {@code /sim hp}: the most SkyBlock health, by setting what the profile adds. */
    String setHealth(int health) {
        loadout.profile.put(Stat.HEALTH, health - Stat.HEALTH.base);
        heal();
        return String.format(Locale.US, "%,d", health) + " Health.";
    }

    public void heal() {
        maxHealth = stats().get(Stat.HEALTH);
        health = maxHealth;
        potionAbsorption = loadout.godPotion ? GOD_ABSORPTION : 0;
        player.getAttribute(Attributes.JUMP_STRENGTH).setBaseValue(loadout.godPotion ? GOD_JUMP_STRENGTH : JUMP_STRENGTH);
        mana = -1; // full again at the next tick
        vitality = -1;
        syncHearts();
    }

    public double health() {
        return health;
    }

    public double maxHealth() {
        return maxHealth;
    }

    /** What the player has now: with the held weapon, and with Sacred Strength if healthy enough. */
    Stats stats() {
        Stats stats = Stats.of(loadout, SimItem.of(player.getMainHandItem()), health / Math.max(1, maxHealth), dominus);
        if (harpyCut > 0) {
            stats.scale(Stat.INTELLIGENCE, 1 - harpyCut);
            stats.scale(Stat.VITALITY, 1 - harpyCut);
        }
        if (fightingKing()) stats.scale(Stat.VITALITY, 0.5);
        return stats;
    }

    private boolean fightingKing() {
        for (SimMob mob : SimMob.all()) {
            if (mob.kind() == SimMob.Kind.KING_MINOS && !mob.isDead() && mob.entity().level() == player.level()
                && mob.entity().position().closerThan(player.position(), KING_RANGE)) return true;
        }
        return false;
    }

    void harpyHit(SimMob from) {
        harpy = from;
        harpyCut = Math.min(HARPY_MOST, harpyCut + HARPY_CUT);
    }

    public double mana() {
        return mana;
    }

    public double vitality() {
        return vitality;
    }

    public double absorption() {
        return absorption;
    }

    public double potionAbsorption() {
        return potionAbsorption;
    }

    /** Whether a mob's melee hit misses, by the God Potion's Dodge and Agility. */
    boolean dodges() {
        return loadout.godPotion && random.nextDouble() < GOD_DODGE;
    }

    /** A hit on a mob, worked out from what the player holds. Only melee comes here; the rest says what it does. */
    Hit hitOn(SimMob mob, DamageSource source) {
        if (source.getDirectEntity() != player) return Hit.exact(0);
        fighting(); // an Autopet swap counts for this hit already
        return Damage.melee(stats(), loadout, mob.kind(), !mob.hitBy(player), random);
    }

    /** A mob's damage after this player's Defense, or True Defense when it is true damage. */
    double afterDefense(double damage, SimMob from) {
        fighting();
        Stats stats = stats();
        if (loadout.wears(Gear.CROWN_OF_AVARICE)) damage *= CROWN_TAKEN;
        if (absorption > 0) damage *= SHIELD_REDUCTION;
        if (from.trueDamage()) return Damage.taken(damage, stats.get(Stat.TRUE_DEFENSE));
        return Damage.taken(damage, stats.get(Stat.DEFENSE) * from.shredFactor(player));
    }

    /** Anything else that hurts, like the void: the same part of the health as of the hearts. */
    double fromVanilla(float amount) {
        return amount / player.getMaxHealth() * maxHealth;
    }

    /** Remembers the damage and turns it into what puts the hearts where the SkyBlock health will be. */
    float prepare(double damage) {
        pendingDamage = damage;
        double toHealth = Math.max(0, damage - absorption - potionAbsorption);
        if (toHealth >= health) return player.getHealth() + 1;
        return Math.max(1e-4f, player.getHealth() - hearts(health - toHealth));
    }

    /** After a hit the game let land and the player lived through. Absorption takes it first. */
    public void damaged() {
        double absorbed = Math.min(absorption, pendingDamage);
        absorption -= absorbed;
        double potion = Math.min(potionAbsorption, pendingDamage - absorbed);
        potionAbsorption -= potion;
        health = Math.max(0, health - (pendingDamage - absorbed - potion));
        pendingDamage = 0;
        if (health > 0) syncHearts();
    }

    /** The game thinks the player dies: only when the SkyBlock health is gone, and then the sim's way. Never the game's. */
    boolean allowDeath(DamageSource source) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) health = 0;
        else damaged();
        if (health > 0) {
            syncHearts();
            return false;
        }
        die(source.getEntity());
        return false;
    }

    private float hearts(double left) {
        return left <= 0 ? 0 : Math.max(0.01f, (float) (player.getMaxHealth() * left / maxHealth));
    }

    private void syncHearts() {
        int hearts = (int) Math.max(MIN_HEARTS, Math.min(MAX_HEARTS, MIN_HEARTS + (maxHealth - Stat.HEALTH.base) / 100));
        if (player.getAttribute(Attributes.MAX_HEALTH).getBaseValue() != hearts * 2) {
            player.getAttribute(Attributes.MAX_HEALTH).setBaseValue(hearts * 2);
        }
        player.setHealth(hearts(health));
    }

    /** A melee hit landed: Dominus gains a stack, at most every so often [wiki]. */
    void meleeLanded() {
        int pieces = Math.min(4, loadout.crimsonPieces());
        if (pieces < 2 || tick - lastDominusGain < DOMINUS_GAIN_TICKS[pieces - 2]) return;
        dominus = Math.min(DOMINUS_MAX, dominus + 1);
        lastDominusGain = tick;
        lastDominusChange = tick;
    }

    private void tickDominus() {
        int pieces = Math.min(4, loadout.crimsonPieces());
        if (pieces < 2) {
            dominus = 0;
            return;
        }
        if (dominus > 0 && tick - lastDominusChange >= DOMINUS_LOSE_TICKS[pieces - 2]) {
            dominus--;
            lastDominusChange = tick;
        }
    }

    int dominus() {
        return dominus;
    }

    /** Health Regen once a second, but none while the Manticore's sting lasts [wiki]. */
    private void tickHealth() {
        tickDominus();
        tickPools();
        maxHealth = stats().get(Stat.HEALTH);
        health = Math.min(health, maxHealth);
        if (tick % REGEN_TICKS == 0 && stungBy == null && health > 0) {
            double back = Damage.regen(maxHealth, stats().get(Stat.HEALTH_REGEN)) + (loadout.godPotion ? GOD_HEALING : 0);
            health = Math.min(maxHealth, health + back);
        }
        syncHearts();
        if (tick % ACTION_BAR_TICKS == 0) showActionBar();
    }

    /** Mana and Vitality fill back; the shield ends; what a Harpy took comes back once it is dead. */
    private void tickPools() {
        if (harpy != null && (harpy.isDead() || harpy.entity().isRemoved())) {
            harpy = null;
            harpyCut = 0;
        }
        Stats stats = stats();
        double maxMana = stats.mana();
        double maxVitality = stats.get(Stat.VITALITY);
        if (mana < 0) mana = maxMana;
        if (vitality < 0) vitality = maxVitality;
        if (tick % REGEN_TICKS == 0) {
            mana += maxMana * MANA_REGEN + (loadout.godPotion ? GOD_MANA : 0);
            vitality += maxVitality * VITALITY_REGEN;
        }
        if (shieldMax > 0 && tick >= shieldUntil) {
            // What is left of the shield gives its Vitality back [wiki].
            vitality += SHIELD_VITALITY * absorption / shieldMax;
            absorption = 0;
            shieldMax = 0;
        }
        mana = Math.min(mana, maxMana);
        vitality = Math.min(vitality, maxVitality);
    }

    /**
     * Hypixel's action bar: health, then Defense or what an item or a mob says, then mana. ArnoldFill reads health
     * and mana from it [client].
     */
    private void showActionBar() {
        Stats stats = stats();
        String middle;
        if (stungBy != null) middle = "§2Fatal Sting: §c" + (stingEnds - tick) / 20 + "s";
        else if (arrowHits > 0 && SimItem.of(player.getMainHandItem()) == SimItem.TERMINATOR) {
            middle = arrowHits == 1 ? "§c§lT1" : arrowHits == 2 ? "§6§lT2" : "§a§lT3!";
        } else if (dominus > 0) {
            middle = "§a" + whole(stats.get(Stat.DEFENSE)) + "§a❈ Defense    §6" + dominus + "ᝐ";
        } else middle = "§a" + whole(stats.get(Stat.DEFENSE)) + "§a❈ Defense";
        // With absorption the health shows gold, health and absorption together.
        double extra = absorption + potionAbsorption;
        String hearts = (extra > 0 ? "§6" : "§c") + whole(Math.ceil(health + extra)) + "/" + whole(maxHealth) + "❤";
        player.sendSystemMessage(Component.literal(hearts + "     " + middle + "     §b" + whole(Math.floor(mana)) + "/"
            + whole(stats.mana()) + "✎ Mana"), true);
    }

    private static String whole(double value) {
        return String.format(Locale.US, "%,d", Math.round(value));
    }

    private void later(int ticks, Runnable action) {
        tasks.add(new Task(tick + ticks, action));
    }

    void tick() {
        tick++;
        List<Task> due = tasks.stream().filter(t -> t.tick <= tick).toList();
        tasks.removeAll(due);
        due.forEach(t -> t.action.run());

        if (tick % 20 == 0) HubLook.refresh(player, purse, loadout.pet);
        if (tick % SAVE_TICKS == 0) save(); // also when the server doesn't stop cleanly
        player.getFoodData().setFoodLevel(20);
        player.getFoodData().setSaturation(0); // health comes back by Health Regen only
        for (SimMob mob : mobs()) {
            mob.tick();
            if (mob.justDied()) mobDied(mob);
        }
        looseMobs.removeIf(SimMob::isGone);
        dugWith.keySet().removeIf(SimMob::isGone);
        if (pendingAutopet != null && tick - lastAutopetTick >= Autopet.COOLDOWN_TICKS) {
            Pet next = pendingAutopet;
            pendingAutopet = null;
            if (loadout.pets.contains(next) && !next.equals(loadout.pet)) autopetEquip(next);
        }
        partnerMobs.retainAll(looseMobs);
        if (tick % SACK_TICKS == 0) reportSacks();
        tickAfflictions();
        tickHealth();
        for (Chain chain : List.copyOf(chains)) {
            if (chain.running() && System.currentTimeMillis() - chain.lastDigMs > CHAIN_MS) expire(chain);
        }
        showBurrows();
    }

    private void showBurrows() {
        if (tick % LOOK_TICKS == 0) {
            boolean spade = SimItem.of(player.getMainHandItem()) == SimItem.SPADE;
            if (spade && !showing) nextParticles = tick;
            showing = spade;
        }
        if (!showing || tick < nextParticles) return;
        nextParticles = tick + 1 + random.nextInt(3);
        for (Chain chain : chains) {
            if (Vec3.atCenterOf(chain.pos).closerThan(player.position(), SHOW_RANGE)) {
                Particles.burrow(player, chain.pos, chain.type);
            }
        }
    }

    private void refill() {
        while (chains.size() < MAX_CHAINS) chains.add(new Chain(findSpot(null, 0, Double.MAX_VALUE), BurrowType.START, 0, loadout.chainLength()));
    }

    /** A random free spot this far from a place. Takes any distance when there is none. */
    private BlockPos findSpot(BlockPos from, double min, double max) {
        for (int i = 0; i < 5000; i++) {
            BlockPos spot = HubSpots.ALL.get(random.nextInt(HubSpots.ALL.size()));
            if (from != null && i < 4000) {
                double distance = Math.sqrt(from.distSqr(spot));
                if (distance < min || distance > max) continue;
            }
            if (isFree(spot) && prepare(spot)) return spot;
        }
        throw new IllegalStateException("No free burrow spot left; is this the Hub world?");
    }

    private boolean isFree(BlockPos spot) {
        return chains.stream().noneMatch(c -> c.pos.closerThan(spot, BURROW_SPACING));
    }

    /** The client wants grass with nothing on it; some spots have a flower or short grass. */
    private boolean prepare(BlockPos spot) {
        ServerLevel level = hub();
        if (!level.getBlockState(spot).is(Blocks.GRASS_BLOCK)) return false;
        BlockPos above = spot.above();
        if (level.getBlockState(above).isAir()) return true;
        if (!level.getBlockState(above).canBeReplaced() && level.getBlockState(above).isCollisionShapeFullBlock(level, above)) return false;
        level.setBlock(above, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        return true;
    }

    private ServerLevel hub() {
        return player.level().getServer().overworld();
    }

    /** Distances for all three arrow colours, mostly the middle one. */
    private BlockPos findNext(BlockPos from) {
        double roll = random.nextDouble();
        if (roll < 0.25) return findSpot(from, BURROW_SPACING, 110);
        if (roll < 0.85) return findSpot(from, 120, 275);
        return findSpot(from, 290, 600);
    }

    void dig(BlockPos pos) {
        Chain chain = chains.stream().filter(c -> c.pos.equals(pos)).findFirst().orElse(null);
        if (chain == null || tick - lastDigTick < DIG_COOLDOWN_TICKS) return;
        lastDigTick = tick;
        chain.lastDigMs = System.currentTimeMillis();
        active = chain;
        ranOutAt = null;

        if (chain.type == BurrowType.START || chain.opened && chain.mobs.stream().allMatch(SimMob::isDefeated)) {
            autopet(Autopet.Trigger.DIG_BURROW);
            count(chain);
        } else if (chain.opened) {
            say("§cDefeat all the burrow defenders in order to dig it!");
        } else {
            chain.opened = true;
            // Before the mob is rolled: the Griffin out after the swap decides what comes out and its prefix.
            autopet(Autopet.Trigger.DIG_BURROW);
            if (chain.type == BurrowType.MOB) {
                SimMob.Kind kind = nextKind != null ? nextKind : SimMob.Kind.roll(random, loadout.griffin, loadout.tracking(chain.step));
                nextKind = null;
                digMob(chain, kind);
            }
            else give(Treasure.fromBurrow(loadout.spade, loadout.burrowCoins(), random));
        }
    }

    private void count(Chain chain) {
        BlockPos dug = chain.pos;
        chain.step++;
        chain.opened = false;
        chain.mobs.forEach(SimMob::discard);
        chain.mobs.clear();
        Particles.finished(player, dug);

        if (chain.step >= chain.length) {
            say("§eYou finished the Griffin burrow chain! §7(" + chain.length + "/" + chain.length + ")");
            chains.remove(chain);
            active = null;
            refill();
            return;
        }
        say("§eYou dug out a Griffin Burrow! §7(" + chain.step + "/" + chain.length + ")");
        if (loadout.holdsFish()) earn(FISH_COINS);
        if (chain.step == 1) say("§eFollow the arrows!");
        chain.pos = findNext(dug);
        chain.type = random.nextDouble() < 0.75 ? BurrowType.MOB : BurrowType.TREASURE;
        BlockPos next = chain.pos;
        // After the chat line, which makes the client drop the arrow particles it has.
        for (int i = 0; i < 8; i++) later(2 + i * 5, () -> Particles.arrow(player, dug, next));
    }

    private void digMob(Chain chain, SimMob.Kind kind) {
        List<SimMob> spawned = SimMob.spawn(hub(), Vec3.atBottomCenterOf(chain.pos.above()), kind, loadout.griffin);
        spawned.forEach(mob -> dugWith.put(mob, loadout.griffin));
        chain.mobs.addAll(spawned);
        String article = kind == SimMob.Kind.SIAMESE_LYNXES ? "" : "a ";
        say("§c§l" + opener() + " §eYou dug out " + article + "§2" + kind.label + "§e!");
        if (kind == SimMob.Kind.SPHINX) chain.mobs.forEach(this::ask);
    }

    private String opener() {
        int roll = random.nextInt(100);
        if (roll < 26) return "Woah!";
        if (roll < 51) return "Uh oh!";
        if (roll < 73) return "Oi!";
        if (roll < 82) return "Danger!";
        if (roll < 88) return "Good Grief!";
        if (roll < 94) return "Oh!";
        return "Yikes!";
    }

    private void give(Treasure treasure) {
        say(treasure.line());
        earn(treasure.coins());
    }

    /**
     * Coins from burrows and mythological mobs. A Crown of Avarice takes five times as many and keeps them until it
     * holds 1B, then gives twice as many [wiki].
     */
    private void earn(long coins) {
        if (coins <= 0) return;
        if (!loadout.wears(Gear.CROWN_OF_AVARICE)) {
            purse += coins;
        } else if (loadout.crownCoins >= Gear.CROWN_FULL) {
            purse += 2 * coins;
        } else {
            long before = loadout.crownCoins;
            loadout.crownCoins = Math.min(Gear.CROWN_FULL, before + 5 * coins);
            for (int i = 0; i < CROWN_STEPS.length; i++) {
                if (before < CROWN_STEPS[i] && loadout.crownCoins >= CROWN_STEPS[i]) {
                    say("§6§l" + CROWN_WORDS[i] + " §eYour Crown of Avarice has consumed §6" + String.format(Locale.US, "%,d", CROWN_STEPS[i])
                        + " coins§e!");
                }
            }
            if (Gear.digits(before) != Gear.digits(loadout.crownCoins) || tick % 20 == 0) dress(Gear.Slot.HELMET);
        }
        HubLook.refresh(player, purse, loadout.pet);
    }

    private void mobDied(SimMob mob) {
        boolean partners = partnerMobs.contains(mob);
        if (!partners && (cocoonNext || random.nextDouble() < cocoonChance)) {
            cocoonNext = false;
            say("§a§lCAUGHT! §eYou cocooned a §2" + mob.title() + "§e!");
            mob.cocoon();
            later(COCOON_TICKS, () -> hatch(mob));
            return;
        }
        if (!partners) {
            // Before the loot: the Magic Find of the pet out after the swap counts [guess].
            autopet(Autopet.Trigger.KILL_MOB);
            countKill(mob.kind());
            earn(Math.round(mob.kind().coins * loadout.greed()));
            boolean everything = takeDropEverything();
            reward(Loot.roll(mob.kind(), dugWith.getOrDefault(mob, loadout.griffin), loadout, false, everything, random));
            String charm = Loot.charm(mob.kind(), mob.title(), loadout.charmChance, everything, random);
            if (charm != null) say(charm);
            String dye = Loot.dye(mob.kind(), name(), everything, random);
            if (dye != null) {
                PLAYERS.values().forEach(other -> other.say(dye));
                if (loadout.wears(Gear.HIGH_CLASS_ARCHFIEND_HELMET)) {
                    boolean doubled = Loot.archfiendDoubles(loadout, random);
                    loadout.rememberArchfiend(doubled, "§2Mythological Dye");
                    PLAYERS.values().forEach(other -> other.say(Loot.archfiendDyeLine(doubled)));
                }
            }
        }
        if (!mob.kind().rare()) return;
        String owner = partners ? PARTNER : name();
        mob.damageShares().forEach((id, share) -> {
            SimPlayer helper = PLAYERS.get(id);
            if (helper != null && share >= SHARE_THRESHOLD && (partners || helper != this)) helper.lootShare(mob.kind(), owner);
        });
    }

    /** One more kill in the Bestiary, with Hypixel's line when a tier goes up [guess on the wording]. */
    private void countKill(SimMob.Kind kind) {
        int before = loadout.tier(kind);
        loadout.kills.merge(kind, 1, Integer::sum);
        int after = loadout.tier(kind);
        if (after == before) return;
        say("§b§lBESTIARY §3§l" + Bestiary.name(kind) + " §8" + (before == 0 ? "0" : roman(before)) + "➜§3" + roman(after));
        say("§7  +" + (int) Bestiary.MAGIC_FIND_PER_TIER + "✯ Magic Find §7against " + Bestiary.name(kind));
        dress(Gear.Slot.WEAPON); // the Daedalus Blade shows the tiers
    }

    static String roman(int number) {
        String[] tens = {"", "X", "XX"};
        return tens[number / 10] + (number % 10 == 0 ? "" : Gear.roman(number % 10));
    }

    /** {@code /sim bestiary}: one mob, or every one with null, at a tier (clamped to its highest). */
    String setBestiary(SimMob.Kind only, int tier) {
        for (SimMob.Kind kind : SimMob.Kind.values()) {
            if (only == null || only == kind) loadout.kills.put(kind, Bestiary.killsFor(kind, Math.min(tier, Bestiary.maxTier(kind))));
        }
        dressUp();
        return (only == null ? "Every mythological mob" : Bestiary.name(only)) + " at tier " + Math.min(tier,
            only == null ? 20 : Bestiary.maxTier(only)) + ": " + loadout.bestiaryTiers() + " tiers in all.";
    }

    private void hatch(SimMob mob) {
        Chain chain = chains.stream().filter(c -> c.mobs.contains(mob)).findFirst().orElse(null);
        if (chain == null && !looseMobs.contains(mob)) return;
        SimMob again = mob.hatch();
        if (again == null) return;
        (chain == null ? looseMobs : chain.mobs).add(again);
        if (dugWith.containsKey(mob)) dugWith.put(again, dugWith.get(mob));
    }

    private void lootShare(SimMob.Kind kind, String owner) {
        say("§e§lLOOT SHARE §fYou received loot for assisting §b" + owner + "§f!");
        String shards = Loot.shareShards(kind, owner, random);
        if (shards != null) say(shards);
        reward(Loot.roll(kind, loadout, true, takeDropEverything(), random));
    }

    private void reward(Loot.Result loot) {
        loot.lines().forEach(this::say);
        if (loadout.wears(Gear.HIGH_CLASS_ARCHFIEND_HELMET)) dress(Gear.Slot.HELMET); // its tooltip lists them
        loot.items().forEach(player.getInventory()::add);
        if (loadout.sacks) loot.sacks().forEach((item, count) -> sacks.merge(item, count, Integer::sum));
        else loot.sacks().forEach((item, count) -> player.getInventory().add(Loot.sackItem(item, count)));
        HubLook.refresh(player, purse, loadout.pet);
    }

    /** The items are in the hover text of "+32 items", which is where clients read them. */
    private void reportSacks() {
        if (sacks.isEmpty()) return;
        sackClaws += sacks.getOrDefault("Ancient Claw", 0);
        // The compactor takes 160 claws for one Enchanted Ancient Claw, in the same message [sbo].
        int compacted = loadout.compactor ? sackClaws / CLAWS_PER_ENCHANTED : 0;
        sackClaws -= compacted * CLAWS_PER_ENCHANTED;
        if (compacted > 0) sacks.merge("Enchanted Ancient Claw", compacted, Integer::sum);
        int total = sacks.values().stream().mapToInt(Integer::intValue).sum();
        Component message = Component.literal("§6[Sacks] ").append(sackPart("§a+", total, "Added items:", sacks, "+"));
        if (compacted > 0) {
            message = message.copy().append("§e, ").append(sackPart("§c-", compacted * CLAWS_PER_ENCHANTED, "Removed items:",
                Map.of("Ancient Claw", compacted * CLAWS_PER_ENCHANTED), "-"));
        }
        sacks.clear();
        player.sendSystemMessage(message.copy().append("§e. §8(Last 5s.)"));
    }

    /** "+32 items" with the items in its hover text, which is where clients read them. */
    private static Component sackPart(String sign, int total, String heading, Map<String, Integer> items, String itemSign) {
        StringBuilder hover = new StringBuilder(heading);
        items.forEach((item, count) -> hover.append("\n  ").append(itemSign).append(String.format(Locale.US, "%,d", count))
            .append(' ').append(item).append(" (Combat Sack)"));
        return Component.literal(sign + String.format(Locale.US, "%,d", total) + "§e items")
            .withStyle(style -> style.withHoverEvent(new HoverEvent.ShowText(Component.literal(hover.toString()))));
    }

    private boolean takeDropEverything() {
        boolean all = dropEverything;
        dropEverything = false;
        return all;
    }

    private void ask(SimMob mob) {
        mob.lock(true);
        later(SPHINX_ASKS_AFTER, () -> {
            if (mob.isDead()) return;
            if (sphinx != null) sphinx.lock(false);
            sphinx = mob;
            question = SphinxQuestion.random(random);
            question.lines().forEach(this::say);
        });
        // Never left standing around: without an answer it fights.
        later(SPHINX_WAITS, () -> {
            if (sphinx == mob) answer(-1);
        });
    }

    /** Null when that said all there is to say. */
    String answer(int index) {
        if (sphinx == null) return "Nobody asked.";
        boolean right = index == question.correct();
        SimMob mob = sphinx;
        sphinx = null;
        question = null;
        if (right) {
            say("§aRight answer! §7The Sphinx is intrigued by your superior intellect.");
            give(Treasure.fromSphinx(random));
        } else {
            say("§cWrong answer! Sphinx is infuriated by your inferior intellect!");
            mob.infuriate();
        }
        if (!mob.isDead()) mob.lock(false);
        return null;
    }

    SphinxQuestion question() {
        return question;
    }

    /** Everyone on the server is in one party. */
    static void partyChat(String name, String message) {
        for (SimPlayer member : PLAYERS.values()) member.say("§9Party §8> §b[MVP§c+§b] " + name + "§f: " + message);
    }

    static void allChat(String name, String message) {
        for (SimPlayer other : PLAYERS.values()) other.say("§b[MVP§c+§b] " + name + "§f: " + message);
    }

    String name() {
        return player.getGameProfile().name();
    }

    /** A rare of a party member who isn't there, shared in party chat. */
    String partnerMob(SimMob.Kind kind) {
        if (!kind.rare()) return "Only the four rares are shared.";
        BlockPos spot = findSpot(player.blockPosition(), 15, 80);
        List<SimMob> spawned = SimMob.spawn(hub(), Vec3.atBottomCenterOf(spot.above()), kind, Griffin.MYTHIC);
        looseMobs.addAll(spawned);
        partnerMobs.addAll(spawned);
        partyChat(PARTNER, "x: " + spot.getX() + ", y: " + spot.getY() + ", z: " + spot.getZ() + " | " + kind.label);
        return PARTNER + " dug out a " + kind.label + ". Do 1% of its health for loot share.";
    }

    /** A right click, on a block or not. Returns whether the item has an ability. */
    boolean use(SimItem item) {
        if (item == null || item == SimItem.SWORD) return false;
        // A click on a block often comes as two packets, one for the block and one for the item.
        if (lastAbilityTick == tick) return true;
        lastAbilityTick = tick;
        switch (item) {
            case SPADE -> useSpade();
            case AOTV -> {
                if (player.isShiftKeyDown()) teleport(true, ETHERWARP_RANGE + SimItem.TUNERS);
                else teleport(false, TRANSMISSION_RANGE + SimItem.TUNERS);
            }
            case HYPERION -> {
                if (mana < IMPACT_MANA) {
                    player.sendSystemMessage(Component.literal("§c§lNOT ENOUGH MANA"), true);
                    break;
                }
                mana -= IMPACT_MANA;
                teleport(false, IMPACT_TELEPORT);
                witherImpact();
                witherShield();
            }
            case SHURIKEN -> throwShuriken();
            case TERMINATOR -> shoot();
            default -> { }
        }
        return true;
    }

    private void teleport(boolean ether, double range) {
        Vec3 look = Particles.look(player.getYRot(), player.getXRot());
        Vec3 to = ether ? Teleports.ether(player.level(), player.getEyePosition(), look, range)
            : Teleports.instant(player.level(), player.getEyePosition(), look, range);
        if (to == null) {
            say("§cThere are blocks in the way!");
            return;
        }
        player.teleportTo(player.level(), to.x, to.y, to.z, Set.of(), player.getYRot(), player.getXRot(), false);
        // The sound and pitch clients know an etherwarp by.
        if (ether) sound(SoundEvents.ENDER_DRAGON_HURT, 0.53968257f);
        else sound(SoundEvents.ENDERMAN_TELEPORT, 1);
    }

    private void sound(SoundEvent sound, float pitch) {
        player.connection.send(new ClientboundSoundPacket(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound), SoundSource.PLAYERS,
            player.getX(), player.getY(), player.getZ(), 1, pitch, random.nextLong()));
    }

    /** 10,000 × (1 + Intelligence/100 × 0.3) to every mob within 6 blocks [wiki]. */
    private void witherImpact() {
        Hit hit = Damage.ability(stats(), Damage.WITHER_IMPACT, Damage.WITHER_IMPACT_SCALING);
        for (SimMob mob : SimMob.all()) {
            if (mob.isDead() || !mob.entity().position().closerThan(player.position(), IMPACT_RADIUS)) continue;
            Combat.hurt(mob.entity(), player.level().damageSources().indirectMagic(player, player), hit);
        }
    }

    /** 50 Vitality for an absorption shield, while none is up [wiki; that a shield up blocks a new one is a guess]. */
    private void witherShield() {
        if (shieldMax > 0 || vitality < SHIELD_VITALITY) return;
        vitality -= SHIELD_VITALITY;
        shieldMax = 600 + 16 * CATACOMBS;
        absorption = shieldMax;
        shieldUntil = tick + SHIELD_TICKS;
    }

    private void throwShuriken() {
        Vec3 look = Particles.look(player.getYRot(), player.getXRot());
        SimMob.all().stream()
            .filter(mob -> !mob.isDead() && mob.entity().position().closerThan(player.position(), SHURIKEN_RANGE))
            .filter(mob -> mob.entity().getBoundingBox().inflate(0.5)
                .clip(player.getEyePosition(), player.getEyePosition().add(look.scale(SHURIKEN_RANGE))).isPresent())
            .min(Comparator.comparingDouble(mob -> mob.entity().distanceToSqr(player)))
            .ifPresent(SimMob::star);
    }

    public void leftClick() {
        if (SimItem.of(player.getMainHandItem()) != SimItem.TERMINATOR) return;
        if (arrowHits >= SALVATION_HITS && tick - lastSalvationTick >= SALVATION_TICKS) salvation();
        shoot();
    }

    /** Three arrows, as often as Attack Speed allows [wiki]: 5 a second from 67. */
    private void shoot() {
        Stats stats = stats();
        if (tick - lastShotTick < Damage.shortbowTicks(stats.get(Stat.ATTACK_SPEED))) return;
        lastShotTick = tick;
        new SimArrow(player, explosiveArrows, stats, loadout, Damage.arrowCrits(stats, random)).shootToSide(0, 0.5f);
        new SimArrow(player, explosiveArrows, stats, loadout, Damage.arrowCrits(stats, random)).shootToSide(-SIDE_ARROW_DEGREES, 0);
        new SimArrow(player, explosiveArrows, stats, loadout, Damage.arrowCrits(stats, random)).shootToSide(SIDE_ARROW_DEGREES, 0);
        sound(SoundEvents.ARROW_SHOOT, 1);
    }

    void arrowLanded() {
        arrowHits = Math.min(SALVATION_HITS, arrowHits + 1);
    }

    /** A beam up to the first wall, through the nearest few mobs in it. */
    private void salvation() {
        lastSalvationTick = tick;
        arrowHits = 0;
        ServerLevel level = player.level();
        Vec3 eye = player.getEyePosition();
        Vec3 look = Particles.look(player.getYRot(), player.getXRot());
        Vec3 end = level.clip(new ClipContext(eye, eye.add(look.scale(SALVATION_RANGE)),
            ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getLocation();
        for (double gone = 1; gone < eye.distanceTo(end); gone += 0.5) {
            Vec3 point = eye.add(look.scale(gone));
            level.sendParticles(new DustParticleOptions(0xAA00AA, 1), point.x, point.y, point.z, 1, 0, 0, 0, 0);
        }
        sound(SoundEvents.GUARDIAN_ATTACK, 1.5f);
        Stats stats = stats();
        SimMob.all().stream()
            .filter(mob -> !mob.isDead() && mob.entity().getBoundingBox().inflate(0.3).clip(eye, end).isPresent())
            .sorted(Comparator.comparingDouble(mob -> mob.entity().distanceToSqr(player)))
            .limit(SALVATION_TARGETS)
            .forEach(mob -> Combat.hurt(mob.entity(), level.damageSources().indirectMagic(player, player),
                Damage.salvation(stats, loadout, mob.kind())));
    }

    static String toughness(int percent) {
        SimMob.toughness = percent / 100.0;
        return "New mobs have " + percent + "% of their usual health.";
    }

    String useArrows(boolean explosive) {
        explosiveArrows = explosive;
        return explosive ? "Arrows explode, on mobs and on blocks." : "Plain arrows.";
    }

    private List<SimMob> mobs() {
        List<SimMob> mobs = new ArrayList<>(looseMobs);
        for (Chain chain : chains) mobs.addAll(chain.mobs);
        return mobs;
    }

    private void useSpade() {
        long now = System.currentTimeMillis();
        if (now - lastSpadeMs < loadout.spade.cooldownMs - SPADE_SLACK_MS) return;
        BlockPos target = spadeTarget();
        if (target == null) return;
        lastSpadeMs = now;
        ranOutAt = null;
        // On a block the click has no rotation with it, so this is the one from the last tick, as on Hypixel.
        Vec3 look = Particles.look(player.getYRot(), player.getXRot());
        List<Vec3> points = Particles.trailPoints(player.getEyePosition(), look, target);
        for (int i = 0; i < points.size(); i++) {
            Vec3 point = points.get(i);
            later(2 + i * 2, () -> Particles.trail(player, point));
        }
    }

    private BlockPos spadeTarget() {
        if (ranOutAt != null) return ranOutAt;
        if (active != null) return active.pos;
        return chains.stream().map(c -> c.pos).min(Comparator.comparingDouble(p -> p.distToCenterSqr(player.position()))).orElse(null);
    }

    private void expire(Chain chain) {
        drop(chain);
        if (active == chain) {
            active = null;
            ranOutAt = chain.pos;
        }
        refill();
    }

    private void drop(Chain chain) {
        chain.mobs.forEach(SimMob::discard);
        chains.remove(chain);
    }

    /** Instead of dying: back to the Hub, and the burrow that killed them is gone with its chain. */
    void die(Entity killer) {
        SimMob mob = SimMob.of(killer);
        Chain lost = chains.stream().filter(c -> c.mobs.contains(mob)).findFirst().orElse(null);
        String by = mob == null ? "died." : "were killed by §2" + mob.title() + "§7.";
        endAfflictions();
        if (lost != null) {
            drop(lost);
            if (active == lost) active = null;
            refill();
        }
        say("§c ☠ §7You " + by);
        heal();
        player.clearFire();
        Warp.HUB.send(player);
    }

    /** More bleed from a Minotaur. Every 2s it hurts 75 a stack, and it stops after 5s without more [wiki]. */
    void bleed(SimMob minotaur, int stacks) {
        if (bleedStacks == 0) nextBleedTick = tick + BLEED_TICKS;
        bleedStacks += stacks;
        bleeder = minotaur;
        lastBleedTick = tick;
    }

    int bleedStacks() {
        return bleedStacks;
    }

    /** The Manticore's sting: no healing, and its timer starts. A second sting doesn't start it again. */
    void sting(SimMob manticore) {
        if (stungBy != null) return;
        stungBy = manticore;
        stingEnds = tick + STING_TICKS;
        say("§2§lFATAL STING! §cKill the §2" + manticore.title() + "§c in 45 seconds or die!");
    }

    /** King Minos's rod: held where you stand. */
    void trap(int ticks) {
        trappedAt = player.position();
        trappedUntil = tick + ticks;
    }

    private void tickAfflictions() {
        if (bleedStacks > 0) {
            if (bleeder == null || bleeder.isDead() || tick - lastBleedTick >= BLEED_RESET_TICKS) {
                bleedStacks = 0;
                bleeder = null;
            } else if (tick >= nextBleedTick) {
                nextBleedTick = tick + BLEED_TICKS;
                Combat.hurt(player, player.level().damageSources().mobAttack(bleeder.entity()), Hit.exact(bleeder.bleedDamage(bleedStacks)));
            }
        }
        if (stungBy != null) {
            if (stungBy.isDead()) {
                stungBy = null;
            } else if (tick >= stingEnds) {
                die(stungBy.entity());
                return;
            }
        }
        if (trappedAt != null) {
            if (tick >= trappedUntil) trappedAt = null;
            else if (player.position().distanceToSqr(trappedAt) > 0.04) {
                player.teleportTo(player.level(), trappedAt.x, trappedAt.y, trappedAt.z, Set.of(), player.getYRot(), player.getXRot(), false);
            }
        }
    }

    private void endAfflictions() {
        harpy = null;
        harpyCut = 0;
        absorption = 0;
        shieldMax = 0;
        bleedStacks = 0;
        bleeder = null;
        stungBy = null;
        trappedAt = null;
    }

    Loadout loadout() {
        return loadout;
    }

    /**
     * {@code /sim griffin}: an owned Griffin of that rarity out (the one holding what the summoned Griffin holds if
     * there is one, else the first; a new one if none), or none.
     */
    String setGriffin(Griffin griffin) {
        if (griffin == Griffin.NONE) {
            summonPet(null);
            return "No pet: new mobs are " + griffin.prefix + ".";
        }
        Pet.Rarity rarity = Pet.Rarity.of(griffin);
        Pet.Held held = loadout.pet != null && loadout.pet.type() == Pet.Type.GRIFFIN ? loadout.pet.held() : null;
        Pet pet = loadout.pets.stream().filter(p -> p.type() == Pet.Type.GRIFFIN && p.rarity() == rarity && p.held() == held).findFirst()
            .orElseGet(() -> loadout.pets.stream().filter(p -> p.type() == Pet.Type.GRIFFIN && p.rarity() == rarity).findFirst()
                .orElseGet(() -> loadout.own(Pet.Type.GRIFFIN, rarity, held)));
        if (pet.equals(loadout.pet)) return griffin.label() + " already.";
        summonPet(pet);
        return pet.label() + ": new mobs are " + griffin.prefix + ".";
    }

    /**
     * Summons a pet by hand (from /pets or a command), or despawns the one out with null: "You despawned your …!" and
     * "You summoned your …!", and the tab list line [sbo PetReader].
     */
    void summonPet(Pet pet) {
        Pet was = loadout.pet;
        if (Objects.equals(was, pet)) return;
        if (was != null) say("§aYou despawned your " + was.rarity().colour + was.type().label + "§a!");
        if (pet != null && !loadout.pets.contains(pet)) loadout.pets.add(pet);
        loadout.summon(pet);
        if (pet != null) say("§aYou summoned your " + pet.name() + "§a!");
        petChanged();
    }

    /** {@code /sim pet}: an owned pet like this out, given first if there is none. */
    String summonPet(Pet.Type type, Pet.Rarity rarity, Pet.Held held) {
        if (held == Pet.Held.FOUR_EYED_FISH && type != Pet.Type.GRIFFIN) return "Only a Griffin can hold a Four-Eyed Fish [wiki].";
        Pet pet = loadout.own(type, rarity == null ? type.usualRarity() : rarity, held);
        summonPet(pet);
        return pet.label() + " out; new mobs are " + loadout.griffin.prefix + ".";
    }

    /** The Daedalus Blade copies the pet; the tab list shows it. */
    private void petChanged() {
        dress(Gear.Slot.WEAPON);
        maxHealth = stats().get(Stat.HEALTH);
        health = Math.min(health, maxHealth);
        HubLook.refresh(player, purse, loadout.pet);
    }

    /**
     * Autopet's rule for this, if one would change the pet. Within its cooldown the swap waits for it to end, the
     * newest wanted pet winning [guess]. True when the pet changed now.
     */
    boolean autopet(Autopet.Trigger trigger) {
        Pet next = Autopet.pick(loadout, trigger);
        if (next == null) return false;
        if (tick - lastAutopetTick < Autopet.COOLDOWN_TICKS) {
            pendingAutopet = next;
            return false;
        }
        autopetEquip(next);
        return true;
    }

    /** Only the Autopet line, no summon or despawn line [sbo PetReader, SboTest]. */
    private void autopetEquip(Pet pet) {
        lastAutopetTick = tick;
        pendingAutopet = null;
        loadout.summon(pet);
        say("§cAutopet §eequipped your " + pet.name() + "§e! §a§lVIEW RULE");
        petChanged();
    }

    /** A hit on or from a mythological mob: after {@link #COMBAT_TICKS} without one, that is entering combat. */
    void fighting() {
        boolean entering = tick - lastFightTick > COMBAT_TICKS;
        lastFightTick = tick;
        if (entering) autopet(Autopet.Trigger.ENTER_COMBAT);
    }

    /** {@code /sim autopet preset}. */
    String autopetPreset(Autopet.RuleSet set) {
        return Autopet.apply(set, loadout);
    }

    String autopetClear() {
        loadout.rules.clear();
        pendingAutopet = null;
        return "No Autopet rules.";
    }

    /** Autopet's rules can be switched on and off in its menu. */
    void toggleRule(int index) {
        if (index >= 0 && index < loadout.rules.size()) loadout.rules.set(index, loadout.rules.get(index).toggled());
    }

    /** A new spade in its slot. Chains already running keep their length. */
    String setSpade(Spade spade) {
        loadout.spade = spade;
        replaceSpade();
        return spade.label + "§7: " + spade.cooldownMs / 1000.0 + "s, chains of " + loadout.chainLength() + ".";
    }

    String setErudite(boolean on) {
        loadout.erudite = on;
        replaceSpade();
        return "Erudite " + (on ? "on" : "off") + ": new chains have " + loadout.chainLength() + " burrows.";
    }

    private void replaceSpade() {
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            if (SimItem.of(player.getInventory().getItem(slot)) == SimItem.SPADE) {
                player.getInventory().setItem(slot, SimItem.spade(loadout.spade, loadout.erudite));
            }
        }
    }

    String setShard(Shard shard, int level) {
        loadout.setLevel(shard, level);
        return shard.label + " Shard (" + shard.attribute + ") at level " + loadout.level(shard) + ".";
    }

    /** What the loadout comes to, one line each. */
    List<String> loadoutSummary() {
        return List.of(
            (loadout.pet == null ? "§7No pet" : loadout.pet.label()) + "§7, " + loadout.spade.label + "§7" + (loadout.erudite ? " with Erudite" : "")
                + ": chains of " + loadout.chainLength() + ", " + loadout.spade.cooldownMs / 1000.0 + "s",
            "§7Tracking §a" + fmt(loadout.tracking(1)) + "§7 on the first burrow, §a" + fmt(loadout.tracking(Chain.LENGTH)) + "§7 on the last",
            "§7Magic Find §b" + fmt(loadout.magicFind(SimMob.Kind.MINOS_HUNTER)) + "§7, on elusive mobs §b"
                + fmt(loadout.magicFind(SimMob.Kind.SPHINX)),
            "§7Ruler §c+" + fmt(loadout.rulerBonus(SimMob.Kind.MINOS_HUNTER)) + "%§7 (elusive §c+" + fmt(loadout.rulerBonus(SimMob.Kind.SPHINX))
                + "%§7), other damage §cx" + fmt(loadout.damageMultiplier) + "§7, burrow coins §6x" + fmt(loadout.burrowCoins()),
            "§7Autopet: §e" + loadout.rules.stream().filter(Autopet.Rule::enabled).count() + "§7 rules on, " + loadout.pets.size()
                + " pets owned",
            "§7Charm Chance §a" + loadout.charmChance + "%§7, sacks " + (loadout.sacks ? "§aon" : "§coff") + "§7, compactor "
                + (loadout.compactor ? "§aon" : "§coff"));
    }

    /** The stats now and what one hit does on a Minos Hunter, no crit / crit, by weapon. */
    List<String> statLines() {
        Stats stats = stats();
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (Stat stat : Stat.values()) {
            if (stat == Stat.DAMAGE) continue;
            if (line.length() > 60) {
                lines.add(line.toString());
                line.setLength(0);
            }
            line.append(line.isEmpty() ? "" : "§7, ").append(stat.colour).append(stat.symbol).append(' ')
                .append(whole(stats.get(stat))).append(stat == Stat.CRIT_CHANCE || stat == Stat.CRIT_DAMAGE ? "%" : "")
                .append(" §7").append(stat.label);
        }
        lines.add(line.toString());
        for (SimItem weapon : List.of(SimItem.SWORD, SimItem.TERMINATOR)) {
            Stats with = Stats.of(loadout, weapon, health / Math.max(1, maxHealth), dominus);
            Hit plain = weapon == SimItem.SWORD ? meleeOnHunter(with, false) : Damage.arrow(with, loadout, SimMob.Kind.MINOS_HUNTER, false);
            Hit crit = weapon == SimItem.SWORD ? meleeOnHunter(with, true) : Damage.arrow(with, loadout, SimMob.Kind.MINOS_HUNTER, true);
            lines.add("§7" + weapon.label() + ": §f" + whole(plain.amount()) + " §7/ §6" + whole(crit.amount()) + " §7crit"
                + (weapon == SimItem.SWORD ? ", every " + Damage.meleeTicks(with.get(Stat.ATTACK_SPEED)) + " ticks"
                : ", 3 every " + Damage.shortbowTicks(with.get(Stat.ATTACK_SPEED)) + " ticks"));
        }
        return lines;
    }

    private Hit meleeOnHunter(Stats stats, boolean crit) {
        return Hit.exact(Damage.meleeAmount(stats, loadout, SimMob.Kind.MINOS_HUNTER, false, crit));
    }

    String preset(Preset preset) {
        preset.apply(loadout);
        dressUp();
        return preset.label() + ": " + preset.what + ".";
    }

    /** A piece in its slot, or the slot emptied with null. */
    String wear(Gear.Slot slot, Gear piece) {
        if (piece == null) loadout.gear.remove(slot);
        else loadout.gear.put(slot, piece);
        dressUp();
        return slot.label() + ": " + (piece == null ? "nothing" : piece.stack(loadout).getHoverName().getString()) + ".";
    }

    String crimson(Gear.CrimsonTier tier) {
        loadout.crimsonTier = tier;
        dressUp();
        return "Crimson armor is " + tier.label() + ".";
    }

    String crown(long coins) {
        loadout.crownCoins = Math.max(0, Math.min(Gear.CROWN_FULL, coins));
        dressUp();
        return "The Crown of Avarice has consumed " + String.format(Locale.US, "%,d", loadout.crownCoins) + " coins: +"
            + Gear.digits(loadout.crownCoins) + " Magic Find, x" + fmt(Gear.crownDamage(loadout.crownCoins)) + " damage.";
    }

    String archfiend(Loot.ArchfiendRoll roll) {
        loadout.archfiend = roll;
        return switch (roll) {
            case RANDOM -> "The High Class Archfiend Helmet doubles or deletes by chance.";
            case DOUBLE -> "The High Class Archfiend Helmet doubles every drop.";
            case DELETE -> "The High Class Archfiend Helmet deletes every drop.";
        } + (loadout.wears(Gear.HIGH_CLASS_ARCHFIEND_HELMET) ? "" : " Wear it first: /sim gear helmet high_class_archfiend_helmet");
    }

    String godPotion(boolean on) {
        loadout.godPotion = on;
        heal();
        return on ? "God Potion on: its stats, 45 Health a second, 375 absorption, 56% dodge, +80% bow damage, +10 Magic Find,"
            + " jumps of 4.9 blocks."
            : "No God Potion.";
    }

    /** The summoned Griffin takes a Four-Eyed Fish, or gives up what it holds. Only a Griffin can hold one [wiki]. */
    String fish(boolean on) {
        Pet pet = loadout.pet;
        if (pet == null || pet.type() != Pet.Type.GRIFFIN) return "Summon a Griffin first: only a Griffin can hold a Four-Eyed Fish.";
        loadout.replace(pet.holding(on ? Pet.Held.FOUR_EYED_FISH : null));
        // [sbo PetReader] matches the bare text; the colours are a [guess].
        if (on) say("§aYour pet is now holding " + Pet.Held.FOUR_EYED_FISH.colour + Pet.Held.FOUR_EYED_FISH.label + "§a.");
        petChanged();
        return "The Griffin " + (on ? "holds a Four-Eyed Fish" : "holds nothing") + ".";
    }

    /** What the profile adds to a stat, on top of the base, the Griffin, the weapon and attributes. */
    String setStat(Stat stat, double value) {
        loadout.profile.put(stat, value);
        if (stat == Stat.HEALTH) heal();
        return stat.label + " +" + whole(value) + " from the profile; " + whole(stats().get(stat)) + " in all with what you hold.";
    }

    private static String fmt(double value) {
        return String.format(Locale.ROOT, "%.2f", value).replaceAll("\\.?0+$", "");
    }

    void openLoadout() {
        LoadoutMenu.open(this, player);
    }

    void openLoadout(LoadoutMenu.Page page) {
        LoadoutMenu.open(this, player, page);
    }

    /** One of Hypixel's menus: /stats, /equipment, /bestiary, /pets. */
    public void openMenu(SkyblockMenu.Page page) {
        SkyblockMenu.open(this, player, page);
    }

    /** A burrow where they stand: a fresh Start, or a chain halfway through. */
    String placeBurrow(BurrowType type) {
        BlockPos spot = player.blockPosition().below();
        if (!HubSpots.inBounds(spot) || !prepare(spot)) return "Stand on grass inside the burrow area.";
        if (chains.stream().anyMatch(c -> c.pos.equals(spot))) return "There is one here already.";
        makeRoom();
        addBurrow(spot, type);
        return type + " burrow at " + spot.toShortString() + ".";
    }

    /** A burrow here without asking whether it is grass in the Hub: for {@link #placeBurrow} and tests. */
    Chain addBurrow(BlockPos spot, BurrowType type) {
        Chain chain = new Chain(spot, type, type == BurrowType.START ? 0 : Math.min(5, loadout.chainLength() - 1), loadout.chainLength());
        chain.lastDigMs = System.currentTimeMillis();
        chains.add(chain);
        return chain;
    }

    /** A Start burrow close by, or the chain dug last moved on to a step. */
    String startChain(int step) {
        if (step > 0) {
            if (active == null) return "Dig a burrow first.";
            if (step >= active.length) return "This chain has " + active.length + " burrows.";
            active.step = step;
            return "The next burrow of this chain counts as " + (step + 1) + "/" + active.length + ".";
        }
        makeRoom();
        Chain chain = new Chain(findSpot(player.blockPosition(), 5, 30), BurrowType.START, 0, loadout.chainLength());
        chains.add(chain);
        return "Start burrow at " + chain.pos.toShortString() + ".";
    }

    private void makeRoom() {
        if (chains.size() < MAX_CHAINS) return;
        // An unstarted one if there is any.
        drop(chains.stream().filter(c -> !c.running()).findFirst().orElse(chains.get(0)));
        if (!chains.contains(active)) active = null;
    }

    String spawnMob(SimMob.Kind kind) {
        List<SimMob> spawned = SimMob.spawn(hub(), player.position(), kind, loadout.griffin);
        spawned.forEach(mob -> dugWith.put(mob, loadout.griffin));
        looseMobs.addAll(spawned);
        if (kind == SimMob.Kind.SPHINX) spawned.forEach(this::ask);
        return "Spawned " + kind.label + ".";
    }

    /** What the next mob burrow holds, instead of a random mob. */
    String nextMob(SimMob.Kind kind) {
        nextKind = kind;
        return "The next mob burrow holds " + kind.label + ".";
    }

    /**
     * The two lines Hypixel names the profile with after every join. SBO only counts burrows for a profile it knows, and
     * reports them to its backend when it has a key. That is why this is a command and not sent on its own.
     */
    String nameProfile() {
        say("§aYou are playing on profile: §ePapaya");
        say("§8Profile ID: 00000000-0000-4000-8000-000000000001");
        return null;
    }

    String cocoonNext() {
        cocoonNext = true;
        return "The next mob you kill gets cocooned.";
    }

    String dropEverything() {
        dropEverything = true;
        return "The next mob drops everything it can.";
    }

    String expireActive() {
        if (active == null) return "Dig a burrow first.";
        expire(active);
        return "The chain ran out; the spade points at its old burrow once more.";
    }

    void clear() {
        removeMobs();
        endAfflictions();
        chains.clear();
        active = null;
        sphinx = null;
        ranOutAt = null;
        tasks.clear();
        refill();
    }

    /** Off to another dimension and back: the client gets a new world, as from a lobby swap. */
    void swapLobby() {
        clear();
        ServerLevel away = player.level().getServer().getLevel(Level.END);
        player.teleportTo(away, 5000.5, 200, 5000.5, Set.of(), 0, 0, true);
        later(5, () -> {
            Warp.HUB.send(player);
            HubLook.refresh(player, purse, loadout.pet);
        });
    }

    List<String> reveal() {
        List<String> lines = new ArrayList<>();
        for (Chain chain : chains) {
            lines.add((chain == active ? "§a> " : "§7- ") + chain.type + " §f" + chain.pos.toShortString() + " §7step "
                + chain.step + "/" + chain.length + (chain.opened ? ", opened" : "") + ", "
                + Math.round(Math.sqrt(chain.pos.distToCenterSqr(player.position()))) + " blocks away");
        }
        return lines;
    }

    private void removeMobs() {
        for (Chain chain : chains) {
            chain.mobs.forEach(SimMob::discard);
            chain.mobs.clear();
        }
        looseMobs.forEach(SimMob::discard);
        looseMobs.clear();
        partnerMobs.clear();
    }

    /** The chain dug last, for tests. */
    public Chain active() {
        return active;
    }

    public List<Chain> chains() {
        return List.copyOf(chains);
    }

    private void say(String message) {
        player.sendSystemMessage(Component.literal(message));
    }
}
