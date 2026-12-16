package dev.dianasim;

import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/**
 * The fights without a client or the Hub: {@code gradlew runGameTest}. Chat lines are checked against
 * the patterns ArnoldFill and SBO match them with.
 */
public class FightTest {
    private static final Pattern COCOON = Pattern.compile("^§a§lCAUGHT!.*?You cocooned a (?<name>.+?)!.*$");
    private static final Pattern RARE_DROP = Pattern.compile("^§6§lRARE DROP! (.*?)$");
    private static final Pattern MAGIC_FIND = Pattern.compile("§b\\(\\+§b(\\d+)");
    private static final Pattern LOOT_SHARE = Pattern.compile("^§e§lLOOT SHARE §fYou received loot for assisting (.*?)$");
    private static final Pattern ANSWER = Pattern.compile("^§7 {3}([ABC])\\) §f(.*?)$");
    private static final Pattern COORDS = Pattern.compile(
        "^(?<channel>.*> )?(?<player>.+?)[§&][f7]: (?:[§&]r)?x: (?<x>[^ ,]+),? y: (?<y>[^ ,]+),? z: (?<z>[^ ,]+)(?<trailing>.*)$");
    private static final Pattern HITS = Pattern.compile("(?:§[0-9a-fk-or])*.*?(\\d+)\\s+Hits.*");

    @GameTest
    public void killGivesDrops(GameTestHelper helper) {
        Fighter one = new Fighter(helper);
        one.sim.dropEverything();
        SimMob mob = one.spawn(SimMob.Kind.MINOS_INQUISITOR);
        one.hit(mob, mob.maxHealth() / 3);
        check(helper, mob.plateText().contains("§a53.3M§f/§a80M"), "plate after a hit: " + mob.plateText());
        one.hit(mob, KILL);
        check(helper, mob.plateText().contains(" §a0§f/"), "plate when dead: " + mob.plateText());
        one.sim.tick();
        List<String> drops = one.chat().stream().filter(l -> RARE_DROP.matcher(l).matches()).toList();
        check(helper, drops.size() == 1 && drops.get(0).contains("Enchanted Book") && drops.get(0).contains("Chimera")
            && MAGIC_FIND.matcher(drops.get(0)).find(), "drops: " + drops);
        for (int i = 0; i < 100; i++) one.sim.tick();
        one.chat();
        String sacks = one.hovers.stream().filter(h -> h.contains("+32 Ancient Claw (")).findFirst().orElse(null);
        check(helper, sacks != null && sacks.contains("+2 Enchanted Ancient Claw ("), "sacks: " + one.hovers);
        one.leave();
        helper.succeed();
    }

    @GameTest
    public void cocoonHatchesTheSameMob(GameTestHelper helper) {
        Fighter one = new Fighter(helper);
        one.sim.cocoonNext();
        SimMob mob = one.spawn(SimMob.Kind.HARPY);
        one.hit(mob, KILL);
        one.sim.tick();
        var caught = one.chat().stream().map(COCOON::matcher).filter(Matcher::matches).findFirst().orElse(null);
        check(helper, caught != null && caught.group("name").contains(mob.title()), "no cocoon line");
        check(helper, mob.isDead() && !mob.isDefeated(), "the cocooned mob counts as defeated");
        for (int i = 0; i < 205; i++) one.sim.tick();
        SimMob again = SimMob.all().stream().filter(m -> m != mob && m.title().equals(mob.title()) && !m.isDead()
            && m.entity().position().closerThan(mob.entity().position(), 3)).findFirst().orElse(null);
        check(helper, again != null, "nothing hatched");
        check(helper, mob.isDefeated(), "the old one is still not defeated");
        one.leave();
        again.discard();
        helper.succeed();
    }

    @GameTest
    public void kingMinosHasAShield(GameTestHelper helper) {
        Fighter one = new Fighter(helper);
        SimMob king = one.spawn(SimMob.Kind.KING_MINOS);
        check(helper, HITS.matcher(king.plateText()).matches() && king.plateText().contains("75 Hits"), "plate: " + king.plateText());
        var sheep = king.entity().getVehicle();
        check(helper, sheep != null && SimMob.of(sheep) == king, "he rides nothing that can be hit");
        for (int i = 0; i < 75; i++) one.hit(king, KILL);
        check(helper, !king.isDead() && king.plateText().contains("§a100M§f/§a100M"), "plate without the shield: " + king.plateText());
        check(helper, king.entity().getVehicle() == null && sheep.isRemoved(), "he is still on his sheep");
        one.hit(king, KILL);
        check(helper, king.isDead(), "he survived everything");
        one.leave();
        helper.succeed();
    }

    @GameTest
    public void gaiaBlocksHits(GameTestHelper helper) {
        Fighter one = new Fighter(helper);
        SimMob gaia = one.spawn(SimMob.Kind.GAIA_CONSTRUCT);
        for (int needed : new int[] {6, 6, 7}) {
            // A third of its health a hit, so that each round needs one more.
            double before = gaia.health();
            for (int i = 1; i < needed; i++) one.hit(gaia, gaia.maxHealth() / 3);
            check(helper, gaia.health() == before, "hurt before hit " + needed);
            one.hit(gaia, gaia.maxHealth() / 3);
            check(helper, gaia.health() < before, "not hurt by hit " + needed);
        }
        one.leave();
        helper.succeed();
    }

    @GameTest
    public void lynxesTakeTurns(GameTestHelper helper) {
        Fighter one = new Fighter(helper);
        SimMob first = one.spawn(SimMob.Kind.SIAMESE_LYNXES);
        SimMob second = SimMob.all().stream().filter(m -> m != first && m.kind() == first.kind()
            && m.entity().position().closerThan(one.at, 2)).findFirst().orElseThrow();
        one.hit(first, 10);
        one.hit(first, 10);
        check(helper, first.health() == first.maxHealth() - 10, "the first was hurt twice in a row");
        one.hit(second, 10);
        one.hit(first, KILL);
        check(helper, first.isDead(), "the first did not get its turn back");
        one.hit(second, 10);
        one.hit(second, KILL);
        check(helper, second.isDead(), "the last one left can't always be hurt");
        one.leave();
        helper.succeed();
    }

    @GameTest
    public void nymphStopsAtHalf(GameTestHelper helper) {
        Fighter one = new Fighter(helper);
        SimMob nymph = one.spawn(SimMob.Kind.STRANDED_NYMPH);
        one.hit(nymph, KILL);
        check(helper, nymph.plateText().contains("§a1.2M§f/§a2.5M") || nymph.plateText().contains("§a1.3M§f/§a2.5M"),
            "plate after a huge hit: " + nymph.plateText());
        one.hit(nymph, KILL);
        check(helper, nymph.isDead(), "she survived the second one");
        one.leave();
        helper.succeed();
    }

    @GameTest
    public void sphinxAsksAndWaits(GameTestHelper helper) {
        for (boolean right : new boolean[] {true, false}) {
            Fighter one = new Fighter(helper);
            one.sim.spawnMob(SimMob.Kind.SPHINX);
            for (int i = 0; i < 12; i++) one.sim.tick();
            List<String> answers = new ArrayList<>();
            for (String line : one.chat()) {
                var answer = ANSWER.matcher(line);
                if (answer.matches()) answers.add(answer.group(2));
            }
            check(helper, answers.size() == 3, "answers: " + answers);
            SimMob sphinx = SimMob.all().stream().filter(m -> m.isLocked() && m.entity().position().closerThan(one.at, 1)).findFirst().orElse(null);
            check(helper, sphinx != null, "it does not wait for the answer");
            one.hit(sphinx, KILL);
            check(helper, !sphinx.isDead(), "it can be hurt while it waits");

            int correct = one.sim.question().correct();
            one.sim.answer(right ? correct : (correct + 1) % 3);
            check(helper, sphinx.plateText().contains(right ? "§a65M§f/§a65M" : "§a97.5M§f/§a97.5M"), "plate: " + sphinx.plateText());
            List<String> lines = one.chat();
            check(helper, lines.stream().anyMatch(l -> l.contains("Right answer!")) == right, "answered: " + lines);
            check(helper, lines.stream().anyMatch(l -> l.contains("§eYou dug out")) == right, "treasure: " + lines);
            check(helper, !sphinx.isLocked(), "it still waits");
            one.leave();
        }
        helper.succeed();
    }

