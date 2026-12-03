"""Paints the conjured eagle's skin: a dark brown body and wings with feather lines, white head and tail, yellow
beak and feet. The layout follows the boxes in EagleRender (64x64).

Usage: python3 tools/make_eagle.py
"""
import random
from PIL import Image

random.seed(7)
img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
BROWN = [(74, 47, 28), (84, 54, 32), (66, 41, 24), (92, 60, 36)]
DARK = [(48, 31, 19), (56, 36, 22), (42, 27, 16)]
WHITE = [(240, 238, 230), (230, 228, 220), (248, 247, 242)]
YELLOW = [(236, 178, 40), (222, 160, 30)]


def box(u, v, w, h, d, palette, streak=None):
    for y in range(v, v + d + h):
        for x in range(u, u + 2 * d + 2 * w):
            top = y < v + d
            if top and (x < u + d or x >= u + d + 2 * w):
                continue  # the unused corners of a box's sheet
            c = random.choice(palette)
            if streak and (x + y) % streak == 0:
                c = tuple(max(0, k - 18) for k in c)
            img.putpixel((x, y), c + (255,))


box(0, 0, 4, 4, 5, WHITE)                 # head
box(20, 0, 2, 2, 3, YELLOW)               # beak
box(32, 0, 2, 1, 1, YELLOW)               # its hook
box(0, 10, 5, 5, 9, BROWN, streak=3)      # body
box(0, 26, 7, 1, 8, BROWN, streak=2)      # inner wing
box(32, 26, 7, 1, 7, DARK, streak=2)      # wing tip
box(0, 36, 6, 1, 5, WHITE)                # tail
box(24, 36, 1, 3, 1, YELLOW)              # leg
box(30, 36, 2, 1, 2, YELLOW)              # talons
# the head's sides each get a dark eye with a golden ring, toward the beak
for x, y in ((1, 6), (12, 6)):
    img.putpixel((x, y), (20, 16, 10, 255))
    img.putpixel((x + (1 if x < 5 else -1), y), (200, 150, 40, 255))
# the long flight feathers: light lines along the tips' undersides and edges
for x in range(39, 53):
    if x % 2 == 0:
        for y in range(26, 33):
            r, g, b, a = img.getpixel((x, y))
            if a:
                img.putpixel((x, y), (min(255, r + 22), min(255, g + 16), min(255, b + 10), 255))
img.save("src/main/resources/assets/omnispell/textures/entity/conjured_eagle.png")
print("eagle painted")
