package com.omnispell.item;

import com.omnispell.player.ManaPool;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * What each wand wood and core does. A wand is two planks of one wood with a core
 * between them, so every wood/core pair is a different wand.
 * The woods carry the mana bonuses of the ten Omnispell wand woods.
 */
public final class WandParts {
	public static final class Wood {
		public final String id;       // "oak" -> minecraft:oak_planks
		public final String label;
		public final int color;
		public final String blurb;
		public final Map<ManaPool, Integer> mana = new EnumMap<>(ManaPool.class); // percent
		public double damage;         // extra spell damage, percent
		public String element;        // spells of this element get +20% power
		public String item;           // what the wand is made of, two of it around the core; planks of the wood unless set

		Wood(String id, String label, int color, String blurb) {
			this.id = id;
			this.label = label;
			this.color = color;
			this.blurb = blurb;
		}

		Wood of(String itemId) {
			item = itemId;
			return this;
		}

		Wood mana(ManaPool pool, int percent) {
			mana.put(pool, percent);
			return this;
		}

		Wood all(int percent) {
			for (ManaPool pool : ManaPool.values()) mana.put(pool, percent);
			return this;
		}

		Wood damage(double percent) {
			damage = percent;
			return this;
		}

		Wood element(String name) {
			element = name;
			return this;
		}
	}

	public static final class Core {
		public final String id;       // item path, e.g. "amethyst_shard"
		public final String label;
		public final int color;
		public final int words;       // how many words a spell crafted with this wand may hold
		public final String blurb;
		public double damage;         // percent
		public double mending;        // extra healing and shield strength, percent
		public double crit;           // chance for double damage, percent
		public double haste;          // cooldowns shortened by this percent
		public double regen;          // mana refills faster by this percent
		public String element;
		public final Map<com.omnispell.player.ManaPool, Integer> mana = new java.util.EnumMap<>(com.omnispell.player.ManaPool.class);
		public String ability;        // a power of its own, worked in CoreAbilities
		public final java.util.Set<String> abilities = new java.util.LinkedHashSet<>(); // every power it carries (a beacon's socketed cores add theirs)

		Core mana(com.omnispell.player.ManaPool pool, int percent) {
			mana.put(pool, percent);
			return this;
		}

		Core ability(String id) {
			ability = id;
			abilities.add(id);
			return this;
		}

		public boolean has(String power) {
			return abilities.contains(power);
		}

		Core element(String id) {
			element = id;
			return this;
		}

		Core damage(double percent) {
			damage = percent;
			return this;
		}

		Core crit(double percent) {
			crit = percent;
			return this;
		}

		Core mending(double percent) {
			mending = percent;
			return this;
		}

		Core regen(double percent) {
			regen = percent;
			return this;
		}

		Core(String id, String label, int color, int words, String blurb) {
			this.id = id;
			this.label = label;
			this.color = color;
			this.words = words;
			this.blurb = blurb;
		}
	}

	public static final Map<String, Wood> WOODS = new LinkedHashMap<>();
	public static final Map<String, Core> CORES = new LinkedHashMap<>();
	/** Cores that are not the game's own items, and the mod each comes from: Omnispell's own, and other mods' while they are loaded. */
	public static final Map<String, String> CORE_MODS = new java.util.HashMap<>(Map.of("warden_heart", com.omnispell.Omnispell.MOD_ID, "ravager_horn", "takesapillage"));
	/** What players call each of those mods, for the book. */
	public static final Map<String, String> MOD_NAMES = Map.ofEntries(Map.entry("aether", "the Aether"), Map.entry("betterend", "the End"), Map.entry("betternether", "the Nether"),
			Map.entry("deeperdarker", "the Deep Dark"), Map.entry("aerialhell", "Aerial Hell"), Map.entry("advancednetherite", "Advanced Netherite"), Map.entry("adventurez", "AdventureZ"),
			Map.entry("dragonloot", "the dragon"), Map.entry("bosses_of_mass_destruction", "a great foe"), Map.entry("illagerinvasion", "the illagers"), Map.entry("mutantmonsters", "a mutant"),
			Map.entry("the_bumblezone", "the Bumblezone"), Map.entry("takesapillage", "the pillagers"));

	private static boolean loaded(String mod) {
		return net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded(mod);
	}

	/** True when the Aether is in the game: then the greatest wand wood is its golden oak, and mythwood is a lesser wood. */
	public static final boolean AETHER = loaded("aether");

