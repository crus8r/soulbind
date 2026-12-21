package com.omnispell.spell;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The buildings rituals raise. A conjuration's are great and fine, and fade when the ritual does; an exploration's are
 * small, plain, cheaply made and lightly furnished, and stay for good.
 */
public final class RitualBuild {
	private RitualBuild() {
	}

	public static final Set<String> MATERIALS = Set.of("wool", "deepslate", "iron", "wood", "thorn", "moss", "sandstone", "mud", "crystal", "obsidian", "amber", "ice", "snow", "bone", "rot");

	/** What a building is made of: walls, trim, railing, stairs, slabs, light, windows, floors, and the colour of its flags. */
	record Palette(BlockState wall, BlockState trim, BlockState rail, BlockState stair, BlockState slab, BlockState light, BlockState window, BlockState floor, DyeColor flag, String name) {
	}

	private static BlockState d(Block b) {
		return b.defaultBlockState();
	}

	private static Palette p(Block wall, Block trim, Block rail, Block stair, Block slab, Block light, Block window, Block floor, DyeColor flag, String name) {
		return new Palette(d(wall), d(trim), d(rail), d(stair), d(slab), d(light), d(window), d(floor), flag, name);
	}

	/** The palette for a ritual: its own stuff where its words name one, else its element's stone. */
	static Palette palette(Spell spell, boolean permanent) {
		String material = spell.ritual == null ? null : spell.ritual.material;
		String element = Ritual.element(spell);
		if (material != null) {
			Palette m = byMaterial(material, permanent, spell);
			if (m != null) return m;
		}
		return byElement(element, permanent);
	}

	private static Palette byMaterial(String material, boolean permanent, Spell spell) {
		return switch (material) {
			case "wool" -> {
				DyeColor c = Effigies.dye(Ritual.partSpell(spell, 0));
				yield p(com.omnispell.compat.Colored.WOOL.pick(c), Blocks.OAK_LOG, Blocks.OAK_FENCE, Blocks.OAK_STAIRS, Blocks.OAK_SLAB, Blocks.LANTERN, Blocks.GLASS, Blocks.OAK_PLANKS, c, c.getSerializedName().replace('_', ' ') + " wool");
			}
			// iron for a conjured keep; for a house that stays, metal comes as deepslate that will not break
			case "iron" -> permanent
					? p(Blocks.REINFORCED_DEEPSLATE, Blocks.COBBLED_DEEPSLATE, Blocks.COBBLED_DEEPSLATE_WALL, Blocks.COBBLED_DEEPSLATE_STAIRS, Blocks.COBBLED_DEEPSLATE_SLAB, Blocks.LANTERN, Blocks.GLASS, Blocks.COBBLED_DEEPSLATE, DyeColor.GRAY, "reinforced deepslate")
					: p(Blocks.IRON_BLOCK, Blocks.POLISHED_DEEPSLATE, Blocks.IRON_BARS, Blocks.DEEPSLATE_TILE_STAIRS, Blocks.DEEPSLATE_TILE_SLAB, Blocks.LANTERN, com.omnispell.compat.Colored.STAINED_GLASS.pick(DyeColor.LIGHT_GRAY), Blocks.DEEPSLATE_TILES, DyeColor.LIGHT_GRAY, "iron");
			case "deepslate" -> permanent
					? p(Blocks.COBBLED_DEEPSLATE, Blocks.DEEPSLATE_BRICKS, Blocks.COBBLED_DEEPSLATE_WALL, Blocks.COBBLED_DEEPSLATE_STAIRS, Blocks.COBBLED_DEEPSLATE_SLAB, Blocks.LANTERN, Blocks.GLASS, Blocks.SPRUCE_PLANKS, DyeColor.GRAY, "cobbled deepslate")
					: p(Blocks.DEEPSLATE_BRICKS, Blocks.DEEPSLATE_TILES, Blocks.DEEPSLATE_BRICK_WALL, Blocks.DEEPSLATE_BRICK_STAIRS, Blocks.DEEPSLATE_BRICK_SLAB, Blocks.LANTERN, com.omnispell.compat.Colored.STAINED_GLASS.pick(DyeColor.GRAY), Blocks.POLISHED_DEEPSLATE, DyeColor.GRAY, "deepslate brick");
			case "wood" -> p(Blocks.OAK_PLANKS, Blocks.OAK_LOG, Blocks.OAK_FENCE, Blocks.OAK_STAIRS, Blocks.OAK_SLAB, Blocks.LANTERN, Blocks.GLASS, Blocks.SPRUCE_PLANKS, DyeColor.BROWN, "oak");
			case "thorn" -> p(Blocks.DARK_OAK_PLANKS, Blocks.DARK_OAK_LOG, Blocks.DARK_OAK_FENCE, Blocks.DARK_OAK_STAIRS, Blocks.DARK_OAK_SLAB, Blocks.LANTERN, Blocks.GLASS, Blocks.SPRUCE_PLANKS, DyeColor.GREEN, "dark oak");
			case "moss", "rot" -> p(Blocks.MOSSY_STONE_BRICKS, Blocks.MOSSY_COBBLESTONE, Blocks.MOSSY_STONE_BRICK_WALL, Blocks.MOSSY_STONE_BRICK_STAIRS, Blocks.MOSSY_STONE_BRICK_SLAB, Blocks.LANTERN, Blocks.GLASS, Blocks.OAK_PLANKS, DyeColor.GREEN, "mossy stone brick");
			case "sandstone" -> p(Blocks.SANDSTONE, Blocks.CUT_SANDSTONE, Blocks.SANDSTONE_WALL, Blocks.SANDSTONE_STAIRS, Blocks.SANDSTONE_SLAB, Blocks.LANTERN, Blocks.GLASS, Blocks.SMOOTH_SANDSTONE, DyeColor.YELLOW, "sandstone");
			case "mud" -> p(Blocks.MUD_BRICKS, Blocks.PACKED_MUD, Blocks.MUD_BRICK_WALL, Blocks.MUD_BRICK_STAIRS, Blocks.MUD_BRICK_SLAB, Blocks.LANTERN, Blocks.GLASS, Blocks.SPRUCE_PLANKS, DyeColor.BROWN, "mud brick");
			case "crystal" -> p(Blocks.AMETHYST_BLOCK, Blocks.CALCITE, Blocks.DIORITE_WALL, Blocks.POLISHED_DIORITE_STAIRS, Blocks.POLISHED_DIORITE_SLAB, Blocks.LANTERN, com.omnispell.compat.Colored.STAINED_GLASS.pick(DyeColor.MAGENTA), Blocks.CALCITE, DyeColor.MAGENTA, "amethyst");
			case "obsidian" -> p(Blocks.OBSIDIAN, Blocks.CRYING_OBSIDIAN, Blocks.POLISHED_BLACKSTONE_BRICK_WALL, Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Blocks.POLISHED_BLACKSTONE_BRICK_SLAB, Blocks.SOUL_LANTERN, com.omnispell.compat.Colored.STAINED_GLASS.pick(DyeColor.PURPLE), Blocks.POLISHED_BLACKSTONE_BRICKS, DyeColor.PURPLE, "obsidian");
			case "amber" -> p(Blocks.HONEYCOMB_BLOCK, Blocks.OAK_LOG, Blocks.OAK_FENCE, Blocks.OAK_STAIRS, Blocks.OAK_SLAB, Blocks.LANTERN, com.omnispell.compat.Colored.STAINED_GLASS.pick(DyeColor.ORANGE), Blocks.OAK_PLANKS, DyeColor.ORANGE, "honeycomb");
			case "ice" -> p(Blocks.PACKED_ICE, Blocks.BLUE_ICE, Blocks.DIORITE_WALL, Blocks.POLISHED_DIORITE_STAIRS, Blocks.POLISHED_DIORITE_SLAB, Blocks.SEA_LANTERN, com.omnispell.compat.Colored.STAINED_GLASS.pick(DyeColor.LIGHT_BLUE), Blocks.SNOW_BLOCK, DyeColor.LIGHT_BLUE, "packed ice");
			case "snow" -> p(Blocks.SNOW_BLOCK, Blocks.PACKED_ICE, Blocks.DIORITE_WALL, Blocks.POLISHED_DIORITE_STAIRS, Blocks.POLISHED_DIORITE_SLAB, Blocks.LANTERN, com.omnispell.compat.Colored.STAINED_GLASS.pick(DyeColor.WHITE), Blocks.SPRUCE_PLANKS, DyeColor.WHITE, "snow");
			case "bone" -> p(Blocks.BONE_BLOCK, Blocks.CALCITE, Blocks.DIORITE_WALL, Blocks.POLISHED_DIORITE_STAIRS, Blocks.POLISHED_DIORITE_SLAB, Blocks.SOUL_LANTERN, Blocks.GLASS, Blocks.CALCITE, DyeColor.WHITE, "bone");
			default -> null;
		};
	}

