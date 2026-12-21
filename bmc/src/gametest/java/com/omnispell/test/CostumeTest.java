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
	private static String wear(ServerPlayer p, ItemStack stack) {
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
			String[][] costumes = {{"Savior", "savior"}, {"Dauntless", "savior_hooded"}, {"Ava", "ava"}};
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
					for (String bone : new String[] {"head", "body", "right_arm", "left_arm", "right_leg", "left_leg", "cape"}) {
						CostumeModels.Bone b = m.bone(bone);
						if (b == null || b.size() == 0) return -1;
						n += b.size();
					}
					return n;
				});
				check(faces > 300, "the costume's 3D pieces load for every part of the body (" + faces + " faces)");
				shots(context, costume[1]);
				context.runOnClient(c -> c.options.setCameraType(CameraType.FIRST_PERSON));
			}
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
			context.runOnClient(c -> {
				c.options.hideGui = false;
				c.options.setCameraType(CameraType.FIRST_PERSON);
				c.options.fov().set(fov[0]);
			});
		}
	}
}
