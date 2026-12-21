"""Savior: cream, green and charcoal. Curly brown hair with a beige streak, black face mask, green scarf, cape with a star."""
import math
from voxel import Costume, CAPE_W, rgb, mix

HAIR = ['#2c201a', '#33251e', '#3a2a22', '#45332a', '#5a4334']        # darkest .. highlight
STREAK = ['#b9a080', '#cbb393', '#d8c4a8', '#e6d6bc', '#efe3cc']
SKIN, SKIN_S, SKIN_D = '#bb8259', '#a96f4a', '#8f5c3c'
EYE_W, EYE_G = '#e9e5da', '#3b6a35'
MASK, MASK_H, MASK_S = '#1c1a1c', '#2a2729', '#141214'
GREEN_D, GREEN, GREEN_L = '#1b3123', '#24412e', '#2f5639'
CREAM, CREAM_S, CREAM_D, OFFW = '#e8ddc7', '#d6c8ad', '#bfae90', '#f2ebdd'
GOLD, GOLD_D, GOLD_L = '#c39a5a', '#9a733f', '#ddb97a'
TAN = '#c4a679'
UNDER, UNDER_S, UNDER_H = '#2a2628', '#201d1f', '#353033'
BELT, BELT_D, BUCKLE, BUCKLE_D, BUCKLE_L = '#4b3527', '#3a281d', '#a88a55', '#76603a', '#d2b47a'
GLOVE = '#1d1a1c'


def curl_palette(pal, d, top):
    """Shade within one curl: lit centre, dark rim; the top of the hair is a little lighter."""
    i = 4 if d < 0.5 else 3 if d < 0.95 else 2 if d < 1.35 else 1
    if top and i < 4 and d < 0.95:
        i += 1
    return pal[min(i, 4)]


def hair_curls():
    """Curl centres around the head: a bumpy mass about 3 above, 2 out to the sides and back."""
    curls = []
    # top layer
    for x in (-4.5, -2.0, 0.5, 3.0):
        for z in (-3.5, -1.0, 1.5, 3.8):
            curls.append((x + (0.6 if z > 0 else 0), -9.6 + (0.5 if (x + z) % 2 < 1 else 0), z))
    # upper ring
    for a in range(0, 360, 30):
        r = math.radians(a)
        x, z = 5.2 * math.sin(r), 5.2 * math.cos(r)
        if z < -3.2:
            continue  # leave the face open
        curls.append((x * 0.98 - 0.5, -7.4 + (0.6 if a % 60 else 0), z - 0.5))
    # lower ring at the sides and back
    for a in range(30, 331, 30):
        r = math.radians(a)
        x, z = 5.0 * math.sin(r), 5.0 * math.cos(r)
        if z < -2.5:
            continue
        curls.append((x - 0.5, -4.6 - (0.5 if a % 60 else 0), z - 0.5))
    # back, hanging a little lower
    for x in (-3.0, -0.5, 2.0):
        curls.append((x, -2.4, 4.6))
    # front: the curls over the forehead
    for x, y in ((-4.2, -7.2), (-2.3, -7.6), (-0.4, -7.3), (1.6, -7.7), (3.4, -7.2)):
        curls.append((x, y, -4.9))
    return curls


