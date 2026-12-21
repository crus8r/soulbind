package com.omnispell.spell;

import com.omnispell.net.OmniNet;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Creatures transmuted for a while. A hostile creature is petrified: turned to stone (or ice), frozen where it stands,
 * unharmed and unharming, solid enough to climb on. Any other creature is transfigured: it becomes another creature
 * (a villager an iron golem, a cow a horse) and comes back as it was, its name, trades and all, when the spell ends.
 * The world never keeps a spell's work: a creature left this way when its ground was unloaded or the server stopped is
 * put right the moment it is seen again.
 */
public final class Transfigure {
	private Transfigure() {
	}

	private static final String PETRIFIED = "omnispell_petrified";
	private static final String HIDDEN = "omnispell_transfigured";
	public static final String STAND_IN = "omnispell_stand_in";

	/** A petrified creature: what it was before, and when it wakes. */
	private record Stone(Mob mob, boolean hadNoAi, boolean wasSilent, String look, long until) {
	}

	/** A transfigured creature: the original, kept unseen where it stood, and the creature standing in for it. */
	private record Swap(LivingEntity original, Mob standIn, boolean hadNoAi, boolean wasSilent, boolean wasInvisible, long until) {
	}

	private static final Map<UUID, Stone> STONES = new HashMap<>();
	private static final Map<UUID, Swap> SWAPS = new HashMap<>();
	/** On the server: every creature set aside (petrified, or kept unseen while another stands in). */
	private static final Set<UUID> INERT = ConcurrentHashMap.newKeySet();
	/** On each player's game, by entity id: those petrified (solid, stone to look at), and those kept unseen. */
	public static final Map<Integer, String> CLIENT = new ConcurrentHashMap<>();

	/** Is this creature set aside by a spell: not to be struck, pushed or picked out? Works on the server and on each player's game. */
	public static boolean inert(Entity e) {
		return e.level().isClientSide() ? CLIENT.containsKey(e.getId()) : INERT.contains(e.getUUID());
	}

	/** Is it a petrified creature, solid enough to stand on? */
	public static boolean solid(Entity e) {
		if (e.level().isClientSide()) {
			String look = CLIENT.get(e.getId());
			return look != null && !look.equals("hidden");
		}
		return STONES.containsKey(e.getUUID());
	}

	public static boolean petrifiable(LivingEntity e) {
		return e instanceof Mob && e instanceof Enemy && e.isAlive() && com.omnispell.boss.Bosses.defOf(e) == null && !MobControl.immune(e) && e.getMaxHealth() <= 100
				&& !Conjuring.isConjured(e) && !STONES.containsKey(e.getUUID());
	}

	public static boolean transfigurable(LivingEntity e) {
		return !(e instanceof Enemy) && reshapable(e) && e.getMaxHealth() <= 100;
	}

	/** Can this creature be hidden away behind another shape for a while, friend or monster? */
	static boolean reshapable(LivingEntity e) {
		return e instanceof Mob && !(e instanceof Player) && e.isAlive() && com.omnispell.boss.Bosses.defOf(e) == null && !MobControl.immune(e)
				&& !Conjuring.isConjured(e) && !e.getTags().contains(Summons.TAG) && !e.getTags().contains(STAND_IN) && !SWAPS.containsKey(e.getUUID())
				&& !com.omnispell.familiar.Familiars.isFamiliar(e) && !STONES.containsKey(e.getUUID());
	}

	private static void tell(ServerLevel level, Entity e, String look) {
		OmniNet.Inert packet = new OmniNet.Inert(e.getId(), look);
		for (ServerPlayer viewer : level.players()) ServerPlayNetworking.send(viewer, packet);
	}

	// ------------------------------------------------------------------ petrify

