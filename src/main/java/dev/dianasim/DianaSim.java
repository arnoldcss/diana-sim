package dev.dianasim;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.ClientboundPingPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.gamerules.GameRules;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Event and command wiring. The ritual itself is in {@link SimPlayer}. */
public class DianaSim implements ModInitializer {
    static final Logger LOGGER = LoggerFactory.getLogger("dianasim");
    private static final int FULL_TPS = 20;

    private int tps = FULL_TPS;
    private long tickStart;
    private int pingId;

    @Override
    public void onInitialize() {
        LOGGER.info("{} burrow spots", HubSpots.ALL.size());

        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            server.getGameRules().set(GameRules.FALL_DAMAGE, false, server);
            server.getGameRules().set(GameRules.SHOW_DEATH_MESSAGES, false, server);
            server.getGameRules().set(GameRules.SHOW_ADVANCEMENT_MESSAGES, false, server);
            // No vanilla mobs: night zombies otherwise roam the Hub and burn at sunrise. Sim mobs are
            // added by hand, which this doesn't stop.
            server.getGameRules().set(GameRules.SPAWN_MOBS, false, server);
            // Sim mobs are vanilla ones underneath: no iron ingots, poppies, beef or XP from them. Their loot is the sim's.
            server.getGameRules().set(GameRules.MOB_DROPS, false, server);
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            Lag.install(handler.player);
            handler.player.getAttribute(Attributes.ATTACK_SPEED).setBaseValue(100); // no weaker hits for clicking fast
            handler.player.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.4); // 400 speed
            handler.player.setGameMode(GameType.SURVIVAL); // the recorded world defaults to creative
            SimPlayer.join(handler.player);
        });
        // Also comes for everyone when the server stops, so no mob is saved with the world.
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> SimPlayer.leave(handler.player));

        ServerTickEvents.START_SERVER_TICK.register(server -> tickStart = System.nanoTime());
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (SimPlayer sim : SimPlayer.all()) sim.tick();
            // One per server tick is what the client keeps its burrow clock by. An id of 0 doesn't count.
            if (++pingId == 0) pingId = 1;
            for (ServerPlayer player : server.getPlayerList().getPlayers()) player.connection.send(new ClientboundPingPacket(pingId));
            slowDown();
        });

        AttackBlockCallback.EVENT.register((player, level, hand, pos, direction) -> {
            if (!(player instanceof ServerPlayer serverPlayer)) return InteractionResult.PASS;
            if (SimPlayer.of(serverPlayer) == null) return InteractionResult.PASS;
            SimItem held = SimItem.of(player.getMainHandItem());
            if (held == SimItem.SPADE) SimPlayer.of(serverPlayer).dig(pos.immutable());
            // Nothing breaks, except for someone building. Failing it also puts the block back for the client.
            return player.isCreative() && held == null ? InteractionResult.PASS : InteractionResult.FAIL;
        });
        // Failing a click also keeps the shovels from making a path.
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> use(player, hand));
        UseItemCallback.EVENT.register((player, level, hand) -> use(player, hand));
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            SimMob mob = SimMob.of(entity);
            if (mob == null) return true;
            boolean allowed = mob.allowDamage(source);
            // Any hit of a player's that lands (arrows, magic, killing blows) can be entering combat, for Autopet.
            if (allowed && source.getEntity() instanceof ServerPlayer by && SimPlayer.of(by) != null) SimPlayer.of(by).fighting();
            return allowed;
        });
        ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, base, taken, blocked) -> {
            SimMob mob = SimMob.of(entity);
            if (mob != null) mob.damaged(source);
            if (entity instanceof ServerPlayer hurt && SimPlayer.of(hurt) != null) SimPlayer.of(hurt).damaged();
            // An arrow of a mythological mob, for the ones whose arrows do more than hurt.
            SimMob shooter = SimMob.of(source.getEntity());
            if (shooter != null && entity instanceof ServerPlayer player && SimPlayer.of(player) != null
                && source.getDirectEntity() instanceof AbstractArrow) shooter.arrowHit(player);
        });
        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
            SimMob mob = SimMob.of(entity);
            if (mob != null) return mob.allowDeath(source);
            if (!(entity instanceof ServerPlayer player) || SimPlayer.of(player) == null) return true;
            return SimPlayer.of(player).allowDeath(source);
        });

        CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) -> registerCommands(dispatcher));
    }

    private static InteractionResult use(Player player, InteractionHand hand) {
        if (!(player instanceof ServerPlayer serverPlayer) || hand != InteractionHand.MAIN_HAND
            || SimPlayer.of(serverPlayer) == null) return InteractionResult.PASS;
        return SimPlayer.of(serverPlayer).use(SimItem.of(player.getItemInHand(hand))) ? InteractionResult.FAIL : InteractionResult.PASS;
    }

    /** Real lag, not /tick rate: that one also slows the client down. */
    private void slowDown() {
        if (tps >= FULL_TPS) return;
        long left = 1_000_000_000L / tps - (System.nanoTime() - tickStart);
        if (left <= 0) return;
        try {
            Thread.sleep(left / 1_000_000, (int) (left % 1_000_000));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher) {
        LiteralArgumentBuilder<CommandSourceStack> warp = Commands.literal("warp");
        for (Warp to : Warp.values()) {
            warp.then(Commands.literal(to.name().toLowerCase(Locale.ROOT)).executes(c -> {
                to.send(c.getSource().getPlayerOrException());
                return 1;
            }));
        }
        dispatcher.register(warp);

        // ArnoldFill says pc, SBO pchat.
        for (String name : List.of("pc", "pchat")) dispatcher.register(chat(name, SimPlayer::partyChat));
        for (String name : List.of("ac", "achat")) dispatcher.register(chat(name, SimPlayer::allChat));
        for (String name : List.of("p", "party")) {
            dispatcher.register(Commands.literal(name)
                .then(chat("chat", SimPlayer::partyChat))
                .then(Commands.argument("anything", StringArgumentType.greedyString())
                    .executes(c -> reply(c, s -> "Everyone here is in one party; there is nothing to manage."))));
        }
        // Hypixel's menus that SBO's Diana guide reads.
        for (var menu : Map.of("stats", SkyblockMenu.Page.STATS, "equipment", SkyblockMenu.Page.EQUIPMENT,
            "bestiary", SkyblockMenu.Page.BESTIARY, "pets", SkyblockMenu.Page.PETS).entrySet()) {
            dispatcher.register(Commands.literal(menu.getKey()).executes(c -> reply(c, s -> {
                s.openMenu(menu.getValue());
                return null;
            })));
        }
        dispatcher.register(Commands.literal("sphinxanswer").then(Commands.argument("answer", IntegerArgumentType.integer(0, 2))
            .executes(c -> reply(c, s -> s.answer(IntegerArgumentType.getInteger(c, "answer"))))));

        // SBO runs this when it first sees SkyBlock, and hides exactly this answer.
        dispatcher.register(Commands.literal("particlequality").then(Commands.literal("extreme").executes(c -> {
            c.getSource().getPlayerOrException().sendSystemMessage(Component.literal("§aMaximum Particles per Tick now: 50"));
            return 1;
        })));

        LiteralArgumentBuilder<CommandSourceStack> burrow = Commands.literal("burrow");
        for (BurrowType type : BurrowType.values()) {
            burrow.then(Commands.literal(type.name().toLowerCase(Locale.ROOT)).executes(c -> reply(c, s -> s.placeBurrow(type))));
        }
        dispatcher.register(Commands.literal("sim")
            .then(burrow)
            .then(Commands.literal("chain")
                .executes(c -> reply(c, s -> s.startChain(0)))
                .then(Commands.argument("step", IntegerArgumentType.integer(1, Chain.LENGTH - 1))
                    .executes(c -> reply(c, s -> s.startChain(IntegerArgumentType.getInteger(c, "step"))))))
            .then(Commands.literal("mob")
                .then(Commands.argument("name", StringArgumentType.greedyString())
                    .suggests((c, builder) -> SharedSuggestionProvider.suggest(Arrays.stream(SimMob.Kind.values()).map(k -> k.label), builder))
                    .executes(c -> reply(c, s -> {
                        SimMob.Kind kind = SimMob.Kind.byName(StringArgumentType.getString(c, "name"));
                        return kind == null ? "No such mob." : s.spawnMob(kind);
                    }))))
            .then(Commands.literal("share")
                .then(Commands.argument("rare", StringArgumentType.greedyString())
                    .suggests((c, builder) -> SharedSuggestionProvider.suggest(
                        Arrays.stream(SimMob.Kind.values()).filter(SimMob.Kind::rare).map(k -> k.label), builder))
                    .executes(c -> reply(c, s -> {
                        SimMob.Kind kind = SimMob.Kind.byName(StringArgumentType.getString(c, "rare"));
                        return kind == null ? "No such mob." : s.partnerMob(kind);
                    }))))
            .then(Commands.literal("next")
                .then(Commands.argument("name", StringArgumentType.greedyString())
                    .suggests((c, builder) -> SharedSuggestionProvider.suggest(Arrays.stream(SimMob.Kind.values()).map(k -> k.label), builder))
                    .executes(c -> reply(c, s -> {
                        SimMob.Kind kind = SimMob.Kind.byName(StringArgumentType.getString(c, "name"));
                        return kind == null ? "No such mob." : s.nextMob(kind);
                    }))))
            .then(Commands.literal("loadout").executes(c -> reply(c, s -> {
                s.openLoadout();
                return null;
            })))
            .then(Commands.literal("shards").executes(c -> reply(c, s -> {
                s.openLoadout(LoadoutMenu.Page.ATTRIBUTES);
                return null;
            })))
            .then(choice("griffin", Griffin.values(), (s, griffin) -> s.setGriffin(griffin)))
            .then(petCommand())
            .then(Commands.literal("autopet")
                .then(choice("preset", Autopet.RuleSet.values(), SimPlayer::autopetPreset))
                .then(Commands.literal("clear").executes(c -> reply(c, SimPlayer::autopetClear)))
                .then(Commands.literal("list").executes(c -> reply(c, s -> String.join("\n", Autopet.list(s.loadout()))))))
            .then(choice("spade", Spade.values(), (s, spade) -> s.setSpade(spade)))
            .then(Commands.literal("erudite")
                .then(Commands.literal("on").executes(c -> reply(c, s -> s.setErudite(true))))
                .then(Commands.literal("off").executes(c -> reply(c, s -> s.setErudite(false)))))
            .then(number("tracking", 0, 1000, (s, n) -> {
                s.loadout().tracking = n;
                return "Tracking " + n + " besides the Griffin and attributes.";
            }))
            .then(number("mf", 0, 10000, (s, n) -> {
                s.loadout().magicFind = n;
                return "Magic Find " + n + " besides the Griffin and attributes.";
            }))
            .then(number("charm", 0, 100, (s, n) -> {
                s.loadout().charmChance = n;
                return "Charm Chance " + n + "%.";
            }))
            .then(Commands.literal("shard")
                .then(Commands.argument("shard", StringArgumentType.word())
                    .suggests((c, builder) -> SharedSuggestionProvider.suggest(
                        Arrays.stream(Shard.values()).map(sh -> sh.name().toLowerCase(Locale.ROOT)), builder))
                    .then(Commands.argument("level", IntegerArgumentType.integer(0, Shard.MAX_LEVEL)).executes(c -> reply(c, s -> {
                        Shard shard = Shard.byName(StringArgumentType.getString(c, "shard"));
                        return shard == null ? "No such shard." : s.setShard(shard, IntegerArgumentType.getInteger(c, "level"));
                    })))))
            .then(Commands.literal("stats").executes(c -> reply(c, s -> String.join("\n", s.loadoutSummary()) + "\n"
                + String.join("\n", s.statLines()))))
            .then(Commands.literal("stat")
                .then(Commands.argument("stat", StringArgumentType.word())
                    .suggests((c, builder) -> SharedSuggestionProvider.suggest(
                        Arrays.stream(Stat.values()).filter(st -> st != Stat.DAMAGE).map(st -> st.name().toLowerCase(Locale.ROOT)), builder))
                    .then(Commands.argument("value", IntegerArgumentType.integer(-1000, 1_000_000)).executes(c -> reply(c, s -> {
                        Stat stat = Stat.byName(StringArgumentType.getString(c, "stat"));
                        return stat == null || stat == Stat.DAMAGE ? "No such stat." : s.setStat(stat, IntegerArgumentType.getInteger(c, "value"));
                    })))))
            .then(Commands.literal("multiplier")
                .then(Commands.argument("percent", IntegerArgumentType.integer(1, 100_000)).executes(c -> reply(c, s -> {
                    s.loadout().damageMultiplier = IntegerArgumentType.getInteger(c, "percent") / 100.0;
                    return "Damage not modelled one by one: x" + s.loadout().damageMultiplier + ".";
                }))))
            .then(choice("preset", Preset.values(), SimPlayer::preset))
            .then(choice("crimson", Gear.CrimsonTier.values(), SimPlayer::crimson))
            .then(choice("archfiend", Loot.ArchfiendRoll.values(), SimPlayer::archfiend))
            .then(Commands.literal("bestiary")
                .then(Commands.literal("max").executes(c -> reply(c, s -> s.setBestiary(null, 20)))
                    .then(Commands.argument("mob", StringArgumentType.greedyString())
                        .suggests((c, builder) -> SharedSuggestionProvider.suggest(Arrays.stream(SimMob.Kind.values()).map(k -> k.label), builder))
                        .executes(c -> reply(c, s -> {
                            SimMob.Kind kind = SimMob.Kind.byName(StringArgumentType.getString(c, "mob"));
                            return kind == null ? "No such mob." : s.setBestiary(kind, 20);
                        }))))
                .then(Commands.argument("tier", IntegerArgumentType.integer(0, 20)).executes(c -> reply(c, s ->
                        s.setBestiary(null, IntegerArgumentType.getInteger(c, "tier"))))
                    .then(Commands.argument("mob", StringArgumentType.greedyString())
                        .suggests((c, builder) -> SharedSuggestionProvider.suggest(Arrays.stream(SimMob.Kind.values()).map(k -> k.label), builder))
                        .executes(c -> reply(c, s -> {
                            SimMob.Kind kind = SimMob.Kind.byName(StringArgumentType.getString(c, "mob"));
                            return kind == null ? "No such mob." : s.setBestiary(kind, IntegerArgumentType.getInteger(c, "tier"));
                        })))))
            .then(gearCommand())
            .then(Commands.literal("crown")
                .then(Commands.argument("coins", LongArgumentType.longArg(0, Gear.CROWN_FULL))
                    .executes(c -> reply(c, s -> s.crown(LongArgumentType.getLong(c, "coins"))))))
            .then(Commands.literal("god")
                .then(Commands.literal("on").executes(c -> reply(c, s -> s.godPotion(true))))
                .then(Commands.literal("off").executes(c -> reply(c, s -> s.godPotion(false)))))
            .then(Commands.literal("fish")
                .then(Commands.literal("on").executes(c -> reply(c, s -> s.fish(true))))
                .then(Commands.literal("off").executes(c -> reply(c, s -> s.fish(false)))))
            .then(number("taming", 0, 60, (s, n) -> {
                s.loadout().taming = n;
                return "Taming " + n + ": the Daedalus Blade has " + 4 * n + " Damage.";
            }))
            .then(Commands.literal("specials")
                .then(Commands.literal("on").executes(c -> reply(c, s -> {
                    SimMob.specials = true;
                    return "Mobs use their special attacks.";
                })))
                .then(Commands.literal("off").executes(c -> reply(c, s -> {
                    SimMob.specials = false;
                    return "Mobs only walk and hit.";
                }))))
            .then(Commands.literal("profile").executes(c -> reply(c, SimPlayer::nameProfile)))
            .then(Commands.literal("cocoon").executes(c -> reply(c, SimPlayer::cocoonNext)))
            .then(Commands.literal("drops").executes(c -> reply(c, SimPlayer::dropEverything)))
            .then(Commands.literal("expire").executes(c -> reply(c, SimPlayer::expireActive)))
            .then(Commands.literal("clear").executes(c -> reply(c, s -> {
                s.clear();
                return "New burrows.";
            })))
            .then(Commands.literal("reveal").executes(c -> reply(c, s -> String.join("\n", s.reveal()))))
            .then(Commands.literal("lobby").executes(c -> reply(c, s -> {
                s.swapLobby();
                return "Swapping lobby.";
            })))
            .then(Commands.literal("toughness")
                .then(Commands.argument("percent", IntegerArgumentType.integer(1, 1000))
                    .executes(c -> reply(c, s -> SimPlayer.toughness(IntegerArgumentType.getInteger(c, "percent"))))))
            .then(Commands.literal("arrows")
                .then(Commands.literal("explosive").executes(c -> reply(c, s -> s.useArrows(true))))
                .then(Commands.literal("plain").executes(c -> reply(c, s -> s.useArrows(false)))))
            .then(Commands.literal("hp")
                .then(Commands.argument("hp", IntegerArgumentType.integer(1, 10_000_000))
                    .executes(c -> reply(c, s -> s.setHealth(IntegerArgumentType.getInteger(c, "hp"))))))
            .then(Commands.literal("lag")
                .then(Commands.argument("ms", IntegerArgumentType.integer(0, 5000)).executes(c -> reply(c, s -> {
                    Lag.roundTripMs = IntegerArgumentType.getInteger(c, "ms");
                    return Lag.roundTripMs + " ms added to the ping.";
                }))))
            .then(Commands.literal("tps")
                .then(Commands.argument("tps", IntegerArgumentType.integer(1, FULL_TPS)).executes(c -> reply(c, s -> {
                    tps = IntegerArgumentType.getInteger(c, "tps");
                    return "Running at " + tps + " ticks per second.";
                })))));
    }

    /** {@code /sim pet <type|none> [rarity] [held item|none]}: that pet out, given first if it isn't owned. */
    private static LiteralArgumentBuilder<CommandSourceStack> petCommand() {
        LiteralArgumentBuilder<CommandSourceStack> command = Commands.literal("pet");
        command.then(Commands.literal("none").executes(c -> reply(c, s -> {
            s.summonPet(null);
            return "No pet out.";
        })));
        for (Pet.Type type : Pet.Type.values()) {
            LiteralArgumentBuilder<CommandSourceStack> one = Commands.literal(type.name().toLowerCase(Locale.ROOT))
                .executes(c -> reply(c, s -> s.summonPet(type, null, null)));
            for (Pet.Rarity rarity : Pet.Rarity.values()) {
                LiteralArgumentBuilder<CommandSourceStack> rare = Commands.literal(rarity.name().toLowerCase(Locale.ROOT))
                    .executes(c -> reply(c, s -> s.summonPet(type, rarity, null)));
                rare.then(Commands.literal("none").executes(c -> reply(c, s -> s.summonPet(type, rarity, null))));
                for (Pet.Held held : Pet.Held.values()) {
                    rare.then(Commands.literal(held.name().toLowerCase(Locale.ROOT)).executes(c -> reply(c, s -> s.summonPet(type, rarity, held))));
                }
                one.then(rare);
            }
            command.then(one);
        }
        return command;
    }

    /** {@code /sim gear <slot> <piece|none>}. */
    private static LiteralArgumentBuilder<CommandSourceStack> gearCommand() {
        LiteralArgumentBuilder<CommandSourceStack> command = Commands.literal("gear");
        for (Gear.Slot slot : Gear.Slot.values()) {
            LiteralArgumentBuilder<CommandSourceStack> one = Commands.literal(slot.name().toLowerCase(Locale.ROOT));
            one.then(Commands.literal("none").executes(c -> reply(c, s -> s.wear(slot, null))));
            for (Gear piece : Gear.of(slot)) {
                one.then(Commands.literal(piece.name().toLowerCase(Locale.ROOT)).executes(c -> reply(c, s -> s.wear(slot, piece))));
            }
            command.then(one);
        }
        return command;
    }

    /** {@code /sim <name> <value>}, one literal per value of an enum. */
    private static <E extends Enum<E>> LiteralArgumentBuilder<CommandSourceStack> choice(String name, E[] values,
                                                                                    BiFunction<SimPlayer, E, String> action) {
        LiteralArgumentBuilder<CommandSourceStack> command = Commands.literal(name);
        for (E value : values) {
            command.then(Commands.literal(value.name().toLowerCase(Locale.ROOT)).executes(c -> reply(c, s -> action.apply(s, value))));
        }
        return command;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> number(String name, int min, int max,
                                                                     BiFunction<SimPlayer, Integer, String> action) {
        return Commands.literal(name).then(Commands.argument("value", IntegerArgumentType.integer(min, max))
            .executes(c -> reply(c, s -> action.apply(s, IntegerArgumentType.getInteger(c, "value")))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> chat(String name, BiConsumer<String, String> say) {
        return Commands.literal(name).then(Commands.argument("message", StringArgumentType.greedyString()).executes(c -> {
            say.accept(c.getSource().getPlayerOrException().getGameProfile().name(), StringArgumentType.getString(c, "message"));
            return 1;
        }));
    }

    private static int reply(CommandContext<CommandSourceStack> context, Function<SimPlayer, String> action) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        SimPlayer sim = SimPlayer.of(player);
        String answer = sim == null ? "This world is not the recorded Hub." : action.apply(sim);
        if (answer != null) player.sendSystemMessage(Component.literal("§8[§dsim§8] §7" + answer));
        return 1;
    }
}
