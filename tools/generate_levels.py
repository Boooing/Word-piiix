"""Genere app/src/main/assets/levels.json (deterministe). Usage: python tools/generate_levels.py"""
import json, os, random, re
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
COUNT = 320
W, H = 9, 10

def load():
    """[(image, mot, rare)] ; words_rares.txt n'apparait qu'a partir du niveau 15."""
    words = []
    for name, rare in (('words.txt', False), ('words_rares.txt', True)):
        for line in open(os.path.join(ROOT, 'tools', name), encoding='utf8'):
            icon, word = line.split()
            assert re.fullmatch('[A-Z]{2,}', word), word
            words.append((icon, word, rare))
    assert len({w[1] for w in words}) == len(words), 'mot en double'
    assert len({w[0] for w in words}) == len(words), 'image en double'
    return [w for w in words if len(w[1]) <= H - 1]

def spec(n):
    """(mots minimum, mots vises, longueur max, boss) du niveau n (1..COUNT)."""
    boss = n % 10 == 0
    if n <= 3: return 3, 3, 5, False
    if n <= 10: return 4, 4, 6, boss
    if n <= 30: return 5, 5, 7, boss
    if n <= 100: return 5, 6, 8, boss
    if n <= 200: return 6, 7, 9, boss
    return 6, 8, 9, boss

def fits(letters, clues, word, x, y, d):
    dx, dy = (1, 0) if d == 0 else (0, 1)
    cx, cy = x - dx, y - dy
    ex, ey = x + dx * len(word), y + dy * len(word)
    if cx < 0 or cy < 0 or ex > W or ey > H: return -1
    if (cx, cy) in letters or (cx, cy) in clues or (ex, ey) in letters: return -1
    cross = 0
    for i, ch in enumerate(word):
        p = (x + dx * i, y + dy * i)
        if p in clues: return -1
        if p in letters:
            if letters[p][0] != ch or d in letters[p][1]: return -1
            cross += 1
        else:
            for s in (1, -1):
                if (p[0] + dy * s, p[1] + dx * s) in letters: return -1
    return cross if cross < len(word) else -1

def put(letters, clues, placed, icon, word, x, y, d):
    dx, dy = (1, 0) if d == 0 else (0, 1)
    clues.add((x - dx, y - dy))
    for i, ch in enumerate(word):
        p = (x + dx * i, y + dy * i)
        letters.setdefault(p, (ch, set()))[1].add(d)
    placed.append({'i': icon, 'w': word, 'x': x, 'y': y, 'd': d})

def build(rng, pool, n):
    letters, clues, placed = {}, set(), []
    icon, word, _ = pool[0]
    d = rng.randint(0, 1)
    if len(word) + 1 > (W if d == 0 else H): d = 1
    x, y = (rng.randint(1, W - len(word)), rng.randint(2, H - 3)) if d == 0 else (rng.randint(2, W - 3), rng.randint(1, H - len(word)))
    put(letters, clues, placed, icon, word, x, y, d)
    todo = pool[1:]
    while True:
        # plusieurs passes : un mot refuse peut entrer une fois la grille agrandie
        skipped, before = [], len(placed)
        for icon, word, rare in todo:
            by_char = {}
            for pos, (ch, dirs) in letters.items():
                if len(dirs) == 1: by_char.setdefault(ch, []).append((pos, 1 - min(dirs)))
            best = None
            for k, c in enumerate(word):
                for (px, py), d in by_char.get(c, ()):
                    x, y = (px - k, py) if d == 0 else (px, py - k)
                    s = fits(letters, clues, word, x, y, d)
                    if s > 0:
                        t = (s, rng.random(), x, y, d)
                        if best is None or t > best: best = t
            if best is None:
                skipped.append((icon, word, rare)); continue
            put(letters, clues, placed, icon, word, *best[2:])
            if len(placed) == n: return placed
        if len(placed) == before: return placed
        todo = skipped

def crop(placed):
    cells = [(p['x'] + (i if p['d'] == 0 else 0), p['y'] + (i if p['d'] else 0)) for p in placed for i in range(-1, len(p['w']))]
    x0, y0 = min(c[0] for c in cells), min(c[1] for c in cells)
    for p in placed: p['x'] -= x0; p['y'] -= y0
    return max(c[0] for c in cells) - x0 + 1, max(c[1] for c in cells) - y0 + 1

def main():
    rng, words = random.Random(2026), load()
    last, used, levels = {}, {}, []
    for n in range(1, COUNT + 1):
        low, goal, longest, boss = spec(n)
        cand = [w for w in words if len(w[1]) <= longest and (n >= 15 or not w[2])]
        best = None
        for attempt in range(400):
            # favorise les mots les moins utilises et les moins recents ; rares surtout en fin de jeu
            def rank(w):
                return used.get(w[1], 0) - min(n - last.get(w[1], -40), 40) / 10 + rng.random() * 2 + (0.8 - n / 200 if w[2] else 0)
            pool = sorted(cand, key=rank)[:50]
            rng.shuffle(pool)
            placed = build(rng, pool, goal)
            if best is None or len(placed) > len(best): best = placed
            if len(best) >= goal or (attempt >= 12 and len(best) >= low): break
        assert len(best) >= low, 'niveau %d impossible' % n
        w, h = crop(best)
        for p in best:
            last[p['w']] = n; used[p['w']] = used.get(p['w'], 0) + 1
        levels.append({'n': n, 'w': w, 'h': h, 'boss': boss, 'words': best})
    path = os.path.join(ROOT, 'app/src/main/assets/levels.json')
    with open(path, 'w', encoding='utf8', newline='\n') as f:
        f.write('[\n' + ',\n'.join(json.dumps(l, ensure_ascii=False, separators=(',', ':')) for l in levels) + '\n]\n')

if __name__ == '__main__': main()
