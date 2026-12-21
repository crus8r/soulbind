package com.omnispell.player;

import java.util.Map;
import com.omnispell.Omnispell;
import com.omnispell.item.WandItem;
import com.omnispell.item.WandParts;
import com.soulbind.SoulBind;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

/**
 * Mana reserves: how large they are, how they refill and how spells spend them.
 * Size comes from what you carry, not from a level: the wand's wood, what your
 * armor is made of, and the Reservoir and Wellspring enchantments.
 */
public final class Mana {
	public static final String RESERVOIR = "omnispell:reservoir";
	public static final String WELLSPRING = "omnispell:wellspring";
	public static final String ALACRITY = "omnispell:alacrity";

	private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

	private Mana() {
	}

	/**
	 * Percent each worn piece adds to every reserve. Soft, short-lived armor holds
	 * more magic; the toughest armor holds none.
	 */
	/** What one worn piece of a material gives: a share of every mana reserve, and up to two other things, all in percent. */
	public record Gear(String label, int mana, Map<String, Double> gives) {
	}

	/**
	 * Every armour material that does something for a caster, by the start of its pieces' names ("nether_ruby" for
	 * nether_ruby_helmet). The longest name that fits wins, so netherite_iron is its own thing and not plain netherite.
	 * The rule of thumb: soft armour holds mana, hard armour sharpens spells, and the better the armour the less mana it holds.
	 */
	public static final Map<String, Gear> GEAR = new java.util.LinkedHashMap<>();

	private static void gear(String prefix, String label, int mana, Object... gives) {
		Map<String, Double> map = new java.util.LinkedHashMap<>();
		for (int i = 0; i + 1 < gives.length; i += 2) map.put((String) gives[i], ((Number) gives[i + 1]).doubleValue());
		GEAR.put(prefix, new Gear(label, mana, map));
	}

	static {
		// The game's own. A turtle shell counts with chainmail for mana, without its quickness.
		gear("golden", "Gold", 15, "regen", 8);
		gear("leather", "Leather", 12);
		gear("chainmail", "Chainmail", 8, "cooldown", 3);
		gear("turtle", "Turtle shell", 8);
		gear("copper", "Copper", 6, "regen", 10);
		gear("iron", "Iron", 3, "mending", 5);
		gear("diamond", "Diamond", 0, "crit", 4);
		gear("netherite", "Netherite", 0, "damage", 5);
		// Other mods' armour, placed by how strong it is. Each entry only ever matters while its mod's armour is worn.
		gear("fur", "Fur", 12);
		gear("azurite", "Azurite", 10, "regen", 6);
		gear("magmatic_gel", "Magmatic gel", 10, "mending", 4);
		gear("thallasium", "Thallasium", 8, "regen", 5);
		gear("fur_padded_chainmail", "Fur-padded chainmail", 8, "cooldown", 3);
		gear("zanite", "Zanite", 3, "cooldown", 2);
		gear("ruby", "Ruby", 3, "crit", 2);
		gear("sentry", "Sentry", 3, "mending", 5);
		gear("mutant_skeleton", "Mutant skeleton", 3, "crit", 3);
		gear("neptune", "Neptune", 5, "mending", 4);
		gear("cincinnasite", "Cincinnasite", 6, "regen", 6);
		gear("resonarium", "Resonarium", 4, "cooldown", 3);
		gear("terminite", "Terminite", 0, "damage", 3);
		gear("shadow", "Shadow", 0, "crit", 3);
		gear("crystalite", "Crystalite", 8, "regen", 6);
		gear("nether_ruby", "Nether ruby", 0, "crit", 4);
		gear("lunatic", "Lunar", 0, "regen", 8);
		gear("gravitite", "Gravitite", 0, "cooldown", 4);
		gear("phoenix", "Phoenix", 0, "damage", 4);
		gear("valkyrie", "Valkyrie", 0, "mending", 6);
		gear("obsidian", "Obsidian", 0, "mending", 5);
		gear("flaming_ruby", "Flaming ruby", 0, "damage", 5, "crit", 2);
		gear("volucite", "Volucite", 0, "cooldown", 4);
		gear("gilded_netherite", "Gilded netherite", 0, "damage", 5, "regen", 6);
		gear("netherite_iron", "Netherite-iron", 0, "damage", 6, "mending", 3);
		gear("netherite_gold", "Netherite-gold", 0, "damage", 6, "regen", 6);
		gear("netherite_emerald", "Netherite-emerald", 0, "damage", 6, "mending", 5);
		gear("netherite_diamond", "Netherite-diamond", 0, "damage", 6, "crit", 3);
		gear("arsonist", "Arsonist", 0, "damage", 6);
		gear("aeternium", "Aeternium", 0, "damage", 6, "mending", 4);
		gear("warden", "Warden", 0, "damage", 6, "crit", 3);
		gear("dragon", "Dragon", 0, "damage", 8, "crit", 4);
		gear("upgraded_dragon", "Dragon", 0, "damage", 8, "crit", 4);
	}

	private static final Gear NO_GEAR = new Gear("", 0, Map.of());
	private static final Map<net.minecraft.world.item.Item, Gear> GEAR_OF = new java.util.IdentityHashMap<>();

