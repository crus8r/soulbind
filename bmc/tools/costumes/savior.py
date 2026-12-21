"""Savior, drawn from his reference sheet (ref/savior_sheet.png) as half-pixel pixel art.

Curly brown hair with a light streak, green eyes, a black mask, a thick green scarf, a cream chest plate with a gold
four-point star, a brown belt with a square steel buckle, stacked cream pauldrons trimmed in gold, cream bracers,
knee guards and boots over a charcoal undersuit, and a cream cape with a green cross, a gold star and a stepped green
and gold hem. Savior Hooded wears the hood up.

Coordinates are in half-pixel voxels (voxel.R = 2). Boxes: head x -8..7, y -16..-1, z -8..7; body x -8..7, y 0..23,
z -4..3; right arm x -4..1, left arm x -2..3 (y -4..19, z -4..3); legs x -4..3, y 0..23, z -4..3. -z is the front."""
from voxel import Costume, CAPE_W, art, ring, hashed

K = {
    # hair: darkest .. lightest, and the streak
    'k': '#2e211b', 'h': '#3e2d24', 'H': '#533d31', 'j': '#6b5040',
    's': '#c49870', 'S': '#e0b38a', 'T': '#efcaa4',
    # face
    'F': '#d38f63', 'f': '#b87650', 'W': '#ece6da', 'E': '#3f7238', 'e': '#2c5228',
    'M': '#1d1a1b', 'm': '#2c2829',
    # scarf
    'g': '#2c3a2a', 'G': '#3f4c38', 'q': '#51614a',
    # cream cloth and armour, gold trim
    'O': '#f6dcc0', 'C': '#ebc9a9', 'c': '#d2ae8d', 'A': '#c39e7e', 'a': '#a5815f',
    'Y': '#d4985d', 'y': '#a8743f', 'Z': '#f0c07e',
    # undersuit, leather, steel
    'U': '#3a312b', 'u': '#2b241f', 'V': '#4a3f37',
    'L': '#6a4c3a', 'l': '#4d372b', 'B': '#9a948d', 'b': '#3e3a37',
}


def head(c, hooded):
    h = c['head']
    h.base(K['k'])
    art(h, 'front', [
        'kkhkkhkkhkkskSkk',
        'khkkhkkhkksSSksk',
        'kkhkkhkkhkSSsSkk',
        'khkkhkkhkkkSSkhk',
        'kkhhkkhkkhksSkkk',
        'hkkhkkhkkhkkskhk',
        'hhhhhhFFSSFFFSSh',
        'hFffffFFFFffffFh',
        'hFWWEEFFFFEEWWFh',
        'hFWWeeFFFFeeWWFh',
        'hmmmmmmmmmmmmmmh',
        'hMMMMMMMMMMMMMMh',
        'MMMMMMMMMMMMMMMM',
        'MMMMMMMMMMMMMMMM',
        'MMMMMMMMMMMMMMMM',
        'MMMMMMMMMMMMMMMM',
    ], K)
    # the mask wraps round the front half of each side
    for side in ('right', 'left'):
        art(h, side, ['MMMMMMMM'] * 6, K, at=(0, 10))
    if hooded:
        hood(c)
    else:
        hair(c)


