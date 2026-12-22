package com.omnispell.costume;

import com.omnispell.Omnispell;
import com.omnispell.item.OmniItems;
import com.omnispell.player.Mana;
import com.omnispell.player.ManaPool;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * The owl's shape. A character who carries the owl totem (Ava) is given one while her amulet is worn; it is gone when
 * the amulet comes off. Holding it in her main hand and using it, she becomes an owl: half her height, and unable to
 * fight, mine or cast. Using it again, or holding anything else, turns her back.
 *
 * <p>In the air an owl always glides, for nothing: she sinks slowly, moves on where she looks and lands unhurt. Each
 * beat of her wings lifts her a little and costs a little Phase mana. Her own game steers the glide
 * ({@link #glide}); the beat is asked of the server ({@link #flap}), which holds the mana.
 *
 * <p>An owl is marked by a change to her size that the game itself tells every player about, so everyone sees the owl
 * and nothing of it is saved: after leaving the world she is herself again.
 */
public final class OwlForm {
	private OwlForm() {
	}

	public static final ResourceLocation ID = Omnispell.id("owl_form");
	/** How much smaller an owl is than the player. */
	private static final double SHRINK = -0.5;
	/** Phase mana for one wingbeat: a plain full reserve holds 25 of them. */
	public static final double FLAP_COST = 0.2;
	/** Ticks from one wingbeat to the next while jump is held. */
	public static final int FLAP_EVERY = 8;
	private static final double LIFT = 0.5, SINK = -0.09, DIVE = -0.9, FORWARD = 0.02;
	/** Earlier builds lent creative flight, marked by this tag; it is taken back from anyone who still has it. */
	private static final String FLIGHT_TAG = "omnispell.owl_flight";
	private static final Set<UUID> CARRIERS = new HashSet<>();
	private static final Map<UUID, Integer> BEAT_AT = new HashMap<>();

	public static boolean is(LivingEntity entity) {
		AttributeInstance scale = entity.getAttribute(Attributes.SCALE);
		return scale != null && scale.hasModifier(ID);
	}

	private static boolean carrier(Player player) {
		Costumes.Character c = Costumes.characterOf(player);
		return c != null && c.owl();
	}

	/** The totem was used. */
	public static void use(ServerPlayer player) {
		if (is(player)) {
			revert(player);
			return;
		}
		if (!carrier(player)) {
			player.omni$sendOverlayMessage(Component.literal("The totem answers only to its owner.").withStyle(ChatFormatting.GRAY));
			return;
		}
		if (!player.getMainHandItem().is(OmniItems.OWL_TOTEM)) {
			player.omni$sendOverlayMessage(Component.literal("Hold the totem in your main hand.").withStyle(ChatFormatting.GRAY));
			return;
		}
		if (player.isPassenger()) player.stopRiding();
		AttributeInstance scale = player.getAttribute(Attributes.SCALE);
		if (scale == null) return;
		scale.addOrUpdateTransientModifier(new AttributeModifier(ID, SHRINK, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
		player.refreshDimensions();
		puff(player);
		player.omni$sendOverlayMessage(Component.literal("You are an owl. Press jump in the air to flap; use the totem again to turn back.").withStyle(ChatFormatting.LIGHT_PURPLE));
	}

	/** Whether she is an owl on the wing: in open air, and not flying by some other means. */
	public static boolean aloft(Player player) {
		return is(player) && !player.onGround() && !player.isInWater() && !player.isInLava() && !player.isPassenger() && !player.onClimbable()
				&& !player.getAbilities().flying && !player.isSpectator();
	}

	/** Each tick, in her own game: a slow fall, and a push the way she looks while she holds forward. Crouching dives. */
	public static void glide(Player player, boolean forward, boolean dive) {
		if (!aloft(player)) return;
		Vec3 v = player.getDeltaMovement();
		double yaw = Math.toRadians(player.getYRot());
		double push = forward ? FORWARD : 0;
		player.setDeltaMovement(v.x - Math.sin(yaw) * push, Math.max(v.y, dive ? DIVE : SINK), v.z + Math.cos(yaw) * push);
	}

	/** One wingbeat, if she has the Phase mana for it. */
	public static void flap(ServerPlayer player) {
		if (!aloft(player)) return;
		int now = player.tickCount;
		Integer last = BEAT_AT.get(player.getUUID());
		if (last != null && now >= last && now - last < FLAP_EVERY - 3) return; // a little slack for a late message
		if (!player.isCreative()) {
			if (Mana.available(player, ManaPool.PHASE) < FLAP_COST) {
				player.omni$sendOverlayMessage(Component.literal("Out of Phase mana."));
				return;
			}
			Mana.spend(player, ManaPool.PHASE, FLAP_COST);
		}
		BEAT_AT.put(player.getUUID(), now);
		Vec3 v = player.getKnownMovement();
		player.setDeltaMovement(v.x, LIFT, v.z);
		player.hurtMarked = true;
		player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.PARROT_FLY, SoundSource.PLAYERS, 0.6f, 0.7f);
	}

	private static void takeFlight(ServerPlayer player) {
		if (!player.getTags().contains(FLIGHT_TAG)) return;
		player.removeTag(FLIGHT_TAG);
		player.gameMode.getGameModeForPlayer().updatePlayerAbilities(player.getAbilities());
		player.onUpdateAbilities();
	}

	public static void revert(ServerPlayer player) {
		AttributeInstance scale = player.getAttribute(Attributes.SCALE);
		if (scale != null) scale.removeModifier(ID);
		takeFlight(player);
		player.refreshDimensions();
		makeRoom(player);
		// In the air she would drop like a stone: let her down gently.
		if (!player.onGround() && !player.isCreative() && !player.isSpectator()) player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 120, 0, false, false, true));
		if (player.isAlive()) puff(player);
	}

	/** Back at full height in a space only an owl fits: step to the nearest spot with room, if there is one close by. */
	private static void makeRoom(ServerPlayer player) {
		ServerLevel level = player.serverLevel();
		if (level.noCollision(player)) return;
		Vec3 at = player.position();
		double[][] steps = {{0, -0.5, 0}, {0, -1, 0}, {0, 0.5, 0}, {0, 1, 0}, {1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}, {1, -1, 0}, {-1, -1, 0}, {0, -1, 1}, {0, -1, -1}};
		for (double[] s : steps) {
			if (level.noCollision(player, player.getBoundingBox().move(s[0], s[1], s[2]))) {
				player.teleportTo(at.x + s[0], at.y + s[1], at.z + s[2]);
				return;
			}
		}
	}

	private static void puff(ServerPlayer player) {
		ServerLevel level = player.serverLevel();
		level.sendParticles(ParticleTypes.POOF, player.getX(), player.getY() + player.getBbHeight() * 0.5, player.getZ(), 18, 0.3, 0.4, 0.3, 0.02);
		level.playSound(null, player.blockPosition(), SoundEvents.PARROT_FLY, SoundSource.PLAYERS, 1.0f, 0.8f);
	}

	/** Every tick, for every player. */
	public static void tick(ServerPlayer player) {
		if (is(player)) {
			if (!carrier(player) || !player.getMainHandItem().is(OmniItems.OWL_TOTEM) || !player.isAlive() || player.isSpectator() || player.isSleeping()) revert(player);
			else player.resetFallDistance();
		}
		takeFlight(player);
		if (player.tickCount % 10 == 0 && player.isAlive() && !player.isSpectator()) upkeep(player);
	}

	private static boolean totem(ItemStack stack) {
		return stack.is(OmniItems.OWL_TOTEM);
	}

	/** The totem comes with the amulet and goes with it: one, never more. */
	private static void upkeep(ServerPlayer player) {
		boolean carries = carrier(player);
		boolean carried = CARRIERS.contains(player.getUUID());
		int have = player.getInventory().countItem(OmniItems.OWL_TOTEM) + (totem(player.containerMenu.getCarried()) ? 1 : 0);
		if (carries) {
			CARRIERS.add(player.getUUID());
			if (have == 0 && loose(player).isEmpty()) give(player);
			else if (have > 1) trim(player, have - 1);
		} else {
			if (have > 0) {
				if (totem(player.containerMenu.getCarried())) player.containerMenu.setCarried(ItemStack.EMPTY);
				player.getInventory().clearOrCountMatchingItems(OwlForm::totem, -1, player.inventoryMenu.getCraftSlots());
				player.containerMenu.broadcastChanges();
			}
			if (carried) {
				CARRIERS.remove(player.getUUID());
				for (ItemEntity e : loose(player)) e.discard();
			}
		}
	}

	private static java.util.List<ItemEntity> loose(ServerPlayer player) {
		return player.serverLevel().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(16), e -> e.isAlive() && totem(e.getItem()));
	}

	private static void give(ServerPlayer player) {
		ItemStack stack = new ItemStack(OmniItems.OWL_TOTEM);
		if (player.getInventory().add(stack)) {
			player.containerMenu.broadcastChanges();
		} else {
			// No room: it drops at her feet, hers alone to pick up.
			ItemEntity e = new ItemEntity(player.level(), player.getX(), player.getY() + 0.3, player.getZ(), stack);
			e.setNoPickUpDelay();
			e.setTarget(player.getUUID());
			player.level().addFreshEntity(e);
		}
	}

	private static void trim(ServerPlayer player, int extra) {
		var inv = player.getInventory();
		// keep the one in hand if there is one
		for (int pass = 0; pass < 2 && extra > 0; pass++) {
			for (int i = inv.getContainerSize() - 1; i >= 0 && extra > 0; i--) {
				if (!totem(inv.getItem(i))) continue;
				if (pass == 0 && i == inv.selected) continue;
				inv.setItem(i, ItemStack.EMPTY);
				extra--;
			}
		}
		player.containerMenu.broadcastChanges();
	}

	public static void forget(ServerPlayer player) {
		if (is(player)) revert(player);
		CARRIERS.remove(player.getUUID());
		BEAT_AT.remove(player.getUUID());
	}

	/** An owl does not fight, mine or cast. */
	public static boolean hindered(Player player) {
		return is(player);
	}
}