	/** Turns a hostile creature to stone (or ice) for a while. */
	public static boolean petrify(ServerLevel level, Mob mob, String look, int ticks) {
		if (!petrifiable(mob)) return false;
		STONES.put(mob.getUUID(), new Stone(mob, mob.isNoAi(), mob.isSilent(), look, Tasks.now() + ticks));
		INERT.add(mob.getUUID());
		mob.addTag(PETRIFIED);
		mob.setNoAi(true);
		mob.setTarget(null);
		mob.getNavigation().stop();
		mob.setDeltaMovement(Vec3.ZERO);
		mob.setSilent(true);
		mob.clearFire();
		tell(level, mob, look);
		level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, (look.equals("ice") ? Blocks.PACKED_ICE : Blocks.STONE).defaultBlockState()),
				mob.getX(), mob.getY() + mob.getBbHeight() / 2, mob.getZ(), 30, 0.4, 0.6, 0.4, 0.1);
		level.playSound(null, mob.blockPosition(), look.equals("ice") ? SoundEvents.GLASS_PLACE : SoundEvents.STONE_PLACE, SoundSource.HOSTILE, 1.0f, 0.6f);
		return true;
	}

	private static void wake(Stone s) {
		STONES.remove(s.mob().getUUID());
		INERT.remove(s.mob().getUUID());
		Mob mob = s.mob();
		mob.removeTag(PETRIFIED);
		if (mob.isRemoved()) return;
		mob.setNoAi(s.hadNoAi());
		mob.setSilent(s.wasSilent());
		if (mob.level() instanceof ServerLevel level) {
			tell(level, mob, "none");
			level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, (s.look().equals("ice") ? Blocks.PACKED_ICE : Blocks.STONE).defaultBlockState()),
					mob.getX(), mob.getY() + mob.getBbHeight() / 2, mob.getZ(), 20, 0.4, 0.6, 0.4, 0.1);
		}
	}

	// ------------------------------------------------------------------ transfigure

	/** The creature a transfiguration can make: a peaceful one, or a golem. Never a hostile one. */
	public static EntityType<?> typeFor(String into) {
		if (into == null) return null;
		EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.withDefaultNamespace(into));
		if (type == null || type == net.minecraft.world.entity.EntityType.PIG && !into.equals("pig")) return null;
		return switch (type.getCategory()) {
			case MONSTER -> null;
			default -> type;
		};
	}

	/** Turns a creature into another for a while; it comes back as it was. */
	public static boolean transfigure(ServerPlayer caster, LivingEntity original, EntityType<?> into, int ticks) {
		if (!reshapable(original) || original.getType() == into) return false;
		// someone else's pet (a friend's wolf, horse or tamed dragon) is theirs: only its owner may change it
		if (original instanceof net.minecraft.world.entity.OwnableEntity pet && pet.getOwnerUUID() != null && !pet.getOwnerUUID().equals(caster.getUUID())) return false;
		ServerLevel level = (ServerLevel) original.level();
		Entity made = into.create(level);
		if (!(made instanceof Mob standIn)) {
			if (made != null) made.discard();
			return false;
		}
		standIn.omni$snapTo(original.getX(), original.getY(), original.getZ(), original.getYRot(), original.getXRot());
		standIn.setPersistenceRequired();
		standIn.addTag(STAND_IN);
		if (original.hasCustomName()) standIn.setCustomName(original.getCustomName());
		if (standIn instanceof net.minecraft.world.entity.animal.IronGolem golem) golem.setPlayerCreated(true); // it stands with its village and its caster
		if (standIn instanceof net.minecraft.world.entity.TamableAnimal pet) pet.tame(caster);
		Mob mob = original instanceof Mob m ? m : null;
		SWAPS.put(original.getUUID(), new Swap(original, standIn, mob != null && mob.isNoAi(), original.isSilent(), original.isInvisible(), Tasks.now() + ticks));
		INERT.add(original.getUUID());
		original.addTag(HIDDEN);
		if (mob != null) {
			mob.setNoAi(true);
			mob.getNavigation().stop();
		}
		original.setDeltaMovement(Vec3.ZERO);
		original.setSilent(true);
		original.setInvisible(true);
		level.addFreshEntity(standIn);
		tell(level, original, "hidden");
		Fx.helix(level, original.position(), 2.0, 0.6, 0xB080FF, ParticleTypes.WITCH);
		level.playSound(null, original.blockPosition(), SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.NEUTRAL, 1.0f, 1.2f);
		return true;
	}

	/** The original comes back, where its stand-in last stood, and the stand-in is gone. */
	private static void restore(Swap s) {
		SWAPS.remove(s.original().getUUID());
		INERT.remove(s.original().getUUID());
		LivingEntity original = s.original();
		Mob standIn = s.standIn();
		Vec3 at = standIn.isRemoved() ? original.position() : standIn.position();
		if (!standIn.isRemoved()) standIn.discard();
		original.removeTag(HIDDEN);
		if (original.isRemoved()) return;
		if (original.level() == standIn.level()) original.teleportTo(at.x, at.y, at.z);
		if (original instanceof Mob mob) mob.setNoAi(s.hadNoAi());
		original.setSilent(s.wasSilent());
		original.setInvisible(s.wasInvisible());
		if (original.level() instanceof ServerLevel level) {
			tell(level, original, "none");
			level.sendParticles(ParticleTypes.POOF, at.x, at.y + 1, at.z, 14, 0.3, 0.5, 0.3, 0.02);
		}
	}

	// ------------------------------------------------------------------ keeping them

	public static void tick(MinecraftServer server) {
		long now = Tasks.now();
		if (!STONES.isEmpty()) for (Stone s : List.copyOf(STONES.values())) {
			if (s.mob().isRemoved() || now >= s.until()) wake(s);
			else if (s.mob().isNoAi()) s.mob().setDeltaMovement(0, Math.min(0, s.mob().getDeltaMovement().y), 0); // stone does not walk
		}
		if (!SWAPS.isEmpty()) for (Swap s : List.copyOf(SWAPS.values())) {
			// it ends on time, or as soon as the stand-in falls (the original is never harmed for it)
			if (now >= s.until() || s.standIn().isRemoved() || !s.standIn().isAlive() || s.original().isRemoved()) restore(s);
		}
	}

	/** Nothing harms a creature set aside: a statue cannot be broken, nor can the one kept unseen. */
	public static boolean allowDamage(LivingEntity e) {
		return !INERT.contains(e.getUUID());
	}

	/** A creature seen again after its ground was unloaded, or the server stopped, while a spell held it: put right. */
	public static void onEntityLoad(Entity e) {
		var tags = e.getTags();
		if (tags.contains(PETRIFIED) && !STONES.containsKey(e.getUUID()) && e instanceof Mob mob) {
			mob.removeTag(PETRIFIED);
			mob.setNoAi(false);
			mob.setSilent(false);
		}
		if (tags.contains(HIDDEN) && !SWAPS.containsKey(e.getUUID()) && e instanceof LivingEntity living) {
			living.removeTag(HIDDEN);
			if (living instanceof Mob mob) mob.setNoAi(false);
			living.setSilent(false);
			living.setInvisible(false);
		}
		if (tags.contains(STAND_IN)) {
			boolean ours = false;
			for (Swap s : SWAPS.values()) if (s.standIn().getUUID().equals(e.getUUID())) ours = true;
			if (!ours) e.discard();
		}
	}

	/** A player who joins sees the statues already standing, and does not see those kept unseen. */
	public static void showTo(ServerPlayer viewer) {
		for (Stone s : STONES.values()) if (s.mob().level() == viewer.level()) ServerPlayNetworking.send(viewer, new OmniNet.Inert(s.mob().getId(), s.look()));
		for (Swap s : SWAPS.values()) if (s.original().level() == viewer.level()) ServerPlayNetworking.send(viewer, new OmniNet.Inert(s.original().getId(), "hidden"));
	}

	/** The server is stopping: every creature goes back as it was before the world is saved. */
	public static void clear() {
		for (Stone s : List.copyOf(STONES.values())) wake(s);
		for (Swap s : List.copyOf(SWAPS.values())) restore(s);
		STONES.clear();
		SWAPS.clear();
		INERT.clear();
	}

	// ------------------------------------------------------------------ the spells

	public static int petrifySeconds(int tier) {
		return 8 + 4 * tier;
	}

	public static int transfigureSeconds(int tier) {
		return 20 + 10 * tier;
	}

	/** Petrify: the hostile creatures around where you look turn to stone (ice, for ice magic) for a while. */
	static boolean castPetrify(Cast c) {
		int tier = Math.max(1, Math.min(5, c.spell.tier));
		Vec3 at = Targeting.point(c.player, Math.max(16, c.range));
		double radius = 3 + tier + (c.spell.hasCharge("Maxima") ? 2 : 0);
		String look = "ice".equals(c.spell.element) || "ice".equals(AttackForms.element(c.spell)) ? "ice" : "stone";
		int ticks = (int) (petrifySeconds(tier) * 20 * (c.spell.hasCharge("Duratus") ? 1.6 : 1.0));
		int done = 0;
		for (LivingEntity e : Targeting.around(c.player, at, radius, false)) {
			if (e instanceof Mob mob && petrify(c.level, mob, look, ticks)) done++;
		}
		if (done == 0) return c.fail("There is nothing hostile there to turn to stone.");
		return true;
	}

	/** Transfigure: the creature you look at, and others of its kind nearby, become another creature for a while. */
	static boolean castTransfigure(Cast c) {
		int tier = Math.max(1, Math.min(5, c.spell.tier));
		String into = c.spell.plan != null && c.spell.plan.into != null ? c.spell.plan.into : "iron_golem";
		EntityType<?> type = typeFor(into);
		if (type == null) return c.fail("That is no creature a spell can make.");
		LivingEntity first = Targeting.entity(c.player, Math.max(16, c.range));
		if (first == null) {
			Vec3 at = Targeting.point(c.player, Math.max(16, c.range));
			for (LivingEntity e : Targeting.around(c.player, at, 4, false)) if (transfigurable(e)) {
				first = e;
				break;
			}
		}
		if (first == null) return c.fail("There is no creature there to transfigure.");
		if (first instanceof Enemy) return c.fail(first.getName().getString() + " is hostile: it cannot be made into another creature, only turned to stone.");
		if (first instanceof net.minecraft.world.entity.OwnableEntity pet && pet.getOwnerUUID() != null && !pet.getOwnerUUID().equals(c.player.getUUID()))
			return c.fail(first.getName().getString() + " belongs to someone else: only its owner can transfigure it.");
		int ticks = (int) (transfigureSeconds(tier) * 20 * (c.spell.hasCharge("Duratus") ? 1.6 : 1.0));
		int done = transfigure(c.player, first, type, ticks) ? 1 : 0;
		int more = 1 + tier;
		List<LivingEntity> kin = new ArrayList<>();
		for (LivingEntity e : Targeting.around(c.player, first.position(), 3 + tier, false)) if (e != first && e.getType() == first.getType()) kin.add(e);
		kin.sort((a, b) -> Double.compare(a.distanceToSqr(c.player), b.distanceToSqr(c.player)));
		for (LivingEntity e : kin) {
			if (more-- <= 0) break;
			if (transfigure(c.player, e, type, ticks)) done++;
		}
		if (done == 0) return c.fail(first.getName().getString() + " cannot be transfigured.");
		c.player.omni$sendOverlayMessage(Component.literal(done + " transfigured."));
		return true;
	}
}
