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
		lines.add("CREATIVE LEDGER");
		lines.add("Creative mode or an operator's commands have been used in this world. Everything below was written down as it happened, and nothing in the game can erase it.");
		java.time.format.DateTimeFormatter dayFormat = java.time.format.DateTimeFormatter.ofPattern("MMM d, yyyy", java.util.Locale.ENGLISH);
		java.time.format.DateTimeFormatter timeFormat = java.time.format.DateTimeFormatter.ofPattern("HH:mm", java.util.Locale.ENGLISH);
		String lastDay = "";
		for (com.omnispell.player.CreativeLedger.Entry e : ClientState.ledger) {
			java.time.ZonedDateTime when = java.time.Instant.ofEpochMilli(e.t).atZone(java.time.ZoneId.systemDefault());
			String day = when.format(dayFormat).toUpperCase(java.util.Locale.ENGLISH);
			if (!day.equals(lastDay)) {
				lines.add(day);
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
		s.put("Getting started", List.of(
				"You are not a person. You are what is left of every wizard Razza erased: a pattern, an echo, come back for what was taken.",
				"Your Soul Bind bundle holds a starter wand, this book and a pair of waypoints. They stay with you when you die, as long as they are in the bundle or soul-bound.",
				"1. Open the Craft tab and build a spell from the words you know.",
				"2. Save it. It goes into the first free slot of the wand you are holding.",
				"3. Hold the wand. A bar of five squares appears above your health, one per spell, each showing its key (Z X C V B at first).",
				"Press a spell's key once to select it and see its name. Press it again quickly to cast. Press the key of the selected spell again later and it is deselected: with no spell selected, left-click is the plain bolt.",
				" A grey cover on the square drains away as the spell becomes ready again; stronger spells take longer.",
				"Left-click with the wand casts the spell you last selected. Sneak + left-click steps to the next slot. If that spell is still cooling, or the slot is empty, the wand throws a plain arcane bolt instead. A bolt is weak and costs 5 Force mana, so it is a stopgap and not a weapon to lean on.",
				"Hold right-click to raise the wand's ward. It cannot be seen until something strikes it; then it flashes, turns half the blow aside and throws the attacker back hard. It drains Barrier mana while it is up and more with each hit.",
				"Sprint (Ctrl) with a wand in hand and you run a third faster, spending Phase mana as you go. Switch it off with the Wand sprint button in the Spellbook tab if you would rather save the mana.",
				"In the air with a wand in hand, double-tap sprint to walk on air: the air hardens under your feet until your Phase mana runs out, a few seconds at most. It forgives most of a fall, like hay, but not all of it. Double-tap again or sneak to let go.",
				"To carry the wand in your off hand, shift-click it in your inventory as you would a shield, or sneak + right-click while holding it.",
				"You know Maxima and Minima from the start. Every spell has a Charge slot on the Craft tab: click it, then pick Maxima for a stronger spell a tier higher, or Minima for a smaller, more exact one a tier lower. A charge does not count against your wand's word limit.",
				"Spell folders: under the spell list, + makes a folder and < > step between them. Every spellbook has an Archive, kept out of the main list. Move on a spell opens a list of where it can go (or sends it straight there if there is only one place). A folder can be shown in the main list or kept out of it, renamed, or removed (its spells go back to the main list).",
				"Change the keys in the Spellbook tab: click the key under a slot, then press the key you want. Double-tap can be switched off there, so one press casts."));
		s.put("Words of power", List.of(
				"Every spell is made of words. You begin with a handful and must find the rest.",
				"Word Scrolls teach one word you do not know yet, so a scroll is never wasted. Rarer scrolls hold rarer words.",
				"Some villages have an Arcane Well, and whoever there has no trade becomes the Arcanist: look for the midnight-blue robe sewn with gold stars. You can also set a well beside an unemployed villager yourself. Rare scrolls, charmed gems and the like are one to a restock.",
				" An Arcanist buys amethyst, paper, lapis and fae dust and sells word scrolls, a rarer kind at each level, with an Arcane Focus and charmed gems along the way. A master Arcanist may offer a Forbidden scroll, the Treatise on Conjuration or the Scroll of Sparsus.",
				"Librarians sell word scrolls for emeralds too, and clerics and wandering traders sometimes do.",
				"Scrolls are found in the chests of generated structures and, rarely, on hostile creatures. Strongholds, bastions, ancient cities and End cities hold the rarest.",
				"The more words you know, the less often a new scroll appears.",
				"There are four kinds of spell: Attack, Defense, Environment and Conjuration. You begin with the first three. A treatise in the rarer vaults, or your first boss, teaches Conjuration.",
				"The Wither, the Warden and the Ender Dragon each guard a word of their own.",
				"In creative mode every word and every kind of spell is open, crafting is free, and the Omnispell tab holds a scroll for each word."));
		s.put("Crafting a spell", List.of(
				"Pick the kind of spell, then fill its slots: click a slot, then click a word. Words that do not suit the spell are greyed and sorted to the bottom.",
				"Base: the element or force. Command: what it does. Intention: why. Use + to add a Charge, Source or Attribute.",
				"A Source is where the power comes from: Divine and Celestial are holy, Infernal fiery and dark, Nature living, Arcane raw magic. It has no fixed effect of its own: the Oracle reads it into the spell, so it colours how the spell turns out (an Infernal ward might also guard against fire, a Divine bolt burn with holy light). One per spell.",
				"Crafting costs arcane essence: 5 for every two words. Discarding a spell returns half.",
				"Attack, Defense and Conjuration spells are interpreted by the Oracle. The same words always give the same spell, for everyone: the first to craft them shapes it, and everyone after is given that spell.",
				"A new spell's description has two parts. First the Oracle's picture of it: what it is, in the world. Then what it really does here, written by the game itself from the spell's own workings: how it travels, how hard it hits or how much it gives, for how long, and what it leaves behind. The second part is always the truth.",
				"The Oracle reads all your words together as one idea, so what follows is what words often do, not laws: a creature word may become a beast's traits, Time a slowing or a rewind, a Bridge of lightning a crackling trail.",
				"A defense can be cast on yourself or on others: switch it at the top of the incantation before you craft. Cast on others, the Oracle shapes it for them (a wall that drives foes back, a foe shut in an igloo, a charm, a friend healed), and a spell meant for one goes to the friend you look at. The same words on yourself and on others are two different spells.",
				"Environment spells follow fixed laws: Base + Command + Intention decide the effect. Lightning works like the wind but is lightning: it leaves the wand as bolts, and the spells that carry you (a grapple, a dash, a leap) land with a discharge that jolts the foes around you. Thunder is sound, not lightning. Light + Envelop + Concealment is invisibility. Experiment.",
				"Many commands build a shape of their own, even beside others of their kind: Sever bores a tunnel where Release blasts a crater, and Envelop with Warding closes a dome. Try every command you learn with every intention.",
				"Defense spells are support spells. The shape comes from the words: Shield and the enveloping commands raise a shell of the element around you; Disperse, Scatter and the pulsing commands burst outward and shield or mend every friend near you; Release, Guide and the reaching commands cast it at the friend you look at (one that says it is a beam or ray holds as a beam while it lasts, mending them or keeping their shield up as long as they stay in sight); binding commands mark a sanctuary circle; Mend and Regenerate heal over time; Fortify and Statue make you immovable; Conceal and Cloak hide you; Wall, Tower or Door raises a barrier, but driven by Repel, Throw, Release, Banish, Dismiss, Displace, Disperse, Scatter or Move it rolls out instead as an unseen wall of the element that touches nothing but hostile creatures and shoves them back until they hit something; a creature word calls nothing living: you take on that creature's traits instead (the wolf's speed, strength and howl; the bear's thick hide; the fox's quickness and vanishing crouch; the eagle's glide and sight; the bird's lightness; the snake's venom; the horse's speed and leap; the cat's sure landing, dark sight and the creepers that shun it; the insect's sting; the frog's leap and swimming). To drive enemies off: Banish or Dismiss (or the forbidden word Fear) makes them flee; Confuse, Disrupt, Agitate, Mislead or Distort leaves them reeling; Paralyze, Detain, Stagnate, Nullify, Freeze or Quell stuns them; Enthrall charms them. These work fully on creatures of 20 health or less, less on stronger ones, and not at all on bosses or the warden. Friends are players, pets, golems, villagers, familiars and conjured creatures.",
				"A defense spell's element is a blessing too: fire gives fire resistance, water breathing, air a slow fall and speed, stone extra armor, nature regeneration. Maxima sometimes carries a spell meant for you out to your friends as well. The description says exactly what yours does.",
				"Conjurations call creatures, armed warriors or masonry. A creature word picks the beast; a weapon word calls a skeleton warrior (Bow and Arrow archers, Sword, Blade, Club, Spear), and a weapon word with a creature word that walks (Wolf, Bear, Fox, Cat, Horse, Frog) calls the warrior riding that creature, for half as much mana again; with a creature that flies (Bird, Eagle, Insect, Snake) there is no warrior, and the creature takes the weapon's gift instead: Bow, arrows loosed along with its breath; Sword or Blade, slashing claws that catch what stands beside its prey; Club, heavy blows that throw foes back; Spear, spears it hurls; Bridge, Wall and Tower raise masonry of the spell's own stuff where it has one (wool from silk in its colour, iron from metal, deepslate from earth, sandstone, mud brick, obsidian from lava that Freeze quenches), otherwise its element's dressed stone; it turns to glass and fades, and breaking or blasting it gives nothing. With no creature in the spell and a command that closes around things (Envelop, Cover, Smother and the like), it builds instead: in malice, a barred cage around the creature you look at that smothers it while it holds; otherwise a domed shelter over you, its doorway of hardened air (crouch to pass; enemies wade through slowly). A colour word with no creature and no weapon calls a being of that colour: called to guard (Shield, Protect, Warding and the like), a hollow knight, an empty suit of armour in that colour with sword and shield; otherwise a featureless sprite. With a mighty base word (Space, Time, Void and their like) the hollow knight comes with a shelter raised around you. A creature of thunder or sound strikes with a blast of sound. A conjured bridge does what its spell says it does, and nothing it does not: one that strikes raises spikes under foes on it or against it; one that protects is a covered tunnel with gates foes cannot open; one that binds holds foes fast; one that heals mends friends on it; one that hastens speeds them; one that throws flings foes off its sides; one that hides makes friends crossing it unseen; one that floats lets friends who fall drift down; one that reveals makes foes near it glow; one that shoots fires from its lamps; one that crumbles drops its deck out under foes. A bridge that claims none of these is a plain bridge. Sparsus calls two or three at once, Sparsus with Maxima three to five; Maxima alone makes one twice the size. Duratus makes things last longer.",
				"Each conjured creature bites what is close and casts the spell's own magic at what is not (archers shoot element-tipped arrows instead). If its description promises more, such as health flowing back to you, a burst when it dies, guarding you, or mending you, it keeps that promise. It never harms you or your friends.",
				"A few environment spells carry a second working on top of their own, and some only once they are strong enough: a raging fire may become an inferno at a high tier. A spell's description says what it carries, and what it would gain at a higher tier.",
				"An attack's command decides how it takes hold of what it hits: Release hurls it into the air, Repel blasts it back, a binding command roots it, Freeze or Petrify locks it in a shell, Disintegrate or Erode crumbles it (earth swallows it into sand, fire burns it toward ash, anything else blinds it with its own dust). Its element adds a touch of its own now and then. A lightning or thunder spell leaves the wand as a jagged bolt. One that says it is a beam (a beam, ray, lance, jet, stream or torrent) pierces: everything in its path is struck, the first in full and the rest at a little over half, each marked by its element. Chain lightning leaps from what it strikes to the next foe within six blocks, and on, three times (four from tier 4), never to a friend; a conjured creature's blows chain the same way. Ice freezes its target in a block of ice, wind catches it in a vortex, fire spreads. The spell's description says which.",
				"UNLOCKING CONJURATION",
				"Conjuration calls creatures and things to fight beside you. You do not begin with it. There are three ways to learn it.",
				"1. Defeat any lair boss past the first tier (a wooden door or better). Your first such victory teaches it at once.",
				"2. Find a Treatise on Conjuration. They lie, about one chest in ten, in the rarer vaults: strongholds, bastions, fortresses, woodland mansions, trial chambers, ancient cities, End cities, the harder boss lairs and the ruins of the Enchanted Forest. Read it like a scroll.",
				"3. In creative mode it is simply open.",
				"Once learned, pick Conjuration on the Craft tab. Summon, Invoke and Awaken with Creation make allies; an Attribute word such as Wolf or Bear shapes what answers.",
				"ATTRIBUTE WORDS",
				"Colours, creatures and shapes: Blue, Sword, Wolf, Wall. Every spell has an Attribute slot on the Craft tab. Each attribute belongs to certain kinds of spell (weapons to Attack, Shield to Defense, Wall and Tower to Defense, Conjuration and Environment (and Wall to Attack too, where it rolls out as a surging wall of the element that carries every creature in its path until it hits something), creatures to Conjuration and Defense, never Attack); words that do not fit are greyed out. Colours fit anything. On Attack and Defense spells the Oracle works the attribute into the spell; Conjuration needs one, as it decides what answers the call; on Environment spells a colour word tints the hardened magic. An attribute counts as one of your wand's words.",
				"WEAPON WORDS",
				"An Attack spell with Sword, Blade, Club or Spear lends your wand that weapon's way of striking for 30 seconds or more; the wand stays a wand, wrapped in a ghost of the weapon drawn in the spell's colour. Left-click strikes with the spell's element. A sword sweeps what stands beside its target, a blade strikes fast, a club hits hard and throws back, a spear reaches further. With Arrow the spell looses a magic arrow; with Bow, a spread of three.",
				"CANTRIPS",
				"On the Environment tab, craft a base word with nothing else and you get its cantrip: a small, quick, cheap trick, named for the word (Ignis becomes Ignisse). Fire words give Kindle, a little fireball that lights things like a fire charge and cooks or smelts loose items where it lands. Water words give Nourish, which works as bone meal and wets farmland. Air words give Gust, a second jump in mid-air. Earth and stone words give Clod, which sets one block where you look and lifts you if you aim at your feet. Ice chills water to ice, Light hangs a light, Void blinks you a few steps, Shadow hides you for a moment, Blood closes a small wound.",
				"VORTEXES",
				"Air magic sometimes catches a creature in a vortex and holds it spinning off the ground; with an enveloping command (Envelop, Shield, Cover) it always does. A weak spell makes a dust devil that holds one creature for a moment. From tier 3 it is a whirlwind that gathers up others nearby, and at tier 5 a tornado that holds them for five seconds.",
				"LEAVING OUT THE INTENTION",
				"An Environment spell does not need an intention. Without one the command is simply let loose: an enveloping command becomes a wild bound that flings you far and high, a bursting one a dash, a growing one a flush of growth, and so on.",
				"SPARSUS",
				"A rare charge word, found on Ancient scrolls. Put it in a spell's Charge slot and the spell spreads: an attack or affliction also washes over everything within a few blocks of its target at a little over half strength, and an environment spell reaches one tier further.",
				"Kills made with fire magic leave their meat already cooked.",
				"WHAT SPELLS COST",
				"Attack spells cost 7 mana at tier 1 and 3 more per tier, less with Minima. Which reserve depends on the element: fire, ice, storm, stone and nature draw on Force; shadow, light, void, blood and arcane draw on Spirit. Carry some of each and you have two reserves to fight from. The wand's plain bolt costs 5 Force. Shields draw on Barrier, healing on Restoration, holds and stuns on Spirit, and vanishing and stepping through space on Phase. The coloured pip on a spell's square shows which reserve it uses, and that reserve's bar flashes when it is drawn on.",
				"ENVIRONMENT SPELLS",
				"The Oracle reads an environment spell's words as it reads every other kind: the command and the intention are its job, the base word what it is made of, and it picks one of the game's own effects to do it. A base word alone is a cantrip. The spell's description always says what it will do. If the Oracle cannot be reached, the old table of command and intention kinds gives the spell instead.",
				"What the table gives, roughly, and what the Oracle mostly reaches for: harsh intentions (Malice, Banishment, Weakening, Nullification) break things: carve a tunnel, drill a shaft, blast a crater, open a pit, dig a moat, flatten the land, drive off water and snow, wither plants away, transmute blocks, or call a strike from the sky.",
				"Guarding intentions (Warding, Fortitude, Restoration, Preservation, Soothing) build and tend: wall, ring wall, dome, platform under your feet, mend the land, quicken growth, calm the weather, or attune yourself to your element (water breathing for Water, fire immunity for Fire, slow falling for Air, and so on).",
				"Shaping intentions (Binding, Transformation, Empowerment, Creation) work the world: harden water to ice, change the weather, gather loose items, conjure a spring or a mound, lay a path, raise a tree, shape a golem, or lay a field of your element on the ground.",
				"Travelling intentions (Liberation, Transportation) move you: a launch straight up, a leap forward, bridge, stairs, pillar, teleport, grapple, dash, phase through a wall, a steed.",
				"Light + Envelop + Concealment makes you invisible, though what you wear and carry still shows. Add Maxima, or use a tier 4 base word or stronger, and you vanish entirely, armour and all. While you are invisible, by spell or potion, creatures lose track of you; only one you strike while unseen knows where you are, until the invisibility ends.",
				"Insight shows things: living creatures, ores, hidden chests and spawners, the way to a village, a waymark to find your way back, lasting lights. Concealment hides you or fools others: invisibility, smoke, decoys, a thicket of leaves, a lull that makes hunters forget you.",
				"The Oracle can also reach for the rare workings: black holes, quicksand, vortices, mines and live wires, geysers, meteors, infernos, blizzards and earthquakes. The great ones are earned by mighty words, Maxima or a long incantation.",
				"THE ELEMENT'S MARK",
				"Whatever the spell does, the base word's element leaves its mark on the ground and on any creature caught in it. Fire scorches, leaves flames and fuses sand to glass. Ice freezes water and settles snow. Water floods pits and moats. Wind throws things outward. Light leaves lasting lights. Shadow puts out torches and blinds. Void drags things inward. Blood withers and heals you. Stone slows.",
				"A strike takes the element's shape too: true lightning for Lightning and Thunder, purple lightning for Void, a pillar of flame for Fire, a lance of frost for Ice.",
				"MATERIAL AND REACH",
				"The base word is also what you build with. Earth builds with dirt and leaves grass behind; Sand, Mud, Ice, Wood, Vine and Lava build with their own stuff, and stone-like words with cobblestone. These stay. Stranger words conjure hardened magic in their own colour that fades after a minute or so. Wind's hardened air is solid to you and your friends but crouch and you walk straight through it (standing on it, you stay up); hostile creatures wade through it slowly.",
				"The base word's tier is the spell's reach: a tier 1 tunnel is 5 blocks long, a tier 5 tunnel 22. Maxima adds a tier, Minima takes one away. Breaking spells leave ores standing and drop nothing; harder rock needs a higher tier, and obsidian only yields to tier 5.",
				"How many words a spell may hold depends on the best wand core you carry."));
		List<String> wands = new ArrayList<>();
		wands.add("Recipe: a core between two of the wand's base, in a vertical line in a crafting grid: two planks of the same wood, or two bones, two end rods or two lightning rods." + (WandParts.AETHER ? " A Golden Oak wand takes two golden oak logs from the Aether." : ""));
		wands.add("A wand holds five spells. The spells stay on the wand, so a second wand is a second loadout. Your mana does not reset when you switch.");
		wands.add("Five slots not enough? Carry more wands. Keep one for fighting, one for building, one for getting around, each with the wood and core that suit its spells: a Heavy Core wand for brawls, a Phantom Membrane wand for climbing, an Enchanted Apple wand for the Nether. Swap with the hotbar keys.");
		wands.add("Name a wand on an anvil, like any other item, so you can tell your loadouts apart. The name shows in the Spellbook tab.");
		wands.add("WOODS");
		for (WandParts.Wood wood : WandParts.WOODS.values()) {
			StringBuilder sb = new StringBuilder(wood.label + ": " + wood.blurb);
			for (Map.Entry<ManaPool, Integer> e : wood.mana.entrySet()) sb.append(" +").append(e.getValue()).append("% ").append(e.getKey().label).append('.');
			if (wood.damage > 0) sb.append(" +").append((int) wood.damage).append("% spell damage.");
			wands.add(sb.toString());
		}
		wands.add("CORES");
		for (WandParts.Core core : WandParts.CORES.values()) {
			if (core.id.equals("nether_star") || core.id.equals("warden_heart")) continue; // boss cores are for you to discover
			String from = WandParts.MOD_NAMES.get(WandParts.CORE_MODS.getOrDefault(core.id, "")); // where another mod's core comes from
			StringBuilder sb = new StringBuilder(core.label + " (" + (from == null ? "" : "from " + from + ", ") + core.words + " words): " + core.blurb);
			for (Map.Entry<ManaPool, Integer> e : core.mana.entrySet()) sb.append(" +").append(e.getValue()).append("% ").append(e.getKey().label).append('.');
			wands.add(sb.toString());
		}
		wands.add("Any core also makes an amulet (two string above it), which gives half its numbers and all its powers while worn. See Amulets and costumes.");
		wands.add("Some cores come only from great foes. Those are not written here.");
		wands.add("THE WANDWRIGHT'S BENCH");
		wands.add("Recipe: three amethyst shards along the top; obsidian, a smithing table, obsidian in the middle; three obsidian along the bottom.");
		wands.add("A beacon wand has two sockets for more cores. Hold the wand, a core in your other hand, and use the bench: the core is set in and the wand gains all it does (its reserves, its strength, its powers). With both sockets full, the core set first comes back to you whole. Use the bench with your other hand empty to take the last core out.");
		wands.add("Sneak and use the bench twice to take any wand apart. Each of its cores comes back 60% of the time, and the rarest always do (Beacon, Warden's Heart, Nether Star, Dragon Egg, Dragon Head, Conduit, Heavy Core, Enchanted Apple, Heart of the Sea, Netherite, Wither Skull, Totem); the wood and the rest are lost.");
		s.put("Wands", wands);
		List<String> materials = new ArrayList<>();
		materials.add("Every number here is exact, and it is what the game does. Four worn pieces of the same material give four times as much.");
		materials.add("ARMOR, PER PIECE WORN");
		materials.add("Wizard's hat, robe or boots: +20% to every mana reserve.");
		materials.add("Gold: +15% to every reserve, and mana refills 8% faster. It wears out fastest.");
		materials.add("Leather: +12% to every reserve.");
		materials.add("Chainmail: +8% to every reserve, and spells are ready again 3% sooner. A turtle shell also gives +8%.");
		materials.add("Copper: +6% to every reserve, and mana refills 10% faster.");
		materials.add("Iron: +3% to every reserve, and shields and healing are 5% stronger.");
		materials.add("Diamond: no mana, but a 4% better chance for a spell to strike twice as hard.");
		materials.add("Netherite: no mana, but spells hit 5% harder.");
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
			if (!heading) materials.add("ARMOR FROM OTHER REALMS, PER PIECE WORN (weakest armor first)");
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
		materials.add("TRIMS (on any armour, the wizard's hat, robe and boots too): a trimmed piece also gives half of what its trim's material gives as armour. Gold trim: +7.5% to every reserve and mana refills 4% faster. Copper: +3% and 5% faster. Iron: +1.5% and shields and healing 2.5% stronger. Diamond: a 2% better chance to strike twice as hard. Netherite: spells hit 2.5% harder. Emerald: shields and healing 3% stronger. Lapis: spells ready 2% sooner. Redstone: mana refills 4% faster. Amethyst: +5% to every reserve. Quartz: spells hit 2% harder. Resin: +3% to every reserve.");
		materials.add("WAND BASES (planks of a wood, or bones, end rods or lightning rods)");
		for (WandParts.Wood wood : WandParts.WOODS.values()) {
			StringBuilder sb = new StringBuilder(wood.label + ":");
			for (Map.Entry<ManaPool, Integer> e : wood.mana.entrySet()) sb.append(" +").append(e.getValue()).append("% ").append(e.getKey().label).append(',');
			if (wood.damage > 0) sb.append(" +").append((int) wood.damage).append("% spell damage,");
			if (wood.element != null) sb.append(" ").append(wood.element).append(" spells +20% damage,");
			if (sb.charAt(sb.length() - 1) == ',') sb.setLength(sb.length() - 1);
			if (sb.charAt(sb.length() - 1) == ':') sb.append(" nothing extra");
			materials.add(sb.append('.').toString());
		}
		materials.add("WAND CORES");
		materials.add("Each core and exactly what it does is listed on the Wands page.");
		materials.add("ENCHANTMENTS (armor, the wizard's attire, and wands)");
		materials.add("Reservoir: +10% to every reserve per level. Wellspring: mana refills 15% faster per level. Alacrity: spells are ready again 4% sooner per level. Attunement: one more charm slot per level.");
		materials.add("Cooldowns can be shortened by at most 60% in all.");
		s.put("Materials", materials);

		s.put("Mana", List.of(
				"You have five mana reserves. Each pays for one kind of magic and refills on its own.",
				"Barrier pays for shields, the wand's ward and damage thrown back. Restoration pays for healing. Force pays for attacks of fire, ice, storm, stone and nature, and for the wand's bolt. Spirit pays for attacks of shadow, light, void, blood and the arcane, and for stuns, charms, fear and confusion. Phase pays for dodging, teleporting, vanishing, the wand sprint and air-walking.",
				"Every spell also has a cooldown: stronger spells take longer to be ready again. Some wand cores and armor shorten it.",
				"Your reserves grow with what you carry, not with a level. The wand's wood raises some of them. Gold and leather armor hold the most magic, chainmail and copper some, iron a little, diamond and netherite none.",
				"The Materials page says what each material is good for.",
				"Mana potions refill one reserve. Drink one for half the pool, or throw a splash one to refill a third of it for everyone it lands near, you and your friends alike. They are brewed: see Potions.",
				"Press H to show or hide the mana display."));
		s.put("Rituals", List.of(
				"A ritual is two to four parts read as one great spell. Choose Ritual on the Craft page, then its kind: Attack, Defense, Conjure or Explore.",
				"Each part is words of its own, or a spell from your book: in a part's Base list, choose Spellbook, then a folder, then the spell.",
				"Order matters. The first part is the working, what the ritual mainly is; each part after it adds to it, and counts for less. Walls, then fire, then cats is a keep with a lava ravine guarded by fire cats; cats, then fire, then walls is an army of armored fire cats.",
				"Crafting one costs 50, 65 or 80 essence, for two, three or four parts.",
				"A ritual is channelled three seconds a part: hold still with your wand raised. Move, lower the wand or take a heavy blow and it breaks off; the parts already finished stay, the rest are lost.",
				"It takes a great share of one reserve (60%, 75% or 90%) and comes again only after minutes.",
				"While what it made still stands, that reserve holds half as much: a quarter with two standing, an eighth with three.",
				"Conjured buildings and armies stand 5 to 20 minutes (Duratus always draws it out to 20). You are told a minute before one fades; cast it again while it stands and its time begins anew instead of making a second.",
				"Exploration rituals make what stays: houses, towers, bridges, tunnels, stairways, walls, groves and clearings, plain and cheap. Their guardians are real tamed animals.",
				"Attack rituals scar the land they strike: some blocks fall loose as themselves, others are lost. A black hole tears blocks out of the ground.",
				"Defense rituals can clad you and the friends beside you in see-through armor of light, netherite, gold, diamond, iron or a wizard's colour, with boons such as strength or haste."));
		s.put("Arcane essence", List.of(
				"Essence is what a new spell is made from. You only spend it when crafting.",
				"Draw it from an Arcane Well: use the well, wait for the surge (a chime and a burst of light), then use the well again before the surge fades. Too early or too late and it slips away.",
				"When your essence is full, hold a glass bottle at the well. Three catches fill it into an Arcane Potion, which restores essence anywhere. Potions stack to 16.",
				"Wells stand in arcane shrines across the world. One can also be built: stone bricks around an amethyst shard (top middle) and a water bucket (centre)."));
		s.put("Waypoints", List.of(
				"Waypoints come in pairs. Place both ends, then use either one to travel to the other.",
				"Recipe (makes a pair): an ender pearl on top; amethyst shard, stone bricks, amethyst shard in the middle row; three stone bricks along the bottom.",
				"Each pair you make takes the next of twenty colours, so you can tell your pairs apart.",
				"Sneak and use a placed waypoint to name the pair or change its colour. Both ends change together.",
				"Travel costs Phase mana: 1 within 500 blocks, 2 within 2,000, 3 within 8,000, 4 beyond. With no Phase mana left, an ender pearl pays instead.",
				"Crossing between worlds always takes an ender pearl.",
				"Breaking a waypoint returns it, still bonded to its partner. A lone waypoint from an odd stack has no partner and cannot be placed.",
				"No waypoint can be placed in the End.",
				"SUMMONED WAYPOINTS",
				"A wand with a Dragon Egg core (its own, or set into a beacon) can summon a waypoint: sneak and use the wand on a block. It costs 3 Phase mana, and the egg needs twenty seconds before it can do it again. Not in the End. Sneak and use it again on the summoned waypoint to take it back, and the Phase comes back to you. The Egg button in the Spellbook switches this on and off.",
				"Use the summoned waypoint to choose where it goes. The colours your waypoints wear are boxed, with their names above them; pick one and you are taken to a waypoint of that colour (one of them at random, if there are several) and the summoned one is spent. Landed at the wrong one? Use the waypoint you arrived at.",
				"Below the colours are the realms: the Overworld, the Nether, the Aerial Hell, the Enchanted Forest and Razza's Prison. Pick one and the summoned waypoint becomes a way there for twenty seconds. Anyone may step onto it or use it before it closes."));
		s.put("Potions", List.of(
				"Brewing uses an Alchemy Cauldron, not a brewing stand: a cauldron, a blaze rod and an amethyst shard. Like all brewing, it waits for the Nether.",
				"1. Charge it with blaze powder. Each powder is good for four brews.",
				"2. Pour in a liquid. It decides the potion's character.",
				"3. Add up to three ingredients. Almost anything gathered can be brewed.",
				"4. Add up to two catalysts if the brew needs them.",
				"5. Mind the heat under the cauldron.",
				"6. Use a glass bottle on the cauldron. Each brew fills three bottles.",
				"Empty hand on the cauldron shows what is inside and how steady it is. Sneak + empty hand tips it out.",
				"A FIRST BREW: MANA POTIONS",
				"Most of what the cauldron makes is for you to discover. One family is known to every wizard, and it is a good way to learn the steps: charge the cauldron, pour in water, add glowstone dust, then one ingredient for the reserve you want.",
				"Iron ingot: Barrier. Glistering melon slice: Restoration. Amethyst shard: Spirit. Feather: Phase. Magma cream: Force.",
				"Bottle it and you have three potions that each refill half of that reserve. Add gunpowder as well and they become splash potions: throw one at your feet, or at a friend, and everyone it lands near gets a third of that reserve back. These come out the same at any heat.",
				"LIQUIDS",
				"Water is versatile. Honey heals. Milk soothes and cleanses. Powder snow (Frostmelt) is cold and still. Mushroom stew (Fungal Broth) is earthy; rabbit stew or beetroot soup (Hunter's Stock) is hearty and hot.",
				"Bottled experience (Liquid Memory) is arcane and a little unruly. Lava destroys. Dragon's breath and ominous bottles are the strongest and the most dangerous to brew with.",
				"CATALYSTS",
				"Honeycomb is the harmonizer: it lets flora and fauna mix and steadies a volatile brew. Lapis draws out an ingredient's nature. Redstone makes it last. Fermented spider eye turns a brew into a weapon. Sugar makes a harsh liquid safe. Prismarine crystals cancel the heat.",
				"Catalysts act on ingredients. They are not ingredients themselves.",
				"HEAT",
				"Fire, a campfire, lava or magma underneath is high heat. Soul fire, a soul campfire or ice is low heat. Anything else is room heat. Many ingredients prefer one heat.",
				"WAYS TO RUIN A BREW",
				"Sludge: catalysts with nothing to act on, the same ingredient three times, or more catalyst than substance. A liquid and a pile of lapis is sludge.",
				"Boiling over: wrong heat, flora mixed raw with fauna, very potent ingredients, a dangerous liquid, a weaponizer. Each adds volatility. Too much without honeycomb and the cauldron bursts, the brew is lost, and you are burned.",
				"An uneasy brew still works, but comes out with a side effect.",
				"The same recipe at the same heat always makes the same potion. Gunpowder makes a potion for throwing. Glowstone dust makes potions that restore or drain mana.",
				"Use a potion to drink it. A potion is slower magic than a spell: what it gives you lasts a minute for each turn it names, so a three-turn draught holds for three minutes. Harmful potions are thrown where you look instead. Potions stack to 16 and there is no limit on how many you carry."));
		s.put("Recipes", List.of(
				"Rows are read top to bottom, left to right. A dash is an empty space.",
				"WAND",
				"Plank / core / plank, in one column, both planks the same wood. Any of twelve woods; the cores are listed under Materials. The wood sets mana, the core sets how many words a spell may hold.",
				"BOOK OF WORDS",
				"Book + amethyst shard + lapis lazuli, anywhere in the grid. The book also stays with you when you die.",
				"WAYPOINTS (makes a bonded pair)",
				"-  ender pearl  -   /   amethyst shard  stone bricks  amethyst shard   /   stone bricks x3",
				"ARCANE WELL",
				"stone bricks  amethyst shard  stone bricks   /   stone bricks  water bucket  stone bricks   /   stone bricks x3",
				"ALCHEMY CAULDRON",
				"Cauldron + blaze rod + amethyst shard, anywhere in the grid. Abandoned ones also stand over old campfires in swamps, dark forests, mushroom fields and the Enchanted Forest.",
				"ARCANE FOCUS",
				"-  gold ingot  -   /   amethyst shard  lapis lazuli  amethyst shard   /   -  gold ingot  -. Held in the off hand it is a wizard's shield: 40% of every hit is paid from your Barrier mana instead of your health.",
				"FOREST GATE",
				"moss block  emerald  moss block   /   amethyst shard  ender pearl  amethyst shard   /   moss block  glow berries  moss block",
				"FAEWOOD PLANKS",
				"One faewood log makes four.",
				"RUNIC BOOKSHELF",
				"faewood planks x3   /   book x3   /   faewood planks x3. Stand it within two blocks of an enchanting table to charm gems.",
				"FAMILIAR EGGS",
				"Not crafted: found in faewood blossom or on what hunts in the Enchanted Forest. Soak in a lava, powder snow or water cauldron, or an Arcane Well. See Familiars under Lore.",
				"CHARMED ARMOR",
				"Anvil: armor on the left, an enchanted gem on the right."));
		s.put("Magic creatures", List.of(
				"Now and then a creature is born touched by magic. You can tell by its colour, the motes of it that hang about it, and sometimes its size. A hex stops their spells as it stops any special attack.",
				"Troll Witch (a witch, shorter and green): cages you in mossy stone, or lays a cursed bog of soul sand under you that poisons.",
				"Ice Drowned (pale blue): throws frost that chills and slows you; its blows freeze.",
				"Blood Zombie Villager (deep red, rare, in the rags of an arcanist's robe): drinks your health to heal itself, and steps through the dark to your side when you keep away, or away from you when struck. An arcanist bitten by a zombie rises as one. It always drops a rare scroll, and sometimes a wizard's robe.",
				"Magic Bunny (lilac): leaps very high and blinks away when struck.",
				"Grave Zombie (grey-green, a little bigger): roots you in place when close. Weaver Spider (white): snares you in cobwebs. Sand Husk (sandy): blinds you with a blast of sand.",
				"Hex Archer (violet): every arrow it looses carries an element of its own. Flash Creeper (pale blue): blinks in behind you. Void EnderMan (deep purple): drags you toward it. Storm Pillager: calls lightning down where you stand.",
				"Any of them may drop a common word scroll when you defeat it."));
		s.put("Shrines and lairs", List.of(
				"Arcane shrines stand in the open across the world: a stone platform, four amethyst-crowned pillars, and an arcane well at the centre. Draw your essence there.",
				"Boss lairs are white domes of snow and ice, like great igloos, with a single sealed door.",
				"The door's material tells you how dangerous the lair is: hay, then wood, stone, iron, gold, diamond, and netherite for the worst of them. A sealed lair cannot be broken into by hand, and no phase, blink or teleport will carry you through its walls. Carve or blast the door with an environment spell: tier 1 opens hay and wood, tier 2 stone, tier 3 iron and gold, tier 4 diamond, tier 5 netherite. Once the boss wakes the seal is gone and the lair is ordinary blocks again.",
				"Inside is a dark seal. Step close and the boss breaks out. It has a boss bar, an element it resists and one it is weak to, and tricks of its own.",
				"Each boss drops word scrolls, rarer for harder lairs. Your first victory also teaches Conjuration.",
				"The Bosses tab keeps count.",
				"Razza is not in this world. When the Ender Dragon is dead, take a wand to its egg. The egg is not used up, so bring your friends. A Dragon Egg wand can also open a way to his prison (see Realms and gates)."));
		s.put("A world that fights back", List.of(
				"The world's threats grow with you. Horde nights, blood moons and monsters in armour come at a fifth of their usual rate to someone new, and more often as you grow powerful, until at your height they come at their full rate.",
				"Power is counted from the bosses you have beaten (eight for all of it), the best wand core you carry, the armour you wear and the hours you have played. A blood moon is weighed by whoever is strongest in the world; a horde night by each player for themselves. When the dead pass you by, you are told.",
				"Fleets of illager and villager ships sail the oceans, raids come stronger, and monsters fight one another as readily as they fight you."));
		s.put("Dark magic", List.of(
				"Spells made with forbidden words (Void, Blood, Death, Decay, Marrow, Fear, Pain, Flesh, Hollow) are dark magic, and so is anything the Oracle calls dark. They are very strong. Each cast fills your Corruption bar, which shows beside your mana whenever a forbidden spell is on the wand in hand.",
				"Corruption drains away by itself, from full to nothing in about ten minutes, and is gone at once after ten minutes without a forbidden cast.",
				"From half full, dark veins creep over your body for everyone to see, and a faint darkness clings to you. From 60%, your hearts turn purple and fall away, down to half your health when the bar is full. Purple hearts shrug off much of any harm that is not a blow struck by hand: arrows, falls, fire, magic and blasts do up to half as much.",
				"When the bar is full, forbidden spells no longer need their own reserve. If it runs short, the spell tears a tenth of every other reserve away to pay for itself. It is a poor bargain, and a powerful one."));
		s.put("The Reliquary", List.of(
				"A bundle and a Totem of Undying, crafted together, make a Reliquary. Keep it loose in your inventory: not in a bundle, not in the hat.",
				"When you truly die, it catches everything that falls from you, and half the experience you would have lost, and lies where you fell. What Soul Bind keeps (the bound bundle, the book, the wizard's hat and what is in it, the robe and boots, a totem wand) stays with you as always, so nothing is ever doubled.",
				"It never burns, is never blasted apart and never despawns, and only you can pick it up. When you do, everything comes back into your inventory, and what does not fit lands at your feet. Armor goes back on if the slot is free.",
				"A small diamond on your experience bar points to it. From another realm it points to the nearest portal that leads there (a nether portal, the stronghold for the End, a Forest Gate); with no portal near, it waits until you are in the same realm. Its coordinates are also told to you when you die.",
				"It holds six deaths. Mend it with a bundle on an anvil, one use per bundle."));
		s.put("Amulets and costumes", List.of(
				"An amulet is a wand core on a string: two string above any wand core, in a vertical line in a crafting grid. A flint will do for a plain one.",
				"Wear it in your necklace slot (the Accessories menu). Without the Accessories mod, hold it in your off hand instead.",
				"A worn amulet gives half of its core's numbers (spell damage, critical strikes, healing, quicker spells, mana refill, deeper reserves, its element) and all of its powers, with your wand put away or out. A power that says 'while it is in hand' works while the amulet is worn.",
				"It never adds words to a spell, and it has no sockets: a Beacon amulet gives Haste and Speed and its share of the beacon's numbers, and nothing more. The same core in your wand and at your neck counts once; two different cores add together.",
				"A Totem amulet stays with you when you die, and its save (a killing blow leaves you standing, once every ten minutes) works while worn. A totem wand shares that one save. A Dragon Egg amulet stays with you too.",
				"COSTUMES",
				"Rename any amulet at an anvil to Savior, Dauntless (Savior with his hood up over his helmet) or Ava and wear it. You are dressed as that character, cape and all, for everyone who sees you. The name sets the look and the core sets what it gives, so the two never get in each other's way.",
				"Armor worn under a costume still protects you, it just isn't drawn. Take the amulet off to look like yourself again.",
				"A character brings their blade. Any sword, axe, pickaxe, shovel, hoe or mace you hold is drawn as the Aegis Blade (Savior, Dauntless) or the Nightborn Blade (Ava). In your inventory, and in everything it does, it is still the item it is.",
				"A character's spells take their colours: the dust of Savior's spells is green, Ava's black and white. Shapes, flames, snow and sparks stay as the spell made them.",
				"Savior and Dauntless are strong: whatever they hurt, by hand, weapon, arrow or spell, is thrown back much further.",
				"Ava has the owl totem. It comes to her while the amulet is worn and is gone when it comes off. Hold it in your main hand and use it to become an owl: half your height, able to fly (double-tap jump), unable to fight, mine or cast. Use it again, or hold anything else, to turn back; in the air you are let down gently."));
		s.put("Soul Bind", List.of(
				"Soul-bound items stay with you when you die, at a cost. Your starter bundle is soul-bound, and so is everything inside it.",
				"Books drop from endermen and lie in dungeon chests. Combine two of the same level in an anvil for the next level.",
				"Gear loses durability each time it is kept. A bundle, shulker box or ender chest loses one level instead."));
		return s;
	}

	/** The Lore tab: the deeper systems, and a list of every enchantment Omnispell adds. */
	public static Map<String, List<String>> lore() {
		Map<String, List<String>> s = new LinkedHashMap<>();
		s.put("Enchantments", List.of(
				"These join the vanilla enchantments. All but the charm enchantments can come from an ordinary enchanting table.",
				"SOUL BIND",
				"Soul Bind I-III. The item stays with you when you die, at a cost in durability or levels. Books drop from endermen and lie in dungeon chests.",
				"WAYFINDER",
				"Wayfinder, on helmets and filled maps. Hold a map and a trail of golden dots, seen only by you, runs toward the place it marks: an explorer map's structure, a treasure map's X, or a plain map's middle. Sneak to read how far it is. On a map it is free and is used up on arrival; on a helmet it works with every map and wears the helmet a little. A wand with a Spyglass core does the same for free, and follows a marked map carried on your hotbar too. Cartographer villagers sell explorer maps.",
				"RESERVOIR",
				"Reservoir I-III, on armor. +10% to every mana reserve per level, per piece.",
				"WELLSPRING",
				"Wellspring I-III, on armor. +15% mana refill speed per level, per piece.",
				"ALACRITY",
				"Alacrity I-III, on armor. -4% spell cooldown per level, per piece.",
				"ATTUNEMENT",
				"Attunement I-II, on armor. One more charm slot per level. Every piece of armor has one slot without it."));
		List<String> charms = new ArrayList<>();
		charms.add("Charm enchantments only ever settle on gems. Each has three levels. However much you wear, one charm never counts for more than " + com.omnispell.charm.Charms.CAP + " levels.");
		for (com.omnispell.charm.Charms.Charm charm : com.omnispell.charm.Charms.ALL.values()) {
			charms.add(charm.name() + ": " + charm.effect() + ".");
		}
		s.put("Charm list", charms);
		List<String> making = new ArrayList<>(List.of(
				"A charm is an enchanted gem set into a piece of armor.",
				"1. Bring faewood home from the Enchanted Forest and build a Runic Bookshelf: faewood planks above and below three books.",
				"2. Stand it within two blocks of an enchanting table. Without one, the table offers a gem nothing. It also counts as a bookshelf.",
				"3. Enchant a gem as you would a tool: one gem, lapis, levels.",
				"4. On an anvil, put armor on the left and the enchanted gem on the right. The charm is set into the armor.",
				"Hover over any armor to see its charm slots and what is in them. If every slot is full, a new charm pushes out the oldest.",
				"GEMS",
				"Each gem leans towards certain charms, though any gem can take any charm. Rarer gems often take two charms at once, and sometimes three."));
		for (Map.Entry<net.minecraft.world.item.Item, com.omnispell.charm.Charms.Gem> gem : com.omnispell.charm.Charms.GEMS.entrySet()) {
			StringBuilder line = new StringBuilder(gem.getValue().name() + " leans to ");
			List<String> favoured = gem.getValue().favoured();
			for (int i = 0; i < favoured.size(); i++) {
				line.append(i == 0 ? "" : i == favoured.size() - 1 ? " and " : ", ").append(com.omnispell.charm.Charms.ALL.get(favoured.get(i)).name());
			}
			int second = (int) Math.round(gem.getValue().second() * 100);
			line.append(second >= 50 ? ". Usually takes more than one." : second >= 20 ? ". Sometimes takes two." : ".");
			making.add(line.toString());
		}
		s.put("Charms", making);
		List<String> familiars = new ArrayList<>(List.of(
				"Familiars hatch from eggs found in the Enchanted Forest: hidden in faewood blossom, or carried by the things that hunt there.",
				"READING AN EGG",
				"The name tells you the creature and its leaning: a Strong Phoenix Egg, a Blank Griffin Egg. The shell's colour is its primary stat and the band around it is its secondary. A blank egg is pale.",
				"Red is Power: it hits harder. Green is Vitality: more health. Yellow is Swiftness: it moves and strikes faster. Blue is Spirit: your mana refills faster while it is out.",
				"Hold the egg in one hand and use your wand with the other to read its stats exactly.",
				"SOAKING",
				"Use the egg on a lava cauldron for Power, a powder snow cauldron for Vitality, a water cauldron for Swiftness, or an Arcane Well for Spirit.",
				"Each soak adds 2 to that stat and uses up the cauldron. The shell needs five minutes between soaks, and takes eight in all.",
				"HATCHING",
				"Sneak and use the egg on the ground. You need not finish soaking: soaks never taken go to its highest stat. An egg never soaked at all splits them 60/40 between its primary and secondary.",
				"LIVING WITH ONE",
				"A familiar follows you, fights what you fight and what hurts you, and cannot be hurt by you. Use a wand on it to see its stats.",
				"Sneak and use an empty hand on it to put it in your pocket; use the pocketed familiar on the ground to let it out. It pockets itself if you leave the realm without it.",
				"If it falls it returns to your pocket and must rest five minutes. You can keep many, but only one walks beside you.",
				"KINDS"));
		for (com.omnispell.familiar.Familiars.Species species : com.omnispell.familiar.Familiars.SPECIES.values()) {
			familiars.add(species.name() + ": gifted in " + species.gift().label + ".");
		}
		s.put("Familiars", familiars);
		s.put("Pet Shell", List.of(
				"Four nautilus shells, in a square, make a Pet Shell. It holds one tamed animal.",
				"Use it on an animal you have tamed (a wolf, cat or parrot, or a horse, donkey, llama or camel you have broken in) and the animal goes inside, exactly as it is: name, health, collar, saddle, chests and all. The shell takes its name.",
				"Use the full shell on the ground to let it out again.",
				"A shell is an ordinary item. It goes in chests and bundles, the Soul Bind bundle included, so a pet can come through death with you.",
				"It takes only animals that are yours. Wild animals, other people's pets and familiars (which have a pocket of their own) will not go in."));
		s.put("Wizard's attire", List.of(
				"A wizard trusts the wand, not plate. The Wizard's Hat, Robe and Boots guard nothing at all, but none of them ever wears out, all three stay with you when you die, and each holds one more charm than ordinary armor. Each also adds a fifth to every mana reserve.",
				"THE HAT",
				"Holds 64 things of any kind, beds, books and totems included; use it like a bundle.",
				"THE ROBE",
				"While you hold the wand's ward up, it stops a blow outright instead of half of it, and throws the attacker back much harder. It is still paid for in Barrier mana, so it fails when the mana does.",
				"THE BOOTS",
				"While you hold the ward up, they carry you: you float up out of lava and can walk out of it, you walk on water, and a fall slows and bounces you off the ground instead of hurting. It costs Phase mana, and Barrier mana in lava and in falls.",
				"FINDING THEM",
				"The hat comes from the bosses of stone, iron and gold lairs now and then, always from diamond and netherite lairs and Razza, and once in a while from a witch. The robe and boots come half the time from diamond and netherite lairs and Razza, and now and then from iron and gold.",
				"All three can be dyed in a crafting grid. When you die, each piece has a one-in-four chance to lose one of its charms.",
				"WANDS",
				"A wand holds up to three charms; they work while it is in your hand. A wand with a totem core is never lost when you die, so it is the one to invest in."));
		s.put("Realms and gates", List.of(
				"Each realm opens a part of the craft, and the further you go the rarer the word scrolls you find there.",
				"THE NETHER",
				"Gate: a frame of obsidian, four wide and five tall, lit with flint and steel.",
				"Opens potions: the Alchemy Cauldron needs a blaze rod, and nether wart, blaze powder, magma cream and ghast tears are strong ingredients. Crimson and warped wood and quartz make wands and charms. Scrolls found here are one step rarer.",
				"THE ENCHANTED FOREST",
				"A portal, built like the Nether's:",
				"1. Build a standing frame of mossy stone, four blocks wide and five tall. Moss blocks, mossy cobblestone and mossy stone bricks all work, mixed as you like. The corners can be left out, so ten blocks is enough.",
				"2. Leave the inside, two wide and three tall, empty.",
				"3. Use an ender pearl on any block of the frame. The pearl is spent and the inside fills with green and violet light.",
				"4. Walk into it. A portal back is raised where you arrive. Break the frame and the portal goes out.",
				"It works from the overworld only.",
				"A RUINED GATE",
				"Old woods sometimes hold a ruin: mossy stones with honey pooled in the floor, a chest, and a Withered Forest Gate. Use an emerald, an ender pearl and glow berries on the withered block, in any order, and it wakes as a Forest Gate: a single block you use with an empty hand to cross.",
				"A Forest Gate block can also be made at a crafting table (moss block, emerald, moss block / amethyst shard, ender pearl, amethyst shard / moss block, glow berries, moss block), but the portal is cheaper.",
				"Opens charms and familiars: faewood for the Runic Bookshelf, familiar eggs in the blossom, fae dust from what you slay. Everything hostile there is half again as strong. Scrolls are two steps rarer.",
				"THE AERIAL HELL",
				"Gate: look for a ruined sky portal in the overworld; its chest often holds a Stellar Lighter. Or mine Stellar Debris, smelt it into Stellar Portal Bricks, craft four into a Stellar Portal Frame, build a frame like a nether portal, and light the inside with a Stellar Lighter (fluorite and ruby).",
				"Rarely, in snowy or high country, a ruined Stellar portal stands in drifts of powder snow and ice. Its frame is broken, and some of it is raw Stellar Debris that must be mined, smelted into bricks and crafted back into frame before the portal can be finished. Its chest may hold fluorite or a ruby toward a Stellar Lighter. Aerial Hell's own abandoned portals also float on clouds high in the sky.",
				"A realm of floating islands, dungeons and bosses of its own. Scrolls are two steps rarer.",
				"THE END",
				"Gate: find a stronghold with eyes of ender (blaze powder and an ender pearl) and fill the portal's frame with them.",
				"The Ender Dragon guards a word, and its egg is how Razza is called. End cities hold the rarest scrolls, and dragon's breath is the strongest liquid to brew with.",
				"The first dragon leaves the only egg the game gives. Call a dragon back with four end crystals on the exit portal and slay it again, and it leaves another egg: the only way to have more than one.",
				"RAZZA'S PRISON",
				"Opened by a Dragon Egg wand's summoned waypoint, once you have slain the Ender Dragon. A floor of black stone hangs in the dark there, and Razza waits at its centre whenever he is not already loose. The crying obsidian block past where you arrive leads back out to where you came in.",
				WandParts.AETHER ? "Mythwood grows there, and only there: a fine wood for a wand (every reserve +10%, every spell +5% damage). The trees grow back whenever someone arrives. The strongest wood of all is not here: it is the Aether's Golden Oak (every reserve +20%, every spell +10% damage). Golden oaks stand here and there among the Aether's skyroot trees, about one tree in a hundred, and the Valkyrie Queen keeps saplings in her hall. Cut the logs with Silk Touch or they fall as plain skyroot; two logs make the wand."
						: "Mythwood grows there, and only there: the strongest wood for a wand (every reserve +20%, every spell +10% damage). The trees grow back whenever someone arrives.",
				"Razza leaves a scroll of his own word, Mythicus, for each of you who does not know it. Mythicus is not dark magic, and a spell made with it costs what a middling spell costs, however strong it is."));
		s.put("The world", List.of(
				"Razza did not kill the wizards who came before. He unmade them, word by word, and scattered the words so no one could speak against him again.",
				"That is why words lie in chests and in the pockets of monsters, why the old shrines still hold wells of essence, and why the worst of his servants sit sealed in domes of ice with a door that tells you how afraid to be.",
				"The Enchanted Forest is where the unmade went. The familiars there were theirs. The faewood remembers them, which is why only its shelves can teach a gem to hold a charm.",
				"You are what they left. Gather the words. Say his name back to him."));
		return s;
	}
}
