package dev.dianasim.test;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Collection;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Asks SkyblockOverhaul what it makes of the simulator, when the test runs with it. */
final class Sbo {
    static final boolean PRESENT = FabricLoader.getInstance().isModLoaded("sbo");

    private static final String RARE_MOBS = "net.sbo.mod.settings.categories.RareMobs";

    private Sbo() {}

    static boolean inHub() {
        return (boolean) call("net.sbo.mod.utils.game.World", "isInHub");
    }

    static boolean inSkyblock() {
        return (boolean) call("net.sbo.mod.utils.game.World", "isInSkyblock");
    }

    static boolean hasSpade() {
        return (boolean) call("net.sbo.mod.diana.DianaState", "getHasSpade");
    }

    /** The text of SBO's waypoint of a type on a block, or null when it has none there. */
    static String waypoint(String type, BlockPos pos) {
        try {
            Object at = Class.forName("net.sbo.mod.utils.math.SboVec").getConstructor(double.class, double.class, double.class)
                .newInstance((double) pos.getX(), (double) pos.getY(), (double) pos.getZ());
            Object waypoint = call("net.sbo.mod.utils.waypoint.WaypointManager", "getWaypointAt", at, type);
            return waypoint == null ? null : (String) waypoint.getClass().getMethod("getText").invoke(waypoint);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("SBO changed", e);
        }
    }

    /** The ids of the name stands Bright Highlight has a box for, also where a wall hides it. */
    static List<Integer> brightMobs() {
        return List.copyOf(brightBodies().keySet());
    }

    /** The id of the mob each of those boxes is around by the id of the name stand, -1 for a box below the stand. */
    static Map<Integer, Integer> brightBodies() {
        Map<Integer, Integer> bodies = new LinkedHashMap<>();
        for (Object shown : (List<?>) highlightField("tracked")) {
            var body = (Entity) field(shown, "body");
            bodies.put(((Entity) field(shown, "stand")).getId(), body == null ? -1 : body.getId());
        }
        return bodies;
    }

    /** How many mobs it knows as yours. */
    static int ownMobs() {
        return ((Collection<?>) highlightField("own")).size();
    }

    /** The mobs with a box that SBO takes for a rare one you dug out, by the id of the body. */
    static List<Integer> ownRareBodies() {
        var own = (Collection<?>) objectField("net.sbo.mod.diana.DianaMobDetect", "ownStandUuids");
        var level = Minecraft.getInstance().level;
        return brightBodies().entrySet().stream().filter(e -> own.contains(level.getEntity(e.getKey()).getUUID()))
            .map(Map.Entry::getValue).toList();
    }

    /** How far each live mob loaded from the last rare spawn, and how long before or after it. */
    static String rareTiming() {
        Object spawn = objectField("net.sbo.mod.diana.DianaMobDetect", "latestRareSpawn");
        if (spawn == null) return "no rare spawn";
        StringBuilder out = new StringBuilder();
        long at = (long) field(spawn, "timeNs");
        Object pos = field(spawn, "pos");
        try {
            for (Object mob : (Collection<?>) call("net.sbo.mod.diana.DianaMobDetect", "getLiveMobs")) {
                var loaded = (Vec3) mob.getClass().getMethod("getLoadPos").invoke(mob);
                double distance = (double) pos.getClass().getMethod("distanceTo", double.class, double.class, double.class)
                    .invoke(pos, loaded.x, loaded.y, loaded.z);
                long delay = ((long) mob.getClass().getMethod("getLoadTimeNs").invoke(mob) - at) / 1_000_000;
                int id = ((Entity) mob.getClass().getMethod("getStand").invoke(mob)).getId();
                out.append(String.format(Locale.ROOT, " stand %d: %.2f blocks, %d ms;", id, distance, delay));
            }
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("SBO changed", e);
        }
        return out.toString();
    }

    private static final String GUIDE = "net.sbo.mod.diana.guide.menus.";

    /** What SBO read from the Mythological Creatures page of the Bestiary: mob name to tier. Empty before a read. */
    static Map<String, Integer> bestiaryTiers() {
        Map<String, Integer> tiers = new TreeMap<>();
        Object mobs = call(GUIDE + "BestiaryReader", "getMobs");
        if (mobs == null) return tiers;
        for (var entry : ((Map<?, ?>) mobs).entrySet()) tiers.put((String) entry.getKey(), (Integer) field(entry.getValue(), "tier"));
        return tiers;
    }

    /** The Magic Find or Tracking total SBO read from the stats menus, or null. */
    static Double statTotal(String stat) {
        Object read = call(GUIDE + "StatsMenuReader", stat.equals("Tracking") ? "getTracking" : "getMagicFind");
        try {
            return (Double) read.getClass().getMethod("getTotal").invoke(read);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("SBO changed", e);
        }
    }

    private static Object highlightField(String name) {
        return objectField("net.sbo.mod.diana.BrightHighlight", name);
    }