	private static Palette byElement(String element, boolean permanent) {
		if (permanent) {
			// what stays is plain and cheap: brick, cobble, sandstone, blackstone, planks
			return switch (element == null ? "" : element) {
				case "fire" -> p(Blocks.BRICKS, Blocks.NETHER_BRICKS, Blocks.BRICK_WALL, Blocks.BRICK_STAIRS, Blocks.BRICK_SLAB, Blocks.LANTERN, Blocks.GLASS, Blocks.SPRUCE_PLANKS, DyeColor.RED, "brick");
				case "light" -> p(Blocks.SANDSTONE, Blocks.CUT_SANDSTONE, Blocks.SANDSTONE_WALL, Blocks.SANDSTONE_STAIRS, Blocks.SANDSTONE_SLAB, Blocks.LANTERN, Blocks.GLASS, Blocks.BIRCH_PLANKS, DyeColor.YELLOW, "sandstone");
				case "shadow", "void", "blood" -> p(Blocks.BLACKSTONE, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.BLACKSTONE_WALL, Blocks.BLACKSTONE_STAIRS, Blocks.BLACKSTONE_SLAB, Blocks.SOUL_LANTERN, Blocks.GLASS, Blocks.DARK_OAK_PLANKS, DyeColor.BLACK, "blackstone");
				case "nature", "water" -> p(Blocks.MOSSY_COBBLESTONE, Blocks.OAK_LOG, Blocks.MOSSY_COBBLESTONE_WALL, Blocks.MOSSY_COBBLESTONE_STAIRS, Blocks.MOSSY_COBBLESTONE_SLAB, Blocks.LANTERN, Blocks.GLASS, Blocks.OAK_PLANKS, DyeColor.GREEN, "mossy cobblestone");
				case "ice" -> p(Blocks.PACKED_ICE, Blocks.SPRUCE_LOG, Blocks.SPRUCE_FENCE, Blocks.SPRUCE_STAIRS, Blocks.SPRUCE_SLAB, Blocks.LANTERN, Blocks.GLASS, Blocks.SPRUCE_PLANKS, DyeColor.LIGHT_BLUE, "packed ice");
				case "wind" -> p(Blocks.OAK_PLANKS, Blocks.STRIPPED_OAK_LOG, Blocks.OAK_FENCE, Blocks.OAK_STAIRS, Blocks.OAK_SLAB, Blocks.LANTERN, Blocks.GLASS, Blocks.OAK_PLANKS, DyeColor.WHITE, "oak");
				case "storm" -> p(Blocks.COBBLED_DEEPSLATE, Blocks.DEEPSLATE_BRICKS, Blocks.COBBLED_DEEPSLATE_WALL, Blocks.COBBLED_DEEPSLATE_STAIRS, Blocks.COBBLED_DEEPSLATE_SLAB, Blocks.LANTERN, Blocks.GLASS, Blocks.SPRUCE_PLANKS, DyeColor.CYAN, "cobbled deepslate");
				default -> p(Blocks.COBBLESTONE, Blocks.OAK_LOG, Blocks.COBBLESTONE_WALL, Blocks.COBBLESTONE_STAIRS, Blocks.COBBLESTONE_SLAB, Blocks.LANTERN, Blocks.GLASS, Blocks.OAK_PLANKS, DyeColor.WHITE, "cobblestone");
			};
		}
		return switch (element == null ? "" : element) {
			case "fire" -> p(Blocks.NETHER_BRICKS, Blocks.RED_NETHER_BRICKS, Blocks.NETHER_BRICK_FENCE, Blocks.NETHER_BRICK_STAIRS, Blocks.NETHER_BRICK_SLAB, Blocks.SHROOMLIGHT, com.omnispell.compat.Colored.STAINED_GLASS.pick(DyeColor.ORANGE), Blocks.BLACKSTONE, DyeColor.RED, "nether brick");
			case "ice" -> p(Blocks.PACKED_ICE, Blocks.BLUE_ICE, Blocks.DIORITE_WALL, Blocks.POLISHED_DIORITE_STAIRS, Blocks.POLISHED_DIORITE_SLAB, Blocks.SEA_LANTERN, com.omnispell.compat.Colored.STAINED_GLASS.pick(DyeColor.LIGHT_BLUE), Blocks.SNOW_BLOCK, DyeColor.LIGHT_BLUE, "packed ice");
			case "water" -> p(Blocks.PRISMARINE_BRICKS, Blocks.DARK_PRISMARINE, Blocks.PRISMARINE_WALL, Blocks.PRISMARINE_BRICK_STAIRS, Blocks.PRISMARINE_BRICK_SLAB, Blocks.SEA_LANTERN, com.omnispell.compat.Colored.STAINED_GLASS.pick(DyeColor.CYAN), Blocks.DARK_PRISMARINE, DyeColor.CYAN, "prismarine");
			case "light" -> p(Blocks.QUARTZ_BRICKS, Blocks.CHISELED_QUARTZ_BLOCK, Blocks.END_STONE_BRICK_WALL, Blocks.QUARTZ_STAIRS, Blocks.QUARTZ_SLAB, Blocks.LANTERN, com.omnispell.compat.Colored.STAINED_GLASS.pick(DyeColor.YELLOW), Blocks.QUARTZ_BLOCK, DyeColor.YELLOW, "quartz");
			case "shadow" -> p(Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.GILDED_BLACKSTONE, Blocks.POLISHED_BLACKSTONE_BRICK_WALL, Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Blocks.POLISHED_BLACKSTONE_BRICK_SLAB, Blocks.SOUL_LANTERN, com.omnispell.compat.Colored.STAINED_GLASS.pick(DyeColor.BLACK), Blocks.BLACKSTONE, DyeColor.BLACK, "blackstone");
			case "void" -> p(Blocks.PURPUR_BLOCK, Blocks.PURPUR_PILLAR, Blocks.END_STONE_BRICK_WALL, Blocks.PURPUR_STAIRS, Blocks.PURPUR_SLAB, Blocks.END_ROD, com.omnispell.compat.Colored.STAINED_GLASS.pick(DyeColor.PURPLE), Blocks.END_STONE_BRICKS, DyeColor.PURPLE, "purpur");
			case "blood" -> p(Blocks.RED_NETHER_BRICKS, Blocks.NETHER_BRICKS, Blocks.RED_NETHER_BRICK_WALL, Blocks.RED_NETHER_BRICK_STAIRS, Blocks.RED_NETHER_BRICK_SLAB, Blocks.LANTERN, com.omnispell.compat.Colored.STAINED_GLASS.pick(DyeColor.RED), Blocks.NETHER_BRICKS, DyeColor.RED, "red nether brick");
			case "nature" -> p(Blocks.MOSSY_STONE_BRICKS, Blocks.OAK_LOG, Blocks.MOSSY_STONE_BRICK_WALL, Blocks.MOSSY_STONE_BRICK_STAIRS, Blocks.MOSSY_STONE_BRICK_SLAB, Blocks.LANTERN, com.omnispell.compat.Colored.STAINED_GLASS.pick(DyeColor.GREEN), Blocks.MOSS_BLOCK, DyeColor.GREEN, "mossy stone brick");
			case "wind" -> p(Blocks.CALCITE, Blocks.SMOOTH_QUARTZ, Blocks.DIORITE_WALL, Blocks.POLISHED_DIORITE_STAIRS, Blocks.POLISHED_DIORITE_SLAB, Blocks.LANTERN, com.omnispell.compat.Colored.STAINED_GLASS.pick(DyeColor.WHITE), Blocks.POLISHED_DIORITE, DyeColor.WHITE, "calcite");
			case "storm" -> p(Blocks.DEEPSLATE_TILES, Blocks.POLISHED_DEEPSLATE, Blocks.DEEPSLATE_TILE_WALL, Blocks.DEEPSLATE_TILE_STAIRS, Blocks.DEEPSLATE_TILE_SLAB, Blocks.SEA_LANTERN, com.omnispell.compat.Colored.STAINED_GLASS.pick(DyeColor.LIGHT_BLUE), Blocks.POLISHED_DEEPSLATE, DyeColor.CYAN, "deepslate tile");
			case "arcane" -> p(Blocks.AMETHYST_BLOCK, Blocks.PURPUR_PILLAR, Blocks.DEEPSLATE_TILE_WALL, Blocks.PURPUR_STAIRS, Blocks.PURPUR_SLAB, Blocks.LANTERN, com.omnispell.compat.Colored.STAINED_GLASS.pick(DyeColor.MAGENTA), Blocks.PURPUR_BLOCK, DyeColor.MAGENTA, "amethyst");
			default -> p(Blocks.STONE_BRICKS, Blocks.CHISELED_STONE_BRICKS, Blocks.STONE_BRICK_WALL, Blocks.STONE_BRICK_STAIRS, Blocks.STONE_BRICK_SLAB, Blocks.LANTERN, Blocks.GLASS, Blocks.POLISHED_ANDESITE, DyeColor.WHITE, "stone brick");
		};
	}

	/** What the book says a ritual's building is made of. */
	public static String materialLabel(Spell spell) {
		return palette(spell, "exploration".equals(Ritual.kind(spell))).name();
	}

	/** The palette's gate: an accent element (fire for a nether-brick gate) gives the gate and trim its own stuff. */
	private static Palette accentPalette(Spell spell, boolean permanent) {
		String accent = spell.ritual == null ? null : spell.ritual.accent;
		return accent == null ? null : byElement(accent, permanent);
	}