def hair_colour(x, y, z, top=False):
    """Blocky curls: each 2x2 cell one shade; the streak sweeps over the front of his left side."""
    n = hashed(x // 2, y // 2, z // 2) % 10
    streak = x >= 1 and z <= 1 and (y <= -12 or top)
    if streak and not (x >= 7 and z > -2):
        return K['T'] if n < 2 else K['S'] if n < 7 else K['s']
    if top:
        return K['j'] if n < 2 else K['H'] if n < 6 else K['h']
    return K['H'] if n < 3 else K['h'] if n < 7 else K['k']


def hair(c):
    h = c['head']
    # on top: a mat of curls one to three voxels deep, overhanging the sides and back a little
    for x in range(-9, 9, 2):
        for z in range(-9, 10, 2):
            t = 1 + hashed(x, z, 7) % 3
            if x in (-9, 7) or z in (-9, 9):
                t = 1 + hashed(x, z, 3) % 2
            for dx in (0, 1):
                for dz in (0, 1):
                    xx, zz = x + dx, z + dz
                    if xx > 8 or zz > 9:
                        continue
                    for k in range(t):
                        h.set(xx, -17 - k, zz, hair_colour(xx, -17 - k, zz, top=True))
    # down the sides, to the temples at the front and below the ears at the back
    for side, xs in ((-1, -9), (1, 8)):
        for z in range(-8, 10, 2):
            low = -10 if z < -2 else -4
            for y in range(-16, low + 1, 2):
                t = 1 + hashed(side, y, z) % 2
                for dy in (0, 1):
                    for dz in (0, 1):
                        yy, zz = y + dy, z + dz
                        if yy > low + 1 or zz > 9:
                            continue
                        for k in range(t):
                            xx = xs + side * k
                            h.set(xx, yy, zz, hair_colour(xx, yy, zz))
    # the back, falling to the nape
    for x in range(-8, 8, 2):
        for y in range(-16, -2, 2):
            t = 1 + hashed(x, y, 11) % 3 - (1 if y > -6 else 0)
            for dx in (0, 1):
                for dy in (0, 1):
                    for k in range(max(t, 1)):
                        h.set(x + dx, y + dy, 8 + k, hair_colour(x + dx, y + dy, 8 + k))
    # the fringe over the brow, with a few curls hanging lower
    for x in range(-8, 8, 2):
        for y in range(-16, -10, 2):
            t = 1 + (hashed(x, y, 5) % 4 == 0)
            for dx in (0, 1):
                for dy in (0, 1):
                    for k in range(t):
                        h.set(x + dx, y + dy, -9 - k, hair_colour(x + dx, y + dy, -9 - k))
    for (x, col) in ((-6, 'h'), (-5, 'h'), (-4, 'k'), (-3, 'h'), (0, 'S'), (1, 's'), (5, 'S'), (6, 'T')):
        h.set(x, -10, -9, K[col])


def hood(c):
    """The hood up: a thick cream cowl over the head with softened top edges, open at the face."""
    h = c['head']
    for x in range(-10, 10):
        for y in range(-18, 0):
            for z in range(-10, 10):
                if h.inside(x, y, z):
                    continue
                if (x in (-10, 9)) + (y == -18) + (z in (-10, 9)) >= 2:
                    continue                                  # bevelled edges
                if z <= -9 and -7 <= x <= 6 and y >= -14:
                    continue                                  # the opening round the face
                if y > -2 and z < 6 and -9 <= x <= 8:
                    continue                                  # it falls open at the throat
                col = 'O' if y <= -17 else 'C' if y < -4 else 'c'
                if z == 9 and y in (-12, -11):
                    col = 'c'                                 # a soft fold across the back
                if z <= -9:
                    col = 'A' if y >= -15 or x in (-8, 7) else 'C'
                h.set(x, y, z, K[col])
    # the shadow under the brim, and curls peeking out
    art(h, 'front', ['kkkkkkkkkkkkkkkk', 'hkHkhSkSkhkHkhkk'], K, at=(0, 2))


def collar(c):
    """The scarf: a thick green roll round the neck that bulges forward under the chin and falls onto the chest."""
    b = c['body']
    for x in range(-9, 9):
        for z in range(-9, 9):
            if -8 <= x <= 7 and -8 <= z <= 7:
                continue
            for y in (-3, -2, -1):
                b.set(x, y, z, K['q'] if y == -3 else K['G'] if (x + z) % 5 else K['g'])
    for x in range(-8, 8):
        for z in range(-9, -4):
            for y in (0, 1):
                if (x in (-8, 7) and z == -9) or (y == 1 and z == -9):
                    continue
                b.set(x, y, z, K['G'] if y == 0 else K['g'])
    art(b, 'front', [
        '..GGGGGGGGGGGG..',
        '...gGGGGGGGGg...',
        '.....gggggg.....',
    ], K, depth=1, at=(0, 2))


def body(c):
    b = c['body']
    b.base(K['U'])
    art(b, 'front', ['.u............u.'] * 12, K, at=(0, 2))
    # the chest plate, one voxel proud, with the gold star standing out from it
    art(b, 'front', [
        '..OOOOOYYOOOOO..',
        '..CCCCCYYCCCCC..',
        '..CCCCCYYCCCCC..',
        '..AAACCZZCCAAA..',
        '..AAYYYZZYYYAA..',
        '..AAACCZZCCAAA..',
        '..AAACCYYCCAAA..',
        '.....ACYYCA.....',
        '.....ACYYCA.....',
        '......AYYA......',
        '.......cc.......',
    ], K, depth=1, at=(0, 2))
    art(b, 'front', [
        '.......YY.......',
        '......YZZY......',
        '.......YY.......',
    ], K, depth=2, at=(0, 5))
    # the belt all round, two leather plates and the buckle at the front
    ring(b, (13, 17), K['l'])
    art(b, 'front', [
        'lLLLllBBBBBlLLLl',
        'lLLLllBbbbBlLLLl',
        'lLLLllBbbbBlLLLl',
        'lLLLllBBBBBlLLLl',
        'llllllllllllllll',
    ], K, depth=1, at=(0, 13))
    art(b, 'front', ['......BBBBB.....', '......B...B.....', '......B...B.....', '......BBBBB.....'], K, depth=2, at=(0, 13))
    # a cream cloth flap below the buckle
    art(b, 'front', ['........CCCC....', '........CCCC....', '........cccc....'], K, depth=1, at=(0, 18))
    collar(c)


def arm(c, side):
    a = c[side]
    a.base(K['U'])
    right = side == 'right_arm'
    out = -1 if right else 1
    xo, xi = (a.x0, a.x1) if right else (a.x1, a.x0)
    # the shoulder under the plates, the gloved hand
    a.paint(lambda x, y, z: y <= 2, K['c'])
    a.paint(lambda x, y, z: y >= 16, K['u'])
    a.paint(lambda x, y, z: y == -4 and z in (a.z0, a.z1), K['O'])
    # pauldron: a top plate over the inner shoulder, a big middle plate, a lower plate with a gold rim
    for x in range(min(xo, xi), max(xo, xi) + 1):
        if abs(x - xo) >= 2:
            for z in range(a.z0 - 1, a.z1 + 2):
                a.set(x, -6, z, K['O'])
                a.set(x, -5, z, K['C'] if z in (a.z0 - 1, a.z1 + 1) else K['O'])
    for y in range(-4, 0):
        for x in range(min(xo, xi) - 1, max(xo, xi) + 2):
            for z in range(a.z0 - 1, a.z1 + 2):
                if a.inside(x, y, z) or (x - xi) * out < -0 and (x - xi) * -out > 0:
                    continue
                if (x - xi) * -out > 0:
                    continue
                a.set(x, y, z, K['O'] if y == -4 else K['C'] if y < -1 else K['c'])
    for y in range(0, 3):
        for x in range(min(xo, xi) - 1, max(xo, xi) + 2):
            for z in range(a.z0 - 1, a.z1 + 2):
                if a.inside(x, y, z) or (x - xi) * -out >= 0:
                    continue
                a.set(x, y, z, K['C'] if y == 0 else K['Y'] if y == 1 else K['y'])
    # bracer: a gold band and a cream guard round the forearm (not on the side against the body)
    ring(a, (11, 15), K['C'], skip=lambda x, y, z: (x - xi) * -out > 0)
    a.paint(lambda x, y, z: y == 11 and not a.inside(x, y, z), K['Y'])
    a.paint(lambda x, y, z: y == 15 and not a.inside(x, y, z), K['c'])
    # the guard runs on down the outside of the hand
    for y in range(16, 20):
        for z in range(a.z0 - 1, a.z1 + 2):
            a.set(xo + out, y, z, K['C'] if y < 19 else K['c'])
        a.set(xo, y, a.z0 - 1, K['C'])
        a.set(xo - out, y, a.z0 - 1, K['C'])


def leg(c, side):
    l = c[side]
    l.base(K['U'])
    right = side == 'right_leg'
    strip = 2 if right else 4
    # a cream tasset strip down the front of the thigh
    art(l, 'front', [' ' * strip + 'CC'] * 5 + [' ' * strip + 'AA'], K, depth=1, at=(0, 0))
    # knee guard
    art(l, 'front', [
        '.OOOOOO.',
        '.CCCCCC.',
        '.CCCCCC.',
        '.CCCCCC.',
        '.CCCCCC.',
        '.cCCCCc.',
        '.AAAAAA.',
        '.aaaaaa.',
    ], K, depth=1, at=(0, 6))
    art(l, 'right' if right else 'left', ['..YY....', '..YY....', '..yy....'], K, depth=1, at=(0, 8))
    # boots: a cuff at the front, the foot wider all round with a toe cap, a dark sole
    art(l, 'front', ['.OOOOOO.', '.CCCCCC.', '.cCCCCc.'], K, depth=1, at=(0, 16))
    ring(l, (19, 21), K['C'])
    l.paint(lambda x, y, z: y == 19 and not l.inside(x, y, z), K['O'])
    ring(l, (22, 23), K['u'])
    l.paint(lambda x, y, z: y >= 22, K['u'])
    art(l, 'front', ['CCCCCCCC', 'cccccccc', 'uuuuuuuu', 'uuuuuuuu'], K, depth=2, at=(0, 20))


def cape(c):
    """Seen from behind: col 0 is the viewer's left. Cream with soft folds, the green cross and gold star, the hem
    stepping down to a point in green and gold."""
    fold = 'cCCcCOOOOOOCcCCcCCCc'
    W = CAPE_W
    for row in range(44):
        for col in range(W):
            if row <= 20 and col in (0, 1, 18, 19):
                continue
            end = 37 if col in (0, 1, 2, 17, 18, 19) else 40 if col in (3, 4, 5, 14, 15, 16) else 42
            if row > end:
                continue
            ch = fold[col]
            if (col <= 2 or col >= 17) and row >= 26:
                ch = 'G'
            if (3 <= col <= 5 or 14 <= col <= 16) and row >= 31:
                ch = 'G'
            if 6 <= col <= 13 and row >= 36:
                ch = 'G'
            if row >= end - 1:
                ch = 'Y' if row == end - 1 else 'y'
            c.cape(col, row, 0, K['g'])
            c.cape(col, row, 1, K[ch])
    # the cross, dark green, and the gold star over it
    for row in range(5, 22):
        for col in (9, 10):
            c.cape(col, row, 1, K['g'])
    for row in (10, 11):
        for col in range(4, 16):
            c.cape(col, row, 1, K['g'])
    for row in range(5, 17):
        for col in (9, 10):
            tip = row in (5, 16)
            c.cape(col, row, 1, K['y'] if tip else K['Y'])
    for col in range(5, 15):
        for row in (10, 11):
            c.cape(col, row, 1, K['y'] if col in (5, 14) else K['Y'])
    for row in (10, 11):
        for col in (9, 10):
            c.cape(col, row, 2, K['Z'])
    # the scarf's ends lying over the top of the cape
    for col in range(3, 17):
        for row in range(0, 4 if 6 <= col <= 13 else 3):
            last = row == (3 if 6 <= col <= 13 else 2)
            c.cape(col, row, 2, K['g'] if last else K['G'])


def hood_down(c):
    """Without the hood up it lies folded at the back of the neck, over the scarf."""
    for col in range(5, 15):
        for row in range(0, 3):
            c.cape(col, row, 3, K['C'] if row < 2 else K['c'])
    for col in range(6, 14):
        c.cape(col, 0, 4, K['O'])


def build(hooded=False):
    c = Costume('savior_hooded' if hooded else 'savior')
    head(c, hooded)
    body(c)
    arm(c, 'right_arm'); arm(c, 'left_arm')
    leg(c, 'right_leg'); leg(c, 'left_leg')
    cape(c)
    if not hooded:
        hood_down(c)
    return c
