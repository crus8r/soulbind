package com.omnispell.waypoint;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.omnispell.item.OmniItems;
import com.omnispell.item.WandItem;
import com.omnispell.net.OmniNet;
import com.omnispell.player.Mana;
import com.omnispell.player.ManaPool;
import com.omnispell.player.PlayerData;
import com.omnispell.player.PlayerStore;
import com.omnispell.realm.RazzaRealm;
import com.omnispell.realm.Realms;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * The Dragon Egg wand's waypoints. Sneak and use the wand on a block to summon one (Phase mana, twenty seconds
 * before the egg can do it again, never in the End); sneak and use it on the summoned one to take it back and
 * have the Phase returned. Use the summoned waypoint to choose: a colour takes you to a waypoint of that colour
 * (one of them at random) and the summoned one is spent; a realm opens it as a portal for twenty seconds.
 */
public final class Summoning {
	private Summoning() {
	}

	// New realms go on the end: a summoned waypoint's block remembers its realm by its place in this list.
	public static final String[] REALMS = {"", "overworld", "nether", "aerial_hell", "forest", "razza", "aether", "otherside", "bumblezone", "void"};
	public static final String[] REALM_NAMES = {"", "Overworld", "Nether", "Aerial Hell", "Enchanted Forest", "Razza's Prison", "Aether", "Otherside", "Bumblezone", "Void"};
	private static final int RAZZA = 5;
	public static final double COST = 3;
	public static final int COOLDOWN_TICKS = 400;
	public static final int PORTAL_TICKS = 400;

