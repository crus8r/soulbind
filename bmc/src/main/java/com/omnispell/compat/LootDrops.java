package com.omnispell.compat;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;

import java.util.List;

/**
 * What newer Fabric API calls LootTableEvents.MODIFY_DROPS: a look at (and a change to) everything a loot table
 * has just rolled, with the table's name. 1.21.1's Fabric API has no such event, so LootDropsMixin raises it.
 */
public final class LootDrops {
	private LootDrops() {}

	/** The table that rolled, and whether it rolled to fill a chest, barrel or other box (not a pot or a dispenser). */
	public record Table(String getRegisteredName, boolean fillsContainer) {}

	@FunctionalInterface
	public interface Listener {
		void modifyLootTableDrops(Table table, LootContext context, List<ItemStack> drops);
	}

	public static final Event<Listener> MODIFY_DROPS = EventFactory.createArrayBacked(Listener.class, listeners -> (table, context, drops) -> {
		for (Listener listener : listeners) listener.modifyLootTableDrops(table, context, drops);
	});

	/** Every loaded loot table learns its own name, so its drops can say where they came from. */
	public static void register() {
		LootTableEvents.ALL_LOADED.register((resources, registry) -> registry.registryKeySet().forEach(key ->
				registry.getOptional(key).ifPresent(table -> ((Named) table).omnispell$setName(key.location().toString()))));
	}

	/** Implemented on LootTable by LootDropsMixin. */
	public interface Named {
		void omnispell$setName(String name);

		String omnispell$name();
	}
}
