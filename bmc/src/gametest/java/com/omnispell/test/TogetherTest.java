package com.omnispell.test;

import com.omnispell.costume.Costumes;
import com.omnispell.costume.Leap;
import com.omnispell.costume.OwlForm;
import com.omnispell.item.OmniItems;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;

/**
 * Two people playing: this game opens its world to the network and a second, ordinary game joins it. Only run on
 * purpose (-Domnispell.together=&lt;port&gt;), since it needs that second game to be started as well.
 */
public class TogetherTest implements FabricClientGameTest {
	private static void check(boolean condition, String what) {
		if (!condition) throw new AssertionError("FAILED: " + what);
		System.out.println("[omnispell-test] ok: " + what);
	}

	private static ServerPlayer host(MinecraftServer s) {
		return s.getPlayerList().getPlayers().get(0);
	}

	private static ServerPlayer friend(MinecraftServer s) {
		return s.getPlayerList().getPlayers().size() < 2 ? null : s.getPlayerList().getPlayers().get(1);
	}

	private static ItemStack amulet(String name) {
		ItemStack stack = new ItemStack(OmniItems.AMULET);
		stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
		return stack;
	}

	private static void still(TestServerContext server, String when) {
		check(server.computeOnServer(s -> friend(s) != null && !friend(s).hasDisconnected()), "the friend is still here " + when);
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		Integer port = Integer.getInteger("omnispell.together");
		if (port == null) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			context.waitTicks(40);
			context.runOnClient(c -> {
				c.getSingleplayerServer().setUsesAuthentication(false); // the second game has no account
				if (!c.getSingleplayerServer().publishServer(GameType.SURVIVAL, false, port)) throw new AssertionError("FAILED: could not open to the network");
			});
			System.out.println("[omnispell-test] OPEN on " + port);
			for (int i = 0; i < 600 && server.computeOnServer(s -> friend(s) == null); i++) context.waitTicks(20);
			check(server.computeOnServer(s -> friend(s) != null), "a friend joins the world");
			context.waitTicks(200);
			still(server, "ten seconds after joining");
			server.runOnServer(s -> {
				ServerPlayer h = host(s), f = friend(s);
				f.teleportTo(h.serverLevel(), h.getX(), h.getY(), h.getZ() + 12, 180, 0);
				h.teleportTo(h.serverLevel(), h.getX(), h.getY(), h.getZ(), 0, 0);
			});
			context.waitTicks(40);
			for (String name : new String[] {"Savior", "Dauntless", "Ava", "Snapshot", "Exodus"}) {
				server.runOnServer(s -> {
					CostumeTest.wear(friend(s), amulet(name));
					CostumeTest.wear(host(s), amulet(name));
					friend(s).getInventory().setItem(0, new ItemStack(Items.IRON_SWORD));
				});
				context.waitTicks(40);
				check(context.computeOnClient(c -> c.level.players().stream().filter(p -> p != c.player).anyMatch(p -> Costumes.worn(p) != null)), "the host sees the friend as " + name);
				context.takeScreenshot("together-" + name.toLowerCase(java.util.Locale.ROOT));
				still(server, "with both dressed as " + name);
			}
			// the friend as an owl
			server.runOnServer(s -> CostumeTest.wear(friend(s), amulet("Ava")));
			context.waitTicks(30);
			server.runOnServer(s -> {
				ServerPlayer f = friend(s);
				f.getInventory().clearContent();
				f.getInventory().setItem(f.getInventory().selected, new ItemStack(OmniItems.OWL_TOTEM));
				OwlForm.use(f);
			});
			context.waitTicks(30);
			check(context.computeOnClient(c -> c.level.players().stream().anyMatch(p -> p != c.player && OwlForm.is(p))), "the host sees the friend as an owl");
			context.takeScreenshot("together-owl");
			server.runOnServer(s -> OwlForm.use(friend(s)));
			context.waitTicks(20);
			still(server, "after being an owl");
			// leaping to each other
			for (int turn = 0; turn < 2; turn++) {
				boolean hostLeaps = turn == 0;
				server.runOnServer(s -> {
					ServerPlayer who = hostLeaps ? host(s) : friend(s), to = hostLeaps ? friend(s) : host(s);
					CostumeTest.wear(who, amulet("Savior"));
					com.omnispell.player.PlayerStore.get(who).mana[com.omnispell.player.ManaPool.PHASE.ordinal()] = 3;
					who.teleportTo(who.serverLevel(), who.getX(), who.getY(), to.getZ() - 25, 0, 0);
				});
				context.waitTicks(40);
				double before = server.computeOnServer(s -> {
					ServerPlayer who = hostLeaps ? host(s) : friend(s);
					who.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
					Leap.use(who);
					return (double) host(s).distanceTo(friend(s));
				});
				context.waitTicks(60);
				double after = server.computeOnServer(s -> (double) host(s).distanceTo(friend(s)));
				System.out.println("[omnispell-test] leap: " + before + " to " + after);
				check(before > 15 && after < 4, (hostLeaps ? "the host leaps to the friend" : "the friend leaps to the host") + String.format(" (%.1f to %.1f blocks)", before, after));
				still(server, "after a leap");
			}
			context.runOnClient(c -> c.options.setCameraType(CameraType.FIRST_PERSON));
			context.waitTicks(400);
			still(server, "at the end");
			System.out.println("[omnispell-test] TOGETHER DONE");
			context.waitTicks(40);
		}
	}
}
