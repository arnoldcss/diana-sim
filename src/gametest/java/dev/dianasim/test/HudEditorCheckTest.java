package dev.dianasim.test;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.util.FormattedCharSequence;
import org.lwjgl.glfw.GLFW;

/**
 * Checks the fixes to SBO's HUD editor helpers in a real client, with screenshots of the overlays at several scales.
 * Only with {@code -Ponly=HudEditorCheckTest -Psbo=... -Psize=1920x1080}.
 */
public class HudEditorCheckTest extends PrShotsTest {
    private static final String EDITOR = "net.sbo.mod.utils.overlay.OverlayEditScreen";

    @Override
    void checks() {
        check(Sbo.PRESENT, "HudEditorCheckTest needs -Psbo");
        context.waitFor(mc -> mc.gui.screen() == null, 1200);
        onClient(mc -> {
            mc.options.guiScale().set(GUI_SCALE);
            mc.resizeGui();
            invoke(sboData(), "setTrackerLookAnswered", true);
            invoke(instance("net.sbo.mod.settings.categories.Trackers"), "onTrackerLookChanged");
            invoke(sboData(), "setHudEditorGrid", false);
            invoke(sboData(), "setHudEditorSnap", true);
            invoke(sboData(), "setHudEditorBlur", true);
        });
        command("warp hub");
        context.waitTicks(60);
        onClient(mc -> {
            mc.player.setYRot(HUB_YAW);
            mc.player.setXRot(HUB_PITCH);
        });
        setTrackers(true);
        context.waitTicks(20);
        onClient(mc -> layOut(Map.of(
            "Diana MagicFind", new float[] {12, 12},
            "Diana Loot", new float[] {440, 12},
            "Diana Stats", new float[] {440, 100},
            "Diana Mobs", new float[] {12, 120},
            "mythosMobHp", new float[] {175, 20},
            "noShuriken", new float[] {250, 110})));

        // Overlay.kt draws at floored positions with a fractional translate: every overlay in play, at odd scales
        for (float scale : new float[] {0.5f, 1.3f, 3f}) {
            onClient(mc -> {
                for (String name : List.of("Diana Loot", "Diana Mobs", "Diana MagicFind")) {
                    Object element = element(name);
                    invoke(element, "setScale", scale);
                    invoke(element, "clampPosition");
                }
            });
            context.waitTicks(10);
            shot("play-scale-" + scale);
        }
        onClient(mc -> {
            for (String name : List.of("Diana Loot", "Diana Mobs", "Diana MagicFind")) {
                invoke(element(name), "setScale", 1f);
                invoke(element(name), "clampPosition");
            }
        });

        context.setScreen(() -> (Screen) create(EDITOR));
        context.waitTicks(30);
        var input = context.getInput();
        input.setCursorPos(320 * GUI_SCALE, 340 * GUI_SCALE);

        // The right-aligned controls line is measured again after every toggle
        checkControls("at open");
        for (int key : new int[] {GLFW.GLFW_KEY_G, GLFW.GLFW_KEY_S, GLFW.GLFW_KEY_B}) {
            input.pressKey(key);
            context.waitTicks(3);
            checkControls("after the first press of " + GLFW.glfwGetKeyName(key, 0));
            if (key == GLFW.GLFW_KEY_G) shot("controls-grid-on");
            input.pressKey(key);
            context.waitTicks(3);
            checkControls("after the second press of " + GLFW.glfwGetKeyName(key, 0));
        }
        shot("controls-all-back");

        // Hover shade at a fractional scale
        onClient(mc -> {
            invoke(element("Diana Loot"), "setScale", 1.3f);
            invoke(element("Diana Loot"), "clampPosition");
        });
        context.waitTicks(3);
        float[] loot = fromClient(mc -> bounds("Diana Loot"));
        input.setCursorPos((loot[0] + loot[2] / 2) * GUI_SCALE, (loot[1] + loot[3] / 2) * GUI_SCALE);
        context.waitTicks(3);
        shot("editor-hover-1.3");
        onClient(mc -> {
            invoke(element("Diana Loot"), "setScale", 1f);
            invoke(element("Diana Loot"), "clampPosition");
        });

        // Overlapping overlays: a click picks the one drawn on top, the later one in the list
        float[] lootAt = fromClient(mc -> bounds("Diana Loot"));
        onClient(mc -> {
            invoke(element("Diana Stats"), "setX", lootAt[0] - 20f);
            invoke(element("Diana Stats"), "setY", lootAt[1] + 6f);
        });
        context.waitTicks(3);
        float[] stats = fromClient(mc -> bounds("Diana Stats"));
        loot = fromClient(mc -> bounds("Diana Loot"));
        System.out.println("[HudEditorCheck] loot " + Arrays.toString(loot) + " stats " + Arrays.toString(stats));
        float ox = Math.max(stats[0], loot[0]) + 3;
        float oy = Math.max(stats[1], loot[1]) + 3;
        check(ox < Math.min(stats[0] + stats[2], loot[0] + loot[2]) && oy < Math.min(stats[1] + stats[3], loot[1] + loot[3]),
            "Diana Loot and Diana Stats overlap");
        input.setCursorPos(ox * GUI_SCALE, oy * GUI_SCALE);
        context.waitTicks(2);
        input.pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        context.waitTicks(3);
        String top = fromClient(mc -> {
            String last = null;
            for (Object element : overlays()) {
                String name = name(element);
                if ((name.equals("Diana Loot") || name.equals("Diana Stats")) && (boolean) invoke(element, "checkCondition")) last = name;
            }
            return last;
        });
        String picked = fromClient(mc -> name(field(mc.gui.screen(), "selectedOverlay")));
        System.out.println("[HudEditorCheck] overlap: picked " + picked + ", drawn on top " + top);
        check(picked.equals(top), "the click in the overlap picked " + picked + ", not " + top + " on top");
        shot("overlap-picked");
        onClient(mc -> {
            invoke(element("Diana Stats"), "setX", 440f);
            invoke(element("Diana Stats"), "setY", 100f);
        });

        // Dragged against the right edge: snapped past it, kept on the screen, the guide stays as its end is on the edge
        float[] mf = fromClient(mc -> bounds("Diana MagicFind"));
        dragFromTo(mf[0] + 2, mf[1] + 2, 640 - 1, mf[1] + 2);
        float[] guide = guides();
        mf = fromClient(mc -> bounds("Diana MagicFind"));
        System.out.println("[HudEditorCheck] right edge: guideX " + guide[0] + ", end " + (mf[0] + mf[2]));
        check(guide[0] == 640f, "the guide at the right edge is shown, got " + guide[0]);
        checkGuidesTouch("right edge");
        shot("guide-right-edge");
        input.releaseMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        context.waitTicks(3);

        // Wider than half the screen, its end pulled onto the center line: kept on the screen it leaves the line
        onClient(mc -> {
            invoke(element("Diana Loot"), "setScale", 3f);
            invoke(element("Diana Loot"), "clampPosition");
        });
        context.waitTicks(3);
        loot = fromClient(mc -> bounds("Diana Loot"));
        System.out.println("[HudEditorCheck] wide loot " + loot[0] + " " + loot[1] + " " + loot[2] + " " + loot[3]);
        if (loot[2] > 330) {
            float grab = loot[2] - 320 + 5;
            dragFromTo(loot[0] + grab, loot[1] + 4, 5, loot[1] + 4);
            guide = guides();
            loot = fromClient(mc -> bounds("Diana Loot"));
            System.out.println("[HudEditorCheck] off the line: guideX " + guide[0] + ", start " + loot[0] + ", width " + loot[2]);
            checkGuidesTouch("wide overlay");
            shot("guide-wide-clamped");
            input.releaseMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
            context.waitTicks(3);
        } else {
            System.out.println("[HudEditorCheck] Diana Loot at scale 3 is only " + loot[2] + " wide, wide case skipped");
        }
        onClient(mc -> {
            invoke(element("Diana Loot"), "setScale", 1f);
            invoke(element("Diana Loot"), "clampPosition");
        });

        context.setScreen(() -> null);
        context.waitTicks(5);
    }

