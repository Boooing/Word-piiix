package com.boooing.wordpiiix;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Règles du duel, sans dépendance Android. Le sac contient exactement les lettres des cases vides :
 * toute lettre en main a donc toujours au moins une place correcte.
 */
final class Match {
    static final int NONE = 0, ME = 1, AI = 2, HAND = 5;

    static final class Move {
        final int x, y;
        final char letter;
        Move(int x, int y, char letter) { this.x = x; this.y = y; this.letter = letter; }
    }

    static final class Result { int placed, refused, words, points; boolean fullHand; }

    final char[][] solution;
    final int[][] owner;
    private final int[][][] words;
    private final List<Character> bag = new ArrayList<>();
    private final List<List<Character>> hands = new ArrayList<>();
    private final int[] score = new int[3];
    private final Random random;

    /** words[i][k] = {x, y} de la k-ième lettre du mot i. */
    Match(char[][] solution, int[][][] words, Random random) {
        this.solution = solution;
        this.words = words;
        this.random = random;
        owner = new int[solution.length][solution[0].length];
        for (char[] col : solution) for (char c : col) if (c != 0) bag.add(c);
        Collections.shuffle(bag, random);
        for (int i = 0; i < 3; i++) hands.add(new ArrayList<>());
        for (int i = 0; i < HAND; i++) { draw(ME, 1); draw(AI, 1); }
    }

    private void draw(int who, int n) {
        while (n-- > 0 && !bag.isEmpty()) hands.get(who).add(bag.remove(bag.size() - 1));
    }

    List<Character> hand(int who) { return hands.get(who); }
    int score(int who) { return score[who]; }
    int left() { return bag.size() + hands.get(ME).size() + hands.get(AI).size(); }
    boolean finished() { return left() == 0; }
    boolean open(int x, int y) {
        return x >= 0 && y >= 0 && x < solution.length && y < solution[0].length && solution[x][y] != 0 && owner[x][y] == NONE;
    }

    private int missing(int word) {
        int n = 0;
        for (int[] c : words[word]) if (owner[c[0]][c[1]] == NONE) n++;
        return n;
    }

    /** 1 point par lettre juste, + la longueur de chaque mot terminé, + 5 pour cinq lettres justes,
     *  - 1 par lettre mal placée (le score ne descend pas sous zéro). */
    Result play(int who, List<Move> moves) {
        Result r = new Result();
        boolean[] was = new boolean[words.length];
        for (int i = 0; i < words.length; i++) was[i] = missing(i) == 0;
        for (Move m : moves) {
            if (open(m.x, m.y) && solution[m.x][m.y] == m.letter && hands.get(who).remove((Character) m.letter)) {
                owner[m.x][m.y] = who;
                r.placed++;
            } else r.refused++;
        }
        r.points = r.placed;
        for (int i = 0; i < words.length; i++)
            if (!was[i] && missing(i) == 0) { r.words++; r.points += words[i].length; }
        r.fullHand = r.placed == HAND;
        if (r.fullHand) r.points += 5;
        r.points -= r.refused;
        score[who] = Math.max(0, score[who] + r.points);
        draw(who, HAND - hands.get(who).size());
        return r;
    }

    /** Coups de l'IA : toujours justes, au moins 2 ou 3 lettres par tour, davantage selon skill. */
    List<Move> think(double skill) {
        List<Character> hand = new ArrayList<>(hands.get(AI));
        Collections.shuffle(hand, random);
        int known = 0;
        for (int i = 0; i < hand.size(); i++) if (random.nextDouble() < skill) known++;
        int count = Math.min(hand.size(), Math.max(2 + random.nextInt(2), known));
        List<Move> moves = new ArrayList<>();
        for (char c : hand.subList(0, count)) moves.add(find(c, moves, random.nextDouble() < skill));
        return moves;
    }

    /** Case juste pour cette lettre, hors cases déjà prévues ; smart vise les mots presque finis. */
    Move find(char c, List<Move> planned, boolean smart) {
        List<int[]> cells = new ArrayList<>();
        for (int x = 0; x < solution.length; x++)
            for (int y = 0; y < solution[0].length; y++) {
                if (!open(x, y) || solution[x][y] != c) continue;
                boolean taken = false;
                for (Move m : planned) taken |= m.x == x && m.y == y;
                if (!taken) cells.add(new int[]{x, y});
            }
        if (cells.isEmpty()) return null;
        int[] best = cells.get(random.nextInt(cells.size()));
        if (smart) {
            int least = Integer.MAX_VALUE;
            for (int[] cell : cells)
                for (int i = 0; i < words.length; i++)
                    for (int[] k : words[i])
                        if (k[0] == cell[0] && k[1] == cell[1] && missing(i) < least) { least = missing(i); best = cell; }
        }
        return new Move(best[0], best[1], c);
    }

    static double skill(int level, boolean boss) { return Math.min(.9, .38 + level / 320.0 * .37 + (boss ? .12 : 0)); }

    int stars() {
        double lead = (score[ME] - score[AI]) / (double) Math.max(1, score[ME] + score[AI]);
        return lead < 0 ? 0 : lead >= .25 ? 3 : lead >= .1 ? 2 : 1;
    }
}