    @GameTest
    public void helpingGivesLootShare(GameTestHelper helper) {
        Fighter owner = new Fighter(helper);
        Fighter helperPlayer = new Fighter(helper);
        Fighter idler = new Fighter(helper);
        SimMob mob = owner.spawn(SimMob.Kind.MINOS_INQUISITOR);
        helperPlayer.hit(mob, mob.maxHealth() * 0.02);
        idler.hit(mob, mob.maxHealth() * 0.005); // under the 1% it takes
        owner.hit(mob, KILL);
        owner.sim.tick();
        check(helper, helperPlayer.chat().stream().anyMatch(l -> LOOT_SHARE.matcher(l).matches()), "no loot share for helping");
        check(helper, owner.chat().stream().noneMatch(l -> LOOT_SHARE.matcher(l).matches()), "loot share for the owner");
        check(helper, idler.chat().stream().noneMatch(l -> LOOT_SHARE.matcher(l).matches()), "loot share for doing too little");
        owner.leave();
        helperPlayer.leave();
        idler.leave();
        helper.succeed();
    }

    @GameTest
    public void partyChatCarriesCoordinates(GameTestHelper helper) {
        Fighter one = new Fighter(helper);
        Fighter two = new Fighter(helper);
        SimPlayer.partyChat("Someone", "x: 1, y: 72, z: -3 | Minos Inquisitor");
        for (Fighter member : List.of(one, two)) {
            var line = member.chat().stream().map(COORDS::matcher).filter(Matcher::matches).findFirst().orElse(null);
            check(helper, line != null && line.group("player").contains("Someone") && line.group("z").equals("-3")
                && line.group("trailing").contains("Minos Inquisitor"), "coordinates not readable");
        }
        one.leave();
        two.leave();
        helper.succeed();
    }

    @GameTest
    public void explosionsSplitTheirDamage(GameTestHelper helper) {
        Fighter one = new Fighter(helper);
        SimMob first = one.spawn(SimMob.Kind.HARPY);
        SimArrow.fixed(one.player, one.sim, true, 1000).explode(first.entity().position());
        check(helper, first.health() == first.maxHealth() - 1000, "alone: " + first.health());
        one.sim.spawnMob(SimMob.Kind.MINOTAUR);
        SimArrow.fixed(one.player, one.sim, true, 1000).explode(first.entity().position());
        check(helper, first.health() == first.maxHealth() - 1500, "with another one: " + first.health());
        SimArrow.fixed(one.player, one.sim, true, 1000).explode(first.entity().position().add(4, 0, 0));
        check(helper, first.health() == first.maxHealth() - 1500, "hurt from 4 blocks away");
        one.leave();
        helper.succeed();
    }

    /** No break between hits: that is what they are good for against a shield. */
    @GameTest
    public void explosionsBreakTheShield(GameTestHelper helper) {
        Fighter one = new Fighter(helper);
        SimMob king = one.spawn(SimMob.Kind.KING_MINOS);
        for (int i = 0; i < 30; i++) SimArrow.fixed(one.player, one.sim, true, 1000).explode(king.entity().position());
        check(helper, king.plateText().contains("45 Hits"), "after 30 arrows: " + king.plateText());
        one.leave();
        helper.succeed();
    }

    @GameTest
    public void gaiaIgnoresArrows(GameTestHelper helper) {
        Fighter one = new Fighter(helper);
        SimMob gaia = one.spawn(SimMob.Kind.GAIA_CONSTRUCT);
        for (int i = 0; i < 20; i++) SimArrow.fixed(one.player, one.sim, true, 1000).explode(gaia.entity().position());
        check(helper, gaia.health() == gaia.maxHealth(), "arrows hurt it");
        one.leave();
        helper.succeed();
    }

    /** One real shot that has to fly there, for both kinds of arrows, then the beam. */
    @GameTest(maxTicks = 60)
    public void terminatorShootsAndBeams(GameTestHelper helper) {
        Fighter one = new Fighter(helper);
        one.player.getInventory().setItem(0, SimItem.TERMINATOR.stack());
        one.player.getInventory().setSelectedSlot(0);
        one.sim.useArrows(false);
        SimMob mob = one.spawn(SimMob.Kind.MINOS_CHAMPION);
        mob.entity().setNoGravity(true);
        one.player.snapTo(one.at.x, one.at.y, one.at.z - 2, 0, 10);
        one.sim.leftClick();
        one.sim.leftClick(); // too soon: no second shot
        Stats stats = one.sim.stats();
        double most = 3 * Damage.arrow(stats, one.sim.loadout(), mob.kind(), true).amount();
        helper.runAfterDelay(10, () -> {
            double left = mob.health();
            check(helper, left < mob.maxHealth() && left >= mob.maxHealth() - most, "after one shot: " + left);
            for (int i = 0; i < 3; i++) one.sim.arrowLanded();
            for (int i = 0; i < 5; i++) one.sim.tick();
            double before = mob.health();
            one.player.snapTo(one.at.x, one.at.y, one.at.z - 2, 0, 10);
            one.sim.leftClick();
            double beam = Damage.salvation(one.sim.stats(), one.sim.loadout(), mob.kind()).amount();
            check(helper, before - mob.health() == beam, "the beam did " + (before - mob.health()) + ", not " + beam);
            one.leave();
            helper.succeed();
        });
    }

    /** Every command the clients send for party chat has to reach the party. */
    @GameTest
    public void partyCommandsWork(GameTestHelper helper) {
        Fighter one = new Fighter(helper);
        Fighter two = new Fighter(helper);
        for (String command : List.of("pc hi", "pchat hi", "p chat hi", "party chat hi")) {
            helper.getLevel().getServer().getCommands().performPrefixedCommand(one.player.createCommandSourceStack(), command);
            List<String> lines = two.chat();
            check(helper, lines.stream().anyMatch(l -> l.startsWith("§9Party §8> ") && l.endsWith("§f: hi")), command + " said: " + lines);
        }
        one.leave();
        two.leave();
        helper.succeed();
    }

    private static final Pattern CHARM = Pattern.compile(
        "^§b§lCHARM! §7You charmed the §c§2(.*?) §7and received §a(\\d+) §[0-9a-f](.*?) Shards?§7!$");
    private static final Pattern SHARE_SHARDS = Pattern.compile(
        "^§e§lLOOT SHARE §fYou received §b(\\d+) §[0-9a-f](.*?) §fShards for assisting §b(.*?)§f!$");
    private static final Pattern SUMMONED = Pattern.compile("^(?:§.)*You summoned your (.+?)(?:§.)*!$");
    private static final Pattern DYE = Pattern.compile("^§d§lWOW! (.*?) §6found a §2Mythological Dye.*$");

    /** The shard lines both clients read: a charm on your own kill, a count on loot share. */
    @GameTest
    public void shardsAreCharmedAndShared(GameTestHelper helper) {
        Fighter owner = new Fighter(helper);
        Fighter helperPlayer = new Fighter(helper);
        owner.sim.loadout().charmChance = 100;
        SimMob harpy = owner.spawn(SimMob.Kind.HARPY);
        owner.hit(harpy, KILL);
        owner.sim.tick();
        var charm = owner.chat().stream().map(CHARM::matcher).filter(Matcher::matches).findFirst().orElse(null);
        check(helper, charm != null && charm.group(1).equals(harpy.title()) && charm.group(3).equals("Harpy"), "no charm line");

        SimMob sphinx = owner.spawn(SimMob.Kind.SPHINX);
        sphinx.lock(false);
        helperPlayer.hit(sphinx, sphinx.maxHealth() * 0.05);
        owner.hit(sphinx, KILL);
        owner.sim.tick();
        var shared = helperPlayer.chat().stream().map(SHARE_SHARDS::matcher).filter(Matcher::matches).findFirst().orElse(null);
        check(helper, shared != null && shared.group(2).equals("Sphinx"), "no shard for helping");
        owner.leave();
        helperPlayer.leave();
        helper.succeed();
    }

    /** The Griffin names the mobs, decides what comes out, and is announced the way SBO reads pets. */
    @GameTest
    public void griffinRarityMatters(GameTestHelper helper) {
        Fighter one = new Fighter(helper);
        one.sim.setGriffin(Griffin.LEGENDARY);
        var summoned = one.chat().stream().map(SUMMONED::matcher).filter(Matcher::matches).findFirst().orElse(null);
        check(helper, summoned != null && summoned.group(1).contains("§6Griffin"), "no summon line for SBO");
        SimMob sphinx = one.spawn(SimMob.Kind.SPHINX);
        check(helper, sphinx.title().equals("Exalted Sphinx") && sphinx.plateText().contains("§a40M§f/§a40M"), "plate: " + sphinx.plateText());
        sphinx.discard();
        Random random = new Random();
        for (int i = 0; i < 2_000; i++) {
            SimMob.Kind kind = SimMob.Kind.roll(random, Griffin.LEGENDARY, 100);
            check(helper, kind != SimMob.Kind.MANTICORE && kind != SimMob.Kind.KING_MINOS, "a Legendary Griffin dug out " + kind);
        }
        one.leave();
        helper.succeed();
    }

