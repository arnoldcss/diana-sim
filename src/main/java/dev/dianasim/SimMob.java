package dev.dianasim;

import com.google.common.collect.HashMultimap;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.feline.CatVariants;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** A mythological mob with the armor stand that carries its name plate, and who hurt it how much. */
public final class SimMob {
    /**
     * Weights, health, damage, coins and claws are the wiki's for a Mythic Griffin. Minos Hunter is a zombie there,
     * a husk here, which is as big and doesn't burn; Lynxes, Bull and Gaia are a cat, a cow and an iron golem. The
     * rest are players with the skins Hypixel gives them [wiki; hashes from RitualPractice, MIT], so they have a
     * player's hitbox. How fast each one is, is a guess from its description.
     *
     * <p>After the skin: health and damage, in SkyBlock numbers. How long a fight takes comes from the player's stats
     * ({@link Loadout#DEFAULT_PROFILE}).
     */
    public enum Kind {
        MINOS_HUNTER("Minos Hunter", 1000, EntityTypes.HUSK, null, 1.75e6, 4000, 70, 8, 1),
        SIAMESE_LYNXES("Siamese Lynxes", 1000, EntityTypes.CAT, null, 1.25e6, 3000, 64, 8, 1.2),
        CRETAN_BULL("Cretan Bull", 800, EntityTypes.COW, null, 3e6, 2750, 72, 10, 1),
        STRANDED_NYMPH("Stranded Nymph", 800, EntityTypes.MANNEQUIN,
            "5596b05a16b34310a448526238b2fc655c8955c856698c7d6b1db9ad9e4227fb", 2.5e6, 2500, 69, 10, 0.6),
        HARPY("Harpy", 600, EntityTypes.MANNEQUIN,
            "470ee91ee1a0059331d7ec924a09b86480bd96dae1914ff85c2cd3b7134ab683", 3.75e6, 6500, 83, 12, 1),
        GAIA_CONSTRUCT("Gaia Construct", 600, EntityTypes.IRON_GOLEM, null, 3.5e6, 5000, 80, 12, 0.8),
        MINOTAUR("Minotaur", 400, EntityTypes.MANNEQUIN,
            "35912dbd420c0f35edb418ab6de8d655da7d34cc8c77bbef3a912b5daf13e8eb", 1.55e7, 1000, 78, 14, 1),
        MINOS_CHAMPION("Minos Champion", 400, EntityTypes.MANNEQUIN,
            "ff7e78650842e95fab39514dad3c613f7716f62b62793aa1317e80a23286b83c", 2.5e7, 2500, 95, 14, 1),
        MINOS_INQUISITOR("Minos Inquisitor", 75, EntityTypes.MANNEQUIN,
            "3e1a601b1ad6409049a5fdf48047cfa52a1a7797a8ac5ee93fb0a2b1bb3bcd32", 8e7, 900, 96, 32, 1),
        SPHINX("Sphinx", 75, EntityTypes.MANNEQUIN,
            "cbba3f3ae5e3577e0ae37c302e8bf838d344359a7c7698c236687b74bc573a1a", 6.5e7, 5000, 116, 32, 0.8),
        MANTICORE("Manticore", 15, EntityTypes.MANNEQUIN,
            "9e057e819907a638975760b9cd935cb8a57dbf2816954ac8d944196a4e8b02ca", 1.25e8, 5000, 125, 64, 1.6),
        KING_MINOS("King Minos", 15, EntityTypes.MANNEQUIN,
            "c84cd85a049fa9b3256baa34894ec07d858c4f324c30ebd80435f2c4ca9869d5", 1e8, 2500, 112, 64, 1);

        final String label;
        private final int weight;
        private final EntityType<? extends LivingEntity> entity;
        private final String skin;
        private final double health;
        private final int damage;
        final int coins;
        final int claws;
        private final double speed;

        Kind(String label, int weight, EntityType<? extends LivingEntity> entity, String skin, double health, int damage,
             int coins, int claws, double speed) {
            this.label = label;
            this.weight = weight;
            this.entity = entity;
            this.skin = skin;
            this.health = health;
            this.damage = damage;
            this.coins = coins;
            this.claws = claws;
            this.speed = speed;
        }

        /** Tracking makes the elusive ones more likely, each point by 1% [wiki]. */
        private double share(double tracking) {
            return rare() ? weight * (1 + tracking / 100.0) : weight;
        }

        /** The elusive ones: they give loot share and get shared with the party. */
        boolean rare() {
            return this == MINOS_INQUISITOR || this == SPHINX || this == MANTICORE || this == KING_MINOS;
        }

        /** Among the mobs this Griffin can dig out. */
        public static Kind roll(Random random, Griffin griffin, double tracking) {
            double total = 0;
            for (Kind kind : values()) if (griffin.unlocks(kind)) total += kind.share(tracking);
            double left = random.nextDouble() * total;
            for (Kind kind : values()) {
                if (!griffin.unlocks(kind)) continue;
                left -= kind.share(tracking);
                if (left < 0) return kind;
            }
            return MINOS_HUNTER;
        }

        /** Only the Exalted Sphinx and Inquisitor differ that the wiki gives. */
        double health(Griffin griffin) {
            if (griffin == Griffin.LEGENDARY && this == SPHINX) return 4e7;
            if (griffin == Griffin.LEGENDARY && this == MINOS_INQUISITOR) return 5e7;
            return health;
        }

        int damage(Griffin griffin) {
            if (griffin == Griffin.LEGENDARY && this == SPHINX) return 3500;
            if (griffin == Griffin.LEGENDARY && this == MINOS_INQUISITOR) return 700;
            return damage;
        }

        static Kind byName(String name) {
            for (Kind kind : values()) {
                if (kind.label.equalsIgnoreCase(name) || kind.name().equalsIgnoreCase(name.replace(' ', '_'))) return kind;
            }
            return null;
        }
    }

