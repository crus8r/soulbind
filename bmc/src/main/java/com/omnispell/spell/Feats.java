package com.omnispell.spell;

import com.omnispell.Omnispell;
import it.unimi.dsi.fastutil.ints.IntList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** A few more workings for exploration: reaping a field, fireworks, and growing or shrinking yourself. */
public final class Feats {
	private Feats() {
	}

	private static final java.util.Set<String> ALL = java.util.Set.of("reap", "fireworks", "giant", "tiny");

	public static boolean handles(String toggle) {
		return toggle != null && ALL.contains(toggle);
	}

	public static double cooldownSeconds(String toggle) {
		return switch (toggle) {
			case "giant", "tiny" -> 30;
			case "reap" -> 15;
			default -> 6;
		};
	}

	private static int tier(Spell spell) {
		return Math.max(1, Math.min(5, spell.tier));
	}

	private static int radius(Spell spell) {
		return 3 + tier(spell) + (spell.hasCharge("Maxima") ? 3 : 0);
	}

	private static int seconds(Spell spell) {
		return (int) Math.round((30 + 6 * tier(spell)) * (spell.hasCharge("Duratus") ? 1.6 : 1.0));
	}

	public static String describe(String toggle, Spell spell) {
		return switch (toggle) {
			case "reap" -> "Harvests every ripe crop within " + radius(spell) + " blocks of you and replants it; what it yields falls at your feet.";
			case "fireworks" -> "Sends up a burst of fireworks in the spell's colours where you look.";
			case "giant" -> "Makes you a giant, more than half as tall again, for about " + seconds(spell) + " seconds: longer reach, higher steps and harder blows.";
			default -> "Shrinks you to less than half your size for about " + seconds(spell) + " seconds, quick and able to slip through one-block gaps.";
		};
	}

	public static boolean cast(Cast c, String toggle) {
		return switch (toggle) {
			case "reap" -> reap(c);
			case "fireworks" -> fireworks(c);
			case "giant" -> {
				double times = Guards.giant(c.spell);
				if (!Sizes.room(c.player, times)) yield c.fail("There is no room here to grow.");
				Sizes.set(c.player, times, seconds(c.spell) * 20);
				c.player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, seconds(c.spell) * 20, 0, false, true, true));
				c.level.playSound(null, c.player.blockPosition(), SoundEvents.RAVAGER_ROAR, SoundSource.PLAYERS, 0.4f, 0.8f);
				yield true;
			}
			default -> {
				Sizes.set(c.player, 0.4, seconds(c.spell) * 20);
				c.player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, seconds(c.spell) * 20, 0, false, true, true));
				c.level.playSound(null, c.player.blockPosition(), SoundEvents.PUFFER_FISH_BLOW_OUT, SoundSource.PLAYERS, 1.0f, 1.5f);
				yield true;
			}
		};
	}

	private static boolean reap(Cast c) {
		ServerPlayer p = c.player;
		ServerLevel level = c.level;
		int r = radius(c.spell), reaped = 0;
		BlockPos feet = p.blockPosition();
		for (BlockPos at : BlockPos.betweenClosed(feet.offset(-r, -2, -r), feet.offset(r, 2, r))) {
			BlockState state = level.getBlockState(at), young;
			if (state.getBlock() instanceof CropBlock crop && crop.isMaxAge(state)) young = crop.getStateForAge(0);
			else if (state.getBlock() instanceof NetherWartBlock && state.getValue(NetherWartBlock.AGE) == NetherWartBlock.MAX_AGE) young = state.setValue(NetherWartBlock.AGE, 0);
			else continue;
			if (!level.mayInteract(p, at)) continue;
			boolean seeded = false;
			for (ItemStack drop : Block.getDrops(state, level, at, null, p, ItemStack.EMPTY)) {
				if (!seeded && drop.is(state.getBlock().asItem())) { // one seed goes back into the ground
					drop.shrink(1);
					seeded = true;
				}
				if (!drop.isEmpty()) Block.popResource(level, feet, drop);
			}
			level.setBlockAndUpdate(at, young);
			level.sendParticles(ParticleTypes.HAPPY_VILLAGER, at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, 3, 0.3, 0.2, 0.3, 0);
			reaped++;
		}
		if (reaped == 0) return c.fail("Nothing ripe is near.");
		level.playSound(null, feet, SoundEvents.CROP_BREAK, SoundSource.PLAYERS, 1.0f, 1.0f);
		c.tell(reaped + (reaped == 1 ? " crop" : " crops") + " harvested.");
		return true;
	}

	private static boolean fireworks(Cast c) {
		ServerPlayer p = c.player;
		ServerLevel level = c.level;
		int color = com.omnispell.costume.Tint.of(Conjuring.tintFor(c.spell) & 0xFFFFFF);
		var shapes = FireworkExplosion.Shape.values();
		for (int i = 0; i < 2 + tier(c.spell); i++) {
			var shape = shapes[p.getRandom().nextInt(shapes.length)];
			ItemStack rocket = new ItemStack(Items.FIREWORK_ROCKET);
			rocket.set(DataComponents.FIREWORKS, new Fireworks(1, List.of(new FireworkExplosion(shape, IntList.of(color, 0xFFFFFF), IntList.of(color), true, i % 2 == 0))));
			Vec3 look = p.getLookAngle();
			Tasks.later(1 + i * 5, () -> {
				if (p.level() != level) return;
				Vec3 from = p.getEyePosition().add(look);
				FireworkRocketEntity e = new Show(level, from, rocket);
				var random = level.getRandom();
				e.shoot(look.x + (random.nextDouble() - 0.5) * 0.4, look.y + 0.5, look.z + (random.nextDouble() - 0.5) * 0.4, 0.8f, 2f);
				level.addFreshEntity(e);
			});
		}
		return true;
	}

	/** A rocket that is only for show: it goes where it is sent and its stars hurt no one. */
	private static final class Show extends FireworkRocketEntity {
		Show(ServerLevel level, Vec3 at, ItemStack rocket) {
			super(level, rocket, at.x, at.y, at.z, true);
			addTag(HARMLESS);
		}
	}

	public static final String HARMLESS = "omnispell_firework";
}
