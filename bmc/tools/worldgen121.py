"""Turns Omnispell's 26.3 worldgen files into the 1.21.1 formats (run from data/omnispell)."""
import json, os, glob, sys

VANILLA = sys.argv[1] if len(sys.argv) > 1 else None  # 1.21.1 data/minecraft, to drop features it lacks
def hexcol(v):
    return int(v.lstrip('#')[-6:], 16) if isinstance(v, str) else v

def state(d):
    out = {"Name": d["id"]}
    if d.get("properties"): out["Properties"] = d["properties"]
    return out

def provider(v):
    if isinstance(v, dict) and "id" in v: return {"type": "minecraft:simple_state_provider", "state": state(v)}
    return v

def fix(o):
    if isinstance(o, dict):
        out = {}
        for k, v in o.items():
            if k == "below_trunk_provider":
                out["dirt_provider"] = {"type": "minecraft:simple_state_provider", "state": {"Name": "minecraft:dirt"}}
                out["force_dirt"] = False
                continue
            if k.endswith("provider") and isinstance(v, dict) and "id" in v: out[k] = provider(v); continue
            out[k] = fix(v)
        return out
    if isinstance(o, list): return [fix(x) for x in o]
    return o

# configured features
os.makedirs("worldgen/configured_feature", exist_ok=True)
for f in glob.glob("worldgen/feature/*.json"):
    d = json.load(open(f)); t = d.pop("type")
    json.dump({"type": t, "config": fix(d)}, open("worldgen/configured_feature/" + os.path.basename(f), "w"), indent=2)
    os.remove(f)
os.rmdir("worldgen/feature")

# placed features: would_survive takes a full state
for f in glob.glob("worldgen/placed_feature/*.json"):
    d = json.load(open(f))
    for p in d["placement"]:
        pr = p.get("predicate")
        if pr and pr.get("type") == "minecraft:would_survive" and isinstance(pr.get("state"), str):
            pr["state"] = {"Name": pr["state"], "Properties": {"stage": "0"}}
    json.dump(d, open(f, "w"), indent=2)

def known(fid):
    if not VANILLA or not fid.startswith("minecraft:"): return True
    return os.path.exists(os.path.join(VANILLA, "worldgen/placed_feature", fid.split(":")[1] + ".json"))

CATS = ["monster", "creature", "ambient", "axolotls", "underground_water_creature", "water_creature", "water_ambient", "misc"]
MOOD = {"block_search_extent": 8, "offset": 2.0, "sound": "minecraft:ambient.cave", "tick_delay": 6000}
for f in glob.glob("worldgen/biome/*.json"):
    d = json.load(open(f)); a = d.pop("attributes", {})
    eff = {}
    old = d.pop("effects", {})
    for k in ("grass_color", "foliage_color", "water_color"):
        if k in old: eff[k] = hexcol(old[k])
    eff["water_fog_color"] = hexcol(old.get("water_fog_color", old.get("water_color", "#050533")))
    eff["sky_color"] = hexcol(a.get("minecraft:visual/sky_color", "#78a7ff"))
    eff["fog_color"] = hexcol(a.get("minecraft:visual/fog_color", "#c0d8ff"))
    eff["mood_sound"] = MOOD
    music = a.get("minecraft:audio/background_music", {}).get("default")
    if music and a.get("minecraft:audio/music_volume", 1.0) > 0:
        eff["music"] = {"sound": music["sound"], "min_delay": music["min_delay"], "max_delay": music["max_delay"], "replace_current_music": False}
    spawns = a.get("minecraft:gameplay/natural_mob_spawns", {}).get("argument", {})
    spawners = {c: [] for c in CATS}
    for cat, lst in spawns.get("spawns_by_category", {}).items():
        for e in lst:
            n = e.get("count", 1)
            lo, hi = (n.get("min_inclusive", 1), n.get("max_inclusive", 1)) if isinstance(n, dict) else (max(1, n // 2) if n > 2 else n, n)
            spawners.setdefault(cat, []).append({"type": e["type"], "weight": e["weight"], "minCount": lo, "maxCount": hi})
    d["spawners"] = spawners
    d["spawn_costs"] = spawns.get("spawn_costs", {})
    d["effects"] = eff
    if isinstance(d.get("carvers"), list): d["carvers"] = {"air": d["carvers"]}
    d["features"] = [[x for x in step if known(x)] for step in d["features"]]
    json.dump(d, open(f, "w"), indent=2)

for f in glob.glob("dimension_type/*.json"):
    d = json.load(open(f)); a = d.get("attributes", {})
    out = {
        "ambient_light": d.get("ambient_light", 0.0),
        "bed_works": a.get("minecraft:gameplay/bed_rule", {}).get("can_set_spawn", "always") != "never",
        "coordinate_scale": d.get("coordinate_scale", 1.0),
        "effects": "minecraft:overworld",
        "has_ceiling": d.get("has_ceiling", False),
        "has_raids": False,
        "has_skylight": d.get("has_skylight", True),
        "height": d["height"], "infiniburn": d["infiniburn"], "logical_height": d["logical_height"], "min_y": d["min_y"],
        "monster_spawn_block_light_limit": d.get("monster_spawn_block_light_limit", 0),
        "monster_spawn_light_level": d.get("monster_spawn_light_level", 0),
        "natural": True,
        "piglin_safe": False,
        "respawn_anchor_works": a.get("minecraft:gameplay/respawn_anchor_works", False),
        "ultrawarm": False,
    }
    json.dump(out, open(f, "w"), indent=2)
print("done")
