package com.omnispell.compat;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/**
 * Text of any length in a save. The game's own save format drops a string over 65,535 bytes and leaves it empty, so
 * a long one (a big spellbook) is kept as a list of pieces. Saves from before this are plain strings and still read.
 */
public final class LongText {
	private LongText() {
	}

	/** Three bytes a letter at worst: well inside the limit. */
	private static final int PIECE = 16000;

	public static final Codec<String> CODEC = Codec.either(Codec.STRING, Codec.STRING.listOf()).xmap(
			either -> either.map(Function.identity(), pieces -> String.join("", pieces)),
			text -> text.length() <= PIECE ? Either.left(text) : Either.right(pieces(text)));

	private static List<String> pieces(String text) {
		List<String> out = new ArrayList<>();
		for (int i = 0; i < text.length(); i += PIECE) out.add(text.substring(i, Math.min(text.length(), i + PIECE)));
		return out;
	}

	/** Reads one straight from a save file, or "" if it is not there. */
	public static String read(CompoundTag tag, String key) {
		Tag found = tag.get(key);
		if (found instanceof ListTag list) {
			StringBuilder sb = new StringBuilder();
			for (Tag piece : list) sb.append(piece.getAsString());
			return sb.toString();
		}
		return found instanceof net.minecraft.nbt.StringTag ? found.getAsString() : "";
	}
}
