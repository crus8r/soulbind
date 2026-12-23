# Omnispell (Fabric, Minecraft 26.3)

Craft your own spells from words of power, in a normal Minecraft world. Based on the
Omnispell web game. The Soul Bind mod is built in: everything Soul Bind did still works,
and its description is kept below.

**Status: playable, still growing.** Built: wands, the Book of Words, word scrolls,
spell crafting and casting, mana, arcane essence, waypoints, potion brewing, arcane
shrines and boss lairs that generate in the world, eleven lair bosses and Razza, runes and
charms, familiars, the enchanted-forest realm, villager trades for scrolls, and a pack
of the few mods Omnispell builds on.

## Install

The easy way: import `omnispell-pack.mrpack` from a release into the Modrinth app or Prism
Launcher. It sets up Fabric and brings Omnispell itself with every mod it builds on.

By hand: put `omnispell-<version>.jar` in your `mods` folder next to Fabric API. Everyone
who plays needs it (it adds screens and key binds). Remove the old `soulbind` jar:
Omnispell replaces it.

## How it plays

- A new player's Soul Bind bundle holds a **starter wand** and the **Book of Words**.
- Open the book (right-click it, or press `G`). On the **Craft** tab pick a kind of
  spell, click a slot, click a word. Craft costs arcane essence. Save the result and it
  goes on the wand you are holding.
- Hold the wand: a bar of five squares appears above your health, each showing its key
  (`Z X C V B` at first). Press a key once to see the spell's name, again to cast. A grey
  cover drains off the square as the spell's cooldown runs. Keys are changed on the
  book's Wand page (Better MC edition; the Spellbook tab on 26.3), where double-tap can also
  be switched off.
- **Left-click** with the wand casts the selected spell; sneak + left-click steps to the
  next slot. If the spell is cooling or the slot is empty, the wand throws a weak arcane
  bolt for 5 Force mana. **Hold right-click** to raise the wand's ward: unseen until
  struck, it turns half of a hit aside, throws the attacker back and drains Barrier mana.
  Sprinting with a wand out is a third faster and spends Phase mana; **double-tap sprint
  in the air** to walk on air for a few seconds of Phase mana. Shift-click the wand in the
  inventory (or sneak + right-click) to carry it in the off hand. `H` shows or hides mana.
  Maxima and Minima are known from the start and do not count against the word limit.
- There are four kinds of spell: Attack, Defense, Environment and Conjuration.
- **Combat spells** (attack, defense, conjuration) are
  written by the Omnispell website's spell generator, unchanged. The same words always
  give the same spell. Each new combination is requested once and then remembered.
- **Environment spells** follow fixed laws: the command and the intention choose one of
  about forty effects (tunnels, craters, pits, moats, walls, domes, pillars, stairs,
  paths, mending, growth, trees, weather, lights, ore-finding, strikes from the sky,
  elemental fields, water breathing and other attunements, teleports, bridges...). The
  base word's element leaves its mark on everything the spell touches (fire scorches,
  ice freezes, water floods, void drags inward) and its tier sets the reach.
- **Words** come from Word Scrolls in structure chests, from librarians, clerics and
  wandering traders for emeralds, and, rarely, from hostile mobs.
  A scroll always teaches a word you do not know. The Wither, the Warden and the Ender
  Dragon each drop a scroll of their own.
- **Wands** are crafted: plank, core, plank of the same wood in a vertical line.
  The wood sets mana bonuses, the core sets how many words a spell may hold.