	static Block glassFor(Spell spell) {
		BlockState w = palette(spell, false).window();
		return w.getBlock() == Blocks.GLASS ? com.omnispell.compat.Colored.STAINED_GLASS.pick(DyeColor.LIGHT_GRAY) : w.getBlock();
	}

	/** Whether a block turns to glass as a conjured building fades: the walls do; lights, levers, ladders and the like do not. */
	static boolean turnsToGlass(BlockState s) {
		Block b = s.getBlock();
		if (!s.getFluidState().isEmpty() || s.isAir()) return false;
		if (b instanceof LanternBlock || b instanceof LeverBlock || b instanceof LadderBlock || b instanceof TrapDoorBlock || b instanceof DoorBlock || b instanceof FenceGateBlock) return false;
		if (b instanceof CrossCollisionBlock || b instanceof WallBlock || b instanceof SaplingBlock || b instanceof SweetBerryBushBlock || b instanceof PointedDripstoneBlock) return false;
		if (s.is(BlockTags.LEAVES) || s.is(BlockTags.LOGS) || b == Blocks.POWDER_SNOW || b == Blocks.MAGMA_BLOCK || b == Blocks.END_ROD) return false;
		return s.isSolidRender(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO);
	}

	// ------------------------------------------------------------------ the site

	/** Where a ritual built: its middle, how far it reaches, the ring around it where traps go, and the way in. */
	public static final class Site {
		final Vec3 middle;
		final double reach;
		final BlockPos origin;
		final Direction f, s;
		final String shape; // "square", "circle" or "none"
		final int ring;     // the distance of the trap ring from the middle
		final Set<Long> gateway = new HashSet<>();

		Site(BlockPos origin, Direction f, double reach, String shape, int ring) {
			this.origin = origin;
			this.f = f;
			this.s = f.getClockWise();
			this.middle = Vec3.atBottomCenterOf(origin);
			this.reach = reach;
			this.shape = shape;
			this.ring = ring;
		}

		BlockPos at(int x, int y, int z) {
			return origin.offset(s.getStepX() * x + f.getStepX() * z, y, s.getStepZ() * x + f.getStepZ() * z);
		}
	}

	/** A conjured gate: bars that a lever on either side lifts and lowers. */
	private static final class Gate {
		final RitualCast.Standing st;
		final List<BlockPos> levers = new ArrayList<>();
		final Map<BlockPos, BlockState> bars = new LinkedHashMap<>();
		boolean open;

		Gate(RitualCast.Standing st) {
			this.st = st;
		}
	}

	private static final List<Gate> GATES = new ArrayList<>();

	/** A ritual is over: its gates are no longer anyone's to work. */
	static void forgetGates(RitualCast.Standing st) {
		GATES.removeIf(g -> g.st == st);
	}

	static void clear() {
		GATES.clear();
	}

	/** Every tick: a gate opens while either of its levers is thrown, and closes again when both are back. */
	public static void tickGates() {
		if (GATES.isEmpty()) return;
		GATES.removeIf(g -> g.st.left() <= 0);
		for (Gate g : GATES) {
			ServerLevel level = g.st.level;
			boolean thrown = false;
			for (BlockPos lever : g.levers) {
				BlockState s = level.getBlockState(lever);
				if (s.getBlock() instanceof LeverBlock && s.getValue(LeverBlock.POWERED)) thrown = true;
			}
			if (thrown == g.open) continue;
			g.open = thrown;
			for (Map.Entry<BlockPos, BlockState> bar : g.bars.entrySet()) {
				BlockState here = level.getBlockState(bar.getKey());
				if (thrown && here.is(bar.getValue().getBlock())) level.setBlock(bar.getKey(), Blocks.AIR.defaultBlockState(), 2);
				else if (!thrown && here.isAir()) level.setBlock(bar.getKey(), Block.updateFromNeighbourShapes(bar.getValue(), level, bar.getKey()), 2);
			}
			BlockPos first = g.bars.keySet().iterator().next();
			level.playSound(null, first, thrown ? SoundEvents.IRON_DOOR_OPEN : SoundEvents.IRON_DOOR_CLOSE, SoundSource.BLOCKS, 1.0f, 0.6f);
			level.sendParticles(ParticleTypes.CLOUD, first.getX() + 0.5, first.getY() + 1, first.getZ() + 0.5, 8, 0.8, 0.6, 0.3, 0.01);
		}
	}

	// ------------------------------------------------------------------ the mason

	/** Lays out a building, then raises it course by course; a conjured one remembers every block, to undo it later. */
	private static final class Mason {
		final RitualWorks.Ctx c;
		final ServerLevel level;
		final boolean permanent;
		final Map<BlockPos, BlockState> plan = new LinkedHashMap<>();
		final Set<BlockPos> force = new HashSet<>(); // may replace the land itself (moats, foundations, digging)
		final List<AABB> friends = new ArrayList<>();
		final List<BlockPos> drops = new ArrayList<>();
		final com.omnispell.boss.Lairs.Guard lairs;
		boolean topDown; // a lake is emptied from the top, or the water above pours into what was drained below

