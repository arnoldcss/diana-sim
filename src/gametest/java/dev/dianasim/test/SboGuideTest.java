package dev.dianasim.test;

import dev.dianasim.SimPlayer;
import dev.dianasim.SkyblockMenu;
import java.util.List;
import java.util.Locale;

/**
 * Whether SBO's Diana guide reads the simulator's /stats and /bestiary menus. Needs {@code -Psbo}. Apart from
 * {@link SboTest}, which needs SBO's dev branch: this one also runs with a released SBO.
 */
public class SboGuideTest extends ChainTest {
    @Override
    void checks() {
        if (!Sbo.PRESENT) return;
        context.waitFor(mc -> mc.gui.screen() == null, 1200);
        // SBO keeps what it reads per profile, and knows the profile from these lines.
        command("sim profile");
        context.waitTicks(20);
        guideMenus();
    }

    /** The menus SBO's Diana guide reads: it has to get the simulator's numbers out of them. */
    private void guideMenus() {
        for (var page : List.of(SkyblockMenu.Page.STATS, SkyblockMenu.Page.MAGIC_FIND_FLAT, SkyblockMenu.Page.TRACKING_FLAT,
            SkyblockMenu.Page.MYTHOLOGICAL)) {
            onServer(player -> {
                SimPlayer.of(player).openMenu(page);
                return true;
            });
            // SBO reads half a second after a menu opens.
            context.waitTicks(25);
            context.takeScreenshot("menu-" + page.name().toLowerCase(Locale.ROOT));
            onServer(player -> {
                player.closeContainer();
                return true;
            });
            context.waitTicks(5);
        }
        Double magicFind = context.computeOnClient(mc -> Sbo.statTotal("Magic Find"));
        Double tracking = context.computeOnClient(mc -> Sbo.statTotal("Tracking"));
        check(magicFind != null && magicFind == 235 && tracking != null && tracking == 50, "SBO read Magic Find " + magicFind
            + ", Tracking " + tracking);
        var tiers = context.computeOnClient(mc -> Sbo.bestiaryTiers());
        check(tiers.size() == 12 && tiers.get("Sphinx") == 20 && tiers.get("King Minos") == 15 && tiers.get("Siamese Lynx") == 20,
            "SBO read the Bestiary as " + tiers);
    }
}
