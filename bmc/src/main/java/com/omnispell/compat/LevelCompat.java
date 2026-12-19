package com.omnispell.compat;

import net.minecraft.world.level.LevelHeightAccessor;

/** Newer-Minecraft height calls, answered by 1.21.1's own (injected into Level). */
public interface LevelCompat {
	default int getMinY() {
		return ((LevelHeightAccessor) this).getMinBuildHeight();
	}

	/** The highest block position, inclusive. */
	default int getMaxY() {
		return ((LevelHeightAccessor) this).getMaxBuildHeight() - 1;
	}

	/** Plays a sound newer Minecraft keeps as a holder. */
	default void playSound(net.minecraft.world.entity.player.Player except, net.minecraft.core.BlockPos pos, net.minecraft.core.Holder<net.minecraft.sounds.SoundEvent> sound,
			net.minecraft.sounds.SoundSource source, float volume, float pitch) {
		((net.minecraft.world.level.Level) this).playSound(except, pos, sound.value(), source, volume, pitch);
	}

	default void playSound(net.minecraft.world.entity.player.Player except, double x, double y, double z, net.minecraft.core.Holder<net.minecraft.sounds.SoundEvent> sound,
			net.minecraft.sounds.SoundSource source, float volume, float pitch) {
		((net.minecraft.world.level.Level) this).playSound(except, x, y, z, sound.value(), source, volume, pitch);
	}

	/** The overworld's time of day, as newer Minecraft keeps it apart from each level's own clock. */
	default long getOverworldClockTime() {
		net.minecraft.world.level.Level self = (net.minecraft.world.level.Level) this;
		return self.getServer() != null ? self.getServer().overworld().getDayTime() : self.getDayTime();
	}
}
