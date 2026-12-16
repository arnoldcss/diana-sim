package dev.dianasim.test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.lwjgl.glfw.GLFW;

/**
 * Screenshots of SBO features for pull requests, whichever of them the SBO jar has: the HUD editor helpers, the
 * Burrow Rate tracker, the OBS Replay Buffer settings. Only with {@code -Ponly=PrShotsTest -Psbo=... -Psize=1920x1080}.
 * Next to each screenshot a .txt file has the GUI scale and the bounds of the overlays, for cropping.
 */
public class PrShotsTest extends ChainTest {
    static final int GUI_SCALE = 3;
    static final float HUB_YAW = 180;
    static final float HUB_PITCH = 5;

    @Override
    public void runTest(ClientGameTestContext testContext) {
        if (!getClass().getSimpleName().equals(System.getProperty("dianasim.only"))) return;
        super.runTest(testContext);
    }

    @Override
    void checks() {
        check(Sbo.PRESENT, "PrShotsTest needs -Psbo");
        context.waitFor(mc -> mc.gui.screen() == null, 1200);
        onClient(mc -> {
            mc.options.guiScale().set(GUI_SCALE);
            mc.resizeGui();
        });
        // No "New tracker look!" notice in the trackers
        onClient(mc -> {
            invoke(sboData(), "setTrackerLookAnswered", true);
            // Laid out again without the notice
            invoke(instance("net.sbo.mod.settings.categories.Trackers"), "onTrackerLookChanged");
        });
        setTrackers(false);

        if (has("net.sbo.mod.overlays.BurrowRate")) burrowRate();
        else {
            boolean helpers = has("net.sbo.mod.utils.overlay.HudSnap");
            editor(helpers ? "new" : "old");
            if (has("net.sbo.mod.utils.obs.ObsReplayBuffer")) obs();
        }
    }

    private void editor(String which) {
        // The Hub behind the editor, not the sky over the test world's spawn
        command("warp hub");
        context.waitTicks(60);
        onClient(mc -> {
            mc.player.setYRot(HUB_YAW);
            mc.player.setXRot(HUB_PITCH);
            if (which.equals("new")) invoke(sboData(), "setHudEditorBlur", true);
        });
        context.waitTicks(20);
        setTrackers(true);
        context.setScreen(() -> (Screen) create("net.sbo.mod.utils.overlay.OverlayEditScreen"));
        context.waitTicks(30);
        onClient(mc -> layOut(Map.of(
            "Diana MagicFind", new float[] {12, 12},
            "Diana Loot", new float[] {440, 12},
            "Diana Stats", new float[] {440, 100},
            "Diana Mobs", new float[] {12, 120},
            "mythosMobHp", new float[] {175, 20},
            "noShuriken", new float[] {250, 110})));
        context.waitTicks(10);

        // Select the mobs tracker
        float[] mobs = fromClient(mc -> bounds("Diana Mobs"));
        double cx = (mobs[0] + mobs[2] / 2) * GUI_SCALE;
        double cy = (mobs[1] + mobs[3] / 2) * GUI_SCALE;
        var input = context.getInput();
        input.setCursorPos(cx, cy);
        context.waitTicks(2);
        input.pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        // Off the element, so its hover shade doesn't show
        input.setCursorPos(cx, 340 * GUI_SCALE);
        context.waitTicks(5);
        shot("editor-" + which + "-selected");

        if (!which.equals("new")) {
            context.setScreen(() -> null);
            return;
        }
        // Drag it a bit next to the screen's centre and the magic find tracker's left edge: it snaps with guide lines
        input.setCursorPos(cx, cy);
        context.waitTicks(2);
        input.holdMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        context.waitTicks(2);
        double toX = (12 + 2 + mobs[2] / 2) * GUI_SCALE;
        double toY = (180 + 2) * GUI_SCALE;
        for (int i = 1; i <= 10; i++) {
            input.setCursorPos(cx + (toX - cx) * i / 10, cy + (toY - cy) * i / 10);
            context.waitTick();
        }
        context.waitTicks(3);
        shot("editor-new-snapping");
        input.releaseMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        input.setCursorPos(cx, 340 * GUI_SCALE);
        context.waitTicks(3);

        input.pressKey(GLFW.GLFW_KEY_G);
        context.waitTicks(3);
        shot("editor-new-grid");
        input.pressKey(GLFW.GLFW_KEY_G);
        input.pressKey(GLFW.GLFW_KEY_H);
        context.waitTicks(3);
        shot("editor-new-help");
        input.pressKey(GLFW.GLFW_KEY_H);
        context.setScreen(() -> null);
        context.waitTicks(5);
    }

