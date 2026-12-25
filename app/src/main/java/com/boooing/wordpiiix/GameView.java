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
import java.util.List;
import java.util.Random;

/** Écran du duel : score, indice agrandi, grille, main de cinq lettres. */
final class GameView extends View {
    interface Listener {
        void onCoins();
        void onNotEnoughCoins();
        void onEnd(int stars, int mine, int theirs);
    }

    static final int INK = 0xFF17324D, SUN = 0xFFFFC845, CORAL = 0xFFE4572E, MINT = 0xFFCDEBD8, PAPER = 0xFFEAF1F4;
    private static final int GREEN = 0xFF2C8C5A, ROSE = 0xFFF6C4B7, GREY = 0xFFD5E0E6;
    private static final long TURN = 20000;
    private static final int COST_HINT = 15;

    private final Level level;
    private final Store store;
    private final Listener listener;
    private final Match match;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final Path arrow = new Path();
    private final float dp;

    /** Case de chaque lettre de la main posée sur la grille, ou null. */
    private int[][] placed = new int[0][];
    private int selectedTile = -1, selectedWord;

    private boolean running, myTurn = true, finished;
    private long tick, elapsed;
    private final List<Match.Move> aiMoves = new ArrayList<>();
    private int aiShown;
    private String message = "À toi de jouer !";
    private int messageColor = INK;
    private long messageLeft = 1500;

    private float cell, boardX, boardY;
    private RectF[] tiles = new RectF[0];
    private final RectF[] buttons = {new RectF(), new RectF(), new RectF()};

    private int dragTile = -1, dragFromX = -1, dragFromY = -1;
    private float downX, downY, dragX, dragY;
    private boolean dragging;

    GameView(Context c, Level level, Store store, Listener listener) {
        super(c);
        this.level = level;
        this.store = store;
        this.listener = listener;
        dp = getResources().getDisplayMetrics().density;
        text.setTextAlign(Paint.Align.CENTER);
        char[][] solution = new char[level.width][level.height];
        int[][][] words = new int[level.words.size()][][];
        for (int i = 0; i < words.length; i++) {
            Level.Word w = level.words.get(i);
            words[i] = new int[w.text.length()][];
            for (int k = 0; k < w.text.length(); k++) {
                words[i][k] = new int[]{w.cellX(k), w.cellY(k)};
                solution[w.cellX(k)][w.cellY(k)] = w.text.charAt(k);
            }
        }
        match = new Match(solution, words, new Random());
        placed = new int[match.hand(Match.ME).size()][];
        describe();
    }

    // ---------------------------------------------------------- tour par tour

    private final Runnable loop = new Runnable() {
        @Override public void run() {
            if (!running || finished) return;
            long now = SystemClock.uptimeMillis(), step = now - tick;
            tick = now;
            elapsed += step;
            messageLeft -= step;
            if (myTurn) {
                if (elapsed >= TURN) submit();
            } else if (aiShown < aiMoves.size()) {
                // l'IA réfléchit, puis montre ses lettres une à une
                if (elapsed >= 1800 + aiShown * 900L) {
                    aiShown++;
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                }
            } else if (elapsed >= 1800 + aiMoves.size() * 900L) {
                Match.Result res = match.play(Match.AI, aiMoves);
                say("IA : +" + res.points + (res.words > 0 ? ", mot terminé !" : ""), CORAL);
                aiMoves.clear();
                startTurn(true);
            }
            invalidate();
            if (!finished) postDelayed(this, 50);
        }
    };

    void resume() {
        if (finished || running) return;
        running = true;
        tick = SystemClock.uptimeMillis();
        post(loop);
    }

    void pause() { running = false; removeCallbacks(loop); }

    private void say(String s, int color) { message = s; messageColor = color; messageLeft = 1700; }

    /** Valide les lettres posées ; les mauvaises reviennent dans la main. */
    private void submit() {
        List<Character> hand = match.hand(Match.ME);
        List<Match.Move> moves = new ArrayList<>();
        for (int i = 0; i < placed.length; i++)
            if (placed[i] != null) moves.add(new Match.Move(placed[i][0], placed[i][1], hand.get(i)));
        Match.Result res = match.play(Match.ME, moves);
        if (moves.isEmpty()) say(elapsed >= TURN ? "Temps écoulé" : "Tour passé", INK);
        else {
            String s = (res.points >= 0 ? "+" : "") + res.points;
            if (res.fullHand) s += ", 5 sur 5 !";
            else if (res.words > 0) s += res.words > 1 ? ", " + res.words + " mots terminés !" : ", mot terminé !";
            if (res.refused > 0) s += ", " + res.refused + (res.refused > 1 ? " lettres fausses" : " lettre fausse");
            say(s, res.points > 0 ? GREEN : CORAL);
            performHapticFeedback(res.refused > 0 ? HapticFeedbackConstants.LONG_PRESS : HapticFeedbackConstants.VIRTUAL_KEY);
        }
        startTurn(false);
    }