	public static ResourceKey<Level> realmKey(int realm) {
		return switch (REALMS[realm]) {
			case "overworld" -> Level.OVERWORLD;
			case "nether" -> Level.NETHER;
			case "aerial_hell" -> ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath("aerialhell", "aerial_hell"));
			case "forest" -> Realms.FOREST;
			case "razza" -> RazzaRealm.KEY;
			case "aether" -> ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath("aether", "the_aether"));
			case "otherside" -> ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath("deeperdarker", "otherside"));
			case "bumblezone" -> ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath("the_bumblezone", "the_bumblezone"));
			case "void" -> ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath("voidz", "void"));
			default -> null;
		};
	}

	public static boolean eggWand(ItemStack stack) {
		return WandItem.isWand(stack) && WandItem.effectiveCore(stack).has("egg");
	}

	private static String key(ServerLevel level, BlockPos pos) {
		return level.dimension().location() + " " + pos.getX() + " " + pos.getY() + " " + pos.getZ();
	}

	private static long time(ServerPlayer player) {
		return player.level().getServer().overworld().getGameTime();
	}

	public static void register() {
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (hand != InteractionHand.MAIN_HAND || !player.isShiftKeyDown() || !eggWand(player.getItemInHand(hand))) return InteractionResult.PASS;
			BlockPos pos = hit.getBlockPos();
			BlockState state = level.getBlockState(pos);
			if (state.is(OmniItems.SUMMONED_WAYPOINT)) {
				if (player instanceof ServerPlayer sp && level instanceof ServerLevel server) dismiss(sp, server, pos);
				return InteractionResult.SUCCESS;
			}
			if (state.is(Blocks.DRAGON_EGG) || state.is(OmniItems.WAND_BENCH) || state.getBlock() instanceof WaypointBlock) return InteractionResult.PASS;
			if (!(player instanceof ServerPlayer sp)) return InteractionResult.SUCCESS;
			if (PlayerStore.get(sp).noWaypointSummon) return InteractionResult.PASS;
			summon(sp, ((net.minecraft.server.level.ServerLevel) sp.level()), pos.relative(hit.getDirection()));
			return InteractionResult.SUCCESS;
		});
	}

	/** Summons a waypoint at a spot. A summoned waypoint you already have elsewhere is taken back first. */
	public static void summon(ServerPlayer player, ServerLevel level, BlockPos at) {
		if (level.dimension() == Level.END) {
			player.omni$sendOverlayMessage(Component.literal("Waypoints cannot be placed in the End.").withStyle(ChatFormatting.RED));
			return;
		}
		PlayerData data = PlayerStore.get(player);
		boolean free = player.getAbilities().instabuild;
		long now = time(player);
		if (!free && now < data.summonReady) {
			player.omni$sendOverlayMessage(Component.literal("The egg is ready again in " + Math.max(1, (data.summonReady - now + 19) / 20) + "s.").withStyle(ChatFormatting.GRAY));
			return;
		}
		if (!level.getBlockState(at).canBeReplaced() || !level.getFluidState(at).isEmpty()) {
			player.omni$sendOverlayMessage(Component.literal("There is no room for a waypoint there.").withStyle(ChatFormatting.GRAY));
			return;
		}
		if (!free && Mana.available(player, ManaPool.PHASE) < COST) {
			player.omni$sendOverlayMessage(Component.literal("Summoning a waypoint takes " + (int) COST + " Phase mana.").withStyle(ChatFormatting.RED));
			return;
		}
		takeBack(player, data, true);
		double paid = free ? 0 : Mana.spend(player, ManaPool.PHASE, COST);
		level.setBlockAndUpdate(at, OmniItems.SUMMONED_WAYPOINT.defaultBlockState());
		data.summoned = key(level, at);
		data.summonedPhase = paid;
		data.summonReady = now + COOLDOWN_TICKS;
		level.sendParticles(ParticleTypes.REVERSE_PORTAL, at.getX() + 0.5, at.getY() + 0.8, at.getZ() + 0.5, 40, 0.3, 0.5, 0.3, 0.05);
		level.playSound(null, at, SoundEvents.END_PORTAL_FRAME_FILL, SoundSource.PLAYERS, 0.9f, 1.3f);
		player.omni$sendOverlayMessage(Component.literal("Waypoint summoned. Use it to choose where it goes.").withStyle(ChatFormatting.LIGHT_PURPLE));
		PlayerStore.syncVitals(player);
	}

	/** Takes back this player's summoned waypoint, if it still stands, and returns its Phase if asked to. */
	private static void takeBack(ServerPlayer player, PlayerData data, boolean refund) {
		if (data.summoned == null) return;
		String[] p = data.summoned.split(" ");
		data.summoned = null;
		if (p.length != 4) return;
		ServerLevel level = ((net.minecraft.server.level.ServerLevel) player.level()).getServer().getLevel(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(p[0])));
		if (level == null) return;
		BlockPos pos = new BlockPos(Integer.parseInt(p[1]), Integer.parseInt(p[2]), Integer.parseInt(p[3]));
		if (!level.isLoaded(pos) || !level.getBlockState(pos).is(OmniItems.SUMMONED_WAYPOINT) || level.getBlockState(pos).getValue(SummonedWaypointBlock.REALM) > 0) return;
		level.removeBlock(pos, false);
		level.sendParticles(ParticleTypes.REVERSE_PORTAL, pos.getX() + 0.5, pos.getY() + 0.6, pos.getZ() + 0.5, 30, 0.3, 0.4, 0.3, 0.05);
		if (refund) refund(player, data);
	}

	private static void refund(ServerPlayer player, PlayerData data) {
		int i = ManaPool.PHASE.ordinal();
		data.mana[i] = Math.min(Mana.max(player, ManaPool.PHASE), data.mana[i] + data.summonedPhase);
		data.summonedPhase = 0;
	}

	/** Sneak-use with the egg wand: the waypoint goes, and its Phase goes back to whoever summoned it. */
	public static void dismiss(ServerPlayer player, ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		if (state.getValue(SummonedWaypointBlock.REALM) > 0) {
			player.omni$sendOverlayMessage(Component.literal("An open way closes on its own.").withStyle(ChatFormatting.GRAY));
			return;
		}
		PlayerData data = PlayerStore.get(player);
		boolean mine = key(level, pos).equals(data.summoned);
		level.removeBlock(pos, false);
		level.sendParticles(ParticleTypes.REVERSE_PORTAL, pos.getX() + 0.5, pos.getY() + 0.6, pos.getZ() + 0.5, 30, 0.3, 0.4, 0.3, 0.05);
		level.playSound(null, pos, SoundEvents.ENDER_EYE_DEATH, SoundSource.PLAYERS, 0.8f, 1.2f);
		if (mine) {
			data.summoned = null;
			refund(player, data);
			player.omni$sendOverlayMessage(Component.literal("Waypoint taken back. Its Phase mana is returned.").withStyle(ChatFormatting.LIGHT_PURPLE));
			PlayerStore.syncVitals(player);
		}
	}

	/** Every placed waypoint end of each colour, outside the End. */
	private static List<List<Waypoints.End>> endsByColour(ServerLevel any) {
		List<List<Waypoints.End>> out = new ArrayList<>();
		for (int i = 0; i < Waypoints.COLORS.length; i++) out.add(new ArrayList<>());
		for (Waypoints.Pair pair : Waypoints.pairs(any.getServer()).values()) {
			for (Waypoints.End end : pair.ends) {
				if (end.dimension.equals(Level.END.location().toString())) continue;
				out.get(Math.floorMod(pair.color, Waypoints.COLORS.length)).add(end);
			}
		}
		return out;
	}

	/** Use: an open portal takes you through; otherwise the choosing screen opens. */
	public static void open(ServerPlayer player, ServerLevel level, BlockPos pos, BlockState state) {
		int realm = state.getValue(SummonedWaypointBlock.REALM);
		if (realm > 0) {
			through(player, level, pos, realm);
			return;
		}
		JsonObject json = new JsonObject();
		json.addProperty("x", pos.getX());
		json.addProperty("y", pos.getY());
		json.addProperty("z", pos.getZ());
		JsonArray colours = new JsonArray();
		List<List<Waypoints.End>> ends = endsByColour(level);
		Map<String, Waypoints.Pair> pairs = Waypoints.pairs(level.getServer());
		for (int i = 0; i < Waypoints.COLORS.length; i++) {
			JsonObject c = new JsonObject();
			c.addProperty("count", ends.get(i).size());
			List<String> names = new ArrayList<>();
			for (Waypoints.Pair pair : pairs.values()) {
				if (Math.floorMod(pair.color, Waypoints.COLORS.length) == i && !pair.ends.isEmpty() && !pair.name.isEmpty() && !names.contains(pair.name)) names.add(pair.name);
			}
			c.addProperty("name", names.isEmpty() ? "" : names.get(0) + (names.size() > 1 ? " +" + (names.size() - 1) : ""));
			colours.add(c);
		}
		json.add("colours", colours);
		JsonArray realms = new JsonArray();
		for (int r = 1; r < REALMS.length; r++) {
			// only the realms this world has, and not the one you are standing in
			ResourceKey<Level> key = realmKey(r);
			if (key == null || level.getServer().getLevel(key) == null || level.dimension() == key) continue;
			JsonObject o = new JsonObject();
			o.addProperty("index", r);
			o.addProperty("name", REALM_NAMES[r]);
			String why = realmRefusal(player, level, r);
			o.addProperty("ok", why == null);
			o.addProperty("why", why == null ? "" : why);
			realms.add(o);
		}
		json.add("realms", realms);
		ServerPlayNetworking.send(player, new OmniNet.OpenSummoned(json.toString()));
	}

	private static String realmRefusal(ServerPlayer player, ServerLevel level, int realm) {
		ResourceKey<Level> key = realmKey(realm);
		if (key == null || level.getServer().getLevel(key) == null) return "That realm is not in this world.";
		if (level.dimension() == key) return "You are already here.";
		if (realm == RAZZA && !PlayerStore.get(player).bosses.contains("ender_dragon")) return "Razza's prison opens only for those who have slain the Ender Dragon.";
		return null;
	}

	/** The screen's answer: "x y z|c|colour" or "x y z|r|realm". */
	public static void choose(ServerPlayer player, String arg) {
		String[] parts = arg.split("\\|");
		if (parts.length != 3) return;
		String[] xyz = parts[0].split(" ");
		BlockPos pos;
		int index;
		try {
			pos = new BlockPos(Integer.parseInt(xyz[0]), Integer.parseInt(xyz[1]), Integer.parseInt(xyz[2]));
			index = Integer.parseInt(parts[2]);
		} catch (RuntimeException e) {
			return;
		}
		ServerLevel level = ((net.minecraft.server.level.ServerLevel) player.level());
		BlockState state = level.getBlockState(pos);
		if (!state.is(OmniItems.SUMMONED_WAYPOINT) || state.getValue(SummonedWaypointBlock.REALM) > 0 || !pos.closerToCenterThan(player.position(), 8)) return;
		if (parts[1].equals("c")) {
			if (index < 0 || index >= Waypoints.COLORS.length) return;
			List<Waypoints.End> ends = endsByColour(level).get(index);
			List<Waypoints.End> live = new ArrayList<>();
			for (Waypoints.End end : ends) {
				ServerLevel there = Waypoints.levelOf(level.getServer(), end);
				if (there != null) live.add(end);
			}
			if (live.isEmpty()) {
				player.omni$sendOverlayMessage(Component.literal("No waypoint of that colour is placed.").withStyle(ChatFormatting.GRAY));
				return;
			}
			Waypoints.End end = live.get(player.getRandom().nextInt(live.size()));
			ServerLevel target = Waypoints.levelOf(level.getServer(), end);
			spend(player, level, pos);
			BlockPos to = end.pos();
			target.getChunk(to.getX() >> 4, to.getZ() >> 4);
			player.omni$teleportTo(target, to.getX() + 0.5, to.getY() + 1.0, to.getZ() + 0.5, java.util.Set.of(), player.getYRot(), player.getXRot(), true);
			player.fallDistance = 0;
			target.sendParticles(com.omnispell.compat.Particles.dust(Waypoints.COLORS[index], 1.4f), to.getX() + 0.5, to.getY() + 1.6, to.getZ() + 0.5, 30, 0.3, 0.8, 0.3, 0.0);
			target.playSound(null, to, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.8f, 1.2f);
			Waypoints.Pair pair = Waypoints.pair(level.getServer(), Waypoints.pairAt(target, to));
			String name = pair == null || pair.name.isEmpty() ? Waypoints.COLOR_NAMES[index] + " waypoint" : pair.name;
			player.omni$sendOverlayMessage(Component.literal(name).withStyle(s -> s.withColor(Waypoints.COLORS[index])));
		} else if (parts[1].equals("r")) {
			if (index < 1 || index >= REALMS.length) return;
			String why = realmRefusal(player, level, index);
			if (why != null) {
				player.omni$sendOverlayMessage(Component.literal(why).withStyle(ChatFormatting.GRAY));
				return;
			}
			PlayerData data = PlayerStore.get(player);
			if (key(level, pos).equals(data.summoned)) data.summoned = null; // spent, not taken back
			level.setBlockAndUpdate(pos, state.setValue(SummonedWaypointBlock.REALM, index));
			level.scheduleTick(pos, OmniItems.SUMMONED_WAYPOINT, PORTAL_TICKS);
			level.playSound(null, pos, SoundEvents.END_PORTAL_SPAWN, SoundSource.BLOCKS, 0.5f, 1.4f);
			for (ServerPlayer near : level.players()) {
				if (near.blockPosition().closerThan(pos, 24)) near.sendSystemMessage(Component.literal("A way to " + (index == RAZZA ? "" : "the ") + REALM_NAMES[index] + " stands open for twenty seconds.").withStyle(ChatFormatting.LIGHT_PURPLE));
			}
			through(player, level, pos, index);
		}
	}

	/** A summoned waypoint used for a colour is spent. */
	private static void spend(ServerPlayer player, ServerLevel level, BlockPos pos) {
		PlayerData data = PlayerStore.get(player);
		if (key(level, pos).equals(data.summoned)) data.summoned = null;
		level.removeBlock(pos, false);
		level.sendParticles(ParticleTypes.PORTAL, pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5, 30, 0.3, 0.6, 0.3, 0.4);
	}

	/** Through an open portal to its realm, at the matching place there (Razza's prison has one place only). */
	public static void through(ServerPlayer player, ServerLevel from, BlockPos pos, int realm) {
		player.setPortalCooldown();
		if (realm == RAZZA) {
			if (!PlayerStore.get(player).bosses.contains("ender_dragon")) {
				player.omni$sendOverlayMessage(Component.literal("Razza's prison opens only for those who have slain the Ender Dragon.").withStyle(ChatFormatting.GRAY));
				return;
			}
			RazzaRealm.enter(player, from, pos);
			return;
		}
		ResourceKey<Level> key = realmKey(realm);
		ServerLevel target = key == null ? null : from.getServer().getLevel(key);
		if (target == null || target == from) return;
		double scale = from.dimensionType().coordinateScale() / target.dimensionType().coordinateScale();
		var border = target.getWorldBorder();
		int x = (int) Math.floor(Math.max(border.getMinX() + 16, Math.min(border.getMaxX() - 16, (pos.getX() + 0.5) * scale)));
		int z = (int) Math.floor(Math.max(border.getMinZ() + 16, Math.min(border.getMaxZ() - 16, (pos.getZ() + 0.5) * scale)));
		BlockPos land = landing(target, x, z);
		from.playSound(null, pos, SoundEvents.PORTAL_TRAVEL, SoundSource.BLOCKS, 0.3f, 1.4f);
		player.omni$teleportTo(target, land.getX() + 0.5, land.getY(), land.getZ() + 0.5, java.util.Set.of(), player.getYRot(), player.getXRot(), true);
		player.setPortalCooldown();
		player.fallDistance = 0;
		target.sendParticles(ParticleTypes.REVERSE_PORTAL, land.getX() + 0.5, land.getY() + 1, land.getZ() + 0.5, 40, 0.3, 0.6, 0.3, 0.05);
		player.omni$sendOverlayMessage(Component.literal(REALM_NAMES[realm]).withStyle(ChatFormatting.LIGHT_PURPLE));
	}

	/** A safe place to stand near x, z: on the surface, or under the ceiling of a roofed realm; a small platform if there is none. */
	public static BlockPos landing(ServerLevel level, int x, int z) {
		int[][] offsets = {{0, 0}, {6, 0}, {-6, 0}, {0, 6}, {0, -6}, {12, 12}, {-12, 12}, {12, -12}, {-12, -12}};
		boolean ceiling = level.dimensionType().hasCeiling();
		for (int[] o : offsets) {
			int cx = x + o[0], cz = z + o[1];
			level.getChunk(cx >> 4, cz >> 4);
			int top = ceiling ? Math.min(level.omni$getMaxY(), level.omni$getMinY() + level.getLogicalHeight()) - 3 : level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, cx, cz);
			if (!ceiling) {
				if (top > level.omni$getMinY() + 1 && standable(level, new BlockPos(cx, top, cz))) return new BlockPos(cx, top, cz);
				continue;
			}
			// Under a ceiling: the open spot closest to the middle height.
			int mid = Math.max(level.omni$getMinY() + 8, Math.min(top - 4, 64));
			for (int d = 0; d < top - level.omni$getMinY(); d++) {
				for (int y : new int[]{mid + d, mid - d}) {
					if (y <= level.omni$getMinY() + 1 || y >= top) continue;
					BlockPos p = new BlockPos(cx, y, cz);
					if (standable(level, p)) return p;
				}
			}
		}
		int y = ceiling ? 64 : Math.max(level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), 100);
		y = Math.max(level.omni$getMinY() + 4, Math.min(level.omni$getMaxY() - 6, y));
		BlockPos at = new BlockPos(x, y, z);
		for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
			level.setBlockAndUpdate(at.offset(dx, -1, dz), Blocks.CRYING_OBSIDIAN.defaultBlockState());
			for (int h = 0; h <= 2; h++) level.setBlockAndUpdate(at.offset(dx, h, dz), Blocks.AIR.defaultBlockState());
		}
		return at;
	}

	private static boolean standable(ServerLevel level, BlockPos feet) {
		BlockState below = level.getBlockState(feet.below());
		if (!below.isFaceSturdy(level, feet.below(), net.minecraft.core.Direction.UP) || !below.getFluidState().isEmpty() || below.is(Blocks.MAGMA_BLOCK)) return false;
		for (BlockPos p : new BlockPos[]{feet, feet.above()}) {
			BlockState s = level.getBlockState(p);
			if (!s.getCollisionShape(level, p).isEmpty() || !s.getFluidState().isEmpty() || s.is(Blocks.FIRE) || s.is(Blocks.SOUL_FIRE)) return false;
		}
		return true;
	}
}
