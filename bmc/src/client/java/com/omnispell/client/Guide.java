package com.omnispell.client;

import com.omnispell.item.WandParts;
import com.omnispell.player.ManaPool;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The Guide tab of the book: what things are and how to unlock them. */
public final class Guide {
	private Guide() {
	}

	/** Marks a paragraph to be drawn in red: a line of the creative ledger. */
	public static final String MARKED = "\u0001";
	public static final String LEDGER = "⚠ Creative ledger";
	/** Marks a paragraph as a heading. */
	static final String HEADING = "\u0002";
	/** Marks a name in the list of pages as the title of a group of them, not a page. */
	static final String GROUP = "\u0003";

	/** What is wrong with the pages, for a test: one with nothing on it, a heading with nothing under it, a paragraph too long to read. */
	public static List<String> faults() {
		List<String> faults = new ArrayList<>();
		for (Map<String, List<String>> all : List.of(sections(), lore())) for (Map.Entry<String, List<String>> page : all.entrySet()) {
			if (page.getKey().startsWith(GROUP)) continue;
			if (page.getValue().isEmpty()) faults.add(page.getKey() + " is empty");
			boolean heading = false;
			for (String p : page.getValue()) {
				boolean now = p.startsWith(HEADING);
				if (heading && now) faults.add(page.getKey() + ": nothing over \"" + p.substring(1) + "\"");
				if (p.length() > 520) faults.add(page.getKey() + ": " + p.length() + " letters in \"" + p.substring(0, 30) + "\"");
				heading = now;
			}
			if (heading) faults.add(page.getKey() + " ends in a heading");
		}
		return faults;
	}

	private static String h(String text) {
		return HEADING + text;
	}

	/** The guide, with the creative ledger first if anyone has used creative mode in this world. */
	public static Map<String, List<String>> withLedger(Map<String, List<String>> guide) {
		if (ClientState.ledger.isEmpty()) return guide;
		Map<String, List<String>> s = new LinkedHashMap<>();
		s.put(LEDGER, ledger());
		s.putAll(guide);
		return s;
	}

	/** The ledger's page: every use of creative mode and operator commands in this world, as it happened. */
	public static List<String> ledger() {
		List<String> lines = new ArrayList<>();
		lines.add("Creative mode or operator commands have been used in this world. This record cannot be erased.");
		java.time.format.DateTimeFormatter dayFormat = java.time.format.DateTimeFormatter.ofPattern("MMM d, yyyy", java.util.Locale.ENGLISH);
		java.time.format.DateTimeFormatter timeFormat = java.time.format.DateTimeFormatter.ofPattern("HH:mm", java.util.Locale.ENGLISH);
		String lastDay = "";
		for (com.omnispell.player.CreativeLedger.Entry e : ClientState.ledger) {
			java.time.ZonedDateTime when = java.time.Instant.ofEpochMilli(e.t).atZone(java.time.ZoneId.systemDefault());
			String day = when.format(dayFormat);
			if (!day.equals(lastDay)) {
				lines.add(h(day));
				lastDay = day;
			}
			StringBuilder line = new StringBuilder(MARKED).append(when.format(timeFormat)).append(" · world day ").append(e.day + 1).append(" · ")
					.append(e.who).append(' ').append(e.text);
			if (e.times > 1) line.append("  (×").append(e.times).append(')');
			if (e.items != null && !e.items.isEmpty()) {
				line.append(' ');
				boolean first = true;
				for (var item : e.items.entrySet()) {
					if (!first) line.append(", ");
					first = false;
					line.append(item.getValue()).append(' ').append(itemName(item.getKey()));
				}
				line.append('.');
			}
			lines.add(line.toString());
		}
		return lines;
	}

	private static String itemName(String key) {
		boolean special = key.endsWith("*");
		String id = special ? key.substring(0, key.length() - 1) : key;
		String name = id;
		try {
			var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(net.minecraft.resources.ResourceLocation.parse(id));
			if (item.isPresent()) name = new net.minecraft.world.item.ItemStack(item.get()).getHoverName().getString();
		} catch (RuntimeException ignored) {
		}
		return special ? name + " (enchanted)" : name;
	}

