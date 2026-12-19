package com.omnispell.world;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.object.builder.v1.trade.TradeOfferHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.npc.VillagerTrades;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Villager trades. This version of the game has no trade data files, so the
 * trades live in {@code omnispell/trades.json} (the same entries the newer
 * version keeps as data) and are handed to the villagers here.
 */
public final class Trades {
	private Trades() {
	}

	public static void register() {
		JsonObject all;
		try (var in = Trades.class.getResourceAsStream("/omnispell/trades.json")) {
			all = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
		} catch (Exception e) {
			throw new IllegalStateException("Omnispell: could not read its trades", e);
		}
		for (Map.Entry<String, JsonElement> profession : all.entrySet()) {
			for (Map.Entry<String, JsonElement> level : profession.getValue().getAsJsonObject().entrySet()) {
				int tier = Integer.parseInt(level.getKey());
				List<VillagerTrades.ItemListing> listings = new ArrayList<>();
				for (JsonElement trade : level.getValue().getAsJsonArray()) listings.add(listing(trade.getAsJsonObject()));
				switch (profession.getKey()) {
					case "wandering_trader" -> TradeOfferHelper.registerWanderingTraderOffers(tier, list -> list.addAll(listings));
					case "arcanist" -> TradeOfferHelper.registerVillagerOffers(Arcanist.ARCANIST, tier, list -> list.addAll(listings));
					default -> {
						VillagerProfession vanilla = BuiltInRegistries.VILLAGER_PROFESSION.get(ResourceLocation.withDefaultNamespace(profession.getKey()));
						TradeOfferHelper.registerVillagerOffers(vanilla, tier, list -> list.addAll(listings));
					}
				}
			}
		}
	}

	private static VillagerTrades.ItemListing listing(JsonObject trade) {
		float discount = trade.has("reputation_discount") ? trade.get("reputation_discount").getAsFloat() : 0.05f;
		return new Listing(trade.getAsJsonObject("wants"), trade.getAsJsonObject("gives"), trade.get("max_uses").getAsInt(), trade.get("xp").getAsInt(), discount);
	}

	/** One of Omnispell's trades, read from trades.json. */
	public record Listing(JsonObject wants, JsonObject gives, int maxUses, int xp, float discount) implements VillagerTrades.ItemListing {
		@Override
		public MerchantOffer getOffer(Entity trader, net.minecraft.util.RandomSource random) {
			int costCount = wants.has("count") ? wants.get("count").getAsInt() : 1;
			return new MerchantOffer(new ItemCost(item(wants), costCount), stack(gives, trader), maxUses, xp, discount);
		}
	}

	private static Item item(JsonObject entry) {
		return BuiltInRegistries.ITEM.get(ResourceLocation.parse(entry.get("id").getAsString()));
	}

	/** Builds the item a trade gives, with the handful of components the trade files use. */
	private static ItemStack stack(JsonObject entry, Entity trader) {
		ItemStack stack = new ItemStack(item(entry), entry.has("count") ? entry.get("count").getAsInt() : 1);
		if (!entry.has("components")) return stack;
		JsonObject components = entry.getAsJsonObject("components");
		if (components.has("minecraft:custom_data")) {
			try {
				CompoundTag tag = TagParser.parseTag(components.get("minecraft:custom_data").toString());
				stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
			} catch (Exception e) {
				throw new IllegalStateException("Omnispell: bad custom data in a trade", e);
			}
		}
		if (components.has("minecraft:item_name")) stack.set(DataComponents.ITEM_NAME, Component.literal(components.get("minecraft:item_name").getAsString()));
		if (components.has("minecraft:rarity")) stack.set(DataComponents.RARITY, Rarity.valueOf(components.get("minecraft:rarity").getAsString().toUpperCase(java.util.Locale.ROOT)));
		if (components.has("minecraft:lore")) {
			List<Component> lines = new ArrayList<>();
			for (JsonElement line : components.getAsJsonArray("minecraft:lore")) lines.add(text(line));
			stack.set(DataComponents.LORE, new ItemLore(lines));
		}
		if (components.has("minecraft:enchantments")) {
			var registry = trader.level().registryAccess().registryOrThrow(Registries.ENCHANTMENT);
			for (Map.Entry<String, JsonElement> e : components.getAsJsonObject("minecraft:enchantments").entrySet()) {
				var key = ResourceKey.create(Registries.ENCHANTMENT, ResourceLocation.parse(e.getKey()));
				registry.getHolder(key).ifPresent(holder -> stack.enchant(holder, e.getValue().getAsInt()));
			}
		}
		return stack;
	}

	private static Component text(JsonElement line) {
		if (line.isJsonPrimitive()) return Component.literal(line.getAsString());
		JsonObject o = line.getAsJsonObject();
		Style style = Style.EMPTY;
		if (o.has("color")) {
			ChatFormatting named = ChatFormatting.getByName(o.get("color").getAsString());
			if (named != null) style = style.withColor(named);
			else style = style.withColor(TextColor.parseColor(o.get("color").getAsString()).result().orElse(null));
		}
		if (o.has("italic")) style = style.withItalic(o.get("italic").getAsBoolean());
		return Component.literal(o.get("text").getAsString()).setStyle(style);
	}
}
