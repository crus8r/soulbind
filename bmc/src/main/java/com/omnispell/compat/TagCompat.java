package com.omnispell.compat;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/** Newer-Minecraft NBT reads with defaults, answered by 1.21.1's own (injected into CompoundTag). */
public interface TagCompat {
	private CompoundTag self() { return (CompoundTag) this; }

	default String getStringOr(String key, String fallback) { return self().contains(key, Tag.TAG_STRING) ? self().getString(key) : fallback; }
	default int getIntOr(String key, int fallback) { return self().contains(key, Tag.TAG_ANY_NUMERIC) ? self().getInt(key) : fallback; }
	default long getLongOr(String key, long fallback) { return self().contains(key, Tag.TAG_ANY_NUMERIC) ? self().getLong(key) : fallback; }
	default double getDoubleOr(String key, double fallback) { return self().contains(key, Tag.TAG_ANY_NUMERIC) ? self().getDouble(key) : fallback; }
	default float getFloatOr(String key, float fallback) { return self().contains(key, Tag.TAG_ANY_NUMERIC) ? self().getFloat(key) : fallback; }
	default boolean getBooleanOr(String key, boolean fallback) { return self().contains(key, Tag.TAG_ANY_NUMERIC) ? self().getBoolean(key) : fallback; }
	default CompoundTag getCompoundOrEmpty(String key) { return self().getCompound(key); }

	/** The list under a key, whatever its element type, or an empty one. */
	default ListTag getListOrEmpty(String key) {
		Tag tag = self().get(key);
		return tag instanceof ListTag list ? list : new ListTag();
	}
}
