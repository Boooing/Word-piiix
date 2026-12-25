"""Verifie levels.json independamment du generateur."""
import json, os
from collections import Counter
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
levels = json.load(open(os.path.join(ROOT, 'app/src/main/assets/levels.json'), encoding='utf8'))
NEW = [(0x1F90C,0x1F90F),(0x1F93F,0x1F93F),(0x1F971,0x1F972),(0x1F977,0x1F979),(0x1F97B,0x1F97B),(0x1F9A3,0x1F9AF),(0x1F9BA,0x1F9BF),(0x1F9C3,0x1F9CF),(0x1FA70,0x1FAFF),(0x1F6D5,0x1F6DF),(0x1F6FA,0x1F6FF),(0x1F7E0,0x1F7FF)]
sets, use, gap, last = set(), Counter(), 999, {}
assert [l['n'] for l in levels] == list(range(1, len(levels) + 1)) and len(levels) >= 300
for l in levels:
    grid, clue = {}, set()
    for p in l['words']:
        dx, dy = 1 - p['d'], p['d']
        c = (p['x'] - dx, p['y'] - dy)
        assert c not in clue, (l['n'], 'indice partage'); clue.add(c)
        for i, ch in enumerate(p['w']):
            q = (p['x'] + dx * i, p['y'] + dy * i)
            assert grid.setdefault(q, ch) == ch, (l['n'], 'conflit')
        assert not any(a <= ord(ch) <= b for ch in p['i'] for a, b in NEW), (p, 'emoji trop recent')
        if p['w'] in last: gap = min(gap, l['n'] - last[p['w']])
        last[p['w']] = l['n']; use[p['w']] += 1
    assert not clue & set(grid), (l['n'], 'indice sur lettre')
    assert all(0 <= x < l['w'] and 0 <= y < l['h'] for x, y in clue | set(grid)), (l['n'], 'hors grille')
    # toute suite de 2+ lettres doit etre un mot attendu
    runs, exp = set(), {(p['x'], p['y'], p['d'], p['w']) for p in l['words']}
    for (x, y) in grid:
        for d in (0, 1):
            dx, dy = 1 - d, d
            if (x - dx, y - dy) in grid: continue
            s, a, b = '', x, y
            while (a, b) in grid: s += grid[a, b]; a += dx; b += dy
            if len(s) > 1: runs.add((x, y, d, s))
    assert runs == exp, (l['n'], runs ^ exp)
    key = frozenset(p['w'] for p in l['words'])
    assert len(key) == len(l['words']) and key not in sets, (l['n'], 'doublon'); sets.add(key)
print('OK:', len(levels), 'niveaux,', sum(use.values()), 'mots places,', len(use), 'mots differents, max', use.most_common(3), ', ecart min', gap, ', boss', sum(l['boss'] for l in levels))
