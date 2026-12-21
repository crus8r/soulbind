"""python3 compare.py savior|savior_hooded|ava out.png : the model's front, back and side next to the sheet's."""
import sys, os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from PIL import Image
import voxel, ref


def build(name):
    if name.startswith('savior'):
        import savior
        return savior.build(name.endswith('hooded')), ref.SAVIOR
    import ava
    return ava.build(), ref.AVA


def crop(sheet, view, H):
    cx, axis, sign = sheet.views[view]
    s = sheet.s
    x0, x1 = cx - 10 * s, cx + 10 * s
    y0, y1 = sheet.feet - 37 * s, sheet.feet + 0.5 * s
    im = sheet.img.crop((int(x0), int(y0), int(x1), int(y1)))
    return im.resize((int(im.width * H / im.height), H))


if __name__ == '__main__':
    c, sheet = build(sys.argv[1])
    vox = c.world()
    H = 640
    tiles = []
    for yaw, view in ((0, 'front'), (180, 'back'), (-90, 'right'), (90, 'left')):
        r = voxel.render(vox, yaw, 8, pitch_deg=0)
        r = r.resize((int(r.width * H / r.height), H), Image.NEAREST)
        tiles += [crop(sheet, view, H), r]
    W = sum(t.width for t in tiles) + 6 * len(tiles)
    out = Image.new('RGB', (W, H), (30, 30, 30))
    x = 0
    for t in tiles:
        out.paste(t, (x, 0))
        x += t.width + 6
    out.save(sys.argv[2])
