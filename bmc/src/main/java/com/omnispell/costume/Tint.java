package com.omnispell.costume;

import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * A character's spell colours. While a character's spell is being worked (the cast itself, what it set going for later,
 * and what it left standing in the world), the coloured dust it throws takes that character's colours in place of the
 * spell's own. Only the dust changes: shapes, counts and every other particle (flames, snow, sparks) stay as they are.
 *
 * <p>Whose spell is being worked is noted here on the server thread, and cleared when that piece of work is over.
 */
public final class Tint {
	private Tint() {
	}

	private static final ThreadLocal<int[]> CURRENT = new ThreadLocal<>();
	private static int turn;

	/** From here on, dust is this player's: their character's colours if they are being one, else untouched. */
	public static void enter(ServerPlayer player) {
		Costumes.Character c = player == null ? null : Costumes.characterOf(player);
		set(c == null || !Costumes.colours(player) ? null : c.colours());
	}

	public static void enter(MinecraftServer server, UUID owner) {
		enter(owner == null || server == null ? null : server.getPlayerList().getPlayer(owner));
	}

	public static void clear() {
		CURRENT.remove();
	}

	/** The colours in force, to carry over to work put off until later. */
	public static int[] current() {
		return CURRENT.get();
	}

	public static void set(int[] colours) {
		if (colours == null || colours.length == 0) CURRENT.remove();
		else CURRENT.set(colours);
	}

	/** The colour a puff of dust takes: the character's, turn about, or its own when no character's spell is at work. */
	public static int of(int color) {
		int[] colours = CURRENT.get();
		if (colours == null) return color;
		return colours[Math.floorMod(turn++, colours.length)];
	}
}