    /** Chains as long as the spade makes them, with the cooldown of its tier. */
    @GameTest
    public void spadeTierSetsTheChain(GameTestHelper helper) {
        Fighter one = new Fighter(helper);
        one.player.getInventory().setItem(1, SimItem.spade(Spade.DEIFIC, true));
        one.sim.setSpade(Spade.ANCESTRAL);
        one.sim.setErudite(false);
        check(helper, one.sim.loadout().chainLength() == 4, "Ancestral without Erudite: " + one.sim.loadout().chainLength());
        one.sim.setErudite(true);
        one.sim.setSpade(Spade.ARCHAIC);
        check(helper, one.sim.loadout().chainLength() == 8, "Archaic with Erudite: " + one.sim.loadout().chainLength());
        check(helper, one.player.getInventory().getItem(1).get(DataComponents.CUSTOM_DATA)
            .copyTag().getStringOr("id", "").equals("ARCHAIC_SPADE"), "the spade in the hotbar didn't change");
        one.leave();
        helper.succeed();
    }

    /** Mythological Ruler adds to the other additive bonuses, Mythological Resistance takes less, mobs push nobody. */
    @GameTest(maxTicks = 100)
    public void attributesChangeFights(GameTestHelper helper) {
        Fighter one = new Fighter(helper);
        one.sim.godPotion(false); // its absorption would take the hit
        one.hold(SimItem.SWORD);
        Stats stats = one.sim.stats();
        Loadout loadout = one.sim.loadout();
        double plain = Damage.weapon(stats, loadout.rulerBonus(SimMob.Kind.MINOS_HUNTER) + Damage.SHARPNESS, loadout.damageMultiplier, false);
        one.sim.setShard(Shard.MINOS_HUNTER, 10);
        double ruled = Damage.weapon(stats, loadout.rulerBonus(SimMob.Kind.MINOS_HUNTER) + Damage.SHARPNESS, loadout.damageMultiplier, false);
        // Sharpness VII +50 and the Ruler +30 add up: 1.8 over 1.5.
        check(helper, Math.abs(ruled / plain - 1.2) < 1e-4, "Ruler 10: " + plain + " -> " + ruled);

        double without = one.sim.stats().get(Stat.DEFENSE);
        one.sim.setShard(Shard.CRETAN_BULL, 10);
        SimMob mob = one.spawn(SimMob.Kind.MINOS_HUNTER);
        mob.freeze();
        one.player.setGameMode(GameType.SURVIVAL);
        // A new player can't be hurt for its first 3 seconds.
        helper.runAfterDelay(70, () -> {
            one.sim.heal();
            double before = one.sim.health();
            one.player.setDeltaMovement(Vec3.ZERO);
            Combat.hurt(one.player, one.player.level().damageSources().mobAttack(mob.entity()), Hit.exact(14_000));
            double defense = one.sim.stats().get(Stat.DEFENSE);
            // The Crown of Avarice makes mobs hit 1.5x.
            double expected = 14_000 * 1.5 * 100 / (100 + defense);
            check(helper, defense == without + 40, "Defense with Cretan Bull 10: " + defense + " from " + without);
            check(helper, Math.abs(before - one.sim.health() - expected) < 0.01, "14,000 took " + (before - one.sim.health()) + ", not " + expected);
            check(helper, one.player.getDeltaMovement().horizontalDistanceSqr() < 1e-6, "pushed: " + one.player.getDeltaMovement());
            one.leave();
            helper.succeed();
        });
    }

    /** The wiki's formula, worked by hand: (5 + 310) × (1 + 150/100) × (1 + 300/100) × (1 + 65/100) = 5,197.5. */
    @GameTest
    public void damageFormula(GameTestHelper helper) {
        Loadout loadout = new Loadout();
        loadout.profile.clear();
        loadout.gear.clear();
        loadout.godPotion = false;
        loadout.profile.put(Stat.STRENGTH, 100.0);
        loadout.summon(null);
        loadout.damageMultiplier = 1;
        Stats stats = Stats.of(loadout, SimItem.TERMINATOR, 1, 0);
        check(helper, Damage.arrow(stats, loadout, SimMob.Kind.MINOS_HUNTER, true).amount() == 5197, "crit arrow: "
            + Damage.arrow(stats, loadout, SimMob.Kind.MINOS_HUNTER, true).amount());
        check(helper, Damage.arrow(stats, loadout, SimMob.Kind.MINOS_HUNTER, false).amount() == 1299, "arrow: "
            + Damage.arrow(stats, loadout, SimMob.Kind.MINOS_HUNTER, false).amount());
        check(helper, Damage.taken(1000, 100) == 500 && Damage.regen(100, 100) == 2.5, "Defense or regen");
        check(helper, Damage.meleeTicks(0) == 10 && Damage.meleeTicks(82) == 5 && Damage.shortbowTicks(95) == 4, "attack speed");
        helper.succeed();
    }

    /** Hypixel's damage numbers: grey, or ✧-wrapped and coloured by character on a crit [client]. */
    @GameTest
    public void damageNumbers(GameTestHelper helper) {
        check(helper, SimMob.splashText(12345, false).equals("§712,345"), "plain: " + SimMob.splashText(12345, false));
        String crit = SimMob.splashText(1234, true);
        check(helper, crit.equals("§f✧§f1§e,§62§c3§c4§f✧"), "crit: " + crit);
        check(helper, crit.replaceAll("§.", "").matches("^[✧✯⚔+♞☄✷ﬗ]*[\\d,.]+[✧✯⚔+♞☄✷ﬗ]*$"), "ArnoldFill can't read " + crit);
        helper.succeed();
    }

    /** A real melee hit: what the stats say, then nothing until the Attack Speed cooldown is over. */
    @GameTest
    public void meleeHasACooldown(GameTestHelper helper) {
        Fighter one = new Fighter(helper);
        one.sim.preset(Preset.EARLY); // no Crimson: Dominus would change the second hit
        one.hold(SimItem.SWORD);
        SimMob mob = one.spawn(SimMob.Kind.MINOTAUR);
        mob.freeze();
        Stats stats = one.sim.stats();
        // 170% Crit Chance: every hit crits. The first has First Strike.
        double first = Damage.meleeAmount(stats, one.sim.loadout(), mob.kind(), true, true);
        double second = Damage.meleeAmount(stats, one.sim.loadout(), mob.kind(), false, true);
        one.melee(mob);
        check(helper, mob.health() == mob.maxHealth() - first, "a melee hit did " + (mob.maxHealth() - mob.health()) + ", not " + first);
        one.melee(mob);
        check(helper, mob.health() == mob.maxHealth() - first, "a second hit landed at once");
        for (int i = 0; i < Damage.meleeTicks(stats.get(Stat.ATTACK_SPEED)); i++) one.sim.tick();
        one.melee(mob);
        check(helper, mob.health() == mob.maxHealth() - first - second, "no hit after the cooldown");
        one.leave();
        helper.succeed();
    }

    /** 200 Ferocity: two more strikes of the same hit, a few ticks apart. */
    @GameTest
    public void ferocityStrikesAgain(GameTestHelper helper) {
        Fighter one = new Fighter(helper);
        one.sim.preset(Preset.EARLY); // no Crimson: Dominus adds Ferocity
        one.sim.godPotion(false); // nor the God Potion's 2
        one.hold(SimItem.SWORD);
        one.sim.setStat(Stat.FEROCITY, 200);
        SimMob mob = one.spawn(SimMob.Kind.MINOTAUR);
        mob.freeze();
        one.melee(mob);
        double hit = mob.maxHealth() - mob.health();
        for (int i = 0; i < 10; i++) one.sim.tick();
        check(helper, Math.abs(mob.maxHealth() - mob.health() - 3 * hit) < 1, "200 Ferocity: " + (mob.maxHealth() - mob.health()) / hit + " hits");
        one.leave();
        helper.succeed();
    }

