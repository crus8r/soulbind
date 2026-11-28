package com.omnispell.realm;

import com.omnispell.Omnispell;
import com.omnispell.boss.BossDef;
import com.omnispell.boss.Bosses;
import com.omnispell.item.OmniItems;
import com.omnispell.player.PlayerStore;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Razza's prison: a lone floor of black stone hanging in the dark, ringed with crying obsidian, where the
 * mythwood grows. A Dragon Egg wand's waypoint opens the way; Razza waits at the centre whenever he is not
 * already loose; the exit sends you back where you came from. The mythwood trees grow back each time
 * someone arrives.
 */
public final class RazzaRealm {
	private RazzaRealm() {
	}

	public static final ResourceKey<Level> KEY = ResourceKey.create(Registries.DIMENSION, Omnispell.id("razza_realm"));
	public static final int FLOOR_Y = 64;
	public static final int RADIUS = 18;
	public static final BlockPos ARRIVAL = new BlockPos(0, FLOOR_Y + 1, 13);
	public static final BlockPos EXIT = new BlockPos(0, FLOOR_Y + 1, 16);
	private static final int[][] TREES = {{9, 9}, {-9, 9}, {9, -9}, {-9, -9}, {13, 0}, {-13, 0}};

	public static boolean is(Level level) {
		return level.dimension() == KEY;
	}

	/** Into the prison: the chamber is raised (or its trees regrown), Razza is called if he is not here, and you arrive at its edge. */
	public static void enter(ServerPlayer player, ServerLevel from, BlockPos returnTo) {
		ServerLevel realm = from.getServer().getLevel(KEY);
		if (realm == null) {
			player.sendOverlayMessage(Component.literal("Razza's prison is missing from this world.").withStyle(ChatFormatting.RED));
			return;
		}
		if (!is(from)) PlayerStore.get(player).razzaReturn = from.dimension().identifier() + " " + returnTo.getX() + " " + (returnTo.getY() + 1) + " " + returnTo.getZ();
		build(realm);
		player.teleportTo(realm, ARRIVAL.getX() + 0.5, ARRIVAL.getY(), ARRIVAL.getZ() + 0.5, java.util.Set.of(), 180f, 0f, true);
		player.setPortalCooldown();
		player.fallDistance = 0;
		realm.sendParticles(ParticleTypes.REVERSE_PORTAL, ARRIVAL.getX() + 0.5, ARRIVAL.getY() + 1, ARRIVAL.getZ() + 0.5, 50, 0.4, 0.8, 0.4, 0.05);
		realm.playSound(null, ARRIVAL, SoundEvents.PORTAL_TRAVEL, SoundSource.AMBIENT, 0.3f, 0.7f);
		if (!razzaHere(realm)) {
			Bosses.spawn(realm, new Vec3(0.5, FLOOR_Y + 1, 0.5), BossDef.ALL.get("razza"));
			for (ServerPlayer p : realm.players()) p.sendSystemMessage(Component.literal("Razza, the Unbound, turns to face you.").withStyle(ChatFormatting.DARK_PURPLE));
		}
		player.sendOverlayMessage(Component.literal("Razza's Prison").withStyle(ChatFormatting.DARK_PURPLE));
	}

	private static boolean razzaHere(ServerLevel realm) {
		for (Entity e : realm.getAllEntities()) {
			BossDef def = Bosses.defOf(e);
			if (def != null && def.id.equals("razza") && e.isAlive()) return true;
		}
		return false;
	}

