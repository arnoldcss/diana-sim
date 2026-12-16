package dev.dianasim;

import java.util.Locale;
import java.util.Random;

/** One find, with its chat line. */
record Treasure(String line, long coins) {
    private static final Treasure FEATHER = item("§9Griffin Feather");

    private static final double MYTH_THE_FISH = 0.0001;

    /** From the spade's table [wiki]. King of Greed adds to the coins. */
    static Treasure fromBurrow(Spade spade, double coinFactor, Random random) {
        if (random.nextDouble() < MYTH_THE_FISH) return new Treasure("§6§lRARE DROP! §eYou just dug out §cMyth the Fish§e!", 0);
        int total = spade.feathers + spade.fragments + spade.braided;
        for (int[] coins : spade.coins) total += coins[0];
        int left = random.nextInt(total);
        for (int[] coins : spade.coins) {
            left -= coins[0];
            if (left < 0) return coins(Math.round(coins[1] * coinFactor));
        }
        if (left < spade.braided) return item("§5Braided Griffin Feather");
        return left < spade.braided + spade.fragments ? item("§9Mythos Fragment") : FEATHER;
    }

    /** What the Sphinx gave for the seven right answers in the user's logs: four feathers, 2,500 twice, 5,000 once. */
    static Treasure fromSphinx(Random random) {
        int roll = random.nextInt(7);
        return roll < 4 ? FEATHER : coins(roll < 6 ? 2_500 : 5_000);
    }

    private static Treasure item(String name) {
        return new Treasure("§6§lRARE DROP! §eYou dug out a " + name + "§e!", 0);
    }

    private static Treasure coins(long amount) {
        return new Treasure("§6§lWow! §eYou dug out §6" + String.format(Locale.US, "%,d", amount) + " coins§e!", amount);
    }
}