    /** The vanilla health, which is only a bar that follows the SkyBlock health. */
    private static final float BAR = 1000;
    /** What King Minos's shield takes before he can be hurt. */
    private static final int KING_HITS = 75;
    private static final double INFURIATED = 1.5;
    private static final float MAX_RAGE = 7;
    private static final double SEES = 32;
    /**
     * How far a melee hit lands from the mob's middle, past half its width. RitualPractice lands them from 2.4 to
     * 4 blocks; a box touch (vanilla's 0.8) let a player in reach of their own sword stand where nothing hit back.
     */
    private static final double REACH = 2.5;
    /** Mannequins stop walking this close, so that they don't shove the player around. */
    private static final double CLOSE_ENOUGH = 1.2;
    /** Vanilla mobs' Movement Speed, so that a husk or a cow keeps up with a walking player like the rest [guess]. */
    private static final double VANILLA_SPEED = 0.32;
    /** Arrows' and snowballs' fall a tick, for aiming. */
    private static final double ARROW_GRAVITY = 0.05;
    /** Ticks from the iron under a player to the lightning: RitualPractice gives 12 to 16, this was 30 [guess]. */
    private static final int STRIKE_TICKS = 20;
    private static final int SPLASH_TICKS = 20;
    /** Between the extra strikes of Ferocity [guess: the wiki doesn't say]. */
    private static final int FEROCITY_TICKS = 3;
    /** How a crit number is coloured, one colour per character after the first star [client, measured]. */
    private static final String[] CRIT_COLOURS = {"§f", "§e", "§6", "§c", "§c", "§f"};
    /** Blocks a tick at speed 1, for the ones moved by hand: 4.4 a second, a walking player's [guess]. */
    private static final double WALK = 0.22;
    /** They take some knockback, not all [wiki: "reduced"]. */
    private static final double KNOCKBACK_RESISTANCE = 0.5;
    /** Below this they fell off the Hub [guess]; they come back to their owner after a while [wiki for Lynxes]. */
    static double voidY = 40;
    private static final int VOID_TICKS = 60;
    /** The commons walk out this far from their burrow and circle there until someone comes close [RitualPractice]. */
    private static final double CIRCLE_RADIUS = 3;
    private static final double NOTICES = 8;
    private static final int GAIA_THROW_TICKS = 140;

    private static final Map<UUID, SimMob> ALL = new HashMap<>();

    /** Times the health of every mob from now on, to tune fights without a restart. */
    static double toughness = 1;
    /** Off for tests that need mobs to only stand and take hits. */
    public static boolean specials = true;

    private final Kind kind;
    private final Griffin griffin;
    private final String title;
    private final LivingEntity mob;
    private final ArmorStand plate;
    private final Vec3 home;
    private final Random random = new Random();
    /** Damage numbers in the air, with the ticks they have left. */
    private final Map<ArmorStand, Integer> splashes = new HashMap<>();
    /** SkyBlock health taken off by each player. */
    private final Map<UUID, Double> damage = new HashMap<>();
    private double maxHealth;
    private double health;
    /** The hit the game is deciding on, and by whom. */
    private Hit pending;
    private ServerPlayer pendingBy;
    private double pendingAmount;
    /** No melee hit lands before this age, by the Attack Speed of the last one. */
    private int meleeReadyAt;
    /** Ferocity strikes still to come. */
    private final List<FerocityStrike> extraStrikes = new ArrayList<>();
    private int age;
    private int nextAttack;
    /** Hit by a shuriken. */
    private boolean starred;
    /** Hidden and untouchable, while the Sphinx waits for its answer. */
    private boolean locked;
    /** Moves no more, for tests. */
    private boolean frozen;
    private int hitsLeft;
    /** What King Minos rides until his shield is gone. */
    private Sheep sheep;
    /** Hits on a Gaia Construct since the last one that did damage. */
    private int blockedHits;
    /** The other of two lynxes. Only one of them can be hurt at a time, in turns. */
    private SimMob twin;
    private boolean turn = true;
    /** The Stranded Nymph stopped at half health, as she does once. */
    private boolean halved;
    private boolean deathSeen;
    private ArmorStand cocoon;

    // Special attacks
    private final List<Strike> strikes = new ArrayList<>();
    /** Hits each player landed on an Inquisitor: each takes 10% off their stats, up to 40% [wiki]. */
    private final Map<UUID, Integer> shred = new HashMap<>();
    private int voidTicks;
    private int nextSpecial = 60;
    private int nextShot;
    private int nextThrow = 40;
    /** The Bull: when its charge started, and where it goes. */
    private int chargeUntil;
    private Vec3 chargeTo;
    private int restUntil;
    /** The Manticore: when the arrows come after its head glowed green. */
    private int stingAt = -1;
    /** King Minos's rage, 0 to 100, once his shield is gone [wiki]. */
    private int rage;
    /** Where the far away player stood since when, for the Champion's lightning. */
    private int farSince = -1;
    /** Where its target was last tick and how fast it goes, to lead what it throws. */
    private Vec3 targetSeen;
    private Vec3 targetSpeed = Vec3.ZERO;
    /** The Minotaur runs from 27 bleed until the bleed is gone [wiki]. */
    private boolean fleeing;
    /** The Nymph's pool, shown as water to players near, from half health on [wiki: a 5x5 grid]. */
    private final Set<BlockPos> pool = new HashSet<>();
    private boolean poolDue;
    /** The Harpy was in the air last tick, to rest a moment after landing. */
    private boolean airborne;
    /** The Sphinx after a wrong answer: its hits bleed [wiki: "a stronger bleeding effect"]. */
    private boolean infuriated;
    /** Players the Manticore's arrows stung this barrage: the rest of its arrows do less to them. */
    private final Set<UUID> stung = new HashSet<>();
    /** King Minos's rod: where its line fell, and when it catches whoever still stands there. */
    private Vec3 rodAt;
    private int rodCatches;
    private ServerPlayer rodTarget;
    /** King Minos's fire all around him, when it goes off. */
    private int fireAt = -1;
    /** The part of King Minos's hit that is true damage, while it is being dealt. */
    private boolean trueHit;

    /** A lightning strike on the blocks shown as iron to everyone near, and when it falls. */
    private record Strike(Set<BlockPos> blocks, int at, ServerPlayer target, double damage) {}

    private record FerocityStrike(int at, ServerPlayer by, Hit hit) {}

    private SimMob(Kind kind, Griffin griffin, LivingEntity mob, ArmorStand plate) {
        this.kind = kind;
        this.griffin = griffin;
        maxHealth = kind.health(griffin) * toughness;
        health = maxHealth;
        this.title = griffin.prefix + " " + kind.label;
        this.mob = mob;
        this.plate = plate;
        this.home = mob.position();
        tick();
    }

    /** One mob, or the two lynxes. Empty when the game refuses to make the entity. */
    static List<SimMob> spawn(ServerLevel level, Vec3 at, Kind kind, Griffin griffin) {
        SimMob one = make(level, at, kind, griffin);
        if (one == null) return List.of();
        if (kind != Kind.SIAMESE_LYNXES) return List.of(one);
        SimMob other = make(level, at.add(1, 0, 0), kind, griffin);
        if (other == null) return List.of(one);
        one.twin = other;
        other.twin = one;
        // The black one can be hurt first, SBO's players say.
        one.mob.setComponent(DataComponents.CAT_VARIANT, level.registryAccess().getOrThrow(CatVariants.BLACK));
        other.mob.setComponent(DataComponents.CAT_VARIANT, level.registryAccess().getOrThrow(CatVariants.SIAMESE));
        other.turn = false;
        return List.of(one, other);
    }