    /** SkyBlock health in the action bar, as ArnoldFill reads it; dying only when it is gone. */
    @GameTest(maxTicks = 100)
    public void healthIsSkyblocks(GameTestHelper helper) {
        Fighter one = new Fighter(helper);
        one.sim.godPotion(false);
        one.player.setGameMode(GameType.SURVIVAL);
        SimMob mob = one.spawn(SimMob.Kind.MINOS_HUNTER);
        mob.freeze();
        helper.runAfterDelay(70, () -> {
            for (int i = 0; i < 5; i++) one.sim.tick();
            String bar = one.chat().stream().filter(l -> l.contains("❤")).reduce((a, b) -> b).orElse("");
            var health = Pattern.compile("([\\d,]+)/([\\d,]+)❤").matcher(bar);
            check(helper, health.find() && health.group(2).equals("5,000") && bar.contains("✎ Mana"), "action bar: " + bar);
            check(helper, one.player.getMaxHealth() == 40, "hearts: " + one.player.getMaxHealth());
            Combat.hurt(one.player, one.player.level().damageSources().mobAttack(mob.entity()), Hit.exact(30_000));
            check(helper, one.player.isAlive() && one.sim.health() < one.sim.maxHealth() && one.sim.health() > 0, "after 30,000: " + one.sim.health());
            check(helper, Math.abs(one.player.getHealth() / one.player.getMaxHealth() - one.sim.health() / one.sim.maxHealth()) < 0.01,
                "hearts don't follow: " + one.player.getHealth());
            // Dying sends them to the Hub healed. The death line is checked by the client test: this mock connection
            // holds back what is sent in here.
            Combat.hurt(one.player, one.player.level().damageSources().mobAttack(mob.entity()), Hit.exact(1e9));
            check(helper, one.player.isAlive() && one.player.position().closerThan(new Vec3(Warp.HUB.x, Warp.HUB.y, Warp.HUB.z), 1),
                "not sent to the Hub: " + one.player.position());
            check(helper, one.sim.health() == one.sim.maxHealth(), "not healed after dying");
            one.leave();
            helper.succeed();
        });
    }

    /** 160 claws in the sacks become an Enchanted Ancient Claw in one message, as SBO counts it. */
    @GameTest
    public void sacksCompactClaws(GameTestHelper helper) {
        Fighter one = new Fighter(helper);
        for (int i = 0; i < 3; i++) {
            SimMob mob = one.spawn(SimMob.Kind.MANTICORE); // 64 claws each
            one.hit(mob, KILL);
            one.sim.tick();
        }
        for (int i = 0; i < 100; i++) one.sim.tick();
        one.chat();
        check(helper, one.hovers.stream().anyMatch(h -> h.contains("-160 Ancient Claw (")), "nothing compacted: " + one.hovers);
        one.leave();
        helper.succeed();
    }

    /** Without sacks, claws come as items with the ids clients look for in the inventory. */
    @GameTest
    public void withoutSacksClawsAreItems(GameTestHelper helper) {
        Fighter one = new Fighter(helper);
        one.sim.loadout().sacks = false;
        one.player.getInventory().clearContent();
        SimMob mob = one.spawn(SimMob.Kind.MINOS_HUNTER);
        one.hit(mob, KILL);
        one.sim.tick();
        boolean claws = false;
        for (int slot = 0; slot < one.player.getInventory().getContainerSize(); slot++) {
            var data = one.player.getInventory().getItem(slot).get(DataComponents.CUSTOM_DATA);
            if (data != null && data.copyTag().getStringOr("id", "").equals("ANCIENT_CLAW")) claws = true;
        }
        check(helper, claws, "no Ancient Claw in the inventory");
        one.leave();
        helper.succeed();
    }

    /** Clicks in /sim loadout change the loadout, and nothing can be taken out of it. */
    @GameTest
    public void loadoutMenuClicks(GameTestHelper helper) {
        Fighter one = new Fighter(helper);
        one.sim.openLoadout();
        var menu = one.player.containerMenu;
        check(helper, menu instanceof LoadoutMenu, "no menu: " + menu);
        var pickup = ContainerInput.PICKUP;
        var shift = ContainerInput.QUICK_MOVE;
        menu.clicked(LoadoutMenu.GRIFFINS + Griffin.EPIC.ordinal(), 0, pickup, one.player);
        check(helper, one.sim.loadout().griffin == Griffin.EPIC, "griffin: " + one.sim.loadout().griffin);
        menu.clicked(LoadoutMenu.SPADES + Spade.ARCHAIC.ordinal(), 0, pickup, one.player);
        check(helper, one.sim.loadout().spade == Spade.ARCHAIC, "spade: " + one.sim.loadout().spade);
        menu.clicked(LoadoutMenu.WEAPONS + Gear.SWORD_OF_REVELATIONS.ordinal() - Gear.DAEDALUS_BLADE.ordinal(), 0, pickup, one.player);
        check(helper, one.sim.loadout().gear(Gear.Slot.WEAPON) == Gear.SWORD_OF_REVELATIONS, "weapon: " + one.sim.loadout().gear(Gear.Slot.WEAPON));

        menu.clicked(LoadoutMenu.Page.ATTRIBUTES.ordinal(), 0, pickup, one.player);
        menu.clicked(LoadoutMenu.SHARD_SLOTS[0], 0, pickup, one.player); // Sphinx shard
        check(helper, one.sim.loadout().level(Shard.SPHINX) == 1, "left click: " + one.sim.loadout().level(Shard.SPHINX));
        menu.clicked(LoadoutMenu.SHARD_SLOTS[0], 0, shift, one.player);
        check(helper, one.sim.loadout().level(Shard.SPHINX) == 10, "shift click: " + one.sim.loadout().level(Shard.SPHINX));

        menu.clicked(LoadoutMenu.Page.GEAR.ordinal(), 0, pickup, one.player);
        menu.clicked(2 * 9, 0, pickup, one.player); // the helmet column, second choice
        check(helper, one.sim.loadout().gear(Gear.Slot.HELMET) == Gear.HIGH_CLASS_ARCHFIEND_HELMET, "helmet: " + one.sim.loadout().gear(Gear.Slot.HELMET));
        check(helper, id(one.player.getItemBySlot(EquipmentSlot.HEAD)).equals("HIGH_CLASS_ARCHFIEND_HELMET"),
            "not worn: " + one.player.getItemBySlot(EquipmentSlot.HEAD));
        menu.clicked(1 * 9 + 1, 1, pickup, one.player); // right click on Crimson: next tier, from Infernal round to Basic
        check(helper, one.sim.loadout().crimsonTier == Gear.CrimsonTier.BASIC, "tier: " + one.sim.loadout().crimsonTier);

        menu.clicked(LoadoutMenu.Page.PRESETS.ordinal(), 0, pickup, one.player);
        menu.clicked(LoadoutMenu.PRESET_SLOTS[0], 0, pickup, one.player);
        check(helper, one.sim.loadout().gear(Gear.Slot.CHESTPLATE) == Gear.MYTHOS_CHESTPLATE, "early preset: " + one.sim.loadout().gear);
        check(helper, menu.getCarried().isEmpty(), "something came out of the menu");
        one.player.closeContainer();
        one.leave();
        helper.succeed();
    }

    /** The max preset: the guide's gear, worn as Hypixel's items, adding up to the tuned totals. */
    @GameTest
    public void gearIsWorn(GameTestHelper helper) {
        Fighter one = new Fighter(helper);
        one.sim.preset(Preset.MAX);
        one.sim.godPotion(false);
        Stats stats = one.sim.stats();
        check(helper, stats.get(Stat.HEALTH) == 5000 && stats.get(Stat.DEFENSE) == 1000, "Health " + stats.get(Stat.HEALTH)
            + ", Defense " + stats.get(Stat.DEFENSE));
        check(helper, Math.abs(stats.multiplier() - 1.15) < 1e-9, "1B Crown: x" + stats.multiplier());
        var head = one.player.getItemBySlot(EquipmentSlot.HEAD);
        var chest = one.player.getItemBySlot(EquipmentSlot.CHEST);
        check(helper, id(head).equals("CROWN_OF_AVARICE") && id(chest).equals("INFERNAL_CRIMSON_CHESTPLATE"), "worn: " + id(head) + ", " + id(chest));
        var lore = head.get(DataComponents.LORE).lines().stream().map(Component::getString).toList();
        check(helper, lore.stream().anyMatch(l -> l.replaceAll("§.", "").trim().matches("^\\+10\\S* Magic Find.*")), "crown lore: " + lore);
        check(helper, one.player.getArmorValue() == 0, "vanilla armor: " + one.player.getArmorValue());
        var tag = chest.get(DataComponents.CUSTOM_DATA).copyTag();
        check(helper, tag.getStringOr("modifier", "").equals("ancient") && tag.getIntOr("rarity_upgrades", 0) == 1
            && tag.getCompoundOrEmpty("enchantments").getIntOr("growth", 0) == 7, "chest data: " + tag);

        one.sim.preset(Preset.EARLY);
        // 8 Mythos pieces: Unearthed +30% [guess]; no crown.
        check(helper, Math.abs(one.sim.stats().multiplier() - 1.3) < 1e-9, "Unearthed: x" + one.sim.stats().multiplier());
        one.leave();
        helper.succeed();
    }

