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
import net.minecraft.resources.ResourceLocation;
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
 *
 * There is only ever one Razza. The world remembers which he is (in omnispell-razza.json), so coming back before
 * he has loaded never calls a second, and any other that turns up is sent away. He keeps the wounds you gave him;
 * once no one has been in his prison for five minutes he begins to mend (to full over ten more), and the prison's
 * floor, rim and pillars are made whole again.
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

	/** No one in the prison this long, and Razza and his domain begin to mend. */
	public static final long IDLE = 5 * 60 * 20;
	/** From then, how long until he is whole. */
	public static final long MEND = 10 * 60 * 20;

	/** What the world remembers of Razza: which he is, and when someone was last in his prison (overworld time). */
	static final class Record {
		String uuid;
		long lastPresence;
	}

	private static Record record;

	private static java.nio.file.Path file(net.minecraft.server.MinecraftServer server) {
		return server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).resolve("omnispell-razza.json");
	}

	static Record record(net.minecraft.server.MinecraftServer server) {
		if (record == null) {
			try {
				java.nio.file.Path f = file(server);
				record = java.nio.file.Files.exists(f) ? new com.google.gson.Gson().fromJson(java.nio.file.Files.readString(f), Record.class) : null;
			} catch (Exception e) {
				Omnispell.LOG.warn("Could not read Razza's record", e);
			}
			if (record == null) record = new Record();
		}
		return record;
	}

	private static void save(net.minecraft.server.MinecraftServer server) {
		try {
			java.nio.file.Files.writeString(file(server), new com.google.gson.Gson().toJson(record(server)));
		} catch (Exception e) {
			Omnispell.LOG.warn("Could not save Razza's record", e);
		}
	}

	/** Forget the cached record when the world closes (a different world may open next). */
	public static void clear() {
		record = null;
	}

	private static java.util.UUID known(net.minecraft.server.MinecraftServer server) {
		String id = record(server).uuid;
		try {
			return id == null ? null : java.util.UUID.fromString(id);
		} catch (IllegalArgumentException e) {
			return null;
		}
	}

	private static void remember(net.minecraft.server.MinecraftServer server, Entity razza) {
		record(server).uuid = razza == null ? null : razza.getUUID().toString();
		save(server);
	}

	/** How long the prison has stood empty (0 if someone is there or no one ever came). */
	public static long idle(net.minecraft.server.MinecraftServer server) {
		long last = record(server).lastPresence;
		return last <= 0 ? 0 : Math.max(0, server.overworld().getGameTime() - last);
	}

	/** Razza mends after the prison has stood empty a while: nothing for five minutes, then to full over ten. */
	public static float mended(float health, float max, long idle) {
		if (idle <= IDLE) return health;
		return Math.min(max, health + max * (float) Math.min(1.0, (idle - IDLE) / (double) MEND));
	}

	private static boolean isRazza(Entity e) {
		BossDef def = Bosses.defOf(e);
		return def != null && def.id.equals("razza");
	}

	private static void call(ServerLevel realm) {
		Entity razza = Bosses.spawn(realm, new Vec3(0.5, FLOOR_Y + 1, 0.5), BossDef.ALL.get("razza"));
		if (razza == null) return;
		remember(realm.getServer(), razza);
		for (ServerPlayer p : realm.players()) p.sendSystemMessage(Component.literal("Razza, the Unbound, turns to face you.").withStyle(ChatFormatting.DARK_PURPLE));
	}

	/** Razza is slain: the next to come finds a new one waiting. */
	public static void onDeath(net.minecraft.world.entity.LivingEntity entity, net.minecraft.world.damagesource.DamageSource source) {
		if (!is(entity.level()) || !isRazza(entity)) return;
		var server = entity.level().getServer();
		if (entity.getUUID().equals(known(server))) remember(server, null);
	}

	/** Once a second: while someone is in the prison, note it, and send away any Razza that is not the one. */
	public static void tick(net.minecraft.server.MinecraftServer server) {
		ServerLevel realm = server.getLevel(KEY);
		if (realm == null || realm.players().isEmpty()) return;
		Record r = record(server);
		long now = server.overworld().getGameTime();
		boolean minute = now - r.lastPresence >= 1200;
		r.lastPresence = now;
		java.util.UUID one = known(server);
		Entity kept = one == null ? null : realm.getEntity(one);
		for (Entity e : realm.getAllEntities()) {
			if (!isRazza(e) || !e.isAlive()) continue;
			if (kept == null || !kept.isAlive()) { // no Razza on record here: this one is him
				kept = e;
				remember(server, e);
				continue;
			}
			if (e != kept) e.discard(); // a second Razza: there is only ever one
		}
		if (minute) save(server);
	}

	public static boolean is(Level level) {
		return level.dimension() == KEY;
	}

	/** Into the prison: the chamber is raised (or its trees regrown), Razza is called if he is not here, and you arrive at its edge. */
	public static void enter(ServerPlayer player, ServerLevel from, BlockPos returnTo) {
		ServerLevel realm = from.getServer().getLevel(KEY);
		if (realm == null) {
			player.omni$sendOverlayMessage(Component.literal("Razza's prison is missing from this world.").withStyle(ChatFormatting.RED));
			return;
		}
		if (!is(from)) PlayerStore.get(player).razzaReturn = from.dimension().location() + " " + returnTo.getX() + " " + (returnTo.getY() + 1) + " " + returnTo.getZ();
		var server = from.getServer();
		long idle = idle(server);
		boolean empty = realm.players().isEmpty();
		build(realm, empty && idle > IDLE); // left alone long enough, the prison is made whole again
		player.omni$teleportTo(realm, ARRIVAL.getX() + 0.5, ARRIVAL.getY(), ARRIVAL.getZ() + 0.5, java.util.Set.of(), 180f, 0f, true);
		player.setPortalCooldown();
		player.fallDistance = 0;
		realm.sendParticles(ParticleTypes.REVERSE_PORTAL, ARRIVAL.getX() + 0.5, ARRIVAL.getY() + 1, ARRIVAL.getZ() + 0.5, 50, 0.4, 0.8, 0.4, 0.05);
		realm.playSound(null, ARRIVAL, SoundEvents.PORTAL_TRAVEL, SoundSource.AMBIENT, 0.3f, 0.7f);
		record(server).lastPresence = server.overworld().getGameTime();
		save(server);
		java.util.UUID one = known(server);
		if (one == null) {
			// No Razza on record: one already here (from before the world kept a record) is him; otherwise call him.
			Entity found = null;
			for (Entity e : realm.getAllEntities()) if (isRazza(e) && e.isAlive()) found = e;
			if (found != null) remember(server, found);
			else call(realm);
		} else {
			// He is on record: his part of the prison may not have loaded yet, so wait for him rather than call another.
			long away = empty ? idle : 0;
			awaitRazza(realm, one, away, 0);
		}
		player.omni$sendOverlayMessage(Component.literal("Razza's Prison").withStyle(ChatFormatting.DARK_PURPLE));
	}

	/** Look for the Razza on record for up to five seconds; he mends for the time the prison stood empty. If he never appears, call him anew. */
	private static void awaitRazza(ServerLevel realm, java.util.UUID one, long idle, int waited) {
		Entity e = realm.getEntity(one);
		if (e instanceof net.minecraft.world.entity.LivingEntity razza && razza.isAlive()) {
			razza.setHealth(mended(razza.getHealth(), razza.getMaxHealth(), idle));
			return;
		}
		if (waited >= 100) {
			if (one.equals(known(realm.getServer()))) call(realm);
			return;
		}
		com.omnispell.spell.Tasks.later(10, () -> awaitRazza(realm, one, idle, waited + 10));
	}

	/** Raises the chamber the first time; after that, only grows back the trees, unless it is to be made whole again. */
	public static void build(ServerLevel realm) {
		build(realm, false);
	}

	public static void build(ServerLevel realm, boolean restore) {
		for (int cx = -2; cx <= 1; cx++) for (int cz = -2; cz <= 1; cz++) realm.getChunk(cx, cz);
		if (restore || !realm.getBlockState(new BlockPos(0, FLOOR_Y, 0)).is(Blocks.CHISELED_POLISHED_BLACKSTONE)) {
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
				to = server.getLevel(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(p[0])));
				at = new BlockPos(Integer.parseInt(p[1]), Integer.parseInt(p[2]), Integer.parseInt(p[3]));
			}
		}
		if (to == null || is(to)) {
			to = player.getRespawnPosition() != null ? server.getLevel(player.getRespawnDimension()) : null;
			at = player.getRespawnPosition();
			if (to == null || at == null) {
				to = server.overworld();
				at = to.getSharedSpawnPos();
			}
			to.getChunk(at.getX() >> 4, at.getZ() >> 4);
			at = com.omnispell.waypoint.Summoning.landing(to, at.getX(), at.getZ());
		}
		to.getChunk(at.getX() >> 4, at.getZ() >> 4);
		player.omni$teleportTo(to, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, java.util.Set.of(), player.getYRot(), player.getXRot(), true);
		player.setPortalCooldown();
		player.fallDistance = 0;
		to.sendParticles(ParticleTypes.REVERSE_PORTAL, at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5, 40, 0.3, 0.6, 0.3, 0.05);
		player.omni$sendOverlayMessage(Component.literal("Out of the dark.").withStyle(ChatFormatting.LIGHT_PURPLE));
	}
}