    private static SimMob make(ServerLevel level, Vec3 at, Kind kind, Griffin griffin) {
        LivingEntity mob = kind.entity.create(level, EntitySpawnReason.COMMAND);
        ArmorStand plate = stand(level, at);
        if (mob == null || plate == null) return null;
        mob.snapTo(at.x, at.y, at.z, 0, 0);
        mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(BAR);
        mob.getAttribute(Attributes.ARMOR).setBaseValue(0);
        mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(KNOCKBACK_RESISTANCE);
        mob.setHealth(mob.getMaxHealth());
        if (mob instanceof Mob vanilla) {
            vanilla.setPersistenceRequired();
            // Moved and made to attack by this class, so that cows do it too.
            vanilla.removeAllGoals(goal -> true);
            vanilla.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(VANILLA_SPEED);
        }
        if (mob instanceof Mannequin player) dress(player, kind);

        SimMob made = new SimMob(kind, griffin, mob, plate);
        ALL.put(mob.getUUID(), made);
        level.addFreshEntity(mob);
        level.addFreshEntity(plate);
        if (kind == Kind.KING_MINOS) made.mount(level);
        return made;
    }

    /** The mob's skin, no "NPC" line under it, and what it holds. */
    private static void dress(Mannequin player, Kind kind) {
        String texture = "{\"textures\":{\"SKIN\":{\"url\":\"http://textures.minecraft.net/texture/" + kind.skin + "\"}}}";
        HashMultimap<String, Property> properties = HashMultimap.create();
        properties.put("textures", new Property("textures", Base64.getEncoder().encodeToString(texture.getBytes(StandardCharsets.UTF_8))));
        String name = kind.name().length() > 16 ? kind.name().substring(0, 16) : kind.name();
        player.setProfile(ResolvableProfile.createResolved(new GameProfile(UUID.nameUUIDFromBytes(kind.skin.getBytes()), name,
            new PropertyMap(properties))));
        player.setHideDescription(true);
        player.getAttribute(Attributes.STEP_HEIGHT).setBaseValue(1);
        ItemStack held = switch (kind) {
            case MINOS_CHAMPION, MINOS_INQUISITOR -> new ItemStack(Items.IRON_SWORD);
            case MINOTAUR -> new ItemStack(Items.IRON_AXE);
            case KING_MINOS -> new ItemStack(Items.GOLDEN_AXE);
            case HARPY -> new ItemStack(Items.BOW);
            default -> ItemStack.EMPTY;
        };
        player.setItemSlot(EquipmentSlot.MAINHAND, held);
    }

    private void mount(ServerLevel level) {
        hitsLeft = KING_HITS;
        sheep = EntityTypes.SHEEP.create(level, EntitySpawnReason.COMMAND);
        if (sheep != null) {
            sheep.snapTo(mob.getX(), mob.getY(), mob.getZ(), 0, 0);
            sheep.setColor(DyeColor.ORANGE);
            sheep.setPersistenceRequired();
            sheep.removeAllGoals(goal -> true);
            sheep.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(VANILLA_SPEED);
            ALL.put(sheep.getUUID(), this); // hitting it is hitting him
            level.addFreshEntity(sheep);
            mob.startRiding(sheep, true, true);
        }
        showPlate();
    }

    private void dismount() {
        if (sheep == null) return;
        ALL.remove(sheep.getUUID());
        sheep.discard();
        sheep = null;
    }

    private static ArmorStand stand(ServerLevel level, Vec3 at) {
        ArmorStand stand = EntityTypes.ARMOR_STAND.create(level, EntitySpawnReason.COMMAND);
        if (stand == null) return null;
        stand.snapTo(at.x, at.y, at.z, 0, 0);
        stand.setInvisible(true);
        stand.setMarker(true);
        stand.setNoGravity(true);
        stand.setInvulnerable(true);
        return stand;
    }

    /** The simulated mob behind an entity, or null. */
    public static SimMob of(Entity entity) {
        return entity == null ? null : ALL.get(entity.getUUID());
    }

    static List<SimMob> all() {
        return ALL.values().stream().distinct().toList();
    }

    void tick() {
        for (Iterator<Map.Entry<ArmorStand, Integer>> it = splashes.entrySet().iterator(); it.hasNext();) {
            Map.Entry<ArmorStand, Integer> splash = it.next();
            splash.setValue(splash.getValue() - 1);
            if (splash.getValue() > 0) continue;
            splash.getKey().discard();
            it.remove();
        }
        if (mob.isRemoved()) {
            plate.discard();
            dismount();
            clearStrikes();
            ALL.remove(mob.getUUID());
            return;
        }
        age++;
        showPlate();
        strikeAgain();
        if (!locked && !isDead()) {
            if (!frozen) {
                act();
                comeBackFromVoid();
            }
            runStrikes();
        } else if (isDead()) {
            clearStrikes();
        }
        if (twin != null && canBeHurt() && age % 10 == 0) {
            ((ServerLevel) mob.level()).sendParticles(ParticleTypes.ANGRY_VILLAGER, mob.getX(), mob.getY() + 1, mob.getZ(), 1, 0.2, 0.2, 0.2, 0);
        }
    }

    private void act() {
        ServerLevel level = (ServerLevel) mob.level();
        Player nearest = level.getNearestPlayer(mob, SEES);
        if (!(nearest instanceof ServerPlayer target) || target.isSpectator()) {
            targetSeen = null;
            if (circles()) circle();
            return;
        }
        watch(target);
        double distance = mob.distanceTo(target);
        lookAt(target.position());
        if (poolDue) fillPool(level);
        if (specials) special(level, target, distance);
        if (charging()) return; // running in a line, not walking
        if (kind == Kind.CRETAN_BULL && age < restUntil) {
            // Stands for the rest after a charge, but whoever touches it still gets hit [wiki].
            stop();
            meleeIfClose(level, target);
            return;
        }
        if (kind == Kind.MINOTAUR && specials) {
            int bleed = bleed(target);
            if (bleed >= SimPlayer.BLEED_FLEE) fleeing = true;
            else if (bleed == 0) fleeing = false;
            if (fleeing) {
                walkTo(mob.position().add(mob.position().subtract(target.position()).normalize().scale(4)), kind.speed);
                return;
            }
        }
        if (circles() && distance > NOTICES) circle();
        else walkTo(target.position(), kind.speed * (kind == Kind.HARPY && !mob.onGround() ? 0.5 : 1));
        meleeIfClose(level, target);
    }

    /** How fast the target moves, from where it was: the server hears of a player's steps, it doesn't move them. */
    private void watch(ServerPlayer target) {
        Vec3 now = target.position();
        if (targetSeen != null && now.distanceToSqr(targetSeen) < 4) {
            targetSpeed = targetSpeed.scale(0.5).add(now.subtract(targetSeen).scale(0.5));
        } else {
            targetSpeed = Vec3.ZERO;
        }
        targetSeen = now;
    }

    private boolean circles() {
        return kind == Kind.MINOS_HUNTER || kind == Kind.STRANDED_NYMPH || kind == Kind.GAIA_CONSTRUCT;
    }