def head(c, hooded=False):
    h = c['head']
    h.base(SKIN)
    # face
    for x in range(-4, 4):
        h.set(x, -5, -4, SKIN)
    h.set(-3, -4, -4, EYE_W); h.set(-2, -4, -4, EYE_G)
    h.set(1, -4, -4, EYE_G); h.set(2, -4, -4, EYE_W)
    for x in (-3, -2, 1, 2):
        h.set(x, -5, -4, SKIN_D)  # brows
    # the mask over the nose and mouth, wrapping round the sides
    h.paint(lambda x, y, z: y >= -3 and z <= -1, MASK)
    h.fill((-4, 3), (-3, -1), -5, lambda x, y, z: MASK_H if y == -3 else MASK)
    h.fill((-4, 3), -3, -6, None)
    for x in (-4, 3):
        h.fill(x + (-1 if x < 0 else 1), (-3, -1), (-4, -2), MASK)
    # under the hair the head is hair coloured
    h.paint(lambda x, y, z: y <= -6 or z >= 1 or (z >= -2 and y <= -3), HAIR[1])
    if hooded:
        hood(c)
        return
    curls = hair_curls()
    for x in range(-7, 7):
        for y in range(-12, 0):
            for z in range(-6, 7):
                if h.inside(x, y, z):
                    continue
                best = None
                for (cx, cy, cz) in curls:
                    d = math.sqrt((x + 0.5 - cx) ** 2 + (y + 0.5 - cy) ** 2 + (z + 0.5 - cz) ** 2)
                    if d < 1.75 and (best is None or d < best[0]):
                        best = (d, cx, cy, cz)
                if best is None:
                    continue
                d, cx, cy, cz = best
                if z < -4:
                    if y > -6 or not (-5 <= x <= 4):
                        continue  # keep the curls above the eyes and in front of the forehead only
                if y >= -1:
                    continue
                streak = cx > 1.0 and cz < 0.2 and cy < -6.8 and not (cz > -1.5 and cy > -8.5)
                pal = STREAK if streak else HAIR
                h.set(x, y, z, curl_palette(pal, d, y < -9))
    # fill holes against the head so no skin shows above the ears
    for x in range(-5, 5):
        for z in range(-4, 5):
            if (x, -9, z) not in h.vox:
                h.set(x, -9, z, HAIR[2])
    # the streak shows on the head's own top-front-left too
    h.paint(lambda x, y, z: h.inside(x, y, z) and x >= 1 and y <= -7 and z <= -1, STREAK[2])
    # forehead under the bangs
    h.paint(lambda x, y, z: h.inside(x, y, z) and z == -4 and y in (-8, -7), lambda x, y, z: STREAK[1] if x >= 1 else HAIR[1])
    h.paint(lambda x, y, z: h.inside(x, y, z) and z == -4 and y == -6, lambda x, y, z: (STREAK[1] if x >= 1 else HAIR[2]) if x in (-4, -1, 2, 3) else SKIN)


def hood(c):
    h = c['head']
    # Cream hood up over the head, open at the face; a few curls peek out under the rim.
    for x in range(-5, 5):
        for y in range(-10, 1):
            for z in range(-5, 6):
                if h.inside(x, y, z):
                    continue
                # round off the hood's top edges and back corners
                if y == -10 and (x in (-5, 4) or z in (-5, 5)):
                    continue
                if x in (-5, 4) and z == 5 and y <= -8:
                    continue
                if z == -5:
                    # the rim round the face
                    if y <= -7 or x in (-5, 4) or (y >= -2 and x in (-5, -4, 3, 4)):
                        h.set(x, y, z, CREAM_D if y == -7 and -4 <= x <= 3 else CREAM_S)
                    continue
                if y > -1 and z < 4:
                    continue
                # soft folds: darker seams running down the sides and back, lighter on top
                shade = OFFW if y == -10 else CREAM
                if (x in (-5, 4) and z % 3 == 0) or (z == 5 and x in (-2, 1)):
                    shade = CREAM_S
                if y > -3 and (z >= 3 or x in (-5, 4)):
                    shade = CREAM_D if y == 0 else CREAM_S
                h.set(x, y, z, shade)
    # the brim comes forward over the brow, and a soft peak sits at the back of the top
    h.fill((-4, 3), -9, -6, CREAM_S)
    h.fill((-3, 2), -8, -6, CREAM_D)
    h.fill((-2, 1), -11, (1, 4), CREAM)
    h.paint(lambda x, y, z: h.inside(x, y, z) and z == -4 and y == -6, HAIR[2])
    for x in (-3, 0, 2):
        h.set(x, -6, -5, HAIR[3])


