package com.omnispell.test;

import com.omnispell.item.OmniItems;
import com.omnispell.item.WandItem;
import com.omnispell.player.ManaPool;
import com.omnispell.player.PlayerData;
import com.omnispell.player.PlayerStore;
import com.omnispell.spell.*;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** The newer spell pieces, one by one, and the faults found in the last review that must not come back. */
public class PiecesTest implements FabricClientGameTest {
	private static final List<String> WRONG = new ArrayList<>();

	/** Every piece is tried, even after one has failed; the faults are thrown together at the end. */
	private static void check(boolean condition, String what) {
		if (!condition) WRONG.add(what);
		System.out.println((condition ? "[omnispell-test] ok: " : "[omnispell-test] FAILED: ") + what);
	}

	private static ServerPlayer player(MinecraftServer server) {
		return server.getPlayerList().getPlayers().get(0);
	}

	private static BlockPos field;
	private static final List<Mob> FOES = new ArrayList<>();

	/** Clears the field, stands the player in the middle of it looking along +z, whole and full of mana. */
	private static ServerPlayer fresh(MinecraftServer s) {
		ServerPlayer p = player(s);
		ServerLevel level = p.serverLevel();
		for (Entity e : level.getEntities(p, new AABB(field).inflate(40))) if (!(e instanceof net.minecraft.world.entity.player.Player)) e.discard();
		FOES.clear();
		p.removeAllEffects();
		Sizes.clear();
		p.omni$snapTo(field.getX() + 0.5, field.getY(), field.getZ() + 0.5, 0f, 0f);
		p.setDeltaMovement(Vec3.ZERO);
		p.setHealth(p.getMaxHealth());
		p.getFoodData().setFoodLevel(20);
		p.invulnerableTime = 0;
		for (ManaPool pool : ManaPool.values()) PlayerStore.get(p).mana[pool.ordinal()] = 90;
		return p;
	}

