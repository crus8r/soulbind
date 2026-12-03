package com.omnispell.spell;

import com.omnispell.item.OmniItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Transmutation: one stuff made into another for a while. Unmake turns stone, earth or a pool of lava or water into a
 * walk-through ghost of itself that trickles back; glass sight turns the plain rock around you to glass so you can see
 * what it hides; liquefy turns the ground where you look into a pool. Everything comes back as it was.
 */
public final class Transmutation {
	private Transmutation() {
	}

	public static final Set<String> EFFECTS = Set.of("unmake", "glass_sight", "liquefy");

	public static boolean handles(String toggle) {
		return toggle != null && EFFECTS.contains(toggle);
	}

	public static double cooldownSeconds(String toggle) {
		return switch (toggle) {
			case "glass_sight" -> 20;
			case "liquefy" -> 10;
			default -> 15;
		};
	}

	private static int unmakeSeconds(int tier) {
		return 20 + 8 * tier;
	}

	private static int sightSeconds(int tier) {
		return 15 + 5 * tier;
	}

	private static int sightRadius(int tier, boolean big) {
		return Math.min(10, 4 + tier + (big ? 2 : 0));
	}

	private static int liquefySeconds(int tier) {
		return 30 + 10 * tier;
	}

	public static String describe(String toggle, Spell spell) {
		int t = Math.max(1, Math.min(5, spell.tier));
		double lasting = spell.hasCharge("Duratus") ? 1.6 : 1.0;
		return switch (toggle) {
			case "unmake" -> "Unmakes what you look at for " + (int) (unmakeSeconds(t) * lasting) + " seconds: stone and earth, or a whole pool of lava or water, become a ghost of themselves, tinted glass you walk straight through that holds back what is around it. Then they trickle back into what they were. Chests, ores of worth and a lair's seal are never touched.";
			case "glass_sight" -> "For " + (int) (sightSeconds(t) * lasting) + " seconds, the plain rock and earth within " + sightRadius(t, spell.hasCharge("Maxima")) + " blocks of you turns to clear glass, so you can see what it hides: ores, chests, caves and creatures. Then it is rock again.";
			case "liquefy" -> "The ground where you look turns into a pool of " + liquidName(spell) + " for " + (int) (liquefySeconds(t) * lasting) + " seconds, held in by the ground around it, then it is ground again.";
			default -> "";
		};
	}

	private static String liquidName(Spell spell) {
		return liquid(spell).is(Blocks.LAVA) ? "lava" : "water";
	}

	private static BlockState liquid(Spell spell) {
		String e = spell.element == null ? "" : spell.element;
		return e.equals("fire") ? Blocks.LAVA.defaultBlockState() : Blocks.WATER.defaultBlockState();
	}

	/** The ghost a block becomes: orange for lava, blue for water, grey for anything solid. */
	public static Block ghostOf(BlockState state) {
		FluidState fluid = state.getFluidState();
		if (fluid.is(net.minecraft.tags.FluidTags.LAVA)) return OmniItems.UNMADE_LAVA;
		if (fluid.is(net.minecraft.tags.FluidTags.WATER)) return OmniItems.UNMADE_WATER;
		return OmniItems.UNMADE_STONE;
	}

	public static boolean isGhost(BlockState state) {
		return state.is(OmniItems.UNMADE_LAVA) || state.is(OmniItems.UNMADE_WATER) || state.is(OmniItems.UNMADE_STONE);
	}

	/** Is this liquid a transmutation can take hold of: a pool's water or lava, kelp and sea grass with it. */
	public static boolean pooled(BlockState state) {
		if (state.getFluidState().isEmpty()) return false;
		Block b = state.getBlock();
		return b == Blocks.WATER || b == Blocks.LAVA || b == Blocks.KELP || b == Blocks.KELP_PLANT || b == Blocks.SEAGRASS || b == Blocks.TALL_SEAGRASS || b == Blocks.BUBBLE_COLUMN;
	}

