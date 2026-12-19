package com.omnispell.spell;

import java.util.Map;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * Statues of you: what a decoy leaves where you stood, and what an effigy raises where you look. A statue is made of
 * the spell's own stuff, if that stuff can make a body (wool from silk, deepslate from earth, wood, moss, ice, snow,
 * sandstone, mud, crystal, obsidian, amber, iron, bone, rot); light, shadow and the illusions make a likeness of you
 * instead. It wears your clothes (or the stuff's own colour where you wear none), stands still with a little health,
 * and hostile creatures nearby turn on it. What it is made of bites back at whatever strikes it.
 */
public final class Effigies {
	private Effigies() {
	}

	/** What each living statue is made of, by its id. */
	private static final Map<LivingEntity, String> STATUES = new java.util.WeakHashMap<>();

	/** What a statue from these words is made of; "likeness" when the words make no body of stuff. */
	public static String kind(Spell spell) {
		String base = null;
		for (String id : spell.words) if (id.startsWith("base:")) base = id.substring(5);
		if (base == null) return "likeness";
		return switch (base) {
			case "Silk" -> "wool";
			case "Earth", "Gravity", "Pressure" -> "deepslate";
			case "Metal", "Magnetism", "Mercury" -> "iron";
			case "Wood" -> "wood";
			case "Thorn" -> "thorn";
			case "Nature", "Verdant", "Vine", "Creature" -> "moss";
			case "Sand", "Dust" -> "sandstone";
			case "Mud" -> "mud";
			case "Crystal" -> "crystal";
			case "Obsidian" -> "obsidian";
			case "Amber" -> "amber";
			case "Ice", "Frost", "Frostbite" -> "ice";
			case "Sleet" -> "snow";
			case "Marrow" -> "bone";
			case "Decay", "Poison" -> "rot";
			default -> "likeness"; // light, shadow, mirage and the rest: an illusion of you, not a body of stuff
		};
	}

	private static Block block(String kind, Spell spell) {
		return switch (kind) {
			case "wool" -> com.omnispell.compat.Colored.WOOL.pick(dye(spell));
			case "deepslate" -> Blocks.COBBLED_DEEPSLATE;
			case "iron" -> Blocks.IRON_BLOCK;
			case "wood", "thorn" -> Blocks.OAK_LOG;
			case "moss" -> Blocks.MOSS_BLOCK;
			case "sandstone" -> Blocks.SANDSTONE;
			case "mud" -> Blocks.PACKED_MUD;
			case "crystal" -> Blocks.AMETHYST_BLOCK;
			case "obsidian" -> Blocks.OBSIDIAN;
			case "amber" -> Blocks.HONEYCOMB_BLOCK;
			case "ice" -> Blocks.PACKED_ICE;
			case "snow" -> Blocks.SNOW_BLOCK;
			case "bone" -> Blocks.BONE_BLOCK;
			case "rot" -> Blocks.MOSSY_COBBLESTONE;
			default -> null;
		};
	}

	/** Silk takes the colour of a colour word (a statue, and the wool that silk builds with). */
	static DyeColor dye(Spell spell) {
		for (String id : spell.words) {
			switch (id) {
				case "attribute:Red" -> { return DyeColor.RED; }
				case "attribute:Orange" -> { return DyeColor.ORANGE; }
				case "attribute:Yellow" -> { return DyeColor.YELLOW; }
				case "attribute:Green" -> { return DyeColor.GREEN; }
				case "attribute:Blue" -> { return DyeColor.BLUE; }
				case "attribute:Indigo" -> { return DyeColor.PURPLE; }
				case "attribute:Violet" -> { return DyeColor.MAGENTA; }
				default -> {
				}
			}
		}
		return DyeColor.WHITE;
	}

	/** Its stuff, for the book. */
	public static String name(String kind) {
		return switch (kind) {
			case "likeness" -> "a perfect likeness of you";
			case "thorn" -> "thorned wood";
			case "rot" -> "rotting stone";
			default -> kind;
		};
	}

	/** What its stuff does to whatever strikes it, for the book; empty when it is only tough. */
	public static String property(String kind) {
		return switch (kind) {
			case "wool", "amber", "mud" -> "it is sticky: whatever strikes it is slowed";
			case "ice", "snow" -> "it is cold: whatever strikes it is chilled and slowed";
			case "moss" -> "it tangles: whatever strikes it is held fast a moment";
			case "thorn", "wood" -> "it splinters: whatever strikes it is hurt back";
			case "iron" -> "it rings like a bell: whatever strikes it is knocked back";
			case "bone" -> "it rattles: whatever strikes it is weakened";
			case "rot" -> "it festers: whatever strikes it is poisoned";
			case "crystal" -> "when it breaks it shatters, cutting the foes around it";
			case "likeness" -> "whatever strikes it is dazzled and loses its way";
			case "deepslate", "sandstone" -> "it is sturdy: it takes more blows to break";
			case "obsidian" -> "it is very tough: it takes many blows to break";
			default -> "";
		};
	}

	/** "A statue of you <where>, made of wool and wearing your clothes. ... until it breaks (it has N hearts) or <until>." */
	public static String describe(Spell spell, String where, int tier, String until) {
		String kind = kind(spell);
		String what = kind.equals("likeness") ? "An illusion of you " + where + ", wearing your clothes" : "A statue of you " + where + ", made of " + name(kind) + " and wearing your clothes";
		String bites = property(kind);
		return what + ". It stands still, and hostile creatures nearby turn on it until it breaks (it has "
				+ Math.round(health(kind, tier) / 2) + " hearts) or " + until + "." + (bites.isEmpty() ? "" : " " + Character.toUpperCase(bites.charAt(0)) + bites.substring(1) + ".");
	}

	/** A little health; the hard stuff more. */
	public static double health(String kind, int tier) {
		double base = 4 + 2 * Math.max(1, Math.min(5, tier));
		return switch (kind) {
			case "obsidian", "iron" -> base * 2;
			case "deepslate", "sandstone", "bone" -> base * 1.5;
			default -> base;
		};
	}

	/** Raises a statue of you at a spot, for {@code ticks}: hostile creatures within {@code radius} turn on it. */
	public static LivingEntity raise(ServerPlayer p, Vec3 at, int ticks, double radius, Spell spell, int tier) {
		ServerLevel level = ((net.minecraft.server.level.ServerLevel) p.level());
		net.minecraft.world.entity.decoration.ArmorStand statue = EntityType.ARMOR_STAND.create(level);
		if (statue == null) return null;
		String kind = kind(spell);
		Block stuff = block(kind, spell);
		statue.snapTo(at.x, at.y, at.z, p.getYRot(), 0);
		statue.setCustomName(p.getName());
		statue.setCustomNameVisible(true);
		((com.omnispell.mixin.StatueMixin) (Object) statue).omnispell$setShowArms(true);
		((com.omnispell.mixin.StatueMixin) (Object) statue).omnispell$setNoBasePlate(true);
		statue.addTag(STATUE_TAG);
		double health = health(kind, tier);
		AttributeInstance max = statue.getAttribute(Attributes.MAX_HEALTH);
		if (max != null) max.setBaseValue(health);
		statue.setHealth((float) health);
		AttributeInstance steady = statue.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
		if (steady != null) steady.setBaseValue(1.0);
		ItemStack head;
		if (stuff == null) {
			head = new ItemStack(Items.PLAYER_HEAD);
			head.set(DataComponents.PROFILE, new ResolvableProfile(p.getGameProfile()));
		} else head = new ItemStack(stuff);
		statue.setItemSlot(EquipmentSlot.HEAD, head);
		int colour = stuff == null ? 0x8B6B4A : stuff.defaultMapColor().col;
		for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
			ItemStack worn = p.getItemBySlot(slot);
			if (!worn.isEmpty()) statue.setItemSlot(slot, worn.copy()); // your own clothes (a mannequin drops nothing)
			else {
				ItemStack leather = new ItemStack(slot == EquipmentSlot.CHEST ? Items.LEATHER_CHESTPLATE : slot == EquipmentSlot.LEGS ? Items.LEATHER_LEGGINGS : Items.LEATHER_BOOTS);
				leather.set(DataComponents.DYED_COLOR, new DyedItemColor(colour, true));
				statue.setItemSlot(slot, leather);
			}
		}
		Summons.track(statue, ticks);
		level.addFreshEntity(statue);
		STATUES.put(statue, kind);
		if (stuff != null) level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, stuff.defaultBlockState()), at.x, at.y + 1, at.z, 24, 0.3, 0.6, 0.3, 0.1);
		else level.sendParticles(ParticleTypes.WITCH, at.x, at.y + 1, at.z, 16, 0.3, 0.6, 0.3, 0.05);
		for (LivingEntity e : Targeting.around(p, at, radius, false)) {
			if (e instanceof Mob mob && mob.getTarget() == p) MobControl.apply(p, e, "decoy", ticks, statue);
			else if (e instanceof Monster) MobControl.apply(p, e, "decoy", ticks, statue);
		}
		return statue;
	}

	public static String kindOf(LivingEntity e) {
		return STATUES.get(e);
	}

	/** A statue is struck: its stuff bites back at whatever struck it, and crystal shatters when it breaks. */
	public static void onHurt(LivingEntity statue, DamageSource source, float amount) {
		String kind = STATUES.get(statue);
		if (kind == null || amount <= 0 || !(statue.level() instanceof ServerLevel level)) return;
		if (source.getEntity() instanceof LivingEntity striker && striker != statue && striker.isAlive() && !(striker instanceof ServerPlayer)) {
			switch (kind) {
				case "wool", "amber", "mud" -> {
					striker.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 2));
					level.sendParticles(ParticleTypes.ITEM_COBWEB, striker.getX(), striker.getY() + 1, striker.getZ(), 8, 0.3, 0.4, 0.3, 0.02);
				}
				case "ice", "snow" -> {
					striker.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 1));
					striker.setTicksFrozen(Math.max(striker.getTicksFrozen(), 160));
					level.sendParticles(ParticleTypes.SNOWFLAKE, striker.getX(), striker.getY() + 1, striker.getZ(), 8, 0.3, 0.4, 0.3, 0.02);
				}
				case "moss" -> striker.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 6));
				case "thorn", "wood" -> striker.hurtServer(level, level.damageSources().thorns(statue), kind.equals("thorn") ? 3f : 2f);
				case "iron" -> {
					Vec3 away = striker.position().subtract(statue.position()).multiply(1, 0, 1);
					if (away.lengthSqr() > 1e-4) {
						away = away.normalize().scale(0.9);
						striker.setDeltaMovement(away.x, 0.35, away.z);
						striker.hurtMarked = true;
					}
					level.playSound(null, statue.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.4f, 1.6f);
				}
				case "bone" -> striker.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 100, 0));
				case "rot" -> striker.addEffect(new MobEffectInstance(MobEffects.POISON, 80, 0));
				case "likeness" -> {
					striker.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 60, 0));
					if (striker instanceof Mob mob) mob.setTarget(null);
				}
				default -> {
				}
			}
		}
		// Crystal shatters when it breaks, cutting the foes around it.
		if (kind.equals("crystal") && amount >= statue.getHealth()) {
			level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.AMETHYST_BLOCK.defaultBlockState()), statue.getX(), statue.getY() + 1, statue.getZ(), 40, 0.6, 0.8, 0.6, 0.2);
			level.playSound(null, statue.blockPosition(), SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.PLAYERS, 1f, 0.8f);
			for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, statue.getBoundingBox().inflate(3), x -> x instanceof Monster && x.isAlive())) {
				e.hurtServer(level, level.damageSources().magic(), 4f);
			}
		}
	}

	/** Whether this is a statue of someone (it may have outlived the map, across a restart: its tag says so). */
	public static boolean isStatue(net.minecraft.world.entity.Entity e) {
		return e instanceof LivingEntity living && (STATUES.containsKey(living) || e.getTags().contains(STATUE_TAG));
	}

	/** A statue struck down: it crumbles where it stands. */
	public static void shatter(net.minecraft.world.entity.decoration.ArmorStand statue) {
		if (statue.level() instanceof ServerLevel level) {
			Block stuff = statue.getItemBySlot(EquipmentSlot.HEAD).getItem() instanceof net.minecraft.world.item.BlockItem held ? held.getBlock() : null;
			if (stuff != null) level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, stuff.defaultBlockState()), statue.getX(), statue.getY() + 1, statue.getZ(), 30, 0.3, 0.6, 0.3, 0.1);
			else level.sendParticles(ParticleTypes.POOF, statue.getX(), statue.getY() + 1, statue.getZ(), 16, 0.3, 0.6, 0.3, 0.05);
		}
		STATUES.remove(statue);
		statue.discard();
	}

	public static final String STATUE_TAG = "omnispell_statue";

	public static void clear() {
		STATUES.clear();
	}
}
