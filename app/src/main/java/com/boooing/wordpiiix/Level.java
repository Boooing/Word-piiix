package com.boooing.wordpiiix;

import android.content.Context;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/** Une grille : chaque mot est précédé d'une case image. */
final class Level {
    static final class Word {
        String icon, text;
        int x, y, dx, dy;
        int cellX(int i) { return x + dx * i; }
        int cellY(int i) { return y + dy * i; }
    }

    int number, width, height;
    boolean boss;
    final List<Word> words = new ArrayList<>();

    static List<Level> load(Context c) {
        try (InputStream in = c.getAssets().open("levels.json")) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
            JSONArray all = new JSONArray(out.toString("UTF-8"));
            List<Level> levels = new ArrayList<>();
            for (int i = 0; i < all.length(); i++) {
                JSONObject o = all.getJSONObject(i);
                Level l = new Level();
                l.number = o.getInt("n");
                l.width = o.getInt("w");
                l.height = o.getInt("h");
                l.boss = o.getBoolean("boss");
                JSONArray ws = o.getJSONArray("words");
                for (int k = 0; k < ws.length(); k++) {
                    JSONObject j = ws.getJSONObject(k);
                    Word w = new Word();
                    w.icon = j.getString("i");
                    w.text = j.getString("w");
                    w.x = j.getInt("x");
                    w.y = j.getInt("y");
                    w.dx = j.getInt("d") == 0 ? 1 : 0;
                    w.dy = 1 - w.dx;
                    l.words.add(w);
                }
                levels.add(l);
            }
            return levels;
        } catch (Exception e) {
            throw new IllegalStateException("levels.json illisible", e);
        }
    }
}
