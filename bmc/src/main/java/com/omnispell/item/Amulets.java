package com.omnispell.item;

import com.omnispell.player.ManaPool;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * An amulet holds one wand core: two string over the core, in a column. Worn at the neck (the necklace slot, where
 * Accessories is installed; the off hand otherwise) it gives half of the core's numbers and its power in full, wand in
 * hand or not. It never adds words to a spell and holds no sockets, and a core already in the wand in hand counts once.
 * Its name is its own affair: renamed to a character, it dresses its wearer as them as well (Costumes).
 */
public final class Amulets {
	private Amulets() {
	}

	public static final String CORE = "omni_core";
	private static final boolean ACCESSORIES = FabricLoader.getInstance().isModLoaded("accessories");
	private static final Map<Player, Object[]> CACHE = Collections.synchronizedMap(new WeakHashMap<>());

	public static boolean isAmulet(ItemStack stack) {
		return stack != null && !stack.isEmpty() && stack.is(OmniItems.AMULET);
	}

	/** The core set in an amulet, or null: no amulet, a plain one, or a core this game does not know. */
	public static String coreId(ItemStack stack) {
		if (!isAmulet(stack)) return null;
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		if (data == null || !data.contains(CORE)) return null;
		String id = data.copyTag().getString(CORE);
		return WandParts.CORES.containsKey(id) ? id : null;
	}

