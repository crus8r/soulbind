"""Savior, drawn from his reference sheet (ref/savior_sheet.png) in its own style: big cubes in flat colours, stepped in
depth, with fine detail only where the sheet has it.

A mop of dark brown hair with a cream streak over his left brow, green eyes, a black mask, a thick green scarf, a cream
chest plate with a gold four-point star, a brown belt with a square steel buckle, stacked cream pauldrons trimmed in
gold, cream bracers, knee guards and boots over a charcoal undersuit, and a cream cape with a green cross, a gold star
and a stepped green and gold hem. Dauntless (the "savior_hooded" costume) is the same man with
his hood up over his helmet.

Everything is built in half-pixel voxels (2 to a skin pixel): head x -8..7, y -16..-1, z -8..7; body x -8..7, y 0..23,
z -4..3; right arm x -4..1, left arm x -2..3 (y -4..19, z -4..3); legs x -4..3, y 0..23, z -4..3. -z is the front, +x
his left. Most shapes are whole-pixel cubes (2 voxels). The costume is then upsampled to quarter-pixel voxels and
details() adds the few things finer than that: the stars' thin rays."""
from voxel import Costume, art, ring, slab, hashed

K = {
    # hair: shadow, main, lit; and the streak: shade, main, lit
    'k': '#2b1f1a', 'h': '#3a2a21', 'i': '#473328', 'H': '#574032',
    's': '#d8b084', 'S': '#e8c598', 'T': '#f4dcb6',
    # face
    'F': '#dd966a', 'f': '#c17d55', 'W': '#f4f0e8', 'w': '#d8d0c4', 'E': '#44663c', 'e': '#2f4a2b',
    'M': '#1a1617', 'm': '#292324',
    # scarf
    'G': '#3f4f38', 'g': '#2c3929', 'q': '#4f6146',
    # cream cloth and armour
    'O': '#f4dec3', 'D': '#eed3b4', 'C': '#e7c9a8', 'c': '#cfad8b', 'A': '#b5957a',
    # gold
    'Z': '#f3c981', 'Y': '#d9a35d', 'y': '#b07d43',
    # undersuit
    'U': '#2a2321', 'u': '#1e1918', 'V': '#342c29',
    # leather and steel
    'L': '#6b4b39', 'l': '#503829', 'd': '#3b291f', 'B': '#a39d97', 'b': '#75706b', 'x': '#3a3634',
}


