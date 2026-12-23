package com.omnispell.test;

import com.omnispell.client.costume.CostumeModels;
import com.omnispell.client.costume.CostumeState;
import com.omnispell.costume.Costumes;
import com.omnispell.item.OmniItems;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.CameraType;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Costumes: an amulet renamed Savior, Dauntless or Ava, worn in the necklace slot (Accessories) or held in the
 * off hand, dresses the player as that character. Takes screenshots from the front, side and back of each.
 */
public class CostumeTest implements FabricClientGameTest {
	private static void check(boolean condition, String what) {
		if (!condition) throw new AssertionError("FAILED: " + what);
		System.out.println("[omnispell-test] ok: " + what);
	}

	private static ServerPlayer player(MinecraftServer server) {
		return server.getPlayerList().getPlayers().get(0);
	}

	private static ItemStack amulet(String name) {
		ItemStack stack = new ItemStack(OmniItems.AMULET);
		if (name != null) stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
		return stack;
	}

	/** Puts the amulet in the necklace slot with Accessories, or in the off hand without it. Returns where. */
	static String wear(ServerPlayer p, ItemStack stack) {
		p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
		if (FabricLoader.getInstance().isModLoaded("accessories")) {
			try {
				Class<?> cap = Class.forName("io.wispforest.accessories.api.AccessoriesCapability");
				Object c = cap.getMethod("get", LivingEntity.class).invoke(null, p);
				// take off whatever amulet was there
				Object container = cap.getMethod("getContainers").invoke(c);
				Class<?> slotsType = Class.forName("io.wispforest.accessories.api.AccessoriesContainer");
				for (Object slots : ((java.util.Map<?, ?>) container).values()) {
					net.minecraft.world.Container acc = (net.minecraft.world.Container) slotsType.getMethod("getAccessories").invoke(slots);
					for (int i = 0; i < acc.getContainerSize(); i++) {
						if (acc.getItem(i).is(OmniItems.AMULET)) acc.setItem(i, ItemStack.EMPTY);
					}
				}
				Object ref = cap.getMethod("attemptToEquipAccessory", ItemStack.class).invoke(c, stack.copy());
				return ref != null ? "necklace slot" : "nowhere";
			} catch (ReflectiveOperationException e) {
				throw new RuntimeException(e);
			}
		}
		p.setItemInHand(InteractionHand.OFF_HAND, stack.copy());
		return "off hand";
	}

	/** Turns the figure (body and head) without moving the camera, which follows where the player looks. */
	private static volatile float turn = 0f;
	private static boolean hooked = false;

	private static void turn(ClientGameTestContext context, float degrees) {
		turn = degrees;
		context.waitTicks(2);
	}

