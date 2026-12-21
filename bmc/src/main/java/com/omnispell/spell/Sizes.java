package com.omnispell.spell;

import com.omnispell.Omnispell;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;

/** Creatures and players made bigger or smaller for a while. The newest size replaces the last one. */
public final class Sizes {
	private Sizes() {
	}

	private static final ResourceLocation ID = Omnispell.id("size");
	private static final Map<LivingEntity, Long> CHANGED = new HashMap<>();

	/** Is there room for it at this size where it stands? */
	public static boolean room(LivingEntity e, double times) {
		var size = e.getDimensions(net.minecraft.world.entity.Pose.STANDING);
		double now = e.getScale();
		double height = size.height() / Math.max(0.05, now) * times, width = size.width() / Math.max(0.05, now) * times;
		return e.level().noCollision(e, new net.minecraft.world.phys.AABB(e.getX() - width / 2, e.getY() + 0.01, e.getZ() - width / 2, e.getX() + width / 2, e.getY() + height, e.getZ() + width / 2));
	}

	/** A giant's reach, stride and footing grow with it; a small one only shrinks. */
	public static void set(LivingEntity e, double times, int ticks) {
		clear(e);
		put(e, Attributes.SCALE, times - 1, Operation.ADD_MULTIPLIED_TOTAL);
		if (times > 1) {
			put(e, Attributes.STEP_HEIGHT, 0.5, Operation.ADD_VALUE);
			put(e, Attributes.ENTITY_INTERACTION_RANGE, 1.5, Operation.ADD_VALUE);
			put(e, Attributes.BLOCK_INTERACTION_RANGE, 1.5, Operation.ADD_VALUE);
			put(e, Attributes.KNOCKBACK_RESISTANCE, 0.5, Operation.ADD_VALUE);
		}
		e.refreshDimensions();
		CHANGED.put(e, Tasks.now() + ticks);
	}

	private static void put(LivingEntity e, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> what, double value, Operation how) {
		AttributeInstance a = e.getAttribute(what);
		if (a != null) a.addOrUpdateTransientModifier(new AttributeModifier(ID, value, how));
	}

	public static boolean changed(LivingEntity e) {
		return CHANGED.containsKey(e);
	}

	private static void clear(LivingEntity e) {
		for (var what : java.util.List.of(Attributes.SCALE, Attributes.STEP_HEIGHT, Attributes.ENTITY_INTERACTION_RANGE, Attributes.BLOCK_INTERACTION_RANGE, Attributes.KNOCKBACK_RESISTANCE)) {
			AttributeInstance a = e.getAttribute(what);
			if (a != null) a.removeModifier(ID);
		}
		e.refreshDimensions();
	}

	public static void tick() {
		if (CHANGED.isEmpty()) return;
		Iterator<Map.Entry<LivingEntity, Long>> it = CHANGED.entrySet().iterator();
		while (it.hasNext()) {
			var entry = it.next();
			LivingEntity e = entry.getKey();
			if (Tasks.now() < entry.getValue() && e.isAlive() && !e.isRemoved()) continue;
			clear(e);
			it.remove();
		}
	}

	public static void clear() {
		for (LivingEntity e : CHANGED.keySet()) clear(e);
		CHANGED.clear();
	}
}
