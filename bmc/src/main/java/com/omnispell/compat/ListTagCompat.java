package com.omnispell.compat;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;

/** Newer-Minecraft list reads, answered by 1.21.1's own (injected into ListTag). */
public interface ListTagCompat {
	default CompoundTag omni$getCompoundOrEmpty(int index) {
		return ((ListTag) this).getCompound(index);
	}

	default String omni$getStringOr(int index, String fallback) {
		ListTag list = (ListTag) this;
		return index >= 0 && index < list.size() && list.get(index) instanceof StringTag s ? s.getAsString() : fallback;
	}
}