def body(c):
    b = c['body']
    b.base(UNDER)
    b.paint(lambda x, y, z: z == 1, UNDER_S)
    b.paint(lambda x, y, z: z == -2 and y >= 10 and x in (-3, 2), UNDER_H)     # folds of the tunic below the belt
    # cream V chest plate, raised one pixel
    rows = {1: (-4, 3), 2: (-4, 3), 3: (-3, 2), 4: (-3, 2), 5: (-2, 1), 6: (-2, 1), 7: (-1, 0)}
    for y, (a, e) in rows.items():
        for x in range(a, e + 1):
            edge = x in (a, e)
            b.set(x, y, -3, CREAM_S if edge else CREAM)
            b.set(x, y, -2, CREAM_S)
    # gold four-point star on the plate
    for y in range(2, 7):
        b.set(-1, y, -3, GOLD); b.set(0, y, -3, GOLD_L if y < 4 else GOLD)
    for x in (-2, 1):
        b.set(x, 4, -3, GOLD_D)
    b.set(-1, 4, -4, GOLD_L); b.set(0, 4, -4, GOLD)
    # cream sides of the jacket under the arms
    b.paint(lambda x, y, z: x in (-4, 3) and 1 <= y <= 7 and z <= -1, UNDER_H)
    # belt, raised, with two square buckles and a strap hanging down
    for x in range(-5, 5):
        for z in range(-3, 3):
            if b.inside(x, 8, z) and not (x in (-4, 3) or z in (-2, 1)):
                continue
            b.set(x, 8, z, BELT)
            b.set(x, 9, z, BELT_D)
    for bx in (-3, 1):
        b.fill((bx, bx + 1), (8, 9), -3, BUCKLE)
        b.set(bx, 8, -4, BUCKLE_D); b.set(bx + 1, 9, -4, BUCKLE_D)
        b.set(bx + 1, 8, -4, BUCKLE_L); b.set(bx, 9, -4, BUCKLE)
    b.fill((-1, 0), (10, 11), -3, BELT)
    b.fill((-1, 0), 11, -3, BUCKLE_D)
    # cream flaps at the hips
    for x, sx in ((-5, -1), (4, 1)):
        b.fill(x, (9, 11), (-2, 1), CREAM_S)
        b.fill(x, 11, (-2, 1), GOLD_D)
    # scarf: thick green wrap round the neck, draping down the character's left side
    for x in range(-5, 5):
        for z in range(-4, 3):
            if -4 <= x <= 3 and -2 <= z <= 1:
                continue
            col = GREEN if (x + z) % 3 else GREEN_L
            b.set(x, -1, z, col)
            if z <= -3 or z == 2:
                b.set(x, 0, z, GREEN_D if z == 2 else col)
    for x in range(-4, 4):
        b.set(x, -1, -5, GREEN_L if x % 2 else GREEN)   # rolled front of the wrap
    # the end hangs down his left side, over the chest plate
    drape = {1: (0, 3), 2: (1, 3), 3: (1, 3), 4: (2, 3), 5: (2, 3), 6: (2, 3), 7: (3, 3)}
    for y, (a, e) in drape.items():
        for x in range(a, e + 1):
            b.set(x, y, -4, GREEN_D if x == a and y > 1 else GREEN if (x + y) % 3 else GREEN_L)


def arm(c, side):
    a = c[side]
    a.base(UNDER)
    out = -1 if side == 'right_arm' else 1          # which way is outward
    xo = a.x0 if out < 0 else a.x1
    xi = a.x1 if out < 0 else a.x0
    a.paint(lambda x, y, z: z == a.z0 and x == xo and 1 <= y <= 4, UNDER_H)
    a.paint(lambda x, y, z: (x == xi or z == a.z1) and y < 8, UNDER_S)
    a.paint(lambda x, y, z: y >= 8, GLOVE)
    # forearm guard: a cream bracer with a tan rim at the elbow end
    a.shell((5, 7), lambda x, y, z: TAN if y == 5 else CREAM if y == 6 else CREAM_S)
    a.fill(xo + out * 2, (6, 7), (-1, 0), CREAM)
    # shoulder: two stacked plates, the upper one bigger and rounded
    a.shell((-2, 0), lambda x, y, z: CREAM_D if y == 0 else OFFW if y == -2 else CREAM)
    a.fill((a.x0 - 1, a.x1 + 1), -3, (a.z0, a.z1), OFFW)
    a.fill((min(xo, xo + out), max(xo, xo + out)), -3, (a.z0 - 1, a.z1 + 1), OFFW)
    a.fill(xo + out * 2, (-2, 0), (a.z0, a.z1), lambda x, y, z: CREAM if y < 0 else CREAM_D)
    a.fill(xo + out * 2, -3, (a.z0 + 1, a.z1 - 1), OFFW)
    a.shell((1, 2), lambda x, y, z: TAN if y == 2 else CREAM_S)
    a.fill(xo + out * 2, (1, 2), (a.z0 + 1, a.z1 - 1), lambda x, y, z: TAN if y == 2 else CREAM)
    # on the inner side the plates sit against the body: keep them thin there
    a.fill(xi - out, (-3, 2), (a.z0 - 1, a.z1 + 1), None)
    a.fill(xi - out, -3, (a.z0, a.z1), None)