- **Mana** has five reserves: Barrier, Restoration, Spirit, Phase, Force. Attack spells of
  fire, ice, storm, stone and nature cost Force (as does the wand's bolt); those of shadow,
  light, void, blood and the arcane cost Spirit. A pip on each spell square shows its reserve. Their size
  comes from the wand's wood, your armor material, and the Reservoir and Wellspring
  enchantments.
- **Arcane essence** is drawn from an Arcane Well: use it, wait for the surge, use it
  again. With essence full and a glass bottle in hand, three catches make an Arcane Potion.
  Wells stand in **arcane shrines** that generate across the land.
- **Boss lairs** are igloo-like domes. The door's block shows the tier: hay, wood, stone,
  iron, gold, diamond, netherite. A sealed lair cannot be broken by hand: carve the door
  with an environment spell of high enough tier. Step near the seal inside and the boss wakes. Bosses
  drop word scrolls and unlock new kinds of spell. **Razza** is called by using a wand
  on the dragon egg after the Ender Dragon is dead.
- **Potions** are brewed in an Alchemy Cauldron (cauldron + blaze rod + amethyst shard):
  blaze powder to charge it, one of ten liquids (water, honey, milk, lava, dragon's breath
  and more), up to
  three ingredients and two catalysts, a heat source underneath, then a glass bottle.
  The Omnispell potioneer decides the result; a recipe always gives the same potion.
- An **Arcane Focus** in the off hand is the wizard's shield: 40% of each hit is paid from
  Barrier mana. The Book of Words is always kept on death.
- **Waypoints** are crafted in pairs. Place both and use either to travel to the other. A new pair takes a
  colour no other pair has. Pairs given the same colour become sets A, B... in one loop: each use goes on to
  the next. The recolour screen marks taken colours with their sets.
- **The Enchanted Forest** is Omnispell's own realm, reached by a craftable Forest Gate.
  Everything hostile there is half again as strong and scrolls found there are rarer.
  It is the only source of faewood, fae dust and familiar eggs, and holds ruins with
  chests and nests where eggs are found.
- **Charms**: enchant a gem (amethyst, lapis, quartz, prismarine, emerald, echo shard,
  diamond, netherite) at an enchanting table with a **Runic Bookshelf** (faewood planks
  and books) within two blocks. Each gem leans to certain charms; diamond and netherite
  usually take more than one. On an anvil, armor + charmed gem sets the charm into the
  armor. Hover over armor to see its charm slots; the Attunement enchantment adds slots.
- **Familiars** hatch from eggs found in the forest. The egg's name, shell colour and
  band show its leanings. Soak it (lava, powder snow or water cauldron, or an Arcane
  Well) to raise a stat, up to eight times, five minutes apart. Sneak-use it on the
  ground to hatch. The familiar follows and fights for you; sneak-use an empty hand on
  it to pocket it. Hold the egg or pocketed familiar in one hand and use a wand to read
  its stats.

The book's Guide and Lore tabs explain all of this in the game, including every custom
enchantment and the gate to each realm.

## Small comforts

A small x y z readout sits in the top-left corner; dark sight lets you make out caves and
nights without the Night Vision effect. Both are switched in the book's Spellbook tab.
Players cannot hurt each other unless `friendlyFire` is set to true in
`config/omnispell.json`. Spells can be nicknamed and archived in the Spellbook tab.

### The book (Better MC edition)

The book is drawn as the Aether's Book of Lore: its open book, its buttons and the slot
printed on its page are read from the installed Aether mod at run time (nothing of the
Aether's is copied into this repository), with the tabs as a row of its buttons under the
book. Without the Aether the same layout is drawn plainly. A word can be forgotten from
the Dictionary (click it, then Forget twice); a scroll teaches it again.

A finished spell has two texts, the Oracle's picture and the game's own account. The
Scribe (`minecraft-scribe`, a separate edge function in the website repository) writes
them as one short description. The game keeps both originals, and shows the Scribe's text
when it has one and its own account alone when it doesn't. Rituals always show the account.
The Oracle's `effect` line (how a spell sounds) is not shown for spells the game describes.
`useScribe` in `config/omnispell.json` turns it off.

An **Arcanist** is a villager whose workstation is an Arcane Well: they sell word
scrolls of rising rarity, an Arcane Focus and charmed gems.

## Playing together

Everyone needs the same mods (the pack file is the easy way). The pack includes e4mc:
open your world with *Open to LAN* and it prints a public address your friends can join,
with no port forwarding and no server to run. Omnispell also runs on a dedicated Fabric
server.

## The pack

`pack/mods.txt` lists only what Omnispell builds on: the creatures that give its bosses
and familiars their bodies, Aerial Hell (the sky realm, its bosses and spirits), It Takes
a Pillage (the Ravager Horn wand core), the horde nights and blood moons Omnispell scales
to the players, e4mc for playing together, and performance mods. Mods that only brought
content of their own (structure, dungeon, village, terrain and biome mods) were taken out
on 2026-12-18 and are listed at the bottom of the file. `python3 tools/make_pack.py`
turns it into `pack/omnispell-pack.mrpack` with the Omnispell jar inside, which the
Modrinth app and Prism Launcher install in one step; each release on GitHub includes it.
The pack only points at each mod's own download. Omnispell works with or without the
pack: a boss or familiar whose mod is missing takes a vanilla body.

## Better MC edition (Minecraft 1.21.1)

`bmc/` is a port of Omnispell to Minecraft 1.21.1, made to play inside
**Better MC [FABRIC] BMC3 v30**. Each release named *Omnispell x Better MC build N* has
`omnispell-bettermc.mrpack`, the only file you need:

1. In the Modrinth app use **+ (Create instance) → Import from file**, or in Prism Launcher
   **Add Instance → Import**, and pick `omnispell-bettermc.mrpack`. Omnispell is already
   inside; don't add the jar separately.
2. Give the instance **6–8 GB of memory** (Better MC warns you on launch if it's outside
   3–10 GB).
3. To play with friends, open your world to LAN: Better MC's Luna includes e4mc, which
   gives you a public address to send them. Everyone needs the same build.

It adds the mods Omnispell builds on (Mutant Monsters, Naturalist, Useless Reptile, Undead
Nights, Enhanced Celestials and a few libraries). Aerial Hell is no longer added: Omnispell
still uses it when it is installed (boss bodies, nine cores, a familiar's look, portal ruins,
a waypoint realm) and falls back to other bodies without it. The changes to Better MC itself:

- A newer Fabric Loader and Fabric API (Naturalist needs them).
- ModernFix's "dynamic resources" is off: with Aerial Hell it crashed resource loading and the
  game never finished starting. It stays off, so adding Aerial Hell back is safe.
- Xaero's minimap is hidden to begin with. Omnispell adds one key for it (M): show, large,
  hide. Xaero's world map moves from M to the comma key.
- Just Zoom is left out: it held C, the third spell's key. Where it is still installed, it loses its key once.
- Lithium's collision shortcut is off, so petrified mobs stay solid to stand on.
- Enhanced Celestials' advert screen no longer opens on every world join.
- Modpack Update Checker is left out: its button lay over Singleplayer, and offered plain Better MC.
- Better MC's own pause menu layout is off, since its buttons overlapped. The game's normal one shows. Omnispell also switches it off by itself in an instance installed before that change, before the menu is read.
- You're in Grave Danger graves keep what Soul Bind keeps (bound items, the book, attire, a
  totem wand) with you, and a Reliquary you carry catches your things instead of a grave.

Everything Omnispell has is in it, alongside Better MC's content: the bosses and Razza,
the enchanted forest, rituals, familiars and Soul Bind. A Dragon Egg wand's summoned
waypoint reaches every realm the world has: the Overworld, the Nether, the Enchanted Forest,
Razza's Prison, the Aether, the Otherside, the Bumblezone and the Void. It can be summoned
in the End, to leave by. What 1.21.1 cannot
carry:

- Pale Oak wands and the Resin and Creaking Heart cores (those items came after 1.21.1).
- A Master Arcanist offers two of its three master trades at a time.
- Bundles are still experimental in vanilla 1.21.1; the port makes them an ordinary item
  (crafted from string and rabbit hide), since Soul Bind's starter kit comes in one.

### More spell pieces (Better MC edition)

The mod tells the Oracle it can play a second set of pieces (`"pieces": 2`), and the Oracle offers them only then.

- **Attack:** a held breath, a boomerang, a ricochet and a rain of shards. A hit can shrink its target, tether it to the
  spot, link it to the foes around it, doom it to burst, or make its ills catching. Three toggles: slain foes burst, slain
  foes give back mana, casting gives a burst of speed.
- **Defense:** circling orbs that each stop a blow, a mirror for arrows, a giant's body or a tiny one; a pounce, and water
  that freezes underfoot.
- **Conjuration:** a turret, a stormcloud or a totem that stands where you look; creatures that split, grow or fetch.
- **Exploration:** giant, tiny, harvesting and replanting a field, fireworks.

`PiecesTest` plays every one of them.

A third set (`"pieces": 3`) is work under the ground: glow lichen in the colour of a colour word, a lichen trail to the
rarest ore nearby, a tunnel or stair that stops at ore, ore drawn out smelted with Fortune, a spell of double ore, and
felling a tree. The Oracle offers each only where the words suit it (an earthy or glowing base with a fitting command).

A charm works on more than monsters: a wild pet or horse is tamed, and a villager's prices drop for a few minutes, then
stay 30% up for ten (`Haggling`). `LodesTest` plays all of this.

### Other mods' ores, armor and the Aether's wood (Better MC edition)

- **Golden Oak** is the strongest wand wood when the Aether is installed (every reserve +20%,
  spell damage +10%): two `aether:golden_oak_log` round a core. The logs only drop as
  themselves with Silk Touch. Mythwood becomes a lesser wood (+10%, +5%) in that case.
- **Cores from other mods** (44 with the full pack): the Aether's ambrosium, zanite,
  gravitite, golden amber and life shard; the End's thallasium, terminite and aeternium; the
  Nether's cincinnasite and nether ruby; the Deep Dark's resonarium and Heart of the Deep;
  Advanced Netherite's four alloys; Aerial Hell's gems, if it is added; boss trophies. Each is listed in the
  book only while its mod is loaded. The table is in `WandParts.java` (`mod(...)` lines).
- **New powers:** Blue Ice (water freezes where you walk), Carved Pumpkin (endermen ignore
  your gaze), Milk (harmful effects fade twice as fast), Ambrosium (night vision), Gravitite
  (no fall damage), Life Shard (+2 hearts), Heart of the Deep (no Darkness).
- **Armor from other mods** gives a caster something per piece, by the same rule as the
  game's own (soft armor holds mana, hard armor sharpens spells). The table is `Mana.GEAR`.
- Wand and amulet recipes are generated: `python3 tools/gen_recipes.py` (run in `bmc/`).

### Costumes (Better MC edition)

An **Amulet** is a wand core on a string: two string above any wand core, in a column.
Worn in the Accessories necklace slot it gives half of the core's numbers and all of its
powers (never extra words, and no sockets: a Beacon amulet gives Haste and Speed only).
The same core in wand and amulet counts once. Totem and Dragon Egg amulets stay with you
when you die.

Any amulet renamed at an anvil to
**Savior**, **Dauntless** (Savior with his hood up over his helmet), **Ava**, **Snapshot** or **Exodus** and worn in the Accessories necklace slot dresses
you as that character for everyone who sees you: the costume's skin on the slim model, 3D
hair, crown, plates and scarf that follow the body as it moves, and a cape that swings like
a vanilla cape (Snapshot and Exodus wear none). Armor under a costume still works but isn't drawn. Without Accessories,
hold the amulet in your off hand.

Each part of a costume (hair or hood, head, chest and arms, legs, blade) can be switched off
on the book's Wand page. A part switched off lies flat (`<costume>_flat.png`, the 3D pieces
pressed onto the skin by the build) and the armor worn there is drawn over it; with the
blade off, what you hold looks like itself. The switches are kept on the amulet.

