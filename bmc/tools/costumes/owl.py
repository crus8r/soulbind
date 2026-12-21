"""Ava's owl: the shape she takes with the owl totem.

Not a costume on the player's body but a small figure of its own, in four pieces the game moves: the body (with the
tail and feet), the head, which turns with her gaze, and two wings, folded at rest and beating in the air.

Coordinates are in pixels, y down, -z the front, the feet at y = 0. Each piece is stored about its pivot (PIVOTS),
which the game's OwlRenderer shares.
"""
import json
import os

from voxel import Bone, faces, rgb

K = {
    'D': '#1e1b26', 'd': '#2f2a3c', 'e': '#3d3650',      # plumage: her black hair
    'C': '#ecdcb4', 'c': '#d2bd8c', 'b': '#b79f6e',      # the face and breast: her blonde
    'P': '#8b3df0', 'p': '#5d22b0', 'W': '#f6f4fb', 'N': '#0b0a10',
    'Y': '#dba95f', 'y': '#b07d43',
}
R = 2  # voxels to a pixel: the eyes want half pixels

# (named apart from the player's own body and head, whose boxes the tool would otherwise cut out of them)
PIVOTS = {'owl_body': (0, 0, 0), 'owl_head': (0, -8, 0), 'wing_right': (-3, -8, 0), 'wing_left': (3, -8, 0)}


class Owl:
    def __init__(self):
        self.bones = {n: Bone(n, R) for n in PIVOTS}

    def px(self, bone, x, y, z, col):
        """One pixel cube at owl coordinates (x, y, z)."""
        px, py, pz = PIVOTS[bone]
        b = self.bones[bone]
        for i in range(R):
            for j in range(R):
                for k in range(R):
                    b.set((x - px) * R + i, (y - py) * R + j, (z - pz) * R + k, K[col])

    def half(self, bone, hx, hy, hz, col):
        """One half-pixel voxel, at half-pixel owl coordinates."""
        px, py, pz = PIVOTS[bone]
        self.bones[bone].set(hx - px * R, hy - py * R, hz - pz * R, K[col])

    def box(self, bone, xs, ys, zs, col):
        for x in range(xs[0], xs[1] + 1):
            for y in range(ys[0], ys[1] + 1):
                for z in range(zs[0], zs[1] + 1):
                    self.px(bone, x, y, z, col(x, y, z) if callable(col) else col)

    def world(self, spread=0.0):
        """The whole owl in half-pixel voxels, wings folded (spread 0) or straight out (1), for previews."""
        vox = {}
        for name, b in self.bones.items():
            px, py, pz = PIVOTS[name]
            for (x, y, z), c in b.vox.items():
                if name.startswith('wing') and spread > 0.5:
                    s = -1 if name == 'wing_right' else 1
                    # turned a quarter about z at the shoulder: what hung down now reaches out
                    x, y = (s * y + (0 if s > 0 else -1), (-x - 1) if s < 0 else x)
                vox[(x + px * R, y + py * R, z + pz * R)] = c
        return vox

    def export(self, res_dir):
        geo = os.path.join(res_dir, 'assets/omnispell/costumes')
        os.makedirs(geo, exist_ok=True)
        with open(os.path.join(geo, 'owl.json'), 'w') as f:
            json.dump({'scale': 1 / R, 'faces': {n: faces(b) for n, b in self.bones.items()}}, f, separators=(',', ':'))


def build():
    o = Owl()
    # ---- body: dark back and sides, a pale flecked breast
    def body(x, y, z):
        if z == -2 and -2 <= x <= 1 and -7 <= y <= -3:
            fleck = (x + 2 * y) % 4 == 0
            return 'b' if fleck else 'C' if y < -4 else 'c'
        return 'd' if (y in (-6, -3) and z > -2) else 'D'
    o.box('owl_body', (-3, 2), (-8, -2), (-2, 2), body)
    # tail: a short fan behind
    o.box('owl_body', (-2, 1), (-4, -2), (3, 3), 'D')
    o.box('owl_body', (-1, 0), (-3, -2), (4, 4), 'd')
    # legs and feet
    for x in (-2, 1):
        o.px('owl_body', x, -1, 0, 'y')
        for z in (-2, -1, 0):
            o.px('owl_body', x, -1 + 0, z, 'Y' if z < 0 else 'y')
    # ---- head: broad and flat-faced
    def head(x, y, z):
        return 'd' if y == -14 and z > -3 else 'D'
    o.box('owl_head', (-4, 3), (-14, -9), (-3, 3), head)
    for x in (-4, 3):                                   # ear tufts
        o.box('owl_head', (x, x), (-15, -15), (-2, 0), 'e')
    # the face: two pale discs, a dark brow between, a gold beak
    for x in range(-3, 3):
        for y in range(-13, -9):
            corner = x in (-3, 2) and y in (-13, -10)
            o.px('owl_head', x, y, -4, 'c' if corner else 'C')
    for x in (-1, 0):
        o.px('owl_head', x, -13, -4, 'D')
    for x in (-1, 0):
        o.px('owl_head', x, -11, -5, 'Y')
    o.px('owl_head', -1, -10, -4, 'y')
    o.px('owl_head', 0, -10, -4, 'y')
    # eyes, in half pixels: a 4x4 purple eye, a dark pupil, a white glint
    for ex in (-3, 1):                                   # the eye's left pixel column
        for i in range(4):
            for j in range(4):
                hx, hy = ex * R + i, -13 * R + j + 1
                edge = (i in (0, 3)) and (j in (0, 3))
                col = 'C' if edge else 'P'
                if 1 <= i <= 2 and 1 <= j <= 2:
                    col = 'N'
                if (i, j) == (1, 1):
                    col = 'W'
                if not edge:
                    for hz in (-5 * R + 1, -4 * R):      # set half a pixel proud of the face
                        o.half('owl_head', hx, hy, hz if hz != -4 * R else -4 * R, col)
                    o.half('owl_head', hx, hy, -4 * R - 1, col)
    # ---- wings: flat against the sides, barred, tapering to the tip
    for name, x in (('wing_right', -4), ('wing_left', 3)):
        for y in range(-8, 0):
            depth = (-2, 3) if y < -3 else (-1, 3) if y < -1 else (0, 3)
            for z in range(depth[0], depth[1] + 1):
                bar = (y + 8) % 3 == 2
                o.px(name, x, y, z, 'e' if bar else 'd' if z == depth[0] else 'D')
    return o


if __name__ == '__main__':
    import sys
    import voxel
    from PIL import Image
    o = build()
    out = sys.argv[1] if len(sys.argv) > 1 else 'owl.png'
    ims = [voxel.render(o.world(sp), yaw, 14, pitch_deg=8) for sp in (0, 1) for yaw in (0, -35, 90, 180)]
    W = sum(i.width for i in ims)
    sheet = Image.new('RGB', (W, max(i.height for i in ims)), (40, 44, 48))
    x = 0
    for i in ims:
        sheet.paste(i, (x, 0))
        x += i.width
    sheet.save(out)
    print(sheet.size, {n: len(b.vox) for n, b in o.bones.items()})