    private void startTurn(boolean mine) {
        placed = new int[match.hand(Match.ME).size()][];
        selectedTile = dragTile = -1;
        dragging = false;
        elapsed = 0;
        layoutTiles();
        if (match.finished()) { end(); return; }
        // en fin de grille, un joueur sans lettre passe son tour
        if (match.hand(mine ? Match.ME : Match.AI).isEmpty()) mine = !mine;
        myTurn = mine;
        if (!mine) {
            aiMoves.clear();
            aiMoves.addAll(match.think(Match.skill(level.number, level.boss)));
            aiShown = 0;
        }
        if (complete(selectedWord)) for (int i = 0; i < level.words.size(); i++) if (!complete(i)) { selectedWord = i; break; }
        describe();
        invalidate();
    }

    private void end() {
        finished = true;
        invalidate();
        postDelayed(() -> listener.onEnd(match.stars(), match.score(Match.ME), match.score(Match.AI)), 1200);
    }

    private boolean complete(int word) {
        Level.Word w = level.words.get(word);
        for (int i = 0; i < w.text.length(); i++) if (match.open(w.cellX(i), w.cellY(i))) return false;
        return true;
    }

    private void describe() {
        Level.Word w = level.words.get(selectedWord);
        setContentDescription("Indice " + w.icon + ", " + w.text.length() + " lettres. Toi " + match.score(Match.ME) + ", IA " + match.score(Match.AI));
    }

    private int tileAt(int x, int y) {
        for (int i = 0; i < placed.length; i++) if (placed[i] != null && placed[i][0] == x && placed[i][1] == y) return i;
        return -1;
    }

    private void place(int tile, int x, int y) {
        int other = tileAt(x, y);
        if (other >= 0) placed[other] = null;
        placed[tile] = new int[]{x, y};
        selectedTile = -1;
        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
    }

    private void press(int button) {
        if (!myTurn) return;
        if (button == 0) {
            // pose une lettre de la main à une place juste
            List<Match.Move> right = new ArrayList<>();
            List<Character> hand = match.hand(Match.ME);
            int target = -1;
            for (int i = 0; i < placed.length; i++) {
                if (placed[i] != null && match.solution[placed[i][0]][placed[i][1]] == hand.get(i))
                    right.add(new Match.Move(placed[i][0], placed[i][1], hand.get(i)));
                else if (target < 0 || placed[target] != null && placed[i] == null) target = i;
            }
            Match.Move m = target < 0 ? null : match.find(hand.get(target), right, true);
            if (m == null) return;
            if (store.coins() < COST_HINT) { listener.onNotEnoughCoins(); return; }
            store.addCoins(-COST_HINT);
            listener.onCoins();
            place(target, m.x, m.y);
        } else if (button == 1) {
            for (int i = 0; i < placed.length; i++) placed[i] = null;
            selectedTile = -1;
        } else submit();
        invalidate();
    }

    // ------------------------------------------------------------------ doigt