def leg(c, side):
    l = c[side]
    l.base(UNDER)
    out = -1 if side == 'right_leg' else 1
    xo = l.x0 if out < 0 else l.x1
    xi = l.x1 if out < 0 else l.x0
    # trousers: a soft highlight down the front, darker on the inside and back
    l.paint(lambda x, y, z: z == l.z0 and x == (l.x0 + 1 if out < 0 else l.x1 - 1), UNDER_H)
    l.paint(lambda x, y, z: x == xi or z == l.z1, UNDER_S)
    # boots: smooth cream, a little wider than the leg, with a gold-trimmed cuff, a toe cap and a dark sole
    l.paint(lambda x, y, z: y >= 8, lambda x, y, z: CREAM_S if x == xo or z == l.z1 else CREAM)
    l.shell((8, 8), lambda x, y, z: TAN if z < l.z0 else CREAM_S)
    l.shell((9, 10), lambda x, y, z: CREAM_S if z > l.z1 or (x - xo) * out > 0 else CREAM, sides='nsew')
    l.paint(lambda x, y, z: y == 11, UNDER_S)
    l.fill((l.x0, l.x1), (10, 11), l.z0 - 2, lambda x, y, z: UNDER_S if y == 11 else CREAM)
    l.shell((11, 11), UNDER_S)
    # diamond knee plate with gold edges, raised
    plate = {3: (-1, 0), 4: (-2, 1), 5: (-2, 1), 6: (-1, 0)}
    for y, (a, e) in plate.items():
        for x in range(a, e + 1):
            edge = y in (3, 6) or x in (a, e)
            l.set(x, y, -3, GOLD if edge else CREAM)
    l.fill((-1, 0), (4, 5), -4, lambda x, y, z: OFFW if y == 4 else CREAM)
    l.set(-1, 3, -3, GOLD_L); l.set(-2, 4, -3, GOLD_L)
    # cream flap down the outside of the thigh
    l.fill(xo + out, (0, 3), (-2, 1), lambda x, y, z: GOLD_D if y == 3 else CREAM if z < 0 else CREAM_S)
    l.paint(lambda x, y, z: x == xo and y <= 3, CREAM_S)


def cape(c):
    L = 22
    W = CAPE_W
    # pointed hem: longest in the middle, stepping up towards the edges
    def length(col):
        d = abs(col - (W - 1) / 2)
        return L - int(d * 1.3) - (1 if col % 2 else 0)
    for col in range(W):
        n = length(col)
        for row in range(n):
            edge = col in (0, W - 1)
            hem = row >= n - 5
            if edge or hem:
                outer = GREEN_D if hem and row >= n - 2 else GREEN
            else:
                # vertical folds hanging from the shoulders, lit along the top
                outer = OFFW if row <= 1 else CREAM
                if col in (1, 8) and row > 2:
                    outer = CREAM_S
                elif col in (2, 7) and row > 6:
                    outer = CREAM_D if row > n - 9 else CREAM_S
            c.cape(col, row, 0, GREEN_D)          # lining
            c.cape(col, row, 1, outer)
    # four-point star on the back: green, outlined in gold; long points up and down
    cxs, cys = (W - 1) / 2, 8.5
    pts = [(cxs, 1.6), (cxs + 1.7, cys - 1.7), (cxs + 4.7, cys), (cxs + 1.7, cys + 1.7),
           (cxs, 16.4), (cxs - 1.7, cys + 1.7), (cxs - 4.7, cys), (cxs - 1.7, cys - 1.7)]

    def inside(px, py):
        n, hit = len(pts), False
        for i in range(n):
            (x1, y1), (x2, y2) = pts[i], pts[(i + 1) % n]
            if (y1 > py) != (y2 > py) and px < (x2 - x1) * (py - y1) / (y2 - y1) + x1:
                hit = not hit
        return hit
    cells = {(col, row) for col in range(W) for row in range(L) if inside(col + 0.5, row + 0.5)}
    for (col, row) in cells:
        rim = any((col + dx, row + dy) not in cells for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)))
        c.cape(col, row, 1, GOLD if rim else GREEN)


def hanging_hood(c):
    # The hood lies down at the upper back, over the cape's top.
    for col in range(2, 8):
        for row in range(0, 4):
            if row == 3 and col in (2, 7):
                continue
            c.cape(col, row, 2, CREAM if row < 2 else CREAM_S)
    for col in range(3, 7):
        c.cape(col, 0, 3, CREAM)


def build(hooded=False):
    c = Costume('savior_hooded' if hooded else 'savior')
    head(c, hooded)
    body(c)
    arm(c, 'right_arm'); arm(c, 'left_arm')
    leg(c, 'right_leg'); leg(c, 'left_leg')
    cape(c)
    if not hooded:
        hanging_hood(c)
    return c