A character is more than a look:

- **What they hold.** Any sword, axe, pickaxe, shovel, hoe or mace held by someone in costume
  is drawn as the character's own: the Aegis Blade for Savior and Dauntless, the Nightborn
  Blade for Ava (which drips crying obsidian's tears), a spray can for Snapshot. Exodus has none, so his are drawn as they are.
  Only the drawing in the hand changes; in the inventory and in every other way it is the
  same item.
- **Their colours.** The coloured dust of their spells takes the character's colours (green
  for Savior and Dauntless, black and white for Ava, pink and baby blue for Snapshot, green
  and turquoise for Exodus). Shapes and every other particle
  (flames, snow, sparks) are untouched. The Wand page can switch the colours off.
- **Savior's strength.** Whatever Savior or Dauntless hurts is thrown back much further and
  glows for eight seconds. Any sword in his hand counts as three levels of Sharpness higher
  (Sharpness III with none of its own). The Aegis Blade is drawn at full brightness
  and, with Sodium Dynamic Lights, lights the ground around him a little.
- **Savior's leap.** His leap key (Left Alt) carries Savior or Dauntless in an arc to whoever is nearest his
  crosshair and in plain sight, and sets him down softly beside them, for 0.5 Phase mana. Mobs: 48 blocks,
  15 degrees off; players: 96 blocks, 30 degrees; in the far half of either, half as many degrees. With no one there
  he leaps the way he faces, up to 32 blocks: to the spot he looks at, or a ledge up to 4 blocks above it. It starts from the ground, water or a ladder.
