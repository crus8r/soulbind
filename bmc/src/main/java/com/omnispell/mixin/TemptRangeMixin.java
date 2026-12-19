package com.omnispell.mixin;

import net.minecraft.core.Holder;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * A creature some other mod made without a tempt range (AdventureZ's red fungus, built against an older 26.3) would
 * crash the server the moment it looked for someone holding its food. It uses the game's own default range instead.
 */
@Mixin(TemptGoal.class)
public abstract class TemptRangeMixin {
	@Redirect(method = "canUse", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Mob;getAttributeValue(Lnet/minecraft/core/Holder;)D"))
	private double omnispell$temptRange(Mob mob, Holder<Attribute> attribute) {
		return mob.getAttribute(attribute) != null ? mob.getAttributeValue(attribute) : attribute.value().getDefaultValue();
	}
}
