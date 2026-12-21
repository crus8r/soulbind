package com.omnispell.spell;

import com.omnispell.Omnispell;
import com.omnispell.item.Attire;
import com.omnispell.item.WandItem;
import com.omnispell.player.Mana;
import com.omnispell.player.ManaPool;
import com.omnispell.player.PlayerStore;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Casting a ritual: channelled three seconds a part, each part taking hold as its time is done. Broken off, what was
 * finished stays and the rest is lost. What a ritual makes stands for a while (a storm, a guard, a keep); while it
 * stands, the reserve it drew on holds half as much, and casting it again renews it instead of making a second.
 */
public final class RitualCast {
	private RitualCast() {
	}

	/** One block a ritual put in the world, to be put back as it was when the ritual fades. */
	static final class Placed {
		final BlockPos pos;
		final BlockState before;
		BlockState solid;
		BlockState now;
		long journal; // its note in case the game crashes before it fades

		Placed(BlockPos pos, BlockState before, BlockState now) {
			this.pos = pos;
			this.before = before;
			this.solid = now;
			this.now = now;
		}
	}

	/** Something a standing ritual does again and again while it lasts. Returns false once it is done. */
	interface Pulse {
		boolean tick(Standing st, long age);
	}

	/** A ritual whose working is still in the world. */
	public static final class Standing {
		final UUID owner;
		final Spell spell;
		final ManaPool pool;
		final ServerLevel level;
		final Vec3 center;
		final Direction facing;
		double radius;
		final long start;
		long ends;
		final int total;
		boolean warned;
		boolean glass;
		final List<Placed> blocks = new ArrayList<>();
		final Map<BlockPos, Placed> at = new HashMap<>(); // the same, by place
		final List<UUID> creatures = new ArrayList<>();
		final List<Pulse> pulses = new ArrayList<>();
		final List<UUID> clad = new ArrayList<>(); // those wearing its armor
		final List<Runnable> onEnd = new ArrayList<>();

		Standing(ServerPlayer owner, Spell spell, Vec3 center, Direction facing, int ticks) {
			this.owner = owner.getUUID();
			this.spell = spell;
			this.pool = Ritual.pool(spell);
			this.level = ((net.minecraft.server.level.ServerLevel) owner.level());
			this.center = center;
			this.facing = facing;
			this.radius = Ritual.radius(spell);
			this.start = Tasks.now();
			this.total = ticks;
			this.ends = start + ticks;
		}

		long left() {
			return ends - Tasks.now();
		}

		/** A later part widens what the ritual covers. */
		void widen(double factor) {
			radius *= factor;
		}

		/** A later part draws it out: a share of its whole time more. */
		void lengthen(double share) {
			ends += (long) (total * share);
			for (UUID id : creatures) Summons.extend(id, (int) left() + 40);
		}
	}

	private static final class Channel {
		final UUID player;
		final Spell spell;
		final ItemStack wand;
		final Vec3 start;
		final int parts;
		final double perPart;
		final ManaPool pool;
		final Standing renewing; // casting a ritual that still stands renews it
		final long began;
		int done;
		RitualWorks.Ctx ctx;

		Channel(ServerPlayer player, Spell spell, ItemStack wand, int parts, double perPart, ManaPool pool, Standing renewing) {
			this.player = player.getUUID();
			this.spell = spell;
			this.wand = wand;
			this.start = player.position();
			this.parts = parts;
			this.perPart = perPart;
			this.pool = pool;
			this.renewing = renewing;
			this.began = Tasks.now();
		}

		int length() {
			return renewing != null ? 60 : Ritual.channelTicks(parts);
		}
	}

	private static final Map<UUID, Channel> CHANNELS = new HashMap<>();
	private static final List<Standing> STANDING = new ArrayList<>();

	public static boolean channelling(ServerPlayer player) {
		return CHANNELS.containsKey(player.getUUID());
	}

