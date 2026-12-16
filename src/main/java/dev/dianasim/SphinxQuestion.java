package dev.dianasim;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * A question of the Sphinx with its three answers in a random order.
 *
 * @param correct the place of the right one, 0 to 2
 */
record SphinxQuestion(String question, List<String> answers, int correct) {
    /** The question, the right answer and the two wrong ones, from the wiki. */
    private static final String[][] QUESTIONS = {
        {"Which of these is NOT a pet?", "Slime", "Sheep", "Slug"},
        {"What type of mob is exclusive to the Fishing Festival?", "Shark", "Snake", "Whale"},
        {"Where is Trevor the Trapper found?", "Mushroom Desert", "The Hub", "The Park"},
        {"Who helps you apply Rod Parts?", "Roddy", "Remi", "Rudy"},
        {"Which type of Gemstone has the lowest Breaking Power?", "Ruby", "Jade", "Topaz"},
        {"Which item rarity comes after Mythic?", "Divine", "Legendary", "Rare"},
        {"How do you obtain the Dark Purple Dye?", "Dark Auction", "Fishing", "The End"},
        {"Who runs the Chocolate Factory?", "Hoppity", "Beppity", "Hipppity"},
        {"How many floors are there in The Catacombs?", "7", "6", "9"},
        {"What is the first type of slayer Maddox offers?", "Zombie", "Enderman", "Spider"},
        {"What item do you use to kill Pests?", "Vacuum", "Axe", "Hoe"},
        {"Who owns the Gold Essence Shop?", "Marigold", "Gemma", "King Midas"},
        {"Which of these is NOT a type of Gemstone?", "Prismite", "Amethyst", "Peridot"},
        {"What does Junker Joel collect?", "Junk", "Dyes", "Pests"},
        {"Where is the Titanoboa found?", "Backwater Bayou", "Spider's Den", "The Park"},
    };

    static SphinxQuestion random(Random random) {
        String[] picked = QUESTIONS[random.nextInt(QUESTIONS.length)];
        List<String> answers = new ArrayList<>(List.of(picked[1], picked[2], picked[3]));
        Collections.shuffle(answers, random);
        return new SphinxQuestion(picked[0], List.copyOf(answers), answers.indexOf(picked[1]));
    }

    List<String> lines() {
        return List.of("", "§e§lQuestion", "§f" + question, "",
            "§7   A) §f" + answers.get(0), "§7   B) §f" + answers.get(1), "§7   C) §f" + answers.get(2));
    }
}