    private void dragFromTo(float fromX, float fromY, float toX, float toY) {
        var input = context.getInput();
        input.setCursorPos(fromX * GUI_SCALE, fromY * GUI_SCALE);
        context.waitTicks(2);
        input.holdMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        context.waitTicks(2);
        for (int i = 1; i <= 10; i++) {
            input.setCursorPos((fromX + (toX - fromX) * i / 10) * GUI_SCALE, (fromY + (toY - fromY) * i / 10) * GUI_SCALE);
            context.waitTick();
        }
        context.waitTicks(3);
    }

    /** guideX, guideY of the editor, NaN for none. */
    private float[] guides() {
        return fromClient(mc -> {
            Float x = (Float) field(mc.gui.screen(), "guideX");
            Float y = (Float) field(mc.gui.screen(), "guideY");
            return new float[] {x == null ? Float.NaN : x, y == null ? Float.NaN : y};
        });
    }

    /** A shown guide lies on the start, center or end of the selected overlay. */
    private void checkGuidesTouch(String when) {
        String problem = fromClient(mc -> {
            Object screen = mc.gui.screen();
            Object selected = field(screen, "selectedOverlay");
            float[] b = bounds(selected);
            Float x = (Float) field(screen, "guideX");
            Float y = (Float) field(screen, "guideY");
            if (x != null && !touches(x, b[0], b[2])) return "guideX " + x + " is off " + b[0] + "+" + b[2];
            if (y != null && !touches(y, b[1], b[3])) return "guideY " + y + " is off " + b[1] + "+" + b[3];
            return null;
        });
        check(problem == null, when + ": " + problem);
    }

    private static boolean touches(float line, float start, float size) {
        for (float offset : new float[] {0, size / 2, size}) if (Math.abs(start + offset - line) < 0.01f) return true;
        return false;
    }

    private void checkControls(String when) {
        String problem = fromClient(mc -> {
            Object screen = mc.gui.screen();
            @SuppressWarnings("unchecked")
            List<FormattedCharSequence> controls = (List<FormattedCharSequence>) field(screen, "controls");
            @SuppressWarnings("unchecked")
            List<Integer> widths = (List<Integer>) field(screen, "controlWidths");
            if (widths == null) return "not measured";
            for (int i = 0; i < controls.size(); i++) {
                int real = mc.font.width(controls.get(i));
                if (widths.get(i) != real) return "line " + i + " measured " + widths.get(i) + ", is " + real;
            }
            return null;
        });
        System.out.println("[HudEditorCheck] controls " + when + ": " + (problem == null ? "ok" : problem));
        check(problem == null, "controls " + when + ": " + problem);
    }

    private static Object element(String name) throws ReflectiveOperationException {
        // Some names are used by more than one element, the shown one counts
        Object found = null;
        int count = 0;
        for (Object element : overlays()) {
            if (!name(element).equals(name)) continue;
            count++;
            if ((boolean) invoke(element, "checkCondition")) return element;
            if (found == null) found = element;
        }
        if (found == null) throw new AssertionError(name + " not found");
        return found;
    }

    private static Object field(Object target, String name) throws ReflectiveOperationException {
        Field f = target.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(target);
    }
}
