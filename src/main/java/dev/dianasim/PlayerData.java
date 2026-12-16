package dev.dianasim;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

/**
 * A player's loadout, Bestiary kills, Crown coins and purse, kept over a restart in {@code dianasim-players/<uuid>.json}
 * next to the server, so deleting {@code run/world} for a fresh Hub keeps them. Anything a file doesn't have, or no
 * longer knows, keeps its default. Burrows, chains and mobs are not kept: they start fresh, as after a lobby swap.
 */
final class PlayerData {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String FOLDER = "dianasim-players";

    private PlayerData() {}

    static Path file(Path serverDirectory, UUID player) {
        return serverDirectory.resolve(FOLDER).resolve(player + ".json");
    }

    static void save(Path file, Loadout loadout, long purse) {
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, GSON.toJson(toJson(loadout, purse)), StandardCharsets.UTF_8);
        } catch (IOException e) {
            DianaSim.LOGGER.warn("Could not save {}", file, e);
        }
    }

    /** The purse, or -1 without a file. The loadout is filled in. */
    static long load(Path file, Loadout loadout) {
        if (!Files.exists(file)) return -1;
        try {
            return fromJson(JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject(), loadout);
        } catch (IOException | RuntimeException e) {
            DianaSim.LOGGER.warn("Could not read {}, starting with the defaults", file, e);
            return -1;
        }
    }

    static JsonObject toJson(Loadout loadout, long purse) {
        JsonObject json = new JsonObject();
        json.addProperty("purse", purse);
        JsonArray pets = new JsonArray();
        for (Pet pet : loadout.pets) {
            JsonObject one = new JsonObject();
            one.addProperty("type", pet.type().name());
            one.addProperty("rarity", pet.rarity().name());
            one.addProperty("level", pet.level());
            if (pet.held() != null) one.addProperty("held", pet.held().name());
            one.addProperty("uuid", pet.uuid().toString());
            pets.add(one);
        }
        json.add("pets", pets);
        if (loadout.pet != null) json.addProperty("pet", loadout.pet.uuid().toString());
        JsonArray rules = new JsonArray();
        for (Autopet.Rule rule : loadout.rules) {
            JsonObject one = new JsonObject();
            one.addProperty("trigger", rule.trigger().name());
            one.addProperty("pet", rule.pet().toString());
            if (rule.except() != null) one.addProperty("except", rule.except().name());
            one.addProperty("enabled", rule.enabled());
            rules.add(one);
        }
        json.add("autopet", rules);
        json.addProperty("spade", loadout.spade.name());
        json.addProperty("erudite", loadout.erudite);
        json.addProperty("tracking", loadout.tracking);
        json.addProperty("magicFind", loadout.magicFind);
        json.addProperty("charmChance", loadout.charmChance);
        json.addProperty("sacks", loadout.sacks);
        json.addProperty("compactor", loadout.compactor);
        json.addProperty("damageMultiplier", loadout.damageMultiplier);
        json.addProperty("taming", loadout.taming);
        json.addProperty("crimsonTier", loadout.crimsonTier.name());
        json.addProperty("crownCoins", loadout.crownCoins);
        json.addProperty("godPotion", loadout.godPotion);
        json.add("profile", map(loadout.profile));
        json.add("shards", map(loadout.shards));
        json.add("kills", map(loadout.kills));
        JsonObject gear = new JsonObject();
        loadout.gear.forEach((slot, piece) -> gear.addProperty(slot.name(), piece.name()));
        json.add("gear", gear);
        return json;
    }

    static long fromJson(JsonObject json, Loadout loadout) {
        readPets(json, loadout);
        loadout.spade = named(json, "spade", Spade::valueOf, loadout.spade);
        loadout.erudite = choose(json, "erudite", JsonElement::getAsBoolean, loadout.erudite);
        loadout.tracking = choose(json, "tracking", JsonElement::getAsInt, loadout.tracking);
        loadout.magicFind = choose(json, "magicFind", JsonElement::getAsInt, loadout.magicFind);
        loadout.charmChance = choose(json, "charmChance", JsonElement::getAsInt, loadout.charmChance);
        loadout.sacks = choose(json, "sacks", JsonElement::getAsBoolean, loadout.sacks);
        loadout.compactor = choose(json, "compactor", JsonElement::getAsBoolean, loadout.compactor);
        loadout.damageMultiplier = choose(json, "damageMultiplier", JsonElement::getAsDouble, loadout.damageMultiplier);
        loadout.taming = choose(json, "taming", JsonElement::getAsInt, loadout.taming);
        loadout.crimsonTier = named(json, "crimsonTier", Gear.CrimsonTier::valueOf, loadout.crimsonTier);
        loadout.crownCoins = choose(json, "crownCoins", JsonElement::getAsLong, loadout.crownCoins);
        loadout.godPotion = choose(json, "godPotion", JsonElement::getAsBoolean, loadout.godPotion);
        read(json, "profile", Stat::valueOf, JsonElement::getAsDouble, loadout.profile);
        if (json.has("shards")) loadout.shards.clear();
        read(json, "shards", Shard::valueOf, JsonElement::getAsInt, loadout.shards);
        read(json, "kills", SimMob.Kind::valueOf, JsonElement::getAsInt, loadout.kills);
        if (json.has("gear")) {
            loadout.gear.clear();
            read(json, "gear", Gear.Slot::valueOf, element -> Gear.valueOf(element.getAsString()), loadout.gear);
        }
        return choose(json, "purse", JsonElement::getAsLong, -1L);
    }

    /**
     * The pets, the summoned one and the Autopet rules. A file from before pets has "griffin" and "fourEyedFish"
     * instead: then the default Griffins keep or lose their fish, and the Griffin of that rarity is out.
     */
    private static void readPets(JsonObject json, Loadout loadout) {
        if (!json.has("pets")) {
            boolean fish = choose(json, "fourEyedFish", JsonElement::getAsBoolean, true);
            loadout.pets.replaceAll(pet -> pet.holding(fish ? Pet.Held.FOUR_EYED_FISH : null));
            Griffin griffin = named(json, "griffin", Griffin::valueOf, loadout.griffin);
            Pet.Rarity rarity = Pet.Rarity.of(griffin);
            loadout.summon(loadout.pets.stream().filter(pet -> pet.rarity() == rarity).findFirst().orElse(null));
            return;
        }
        loadout.pets.clear();
        loadout.rules.clear();
        for (JsonElement element : json.getAsJsonArray("pets")) {
            try {
                JsonObject one = element.getAsJsonObject();
                Pet.Held held = one.has("held") ? Pet.Held.valueOf(one.get("held").getAsString()) : null;
                loadout.pets.add(new Pet(Pet.Type.valueOf(one.get("type").getAsString()), Pet.Rarity.valueOf(one.get("rarity").getAsString()),
                    one.get("level").getAsInt(), held, UUID.fromString(one.get("uuid").getAsString())));
            } catch (RuntimeException e) {
                DianaSim.LOGGER.warn("Skipped a pet in a player's file: {}", element);
            }
        }
        loadout.summon(choose(json, "pet", element -> loadout.owned(UUID.fromString(element.getAsString())), null));
        if (!json.has("autopet")) return;
        for (JsonElement element : json.getAsJsonArray("autopet")) {
            try {
                JsonObject one = element.getAsJsonObject();
                Pet.Type except = one.has("except") ? Pet.Type.valueOf(one.get("except").getAsString()) : null;
                loadout.rules.add(new Autopet.Rule(Autopet.Trigger.valueOf(one.get("trigger").getAsString()),
                    UUID.fromString(one.get("pet").getAsString()), except, one.get("enabled").getAsBoolean()));
            } catch (RuntimeException e) {
                DianaSim.LOGGER.warn("Skipped an Autopet rule in a player's file: {}", element);
            }
        }
    }

    private static JsonObject map(Map<? extends Enum<?>, ? extends Number> values) {
        JsonObject json = new JsonObject();
        values.forEach((key, value) -> json.addProperty(key.name(), value));
        return json;
    }

    /** Each entry it can read; one with a name that no longer exists is skipped. */
    private static <K, V> void read(JsonObject json, String name, Function<String, K> key, Function<JsonElement, V> value, Map<K, V> into) {
        if (!json.has(name)) return;
        for (Map.Entry<String, JsonElement> entry : json.getAsJsonObject(name).entrySet()) {
            try {
                into.put(key.apply(entry.getKey().toUpperCase(Locale.ROOT)), value.apply(entry.getValue()));
            } catch (RuntimeException e) {
                DianaSim.LOGGER.warn("Skipped {} {} in a player's file", name, entry.getKey());
            }
        }
    }

    private static <T> T choose(JsonObject json, String name, Function<JsonElement, T> read, T otherwise) {
        if (!json.has(name)) return otherwise;
        try {
            return read.apply(json.get(name));
        } catch (RuntimeException e) {
            DianaSim.LOGGER.warn("Skipped {} in a player's file", name);
            return otherwise;
        }
    }

    private static <T> T named(JsonObject json, String name, StringParser<T> parse, T otherwise) {
        return choose(json, name, element -> parse.parse(element.getAsString()), otherwise);
    }

    /** {@code Griffin::valueOf} and the like. */
    @FunctionalInterface
    interface StringParser<T> {
        T parse(String text);
    }
}