	/** Off for now, so rituals are easy to try out: when on, casting one needs a wizard's hat, robe or boots. */
	public static boolean attireRequired = false;

	public static boolean wearsAttire(ServerPlayer player) {
		for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
			if (Attire.isAttire(player.getItemBySlot(slot))) return true;
		}
		return false;
	}

	private static void say(ServerPlayer player, String text, ChatFormatting colour) {
		player.omni$sendOverlayMessage(Component.literal(text).withStyle(colour));
	}

	/** The same ritual of this caster, still standing, or null. */
	static Standing standing(UUID owner, String spellId) {
		for (Standing st : STANDING) if (st.owner.equals(owner) && st.spell.id.equals(spellId) && st.left() > 0) return st;
		return null;
	}

	/** How much of a reserve its owner has while rituals drawing on it stand: half, a quarter, an eighth... */
	public static double poolFactor(ServerPlayer player, ManaPool pool) {
		if (STANDING.isEmpty()) return 1.0;
		int n = 0;
		for (Standing st : STANDING) if (st.owner.equals(player.getUUID()) && st.pool == pool && st.left() > 0) n++;
		return Math.pow(0.5, n);
	}

	/** Begins channelling a ritual from a wand. */
	public static void begin(ServerPlayer player, ItemStack wand, Spell spell) {
		if (alreadyChannelling(player)) return;
		if (attireRequired && !wearsAttire(player) && !player.getAbilities().instabuild) {
			say(player, "A ritual needs a wizard's hat, robe or boots to be cast.", ChatFormatting.GRAY);
			return;
		}
		long left = Casting.cooldownLeft(player, spell.id);
		if (left > 0) {
			say(player, spell.label() + " — " + (left >= 1200 ? (left / 1200) + "m " + ((left % 1200) / 20) + "s" : String.format("%.1fs", left / 20.0)), ChatFormatting.GRAY);
			return;
		}
		if (spell.ritual == null) Ritual.readLocally(spell);
		ManaPool pool = Ritual.pool(spell);
		Standing renewing = standing(player.getUUID(), spell.id);
		int parts = Ritual.parts(spell);
		double max = Mana.max(player, pool);
		if (renewing != null) max *= 2; // its own halving does not count against renewing it
		double total = max * Ritual.manaShare(spell) * Casting.discount(spell);
		if (renewing != null) total /= Math.max(2, parts); // renewing costs one part's share
		if (!player.getAbilities().instabuild && Mana.available(player, pool) < total - 0.01) {
			say(player, "Not enough " + pool.label + " mana for " + spell.label() + " (" + (int) Math.ceil(total) + " needed).", ChatFormatting.GRAY);
			return;
		}
		Channel ch = new Channel(player, spell, wand, parts, total / (renewing != null ? 1 : parts), pool, renewing);
		CHANNELS.put(player.getUUID(), ch);
		ServerLevel level = ((net.minecraft.server.level.ServerLevel) player.level());
		level.playSound(null, player.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.8f, 0.7f);
		level.playSound(null, player.blockPosition(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 1.0f, 0.5f);
		say(player, renewing != null ? "You renew " + spell.label() + "..." : "You begin the ritual of " + spell.label() + "...", ChatFormatting.LIGHT_PURPLE);
	}

	private static boolean alreadyChannelling(ServerPlayer player) {
		if (!channelling(player)) return false;
		say(player, "You are already channelling a ritual.", ChatFormatting.GRAY);
		return true;
	}

	/** A heavy blow breaks off a ritual being channelled: a quarter or more of the caster's health at once. */
	public static void afterHurt(LivingEntity entity, float amount) {
		if (!(entity instanceof ServerPlayer player)) return;
		Channel ch = CHANNELS.get(player.getUUID());
		if (ch != null && amount >= player.getMaxHealth() * 0.25f) interrupt(player, ch, "A blow breaks your concentration.");
	}

	public static void tick(MinecraftServer server) {
		if (!CHANNELS.isEmpty()) {
			for (Channel ch : List.copyOf(CHANNELS.values())) {
				ServerPlayer player = server.getPlayerList().getPlayer(ch.player);
				if (player == null || !player.isAlive()) {
					CHANNELS.remove(ch.player);
					continue;
				}
				com.omnispell.costume.Tint.enter(player);
				channel(player, ch);
			}
		}
		if (STANDING.isEmpty()) return;
		long now = Tasks.now();
		for (Standing st : List.copyOf(STANDING)) {
			long left = st.ends - now;
			ServerPlayer owner = server.getPlayerList().getPlayer(st.owner);
			com.omnispell.costume.Tint.enter(owner);
			if (left <= 0 || owner == null) {
				end(st);
				continue;
			}
			long age = now - st.start;
			if (age % 10 == 0 && owner.level() == st.level) { // it does not follow its caster into another realm
				// a pulse may start others (a black hole's torn-up blocks): they join the list, and run from the next round
				for (Pulse p : List.copyOf(st.pulses)) {
					boolean going;
					try {
						going = p.tick(st, age);
					} catch (Exception e) {
						Omnispell.LOG.error("Ritual pulse failed", e);
						going = false;
					}
					if (!going) st.pulses.remove(p);
				}
			}
			if (!st.warned && st.total > 2400 && left <= 1200 && "conjuration".equals(Ritual.kind(st.spell))) {
				st.warned = true;
				owner.sendSystemMessage(Component.literal("Your " + st.spell.label() + " will fade in one minute.").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
			}
			if (!st.glass && !st.blocks.isEmpty() && left <= Math.min(600, st.total / 4)) {
				st.glass = true;
				toGlass(st);
			}
			if (!st.blocks.isEmpty() && left <= 200 && left > 0 && left % 5 == 0) crumble(st, (int) left);
		}
	}

	private static void channel(ServerPlayer player, Channel ch) {
		ServerLevel level = ((net.minecraft.server.level.ServerLevel) player.level());
		long now = Tasks.now();
		long age = now - ch.began;
		if (player.position().distanceToSqr(ch.start) > 1.6 * 1.6) {
			interrupt(player, ch, "You moved, and the ritual breaks off.");
			return;
		}
		if (WandItem.heldWand(player).isEmpty()) {
			interrupt(player, ch, "You lowered your wand, and the ritual breaks off.");
			return;
		}
		int length = ch.length();
		int partTicks = ch.renewing != null ? length : 60;
		// runes wheel about the caster, faster as each part draws near
		int colour = Fx.color(ch.spell.ritual == null || ch.spell.ritual.color == null ? "violet" : ch.spell.ritual.color);
		double turn = age * (0.12 + 0.02 * ch.done);
		for (int i = 0; i < 3; i++) {
			double a = turn + i * Math.PI * 2 / 3;
			double r = 1.6 + 0.2 * ch.done;
			level.sendParticles(com.omnispell.compat.Particles.dust(colour, 1.2f), player.getX() + Math.cos(a) * r, player.getY() + 0.1 + (age % 40) / 40.0 * 2.2, player.getZ() + Math.sin(a) * r, 1, 0, 0, 0, 0);
		}
		if (age % 4 == 0) level.sendParticles(ParticleTypes.ENCHANT, player.getX(), player.getY() + 2.2, player.getZ(), 6, 0.6, 0.3, 0.6, 0.8);
		if (age % 20 == 0) {
			StringBuilder bar = new StringBuilder();
			int cells = ch.renewing != null ? 3 : ch.parts * 3;
			int lit = (int) Math.min(cells, age * cells / Math.max(1, length));
			for (int i = 0; i < cells; i++) bar.append(i < lit ? '▰' : '▱');
			String what = ch.renewing != null ? "Renewing" : "Part " + Math.min(ch.parts, ch.done + 1) + " of " + ch.parts;
			say(player, "✦ " + ch.spell.label() + " · " + what + "  " + bar, ChatFormatting.LIGHT_PURPLE);
			level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 0.6f, 0.6f + 0.15f * ch.done);
		}
		if (age > 0 && age % partTicks == 0) {
			if (!pay(player, ch)) {
				interrupt(player, ch, "Your " + ch.pool.label + " mana runs dry, and the ritual breaks off.");
				return;
			}
			if (ch.renewing != null) {
				renew(player, ch.renewing);
				finish(player, ch, true);
				return;
			}
			try {
				takeHold(player, ch, ch.done);
			} catch (Exception e) {
				Omnispell.LOG.error("Ritual {} failed at part {}", ch.spell.id, ch.done + 1, e);
			}
			if (ch.ctx != null && ch.ctx.noRoom) { // the place is taken: nothing is raised, and what was paid comes back
				CHANNELS.remove(ch.player);
				if (ch.ctx.st != null) STANDING.remove(ch.ctx.st);
				if (!player.getAbilities().instabuild) {
					double[] mana = PlayerStore.get(player).mana;
					mana[ch.pool.ordinal()] = Math.min(Mana.max(player, ch.pool), mana[ch.pool.ordinal()] + ch.perPart);
				}
				Casting.putCooldown(player, ch.spell.id, 100);
				player.level().playSound(null, player.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 1.0f, 0.8f);
				say(player, "There isn't room here: something already stands where " + ch.spell.label() + " would rise. Find more open ground.", ChatFormatting.RED);
				PlayerStore.syncVitals(player);
				return;
			}
			ch.done++;
			if (ch.done >= ch.parts) finish(player, ch, false);
		}
	}

	private static boolean pay(ServerPlayer player, Channel ch) {
		if (player.getAbilities().instabuild) return true;
		double have = Mana.available(player, ch.pool);
		if (have < ch.perPart * 0.98) return false;
		Mana.spend(player, ch.pool, ch.perPart);
		PlayerStore.syncVitals(player);
		return true;
	}

	/** One part takes hold: the first lays down the working, each after it adds its layer. */
	private static void takeHold(ServerPlayer player, Channel ch, int index) {
		ServerLevel level = ((net.minecraft.server.level.ServerLevel) player.level());
		if (index == 0) {
			Cast cast = new Cast(player, ch.wand, ch.spell);
			Vec3 at = RitualWorks.placeFor(player, ch.spell);
			Direction facing = player.getDirection();
			int seconds = Ritual.seconds(ch.spell);
			Standing st = seconds > 0 ? new Standing(player, ch.spell, at, facing, seconds * 20) : null;
			ch.ctx = new RitualWorks.Ctx(player, level, ch.spell, cast, at, facing, st);
			if (st != null) STANDING.add(st);
			RitualWorks.working(ch.ctx);
		} else {
			for (Spell.Layer layer : ch.spell.ritual.layers) {
				if (layer.part == index + 1) RitualWorks.layer(ch.ctx, layer);
			}
		}
		level.playSound(null, player.blockPosition(), SoundEvents.ILLUSIONER_CAST_SPELL, SoundSource.PLAYERS, 1.0f, 0.8f + 0.1f * index);
		level.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 1, player.getZ(), 30, 0.8, 1.2, 0.8, 0.12);
	}

	private static void finish(ServerPlayer player, Channel ch, boolean renewed) {
		CHANNELS.remove(ch.player);
		Casting.putCooldown(player, ch.spell.id, cooldownTicks(player, ch, renewed ? 0.25 : 1.0));
		if (ch.ctx != null) RitualWorks.complete(ch.ctx);
		player.level().playSound(null, player.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 1.0f, 1.0f);
		say(player, renewed ? ch.spell.label() + " is renewed." : "The ritual of " + ch.spell.label() + " is complete.", ChatFormatting.LIGHT_PURPLE);
		PlayerStore.syncVitals(player);
	}

	private static void interrupt(ServerPlayer player, Channel ch, String why) {
		CHANNELS.remove(ch.player);
		ServerLevel level = ((net.minecraft.server.level.ServerLevel) player.level());
		level.playSound(null, player.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 1.0f, 0.8f);
		level.sendParticles(ParticleTypes.SMOKE, player.getX(), player.getY() + 1, player.getZ(), 20, 0.6, 0.8, 0.6, 0.02);
		if (ch.renewing != null || ch.done == 0) {
			Casting.putCooldown(player, ch.spell.id, 200);
			say(player, why + " It never took hold.", ChatFormatting.RED);
		} else {
			if (ch.ctx != null) RitualWorks.complete(ch.ctx);
			Casting.putCooldown(player, ch.spell.id, cooldownTicks(player, ch, Math.max(0.5, ch.done / (double) ch.parts)));
			say(player, why + " " + ch.done + " of " + ch.parts + " parts took hold.", ChatFormatting.GOLD);
		}
		PlayerStore.syncVitals(player);
	}

	private static long cooldownTicks(ServerPlayer player, Channel ch, double factor) {
		double seconds = Ritual.cooldownSeconds(ch.spell) * factor;
		seconds *= 1.0 - Math.min(40.0, new Cast(player, ch.wand, ch.spell).core.haste + com.omnispell.item.Amulets.haste(player) + Mana.alacrityPercent(player)) / 100.0;
		if (Casting.infinity(ch.spell)) seconds *= 0.15;
		return Math.max(20, Math.round(seconds * 20));
	}

	/** Casting a ritual that still stands: its time begins anew, its stone is made whole, and its fallen guards return. */
	private static void renew(ServerPlayer player, Standing st) {
		st.ends = Tasks.now() + st.total;
		st.warned = false;
		if (st.glass) {
			st.glass = false;
			for (Placed p : st.blocks) {
				if (st.level.getBlockState(p.pos).is(p.now.getBlock()) && p.now != p.solid) {
					st.level.setBlock(p.pos, p.solid, 2);
					p.now = p.solid;
					Masonry.mark(st.level, p.pos, p.now);
				}
			}
		}
		for (UUID id : st.creatures) {
			Entity e = st.level.getEntity(id);
			if (e != null) Summons.extend(e, st.total + 40);
		}
		RitualWorks.replenish(player, st);
	}

	// ------------------------------------------------------------------ what a standing ritual leaves

	/** Records a block a conjured ritual placed. */
	static void placed(Standing st, BlockPos pos, BlockState before, BlockState now) {
		Placed earlier = st.at.get(pos);
		if (earlier != null) { // its own work changed again (one tree grown through another): what was there first is what goes back
			earlier.now = earlier.solid = now;
			Leftovers.now(earlier.journal, now);
			Masonry.mark(st.level, pos, now);
			return;
		}
		Placed p = new Placed(pos.immutable(), before, now);
		st.at.put(p.pos, p);
		p.journal = Leftovers.hold(st.level, p.pos, before, now);
		st.blocks.add(p);
		Masonry.mark(st.level, pos, now);
	}

	private static void toGlass(Standing st) {
		BlockState glass = RitualBuild.glassFor(st.spell).defaultBlockState();
		for (Placed p : st.blocks) {
			if (!RitualBuild.turnsToGlass(p.solid)) continue;
			if (!st.level.getBlockState(p.pos).is(p.now.getBlock())) continue;
			st.level.setBlock(p.pos, glass, 2);
			p.now = glass;
			Masonry.mark(st.level, p.pos, glass);
			Leftovers.now(p.journal, glass);
		}
		if (!st.blocks.isEmpty()) st.level.playSound(null, BlockPos.containing(st.center), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS, 1.5f, 0.6f);
	}

	/** In its last ten seconds the stone comes apart, a share at a time, from the top down. */
	private static void crumble(Standing st, int left) {
		int share = Math.max(1, st.blocks.size() * 5 / 200);
		List<Placed> order = new ArrayList<>(st.blocks);
		order.sort((a, b) -> Integer.compare(b.pos.getY(), a.pos.getY()));
		int taken = 0;
		for (Placed p : order) {
			if (taken >= share) break;
			if (restore(st, p)) taken++;
		}
	}

	private static boolean restore(Standing st, Placed p) {
		if (!st.blocks.remove(p)) return false;
		st.at.remove(p.pos);
		Masonry.unmark(st.level, p.pos);
		Leftovers.release(p.journal);
		BlockState here = st.level.getBlockState(p.pos);
		// what it placed (or the air left where someone broke it) goes back to what was there
		if (here.is(p.now.getBlock()) || here.getBlock() == p.solid.getBlock() || here.isAir() || (!p.now.getFluidState().isEmpty() && !here.getFluidState().isEmpty())) {
			st.level.setBlock(p.pos, p.before, 2 | 16);
			// whoever stands where the land comes back is lifted onto it, never buried in it
			if (!p.before.getCollisionShape(st.level, p.pos).isEmpty()) {
				for (LivingEntity e : st.level.getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(p.pos), LivingEntity::isAlive)) Masonry.liftOnto(st.level, e);
			}
			if (st.level.getRandom().nextInt(6) == 0) st.level.sendParticles(ParticleTypes.POOF, p.pos.getX() + 0.5, p.pos.getY() + 0.5, p.pos.getZ() + 0.5, 2, 0.2, 0.2, 0.2, 0.01);
		}
		return true;
	}

	static boolean isStanding(Standing st) {
		return STANDING.contains(st);
	}

	static void end(Standing st) {
		STANDING.remove(st);
		RitualBuild.forgetGates(st);
		// lowest last, so nothing above is left hanging while it goes
		List<Placed> order = new ArrayList<>(st.blocks);
		order.sort((a, b) -> Integer.compare(b.pos.getY(), a.pos.getY()));
		for (Placed p : order) restore(st, p);
		for (UUID id : st.creatures) {
			Entity e = st.level.getEntity(id);
			if (e != null) Summons.dismiss(e);
		}
		for (Runnable r : st.onEnd) {
			try {
				r.run();
			} catch (Exception e) {
				Omnispell.LOG.error("Ritual ending failed", e);
			}
		}
		ServerPlayer owner = st.level.getServer().getPlayerList().getPlayer(st.owner);
		if (owner != null && Ritual.seconds(st.spell) >= 60) owner.sendSystemMessage(Component.literal(st.spell.label() + " has faded.").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
		if (owner != null) PlayerStore.syncVitals(owner);
	}

	/** The server is stopping: everything conjured goes back as it was, so nothing is left behind in the saved world. */
	public static void clear() {
		for (Standing st : List.copyOf(STANDING)) end(st);
		STANDING.clear();
		CHANNELS.clear();
		RitualBuild.clear();
	}

	/** Standing rituals, for tests and the book. */
	public static List<Standing> standingOf(ServerPlayer player) {
		List<Standing> out = new ArrayList<>();
		for (Standing st : STANDING) if (st.owner.equals(player.getUUID())) out.add(st);
		return out;
	}

	public static int blocksOf(Standing st) {
		return st.blocks.size();
	}

	public static long ticksLeft(Standing st) {
		return st.left();
	}

	public static Spell spellOf(Standing st) {
		return st.spell;
	}

	public static List<UUID> creaturesOf(Standing st) {
		return st.creatures;
	}

	public static boolean warned(Standing st) {
		return st.warned;
	}

	public static double radiusOf(Standing st) {
		return st.radius;
	}

	public static Vec3 centerOf(Standing st) {
		return st.center;
	}

	/** For tests: makes a standing ritual's time run out at once. */
	public static void expireAll(ServerPlayer player) {
		for (Standing st : STANDING) if (st.owner.equals(player.getUUID())) st.ends = Tasks.now();
	}

	/** For tests: brings a standing ritual to its last minute and a bit. */
	public static void ageTo(Standing st, long ticksLeft) {
		st.ends = Tasks.now() + ticksLeft;
	}
}
