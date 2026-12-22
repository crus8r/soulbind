package com.omnispell.item;

import com.omnispell.Omnispell;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import com.omnispell.block.ArcaneWellBlock;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

import java.util.function.Function;

public final class OmniItems {
	public static final Item WAND = register("wand", WandItem::new, new Item.Properties().stacksTo(1));
	public static final Item GRIMOIRE = register("grimoire", GrimoireItem::new, new Item.Properties().stacksTo(1));
	public static final Item WORD_SCROLL = register("word_scroll", WordScrollItem::new, new Item.Properties().stacksTo(16));
	public static final Item ARCANE_POTION = register("arcane_potion", ArcanePotionItem::new, new Item.Properties().stacksTo(16));

	public static final Block ARCANE_WELL = registerBlock("arcane_well", ArcaneWellBlock::new,
			BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_PURPLE).strength(3.0f, 9.0f).sound(SoundType.AMETHYST).lightLevel(state -> 9));
	public static final Item ARCANE_WELL_ITEM = register("arcane_well", p -> new BlockItem(ARCANE_WELL, p), new Item.Properties());

	/** Air hardened by wind magic: solid for you and your friends, thick as powder snow for anything hostile. Conjured only; it fades. */
	public static final Block HARDENED_AIR = registerBlock("hardened_air", com.omnispell.block.HardenedAirBlock::new,
			BlockBehaviour.Properties.of().mapColor(MapColor.SNOW).strength(0.3f).sound(SoundType.GLASS).noOcclusion()
					.isValidSpawn((state, level, pos, type) -> false).isRedstoneConductor((state, level, pos) -> false)
					.isSuffocating((state, level, pos) -> false).noLootTable());
	/** Glow lichen grown by a spell, in eight colours. */
	public static final Block MAGE_LICHEN = registerBlock("mage_lichen", com.omnispell.block.MageLichenBlock::new,
			BlockBehaviour.Properties.of().mapColor(MapColor.GLOW_LICHEN).replaceable().noCollission().strength(0.2f).sound(SoundType.GLOW_LICHEN)
					.lightLevel(net.minecraft.world.level.block.GlowLichenBlock.emission(11)).emissiveRendering((state, level, pos) -> true)
					.pushReaction(net.minecraft.world.level.material.PushReaction.DESTROY).noLootTable());
	/** What a transmutation unmakes for a while: lava, water or stone as walk-through tinted glass (see Transmutation). */
	public static final Block UNMADE_LAVA = unmade("unmade_lava", MapColor.COLOR_ORANGE, 9);
	public static final Block UNMADE_WATER = unmade("unmade_water", MapColor.WATER, 0);
	public static final Block UNMADE_STONE = unmade("unmade_stone", MapColor.STONE, 0);

	private static Block unmade(String name, MapColor color, int light) {
		return registerBlock(name, com.omnispell.block.UnmadeBlock::new, BlockBehaviour.Properties.of().mapColor(color).strength(-1.0f, 3600000.0f).sound(SoundType.GLASS)
				.noOcclusion().noCollission().lightLevel(state -> light).isValidSpawn((state, level, pos, type) -> false).isRedstoneConductor((state, level, pos) -> false)
				.isSuffocating((state, level, pos) -> false).noLootTable());
	}

	public static final Block WAYPOINT = registerBlock("waypoint", com.omnispell.waypoint.WaypointBlock::new,
			BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(2.5f, 1200.0f).sound(SoundType.AMETHYST).lightLevel(state -> 11)
					.pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK).noLootTable());
	public static final Item WAYPOINT_ITEM = register("waypoint", p -> new com.omnispell.waypoint.WaypointItem(WAYPOINT, p), new Item.Properties().stacksTo(2));

	public static final Block BOSS_ALTAR = registerBlock("boss_altar", com.omnispell.boss.BossAltarBlock::new,
			BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(-1.0f, 3600000.0f).sound(SoundType.DEEPSLATE)
					.lightLevel(state -> state.getValue(com.omnispell.boss.BossAltarBlock.SPENT) ? 0 : 12)
					.pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK).noLootTable());
	public static final Item BOSS_ALTAR_ITEM = register("boss_altar", p -> new BlockItem(BOSS_ALTAR, p), new Item.Properties());

	public static final Block ALCHEMY_CAULDRON = registerBlock("alchemy_cauldron", com.omnispell.alchemy.AlchemyCauldronBlock::new,
			BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(2.0f).sound(SoundType.METAL).noOcclusion().requiresCorrectToolForDrops());
	public static final Item ALCHEMY_CAULDRON_ITEM = register("alchemy_cauldron", p -> new BlockItem(ALCHEMY_CAULDRON, p), new Item.Properties());
	public static final Item BREW = register("brew", com.omnispell.alchemy.BrewItem::new, new Item.Properties().stacksTo(16));

	// ----- the Enchanted Forest
	public static final Block FAEWOOD_LOG = registerBlock("faewood_log", net.minecraft.world.level.block.RotatedPillarBlock::new,
			BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_PURPLE).strength(2.0f).sound(SoundType.CHERRY_WOOD).lightLevel(state -> 3).ignitedByLava());
	public static final Item FAEWOOD_LOG_ITEM = register("faewood_log", p -> new BlockItem(FAEWOOD_LOG, p), new Item.Properties());
	public static final Block FAEWOOD_LEAVES = registerBlock("faewood_leaves", Block::new,
			BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_MAGENTA).strength(0.2f).sound(SoundType.CHERRY_LEAVES).lightLevel(state -> 8).ignitedByLava());
	public static final Item FAEWOOD_LEAVES_ITEM = register("faewood_leaves", p -> new BlockItem(FAEWOOD_LEAVES, p), new Item.Properties());
	public static final Block FAEWOOD_PLANKS = registerBlock("faewood_planks", Block::new,
			BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_PURPLE).strength(2.0f, 3.0f).sound(SoundType.CHERRY_WOOD).ignitedByLava());
	public static final Item FAEWOOD_PLANKS_ITEM = register("faewood_planks", p -> new BlockItem(FAEWOOD_PLANKS, p), new Item.Properties());
	// ----- the late game: Razza's mythwood, the Warden's heart, the Wandwright's bench, summoned waypoints
	public static final Block MYTHWOOD_LOG = registerBlock("mythwood_log", net.minecraft.world.level.block.RotatedPillarBlock::new,
			BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_PURPLE).strength(2.5f).sound(SoundType.CHERRY_WOOD).lightLevel(state -> 5));
	public static final Item MYTHWOOD_LOG_ITEM = register("mythwood_log", p -> new BlockItem(MYTHWOOD_LOG, p), new Item.Properties());
	public static final Block MYTHWOOD_LEAVES = registerBlock("mythwood_leaves", Block::new,
			BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_PURPLE).strength(0.2f).sound(SoundType.CHERRY_LEAVES).lightLevel(state -> 10).noOcclusion());
	public static final Item MYTHWOOD_LEAVES_ITEM = register("mythwood_leaves", p -> new BlockItem(MYTHWOOD_LEAVES, p), new Item.Properties());
	public static final Block MYTHWOOD_PLANKS = registerBlock("mythwood_planks", Block::new,
			BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_PURPLE).strength(2.5f, 3.0f).sound(SoundType.CHERRY_WOOD));
	public static final Item MYTHWOOD_PLANKS_ITEM = register("mythwood_planks", p -> new BlockItem(MYTHWOOD_PLANKS, p), new Item.Properties());
	public static final Item WARDEN_HEART = register("warden_heart", Item::new, new Item.Properties().stacksTo(1).rarity(net.minecraft.world.item.Rarity.EPIC).fireResistant());
	public static final Block WAND_BENCH = registerBlock("wand_bench", com.omnispell.block.WandBenchBlock::new,
			BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_PURPLE).strength(3.5f, 1200.0f).sound(SoundType.AMETHYST).requiresCorrectToolForDrops());
	public static final Item WAND_BENCH_ITEM = register("wand_bench", p -> new BlockItem(WAND_BENCH, p), new Item.Properties());
	/** A waypoint summoned by a Dragon Egg wand: tied to a colour or a realm, it is used once (a realm's portal stays open twenty seconds). Not an item. */
	public static final Block SUMMONED_WAYPOINT = registerBlock("summoned_waypoint", com.omnispell.waypoint.SummonedWaypointBlock::new,
			BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(-1.0f, 3600000.0f).sound(SoundType.AMETHYST).lightLevel(state -> 11)
					.pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK).noLootTable());
	/** The way out of Razza's realm: use it to go back to where you sleep. Not an item. */
	public static final Block RAZZA_EXIT = registerBlock("razza_exit", com.omnispell.realm.RazzaExitBlock::new,
			BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(-1.0f, 3600000.0f).sound(SoundType.STONE).lightLevel(state -> 12).noLootTable());

	public static final Block RUNIC_BOOKSHELF = registerBlock("runic_bookshelf", Block::new,
			BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_PURPLE).strength(1.5f).sound(SoundType.CHISELED_BOOKSHELF).lightLevel(state -> 6).ignitedByLava());
	public static final Item RUNIC_BOOKSHELF_ITEM = register("runic_bookshelf", p -> new BlockItem(RUNIC_BOOKSHELF, p), new Item.Properties());
	public static final Block FOREST_GATE = registerBlock("forest_gate", com.omnispell.realm.ForestGateBlock::new,
			BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GREEN).strength(3.0f, 1200.0f).sound(SoundType.AMETHYST).lightLevel(state -> 12));
	/** The lit inside of a forest portal frame. Not an item: it is woken with an ender pearl. */
	public static final Block FOREST_PORTAL = registerBlock("forest_portal", com.omnispell.realm.ForestPortalBlock::new,
			BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_PURPLE).noCollission().strength(-1.0f).sound(SoundType.GLASS).lightLevel(state -> 11).noLootTable());
	public static final Item FOREST_GATE_ITEM = register("forest_gate", p -> new BlockItem(FOREST_GATE, p), new Item.Properties());
	public static final Block WITHERED_GATE = registerBlock("withered_gate", com.omnispell.realm.WitheredGateBlock::new,
			BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GRAY).strength(50.0f, 1200.0f).sound(SoundType.STONE).requiresCorrectToolForDrops());
	public static final Item WITHERED_GATE_ITEM = register("withered_gate", p -> new BlockItem(WITHERED_GATE, p), new Item.Properties());
	public static final Item FAE_DUST = register("fae_dust", Item::new, new Item.Properties());
	// What the wizard's things wear as: no armour, no wear, enchantable like leather and gold. The hat and robe draw themselves (WizardHatLayer).
	public static final net.minecraft.core.Holder<net.minecraft.world.item.ArmorMaterial> HAT_ASSET = attireMaterial("wizard_hat", new net.minecraft.world.item.ArmorMaterial.Layer(Omnispell.id("wizard_hat_none")));
	public static final net.minecraft.core.Holder<net.minecraft.world.item.ArmorMaterial> ROBE_ASSET = attireMaterial("wizard_robe", new net.minecraft.world.item.ArmorMaterial.Layer(Omnispell.id("wizard_hat_none")));
	public static final net.minecraft.core.Holder<net.minecraft.world.item.ArmorMaterial> BOOTS_ASSET = attireMaterial("wizard_boots",
			new net.minecraft.world.item.ArmorMaterial.Layer(Omnispell.id("wizard_boots"), "", true), new net.minecraft.world.item.ArmorMaterial.Layer(Omnispell.id("wizard_boots"), "_trim", false));
	public static final Item WIZARD_HAT = register("wizard_hat", WizardHatItem::new, new Item.Properties().stacksTo(1)
			.component(net.minecraft.core.component.DataComponents.CONTAINER, net.minecraft.world.item.component.ItemContainerContents.EMPTY)
			.rarity(net.minecraft.world.item.Rarity.EPIC));
	public static final Item WIZARD_ROBE = register("wizard_robe", p -> new net.minecraft.world.item.ArmorItem(ROBE_ASSET, net.minecraft.world.item.ArmorItem.Type.CHESTPLATE, p), attire());
	public static final Item WIZARD_BOOTS = register("wizard_boots", p -> new net.minecraft.world.item.ArmorItem(BOOTS_ASSET, net.minecraft.world.item.ArmorItem.Type.BOOTS, p),
			attire().component(net.minecraft.core.component.DataComponents.DYED_COLOR, new net.minecraft.world.item.component.DyedItemColor(-10580108, true)));
	/** A bundle bound to a totem: catches what falls from you when you die. Six uses; mended with bundles. */
	public static final Item PET_SHELL = register("pet_shell", PetShellItem::new, new Item.Properties().stacksTo(1));
	public static final Item AMULET = register("amulet", AmuletItem::new, new Item.Properties().stacksTo(1));
	/** Ava's, while her amulet is worn: used in hand, it turns her into an owl and back. */
	public static final Item OWL_TOTEM = register("owl_totem", OwlTotemItem::new, new Item.Properties().stacksTo(1).fireResistant().rarity(net.minecraft.world.item.Rarity.RARE));
	/** What a character's held weapon or tool is drawn as. Never held for real: they are in no menu and no recipe. */
	public static final Item AEGIS_BLADE = register("aegis_blade", Item::new, new Item.Properties().stacksTo(1));
	public static final Item NIGHTBORN_BLADE = register("nightborn_blade", Item::new, new Item.Properties().stacksTo(1));
	public static final Item SPRAY_CAN = register("spray_can", Item::new, new Item.Properties().stacksTo(1));
	public static final Item RELIQUARY = register("reliquary", ReliquaryItem::new, new Item.Properties().durability(com.omnispell.player.Reliquary.USES).fireResistant().rarity(net.minecraft.world.item.Rarity.RARE));
	public static final Item ARCANE_FOCUS = register("arcane_focus", Item::new, new Item.Properties().stacksTo(1));
	public static final Item FAMILIAR_EGG = register("familiar_egg", com.omnispell.familiar.FamiliarEggItem::new, new Item.Properties().stacksTo(1));
	public static final Item FAMILIAR = register("familiar", com.omnispell.familiar.FamiliarItem::new, new Item.Properties().stacksTo(1));

	private OmniItems() {
	}

	/** Robe or boots: no armour, no durability, dyeable, enchantable with the mana enchantments. */
	private static Item.Properties attire() {
		return new Item.Properties().stacksTo(1).rarity(net.minecraft.world.item.Rarity.EPIC);
	}

	private static net.minecraft.core.Holder<net.minecraft.world.item.ArmorMaterial> attireMaterial(String name, net.minecraft.world.item.ArmorMaterial.Layer... layers) {
		java.util.Map<net.minecraft.world.item.ArmorItem.Type, Integer> none = new java.util.EnumMap<>(net.minecraft.world.item.ArmorItem.Type.class);
		for (net.minecraft.world.item.ArmorItem.Type type : net.minecraft.world.item.ArmorItem.Type.values()) none.put(type, 0);
		return Registry.registerForHolder(BuiltInRegistries.ARMOR_MATERIAL, Omnispell.id(name), new net.minecraft.world.item.ArmorMaterial(none, 15,
				net.minecraft.sounds.SoundEvents.ARMOR_EQUIP_LEATHER, () -> net.minecraft.world.item.crafting.Ingredient.EMPTY, java.util.List.of(layers), 0f, 0f));
	}

	static Item register(String name, Function<Item.Properties, Item> factory, Item.Properties properties) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Omnispell.id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, factory.apply(properties));
	}

	static Block registerBlock(String name, Function<BlockBehaviour.Properties, Block> factory, BlockBehaviour.Properties properties) {
		ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, Omnispell.id(name));
		return Registry.register(BuiltInRegistries.BLOCK, key, factory.apply(properties));
	}

	/** A creative tab with everything in Omnispell, including a scroll for every word. */
	private static void registerCreativeTab() {
		ResourceKey<net.minecraft.world.item.CreativeModeTab> key = ResourceKey.create(Registries.CREATIVE_MODE_TAB, Omnispell.id("omnispell"));
		Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, key, net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup.builder()
				.title(net.minecraft.network.chat.Component.literal("Omnispell"))
				.icon(() -> new net.minecraft.world.item.ItemStack(GRIMOIRE))
				.displayItems((parameters, output) -> {
					output.accept(new net.minecraft.world.item.ItemStack(GRIMOIRE));
					for (WandParts.Core core : WandParts.CORES.values()) output.accept(WandItem.create("oak", core.id));
					for (WandParts.Wood wood : WandParts.WOODS.values()) {
						if (!wood.id.equals("oak")) output.accept(WandItem.create(wood.id, "amethyst_shard"));
					}
					output.accept(new net.minecraft.world.item.ItemStack(ARCANE_WELL_ITEM));
					output.accept(new net.minecraft.world.item.ItemStack(ARCANE_POTION));
					output.accept(new net.minecraft.world.item.ItemStack(ARCANE_FOCUS));
					output.accept(new net.minecraft.world.item.ItemStack(RELIQUARY));
					for (WandParts.Core core : WandParts.CORES.values()) output.accept(Amulets.of(core.id));
					output.accept(new net.minecraft.world.item.ItemStack(PET_SHELL));
					output.accept(new net.minecraft.world.item.ItemStack(WIZARD_HAT));
					output.accept(new net.minecraft.world.item.ItemStack(WIZARD_ROBE));
					output.accept(new net.minecraft.world.item.ItemStack(WIZARD_BOOTS));
					output.accept(new net.minecraft.world.item.ItemStack(ALCHEMY_CAULDRON_ITEM));
					output.accept(new net.minecraft.world.item.ItemStack(WAYPOINT_ITEM)); // one to a slot: the creative menu refuses anything else
					output.accept(new net.minecraft.world.item.ItemStack(BOSS_ALTAR_ITEM));
					output.accept(new net.minecraft.world.item.ItemStack(FOREST_GATE_ITEM));
					output.accept(new net.minecraft.world.item.ItemStack(WITHERED_GATE_ITEM));
					output.accept(new net.minecraft.world.item.ItemStack(FAEWOOD_LOG_ITEM));
					output.accept(new net.minecraft.world.item.ItemStack(FAEWOOD_PLANKS_ITEM));
					output.accept(new net.minecraft.world.item.ItemStack(FAEWOOD_LEAVES_ITEM));
					output.accept(new net.minecraft.world.item.ItemStack(MYTHWOOD_LOG_ITEM));
					output.accept(new net.minecraft.world.item.ItemStack(MYTHWOOD_PLANKS_ITEM));
					output.accept(new net.minecraft.world.item.ItemStack(MYTHWOOD_LEAVES_ITEM));
					output.accept(new net.minecraft.world.item.ItemStack(WARDEN_HEART));
					output.accept(new net.minecraft.world.item.ItemStack(WAND_BENCH_ITEM));
					output.accept(new net.minecraft.world.item.ItemStack(RUNIC_BOOKSHELF_ITEM));
					output.accept(new net.minecraft.world.item.ItemStack(FAE_DUST));
					for (String species : com.omnispell.familiar.Familiars.SPECIES.keySet()) {
						output.accept(com.omnispell.familiar.Familiars.egg(species, null, null));
						com.omnispell.familiar.Familiars.Stat gift = com.omnispell.familiar.Familiars.SPECIES.get(species).gift();
						output.accept(com.omnispell.familiar.Familiars.egg(species, gift, com.omnispell.familiar.Familiars.Stat.values()[(gift.ordinal() + 1) % 4]));
					}
					for (int rarity = 1; rarity <= 5; rarity++) output.accept(WordScrollItem.ofRarity(rarity));
					for (com.omnispell.data.WordBank.SpellType type : com.omnispell.data.WordBank.spellTypes()) {
						if (!type.id.equals("attack") && !type.id.equals("defense") && !type.id.equals("exploration")) output.accept(WordScrollItem.ofSpellType(type.id));
					}
					for (com.omnispell.data.Word word : com.omnispell.data.WordBank.words()) {
						if (!word.excluded) output.accept(WordScrollItem.ofWord(word.id));
					}
				}).build());
	}

	public static void register() {
		registerCreativeTab();
		// Bundles are experimental in 1.21.1, so the vanilla tab leaves them out; the port makes them a normal item.
		net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents.modifyEntriesEvent(net.minecraft.world.item.CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries -> {
			if (!entries.getContext().enabledFeatures().contains(net.minecraft.world.flag.FeatureFlags.BUNDLE)) entries.accept(net.minecraft.world.item.Items.BUNDLE);
		});
		// Touching the class registers the items.
	}
}
