package com.boooing.wordpiiix;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Plateau, indice agrandi, lettres et aides. */
final class GameView extends View {
    interface Listener {
        void onCoins();
        void onNotEnoughCoins();
        void onEnd(boolean won, int stars, int mine, int bossScore);
    }

    static final int INK = 0xFF17324D, SUN = 0xFFFFC845, CORAL = 0xFFE4572E, MINT = 0xFFCDEBD8, PAPER = 0xFFEAF1F4;
    private static final int NONE = 0, ME = 1, BOSS = 2;
    private static final int COST_LETTER = 15, COST_WORD = 40, COST_SORT = 10;

    private final Level level;
    private final Store store;
    private final Listener listener;
    private final Random random = new Random();
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final Path arrow = new Path();
    private final float dp;

    private final char[][] solution, typed;
    private final boolean[][] locked;
    private final int[][] cellOwner;
    private final int[] owner;
    private int selected, errors, hints;
    private boolean finished, running;

    private char[] rack = new char[0];
    private boolean[] rackUsed = new boolean[0];
    /** Lettres posées : {position dans le mot, index du chevalet}. */
    private final List<int[]> moves = new ArrayList<>();

    private float cell, boardX, boardY;
    private RectF[] rackRects = new RectF[0];
    private final RectF[] tools = {new RectF(), new RectF(), new RectF(), new RectF()};
    private long shakeUntil, bossElapsed, bossTick;

    GameView(Context c, Level level, Store store, Listener listener) {
        super(c);
        this.level = level;
        this.store = store;
        this.listener = listener;
        dp = getResources().getDisplayMetrics().density;
        text.setTextAlign(Paint.Align.CENTER);
        solution = new char[level.width][level.height];
        typed = new char[level.width][level.height];
        locked = new boolean[level.width][level.height];
        cellOwner = new int[level.width][level.height];
        owner = new int[level.words.size()];
        for (Level.Word w : level.words)
            for (int i = 0; i < w.text.length(); i++) solution[w.cellX(i)][w.cellY(i)] = w.text.charAt(i);
        restore();
        select(nextWord());
    }

    // ---------------------------------------------------------------- règles

    private void restore() {
        String s = level.boss ? null : store.partial(level.number);
        if (s == null) return;
        String[] f = s.split(";");
        int bits = Integer.parseInt(f[0]);
        errors = Integer.parseInt(f[1]);
        hints = Integer.parseInt(f[2]);
        for (int i = 0; i < owner.length; i++) if ((bits >> i & 1) == 1) lockWord(i, ME);
    }

    private void save() {
        if (level.boss || finished) return;
        int bits = 0;
        for (int i = 0; i < owner.length; i++) if (owner[i] != NONE) bits |= 1 << i;
        store.savePartial(level.number, bits + ";" + errors + ";" + hints);
    }

    private int nextWord() {
        int best = -1;
        float bestRatio = -1;
        for (int i = 0; i < owner.length; i++) {
            if (owner[i] != NONE) continue;
            Level.Word w = level.words.get(i);
            float known = 0;
            for (int k = 0; k < w.text.length(); k++) if (locked[w.cellX(k)][w.cellY(k)]) known++;
            if (known / w.text.length() > bestRatio) { bestRatio = known / w.text.length(); best = i; }
        }
        return best;
    }

    private void clearMoves() {
        Level.Word w = level.words.get(selected);
        for (int[] m : moves) {
            int x = w.cellX(m[0]), y = w.cellY(m[0]);
            if (!locked[x][y]) typed[x][y] = 0;
            rackUsed[m[1]] = false;
        }
        moves.clear();
    }