		Mason(RitualWorks.Ctx c) {
			this.c = c;
			this.level = c.level;
			this.permanent = c.permanent();
			this.lairs = new com.omnispell.boss.Lairs.Guard(level);
			for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, c.player.getBoundingBox().inflate(48), e -> e == c.player || Defenses.ally(c.player, e))) friends.add(e.getBoundingBox());
		}

		void put(BlockPos pos, BlockState s) {
			plan.put(pos.immutable(), s);
		}

		void dig(BlockPos pos) {
			plan.put(pos.immutable(), Blocks.AIR.defaultBlockState());
			force.add(pos.immutable());
		}

		void ground(BlockPos pos, BlockState s) {
			plan.put(pos.immutable(), s);
			force.add(pos.immutable());
		}

		boolean mayReplace(BlockPos pos, BlockState here, boolean forced) {
			if (here.hasBlockEntity()) return false;
			if (!here.isAir() && lairs.tierNeeded(pos) > 0) return false; // a sealed lair stays sealed
			float hardness = here.getDestroySpeed(level, pos);
			if (hardness < 0 || (Masonry.isConjured(level, pos) && !permanent)) return false;
			if (here.canBeReplaced() || here.is(BlockTags.LEAVES) || here.is(BlockTags.LOGS) || here.is(BlockTags.FLOWERS) || here.getBlock() == Blocks.SNOW || here.getBlock() == Blocks.POWDER_SNOW) return true;
			if (!forced) return false;
			return hardness <= 30 && level.mayInteract(c.player, pos);
		}

		/**
		 * Is the place already taken? The share of the plan where something built stands already (not the land itself:
		 * stone, earth, sand, trees and plants never count, so rough ground and a wood are fine). Over 15% and it will
		 * not be raised, so no one can conjure a keep through the middle of someone's house or a bastion.
		 */
		double crowding() {
			if (plan.isEmpty()) return 0;
			int taken = 0;
			for (Map.Entry<BlockPos, BlockState> e : plan.entrySet()) {
				BlockState here = level.getBlockState(e.getKey());
				if (here.isAir() || here.canBeReplaced() || !here.getFluidState().isEmpty() || natural(here)) continue;
				if (Masonry.isConjured(level, e.getKey())) continue; // its own earlier work, or another spell's that will fade
				taken++;
			}
			return taken / (double) plan.size();
		}

		/** Raises the plan from the bottom up over a second or two. */
		void raise(int ticks) {
			List<Map.Entry<BlockPos, BlockState>> order = new ArrayList<>(plan.entrySet());
			order.sort((a, b) -> topDown ? Integer.compare(b.getKey().getY(), a.getKey().getY()) : Integer.compare(a.getKey().getY(), b.getKey().getY()));
			int batches = Math.max(1, ticks / 2);
			int per = Math.max(1, (order.size() + batches - 1) / batches);
			List<BlockPos> joins = new ArrayList<>();
			for (int i = 0; i < order.size(); i += per) {
				List<Map.Entry<BlockPos, BlockState>> batch = order.subList(i, Math.min(order.size(), i + per));
				int delay = (i / per) * 2;
				Runnable work = () -> {
					if (!permanent && !RitualCast.isStanding(c.st)) return; // it ended while it was still rising
					for (Map.Entry<BlockPos, BlockState> e : batch) {
						if (set(e.getKey(), e.getValue())) {
							Block b = e.getValue().getBlock();
							if (b instanceof WallBlock || b instanceof CrossCollisionBlock || b instanceof StairBlock) joins.add(e.getKey());
						}
					}
				};
				if (delay == 0) work.run();
				else Tasks.later(delay, work);
			}
			int last = ((order.size() + per - 1) / per) * 2 + 1;
			Tasks.later(last, () -> {
				for (BlockPos pos : joins) {
					BlockState now = level.getBlockState(pos);
					BlockState joined = Block.updateFromNeighbourShapes(now, level, pos);
					if (joined != now) level.setBlock(pos, joined, 2);
				}
				if (!drops.isEmpty()) gather();
			});
		}

		boolean set(BlockPos pos, BlockState s) {
			BlockState here = level.getBlockState(pos);
			if (here == s) return false;
			boolean forced = force.contains(pos);
			if (!mayReplace(pos, here, forced)) return false;
			AABB box = new AABB(pos);
			if (!s.isAir() && !s.getCollisionShape(level, pos).isEmpty()) {
				for (AABB friend : friends) if (friend.intersects(box)) return false; // never built into a friend
				// nor into one who has moved (or blinked) into its way while it rises
				if (!level.getEntitiesOfClass(LivingEntity.class, box, e -> e == c.player || Defenses.ally(c.player, e)).isEmpty()) return false;
			}
			if (permanent) {
				if (!here.isAir() && !here.canBeReplaced() && here.getFluidState().isEmpty()) {
					level.destroyBlock(pos, true, c.player); // what is dug out to build is yours
					drops.add(pos);
				}
				level.setBlock(pos, s, 2);
			} else {
				RitualCast.placed(c.st, pos, here, s);
				level.setBlock(pos, s, 2);
			}
			if (!s.isAir() && !s.getCollisionShape(level, pos).isEmpty()) {
				for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box, LivingEntity::isAlive)) Masonry.liftOnto(level, e);
			}
			if (level.getRandom().nextInt(12) == 0) level.sendParticles(ParticleTypes.ENCHANT, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, 2, 0.3, 0.3, 0.3, 0.3);
			return true;
		}

		/** What a permanent working dug out is brought to its caster's feet. */
		void gather() {
			BlockPos first = drops.get(0);
			AABB area = new AABB(first).inflate(40);
			for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, area, i -> i.getAge() < 200)) {
				item.teleportTo(c.player.getX(), c.player.getY() + 0.5, c.player.getZ());
				item.setNoPickUpDelay();
			}
		}
	}

	/** The land itself, as the world made it: stone, earth, sand, ice, ores, trees and growing things. */
	static boolean natural(BlockState s) {
		if (s.is(BlockTags.DIRT) || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.BASE_STONE_NETHER) || s.is(BlockTags.SAND) || s.is(BlockTags.SNOW)
				|| s.is(BlockTags.ICE) || s.is(BlockTags.TERRACOTTA) || s.is(BlockTags.LEAVES) || s.is(BlockTags.LOGS) || s.is(BlockTags.FLOWERS) || s.is(BlockTags.SAPLINGS)) return true;
		String path = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
		if (path.endsWith("_ore") || path.contains("mushroom") || path.contains("amethyst") || path.contains("dripstone") || path.contains("coral") || path.contains("vine")) return true;
		return switch (path) {
			case "gravel", "clay", "end_stone", "soul_sand", "soul_soil", "magma_block", "obsidian", "crying_obsidian", "mud", "packed_mud", "calcite", "bedrock",
					"cactus", "bamboo", "sugar_cane", "moss_block", "pale_moss_block", "glow_lichen", "powder_snow", "sculk", "sculk_vein", "ancient_debris",
					"nether_wart_block", "warped_wart_block", "shroomlight", "sponge", "wet_sponge", "prismarine", "sea_lantern" -> true;
			default -> false;
		};
	}

	/** The top of the land at a column: the first block a builder can stand on. */
	private static int groundY(ServerLevel level, BlockPos column) {
		BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column);
		int y = top.getY() - 1;
		while (y > column.getY() - 24) {
			BlockState s = level.getBlockState(new BlockPos(column.getX(), y, column.getZ()));
			if (!s.is(BlockTags.LOGS) && !s.canBeReplaced() && s.getFluidState().isEmpty()) break;
			if (!s.getFluidState().isEmpty()) break; // build on the water's face
			y--;
		}
		return y;
	}

	private static <T extends Comparable<T>, V extends T> BlockState with(BlockState s, net.minecraft.world.level.block.state.properties.Property<T> prop, V value) {
		return s.hasProperty(prop) ? s.setValue(prop, value) : s;
	}

	// ------------------------------------------------------------------ the buildings

	static Site build(RitualWorks.Ctx c, String w) {
		Mason m = new Mason(c);
		Palette pal = palette(c.spell, m.permanent);
		boolean wider = Ritual.hasLayer(c.spell, "amplify", "wider") || c.spell.hasCharge("Maxima");
		Site site = switch (w) {
			case "keep" -> keep(c, m, pal, wider);
			case "rampart" -> rampart(c, m, pal, wider);
			case "tower" -> tower(c, m, pal, wider);
			case "bridge" -> bridge(c, m, pal, wider);
			case "grove" -> grove(c, m, wider);
			case "house" -> house(c, m, pal);
			case "tunnel" -> tunnel(c, m, pal, wider);
			case "stairway" -> stairway(c, m, pal, wider);
			case "wall" -> wall(c, m, pal, wider);
			case "clearing" -> clearing(c, m, wider);
			case "drain" -> drain(c, m, pal);
			default -> null;
		};
		if (!w.equals("drain") && m.crowding() > 0.15) {
			c.noRoom = true;
			GATES.removeIf(g -> g.st == c.st); // a gate laid out for it goes too
			return null;
		}
		m.raise(m.permanent ? 30 : 40);
		c.level.playSound(null, BlockPos.containing(c.at), SoundEvents.STONE_PLACE, SoundSource.PLAYERS, 1.5f, 0.6f);
		c.level.playSound(null, BlockPos.containing(c.at), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 1.0f, 0.7f);
		return site;
	}

	static void complete(RitualWorks.Ctx c) {
	}

	/**
	 * Where a keep or rampart stands: on the land under its walls, not wherever its caster happens to be (on a
	 * platform, mid-leap, up a tree). The ground along its ring is read and the most usual height taken; a caster
	 * left up in the air is let down gently into the courtyard.
	 */
	private static BlockPos landUnder(RitualWorks.Ctx c, BlockPos centre, int r, boolean square) {
		List<Integer> heights = new ArrayList<>();
		for (int i = 0; i < 48; i++) {
			double a = i * Math.PI * 2 / 48;
			double k = square ? r / Math.max(Math.abs(Math.cos(a)), Math.abs(Math.sin(a))) : r;
			BlockPos col = centre.offset((int) Math.round(Math.cos(a) * Math.min(k, r * 1.5)), 0, (int) Math.round(Math.sin(a) * Math.min(k, r * 1.5)));
			heights.add(groundY(c.level, col.atY(centre.getY() + 1)) + 1);
		}
		heights.sort(null);
		int land = heights.get(heights.size() / 2);
		if (land > centre.getY()) land = centre.getY(); // a caster down in a hollow keeps it at their feet
		if (centre.getY() - land > 2) c.player.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.SLOW_FALLING, 160, 0, true, false, true));
		return centre.atY(land);
	}

	private static Site keep(RitualWorks.Ctx c, Mason m, Palette pal, boolean wider) {
		int R = wider ? 12 : 9;
		BlockPos origin = landUnder(c, BlockPos.containing(c.player.position()), R, true);
		Site site = new Site(origin, c.facing, R + 1, "square", R + 2);
		int base = origin.getY();
		Palette gate = accentPalette(c.spell, false);
		BlockState bars = gate != null ? gate.rail() : pal.rail();
		// the curtain wall: an outer face with battlements, and an inner course to walk along
		for (int x = -R; x <= R; x++) for (int z = -R; z <= R; z++) {
			int ring = Math.max(Math.abs(x), Math.abs(z));
			if (ring != R && ring != R - 1) continue;
			if (Math.abs(x) >= R - 2 && Math.abs(z) >= R - 2) continue; // the corner towers stand here
			BlockPos col = site.at(x, 0, z);
			int from = Math.max(base - 12, Math.min(base - 1, groundY(c.level, col) + 1));
			int top = ring == R ? base + 6 : base + 5;
			boolean gateway = z == R - (ring == R ? 0 : 1) && Math.abs(x) <= 1 && ring >= R - 1 && Math.abs(z) >= Math.abs(x);
			for (int y = from; y <= top; y++) {
				if (gateway && y >= base && y <= base + 3) {
					if (ring == R && y <= base + 2) {
						BlockPos bar = site.at(x, y - base, z);
						m.put(bar, bars);
					} else if (y == base + 3 && ring == R) {
						m.put(site.at(x, y - base, z), gate != null ? gate.trim() : pal.trim());
					} else {
						m.dig(site.at(x, y - base, z).atY(y));
					}
					continue;
				}
				BlockPos at = new BlockPos(col.getX(), y, col.getZ());
				m.put(at, ring == R && y == base + 6 ? pal.trim() : pal.wall());
				if (y < base) m.force.add(at);
			}
			if (ring == R && (x + z) % 2 == 0) m.put(site.at(x, 7, z), pal.wall()); // battlements
			if (ring == R && (Math.abs(x) % 6 == 3 || Math.abs(z) % 6 == 3) && (x + z) % 2 == 0) m.put(site.at(x, 8, z), pal.light());
		}
		// four corner towers, taller than the wall, with a floor at the walk and a ladder to the top
		for (int cx : new int[]{-R + 1, R - 1}) for (int cz : new int[]{-R + 1, R - 1}) {
			for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
				int x = cx + dx, z = cz + dz;
				boolean shell = Math.abs(dx) == 2 || Math.abs(dz) == 2;
				BlockPos col = site.at(x, 0, z);
				int from = Math.max(base - 12, Math.min(base - 1, groundY(c.level, col) + 1));
				for (int y = from; y <= base + 10; y++) {
					BlockPos at = new BlockPos(col.getX(), y, col.getZ());
					if (shell) {
						boolean door = y >= base + 6 && y <= base + 7 && ((dx == 0 && Math.abs(dz) == 2 && Integer.signum(dz) != Integer.signum(cz)) || (dz == 0 && Math.abs(dx) == 2 && Integer.signum(dx) != Integer.signum(cx)));
						boolean slit = (y == base + 3 || y == base + 8) && (dx == 0 || dz == 0);
						if (door) m.dig(at);
						else if (slit) m.put(at, pal.window());
						else m.put(at, (Math.abs(dx) == 2 && Math.abs(dz) == 2) ? pal.trim() : pal.wall());
					} else if (y == base + 5 || y == base + 10 || y < base) {
						m.put(at, dx == 0 && dz == 0 && y == base + 5 ? Blocks.AIR.defaultBlockState() : pal.floor());
						if (y < base) m.force.add(at);
					} else {
						m.dig(at);
					}
				}
				if (shell && (dx + dz) % 2 == 0) m.put(site.at(x, 11, z), pal.wall());
			}
			// a ladder up the tower's inside, from the walk to its roof
			Direction toWall = c.facing;
			for (int y = 1; y <= 10; y++) {
				BlockPos rung = site.at(cx, y, cz);
				if (y == 10) m.put(rung, Blocks.AIR.defaultBlockState());
				m.put(rung, y == 10 ? Blocks.AIR.defaultBlockState() : with(Blocks.LADDER.defaultBlockState(), LadderBlock.FACING, toWall));
			}
			m.put(site.at(cx, 0, cz), pal.floor());
			m.put(site.at(cx, 0, cz).relative(c.facing.getOpposite()), pal.wall());
			for (int y = 1; y <= 10; y++) m.put(site.at(cx, y, cz).relative(c.facing.getOpposite()), pal.wall());
			// its flag
			m.put(site.at(cx, 11, cz), pal.rail());
			m.put(site.at(cx, 12, cz), pal.rail());
			m.put(site.at(cx, 13, cz), pal.rail());
			m.put(site.at(cx, 13, cz).relative(c.facing.getClockWise()), com.omnispell.compat.Colored.WOOL.pick(pal.flag()).defaultBlockState());
			m.put(site.at(cx, 12, cz).relative(c.facing.getClockWise()), com.omnispell.compat.Colored.WOOL.pick(pal.flag()).defaultBlockState());
			m.put(site.at(cx, 6, cz).relative(c.facing), pal.light());
		}
		// ladders up to the walk, either side of the gate and on the far wall
		for (int x : new int[]{-3, 3}) {
			for (int y = 0; y <= 5; y++) m.put(site.at(x, y, R - 2), with(Blocks.LADDER.defaultBlockState(), LadderBlock.FACING, c.facing.getOpposite()));
		}
		for (int y = 0; y <= 5; y++) m.put(site.at(0, y, -R + 2), with(Blocks.LADDER.defaultBlockState(), LadderBlock.FACING, c.facing));
		// lamp posts in the courtyard
		for (int x : new int[]{-(R - 4), R - 4}) for (int z : new int[]{-(R - 4), R - 4}) {
			m.put(site.at(x, 0, z), pal.rail());
			m.put(site.at(x, 1, z), pal.rail());
			m.put(site.at(x, 2, z), pal.light());
		}
		gate(c, m, site, R, bars);
		return site;
	}

	/** The gate's levers: one inside, one out. Thrown, the bars go up; thrown back, they come down. */
	private static void gate(RitualWorks.Ctx c, Mason m, Site site, int R, BlockState bars) {
		if (m.permanent) return;
		Gate g = new Gate(c.st);
		for (int x = -1; x <= 1; x++) for (int y = 0; y <= 2; y++) g.bars.put(site.at(x, y, R), bars);
		BlockState lever = Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.WALL);
		BlockPos inside = site.at(2, 1, R - 2);
		BlockPos outside = site.at(2, 1, R + 1);
		m.put(inside, lever.setValue(LeverBlock.FACING, c.facing.getOpposite()));
		m.put(outside, lever.setValue(LeverBlock.FACING, c.facing));
		g.levers.add(inside);
		g.levers.add(outside);
		GATES.add(g);
		for (int x = -1; x <= 1; x++) for (int z = R + 1; z <= R + 4; z++) site.gateway.add(key(site.at(x, 0, z)));
	}

	private static long key(BlockPos p) {
		return BlockPos.asLong(p.getX(), 0, p.getZ());
	}

	private static Site rampart(RitualWorks.Ctx c, Mason m, Palette pal, boolean wider) {
		int R = wider ? 15 : 12;
		BlockPos origin = landUnder(c, BlockPos.containing(c.player.position()), R, false);
		Site site = new Site(origin, c.facing, R + 1, "circle", R + 2);
		int base = origin.getY();
		Palette gate = accentPalette(c.spell, false);
		BlockState bars = gate != null ? gate.rail() : pal.rail();
		for (int x = -R - 1; x <= R + 1; x++) for (int z = -R - 1; z <= R + 1; z++) {
			double r = Math.sqrt(x * x + z * z);
			if (r < R - 1.5 || r >= R + 0.5) continue;
			boolean outer = r >= R - 0.5;
			BlockPos col = site.at(x, 0, z);
			int from = Math.max(base - 12, Math.min(base - 1, groundY(c.level, col) + 1));
			int top = outer ? base + 4 : base + 3;
			boolean gateway = z > 0 && Math.abs(x) <= 1;
			for (int y = from; y <= top; y++) {
				BlockPos at = new BlockPos(col.getX(), y, col.getZ());
				if (gateway && y >= base && y <= base + 2) {
					if (outer) m.put(at, bars);
					else m.dig(at);
					continue;
				}
				m.put(at, pal.wall());
				if (y < base) m.force.add(at);
			}
			if (outer && (x + z) % 2 == 0) m.put(site.at(x, 5, z), pal.wall());
			if (outer && (x * 7 + z * 3) % 23 == 0) m.put(site.at(x, 6, z), pal.light());
		}
		if (!m.permanent) {
			Gate g = new Gate(c.st);
			for (int x = -1; x <= 1; x++) for (int z = R - 1; z <= R + 1; z++) {
				double r = Math.sqrt(x * x + z * z);
				if (r >= R - 0.5 && r < R + 0.5) for (int y = 0; y <= 2; y++) g.bars.put(site.at(x, y, z), bars);
			}
			BlockState lever = Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.WALL);
			BlockPos inside = site.at(2, 1, R - 2), outside = site.at(2, 1, R + 1);
			m.put(site.at(2, 1, R - 1), pal.wall());
			m.put(site.at(2, 1, R), pal.wall());
			m.put(inside, lever.setValue(LeverBlock.FACING, c.facing.getOpposite()));
			m.put(outside, lever.setValue(LeverBlock.FACING, c.facing));
			g.levers.add(inside);
			g.levers.add(outside);
			GATES.add(g);
		}
		for (int x = -1; x <= 1; x++) for (int z = R; z <= R + 5; z++) site.gateway.add(key(site.at(x, 0, z)));
		return site;
	}

	private static Site tower(RitualWorks.Ctx c, Mason m, Palette pal, boolean wider) {
		boolean grand = !m.permanent;
		int r = grand ? (wider ? 5 : 4) : 3;
		int height = grand ? (wider ? 24 : 19) : 12;
		BlockPos aim = BlockPos.containing(c.at);
		Vec3 toCaster = c.player.position().subtract(c.at).multiply(1, 0, 1);
		Direction front = toCaster.lengthSqr() < 0.01 ? c.facing.getOpposite() : Direction.getNearest(toCaster.x, 0, toCaster.z);
		int base = groundY(c.level, aim) + 1;
		BlockPos origin = aim.atY(base);
		Site site = new Site(origin, front.getOpposite(), r + 1, "circle", r + 3);
		for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
			double d = Math.sqrt(x * x + z * z);
			if (d > r + 0.5) continue;
			boolean shell = d > r - 0.5;
			BlockPos col = origin.offset(x, 0, z);
			int from = Math.max(base - 12, Math.min(base - 1, groundY(c.level, col) + 1));
			for (int y = from; y < base + height; y++) {
				BlockPos at = new BlockPos(col.getX(), y, col.getZ());
				int level = y - base;
				boolean floor = level == -1 || (level > 0 && level % 6 == 0);
				if (shell) {
					boolean window = level % 6 == 3 && (x == 0 || z == 0);
					m.put(at, window ? pal.window() : (level % 6 == 5 && grand ? pal.trim() : pal.wall()));
				} else if (floor) {
					m.put(at, pal.floor());
				} else {
					m.dig(at);
				}
				if (y < base) m.force.add(at);
			}
			if (shell && (x + z) % 2 == 0) m.put(origin.offset(x, height, z), pal.wall());
			if (!shell) m.put(origin.offset(x, height - 1, z), pal.floor());
		}
		// the door, facing the caster
		BlockPos door = origin.relative(front, r);
		m.put(door, doorState(pal, front.getOpposite(), DoubleBlockHalf.LOWER, m.permanent));
		m.put(door.above(), doorState(pal, front.getOpposite(), DoubleBlockHalf.UPPER, m.permanent));
		// a ladder up the far side, through a hole in each floor
		Direction back = front.getOpposite();
		BlockPos ladderCol = origin.relative(back, r - 1);
		for (int y = 0; y < height; y++) {
			m.put(ladderCol.above(y), with(Blocks.LADDER.defaultBlockState(), LadderBlock.FACING, front));
		}
		// lights on each floor, and one at the top
		for (int y = 0; y + 6 <= height - 1; y += 6) m.put(origin.above(y + 5).relative(front.getClockWise(), r - 1), with(pal.light(), LanternBlock.HANGING, true));
		m.put(origin.above(height), pal.rail());
		m.put(origin.above(height + 1), pal.light());
		if (grand) {
			m.put(origin.above(height).relative(front, r - 1), pal.rail());
			m.put(origin.above(height + 1).relative(front, r - 1), pal.rail());
			m.put(origin.above(height + 2).relative(front, r - 1), pal.rail());
			m.put(origin.above(height + 2).relative(front, r - 1).relative(front.getClockWise()), com.omnispell.compat.Colored.WOOL.pick(pal.flag()).defaultBlockState());
			m.put(origin.above(height + 1).relative(front, r - 1).relative(front.getClockWise()), com.omnispell.compat.Colored.WOOL.pick(pal.flag()).defaultBlockState());
		}
		return site;
	}

	private static BlockState doorState(Palette pal, Direction facing, DoubleBlockHalf half, boolean permanent) {
		Block door = pal.name().contains("dark oak") ? Blocks.DARK_OAK_DOOR : pal.name().contains("nether") || pal.name().contains("blackstone") ? Blocks.CRIMSON_DOOR : Blocks.OAK_DOOR;
		if (!permanent && pal.name().equals("iron")) door = Blocks.IRON_DOOR;
		return door.defaultBlockState().setValue(DoorBlock.FACING, facing).setValue(DoorBlock.HALF, half);
	}

	private static Site bridge(RitualWorks.Ctx c, Mason m, Palette pal, boolean wider) {
		Direction f = c.facing;
		BlockPos start = BlockPos.containing(c.player.position()).below();
		int half = wider ? 2 : 1;
		int length = 40;
		int solidRun = 0;
		boolean gap = false;
		for (int k = 1; k <= 40; k++) {
			BlockPos at = start.relative(f, k);
			boolean solid = !c.level.getBlockState(at).canBeReplaced() && c.level.getBlockState(at).getFluidState().isEmpty();
			if (!solid) gap = true;
			solidRun = solid ? solidRun + 1 : 0;
			if (gap && solidRun >= 2 && k > 4) {
				length = k;
				break;
			}
		}
		if (!gap) length = 14;
		Site site = new Site(start.above(), f, length / 2.0, "none", 0);
		Direction s = f.getClockWise();
		for (int k = 1; k <= length; k++) {
			BlockPos mid = start.relative(f, k);
			for (int x = -half; x <= half; x++) m.put(mid.relative(s, x), x == 0 && !m.permanent ? pal.trim() : pal.floor());
			for (int side : new int[]{-half - 1, half + 1}) {
				BlockPos rail = mid.relative(s, side);
				m.put(rail, pal.wall());
				m.put(rail.above(), pal.rail());
				if (k % 6 == 0) m.put(rail.above(2), pal.light());
			}
			if (k % 8 == 4) { // piers down to the ground or the water
				for (int side : new int[]{-half, half}) {
					BlockPos pier = mid.relative(s, side).below();
					for (int d = 0; d < 24; d++) {
						BlockState here = c.level.getBlockState(pier.below(d));
						if (!here.canBeReplaced() && here.getFluidState().isEmpty()) break;
						m.put(pier.below(d), pal.wall());
					}
				}
			}
		}
		return site;
	}

	private static Site grove(RitualWorks.Ctx c, Mason m, boolean wider) {
		int count = wider ? 11 : 7;
		int radius = wider ? 14 : 11;
		BlockPos origin = BlockPos.containing(c.at);
		Site site = new Site(origin, c.facing, radius, "none", 0);
		Block sapling = switch (Ritual.element(c.spell)) {
			case "ice", "stone", "storm" -> Blocks.SPRUCE_SAPLING;
			case "fire" -> Blocks.ACACIA_SAPLING;
			case "shadow", "void", "blood" -> Blocks.DARK_OAK_SAPLING;
			case "light" -> Blocks.CHERRY_SAPLING;
			case "wind" -> Blocks.BIRCH_SAPLING;
			default -> Blocks.OAK_SAPLING;
		};
		boolean mega = sapling == Blocks.DARK_OAK_SAPLING || (!m.permanent && sapling == Blocks.SPRUCE_SAPLING);
		net.minecraft.util.RandomSource random = c.level.getRandom();
		int planted = 0;
		for (int i = 0; i < count * 4 && planted < count; i++) {
			double a = random.nextDouble() * Math.PI * 2, d = 3 + random.nextDouble() * (radius - 3);
			BlockPos col = origin.offset((int) Math.round(Math.cos(a) * d), 0, (int) Math.round(Math.sin(a) * d));
			int y = groundY(c.level, col);
			BlockPos soil = col.atY(y);
			if (!c.level.getBlockState(soil).getFluidState().isEmpty()) continue;
			if (c.player.blockPosition().distManhattan(soil) < 3) continue;
			grow(c, soil, sapling, mega);
			planted++;
		}
		return site;
	}

	/** Grows one tree at once from the soil up; a conjured tree's every block is remembered, so it can go again. */
	private static void grow(RitualWorks.Ctx c, BlockPos soil, Block sapling, boolean mega) {
		ServerLevel level = c.level;
		Map<BlockPos, BlockState> before = new java.util.HashMap<>();
		if (!c.permanent()) {
			for (BlockPos p : BlockPos.betweenClosed(soil.offset(-7, -1, -7), soil.offset(8, 32, 8))) before.put(p.immutable(), level.getBlockState(p));
		}
		List<BlockPos> spots = mega ? List.of(soil.above(), soil.above().east(), soil.above().south(), soil.above().east().south()) : List.of(soil.above());
		for (BlockPos spot : spots) {
			BlockPos under = spot.below();
			if (!level.getBlockState(under).is(BlockTags.DIRT)) level.setBlock(under, Blocks.GRASS_BLOCK.defaultBlockState(), 2);
			if (level.getBlockState(spot).canBeReplaced()) level.setBlock(spot, sapling.defaultBlockState().setValue(SaplingBlock.STAGE, 1), 2);
		}
		BlockState state = level.getBlockState(soil.above());
		if (state.getBlock() instanceof SaplingBlock grower) grower.advanceTree(level, soil.above(), state, level.getRandom());
		if (c.permanent()) return;
		for (Map.Entry<BlockPos, BlockState> e : before.entrySet()) {
			BlockState now = level.getBlockState(e.getKey());
			if (now != e.getValue()) RitualCast.placed(c.st, e.getKey(), e.getValue(), now);
		}
		level.sendParticles(ParticleTypes.HAPPY_VILLAGER, soil.getX() + 0.5, soil.getY() + 2, soil.getZ() + 0.5, 30, 1.5, 3, 1.5, 0);
	}

	private static Site house(RitualWorks.Ctx c, Mason m, Palette pal) {
		BlockPos centre = BlockPos.containing(c.at);
		Vec3 toCaster = c.player.position().subtract(c.at).multiply(1, 0, 1);
		Direction front = toCaster.lengthSqr() < 0.01 ? c.facing.getOpposite() : Direction.getNearest(toCaster.x, 0, toCaster.z);
		Direction f = front.getOpposite(); // into the house
		int floorY = groundY(c.level, centre) + 1;
		Site site = new Site(centre.atY(floorY), f, 4, "square", 6);
		BlockState pillar = pal.trim().is(BlockTags.LOGS) ? pal.trim() : Blocks.OAK_LOG.defaultBlockState();
		BlockState planks = pal.floor();
		for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
			BlockPos col = site.at(x, 0, z);
			int ground = groundY(c.level, col);
			for (int y = Math.max(floorY - 5, ground + 1); y < floorY - 1; y++) m.ground(col.atY(y), pal.wall()); // a footing where the land falls away
			boolean edge = Math.abs(x) == 3 || Math.abs(z) == 3;
			boolean corner = Math.abs(x) == 3 && Math.abs(z) == 3;
			m.ground(col.atY(floorY - 1), edge ? pal.wall() : planks);
			for (int y = floorY; y <= floorY + 3; y++) {
				BlockPos at = col.atY(y);
				if (corner) m.put(at, pillar);
				else if (edge) {
					boolean window = (y == floorY + 1 || y == floorY + 2) && ((Math.abs(x) == 3 && z == 0) || (z == 3 && x == 0) || (z == -3 && Math.abs(x) == 2));
					m.put(at, window ? Blocks.GLASS_PANE.defaultBlockState() : pal.wall());
				} else m.dig(at);
				m.force.add(at);
			}
			if (Math.abs(x) <= 3 && Math.abs(z) <= 3) m.put(col.atY(floorY + 4), planks); // the ceiling
			for (int y = floorY + 5; y <= floorY + 9; y++) m.dig(col.atY(y));
		}
		// a hipped roof of stairs, eaves overhanging by one
		for (int i = 0; i <= 4; i++) {
			int ring = 4 - i;
			int y = floorY + 4 + i;
			for (int x = -ring; x <= ring; x++) for (int z = -ring; z <= ring; z++) {
				if (Math.max(Math.abs(x), Math.abs(z)) != ring) continue;
				BlockPos at = site.at(x, y - floorY, z);
				if (ring == 0) {
					m.put(at, pal.slab());
					continue;
				}
				Direction up;
				if (Math.abs(z) >= Math.abs(x)) up = z < 0 ? f : f.getOpposite();
				else up = x < 0 ? f.getClockWise() : f.getCounterClockWise();
				m.put(at, with(pal.stair(), StairBlock.FACING, up));
				m.force.add(at);
			}
			if (ring >= 1 && i >= 1) for (int x = -ring + 1; x <= ring - 1; x++) for (int z = -ring + 1; z <= ring - 1; z++) m.put(site.at(x, y - floorY, z), planks);
		}
		// the door, a step, and a lamp beside it
		BlockPos door = site.at(0, 0, -3);
		m.put(door, doorState(pal, f, DoubleBlockHalf.LOWER, true));
		m.put(door.above(), doorState(pal, f, DoubleBlockHalf.UPPER, true));
		m.ground(site.at(0, -1, -4), pal.slab().hasProperty(SlabBlock.TYPE) ? pal.slab().setValue(SlabBlock.TYPE, SlabType.TOP) : pal.slab());
		m.put(site.at(2, 0, -4), pal.rail());
		m.put(site.at(2, 1, -4), Blocks.LANTERN.defaultBlockState());
		// a little furniture: a bed, a table, a chest and a lamp
		Direction s = f.getClockWise();
		BlockState bed = com.omnispell.compat.Colored.BED.pick(DyeColor.RED).defaultBlockState().setValue(BedBlock.FACING, f);
		m.put(site.at(-2, 0, 1), bed.setValue(BedBlock.PART, BedPart.FOOT));
		m.put(site.at(-2, 0, 2), bed.setValue(BedBlock.PART, BedPart.HEAD));
		m.put(site.at(2, 0, 2), Blocks.CRAFTING_TABLE.defaultBlockState());
		m.put(site.at(2, 0, 1), Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, s.getOpposite()));
		m.put(site.at(0, 3, 0), with(Blocks.LANTERN.defaultBlockState(), LanternBlock.HANGING, true));
		return site;
	}

	private static Site tunnel(RitualWorks.Ctx c, Mason m, Palette pal, boolean wider) {
		Direction f = c.facing;
		BlockPos start = BlockPos.containing(c.player.position());
		int half = wider ? 2 : 1, height = wider ? 5 : 4, length = wider ? 35 : 25;
		Site site = new Site(start, f, length / 2.0, "none", 0);
		Direction s = f.getClockWise();
		for (int k = 1; k <= length; k++) {
			BlockPos mid = start.relative(f, k);
			for (int x = -half - 1; x <= half + 1; x++) for (int y = -1; y <= height; y++) {
				BlockPos at = mid.relative(s, x).above(y);
				BlockState here = c.level.getBlockState(at);
				boolean inside = Math.abs(x) <= half && y >= 0 && y < height;
				if (inside) {
					if (!here.hasBlockEntity() && here.getDestroySpeed(c.level, at) >= 0) m.dig(at);
				} else if (!here.getFluidState().isEmpty() || (y == -1 && here.canBeReplaced())) {
					m.ground(at, pal.wall()); // keep the water and lava out, and a floor underfoot
				}
			}
			if (k % 5 == 0) {
				BlockPos lamp = mid.above(height - 1);
				BlockState over = c.level.getBlockState(lamp.above());
				if (over.canBeReplaced()) m.ground(lamp.above(), pal.wall());
				m.put(lamp, with(pal.light(), LanternBlock.HANGING, true));
			}
		}
		return site;
	}

	private static Site stairway(RitualWorks.Ctx c, Mason m, Palette pal, boolean wider) {
		Direction f = c.facing;
		BlockPos start = BlockPos.containing(c.player.position());
		int half = wider ? 2 : 1, steps = wider ? 40 : 30;
		Site site = new Site(start, f, steps / 2.0, "none", 0);
		Direction s = f.getClockWise();
		int minY = c.level.omni$getMinY() + 6;
		for (int k = 1; k <= steps; k++) {
			BlockPos tread = start.relative(f, k).below(k);
			if (tread.getY() < minY) break;
			for (int x = -half; x <= half; x++) {
				BlockPos at = tread.relative(s, x);
				m.ground(at, with(pal.stair(), StairBlock.FACING, f.getOpposite())); // its high back toward the way up
				for (int y = 1; y <= 4; y++) m.dig(at.above(y));
				for (int side : new int[]{-half - 1, half + 1}) for (int y = 0; y <= 4; y++) {
					BlockPos wall = tread.relative(s, side).above(y);
					if (!c.level.getBlockState(wall).getFluidState().isEmpty() || c.level.getBlockState(wall).canBeReplaced()) m.ground(wall, pal.wall());
				}
			}
			if (k % 6 == 0) {
				BlockPos lamp = tread.above(4);
				if (c.level.getBlockState(lamp.above()).canBeReplaced()) m.ground(lamp.above(), pal.wall());
				m.put(lamp, with(pal.light(), LanternBlock.HANGING, true));
			}
		}
		return site;
	}

	private static Site wall(RitualWorks.Ctx c, Mason m, Palette pal, boolean wider) {
		Direction f = c.facing;
		BlockPos centre = BlockPos.containing(c.player.position()).relative(f, 4);
		int half = wider ? 15 : 10;
		Site site = new Site(centre, f, half, "none", 0);
		Direction s = f.getClockWise();
		for (int x = -half; x <= half; x++) {
			BlockPos col = centre.relative(s, x);
			int ground = groundY(c.level, col);
			for (int y = ground + 1; y <= ground + 3; y++) {
				BlockPos at = col.atY(y);
				if (x == 0 && y == ground + 1) m.put(at, Blocks.OAK_FENCE_GATE.defaultBlockState().setValue(FenceGateBlock.FACING, f));
				else if (x == 0 && y == ground + 2) m.dig(at);
				else m.put(at, (Math.abs(x) % 5 == 0) ? pal.trim() : pal.wall());
			}
			m.put(col.atY(ground + 4), Math.abs(x) % 5 == 0 ? pal.light() : pal.rail());
		}
		return site;
	}

	private static Site clearing(RitualWorks.Ctx c, Mason m, boolean wider) {
		int r = wider ? 13 : 10;
		BlockPos centre = BlockPos.containing(c.at);
		int level0 = groundY(c.level, centre);
		Site site = new Site(centre.atY(level0 + 1), c.facing, r, "none", 0);
		for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
			if (x * x + z * z > r * r) continue;
			BlockPos col = centre.offset(x, 0, z);
			for (int y = level0 + 1; y <= level0 + 10; y++) {
				BlockPos at = col.atY(y);
				BlockState here = c.level.getBlockState(at);
				if (!here.isAir() && here.getFluidState().isEmpty() && !here.hasBlockEntity()) m.dig(at);
			}
			int ground = groundY(c.level, col);
			for (int y = Math.max(ground + 1, level0 - 3); y <= level0; y++) m.ground(col.atY(y), y == level0 ? Blocks.GRASS_BLOCK.defaultBlockState() : Blocks.DIRT.defaultBlockState());
		}
		return site;
	}

	/**
	 * A lake of water or lava, emptied. Conjured, it becomes walk-through glass until the ritual fades; an exploration
	 * ritual drains it for good, and what lies beyond its reach is dammed with plain stone so nothing flows back in.
	 */
	private static Site drain(RitualWorks.Ctx c, Mason m, Palette pal) {
		ServerLevel level = c.level;
		BlockPos aim = BlockPos.containing(c.at);
		BlockPos seed = null;
		for (BlockPos pos : BlockPos.betweenClosed(aim.offset(-3, -2, -3), aim.offset(3, 10, 3))) {
			if (Transmutation.pooled(level.getBlockState(pos))) {
				seed = pos.immutable();
				break;
			}
		}
		if (seed == null) {
			c.player.omni$sendOverlayMessage(net.minecraft.network.chat.Component.literal("There is no lake there to drain."));
			return new Site(aim, c.facing, 4, "none", 0);
		}
		m.topDown = true;
		int reach = Ritual.drainReach(c.spell);
		boolean lava = level.getBlockState(seed).getFluidState().is(net.minecraft.tags.FluidTags.LAVA);
		List<BlockPos> lake = Transmutation.flood(level, seed, reach * reach * 12, reach, lava);
		Set<BlockPos> inLake = new HashSet<>(lake);
		BlockState dam = m.permanent ? Blocks.COBBLESTONE.defaultBlockState() : null;
		for (BlockPos pos : lake) {
			BlockState here = level.getBlockState(pos);
			if (m.permanent) {
				m.ground(pos, Blocks.AIR.defaultBlockState());
				// liquid beyond the reach that touches the drained lake is walled off, so it cannot pour back
				for (Direction d : Direction.values()) {
					if (d == Direction.UP) continue;
					BlockPos next = pos.relative(d);
					if (!inLake.contains(next) && Transmutation.pooled(level.getBlockState(next))) m.ground(next, dam);
				}
			} else {
				m.ground(pos, Transmutation.ghostOf(here).defaultBlockState());
			}
		}
		level.playSound(null, seed, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 2.0f, 0.5f);
		return new Site(seed, c.facing, reach, "none", 0);
	}

	// ------------------------------------------------------------------ traps

	/** The ring around a site, outside its walls, two blocks wide, leaving the way in clear. */
	private static List<BlockPos> ringCells(RitualWorks.Ctx c, Site site, int width) {
		List<BlockPos> out = new ArrayList<>();
		int inner = site.ring, outer = site.ring + width - 1;
		for (int x = -outer; x <= outer; x++) for (int z = -outer; z <= outer; z++) {
			boolean in;
			if (site.shape.equals("square")) {
				int d = Math.max(Math.abs(x), Math.abs(z));
				in = d >= inner && d <= outer;
			} else {
				double d = Math.sqrt(x * x + z * z);
				in = d >= inner - 0.5 && d < outer + 0.5;
			}
			if (!in) continue;
			BlockPos col = site.at(x, 0, z);
			if (site.gateway.contains(key(col))) continue;
			out.add(col.atY(groundY(c.level, col)));
		}
		return out;
	}

	static void traps(RitualWorks.Ctx c, String effect) {
		Site site = c.site;
		if (site == null || site.shape.equals("none") || effect == null) return;
		Mason m = new Mason(c);
		Palette pal = palette(c.spell, m.permanent);
		Palette accent = accentPalette(c.spell, m.permanent);
		BlockState lining = accent != null ? accent.wall() : pal.wall();
		List<BlockPos> ring = ringCells(c, site, 2);
		Set<Long> cells = new HashSet<>();
		for (BlockPos p : ring) cells.add(key(p));
		switch (effect) {
			case "lava_moat", "water_magma" -> {
				boolean lava = effect.equals("lava_moat");
				int depth = 3;
				for (BlockPos top : ring) {
					for (int d = 0; d < depth; d++) {
						BlockPos at = top.below(d);
						boolean bottom = d == depth - 1;
						BlockState fill = lava ? (bottom ? Blocks.LAVA.defaultBlockState() : Blocks.AIR.defaultBlockState())
								: (bottom ? Blocks.MAGMA_BLOCK.defaultBlockState() : Blocks.WATER.defaultBlockState());
						if (lava && d == 0) fill = with(Blocks.CRIMSON_TRAPDOOR.defaultBlockState(), TrapDoorBlock.OPEN, true).setValue(TrapDoorBlock.HALF, Half.TOP).setValue(TrapDoorBlock.FACING, site.f);
						m.ground(at, fill);
					}
					m.ground(top.below(depth), lava ? lining : Blocks.MAGMA_BLOCK.defaultBlockState());
					// whatever is beside the ravine that would let it spill is closed with stone
					for (Direction side : Direction.Plane.HORIZONTAL) {
						BlockPos nb = top.relative(side);
						if (cells.contains(key(nb))) continue;
						for (int d = depth - 1; d <= depth; d++) {
							BlockPos wall = nb.below(d);
							BlockState here = c.level.getBlockState(wall);
							if (here.canBeReplaced() || !here.getFluidState().isEmpty()) m.ground(wall, lining);
						}
					}
				}
				// the way in crosses on a causeway of the same stone
				for (long k : site.gateway) {
					BlockPos col = BlockPos.of(k);
					int y = groundY(c.level, col.atY(site.origin.getY()));
					if (Math.abs(y - site.origin.getY()) <= 3) m.ground(col.atY(Math.max(y, site.origin.getY() - 1)), lining);
				}
			}
			case "powder_snow" -> {
				for (BlockPos top : ring) {
					if (((top.getX() + top.getZ()) & 1) != 0) continue;
					m.ground(top, Blocks.POWDER_SNOW.defaultBlockState());
					m.ground(top.below(), Blocks.POWDER_SNOW.defaultBlockState());
				}
			}
			case "pit" -> {
				for (BlockPos top : ring) {
					if (Math.floorMod(top.getX() * 3 + top.getZ(), 4) == 0) continue;
					for (int d = 0; d < 4; d++) m.dig(top.below(d));
				}
			}
			case "thorn_hedge" -> {
				for (BlockPos top : ring) {
					if (!c.level.getBlockState(top).is(BlockTags.DIRT)) m.ground(top, Blocks.GRASS_BLOCK.defaultBlockState());
					m.put(top.above(), Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(SweetBerryBushBlock.AGE, 3));
				}
			}
			case "spikes" -> {
				for (BlockPos top : ring) {
					if (m.permanent) {
						if (((top.getX() + top.getZ()) & 1) != 0) continue;
						m.ground(top, Blocks.SAND.defaultBlockState());
						m.put(top.above(), Blocks.CACTUS.defaultBlockState());
					} else {
						m.put(top.above(), Blocks.POINTED_DRIPSTONE.defaultBlockState().setValue(PointedDripstoneBlock.TIP_DIRECTION, Direction.UP));
					}
				}
				if (!m.permanent) hurtOnRing(c, ring, 3.0, "stone");
			}
			case "charged_floor" -> {
				int i = 0;
				for (BlockPos top : ring) if (i++ % 7 == 0) m.put(top.above(), Blocks.END_ROD.defaultBlockState());
				if (!m.permanent) hurtOnRing(c, ring, 0, "storm");
			}
			default -> {
			}
		}
		if (m.crowding() > 0.15) {
			c.player.omni$sendOverlayMessage(net.minecraft.network.chat.Component.literal("There is no room for the traps: something already stands where they would go.").withStyle(net.minecraft.ChatFormatting.GOLD));
			return;
		}
		m.raise(20);
	}

	/** Foes on the ring are hurt every second: spikes cut them, a charged floor strikes them. */
	private static void hurtOnRing(RitualWorks.Ctx c, List<BlockPos> ring, double damage, String element) {
		if (c.st == null) return;
		Set<Long> cells = new HashSet<>();
		for (BlockPos p : ring) cells.add(key(p));
		c.st.pulses.add((st, age) -> {
			if (age % 20 != 0) return true;
			for (LivingEntity e : RitualWorks.foes(c, st.center, c.site.ring + 4)) {
				if (!cells.contains(key(e.blockPosition())) && !cells.contains(key(e.blockPosition().below()))) continue;
				if (element.equals("storm")) {
					net.minecraft.world.entity.LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(c.level);
					if (bolt != null) {
						bolt.omni$snapTo(e.getX(), e.getY(), e.getZ());
						bolt.setVisualOnly(true);
						c.level.addFreshEntity(bolt);
					}
					e.omni$hurtServer(c.level, c.level.damageSources().indirectMagic(c.player, c.player), 6f);
				} else {
					e.omni$hurtServer(c.level, c.level.damageSources().stalagmite(), (float) damage);
				}
			}
			return true;
		});
	}

	/** An exploration ritual's guardians are real creatures, tamed to you, that stay: cats, wolves, parrots, a horse, a golem. */
	static void pets(RitualWorks.Ctx c, String body, int count) {
		Vec3 at = c.site != null ? c.site.middle : c.at;
		for (int i = 0; i < Math.min(2, Math.max(1, count)); i++) {
			Mob mob = switch (body == null ? "" : body) {
				case "cat" -> EntityType.CAT.create(c.level);
				case "bird" -> EntityType.PARROT.create(c.level);
				case "eagle" -> Conjuring.EAGLE.create(c.level);
				case "horse" -> EntityType.HORSE.create(c.level);
				case "frog" -> EntityType.FROG.create(c.level);
				case "golem", "swordsman", "archer", "brute", "spearman", "duelist", "hollow_knight", "undead", "spirit", "serpent", "spider", "insect" -> EntityType.IRON_GOLEM.create(c.level);
				default -> EntityType.WOLF.create(c.level);
			};
			if (mob == null) continue;
			mob.omni$snapTo(at.x + i, at.y + 0.1, at.z, c.player.getYRot(), 0);
			if (mob instanceof net.minecraft.world.entity.TamableAnimal pet) pet.tame(c.player);
			if (mob instanceof net.minecraft.world.entity.animal.horse.AbstractHorse horse) horse.tameWithName(c.player);
			if (mob instanceof net.minecraft.world.entity.animal.IronGolem golem) golem.setPlayerCreated(true);
			mob.setPersistenceRequired();
			c.level.addFreshEntity(mob);
			c.level.sendParticles(ParticleTypes.HEART, mob.getX(), mob.getY() + 1, mob.getZ(), 5, 0.4, 0.4, 0.4, 0);
			if (mob instanceof net.minecraft.world.entity.animal.IronGolem) break; // one golem is plenty
		}
	}
}
