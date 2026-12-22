package com.omnispell.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.GlowLichenBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.Vec3;

/** Glow lichen grown by a spell, in the colour of its words. It cannot be picked up or spread. */
public class MageLichenBlock extends GlowLichenBlock {
	/** 0 is lichen's own pale green; 1 to 7 are the colour words, Red to Violet. */
	public static final IntegerProperty HUE = IntegerProperty.create("hue", 0, 7);
	private static final int[] COLORS = {0xB9EBC8, 0xFF5A4C, 0xFF9A3C, 0xFFE45C, 0x6CF07A, 0x2E7DFF, 0x5A48FF, 0xB24CFF};

	public MageLichenBlock(Properties properties) {
		super(properties);
	}

	public static int color(BlockState state) {
		return COLORS[state.getValue(HUE)];
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		super.createBlockStateDefinition(builder);
		builder.add(HUE);
	}

	@Override
	public boolean isValidBonemealTarget(LevelReader level, BlockPos pos, BlockState state) {
		return false;
	}

	@Override
	public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
		if (random.nextInt(24) != 0) return;
		level.addParticle(new DustParticleOptions(Vec3.fromRGB24(color(state)).toVector3f(), 0.6f),
				pos.getX() + random.nextDouble(), pos.getY() + random.nextDouble(), pos.getZ() + random.nextDouble(), 0, 0, 0);
	}
}