    private void select(int index) {
        if (index < 0) return;
        clearMoves();
        shakeUntil = 0;
        selected = index;
        Level.Word w = level.words.get(index);
        List<Character> letters = new ArrayList<>();
        for (int i = 0; i < w.text.length(); i++)
            if (!locked[w.cellX(i)][w.cellY(i)]) letters.add(w.text.charAt(i));
        int decoys = level.number < 10 ? 2 : level.number < 60 ? 3 : level.number < 150 ? 4 : 5;
        int size = Math.min(14, Math.max(6, letters.size() + decoys));
        while (letters.size() < size) letters.add("EAISNRTOLUCDMPGBFHV".charAt(random.nextInt(19)));
        Collections.shuffle(letters, random);
        rack = new char[letters.size()];
        for (int i = 0; i < rack.length; i++) rack[i] = letters.get(i);
        rackUsed = new boolean[rack.length];
        layoutRack();
        setContentDescription("Niveau " + level.number + ", indice " + w.icon + ", " + w.text.length() + " lettres");
        invalidate();
    }

    private void type(int tile) {
        if (rackUsed[tile] || shaking()) return;
        Level.Word w = level.words.get(selected);
        for (int i = 0; i < w.text.length(); i++) {
            int x = w.cellX(i), y = w.cellY(i);
            if (typed[x][y] != 0) continue;
            typed[x][y] = rack[tile];
            rackUsed[tile] = true;
            moves.add(new int[]{i, tile});
            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            break;
        }
        checkWord();
        invalidate();
    }

    private void backspace() {
        if (moves.isEmpty() || shaking()) return;
        int[] m = moves.remove(moves.size() - 1);
        Level.Word w = level.words.get(selected);
        typed[w.cellX(m[0])][w.cellY(m[0])] = 0;
        rackUsed[m[1]] = false;
        invalidate();
    }

    private void checkWord() {
        Level.Word w = level.words.get(selected);
        boolean right = true;
        for (int i = 0; i < w.text.length(); i++) {
            char c = typed[w.cellX(i)][w.cellY(i)];
            if (c == 0) return;
            if (c != w.text.charAt(i)) right = false;
        }
        if (right) {
            solve(selected, ME);
        } else {
            errors++;
            save();
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            shakeUntil = SystemClock.uptimeMillis() + 450;
            final int word = selected;
            postDelayed(() -> { if (selected == word && shakeUntil != 0) { shakeUntil = 0; clearMoves(); invalidate(); } }, 450);
        }
    }

    private boolean shaking() { return SystemClock.uptimeMillis() < shakeUntil; }

    private void lockWord(int index, int who) {
        Level.Word w = level.words.get(index);
        owner[index] = who;
        for (int i = 0; i < w.text.length(); i++) lockCell(w.cellX(i), w.cellY(i), who);
    }

    private void lockCell(int x, int y, int who) {
        if (locked[x][y]) return;
        locked[x][y] = true;
        typed[x][y] = solution[x][y];
        cellOwner[x][y] = who;
    }

    private void solve(int index, int who) {
        boolean current = index == selected;
        if (current && who == ME) moves.clear(); else clearMoves();
        lockWord(index, who);
        settle(who, current);
    }

    /** Les croisements peuvent terminer d'autres mots ; vérifie ensuite la fin de partie. */
    private void settle(int who, boolean moveOn) {
        for (int i = 0; i < owner.length; i++) {
            if (owner[i] != NONE) continue;
            Level.Word w = level.words.get(i);
            boolean full = true;
            for (int k = 0; k < w.text.length(); k++) full &= locked[w.cellX(k)][w.cellY(k)];
            if (full) owner[i] = who;
        }
        int next = nextWord();
        if (next < 0) { end(); return; }
        save();
        // recompose le chevalet : une lettre du mot courant a pu être révélée
        select(moveOn || owner[selected] != NONE ? next : selected);
    }

    private int count(int who) {
        int n = 0;
        for (int o : owner) if (o == who) n++;
        return n;
    }