def suit(x, y, z):
    """The undersuit: charcoal, with the odd pixel-sized patch a shade lighter, as the sheet has it."""
    return K['V'] if hashed(x // 2, y // 2, z // 2, 11) % 6 == 0 else K['U']


# ---------------------------------------------------------------------- head

FACE = [
    'hhhhhhhhhhhhhhhh',
    'hhhhhhhhhhhhhhhh',
    'hhhhhhhhhhhhhhhh',
    'hhhhhhhhhhhhhhhh',
    'kkffffffffffffkk',   # the forehead, in the fringe's shadow
    'kfffFFFFFFFFfffk',
    'fFkkkkFFFFkkkkFf',   # the brows
    'FFwwEeFFFFeEwwFF',   # eyes: white outside, green inside, the top of each in the brow's shadow
    'FFWWEEFFFFEEWWFF',
    'FFWWEEFFFFEEWWFF',
    'FFWWEEFFFFEEWWFF',
    'FFFFFFFFFFFFFFFF',
    'mmmmmmmmmmmmmmmm',   # the mask
    'MMMMMMMMMMMMMMMM',
    'MMMMMMMMMMMMMMMM',
    'MMMMMMMMMMMMMMMM',
]

# The hair: pixel-sized cubes standing one or two pixels out from the head, in clumps. Each map says how far a cube
# stands out (in half pixels); its shade follows from that, so the proud clumps are lighter than the hollows.
# On top (back of the head first, his right at the left), with a ring one cube wide overhanging all round.
TOP_T = ['0022222200',
         '0244224420',
         '2442244242',
         '2442442242',
         '2224442442',
         '2424422442',
         '2442244422',
         '2242244442',
         '0244224420',
         '0022442200']
# where the cream streak is: the front of the crown, on his left
TOP_S = ['..........',
         '..........',
         '..........',
         '..........',
         '..........',
         '..........',
         '......SS..',
         '.....SSSS.',
         '.....SSSS.',
         '.....SSS..']
# The fringe (as you face him): thick over the forehead, ragged at the brows, a lock between the eyes.
FRINGE_T = ['24422442',
            '44244244',
            '22242242',
            '20002002',
            '20000002']
FRINGE_S = ['.....SSS',
            '....SSSS',
            '....SSSS',
            '....SSSS',
            '.......S']
# His right side and his left: the front of the head at the left of each row, with a column beyond each corner.
RIGHT_T = ['2442444220',
           '2442244442',
           '4444244442',
           '4442444442',
           '0442244242',
           '0024424420',
           '0022424420',
           '0002202200']
RIGHT_S = ['..........'] * 8
LEFT_T = ['2442444220',
          '2442244442',
          '4444244442',
          '4442444442',
          '0442244242',
          '0024424420',
          '0022424420',
          '0002202200']
LEFT_S = ['SSS.......',
          'SSSS......',
          'SSS.......',
          'SS........',
          '..........',
          '..........',
          '..........',
          '..........']
BACK_T = ['24424442',
          '46426442',
          '44426442',
          '24424442',
          '24442442',
          '22442444',
          '24422442',
          '02202220']
BACK_S = ['........'] * 8


def hair(bone, face, thick, streak, at=(0, 0)):
    brown, cream = {'2': 'k', '4': 'h', '6': 'i'}, {'2': 's', '4': 'S', '6': 'T'}
    colours = [''.join('.' if t == '0' else (cream if s == 'S' else brown)[t] for t, s in zip(tr, sr))
               for tr, sr in zip(thick, streak)]
    slab(bone, face, thick, colours, K, at=at)


def head(c, hooded):
    h = c['head']
    h.base(K['h'])
    art(h, 'front', FACE, K)
    # the sides: cheek and mask at the front, hair behind
    for side in ('right', 'left'):
        rows = ['FFFFFFhhhhhhhhhh'] * 4 + ['mmmmmmmmhhhhhhhh'] + ['MMMMMMMMhhhhhhhh'] * 3
        art(h, side, rows if side == 'right' else [r[::-1] for r in rows], K, at=(0, 8))
    if hooded:
        hood(c)
        return
    with h.group('hair'):
        hair(h, 'top', TOP_T, TOP_S, at=(-1, -1))
        hair(h, 'front', FRINGE_T, FRINGE_S)
        hair(h, 'right', RIGHT_T, RIGHT_S, at=(-1, 0))
        hair(h, 'left', LEFT_T, LEFT_S, at=(-1, 0))
        hair(h, 'back', BACK_T, BACK_S)


# The helm under the hood: black, with a pale faceted face plate.
PLATE = [
    '....CCCOOccc....',   # a faceted helm: lit on his right, shaded on his left
    '...CCCCOOcccc...',
    '..CCCCCOOccccc..',
    '..MMMMMMMMMMMM..',   # one dark slit to see through
    '..CCCCCOOccccc..',
    '..YCCCCOOccccy..',   # narrowing to a gold-edged chin
    '...YCCCOOcccy...',
    '....YCCOOccy....',
    '.....YCOOcy.....',
    '......YCcy......',
    '.......Yy.......',
]


def hood(c):
    """Dauntless: his hood up over his helm. A soft, round cowl, a pixel bigger than the head all round, its edges
    stepped back so nothing about it is square; open wide at the front on the dark helm inside; a fold of slack
    cloth hanging down the back; and the scarf wound over its base where it meets the shoulders."""
    h = c['head']
    art(h, 'front', ['MMMMMMMMMMMMMMMM'] * 16, K)
    for side in ('right', 'left'):
        art(h, side, ['MMMMMMMMMMMMMMMM'] * 8, K, at=(0, 8))
    art(h, 'front', PLATE, K, depth=1, at=(0, 5))

    def opening(x, y):
        """The face's window: wide, its top corners rounded."""
        if not (-14 <= y and -7 <= x <= 6):
            return False
        if y == -14 and x in (-7, -6, 5, 6):
            return False
        if y == -13 and x in (-7, 6):
            return False
        return True

    with h.group('hair'):
        for x in range(-11, 11):
            for y in range(-19, 0):
                for z in range(-11, 11):
                    if h.inside(x, y, z):
                        continue
                    band = y >= -4                                    # the scarf's rows
                    lim = 11 if band and z >= -4 else 10
                    if not (-lim <= x < lim and -10 <= z < lim and y >= -18):
                        continue
                    # stepped back along every edge, and twice over the crown, so it reads as cloth over a head
                    ex = min(x + lim, lim - 1 - x)
                    ey = y + 18
                    ez = min(z + 10, lim - 1 - z)
                    if ex + ey < 3 or ey + ez < 3 or ex + ez < 2:
                        continue
                    if z < -8:
                        if opening(x, y):
                            continue
                        if band:
                            continue
                    if band and z < (-7 if y < -2 else -4):
                        continue                                      # swept back under the jaw
                    col = 'C'
                    if ey <= 1 or (ex + ey < 5 and ey < 4):
                        col = 'O'                                     # lit from above
                    if z == lim - 1 and x in (-1, 0):
                        col = 'c'                                     # the seam down the back
                    if y >= -7:
                        col = 'c'                                     # in the scarf's shadow
                    if z < -8 and (opening(x - 1, y) or opening(x + 1, y) or opening(x, y + 1)):
                        col = 'O'                                     # the rim catches the light
                    if band:
                        col = 'q' if y == -4 else 'G' if y < -1 else 'g'
                    h.set(x, y, z, K[col])
        # slack cloth hanging down the back
        for z, (x0, x1), (y0, y1) in ((10, (-5, 4), (-15, -6)), (11, (-4, 3), (-13, -6)), (12, (-2, 1), (-11, -7))):
            for x in range(x0, x1 + 1):
                for y in range(y0, y1 + 1):
                    h.set(x, y, z, K['c' if y == y1 else 'C'])


# ---------------------------------------------------------------------- body

PLATE_T = [
    '..OOOOOOOOOOOO..',
    '..OOOOOOOOOOOO..',
    '..CCCCCCCCCCCC..',
    '..CCCCCCCCCCCC..',
    '..CCCCCCCCCCCC..',
    '..CCCCCCCCCCCC..',
    '..ccCCCCCCCCcc..',
    '..YYcCCCCCCcYY..',
    '..yYYCCCCCCYYy..',
    '....YCCCCCCY....',
    '....YCCCCCCY....',
    '....YCCCCCCY....',
    '....YcCCCCcY....',
    '....yccccccy....',
]


def body(c):
    b = c['body']
    for p in b.surface():
        b.set(*p, suit(*p))
    # chest: a wide plate stepping in to a narrow one that runs down to the belt, gold along every step
    art(b, 'front', PLATE_T, K, depth=1, at=(0, 5))
    art(b, 'front', PLATE_T[:9], K, depth=2, at=(0, 5))
    # the belt: leather all round, a pouch either side, a square steel buckle
    ring(b, (19, 22), K['L'])
    b.paint(lambda x, y, z: y in (21, 22) and not b.inside(x, y, z), K['l'])
    for xs in ((-7, -5), (4, 6)):
        b.fill(xs, (19, 22), -6, K['l'])
        b.fill(xs, (19, 20), -6, K['L'])
    b.fill((-3, 2), (19, 22), -6, K['B'])
    b.fill((-3, 2), (21, 22), -6, K['b'])
    b.fill((-1, 0), (20, 21), -6, K['x'])
    # a cream tasset hanging from the buckle
    b.fill((-2, 1), (23, 26), -5, K['C'])
    b.fill((-2, 1), (25, 26), -5, K['c'])
    scarf(c)


def scarf(c):
    """A thick green roll under the chin, two pixels proud of the chest, hollow at the top where the neck goes in,
    drooping to a blunt point; and a band of it across the back."""
    b = c['body']
    for x in range(-8, 8):
        for y in range(0, 5):
            hollow = -4 <= x <= 3 and y < 2
            for z in range(-8, -4):
                if hollow and z < -5:
                    continue
                col = 'u' if hollow else 'q' if y < 2 else 'G' if y < 4 else 'g'
                b.set(x, y, z, K[col])
        for z in range(4, 7):
            for y in range(0, 4):
                b.set(x, y, z, K['G' if y < 3 else 'g'])
    b.fill((-4, 3), 2, (-8, -5), K['q'])
    b.fill((-6, 5), (5, 6), (-8, -5), K['G'])
    b.fill((-6, 5), 6, (-8, -5), K['g'])
    b.fill((-3, 2), 6, (-8, -5), K['G'])
    b.fill((-3, 2), 7, (-7, -5), K['g'])


# ---------------------------------------------------------------------- arms

def arm(c, side):
    a = c[side]
    out = -1 if side == 'right_arm' else 1
    xo, xi = (a.x0, a.x1) if out < 0 else (a.x1, a.x0)       # outermost and innermost columns of the arm

    def xs(inner, beyond):
        """x range from `inner` columns in from the body side to `beyond` voxels past the outer side."""
        lo, hi = sorted((xi + inner * out, xo + beyond * out))
        return range(lo, hi + 1)

    def body_side(x, y, z):
        return (x - xi) * -out > 0

    for p in a.surface():
        a.set(*p, suit(*p))
    a.paint(lambda x, y, z: y >= 17, K['u'])                  # the glove
    # pauldron: a small cap, a big block overhanging the shoulder, a lower step, then gold
    for x in xs(0, -2):
        a.fill(x, (-6, -5), (-3, 2), K['O'])
    for x in xs(0, 2):
        for z in range(-5, 5):
            for y in range(-4, 5):
                if a.inside(x, y, z):
                    continue
                beyond = (x - xo) * out
                if y >= 0 and beyond > 1:
                    continue                                  # the lower step is narrower
                if y >= 3 and beyond > 1:
                    continue
                col = 'O' if y < -2 else 'C' if y < 1 else 'c' if y < 3 else 'Y'
                a.set(x, y, z, K[col])
    # a gold band and a cream bracer round the forearm, with a guard over the back of the hand
    ring(a, (11, 12), K['Y'], skip=body_side)
    ring(a, (13, 16), K['C'], skip=body_side)
    a.paint(lambda x, y, z: y == 13 and not a.inside(x, y, z), K['O'])
    a.paint(lambda x, y, z: y == 16 and not a.inside(x, y, z), K['c'])
    a.fill(xo + out, (17, 18), (-3, 2), K['C'])


# ---------------------------------------------------------------------- legs

def leg(c, side):
    l = c[side]
    out = -1 if side == 'right_leg' else 1
    xo = l.x0 if out < 0 else l.x1

    def inner_side(x, y, z):
        return (x - xo) * out < -7

    for p in l.surface():
        l.set(*p, suit(*p))
    # a leather strap and a cream tasset down the thigh, stepping out to a gold tip
    strap, t0 = xo - out, xo - 2 * out
    l.fill(strap, (0, 5), -5, K['l'])
    for x in (t0, t0 - out):
        l.fill(x, (1, 6), -5, K['C'])
    for x in (xo, strap, t0):
        l.fill(x, (6, 7), -5, K['Y'])
    l.fill(t0, 7, -5, K['y'])
    # knee guard: a block two voxels proud, gold tabs at its sides, a tan band beneath
    l.fill((-3, 2), (9, 12), (-6, -5), K['C'])
    l.fill((-3, 2), 9, (-6, -5), K['O'])
    l.fill((-3, 2), 12, (-6, -5), K['c'])
    for x in (-4, 3):
        l.fill(x, (10, 11), -5, K['Y'])
    l.fill((-3, 2), (13, 14), -5, K['Y'])
    l.fill((-3, 2), 14, -5, K['y'])
    # round the outside and the back: a leather flap on the hip, and the knee guard's gold band
    l.fill(xo + out, (0, 5), (-4, 1), K['l'])
    l.fill(xo + out, (0, 1), (-4, 1), K['L'])
    ring(l, (10, 11), K['Y'], skip=lambda x, y, z: inner_side(x, y, z) or z < -4 or (x - xo) * out < 0 and z < 4)
    l.paint(lambda x, y, z: y == 11 and z > -5 and not l.inside(x, y, z), K['y'])
    # boots: a cream cuff, a longer foot with a toe, a dark sole; a gap is left between the two feet
    xin = xo - 7 * out                                        # the innermost column of this leg
    for x in range(-5, 5):
        for z in range(-6, 5):
            if l.inside(x, 20, z) or x == xin + out or (x - xo) * out > 1:
                continue
            if x == xin and z > -5:
                continue
            toe = z == -6
            if toe and x in (xin, xo + out):
                continue
            for y in range(17, 24):
                if toe and y < 20:
                    continue
                col = 'u' if y >= 22 else 'O' if y in (17, 20) else 'c' if y == 19 else 'C'
                l.set(x, y, z, K[col])
    l.paint(lambda x, y, z: y >= 22, K['u'])


# ---------------------------------------------------------------------- cape

def cape(c, hooded):
    """Seen from behind (column 0 at the viewer's left): cream in broad folds, widening as it falls, the green cross
    in the middle of the back, and a hem that steps down to a point in green and gold."""
    fold = 'cCCCOOCCcCCcCCOOCCCc'
    W = c.cape_w
    for row in range(45):
        inset = 3 if row < 10 else 2 if row < 22 else 1 if row < 32 else 0
        for col in range(inset, W - inset):
            edge = min(col, W - 1 - col)
            end = 39 if edge < 4 else 42 if edge < 7 else 44
            if row > end:
                continue
            ch = fold[col]
            green_from = 29 if edge < 4 else 33 if edge < 6 else 37
            if row >= green_from:
                ch = 'G' if (col + row // 3) % 7 else 'g'
            if row > end - 3:
                ch = 'Y' if row < end else 'y'
            # the green keeps the tips apart: gold only on each step's own columns
            if row > end - 3 and edge in (3, 6):
                ch = 'y'
            c.cape(col, row, 0, K['g'])
            c.cape(col, row, 1, K[ch])
    # the cross
    for row in range(9, 27):
        half = 3 if 14 <= row <= 17 else 2 if 12 <= row <= 20 else 1
        for col in range(10 - half, 10 + half):
            c.cape(col, row, 1, K['g'])
    for row in (15, 16):
        for col in range(4, 16):
            c.cape(col, row, 1, K['g'])
    if hooded:
        # the scarf's tail lies over the top of the cape
        for row in range(0, 7):
            half = 7 if row < 3 else 6 if row < 5 else 4 if row < 6 else 3
            for col in range(10 - half, 10 + half):
                c.cape(col, row, 2, K['G'] if row < 5 else K['g'])
    else:
        # the hood, down: a thick cream roll across the shoulders, over the scarf
        for row in range(0, 6):
            half = 7 if row < 4 else 5
            for col in range(10 - half, 10 + half):
                c.cape(col, row, 2, K['C'] if row < 5 else K['c'])
                if row < 4:
                    c.cape(col, row, 3, K['O'] if row == 0 else K['C'] if row < 3 else K['c'])
        for row in range(1, 3):
            for col in range(5, 15):
                c.cape(col, row, 4, K['O'] if row == 1 else K['C'])
        for row in (6, 7):
            half = 4 if row == 6 else 3
            for col in range(10 - half, 10 + half):
                c.cape(col, row, 2, K['G'] if row == 6 else K['g'])


# ---------------------------------------------------------------------- finer details, at quarter-pixel voxels

def star(put, cx, cy, up, down, across, wide=2):
    """A slim four-point star centred on column cx: a long ray down, a short one up, one to each side, each tapering
    to a point. put(x, y, colour letter)."""
    for y in range(cy - up, cy + down + 1):
        d = abs(y - cy)
        half = wide if d < 2 else 2 if d < wide * 2 - 1 else 1 if d < 4 * wide - 3 else 0
        for x in range(cx - half, cx + half + 1):
            put(x, y, 'y' if y in (cy - up, cy + down) else 'Z' if x <= cx and y <= cy else 'Y')
    for x in range(cx - across, cx + across + 1):
        d = abs(x - cx)
        half = 2 if d < 2 else 1 if d < 2 * wide else 0
        for y in range(cy - half, cy + half + 1):
            put(x, y, 'y' if d == across else 'Z' if x <= cx and y <= cy else 'Y')


def details(c):
    b = c['body']

    def on_chest(x, y, ch):
        # stand it one quarter-pixel proud of whatever is there
        z = min(p[2] for p in b.vox if p[0] == x and p[1] == y)
        b.set(x, y, z - 1, K[ch])
    star(on_chest, 0, 20, 5, 15, 9)

    def on_cape(x, y, ch):
        col = c.cape_w // 2 + x
        c.cape(col, y, 4, K[ch])
    star(on_cape, 0, 32, 11, 18, 10, wide=3)


def build(hooded=False):
    c = Costume('savior_hooded' if hooded else 'savior')
    head(c, hooded)
    body(c)
    arm(c, 'right_arm')
    arm(c, 'left_arm')
    leg(c, 'right_leg')
    leg(c, 'left_leg')
    cape(c, hooded)
    c = c.upsample(2)
    details(c)
    return c