	/** What a worn piece's material gives, or nothing: armour only, so a dragon's head on your own is not dragon armour. */
	public static Gear gear(ItemStack stack) {
		if (stack.isEmpty() || !(stack.getItem() instanceof net.minecraft.world.item.ArmorItem)) return NO_GEAR;
		return GEAR_OF.computeIfAbsent(stack.getItem(), item -> {
			String path = BuiltInRegistries.ITEM.getKey(item).getPath();
			Gear best = NO_GEAR;
			int length = -1;
			for (Map.Entry<String, Gear> e : GEAR.entrySet()) {
				if (e.getKey().length() > length && path.startsWith(e.getKey() + "_")) {
					best = e.getValue();
					length = e.getKey().length();
				}
			}
			return best;
		});
	}

	private static int armorPercent(ItemStack stack) {
		if (stack.isEmpty()) return 0;
		String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
		if (path.equals("wizard_hat") || path.equals("wizard_robe") || path.equals("wizard_boots")) return 20; // it guards nothing, but it holds a great deal of magic
		return gear(stack).mana();
	}

	/** What a worn piece's material does besides holding mana, in percent: regen, mending, crit, damage, cooldown; plus its trim's. */
	private static double materialBonus(ItemStack stack, String kind) {
		if (stack.isEmpty()) return 0;
		return gear(stack).gives().getOrDefault(kind, 0.0) + trimBonus(stack, kind);
	}

	/**
	 * What each trim material gives, were it armour (a trim gives half): gold restores, copper conducts, iron steadies,
	 * diamond is precision, netherite is force. Worn armour itself is in GEAR above.
	 */
	private static final java.util.Map<String, Double> MATERIAL = java.util.Map.ofEntries(
			java.util.Map.entry("gold:regen", 8.0), java.util.Map.entry("copper:regen", 10.0), java.util.Map.entry("iron:mending", 5.0),
			java.util.Map.entry("diamond:crit", 4.0), java.util.Map.entry("netherite:damage", 5.0),
			java.util.Map.entry("gold:mana", 15.0), java.util.Map.entry("copper:mana", 6.0), java.util.Map.entry("iron:mana", 3.0),
			// as trims only: what they would be, were they armour
			java.util.Map.entry("emerald:mending", 6.0), java.util.Map.entry("lapis:cooldown", 4.0), java.util.Map.entry("redstone:regen", 8.0),
			java.util.Map.entry("amethyst:mana", 10.0), java.util.Map.entry("quartz:damage", 4.0), java.util.Map.entry("resin:mana", 6.0));

	/** A trim gives half of what its material gives as armour, so gold armour trimmed with diamond gives gold's whole and half of diamond's. */
	private static double trimBonus(ItemStack stack, String kind) {
		var trim = stack.get(net.minecraft.core.component.DataComponents.TRIM);
		if (trim == null) return 0;
		String material = trim.material().unwrapKey().map(k -> k.location().getPath()).orElse("");
		return MATERIAL.getOrDefault(material + ":" + kind, 0.0) / 2.0;
	}

	/** The trim's share of a piece's mana, in percent (its armour's own share is armorPercent). */
	private static double trimMana(ItemStack stack) {
		return trimBonus(stack, "mana");
	}

	private static double worn(ServerPlayer player, String kind) {
		double total = 0;
		for (EquipmentSlot slot : ARMOR) total += materialBonus(player.getItemBySlot(slot), kind);
		return total;
	}

	/** Extra healing and shield strength from worn iron, in percent. */
	public static double armorMending(ServerPlayer player) {
		return worn(player, "mending");
	}

	/** Extra chance for a spell to strike twice as hard from worn diamond, in percent. */
	public static double armorCrit(ServerPlayer player) {
		return worn(player, "crit");
	}

	/** Extra spell damage from worn netherite, in percent. */
	public static double armorDamage(ServerPlayer player) {
		return worn(player, "damage");
	}

	/** An enchantment's level on the wand in hand: the mana enchantments work on wands as they do on armor. */
	private static int onWand(ServerPlayer player, String id) {
		ItemStack wand = WandItem.heldWand(player);
		return wand.isEmpty() ? 0 : SoulBind.enchantmentLevel(wand, id);
	}

	public static double max(ServerPlayer player, ManaPool pool) {
		double percent = 0;
		ItemStack wand = WandItem.heldWand(player);
		if (!wand.isEmpty()) {
			Integer bonus = WandParts.wood(WandItem.wood(wand)).mana.get(pool);
			if (bonus != null) percent += bonus;
			Integer coreBonus = WandItem.effectiveCore(wand).mana.get(pool);
			if (coreBonus != null) percent += coreBonus;
		}
		percent += com.omnispell.item.Amulets.mana(player, pool); // an amulet's core, at half
		for (EquipmentSlot slot : ARMOR) {
			ItemStack piece = player.getItemBySlot(slot);
			percent += armorPercent(piece) + trimMana(piece);
			percent += 10 * SoulBind.enchantmentLevel(piece, RESERVOIR);
		}
		percent += 10 * onWand(player, RESERVOIR);
		percent += com.omnispell.charm.Charms.manaPercent(player);
		double max = pool.baseMax * (1.0 + percent / 100.0);
		max *= com.omnispell.spell.RitualCast.poolFactor(player, pool); // halved while a ritual drawing on it stands
		return Math.round(max * 10.0) / 10.0;
	}