	/** An amulet set with a core. */
	public static ItemStack of(String coreId) {
		ItemStack stack = new ItemStack(OmniItems.AMULET);
		WandParts.Core core = WandParts.CORES.get(coreId);
		if (core == null) return stack;
		CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putString(CORE, coreId));
		stack.set(DataComponents.ITEM_NAME, Component.literal(core.label + " Amulet"));
		com.omnispell.compat.Tints.set(stack, core.color);
		return stack;
	}

	/** The amulet a player wears for its core: at the neck, else in the off hand. Empty if none. Looked up at most once a tick per player. */
	public static ItemStack worn(Player player) {
		if (player == null) return ItemStack.EMPTY;
		Object[] cached = CACHE.get(player);
		int tick = player.tickCount;
		if (cached != null && (int) cached[0] == tick) return (ItemStack) cached[1];
		ItemStack found = look(player);
		CACHE.put(player, new Object[]{tick, found});
		return found;
	}

	private static ItemStack look(Player player) {
		if (ACCESSORIES) {
			try {
				ItemStack at = AccessoriesHook.amulet(player);
				if (!at.isEmpty()) return at;
			} catch (Throwable t) {
				// An Accessories version without this API: the off hand still works.
			}
		}
		ItemStack off = player.getOffhandItem();
		return coreId(off) != null ? off : ItemStack.EMPTY;
	}

	/** The core of the amulet a player wears, or null. */
	public static WandParts.Core core(Player player) {
		String id = coreId(worn(player));
		return id == null ? null : WandParts.CORES.get(id);
	}

	/** Every power of the amulet a player wears (none with no amulet). */
	public static Set<String> powers(Player player) {
		WandParts.Core core = core(player);
		return core == null ? Set.of() : core.abilities;
	}

	public static boolean wearing(Player player, String ability) {
		return powers(player).contains(ability);
	}

	/**
	 * The worn amulet's core, for its numbers (each of which counts at half), or null: no amulet, or the wand in hand
	 * already holds that core, as its own or in a socket. The same core never counts twice.
	 */
	public static WandParts.Core numbers(Player player) {
		WandParts.Core core = core(player);
		if (core == null) return null;
		ItemStack wand = WandItem.heldWand(player);
		if (!wand.isEmpty() && (WandItem.core(wand).equals(core.id) || WandItem.sockets(wand).contains(core.id))) return null;
		return core;
	}

	public static double damage(Player player) {
		WandParts.Core c = numbers(player);
		return c == null ? 0 : c.damage / 2;
	}

	public static double mending(Player player) {
		WandParts.Core c = numbers(player);
		return c == null ? 0 : c.mending / 2;
	}

	public static double crit(Player player) {
		WandParts.Core c = numbers(player);
		return c == null ? 0 : c.crit / 2;
	}

	public static double haste(Player player) {
		WandParts.Core c = numbers(player);
		return c == null ? 0 : c.haste / 2;
	}

	public static double regen(Player player) {
		WandParts.Core c = numbers(player);
		return c == null ? 0 : c.regen / 2;
	}

	/** Percent the amulet adds to a reserve. */
	public static double mana(Player player, ManaPool pool) {
		WandParts.Core c = numbers(player);
		Integer bonus = c == null ? null : c.mana.get(pool);
		return bonus == null ? 0 : bonus / 2.0;
	}

	/** The element the amulet favours (its spells gain a tenth, half a wand core's fifth), or null. */
	public static String element(Player player) {
		WandParts.Core c = numbers(player);
		return c == null ? null : c.element;
	}

	/** An amulet that is never lost when its wearer dies: a Totem's or a Dragon Egg's, as with a wand. */
	public static boolean keptOnDeath(ItemStack stack) {
		String id = coreId(stack);
		if (id == null) return false;
		WandParts.Core core = WandParts.CORES.get(id);
		return core.has("totem") || core.has("egg");
	}

	private static String number(double value) {
		return value == Math.rint(value) ? String.valueOf((long) value) : String.valueOf(Math.round(value * 10) / 10.0);
	}

	private static String elementName(String element) {
		return switch (element) {
			case "storm" -> "Lightning";
			case "stone" -> "Earth";
			default -> Character.toUpperCase(element.charAt(0)) + element.substring(1);
		};
	}

	/** What a core's amulet gives, a line apiece: its numbers at half, then its power as it works worn. */
	public static List<String> describe(WandParts.Core core) {
		List<String> lines = new ArrayList<>();
		if (core.damage > 0) lines.add("Spells hit " + number(core.damage / 2) + "% harder");
		if (core.element != null) lines.add(elementName(core.element) + " spells gain a tenth more power");
		if (core.mending > 0) lines.add("Healing and shields " + number(core.mending / 2) + "% stronger");
		if (core.crit > 0) lines.add("+" + number(core.crit / 2) + "% chance to strike twice as hard");
		if (core.haste > 0) lines.add("Spells ready " + number(core.haste / 2) + "% sooner");
		if (core.regen > 0) lines.add("Mana refills " + number(core.regen / 2) + "% faster");
		if (!core.mana.isEmpty()) {
			boolean every = core.mana.size() == ManaPool.values().length && core.mana.values().stream().distinct().count() == 1;
			if (every) {
				lines.add("Every reserve +" + number(core.mana.values().iterator().next() / 2.0) + "%");
			} else {
				StringBuilder pools = new StringBuilder();
				for (var e : core.mana.entrySet()) {
					String name = e.getKey().name();
					pools.append(pools.length() == 0 ? "" : ", ").append(name.charAt(0)).append(name.substring(1).toLowerCase(java.util.Locale.ROOT)).append(" +").append(number(e.getValue() / 2.0)).append("%");
				}
				lines.add(pools.toString());
			}
		}
		for (String ability : core.abilities) {
			String power = POWERS.get(ability);
			if (power != null) lines.add(power);
		}
		return lines;
	}

	/** Each power as it reads on an amulet: worn, not held. */
	private static final Map<String, String> POWERS = Map.ofEntries(
			Map.entry("totem", "Never lost when you die. Once every ten minutes, a blow that would kill you leaves you standing (a totem wand shares that one save)"),
			Map.entry("egg", "Never lost when you die. Your attack spells leave a small cloud of dragon's breath where they strike"),
			Map.entry("beacon", "Haste and Speed, always"),
			Map.entry("warden", "Your wand's ward does not break and costs almost nothing to hold up. In the air you drift down while you sneak. Your spells throw their target back hard, and three times in ten leave it blind"),
			Map.entry("rabbit", "You jump higher"),
			Map.entry("wisdom", "Experience you gather refills your mana, and creatures your spells kill give half as much experience again"),
			Map.entry("pearl", "When a blow leaves you badly hurt, you blink a short way off to safety, once every 45 seconds"),
			Map.entry("phantom", "You drift instead of fall"),
			Map.entry("skeleton", "Arrows and other projectiles hurt you a quarter less"),
			Map.entry("zombie", "Every creature your spells kill feeds you and mends you a little"),
			Map.entry("shulker", "Spells that strike lift their target into the air for a moment"),
			Map.entry("creeper", "Critical strikes burst outward, hurting everything near the target"),
			Map.entry("piglin", "Piglins take you for one of their own"),
			Map.entry("wither_rose", "Spells that strike leave the target withering, and you cannot wither"),
			Map.entry("ender", "Projectiles often pass right through you"),
			Map.entry("ravager", "Struck, you roar back: foes around you are thrown off and stunned, once every 8 seconds"),
			Map.entry("sea", "You breathe, see and mine underwater"),
			Map.entry("heavy", "Spells that strike throw their target far back. You barely budge when hit"),
			Map.entry("sculk", "Every creature your spells kill refills your Spirit and Force"),
			Map.entry("wither", "Spells that strike wither hard"),
			Map.entry("apple", "Fire, lava and projectiles do half their harm, paid for in Barrier mana, and while Barrier lasts they cannot kill you"),
			Map.entry("glow", "Spells that strike leave their target glowing, seen through walls"),
			Map.entry("fermented", "Spells that strike leave their target weakened"),
			Map.entry("puffer", "Spells that strike leave their target poisoned"),
			Map.entry("slime", "Spells that strike stick to their target and slow it"),
			Map.entry("feather", "Falls do a third less harm"),
			Map.entry("nautilus", "You breathe underwater"),
			Map.entry("armadillo", "Blows (not arrows or magic) do a tenth less harm"),
			Map.entry("lodestone", "Loose items and experience within eight blocks come to you"),
			Map.entry("frost", "Water freezes where you walk"),
			Map.entry("pumpkin", "Endermen do not mind your gaze"),
			Map.entry("milk", "Poison, wither, slowness and the like wear off twice as fast"),
			Map.entry("ambrosium", "You see in the dark"),
			Map.entry("gravitite", "Falls never hurt you"),
			Map.entry("life", "Two more hearts"),
			Map.entry("deep", "Darkness cannot blind you"),
			Map.entry("wayfinder", "Hold a map, or carry an explorer or treasure map on your hotbar, and a trail of light only you can see leads to the place it marks. Sneak to read how far"));

	/** Kept apart so nothing loads Accessories' classes when it is not installed. */
	private static final class AccessoriesHook {
		static ItemStack amulet(Player player) {
			var cap = io.wispforest.accessories.api.AccessoriesCapability.get(player);
			if (cap == null) return ItemStack.EMPTY;
			ItemStack[] found = {ItemStack.EMPTY};
			cap.isEquipped(stack -> {
				boolean cored = coreId(stack) != null;
				if (cored && found[0].isEmpty()) found[0] = stack;
				return cored;
			});
			return found[0];
		}
	}

	/** Where Accessories would drop what its wearer wore, a kept amulet stays on. Does nothing without the mod. */
	public static void register() {
		if (!ACCESSORIES) return;
		try {
			DropHook.register();
		} catch (Throwable t) {
			com.omnispell.Omnispell.LOG.warn("Omnispell: this Accessories has no drop rule to hook; a kept amulet falls back on the grave mod's rule", t);
		}
	}

	private static final class DropHook {
		static void register() {
			io.wispforest.accessories.api.events.OnDropCallback.EVENT.register((rule, stack, reference, source) ->
					keptOnDeath(stack) ? io.wispforest.accessories.api.DropRule.KEEP : null);
		}
	}
}
