package com.omnispell.test;

import com.omnispell.client.BookScreen;
import com.omnispell.client.ClientState;
import com.omnispell.item.OmniItems;
import com.omnispell.item.WandItem;
import com.omnispell.net.OmniNet;
import com.omnispell.player.PlayerData;
import com.omnispell.player.PlayerStore;
import com.omnispell.spell.SpellGenerator;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * The Book of Words as an open book: a picture of every page, a word struck from the dictionary and learned again,
 * the Archive that cannot be renamed or removed, and a costume's parts switched from the Wand page.
 */
public class BookTest implements FabricClientGameTest {
	private static void check(boolean condition, String what) {
		if (!condition) throw new AssertionError("FAILED: " + what);
		System.out.println("[omnispell-test] ok: " + what);
	}

	private static ServerPlayer player(MinecraftServer server) {
		return server.getPlayerList().getPlayers().get(0);
	}

	private static void set(String field, Object value) {
		try {
			var f = BookScreen.class.getDeclaredField(field);
			f.setAccessible(true);
			f.set(null, value);
		} catch (ReflectiveOperationException e) {
			throw new RuntimeException(e);
		}
	}

	private static void shot(ClientGameTestContext context, int tab, String name) {
		context.runOnClient(c -> c.setScreen(BookScreen.onTab(tab)));
		context.waitTicks(6);
		context.takeScreenshot("book-" + name);
	}

