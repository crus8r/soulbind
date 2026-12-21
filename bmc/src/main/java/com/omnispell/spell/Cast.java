package com.omnispell.spell;

import com.omnispell.Omnispell;
import com.omnispell.item.WandItem;
import com.omnispell.item.WandParts;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** One cast in progress: who, what, and how much the wand adds. */
public final class Cast {
	public final ServerPlayer player;
	public final ServerLevel level;
	public final Spell spell;
	public final WandParts.Wood wood;
	public final WandParts.Core core;
	public final double scale;     // website numbers -> Minecraft health
	public final double range;
	/** Set by an effect to make the cooldown shorter (0.5 = half) or zero. */
	public double cooldownFactor = 1.0;
	/** Why the cast did nothing, shown to the player. Null if it worked. */
	public String failure;

	public Cast(ServerPlayer player, ItemStack wand, Spell spell) {
		this.player = player;
		this.level = ((net.minecraft.server.level.ServerLevel) player.level());
		this.spell = spell;
		this.wood = WandParts.wood(WandItem.wood(wand));
		this.core = WandItem.effectiveCore(wand);
		this.scale = Omnispell.CONFIG.valueScale;
		this.range = Omnispell.CONFIG.spellRange * (spell.hasCharge("Focalis") ? 1.4 : 1.0);
		com.omnispell.costume.Tint.enter(player); // a character's spells take their colours
	}

	/** Wand bonus to damage for a spell of this element. */
	public double damageBonus(String element) {
		double percent = wood.damage + core.damage + com.omnispell.player.Mana.armorDamage(player) + com.omnispell.item.Amulets.damage(player);
		if (ofElement(element, wood.element) || ofElement(element, core.element)) percent += 20;
		if (ofElement(element, com.omnispell.item.Amulets.element(player))) percent += 10; // an amulet's core, at half
		return 1.0 + percent / 100.0;
	}

	/**
	 * Is this harm of the element a wood or core favours? The spell's own element counts as well as its label, so a
	 * Gloom spell the Oracle labelled "darkness" is still a shadow spell to an echo shard.
	 */
	private boolean ofElement(String element, String favoured) {
		if (element == null || favoured == null) return false;
		if (element.equals(favoured)) return true;
		return spell != null && spell.code != null && element.equals(spell.code.element) && favoured.equals(AttackForms.element(spell));
	}

	/** Wand bonus to healing and shields. */
	public double mendingBonus() {
		return 1.0 + (core.mending + com.omnispell.player.Mana.armorMending(player) + com.omnispell.item.Amulets.mending(player)) / 100.0;
	}

	public int turns(double turns) {
		return Omnispell.CONFIG.turnsToTicks(turns);
	}

	public void tell(String text) {
		player.omni$sendOverlayMessage(Component.literal(text));
	}

	public boolean fail(String why) {
		failure = why;
		return false;
	}
}
