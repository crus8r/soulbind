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