    private static Object objectField(String object, String name) {
        try {
            var field = Class.forName(object).getDeclaredField(name);
            field.setAccessible(true);
            return field.get(null);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("SBO changed", e);
        }
    }

    private static Object field(Object of, String name) {
        try {
            var field = of.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return field.get(of);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("SBO changed", e);
        }
    }

    /** What Bright Highlight works with, for a failed check. */
    static String state() {
        StringBuilder out = new StringBuilder();
        try {
            Class<?> type = Class.forName("net.sbo.mod.diana.BrightHighlight");
            for (String name : new String[] {"digs", "own", "tracked"}) {
                var field = type.getDeclaredField(name);
                field.setAccessible(true);
                out.append(' ').append(name).append('=').append(field.get(null));
            }
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("SBO changed", e);
        }
        for (Object mob : (Collection<?>) call("net.sbo.mod.diana.DianaMobDetect", "getLiveMobs")) {
            try {
                out.append(" live=").append(mob.getClass().getMethod("getName").invoke(mob)).append('@').append(mob.getClass().getMethod("getLoadPos").invoke(mob));
            } catch (ReflectiveOperationException e) {
                out.append(" live=?");
            }
        }
        return out.toString();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    static void highlightEverything() {
        try {
            Class mob = Class.forName("net.sbo.mod.diana.BrightMob");
            call("net.sbo.mod.settings.categories.RareMobs", "setBrightMobs", EnumSet.allOf(mob));
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("SBO changed", e);
        }
    }

    /** It covers half of the small test window. */
    static void hideLootTracker() {
        call("net.sbo.mod.settings.categories.Trackers", "setLootTracker", enumValue("net.sbo.mod.settings.categories.Trackers$TrackerMode", "OFF"));
        try {
            Object data = Class.forName("net.sbo.mod.utils.data.DataManager").getField("sboData").get(null);
            data.getClass().getMethod("setTrackerLookAnswered", boolean.class).invoke(data, true);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("SBO changed", e);
        }
    }

    static void showBurrowRate(boolean legacy) {
        call("net.sbo.mod.settings.categories.Trackers", "setBurrowRateTracker", true);
        call("net.sbo.mod.settings.categories.Trackers", "setLegacyTrackers", legacy ? Set.copyOf(List.of(
            enumValue("net.sbo.mod.settings.categories.Trackers$TrackerLook", "BURROW_RATE"))) : Set.of());
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object enumValue(String type, String name) {
        try {
            return Enum.valueOf((Class) Class.forName(type), name);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("SBO changed", e);
        }
    }

    /** Counts burrows as if they were dug at a time, for a history no test could wait for. */
    static void track(int burrows, long atMs) {
        call("net.sbo.mod.partyfinder.EventRecord", "onTracked", burrows, atMs, "MYTHIC");
        call("net.sbo.mod.overlays.BurrowRate", "onTracked", burrows, atMs);
    }

    /** SBO's burrow rate as text, or null while it counts nothing. */
    static String burrowRate() {
        Object recent = call("net.sbo.mod.overlays.BurrowRate", "recentPerHour");
        return recent == null ? null : "recent=" + recent + " event=" + call("net.sbo.mod.overlays.BurrowRate", "eventPerHour");
    }

    static void highlight(String style, String tracers) {
        call(RARE_MOBS, "setBrightStyle", enumValue("net.sbo.mod.diana.BrightStyle", style));
        call(RARE_MOBS, "setBrightTracers", enumValue("net.sbo.mod.diana.BrightTracers", tracers));
    }

    /** The settings with the panel of Bright Highlight. */
    static void openHighlightSettings() {
        Object shown = call("net.sbo.mod.guis.HubGui", "openSetting", "brightMobs", nothing());
        if (!(boolean) shown) throw new AssertionError("no such setting");
    }

    /** A Kotlin function that does nothing, the test compiles without Kotlin. */
    private static Object nothing() {
        try {
            Object unit = Class.forName("kotlin.Unit").getField("INSTANCE").get(null);
            Class<?> function = Class.forName("kotlin.jvm.functions.Function0");
            return Proxy.newProxyInstance(function.getClassLoader(), new Class<?>[] {function}, (proxy, method, arguments) -> unit);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("no Kotlin", e);
        }
    }

    private static Object call(String object, String name, Object... arguments) {
        try {
            Class<?> type = Class.forName(object);
            for (Method method : type.getMethods()) {
                // Kotlin adds the module to the name of an internal function.
                boolean named = method.getName().equals(name) || method.getName().startsWith(name + "$");
                if (named && !method.isSynthetic() && method.getParameterCount() == arguments.length) {
                    return method.invoke(type.getField("INSTANCE").get(null), arguments);
                }
            }
            throw new AssertionError("SBO has no " + object + "." + name);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("SBO changed", e);
        }
    }
}
