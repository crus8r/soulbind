package com.omnispell.block;

import com.omnispell.item.OmniItems;
import com.omnispell.item.WandItem;
import com.omnispell.item.WandParts;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * The Wandwright's Bench. With a beacon-cored wand in hand: a core in your other hand is set into one of its two
 * sockets (if both are full, the one set first comes back to you whole); an empty other hand takes the last one
 * out. Sneak and use it twice to take any wand apart: each of its cores comes back with a 60% chance (the
 * irreplaceable ones always), the rest of the wand is lost.
 */
public class WandBenchBlock extends Block {
	public static final float SALVAGE = 0.6f;

	/** Cores too rare to lose to the bench (boss hearts, the beacon, the egg and their like): they always come back. */
	public static final java.util.Set<String> PRECIOUS = java.util.Set.of("beacon", "warden_heart", "nether_star", "dragon_egg", "dragon_head", "conduit",
			"heavy_core", "enchanted_golden_apple", "heart_of_the_sea", "netherite_ingot", "wither_skeleton_skull", "totem_of_undying");

	/** The chance a core comes back when its wand is taken apart. */
	public static float salvage(String coreId) {
		return PRECIOUS.contains(coreId) ? 1f : SALVAGE;
	}
	private static final Map<UUID, Long> ARMED = new HashMap<>();

	public WandBenchBlock(Properties properties) {
		super(properties);
	}

	public static void register() {
		// Sneaking with something in hand skips a block's own use, so the bench listens here.
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (hand != InteractionHand.MAIN_HAND || !level.getBlockState(hit.getBlockPos()).is(OmniItems.WAND_BENCH)) return InteractionResult.PASS;
			if (player instanceof ServerPlayer sp) use(sp, hit.getBlockPos());
			return InteractionResult.SUCCESS;
		});
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (player instanceof ServerPlayer sp) use(sp, pos);
		return InteractionResult.SUCCESS;
	}

	public static void use(ServerPlayer player, BlockPos pos) {
		ItemStack wand = player.getMainHandItem();
		if (!WandItem.isWand(wand)) {
			say(player, "Hold a wand. A beacon wand takes two more cores here; sneak to take a wand apart.", false);
			return;
		}
		if (player.isShiftKeyDown()) {
			disassemble(player, wand, pos);
			return;
		}
		if (!"beacon".equals(WandItem.core(wand))) {
			say(player, "Only a beacon core has sockets for more cores. Sneak and use the bench to take this wand apart.", false);
			return;
		}
		List<String> sockets = new java.util.ArrayList<>(WandItem.sockets(wand));
		ItemStack other = player.getOffhandItem();
		if (other.isEmpty()) {
			if (sockets.isEmpty()) {
				say(player, "Hold a wand core in your other hand to set it into the beacon.", false);
				return;
			}
			String out = sockets.remove(sockets.size() - 1);
			WandItem.setSockets(wand, sockets);
			give(player, WandParts.coreItem(out));
			chime(player, pos, 0.8f);
			say(player, WandParts.core(out).label + " comes out of the beacon.", true);
			return;
		}
		String id = WandParts.coreIdOf(other);
		if (id == null) {
			say(player, "That is not a wand core.", false);
			return;
		}
		if (id.equals("beacon")) {
			say(player, "A beacon cannot hold another beacon.", false);
			return;
		}
		if (sockets.contains(id)) {
			say(player, "This beacon already holds " + WandParts.core(id).label + ".", false);
			return;
		}
		String popped = null;
		if (sockets.size() >= 2) popped = sockets.remove(0);
		sockets.add(id);
		other.shrink(1);
		WandItem.setSockets(wand, sockets);
		if (popped != null) give(player, WandParts.coreItem(popped));
		chime(player, pos, 1.2f);
		say(player, WandParts.core(id).label + " is set into the beacon" + (popped == null ? "." : "; " + WandParts.core(popped).label + " comes back to you."), true);
	}

	private static void disassemble(ServerPlayer player, ItemStack wand, BlockPos pos) {
		long now = com.omnispell.spell.Tasks.now();
		Long armed = ARMED.get(player.getUUID());
		if (armed == null || now - armed > 100) {
			ARMED.put(player.getUUID(), now);
			say(player, "Sneak and use the bench again to take this wand apart. Each core comes back 60% of the time (the rarest always); the rest is lost.", false);
			return;
		}
		ARMED.remove(player.getUUID());
		List<String> cores = new java.util.ArrayList<>();
		cores.add(WandItem.core(wand));
		cores.addAll(WandItem.sockets(wand));
		player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		StringBuilder kept = new StringBuilder(), lost = new StringBuilder();
		for (String id : cores) {
			boolean back = player.getAbilities().instabuild || player.getRandom().nextFloat() < salvage(id);
			if (back) give(player, WandParts.coreItem(id));
			StringBuilder to = back ? kept : lost;
			if (!to.isEmpty()) to.append(", ");
			to.append(WandParts.core(id).label);
		}
		ServerLevel level = ((net.minecraft.server.level.ServerLevel) player.level());
		level.sendParticles(ParticleTypes.ENCHANT, pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5, 40, 0.3, 0.3, 0.3, 0.5);
		level.playSound(null, pos, SoundEvents.ITEM_BREAK, SoundSource.PLAYERS, 0.8f, 0.9f);
		say(player, "The wand comes apart." + (kept.isEmpty() ? "" : " Saved: " + kept + ".") + (lost.isEmpty() ? "" : " Lost: " + lost + "."), !kept.isEmpty());
	}

	private static void give(ServerPlayer player, ItemStack stack) {
		if (!player.getInventory().add(stack)) player.drop(stack, false);
	}

	private static void chime(ServerPlayer player, BlockPos pos, float pitch) {
		player.level().playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0f, pitch);
		((net.minecraft.server.level.ServerLevel) player.level()).sendParticles(ParticleTypes.END_ROD, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, 12, 0.25, 0.2, 0.25, 0.02);
	}

	private static void say(ServerPlayer player, String text, boolean good) {
		player.omni$sendOverlayMessage(Component.literal(text).withStyle(good ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.GRAY));
	}
}
