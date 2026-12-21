"""Ava: purple, gold and black. Black hair with blonde locks framing the face, a spiked gold crown, square glasses,
a purple cowl with a gold ring clasp, steel shoulders, a long purple cape. No sword."""
from voxel import Costume, CAPE_W

BLONDE, BLONDE_H, BLONDE_S = '#efdca6', '#fbf0cc', '#cdb57c'
DARK, DARK_H, DARK_S = '#1b1920', '#2a2631', '#121016'
SKIN, SKIN_S, MOUTH = '#eaaa84', '#d8946e', '#c98262'
EYE, EYE_L, EYE_W = '#8034bd', '#a865e0', '#f2eef7'
FRAME, FRAME_L = '#231d2b', '#3a3144'
PURPLE, PURPLE_L, PURPLE_D, PURPLE_S = '#5e1b90', '#8034bd', '#3f1468', '#2a0c48'
BLACK, BLACK_H = '#1d1b22', '#2b2832'
STEEL, STEEL_H, STEEL_D = '#5c5967', '#85818f', '#45424e'
GOLD, GOLD_L, GOLD_D = '#c58f3e', '#f0c470', '#8a5f25'


def head(c):
    h = c['head']
    h.base(SKIN)
    # glasses: square frames round two-pixel eyes, a bridge between; purple eyes with a white glint
    for (a, e) in ((-4, -1), (0, 3)):
        for x in range(a + 1, e):
            h.set(x, -6, -4, FRAME)
        for y in (-5, -4):
            h.set(a, y, -4, FRAME_L if y == -4 else FRAME); h.set(e, y, -4, FRAME_L if y == -4 else FRAME)
    h.set(-1, -3, -4, SKIN_S); h.set(0, -3, -4, SKIN_S)     # the nose under the bridge
    for (x0, glint) in ((-3, -3), (1, 1)):
        h.set(x0, -5, -4, EYE_W if glint == x0 else EYE)
        h.set(x0 + 1, -5, -4, EYE)
        h.set(x0, -4, -4, EYE_L)
        h.set(x0 + 1, -4, -4, EYE)
    h.set(-1, -1, -4, MOUTH); h.set(0, -1, -4, MOUTH)
    # hair on the head itself: black on top, the sides above the ears and the back
    h.paint(lambda x, y, z: y <= -8 or z >= 0 or (z >= -3 and y <= -5 and x in (-4, 3)), DARK)
    h.paint(lambda x, y, z: x in (-4, 3) and -3 <= z <= -1 and y >= -4, lambda x, y, z: BLONDE if (y + z) % 3 else BLONDE_H)
    h.paint(lambda x, y, z: z == -4 and y == -7 and x in (-4, -3, 2, 3), DARK)
    # black chunky hair over the top, sides and back, hanging down behind
    for x in range(-5, 5):
        for y in range(-9, 2):
            for z in range(-5, 6):
                if h.inside(x, y, z):
                    continue
                if z == -5:
                    continue
                if y == -9 and (x in (-5, 4) or z == 5):
                    continue
                if y > -7 and z < 0:
                    continue          # the face sides are the blonde locks
                if y >= 0 and z < 3:
                    continue
                strand = (x + (1 if y > -4 else 0)) % 3 == 0
                shade = DARK_H if strand and (z >= 3 or y <= -8) else DARK_S if (x + 2 * z + y) % 7 == 0 else DARK
                h.set(x, y, z, shade)
    # chunky clumps at the back and the crown of the head
    for (x, y, z) in ((-5, -3, 5), (4, -3, 5), (-2, 1, 6), (1, 1, 6), (-4, -1, 6), (3, -1, 6), (-1, -2, 6), (0, -5, 6)):
        h.fill((x, x + 1), (y, y + 1), z, DARK)
    # blonde locks framing the face, standing out at both sides: tapered, with darker roots blending into the black
    shape = {-7: (-4, -2), -6: (-5, -2), -5: (-5, -1), -4: (-5, -1), -3: (-5, -1), -2: (-5, -1), -1: (-4, -1), 0: (-4, -2)}
    for side in (-1, 1):
        xo = -5 if side < 0 else 4
        for y, (z0, z1) in shape.items():
            for z in range(z0, z1 + 1):
                if z == z1 and y <= -4:
                    shade = DARK_H          # the roots, where the lock meets the black hair
                elif z == z0:
                    shade = BLONDE_S
                elif (z - y) % 4 == 0:
                    shade = BLONDE_H
                else:
                    shade = BLONDE if y < -1 else BLONDE_S
                h.set(xo, y, z, shade)
        h.fill(xo + side, (-5, -1), (-4, -3), lambda x, y, z: BLONDE_S if y >= -2 or z == -3 else BLONDE)
        h.set(xo, 1, -3, BLONDE_S)
    # black fringe across the forehead
    h.fill((-4, 3), -8, -5, lambda x, y, z: DARK_H if x in (-2, 1) else DARK)
    h.fill((-4, -3), -7, -5, DARK); h.fill((2, 3), -7, -5, DARK)
    # the crown: a black band with a gold rim, tall spikes and a centre ornament at the front
    for x in range(-5, 5):
        for z in range(-5, 6):
            if -4 <= x <= 3 and -4 <= z <= 4:
                continue
            if (x in (-5, 4)) and (z in (-5, 5)):
                continue
            h.set(x, -9, z, BLACK)
            h.set(x, -10, z, GOLD)
    spikes = [(-4, -5, 2), (3, -5, 2), (-2, -5, 1), (1, -5, 1), (-5, -2, 2), (4, -2, 2), (-5, 2, 2), (4, 2, 2), (-2, 5, 2), (1, 5, 2)]
    for (x, z, tall) in spikes:
        for k in range(tall):
            h.set(x, -11 - k, z, GOLD if k < tall - 1 else GOLD_L)
    # the ornament: a gold diamond with a dark gem, rising above the band
    h.fill((-1, 0), (-14, -11), -5, GOLD)
    h.set(-1, -14, -5, GOLD_L); h.set(0, -14, -5, GOLD_L)
    h.fill((-1, 0), (-12, -12), -6, GOLD_D)
    h.set(-2, -12, -5, GOLD); h.set(1, -12, -5, GOLD)
    h.set(-1, -11, -6, PURPLE); h.set(0, -11, -6, PURPLE_L)
    # black inside the crown on the hair top
    h.fill((-4, 3), -9, (-4, 4), DARK)
    h.fill((-4, 3), -10, (-3, 3), DARK)