	static {
		wood(new Wood("oak", "Oak", 0xB8945F, "Sturdy and loyal.").mana(ManaPool.BARRIER, 30).mana(ManaPool.FORCE, 10));
		wood(new Wood("birch", "Birch", 0xD7CB8D, "Pure offensive focus.").damage(10));
		wood(new Wood("spruce", "Spruce", 0x7A5A33, "Noble and defensive.").mana(ManaPool.BARRIER, 20).mana(ManaPool.RESTORATION, 15));
		wood(new Wood("jungle", "Jungle", 0xB88764, "Graceful and adaptive.").mana(ManaPool.RESTORATION, 30).mana(ManaPool.BARRIER, 10));
		wood(new Wood("acacia", "Acacia", 0xBA6337, "Balanced and versatile.").all(5));
		wood(new Wood("dark_oak", "Dark Oak", 0x4F3218, "Powerful and unyielding.").mana(ManaPool.SPIRIT, 25).mana(ManaPool.FORCE, 20));
		wood(new Wood("mangrove", "Mangrove", 0x7B3636, "A warrior's wand.").mana(ManaPool.BARRIER, 30).mana(ManaPool.FORCE, 10));
		wood(new Wood("cherry", "Cherry", 0xE7C2BB, "A mystical guardian.").mana(ManaPool.PHASE, 25).mana(ManaPool.SPIRIT, 15));
		wood(new Wood("bamboo", "Bamboo", 0xD3BD5A, "Rare and temperamental.").all(10));
		wood(new Wood("crimson", "Crimson", 0x7E3A56, "Grown in fire. Fire spells burn hotter.").element("fire").damage(5));
		wood(new Wood("warped", "Warped", 0x398382, "Grown in shadow. Shadow spells strike deeper.").element("shadow").mana(ManaPool.PHASE, 15));
		if (AETHER) {
			// With the Aether, the last piece of the greatest wand grows there, and Razza's wood is a good wood among others.
			wood(new Wood("mythwood", "Mythwood", 0x6A3FB0, "Grown where Razza was bound. Every reserve runs a tenth deeper, and every spell strikes a little harder.").all(10).damage(5).of("omnispell:mythwood_planks"));
			wood(new Wood("golden_oak", "Golden Oak", 0xE9C445, "The Aether's golden oak: two of its logs, cut with Silk Touch so the gold stays in them. Every reserve runs a fifth deeper, and every spell strikes harder.").all(20).damage(10).of("aether:golden_oak_log"));
		} else {
			wood(new Wood("mythwood", "Mythwood", 0x6A3FB0, "Grown where Razza was bound. Every reserve runs a fifth deeper, and every spell strikes harder.").all(20).damage(10).of("omnispell:mythwood_planks"));
		}
		wood(new Wood("faewood", "Faewood", 0x9A7EC8, "Grown in the Enchanted Forest. Nature spells grow stronger, and Restoration and Spirit run deeper.").element("nature").mana(ManaPool.RESTORATION, 20).mana(ManaPool.SPIRIT, 10).of("omnispell:faewood_planks"));
		// Not every wand is wood: two of anything rod-like, bound round a core.
		wood(new Wood("bone", "Bone", 0xE3DFCB, "Two bones bound round the core. Death answers it: blood spells cut deeper, and Spirit runs deep.").element("blood").mana(ManaPool.SPIRIT, 25).of("minecraft:bone"));
		wood(new Wood("end_rod", "End Rod", 0xF2EEF6, "Two rods of the End's cold light. Light spells shine brighter, and Phase runs deeper.").element("light").mana(ManaPool.PHASE, 25).of("minecraft:end_rod"));
		wood(new Wood("lightning_rod", "Lightning Rod", 0xC9764F, "Two copper rods that drink the storm. Lightning spells strike harder, and Force runs deeper.").element("storm").mana(ManaPool.FORCE, 20).of("minecraft:lightning_rod"));

		core("flint", "Flint", 0x565656, 3, "A beginner's core. It works.");
		core("amethyst_shard", "Amethyst", 0xB38EF3, 3, "Arcane spells gain power.").element = "arcane";
		core("copper_ingot", "Copper", 0xE77C56, 3, "Mana refills a little faster.").regen = 15;
		core("iron_ingot", "Iron", 0xD8D8D8, 4, "Dependable. Stronger shields and healing.").mending = 10;
		core("gold_ingot", "Gold", 0xFDF55F, 4, "Mana refills much faster.").regen = 35;
		core("quartz", "Quartz", 0xEEE6DE, 4, "Light spells gain power.").element = "light";
		core("emerald", "Emerald", 0x41F384, 4, "Nature answers. Much stronger healing and shields.").mending = 20;
		core("blaze_rod", "Blaze Rod", 0xFFCB33, 5, "Raw power. All spells hit harder.").damage = 12;
		core("breeze_rod", "Breeze Rod", 0xB9C7E8, 5, "Swift. Spells are ready again sooner.").haste = 20;
		core("diamond", "Diamond", 0x6EFCF2, 5, "Lethal precision. A high chance to strike twice as hard.").crit = 20;
		core("echo_shard", "Echo Shard", 0x0A5060, 6, "Spirit. Shadow spells gain power and return sooner.").element = "shadow";
		CORES.get("echo_shard").haste = 10;
		core("enchanting_table", "Obsidian", 0x24163A, 4, "A plain obsidian core. The table it came from leaves enchantments on the wand, by chance: Unbreaking, Soul Bind, or both.");
		core("totem_of_undying", "Totem", 0xF2D35B, 6, "Life clings to it. Never lost when you die. Once every ten minutes, a blow that would kill you leaves you standing, while it is in hand or on your hotbar.").ability("totem").mending = 15;
		core("netherite_ingot", "Netherite", 0x5A575A, 6, "Overwhelming force.").damage = 25;
		core("nether_star", "Nether Star", 0xF6F8C8, 7, "The Wither's heart. Power, speed and mana together.").damage = 20;
		CORES.get("nether_star").haste = 15;
		CORES.get("nether_star").regen = 25;

		// Cores with a power of their own. Each one is worth building a wand around.
		var B = com.omnispell.player.ManaPool.BARRIER; var R = com.omnispell.player.ManaPool.RESTORATION;
		var S = com.omnispell.player.ManaPool.SPIRIT; var P = com.omnispell.player.ManaPool.PHASE; var F = com.omnispell.player.ManaPool.FORCE;
		core("rabbit_foot", "Rabbit's Foot", 0xC8A07A, 4, "Light on your feet. You jump higher while it is in hand, and luck turns some spells into critical strikes.").crit(8).ability("rabbit");
		core("experience_bottle", "Bottle o' Enchanting", 0x9CF05A, 4, "Wisdom made liquid. Experience you gather refills your mana, and creatures your spells kill give half as much experience again.").regen(10).ability("wisdom");
		core("ender_pearl", "Ender Pearl", 0x2CCDB1, 5, "A way out. When a blow leaves you badly hurt, you blink a short way off to safety, once every 45 seconds while it is in hand. Phase runs deeper.").mana(P, 30).ability("pearl");
		core("phantom_membrane", "Phantom Membrane", 0x9DA9C6, 4, "You drift instead of fall while it is in hand. Deeper Phase reserves.").mana(P, 40).ability("phantom");
		core("skeleton_skull", "Skeleton Skull", 0xD9D9C9, 4, "Bones know arrows. Arrows and other projectiles hurt you a quarter less while it is in hand.").crit(6).ability("skeleton");
		core("zombie_head", "Zombie Head", 0x4E7A3A, 4, "Hungry. Every creature your spells kill feeds you and mends you a little.").mana(R, 15).ability("zombie");
		core("turtle_scute", "Turtle Scute", 0x47BF4A, 4, "A hard shell. Deeper Barrier reserves and stronger shields.").mana(B, 30).mending(10);
		core("prismarine_crystals", "Prismarine", 0xA9DCCB, 4, "The sea's cold light. Ice spells gain power, and Restoration runs deeper.").element("ice").mana(R, 15);
		core("magma_cream", "Magma Cream", 0xE8A33B, 4, "Molten. Fire spells gain power, and Force runs deeper.").element("fire").mana(F, 15);
		core("ghast_tear", "Ghast Tear", 0xCFE6E6, 5, "Grief made into healing. Much stronger healing, and Restoration runs deeper.").mending(25).mana(R, 25);
		core("shulker_shell", "Shulker Shell", 0x976997, 5, "Spells that strike lift their target into the air for a moment. Barrier runs deeper.").mana(B, 25).ability("shulker");
		core("creeper_head", "Creeper Head", 0x5DBA4A, 5, "Critical strikes burst outward, hurting everything near the target. Breaks no blocks.").crit(10).ability("creeper");
		core("piglin_head", "Piglin Head", 0xE7B39D, 5, "Gold-hungry. Piglins take you for one of their own while it is in hand, and mana refills faster.").regen(20).ability("piglin");
		core("wither_rose", "Wither Rose", 0x2A2A2A, 5, "Spells that strike leave the target withering, and you cannot wither while it is in hand.").element("shadow").ability("wither_rose");
		core("ender_eye", "Eye of Ender", 0x4E9C6E, 5, "An enderman's instinct. Projectiles often pass right through you while it is in hand. Phase runs much deeper.").mana(P, 60).ability("ender");
		core("ravager_horn", "Ravager Horn", 0x6B5A4A, 5, "The ravager's fury, from a ravager's horn (they drop it now and then). Struck while it is in hand, you roar back: foes around you are thrown off and stunned, once every 8 seconds. Spells hit harder, and Force runs deeper.").damage(8).mana(F, 20).ability("ravager");
		core("heart_of_the_sea", "Heart of the Sea", 0x3FA8D8, 6, "A conduit in your hand: you breathe, see and mine underwater while you hold it. Restoration and Barrier run deeper.").mana(R, 20).mana(B, 20).ability("sea");
		core("heavy_core", "Heavy Core", 0x50535A, 6, "Spells that strike throw their target far back. You barely budge when hit.").damage(10).ability("heavy");
		core("sculk_catalyst", "Sculk Catalyst", 0x0F2B33, 6, "Death feeds it. Every creature your spells kill refills your Spirit and Force.").element("shadow").mana(S, 20).ability("sculk");
		core("wither_skeleton_skull", "Wither Skull", 0x1C1C1C, 6, "The Wither's own. Shadow spells gain power, spells that strike wither hard, and Spirit runs deeper.").element("shadow").mana(S, 25).damage(8).ability("wither");
		core("dragon_breath", "Dragon's Breath", 0xC86AC8, 6, "Void spells gain power, and Spirit and Force run deeper.").element("void").mana(S, 20).mana(F, 20);
		core("enchanted_golden_apple", "Enchanted Apple", 0xF7E25B, 6, "A charmed life. In hand or on your hotbar: fire, lava and projectiles do half their harm, paid for in Barrier mana, and while Barrier lasts they cannot kill you.").mending(15).mana(B, 20).ability("apple");
		// A second sweep: most things worth carrying make a core of some kind.
		core("lapis_lazuli", "Lapis", 0x2E5BD1, 4, "The enchanter's stone. Spells are ready sooner, and mana refills faster.").regen(15).haste = 10;
		core("redstone", "Redstone", 0xD62A1E, 4, "Quick as a signal. Lightning spells gain power, and spells are ready sooner.").element("storm").haste = 10;
		core("glowstone_dust", "Glowstone", 0xF7D26A, 4, "Light spells gain power, and Restoration runs deeper.").element("light").mana(R, 15);
		core("coal", "Coal", 0x2B2B2B, 3, "Fire spells gain power.").element("fire");
		core("blaze_powder", "Blaze Powder", 0xF2A022, 4, "Fire spells gain power, and spells are ready sooner.").element("fire").haste = 8;
		core("fire_charge", "Fire Charge", 0xD9541E, 4, "Fire spells gain power, and every spell hits a little harder.").element("fire").damage(5);
		core("snowball", "Snowball", 0xF2F7FA, 3, "Ice spells gain power.").element("ice");
		core("wind_charge", "Wind Charge", 0xBFD9F2, 4, "Wind spells gain power, and Phase runs deeper.").element("wind").mana(P, 20);
		core("ink_sac", "Ink Sac", 0x1E1E2A, 3, "Shadow spells gain power.").element("shadow");
		core("glow_ink_sac", "Glow Ink", 0x3FD9C2, 4, "Spells that strike leave their target glowing, seen through walls. Light spells gain power.").element("light").ability("glow");
		core("spider_eye", "Spider Eye", 0x8C1F2E, 3, "Nature and poison spells gain power, and luck turns a few spells into critical strikes.").element("nature").crit(4);
		core("fermented_spider_eye", "Fermented Eye", 0x8A3F4F, 4, "Spells that strike leave their target weakened. Spirit runs deeper.").mana(S, 15).ability("fermented");
		core("pufferfish", "Pufferfish", 0xE8C33A, 4, "Spells that strike leave their target poisoned.").element("water").ability("puffer");
		core("slime_ball", "Slimeball", 0x6FC25A, 4, "Spells that strike stick to their target and slow it. Barrier runs deeper.").mana(B, 20).ability("slime");
		core("feather", "Feather", 0xF0EEE6, 3, "Light as down. Falls do a third less harm while it is in hand, and Phase runs deeper.").mana(P, 25).ability("feather");
		core("gunpowder", "Gunpowder", 0x585858, 4, "Volatile. Every spell hits harder.").damage(7);
		core("honeycomb", "Honeycomb", 0xF2B33D, 4, "The hive's care. Stronger healing and shields, and Restoration runs deeper.").mending(12).mana(R, 15);
		core("honey_bottle", "Honey Bottle", 0xF5C04A, 3, "Sweet and slow. Stronger healing, and Restoration runs deeper.").mending(8).mana(R, 10);
		core("glistering_melon_slice", "Glistering Melon", 0xF2D15A, 4, "Much stronger healing and shields.").mending(18);
		core("golden_carrot", "Golden Carrot", 0xF2C23A, 4, "Clear sight. Stronger healing, and mana refills faster.").mending(8).regen(15);
		core("golden_apple", "Golden Apple", 0xF7D84A, 5, "A gilded life. Much stronger healing and shields, and Barrier runs deeper.").mending(15).mana(B, 20);
		core("nether_wart", "Nether Wart", 0x8E1F2A, 4, "Blood spells gain power, and Restoration runs deeper.").element("blood").mana(R, 15);
		core("chorus_fruit", "Chorus Fruit", 0x8E6A9E, 4, "Void spells gain power, and Phase runs deeper.").element("void").mana(P, 20);
		core("popped_chorus_fruit", "Popped Chorus", 0xB08FBF, 4, "Void spells gain power, and spells are ready sooner.").element("void").haste = 8;
		core("prismarine_shard", "Prismarine Shard", 0x5FA89A, 4, "Water spells gain power, and Barrier runs deeper.").element("water").mana(B, 15);
		core("nautilus_shell", "Nautilus Shell", 0xD8C2A8, 5, "The deep's own. You breathe underwater while it is in hand, water spells gain power, and Restoration runs deeper.").element("water").mana(R, 20).ability("nautilus");
		core("pointed_dripstone", "Dripstone", 0x9C7A62, 4, "Sharp. Earth spells gain power, and a better chance to strike twice as hard.").element("stone").crit(8);
		core("armadillo_scute", "Armadillo Scute", 0xA86F5E, 4, "Rolled up. Blows (not arrows or magic) do a tenth less harm while it is in hand, and Barrier runs deeper.").mana(B, 15).ability("armadillo");
		core("goat_horn", "Goat Horn", 0xC9BFA8, 4, "A ram's charge. Every spell hits harder, and Force runs deeper.").damage(5).mana(F, 20);
		core("compass", "Compass", 0x8A8F96, 3, "It finds the way. Phase runs deeper.").mana(P, 20);
		core("clock", "Clock", 0xE5C14A, 4, "Time kept close. Spells are ready sooner.").haste = 14;
		core("recovery_compass", "Recovery Compass", 0x1F6E73, 5, "It points to where you fell. Spirit runs deep, and mana refills faster.").mana(S, 25).regen(10);
		core("trial_key", "Trial Key", 0xC9A85A, 4, "Earned in the trials. Mana refills faster, and luck turns some spells into critical strikes.").regen(10).crit(6);
		core("ominous_trial_key", "Ominous Key", 0x4A7FA0, 5, "Earned in the ominous trials. Every spell hits harder, and a better chance to strike twice as hard.").damage(10).crit(6);
		core("ominous_bottle", "Ominous Bottle", 0x2F5F6F, 5, "A bad omen, bottled. Shadow spells gain power, spells hit harder, and Spirit runs deeper.").element("shadow").damage(5).mana(S, 20);
		core("netherite_scrap", "Netherite Scrap", 0x5E4A44, 5, "A piece of overwhelming force. Every spell hits much harder.").damage(15);
		core("lodestone", "Lodestone", 0x8E8E96, 6, "It draws all things. Loose items and experience within eight blocks come to you while it is in hand, and Phase runs deeper.").mana(P, 25).ability("lodestone");
		core("spyglass", "Spyglass", 0xC98A4E, 4, "A scout's eye: the Wayfinder's gift. Hold the wand with a map in your other hand, or carry an explorer or treasure map on your hotbar, and a trail of light only you can see leads to the place it marks. Sneak to read how far. Phase runs deeper.").mana(P, 20).ability("wayfinder");
		core("end_crystal", "End Crystal", 0xD9A8E8, 6, "It mended the dragon. Mana refills much faster, and Restoration runs deeper.").regen(40).mana(R, 20);
		core("conduit", "Conduit", 0x9C8A6A, 7, "The sea's own heart. You breathe, see and mine underwater while you hold it, water spells gain power, and Restoration and Barrier run deep.").element("water").mana(R, 30).mana(B, 30).ability("sea");
		core("dragon_head", "Dragon Head", 0x2B1F33, 7, "The dragon's strength. All spells hit much harder, and Force runs deep.").damage(22).mana(F, 30);
		core("beacon", "Beacon", 0x8FF5EA, 7, "A beacon's light in your hand: Haste and Speed while you hold it, every reserve runs deeper, and light spells gain power. It holds two more cores, set at a Wandwright's Bench, and carries all their powers.").element("light").mana(B, 15).mana(R, 15).mana(S, 15).mana(P, 15).mana(F, 15).ability("beacon");
		core("dragon_egg", "Dragon Egg", 0x2A1238, 7, "The dragon's egg. Never lost when you die. Every reserve runs a tenth deeper. Every attack leaves a small cloud of dragon's breath that burns the creatures in it (never a player). Sneak + right-click a block summons a waypoint: tie it to a colour, or open a portal to another realm. Right-click to blink where you look; sneak and double-click to bite through the plain blocks there. Both can be switched off in the spellbook.").mana(B, 10).mana(R, 10).mana(S, 10).mana(P, 10).mana(F, 10).ability("egg");
		core("warden_heart", "Warden's Heart", 0x0F4050, 7, "The Warden's heart. Its ward does not break: held up, it stops every blow outright for almost nothing (a boss's power, a blast or a sonic boom still gets a quarter through), and in the air you drift down while you hold it up or sneak. Its bolt is a sonic blast twice as strong, for a third of the Force. Every hit throws its target back hard, and three times in ten leaves it blind for a moment. A high chance to strike twice as hard.").crit(20).ability("warden");
		// A few more with a power of their own, each for one job.
		core("blue_ice", "Blue Ice", 0x74A8FD, 4, "Winter underfoot. Water freezes where you walk while it is in hand, and ice spells gain power.").element("ice").ability("frost");
		core("carved_pumpkin", "Carved Pumpkin", 0xD8822A, 4, "A borrowed face. Endermen do not mind your gaze while it is in hand, and Spirit runs deeper.").mana(S, 15).ability("pumpkin");
		core("milk_bucket", "Milk", 0xF5F5F0, 4, "A cure, slowly. Poison, wither, slowness and the like wear off twice as fast while it is in hand, and healing is stronger.").mending(8).ability("milk");

		// Other mods' ores, metals and trophies, each only while its mod is in the game.
		mod("aether", "ambrosium_shard", "Ambrosium", 0xF5E75A, 4, "The Aether's glowing ore. You see in the dark while it is in hand, and mana refills faster.").regen(15).ability("ambrosium");
		mod("aether", "zanite_gemstone", "Zanite", 0x8A5CD6, 5, "It quickens with use. Spells are ready sooner, and a better chance to strike twice as hard.").crit(8).haste = 12;
		mod("aether", "enchanted_gravitite", "Gravitite", 0xD45FB3, 6, "Weightless. Falls never hurt you while it is in hand, and Phase runs deeper.").mana(P, 30).ability("gravitite");
		mod("aether", "golden_amber", "Golden Amber", 0xF2B52A, 5, "The golden oak's sap. Stronger healing and shields, and mana refills faster.").mending(15).regen(15);
		mod("aether", "life_shard", "Life Shard", 0xE8455A, 6, "A sliver of life itself. Two more hearts while it is in hand, and stronger healing.").mending(10).ability("life");
		mod("betterend", "thallasium_ingot", "Thallasium", 0x5FB8B0, 4, "The End's first metal. Mana refills a little faster, and Phase runs deeper.").regen(10).mana(P, 15);
		mod("betterend", "terminite_ingot", "Terminite", 0x4FD9B0, 5, "Tempered in the End. Spells hit harder and are ready sooner.").damage(8).haste = 8;
		mod("betterend", "aeternium_ingot", "Aeternium", 0x3F7F70, 6, "The End's lasting metal. Spells hit much harder, and healing and shields are stronger.").damage(18).mending(12);
		mod("betterend", "ender_shard", "Ender Shard", 0x3FA090, 4, "Void spells gain power.").element("void");
		mod("betterend", "amber_gem", "Amber", 0xE89A2A, 4, "Stronger healing and shields, and Restoration runs deeper.").mending(12).mana(R, 15);
		mod("betterend", "crystal_shards", "Aurora Crystal", 0xC98AE8, 5, "Light spells gain power, and mana refills faster.").element("light").regen(15);
		mod("betterend", "eternal_crystal", "Eternal Crystal", 0x9AE8F2, 6, "It never dims. Mana refills much faster, and spells are ready sooner.").regen(30).haste = 10;
		mod("betternether", "cincinnasite_ingot", "Cincinnasite", 0xE8B23A, 4, "The Nether's gold. Fire spells gain power, and mana refills faster.").element("fire").regen(15);
		mod("betternether", "nether_ruby", "Nether Ruby", 0xC2203A, 5, "Fire spells gain power, and a better chance to strike twice as hard.").element("fire").crit(12);
		mod("deeperdarker", "resonarium", "Resonarium", 0x1F8FA0, 5, "The Otherside's metal. Shadow spells gain power, and Spirit runs deeper.").element("shadow").mana(S, 20);
		mod("deeperdarker", "soul_crystal", "Soul Crystal", 0x5FD4E8, 6, "Spirit runs much deeper, and mana refills faster.").mana(S, 30).regen(15);
		mod("deeperdarker", "warden_carapace", "Warden Carapace", 0x123A46, 6, "A Warden's shell. Barrier runs much deeper, and shields and healing are stronger.").mana(B, 30).mending(15);
		mod("deeperdarker", "reinforced_echo_shard", "Reinforced Echo", 0x0E6478, 6, "Shadow spells gain power, hit harder and return sooner.").element("shadow").damage(8).haste = 15;
		mod("deeperdarker", "heart_of_the_deep", "Heart of the Deep", 0x19C2C9, 6, "It beats in the dark. Darkness cannot blind you while it is in hand, shadow spells gain power and hit harder, and Spirit runs deeper.").element("shadow").damage(10).mana(S, 25).ability("deep");
		mod("advancednetherite", "netherite_iron_ingot", "Netherite-Iron", 0x6A6A6E, 6, "Overwhelming force, steadied. Stronger shields and healing.").damage(25).mending(8);
		mod("advancednetherite", "netherite_gold_ingot", "Netherite-Gold", 0x8A7A3A, 6, "Overwhelming force, and mana refills faster.").damage(25).regen(20);
		mod("advancednetherite", "netherite_emerald_ingot", "Netherite-Emerald", 0x3A7A52, 6, "Overwhelming force, and much stronger shields and healing.").damage(25).mending(18);
		mod("advancednetherite", "netherite_diamond_ingot", "Netherite-Diamond", 0x4A8A92, 6, "Overwhelming force with a diamond's edge: a better chance to strike twice as hard.").damage(28).crit(12);
		mod("adventurez", "gilded_netherite_fragment", "Gilded Netherite", 0xB89A4A, 5, "Spells hit harder, and mana refills faster.").damage(12).regen(15);
		mod("dragonloot", "dragon_scale", "Dragon Scale", 0x3A2A4A, 6, "The dragon's hide. Barrier runs deeper, and spells hit harder.").mana(B, 25).damage(10);
		mod("aerialhell", "fluorite", "Fluorite", 0xB8E8D0, 3, "Light spells gain power.").element("light");
		mod("aerialhell", "ruby", "Ruby", 0xD8304A, 4, "Spells hit a little harder, and a better chance to strike twice as hard.").damage(4).crit(8);
		mod("aerialhell", "azurite_crystal", "Azurite", 0x3A6AE8, 4, "Mana refills faster, and Phase runs deeper.").regen(15).mana(P, 10);
		mod("aerialhell", "magmatic_gel", "Magmatic Gel", 0xE8742A, 4, "Fire spells gain power, and Barrier runs deeper.").element("fire").mana(B, 15);
		mod("aerialhell", "obsidian_shard", "Obsidian Shard", 0x2A1F3A, 4, "Barrier runs deeper.").mana(B, 20);
		mod("aerialhell", "shadow_crystal", "Shadow Crystal", 0x4A2A6A, 5, "Shadow spells gain power, and a better chance to strike twice as hard.").element("shadow").crit(8);
		mod("aerialhell", "volucite_vibrant", "Volucite", 0x7AD8E8, 6, "Sky-stone. You drift instead of fall while it is in hand, and Phase runs deeper.").mana(P, 30).ability("phantom");
		mod("aerialhell", "lunatic_crystal", "Lunar Crystal", 0xE8E0B0, 6, "Light spells gain power and hit harder, and mana refills faster.").element("light").damage(10).regen(15);
		mod("aerialhell", "arsonist_ingot", "Arsonist", 0xE8642A, 6, "Fire spells gain power, and every spell hits harder.").element("fire").damage(15);
		mod("bosses_of_mass_destruction", "ancient_anima", "Ancient Anima", 0x7AB8E8, 6, "A lich's long memory. Spirit runs much deeper, and mana refills faster.").mana(S, 30).regen(20);
		mod("bosses_of_mass_destruction", "blazing_eye", "Blazing Eye", 0xE8822A, 6, "Fire spells gain power and hit harder, and Force runs deeper.").element("fire").damage(15).mana(F, 20);
		mod("bosses_of_mass_destruction", "obsidian_heart", "Obsidian Heart", 0x3A1F5A, 6, "Barrier runs very deep, and shields and healing are stronger.").mana(B, 40).mending(12);
		mod("bosses_of_mass_destruction", "void_thorn", "Void Thorn", 0x5A2A8A, 6, "Void spells gain power and hit harder, with a better chance to strike twice as hard.").element("void").damage(12).crit(8);
		mod("illagerinvasion", "hallowed_gem", "Hallowed Gem", 0xF2E8A0, 5, "Light spells gain power, and healing and shields are stronger.").element("light").mending(15);
		mod("illagerinvasion", "platinum_chunk", "Platinum", 0xC8D0D8, 4, "Mana refills faster, and luck turns a few spells into critical strikes.").regen(12).crit(6);
		mod("mutantmonsters", "creeper_shard", "Creeper Shard", 0x4AC24A, 5, "Critical strikes burst outward, hurting everything near the target. Spells hit harder.").damage(8).crit(8).ability("creeper");
		mod("the_bumblezone", "honey_crystal_shards", "Honey Crystal", 0xF2C24A, 4, "Stronger healing and shields, and Barrier runs deeper.").mending(12).mana(B, 15);
		mod("the_bumblezone", "essence_of_the_bees", "Essence of the Bees", 0xF7D85A, 6, "The hive's whole care. Much stronger healing and shields, and mana refills much faster.").mending(20).regen(25);
	}