    private int cellX(float x) { return (int) Math.floor((x - boardX) / cell); }
    private int cellY(float y) { return (int) Math.floor((y - boardY) / cell); }
    /** La lettre tenue flotte au-dessus du doigt pour laisser voir la case visée. */
    private float lift() { return 34 * dp; }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (finished) return true;
        float x = e.getX(), y = e.getY();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = x; downY = y;
                dragTile = -1;
                dragging = false;
                if (!myTurn) break;
                for (int i = 0; i < tiles.length; i++) if (placed[i] == null && tiles[i].contains(x, y)) dragTile = i;
                if (dragTile < 0) dragTile = tileAt(cellX(x), cellY(y));
                break;
            case MotionEvent.ACTION_MOVE:
                if (dragTile < 0) break;
                if (!dragging && Math.hypot(x - downX, y - downY) > 10 * dp) { dragging = true; placed[dragTile] = null; selectedTile = -1; }
                dragX = x; dragY = y - lift();
                break;
            case MotionEvent.ACTION_UP:
                if (dragging) {
                    int cx = cellX(x), cy = cellY(y - lift());
                    if (dragTile >= 0 && match.open(cx, cy)) place(dragTile, cx, cy);
                } else tap(x, y);
                // fallthrough
            case MotionEvent.ACTION_CANCEL:
                dragTile = -1;
                dragging = false;
                break;
        }
        invalidate();
        return true;
    }

    private void tap(float x, float y) {
        for (int i = 0; i < 3; i++) if (buttons[i].contains(x, y)) { press(i); return; }
        if (myTurn) for (int i = 0; i < tiles.length; i++)
            if (tiles[i].contains(x, y) && placed[i] == null) { selectedTile = selectedTile == i ? -1 : i; return; }
        int cx = cellX(x), cy = cellY(y);
        for (int i = 0; i < level.words.size(); i++) {
            Level.Word w = level.words.get(i);
            if (w.x - w.dx == cx && w.y - w.dy == cy) { selectedWord = i; describe(); return; }
        }
        int there = tileAt(cx, cy);
        if (myTurn && selectedTile >= 0 && match.open(cx, cy)) { place(selectedTile, cx, cy); return; }
        if (myTurn && there >= 0) { placed[there] = null; return; }
        for (int k = 1; k <= level.words.size(); k++) {
            int i = (selectedWord + k) % level.words.size();
            if (inWord(level.words.get(i), cx, cy)) { selectedWord = i; describe(); return; }
        }
    }

    // -------------------------------------------------------------- affichage

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        float top = 88 * dp, bottom = 120 * dp;
        cell = Math.min((w - 12 * dp) / level.width, (h - top - bottom) / level.height);
        cell = Math.min(cell, 54 * dp);
        boardX = (w - cell * level.width) / 2;
        boardY = top + (h - top - bottom - cell * level.height) / 2;
        float bw = (w - 16 * dp) / 3;
        for (int i = 0; i < 3; i++)
            buttons[i].set(8 * dp + bw * i + 3 * dp, h - 52 * dp, 8 * dp + bw * (i + 1) - 3 * dp, h - 6 * dp);
        layoutTiles();
    }

    private void layoutTiles() {
        tiles = new RectF[placed.length];
        float size = 58 * dp, x0 = (getWidth() - size * tiles.length) / 2, y = getHeight() - 114 * dp;
        for (int i = 0; i < tiles.length; i++)
            tiles[i] = new RectF(x0 + i * size + 3 * dp, y, x0 + (i + 1) * size - 3 * dp, y + 54 * dp);
    }

    private void box(Canvas c, RectF b, float radius, int color) {
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(color);
        c.drawRoundRect(b, radius, radius, fill);
    }

    private void outline(Canvas c, RectF b, float radius, int color) {
        fill.setStyle(Paint.Style.STROKE);
        fill.setStrokeWidth(2 * dp);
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

    private void cellRect(int x, int y) {
        r.set(boardX + x * cell + dp, boardY + y * cell + dp, boardX + (x + 1) * cell - dp, boardY + (y + 1) * cell - dp);
    }

    @Override protected void onDraw(Canvas c) {
        c.drawColor(PAPER);
        Level.Word cur = level.words.get(selectedWord);
        drawTop(c, cur);

        List<Character> hand = match.hand(Match.ME);
        int hoverX = dragging ? cellX(dragX) : -1, hoverY = dragging ? cellY(dragY) : -1;
        for (int x = 0; x < level.width; x++)
            for (int y = 0; y < level.height; y++) {
                if (match.solution[x][y] == 0) continue;
                int who = match.owner[x][y], tile = tileAt(x, y);
                char letter = who != Match.NONE ? match.solution[x][y] : tile >= 0 ? hand.get(tile) : 0;
                int color = who == Match.ME ? MINT : who == Match.AI ? ROSE : 0xFFFFFFFF, ink = INK;
                for (int i = 0; i < aiShown && i < aiMoves.size(); i++) {
                    Match.Move m = aiMoves.get(i);
                    if (m.x == x && m.y == y) { letter = m.letter; color = CORAL; ink = 0xFFFFFFFF; }
                }
                if (tile >= 0) { color = INK; ink = 0xFFFFFFFF; }
                if (x == hoverX && y == hoverY && who == Match.NONE) color = SUN;
                cellRect(x, y);
                box(c, r, 5 * dp, color);
                if (inWord(cur, x, y)) outline(c, r, 5 * dp, SUN);
                if (letter != 0) label(c, String.valueOf(letter), r.centerX(), r.centerY(), cell * .6f, ink, true);
            }
        for (int i = 0; i < level.words.size(); i++) drawPicture(c, i);

        if (messageLeft > 0 || finished) {
            text.setTextSize(20 * dp);
            text.setTypeface(Typeface.create("sans-serif-black", Typeface.NORMAL));
            float half = getWidth() / 2f - 82 * dp, cy = 40 * dp;
            r.set(getWidth() / 2f - half, cy - 28 * dp, getWidth() / 2f + half, cy + 28 * dp);
            box(c, r, 10 * dp, messageColor);
            float w = text.measureText(message), room = 2 * half - 16 * dp;
            label(c, message, getWidth() / 2f, cy, w > room ? 20 * dp * room / w : 20 * dp, 0xFFFFFFFF, true);
        }
        if (finished) return;

        for (int i = 0; i < tiles.length; i++) {
            boolean away = placed[i] != null || dragging && dragTile == i;
            box(c, tiles[i], 9 * dp, away ? GREY : i == selectedTile ? SUN : myTurn ? INK : 0xFF7F93A3);
            if (!away) label(c, String.valueOf(hand.get(i)), tiles[i].centerX(), tiles[i].centerY(), 28 * dp, i == selectedTile ? INK : 0xFFFFFFFF, true);
        }
        boolean any = false;
        for (int[] p : placed) any |= p != null;
        String[] names = {"Indice", "Reprendre", myTurn ? any ? "Valider" : "Passer" : "Tour de l'IA"};
        for (int i = 0; i < 3; i++) {
            boolean on = myTurn && (i != 1 || any);
            box(c, buttons[i], 10 * dp, !on ? GREY : i == 0 ? SUN : i == 1 ? 0xFFFFFFFF : any ? GREEN : INK);
            int ink = !on ? 0xFF5B7182 : i == 2 ? 0xFFFFFFFF : INK;
            float cy = buttons[i].centerY();
            label(c, names[i], buttons[i].centerX(), i == 0 ? cy - 8 * dp : cy, 16 * dp, ink, true);
            if (i == 0) label(c, COST_HINT + " pièces", buttons[i].centerX(), cy + 11 * dp, 12 * dp, ink, false);
        }
        if (dragging && dragTile >= 0) {
            r.set(dragX - 24 * dp, dragY - 24 * dp, dragX + 24 * dp, dragY + 24 * dp);
            box(c, r, 9 * dp, 0xCC17324D);
            label(c, String.valueOf(hand.get(dragTile)), dragX, dragY, 28 * dp, 0xFFFFFFFF, true);
        }
    }

    private void drawTop(Canvas c, Level.Word w) {
        r.set(8 * dp, 6 * dp, getWidth() - 8 * dp, 84 * dp);
        box(c, r, 14 * dp, 0xFFFFFFFF);
        float mid = getWidth() / 2f;
        for (int who = Match.ME; who <= Match.AI; who++) {
            boolean me = who == Match.ME, active = me == myTurn && !finished;
            float x = me ? 14 * dp : getWidth() - 78 * dp;
            r.set(x, 12 * dp, x + 64 * dp, 68 * dp);
            box(c, r, 10 * dp, me ? MINT : ROSE);
            if (active) outline(c, r, 10 * dp, me ? GREEN : CORAL);
            label(c, me ? "Toi" : level.boss ? "Boss" : "IA", r.centerX(), 24 * dp, 13 * dp, INK, false);
            label(c, String.valueOf(match.score(who)), r.centerX(), 48 * dp, 26 * dp, INK, true);
        }
        icon(c, w.icon, mid, 30 * dp, 110 * dp, 36 * dp);
        StringBuilder known = new StringBuilder();
        for (int i = 0; i < w.text.length(); i++) {
            int x = w.cellX(i), y = w.cellY(i), t = tileAt(x, y);
            if (i > 0) known.append(' ');
            known.append(!match.open(x, y) ? w.text.charAt(i) : t >= 0 ? match.hand(Match.ME).get(t) : '_');
        }
        label(c, known.toString(), mid, 60 * dp, 16 * dp, INK, true);

        long left = Math.max(0, TURN - elapsed);
        boolean urgent = myTurn && left <= 5000;
        r.set(16 * dp, 73 * dp, getWidth() - 48 * dp, 79 * dp);
        box(c, r, 3 * dp, GREY);
        if (myTurn) {
            r.right = r.left + r.width() * left / TURN;
            box(c, r, 3 * dp, urgent ? CORAL : GREEN);
            label(c, (left + 999) / 1000 + " s", getWidth() - 30 * dp, 76 * dp, 13 * dp, urgent ? CORAL : INK, true);
        }
    }

    private boolean inWord(Level.Word w, int x, int y) {
        for (int i = 0; i < w.text.length(); i++) if (w.cellX(i) == x && w.cellY(i) == y) return true;
        return false;
    }

    private void drawPicture(Canvas c, int i) {
        Level.Word w = level.words.get(i);
        cellRect(w.x - w.dx, w.y - w.dy);
        box(c, r, 5 * dp, i == selectedWord ? SUN : 0xFFBFD3DE);
        icon(c, w.icon, r.centerX(), r.centerY(), cell * .88f, cell * .62f);
        // flèche vers la première lettre
        float ex = w.dx == 1 ? r.right : r.centerX(), ey = w.dx == 1 ? r.centerY() : r.bottom, a = 4 * dp;
        arrow.reset();
        arrow.moveTo(ex + w.dx * a, ey + w.dy * a);
        arrow.lineTo(ex - w.dy * a, ey - w.dx * a);
        arrow.lineTo(ex + w.dy * a, ey + w.dx * a);
        arrow.close();
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(INK);
        c.drawPath(arrow, fill);
    }
}
