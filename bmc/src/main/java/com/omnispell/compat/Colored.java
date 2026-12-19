package com.omnispell.compat;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;

/** The dyed block families newer Minecraft keeps as one set (com.omnispell.compat.Colored.WOOL.pick(colour)), looked up by name here. */
public final class Colored {
	public static final Colored STAINED_GLASS = new Colored("stained_glass");
	public static final Colored WOOL = new Colored("wool");
	public static final Colored BED = new Colored("bed");
	public static final Colored CARPET = new Colored("carpet");
	public static final Colored CONCRETE = new Colored("concrete");
	public static final Colored TERRACOTTA = new Colored("terracotta");

	private final String suffix;

	private Colored(String suffix) {
		this.suffix = suffix;
	}

	public Block pick(DyeColor color) {
		return BuiltInRegistries.BLOCK.get(ResourceLocation.withDefaultNamespace(color.getName() + "_" + suffix));
	}
}
