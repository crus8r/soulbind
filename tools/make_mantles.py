"""Makes the mantle armor textures and the petrified skins from the game's own block textures.

A mantle is the shape of vanilla iron armor, filled with a block's texture and keeping the armor's light and shade.
A petrified skin is a block texture tiled over a 64x64 sheet, laid over a creature's model in place of its own skin.

Usage: python3 tools/make_mantles.py <minecraft client jar>
"""
import io, sys, zipfile
from PIL import Image

jar = zipfile.ZipFile(sys.argv[1])
out = "src/main/resources/assets/omnispell/textures/entity"


def load(path):
    return Image.open(io.BytesIO(jar.read("assets/minecraft/textures/" + path))).convert("RGBA")


MANTLES = {
    "nether_brick": "nether_bricks", "stone": "stone", "deepslate": "deepslate_bricks", "ice": "packed_ice",
    "prismarine": "prismarine_bricks", "moss": "moss_block", "quartz": "quartz_block_side", "blackstone": "blackstone",
    "obsidian": "obsidian", "red_nether_brick": "red_nether_bricks", "calcite": "calcite", "copper": "oxidized_copper",
    "amethyst": "amethyst_block", "sandstone": "sandstone", "mud_brick": "mud_bricks", "purpur": "purpur_block",
    "iron": "iron_block",
}

for shape, suffix in (("entity/equipment/humanoid/iron.png", ""), ("entity/equipment/humanoid_leggings/iron.png", "_legs")):
    armor = load(shape)
    w, h = armor.size
    shade = [p for p in armor.getdata() if p[3] > 0]
    mean = sum((r + g + b) / 3 for r, g, b, a in shade) / max(1, len(shade))
    for name, block in MANTLES.items():
        tex = load("block/" + block + ".png")
        tw, th = tex.size[0], tex.size[0]  # animated textures are strips: take the first frame
        img = Image.new("RGBA", (w, h))
        for y in range(h):
            for x in range(w):
                r, g, b, a = armor.getpixel((x, y))
                if a == 0:
                    continue
                k = 0.55 + 0.45 * ((r + g + b) / 3) / mean  # keep the armor's light and shade
                tr, tg, tb, ta = tex.getpixel((x % tw, y % th))
                img.putpixel((x, y), (min(255, int(tr * k)), min(255, int(tg * k)), min(255, int(tb * k)), 255))
        img.save(f"{out}/mantle/{name}{suffix}.png")

for name, block in {"stone": "stone", "ice": "packed_ice"}.items():
    tex = load("block/" + block + ".png")
    tw = tex.size[0]
    img = Image.new("RGBA", (64, 64))
    for y in range(64):
        for x in range(64):
            img.putpixel((x, y), tex.getpixel((x % tw, y % tw))[:3] + (255,))
    img.save(f"{out}/petrified/{name}.png")
print("made", len(MANTLES) * 2, "mantle textures and 2 petrified skins")

# A conjured creature's coat: its element's stuff, tiled over its own shape (tinted where the game tints the block).
COATS = {
    "fire": ("magma", None), "water": ("water_still", (63, 118, 228)), "ice": ("packed_ice", None),
    "wind": ("white_concrete_powder", (214, 236, 240)), "storm": ("deepslate", (150, 165, 200)), "stone": ("stone", None),
    "nature": ("moss_block", None), "light": ("glowstone", None), "shadow": ("blackstone", None), "void": ("obsidian", None),
    "blood": ("nether_wart_block", None), "arcane": ("amethyst_block", None),
}
import os
os.makedirs(f"{out}/elemental", exist_ok=True)
for name, (block, tint) in COATS.items():
    tex = load("block/" + block + ".png")
    tw = tex.size[0]
    img = Image.new("RGBA", (64, 64))
    for y in range(64):
        for x in range(64):
            r, g, b, a = tex.getpixel((x % tw, y % tw))
            if tint:
                r, g, b = r * tint[0] // 255, g * tint[1] // 255, b * tint[2] // 255
            img.putpixel((x, y), (r, g, b, 255))
    img.save(f"{out}/elemental/{name}.png")
print("made", len(COATS), "elemental coats")