    /** The trackers shown in the editor screenshots, all on or all off. */
    void setTrackers(boolean on) {
        onClient(mc -> {
            Object trackers = instance("net.sbo.mod.settings.categories.Trackers");
            Object mode = enumValue("net.sbo.mod.settings.categories.Trackers$TrackerMode", on ? "EVENT" : "OFF");
            invoke(trackers, "setLootTracker", mode);
            invoke(trackers, "setMobTracker", enumValue("net.sbo.mod.settings.categories.Trackers$TrackerMode", on ? "TOTAL" : "OFF"));
            invoke(trackers, "setStatsTracker", on);
            invoke(trackers, "setMagicFindTracker", on);
            Object rareMobs = instance("net.sbo.mod.settings.categories.RareMobs");
            invoke(rareMobs, "setNoShurikenOverlay", on);
            invoke(rareMobs, "setMythosMobHp", on);
        });
    }

    private void burrowRate() {
        onClient(mc -> {
            invoke(instance("net.sbo.mod.settings.categories.Trackers"), "setBurrowRateTracker", true);
            // The pace of the event it compares with, when the event record has none: 5200 burrows in 10 hours
            Object items = invoke(Class.forName("net.sbo.mod.utils.data.DataManager").getField("dianaTrackerMayorData").get(null), "getItems");
            invoke(items, "setTOTAL_BURROWS", 5200);
            invoke(items, "setTIME", 10 * 3_600_000L);
            // 15 minutes of digging, getting faster, the running minute just started
            int[] perMinute = {8, 9, 9, 10, 8, 10, 11, 9, 10, 11, 12, 10, 11, 12, 3};
            Object rate = instance("net.sbo.mod.overlays.BurrowRate");
            Method onTracked = method(rate.getClass(), "onTracked", int.class, long.class);
            long minute = 60_000L;
            long start = System.currentTimeMillis() - (perMinute.length - 1) * minute - 20_000L;
            for (int m = 0; m < perMinute.length; m++) {
                // The running minute is 20 s old, the others full
                long length = m == perMinute.length - 1 ? 20_000L : minute;
                for (int b = 0; b < perMinute[m]; b++) {
                    onTracked.invoke(rate, 1, start + m * minute + (b + 1) * length / (perMinute[m] + 1));
                }
            }
            for (var element : overlays()) {
                if (name(element).equals("Burrow Rate")) {
                    invoke(element, "setX", 12f);
                    invoke(element, "setY", 60f);
                }
            }
            runningTimer();
        });
        context.waitTicks(30);
        onClient(mc -> runningTimer());
        shot("burrow-rate");

        onClient(mc -> {
            Object trackers = instance("net.sbo.mod.settings.categories.Trackers");
            Class<?> look = Class.forName("net.sbo.mod.settings.categories.Trackers$TrackerLook");
            @SuppressWarnings({"unchecked", "rawtypes"})
            EnumSet legacy = EnumSet.copyOf((Collection) invoke(trackers, "getLegacyTrackers"));
            if (legacy.isEmpty()) legacy = EnumSet.noneOf((Class) look);
            legacy.add(enumValue(look.getName(), "BURROW_RATE"));
            invoke(trackers, "setLegacyTrackers", legacy);
            runningTimer();
        });
        context.waitTicks(30);
        onClient(mc -> runningTimer());
        shot("burrow-rate-legacy");
    }

    /** Something was tracked just now, so the Diana timer runs and the tracker isn't Paused. */
    private static void runningTimer() throws ReflectiveOperationException {
        Object timers = instance("net.sbo.mod.utils.SboTimerManager");
        method(timers.getClass(), "updateAllActivity").invoke(timers);
    }

    private void obs() {
        onClient(mc -> {
            Object drops = instance("net.sbo.mod.settings.categories.Drops");
            invoke(drops, "setObsEnabled", true);
            invoke(drops, "setObsFollowTracker", true);
        });
        command("sbosettings Replay Buffer");
        context.waitTicks(60);
        shot("obs-settings");
        context.setScreen(() -> null);
        context.waitTicks(5);
        // OBS isn't running here: the test command says so in chat
        setTrackers(false);
        command("sbotestobsclip");
        context.waitTicks(100);
        shot("obs-not-running");
    }

    /** Code on the client that may throw: reflection errors fail the test. */
    interface ClientCode<T> {
        T run(Minecraft mc) throws Exception;
    }

    interface ClientAction {
        void run(Minecraft mc) throws Exception;
    }

