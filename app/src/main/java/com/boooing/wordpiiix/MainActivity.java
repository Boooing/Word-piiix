package com.boooing.wordpiiix;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;
import java.time.LocalDate;
import java.util.List;

public class MainActivity extends Activity {
    private static final int COLS = 5, PER_CHAPTER = 20, ROWS = PER_CHAPTER / COLS + 1;
    private List<Level> levels;
    private Store store;
    private GameView game;
    private TextView coins;
    private AlertDialog dialog;
    private boolean visible;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        levels = Level.load(this);
        store = new Store(this);
        int open = state == null ? 0 : state.getInt("level", 0);
        if (open > 0) play(open); else home();
        if (store.claimDaily(LocalDate.now().toEpochDay())) {
            coins.setText(store.coins() + " pièces");
            toast("Cadeau du jour : 50 pièces");
        }
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("level", current);
    }

    @Override protected void onResume() { super.onResume(); visible = true; if (game != null && dialog == null) game.resume(); }
    @Override protected void onPause() { super.onPause(); visible = false; if (game != null) game.pause(); }
    @Override protected void onDestroy() { if (dialog != null) dialog.dismiss(); super.onDestroy(); }
    @Override public void onBackPressed() { if (game != null) leave(); else super.onBackPressed(); }

    private int current;

    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }
    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    private TextView label(String s, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        if (bold) t.setTypeface(Typeface.create("sans-serif-black", Typeface.NORMAL));
        return t;
    }

    private static GradientDrawable round(int color, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radius);
        return g;
    }

    private LinearLayout bar(String title, boolean back) {
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(GameView.INK);
        bar.setPadding(dp(8), 0, dp(12), 0);
        if (back) {
            TextView b = label("‹", 34, 0xFFFFFFFF, false);
            b.setContentDescription("Retour aux niveaux");
            b.setOnClickListener(v -> leave());
            bar.addView(b, dp(48), dp(56));
        }
        TextView t = label(title, 21, 0xFFFFFFFF, true);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setPadding(dp(8), 0, 0, 0);
        bar.addView(t, new LinearLayout.LayoutParams(0, dp(56), 1));
        coins = label(store.coins() + " pièces", 15, GameView.INK, true);
        coins.setBackground(round(GameView.SUN, dp(16)));
        coins.setPadding(dp(12), 0, dp(12), 0);
        bar.addView(coins, ViewGroup.LayoutParams.WRAP_CONTENT, dp(32));
        return bar;
    }

    private LinearLayout screen() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(GameView.PAPER);
        return root;
    }

    private void closeGame() {
        if (dialog != null) { dialog.dismiss(); dialog = null; }
        if (game != null) { game.pause(); game = null; }
    }

    private void home() {
        closeGame();
        current = 0;
        LinearLayout root = screen();
        root.addView(bar("Word Piiix", false));
        int next = Math.min(store.unlocked(), levels.size());
        TextView go = label("Jouer le niveau " + next, 20, 0xFFFFFFFF, true);
        go.setBackground(round(GameView.CORAL, dp(14)));
        go.setOnClickListener(v -> play(next));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(58));
        lp.setMargins(dp(16), dp(16), dp(16), dp(8));
        root.addView(go, lp);
        ListView list = new ListView(this);
        list.setDivider(null);
        list.setSelector(android.R.color.transparent);
        list.setAdapter(new LevelAdapter());
        root.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        list.setSelection((next - 1) / PER_CHAPTER * ROWS);
    }

    private void play(int number) {
        closeGame();
        current = number;
        Level level = levels.get(number - 1);
        LinearLayout root = screen();
        root.addView(bar((level.boss ? "Boss " : "Niveau ") + number, true));
        final GameView[] me = new GameView[1];
        game = me[0] = new GameView(this, level, store, new GameView.Listener() {
            @Override public void onCoins() { coins.setText(store.coins() + " pièces"); }
            @Override public void onNotEnoughCoins() { toast("Pas assez de pièces : termine des niveaux pour en gagner"); }
            @Override public void onEnd(int stars, int mine, int theirs) {
                if (game == me[0] && !isFinishing()) showEnd(level, stars, mine, theirs);
            }
        });
        root.addView(game, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        if (number == 1 && store.stars(1) == 0) {
            dialog = new AlertDialog.Builder(this).setTitle("Comment jouer")
                    .setMessage("Chaque image est l'indice d'un mot. Touche une image pour l'agrandir.\n\n"
                            + "Tu as 5 lettres et 20 secondes : pose-les où tu veux dans la grille, puis valide. Ensuite, c'est à l'IA.\n\n"
                            + "Lettre juste : 1 point\nLettre mal placée : 1 point perdu\nMot terminé : 1 point par lettre du mot\n5 lettres justes : 5 points de plus")
                    .setPositiveButton("Jouer", (d, w) -> { dialog = null; if (game == me[0] && visible) game.resume(); })
                    .setCancelable(false).show();
        } else if (visible) game.resume();
    }

    private void leave() {
        game.pause();
        dialog = new AlertDialog.Builder(this).setTitle("Quitter la partie ?")
                .setMessage("Ce duel sera perdu.")
                .setPositiveButton("Quitter", (d, w) -> home())
                .setNegativeButton("Continuer", (d, w) -> { dialog = null; if (game != null && visible) game.resume(); })
                .setCancelable(false).show();
    }

    private void showEnd(Level level, int stars, int mine, int theirs) {
        String score = "Toi " + mine + ", " + (level.boss ? "boss " : "IA ") + theirs;
        AlertDialog.Builder b = new AlertDialog.Builder(this).setCancelable(false);
        if (stars > 0) {
            int gain = store.complete(level.number, stars);
            coins.setText(store.coins() + " pièces");
            boolean last = level.number == levels.size();
            b.setTitle(last ? "Tu as terminé les " + levels.size() + " niveaux !" : mine == theirs ? "Égalité, tu passes !" : level.boss ? "Boss battu !" : "Gagné !")
                    .setMessage(score + "\n" + stars(stars) + (gain > 0 ? "\n+" + gain + " pièces" : ""))
                    .setPositiveButton(last ? "Voir les niveaux" : "Niveau suivant", (d, w) -> { if (last) home(); else play(level.number + 1); });
        } else {
            b.setTitle(level.boss ? "Le boss a gagné" : "L'IA a gagné").setMessage(score)
                    .setPositiveButton("Réessayer", (d, w) -> play(level.number));
        }
        dialog = b.setNegativeButton("Accueil", (d, w) -> home()).show();
    }

    private static String stars(int n) { return "★★★".substring(0, n) + "☆☆☆".substring(n); }

    /** Une ligne de titre par chapitre, puis des lignes de cinq niveaux. */
    private final class LevelAdapter extends BaseAdapter {
        @Override public int getCount() { return levels.size() / PER_CHAPTER * ROWS; }
        @Override public Object getItem(int i) { return i; }
        @Override public long getItemId(int i) { return i; }
        @Override public int getViewTypeCount() { return 2; }
        @Override public int getItemViewType(int i) { return i % ROWS == 0 ? 0 : 1; }

        @Override public View getView(int pos, View v, ViewGroup parent) {
            int chapter = pos / ROWS;
            if (pos % ROWS == 0) {
                TextView t = v != null ? (TextView) v : label("", 17, GameView.INK, true);
                t.setGravity(Gravity.START);
                t.setPadding(dp(18), dp(18), dp(18), dp(6));
                t.setText("Chapitre " + (chapter + 1));
                return t;
            }
            LinearLayout row = (LinearLayout) v;
            if (row == null) {
                row = new LinearLayout(MainActivity.this);
                row.setBaselineAligned(false);
                row.setPadding(dp(12), 0, dp(12), 0);
                for (int i = 0; i < COLS; i++) {
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(60), 1);
                    lp.setMargins(dp(4), dp(4), dp(4), dp(4));
                    row.addView(label("", 17, GameView.INK, true), lp);
                }
            }
            for (int i = 0; i < COLS; i++) {
                int n = chapter * PER_CHAPTER + (pos % ROWS - 1) * COLS + i + 1;
                boolean open = n <= store.unlocked(), boss = levels.get(n - 1).boss;
                int s = store.stars(n);
                TextView t = (TextView) row.getChildAt(i);
                t.setText(s > 0 ? n + "\n" + stars(s) : boss ? n + "\nBoss" : "" + n);
                t.setTextSize(s > 0 || boss ? 14 : 18);
                t.setBackground(round(!open ? 0xFFD5E0E6 : s > 0 ? GameView.MINT : boss ? GameView.CORAL : GameView.SUN, dp(10)));
                t.setTextColor(!open ? 0xFF5B7182 : boss && s == 0 ? 0xFFFFFFFF : GameView.INK);
                t.setOnClickListener(open ? x -> play(n) : null);
                t.setClickable(open);
            }
            return row;
        }
    }
}