    private void circle() {
        double angle = age * 0.05;
        walkTo(home.add(Math.cos(angle) * CIRCLE_RADIUS, 0, Math.sin(angle) * CIRCLE_RADIUS), kind.speed * 0.6);
    }

    /** Ticks between its melee hits: 0.4s to 0.7s [RitualPractice; the wiki gives none]. */
    private int attackTicks() {
        return switch (kind) {
            case MINOS_HUNTER -> 8;
            case MINOS_CHAMPION -> 9;
            case STRANDED_NYMPH -> 11;
            case CRETAN_BULL -> 12;
            case GAIA_CONSTRUCT, SPHINX -> 14;
            default -> 10; // Lynxes, Harpy, Minotaur, Inquisitor, Manticore, King Minos
        };
    }

    /** Whether a melee hit from it reaches the player: from its middle, past half its width. */
    private boolean reaches(ServerPlayer target) {
        LivingEntity walker = sheep != null ? sheep : mob;
        return walker.distanceTo(target) <= REACH + walker.getBbWidth() / 2;
    }

    private void meleeIfClose(ServerLevel level, ServerPlayer target) {
        if (age < nextAttack || !reaches(target)) return;
        nextAttack = age + attackTicks();
        mob.swing(InteractionHand.MAIN_HAND);
        // The Manticore's contact hits are light; its sting is what kills [RitualPractice: 0.4].
        float damage = attackDamage() * (kind == Kind.MANTICORE ? 0.4f : 1);
        if (!Combat.hurt(target, level.damageSources().mobAttack(mob), Hit.melee(damage))) return; // dodged
        trueDamage(level, target);
        if (kind == Kind.KING_MINOS && hitsLeft == 0) addRage(1);
        if (!specials) return;
        if (kind == Kind.MINOTAUR) SimPlayer.of(target).bleed(this, 1);
        if (kind == Kind.SPHINX && infuriated) SimPlayer.of(target).bleed(this, 1);
    }

    /** Walks there: vanilla mobs by their pathfinding, players by being pushed, with a jump at walls. */
    private void walkTo(Vec3 to, double speed) {
        if (sheep != null) {
            if (age % 5 == 0) sheep.getNavigation().moveTo(to.x, to.y, to.z, speed);
            return;
        }
        if (mob instanceof Mob vanilla) {
            if (age % 5 == 0) vanilla.getNavigation().moveTo(to.x, to.y, to.z, speed);
            return;
        }
        Vec3 flat = new Vec3(to.x - mob.getX(), 0, to.z - mob.getZ());
        if (flat.lengthSqr() < CLOSE_ENOUGH * CLOSE_ENOUGH) return;
        Vec3 step = flat.normalize().scale(WALK * speed * (inWater() ? 3 : 1));
        double up = mob.horizontalCollision && mob.onGround() ? 0.42 : mob.getDeltaMovement().y;
        mob.setDeltaMovement(step.x, up, step.z);
    }

    private void stop() {
        LivingEntity walker = sheep != null ? sheep : mob;
        if (walker instanceof Mob vanilla) vanilla.getNavigation().stop();
        walker.setDeltaMovement(0, walker.getDeltaMovement().y, 0);
    }

    private void lookAt(Vec3 at) {
        if (mob instanceof Mob vanilla) {
            vanilla.getLookControl().setLookAt(at.x, at.y + 1.6, at.z);
            return;
        }
        float yaw = (float) (Mth.atan2(at.z - mob.getZ(), at.x - mob.getX()) * Mth.RAD_TO_DEG) - 90;
        mob.setYRot(yaw);
        mob.setYHeadRot(yaw);
        mob.setYBodyRot(yaw);
    }

    /** Its damage stat now. King Minos's rage adds to it as true damage, dealt apart: {@link #trueDamage}. */
    private float attackDamage() {
        // The longer these two live, the harder they hit: 6% and 4% a second, up to 600% more.
        float rage = kind == Kind.MINOS_INQUISITOR ? 0.06f : kind == Kind.MINOS_CHAMPION ? 0.04f : 0;
        return kind.damage(griffin) * Math.min(MAX_RAGE, 1 + rage * age / 20);
    }

    private void hurt(ServerLevel level, ServerPlayer target, double amount) {
        if (!Combat.hurt(target, level.damageSources().mobAttack(mob), Hit.exact(amount))) return;
        if (kind == Kind.KING_MINOS && hitsLeft == 0) addRage(1);
    }

    /**
     * Rage turns into true damage on top of each of King Minos's hits: 1,250 + 1,250 true at 50% for a damage of
     * 2,500 [wiki], so the damage times rage / 50 [guess between those].
     */
    private void trueDamage(ServerLevel level, ServerPlayer target) {
        if (kind != Kind.KING_MINOS || rage == 0) return;
        trueHit = true;
        try {
            Combat.hurt(target, level.damageSources().mobAttack(mob), Hit.exact(kind.damage(griffin) * rage / 50.0));
        } finally {
            trueHit = false;
        }
    }

    /** Up into the air, the one knockback they do on purpose. */
    private static void launch(ServerPlayer target, double up) {
        target.setDeltaMovement(target.getDeltaMovement().x, up, target.getDeltaMovement().z);
        target.hurtMarked = true;
    }

    private void comeBackFromVoid() {
        if (mob.getY() > voidY) {
            voidTicks = 0;
            mob.setNoGravity(false);
            return;
        }
        // It hovers, then comes back [RitualPractice; the wiki says so for the Lynxes].
        mob.setNoGravity(true);
        mob.setDeltaMovement(Vec3.ZERO);
        if (++voidTicks < VOID_TICKS) return;
        Player owner = mob.level().getNearestPlayer(home.x, home.y, home.z, 600, false);
        Vec3 to = owner != null ? owner.position() : home;
        (sheep != null ? sheep : mob).teleportTo(to.x, to.y, to.z);
        voidTicks = 0;
        mob.setNoGravity(false);
    }

    /** In the Nymph's pool, where she is three times as fast [RitualPractice: 0.40 against 0.12]. */
    private boolean inWater() {
        if (pool.isEmpty()) return false;
        BlockPos at = mob.blockPosition();
        for (BlockPos cell : pool) {
            if (cell.getX() == at.getX() && cell.getZ() == at.getZ() && Math.abs(cell.getY() - at.getY()) <= 1) return true;
        }
        return false;
    }

