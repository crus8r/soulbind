package com.omnispell.spell;

import com.google.gson.JsonObject;
import com.omnispell.Omnispell;
import com.omnispell.data.WordBank;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.level.ServerPlayer;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

/**
 * The Scribe: a program apart from the Oracle that reads a finished spell's two texts (the Oracle's picture of it,
 * and the game's own account of what it does) and writes them as one description for the book.
 *
 * It changes nothing a spell does. The spell's description stays exactly as it was, since the game reads it; the
 * Scribe's text is kept beside it and shown in its place for as long as the description it was written from stands.
 * With no Scribe to be reached, the book shows the game's own account.
 */
public final class Scribe {
	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();

	/** Tests swap this for a stand-in. In a test run there is no Scribe (null) unless they do, so nothing is sent anywhere. */
	public static Function<JsonObject, CompletableFuture<JsonObject>> transport = System.getProperty("omnispell.gametest") != null ? null : Scribe::post;

	/** The first Scribe that writes short. A text from an earlier one is shown, but asked for again. */
	public static final int REV = 2;

	private Scribe() {
	}

	/** The spell's picture and the game's account of it, where its description is the one followed by the other; else null. */
	static String[] texts(Spell spell) {
		if (spell == null || spell.isRitual() || spell.offline || spell.oracle == null || spell.description == null) return null;
		String picture = spell.oracle.trim();
		String whole = spell.description.trim();
		if (picture.isEmpty() || !whole.startsWith(picture)) return null;
		String account = whole.substring(picture.length()).trim();
		return account.isEmpty() ? null : new String[]{picture, account};
	}

	/** True if this spell's description is two texts the Scribe could write as one, and it has not done so yet. */
	public static boolean wants(Spell spell) {
		if (transport == null || !Omnispell.CONFIG.useScribe || !Omnispell.CONFIG.useGenerator || !Omnispell.CONFIG.useOracle) return false;
		return texts(spell) != null && !(current(spell) && spell.cleanRev >= REV);
	}

	/** True while the Scribe's text was written from the description the spell has now. */
	public static boolean current(Spell spell) {
		return spell.clean != null && !spell.clean.isBlank() && spell.description != null && spell.cleanOf == spell.description.hashCode();
	}

	private static volatile boolean early; // an earlier Scribe answered: no use asking it for the rest of the book

	private static int rev(JsonObject json) {
		try {
			return (int) Double.parseDouble(json.get("rev").getAsString());
		} catch (RuntimeException e) {
			return 1;
		}
	}

	private static Path kept(String picture, String account) {
		String name;
		try {
			byte[] hash = java.security.MessageDigest.getInstance("SHA-1").digest((picture + "\n" + account).getBytes(StandardCharsets.UTF_8));
			name = java.util.HexFormat.of().formatHex(hash);
		} catch (java.security.NoSuchAlgorithmException e) {
			name = Integer.toHexString((picture + "\n" + account).hashCode());
		}
		return FabricLoader.getInstance().getConfigDir().resolve("omnispell").resolve("scribe").resolve(name + "-" + REV + ".txt");
	}

	private static void take(Spell spell, String text, String from, int rev) {
		spell.clean = text;
		spell.cleanOf = from.hashCode();
		spell.cleanRev = rev;
	}

	/**
	 * Writes the spell's one description, from the copy kept here or by asking the Scribe. Completes with true if the
	 * spell has it now; with false nothing changed. Never fails, and gives up after the time the config allows.
	 */
	public static CompletableFuture<Boolean> write(Spell spell) {
		String[] texts = texts(spell);
		if (texts == null) return CompletableFuture.completedFuture(false);
		String from = spell.description;
		Path file = kept(texts[0], texts[1]);
		try {
			if (Files.exists(file)) {
				String text = Files.readString(file).trim();
				if (!text.isEmpty()) {
					take(spell, text, from, REV);
					return CompletableFuture.completedFuture(true);
				}
			}
		} catch (Exception e) {
			Omnispell.LOG.warn("Could not read the Scribe's kept text {}", file, e);
		}
		JsonObject body = new JsonObject();
		body.addProperty("picture", texts[0]);
		body.addProperty("account", texts[1]);
		if (spell.name != null) body.addProperty("name", spell.name);
		if (spell.type != null) body.addProperty("spellType", spell.type);
		CompletableFuture<JsonObject> asked;
		try {
			asked = transport.apply(body);
		} catch (RuntimeException e) {
			asked = CompletableFuture.failedFuture(e);
		}
		return asked.orTimeout(Math.max(5, Omnispell.CONFIG.scribeTimeoutSeconds), TimeUnit.SECONDS).handle((json, error) -> {
			String text = error == null && json != null && json.has("text") && json.get("text").isJsonPrimitive() ? json.get("text").getAsString().trim() : "";
			if (text.isEmpty()) {
				Omnispell.LOG.info("The Scribe did not rewrite {} ({}); its two texts are shown as they are", spell.id, error == null ? "no text" : error.getMessage());
				return false;
			}
			int rev = rev(json);
			early = rev < REV;
			if (early) { // the earlier Scribe still answers: its text runs long, so the game's own account stands
				Omnispell.LOG.info("The Scribe that answered for {} is an earlier one ({})", spell.id, rev);
				return false;
			}
			try {
				Files.createDirectories(file.getParent());
				Files.writeString(file, text);
			} catch (Exception e) {
				Omnispell.LOG.warn("Could not keep the Scribe's text {}", file, e);
			}
			take(spell, text, from, rev);
			return true;
		});
	}

	/**
	 * The spells in a player's book the Scribe has not written, or whose description has changed since it did: one at
	 * a time, in the background. The book is sent again once any of them has its text.
	 */
	public static void catchUp(ServerPlayer player) {
		if (transport == null || !Omnispell.CONFIG.useScribe) return;
		var server = player.getServer();
		java.util.UUID id = player.getUUID();
		CompletableFuture<Boolean> chain = CompletableFuture.completedFuture(false);
		int asked = 0;
		early = false;
		for (Spell spell : new java.util.ArrayList<>(com.omnispell.player.PlayerStore.get(player).spells)) {
			if (!wants(spell) || ++asked > 40) continue;
			chain = chain.thenCompose(any -> early ? CompletableFuture.completedFuture(any) : write(spell).thenApply(done -> done || any));
		}
		chain.thenAccept(any -> {
			if (!any || server == null) return;
			server.execute(() -> {
				ServerPlayer online = server.getPlayerList().getPlayer(id);
				if (online == null) return;
				com.omnispell.player.PlayerStore.save(online);
				com.omnispell.player.PlayerStore.syncState(online);
			});
		});
	}

	private static CompletableFuture<JsonObject> post(JsonObject body) {
		HttpRequest request = HttpRequest.newBuilder(URI.create(Omnispell.CONFIG.scribeUrl))
				.timeout(Duration.ofSeconds(Math.max(5, Omnispell.CONFIG.scribeTimeoutSeconds)))
				.header("Content-Type", "application/json")
				.header("apikey", Omnispell.CONFIG.generatorKey)
				.header("Authorization", "Bearer " + Omnispell.CONFIG.generatorKey)
				.POST(HttpRequest.BodyPublishers.ofString(body.toString()))
				.build();
		return HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofString()).thenApply(response -> {
			if (response.statusCode() != 200) throw new IllegalStateException("HTTP " + response.statusCode());
			return WordBank.GSON.fromJson(response.body(), JsonObject.class);
		});
	}
}