	private static void shots(ClientGameTestContext context, String name) {
		context.runOnClient(c -> {
			c.options.hideGui = true;
			c.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
			c.player.setXRot(18f);
		});
		turn(context, 0f);
		context.waitTicks(8);
		context.takeScreenshot("costume-" + name + "-front");
		// a close look at the face: a narrow field of view, looking straight ahead
		int fov = context.computeOnClient(c -> c.options.fov().get());
		context.runOnClient(c -> {
			c.options.fov().set(30);
			c.player.setXRot(0f);
		});
		context.waitTicks(4);
		context.takeScreenshot("costume-" + name + "-face");
		turn(context, 35f);
		context.takeScreenshot("costume-" + name + "-face-three-quarter");
		context.runOnClient(c -> {
			c.options.fov().set(fov);
			c.player.setXRot(18f);
		});
		turn(context, 0f);
		turn(context, 35f);
		context.takeScreenshot("costume-" + name + "-three-quarter");
		turn(context, 90f);
		context.takeScreenshot("costume-" + name + "-side");
		turn(context, 0f);
		context.runOnClient(c -> c.options.setCameraType(CameraType.THIRD_PERSON_BACK));
		context.waitTicks(3);
		context.takeScreenshot("costume-" + name + "-back");
		// moving: the cape swings out behind, seen from the side
		context.runOnClient(c -> c.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
		for (float side : new float[]{90f, -90f}) {
			turn(context, side);
			context.getInput().holdKey(o -> o.keyLeft);
			context.waitTicks(10);
			context.takeScreenshot("costume-" + name + "-moving" + (side > 0 ? "-a" : "-b"));
			context.getInput().releaseKey(o -> o.keyLeft);
			context.waitTicks(10);
		}
		turn(context, 0f);
	}

	/** A costume's parts can each be left off: that part of the outfit lies flat and the armor worn there shows, for everyone who sees them. */
	private static void parts(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			wear(p, amulet("Dauntless"));
			p.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.GOLDEN_LEGGINGS));
			p.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.GOLDEN_BOOTS));
			p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
		});
		context.waitTicks(10);
		check(context.computeOnClient(c -> Costumes.off(c.player)) == 0, "a costume starts whole");
		check(context.computeOnClient(c -> !CostumeState.armorShows(c.player, EquipmentSlot.HEAD) && !CostumeState.armorShows(c.player, EquipmentSlot.CHEST)
				&& !CostumeState.armorShows(c.player, EquipmentSlot.FEET)), "whole, it hides the armor under it");
		context.runOnClient(c -> {
			c.options.hideGui = true;
			c.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
			c.player.setXRot(10f);
		});
		turn(context, 25f);
		String[][] steps = {{"hair", "helmet"}, {"chest", "helmet-chest"}, {"legs", "only-head"}, {"head", "all-off"}};
		int bits = 0;
		for (String[] step : steps) {
			server.runOnServer(s -> Costumes.toggle(player(s), step[0]));
			context.waitTicks(10);
			for (int i = 0; i < Costumes.PARTS.length; i++) if (Costumes.PARTS[i].equals(step[0])) bits |= 1 << i;
			int want = bits;
			int seen = context.computeOnClient(c -> Costumes.off(c.player));
			check(seen == want, "switching off the " + step[0] + " reaches the client (" + seen + ")");
			check(context.computeOnClient(c -> CostumeState.worn(c.player)).equals("savior_hooded"), "and the costume is still worn");
			context.takeScreenshot("costume-parts-" + step[1]);
		}
		check(context.computeOnClient(c -> CostumeState.armorShows(c.player, EquipmentSlot.HEAD) && CostumeState.armorShows(c.player, EquipmentSlot.CHEST)
				&& CostumeState.armorShows(c.player, EquipmentSlot.LEGS) && CostumeState.armorShows(c.player, EquipmentSlot.FEET)), "with its parts off, the armor worn there shows");
		PlayerSkin skin = context.computeOnClient(c -> c.player.getSkin());
		check(skin.texture().equals(CostumeState.skin("savior_hooded")) && skin.model() == PlayerSkin.Model.SLIM, "with parts off the skin is still the costume's");
		for (String costume : new String[]{"savior", "savior_hooded", "ava", "snapshot", "exodus"}) {
			check(context.computeOnClient(c -> c.getResourceManager().getResource(CostumeState.flat(costume, true)).isPresent()
					&& c.getResourceManager().getResource(CostumeState.flat(costume, false)).isPresent()), costume + " has its flat outfit, with and without hair");
		}
		// the blade: on, a sword in hand is drawn as the character's; off, as itself
		check(context.computeOnClient(c -> com.omnispell.client.costume.HeldBlade.shown(c.player, c.player.getMainHandItem(), net.minecraft.world.item.ItemDisplayContext.THIRD_PERSON_RIGHT_HAND)
				.is(OmniItems.AEGIS_BLADE)), "a held sword is drawn as the Aegis Blade");
		server.runOnServer(s -> Costumes.toggle(player(s), "blade"));
		context.waitTicks(10);
		check(context.computeOnClient(c -> com.omnispell.client.costume.HeldBlade.shown(c.player, c.player.getMainHandItem(), net.minecraft.world.item.ItemDisplayContext.THIRD_PERSON_RIGHT_HAND)
				.is(Items.IRON_SWORD)), "with the blade switched off it is drawn as the sword it is");
		// the switches ride on the amulet: taken off and put back on, it is as it was left
		ItemStack kept = server.computeOnServer(s -> {
			ItemStack[] found = {ItemStack.EMPTY};
			ServerPlayer p = player(s);
			if (FabricLoader.getInstance().isModLoaded("accessories")) {
				try {
					Class<?> cap = Class.forName("io.wispforest.accessories.api.AccessoriesCapability");
					Object c = cap.getMethod("get", LivingEntity.class).invoke(null, p);
					Class<?> slotsType = Class.forName("io.wispforest.accessories.api.AccessoriesContainer");
					for (Object slots : ((java.util.Map<?, ?>) cap.getMethod("getContainers").invoke(c)).values()) {
						net.minecraft.world.Container acc = (net.minecraft.world.Container) slotsType.getMethod("getAccessories").invoke(slots);
						for (int i = 0; i < acc.getContainerSize(); i++) if (acc.getItem(i).is(OmniItems.AMULET)) found[0] = acc.getItem(i).copy();
					}
				} catch (ReflectiveOperationException e) {
					throw new RuntimeException(e);
				}
			} else {
				found[0] = p.getOffhandItem().copy();
			}
			return found[0];
		});
		check(Costumes.off(kept) == 31 && "savior_hooded".equals(Costumes.of(kept)), "the switches are kept on the amulet itself (" + Costumes.off(kept) + ")");
		for (String part : Costumes.PARTS) server.runOnServer(s -> Costumes.toggle(player(s), part));
		context.waitTicks(10);
		check(context.computeOnClient(c -> Costumes.off(c.player)) == 0, "switched back on, the costume is whole again");
		context.takeScreenshot("costume-parts-whole");
		turn(context, 0f);
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			p.setItemSlot(EquipmentSlot.LEGS, ItemStack.EMPTY);
			p.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY);
			p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		});
		context.runOnClient(c -> c.options.setCameraType(CameraType.FIRST_PERSON));
	}

	private static void phase(ServerPlayer p, double amount) {
		com.omnispell.player.PlayerStore.get(p).mana[com.omnispell.player.ManaPool.PHASE.ordinal()] = amount;
	}

	/** Height, Phase mana, x and z. */
	private static double[] flight(TestServerContext server) {
		return server.computeOnServer(s -> {
			ServerPlayer p = player(s);
			return new double[] {p.getY(), com.omnispell.player.PlayerStore.get(p).mana[com.omnispell.player.ManaPool.PHASE.ordinal()], p.getX(), p.getZ()};
		});
	}

	/** The Wand page's switch for spell colours: off, spells keep their own, and the look is untouched. */
	private static void coloursOff(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> wear(player(s), amulet("Savior")));
		context.waitTicks(5);
		for (boolean off : new boolean[] {true, false}) {
			context.runOnClient(c -> net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(new com.omnispell.net.OmniNet.BookAction("costume_part", Costumes.COLOURS)));
			context.waitTicks(8);
			String got = server.computeOnServer(s -> {
				com.omnispell.costume.Tint.enter(player(s));
				try {
					org.joml.Vector3f v = com.omnispell.compat.Particles.dust(0xFF0000, 1f).getColor();
					return (v.x > 0.9f && v.y < 0.1f ? "own" : "green") + " " + Costumes.off(player(s));
				} finally {
					com.omnispell.costume.Tint.clear();
				}
			});
			check(got.equals(off ? "own 0" : "green 0"), "spell colors switched " + (off ? "off: Savior's spells keep their own, and he looks the same" : "on again: green") + " (" + got + ")");
			check(context.computeOnClient(c -> Costumes.colours(c.player)) != off, "and the book's switch shows it");
		}
	}

	private static final int LY = 200;

	private static net.minecraft.world.entity.monster.Husk husk(ServerPlayer p, double x, double y, double z) {
		var h = net.minecraft.world.entity.EntityType.HUSK.create(p.serverLevel());
		h.moveTo(x, y, z, 0, 0);
		h.setNoAi(true);
		h.setNoGravity(true);
		h.setPersistenceRequired();
		p.serverLevel().addFreshEntity(h);
		return h;
	}

	/** Back to the start of the course, full of health and mana, looking south (+z) and so far to the side; everything else cleared away. */
	private static void ready(ClientGameTestContext context, TestServerContext server, double x0, double z0, float yaw, java.util.function.Consumer<ServerPlayer> set) {
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			for (var e : p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, p.getBoundingBox().inflate(90))) e.discard();
			p.teleportTo(p.serverLevel(), x0, LY + 1, z0, yaw, 0);
			p.setHealth(p.getMaxHealth());
			phase(p, 3);
			set.accept(p);
		});
		context.waitTicks(12);
	}

	private static double[] press(ClientGameTestContext context, TestServerContext server, int ticks) {
		context.getInput().pressKey(com.omnispell.client.OmnispellClient.LEAP);
		context.waitTicks(ticks);
		return flight(server);
	}

	/** Savior's leap: loose aim, a soft landing beside whoever he looks at, a little Phase mana; with no one there, the way he faces. */
	private static void leap(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("gamemode survival @a");
		double[] o = server.computeOnServer(s -> {
			ServerPlayer p = player(s);
			wear(p, amulet("Savior"));
			for (int i = 0; i < 9; i++) p.getInventory().setItem(i, ItemStack.EMPTY); // no wand: the bar shows for the leap alone
			int x = p.getBlockX(), z = p.getBlockZ();
			for (int dx = -14; dx <= 14; dx++) for (int dz = -4; dz <= 50; dz++) {
				// a floor with a chasm across it, eight blocks wide
				if (dz < 6 || dz > 13) p.serverLevel().setBlock(new net.minecraft.core.BlockPos(x + dx, LY, z + dz), net.minecraft.world.level.block.Blocks.SMOOTH_STONE.defaultBlockState(), 2);
			}
			return new double[] {x + 0.5, z + 0.5};
		});
		double x = o[0], z = o[1];
		// a mob across the chasm, 12 degrees off the crosshair
		ready(context, server, x, z, 12, p -> husk(p, x, LY + 1, z + 20));
		context.getInput().pressKey(com.omnispell.client.OmnispellClient.LEAP);
		context.waitTicks(7);
		double[] mid = flight(server);
		context.runOnClient(c -> c.options.setCameraType(CameraType.THIRD_PERSON_BACK));
		context.waitTicks(1);
		context.takeScreenshot("leap");
		context.runOnClient(c -> c.options.setCameraType(CameraType.FIRST_PERSON));
		context.waitTicks(32);
		double[] at = flight(server);
		check(mid[0] > LY + 2.5, "Savior leaps high (" + String.format("%.1f", mid[0] - LY - 1) + " blocks up on the way)");
		double gap = Math.hypot(at[2] - x, at[3] - (z + 20));
		check(gap < 2.5 && Math.abs(at[0] - LY - 1) < 0.1, "over a chasm, to land beside a mob 20 blocks off (" + String.format("%.1f from it", gap) + ")");
		check(server.computeOnServer(s -> player(s).getHealth() >= player(s).getMaxHealth() && player(s).onGround() && !com.omnispell.costume.Leap.leaping(player(s))), "unhurt, and done leaping");
		check(3 - at[1] > 0.3 && 3 - at[1] <= 0.51, "for a little Phase mana (" + String.format("%.2f", 3 - at[1]) + ")");
		// what he can't leap to
		ready(context, server, x, z, 40, p -> husk(p, x, LY + 1, z + 20));
		at = press(context, server, 25);
		check(at[2] < x - 3 && at[3] > z + 3 && Math.hypot(at[2] - x, at[3] - (z + 20)) > 5, "a mob 40 degrees off is not leapt to: he goes the way he faces (" + String.format("%.1f, %.1f", at[2] - x, at[3] - z) + ")");
		ready(context, server, x, z, 0, p -> husk(p, x, LY + 1, z + 44));
		at = press(context, server, 50);
		check(Math.hypot(at[2] - x, at[3] - (z + 44)) < 2.5, "one 44 blocks away is leapt to (" + String.format("%.1f from it", Math.hypot(at[2] - x, at[3] - (z + 44))) + ")");
		// with no one there: ahead, onto a ledge he looks at, and nowhere at all over the void
		ready(context, server, x, z, 0, p -> {
		});
		at = press(context, server, 45);
		check(Math.abs(at[2] - x) < 1 && at[3] - z > 28 && at[3] - z < 33 && Math.abs(at[0] - LY - 1) < 0.1, "with no one there he leaps the way he faces (" + String.format("%.1f", at[3] - z) + " blocks)");
		check(3 - at[1] > 0.3 && 3 - at[1] <= 0.51 && server.computeOnServer(s -> player(s).getHealth() >= player(s).getMaxHealth() && player(s).onGround()), "for the same Phase mana, and lands unhurt");
		ready(context, server, x, z, 0, p -> {
			for (int dx = -3; dx <= 3; dx++) for (int dz = 18; dz < 24; dz++) for (int dy = 1; dy < 5; dy++) p.serverLevel().setBlock(net.minecraft.core.BlockPos.containing(x + dx, LY + dy, z + dz), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 2);
		});
		at = press(context, server, 40);
		check(Math.abs(at[0] - LY - 5) < 0.1 && at[3] > z + 17, "a block he faces, four high, he leaps on top of (" + String.format("%.1f up, %.1f on", at[0] - LY - 1, at[3] - z) + ")");
		server.runOnServer(s -> {
			for (int dx = -3; dx <= 3; dx++) for (int dz = 18; dz < 24; dz++) for (int dy = 1; dy < 5; dy++) player(s).serverLevel().removeBlock(net.minecraft.core.BlockPos.containing(x + dx, LY + dy, z + dz), false);
		});
		ready(context, server, x + 10, z, 180, p -> {
		});
		at = press(context, server, 25);
		check(Math.hypot(at[2] - x - 10, at[3] - z) < 0.5 && at[1] >= 3, "facing a long drop he stays where he is, and nothing is spent");
		ready(context, server, x, z, 0, p -> {
			husk(p, x, LY + 1, z + 20);
			for (int dx = -14; dx <= 14; dx++) for (int dy = 1; dy < 8; dy++) p.serverLevel().setBlock(net.minecraft.core.BlockPos.containing(x + dx, LY + dy, z + 16), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 2);
		});
		at = press(context, server, 25);
		check(at[3] < z + 16, "one behind a wall is not leapt to (" + String.format("%.1f", at[3] - z) + ")");
		server.runOnServer(s -> {
			for (int dx = -14; dx <= 14; dx++) for (int dy = 1; dy < 8; dy++) player(s).serverLevel().removeBlock(net.minecraft.core.BlockPos.containing(x + dx, LY + dy, z + 16), false);
		});
		// a player: far off, and well to the side
		String friend = server.computeOnServer(s -> {
			ServerPlayer p = player(s);
			for (var e : p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, p.getBoundingBox().inflate(90))) e.discard();
			var other = net.fabricmc.fabric.api.entity.FakePlayer.get(p.serverLevel());
			StringBuilder seen = new StringBuilder();
			for (double[] t : new double[][] {{0, 34}, {0, 60}, {13, 25}, {26, 60}}) {
				other.moveTo(x + t[0], LY + 1, z + t[1], 0, 0);
				p.serverLevel().addFreshEntity(other);
				p.teleportTo(p.serverLevel(), x, LY + 1, z, 0, 0);
				seen.append(com.omnispell.costume.Leap.target(p) == other ? 'y' : 'n');
			}
			// a mob straight ahead still comes before a friend well off to the side
			other.moveTo(x + 13, LY + 1, z + 25, 0, 0);
			var h = husk(p, x, LY + 1, z + 5);
			seen.append(com.omnispell.costume.Leap.target(p) == h ? 'y' : 'n');
			h.discard();
			other.remove(net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
			return seen.toString();
		});
		check(friend.equals("yyyny"), "a player can be leapt to from 60 blocks, or from 27 degrees off when nearer, and a mob dead ahead still comes first (" + friend + ")");
		// one high in the air: beside it, then softly down
		ready(context, server, x, z, 0, p -> {
			husk(p, x, LY + 13, z + 18);
			p.connection.teleport(x, LY + 1, z, 0, -30);
		});
		context.getInput().pressKey(com.omnispell.client.OmnispellClient.LEAP);
		context.waitTicks(24);
		mid = flight(server);
		context.waitTicks(110);
		at = flight(server);
		check(mid[0] > LY + 9, "a mob in the air can be leapt to (" + String.format("%.1f", mid[0] - LY - 1) + " blocks up)");
		check(Math.abs(at[0] - LY - 1) < 0.1 && server.computeOnServer(s -> player(s).getHealth() >= player(s).getMaxHealth()), "and he floats down from it unhurt");
		// one that moves while he is in the air
		ready(context, server, x, z, 0, p -> husk(p, x - 2, LY + 1, z + 18));
		context.getInput().pressKey(com.omnispell.client.OmnispellClient.LEAP);
		for (int i = 0; i < 8; i++) {
			context.waitTicks(2);
			server.runOnServer(s -> {
				for (var e : player(s).serverLevel().getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, player(s).getBoundingBox().inflate(60))) e.teleportTo(e.getX() + 0.5, e.getY(), e.getZ());
			});
		}
		context.waitTicks(25);
		at = flight(server);
		gap = Math.hypot(at[2] - (x + 2), at[3] - (z + 18));
		check(gap < 3.2, "he follows one that moves (" + String.format("%.1f from it", gap) + ")");
		// no mana, and not Savior
		ready(context, server, x, z, 0, p -> {
			husk(p, x, LY + 1, z + 20);
			phase(p, 0);
		});
		at = press(context, server, 5);
		check(Math.hypot(at[2] - x, at[3] - z) < 0.5, "without Phase mana he stays where he is");
		ready(context, server, x, z, 0, p -> {
			husk(p, x, LY + 1, z + 20);
			wear(p, amulet("Exodus"));
		});
		at = press(context, server, 25);
		check(Math.hypot(at[2] - x, at[3] - z) < 0.5 && at[1] >= 3, "no one else leaps");
		// the third spell's key no longer zooms
		String zoom = context.computeOnClient(c -> {
			for (var k : c.options.keyMappings) if (k.getName().equals("justzoom.keybinds.keybind.zoom")) return k.saveString();
			return "not installed";
		});
		check(zoom.equals("key.keyboard.unknown") || zoom.equals("not installed"), "nothing zooms on C (" + zoom + ")");
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			for (var e : p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, p.getBoundingBox().inflate(90))) e.discard();
			wear(p, amulet("Savior"));
		});
		context.waitTicks(10);
	}

	/** A character's blade, colours and powers: the Aegis and Nightborn blades, spell dust, Savior's strength, Ava's owl. */
	/** Snapshot and Exodus: a sprint four times as fast that tires them far less, a higher jump, and a view that does not turn inside out. */
	private static void speed(ClientGameTestContext context, TestServerContext server) {
		String[] who = {null, "Snapshot", "Exodus"};
		double[] ran = new double[who.length];
		float[] view = new float[who.length];
		for (int i = 0; i < who.length; i++) {
			String name = who[i];
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				wear(p, amulet(name));
				p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
				p.getFoodData().setFoodLevel(20);
				var level = p.serverLevel();
				net.minecraft.core.BlockPos at = new net.minecraft.core.BlockPos(p.getBlockX(), 180, p.getBlockZ());
				for (int x = -2; x <= 2; x++) for (int z = -3; z <= 60; z++)
					level.setBlockAndUpdate(at.offset(x, -1, z), net.minecraft.world.level.block.Blocks.SMOOTH_STONE.defaultBlockState());
				p.teleportTo(level, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0f, 0f);
			});
			context.waitTicks(20);
			double from = server.computeOnServer(s -> player(s).getZ());
			context.getInput().holdKey(o -> o.keySprint);
			context.getInput().holdKey(o -> o.keyUp);
			context.waitTicks(30);
			view[i] = context.computeOnClient(c -> c.player.getFieldOfViewModifier());
			ran[i] = server.computeOnServer(s -> player(s).getZ()) - from;
			context.getInput().releaseKey(o -> o.keyUp);
			context.getInput().releaseKey(o -> o.keySprint);
			context.waitTicks(15);
		}
		check(ran[0] > 3, "anyone sprints a little way in a second and a half (" + String.format("%.1f", ran[0]) + " blocks)");
		for (int i = 1; i < who.length; i++) {
			check(ran[i] > ran[0] * 3.2 && ran[i] < ran[0] * 4.6, who[i] + " sprints about four times as far in the same time (" + String.format("%.1f", ran[i]) + " blocks)");
			check(view[i] <= 1.36f && view[i] > 1.0f, who[i] + "'s view widens no further than a strong sprint's (" + view[i] + ")");
		}
		double[] numbers = server.computeOnServer(s -> {
			ServerPlayer p = player(s);
			double jumping = p.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.JUMP_STRENGTH);
			double standing = p.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
			p.setSprinting(true);
			float tiring = com.omnispell.costume.Speed.tiring(p, 1f);
			p.setSprinting(false);
			float atRest = com.omnispell.costume.Speed.tiring(p, 1f);
			return new double[]{jumping, standing, tiring, atRest};
		});
		check(Math.abs(numbers[0] - 0.52) < 1.0e-6, "Exodus jumps a little higher (" + numbers[0] + ")");
		check(Math.abs(numbers[1] - 0.1) < 1.0e-6, "standing still his speed is anyone's (" + numbers[1] + ")");
		check(Math.abs(numbers[2] - 0.125) < 1.0e-6 && numbers[3] == 1.0, "his sprint costs an eighth of the hunger; nothing else is cheaper (" + numbers[2] + ", " + numbers[3] + ")");
		// at a run, Exodus jumps three blocks
		server.runCommand("gamemode survival @a");
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			p.setHealth(p.getMaxHealth());
			p.teleportTo(p.serverLevel(), p.getX(), 180, p.getZ() - Math.max(0, ran[2]) - 1, 0f, 0f);
		});
		context.waitTicks(15);
		context.getInput().holdKey(o -> o.keySprint);
		context.getInput().holdKey(o -> o.keyUp);
		context.waitTicks(8);
		context.getInput().holdKey(o -> o.keyJump);
		context.waitTicks(3);
		context.getInput().releaseKey(o -> o.keyJump);
		double top = 0;
		for (int t = 0; t < 14; t++) {
			top = Math.max(top, context.computeOnClient(c -> c.player.getY()));
			context.waitTick();
		}
		context.getInput().releaseKey(o -> o.keyUp);
		context.getInput().releaseKey(o -> o.keySprint);
		context.waitTicks(20);
		check(top - 180 > 3.02 && top - 180 < 3.4, "running, Exodus jumps three blocks high (" + String.format("%.2f", top - 180) + ")");
		check(server.computeOnServer(s -> player(s).getHealth() >= player(s).getMaxHealth() && player(s).onGround()), "and lands from it unhurt");
		server.runCommand("gamemode creative @a");
		server.runOnServer(s -> wear(player(s), amulet(null)));
		context.waitTicks(5);
		double[] plain = server.computeOnServer(s -> new double[]{player(s).getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.JUMP_STRENGTH),
				player(s).getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED)});
		check(Math.abs(plain[0] - 0.42) < 1.0e-6 && Math.abs(plain[1] - 0.1) < 1.0e-6, "with the amulet off, jump and speed are anyone's again (" + plain[0] + ", " + plain[1] + ")");
	}

	private static void powers(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			p.getInventory().clearContent();
			p.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
			p.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
			wear(p, amulet(null));
		});
		context.waitTicks(5);
		// ---- blades: a held weapon or tool is drawn as the character's blade, and only that
		ItemStack sword = new ItemStack(Items.DIAMOND_SWORD), pick = new ItemStack(Items.IRON_PICKAXE), stick = new ItemStack(Items.STICK), bow = new ItemStack(Items.BOW);
		var hand = net.minecraft.world.item.ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
		check(context.computeOnClient(c -> com.omnispell.client.costume.HeldBlade.shown(c.player, sword, hand) == sword), "with no costume a sword is drawn as itself");
		String[][] blades = {{"Savior", "aegis_blade"}, {"Dauntless", "aegis_blade"}, {"Ava", "nightborn_blade"}, {"Snapshot", "spray_can"}};
		for (String[] b : blades) {
			server.runOnServer(s -> {
				wear(player(s), amulet(b[0]));
				player(s).setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_SWORD));
			});
			context.waitTicks(10);
			String shownSword = context.computeOnClient(c -> net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(com.omnispell.client.costume.HeldBlade.shown(c.player, sword, hand).getItem()).getPath());
			String shownPick = context.computeOnClient(c -> net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(com.omnispell.client.costume.HeldBlade.shown(c.player, pick, net.minecraft.world.item.ItemDisplayContext.FIRST_PERSON_RIGHT_HAND).getItem()).getPath());
			check(b[1].equals(shownSword) && b[1].equals(shownPick), b[0] + "'s held sword and pickaxe are drawn as the " + b[1].replace('_', ' ') + " (" + shownSword + ", " + shownPick + ")");
			check(context.computeOnClient(c -> com.omnispell.client.costume.HeldBlade.shown(c.player, stick, hand) == stick && com.omnispell.client.costume.HeldBlade.shown(c.player, bow, hand) == bow
					&& com.omnispell.client.costume.HeldBlade.shown(c.player, sword, net.minecraft.world.item.ItemDisplayContext.GUI) == sword),
					b[0] + "'s stick and bow stay as they are, and the sword is itself in the inventory");
			check(server.computeOnServer(s -> player(s).getMainHandItem().is(Items.DIAMOND_SWORD)), "the item held is still the diamond sword");
			context.runOnClient(c -> {
				c.options.hideGui = true;
				c.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
				c.player.setXRot(10f);
			});
			turn(context, 30f);
			if (b[0].equals("Savior")) server.runCommand("time set midnight");
			if (b[0].equals("Ava")) context.runOnClient(c -> c.options.particles().set(net.minecraft.client.ParticleStatus.ALL));
			context.waitTicks(b[0].equals("Ava") ? 60 : b[0].equals("Savior") ? 30 : 6); // time for the Nightborn Blade to drip, and for night to fall
			context.takeScreenshot("blade-" + b[0].toLowerCase(java.util.Locale.ROOT) + "-held");
			if (b[0].equals("Ava")) for (int i = 0; i < 3; i++) {
				context.waitTicks(5);
				context.takeScreenshot("tear-held-" + i);
			}
			if (b[0].equals("Ava")) check(context.computeOnClient(c -> Integer.parseInt(c.particleEngine.countParticles())) > 0, "the Nightborn Blade drips");
			if (b[0].equals("Savior")) check(context.computeOnClient(c -> com.omnispell.client.costume.BladeLight.of(c.player)) > 0, "the Aegis Blade gives off light");
			turn(context, 0f);
			context.runOnClient(c -> {
				c.options.setCameraType(CameraType.FIRST_PERSON);
				c.options.hideGui = false; // the hand is hidden along with the rest
				c.options.fov().set(70);
			});
			context.waitTicks(b[0].equals("Ava") ? 60 : 6);
			context.takeScreenshot("blade-" + b[0].toLowerCase(java.util.Locale.ROOT) + "-first-person");
			if (b[0].equals("Ava")) for (int i = 0; i < 3; i++) {
				context.waitTicks(5);
				context.takeScreenshot("tear-first-person-" + i);
			}
			if (b[0].equals("Savior")) server.runCommand("time set noon");
			if (b[0].equals("Ava")) context.runOnClient(c -> c.options.particles().set(net.minecraft.client.ParticleStatus.MINIMAL));
			context.runOnClient(c -> c.options.fov().set(40));
		}
		// Exodus has nothing of his own to hold: a sword in his hand is the sword it is
		server.runOnServer(s -> wear(player(s), amulet("Exodus")));
		context.waitTicks(10);
		check(context.computeOnClient(c -> com.omnispell.client.costume.HeldBlade.shown(c.player, sword, hand) == sword), "Exodus's held sword is drawn as itself");
		// ---- spell colours: a character's dust is their colours; nobody else's changes
		for (String[] c : new String[][] {{"Savior", "green"}, {"Ava", "black and white"}, {null, "its own"}}) {
			server.runOnServer(s -> wear(player(s), amulet(c[0])));
			context.waitTicks(3);
			String got = server.computeOnServer(s -> {
				com.omnispell.costume.Tint.enter(player(s));
				StringBuilder seen = new StringBuilder();
				try {
					for (int i = 0; i < 6; i++) {
						org.joml.Vector3f v = com.omnispell.compat.Particles.dust(0xFF0000, 1f).getColor();
						boolean red = v.x > 0.9f && v.y < 0.1f, green = v.y > v.x + 0.15f && v.y > v.z + 0.15f, grey = Math.abs(v.x - v.y) < 0.03f && Math.abs(v.y - v.z) < 0.06f;
						seen.append(red ? 'r' : green ? 'g' : grey ? (v.x > 0.5f ? 'w' : 'k') : '?');
					}
				} finally {
					com.omnispell.costume.Tint.clear();
				}
				org.joml.Vector3f after = com.omnispell.compat.Particles.dust(0xFF0000, 1f).getColor();
				return seen + (after.x > 0.9f && after.y < 0.1f ? "" : "!leak");
			});
			boolean right = switch (c[1]) {
				case "green" -> got.equals("gggggg");
				case "black and white" -> got.chars().allMatch(ch -> ch == 'w' || ch == 'k') && got.contains("w") && got.contains("k");
				default -> got.equals("rrrrrr");
			};
			check(right, (c[0] == null ? "With no costume" : "As " + c[0]) + ", red spell dust comes out " + c[1] + ", and nothing after the spell is tinted (" + got + ")");
		}
		for (String[] c : new String[][] {{"Snapshot", "pink and baby blue"}, {"Exodus", "green and turquoise"}}) {
			server.runOnServer(s -> wear(player(s), amulet(c[0])));
			context.waitTicks(3);
			String got = server.computeOnServer(s -> {
				com.omnispell.costume.Tint.enter(player(s));
				StringBuilder seen = new StringBuilder();
				try {
					for (int i = 0; i < 12; i++) {
						org.joml.Vector3f v = com.omnispell.compat.Particles.dust(0xFF0000, 1f).getColor();
						boolean pink = v.x > 0.85f && v.y < 0.45f && v.z > 0.4f, baby = v.z > 0.9f && v.y > 0.75f && v.x > 0.5f && v.x < 0.7f;
						boolean green = v.y > 0.45f && v.y < 0.65f && v.x < 0.3f && v.z < 0.45f, turquoise = v.y > 0.75f && v.z > 0.7f && v.x < 0.3f;
						seen.append(pink ? 'p' : baby ? 'b' : green ? 'g' : turquoise ? 't' : '?');
					}
				} finally {
					com.omnispell.costume.Tint.clear();
				}
				return seen.toString();
			});
			String want = c[0].equals("Snapshot") ? "pb" : "gt";
			check(got.chars().allMatch(ch -> want.indexOf(ch) >= 0) && got.indexOf(want.charAt(0)) >= 0 && got.indexOf(want.charAt(1)) >= 0,
					"As " + c[0] + ", red spell dust comes out " + c[1] + " (" + got + ")");
		}
		speed(context, server);
		// ---- Savior's strength: what he hurts is thrown back much further
		double[] thrown = new double[2];
		for (int i = 0; i < 2; i++) {
			String name = i == 0 ? null : "Savior";
			server.runOnServer(s -> wear(player(s), amulet(name)));
			context.waitTicks(3); // the costume is looked up once a tick
			thrown[i] = server.computeOnServer(s -> {
				ServerPlayer p = player(s);
				var level = p.serverLevel();
				var zombie = net.minecraft.world.entity.EntityType.ZOMBIE.create(level);
				zombie.setNoAi(true);
				zombie.setPos(p.getX() + 2, p.getY(), p.getZ());
				level.addFreshEntity(zombie);
				zombie.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
				zombie.hurt(level.damageSources().playerAttack(p), 1f);
				double speed = zombie.getDeltaMovement().horizontalDistance();
				zombie.discard();
				return speed;
			});
			context.waitTicks(3);
		}
		check(thrown[1] > thrown[0] + 0.3, "Savior throws what he hits much further back (" + String.format("%.2f", thrown[0]) + " without, " + String.format("%.2f", thrown[1]) + " as Savior)");
		// ---- Savior's sword: any sword is three levels of Sharpness sharper, and what he hits glows
		float[][] blows = new float[2][5];
		boolean[] glows = new boolean[2];
		for (int i = 0; i < 2; i++) {
			String name = i == 0 ? null : "Savior";
			int who = i;
			server.runOnServer(s -> wear(player(s), amulet(name)));
			context.waitTicks(25); // the costume is looked up once a tick, and the swing has recovered
			net.minecraft.world.item.Item[] held = {Items.WOODEN_SWORD, Items.NETHERITE_AXE, Items.STICK, Items.WOODEN_SWORD, Items.NETHERITE_SWORD};
			for (int k = 0; k < held.length; k++) {
				net.minecraft.world.item.Item weapon = held[k];
				int sharp = k == 3 ? 1 : k == 4 ? 5 : 0;
				server.runOnServer(s -> {
					ItemStack stack = new ItemStack(weapon);
					if (sharp > 0) stack.enchant(s.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT).getHolderOrThrow(net.minecraft.world.item.enchantment.Enchantments.SHARPNESS), sharp);
					player(s).setItemInHand(InteractionHand.MAIN_HAND, stack);
				});
				context.waitTicks(25);
				blows[i][k] = server.computeOnServer(s -> {
					ServerPlayer p = player(s);
					var level = p.serverLevel();
					var golem = net.minecraft.world.entity.EntityType.IRON_GOLEM.create(level);
					golem.setNoAi(true);
					golem.setPos(p.getX() + 2, p.getY(), p.getZ());
					level.addFreshEntity(golem);
					float before = golem.getHealth();
					p.attack(golem);
					float dealt = before - golem.getHealth();
					glows[who] = golem.hasEffect(net.minecraft.world.effect.MobEffects.GLOWING);
					golem.discard();
					return dealt;
				});
			}
		}
		check(Math.abs(blows[0][0] - 4f) < 0.01f, "without a costume a wooden sword hits for 4 (" + blows[0][0] + ")");
		check(Math.abs(blows[1][0] - 6f) < 0.01f, "in Savior's hand it hits for 6, as with Sharpness III (" + blows[1][0] + ")");
		check(Math.abs(blows[0][3] - 5f) < 0.01f && Math.abs(blows[1][3] - 6.5f) < 0.01f, "one with Sharpness I hits as with Sharpness IV (" + blows[0][3] + ", " + blows[1][3] + ")");
		check(Math.abs(blows[0][4] - 11f) < 0.01f && Math.abs(blows[1][4] - 12.5f) < 0.01f, "and a netherite sword with Sharpness V as with VIII (" + blows[0][4] + ", " + blows[1][4] + ")");
		check(glows[1] && !glows[0], "what Savior hits glows, and what anyone else hits does not");
		check(Math.abs(blows[1][1] - blows[0][1]) < 0.01f, "an axe is no sharper for him (" + blows[1][1] + ")");
		check(Math.abs(blows[1][2] - blows[0][2]) < 0.01f, "nor is a stick (" + blows[1][2] + ")");
		server.runOnServer(s -> player(s).setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY));
		coloursOff(context, server);
		leap(context, server);
		// ---- Ava's owl totem
		server.runCommand("gamemode survival @a");
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			p.getInventory().clearContent();
			wear(p, amulet("Savior"));
		});
		context.waitTicks(25);
		check(server.computeOnServer(s -> player(s).getInventory().countItem(OmniItems.OWL_TOTEM)) == 0, "Savior is given no owl totem");
		server.runOnServer(s -> wear(player(s), amulet("Ava")));
		context.waitTicks(25);
		check(server.computeOnServer(s -> player(s).getInventory().countItem(OmniItems.OWL_TOTEM)) == 1, "wearing Ava's amulet, one owl totem comes to her");
		server.runOnServer(s -> player(s).getInventory().add(new ItemStack(OmniItems.OWL_TOTEM)));
		context.waitTicks(25);
		check(server.computeOnServer(s -> player(s).getInventory().countItem(OmniItems.OWL_TOTEM)) == 1, "she never holds more than one");
		// used in the main hand: an owl, on her own wings and not in creative flight
		String owl = server.computeOnServer(s -> {
			ServerPlayer p = player(s);
			var inv = p.getInventory();
			int at = inv.findSlotMatchingItem(new ItemStack(OmniItems.OWL_TOTEM));
			ItemStack totem = inv.getItem(at);
			inv.setItem(at, ItemStack.EMPTY);
			inv.selected = 0;
			inv.setItem(0, totem);
			inv.setItem(1, new ItemStack(Items.DIAMOND_PICKAXE));
			boolean before = com.omnispell.costume.OwlForm.is(p) || p.getAbilities().mayfly;
			p.gameMode.useItem(p, p.level(), totem, InteractionHand.MAIN_HAND);
			return (before ? "already " : "") + (com.omnispell.costume.OwlForm.is(p) ? "owl" : "not owl") + (p.getAbilities().mayfly ? " flies" : " grounded") + String.format(" %.2f", p.getBbHeight());
		});
		check(owl.startsWith("owl grounded 0.9"), "using the totem in hand turns her into an owl, half her height, without creative flight (" + owl + ")");
		context.waitTicks(10);
		check(context.computeOnClient(c -> com.omnispell.costume.OwlForm.is(c.player)), "everyone's game is told she is an owl");
		check(server.computeOnServer(s -> com.omnispell.costume.OwlForm.hindered(player(s))), "an owl cannot fight or mine");
		context.runOnClient(c -> {
			c.options.hideGui = true;
			c.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
			c.options.fov().set(30);
			c.player.setXRot(10f);
		});
		int owlFaces = context.computeOnClient(c -> {
			CostumeModels.Model m = CostumeModels.get("owl");
			int n = 0;
			for (String bone : new String[] {"owl_body", "owl_head", "wing_right", "wing_left"}) {
				CostumeModels.Bone b = m.bone(bone);
				if (b == null || b.size() < 6) return -1;
				n += b.size();
			}
			return n;
		});
		check(owlFaces > 100, "the owl's body, head and wings all load (" + owlFaces + " faces)");
		turn(context, 30f);
		context.waitTicks(40);
		context.takeScreenshot("owl-perched");
		turn(context, 0f);
		context.runOnClient(c -> c.options.setCameraType(CameraType.THIRD_PERSON_BACK));
		context.waitTicks(4);
		context.takeScreenshot("owl-perched-back");
		// in the air: wings out and beating
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			p.teleportTo(p.getX(), p.getY() + 20, p.getZ());
			phase(p, 3);
		});
		context.runOnClient(c -> c.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
		context.waitTicks(12);
		// gliding: a slow fall that costs nothing
		double[] a = flight(server);
		context.waitTicks(40);
		double[] b = flight(server);
		check(a[0] - b[0] > 2 && a[0] - b[0] < 5, "an owl sinks slowly (" + String.format("%.1f", a[0] - b[0]) + " blocks in two seconds)");
		check(b[1] >= a[1], "gliding costs no mana (" + a[1] + " to " + b[1] + ")");
		context.getInput().holdKey(o -> o.keyUp);
		context.waitTicks(30);
		context.getInput().releaseKey(o -> o.keyUp);
		double[] c1 = flight(server);
		check(Math.hypot(c1[2] - b[2], c1[3] - b[3]) > 6, "and it carries her forward (" + String.format("%.1f", Math.hypot(c1[2] - b[2], c1[3] - b[3])) + " blocks in a second and a half)");
		// flapping: up, for a little Phase mana a beat
		context.waitTicks(10);
		a = flight(server);
		context.getInput().holdKey(o -> o.keyJump);
		context.waitTicks(40);
		context.getInput().releaseKey(o -> o.keyJump);
		b = flight(server);
		check(b[0] - a[0] > 3, "holding jump beats her wings and lifts her (" + String.format("%.1f", b[0] - a[0]) + " blocks)");
		check(a[1] - b[1] > 0.5 && a[1] - b[1] < 1.3, "each beat costs a little Phase mana (" + String.format("%.2f", a[1] - b[1]) + " for two seconds)");
		// with none left she can only glide
		for (int i = 0; i < 2; i++) {
			server.runOnServer(s -> phase(player(s), 0));
			if (i == 0) a = flight(server);
			context.getInput().holdKey(o -> o.keyJump);
			context.waitTicks(15);
		}
		context.getInput().releaseKey(o -> o.keyJump);
		b = flight(server);
		check(b[0] < a[0], "without Phase mana she can't climb (" + String.format("%.1f", b[0] - a[0]) + ")");
		// diving: faster, and still unhurt on landing
		server.runOnServer(s -> player(s).setHealth(player(s).getMaxHealth()));
		a = flight(server);
		context.getInput().holdKey(o -> o.keyShift);
		context.waitTicks(20);
		b = flight(server);
		check(a[0] - b[0] > 5, "crouching dives (" + String.format("%.1f", a[0] - b[0]) + " blocks in a second)");
		context.waitTicks(80);
		context.getInput().releaseKey(o -> o.keyShift);
		check(server.computeOnServer(s -> player(s).onGround() && player(s).getHealth() >= player(s).getMaxHealth()), "she lands unhurt");
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			p.teleportTo(p.getX(), p.getY() + 14, p.getZ());
			phase(p, 3);
		});
		context.waitTicks(20);
		context.getInput().holdKey(o -> o.keyJump);
		for (int i = 0; i < 3; i++) {
			context.takeScreenshot("owl-flying-" + (char) ('a' + i));
			context.waitTicks(3);
		}
		context.getInput().releaseKey(o -> o.keyJump);
		context.waitTicks(15);
		context.takeScreenshot("owl-gliding");
		turn(context, 40f);
		context.getInput().holdKey(o -> o.keyUp);
		context.waitTicks(12);
		context.takeScreenshot("owl-flying-forward");
		context.getInput().releaseKey(o -> o.keyUp);
		turn(context, 0f);
		context.runOnClient(c -> {
			c.options.setCameraType(CameraType.FIRST_PERSON);
			c.options.hideGui = false;
		});
		context.waitTicks(4);
		context.takeScreenshot("owl-first-person");
		// holding anything else turns her back, and takes the flight away
		server.runOnServer(s -> player(s).getInventory().selected = 1);
		context.waitTicks(5);
		String back = server.computeOnServer(s -> {
			ServerPlayer p = player(s);
			return (com.omnispell.costume.OwlForm.is(p) ? "owl" : "herself") + (p.getAbilities().mayfly ? " flies" : " grounded") + String.format(" %.1f", p.getBbHeight())
					+ (p.hasEffect(net.minecraft.world.effect.MobEffects.SLOW_FALLING) ? " gently" : "");
		});
		check(back.equals("herself grounded 1.8 gently"), "holding something else turns her back, without flight, and lets her down gently (" + back + ")");
		context.waitTicks(60);
		// the amulet off: the totem is gone
		server.runOnServer(s -> wear(player(s), amulet(null)));
		context.waitTicks(25);
		check(server.computeOnServer(s -> player(s).getInventory().countItem(OmniItems.OWL_TOTEM)) == 0, "taking the amulet off, the totem is gone");
		server.runCommand("gamemode creative @a");
		context.runOnClient(c -> c.options.fov().set(40));
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		check(Costumes.byName("Savior").equals("savior") && Costumes.byName("  AVA ").equals("ava") && Costumes.byName("savior   hooded").equals("savior_hooded") && Costumes.byName("dauntless").equals("savior_hooded")
				&& Costumes.byName("Bob") == null, "amulet names match the costumes whatever the case");
		if (!hooked) {
			hooked = true;
			net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(c -> {
				if (c.player == null || turn == 0f) return;
				float yaw = c.player.getYRot() + turn;
				c.player.yBodyRot = c.player.yBodyRotO = yaw;
				c.player.yHeadRot = c.player.yHeadRotO = yaw;
			});
		}
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			server.runCommand("gamemode creative @a");
			server.runCommand("time set noon");
			server.runCommand("weather clear");
			server.runCommand("gamerule doDaylightCycle false");
			context.runOnClient(c -> c.options.fov().set(40));
			int[] fov = {70};
			// a stone floor to stand on and a plain wall behind, so the shots are easy to read
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				var level = p.serverLevel();
				net.minecraft.core.BlockPos at = p.blockPosition().offset(0, 30, 0);
				for (int x = -12; x <= 12; x++) for (int z = -12; z <= 12; z++)
					level.setBlockAndUpdate(at.offset(x, -1, z), net.minecraft.world.level.block.Blocks.SMOOTH_STONE.defaultBlockState());
				p.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
				p.setYRot(200f);
				p.setXRot(0f);
				p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
				p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
				p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
			});
			context.waitTicks(40);
			String[][] costumes = {{"Savior", "savior"}, {"Dauntless", "savior_hooded"}, {"Ava", "ava"}, {"Snapshot", "snapshot"}, {"Exodus", "exodus"}};
			for (String[] costume : costumes) {
				String where = server.computeOnServer(s -> wear(player(s), amulet(costume[0])));
				check(!where.equals("nowhere"), "an amulet named " + costume[0] + " can be worn (" + where + ")");
				context.waitTicks(10);
				String seen = context.computeOnClient(c -> CostumeState.worn(c.player));
				check(costume[1].equals(seen), "wearing it, the player is dressed as " + costume[0] + " (" + seen + ")");
				PlayerSkin skin = context.computeOnClient(c -> c.player.getSkin());
				check(skin.texture().getPath().endsWith("costume/" + costume[1] + ".png") && skin.model() == PlayerSkin.Model.SLIM && skin.capeTexture() == null,
						"the costume's skin is worn on the slim model, without the player's own cape");
				int faces = context.computeOnClient(c -> {
					CostumeModels.Model m = CostumeModels.get(costume[1]);
					int n = 0;
					boolean caped = !costume[1].equals("snapshot") && !costume[1].equals("exodus"); // those two wear no cape
					for (String bone : new String[] {"hair", "body", "right_arm", "left_arm", "right_leg", "left_leg", "cape"}) {
						CostumeModels.Bone b = m.bone(bone);
						if (bone.equals("cape") && !caped) continue;
						if (b == null || b.size() == 0) return -1;
						n += b.size();
					}
					return n;
				});
				check(faces > 300, "the costume's 3D pieces load for every part of the body (" + faces + " faces)");
				shots(context, costume[1]);
				context.runOnClient(c -> c.options.setCameraType(CameraType.FIRST_PERSON));
			}
			parts(context, server);
			// An unnamed amulet does nothing.
			server.runOnServer(s -> wear(player(s), amulet(null)));
			context.waitTicks(10);
			check(context.computeOnClient(c -> CostumeState.worn(c.player)) == null, "an amulet with no name dresses nobody");
			// Nor does a named amulet just carried in the pack.
			server.runOnServer(s -> {
				wear(player(s), amulet(null));
				player(s).getInventory().add(amulet("Ava"));
			});
			context.waitTicks(10);
			check(context.computeOnClient(c -> CostumeState.worn(c.player)) == null, "an amulet carried in the inventory dresses nobody");
			powers(context, server);
			context.runOnClient(c -> {
				c.options.hideGui = false;
				c.options.setCameraType(CameraType.FIRST_PERSON);
				c.options.fov().set(fov[0]);
			});
		}
	}
}