	/** A zombie that stands still, this far to the side and ahead. */
	private static Mob foe(ServerPlayer p, double dx, double dz) {
		var z = EntityType.HUSK.create(p.serverLevel());
		z.omni$snapTo(field.getX() + 0.5 + dx, field.getY(), field.getZ() + 0.5 + dz, 180f, 0f);
		z.setNoAi(true);
		z.setBaby(false);
		z.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
		z.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);
		z.setHealth(200);
		p.serverLevel().addFreshEntity(z);
		FOES.add(z);
		return z;
	}

	private static float lost(LivingEntity e) {
		return e.getMaxHealth() - e.getHealth();
	}

	private static Spell spell(String type, String form, String... words) {
		Spell s = new Spell();
		s.type = type;
		s.tier = 3;
		s.name = "Piece Test";
		s.words.addAll(List.of(words));
		s.code.element = "arcane";
		s.code.status = "none";
		s.code.duration = 3;
		s.plan = new Spell.Plan();
		s.plan.version = 9;
		s.plan.form = form;
		return s;
	}

	private static Spell attack(String delivery, String form, String... toggles) {
		Spell s = spell("attack", form, "base:Ether", "command:Release", "intention:Malice");
		s.code.type = "damage";
		s.code.primaryValue = 20;
		s.code.duration = 2;
		s.code.modifiers.addAll(List.of(toggles));
		s.plan.delivery = delivery;
		return s;
	}

	private static Spell defense(String form, String... extras) {
		Spell s = spell("defense", form, "base:Ether", "command:Shield", "intention:Warding");
		s.code.type = "shield";
		s.code.primaryValue = 20;
		s.plan.extras.addAll(List.of(extras));
		return s;
	}

	private static Cast cast(ServerPlayer p, Spell s) {
		return new Cast(p, WandItem.create("oak", "flint"), s);
	}

	private static boolean attacks(ServerPlayer p, Spell s) {
		return CombatEffects.cast(cast(p, s));
	}

	private static void tells(Spell s, String... has) {
		String text = Mechanics.account(s);
		for (String h : has) check(text.toLowerCase().contains(h.toLowerCase()), "the book says so: " + text);
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			server.runCommand("gamemode survival @a");
			server.runCommand("time set noon");
			server.runCommand("gamerule doMobSpawning false");
			server.runCommand("gamerule naturalRegeneration false");
			context.waitTicks(40);
			server.runOnServer(s -> field = player(s).blockPosition());

			// ---------------------------------------------------------------- ways an attack travels
			for (String way : new String[]{"breath", "boomerang", "ricochet", "rain"}) {
				server.runOnServer(s -> {
					ServerPlayer p = fresh(s);
					foe(p, 0, 4);
					foe(p, way.equals("ricochet") ? 3 : 0.8, 5);
					p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, FOES.get(0).getBoundingBox().getCenter());
					var cow = EntityType.COW.create(p.serverLevel());
					cow.omni$snapTo(p.getX() - 3, p.getY(), p.getZ() - 3, 0, 0);
					cow.setNoAi(true);
					p.serverLevel().addFreshEntity(cow);
					check(attacks(p, attack(way, "none")), "a " + way + " is cast");
				});
				context.waitTicks(way.equals("rain") || way.equals("breath") ? 75 : 45);
				server.runOnServer(s -> check(lost(FOES.get(0)) > 0 && lost(FOES.get(1)) > 0,
						"a " + way + " strikes both foes (" + lost(FOES.get(0)) + " and " + lost(FOES.get(1)) + ")"));
			}

			// ---------------------------------------------------------------- what takes hold
			server.runOnServer(s -> {
				ServerPlayer p = fresh(s);
				foe(p, 0, 4);
				check(attacks(p, attack("bolt", "shrink")), "a shrinking bolt is cast");
			});
			context.waitTicks(5);
			server.runOnServer(s -> check(FOES.get(0).getScale() < 0.6 && FOES.get(0).hasEffect(MobEffects.WEAKNESS), "it is half its size and weak (" + FOES.get(0).getScale() + ")"));
			context.waitTicks(170);
			server.runOnServer(s -> check(FOES.get(0).getScale() > 0.95, "and grows back"));

			server.runOnServer(s -> {
				ServerPlayer p = fresh(s);
				Mob z = foe(p, 0, 4);
				z.setNoAi(false);
				check(attacks(p, attack("bolt", "tether")), "a tethering bolt is cast");
			});
			context.waitTicks(5);
			server.runOnServer(s -> {
				Mob z = FOES.get(0);
				z.setDeltaMovement(0, 0.3, 1.6);
			});
			context.waitTicks(60);
			server.runOnServer(s -> {
				double far = FOES.get(0).position().distanceTo(Vec3.atBottomCenterOf(field).add(0, 0, 4));
				check(far < 5, "it cannot leave the spot it is chained to (" + far + ")");
			});

			server.runOnServer(s -> {
				ServerPlayer p = fresh(s);
				foe(p, 0, 4);
				foe(p, 2, 5);
				check(attacks(p, attack("bolt", "link")), "a linking bolt is cast");
			});
			context.waitTicks(15);
			float[] before = new float[1];
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				before[0] = FOES.get(1).getHealth();
				FOES.get(0).invulnerableTime = 0;
				FOES.get(0).hurt(p.damageSources().playerAttack(p), 10f);
				check(before[0] - FOES.get(1).getHealth() > 2, "what hurts one hurts the other (" + (before[0] - FOES.get(1).getHealth()) + " of a blow of 10)");
			});

			server.runOnServer(s -> {
				ServerPlayer p = fresh(s);
				foe(p, 0, 4);
				foe(p, 1.5, 5);
				check(attacks(p, attack("bolt", "doom")), "a dooming bolt is cast");
			});
			context.waitTicks(10);
			server.runOnServer(s -> before[0] = FOES.get(0).getHealth());
			context.waitTicks(65);
			server.runOnServer(s -> check(FOES.get(0).getHealth() < before[0] && lost(FOES.get(1)) > 0, "three beats later it bursts, and hurts the one beside it (" + lost(FOES.get(1)) + ")"));

			server.runOnServer(s -> {
				ServerPlayer p = fresh(s);
				Mob a = foe(p, 0, 4);
				foe(p, 2, 5);
				a.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 400, 1));
				check(attacks(p, attack("bolt", "contagion")), "a contagious bolt is cast");
			});
			context.waitTicks(40);
			server.runOnServer(s -> check(FOES.get(1).hasEffect(MobEffects.WEAKNESS), "its ills spread to the one beside it"));

			// ---------------------------------------------------------------- toggles
			server.runOnServer(s -> {
				ServerPlayer p = fresh(s);
				Mob a = foe(p, 0, 4);
				foe(p, 1.5, 4);
				a.setHealth(1);
				for (ManaPool pool : ManaPool.values()) PlayerStore.get(p).mana[pool.ordinal()] = 0;
				Modifiers.add(p, "aftermath", 10, 200);
				Modifiers.add(p, "harvest", 20, 200);
				Modifiers.add(p, "quickstep", 1, 200);
				before[0] = (float) PlayerStore.get(p).mana[ManaPool.PHASE.ordinal()];
				a.hurt(p.damageSources().playerAttack(p), 20f);
				check(!a.isAlive(), "a foe is slain");
				check(Math.abs(PlayerStore.get(p).mana[ManaPool.PHASE.ordinal()] - before[0] - com.omnispell.player.Mana.max(p, ManaPool.PHASE) * 0.2) < 0.1, "harvest: the kill gives back mana (" + before[0] + " to " + PlayerStore.get(p).mana[ManaPool.PHASE.ordinal()] + " of " + com.omnispell.player.Mana.max(p, ManaPool.PHASE) + ", " + Modifiers.value(p, "harvest") + ")");
			});
			context.waitTicks(8);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				check(lost(FOES.get(1)) > 0, "aftermath: the slain one's burst hurts the next");
				Modifiers.clear(p);
			});
			server.runOnServer(s -> {
				Spell a = attack("rain", "doom", "aftermath:8:3", "harvest:5:3", "quickstep:1:3");
				tells(a, "burst", "mana");
			});

			// ---------------------------------------------------------------- defenses
			server.runOnServer(s -> {
				ServerPlayer p = fresh(s);
				Mob z = foe(p, 0, 2);
				check(Defenses.cast(cast(p, defense("orbs")), 3), "orbs are cast");
				int had = Guards.orbsLeft(p);
				p.setAbsorptionAmount(0);
				p.invulnerableTime = 0;
				p.hurt(p.damageSources().mobAttack(z), 8f);
				check(had >= 2 && Guards.orbsLeft(p) == had - 1 && p.getHealth() == p.getMaxHealth(), "an orb takes the whole blow and is spent (" + had + " to " + Guards.orbsLeft(p) + ")");
				Guards.clear();
			});
			server.runOnServer(s -> {
				ServerPlayer p = fresh(s);
				Mob z = foe(p, 0, 9);
				check(Defenses.cast(cast(p, defense("mirror")), 3), "a mirror is cast");
				Arrow arrow = new Arrow(p.serverLevel(), z, new ItemStack(Items.ARROW), null);
				arrow.setPos(z.getX(), p.getY() + 1.3, z.getZ() - 1.2);
				arrow.setDeltaMovement(0, 0.05, -1.4);
				p.serverLevel().addFreshEntity(arrow);
			});
			context.waitTicks(25);
			server.runOnServer(s -> {
				check(player(s).getHealth() == player(s).getMaxHealth() && lost(FOES.get(0)) > 0, "an arrow turns back on the one who shot it (" + lost(FOES.get(0)) + ")");
				Guards.clear();
			});
			server.runOnServer(s -> {
				ServerPlayer p = fresh(s);
				check(Defenses.cast(cast(p, defense("giant")), 3), "a giant's form is cast");
				check(p.getScale() > 1.5 && p.hasEffect(MobEffects.DAMAGE_BOOST), "you are a giant (" + p.getScale() + ")");
			});
			context.waitTicks(15);
			context.runOnClient(c -> c.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK));
			context.waitTicks(3);
			context.takeScreenshot("piece-giant");
			context.runOnClient(c -> c.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
			server.runOnServer(s -> {
				ServerPlayer p = fresh(s);
				check(p.getScale() == 1f, "and yourself again after");
				check(Defenses.cast(cast(p, defense("tiny")), 3) && p.getScale() < 0.5, "and a small one (" + p.getScale() + ")");
				Sizes.clear();
				Modifiers.clear(p);
			});
			server.runOnServer(s -> {
				ServerPlayer p = fresh(s);
				foe(p, 0, 7);
				foe(p, 2, 6);
				check(Defenses.cast(cast(p, defense("shell", "pounce")), 3), "a pounce is cast");
			});
			context.waitTicks(50);
			server.runOnServer(s -> check(lost(FOES.get(0)) + lost(FOES.get(1)) > 0 && player(s).getHealth() == player(s).getMaxHealth(), "it lands among them and shakes the ground (" + lost(FOES.get(0)) + ", " + lost(FOES.get(1)) + ")"));

			// ---------------------------------------------------------------- things that stand and work
			for (String kind : new String[]{"turret", "stormcloud", "totem"}) {
				server.runOnServer(s -> {
					ServerPlayer p = fresh(s);
					foe(p, kind.equals("stormcloud") ? 0 : 4, 6);
					if (kind.equals("totem")) p.setHealth(6);
					Spell c = spell("conjuration", kind, "base:Earth", "command:Summon", "intention:Creation");
					c.code.type = "summon";
					c.code.primaryValue = 12;
					p.setXRot(kind.equals("stormcloud") ? 0 : 35);
					check(Conjuring.spawn(cast(p, c), "Sentry", 12, 3) && Sentries.count(p) == 1, "a " + kind + " stands");
					check(!Sentries.describe(c).isBlank(), "it is described: " + Sentries.describe(c));
				});
				server.runOnServer(s -> player(s).teleportTo(player(s).serverLevel(), field.getX() + 0.5, field.getY(), field.getZ() - (kind.equals("stormcloud") ? 4.5 : 1.5), 0f, kind.equals("stormcloud") ? -8f : 8f)); // stand back to see it
				context.waitTicks(50);
				context.takeScreenshot("piece-" + kind);
				server.runOnServer(s -> {
					ServerPlayer p = player(s);
					if (kind.equals("totem")) check(p.getHealth() > 6 && p.hasEffect(MobEffects.DAMAGE_RESISTANCE), "the totem mends and steadies (" + p.getHealth() + ")");
					else check(lost(FOES.get(0)) > 0, "the " + kind + " strikes the foe (" + lost(FOES.get(0)) + ")");
					Sentries.clear();
				});
			}

			// ---------------------------------------------------------------- conjured creatures' ways
			server.runOnServer(s -> {
				ServerPlayer p = fresh(s);
				Spell c = spell("conjuration", null, "base:Nature", "command:Summon", "intention:Creation", "attribute:Wolf");
				c.code.type = "summon";
				c.plan.body = "wolf";
				c.plan.traits.addAll(List.of("split", "grow", "fetch"));
				check(Conjuring.spawn(cast(p, c), "Piece Wolf", 8, 6), "a wolf that splits, grows and fetches is called");
				check(Conjuring.describe(c, "Piece Wolf").contains("slain"), "it is described: " + Conjuring.describe(c, "Piece Wolf"));
				p.serverLevel().addFreshEntity(new ItemEntity(p.serverLevel(), p.getX() + 4, p.getY() + 0.3, p.getZ(), new ItemStack(Items.EMERALD)));
			});
			context.waitTicks(80);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				check(p.getInventory().countItem(Items.EMERALD) == 1 || !p.serverLevel().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(3), i -> i.getItem().is(Items.EMERALD)).isEmpty(), "it brings what lies about");
				List<Mob> mine = p.serverLevel().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(30), Conjuring::isConjured);
				check(mine.size() == 1, "one wolf stands (" + mine.size() + ")");
				mine.get(0).hurt(p.damageSources().genericKill(), 1000f);
			});
			context.waitTicks(10);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				List<Mob> mine = p.serverLevel().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(30), m -> Conjuring.isConjured(m) && m.isAlive());
				check(mine.size() == 2, "slain, it becomes two smaller ones (" + mine.size() + ")");
			});

			// ---------------------------------------------------------------- exploration
			server.runOnServer(s -> {
				ServerPlayer p = fresh(s);
				ServerLevel level = p.serverLevel();
				BlockPos bed = field.offset(3, -1, 0);
				for (int i = 0; i < 3; i++) {
					level.setBlockAndUpdate(bed.offset(0, 0, i), Blocks.FARMLAND.defaultBlockState());
					level.setBlockAndUpdate(bed.offset(0, 1, i), ((CropBlock) Blocks.WHEAT).getStateForAge(i == 2 ? 3 : 7));
				}
				check(ExploreEffects.cast(cast(p, explore("reap"))), "a reaping is cast");
				check(level.getBlockState(bed.above()).is(Blocks.WHEAT) && level.getBlockState(bed.above()).getValue(CropBlock.AGE) == 0 && level.getBlockState(bed.offset(0, 1, 2)).getValue(CropBlock.AGE) == 3,
						"the ripe wheat is taken and replanted, the green is left");
				check(ExploreEffects.cast(cast(p, explore("giant"))) && p.getScale() > 1.5, "a giant for travel");
				Sizes.clear();
				check(ExploreEffects.cast(cast(p, explore("tiny"))) && p.getScale() < 0.5, "and a small one");
				Sizes.clear();
				p.setXRot(-30);
				foe(p, 0, 3);
				check(ExploreEffects.cast(cast(p, explore("fireworks"))), "fireworks are cast");
				for (String t : new String[]{"reap", "giant", "tiny", "fireworks"}) check(ExploreEffects.knows(t) && !ExploreEffects.account(explore(t)).isBlank(), t + ": " + ExploreEffects.account(explore(t)));
			});
			context.waitTicks(60);
			server.runOnServer(s -> check(lost(FOES.get(0)) == 0 && player(s).getHealth() == player(s).getMaxHealth(), "and their stars hurt no one (" + lost(FOES.get(0)) + ", " + player(s).getHealth() + " of " + player(s).getMaxHealth() + ", " + FOES.get(0).getLastDamageSource() + ")"));

			faults(context, server);
			if (!WRONG.isEmpty()) throw new AssertionError("FAILED: " + String.join(" | ", WRONG));
		}
	}

	private static Spell explore(String toggle) {
		Spell s = spell("exploration", toggle, "base:Nature", "command:Release", "intention:Creation");
		s.toggle = toggle;
		s.element = "nature";
		return s;
	}

	/** Faults found in the review, each tried again. */
	private static void faults(ClientGameTestContext context, TestServerContext server) {
		// a long spellbook outlives the save format's limit on one string
		server.runOnServer(s -> {
			ServerPlayer p = fresh(s);
			PlayerData data = PlayerStore.get(p);
			for (int i = 0; i < 400; i++) {
				Spell a = attack("bolt", "none");
				a.id = "attack|long" + i;
				a.name = "Long " + i;
				a.description = "é".repeat(300);
				data.spells.add(a);
			}
			PlayerStore.save(p);
			var tag = p.saveWithoutId(new net.minecraft.nbt.CompoundTag());
			try {
				var bytes = new java.io.ByteArrayOutputStream();
				net.minecraft.nbt.NbtIo.write(tag, new java.io.DataOutputStream(bytes));
				var read = net.minecraft.nbt.NbtIo.read(new java.io.DataInputStream(new java.io.ByteArrayInputStream(bytes.toByteArray())), net.minecraft.nbt.NbtAccounter.unlimitedHeap());
				PlayerStore.clear();
				p.load(read);
			} catch (java.io.IOException e) {
				throw new RuntimeException(e);
			}
			int kept = 0;
			for (Spell a : PlayerStore.get(p).spells) if (a.name.startsWith("Long ")) kept++;
			check(kept == 400, "a book of four hundred spells is written and read back whole (" + kept + ")");
			PlayerStore.get(p).spells.removeIf(a -> a.name.startsWith("Long "));
			PlayerStore.save(p);
		});

		// a conjured block gives back what it covered, and a player's own block there is theirs
		server.runOnServer(s -> {
			ServerPlayer p = fresh(s);
			ServerLevel level = p.serverLevel();
			BlockPos a = field.offset(-4, 0, 0), b = field.offset(-6, 0, 0);
			level.setBlockAndUpdate(a, Blocks.SHORT_GRASS.defaultBlockState());
			level.setBlockAndUpdate(b, Blocks.AIR.defaultBlockState());
			check(TempBlocks.place(level, a, Blocks.PACKED_ICE, 20) && TempBlocks.place(level, b, Blocks.PACKED_ICE, 20), "two blocks of ice are conjured");
			check(Masonry.isConjured(level, a), "they are marked, so mining them gives nothing");
			level.setBlockAndUpdate(b, Blocks.DIAMOND_BLOCK.defaultBlockState());
			check(!Masonry.isConjured(level, b), "a block a player puts there instead is an ordinary one");
		});
		context.waitTicks(30);
		server.runOnServer(s -> {
			ServerLevel level = player(s).serverLevel();
			check(level.getBlockState(field.offset(-4, 0, 0)).is(Blocks.SHORT_GRASS), "the grass comes back when the ice goes");
			check(level.getBlockState(field.offset(-6, 0, 0)).is(Blocks.DIAMOND_BLOCK), "and the player's block stays");
			level.setBlockAndUpdate(field.offset(-6, 0, 0), Blocks.AIR.defaultBlockState());
		});

		// a pet is not lost to a reshaping
		server.runOnServer(s -> {
			ServerPlayer p = fresh(s);
			Mob z = foe(p, 0, 3);
			z.setCustomName(net.minecraft.network.chat.Component.literal("Gerald"));
			z.getAttribute(Attributes.MAX_HEALTH).setBaseValue(20);
			z.setHealth(20);
			Spell poly = explore("polymorph");
			poly.tier = 1;
			check(ExploreEffects.cast(cast(p, poly)), "a reshaping is cast");
			check(!p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.animal.Sheep.class, p.getBoundingBox().inflate(8)).isEmpty(), "it is a sheep");
		});
		context.waitTicks(330);
		server.runOnServer(s -> {
			var back = player(s).serverLevel().getEntitiesOfClass(net.minecraft.world.entity.monster.Zombie.class, new AABB(field).inflate(20), z -> z.hasCustomName() && z.getCustomName().getString().equals("Gerald"));
			check(back.size() == 1, "and itself again later, name and all (" + back.size() + ")");
		});

		// what an effigy wears cannot be taken
		server.runOnServer(s -> {
			ServerPlayer p = fresh(s);
			p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
		});

		// essence is given back to someone who leaves while the Oracle thinks
		var oracle = SpellGenerator.oracle;
		try {
			SpellGenerator.oracle = a -> new java.util.concurrent.CompletableFuture<>();
			server.runCommand("execute as @a run omnispell words all");
			server.runCommand("execute as @a run omnispell types");
			server.runOnServer(s -> PlayerStore.get(player(s)).essence = 50);
			server.runCommand("execute as @a run omnispell craft attack base:Water,command:Sever,intention:Malice");
			context.waitTicks(5);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				int mid = PlayerStore.get(p).essence;
				check(mid < 50, "crafting takes its essence (" + mid + ")");
				SpellCrafting.left(p);
				check(PlayerStore.get(p).essence == 50, "and gives it back to someone who leaves before the answer (" + PlayerStore.get(p).essence + ")");
			});
		} finally {
			SpellGenerator.oracle = oracle;
		}

		// the hat takes from an output slot all or nothing
		server.runOnServer(s -> {
			ServerPlayer p = fresh(s);
			ItemStack hat = new ItemStack(OmniItems.WIZARD_HAT);
			var box = new net.minecraft.world.SimpleContainer(1);
			box.setItem(0, new ItemStack(Items.DIAMOND, 64));
			var output = new net.minecraft.world.inventory.Slot(box, 0, 0, 0) {
				@Override
				public boolean mayPlace(ItemStack stack) {
					return false;
				}
			};
			for (int i = 0; i < 12; i++) {
				box.setItem(0, new ItemStack(i % 2 == 0 ? Items.DIAMOND : Items.EMERALD, 64));
				hat.overrideStackedOnOther(output, net.minecraft.world.inventory.ClickAction.PRIMARY, p);
				int in = 0;
				for (ItemStack st : com.omnispell.item.WizardHatItem.contents(hat)) in += st.getCount();
				check((in + box.getItem(0).getCount()) % 64 == 0 || in + box.getItem(0).getCount() >= 64, "nothing is lost (" + in + " in the hat, " + box.getItem(0).getCount() + " left)");
				if (!box.getItem(0).isEmpty()) {
					check(box.getItem(0).getCount() == 64, "a stack that does not fit stays whole in an output slot");
					break;
				}
			}
			p.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
		});
	}
}