	/** Raises the chamber the first time; after that, only grows back the trees. */
	public static void build(ServerLevel realm) {
		for (int cx = -2; cx <= 1; cx++) for (int cz = -2; cz <= 1; cz++) realm.getChunk(cx, cz);
		if (!realm.getBlockState(new BlockPos(0, FLOOR_Y, 0)).is(Blocks.CHISELED_POLISHED_BLACKSTONE)) {
			BlockState floor = Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
			for (int x = -RADIUS; x <= RADIUS; x++) {
				for (int z = -RADIUS; z <= RADIUS; z++) {
					double r = Math.sqrt(x * x + z * z);
					if (r > RADIUS + 0.4) continue;
					BlockState here = r > RADIUS - 1.2 ? Blocks.CRYING_OBSIDIAN.defaultBlockState()
							: Math.abs(r - 6) < 0.6 ? Blocks.AMETHYST_BLOCK.defaultBlockState()
							: (x + z) % 5 == 0 ? Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS.defaultBlockState() : floor;
					realm.setBlockAndUpdate(new BlockPos(x, FLOOR_Y, z), here);
					realm.setBlockAndUpdate(new BlockPos(x, FLOOR_Y - 1, z), Blocks.BLACKSTONE.defaultBlockState());
					// a low rim, so a blow does not throw you straight into the dark
					if (r > RADIUS - 1.2) realm.setBlockAndUpdate(new BlockPos(x, FLOOR_Y + 1, z), Blocks.POLISHED_BLACKSTONE_WALL.defaultBlockState());
				}
			}
			realm.setBlockAndUpdate(new BlockPos(0, FLOOR_Y, 0), Blocks.CHISELED_POLISHED_BLACKSTONE.defaultBlockState());
			// Eight pillars of crying obsidian, each with a light at its top.
			for (int i = 0; i < 8; i++) {
				double a = i * Math.PI / 4;
				int x = (int) Math.round(Math.cos(a) * (RADIUS - 3)), z = (int) Math.round(Math.sin(a) * (RADIUS - 3));
				for (int h = 1; h <= 6; h++) realm.setBlockAndUpdate(new BlockPos(x, FLOOR_Y + h, z), Blocks.CRYING_OBSIDIAN.defaultBlockState());
				realm.setBlockAndUpdate(new BlockPos(x, FLOOR_Y + 7, z), Blocks.END_ROD.defaultBlockState());
			}
			// The way out stands just past where you arrive; the rim opens for it.
			realm.setBlockAndUpdate(EXIT.below(), Blocks.CRYING_OBSIDIAN.defaultBlockState());
			realm.setBlockAndUpdate(EXIT, OmniItems.RAZZA_EXIT.defaultBlockState());
			realm.setBlockAndUpdate(EXIT.above(), Blocks.AIR.defaultBlockState());
		}
		for (int[] t : TREES) tree(realm, new BlockPos(t[0], FLOOR_Y + 1, t[1]));
	}

	/** A mythwood tree: a five-high trunk under a round, glowing crown. Only empty places are filled. */
	private static void tree(ServerLevel realm, BlockPos foot) {
		BlockState log = OmniItems.MYTHWOOD_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y);
		BlockState leaves = OmniItems.MYTHWOOD_LEAVES.defaultBlockState();
		realm.setBlockAndUpdate(foot.below(), Blocks.MOSS_BLOCK.defaultBlockState());
		for (int h = 0; h < 5; h++) place(realm, foot.above(h), log);
		for (int dy = 3; dy <= 6; dy++) {
			int r = dy == 6 ? 1 : 2;
			for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
				if (Math.abs(dx) == r && Math.abs(dz) == r && r == 2) continue;
				place(realm, foot.offset(dx, dy, dz), leaves);
			}
		}
	}

	private static void place(ServerLevel realm, BlockPos pos, BlockState state) {
		if (realm.getBlockState(pos).isAir()) realm.setBlockAndUpdate(pos, state);
	}

	/** Out of the prison: back where you came in, or to where you sleep if that is lost. */
	public static void leave(ServerPlayer player) {
		var server = player.level().getServer();
		String back = PlayerStore.get(player).razzaReturn;
		ServerLevel to = null;
		BlockPos at = null;
		if (back != null) {
			String[] p = back.split(" ");
			if (p.length == 4) {
				to = server.getLevel(ResourceKey.create(Registries.DIMENSION, Identifier.parse(p[0])));
				at = new BlockPos(Integer.parseInt(p[1]), Integer.parseInt(p[2]), Integer.parseInt(p[3]));
			}
		}
		if (to == null || is(to)) {
			var spawn = player.getRespawnConfig() != null ? player.getRespawnConfig().respawnData() : server.overworld().getRespawnData();
			to = server.getLevel(spawn.dimension());
			if (to == null) to = server.overworld();
			at = spawn.pos();
			to.getChunk(at.getX() >> 4, at.getZ() >> 4);
			at = com.omnispell.waypoint.Summoning.landing(to, at.getX(), at.getZ());
		}
		to.getChunk(at.getX() >> 4, at.getZ() >> 4);
		player.teleportTo(to, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, java.util.Set.of(), player.getYRot(), player.getXRot(), true);
		player.setPortalCooldown();
		player.fallDistance = 0;
		to.sendParticles(ParticleTypes.REVERSE_PORTAL, at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5, 40, 0.3, 0.6, 0.3, 0.05);
		player.sendOverlayMessage(Component.literal("Out of the dark.").withStyle(ChatFormatting.LIGHT_PURPLE));
	}
}