def body(c):
    b = c['body']
    b.base(BLACK)
    b.paint(lambda x, y, z: z == 1, PURPLE_D)
    # breastplate: dark with gold V filigree
    v = {2: (-3, 2), 3: (-2, 1), 4: (-2, 1), 5: (-1, 0), 6: (-1, 0)}
    for y, (a, e) in v.items():
        b.set(a, y, -2, GOLD); b.set(e, y, -2, GOLD)
    b.set(-1, 7, -2, GOLD); b.set(0, 7, -2, GOLD)
    b.paint(lambda x, y, z: z == -2 and y >= 8, lambda x, y, z: PURPLE if -1 <= x <= 0 or y >= 10 else PURPLE_D)
    b.paint(lambda x, y, z: x in (-4, 3) and y >= 1, PURPLE_D)
    b.paint(lambda x, y, z: z == -2 and y == 8 and x in (-2, 1), GOLD)
    # raised bust, glossy
    for x in range(-3, 3):
        if x in (-1, 0):
            continue
        b.set(x, 3, -3, BLACK_H if x in (-2, 1) else BLACK)
        b.set(x, 4, -3, BLACK)
    # cowl: a thick purple scarf round the neck
    for x in range(-5, 5):
        for z in range(-4, 3):
            if -4 <= x <= 3 and -2 <= z <= 1:
                continue
            col = PURPLE_L if (x + z) % 4 == 0 else PURPLE
            b.set(x, -1, z, col)
            b.set(x, 0, z, PURPLE_D if z == 2 else col)
            if z <= -3:
                b.set(x, 1, z, PURPLE_D if x in (-5, 4) else PURPLE)
    b.fill((-3, 2), 2, -3, PURPLE_D)
    # the gold ring clasp with a cross at the throat
    ring = [(-2, -1), (-1, -1), (0, -1), (1, -1), (-2, 0), (1, 0), (-2, 1), (-1, 1), (0, 1), (1, 1)]
    for (x, y) in ring:
        b.set(x, y, -5, GOLD)
    b.set(-1, 0, -5, GOLD_L); b.set(0, 0, -5, GOLD_D)
    # long purple tabard down the front between the legs, darker at its edges, a gold hem and a small diamond
    for y in range(9, 21):
        for x in range(-2, 2):
            edge = x in (-2, 1)
            b.set(x, y, -3, PURPLE_D if edge else (PURPLE_L if x == -1 and y < 15 else PURPLE))
    b.fill((-2, 1), 21, -3, GOLD)
    b.fill((-1, 0), 22, -3, GOLD_D)
    b.set(-1, 11, -4, GOLD_L); b.set(0, 11, -4, GOLD)
    b.set(-1, 12, -4, GOLD); b.set(0, 12, -4, GOLD_D)