    private void end() {
        finished = true;
        invalidate();
        int mine = count(ME), theirs = count(BOSS), slips = errors + 2 * hints;
        boolean won = mine >= theirs;
        int stars = slips <= 1 ? 3 : slips <= 4 ? 2 : 1;
        postDelayed(() -> listener.onEnd(won, stars, mine, theirs), 500);
    }

    private boolean pay(int cost) {
        if (store.coins() < cost) { listener.onNotEnoughCoins(); return false; }
        store.addCoins(-cost);
        hints++;
        listener.onCoins();
        return true;
    }

    private void useTool(int t) {
        if (t == 3) { backspace(); return; }
        if (shaking()) return;
        Level.Word w = level.words.get(selected);
        if (t == 0) {
            if (!pay(COST_LETTER)) return;
            clearMoves();
            List<Integer> open = new ArrayList<>();
            for (int i = 0; i < w.text.length(); i++) if (!locked[w.cellX(i)][w.cellY(i)]) open.add(i);
            int i = open.get(random.nextInt(open.size()));
            lockCell(w.cellX(i), w.cellY(i), ME);
            settle(ME, false);
        } else if (t == 1) {
            if (pay(COST_WORD)) solve(selected, ME);
        } else {
            clearMoves();
            List<Character> need = new ArrayList<>();
            for (int i = 0; i < w.text.length(); i++)
                if (!locked[w.cellX(i)][w.cellY(i)]) need.add(w.text.charAt(i));
            if (need.size() == rack.length || !pay(COST_SORT)) { invalidate(); return; }
            Collections.shuffle(need, random);
            rack = new char[need.size()];
            for (int i = 0; i < rack.length; i++) rack[i] = need.get(i);
            rackUsed = new boolean[rack.length];
            layoutRack();
            save();
            invalidate();
        }
    }

    // ------------------------------------------------------------------ boss

    private long bossDelay() { return Math.max(13000, 26000 - level.number * 40L); }

    private final Runnable bossLoop = new Runnable() {
        @Override public void run() {
            if (!running || finished) return;
            long now = SystemClock.uptimeMillis();
            bossElapsed += now - bossTick;
            bossTick = now;
            if (bossElapsed >= bossDelay()) {
                bossElapsed = 0;
                List<Integer> open = new ArrayList<>();
                for (int i = 0; i < owner.length; i++) if (owner[i] == NONE && i != selected) open.add(i);
                solve(open.isEmpty() ? selected : open.get(random.nextInt(open.size())), BOSS);
            }
            invalidate();
            postDelayed(this, 100);
        }
    };

    void resume() {
        if (!level.boss || finished || running) return;
        running = true;
        bossTick = SystemClock.uptimeMillis();
        post(bossLoop);
    }

    void pause() { running = false; removeCallbacks(bossLoop); }