	/** May a transmutation change this solid block? Never what holds things, the world's bones, ores of worth, conjured stone or a lair's seal. */
	static boolean changeable(ServerLevel level, ServerPlayer p, BlockPos pos, BlockState state, com.omnispell.boss.Lairs.Guard guard) {
		if (state.isAir() || state.hasBlockEntity() || isGhost(state)) return false;
		float hardness = state.getDestroySpeed(level, pos);
		if (hardness < 0 || hardness > 30) return false;
		if (precious(state) || Masonry.isConjured(pos)) return false;
		if (guard.tierNeeded(pos) > 0) return false;
		return level.mayInteract(p, pos);
	}

	/** Ores and what is worth keeping: left as they are, so they can be seen and found. */
	static boolean precious(BlockState state) {
		String path = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
		return path.endsWith("_ore") || path.equals("ancient_debris") || path.contains("budding") || state.is(BlockTags.BEACON_BASE_BLOCKS) || path.contains("spawner");
	}

	public static boolean cast(Cast c, String toggle) {
		return switch (toggle) {
			case "unmake" -> unmake(c);
			case "glass_sight" -> glassSight(c);
			case "liquefy" -> liquefy(c);
			default -> c.fail("This spell has no shape in this world yet.");
		};
	}

	/** One block changed for a while: where, what it was, and what it is now. */
	private record Changed(BlockPos pos, BlockState before, BlockState now) {
	}