    /** A levelling Crown of Avarice eats five times the coins; melee hits in Crimson build Dominus. */
    @GameTest
    public void crownAndDominus(GameTestHelper helper) {
        Fighter one = new Fighter(helper);
        one.sim.preset(Preset.MID);
        SimMob mob = one.spawn(SimMob.Kind.MINOS_HUNTER);
        one.hit(mob, KILL);
        one.sim.tick();
        long expected = 10_000_000 + 5 * Math.round(SimMob.Kind.MINOS_HUNTER.coins * 1.2);
        check(helper, one.sim.loadout().crownCoins == expected, "crown: " + one.sim.loadout().crownCoins + ", not " + expected);

        one.sim.preset(Preset.MAX);
        one.hold(SimItem.SWORD);
        SimMob target = one.spawn(SimMob.Kind.CRETAN_BULL);
        target.freeze();
        double before = one.sim.stats().additive();
        one.melee(target);
        check(helper, one.sim.dominus() == 1 && one.sim.stats().additive() == before + 10, "Dominus: " + one.sim.dominus());
        one.leave();
        helper.succeed();
    }

    private static final Pattern JACKPOT = Pattern.compile("^JACKPOT! You just DOUBLED a (.+)!$");
    private static final Pattern WOMP = Pattern.compile("^WOMP WOMP! You just DELETED a (.+)!$");

    /** The High Class Archfiend Helmet: each drop line is followed by JACKPOT (two of it) or WOMP WOMP (none). */
    @GameTest
    public void archfiendDoublesOrDeletes(GameTestHelper helper) {
        Fighter one = new Fighter(helper);
        one.sim.wear(Gear.Slot.HELMET, Gear.HIGH_CLASS_ARCHFIEND_HELMET);
        one.sim.loadout().sacks = true;
        for (Loot.ArchfiendRoll roll : new Loot.ArchfiendRoll[] {Loot.ArchfiendRoll.DOUBLE, Loot.ArchfiendRoll.DELETE}) {
            one.player.getInventory().clearContent();
            one.sim.archfiend(roll);
            one.sim.dropEverything();
            SimMob mob = one.spawn(SimMob.Kind.MINOTAUR);
            one.hit(mob, KILL);
            one.sim.tick();
            List<String> lines = one.chat().stream().map(l -> l.replaceAll("§.", "")).toList();
            int drop = -1;
            for (int i = 0; i < lines.size(); i++) if (lines.get(i).startsWith("RARE DROP! Daedalus Stick")) drop = i;
            Pattern after = roll == Loot.ArchfiendRoll.DOUBLE ? JACKPOT : WOMP;
            check(helper, drop >= 0 && drop + 1 < lines.size() && after.matcher(lines.get(drop + 1)).matches()
                && lines.get(drop + 1).contains("Daedalus Stick"), roll + ": " + lines);
            int sticks = 0;
            for (int slot = 0; slot < one.player.getInventory().getContainerSize(); slot++) {
                if (id(one.player.getInventory().getItem(slot)).equals("DAEDALUS_STICK")) sticks += one.player.getInventory().getItem(slot).getCount();
            }
            check(helper, sticks == (roll == Loot.ArchfiendRoll.DOUBLE ? 2 : 0), roll + ": " + sticks + " sticks");
        }
        var lore = one.player.getItemBySlot(EquipmentSlot.HEAD).get(DataComponents.LORE)
            .lines().stream().map(c -> c.getString().replaceAll("§.", "")).toList();
        check(helper, lore.contains("Doubled: Daedalus Stick") && lore.contains("Deleted: Daedalus Stick"), "tooltip: " + lore);
        one.leave();
        helper.succeed();
    }

    /** Kills raise the Bestiary tier, which gives Magic Find on that mob and makes the Daedalus Blade stronger. */
    @GameTest
    public void bestiaryTiers(GameTestHelper helper) {
        Fighter one = new Fighter(helper);
        Loadout loadout = one.sim.loadout();
        check(helper, loadout.bestiaryTiers() == 10 * 20 + 2 * 15, "maxed: " + loadout.bestiaryTiers());
        one.sim.setBestiary(null, 0);
        double magicFind = loadout.magicFind(SimMob.Kind.MINOS_HUNTER);
        SimMob mob = one.spawn(SimMob.Kind.MINOS_HUNTER);
        one.hit(mob, KILL);
        one.sim.tick();
        List<String> lines = one.chat();
        check(helper, loadout.tier(SimMob.Kind.MINOS_HUNTER) == 1 && lines.stream().anyMatch(l -> l.startsWith("§b§lBESTIARY")
            && l.contains("Minos Hunter") && l.endsWith("➜§3I")), "tier 1: " + lines);
        check(helper, loadout.magicFind(SimMob.Kind.MINOS_HUNTER) == magicFind + 3 + 0.2, "Magic Find: " + loadout.magicFind(SimMob.Kind.MINOS_HUNTER));
        check(helper, Bestiary.tier(SimMob.Kind.SPHINX, 499) == 19 && Bestiary.tier(SimMob.Kind.SPHINX, 500) == 20
            && Bestiary.tier(SimMob.Kind.KING_MINOS, 50) == 15, "kill table");

        one.hold(SimItem.SWORD);
        Stats stats = one.sim.stats();
        double low = Damage.meleeAmount(stats, loadout, SimMob.Kind.MINOS_HUNTER, false, false);
        one.sim.setBestiary(null, 20);
        double high = Damage.meleeAmount(one.sim.stats(), loadout, SimMob.Kind.MINOS_HUNTER, false, false);
        // Fragged: +1.5% a tier, 229 tiers more, added to Sharpness 50 (the attributes are off).
        double expected = (1 + (50 + 1.5 * 230) / 100.0) / (1 + (50 + 1.5) / 100.0);
        check(helper, Math.abs(high / low - expected) < 1e-3, "Daedalus: x" + high / low + ", not x" + expected);
        one.leave();
        helper.succeed();
    }

    // SBO's own patterns for the menus [sbo StatsMenuReader, BestiaryReader].
    private static final Pattern TOTAL = Pattern.compile("Magic Find ([0-9][0-9.,]*)$");
    private static final Pattern TRACKING_TOTAL = Pattern.compile("Tracking ([0-9][0-9.,]*)$");
    private static final Pattern ADDS_UP = Pattern.compile("^Adds up to: \\+([0-9][0-9.,]*)");
    private static final Pattern VALUE = Pattern.compile("^Value: \\+([0-9][0-9.,]*)");
    private static final Pattern BESTIARY_MF = Pattern.compile("^\\+([0-9][0-9.,]*)\\s+\\S\\s+Magic Find$");
    private static final Pattern TIER = Pattern.compile("\\s([IVXLC]+)$");

    /** /stats to Flat Bonuses and /bestiary to Mythological Creatures, clicked through as SBO's guide shows the way. */
    @GameTest
    public void menusReadLikeSbo(GameTestHelper helper) {
        Fighter one = new Fighter(helper);
        one.sim.openMenu(SkyblockMenu.Page.STATS);
        check(helper, page(one) == SkyblockMenu.Page.STATS, "no Stats & Equipment");
        List<String> misc = lore(one, SkyblockMenu.MISC_STATS);
        var total = misc.stream().map(TOTAL::matcher).filter(Matcher::find).findFirst().orElse(null);
        var tracking = misc.stream().map(TRACKING_TOTAL::matcher).filter(Matcher::find).findFirst().orElse(null);
        check(helper, total != null && total.group(1).equals("235") && tracking != null && tracking.group(1).equals("50"), "totals: " + misc);
        check(helper, worn(one).containsAll(List.of("MYTHOS_NECKLACE", "GOLDEN_FLEECE", "MYTHOS_BELT", "MYTHOS_BRACELET")), "equipment: " + worn(one));

        click(one, SkyblockMenu.MISC_STATS);
        check(helper, page(one) == SkyblockMenu.Page.BREAKDOWN, "Miscellaneous Stats led to " + page(one));
        click(one, SkyblockMenu.BREAKDOWN_MAGIC_FIND);
        check(helper, page(one) == SkyblockMenu.Page.MAGIC_FIND, "Magic Find led to " + page(one));
        List<String> overview = lore(one, SkyblockMenu.FLAT_BONUSES);
        check(helper, overview.stream().anyMatch(l -> ADDS_UP.matcher(l).find() && l.contains("235"))
            && overview.contains("+20✯ Combat Skill"), "overview: " + overview);
        click(one, SkyblockMenu.FLAT_BONUSES);
        check(helper, page(one) == SkyblockMenu.Page.MAGIC_FIND_FLAT, "Flat Bonuses led to " + page(one));
        double sum = 0;
        List<String> keys = new ArrayList<>();
        var menu = one.player.containerMenu;
        for (int slot = 0; slot < 54; slot++) {
            var stack = menu.getSlot(slot).getItem();
            List<String> lines = clean(stack);
            int at = -1;
            for (int i = 0; i < lines.size(); i++) if (VALUE.matcher(lines.get(i)).find()) at = i;
            if (at < 0) continue;
            var value = VALUE.matcher(lines.get(at));
            value.find();
            sum += Double.parseDouble(value.group(1).replace(",", ""));
            String category = lines.subList(0, at).stream().filter(l -> !l.isEmpty()).reduce((a, b) -> b).orElse(null);
            String name = stack.getHoverName().getString().replaceAll("§.", "").trim();
            keys.add(category != null && !category.equals(name) ? name + " · " + category : name);
        }
        check(helper, sum == 235 && keys.contains("Magic Find · Community Shop") && keys.contains("Booster Cookie")
            && keys.contains("Magic Find Effect · Potion"),
            "flat bonuses: " + sum + " " + keys);

        one.sim.openMenu(SkyblockMenu.Page.BESTIARY);
        click(one, SkyblockMenu.FAMILY);
        check(helper, page(one) == SkyblockMenu.Page.MYTHOLOGICAL && SkyblockMenu.Page.MYTHOLOGICAL.title.contains("Mythological Creatur"),
            "Mythological Creatures led to " + page(one));
        for (int i = 0; i < SkyblockMenu.MOB_SLOTS.length; i++) {
            var stack = one.player.containerMenu.getSlot(SkyblockMenu.MOB_SLOTS[i]).getItem();
            String name = stack.getHoverName().getString().replaceAll("§.", "").trim();
            List<String> lines = clean(stack);
            var mf = lines.stream().map(BESTIARY_MF::matcher).filter(Matcher::find).findFirst().orElse(null);
            var tier = TIER.matcher(name);
            check(helper, tier.find() && (tier.group(1).equals("XX") || tier.group(1).equals("XV")) && mf != null
                && lines.stream().anyMatch(l -> l.startsWith("Mob Types: ✿ Mythological")) && lines.contains("(MAX!)"), name + ": " + lines);
        }

        one.sim.openMenu(SkyblockMenu.Page.PETS);
        var mythic = one.player.containerMenu.getSlot(SkyblockMenu.PET_SLOTS[5]).getItem();
        check(helper, clean(mythic).contains("Click to despawn!") && mythic.get(DataComponents.CUSTOM_DATA)
            .copyTag().getStringOr("petInfo", "").contains("\"tier\":\"MYTHIC\""), "mythic pet: " + clean(mythic));
        click(one, SkyblockMenu.PET_SLOTS[5]);
        check(helper, one.sim.loadout().griffin == Griffin.NONE, "not despawned: " + one.sim.loadout().griffin);
        one.leave();
        helper.succeed();
    }