    void onClient(ClientAction action) {
        context.runOnClient(mc -> {
            try {
                action.run(mc);
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
    }

    <T> T fromClient(ClientCode<T> code) {
        return context.computeOnClient(mc -> {
            try {
                return code.run(mc);
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
    }

    void shot(String name) {
        Path path = context.takeScreenshot(name);
        String bounds = fromClient(mc -> {
            StringBuilder out = new StringBuilder("guiScale " + mc.getWindow().getGuiScale() + "\n");
            for (var element : overlays()) {
                if (!(boolean) invoke(element, "checkCondition")) continue;
                float[] b = bounds(element);
                out.append(name(element)).append(' ').append(b[0]).append(' ').append(b[1]).append(' ')
                    .append(b[2]).append(' ').append(b[3]).append('\n');
            }
            return out.toString();
        });
        try {
            Files.writeString(path.resolveSibling(path.getFileName().toString().replace(".png", ".txt")), bounds);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static void layOut(Map<String, float[]> places) throws ReflectiveOperationException {
        for (var element : overlays()) {
            float[] at = places.get(name(element));
            if (at == null) continue;
            invoke(element, "setX", at[0]);
            invoke(element, "setY", at[1]);
            if (name(element).equals("noShuriken")) invoke(element, "setScale", 2.3f);
        }
    }

    static List<Object> overlays() throws ReflectiveOperationException {
        return new ArrayList<>((List<?>) invoke(instance("net.sbo.mod.utils.overlay.OverlayManager"), "getOverlays"));
    }

    static String name(Object element) throws ReflectiveOperationException {
        return (String) invoke(element, "getName");
    }

    /** Left, top, width, height in GUI px of the shown element called [name]. */
    static float[] bounds(String name) throws ReflectiveOperationException {
        for (var element : overlays()) {
            if (name(element).equals(name) && (boolean) invoke(element, "checkCondition")) return bounds(element);
        }
        throw new AssertionError(name + " is not shown");
    }

    static float[] bounds(Object element) throws ReflectiveOperationException {
        return new float[] {(float) invoke(element, "getBaseX"), (float) invoke(element, "getBaseY"),
            (float) invoke(element, "getDrawnWidth"), (float) invoke(element, "getDrawnHeight")};
    }

    static Object sboData() throws ReflectiveOperationException {
        return Class.forName("net.sbo.mod.utils.data.DataManager").getField("sboData").get(null);
    }

    static boolean has(String name) {
        try {
            Class.forName(name);
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }

    static Object instance(String kotlinObject) throws ReflectiveOperationException {
        return Class.forName(kotlinObject).getField("INSTANCE").get(null);
    }

    static Object create(String name) {
        try {
            return Class.forName(name).getConstructor().newInstance();
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Enum<?> enumValue(String enumClass, String name) throws ClassNotFoundException {
        return Enum.valueOf((Class) Class.forName(enumClass), name);
    }

    /** The public method [name] that takes [args], or the internal one Kotlin renamed to name$module. */
    static Object invoke(Object target, String name, Object... args) throws ReflectiveOperationException {
        for (Class<?> c = target.getClass(); c != null; c = c.getSuperclass()) {
            for (Method m : c.getDeclaredMethods()) {
                if ((m.getName().equals(name) || m.getName().startsWith(name + "$")) && m.getParameterCount() == args.length
                    && !m.getName().endsWith("$default") && fits(m.getParameterTypes(), args)) {
                    m.setAccessible(true);
                    return m.invoke(target, args);
                }
            }
        }
        throw new NoSuchMethodException(target.getClass().getName() + "." + name);
    }

    private static Method method(Class<?> c, String name, Class<?>... types) throws NoSuchMethodException {
        for (Method m : c.getDeclaredMethods()) {
            if ((m.getName().equals(name) || m.getName().startsWith(name + "$")) && !m.getName().endsWith("$default")
                && Arrays.equals(m.getParameterTypes(), types)) {
                m.setAccessible(true);
                return m;
            }
        }
        throw new NoSuchMethodException(c.getName() + "." + name);
    }

    private static boolean fits(Class<?>[] types, Object[] args) {
        for (int i = 0; i < types.length; i++) {
            if (args[i] == null) continue;
            Class<?> t = types[i].isPrimitive() ? boxed(types[i]) : types[i];
            if (!t.isInstance(args[i])) return false;
        }
        return true;
    }

    private static Class<?> boxed(Class<?> primitive) {
        if (primitive == int.class) return Integer.class;
        if (primitive == long.class) return Long.class;
        if (primitive == float.class) return Float.class;
        if (primitive == double.class) return Double.class;
        if (primitive == boolean.class) return Boolean.class;
        return primitive;
    }
}
