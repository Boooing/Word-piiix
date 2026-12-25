package com.boooing.wordpiiix;

import android.content.Context;
import android.content.SharedPreferences;

/** Progression sauvegardée sur l'appareil. */
final class Store {
    private final SharedPreferences p;
    Store(Context c) { p = c.getSharedPreferences("progress", Context.MODE_PRIVATE); }

    int unlocked() { return p.getInt("unlocked", 1); }
    int coins() { return p.getInt("coins", 100); }
    void addCoins(int n) { p.edit().putInt("coins", Math.max(0, coins() + n)).apply(); }
    int stars(int level) { return p.getInt("stars" + level, 0); }

    /** Renvoie les pièces gagnées ; rejouer ne paie que les étoiles supplémentaires. */
    int complete(int level, int stars) {
        int old = stars(level);
        int gain = (old == 0 ? 10 : 0) + 5 * Math.max(0, stars - old);
        p.edit().putInt("stars" + level, Math.max(old, stars))
                .putInt("unlocked", Math.max(unlocked(), level + 1))
                .putInt("coins", coins() + gain).remove("partial" + level).apply();
        return gain;
    }

    /** Grille en cours : "mots résolus en bits;erreurs;aides". */
    String partial(int level) { return p.getString("partial" + level, null); }
    void savePartial(int level, String s) { p.edit().putString("partial" + level, s).apply(); }

    boolean claimDaily(long day) {
        if (p.getLong("daily", -1) >= day) return false;
        p.edit().putLong("daily", day).putInt("coins", coins() + 50).apply();
        return true;
    }
}