    /** Wither Impact costs mana; its shield costs 50 Vitality, takes hits first, and gives back what is left. */
    @GameTest(maxTicks = 300)
    public void witherShield(GameTestHelper helper) {
        Fighter one = new Fighter(helper);
        one.player.setGameMode(GameType.SURVIVAL);
        SimMob mob = one.spawn(SimMob.Kind.MINOS_HUNTER);
        mob.freeze();
        helper.runAfterDelay(70, () -> {
            one.hold(SimItem.HYPERION);
            one.sim.tick();
            double mana = one.sim.mana();
            double vitality = one.sim.vitality();
            one.sim.use(SimItem.HYPERION);
            check(helper, one.sim.mana() == mana - 150 && one.sim.vitality() == vitality - 50 && one.sim.absorption() == 1400,
                "after Wither Impact: mana " + one.sim.mana() + ", vitality " + one.sim.vitality() + ", absorption " + one.sim.absorption());
            double health = one.sim.health();
            double taken = one.sim.afterDefense(10_000, mob); // 10% less with the shield up
            Combat.hurt(one.player, one.player.level().damageSources().mobAttack(mob.entity()), Hit.exact(10_000));
            check(helper, one.sim.health() == health && Math.abs(one.sim.absorption() - (1400 - taken)) < 0.01,
                "the shield didn't take it: health " + one.sim.health() + ", absorption " + one.sim.absorption());
            double left = one.sim.absorption();
            double before = one.sim.vitality();
            for (int i = 0; i < 100; i++) one.sim.tick();
            double refund = 50 * left / 1400;
            check(helper, one.sim.absorption() == 0 && one.sim.vitality() >= before + refund - 0.01, "no refund: " + one.sim.vitality()
                + " from " + before + " + " + refund);
            one.leave();
            helper.succeed();
        });
    }

    /** A Harpy's arrows take Intelligence and Vitality until it dies, at most half; King Minos halves Vitality. */
    @GameTest
    public void harpyAndKingTakeStats(GameTestHelper helper) {
        Fighter one = new Fighter(helper);
        Stats before = one.sim.stats();
        SimMob harpy = one.spawn(SimMob.Kind.HARPY);
        for (int i = 0; i < 7; i++) one.sim.harpyHit(harpy);
        check(helper, one.sim.stats().get(Stat.INTELLIGENCE) == before.get(Stat.INTELLIGENCE) * 0.5
            && one.sim.stats().get(Stat.VITALITY) == before.get(Stat.VITALITY) * 0.5, "after 7 arrows: " + one.sim.stats().get(Stat.INTELLIGENCE));
        one.hit(harpy, KILL);
        one.sim.tick();
        check(helper, one.sim.stats().get(Stat.INTELLIGENCE) == before.get(Stat.INTELLIGENCE), "not back after the Harpy died");
        one.spawn(SimMob.Kind.KING_MINOS);
        check(helper, one.sim.stats().get(Stat.VITALITY) == before.get(Stat.VITALITY) * 0.5, "King Minos: " + one.sim.stats().get(Stat.VITALITY));
        one.leave();
        helper.succeed();
    }

    /** The God Potion: its stats, 45 Health a second, 375 absorption after the shield's, and mob melee that misses. */
    @GameTest(maxTicks = 200)
    public void godPotion(GameTestHelper helper) {
        Fighter one = new Fighter(helper);
        one.player.setGameMode(GameType.SURVIVAL);
        one.sim.godPotion(false);
        Stats without = one.sim.stats();
        one.sim.godPotion(true);
        Stats with = one.sim.stats();
        check(helper, with.get(Stat.STRENGTH) - without.get(Stat.STRENGTH) > 98 && with.get(Stat.DEFENSE) == without.get(Stat.DEFENSE) + 66
            && with.get(Stat.HEALTH) == without.get(Stat.HEALTH) + 100 && one.sim.potionAbsorption() == 375, "stats");
        double jump = one.player.getAttributeValue(Attributes.JUMP_STRENGTH);
        one.sim.godPotion(false);
        check(helper, jump > 0.9 && one.player.getAttributeValue(Attributes.JUMP_STRENGTH) == 0.42,
            "jump strength " + jump);
        one.sim.godPotion(true);
        SimMob mob = one.spawn(SimMob.Kind.MINOS_HUNTER);
        mob.freeze();
        helper.runAfterDelay(70, () -> {
            one.sim.heal();
            double health = one.sim.health();
            Combat.hurt(one.player, one.player.level().damageSources().mobAttack(mob.entity()), Hit.exact(1000));
            check(helper, one.sim.health() == health && one.sim.potionAbsorption() < 375, "absorption first: " + one.sim.potionAbsorption());
            Combat.hurt(one.player, one.player.level().damageSources().mobAttack(mob.entity()), Hit.exact(30_000));
            double hurt = one.sim.health();
            for (int i = 0; i < 20; i++) one.sim.tick();
            double expected = Damage.regen(one.sim.maxHealth(), one.sim.stats().get(Stat.HEALTH_REGEN)) + 45;
            check(helper, Math.abs(one.sim.health() - hurt - expected) < 0.01, "a second healed " + (one.sim.health() - hurt) + ", not " + expected);
            int missed = 0;
            for (int i = 0; i < 1000; i++) if (!Combat.hurt(one.player, one.player.level().damageSources().mobAttack(mob.entity()), Hit.melee(1))) missed++;
            check(helper, missed > 480 && missed < 640, "dodged " + missed + " of 1,000");
            one.leave();
            helper.succeed();
        });
    }

