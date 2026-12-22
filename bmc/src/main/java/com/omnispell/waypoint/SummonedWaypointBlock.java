package com.omnispell.waypoint;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * A waypoint summoned by a Dragon Egg wand. Use it to pick where it goes: a colour sends you to a waypoint of
 * that colour and the summoned one is gone; a realm opens it as a portal anyone can use for twenty seconds.
 * Sneak and use it with the egg wand to take it back (its Phase comes back to whoever summoned it).
 */
public class SummonedWaypointBlock extends Block {
	/** The waypoint colour it shows; the last is the plain, unassigned look. */
	public static final IntegerProperty COLOR = IntegerProperty.create("color", 0, Waypoints.COLORS.length);
	/** 0 while it waits, else the realm it opens onto (see {@link Summoning#REALMS}). */
	public static final IntegerProperty REALM = IntegerProperty.create("realm", 0, Summoning.REALMS.length - 1);

	public SummonedWaypointBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(COLOR, Waypoints.COLORS.length).setValue(REALM, 0));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(COLOR, REALM);
	}

	@Override
	protected net.minecraft.world.ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
		return com.omnispell.compat.Interactions.onBlock(useItemOn26(stack, state, level, pos, player, hand, hit));
	}

	protected InteractionResult useItemOn26(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
		return useWithoutItem(state, level, pos, player, hit);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (player instanceof ServerPlayer sp && level instanceof ServerLevel server) Summoning.open(sp, server, pos, state);
		return InteractionResult.SUCCESS;
	}

	/** Stepping onto an open portal takes you through it. */
	@Override
	public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
		if (state.getValue(REALM) > 0 && entity instanceof ServerPlayer player && level instanceof ServerLevel server && !player.isOnPortalCooldown()) {
			player.setPortalCooldown();
			BlockPos at = pos.immutable();
			int realm = state.getValue(REALM);
			com.omnispell.spell.Tasks.later(1, () -> { // once the step is over, as for the forest portal
				if (player.isAlive() && !player.hasDisconnected() && player.level() == server) Summoning.through(player, server, at, realm);
			});
		}
		super.stepOn(level, pos, state, entity);
	}

	/** An open portal closes when its time is up. */
	@Override
	protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		if (state.getValue(REALM) > 0) {
			level.removeBlock(pos, false);
			level.sendParticles(ParticleTypes.REVERSE_PORTAL, pos.getX() + 0.5, pos.getY() + 0.6, pos.getZ() + 0.5, 30, 0.3, 0.4, 0.3, 0.05);
			level.playSound(null, pos, SoundEvents.BEACON_DEACTIVATE, SoundSource.BLOCKS, 0.8f, 1.4f);
		}
	}

	@Override
	public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
		int c = state.getValue(COLOR);
		int color = c < Waypoints.COLORS.length ? Waypoints.COLORS[c] : 0xB48CFF;
		if (state.getValue(REALM) > 0) {
			for (int i = 0; i < 3; i++) level.addParticle(ParticleTypes.PORTAL, pos.getX() + random.nextDouble(), pos.getY() + 1.0 + random.nextDouble(), pos.getZ() + random.nextDouble(), 0, 0.2, 0);
		}
		level.addParticle(com.omnispell.compat.Particles.dust(color, 1.0f), pos.getX() + random.nextDouble(), pos.getY() + 1.05, pos.getZ() + random.nextDouble(), 0, 0.02, 0);
	}
}