- **Snapshot's and Exodus's speed.** They sprint four times as fast, the sprint costs an
  eighth of the hunger, and they jump a little higher (+0.1 jump strength); Exodus, sprinting, jumps three blocks. Their sprint
  leaves a thin trail of dust in their colours.
- **Ava's owl.** While her amulet is worn she has the Owl Totem (it is gone when the amulet
  comes off). Used in the main hand it turns her into an owl: half her height,
  unable to fight, mine or cast. She glides for nothing (sinking about 1.8 blocks a second) and each
  wingbeat, jump in the air, lifts her a little for 0.2 Phase mana. Using it again, or holding anything else, turns her back.

Characters are listed in one table, `Costumes.ALL` (`bmc/src/main/java/com/omnispell/costume/Costumes.java`):
the costume's id, the names an amulet may carry, what they hold, the spell colours, the extra
knockback, the sharper swords, the glow on what they hit, the sprint, the jump, the running jump, whether they can leap and whether they carry the owl totem. Adding
a character is a costume drawn in `bmc/tools/costumes` and listed in `build.py`, a sprite in
`items.py` if they hold something of their own, and one line there.

The costumes are drawn in `bmc/tools/costumes` (`savior.py`, `ava.py`, `snapshot.py`,
`exodus.py`; the owl in `owl.py`, the held items and the totem in `items.py`) from the reference
sheets in `bmc/tools/costumes/ref/`, in the sheets' own style: whole-pixel cubes in flat
colours, stepped in depth. Hair is written as small maps of digits, one per pixel, saying how
far each cube stands out from the head; its shade follows from that. Faces, the bodice and the
skirt panels are rows of letters, one letter per colour. Only a few things are finer than a
half pixel (the stars' rays, Ava's eyes, scarf ring and the carving on her crown, the paint on
Snapshot's shirt);
those are added after the costume is scaled up to quarter-pixel voxels (a 256x256 skin).
`python3 bmc/tools/costumes/build.py` exports them into the mod, and
`python3 bmc/tools/costumes/compare.py savior out.png` renders a costume beside its sheet.
The build also writes plain 64x64 skins and capes to `bmc/tools/costumes/out/`, for wearing
as an ordinary skin and cape without the mod.

`cd bmc && ./gradlew build` makes the jar (JDK 21 or newer);
`python3 bmc/tools/make_pack.py` builds the pack from `bmc/pack/mods.txt`.
`./gradlew runClientGameTest` (in `bmc/`, under a virtual display) plays through the same
tests as the 26.3 version.

## Settings

`config/omnispell.json` is written on first run. It holds the generator's address and
the balance numbers (how long a "turn" is, damage scale, essence costs, scroll chances).
Set `useGenerator` to `false` to play without any internet connection: combat spells
are then made by simple built-in rules.

## Operator commands

`/omnispell kit`, `words all`, `word <name>`, `types`, `essence <n>`, `mana`,
`scroll <1-5>`, `wand <wood> <core>`, `reset`.

## Building and testing

`./gradlew build` makes the jar in `build/libs/` (JDK 25).

- `tools/run_client_test.sh` starts a real game in a virtual display and plays through
  the mod, saving screenshots to `build/run/clientGameTest/screenshots`.
- `OMNISPELL_WORLDGEN=1 tools/run_client_test.sh` checks that shrines and lairs generate
  in a normal world and that a lair's boss wakes; `OMNISPELL_WORLDGEN=survey` visits
  sixteen sites and reports how each sits in the terrain.
- `OMNISPELL_PACK_DIR=pack/mods` in front of either runs it with the whole content pack.
- `OMNISPELL_LIVE=1` adds one real request to the spell generator.
- `python3 tools/gen_assets.py` regenerates textures, recipes, names and world data.
- `tools/build_structures.sh` rebuilds the structure files from
  `src/gametest/java/com/omnispell/test/StructureBuilder.java`.

---

# Soul Bind

A balanced alternative to keepInventory. Keep weapons/tools/armor at the cost of some durability, and keep items by storing them in a bundle/shulker box/ender chest enchanted with Soul Bind.

## How it plays

Soul Bind has three levels. Books come from:

- Endermen killed by a player: 25% chance of a Soul Bind I book. Endermen in the End never drop it.
- Chests that hold enchanted books or ender pearls: about 11% contain a Soul Bind I
  book (dungeons, mineshafts, temples, strongholds, mansions, ancient cities, ocean
  ruins, outposts, bastions, trial chamber corridors).
- The enchanting table, rarely. Higher levels need a stronger table.

Using them:

- Books stack to 16, and only with books of the same level.
- Combine two books of the same level in an anvil to get the next level.
- Apply a book to an item in an anvil. Soul Bind I on a fresh item costs 2 levels;
  higher levels and heavily worked items cost more.
- Works on anything with durability (tools, weapons, armor, elytra, shields, bows...),
  plus bundles, shulker boxes and ender chests.

When you die, soul-bound items stay in the same slots:

| Level | Tools, weapons, armor lose | Each worn armor piece saves |
|-------|----------------------------|-----------------------------|
| I     | 20% of max durability      | no XP                       |
| II    | 12% of max durability      | 10% of your XP              |
| III   | 6% of max durability       | 20% of your XP              |

- A full set of Soul Bind III armor keeps 80% of your XP.
- If an item is too worn to pay, it drops like normal. Repair it to keep it safe.
- Bundles, shulker boxes and ender chests keep their contents and lose one level:
  III, then II, then I, then unenchanted.
- A placed shulker box (or ender chest) keeps its bind and gets it back when broken.
- A grindstone removes Soul Bind and gives back very little XP.

## Added in 1.1.0

- **Soul Bind IV and V** exist only on bundles, shulker boxes and ender chests. Books
  from drops, chests and the enchanting table stop at III; combine in an anvil to go
  higher. Tools, weapons and armor are capped at III.
- **Unbreaking on containers.** Bundles, shulker boxes and ender chests can take
  Unbreaking. Each death it gives a chance to keep the Soul Bind level instead of
  losing one: I = 50%, II = 67%, III = 75%.
- **Enchanted bundles.** About 3% of the chests that can hold a Soul Bind book also
  hold a bundle with Soul Bind or Unbreaking (I-III).
- **Starter bundle.** Every player gets one Soul Bind II + Unbreaking II bundle the
  first time they join. With Omnispell it holds a starter wand and the Book of Words.
- **Wayfinder.** A common, cheap enchantment for helmets and filled maps. Hold a map and
  a trail of dots, seen only by you, runs toward the map's target (an explorer map's
  structure, a treasure map's X, or a plain map's center). Sneak to read the distance.
  - On a helmet it works with any map and wears 1 durability every 10 seconds while showing.
  - On a map it is free, and is used up when you arrive at the target.
  - A wand with a Spyglass core does the same for free, and follows a marked map on the hotbar.
- **Creative ledger.** Every switch to creative or spectator mode, everything taken from the
  creative menu and every operator command run by a player is written down for good in
  `world/omnispell/creative_ledger.json`, and shown to everyone as the first page of the
  book's Guide.

## Tuning

All balance numbers are constants at the top of
`src/main/java/com/soulbind/SoulBind.java`. The anvil price is `anvil_cost` in
`src/main/resources/data/soulbind/enchantment/soul_bind.json` (books pay half).

## Building

Easiest: push this folder to a GitHub repository. GitHub builds the mod by itself
and puts the finished jar on the repository's Releases page.

On your own computer: install JDK 25, then run `gradlew build` (Windows) or
`./gradlew build` (Mac/Linux) in this folder. The jar appears in `build/libs/`.

Put the jar in your `mods` folder next to Fabric API.