    /** What is kept over a restart comes back the same. */
    @GameTest
    public void playerDataRoundTrip(GameTestHelper helper) {
        Loadout loadout = new Loadout();
        loadout.summon(loadout.pets.get(Pet.Rarity.EPIC.ordinal()));
        Autopet.apply(Autopet.RuleSet.DIANA, loadout);
        loadout.rules.set(1, loadout.rules.get(1).toggled());
        loadout.spade = Spade.ARCHAIC;
        loadout.crownCoins = 123_456;
        loadout.crimsonTier = Gear.CrimsonTier.HOT;
        loadout.gear.put(Gear.Slot.HELMET, Gear.HIGH_CLASS_ARCHFIEND_HELMET);
        loadout.gear.remove(Gear.Slot.BELT);
        loadout.profile.put(Stat.FEROCITY, 77.0);
        loadout.setLevel(Shard.KING_MINOS, 4);
        loadout.kills.put(SimMob.Kind.SPHINX, 3);
        loadout.damageMultiplier = 1.25;
        var json = PlayerData.toJson(loadout, 42);
        Loadout back = new Loadout();
        long purse = PlayerData.fromJson(json, back);
        check(helper, purse == 42 && back.griffin == Griffin.EPIC && back.spade == Spade.ARCHAIC && back.crownCoins == 123_456
            && back.crimsonTier == Gear.CrimsonTier.HOT && back.gear.equals(loadout.gear) && back.profile.equals(loadout.profile)
            && back.shards.equals(loadout.shards) && back.kills.equals(loadout.kills) && back.damageMultiplier == 1.25, "back: " + json);
        // An unknown name is skipped, not an error.
        json.getAsJsonObject("gear").addProperty("HELMET", "GONE_ITEM");
        Loadout odd = new Loadout();
        PlayerData.fromJson(json, odd);
        check(helper, odd.gear(Gear.Slot.HELMET) == null && odd.griffin == Griffin.EPIC, "with an unknown item: " + odd.gear);
        check(helper, back.pets.equals(loadout.pets) && back.pet.equals(loadout.pet) && back.rules.equals(loadout.rules), "pets: " + json);
        // A file from before pets: "griffin" and "fourEyedFish".
        var old = PlayerData.toJson(new Loadout(), 7);
        old.remove("pets");
        old.remove("pet");
        old.remove("autopet");
        old.addProperty("griffin", "LEGENDARY");
        old.addProperty("fourEyedFish", false);
        Loadout before = new Loadout();
        PlayerData.fromJson(old, before);
        check(helper, before.griffin == Griffin.LEGENDARY && before.pet.type() == Pet.Type.GRIFFIN && !before.holdsFish()
            && before.pets.size() == 6 && before.rules.isEmpty(), "old file: " + before.pet + " " + before.pets);
        helper.succeed();
    }

    private static final Pattern AUTOPET = Pattern.compile("^§cAutopet §eequipped your (.*?) §a§lVIEW RULE$");
    private static final Pattern DESPAWNED = Pattern.compile("^You despawned your .+!$");
    private static final Pattern HOLDING = Pattern.compile("^Your pet is now holding (.+)\\.$");

    /** Swapping by hand: the despawn and summon lines and the tab line SBO reads, the stats, and the fish. */
    @GameTest
    public void petSwapLines(GameTestHelper helper) {
        Fighter one = new Fighter(helper);
        double griffinStrength = one.sim.stats().get(Stat.STRENGTH);
        one.sim.summonPet(Pet.Type.GOLDEN_DRAGON, null, null);
        List<String> lines = one.chat();
        check(helper, lines.size() == 2 && DESPAWNED.matcher(lines.get(0).replaceAll("§.", "")).matches(), "despawn: " + lines);
        var summoned = SUMMONED.matcher(lines.get(1));
        check(helper, summoned.matches() && summoned.group(1).equals("§7[Lvl 200] §6Golden Dragon"), "summon: " + lines);
        Loadout loadout = one.sim.loadout();
        check(helper, loadout.griffin == Griffin.NONE && !loadout.holdsFish(), "a Golden Dragon digs like " + loadout.griffin);
        // Sacred Strength (x1.15) goes with the Griffin; the Golden Dragon has the same +50 Strength.
        check(helper, one.sim.stats().get(Stat.STRENGTH) < griffinStrength, "strength " + one.sim.stats().get(Stat.STRENGTH));
        Component tab = HubLook.petLine(loadout.pet);
        check(helper, tab.getString().equals(" [Lvl 200] Golden Dragon")
            && tab.getSiblings().get(0).getStyle().getColor().getValue()
            == TextColor.fromLegacyFormat(ChatFormatting.GOLD).getValue(),
            "tab: " + tab.getString());
        check(helper, HubLook.petLine(null).getString().equals(" No pet selected"), "no pet");
        check(helper, one.sim.fish(true).startsWith("Summon a Griffin"), "a fish on a dragon");
        one.sim.setGriffin(Griffin.MYTHIC);
        one.chat();
        one.sim.fish(false);
        one.sim.fish(true);
        var holding = one.chat().stream().map(l -> HOLDING.matcher(l.replaceAll("§.", ""))).filter(Matcher::matches)
            .findFirst().orElse(null);
        check(helper, holding != null && holding.group(1).equals("Four-Eyed Fish") && loadout.holdsFish(), "no holding line");
        one.leave();
        helper.succeed();
    }

    /** What a burrow holds goes by the Griffin out when it is dug, whatever is out later. */
    @GameTest
    public void digTimeGriffinNamesTheMob(GameTestHelper helper) {
        Fighter one = new Fighter(helper);
        one.sim.summonPet(Pet.Type.GOLDEN_DRAGON, null, null);
        SimMob dragon = one.dig(SimMob.Kind.MINOS_HUNTER);
        one.sim.setGriffin(Griffin.LEGENDARY);
        check(helper, dragon.title().equals("Blessed Minos Hunter"), "dug with a Golden Dragon: " + dragon.title());
        SimMob legendary = one.dig(SimMob.Kind.MINOS_HUNTER);
        one.sim.setGriffin(Griffin.MYTHIC);
        check(helper, legendary.title().equals("Exalted Minos Hunter"), "dug with a Legendary Griffin: " + legendary.title());
        one.leave();
        helper.succeed();
    }

    /** The guide's rules: the fish Griffin on dig, the relic Griffin on enter combat, the fish one again on kill. */
    @GameTest
    public void autopetSwapsOnDigCombatAndKill(GameTestHelper helper) {
        Fighter one = new Fighter(helper);
        Loadout loadout = one.sim.loadout();
        one.sim.autopetPreset(Autopet.RuleSet.DIANA);
        one.sim.summonPet(Pet.Type.GOLDEN_DRAGON, null, null);
        one.chat();
        SimMob mob = one.dig(SimMob.Kind.MINOTAUR);
        mob.freeze();
        List<String> lines = one.chat();
        var swap = lines.stream().map(AUTOPET::matcher).filter(Matcher::matches).findFirst().orElse(null);
        check(helper, swap != null && swap.group(1).equals("§7[Lvl 100] §dGriffin§e!")
            && lines.stream().noneMatch(l -> SUMMONED.matcher(l).matches()), "dig: " + lines);
        check(helper, loadout.holdsFish() && mob.title().equals("Empyrean Minotaur"), "dug with " + loadout.pet + ": " + mob.title());

        for (int i = 0; i < Autopet.COOLDOWN_TICKS; i++) one.sim.tick();
        one.hit(mob, 1);
        check(helper, loadout.pet.held() == Pet.Held.HEPHAESTUS_RELIC && one.chat().stream().anyMatch(l -> AUTOPET.matcher(l).matches()),
            "no swap on enter combat: " + loadout.pet);
        one.hit(mob, 1);
        check(helper, loadout.pet.held() == Pet.Held.HEPHAESTUS_RELIC, "a second hit swapped again");
        double withRelic = loadout.magicFind(SimMob.Kind.MINOTAUR);

        for (int i = 0; i < Autopet.COOLDOWN_TICKS; i++) one.sim.tick();
        one.chat();
        one.sim.dropEverything();
        one.hit(mob, KILL);
        one.sim.tick();
        lines = one.chat();
        int swapped = -1;
        int drop = -1;
        for (int i = 0; i < lines.size(); i++) {
            if (swapped < 0 && AUTOPET.matcher(lines.get(i)).matches()) swapped = i;
            if (drop < 0 && RARE_DROP.matcher(lines.get(i)).matches()) drop = i;
        }
        check(helper, swapped >= 0 && drop > swapped && loadout.holdsFish(), "kill: " + lines);
        var found = MAGIC_FIND.matcher(lines.get(drop));
        check(helper, found.find() && Long.parseLong(found.group(1)) == Math.round(withRelic + 5), "the drop's Magic Find: " + lines.get(drop)
            + ", with the relic " + withRelic);
        one.leave();
        helper.succeed();
    }

    /** Two ticks between swaps; a rule in between waits, and the newest one wins. */
    @GameTest
    public void autopetHasACooldown(GameTestHelper helper) {
        Fighter one = new Fighter(helper);
        Loadout loadout = one.sim.loadout();
        one.sim.autopetPreset(Autopet.RuleSet.DIANA);
        one.sim.summonPet(Pet.Type.GOLDEN_DRAGON, null, null);
        check(helper, one.sim.autopet(Autopet.Trigger.DIG_BURROW) && loadout.holdsFish(), "dig: " + loadout.pet);
        check(helper, !one.sim.autopet(Autopet.Trigger.ENTER_COMBAT) && loadout.holdsFish(), "swapped within the cooldown");
        one.sim.tick();
        check(helper, loadout.holdsFish(), "swapped after one tick");
        one.chat();
        one.sim.tick();
        check(helper, loadout.pet.held() == Pet.Held.HEPHAESTUS_RELIC && one.chat().stream().anyMatch(l -> AUTOPET.matcher(l).matches()),
            "the waiting rule never came: " + loadout.pet);
        one.sim.tick();
        one.sim.tick();
        check(helper, !one.sim.autopet(Autopet.Trigger.ENTER_COMBAT), "a rule for the pet already out swapped");
        one.leave();
        helper.succeed();
    }