    // ------------------------------------------------------------- affichage

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        float top = 86 * dp, bottom = 166 * dp;
        cell = Math.min((w - 16 * dp) / level.width, (h - top - bottom) / level.height);
        cell = Math.min(cell, 58 * dp);
        boardX = (w - cell * level.width) / 2;
        boardY = top + (h - top - bottom - cell * level.height) / 2;
        float tw = (w - 16 * dp) / 4;
        for (int i = 0; i < 4; i++)
            tools[i].set(8 * dp + tw * i + 4 * dp, h - 56 * dp, 8 * dp + tw * (i + 1) - 4 * dp, h - 8 * dp);
        layoutRack();
    }

    private void layoutRack() {
        rackRects = new RectF[rack.length];
        if (getWidth() == 0) return;
        int cols = rack.length <= 7 ? rack.length : (rack.length + 1) / 2;
        int rows = rack.length <= 7 ? 1 : 2;
        float size = Math.min(56 * dp, (getWidth() - 16 * dp) / 7), top = getHeight() - 162 * dp + (2 - rows) * 25 * dp;
        for (int i = 0; i < rack.length; i++) {
            int row = i / cols, inRow = row == 0 ? cols : rack.length - cols;
            float x = (getWidth() - inRow * size) / 2 + (i % cols) * size, y = top + row * 51 * dp;
            rackRects[i] = new RectF(x + 3 * dp, y + 3 * dp, x + size - 3 * dp, y + 49 * dp);
        }
    }

    private void box(Canvas c, RectF b, float radius, int color) {
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(color);
        c.drawRoundRect(b, radius, radius, fill);
    }

    private void label(Canvas c, String s, float cx, float cy, float size, int color, boolean bold) {
        text.setTextSize(size);
        text.setColor(color);
        text.setTypeface(bold ? Typeface.create("sans-serif-black", Typeface.NORMAL) : Typeface.DEFAULT);
        c.drawText(s, cx, cy - (text.ascent() + text.descent()) / 2, text);
    }

    /** Dessine une ou plusieurs images en les réduisant à la largeur disponible. */
    private void icon(Canvas c, String s, float cx, float cy, float width, float max) {
        text.setTypeface(Typeface.DEFAULT);
        text.setTextSize(max);
        float w = text.measureText(s);
        label(c, s, cx, cy, w > width ? max * width / w : max, 0xFF000000, false);
    }

    @Override protected void onDraw(Canvas c) {
        c.drawColor(PAPER);
        Level.Word cur = level.words.get(selected);
        drawClue(c, cur);

        float shift = shaking() ? (float) Math.sin(SystemClock.uptimeMillis() / 18.0) * 4 * dp : 0;
        for (int x = 0; x < level.width; x++)
            for (int y = 0; y < level.height; y++) {
                if (solution[x][y] == 0) continue;
                boolean inWord = !finished && inWord(cur, x, y);
                float s = inWord && !locked[x][y] ? shift : 0;
                r.set(boardX + x * cell + dp + s, boardY + y * cell + dp, boardX + (x + 1) * cell - dp + s, boardY + (y + 1) * cell - dp);
                int color = locked[x][y] ? (cellOwner[x][y] == BOSS ? 0xFFF6C4B7 : MINT) : 0xFFFFFFFF;
                if (inWord && !locked[x][y]) color = 0xFFFFF1C7;
                box(c, r, 5 * dp, color);
                if (inWord) {
                    fill.setStyle(Paint.Style.STROKE);
                    fill.setStrokeWidth(2 * dp);
                    fill.setColor(shaking() ? CORAL : SUN);
                    c.drawRoundRect(r, 5 * dp, 5 * dp, fill);
                }
                if (typed[x][y] != 0)
                    label(c, String.valueOf(typed[x][y]), r.centerX(), r.centerY(), cell * .58f, shaking() && inWord && !locked[x][y] ? CORAL : INK, true);
            }
        for (int i = 0; i < owner.length; i++) drawPicture(c, i);
        if (shaking()) postInvalidateOnAnimation();
        if (finished) return;

        for (int i = 0; i < rackRects.length; i++) {
            if (rackRects[i] == null) continue;
            box(c, rackRects[i], 9 * dp, rackUsed[i] ? 0xFFD5E0E6 : INK);
            if (!rackUsed[i]) label(c, String.valueOf(rack[i]), rackRects[i].centerX(), rackRects[i].centerY(), 25 * dp, 0xFFFFFFFF, true);
        }
        String[] names = {"Lettre", "Mot", "Trier", "Effacer"};
        String[] costs = {COST_LETTER + " pièces", COST_WORD + " pièces", COST_SORT + " pièces", "⌫"};
        for (int i = 0; i < 4; i++) {
            box(c, tools[i], 9 * dp, i == 3 ? 0xFFFFFFFF : SUN);
            label(c, names[i], tools[i].centerX(), tools[i].top + 16 * dp, 14 * dp, INK, true);
            label(c, costs[i], tools[i].centerX(), tools[i].top + 34 * dp, 12 * dp, INK, false);
        }
    }

    private void drawClue(Canvas c, Level.Word w) {
        r.set(8 * dp, 6 * dp, getWidth() - 8 * dp, 82 * dp);
        box(c, r, 14 * dp, 0xFFFFFFFF);
        if (level.boss) {
            float mid = getWidth() / 2f;
            icon(c, w.icon, mid, 38 * dp, 100 * dp, 44 * dp);
            label(c, "Toi", mid - 120 * dp, 22 * dp, 14 * dp, INK, false);
            label(c, String.valueOf(count(ME)), mid - 120 * dp, 48 * dp, 30 * dp, 0xFF2C8C5A, true);
            label(c, "Boss", mid + 120 * dp, 22 * dp, 14 * dp, INK, false);
            label(c, String.valueOf(count(BOSS)), mid + 120 * dp, 48 * dp, 30 * dp, CORAL, true);
            r.set(24 * dp, 71 * dp, getWidth() - 24 * dp, 76 * dp);
            box(c, r, 3 * dp, 0xFFD5E0E6);
            r.right = r.left + r.width() * Math.min(1f, bossElapsed / (float) bossDelay());
            box(c, r, 3 * dp, CORAL);
        } else {
            icon(c, w.icon, 82 * dp, 44 * dp, 120 * dp, 54 * dp);
            float cx = (152 * dp + getWidth() - 8 * dp) / 2;
            label(c, w.text.length() + " lettres", cx, 32 * dp, 21 * dp, INK, true);
            label(c, "Mots trouvés : " + count(ME) + " / " + owner.length, cx, 58 * dp, 14 * dp, INK, false);
        }
    }

    private boolean inWord(Level.Word w, int x, int y) {
        for (int i = 0; i < w.text.length(); i++) if (w.cellX(i) == x && w.cellY(i) == y) return true;
        return false;
    }

    private void drawPicture(Canvas c, int i) {
        Level.Word w = level.words.get(i);
        int x = w.x - w.dx, y = w.y - w.dy;
        r.set(boardX + x * cell + dp, boardY + y * cell + dp, boardX + (x + 1) * cell - dp, boardY + (y + 1) * cell - dp);
        box(c, r, 5 * dp, i == selected && !finished ? SUN : 0xFFBFD3DE);
        icon(c, w.icon, r.centerX(), r.centerY(), cell * .84f, cell * .58f);
        // flèche vers la première lettre
        float ex = w.dx == 1 ? r.right + 2 * dp : r.centerX(), ey = w.dx == 1 ? r.centerY() : r.bottom + 2 * dp, a = 5 * dp;
        arrow.reset();
        arrow.moveTo(ex + w.dx * a, ey + w.dy * a);
        arrow.lineTo(ex - w.dy * a, ey - w.dx * a);
        arrow.lineTo(ex + w.dy * a, ey + w.dx * a);
        arrow.close();
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(INK);
        c.drawPath(arrow, fill);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (finished || e.getActionMasked() != MotionEvent.ACTION_DOWN) return true;
        float x = e.getX(), y = e.getY();
        for (int i = 0; i < rackRects.length; i++)
            if (rackRects[i] != null && rackRects[i].contains(x, y)) { type(i); return true; }
        for (int i = 0; i < 4; i++) if (tools[i].contains(x, y)) { useTool(i); return true; }
        int cx = (int) Math.floor((x - boardX) / cell), cy = (int) Math.floor((y - boardY) / cell);
        for (int i = 0; i < owner.length; i++) {
            Level.Word w = level.words.get(i);
            if (owner[i] == NONE && w.x - w.dx == cx && w.y - w.dy == cy) { select(i); return true; }
        }
        // sur une lettre : passe d'un mot croisé à l'autre
        for (int k = 1; k <= owner.length; k++) {
            int i = (selected + k) % owner.length;
            if (owner[i] == NONE && inWord(level.words.get(i), cx, cy)) { if (i != selected) select(i); return true; }
        }
        return true;
    }
}