    /**
     * A 5x5 grid of water around where she stands at half health [wiki], as RitualPractice draws it: at her feet,
     * one higher where that is solid. It is only shown, so players near see it and nothing in the world changes.
     */
    private void fillPool(ServerLevel level) {
        poolDue = false;
        BlockPos centre = mob.blockPosition();
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                BlockPos cell = centre.offset(x, 0, z);
                if (!level.getBlockState(cell).isAir()) cell = cell.above();
                if (!level.getBlockState(cell).isAir()) continue;
                pool.add(cell);
            }
        }
        for (BlockPos cell : pool) sendToNear(level, cell, new ClientboundBlockUpdatePacket(cell, Blocks.WATER.defaultBlockState()));
        level.playSound(null, mob.getX(), mob.getY(), mob.getZ(), SoundEvents.GENERIC_SPLASH, SoundSource.HOSTILE, 1, 1);
    }

    private void special(ServerLevel level, ServerPlayer target, double distance) {
        switch (kind) {
            case GAIA_CONSTRUCT -> gaia(level, target, distance);
            case CRETAN_BULL -> bull(level, target);
            case HARPY -> harpy(level, target);
            case STRANDED_NYMPH -> {
                if (!pool.isEmpty() && age % 5 == 0) {
                    BlockPos middle = pool.iterator().next();
                    level.sendParticles(ParticleTypes.SPLASH, mob.getX(), middle.getY() + 0.2, mob.getZ(), 20, 2.5, 0, 2.5, 0);
                }
            }
            case MINOTAUR -> {
                // An axe every 1.5s, none while it runs from the bleed [wiki].
                if (age >= nextShot && !fleeing && distance > 2) {
                    nextShot = age + 30;
                    MobAxe axe = new MobAxe(this, mob);
                    axe.setPos(mob.getX(), mob.getEyeY() - 0.1, mob.getZ());
                    aim(axe, target, MobAxe.SPEED, 0, 0.2f);
                    level.addFreshEntity(axe);
                    mob.swing(InteractionHand.MAIN_HAND);
                    level.playSound(null, mob.getX(), mob.getY(), mob.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 1, 0.7f);
                }
            }
            case MINOS_CHAMPION -> {
                // A bow at range [wiki; from 8 to 22 blocks, RitualPractice], one lightning on an iron cross when it
                // can't get to you [wiki].
                if (distance > 8 && distance < 22 && age >= nextShot) {
                    nextShot = age + 20;
                    shoot(level, target, attackDamage(), 1);
                }
                if (distance > 10) {
                    if (farSince < 0) farSince = age;
                    if (age - farSince > 100 && age >= nextSpecial) {
                        nextSpecial = age + 200;
                        strike(level, target, true, 3 * attackDamage());
                    }
                } else {
                    farSince = -1;
                }
            }
            case MINOS_INQUISITOR -> {
                // Lightning on your block every 10s [RitualPractice], which jumping dodges [wiki].
                if (age >= nextSpecial) {
                    nextSpecial = age + 200;
                    strike(level, target, false, 3 * attackDamage());
                }
            }
            case MANTICORE -> manticore(level, target);
            case KING_MINOS -> king(level, target, distance);
            default -> { }
        }
    }

    /**
     * Lightning on an iron cross under a player, more often as its shield gets harder [wiki]; every 2s at first, for
     * 15,000 on an Empyrean [RitualPractice; the wiki's 5,000 to 15,000 by prefix]. It throws players near into the
     * air, about every 7s [RitualPractice].
     */
    private void gaia(ServerLevel level, ServerPlayer target, double distance) {
        if (age >= nextSpecial) {
            double left = health / maxHealth;
            nextSpecial = age + (left > 0.66 ? 50 : left > 0.33 ? 40 : 30);
            // Anyone within 10 of it [RitualPractice], else the one it follows.
            List<ServerPlayer> near = level.players().stream()
                .filter(p -> !p.isSpectator() && p.position().closerThan(mob.position(), 10)).toList();
            strike(level, near.isEmpty() ? target : near.get(random.nextInt(near.size())), true, 15000);
        }
        if (age >= nextThrow && distance < 4.5) {
            nextThrow = age + GAIA_THROW_TICKS;
            mob.swing(InteractionHand.MAIN_HAND);
            hurt(level, target, attackDamage() * 1.35);
            Vec3 away = target.position().subtract(mob.position()).multiply(1, 0, 1).normalize().scale(0.55);
            target.setDeltaMovement(away.x, 1.15, away.z);
            target.hurtMarked = true;
        }
    }

    /** Charge damage by prefix: 1,000 to 10,000 [wiki 0.26.1, which rarity gets which is a guess]. */
    private int chargeDamage() {
        return switch (griffin) {
            case MYTHIC -> 10000;
            case LEGENDARY -> 6000;
            case EPIC -> 4000;
            case RARE -> 3000;
            case UNCOMMON -> 2000;
            default -> 1000;
        };
    }

    private boolean charging() {
        return chargeTo != null && age < chargeUntil;
    }

    /**
     * Looks at you a second with a roar, then runs at where you are by then and past; after it hits, it stands 5s
     * [wiki; the second and the sound from RitualPractice].
     */
    private void bull(ServerLevel level, ServerPlayer target) {
        if (age < restUntil) return;
        charge(level, target, chargeDamage(), 0.6, 100, SoundEvents.RAVAGER_ROAR);
    }

    /** One charge in a line, for the Bull and King Minos's ram. */
    private void charge(ServerLevel level, ServerPlayer target, double damage, double up, int rest, SoundEvent sound) {
        LivingEntity runner = sheep != null ? sheep : mob;
        if (chargeTo == null) {
            chargeTo = target.position();
            chargeUntil = age + 20 + 30;
            stop();
            level.playSound(null, runner.getX(), runner.getY(), runner.getZ(), sound, SoundSource.HOSTILE, 1, 0.55f);
            level.sendParticles(ParticleTypes.ANGRY_VILLAGER, runner.getX(), runner.getY() + runner.getBbHeight(), runner.getZ(), 3, 0.3, 0.2, 0.3, 0);
            return;
        }
        if (age < chargeUntil - 30) { // the second it waits
            stop();
            return;
        }
        if (age == chargeUntil - 30) {
            // Where you are when it runs, and 3 blocks past, so that a step aside dodges it but standing doesn't.
            Vec3 flat = target.position().subtract(runner.position()).multiply(1, 0, 1);
            chargeTo = runner.position().add(flat.normalize().scale(flat.length() + 3));
        }
        if (age < chargeUntil) {
            Vec3 flat = new Vec3(chargeTo.x - runner.getX(), 0, chargeTo.z - runner.getZ());
            if (flat.lengthSqr() > 0.5) {
                Vec3 step = flat.normalize().scale(0.7);
                runner.setDeltaMovement(step.x, runner.getDeltaMovement().y, step.z);
            } else {
                chargeUntil = age; // got there
            }
            if (runner.getBoundingBox().inflate(0.5).intersects(target.getBoundingBox())) {
                // True Knockback: the one hit that throws you.
                hurt(level, target, damage);
                Vec3 away = target.position().subtract(runner.position()).multiply(1, 0, 1).normalize().scale(1.5);
                target.setDeltaMovement(away.x, up, away.z);
                target.hurtMarked = true;
                chargeUntil = age;
                restUntil = age + rest;
                chargeTo = null;
            }
            return;
        }
        chargeTo = null;
        restUntil = age + 20;
    }

    /**
     * Jumps high and falls slowly, shooting while up; no more jumps below half health [wiki]. About 10 blocks up, a
     * moment on the ground between jumps, arrows every 0.7s for 0.85 of its damage [RitualPractice].
     */
    private void harpy(ServerLevel level, ServerPlayer target) {
        boolean high = health > maxHealth / 2;
        if (mob.onGround() && airborne) nextSpecial = Math.max(nextSpecial, age + 18);
        airborne = !mob.onGround();
        if (high && mob.onGround() && age >= nextSpecial) {
            nextSpecial = age + 40;
            mob.setDeltaMovement(mob.getDeltaMovement().x, 1.3, mob.getDeltaMovement().z);
            mob.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 120, 0, false, false));
            level.playSound(null, mob.getX(), mob.getY(), mob.getZ(), SoundEvents.BAT_TAKEOFF, SoundSource.HOSTILE, 1, 1);
            level.sendParticles(ParticleTypes.CLOUD, mob.getX(), mob.getY(), mob.getZ(), 10, 0.3, 0.1, 0.3, 0.02);
        }
        if (!mob.onGround() && age >= nextShot) {
            nextShot = age + 14;
            shoot(level, target, attackDamage() * 0.85f, 1);
        }
    }

    /**
     * Fatal Sting: its head glows green for a few seconds, then a barrage of arrows. One that hits stops healing and
     * starts a timer: kill it in time or die [wiki]. Not before 30s, then every 10s: 7 arrows a tick apart, the one
     * that stings 0.45 of its damage, the rest 0.15 [RitualPractice; 10s and the timer a guess].
     */
    private void manticore(ServerLevel level, ServerPlayer target) {
        if (stingAt < 0 && age >= Math.max(nextSpecial, 600)) {
            stingAt = age + 60;
            nextSpecial = age + 200;
            stung.clear();
        }
        if (stingAt < 0) return;
        if (age < stingAt) {
            level.sendParticles(new DustParticleOptions(0x33FF33, 1.5f), mob.getX(), mob.getEyeY() + 0.3, mob.getZ(), 4, 0.3, 0.2, 0.3, 0);
            return;
        }
        shoot(level, target, attackDamage() * (stung.contains(target.getUUID()) ? 0.15f : 0.45f), 4);
        if (age - stingAt >= 6) stingAt = -1;
    }

    /**
     * On his sheep he rams you up and casts his rod; once the shield is gone rage rises 1% with every hit either way,
     * he calls lightning on your block, uses a bow from afar, and from 30% rage burns all around him [wiki]. How often
     * is a guess.
     */
    private void king(ServerLevel level, ServerPlayer target, double distance) {
        reelIn(level);
        if (fireAt >= 0) {
            if (age < fireAt) {
                level.sendParticles(ParticleTypes.FLAME, mob.getX(), mob.getY() + 0.2, mob.getZ(), 20, 2.5, 0.1, 2.5, 0);
            } else {
                fireAt = -1;
                level.sendParticles(ParticleTypes.LAVA, mob.getX(), mob.getY() + 0.2, mob.getZ(), 40, 2.5, 0.1, 2.5, 0);
                for (ServerPlayer near : level.players()) {
                    if (near.position().closerThan(mob.position(), 5)) hurt(level, near, 2 * attackDamage());
                }
            }
        }
        if (chargeTo != null) {
            charge(level, target, attackDamage(), 1.4, 20, SoundEvents.SHEEP_AMBIENT);
            return;
        }
        if (hitsLeft == 0 && distance > 8 && age >= nextShot) {
            nextShot = age + 30;
            shoot(level, target, attackDamage(), 1);
        }
        if (age < nextSpecial) return;
        nextSpecial = age + 100;
        int choices = hitsLeft > 0 ? 2 : rage >= 30 ? 4 : 3;
        switch (random.nextInt(choices)) {
            case 0 -> charge(level, target, attackDamage(), 1.4, 20, SoundEvents.SHEEP_AMBIENT);
            case 1 -> castRod(level, target);
            case 2 -> strike(level, target, false, 3 * attackDamage());
            default -> fireAt = age + 25; // the flames show first
        }
    }

    /** The rod's line falls where you stand; still there half a second later, you are caught [wiki: "if it hits"]. */
    private void castRod(ServerLevel level, ServerPlayer target) {
        if (!target.position().closerThan(mob.position(), 18)) return;
        rodAt = target.position();
        rodTarget = target;
        rodCatches = age + 10;
        mob.swing(InteractionHand.MAIN_HAND);
        level.playSound(null, mob.getX(), mob.getY(), mob.getZ(), SoundEvents.FISHING_BOBBER_THROW, SoundSource.HOSTILE, 1, 0.5f);
    }

    private void reelIn(ServerLevel level) {
        if (rodAt == null) return;
        for (double t = 0; t <= 1; t += 0.1) {
            Vec3 at = mob.getEyePosition().lerp(rodAt.add(0, 0.2, 0), t);
            level.sendParticles(ParticleTypes.FISHING, at.x, at.y, at.z, 1, 0, 0, 0, 0);
        }
        if (age < rodCatches) return;
        if (!rodTarget.isRemoved() && rodTarget.position().closerThan(rodAt, 1.2)) {
            SimPlayer sim = SimPlayer.of(rodTarget);
            if (sim != null) sim.trap(30);
            level.playSound(null, rodTarget.getX(), rodTarget.getY(), rodTarget.getZ(), SoundEvents.FISHING_BOBBER_RETRIEVE, SoundSource.HOSTILE, 1, 1);
        }
        rodAt = null;
        rodTarget = null;
    }

    private int rage() {
        return kind == Kind.KING_MINOS ? rage : 0;
    }

    private void addRage(int points) {
        rage = Math.min(100, rage + points);
    }

    /** The rage part of King Minos's hit goes through Defense [wiki]. */
    boolean trueDamage() {
        return trueHit;
    }

    private void shoot(ServerLevel level, ServerPlayer target, float damage, float spread) {
        Arrow arrow = new Arrow(level, mob, new ItemStack(Items.ARROW), null);
        arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
        arrow.setPos(mob.getX(), mob.getEyeY() - 0.1, mob.getZ());
        aim(arrow, target, 1.6f, ARROW_GRAVITY, spread);
        // The game's damage for it doesn't count; this does.
        Combat.shot(arrow, damage);
        level.addFreshEntity(arrow);
        mob.swing(InteractionHand.MAIN_HAND);
    }

    /**
     * At where the target will be when it gets there, by how fast it walks, and above it by as much as the shot
     * falls on the way.
     */
    private void aim(Projectile shot, ServerPlayer target, float power, double gravity, float spread) {
        Vec3 from = shot.position();
        Vec3 at = target.position().add(0, target.getBbHeight() * 0.5, 0);
        double ticks = from.distanceTo(at) / power;
        at = at.add(targetSpeed.x * ticks, 0, targetSpeed.z * ticks);
        ticks = from.distanceTo(at) / power;
        double drop = 0.5 * gravity * ticks * ticks;
        shot.shoot(at.x - from.x, at.y - from.y + drop, at.z - from.z, power, spread);
    }

    /** An arrow of this mob hit a player. */
    void arrowHit(ServerPlayer player) {
        if (kind == Kind.MANTICORE && specials) {
            stung.add(player.getUUID());
            SimPlayer.of(player).sting(this);
        }
        if (kind == Kind.HARPY && specials) SimPlayer.of(player).harpyHit(this);
    }

    /** The Minotaur's axe hit: 3 stacks of bleed [wiki]. */
    void axeHit(ServerPlayer player) {
        SimPlayer sim = SimPlayer.of(player);
        if (sim == null || isDead()) return;
        hurt((ServerLevel) mob.level(), player, attackDamage());
        sim.bleed(this, 3);
    }

    private static int bleed(ServerPlayer target) {
        SimPlayer sim = SimPlayer.of(target);
        return sim == null ? 0 : sim.bleedStacks();
    }

    /** What 75 a stack every 2s does here [wiki]; the Sphinx's is "stronger", twice that [guess]. */
    double bleedDamage(int stacks) {
        return (kind == Kind.SPHINX ? 150 : 75) * stacks;
    }

    /** Shows iron where the lightning will fall, a second ahead, with the clang of an anvil [RitualPractice]. */
    private void strike(ServerLevel level, ServerPlayer target, boolean cross, double amount) {
        BlockPos ground = groundUnder(level, target);
        if (ground == null) return;
        Set<BlockPos> blocks = cross ? Set.of(ground, ground.north(), ground.south(), ground.east(), ground.west()) : Set.of(ground);
        for (BlockPos pos : blocks) sendToNear(level, pos, new ClientboundBlockUpdatePacket(pos, Blocks.IRON_BLOCK.defaultBlockState()));
        level.playSound(null, ground, SoundEvents.ANVIL_PLACE, SoundSource.HOSTILE, 0.45f, 0.5f);
        strikes.add(new Strike(blocks, age + STRIKE_TICKS, target, amount));
    }

    private static BlockPos groundUnder(ServerLevel level, ServerPlayer target) {
        BlockPos pos = target.blockPosition().below();
        for (int i = 0; i < 6; i++, pos = pos.below()) {
            if (!level.getBlockState(pos).isAir()) return pos;
        }
        return null;
    }

    private void runStrikes() {
        ServerLevel level = (ServerLevel) mob.level();
        for (Iterator<Strike> it = strikes.iterator(); it.hasNext();) {
            Strike strike = it.next();
            if (age < strike.at) continue;
            it.remove();
            BlockPos centre = strike.blocks.iterator().next();
            LightningBolt bolt = EntityTypes.LIGHTNING_BOLT.create(level, EntitySpawnReason.TRIGGERED);
            if (bolt != null) {
                bolt.setVisualOnly(true);
                bolt.snapTo(Vec3.atBottomCenterOf(strike.target.onGround() && standsOn(strike) ? strike.target.blockPosition() : centre.above()));
                level.addFreshEntity(bolt);
            }
            if (!strike.target.isRemoved() && strike.target.onGround() && standsOn(strike)) hurt(level, strike.target, strike.damage);
            restore(level, strike.blocks);
        }
    }

    private static boolean standsOn(Strike strike) {
        BlockPos under = strike.target.getBlockPosBelowThatAffectsMyMovement();
        return strike.blocks.contains(under) || strike.blocks.contains(strike.target.blockPosition().below());
    }

    /** Takes back the iron and the water it showed. */
    private void clearStrikes() {
        ServerLevel level = (ServerLevel) mob.level();
        for (Strike strike : strikes) restore(level, strike.blocks);
        strikes.clear();
        restore(level, pool);
        pool.clear();
        poolDue = false;
        rodAt = null;
        rodTarget = null;
    }

    private static void restore(ServerLevel level, Set<BlockPos> blocks) {
        for (BlockPos pos : blocks) sendToNear(level, pos, new ClientboundBlockUpdatePacket(level, pos));
    }

    private static void sendToNear(ServerLevel level, BlockPos pos, ClientboundBlockUpdatePacket packet) {
        for (ServerPlayer player : level.players()) {
            if (player.blockPosition().closerThan(pos, 96)) player.connection.send(packet);
        }
    }

    private void showPlate() {
        plate.setPos(mob.getX(), mob.getY() + mob.getBbHeight() + 0.3, mob.getZ());
        plate.setCustomNameVisible(!locked);
        plate.setCustomName(locked ? null : Component.literal(plateText()));
    }

    String plateText() {
        String name = "§2 " + (starred ? "§5✯ " : "") + "§c" + title;
        if (hitsLeft > 0) return name + " §5§l" + hitsLeft + " Hits";
        return name + " §a" + shorten(isDead() ? 0 : health) + "§f/§a" + shorten(maxHealth) + "§c❤";
    }

    /** Only a dead mob may read "0/", so anything alive shows at least 1K. */
    private static String shorten(double health) {
        if (health <= 0) return "0";
        boolean millions = health >= 1e6;
        String number = String.format(Locale.ROOT, "%.1f", Math.max(1, health / (millions ? 1e6 : 1e3)));
        return number.replace(".0", "") + (millions ? "M" : "K");
    }

    /** Whether this damage counts. Only players hurt these mobs, not falls, fire or each other. */
    boolean allowDamage(DamageSource source) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return true;
        if (locked || !(source.getEntity() instanceof ServerPlayer)) return false;
        if (hitsLeft > 0) {
            if (--hitsLeft == 0) dismount();
            showPlate();
            return false;
        }
        if (pending != null && pending.kind() == Hit.Kind.MELEE && age < meleeReadyAt) return false;
        if (kind == Kind.GAIA_CONSTRUCT) return breaksGaiasShield(source);
        return canBeHurt();
    }

    /** Only every 6th hit hurts it, every 7th below two thirds of its health, every 8th below one. Arrows never do. */
    private boolean breaksGaiasShield(DamageSource source) {
        if (source.getDirectEntity() != source.getEntity()) return false;
        double left = health / maxHealth;
        int needed = left > 0.66f ? 6 : left > 0.33f ? 7 : 8;
        if (++blockedHits < needed) return false;
        blockedHits = 0;
        mob.invulnerableTime = 0;
        return true;
    }

    private boolean canBeHurt() {
        return twin == null || twin.isDead() || turn;
    }

    /** What a player's hits are still worth after the Inquisitor took some of their stats. */
    float shredFactor(ServerPlayer player) {
        return 1 - 0.1f * Math.min(4, shred.getOrDefault(player.getUUID(), 0));
    }

    /**
     * A hit the game is about to decide on: remembered, and turned into the vanilla damage that puts the bar where the
     * SkyBlock health will be.
     */
    float prepare(ServerPlayer by, Hit hit) {
        pending = hit;
        pendingBy = by;
        pendingAmount = Math.floor(hit.amount() * shredFactor(by));
        if (pendingAmount >= health) return mob.getHealth() + 1;
        return Math.max(1e-4f, mob.getHealth() - bar(health - pendingAmount));
    }

    private float bar(double left) {
        return left <= 0 ? 0 : Math.max(0.01f, (float) (BAR * left / maxHealth));
    }

    /** After a hit it lived through. */
    void damaged(DamageSource source) {
        book(source);
        if (health > 0) mob.setHealth(bar(health));
        passTurn();
        showPlate();
    }

    /** Whether it dies from this. Only when its SkyBlock health is gone, which the bar alone can't tell. */
    boolean allowDeath(DamageSource source) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            health = 0;
            clearStrikes();
            return true;
        }
        book(source);
        passTurn();
        if (health > 0) {
            mob.setHealth(bar(health));
            showPlate();
            return false;
        }
        clearStrikes();
        return true;
    }

    /** Takes the hit the game let land off the SkyBlock health, once. */
    private void book(DamageSource source) {
        Hit hit = pending;
        ServerPlayer by = pendingBy;
        double amount = pendingAmount;
        pending = null;
        pendingBy = null;
        if (hit == null || by == null || source.getEntity() != by) return;
        // The Stranded Nymph stops at half health, once.
        if (kind == Kind.STRANDED_NYMPH && !halved && health - amount < maxHealth / 2) {
            halved = true;
            poolDue = true;
            amount = health - maxHealth / 2;
        }
        amount = Math.min(amount, health);
        health -= amount;
        if (hit.kind() == Hit.Kind.MELEE) {
            meleeReadyAt = age + hit.cooldown();
            SimPlayer sim = SimPlayer.of(by);
            if (sim != null) sim.meleeLanded();
        }
        if (amount <= 0) return;
        damage.merge(by.getUUID(), amount, Double::sum);
        if (kind == Kind.MINOS_INQUISITOR) shred.merge(by.getUUID(), 1, Integer::sum);
        if (kind == Kind.KING_MINOS) addRage(1);
        splash(amount, hit.crit());
        if (hit.ferocious() && health > 0) {
            int extra = Damage.ferocityStrikes(hit.ferocity(), random);
            for (int i = 1; i <= extra; i++) extraStrikes.add(new FerocityStrike(age + i * FEROCITY_TICKS, by, Hit.exact(hit.amount())));
        }
    }

    /** Ferocity's extra strikes, through the game like any hit. */
    private void strikeAgain() {
        for (Iterator<FerocityStrike> it = extraStrikes.iterator(); it.hasNext();) {
            FerocityStrike strike = it.next();
            if (age < strike.at) continue;
            it.remove();
            if (isDead() || strike.by.isRemoved()) continue;
            Combat.hurt(mob, mob.level().damageSources().playerAttack(strike.by), strike.hit);
        }
    }

    private void passTurn() {
        if (twin == null) return;
        turn = false;
        twin.turn = true;
    }

    /** The number that pops up, which is how a client counts damage for loot share [client, as Hypixel draws it]. */
    private void splash(double amount, boolean crit) {
        ServerLevel level = (ServerLevel) mob.level();
        ArmorStand number = stand(level, mob.position().add(random.nextDouble() - 0.5, 0.5 + random.nextDouble(), random.nextDouble() - 0.5));
        if (number == null) return;
        number.setCustomName(Component.literal(splashText(amount, crit)));
        number.setCustomNameVisible(true);
        level.addFreshEntity(number);
        splashes.put(number, SPLASH_TICKS);
    }

    /** {@code §712,345}, or on a crit {@code ✧12,345✧} with its characters coloured in turn. */
    static String splashText(double amount, boolean crit) {
        String number = String.format(Locale.US, "%,d", Math.round(amount));
        if (!crit) return "§7" + number;
        String inner = number + "✧";
        StringBuilder text = new StringBuilder("§f✧");
        for (int i = 0; i < inner.length(); i++) text.append(CRIT_COLOURS[i % CRIT_COLOURS.length]).append(inner.charAt(i));
        return text.toString();
    }

    /** The part of its health each player took off. */
    Map<UUID, Double> damageShares() {
        Map<UUID, Double> shares = new HashMap<>(damage);
        shares.replaceAll((player, taken) -> taken / maxHealth);
        return shares;
    }

    void star() {
        starred = true;
    }

    void lock(boolean lock) {
        locked = lock;
        mob.setInvisible(lock);
        if (mob instanceof Mob vanilla) vanilla.setNoAi(lock);
        showPlate();
    }

    public void freeze() {
        frozen = true;
        if (mob instanceof Mob vanilla) vanilla.setNoAi(true);
    }

    /** After a wrong answer the Sphinx has half as much health again. */
    void infuriate() {
        maxHealth *= INFURIATED;
        infuriated = true;
        health = maxHealth;
        mob.setHealth(BAR);
        showPlate();
    }

    boolean isLocked() {
        return locked;
    }

    /** Wraps it up where it died. It isn't defeated until what hatches from this is. */
    void cocoon() {
        ServerLevel level = (ServerLevel) mob.level();
        cocoon = stand(level, mob.position().subtract(0, 1, 0));
        if (cocoon == null) return;
        cocoon.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.COBWEB));
        level.addFreshEntity(cocoon);
    }

    /** What comes back out: the same mob again. Null when there is no cocoon any more. */
    SimMob hatch() {
        if (cocoon == null) return null;
        Vec3 at = cocoon.position().add(0, 1, 0);
        cocoon.discard();
        cocoon = null;
        return make((ServerLevel) mob.level(), at, kind, griffin);
    }

    boolean isDead() {
        return mob.isRemoved() || mob.isDeadOrDying();
    }

    /** Dead for good, so its burrow can be dug. */
    boolean isDefeated() {
        return isDead() && cocoon == null;
    }

    /** True once, the first time it is asked after the death. */
    boolean justDied() {
        if (deathSeen || !isDead()) return false;
        deathSeen = true;
        return true;
    }

    boolean isGone() {
        return mob.isRemoved() && cocoon == null && splashes.isEmpty();
    }

    void discard() {
        clearStrikes();
        mob.discard();
        plate.discard();
        dismount();
        if (cocoon != null) cocoon.discard();
        cocoon = null;
        splashes.keySet().forEach(Entity::discard);
        splashes.clear();
        ALL.remove(mob.getUUID());
    }

    public LivingEntity entity() {
        return mob;
    }

    Kind kind() {
        return kind;
    }

    /** Whether this player hit it before, for First Strike. */
    boolean hitBy(ServerPlayer player) {
        return damage.containsKey(player.getUUID());
    }

    /** SkyBlock health left. */
    public double health() {
        return health;
    }

    public double maxHealth() {
        return maxHealth;
    }

    /** With its prefix, like {@code Empyrean Harpy}. */
    public String title() {
        return title;
    }
}
