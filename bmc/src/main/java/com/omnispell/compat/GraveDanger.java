package com.omnispell.compat;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.ResourceLocation;

/**
 * You're in Grave Danger (in Better MC) gathers a dead player's items into a grave itself and never runs vanilla's
 * drop, where Soul Bind keeps its items. This tells it which items stay with the player: the same ones, paying the
 * same price (SoulBind.keepThroughDeath), and lets a carried Reliquary catch the rest instead of a grave. Does
 * nothing without the mod.
 */
public final class GraveDanger {
	private GraveDanger() {
	}

	public static void register() {
		if (FabricLoader.getInstance().isModLoaded("yigd")) Hook.register();
	}

	/** Kept apart so nothing loads the mod's classes when it is not there. */
	private static final class Hook {
		static void register() {
			ResourceLocation first = ResourceLocation.fromNamespaceAndPath("omnispell", "kept_items");
			var event = com.b1n_ry.yigd.events.DropRuleEvent.EVENT;
			// Ours is asked before the mod's own rules, for the items it knows.
			event.addPhaseOrdering(first, net.fabricmc.fabric.api.event.Event.DEFAULT_PHASE);
			event.register(first, (stack, slot, context, modify) -> {
				var fallback = com.b1n_ry.yigd.util.GraveOverrideAreas.INSTANCE.defaultDropRule;
				if (stack.isEmpty()) return fallback;
				boolean keep = modify ? com.soulbind.SoulBind.keepThroughDeath(stack, context.player()) : wouldKeep(stack);
				return keep ? com.b1n_ry.yigd.util.DropRule.KEEP : fallback;
			});
			// A player carrying a Reliquary gets the Reliquary, not a grave (see GraveDeathMixin).
			com.b1n_ry.yigd.events.AllowGraveGenerationEvent.EVENT.register((context, grave) -> !com.omnispell.player.Reliquary.capturing());
		}

		/** A look without paying anything, for when the mod only asks. */
		private static boolean wouldKeep(net.minecraft.world.item.ItemStack stack) {
			return stack.is(com.omnispell.item.OmniItems.GRIMOIRE) || com.omnispell.item.Attire.isAttire(stack)
					|| com.omnispell.item.WandItem.keptOnDeath(stack) || com.omnispell.item.Amulets.keptOnDeath(stack) || com.soulbind.SoulBind.soulBindLevel(stack) > 0;
		}
	}
}