	public static Map<String, List<String>> sections() {
		Map<String, List<String>> s = new LinkedHashMap<>();
		s.put(GROUP + "Basics", List.of());
		s.put("Getting started", List.of(
				"Your Soul Bind bundle holds a starter wand, this book and a pair of waypoints. Anything in the bundle stays with you when you die.",
				"1. On the Craft page, build a spell from the words you know.",
				"2. Save it. It goes into the first free slot of the wand you are holding.",
				"3. Hold the wand and press that slot's key twice to cast. The keys start as Z, X, C, V and B.",
				"To learn more words, look for Word Scrolls in chests or buy them from librarians.",
				h("Folders"),
				"The + under the spell list makes a folder, and < > steps between them. Move puts a spell in one. Deleting a folder sends its spells back to the main list."));
		s.put("Casting", List.of(
				h("Spell keys"),
				"The bar above your health shows the wand's five spells and their keys. Press a key once to select the spell and see its name, and again quickly to cast it. A gray cover drains off a spell as it recharges.",
				"Left-click casts the selected spell. Sneak + left-click moves to the next slot. With nothing selected, or while the spell recharges, left-click fires a weak bolt for 5 Force mana.",
				"The Wand page is where you change keys or switch to one-press casting.",
				h("Ward"),
				"Hold right-click to raise a ward. It halves the blows that hit it and throws the attacker back. It drains Barrier mana while it is up, and more with each hit.",
				h("Movement"),
				"Sprinting with a wand in hand is a third faster and uses Phase mana.",
				"In mid-air, double-tap sprint to walk on air for a few seconds. It also breaks most of a fall. Double-tap again or sneak to drop.",
				h("Off hand"),
				"Shift-click a wand in your inventory, or sneak + right-click while holding it, to move it to your off hand."));
		s.put("Words of power", List.of(
				h("Scrolls"),
				"A Word Scroll teaches one word you don't know. Rarer scrolls hold rarer words.",
				"They are in the chests of structures, and hostile creatures sometimes drop them. Strongholds, bastions, ancient cities and End cities have the rarest. They get scarcer as you learn more words.",
				"Librarians sell them for emeralds. Clerics and wandering traders sometimes do.",
				"The Wither drops the word Wither, the Warden drops the word Spirit, and the Ender Dragon drops one of the rarest scrolls.",
				h("The Arcanist"),
				"Some villages have an Arcane Well. An unemployed villager near one becomes an Arcanist, in a dark blue robe with gold stars. A well you place yourself works too.",
				"Arcanists buy amethyst, paper, lapis and fae dust. They sell word scrolls, charmed gems and the Arcane Focus, with rarer scrolls at each level. A master may sell a Forbidden scroll, the Treatise on Conjuration or the Scroll of Sparsus.",
				h("Forgetting a word"),
				"Click the word in the Dictionary, then Forget. Spells made with it still work, and a scroll can teach it again."));
		s.put("Mana", List.of(
				"There are five reserves. Each pays for its own kind of magic and refills by itself.",
				"Barrier: shields, the wand's ward, and damage thrown back.",
				"Restoration: healing.",
				"Force: attacks of fire, ice, storm, stone and nature, and the wand's bolt.",
				"Spirit: attacks of shadow, light, void, blood and arcane, and stuns, charms, fear and confusion.",
				"Phase: dodging, teleporting, vanishing, the wand sprint and air-walking.",
				"The small square on a spell's slot shows which reserve it uses.",
				h("Larger reserves"),
				"Your wand's wood and core, your armor and its enchantments raise your reserves. The Materials page has the numbers.",
				h("Mana potions"),
				"Drink one to refill half of a reserve. A splash potion refills a third for everyone it lands near.",
				"Press H to show or hide the mana bars."));
		s.put("Arcane essence", List.of(
				"Crafting spells costs essence. You collect it from an Arcane Well.",
				"Use the well and wait for the chime and burst of light, then use it again before the light fades. Too early or too late gives nothing.",
				"When your essence is full, use a glass bottle on the well. Three catches fill it, and the potion restores essence anywhere.",
				"Wells stand in arcane shrines. You can also build one: see Recipes."));
		s.put(GROUP + "Spells", List.of());
		s.put("Crafting a spell", List.of(
				"Pick the kind of spell, click a slot, then click a word to fill it. Words that don't suit the spell are gray, at the bottom of the list.",
				"Base: the element or force.",
				"Command: what it does.",
				"Intention: what it is for.",
				"The + adds a Charge, a Source or an Attribute.",
				"The best wand core you carry sets how many words a spell can hold.",
				"Crafting costs 5 essence for every two words. Discarding a new spell returns half.",
				"The Oracle reads the words as one idea, so these pages say what usually happens. The same words make the same spell for everyone.",
				h("Learning Conjuration"),
				"You start with Attack, Defense and Exploration. The first boss you beat behind a wooden door or better teaches Conjuration.",
				"A Treatise on Conjuration also teaches it. About one chest in ten has one in strongholds, bastions, fortresses, woodland mansions, trial chambers, ancient cities, End cities, the harder lairs and the ruins of the Enchanted Forest."));
		s.put("Attack", List.of(
				h("Cost"),
				"7 mana at tier 1, and 3 more for each tier.",
				h("Commands"),
				"Release throws the target into the air. Repel knocks it back. Binding commands root it. Freeze and Petrify lock it in a shell. Disintegrate and Erode crumble it.",
				h("Elements"),
				"Ice sometimes freezes its target in a block, wind catches it in a vortex, and fire spreads. Animals killed with fire drop cooked meat.",
				h("Lightning"),
				"Lightning and thunder strike as a jagged bolt. Chain lightning jumps to the next foe within six blocks, three times, or four from tier 4.",
				h("Effects"),
				"Stuns, fear, poison and the like last in full on creatures of 20 health or less, less on stronger ones, and never on bosses.",
				h("Beams"),
				"A spell described as a beam, ray, lance, jet, stream or torrent pierces. The first target takes full damage and the rest a little over half.",
				h("Weapons"),
				"Sword, Blade, Club or Spear gives your wand that weapon's strike for at least 30 seconds, on left-click. A sword also hits what stands beside the target, a blade is fast, a club knocks back, and a spear reaches further.",
				"Arrow shoots a magic arrow. Bow shoots three.",
				h("Waves"),
				"An attack with Wall rolls out as a wave that carries creatures along until it hits something.",
				h("Vortexes"),
				"Air magic can catch a creature in a vortex, and always does with a command like Envelop, Shield or Cover. From tier 3 it pulls in others nearby. At tier 5 it holds them for five seconds."));
		s.put("Defense", List.of(
				h("Yourself or others"),
				"The button beside the incantation switches between the two. A spell for others goes to the friend you look at, or acts on foes: a wall that pushes them back, a cage, a charm. The two versions are separate spells.",
				"Friends are players, pets, golems, villagers, familiars and conjured creatures.",
				h("Commands"),
				"Shield and enveloping commands raise a shell around you. Disperse, Scatter and other bursting commands shield or heal friends near you. Release, Guide and other reaching commands go to the friend you look at.",
				"Binding commands mark a sanctuary on the ground. Mend and Regenerate heal over time. Fortify and Statue make you immovable. Conceal and Cloak hide you.",
				h("Walls"),
				"Wall, Tower and Door raise a barrier. With Repel, Throw, Release, Banish, Dismiss, Displace, Disperse, Scatter or Move, the wall rolls out and pushes hostile creatures back.",
				h("Creatures"),
				"A creature word gives you its traits.",
				"Wolf: speed, strength and a howl. Bear: a thick hide. Fox: speed, and you vanish when you crouch. Eagle: gliding and sight. Bird: lightness. Snake: venom. Horse: speed and jumping. Cat: safe landings, night sight, and creepers avoid you. Insect: a sting. Frog: jumping and swimming.",
				h("Driving foes off"),
				"Banish, Dismiss and Fear make them flee. Confuse, Disrupt, Agitate, Mislead and Distort confuse them. Paralyze, Detain, Stagnate, Nullify, Freeze and Quell stun them. Enthrall charms them, and they fight each other.",
				"These work fully on creatures of 20 health or less, more weakly on stronger ones, and not on bosses or the Warden.",
				h("Elements"),
				"Fire adds fire resistance, water adds water breathing, air adds slow falling and speed, stone adds armor, and nature adds regeneration."));
		s.put("Conjuration", List.of(
				"Conjured creatures fight beside you. They bite what is close and cast the spell's magic at what is not. They never harm you or your friends.",
				h("Creatures"),
				"An attribute word such as Wolf or Bear picks the creature.",
				h("Warriors"),
				"A weapon word calls a skeleton warrior: an archer for Bow or Arrow, a fighter for Sword, Blade, Club or Spear.",
				"Add Wolf, Bear, Fox, Cat, Horse or Frog and the warrior rides it, for half again the mana.",
				"Add Bird, Eagle, Insect or Snake and the creature fights with the weapon itself: arrows for Bow, slashing claws for Sword or Blade, knockback for Club, thrown spears for Spear.",
				h("Colors"),
				"A color word with no creature or weapon calls a being of that color: a hollow knight with sword and shield if the spell guards, a sprite if it doesn't.",
				h("Buildings"),
				"Bridge, Wall and Tower build with the spell's own material. The blocks fade in time and drop nothing.",
				"Envelop, Cover or Smother with no creature builds a dome over you. Crouch to pass through its doorway. With Malice, it builds a cage around the creature you look at.",
				"A bridge can also do what its spell says: raise spikes under foes, hold them, throw them off, heal or hide friends, or close into a tunnel with gates.",
				h("Number and size"),
				"Sparsus calls two or three, and Sparsus with Maxima three to five. Maxima alone makes one twice the size."));
		s.put("Exploration", List.of(
				"The base word is the material. The command and intention decide the effect, and the intention can be left out.",
				h("Intentions"),
				"Malice, Banishment, Weakening, Nullification: break things. Tunnels, shafts, craters, pits, moats, flattened land.",
				"Warding, Fortitude, Restoration, Preservation, Soothing: build and tend. Walls, domes, platforms, repairs, faster growth, calm weather, water breathing, fire immunity.",
				"Binding, Transformation, Empowerment, Creation: change things. Ice, weather, springs, paths, trees, golems.",
				"Liberation, Transportation: move you. Launches, leaps, bridges, stairs, grapples, dashes, teleports, steeds.",
				"Insight: find things. Creatures, ores, hidden chests, the way to a village, lasting lights.",
				"Concealment: hide you. Invisibility, smoke, decoys.",
				h("Charms"),
				"Enthrall works on the creature you look at. A monster fights other monsters. A wild wolf, cat, parrot or horse becomes yours. A villager sells cheaper for a few minutes, then dearer for ten.",
				h("Reach"),
				"The base word's tier sets the reach. A tunnel is 5 blocks long at tier 1 and 22 at tier 5.",
				"Digging spells leave ores in place and drop nothing. Harder rock needs a higher tier, and obsidian needs tier 5.",
				h("Materials"),
				"Earth builds with dirt, stone words with cobblestone, and Sand, Mud, Ice, Wood, Vine and Lava with their own blocks. These stay.",
				"Other words make colored blocks that fade after about a minute. Crouch to walk through blocks of hardened air.",
				h("Elements"),
				"Fire burns and turns sand to glass. Ice freezes water. Water floods pits. Wind throws things outward. Light leaves lights. Shadow puts out torches and blinds. Void pulls things in. Blood heals you. Stone slows. Lightning jolts the foes around you.",
				h("Invisibility"),
				"Light + Envelop + Concealment makes you invisible, but your armor and held items still show. Maxima or a tier 4 base word hides those too. Creatures lose track of you until you strike one.",
				h("Cantrips"),
				"A base word on its own makes a small, cheap spell.",
				"Fire: a fireball that lights things and smelts loose items. Water: bone meal. Air: a second jump. Earth: places a block. Ice: freezes water. Light: hangs a light. Void: a short blink. Shadow: hides you for a moment. Blood: heals a little.",
				h("Great spells"),
				"Black holes, meteors, blizzards, earthquakes and the like need the strongest words, Maxima or a long incantation."));
		s.put("Charges and attributes", List.of(
				h("Charges"),
				"Maxima: stronger, one tier higher.",
				"Minima: smaller and cheaper, one tier lower.",
				"Duratus: lasts longer.",
				"Sparsus: spreads out. An attack also hits everything near its target at a little over half strength, a conjuration calls several, and an exploration spell reaches a tier further. It comes from Ancient scrolls.",
				"You know Maxima and Minima from the start. A charge doesn't count toward your word limit.",
				h("Sources"),
				"A Source says where the power comes from. Divine and Celestial are holy, Infernal is fiery and dark, Nature is living, and Arcane is raw magic. One per spell.",
				h("Attributes"),
				"Colors, creatures, weapons and shapes, such as Blue, Wolf, Sword or Wall. They count toward your word limit.",
				"Colors fit any spell. Weapons fit Attack and Conjuration. Shield fits Defense. Creatures fit Defense and Conjuration. Wall and Tower fit Defense, Conjuration and Exploration, and Wall also fits Attack."));
		s.put("Rituals", List.of(
				"A ritual joins two to four parts into one large spell. On the Craft page choose Ritual, then the kind.",
				"Each part is its own set of words, or a spell from your book.",
				"The first part is the main spell and the others add to it, so order matters. Walls, fire, cats makes a keep with a lava ravine and fire cats. Cats, fire, walls makes an army of armored fire cats.",
				"Crafting one costs 50, 65 or 80 essence for two, three or four parts.",
				h("Casting"),
				"You need to wear a wizard's hat, robe or boots.",
				"Hold still with your wand raised for three seconds per part. Moving, lowering the wand or taking a heavy hit stops it, and only the finished parts stay.",
				"It uses 60%, 75% or 90% of one reserve and takes minutes to recharge. While what it made still stands, that reserve holds half as much.",
				h("Kinds"),
				"Attack: storms, meteors and black holes. They damage the land.",
				"Defense: armor of light for you and your friends, sanctuaries and guardians.",
				"Conjure: armies and keeps that stand 5 to 20 minutes. Casting it again restarts the time.",
				"Explore: houses, towers, bridges and tunnels that stay for good."));
		s.put("Dark magic", List.of(
				"Spells made with Void, Blood, Death, Decay, Marrow, Fear, Pain, Flesh or Hollow are forbidden. They are very strong, and each cast fills your Corruption bar.",
				"Corruption drains from full to empty in about ten minutes.",
				h("Half full"),
				"Dark veins show on your body, and your surroundings dim.",
				h("From 60%"),
				"Your hearts turn purple and fall away, down to half your health when the bar is full. Purple hearts take up to half as much damage from anything but melee.",
				h("Full"),
				"If a forbidden spell's reserve runs short, a tenth of every other reserve pays for it."));
		s.put(GROUP + "Items", List.of());
		List<String> wands = new ArrayList<>();
		wands.add("Recipe: a core between two of the wand's base, in a column. The base is two planks of the same wood, two bones, two end rods or two lightning rods." + (WandParts.AETHER ? " A Golden Oak wand takes two golden oak logs from the Aether." : ""));
		wands.add("Each wand holds five spells of its own.");
		wands.add(h("Woods"));
		for (WandParts.Wood wood : WandParts.WOODS.values()) wands.add(wood.label + ": " + wood.blurb);
		wands.add(h("Cores"));
		for (WandParts.Core core : WandParts.CORES.values()) {
			if (core.id.equals("nether_star") || core.id.equals("warden_heart")) continue; // boss cores are for you to discover
			String from = WandParts.MOD_NAMES.get(WandParts.CORE_MODS.getOrDefault(core.id, "")); // where another mod's core comes from
			StringBuilder sb = new StringBuilder(core.label + " (" + (from == null ? "" : from + ", ") + core.words + " words): " + core.blurb);
			for (Map.Entry<ManaPool, Integer> e : core.mana.entrySet()) sb.append(" +").append(e.getValue()).append("% ").append(e.getKey().label).append('.');
			wands.add(sb.toString());
		}
		wands.add(h("Wandwright's Bench"));
		wands.add("A beacon wand has two sockets for more cores. Hold the wand with a core in your other hand and use the bench to set it in. With both sockets full, the older core comes back. An empty other hand takes the last core out.");
		wands.add("Sneak and use the bench twice to take a wand apart. Each core comes back 60% of the time. The rarest always do: Beacon, Warden's Heart, Nether Star, Dragon Egg, Dragon Head, Conduit, Heavy Core, Enchanted Apple, Heart of the Sea, Netherite, Wither Skull and Totem.");
		s.put("Wands", wands);
		List<String> materials = new ArrayList<>();
		materials.add(h("Armor, for each piece worn"));
		materials.add("Wizard's hat, robe or boots: +20% to every reserve.");
		materials.add("Gold: +15% to every reserve, and mana refills 8% faster.");
		materials.add("Leather: +12% to every reserve.");
		materials.add("Chainmail: +8% to every reserve, and spells are ready again 3% sooner.");
		materials.add("Turtle shell: +8% to every reserve.");
		materials.add("Copper: +6% to every reserve, and mana refills 10% faster.");
		materials.add("Iron: +3% to every reserve, and shields and healing are 5% stronger.");
		materials.add("Diamond: a 4% better chance for a spell to strike twice as hard.");
		materials.add("Netherite: spells hit 5% harder.");
		// Other mods' armour that is in this game, in the order of the table: weakest armour first.
		java.util.Set<com.omnispell.player.Mana.Gear> modded = new java.util.HashSet<>();
		for (net.minecraft.world.item.Item item : net.minecraft.core.registries.BuiltInRegistries.ITEM) {
			if (!(item instanceof net.minecraft.world.item.ArmorItem) || net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item).getNamespace().equals("minecraft")) continue;
			modded.add(com.omnispell.player.Mana.gear(new net.minecraft.world.item.ItemStack(item)));
		}
		boolean heading = false;
		java.util.Set<String> told = new java.util.HashSet<>();
		java.util.Set<String> own = java.util.Set.of("golden", "leather", "chainmail", "turtle", "copper", "iron", "diamond", "netherite");
		for (Map.Entry<String, com.omnispell.player.Mana.Gear> entry : com.omnispell.player.Mana.GEAR.entrySet()) {
			com.omnispell.player.Mana.Gear gear = entry.getValue();
			if (own.contains(entry.getKey()) || !modded.contains(gear) || !told.add(gear.label())) continue;
			if (!heading) materials.add(h("Armor from other realms"));
			heading = true;
			List<String> parts = new ArrayList<>();
			if (gear.mana() > 0) parts.add("+" + gear.mana() + "% to every reserve");
			for (Map.Entry<String, Double> e : gear.gives().entrySet()) {
				int n = (int) Math.round(e.getValue());
				parts.add(switch (e.getKey()) {
					case "regen" -> "mana refills " + n + "% faster";
					case "mending" -> "shields and healing are " + n + "% stronger";
					case "crit" -> "a " + n + "% better chance for a spell to strike twice as hard";
					case "damage" -> "spells hit " + n + "% harder";
					default -> "spells are ready again " + n + "% sooner";
				});
			}
			materials.add(gear.label() + ": " + String.join(", and ", parts) + ".");
		}
		materials.add(h("Armor trims"));
		materials.add("Gold: +7.5% to every reserve, and mana refills 4% faster.");
		materials.add("Copper: +3% to every reserve, and mana refills 5% faster.");
		materials.add("Iron: +1.5% to every reserve, and shields and healing are 2.5% stronger.");
		materials.add("Diamond: a 2% better chance for a spell to strike twice as hard.");
		materials.add("Netherite: spells hit 2.5% harder.");
		materials.add("Emerald: shields and healing are 3% stronger.");
		materials.add("Lapis: spells are ready again 2% sooner.");
		materials.add("Redstone: mana refills 4% faster.");
		materials.add("Amethyst: +5% to every reserve.");
		materials.add("Quartz: spells hit 2% harder.");
		materials.add("Resin: +3% to every reserve.");
		materials.add(h("Wand bases"));
		for (WandParts.Wood wood : WandParts.WOODS.values()) {
			StringBuilder sb = new StringBuilder(wood.label + ":");
			for (Map.Entry<ManaPool, Integer> e : wood.mana.entrySet()) sb.append(" +").append(e.getValue()).append("% ").append(e.getKey().label).append(',');
			if (wood.damage > 0) sb.append(" +").append((int) wood.damage).append("% spell damage,");
			if (wood.element != null) sb.append(" ").append(wood.element).append(" spells +20% damage,");
			if (sb.charAt(sb.length() - 1) == ',') sb.setLength(sb.length() - 1);
			if (sb.charAt(sb.length() - 1) == ':') sb.append(" nothing extra");
			materials.add(sb.append('.').toString());
		}
		materials.add(h("Enchantments, for each level"));
		materials.add("Reservoir: +10% to every reserve.");
		materials.add("Wellspring: mana refills 15% faster.");
		materials.add("Alacrity: spells are ready again 4% sooner.");
		materials.add("Attunement: one more charm slot.");
		materials.add("Everything together can shorten a cooldown by 60% at most.");
		s.put("Materials", materials);
		s.put("Amulets", List.of(
				"Recipe: two string above any wand core, in a column. Flint makes a plain one.",
				"Wear it in the necklace slot of the Accessories menu. Without the Accessories mod, hold it in your off hand.",
				"It gives half of the core's numbers and all of its powers, whether or not your wand is out. It never adds words and has no sockets.",
				"The same core in your wand and your amulet counts once. Two different cores add together.",
				"Totem and Dragon Egg amulets stay with you when you die. A Totem amulet and a totem wand share one save every ten minutes."));
		s.put("Costumes", List.of(
				"Rename any amulet at an anvil to Savior, Dauntless, Ava, Snapshot or Exodus, and wear it. Everyone sees you as that character.",
				"Armor under a costume still protects you but isn't drawn. The Wand page has a switch for each part of the costume and for the spell colors. With a part off, your armor shows there.",
				h("Savior and Dauntless"),
				"Whatever they hurt is thrown back much further and glows for a few seconds. Any sword gains 3 levels of Sharpness. Tools and swords look like the Aegis Blade. Spells are green.",
				"Press " + OmnispellClient.LEAP.getTranslatedKeyMessage().getString() + " to leap to a mob or player you're looking toward and land softly beside them, for a little Phase mana. Players can be farther away. With no one there, you leap the way you're facing.",
				h("Ava"),
				"She has the owl totem while the amulet is worn. Use it to become an owl, which can't fight, mine or cast. Gliding is free. Jump in the air to flap upward, which costs a little Phase mana. Crouch to dive. Use it again or hold something else to turn back. Tools and swords look like the Nightborn Blade. Spells are black and white.",
				h("Snapshot"),
				"Sprints four times as fast, gets hungry more slowly and jumps a little higher. Tools and swords look like a spray can. Spells are pink and baby blue.",
				h("Exodus"),
				"The same speed and jump, but a running jump goes three blocks high. Spells are green and turquoise."));
		s.put("Waypoints", List.of(
				"Waypoints come in pairs. Place both, then use either one to travel to the other. They can't be placed in the End.",
				"Sneak and use one to rename or recolor the pair. Breaking one returns it, still paired.",
				"Pairs of the same color become sets A, B and so on, in one loop: each use takes you to the next waypoint of that color. The recolor screen marks colors that are taken.",
				"Travel costs Phase mana: 1 within 500 blocks, 2 within 2,000, 3 within 8,000 and 4 beyond. An ender pearl pays instead if you run out, and always pays for travel between realms.",
				h("Dragon Egg wands"),
				"Sneak and use the wand on a block, even in the End, to summon a waypoint for 3 Phase mana, once every twenty seconds. Do it again on the waypoint to take it back.",
				"Use the summoned waypoint to pick a destination. A color takes you to one of your waypoints of that color, at random if there are several. A realm opens a portal for twenty seconds that anyone can use."));
		s.put("Potions", List.of(
				"Potions are brewed in an Alchemy Cauldron.",
				"1. Charge it with blaze powder. One powder lasts four brews.",
				"2. Pour in a liquid.",
				"3. Add up to three ingredients. Almost anything you gather works.",
				"4. Add up to two catalysts.",
				"5. Use a glass bottle on it. Each brew fills three.",
				"Use an empty hand to see what is inside, or sneak with an empty hand to tip it out.",
				"Harmful potions are thrown. Effects last a minute for each turn the potion names.",
				h("Mana potions"),
				"Water, glowstone dust and one ingredient: iron ingot for Barrier, glistering melon for Restoration, amethyst shard for Spirit, feather for Phase, magma cream for Force. Gunpowder makes them splash potions.",
				h("Liquids"),
				"Water: works with anything. Honey: heals. Milk: cleanses. Powder snow: cold. Mushroom stew: earthy. Rabbit stew or beetroot soup: hearty and hot. Bottled experience: arcane and a little unstable. Lava: destroys. Dragon's breath and ominous bottles: strongest and most dangerous.",
				h("Catalysts"),
				"Honeycomb: steadies a brew and lets plants and meats mix. Lapis: strengthens an ingredient. Redstone: longer. Fermented spider eye: makes it harmful. Sugar: makes a harsh liquid safe. Prismarine crystals: cancel the heat. Gunpowder: makes it a splash potion.",
				h("Heat"),
				"Fire, a campfire, lava or magma underneath is high heat. Soul fire, a soul campfire or ice is low heat. Many ingredients prefer one or the other.",
				h("Ruined brews"),
				"Sludge comes from catalysts with no ingredient, the same ingredient three times, or more catalysts than ingredients.",
				"The wrong heat, plants mixed with meats, very strong ingredients and dangerous liquids make a brew unstable. A little gives a side effect. Too much and the cauldron bursts and burns you, unless there is honeycomb in it."));
		s.put("The Reliquary", List.of(
				"Recipe: a bundle and a Totem of Undying.",
				"Keep it loose in your inventory. When you die it catches everything you drop and half the experience you would have lost, and waits where you fell. It can't burn, blow up or despawn, and only you can pick it up.",
				"A small diamond on your experience bar points to it. From another realm, it points to the nearest portal that leads there.",
				"It lasts six deaths. Each bundle added on an anvil repairs one."));
		s.put("Soul Bind", List.of(
				"Soul-bound items stay with you when you die. Each time, gear loses some durability, and a bundle, shulker box or ender chest loses one level.",
				"Endermen drop the books, and they are in dungeon chests. Combine two of the same level on an anvil for the next level."));
		s.put("Recipes", List.of(
				h("Wand"),
				"Plank, core, plank, in a column. Both planks are the same wood.",
				h("Book of Words"),
				"Book, amethyst shard and lapis lazuli, anywhere.",
				h("Pair of waypoints"),
				"Top: ender pearl in the middle.",
				"Middle: amethyst shard, stone bricks, amethyst shard.",
				"Bottom: three stone bricks.",
				h("Arcane Well"),
				"Top: stone bricks, amethyst shard, stone bricks.",
				"Middle: stone bricks, water bucket, stone bricks.",
				"Bottom: three stone bricks.",
				h("Alchemy Cauldron"),
				"Cauldron, blaze rod and amethyst shard, anywhere. Abandoned ones stand in swamps, dark forests, mushroom fields and the Enchanted Forest.",
				h("Wandwright's Bench"),
				"Top: three amethyst shards.",
				"Middle: obsidian, smithing table, obsidian.",
				"Bottom: three obsidian.",
				h("Arcane Focus"),
				"Top and bottom: gold ingot in the middle.",
				"Middle: amethyst shard, lapis lazuli, amethyst shard.",
				"In your off hand it pays 40% of every hit from Barrier mana.",
				h("Runic Bookshelf"),
				"Top and bottom: three faewood planks.",
				"Middle: three books.",
				h("Forest Gate"),
				"Top: moss block, emerald, moss block.",
				"Middle: amethyst shard, ender pearl, amethyst shard.",
				"Bottom: moss block, glow berries, moss block.",
				h("Amulet"),
				"Two string above a wand core, in a column.",
				h("Reliquary"),
				"Bundle and Totem of Undying, anywhere.",
				h("Pet Shell"),
				"Four nautilus shells in a square."));
		s.put(GROUP + "The world", List.of());
		s.put("Shrines and lairs", List.of(
				"Arcane shrines are stone platforms with four amethyst-topped pillars and an Arcane Well.",
				h("Lairs"),
				"Boss lairs are domes of snow and ice with one sealed door. The door shows how dangerous the boss is: hay, wood, stone, iron, gold, diamond, then netherite.",
				"Break the door with an exploration spell. Tier 1 opens hay and wood, tier 2 stone, tier 3 iron and gold, tier 4 diamond, and tier 5 netherite. The lair can't be mined or teleported into until then.",
				"Step up to the dark seal inside to wake the boss. Each is weak to one element and resists another. They drop word scrolls, rarer behind harder doors.",
				h("Razza"),
				"Once the Ender Dragon is dead, use a wand on its egg to call him. The egg isn't used up."));
		s.put("Magic creatures", List.of(
				"Some creatures spawn with magic. They have odd colors and particles around them, and may drop a common word scroll.",
				"Troll Witch, short and green: cages you in stone or puts a poison bog under you.",
				"Ice Drowned, pale blue: slows and freezes you.",
				"Blood Zombie Villager, deep red and rare: drains your health and teleports. It always drops a rare scroll and sometimes a wizard's robe. Arcanists bitten by zombies become one.",
				"Magic Bunny, lilac: jumps high and blinks away.",
				"Grave Zombie, gray-green: roots you in place.",
				"Weaver Spider, white: traps you in cobwebs.",
				"Sand Husk, sandy: blinds you.",
				"Hex Archer, violet: every arrow has an element.",
				"Flash Creeper, pale blue: teleports behind you.",
				"Void Enderman, deep purple: drags you to it.",
				"Storm Pillager: calls lightning on you."));
		s.put("Hordes and raids", List.of(
				"Horde nights, blood moons and armored monsters come at a fifth of their full rate for a new player and reach it as you get stronger.",
				"Your strength counts bosses beaten, your best wand core, your armor and hours played. A blood moon goes by the strongest player in the world, and a horde night by each player.",
				"Illager and villager ships sail the oceans, raids are bigger, and monsters fight each other."));
		return s;
	}

	/** The Lore tab: the deeper systems, and a list of every enchantment Omnispell adds. */
	public static Map<String, List<String>> lore() {
		Map<String, List<String>> s = new LinkedHashMap<>();
		s.put("Enchantments", List.of(
				"An ordinary enchanting table can give all of these.",
				h("Soul Bind"),
				"I to III. The item stays with you when you die, at a cost in durability or levels.",
				h("Wayfinder"),
				"For helmets and filled maps. Hold a map and a golden trail leads to the place it marks: a structure, a treasure or the map's center. Sneak to read the distance.",
				"On a map it is used up when you arrive. On a helmet it works with every map and wears the helmet a little.",
				h("Reservoir"),
				"I to III, for armor and wands. +10% to every reserve per level.",
				h("Wellspring"),
				"I to III, for armor and wands. Mana refills 15% faster per level.",
				h("Alacrity"),
				"I to III, for armor and wands. Spells are ready again 4% sooner per level.",
				h("Attunement"),
				"I and II, for armor and wands. One more charm slot per level."));
		List<String> charms = new ArrayList<>();
		charms.add("Each charm has three levels, and all the copies you wear count for at most " + com.omnispell.charm.Charms.CAP + ".");
		for (com.omnispell.charm.Charms.Charm charm : com.omnispell.charm.Charms.ALL.values()) {
			charms.add(charm.name() + ": " + charm.effect() + ".");
		}
		s.put("Charm list", charms);
		List<String> making = new ArrayList<>(List.of(
				"A charm is an enchanted gem set into a piece of armor.",
				"1. Build a Runic Bookshelf from three books and six faewood planks. Faewood grows in the Enchanted Forest.",
				"2. Put it within two blocks of an enchanting table.",
				"3. Enchant a gem at the table.",
				"4. On an anvil, put the armor on the left and the gem on the right.",
				"Every piece of armor has one charm slot, shown in its tooltip. With no slot free, a new charm replaces the oldest.",
				h("Gems"),
				"Any gem can take any charm, but each leans toward a few."));
		for (Map.Entry<net.minecraft.world.item.Item, com.omnispell.charm.Charms.Gem> gem : com.omnispell.charm.Charms.GEMS.entrySet()) {
			StringBuilder line = new StringBuilder(gem.getValue().name() +  ": ");
			List<String> favoured = gem.getValue().favoured();
			for (int i = 0; i < favoured.size(); i++) {
				line.append(i == 0 ? "" : i == favoured.size() - 1 ? " and " : ", ").append(com.omnispell.charm.Charms.ALL.get(favoured.get(i)).name());
			}
			int second = (int) Math.round(gem.getValue().second() * 100);
			line.append(second >= 50 ? ". Usually takes two or more." : second >= 20 ? ". Sometimes takes two." : ".");
			making.add(line.toString());
		}
		s.put("Charms", making);
		List<String> familiars = new ArrayList<>(List.of(
				"Familiars hatch from eggs found in the Enchanted Forest, in faewood blossom or on hostile creatures.",
				h("Eggs"),
				"The shell's color is the main stat and the band is the second. A pale egg is blank.",
				"Red: Power, harder hits.",
				"Green: Vitality, more health.",
				"Yellow: Swiftness, faster movement and attacks.",
				"Blue: Spirit, faster mana while it is out.",
				"Hold an egg and use a wand in your other hand to read its stats.",
				h("Soaking"),
				"Use the egg on a lava cauldron for Power, powder snow for Vitality, water for Swiftness, or an Arcane Well for Spirit. Each soak adds 2 and uses up the cauldron.",
				"An egg takes eight soaks, five minutes apart. Any left when it hatches go to its best stat.",
				h("Hatching"),
				"Sneak and use the egg on the ground.",
				h("Keeping one"),
				"A familiar follows you and fights what you fight. Use a wand on it to see its stats.",
				"Sneak and use an empty hand to pocket it, and use it on the ground to let it out. Only one can be out at a time.",
				"If it dies it returns to your pocket and rests for five minutes.",
				h("Kinds")));
		for (com.omnispell.familiar.Familiars.Species species : com.omnispell.familiar.Familiars.SPECIES.values()) {
			familiars.add(species.name() + ": " + species.gift().label + ".");
		}
		s.put("Familiars", familiars);
		s.put("Pet Shell", List.of(
				"Recipe: four nautilus shells in a square.",
				"Use it on an animal you have tamed to put the animal inside, with its name, health, saddle and chests. Use the full shell on the ground to let it out.",
				"In a Soul Bind bundle, the pet stays with you when you die."));
		s.put("Wizard's attire", List.of(
				"The Wizard's Hat, Robe and Boots give no armor. They never wear out, stay with you when you die and hold one more charm than other armor. Each adds 20% to every reserve. They can be dyed.",
				"When you die, each has a one in four chance to lose a charm.",
				h("Hat"),
				"Holds 64 items of any kind, like a bundle.",
				h("Robe"),
				"Your ward stops blows completely instead of halving them, and throws attackers back harder.",
				h("Boots"),
				"With the ward up, you walk on water, float out of lava and bounce instead of taking fall damage. It uses Phase mana, and Barrier mana in lava and falls.",
				h("Where to find them"),
				"Diamond and netherite lairs and Razza always drop the hat, and drop the robe and boots half the time. Iron and gold lairs sometimes drop any of them. Stone lairs and witches sometimes drop the hat.",
				h("Wands"),
				"A wand holds up to three charms, which work while it is in your hand."));
		List<String> realms = new java.util.ArrayList<>(List.of(
				h("The Nether"),
				"Scrolls here are one step rarer. Blaze rods make the Alchemy Cauldron.",
				h("The Enchanted Forest"),
				"Scrolls are two steps rarer, and everything hostile is half again as strong. It has faewood, familiar eggs and fae dust.",
				"1. In the overworld, build a standing frame four blocks wide and five tall from moss blocks, mossy cobblestone or mossy stone bricks. The corners can be left out.",
				"2. Use an ender pearl on the frame and walk in.",
				h("Withered gates"),
				"Old forests sometimes hold a ruined gate. Use an emerald, an ender pearl and glow berries on it to wake it, then use it with an empty hand to cross. You can also craft a Forest Gate: see Recipes."));
		if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("aerialhell")) realms.addAll(List.of(
				h("The Aerial Hell"),
				"Gate: look for a ruined sky portal in the overworld; its chest often holds a Stellar Lighter. Or mine Stellar Debris, smelt it into Stellar Portal Bricks, craft four into a Stellar Portal Frame, build a frame like a nether portal, and light the inside with a Stellar Lighter (fluorite and ruby).",
				"Rarely, in snowy or high country, a ruined Stellar portal stands in drifts of powder snow and ice. Its frame is broken, and some of it is raw Stellar Debris that must be mined, smelted into bricks and crafted back into frame before the portal can be finished. Its chest may hold fluorite or a ruby toward a Stellar Lighter. Aerial Hell's own abandoned portals also float on clouds high in the sky.",
				"A realm of floating islands, dungeons and bosses of its own. Scrolls are two steps rarer."));
		realms.addAll(List.of(
				h("The End"),
				"End cities hold the rarest scrolls.",
				"Call the dragon back with four end crystals on the exit portal, and it leaves another egg each time you kill it.",
				h("Razza's prison"),
				"Once the Ender Dragon is dead, a Dragon Egg wand's summoned waypoint can open a way there. The crying obsidian where you arrive leads back out.",
				WandParts.AETHER ? "Mythwood grows there: +10% to every reserve and +5% damage as a wand." : "Mythwood grows there, the best wood for a wand: +20% to every reserve and +10% damage.",
				"Razza drops a scroll of Mythicus for everyone who doesn't know it. Spells made with it cost about a third less."));
		if (WandParts.AETHER) realms.addAll(List.of(
				h("The Aether"),
				"Golden oak is the best wood for a wand: +20% to every reserve and +10% damage. About one Aether tree in a hundred is a golden oak, and the Valkyrie Queen's hall has saplings. Cut the logs with Silk Touch."));
		s.put("Realms and gates", realms);
		s.put("The world", List.of(
				"Razza killed the wizards and took their magic apart word by word. He scattered the words so nobody could use them against him.",
				"The words ended up in chests and on monsters. The wizards' shrines are still standing. Razza's strongest servants are sealed in domes of ice.",
				"The wizards' spirits went to the Enchanted Forest. The familiars there were theirs, and their knowledge is in the faewood.",
				"Razza is sealed in his prison. You are the last wizard. Gather the words, kill the Ender Dragon, and use a wand on its egg to break his seals."));
		return s;
	}
}