	/** How fast reserves refill, as a multiplier. */
	public static double regenMultiplier(ServerPlayer player) {
		double percent = 0;
		ItemStack wand = WandItem.heldWand(player);
		if (!wand.isEmpty()) percent += WandItem.effectiveCore(wand).regen;
		percent += com.omnispell.item.Amulets.regen(player);
		for (EquipmentSlot slot : ARMOR) {
			percent += 15 * SoulBind.enchantmentLevel(player.getItemBySlot(slot), WELLSPRING);
		}
		percent += 15 * onWand(player, WELLSPRING) + worn(player, "regen");
		percent += com.omnispell.charm.Charms.regenPercent(player) + com.omnispell.familiar.Familiars.spiritPercent(player);
		return 1.0 + percent / 100.0;
	}

	/** Percent taken off spell cooldowns by worn armor: Alacrity gives 4% per level per piece, and chainmail 3% per piece. */
	public static double alacrityPercent(ServerPlayer player) {
		double percent = com.omnispell.charm.Charms.cooldownPercent(player);
		for (EquipmentSlot slot : ARMOR) {
			ItemStack piece = player.getItemBySlot(slot);
			percent += 4 * SoulBind.enchantmentLevel(piece, ALACRITY);
			percent += materialBonus(piece, "cooldown"); // chainmail and its like, and a lapis trim
		}
		percent += 4 * onWand(player, ALACRITY);
		return percent;
	}

	private static final net.minecraft.resources.ResourceLocation SPRINT = Omnispell.id("wand_sprint");

	/**
	 * Called every half second. Holding the wand's ward up costs Barrier mana, and
	 * sprinting with a wand in hand spends Phase mana to run a third faster.
	 */
	public static void wandUpkeep(ServerPlayer player) {
		if (WandItem.warding(player)) {
			double upkeep = com.omnispell.item.CoreAbilities.holding(player, "warden") ? 0.2 : 2.0; // the Warden's heart costs next to nothing to hold up
			if (spend(player, ManaPool.BARRIER, upkeep) < upkeep) player.stopUsingItem();
			else if (player.tickCount % 40 < 10) ((net.minecraft.server.level.ServerLevel) player.level()).sendParticles(net.minecraft.core.particles.ParticleTypes.ENCHANT, player.getX(), player.getY() + 1, player.getZ(), 3, 0.4, 0.5, 0.4, 0.0);
		}
		var speed = player.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
		if (speed == null) return;
		boolean fleet = player.isSprinting() && !PlayerStore.get(player).noWandSprint && !WandItem.heldWand(player).isEmpty() && !player.getAbilities().flying
				&& spend(player, ManaPool.PHASE, 0.125) >= 0.125;
		if (fleet) {
			if (!speed.hasModifier(SPRINT)) speed.addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(SPRINT, 0.3, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
			((net.minecraft.server.level.ServerLevel) player.level()).sendParticles(net.minecraft.core.particles.ParticleTypes.END_ROD, player.getX(), player.getY() + 0.1, player.getZ(), 1, 0.1, 0.0, 0.1, 0.0);
		} else if (speed.hasModifier(SPRINT)) {
			speed.removeModifier(SPRINT);
		}
	}

	/** Called once a second. */
	public static void regenerate(ServerPlayer player) {
		PlayerData data = PlayerStore.get(player);
		double multiplier = regenMultiplier(player);
		for (ManaPool pool : ManaPool.values()) {
			double max = max(player, pool);
			double current = data.mana[pool.ordinal()];
			if (current < max) {
				current = Math.min(max, current + max / Omnispell.CONFIG.manaRefillSeconds * multiplier);
			} else if (current > max) {
				current = max; // took the armor off
			}
			data.mana[pool.ordinal()] = current;
		}
	}

	public static double available(ServerPlayer player, ManaPool pool) {
		return PlayerStore.get(player).mana[pool.ordinal()];
	}

	/**
	 * Spends up to {@code amount} from a reserve and returns how much was actually
	 * there. An effect that asks for 30 with 12 left gets 12, like the website clamps.
	 */
	public static double spend(ServerPlayer player, ManaPool pool, double amount) {
		PlayerData data = PlayerStore.get(player);
		double discount = DISCOUNT.get();
		if (!Double.isFinite(amount) || amount <= 0) return 0; // a broken amount spends nothing, and cannot spoil the reserve
		double used = Math.max(0, Math.min(amount * discount, data.mana[pool.ordinal()]));
		data.mana[pool.ordinal()] -= used;
		return Math.min(amount, used / discount);
	}

	/** While an Infinity spell is being cast, everything it spends costs a tenth, but works as if paid in full. */
	public static final ThreadLocal<Double> DISCOUNT = ThreadLocal.withInitial(() -> 1.0);
	public static final double INFINITY_DISCOUNT = 0.1;
}