	/** The map key: with Xaero's Minimap in the pack the minimap starts hidden, and the key shows it, enlarges it and hides it. */
	private static void mapKey(ClientGameTestContext context) {
		if (!com.omnispell.client.MapKey.XAERO) {
			System.out.println("[omnispell-test] Xaero's Minimap is not installed: the map key is not tried");
			return;
		}
		var key = com.omnispell.client.OmnispellClient.MAP;
		check(key != null && key.saveString().equals("key.keyboard.m"), "the map key is on M (" + (key == null ? "none" : key.saveString()) + ")");
		context.runOnClient(c -> {
			for (var other : c.options.keyMappings) {
				if (other != key && other.saveString().equals("key.keyboard.m")) throw new AssertionError("FAILED: " + other.getName() + " is still on M");
			}
		});
		String worldMap = context.computeOnClient(c -> {
			for (var other : c.options.keyMappings) if (other.getName().equals("gui.xaero_open_map")) return other.saveString();
			return "none";
		});
		check(worldMap.equals("key.keyboard.comma") || worldMap.equals("none"), "nothing else is left on M: Xaero's world map has moved to the comma key (" + worldMap + ")");
		int first = context.computeOnClient(c -> com.omnispell.client.MapKey.state());
		check(first == 0, "the minimap is hidden to begin with (" + first + ")");
		context.takeScreenshot("map-0-hidden");
		int[] want = {1, 2, 0};
		String[] names = {"shows the minimap", "makes it large", "hides it again"};
		for (int i = 0; i < want.length; i++) {
			context.getInput().pressKey(key);
			context.waitTicks(10);
			int now = context.computeOnClient(c -> com.omnispell.client.MapKey.state());
			check(now == want[i], "press " + (i + 1) + " of the map key " + names[i] + " (" + now + ")");
			context.takeScreenshot("map-" + (i + 1));
		}
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		var realTransport = SpellGenerator.transport;
		var realOracle = SpellGenerator.oracle;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			SpellGenerator.transport = OmnispellClientTest::fakeGenerator;
			SpellGenerator.oracle = OmnispellClientTest::fakeGenerator;
			server.runCommand("gamemode survival @a");
			server.runCommand("time set noon");
			context.waitTicks(40);
			server.runOnServer(s -> player(s).getInventory().setItem(1, WandItem.create("oak", "diamond")));
			context.getInput().pressKey(options -> options.keyHotbarSlots[1]);
			mapKey(context);
			server.runCommand("execute as @a run omnispell words all");
			server.runCommand("execute as @a run omnispell types");
			server.runCommand("execute as @a run omnispell essence 100");
			context.waitTicks(10);

			// ---- every page
			shot(context, 1, "craft-empty");
			context.runOnClient(c -> BookScreen.preset("attack", List.of("base:Fire", "command:Sever", "intention:Malice")));
			shot(context, 1, "craft-filled");
			set("craftType", "ritual");
			shot(context, 1, "craft-ritual");
			set("craftType", "attack");
			OmnispellClientTest.craftAndSave(context, server, "attack", "base:Fire,command:Sever,intention:Malice");
			OmnispellClientTest.craftAndSave(context, server, "exploration", "base:Light,command:Envelop,intention:Concealment");
			OmnispellClientTest.craftAndSave(context, server, "defense", "base:Earth,command:Shield,intention:Warding");
			OmnispellClientTest.craftAndSave(context, server, "conjuration", "base:Nature,command:Summon,intention:Creation,attribute:Wolf");
			server.runCommand("execute as @a run omnispell craft attack base:Water,command:Sever,intention:Malice");
			server.waitFor(s -> PlayerStore.get(player(s)).pending != null, 100);
			context.waitTicks(5);
			shot(context, 1, "new-spell");
			server.runCommand("execute as @a run omnispell save");
			context.waitTicks(5);
			shot(context, 2, "spellbook");
			shot(context, 6, "wand");
			shot(context, 3, "guide");
			context.runOnClient(c -> c.setScreen(new com.omnispell.client.WaypointScreen("test", "Home", 0,
					"[[\"Mine\"],[],[],[],[\"\",\"Far Field\"],[],[],[\"\"],[],[],[],[],[],[],[\"a\",\"b\",\"c\"],[],[],[\"Tower\"],[],[\"Dark\"]]")));
			context.waitTicks(6);
			context.takeScreenshot("book-waypoint");
			context.runOnClient(c -> {
				StringBuilder json = new StringBuilder("{\"x\":0,\"y\":64,\"z\":0,\"colours\":[");
				for (int i = 0; i < com.omnispell.waypoint.Waypoints.COLORS.length; i++) json.append(i > 0 ? "," : "").append("{\"count\":").append(i % 6 == 0 ? 2 : i % 5 == 0 ? 1 : 0).append(",\"name\":\"").append(i == 6 ? "Home +1" : i == 12 ? "Mountain base" : "").append("\"}");
				json.append("],\"realms\":[");
				String[] realms = {"Overworld", "Nether", "End", "Enchanted Forest", "Aether", "Otherside", "Bumblezone", "Void"};
				for (int i = 0; i < realms.length; i++) json.append(i > 0 ? "," : "").append("{\"name\":\"").append(realms[i]).append("\",\"index\":").append(i).append(",\"ok\":").append(i != 5).append(",\"why\":\"You have not been there.\"}");
				c.setScreen(new com.omnispell.client.SummonedScreen(json.append("]}").toString()));
			});
			context.waitTicks(6);
			context.takeScreenshot("book-summoned");
			context.runOnClient(c -> c.setScreen(null));
			context.waitTicks(6);
			context.takeScreenshot("book-hud");
			// a small window: everything still has its place
			context.runOnClient(c -> {
				c.options.guiScale().set(3);
				c.resizeDisplay();
			});
			for (int t : new int[]{0, 1, 2, 6, 3, 5}) shot(context, t, "small-" + t);
			context.runOnClient(c -> {
				c.options.guiScale().set(2);
				c.resizeDisplay();
			});
			String faults = context.computeOnClient(c -> String.join("; ", com.omnispell.client.Guide.faults()));
			check(faults.isEmpty(), "every page of the guide and the lore has text, and no paragraph runs too long (" + faults + ")");
			for (String page : new String[]{"Casting", "Defense", "Exploration", "Recipes"}) {
				context.runOnClient(c -> BookScreen.showGuide(page));
				shot(context, 3, "guide-" + page.toLowerCase(java.util.Locale.ROOT));
			}
			context.runOnClient(c -> BookScreen.showGuide("Materials"));
			shot(context, 3, "guide-materials");
			context.runOnClient(c -> BookScreen.showGuide("Getting started"));
			shot(context, 4, "lore");
			shot(context, 5, "bosses");

			// ---- a word struck from the dictionary
			String word = "base:Fire";
			context.runOnClient(c -> {
				try {
					var f = BookScreen.class.getDeclaredField("pickedWord");
					f.setAccessible(true);
					BookScreen screen = BookScreen.onTab(0);
					f.set(screen, word);
					c.setScreen(screen);
				} catch (ReflectiveOperationException e) {
					throw new RuntimeException(e);
				}
			});
			context.waitTicks(6);
			context.takeScreenshot("book-dictionary");
			int spells = server.computeOnServer(s -> PlayerStore.get(player(s)).spells.size());
			context.runOnClient(c -> ClientPlayNetworking.send(new OmniNet.BookAction("forget_word", word)));
			context.waitTicks(10);
			server.runOnServer(s -> {
				PlayerData data = PlayerStore.get(player(s));
				check(!data.words.contains(word) && data.dropped.contains(word), "a word forgotten in the dictionary is struck from it");
				check(data.spells.size() == spells, "the spells made with it stay");
				com.omnispell.player.BookBackup.heal(player(s), data);
				PlayerStore.syncState(player(s));
				check(!data.words.contains(word), "and the book's backup does not bring it back");
			});
			check(context.computeOnClient(c -> !ClientState.words.contains(word)), "the client's dictionary loses it too");
			server.runCommand("execute as @a run omnispell words all");
			context.waitTicks(5);
			server.runOnServer(s -> {
				PlayerData data = PlayerStore.get(player(s));
				check(data.words.contains(word) && data.dropped.isEmpty(), "learned again, it is back");
			});

			// ---- the Archive keeps its name and always stays, without a word said about it
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				PlayerData data = PlayerStore.get(p);
				com.omnispell.spell.SpellCrafting.archive(p, data.spells.get(0).id);
			});
			context.waitTicks(5);
			context.runOnClient(c -> {
				ClientState.message = "";
				ClientPlayNetworking.send(new OmniNet.BookAction("folder_delete", "Archive"));
				ClientPlayNetworking.send(new OmniNet.BookAction("folder_rename", "Archive|Old"));
			});
			context.waitTicks(10);
			server.runOnServer(s -> check(PlayerStore.get(player(s)).folder("Archive") != null && PlayerStore.get(player(s)).folder("Old") == null, "the Archive can be neither removed nor renamed"));
			check(context.computeOnClient(c -> ClientState.message.isEmpty()), "and the game says nothing about it (" + context.computeOnClient(c -> ClientState.message) + ")");
			set("viewFolder", "Archive");
			shot(context, 2, "spellbook-archive");
			set("viewFolder", null);

			// ---- a costume's parts, switched from the Wand page
			server.runOnServer(s -> {
				ItemStack amulet = new ItemStack(OmniItems.AMULET);
				amulet.set(DataComponents.CUSTOM_NAME, Component.literal("Ava"));
				CostumeTest.wear(player(s), amulet);
			});
			context.waitTicks(10);
			shot(context, 6, "wand-costume");
			context.runOnClient(c -> ClientPlayNetworking.send(new OmniNet.BookAction("costume_part", "hair")));
			context.waitTicks(10);
			check(server.computeOnServer(s -> com.omnispell.costume.Costumes.off(player(s))) == com.omnispell.costume.Costumes.HAIR, "the Wand page's switch reaches the amulet");
			shot(context, 6, "wand-costume-hair-off");
			context.runOnClient(c -> {
				ClientPlayNetworking.send(new OmniNet.BookAction("costume_part", "hair"));
				c.setScreen(null);
			});
			server.runOnServer(s -> CostumeTest.wear(player(s), ItemStack.EMPTY));
			context.waitTicks(5);
		} finally {
			SpellGenerator.transport = realTransport;
			SpellGenerator.oracle = realOracle;
		}
	}
}
