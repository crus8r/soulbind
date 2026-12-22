package com.omnispell.spell;

import com.omnispell.block.MageLichenBlock;
import com.omnispell.boss.Lairs;
import com.omnispell.item.OmniItems;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** Exploration under the ground: glowing lichen, trails to ore, tunnels that stop at ore, ore drawn out of the rock, and felling a tree. */
public final class Lodes {
	private Lodes() {
	}

	private static final Set<String> ALL = Set.of("lichen", "ore_trail", "delve", "extract", "bounty", "fell");
	/** The modifier that makes mined ore give more. */
	private static final String BOUNTY = "bounty";

	public static boolean handles(String toggle) {
		return toggle != null && ALL.contains(toggle);
	}

	public static double cooldownSeconds(String toggle) {
		return switch (toggle) {
			case "lichen" -> 8;
			case "ore_trail" -> 15;
			case "extract" -> 40;
			case "bounty" -> 60;
			default -> 12;
		};
	}

	private static int tier(Spell spell) {
		return Math.max(1, Math.min(5, spell.tier));
	}

	private static int wide(Spell spell) {
		return spell.hasCharge("Maxima") ? 3 : 0;
	}

	private static int coat(Spell spell) {
		return 4 + 2 * tier(spell) + wide(spell);
	}

	private static int sense(Spell spell) {
		return 10 + 5 * tier(spell) + wide(spell);
	}

	private static int length(Spell spell) {
		return 16 + 8 * tier(spell) + 4 * wide(spell);
	}

	private static int reach(Spell spell) {
		return 3 + tier(spell) + wide(spell);
	}

	private static int haul(Spell spell) {
		return 4 + 4 * tier(spell);
	}

	/** Fortune I at tier 1, II from tier 2, III from tier 4. */
	private static int fortune(Spell spell) {
		return 1 + tier(spell) / 2;
	}

	private static int bountySeconds(Spell spell) {
		return (int) Math.round((60 + 20 * tier(spell)) * (spell.hasCharge("Duratus") ? 1.6 : 1.0));
	}

	private static int bountyChance(Spell spell) {
		return 30 + 10 * tier(spell);
	}

	public static String describe(String toggle, Spell spell) {
		return switch (toggle) {
			case "lichen" -> "Coats the walls, floor and ceiling within " + coat(spell) + " blocks in " + HUES[hue(spell)] + "glowing lichen. It stays until broken.";
			case "ore_trail" -> "Lays a trail of " + HUES[hue(spell)] + "glowing lichen toward the rarest ore within " + sense(spell) + " blocks, and marks the ore.";
			case "delve" -> "Digs a tunnel the way you face, up to " + length(spell) + " blocks, until it uncovers ore. Look down and it digs a stair downward; look up and it climbs. It stops short of lava and water.";
			case "extract" -> "Draws up to " + haul(spell) + " ores within " + reach(spell) + " blocks out of the rock to your feet, already smelted, with Fortune " + "I".repeat(fortune(spell)) + ".";
			case "bounty" -> "For " + bountySeconds(spell) + " seconds, ore you mine has a " + bountyChance(spell) + "% chance to give double.";
			default -> "Fells the whole tree you look at.";
		};
	}

	public static boolean cast(Cast c, String toggle) {
		return switch (toggle) {
			case "lichen" -> lichen(c);
			case "ore_trail" -> trail(c);
			case "delve" -> delve(c);
			case "extract" -> extract(c);
			case "bounty" -> {
				Modifiers.add(c.player, BOUNTY, bountyChance(c.spell), bountySeconds(c.spell) * 20);
				c.level.sendParticles(ParticleTypes.WAX_ON, c.player.getX(), c.player.getY() + 1, c.player.getZ(), 24, 0.5, 0.7, 0.5, 0);
				c.level.playSound(null, c.player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0f, 1.2f);
				yield true;
			}
			default -> fell(c);
		};
	}