def arm(c, side):
    a = c[side]
    a.base(PURPLE_D)
    out = -1 if side == 'right_arm' else 1
    xo = a.x0 if out < 0 else a.x1
    xi = a.x1 if out < 0 else a.x0
    a.paint(lambda x, y, z: x == xi or z == a.z1, BLACK)
    a.paint(lambda x, y, z: y >= 8, BLACK)
    # a lit fold down the outer sleeve, and a gold cuff at the wrist
    a.paint(lambda x, y, z: x == xo and z == a.z0 + 1 and 1 <= y <= 7, PURPLE)
    a.paint(lambda x, y, z: z == a.z0 and x != xi and 1 <= y <= 7, lambda x, y, z: PURPLE if y < 6 else PURPLE_D)
    a.shell((7, 7), lambda x, y, z: GOLD_L if z < a.z0 else GOLD)
    # steel shoulder plates with gold edges
    a.fill((a.x0 - 1, a.x1 + 1), -3, (a.z0 - 1, a.z1 + 1), lambda x, y, z: STEEL_H if abs(z) < 2 else STEEL)
    a.shell((-2, -1), lambda x, y, z: STEEL)
    a.shell((0, 0), GOLD)
    a.fill(xo + 2 * out, (-2, 0), (a.z0, a.z1), lambda x, y, z: GOLD if y == 0 else STEEL_D)
    a.fill(xi - out, (-3, 0), (a.z0 - 1, a.z1 + 1), None)


def leg(c, side):
    l = c[side]
    l.base(BLACK)
    l.paint(lambda x, y, z: z == -2 and y == 5 and -1 <= x <= 0, GOLD)
    l.set(-1, 5, -3, GOLD); l.set(0, 5, -3, GOLD_L); l.set(-1, 4, -3, GOLD_D); l.set(0, 6, -3, GOLD_D)
    # boots with gold cuffs
    l.shell((8, 8), GOLD)
    l.paint(lambda x, y, z: y >= 9, lambda x, y, z: DARK_S if y == 11 else BLACK)


def cape(c):
    L = 23
    W = CAPE_W
    folds = [PURPLE_D, PURPLE, PURPLE_L, PURPLE, PURPLE_D, PURPLE_D, PURPLE, PURPLE_L, PURPLE, PURPLE_D]
    for col in range(W):
        # the hem dips a little between folds
        n = L - (1 if col in (0, W - 1) else 0) - (1 if folds[col] == PURPLE_D and col not in (0, W - 1) else 0)
        for row in range(n):
            outer = folds[col]
            if row <= 1:
                outer = PURPLE if outer == PURPLE_D else PURPLE_L      # the shoulders catch the light
            elif row >= n - 6 and outer == PURPLE_L:
                outer = PURPLE                                      # folds soften towards the bottom
            if col in (0, W - 1):
                outer = PURPLE_S if row > 2 else PURPLE_D
            if row == n - 2:
                outer = GOLD if col not in (0, W - 1) else GOLD_D
            elif row == n - 1:
                outer = PURPLE_S
            c.cape(col, row, 0, PURPLE_S)
            c.cape(col, row, 1, outer)
    # gathered at the shoulders under the cowl
    for col in range(1, W - 1):
        c.cape(col, 0, 2, PURPLE_D)


def build():
    c = Costume('ava')
    head(c)
    body(c)
    arm(c, 'right_arm'); arm(c, 'left_arm')
    leg(c, 'right_leg'); leg(c, 'left_leg')
    cape(c)
    return c