    /** /pets lists every pet with petInfo; its Autopet item opens the rules, with the lines SBO's reader takes apart. */
    @GameTest
    public void petAndAutopetMenus(GameTestHelper helper) {
        Fighter one = new Fighter(helper);
        Loadout loadout = one.sim.loadout();
        one.sim.autopetPreset(Autopet.RuleSet.DIANA);
        one.sim.openMenu(SkyblockMenu.Page.PETS);
        check(helper, SkyblockMenu.Page.PETS.title.matches("^(?:\\(\\d+/\\d+\\) )?Pets$"), "title");
        int shown = 0;
        for (int i = 0; i < loadout.pets.size(); i++) {
            var stack = one.player.containerMenu.getSlot(SkyblockMenu.PET_SLOTS[i]).getItem();
            Pet pet = loadout.pets.get(i);
            String info = stack.get(DataComponents.CUSTOM_DATA).copyTag().getStringOr("petInfo", "");
            check(helper, info.contains("\"type\":\"" + pet.type().name() + "\"") && info.contains("\"uuid\":\"" + pet.uuid() + "\"")
                && (pet.held() == null || info.contains("\"heldItem\":\"" + pet.held().name() + "\"")), "petInfo: " + info);
            check(helper, clean(stack).contains("Click to despawn!") == pet.equals(loadout.pet), pet + ": " + clean(stack));
            check(helper, pet.held() == null || clean(stack).contains("Held Item: " + pet.held().label), "held: " + clean(stack));
            shown++;
        }
        check(helper, shown == 8, "pets: " + shown);
        click(one, SkyblockMenu.AUTOPET);
        check(helper, page(one) == SkyblockMenu.Page.AUTOPET && SkyblockMenu.Page.AUTOPET.title.startsWith("Autopet"), "Autopet led to " + page(one));
        String[][] expected = {{"On Dig Burrow", "Griffin Burrow", "Four-Eyed Fish"}, {"On Kill Mythological Mob", "Mythological Mob",
            "Four-Eyed Fish"}, {"On Enter Combat", "enter combat", "Hephaestus Relic"}};
        for (int i = 0; i < expected.length; i++) {
            var stack = one.player.containerMenu.getSlot(SkyblockMenu.RULE_SLOTS[i]).getItem();
            List<String> lines = clean(stack);
            String trigger = stack.getHoverName().getString().replaceAll("§.", "").trim();
            String when = lines.get(lines.indexOf("When:") + 1);
            String equip = lines.stream().filter(l -> l.startsWith("Equip:")).findFirst().orElse("").substring("Equip:".length()).trim();
            String held = lines.stream().filter(l -> l.startsWith("Held Item:")).findFirst().orElse("");
            check(helper, lines.stream().anyMatch(l -> l.startsWith("Autopet Rule #")) && trigger.equals(expected[i][0])
                && when.contains(expected[i][1]) && equip.substring(equip.indexOf("] ") + 2).equals("Griffin")
                && held.contains(expected[i][2]) && lines.stream().noneMatch(l -> l.contains("RULE IS DISABLED")), trigger + ": " + lines);
        }
        click(one, SkyblockMenu.RULE_SLOTS[2]);
        check(helper, lore(one, SkyblockMenu.RULE_SLOTS[2]).contains("RULE IS DISABLED") && !loadout.rules.get(2).enabled(), "not disabled");
        one.sim.tick();
        one.sim.tick();
        check(helper, !one.sim.autopet(Autopet.Trigger.ENTER_COMBAT), "a disabled rule fired");
        click(one, 48); // Go Back
        check(helper, page(one) == SkyblockMenu.Page.PETS, "Go Back led to " + page(one));
        one.leave();
        helper.succeed();
    }

    private static SkyblockMenu.Page page(Fighter one) {
        return one.player.containerMenu instanceof SkyblockMenu menu ? menu.page() : null;
    }

    private static void click(Fighter one, int slot) {
        one.player.containerMenu.clicked(slot, 0, ContainerInput.PICKUP, one.player);
    }

    private static List<String> lore(Fighter one, int slot) {
        return clean(one.player.containerMenu.getSlot(slot).getItem());
    }

    private static List<String> clean(ItemStack stack) {
        var lore = stack.get(DataComponents.LORE);
        return lore == null ? List.of() : lore.lines().stream().map(c -> c.getString().replaceAll("§.", "").trim()).toList();
    }

    private static List<String> worn(Fighter one) {
        List<String> ids = new ArrayList<>();
        for (int slot = 0; slot < 54; slot++) {
            String id = id(one.player.containerMenu.getSlot(slot).getItem());
            if (!id.isEmpty()) ids.add(id);
        }
        return ids;
    }

    private static String id(ItemStack stack) {
        var data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? "" : data.copyTag().getStringOr("id", "");
    }

    @GameTest
    public void dyeLineMatches(GameTestHelper helper) {
        String line = Loot.dye(SimMob.Kind.MINOS_INQUISITOR, "Someone", true, new Random());
        check(helper, line != null && DYE.matcher(line).matches(), "dye: " + line);
        helper.succeed();
    }

    /** More than any mob has. */
    private static final double KILL = 1e12;

    /** A player without a client, whose packets stay readable. */
    private static final class Fighter {
        final ServerPlayer player;
        final SimPlayer sim;
        private final Vec3 at;
        /** Burrows dug, each a few blocks further east. */
        private int digs;
        /** The hover texts of the chat read so far. */
        final List<String> hovers = new ArrayList<>();

        @SuppressWarnings("removal")
        Fighter(GameTestHelper helper) {
            // A random cocoon would hold back a kill's drops and coins; the cocoon test asks for one.
            SimPlayer.cocoonChance = 0;
            player = helper.makeMockServerPlayerInLevel();
            at = helper.absoluteVec(new Vec3(3.5, 2, 3.5));
            player.snapTo(at.x, at.y, at.z);
            sim = new SimPlayer(player);
            sim.register();
            sim.heal();
            chat();
        }

        /** A mob burrow under the player, dug as a spade would; the mob it holds. */
        SimMob dig(SimMob.Kind kind) {
            for (int i = 0; i < 6; i++) sim.tick(); // the dig cooldown
            BlockPos pos = BlockPos.containing(at).below().east(3 * digs++);
            sim.addBurrow(pos, BurrowType.MOB);
            sim.nextMob(kind);
            List<SimMob> before = List.copyOf(SimMob.all());
            sim.dig(pos);
            return SimMob.all().stream().filter(m -> !before.contains(m) && m.kind() == kind).findFirst().orElseThrow();
        }

        SimMob spawn(SimMob.Kind kind) {
            sim.spawnMob(kind);
            return SimMob.all().stream().filter(m -> m.kind() == kind && !m.isDead()
                && m.entity().position().closerThan(at, 1)).findFirst().orElseThrow();
        }

        /** Exactly this much SkyBlock damage. */
        void hit(SimMob mob, double damage) {
            Combat.hurt(mob.entity(), player.level().damageSources().playerAttack(player), Hit.exact(damage));
        }

        /** A melee hit as the game deals it: the sim works out what it does. */
        void melee(SimMob mob) {
            mob.entity().hurtServer(player.level(), player.level().damageSources().playerAttack(player), 1);
        }

        void hold(SimItem item) {
            player.getInventory().setItem(0, item.stack());
            player.getInventory().setSelectedSlot(0);
        }

        /** The chat lines since the last call. */
        List<String> chat() {
            List<String> lines = new ArrayList<>();
            EmbeddedChannel channel = (EmbeddedChannel) player.connection.connection.channel;
            for (Object message = channel.readOutbound(); message != null; message = channel.readOutbound()) {
                if (!(message instanceof ClientboundSystemChatPacket chat)) continue;
                lines.add(chat.content().getString());
                for (Component part : chat.content().getSiblings()) {
                    if (part.getStyle().getHoverEvent() instanceof HoverEvent.ShowText text) hovers.add(text.value().getString());
                }
            }
            return lines;
        }

        void leave() {
            SimPlayer.leave(player);
            player.level().getServer().getPlayerList().remove(player);
        }
    }

    private static void check(GameTestHelper helper, boolean ok, String what) {
        if (!ok) throw helper.assertionException(Component.literal(what));
    }
}
