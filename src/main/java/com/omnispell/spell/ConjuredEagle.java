package com.omnispell.spell;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.parrot.Parrot;
import net.minecraft.world.level.Level;

/**
 * A conjured eagle: it flies the way a parrot does (Conjuring steers it), but has its own body, broad wings and a
 * hooked beak, and a lower, harsher cry.
 */
public class ConjuredEagle extends Parrot {
	public ConjuredEagle(EntityType<? extends ConjuredEagle> type, Level level) {
		super(type, level);
	}

	@Override
	public float getVoicePitch() {
		return 0.5f + (this.random.nextFloat() - 0.5f) * 0.1f;
	}

	@Override
	public boolean removeWhenFarAway(double distance) {
		return false;
	}
}
