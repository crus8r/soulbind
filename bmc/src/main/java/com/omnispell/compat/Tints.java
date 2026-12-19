package com.omnispell.compat;

import com.mojang.serialization.Codec;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * The colours an item is tinted with (a wand's wood and core, a brew, an egg), layer by layer. Newer Minecraft keeps
 * them in custom model data; 1.21.1's holds a single number, so Omnispell keeps its own component, and the client's
 * item colour handlers read it.
 */
public final class Tints {
	private Tints() {}

	public static final DataComponentType<List<Integer>> TINTS = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, com.omnispell.Omnispell.id("tints"),
			DataComponentType.<List<Integer>>builder().persistent(Codec.INT.listOf()).networkSynchronized(ByteBufCodecs.INT.apply(ByteBufCodecs.list())).build());

	public static void register() {
		// Touching the class registers the component.
	}

	public static void set(ItemStack stack, int... colors) {
		List<Integer> list = new ArrayList<>(colors.length);
		for (int c : colors) list.add(c);
		stack.set(TINTS, List.copyOf(list));
	}

	public static void set(ItemStack stack, List<Integer> colors) {
		stack.set(TINTS, List.copyOf(colors));
	}

	/** The colour of a layer, or the fallback when the stack has none for it. */
	public static int get(ItemStack stack, int layer, int fallback) {
		List<Integer> list = stack.get(TINTS);
		return list != null && layer >= 0 && layer < list.size() ? list.get(layer) : fallback;
	}
}