	/** Ore mined by hand under a bounty may give its yield twice. */
	public static void register() {
		net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
			if (!(player instanceof ServerPlayer p) || !(level instanceof ServerLevel server) || p.getAbilities().instabuild || !ore(state)) return;
			if (p.getRandom().nextInt(100) >= Modifiers.value(p, BOUNTY) || !p.hasCorrectToolForDrops(state)) return;
			for (ItemStack drop : Block.getDrops(state, server, pos, blockEntity, p, p.getMainHandItem())) {
				if (!drop.is(state.getBlock().asItem())) Block.popResource(server, pos, drop); // not an ore that could be placed and mined again
			}
			server.sendParticles(ParticleTypes.WAX_ON, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 6, 0.3, 0.3, 0.3, 0);
		});
	}

	// ------------------------------------------------------------------ ores

	private static final net.minecraft.tags.TagKey<Block> ORES = net.minecraft.tags.TagKey.create(Registries.BLOCK, net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("c", "ores"));

	static boolean ore(BlockState state) {
		if (state.isAir()) return false;
		if (state.is(ORES)) return true;
		String path = path(state);
		return path.endsWith("_ore") || path.equals("ancient_debris");
	}

	private static String path(BlockState state) {
		return BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
	}

	private static int rarity(BlockState state) {
		String path = path(state);
		for (String s : new String[]{"diamond", "emerald", "debris", "gravitite"}) if (path.contains(s)) return 2;
		for (String s : new String[]{"coal", "iron", "copper", "redstone", "lapis", "quartz", "nether_gold", "ambrosium"}) if (path.contains(s)) return 0;
		return 1;
	}

	// ------------------------------------------------------------------ lichen

	private static final String[] HUES = {"", "red ", "orange ", "yellow ", "green ", "blue ", "indigo ", "violet "};

	/** The colour word's colour; without one, a fiery or bloody word tints it, and the rest is lichen's own green. */
	static int hue(Spell spell) {
		for (String id : spell.words) {
			for (int i = 1; i < HUES.length; i++) if (id.equalsIgnoreCase("attribute:" + HUES[i].trim())) return i;
		}
		for (String id : spell.words) {
			switch (id) {
				case "base:Blood" -> {
					return 1;
				}
				case "base:Ember", "base:Fire", "base:Lava", "base:Heat", "base:Heatwave" -> {
					return 2;
				}
				case "base:Sunlight", "base:Amber" -> {
					return 3;
				}
				case "base:Water", "base:Ice", "base:Frost", "base:Moonlight" -> {
					return 5;
				}
				default -> {
				}
			}
		}
		return 0;
	}

	/** Lichen for this spot, on every side of it that can hold some; null where nothing can. */
	private static BlockState growth(ServerLevel level, BlockPos at, int hue) {
		BlockState here = level.getBlockState(at);
		if (!here.isAir() && !here.is(OmniItems.MAGE_LICHEN)) return null;
		BlockState made = OmniItems.MAGE_LICHEN.defaultBlockState().setValue(MageLichenBlock.HUE, hue);
		boolean any = false;
		for (Direction side : Direction.values()) {
			BlockPos wall = at.relative(side);
			BlockState holds = level.getBlockState(wall);
			if (holds.is(OmniItems.MAGE_LICHEN) || !MultifaceBlock.canAttachTo(level, side, wall, holds)) continue;
			made = made.setValue(MultifaceBlock.getFaceProperty(side), true);
			any = true;
		}
		return any ? made : null;
	}

	private static boolean open(ServerLevel level, BlockPos at) {
		return level.getBlockState(at).getCollisionShape(level, at).isEmpty();
	}

	private static boolean lichen(Cast c) {
		ServerPlayer p = c.player;
		ServerLevel level = c.level;
		int r = coat(c.spell), hue = hue(c.spell);
		Lairs.Guard guard = new Lairs.Guard(level);
		// Outward from the caster through open air, so it fills the room and not the next one.
		BlockPos start = BlockPos.containing(p.getEyePosition());
		ArrayDeque<BlockPos> next = new ArrayDeque<>(List.of(start));
		Set<BlockPos> seen = new HashSet<>(next);
		List<BlockPos> spots = new ArrayList<>();
		while (!next.isEmpty() && spots.size() < 1500) {
			BlockPos at = next.poll();
			if (growth(level, at, hue) != null && level.mayInteract(p, at) && guard.tierNeeded(at) <= tier(c.spell)) spots.add(at);
			for (Direction side : Direction.values()) {
				BlockPos on = at.relative(side);
				if (on.distSqr(start) <= r * r && open(level, on) && seen.add(on)) next.add(on);
			}
		}
		if (spots.isEmpty()) return c.fail("There is nothing here for it to grow on.");
		int each = Math.max(12, spots.size() / 30);
		int[] done = {0};
		Tasks.repeat(1, spots.size() / each + 1, () -> {
			for (int i = 0; i < each && done[0] < spots.size(); i++) {
				BlockPos at = spots.get(done[0]++);
				BlockState made = growth(level, at, hue);
				if (made != null) level.setBlockAndUpdate(at, made);
			}
		});
		level.playSound(null, start, SoundEvents.GLOW_INK_SAC_USE, SoundSource.PLAYERS, 1.0f, 0.8f);
		return true;
	}

	// ------------------------------------------------------------------ a trail to ore

	private record Step(BlockPos at, double cost, double guess) {
	}

	/** The way from here to there: through open air where it can, straight through rock where it must. */
	private static List<BlockPos> way(ServerLevel level, BlockPos from, BlockPos to, int r) {
		PriorityQueue<Step> next = new PriorityQueue<>(java.util.Comparator.comparingDouble(Step::guess));
		Map<BlockPos, Double> best = new HashMap<>();
		Map<BlockPos, BlockPos> came = new HashMap<>();
		next.add(new Step(from, 0, 0));
		best.put(from, 0.0);
		for (int n = 0; n < 40000 && !next.isEmpty(); n++) {
			Step s = next.poll();
			if (s.at.equals(to)) break;
			if (s.cost > best.get(s.at)) continue;
			for (Direction side : Direction.values()) {
				BlockPos on = s.at.relative(side);
				if (Math.abs(on.getX() - from.getX()) > r + 2 || Math.abs(on.getY() - from.getY()) > r + 2 || Math.abs(on.getZ() - from.getZ()) > r + 2 || !level.hasChunkAt(on)) continue;
				double cost = s.cost + (on.equals(to) || open(level, on) && !level.getFluidState(on).is(FluidTags.LAVA) ? 1 : 5);
				if (cost >= best.getOrDefault(on, Double.MAX_VALUE)) continue;
				best.put(on, cost);
				came.put(on, s.at);
				next.add(new Step(on, cost, cost + on.distManhattan(to)));
			}
		}
		List<BlockPos> way = new ArrayList<>();
		for (BlockPos at = to; at != null; at = came.get(at)) way.add(at);
		Collections.reverse(way);
		return way.get(0).equals(from) ? way : List.of();
	}

	private static boolean trail(Cast c) {
		ServerPlayer p = c.player;
		ServerLevel level = c.level;
		BlockPos from = BlockPos.containing(p.getEyePosition());
		int r = sense(c.spell), rank = -1;
		BlockPos found = null;
		for (BlockPos at : BlockPos.betweenClosed(from.offset(-r, -r, -r), from.offset(r, r, r))) {
			if (level.isOutsideBuildHeight(at) || !level.hasChunkAt(at)) continue;
			BlockState state = level.getBlockState(at);
			if (!ore(state)) continue;
			int rarity = rarity(state);
			if (found != null && (rarity < rank || rarity == rank && at.distSqr(from) >= found.distSqr(from))) continue;
			found = at.immutable();
			rank = rarity;
		}
		if (found == null) return c.fail("No ore lies within " + r + " blocks.");
		int hue = hue(c.spell), life = 3600, delay = 0;
		Set<BlockPos> grown = new HashSet<>();
		for (BlockPos step : way(level, from, found, r)) {
			if (!level.getBlockState(step).isAir()) continue;
			BlockPos at = step;
			for (int down = 0; down < 8 && growth(level, at, hue) == null && level.getBlockState(at.below()).isAir(); down++) at = at.below();
			if (growth(level, at, hue) == null || !grown.add(at)) continue;
			BlockPos spot = at;
			Tasks.later(++delay, () -> {
				BlockState made = level.getBlockState(spot).isAir() ? growth(level, spot, hue) : null; // lichen already growing there lights the way as it is
				if (made != null) TempBlocks.place(level, spot, made, life);
			});
		}
		Terraform.marker(level, found, tier(c.spell));
		c.tell(level.getBlockState(found).getBlock().getName().getString() + ", " + Math.round(Math.sqrt(found.distSqr(from))) + " blocks away.");
		level.playSound(null, from, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.0f, 1.0f);
		return true;
	}

	// ------------------------------------------------------------------ digging to ore

	private static boolean delve(Cast c) {
		ServerPlayer p = c.player;
		ServerLevel level = c.level;
		int tier = tier(c.spell), steps = length(c.spell);
		Direction ahead = p.getDirection();
		int slope = p.getXRot() > 35 ? -1 : p.getXRot() < -35 ? 1 : 0;
		Lairs.Guard guard = new Lairs.Guard(level);
		BlockPos[] feet = {p.blockPosition()};
		Set<BlockPos> known = new HashSet<>(); // ore already in the open where you stand is not what you are digging for
		for (BlockPos at : BlockPos.betweenClosed(feet[0].offset(-2, -2, -2), feet[0].offset(2, 3, 2))) if (ore(level.getBlockState(at))) known.add(at.immutable());
		int[] taken = {0};
		boolean[] over = {false};
		Runnable step = () -> {
			if (over[0] || p.isRemoved() || p.level() != level) return;
			BlockPos to = feet[0].relative(ahead).above(slope);
			List<BlockPos> cells = new ArrayList<>(List.of(to.above(), to));
			if (slope < 0) cells.add(0, to.above(2));
			if (slope > 0) cells.add(0, feet[0].above(2));
			String stop = null;
			BlockPos lode = null;
			for (BlockPos at : cells) {
				for (Direction side : Direction.values()) {
					var fluid = level.getFluidState(at.relative(side));
					if (fluid.is(FluidTags.LAVA)) stop = "Lava ahead.";
					else if (fluid.is(FluidTags.WATER) && stop == null) stop = "Water ahead.";
				}
				BlockState state = level.getBlockState(at);
				if (ore(state)) lode = at;
				else if (!open(level, at) && (!Terraform.removable(level, at, state, Math.max(2, tier)) || !level.mayInteract(p, at) || guard.tierNeeded(at) > tier) && stop == null) stop = state.getBlock().getName().getString() + " blocks the way.";
			}
			if (stop == null) {
				for (BlockPos at : cells) {
					BlockState state = level.getBlockState(at);
					if (ore(state) || state.isAir()) continue;
					level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, 6, 0.3, 0.3, 0.3, 0);
					level.destroyBlock(at, false);
				}
				for (BlockPos at : cells) for (Direction side : Direction.values()) {
					BlockPos near = at.relative(side);
					if (!known.contains(near) && ore(level.getBlockState(near))) lode = near;
				}
				if (taken[0] % 6 == 3) {
					BlockState light = growth(level, to.above(), hue(c.spell));
					if (light != null) level.setBlockAndUpdate(to.above(), light);
				}
				feet[0] = to;
			}
			taken[0]++;
			if (lode == null && stop == null && taken[0] < steps) return;
			over[0] = true;
			p.omni$sendOverlayMessage(Component.literal(lode != null ? level.getBlockState(lode).getBlock().getName().getString() + " uncovered." : stop != null ? stop : "No ore this way."));
			if (lode != null) level.playSound(null, lode, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0f, 1.0f);
		};
		Tasks.repeat(2, steps, step);
		return true;
	}

	// ------------------------------------------------------------------ ore out of the rock

	private static boolean strongEnough(BlockState state, int tier) {
		return tier >= 4 || !state.is(BlockTags.NEEDS_DIAMOND_TOOL) && (tier >= 2 || !state.is(BlockTags.NEEDS_IRON_TOOL));
	}

	/** The rock most of it lies in closes over where the ore was; ore in the open just goes. */
	private static BlockState host(ServerLevel level, BlockPos at) {
		Map<BlockState, Integer> around = new HashMap<>();
		int solid = 0;
		for (Direction side : Direction.values()) {
			BlockPos on = at.relative(side);
			BlockState state = level.getBlockState(on);
			if (!state.isCollisionShapeFullBlock(level, on)) continue;
			solid++;
			if (!ore(state) && !state.hasBlockEntity() && (state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(BlockTags.BASE_STONE_NETHER) || path(state).endsWith("stone"))) around.merge(state, 1, Integer::sum);
		}
		if (solid < 6 || around.isEmpty()) return Blocks.AIR.defaultBlockState();
		return Collections.max(around.entrySet(), Map.Entry.comparingByValue()).getKey();
	}

	static ItemStack smelted(ServerLevel level, ItemStack raw) {
		var recipe = level.getRecipeManager().getRecipeFor(RecipeType.SMELTING, new SingleRecipeInput(raw), level);
		if (recipe.isEmpty()) return raw;
		ItemStack made = recipe.get().value().getResultItem(level.registryAccess());
		return made.isEmpty() ? raw : made.copyWithCount(raw.getCount() * made.getCount());
	}

	private static boolean extract(Cast c) {
		ServerPlayer p = c.player;
		ServerLevel level = c.level;
		int tier = tier(c.spell), r = reach(c.spell);
		BlockPos center = p.blockPosition().above();
		Lairs.Guard guard = new Lairs.Guard(level);
		List<BlockPos> ores = new ArrayList<>();
		boolean tooHard = false;
		for (BlockPos at : BlockPos.betweenClosed(center.offset(-r, -r, -r), center.offset(r, r, r))) {
			BlockState state = level.getBlockState(at);
			if (at.distSqr(center) > r * r || !ore(state) || state.hasBlockEntity() || state.getDestroySpeed(level, at) < 0) continue;
			if (!strongEnough(state, tier)) tooHard = true;
			else if (level.mayInteract(p, at) && guard.tierNeeded(at) <= tier) ores.add(at.immutable());
		}
		if (ores.isEmpty()) return c.fail(tooHard ? "The ore here needs a stronger spell." : "No ore lies within " + r + " blocks.");
		ores.sort(java.util.Comparator.comparingDouble(at -> at.distSqr(center)));
		ItemStack pick = new ItemStack(Items.NETHERITE_PICKAXE);
		pick.enchant(level.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.FORTUNE), fortune(c.spell));
		int taken = 0;
		for (BlockPos at : ores.subList(0, Math.min(ores.size(), haul(c.spell)))) {
			BlockState state = level.getBlockState(at);
			List<ItemStack> drops = Block.getDrops(state, level, at, null, p, pick);
			level.setBlockAndUpdate(at, host(level, at));
			for (ItemStack drop : drops) Block.popResource(level, p.blockPosition(), smelted(level, drop));
			state.spawnAfterBreak(level, p.blockPosition(), pick, true);
			level.sendParticles(ParticleTypes.FLAME, at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, 6, 0.4, 0.4, 0.4, 0.01);
			taken++;
		}
		level.playSound(null, center, SoundEvents.BLASTFURNACE_FIRE_CRACKLE, SoundSource.PLAYERS, 1.5f, 1.0f);
		c.tell(taken + (taken == 1 ? " ore" : " ores") + " drawn out.");
		return true;
	}

	// ------------------------------------------------------------------ a tree

	private static boolean fell(Cast c) {
		ServerPlayer p = c.player;
		ServerLevel level = c.level;
		BlockHitResult hit = Targeting.block(p, Math.max(8, c.range));
		if (!level.getBlockState(hit.getBlockPos()).is(BlockTags.LOGS)) return c.fail("Look at a tree's trunk.");
		Lairs.Guard guard = new Lairs.Guard(level);
		ArrayDeque<BlockPos> next = new ArrayDeque<>(List.of(hit.getBlockPos().immutable()));
		Set<BlockPos> logs = new java.util.LinkedHashSet<>(next);
		boolean alive = false;
		while (!next.isEmpty() && logs.size() < 40 + 40 * tier(c.spell)) {
			BlockPos at = next.poll();
			for (BlockPos near : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 1, 1))) {
				BlockState state = level.getBlockState(near);
				if (state.getBlock() instanceof LeavesBlock ? !state.getValue(LeavesBlock.PERSISTENT) : path(state).endsWith("_leaves")) alive = true;
				if (!state.is(BlockTags.LOGS) || logs.contains(near) || !level.mayInteract(p, near) || guard.tierNeeded(near) > tier(c.spell)) continue;
				logs.add(near.immutable());
				next.add(near.immutable());
			}
		}
		if (!alive) return c.fail("That is not a living tree."); // someone's cabin, most likely
		for (BlockPos at : logs) if (!Masonry.isConjured(level, at)) level.destroyBlock(at, true, p);
		level.playSound(null, hit.getBlockPos(), SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, SoundSource.PLAYERS, 0.5f, 0.8f);
		return true;
	}
}
