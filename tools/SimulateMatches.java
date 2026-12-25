package com.boooing.wordpiiix;

import java.nio.file.*;
import java.util.*;
import java.util.regex.*;

/** Joue des duels complets sur chaque niveau et verifie les invariants des regles. */
public class SimulateMatches {
    static void check(boolean ok, String m) { if (!ok) throw new AssertionError(m); }

    public static void main(String[] a) throws Exception {
        Pattern word = Pattern.compile("\"w\":\"([A-Z]+)\",\"x\":(\\d+),\"y\":(\\d+),\"d\":(\\d)");
        int level = 0, games = 0, minTurns = 999, maxTurns = 0;
        int[][] wins = new int[4][3];
        for (String line : Files.readAllLines(Paths.get(a[0]))) {
            if (!line.startsWith("{")) continue;
            level++;
            char[][] sol = new char[9][11];
            List<int[][]> words = new ArrayList<>();
            Matcher m = word.matcher(line);
            while (m.find()) {
                int x = Integer.parseInt(m.group(2)), y = Integer.parseInt(m.group(3)), d = Integer.parseInt(m.group(4));
                int[][] cells = new int[m.group(1).length()][];
                for (int i = 0; i < cells.length; i++) {
                    cells[i] = new int[]{x + (d == 0 ? i : 0), y + (d == 1 ? i : 0)};
                    sol[cells[i][0]][cells[i][1]] = m.group(1).charAt(i);
                }
                words.add(cells);
            }
            for (int g = 0; g < 50; g++) {
                Random rnd = new Random(level * 1000L + g);
                Match k = new Match(sol, words.toArray(new int[0][][]), rnd);
                double me = .6;
                int turns = 0;
                while (!k.finished()) {
                    check(++turns < 500, "partie sans fin");
                    for (int who = 1; who <= 2; who++) {
                        for (char c : k.hand(who)) check(k.find(c, new ArrayList<>(), false) != null, "lettre injouable");
                        List<Match.Move> moves;
                        if (who == 2) moves = k.think(Match.skill(level, level % 10 == 0));
                        else {
                            moves = new ArrayList<>();
                            for (char c : k.hand(1)) if (rnd.nextDouble() < me) { Match.Move v = k.find(c, moves, true); if (v != null) moves.add(v); }
                            moves.add(new Match.Move(0, 0, '#')); // coup faux : doit etre refuse
                        }
                        int before = k.left(), hand = k.hand(who).size();
                        Match.Result r = k.play(who, moves);
                        check(k.left() == before - r.placed, "lettres perdues");
                        check(who == 1 ? r.refused == 1 : r.refused == 0 && (hand == 0 || r.placed > 0), "coup mal juge");
                        int empty = 0;
                        for (int x = 0; x < 9; x++) for (int y = 0; y < 11; y++) if (k.open(x, y)) empty++;
                        check(empty == k.left(), "sac incoherent");
                    }
                }
                games++;
                minTurns = Math.min(minTurns, turns); maxTurns = Math.max(maxTurns, turns);
                wins[Math.min(3, (level - 1) / 80)][k.score(1) >= k.score(2) ? 0 : 1]++;
            }
        }
        System.out.println("OK " + level + " niveaux, " + games + " parties, " + minTurns + " a " + maxTurns + " tours chacun");
        for (int i = 0; i < 4; i++) System.out.printf("niveaux %d-%d : joueur moyen gagne %d%%%n", i * 80 + 1, i * 80 + 80, 100 * wins[i][0] / (wins[i][0] + wins[i][1]));
    }
}