	/** Puts the blocks back after {@code ticks}: the last few seconds a few at a time, in no order, as if trickling back. */
	private static void restoreLater(ServerLevel level, List<Changed> changed, int ticks, boolean melt) {
		List<Changed> order = new ArrayList<>(changed);
		Collections.shuffle(order, new java.util.Random(order.size() * 17L + ticks));
		int span = Math.min(60, Math.max(10, ticks / 4));
		int start = Math.max(1, ticks - span);
		for (int i = 0; i < order.size(); i++) {
			Changed ch = order.get(i);
			Tasks.later(start + (int) ((long) i * span / Math.max(1, order.size())), () -> {
				if (!level.getBlockState(ch.pos()).is(ch.now().getBlock())) return; // something else took its place
				level.setBlock(ch.pos(), ch.before(), 3);
				// whoever stands where the ground comes back is lifted onto it, never buried in it
				if (!ch.before().getCollisionShape(level, ch.pos()).isEmpty()) {
					for (net.minecraft.world.entity.LivingEntity e : level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, new net.minecraft.world.phys.AABB(ch.pos()), net.minecraft.world.entity.LivingEntity::isAlive)) Masonry.liftOnto(level, e);
				}
				if (melt && level.getRandom().nextInt(4) == 0) level.sendParticles(ch.before().getFluidState().is(net.minecraft.tags.FluidTags.LAVA) ? ParticleTypes.DRIPPING_LAVA : ParticleTypes.FALLING_WATER,
						ch.pos().getX() + 0.5, ch.pos().getY() + 0.9, ch.pos().getZ() + 0.5, 2, 0.3, 0.1, 0.3, 0);
			});
		}
	}

	private static boolean unmake(Cast c) {
		ServerPlayer p = c.player;
		ServerLevel level = c.level;
		int tier = Math.max(1, Math.min(5, c.spell.tier));
		boolean big = c.spell.hasCharge("Maxima");
		Vec3 eye = p.getEyePosition();
		BlockHitResult hit = level.clip(new ClipContext(eye, eye.add(p.getLookAngle().scale(Math.max(16, c.range))), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, p));
		if (hit.getType() == HitResult.Type.MISS) return c.fail("There is nothing there to unmake.");
		BlockPos at = hit.getBlockPos();
		BlockState first = level.getBlockState(at);
		com.omnispell.boss.Lairs.Guard guard = new com.omnispell.boss.Lairs.Guard(level);
		List<Changed> changed = new ArrayList<>();
		if (pooled(first)) {
			// a pool: everything of it that joins up, out to a reach and a size the tier allows
			int cap = 80 * tier * (big ? 2 : 1);
			int reach = 6 + 2 * tier + (big ? 4 : 0);
			for (BlockPos pos : flood(level, at, cap, reach, first.getFluidState().is(net.minecraft.tags.FluidTags.LAVA))) {
				BlockState here = level.getBlockState(pos);
				BlockState ghost = ghostOf(here).defaultBlockState();
				level.setBlock(pos, ghost, 2 | 16);
				changed.add(new Changed(pos, here.getFluidState().isSource() ? here.getFluidState().createLegacyBlock() : here, ghost));
			}
		} else {
			int r = 1 + tier / 2 + (big ? 1 : 0);
			for (BlockPos pos : BlockPos.betweenClosed(at.offset(-r, -r, -r), at.offset(r, r, r))) {
				if (pos.distSqr(at) > (r + 0.5) * (r + 0.5)) continue;
				BlockState here = level.getBlockState(pos);
				if (!changeable(level, p, pos, here, guard) && !pooled(here)) continue;
				BlockState ghost = ghostOf(here).defaultBlockState();
				level.setBlock(pos.immutable(), ghost, 2 | 16);
				changed.add(new Changed(pos.immutable(), here, ghost));
			}
		}
		if (changed.isEmpty()) return c.fail("Nothing there answers to the spell.");
		int ticks = (int) (unmakeSeconds(tier) * 20 * (c.spell.hasCharge("Duratus") ? 1.6 : 1.0));
		restoreLater(level, changed, ticks, true);
		level.playSound(null, at, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.2f, 0.7f);
		level.playSound(null, at, SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.PLAYERS, 1.0f, 0.8f);
		for (Changed ch : changed) if (level.getRandom().nextInt(6) == 0) level.sendParticles(ParticleTypes.END_ROD, ch.pos().getX() + 0.5, ch.pos().getY() + 0.5, ch.pos().getZ() + 0.5, 1, 0.2, 0.2, 0.2, 0.01);
		return true;
	}

	/** The pooled liquid joined to a spot: as many blocks of it as the cap allows, no farther out than the reach. */
	public static List<BlockPos> flood(ServerLevel level, BlockPos start, int cap, int reach, boolean lava) {
		List<BlockPos> found = new ArrayList<>();
		Set<BlockPos> seen = new HashSet<>();
		ArrayDeque<BlockPos> queue = new ArrayDeque<>();
		queue.add(start.immutable());
		seen.add(start.immutable());
		while (!queue.isEmpty() && found.size() < cap) {
			BlockPos pos = queue.poll();
			BlockState here = level.getBlockState(pos);
			if (!pooled(here) || here.getFluidState().is(net.minecraft.tags.FluidTags.LAVA) != lava) continue;
			found.add(pos);
			for (Direction d : Direction.values()) {
				BlockPos next = pos.relative(d);
				if (Math.abs(next.getX() - start.getX()) > reach || Math.abs(next.getZ() - start.getZ()) > reach || Math.abs(next.getY() - start.getY()) > reach) continue;
				if (seen.add(next)) queue.add(next);
			}
		}
		return found;
	}

	private static boolean glassSight(Cast c) {
		ServerPlayer p = c.player;
		ServerLevel level = c.level;
		int tier = Math.max(1, Math.min(5, c.spell.tier));
		int r = sightRadius(tier, c.spell.hasCharge("Maxima"));
		BlockPos centre = BlockPos.containing(p.getEyePosition());
		com.omnispell.boss.Lairs.Guard guard = new com.omnispell.boss.Lairs.Guard(level);
		BlockState glass = Blocks.GLASS.defaultBlockState();
		List<Changed> changed = new ArrayList<>();
		for (BlockPos pos : BlockPos.betweenClosed(centre.offset(-r, -r, -r), centre.offset(r, r, r))) {
			if (pos.distSqr(centre) > r * r) continue;
			BlockState here = level.getBlockState(pos);
			if (!here.isSolidRender() || !here.getFluidState().isEmpty() || !changeable(level, p, pos, here, guard)) continue;
			level.setBlock(pos.immutable(), glass, 2 | 16);
			changed.add(new Changed(pos.immutable(), here, glass));
		}
		if (changed.isEmpty()) return c.fail("There is no rock here to see through.");
		int ticks = (int) (sightSeconds(tier) * 20 * (c.spell.hasCharge("Duratus") ? 1.6 : 1.0));
		restoreLater(level, changed, ticks, false);
		level.playSound(null, p.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.2f, 1.2f);
		return true;
	}

	private static boolean liquefy(Cast c) {
		ServerPlayer p = c.player;
		ServerLevel level = c.level;
		int tier = Math.max(1, Math.min(5, c.spell.tier));
		BlockHitResult hit = Targeting.block(p, Math.max(16, c.range));
		if (hit.getType() == HitResult.Type.MISS) return c.fail("There is no ground there to liquefy.");
		BlockPos at = hit.getBlockPos();
		int r = 1 + tier / 2 + (c.spell.hasCharge("Maxima") ? 1 : 0);
		com.omnispell.boss.Lairs.Guard guard = new com.omnispell.boss.Lairs.Guard(level);
		Set<BlockPos> cells = new HashSet<>();
		for (BlockPos pos : BlockPos.betweenClosed(at.offset(-r, -1, -r), at.offset(r, 0, r))) {
			if ((pos.getX() - at.getX()) * (pos.getX() - at.getX()) + (pos.getZ() - at.getZ()) * (pos.getZ() - at.getZ()) > (r + 0.5) * (r + 0.5)) continue;
			BlockState here = level.getBlockState(pos);
			if (here.isSolidRender() && changeable(level, p, pos, here, guard)) cells.add(pos.immutable());
		}
		// only where the pool is held in: every side not in it is solid ground, and so is what lies under it
		boolean trimmed = true;
		while (trimmed) {
			trimmed = false;
			for (BlockPos pos : List.copyOf(cells)) {
				boolean held = true;
				for (Direction d : new Direction[]{Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST, Direction.DOWN}) {
					BlockPos n = pos.relative(d);
					if (cells.contains(n)) continue;
					BlockState ns = level.getBlockState(n);
					if (!ns.isCollisionShapeFullBlock(level, n) || !ns.getFluidState().isEmpty()) held = false;
				}
				if (!held) {
					cells.remove(pos);
					trimmed = true;
				}
			}
		}
		if (cells.isEmpty()) return c.fail("The ground there cannot hold a pool.");
		BlockState liquid = liquid(c.spell);
		Map<BlockPos, BlockState> before = new LinkedHashMap<>();
		for (BlockPos pos : cells) before.put(pos, level.getBlockState(pos));
		List<Changed> changed = new ArrayList<>();
		for (Map.Entry<BlockPos, BlockState> e : before.entrySet()) {
			level.setBlock(e.getKey(), liquid, 3);
			changed.add(new Changed(e.getKey(), e.getValue(), liquid));
		}
		int ticks = (int) (liquefySeconds(tier) * 20 * (c.spell.hasCharge("Duratus") ? 1.6 : 1.0));
		restoreLater(level, changed, ticks, false);
		level.playSound(null, at, liquid.is(Blocks.LAVA) ? SoundEvents.LAVA_AMBIENT : SoundEvents.BUCKET_EMPTY, SoundSource.PLAYERS, 1.0f, 0.8f);
		return true;
	}

	/** Whether these blocks hold no flowing lava or water left behind: for tests. */
	public static boolean fluidFree(ServerLevel level, Iterable<BlockPos> area) {
		for (BlockPos pos : area) if (!level.getFluidState(pos).isEmpty()) return false;
		return Fluids.EMPTY != null;
	}
}
