package com.omnispell.waypoint;

import com.omnispell.item.OmniItems;
import com.omnispell.player.PlayerData;
import com.omnispell.player.PlayerStore;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;
import java.util.UUID;

/**
 * A waypoint, as an item. Waypoints are crafted two at a time. The first time a
 * fresh pair sits in a player's inventory it is bonded and given the next of the
 * twenty colours, passing over any that another pair in the world has.
 */
public class WaypointItem extends BlockItem {
	private static final String PAIR = "omni_pair";
	private static final String COLOR = "omni_color";
	private static final String NAME = "omni_name";

	public WaypointItem(Block block, Properties properties) {
		super(block, properties);
	}

	public static ItemStack bonded(String pairId, int color, String name, int count) {
		ItemStack stack = new ItemStack(OmniItems.WAYPOINT_ITEM, count);
		CompoundTag tag = new CompoundTag();
		tag.putString(PAIR, pairId);
		tag.putInt(COLOR, color);
		tag.putString(NAME, name == null ? "" : name);
		CustomData.set(DataComponents.CUSTOM_DATA, stack, tag);
		int c = Math.floorMod(color, Waypoints.COLORS.length);
		String label = name == null || name.isEmpty() ? Waypoints.COLOR_NAMES[c] + " Waypoint" : name;
		stack.set(DataComponents.ITEM_NAME, Component.literal(label).withStyle(s -> s.withColor(Waypoints.COLORS[c])));
		com.omnispell.compat.Tints.set(stack, Waypoints.COLORS[c]);
		stack.set(DataComponents.LORE, new ItemLore(List.of(
				Component.literal("Place both, then use either to travel to the other").withStyle(s -> s.withColor(ChatFormatting.GRAY).withItalic(true)),
				Component.literal("Sneak and use a placed one to rename or recolor the pair").withStyle(s -> s.withColor(ChatFormatting.DARK_GRAY).withItalic(true)))));
		return stack;
	}

	/** A fresh pair for this player, in their next free colour. */
	public static ItemStack newPair(ServerPlayer player) {
		PlayerData data = PlayerStore.get(player);
		String id = UUID.randomUUID().toString();
		int color = Waypoints.claim(player.getServer(), id, data.waypointPairs % Waypoints.COLORS.length);
		data.waypointPairs++;
		PlayerStore.save(player);
		return bonded(id, color, "", 2);
	}

	private static CompoundTag tag(ItemStack stack) {
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		return data == null ? new CompoundTag() : data.copyTag();
	}

	public static String pairId(ItemStack stack) {
		return tag(stack).omni$getStringOr(PAIR, "");
	}

	/** Freshly crafted waypoints are blank: bond them two at a time as soon as a player holds them. */
	@Override
	public void inventoryTick(ItemStack stack, net.minecraft.world.level.Level level, net.minecraft.world.entity.Entity owner, int index, boolean selected) {
		if (level instanceof net.minecraft.server.level.ServerLevel server) inventoryTick26(stack, server, owner, selected ? net.minecraft.world.entity.EquipmentSlot.MAINHAND : null);
	}

	private void inventoryTick26(ItemStack stack, net.minecraft.server.level.ServerLevel level, net.minecraft.world.entity.Entity owner, net.minecraft.world.entity.EquipmentSlot slot) {
		if (!(owner instanceof ServerPlayer player) || !pairId(stack).isEmpty() || stack.getCount() < 2) return;
		int pairs = stack.getCount() / 2;
		int leftover = stack.getCount() % 2;
		// This stack becomes one bonded pair; any further pairs are handed over as their own stacks.
		ItemStack first = newPair(player);
		stack.applyComponents(first.getComponentsPatch());
		stack.setCount(2);
		for (int i = 1; i < pairs; i++) give(player, newPair(player));
		if (leftover > 0) give(player, new ItemStack(OmniItems.WAYPOINT_ITEM, leftover));
	}

	private static void give(ServerPlayer player, ItemStack stack) {
		if (!player.getInventory().add(stack)) player.drop(stack, false);
	}

	@Override
	protected BlockState getPlacementState(BlockPlaceContext context) {
		BlockState state = super.getPlacementState(context);
		if (state == null) return null;
		int color = Math.floorMod(tag(context.getItemInHand()).omni$getIntOr(COLOR, 0), Waypoints.COLORS.length);
		return state.setValue(WaypointBlock.COLOR, color);
	}

	@Override
	public InteractionResult place(BlockPlaceContext context) {
		ItemStack stack = context.getItemInHand();
		String pairId = pairId(stack);
		if (context.getLevel().dimension() == net.minecraft.world.level.Level.END) {
			if (context.getPlayer() instanceof ServerPlayer player) player.omni$sendOverlayMessage(Component.literal("Waypoints cannot be placed in the End."));
			return InteractionResult.FAIL;
		}
		if (pairId.isEmpty()) {
			if (context.getPlayer() instanceof ServerPlayer player) {
				player.omni$sendOverlayMessage(Component.literal("A lone waypoint has no partner."));
			}
			return InteractionResult.FAIL;
		}
		CompoundTag tag = tag(stack);
		int color = tag.omni$getIntOr(COLOR, 0);
		String name = tag.omni$getStringOr(NAME, "");
		if (context.getLevel() instanceof ServerLevel level) {
			Waypoints.Pair pair = Waypoints.pair(level.getServer(), pairId);
			if (pair != null && pair.ends.size() >= 2) {
				if (context.getPlayer() instanceof ServerPlayer player) player.omni$sendOverlayMessage(Component.literal("Both ends of this pair are already placed."));
				return InteractionResult.FAIL;
			}
			// A pair that was recoloured or renamed while this end was in a pocket keeps the newer look.
			if (pair != null && !pair.ends.isEmpty()) {
				color = pair.color;
				name = pair.name;
			}
		}
		InteractionResult result = super.place(context);
		if (result.consumesAction() && context.getLevel() instanceof ServerLevel level) {
			Waypoints.place(level, context.getClickedPos(), pairId, color, name);
			Waypoints.Pair pair = Waypoints.pair(level.getServer(), pairId);
			level.setBlockAndUpdate(context.getClickedPos(), level.getBlockState(context.getClickedPos()).setValue(WaypointBlock.COLOR, Math.floorMod(pair.color, Waypoints.COLORS.length)));
			if (context.getPlayer() instanceof ServerPlayer player) {
				player.omni$sendOverlayMessage(Component.literal(pair.ends.size() >= 2 ? "The pair is linked" + (Waypoints.sets(level.getServer(), Math.floorMod(pair.color, Waypoints.COLORS.length)).size() > 1 ? " as " + Waypoints.label(level.getServer(), pairId) : "") + "." : "First waypoint set. Place its partner elsewhere."));
			}
		}
		return result;
	}
}
