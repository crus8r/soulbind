package com.omnispell.costume;

import com.omnispell.item.OmniItems;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Supplier;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Characters: an amulet renamed at an anvil to a character's name, worn in the necklace slot (with the Accessories mod,
 * as in Better MC) or held in the off hand, makes its wearer that character for everyone who sees them. A character is
 * a look (the costume), the blade their weapons and tools are drawn as, the colours their spells take, and what else
 * they can do.
 *
 * <p>To add a character: draw the costume in bmc/tools/costumes (it writes the skin and 3D pieces under the costume's
 * id, once build.py lists it), draw what they hold if they have something of their own (items.py, and an item for it
 * in OmniItems), and add one line to {@link #ALL}.
 */
public final class Costumes {
	private Costumes() {
	}

	/**
	 * @param costume   the id of the look: its skin and 3D pieces are stored under it
	 * @param names     what an amulet may be named to call it up, in lower case
	 * @param blade     the item a held weapon or tool is drawn as (a blade, Snapshot's spray can), or null
	 * @param colours   the colours the dust of their spells takes, or null to leave spells their own
	 * @param knockback how much harder everything they hit is thrown back (0 for none; a Knockback II sword adds 1.0)
	 * @param sharpness how many levels of Sharpness a sword in their hand has beyond its own (0 for none)
	 * @param glow      how long whatever they hurt glows, in ticks (0 for not at all)
	 * @param sprint    how many times as fast they sprint (0 for as anyone does); the sprint also tires them far less
	 * @param jump      how much is added to the strength of their jump (0 for none; a plain jump is 0.42)
	 * @param runJump   how much is added to it instead while they sprint (0 for no more than {@code jump})
	 * @param leap      whether they can leap to whoever they look at, or the way they face
	 * @param owl       whether they carry the owl totem and can take an owl's shape
	 */
	public record Character(String costume, List<String> names, Supplier<Item> blade, int[] colours, double knockback, int sharpness, int glow, double sprint, double jump,
			double runJump, boolean leap, boolean owl) {
	}

	private static final int[] GREEN = {0x3FA34D, 0x7BD88F, 0x1F6B33};
	private static final int[] BLACK_AND_WHITE = {0x101014, 0xF4F4FA};
	private static final int[] PINK_AND_BABY_BLUE = {0xF0478F, 0x9BD8F5};
	private static final int[] GREEN_AND_TURQUOISE = {0x2E8B57, 0x30D5C8};

	public static final List<Character> ALL = List.of(
			new Character("savior", List.of("savior"), () -> OmniItems.AEGIS_BLADE, GREEN, 0.9, 3, 160, 0, 0, 0, true, false),
			new Character("savior_hooded", List.of("dauntless", "savior hooded", "hooded savior"), () -> OmniItems.AEGIS_BLADE, GREEN, 0.9, 3, 160, 0, 0, 0, true, false),
			new Character("ava", List.of("ava"), () -> OmniItems.NIGHTBORN_BLADE, BLACK_AND_WHITE, 0, 0, 0, 0, 0, 0, false, true),
			new Character("snapshot", List.of("snapshot"), () -> OmniItems.SPRAY_CAN, PINK_AND_BABY_BLUE, 0, 0, 0, 4, 0.1, 0, false, false),
			new Character("exodus", List.of("exodus"), null, GREEN_AND_TURQUOISE, 0, 0, 0, 4, 0.1, 0.28, false, false));

	/** Every name an amulet answers to, for tooltips and the guide: "Savior, Dauntless or Ava". */
	public static String namesForText() {
		StringBuilder out = new StringBuilder();
		for (int i = 0; i < ALL.size(); i++) {
			String n = ALL.get(i).names().get(0);
			if (i > 0) out.append(i == ALL.size() - 1 ? " or " : ", ");
			out.append(java.lang.Character.toUpperCase(n.charAt(0))).append(n.substring(1));
		}
		return out.toString();
	}

	public static Character character(String costume) {
		if (costume == null) return null;
		for (Character c : ALL) if (c.costume().equals(costume)) return c;
		return null;
	}

	/** The costume an amulet calls up by its name, or null. */
	public static String of(ItemStack stack) {
		if (stack == null || !stack.is(OmniItems.AMULET)) return null;
		Component name = stack.get(DataComponents.CUSTOM_NAME);
		if (name == null) return null;
		return byName(name.getString());
	}

	public static String byName(String name) {
		String n = name.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
		for (Character c : ALL) if (c.names().contains(n)) return c.costume();
		return null;
	}

	private static final boolean ACCESSORIES = FabricLoader.getInstance().isModLoaded("accessories");
	private static final Map<Player, Object[]> CACHE = Collections.synchronizedMap(new WeakHashMap<>());

	/** The parts of a costume its wearer can leave off, so that part lies flat and their gear shows over it. */
	public static final int HAIR = 1, HEAD = 2, CHEST = 4, LEGS = 8, BLADE = 16;
	public static final String[] PARTS = {"hair", "head", "chest", "legs", "blade"};
	/** Kept with the parts, but no part of the look: whether their spells take the character's colours. */
	public static final String COLOURS = "colours";
	private static final int LOOKS = 31, COLOURS_BIT = 32;
	private static final String OFF = "omnispell_costume_off";

	/** The costume a player is wearing, or null. Looked up at most once a tick per player. */
	public static String worn(Player player) {
		return (String) state(player)[1];
	}

	/** The parts (HAIR | HEAD | ...) of the worn costume that are switched off; 0 with no costume. */
	public static int off(Player player) {
		return (int) state(player)[2] & LOOKS;
	}

	/** Whether this player's spells take their character's colours: true unless they switched it off. */
	public static boolean colours(Player player) {
		return ((int) state(player)[2] & COLOURS_BIT) == 0;
	}

	private static final Object[] NONE = {0, null, 0};

	private static Object[] state(Player player) {
		if (player == null) return NONE;
		Object[] cached = CACHE.get(player);
		int tick = player.tickCount;
		if (cached != null && (int) cached[0] == tick) return cached;
		ItemStack amulet = amulet(player);
		String found = of(amulet);
		cached = new Object[]{tick, found, found == null ? 0 : switched(amulet)};
		CACHE.put(player, cached);
		return cached;
	}

	/** The parts an amulet has switched off: kept on the amulet, so everyone who sees the costume sees the same. */
	public static int off(ItemStack amulet) {
		return switched(amulet) & LOOKS;
	}

	private static int switched(ItemStack amulet) {
		var data = amulet.get(DataComponents.CUSTOM_DATA);
		return data == null || !data.contains(OFF) ? 0 : data.copyTag().getInt(OFF) & (LOOKS | COLOURS_BIT);
	}

	/** Switches one part ("hair", "head", "chest", "legs" or "blade") of the worn costume, or its spell colours, on or off. */
	public static void toggle(Player player, String part) {
		int bit = COLOURS.equals(part) ? COLOURS_BIT : 0;
		for (int i = 0; i < PARTS.length; i++) if (PARTS[i].equals(part)) bit = 1 << i;
		if (bit == 0) return;
		int flip = bit;
		java.util.function.UnaryOperator<ItemStack> change = stack -> {
			ItemStack next = stack.copy();
			int now = switched(next) ^ flip;
			net.minecraft.world.item.component.CustomData.update(DataComponents.CUSTOM_DATA, next, tag -> {
				if (now == 0) tag.remove(OFF);
				else tag.putInt(OFF, now);
			});
			return next;
		};
		boolean done = false;
		if (ACCESSORIES) {
			try {
				done = AccessoriesHook.change(player, change);
			} catch (Throwable t) {
				// An Accessories version without this API: the off hand is still tried.
			}
		}
		if (!done && of(player.getOffhandItem()) != null) {
			player.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, change.apply(player.getOffhandItem()));
		}
		CACHE.remove(player);
	}

	/** The character a player is being, or null. */
	public static Character characterOf(Player player) {
		return character(worn(player));
	}

	/** The renamed amulet that is dressing this player, or an empty stack. */
	private static ItemStack amulet(Player player) {
		if (ACCESSORIES) {
			try {
				ItemStack worn = AccessoriesHook.costume(player);
				if (worn != null) return worn;
			} catch (Throwable t) {
				// An Accessories version without this API: fall back to the off hand.
			}
		}
		return player.getOffhandItem();
	}

	/** Kept apart so nothing loads Accessories' classes when it is not installed. */
	private static final class AccessoriesHook {
		static ItemStack costume(Player player) {
			var cap = io.wispforest.accessories.api.AccessoriesCapability.get(player);
			if (cap == null) return null;
			ItemStack[] found = new ItemStack[1];
			cap.isEquipped(stack -> {
				boolean costume = of(stack) != null;
				if (costume && found[0] == null) found[0] = stack;
				return costume;
			});
			return found[0];
		}

		static boolean change(Player player, java.util.function.UnaryOperator<ItemStack> change) {
			var cap = io.wispforest.accessories.api.AccessoriesCapability.get(player);
			if (cap == null) return false;
			var entry = cap.getFirstEquipped((java.util.function.Predicate<ItemStack>) stack -> of(stack) != null);
			if (entry == null) return false;
			return entry.reference().setStack(change.apply(entry.stack()));
		}
	}
}