	private WandParts() {
	}

	private static void wood(Wood wood) {
		WOODS.put(wood.id, wood);
	}

	private static Core core(String id, String label, int color, int words, String blurb) {
		Core core = new Core(id, label, color, words, blurb);
		CORES.put(id, core);
		return core;
	}

	/** A core made from another mod's item: listed only while that mod is loaded (the numbers still chain either way). */
	private static Core mod(String mod, String id, String label, int color, int words, String blurb) {
		if (!loaded(mod)) return new Core(id, label, color, words, blurb);
		CORE_MODS.put(id, mod);
		return core(id, label, color, words, blurb);
	}

	public static Wood wood(String id) {
		return WOODS.getOrDefault(id, WOODS.get("oak"));
	}

	public static Core core(String id) {
		return CORES.getOrDefault(id, CORES.get("flint"));
	}

	/** The core an item makes, or null: its own path for the game's items, and Omnispell's own cores by name. */
	public static String coreIdOf(net.minecraft.world.item.ItemStack stack) {
		if (stack == null || stack.isEmpty()) return null;
		var key = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());
		if (!CORES.containsKey(key.getPath())) return null;
		return key.getNamespace().equals(CORE_MODS.getOrDefault(key.getPath(), "minecraft")) ? key.getPath() : null;
	}

	/** The item a core is made from. */
	public static net.minecraft.world.item.ItemStack coreItem(String coreId) {
		String ns = CORE_MODS.getOrDefault(coreId, "minecraft");
		return new net.minecraft.world.item.ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(ns, coreId)));
	}

	/** A core with others set into it (a beacon's sockets): its own, plus every number and power of theirs. */
	public static Core combine(Core base, java.util.List<String> extra) {
		if (extra == null || extra.isEmpty()) return base;
		Core c = new Core(base.id, base.label, base.color, base.words, base.blurb);
		c.damage = base.damage;
		c.mending = base.mending;
		c.crit = base.crit;
		c.haste = base.haste;
		c.regen = base.regen;
		c.element = base.element;
		c.ability = base.ability;
		c.mana.putAll(base.mana);
		c.abilities.addAll(base.abilities);
		for (String id : extra) {
			Core o = CORES.get(id);
			if (o == null || o.id.equals("beacon")) continue;
			c.damage += o.damage;
			c.mending += o.mending;
			c.crit += o.crit;
			c.haste += o.haste;
			c.regen += o.regen;
			if (c.element == null) c.element = o.element;
			for (var e : o.mana.entrySet()) c.mana.merge(e.getKey(), e.getValue(), Integer::sum);
			c.abilities.addAll(o.abilities);
		}
		return c;
	}

	/** The plank item for a wood: nether woods and bamboo follow the same naming. */
	public static String plankItem(String woodId) {
		return "minecraft:" + woodId + "_planks";
	}
}
