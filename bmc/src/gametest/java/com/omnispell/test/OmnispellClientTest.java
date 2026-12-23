package com.omnispell.test;

import com.google.gson.JsonObject;
import com.omnispell.block.ArcaneWellBlock;
import com.omnispell.client.BookScreen;
import com.omnispell.client.ClientState;
import com.omnispell.client.OmnispellClient;
import com.omnispell.data.WordBank;
import com.omnispell.item.OmniItems;
import com.omnispell.item.WandItem;
import com.omnispell.player.ManaPool;
import com.omnispell.player.PlayerData;
import com.omnispell.player.PlayerStore;
import com.omnispell.spell.Spell;
import com.omnispell.spell.SpellGenerator;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Starts a real game, joins a new world and plays through Omnispell: starter
 * bundle, the book, crafting, casting, mana, the arcane well and death.
 * The spell generator is replaced by a stand-in that answers in the generator's
 * own format, so the test never spends AI credits.
 */
public class OmnispellClientTest implements FabricClientGameTest {
	private static String overlay(net.minecraft.client.Minecraft c) {
		try {
			var f = net.minecraft.client.gui.Gui.class.getDeclaredField("overlayMessageString");
			f.setAccessible(true);
			Object v = f.get(c.gui);
			return v == null ? "none" : ((net.minecraft.network.chat.Component) v).getString();
		} catch (Exception e) {
			return "?" + e;
		}
	}

	private static String regionCount(Object screen) {
		try {
			var f = BookScreen.class.getDeclaredField("regions");
			f.setAccessible(true);
			return String.valueOf(((java.util.List<?>) f.get(screen)).size());
		} catch (Exception e) {
			return e.toString();
		}
	}

	/** Everything that was not so. The test goes on, to find them all in one run, and fails at its end. */
	private static final java.util.List<String> WRONG = java.util.Collections.synchronizedList(new java.util.ArrayList<>());

	private static void check(boolean condition, String what) {
		if (!condition) WRONG.add(what);
		System.out.println((condition ? "[omnispell-test] ok: " : "[omnispell-test] FAILED: ") + what);
	}

	private static ServerPlayer player(MinecraftServer server) {
		return server.getPlayerList().getPlayers().get(0);
	}

	/** Answers like the website's generate-spell function does. */
	static CompletableFuture<JsonObject> fakeGenerator(JsonObject request) {
		String type = request.get("spellType").getAsString();
		if (request.getAsJsonArray("words").size() == 1) {
			String base = request.getAsJsonArray("words").get(0).getAsJsonObject().get("english").getAsString();
			String[] look = switch (base) { // element, tier, pattern, particles
				case "Ice" -> new String[]{"ice", "3", "beam", "snowflakes"};
				case "Shadow" -> new String[]{"shadow", "5", "vortex", "wisps"};
				case "Light" -> new String[]{"light", "4", "nova", "motes"};
				case "Nature" -> new String[]{"nature", "2", "spiral", "leaves"};
				default -> new String[]{"fire", "1", "directional", "embers"};
			};
			String one = "{\"spell\":{\"tier\":" + look[1] + ",\"description\":\"A showcase spell.\",\"effect\":\"Deals damage.\",\"school\":\"Elemental Magic\",\"is_dark_magic\":false,"
					+ "\"effect_code\":{\"type\":\"damage\",\"primary_value\":" + (Integer.parseInt(look[1]) * 10) + ",\"duration\":0,\"element\":\"" + look[0] + "\",\"status\":\"none\",\"secondary\":null,\"modifiers\":[]},"
					+ "\"visual_manifest\":{\"pattern\":\"" + look[2] + "\",\"shape\":\"bolt\",\"color1\":\"" + look[0] + "\",\"color2\":\"" + look[0] + "\",\"particles\":\"" + look[3] + "\",\"motion\":\"cascade\",\"intensity\":" + look[1] + ",\"screenEffect\":\"none\"}}}";
			return CompletableFuture.completedFuture(WordBank.GSON.fromJson(one, JsonObject.class));
		}
		String code = switch (type) {
			case "defense" -> "{\"type\":\"shield\",\"primary_value\":25,\"duration\":3,\"element\":\"arcane\",\"status\":\"none\",\"secondary\":null,\"modifiers\":[\"thorns:5:3\"]}";
			case "enchantment" -> "{\"type\":\"buff\",\"primary_value\":20,\"duration\":3,\"element\":\"light\",\"status\":\"none\",\"secondary\":\"speed_boost\",\"modifiers\":[\"evasion:25:3\",\"regeneration:6:3\"]}";
			case "conjuration" -> "{\"type\":\"summon\",\"primary_value\":12,\"duration\":3,\"element\":\"nature\",\"status\":\"none\",\"secondary\":null,\"modifiers\":[\"summoned_creature:12:3:Ember_Wolf\"]}";
			case "charm" -> "{\"type\":\"status\",\"primary_value\":0,\"duration\":2,\"element\":\"arcane\",\"status\":\"stun\",\"secondary\":null,\"modifiers\":[]}";
			default -> "{\"type\":\"damage\",\"primary_value\":30,\"duration\":0,\"element\":\"fire\",\"status\":\"none\",\"secondary\":null,\"modifiers\":[\"critical_strike:20:1\",\"bleed:4:3\"]}";
		};
		String json = "{\"spell\":{\"tier\":3,\"description\":\"A searing lance of flame that cuts through the target.\","
				+ "\"effect\":\"Deals 30 fire damage and leaves the target bleeding for 3 turns.\",\"school\":\"Elemental Magic\",\"is_dark_magic\":false,"
				+ "\"effect_code\":" + code + ","
				+ "\"visual_manifest\":{\"pattern\":\"beam\",\"shape\":\"bolt\",\"color1\":\"fire\",\"color2\":\"light\",\"particles\":\"embers\",\"motion\":\"cascade\",\"intensity\":3,\"screenEffect\":\"flash\"}},"
				+ "\"fromMemory\":false,\"isNewDiscovery\":true}";
		return CompletableFuture.completedFuture(WordBank.GSON.fromJson(json, JsonObject.class));
	}

	/** Presses a spell key twice: the first press shows the name, the second casts. */
	private static TestServerContext SERVER;

	/** A zombie that stands still (no AI) and keeps the sun off (a cap), for spells to be tried on. */
	private static net.minecraft.world.entity.Mob stillFoe(ServerLevel level, BlockPos at, double dx, double dz) {
		var z = EntityType.ZOMBIE.create(level);
		z.omni$snapTo(at.getX() + 0.5 + dx, at.getY(), at.getZ() + 0.5 + dz, 180f, 0f);
		z.setNoAi(true);
		z.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
		level.addFreshEntity(z);
		return z;
	}

	/** An attack the ninth-plan Oracle could make: Ether (arcane), with the given delivery, form, status and toggles. */
	private static com.omnispell.spell.Spell arsSpell(String delivery, String form, String status, String... modifiers) {
		com.omnispell.spell.Spell s = new com.omnispell.spell.Spell();
		s.type = "attack";
		s.tier = 3;
		s.name = "Ars Test";
		s.words.addAll(java.util.List.of("base:Ether", "command:Release", "intention:Malice"));
		s.code.type = "damage";
		s.code.primaryValue = 20;
		s.code.duration = 2;
		s.code.element = "arcane";
		s.code.status = status;
		s.code.modifiers.addAll(java.util.List.of(modifiers));
		s.plan = new com.omnispell.spell.Spell.Plan();
		s.plan.version = 9;
		s.plan.delivery = delivery;
		s.plan.form = form;
		return s;
	}

	private static boolean castArs(ServerPlayer p, com.omnispell.spell.Spell spell) {
		return com.omnispell.spell.CombatEffects.cast(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), spell));
	}

	/** One part of a ritual, made of these words. */
	private static com.omnispell.spell.Spell.RitualPart part(String... ids) {
		com.omnispell.spell.Spell.RitualPart part = new com.omnispell.spell.Spell.RitualPart();
		part.words = new java.util.ArrayList<>(java.util.List.of(ids));
		part.label = com.omnispell.spell.Spell.incantation(part.words);
		return part;
	}

	private static boolean hurt(net.minecraft.world.entity.LivingEntity e) {
		return e.getHealth() < e.getMaxHealth();
	}

	private static ItemStack charmGem(ServerLevel level, String charm, int strength) {
		ItemStack gem = new ItemStack(Items.AMETHYST_SHARD);
		var holder = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
				.get(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ENCHANTMENT, com.omnispell.Omnispell.id(charm)));
		gem.enchant(holder.orElseThrow(), strength);
		return gem;
	}

	private static void cast(ClientGameTestContext context, int slot) {
		// Attack spells cost Force mana; the play-through is not about running dry.
		if (SERVER != null) SERVER.runOnServer(s -> {
			PlayerStore.get(player(s)).mana[com.omnispell.player.ManaPool.FORCE.ordinal()] = 60;
			PlayerStore.get(player(s)).mana[com.omnispell.player.ManaPool.SPIRIT.ordinal()] = 60;
		});
		context.getInput().pressKey(OmnispellClient.CAST[slot]);
		context.waitTicks(3);
		context.getInput().pressKey(OmnispellClient.CAST[slot]);
	}

	static void craftAndSave(ClientGameTestContext context, TestServerContext server, String type, String words) {
		server.runCommand("execute as @a run omnispell craft " + type + " " + words);
		server.waitFor(s -> PlayerStore.get(player(s)).pending != null, 100);
		server.runCommand("execute as @a run omnispell save");
		context.waitTicks(3);
	}

	/** Reads Oracle replies (OMNISPELL_EXPLAIN), works each through the game's rules, writes the result (OMNISPELL_EXPLAIN_OUT). Saves nothing. */
	private static void explainOracle(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			context.waitTicks(20);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				p.getAbilities().instabuild = true;
				com.google.gson.JsonArray out = new com.google.gson.JsonArray();
				try {
					com.google.gson.JsonArray in = WordBank.GSON.fromJson(java.nio.file.Files.readString(java.nio.file.Path.of(System.getenv("OMNISPELL_EXPLAIN"))), com.google.gson.JsonArray.class);
					for (var element : in) {
						com.google.gson.JsonObject row = element.getAsJsonObject();
						com.google.gson.JsonObject result = new com.google.gson.JsonObject();
						result.add("n", row.get("n"));
						String type = row.get("type").getAsString();
						java.util.List<String> ids = new java.util.ArrayList<>();
						for (var w : row.getAsJsonArray("pairs")) {
							String english = w.getAsJsonArray().get(0).getAsString(), wordType = w.getAsJsonArray().get(1).getAsString();
							for (var word : WordBank.wordsOfType(wordType)) if (word.english.equals(english) || word.english.startsWith(english + " ")) {
								ids.add(word.id);
								break;
							}
						}
						String problem = com.omnispell.spell.SpellCrafting.problem(p, PlayerStore.get(p), type, ids);
						result.addProperty("craftable", problem == null || problem.startsWith("That spell is already") ? "yes" : problem);
						com.google.gson.JsonObject reply = row.getAsJsonObject("result");
						if (reply == null || !reply.has("spell")) {
							result.addProperty("game", "no reply");
							out.add(result);
							continue;
						}
						com.omnispell.spell.Spell spell = new com.omnispell.spell.Spell();
						spell.type = type;
						spell.words.addAll(ids);
						spell.id = com.omnispell.spell.Spell.idFor(type, ids);
						spell.readGenerated(reply.getAsJsonObject("spell"));
						com.google.gson.JsonArray lines = new com.google.gson.JsonArray();
						for (String line : com.omnispell.spell.Mechanics.explain(spell)) lines.add(line);
						result.add("game", lines);
						out.add(result);
					}
					java.nio.file.Files.writeString(java.nio.file.Path.of(System.getenv("OMNISPELL_EXPLAIN_OUT")), WordBank.GSON.toJson(out));
					System.out.println("[omnispell-explain] wrote " + out.size());
				} catch (Exception e) {
					throw new RuntimeException(e);
				}
			});
		}
	}

	/** Rituals: crafted, channelled, standing, renewed and fading; a keep, a storm, a house, armor of light. Runs near {@code ritBase}. */
	private static void rituals(ClientGameTestContext context, TestServerContext server, Vec3 ritBase) {
		server.runOnServer(s -> {
			var rData = PlayerStore.get(player(s));
			if (rData.spells.stream().noneMatch(x -> "attack".equals(x.type))) { // for a run of the rituals alone
				com.omnispell.spell.Spell fire = new com.omnispell.spell.Spell();
				fire.type = "attack";
				fire.words.add("base:Fire");
				fire.id = com.omnispell.spell.Spell.idFor("attack", fire.words);
				fire.name = com.omnispell.spell.Spell.incantation(fire.words);
				com.omnispell.spell.Fallback.fill(fire);
				rData.spells.add(fire);
			}
		});
		// ---- Rituals: two to four parts as one great spell, channelled, standing, renewed, fading; buildings, storms and armor of light.
		Vec3[] ritHome = new Vec3[1];
		ItemStack[] ritKeptHand = new ItemStack[1];
		ItemStack[] ritKeptHead = new ItemStack[1];
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			p.omni$teleportTo(((ServerLevel) p.level()), ritBase.x - 260, ritBase.y, ritBase.z + 260, java.util.Set.of(), 180f, 0f, true);
		});
		context.waitTicks(20);
		String ritKeepPlan = "{\"spell\":{\"picture\":\"Walls rise around you; fire floods the ditch; cats of flame keep the gate.\",\"concept\":\"A keep, ringed by fire, guarded by fire cats.\","
				+ "\"minecraft\":{\"working\":\"keep\",\"element\":\"stone\",\"accent\":\"fire\",\"layers\":[{\"part\":2,\"kind\":\"traps\",\"effect\":\"lava_moat\",\"element\":\"fire\"},"
				+ "{\"part\":3,\"kind\":\"guardians\",\"body\":\"cat\",\"element\":\"fire\",\"count\":3}],\"minutes\":12,\"version\":10,\"rev\":\"10.0\"}}}";
		String[] ritAsked = new String[2];
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			ServerLevel rLevel = ((ServerLevel) p.level());
			BlockPos rAt = p.blockPosition();
			ritHome[0] = p.position();
			for (BlockPos pos : BlockPos.betweenClosed(rAt.offset(-20, -4, -20), rAt.offset(20, -1, 20))) rLevel.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
			for (BlockPos pos : BlockPos.betweenClosed(rAt.offset(-20, 0, -20), rAt.offset(20, 16, 20))) rLevel.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
			var rData = PlayerStore.get(p);
			rData.spellTypes.addAll(java.util.List.of("attack", "defense", "conjuration", "exploration"));
			rData.words.addAll(java.util.List.of("attribute:Wall", "base:Fire", "attribute:Cat", "base:Lightning", "base:Earth", "command:Fracture", "attribute:Bed", "base:Wood", "attribute:Wolf", "base:Light", "base:Metal", "command:Protect"));
			rData.essence = 400;
			rData.pending = null;
			ritKeptHand[0] = p.getMainHandItem().copy();
			ritKeptHead[0] = p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).copy();
			p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, ItemStack.EMPTY);
			p.getInventory().setItem(p.getInventory().selected, WandItem.create("oak", "flint"));
			p.omni$snapTo(rAt.getX() + 0.5, rAt.getY(), rAt.getZ() + 0.5, 180f, 0f);
			SpellGenerator.oracle = body -> {
				ritAsked[0] = body.get("spellType").getAsString();
				ritAsked[1] = body.has("parts") ? body.getAsJsonArray("parts").size() + "" : "0";
				return CompletableFuture.completedFuture(WordBank.GSON.fromJson(ritKeepPlan, JsonObject.class));
			};
			com.omnispell.spell.Ritual.craft(p, "conjuration", "attribute:Wall\nbase:Fire\nattribute:Cat");
		});
		server.waitFor(s -> PlayerStore.get(player(s)).pending != null, 100);
		com.omnispell.spell.Spell[] ritKeep = new com.omnispell.spell.Spell[1];
		double[] ritSpiritMax = new double[1];
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			var rData = PlayerStore.get(p);
			ritKeep[0] = rData.pending;
			com.omnispell.spell.Spell k = ritKeep[0];
			check("ritual".equals(ritAsked[0]) && "3".equals(ritAsked[1]), "a ritual goes to the Oracle as one, with its three parts in order");
			check(k.isRitual() && "conjuration".equals(k.ritualKind) && k.parts.size() == 3 && rData.essence == 400 - 65 && "keep".equals(k.ritual.working) && k.ritual.layers.size() == 2,
					"walls, then fire, then cats is crafted as a ritual of three parts for 65 essence, read as a keep (" + k.ritual.working + ", " + k.ritual.layers.size() + " layers)");
			check(k.description.startsWith("Walls rise around you") && k.description.contains("Raises a keep") && k.description.contains("ravine of lava") && k.description.contains("3 fire cats")
					&& k.description.contains("12 minutes") && !k.shown().contains("Walls rise around you") && k.shown().startsWith("Raises a keep"), "its description is the Oracle's picture, then what really happens; the book shows the second alone (" + k.description + ")");
			com.omnispell.spell.SpellCrafting.savePending(p);
			ItemStack wand = WandItem.heldWand(p);
			WandItem.setSpell(wand, 0, k);
			WandItem.select(wand, 0);
			ritSpiritMax[0] = com.omnispell.player.Mana.max(p, com.omnispell.player.ManaPool.SPIRIT);
			rData.mana[com.omnispell.player.ManaPool.SPIRIT.ordinal()] = ritSpiritMax[0];
			com.omnispell.spell.RitualCast.attireRequired = true; // off in play for now; the rule itself still holds when on
			com.omnispell.spell.Casting.cast(p, wand, 0);
			check(!com.omnispell.spell.RitualCast.channelling(p), "with attire required, a ritual will not begin without a wizard's hat, robe or boots");
			com.omnispell.spell.RitualCast.attireRequired = false;
			p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(OmniItems.WIZARD_HAT));
			ritSpiritMax[0] = com.omnispell.player.Mana.max(p, com.omnispell.player.ManaPool.SPIRIT);
			rData.mana[com.omnispell.player.ManaPool.SPIRIT.ordinal()] = ritSpiritMax[0];
			com.omnispell.spell.Casting.cast(p, wand, 0);
			check(com.omnispell.spell.RitualCast.channelling(p), "wearing the hat, the ritual begins to be channelled");
		});
		context.waitTicks(70);
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			var standing = com.omnispell.spell.RitualCast.standingOf(p);
			check(standing.size() == 1 && com.omnispell.spell.RitualCast.blocksOf(standing.get(0)) > 400, "after three seconds the first part takes hold: the keep's walls rise ("
					+ (standing.isEmpty() ? 0 : com.omnispell.spell.RitualCast.blocksOf(standing.get(0))) + " blocks)");
			double halved = com.omnispell.player.Mana.max(p, com.omnispell.player.ManaPool.SPIRIT);
			check(Math.abs(halved - ritSpiritMax[0] / 2) < 0.6, "while it stands, the Spirit reserve holds half as much (" + halved + " of " + ritSpiritMax[0] + ")");
			check(com.omnispell.spell.RitualCast.channelling(p), "and the channel goes on to the next part");
		});
		context.waitTicks(160);
		int[] ritBars = new int[1];
		BlockPos[] ritLever = new BlockPos[1];
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			ServerLevel rLevel = ((ServerLevel) p.level());
			BlockPos rAt = BlockPos.containing(ritHome[0]);
			check(!com.omnispell.spell.RitualCast.channelling(p) && com.omnispell.spell.Casting.cooldownLeft(p, ritKeep[0].id) > 20 * 60, "all three parts done, the ritual is complete and waits minutes before it can be cast again");
			int lava = 0, trapdoors = 0, walls = 0, levers = 0, bars = 0;
			for (BlockPos pos : BlockPos.betweenClosed(rAt.offset(-16, -4, -16), rAt.offset(16, 14, 16))) {
				var st = rLevel.getBlockState(pos);
				if (st.is(Blocks.LAVA)) lava++;
				if (st.is(Blocks.CRIMSON_TRAPDOOR)) trapdoors++;
				if (st.is(Blocks.STONE_BRICKS)) walls++;
				if (st.is(Blocks.NETHER_BRICK_FENCE)) bars++;
				if (st.is(Blocks.LEVER)) {
					levers++;
					ritLever[0] = pos.immutable();
				}
			}
			ritBars[0] = bars;
			check(walls > 300 && lava > 100 && trapdoors > 100, "stone walls with a ravine of lava around them, lined with trapdoors over the fire (" + walls + " wall, " + lava + " lava, " + trapdoors + " trapdoors)");
			check(levers == 2 && bars >= 9, "a nether-brick gate, the fire's own stuff, with a lever inside and out (" + levers + " levers, " + bars + " bars)");
			var st0 = com.omnispell.spell.RitualCast.standingOf(p).get(0);
			int cats = 0;
			for (var id : com.omnispell.spell.RitualCast.creaturesOf(st0)) if (rLevel.getEntity(id) instanceof net.minecraft.world.entity.animal.Ocelot) cats++;
			check(cats == 3, "and three fire cats set to guard it (" + cats + ")");
			var lever = rLevel.getBlockState(ritLever[0]);
			rLevel.setBlock(ritLever[0], lever.setValue(net.minecraft.world.level.block.LeverBlock.POWERED, true), 3);
		});
		context.waitTicks(3);
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			ServerLevel rLevel = ((ServerLevel) p.level());
			BlockPos rAt = BlockPos.containing(ritHome[0]);
			int bars = 0;
			for (BlockPos pos : BlockPos.betweenClosed(rAt.offset(-16, -4, -16), rAt.offset(16, 14, 16))) if (rLevel.getBlockState(pos).is(Blocks.NETHER_BRICK_FENCE)) bars++;
			check(bars <= ritBars[0] - 9, "throwing a lever lifts the gate (" + ritBars[0] + " bars, then " + bars + ")");
			var lever = rLevel.getBlockState(ritLever[0]);
			rLevel.setBlock(ritLever[0], lever.setValue(net.minecraft.world.level.block.LeverBlock.POWERED, false), 3);
			var st0 = com.omnispell.spell.RitualCast.standingOf(p).get(0);
			com.omnispell.spell.RitualCast.ageTo(st0, 1201);
		});
		context.waitTicks(5);
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			ServerLevel rLevel = ((ServerLevel) p.level());
			BlockPos rAt = BlockPos.containing(ritHome[0]);
			int bars = 0;
			for (BlockPos pos : BlockPos.betweenClosed(rAt.offset(-16, -4, -16), rAt.offset(16, 14, 16))) if (rLevel.getBlockState(pos).is(Blocks.NETHER_BRICK_FENCE)) bars++;
			check(bars == ritBars[0], "throwing it back lowers the gate again");
			var st0 = com.omnispell.spell.RitualCast.standingOf(p).get(0);
			check(com.omnispell.spell.RitualCast.warned(st0), "a minute before it fades, its maker is told");
			// cast again while it stands: it is renewed, not doubled
			com.omnispell.spell.Casting.putCooldown(p, ritKeep[0].id, 0);
			PlayerStore.get(p).mana[com.omnispell.player.ManaPool.SPIRIT.ordinal()] = com.omnispell.player.Mana.max(p, com.omnispell.player.ManaPool.SPIRIT);
			com.omnispell.spell.Casting.cast(p, WandItem.heldWand(p), 0);
			check(com.omnispell.spell.RitualCast.channelling(p), "casting it again while it stands begins its renewal");
		});
		context.waitTicks(65);
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			var standing = com.omnispell.spell.RitualCast.standingOf(p);
			check(standing.size() == 1 && com.omnispell.spell.RitualCast.ticksLeft(standing.get(0)) > 12 * 1200 - 200 && !com.omnispell.spell.RitualCast.warned(standing.get(0)),
					"renewed: its time begins anew, and there is still only one keep (" + standing.size() + ", " + (standing.isEmpty() ? 0 : com.omnispell.spell.RitualCast.ticksLeft(standing.get(0))) + " ticks)");
			com.omnispell.spell.RitualCast.expireAll(p);
		});
		context.waitTicks(3);
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			ServerLevel rLevel = ((ServerLevel) p.level());
			BlockPos rAt = BlockPos.containing(ritHome[0]);
			int left = 0, stone = 0;
			for (BlockPos pos : BlockPos.betweenClosed(rAt.offset(-16, -4, -16), rAt.offset(16, 14, 16))) {
				var st = rLevel.getBlockState(pos);
				if (st.is(Blocks.LAVA) || st.is(Blocks.CRIMSON_TRAPDOOR) || st.is(Blocks.STONE_BRICKS) || st.is(Blocks.NETHER_BRICK_FENCE) || st.is(Blocks.LEVER)) left++;
				if (pos.getY() < rAt.getY() && st.is(Blocks.STONE)) stone++;
			}
			check(left == 0 && stone == 33 * 33 * 4 && com.omnispell.spell.RitualCast.standingOf(p).isEmpty(), "when it fades, every block goes back as it was, the moat's stone too (" + left + " left, " + stone + " stone)");
			check(Math.abs(com.omnispell.player.Mana.max(p, com.omnispell.player.ManaPool.SPIRIT) - ritSpiritMax[0]) < 0.6, "and the Spirit reserve holds its full measure again");
			// The game's own reading, when the Oracle cannot be reached: the same order gives the same keep...
			SpellGenerator.oracle = body -> CompletableFuture.failedFuture(new IllegalStateException("offline"));
			com.omnispell.spell.Ritual.craft(p, "conjuration", "attribute:Cat\nbase:Fire\nattribute:Wall");
		});
		server.waitFor(s -> PlayerStore.get(player(s)).pending != null, 100);
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			var rData = PlayerStore.get(p);
			com.omnispell.spell.Spell backward = rData.pending;
			rData.pending = null;
			boolean armored = false, fiery = false;
			for (var l : backward.ritual.layers) {
				if ("armor".equals(l.kind)) armored = true;
				if ("infuse".equals(l.kind) && "fire".equals(l.effect)) fiery = true;
			}
			check(backward.offline && "army".equals(backward.ritual.working) && "cat".equals(backward.ritual.body) && fiery && armored,
					"turned around (cats, then fire, then walls), it is an army of armored fire cats, not a keep (" + backward.ritual.working + ")");
			com.omnispell.spell.Spell forward = com.omnispell.spell.Ritual.assemble("conjuration", java.util.List.of(part("attribute:Wall"), part("base:Fire"), part("attribute:Cat")));
			com.omnispell.spell.Ritual.readLocally(forward);
			boolean moat = false, guards = false;
			for (var l : forward.ritual.layers) {
				if ("traps".equals(l.kind) && "lava_moat".equals(l.effect)) moat = true;
				if ("guardians".equals(l.kind) && "cat".equals(l.body) && "fire".equals(l.element)) guards = true;
			}
			check("keep".equals(forward.ritual.working) && moat && guards, "and without the Oracle, walls, fire, cats is still a keep with a lava ravine and fire cats");
			// A spell from the book can be a part.
			com.omnispell.spell.Spell book = rData.spells.stream().filter(x -> !x.isRitual() && "attack".equals(x.type)).findFirst().orElse(null);
			check(book != null, "there is an attack spell in the book to use");
			com.omnispell.spell.Ritual.craft(p, "attack", "@" + book.id + "\nbase:Lightning");
		});
		server.waitFor(s -> PlayerStore.get(player(s)).pending != null, 100);
		Vec3[] ritFoeAt = new Vec3[1];
		net.minecraft.world.entity.Mob[] ritFoes = new net.minecraft.world.entity.Mob[3];
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			ServerLevel rLevel = ((ServerLevel) p.level());
			var rData = PlayerStore.get(p);
			com.omnispell.spell.Spell storm = rData.pending;
			check(storm.parts.get(0).spell != null && storm.parts.get(0).spellId != null && storm.name.startsWith(storm.parts.get(0).label),
					"a spell from the book is a part of its own, kept as it was (" + storm.name + ")");
			rData.pending = null;
			// a thunderstorm over a field with foes in it: lightning, and the land scarred
			storm.ritual.working = "thunderstorm";
			storm.ritual.layers.clear();
			Spell.Layer burn = new Spell.Layer();
			burn.part = 2;
			burn.kind = "ground";
			burn.effect = "burn";
			storm.ritual.layers.add(burn);
			com.omnispell.spell.Ritual.describe(storm);
			rData.spells.add(storm);
			ItemStack wand = WandItem.heldWand(p);
			WandItem.setSpell(wand, 1, storm);
			BlockPos rAt = BlockPos.containing(ritHome[0]);
			for (int i = 0; i < 3; i++) ritFoes[i] = stillFoe(rLevel, rAt.offset(-2 + 2 * i, 0, -14), 0, 0);
			ritFoeAt[0] = Vec3.atBottomCenterOf(rAt.offset(0, 0, -14));
			p.omni$snapTo(ritHome[0].x, ritHome[0].y, ritHome[0].z, 180f, 25f);
			p.setYRot(180f);
			p.setXRot(25f);
			rData.mana[com.omnispell.player.ManaPool.FORCE.ordinal()] = com.omnispell.player.Mana.max(p, com.omnispell.player.ManaPool.FORCE);
			rData.mana[com.omnispell.player.ManaPool.SPIRIT.ordinal()] = com.omnispell.player.Mana.max(p, com.omnispell.player.ManaPool.SPIRIT);
			com.omnispell.spell.Casting.cast(p, wand, 1);
			check(com.omnispell.spell.RitualCast.channelling(p), "the storm ritual begins");
		});
		context.waitTicks(65);
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			// broken off after the first part: the storm stays, the burning ground is lost
			p.omni$teleportTo(((ServerLevel) p.level()), ritHome[0].x + 3, ritHome[0].y, ritHome[0].z, java.util.Set.of(), 180f, 25f, true);
		});
		context.waitTicks(3);
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			check(!com.omnispell.spell.RitualCast.channelling(p) && com.omnispell.spell.RitualCast.standingOf(p).size() == 1, "moved, the ritual breaks off; the first part's storm stays");
		});
		context.waitTicks(200);
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			ServerLevel rLevel = ((ServerLevel) p.level());
			BlockPos rAt = BlockPos.containing(ritHome[0]);
			int hurtFoes = 0;
			for (var f : ritFoes) if (!f.isAlive() || f.getHealth() < f.getMaxHealth()) hurtFoes++;
			int scarred = 0;
			for (BlockPos pos : BlockPos.betweenClosed(rAt.offset(-20, -4, -20), rAt.offset(20, -1, 20))) if (!rLevel.getBlockState(pos).is(Blocks.STONE)) scarred++;
			check(hurtFoes >= 2 && scarred > 0, "its lightning finds the foes, and scars the land it strikes (" + hurtFoes + " foes hurt, " + scarred + " blocks torn up)");
			com.omnispell.spell.RitualCast.expireAll(p);
			for (var f : ritFoes) f.discard();
			for (BlockPos pos : BlockPos.betweenClosed(rAt.offset(-20, -4, -20), rAt.offset(20, -1, 20))) rLevel.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
			for (BlockPos pos : BlockPos.betweenClosed(rAt.offset(-20, 0, -20), rAt.offset(20, 16, 20))) rLevel.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
			for (var e : rLevel.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(rAt).inflate(30))) e.discard();
			// An exploration ritual: a house that stays, plain and cheap.
			SpellGenerator.oracle = body -> CompletableFuture.failedFuture(new IllegalStateException("offline"));
			com.omnispell.spell.Ritual.craft(p, "exploration", "base:Wood,attribute:Bed\nattribute:Wolf");
		});
		server.waitFor(s -> PlayerStore.get(player(s)).pending != null, 100);
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			var rData = PlayerStore.get(p);
			com.omnispell.spell.Spell home = rData.pending;
			rData.pending = null;
			check("house".equals(home.ritual.working) && home.description.contains("stays for good"), "Wood and a bed, then a wolf: an exploration ritual reads as a house that stays (" + home.ritual.working + ")");
			rData.spells.add(home);
			ItemStack wand = WandItem.heldWand(p);
			WandItem.setSpell(wand, 2, home);
			p.omni$teleportTo(((ServerLevel) p.level()), ritHome[0].x, ritHome[0].y, ritHome[0].z, java.util.Set.of(), 180f, 20f, true);
			com.omnispell.spell.Casting.putCooldown(p, home.id, 0);
			rData.mana[com.omnispell.player.ManaPool.FORCE.ordinal()] = com.omnispell.player.Mana.max(p, com.omnispell.player.ManaPool.FORCE);
			com.omnispell.spell.Casting.cast(p, wand, 2);
			check(com.omnispell.spell.RitualCast.channelling(p), "the house ritual begins");
		});
		context.waitTicks(170);
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			ServerLevel rLevel = ((ServerLevel) p.level());
			BlockPos rAt = BlockPos.containing(ritHome[0]);
			int doors = 0, beds = 0, chests = 0, tables = 0, precious = 0, wolves = 0;
			for (BlockPos pos : BlockPos.betweenClosed(rAt.offset(-20, -4, -24), rAt.offset(20, 14, 4))) {
				var st = rLevel.getBlockState(pos);
				if (st.getBlock() instanceof net.minecraft.world.level.block.DoorBlock) doors++;
				if (st.getBlock() instanceof net.minecraft.world.level.block.BedBlock) beds++;
				if (st.is(Blocks.CHEST)) chests++;
				if (st.is(Blocks.CRAFTING_TABLE)) tables++;
				if (st.is(Blocks.IRON_BLOCK) || st.is(Blocks.DIAMOND_BLOCK) || st.is(Blocks.GOLD_BLOCK)) precious++;
			}
			for (var w : rLevel.getEntitiesOfClass(net.minecraft.world.entity.animal.Wolf.class, new net.minecraft.world.phys.AABB(rAt).inflate(30))) if (w.isTame() && w.isOwnedBy(p)) wolves++;
			check(doors == 2 && beds == 2 && chests == 1 && tables == 1 && precious == 0, "a small house with a door, a bed, a chest and a crafting table, of plain stuff (doors " + doors + ", beds " + beds + ", chests " + chests + ", tables " + tables + ")");
			check(wolves == 1 && com.omnispell.spell.RitualCast.standingOf(p).isEmpty() && com.omnispell.player.Mana.max(p, com.omnispell.player.ManaPool.FORCE) > 0,
					"its wolf is a real one, tamed to you, and nothing stands to halve a reserve: what it made stays (" + wolves + " wolves)");
			for (var w : rLevel.getEntitiesOfClass(net.minecraft.world.entity.animal.Wolf.class, new net.minecraft.world.phys.AABB(rAt).inflate(30))) w.discard();
			// A defense ritual: armor of light and its boons, for as long as it lasts.
			com.omnispell.spell.Spell aegis = com.omnispell.spell.Ritual.assemble("defense", java.util.List.of(part("base:Metal", "command:Protect"), part("base:Fire")));
			com.omnispell.spell.Ritual.readLocally(aegis);
			com.omnispell.spell.Ritual.describe(aegis);
			check("aegis".equals(aegis.ritual.working) && "iron".equals(aegis.ritual.armor) && aegis.description.contains("iron armor of light"), "Metal + Protect, then Fire: armor of iron light (" + aegis.ritual.working + ", " + aegis.ritual.armor + ")");
			var rData = PlayerStore.get(p);
			rData.spells.add(aegis);
			ItemStack wand = WandItem.heldWand(p);
			WandItem.setSpell(wand, 3, aegis);
			rData.mana[com.omnispell.player.ManaPool.BARRIER.ordinal()] = com.omnispell.player.Mana.max(p, com.omnispell.player.ManaPool.BARRIER);
			com.omnispell.spell.Casting.cast(p, wand, 3);
			check(com.omnispell.spell.RitualCast.channelling(p), "the armor ritual begins");
		});
		context.waitTicks(170);
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			check(p.hasEffect(net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE) && p.hasEffect(net.minecraft.world.effect.MobEffects.DAMAGE_BOOST) && p.hasEffect(net.minecraft.world.effect.MobEffects.FIRE_RESISTANCE),
					"clad in it, you are hardened, and its fire adds strength and keeps flame off you");
			com.omnispell.spell.RitualCast.expireAll(p);
		});
		context.waitTicks(3);
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			check(!p.hasEffect(net.minecraft.world.effect.MobEffects.DAMAGE_BOOST), "and when it fades, its boons go with it");
			// A black hole: it drags foes in and tears blocks from the ground, round after round, without breaking the game.
			ServerLevel bhLevel = ((ServerLevel) p.level());
			BlockPos bhAt = BlockPos.containing(ritHome[0]);
			for (BlockPos pos : BlockPos.betweenClosed(bhAt.offset(-20, -4, -20), bhAt.offset(20, -1, 20))) bhLevel.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
			for (BlockPos pos : BlockPos.betweenClosed(bhAt.offset(-20, 0, -20), bhAt.offset(20, 16, 20))) bhLevel.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
			com.omnispell.spell.Spell hole = com.omnispell.spell.Ritual.assemble("attack", java.util.List.of(part("base:Void", "command:Attract"), part("base:Ice")));
			com.omnispell.spell.Ritual.readLocally(hole);
			com.omnispell.spell.Ritual.describe(hole);
			check("black_hole".equals(hole.ritual.working), "Void + Attract, then Ice, opens a black hole (" + hole.ritual.working + ")");
			var bhData = PlayerStore.get(p);
			bhData.spells.add(hole);
			ItemStack bhWand = WandItem.heldWand(p);
			WandItem.setSpell(bhWand, 4, hole);
			p.omni$teleportTo(bhLevel, ritHome[0].x, ritHome[0].y, ritHome[0].z, java.util.Set.of(), 180f, 25f, true);
			bhData.mana[com.omnispell.player.ManaPool.SPIRIT.ordinal()] = com.omnispell.player.Mana.max(p, com.omnispell.player.ManaPool.SPIRIT);
			com.omnispell.spell.Casting.cast(p, bhWand, 4);
			check(com.omnispell.spell.RitualCast.channelling(p), "the black hole ritual begins");
		});
		context.waitTicks(260);
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			ServerLevel bhLevel = ((ServerLevel) p.level());
			BlockPos bhAt = BlockPos.containing(ritHome[0]);
			int torn = 0;
			for (BlockPos pos : BlockPos.betweenClosed(bhAt.offset(-20, -4, -20), bhAt.offset(20, -1, 20))) if (!bhLevel.getBlockState(pos).is(Blocks.STONE)) torn++;
			check(com.omnispell.spell.RitualCast.standingOf(p).size() == 1 && torn > 0, "the black hole stands and tears blocks loose round after round, and the game goes on (" + torn + " blocks torn out)");
			com.omnispell.spell.RitualCast.expireAll(p);
			for (BlockPos pos : BlockPos.betweenClosed(bhAt.offset(-20, -4, -20), bhAt.offset(20, -1, 20))) bhLevel.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
			for (BlockPos pos : BlockPos.betweenClosed(bhAt.offset(-20, 0, -20), bhAt.offset(20, 16, 20))) bhLevel.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
			for (var e : bhLevel.getEntitiesOfClass(net.minecraft.world.entity.Entity.class, new net.minecraft.world.phys.AABB(bhAt).inflate(30), e -> !(e instanceof ServerPlayer))) e.discard();
			var rData = PlayerStore.get(p);
			rData.spells.removeIf(x -> x.isRitual());
			p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, ritKeptHead[0]);
			p.getInventory().setItem(p.getInventory().selected, ritKeptHand[0]);
			SpellGenerator.oracle = OmnispellClientTest::fakeGenerator;
			p.omni$teleportTo(((ServerLevel) p.level()), ritBase.x, ritBase.y, ritBase.z, java.util.Set.of(), 0f, 0f, true);
		});
		context.waitTicks(5);

	}

	/** Aerial Hell's element spirits burst and vanish after a blow; a boss in one of their bodies bursts and fights on. */
	private static void spiritBosses(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			ServerLevel level = ((ServerLevel) p.level());
			var spiritType = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getOptional(net.minecraft.resources.ResourceLocation.parse("aerialhell:electro_spirit"));
			if (spiritType.isEmpty()) {
				System.out.println("[omnispell-test] Aerial Hell is not loaded: spirit bosses not tried");
				return;
			}
			Vec3 at = p.position().add(0, 0, 6);
			try {
				java.lang.reflect.Method burst = Class.forName("fr.factionbedrock.aerialhell.Entity.Monster.ElementSpirit.AbstractElementSpiritEntity").getMethod("attackSuicide");
				var plain = (net.minecraft.world.entity.Mob) spiritType.get().create(level);
				plain.omni$snapTo(at.x, at.y, at.z, 0f, 0f);
				level.addFreshEntity(plain);
				burst.invoke(plain);
				check(plain.isRemoved(), "an ordinary electro spirit bursts and is gone, as Aerial Hell made it");
				net.minecraft.world.entity.Mob djinn = null;
				for (int i = 0; i < 40 && djinn == null; i++) {
					var b = com.omnispell.boss.Bosses.spawn(level, at, com.omnispell.boss.BossDef.ALL.get("stormcaller_djinn"));
					if (b != null && b.getType() == spiritType.get()) djinn = b;
					else if (b != null) b.discard();
				}
				check(djinn != null, "the Stormcaller Djinn can wear an electro spirit's body");
				burst.invoke(djinn);
				check(!djinn.isRemoved() && djinn.isAlive(), "the Djinn bursts but stays to fight on, so it can still be beaten and its victory recorded");
				djinn.discard();
			} catch (ReflectiveOperationException e) {
				throw new RuntimeException(e);
			}
		});
		context.waitTicks(5);
	}

	/** A Warden's Heart, even set in a beacon: in the air, sneaking (or holding the ward up) lets you drift down. */
	private static void wardenDrift(ClientGameTestContext context, TestServerContext server) {
		ItemStack[] kept = new ItemStack[1];
		Vec3[] ground = new Vec3[1];
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			kept[0] = p.getMainHandItem().copy();
			ground[0] = p.position();
			ItemStack beacon = WandItem.create("oak", "beacon");
			WandItem.setSockets(beacon, java.util.List.of("warden_heart"));
			p.getInventory().setItem(p.getInventory().selected, beacon);
			p.removeEffect(net.minecraft.world.effect.MobEffects.SLOW_FALLING);
			p.omni$teleportTo(((ServerLevel) p.level()), p.getX(), p.getY() + 30, p.getZ(), java.util.Set.of(), p.getYRot(), 0f, true);
		});
		context.getInput().holdKey(options -> options.keyShift);
		context.waitTicks(12);
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			check(p.hasEffect(net.minecraft.world.effect.MobEffects.SLOW_FALLING), "sneaking in mid-air with a Warden's Heart set in a beacon wand, you drift down (sneaking " + p.isShiftKeyDown() + ")");
		});
		context.getInput().releaseKey(options -> options.keyShift);
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			// harm from no one (inside a wall, a fall) with the Warden's ward up must not break the game
			p.startUsingItem(net.minecraft.world.InteractionHand.MAIN_HAND);
			boolean warding = WandItem.warding(p);
			p.invulnerableTime = 0;
			p.omni$hurtServer(((ServerLevel) p.level()), p.level().damageSources().inWall(), 1f);
			p.invulnerableTime = 0;
			p.omni$hurtServer(((ServerLevel) p.level()), p.level().damageSources().fall(), 1f);
			p.stopUsingItem();
			check(warding && p.isAlive(), "suffocating or falling with the Warden's ward up does not crash the game (it did, after a blink into a wall)");
			p.heal(20f);
			p.omni$teleportTo(((ServerLevel) p.level()), ground[0].x, ground[0].y, ground[0].z, java.util.Set.of(), p.getYRot(), 0f, true);
			p.removeEffect(net.minecraft.world.effect.MobEffects.SLOW_FALLING);
			p.fallDistance = 0;
			p.getInventory().setItem(p.getInventory().selected, kept[0]);
		});
		context.waitTicks(5);
	}

	/** A Dragon Egg wand's blink, aimed into a conjured wall from every angle, must never break the game. */
	private static void blinkIntoWall(ClientGameTestContext context, TestServerContext server) {
		Vec3[] home = new Vec3[1];
		ItemStack[] kept = new ItemStack[1];
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			p.omni$teleportTo(((ServerLevel) p.level()), p.getX() + 90, p.getY(), p.getZ() - 90, java.util.Set.of(), 180f, 0f, true);
		});
		context.waitTicks(20);
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			ServerLevel level = ((ServerLevel) p.level());
			BlockPos at = p.blockPosition();
			home[0] = p.position();
			for (BlockPos pos : BlockPos.betweenClosed(at.offset(-12, -2, -16), at.offset(12, -1, 6))) level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
			for (BlockPos pos : BlockPos.betweenClosed(at.offset(-12, 0, -16), at.offset(12, 12, 6))) level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
			kept[0] = p.getMainHandItem().copy();
			p.getInventory().setItem(p.getInventory().selected, WandItem.create("oak", "dragon_egg"));
			com.omnispell.spell.Spell wall = new com.omnispell.spell.Spell();
			wall.type = "conjuration";
			wall.words.addAll(java.util.List.of("base:Earth", "attribute:Wall"));
			wall.id = com.omnispell.spell.Spell.idFor("conjuration", wall.words);
			wall.name = "Wall Test";
			wall.tier = 3;
			com.omnispell.spell.Fallback.fill(wall);
			boolean built = com.omnispell.spell.Masonry.build(new com.omnispell.spell.Cast(p, WandItem.heldWand(p), wall), "wall");
			check(built, "a conjured wall rises in front of you");
		});
		float[][] aims = {{180f, 0f}, {180f, 40f}, {180f, -40f}, {180f, 80f}, {200f, 10f}, {160f, -60f}};
		for (float[] aim : aims) {
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				p.omni$teleportTo(((ServerLevel) p.level()), home[0].x, home[0].y, home[0].z, java.util.Set.of(), aim[0], aim[1], true);
			});
			context.waitTicks(3);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				com.omnispell.spell.DragonEgg.clear();
				PlayerStore.get(p).mana[com.omnispell.player.ManaPool.PHASE.ordinal()] = com.omnispell.player.Mana.max(p, com.omnispell.player.ManaPool.PHASE);
				boolean went = com.omnispell.spell.DragonEgg.blink(p, WandItem.heldWand(p));
				System.out.println("[omnispell-test] blink at yaw " + aim[0] + " pitch " + aim[1] + ": " + (went ? "went to " + p.position() : "stayed"));
			});
			context.waitTicks(10);
			// and again from right against the wall
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				com.omnispell.spell.DragonEgg.clear();
				PlayerStore.get(p).mana[com.omnispell.player.ManaPool.PHASE.ordinal()] = com.omnispell.player.Mana.max(p, com.omnispell.player.ManaPool.PHASE);
				com.omnispell.spell.DragonEgg.blink(p, WandItem.heldWand(p));
			});
			context.waitTicks(10);
		}
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			check(p.isAlive(), "blinking into a conjured wall from every angle leaves the game running");
			p.getInventory().setItem(p.getInventory().selected, kept[0]);
		});
		context.waitTicks(5);
	}

	/** The friends' own stronghold ritual (a deepslate keep, a concealing ward, four arcane cats), and a Dragon Egg blink into its walls. */
	static void blinkIntoKeep(ClientGameTestContext context, TestServerContext server) {
		Vec3[] home = new Vec3[1];
		ItemStack[] kept = new ItemStack[2];
		String plan = "{\"spell\": {\"rev\": \"10.0\", \"ideas\": [\"PLAIN: A fortified deepslate keep erupts from the earth, draped in an infinite cloaking veil that hides all within, watched over by four mythic cats pacing the battlements.\", \"TWIST: A towering stone keep rises around you, surrounded by endless folds of cloaking shadow that mire approaching foes, while mythic cats keep watch from the parapets.\", \"TWIST: A massive deepslate keep seals you in safety beneath an unseen cloak, shielded by the mythical hiss of a feline ward that violently repels intruders from the gate.\"], \"parts\": [{\"label\": \"Terra Transmutofortix Maxima\", \"words\": [{\"type\": \"base\", \"english\": \"Earth\"}, {\"type\": \"command\", \"english\": \"Transmute\"}, {\"type\": \"intention\", \"english\": \"Fortitude\"}, {\"type\": \"charge\", \"english\": \"Maxima (Amplify power)\"}]}, {\"label\": \"Infinitum Amplificomagni Sagum Maxima\", \"words\": [{\"type\": \"base\", \"english\": \"Infinity\"}, {\"type\": \"command\", \"english\": \"Enhance\"}, {\"type\": \"intention\", \"english\": \"Empowerment\"}, {\"type\": \"attribute\", \"english\": \"Cloak\"}, {\"type\": \"charge\", \"english\": \"Maxima (Amplify power)\"}]}, {\"label\": \"Mythicus Evocowardia Feles Maxima\", \"words\": [{\"type\": \"base\", \"english\": \"Mythic\"}, {\"type\": \"command\", \"english\": \"Summon\"}, {\"type\": \"intention\", \"english\": \"Warding\"}, {\"type\": \"attribute\", \"english\": \"Cat\"}, {\"type\": \"charge\", \"english\": \"Maxima (Amplify power)\"}]}], \"chosen\": \"plain 1\", \"effect\": \"Dark stone grinds upward with a deep rumble, muffled by a sudden stillness as ethereal paws patter along the ramparts.\", \"concept\": \"Fortified earth transmutes into a reinforced deepslate keep; an infinite cloaking weave conceals those within from enemy eyes; mythic warding magic summons four spectral cats to guard the walls.\", \"picture\": \"A fortified deepslate keep rises from the bedrock around you, its battlements immediately draped in an unseen veil of concealment. Atop the parapets, four glowing mythic cats manifest to stand vigilant guard over the stronghold.\", \"minecraft\": {\"rev\": \"10.0\", \"accent\": \"arcane\", \"layers\": [{\"kind\": \"ward\", \"part\": 2, \"effect\": \"conceal\"}, {\"body\": \"cat\", \"kind\": \"guardians\", \"part\": 3, \"count\": 4, \"element\": \"arcane\"}], \"element\": \"stone\", \"minutes\": 16, \"version\": 10, \"working\": \"keep\", \"material\": \"deepslate\"}, \"spell_name\": \"Terra Transmutofortix Maxima \\u00b7 Infinitum Amplificomagni Sagum Maxima \\u00b7 Mythicus Evocowardia Feles Maxima\", \"spell_type\": \"ritual\", \"ritual_kind\": \"conjuration\"}}";
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			p.omni$teleportTo(((ServerLevel) p.level()), p.getX() - 90, p.getY(), p.getZ() + 90, java.util.Set.of(), 180f, 0f, true);
		});
		context.waitTicks(20);
		// the blinks before may have left them high up: a hard landing breaks off a ritual, as it should
		server.waitFor(s -> player(s).onGround(), 200);
		context.waitTicks(20);
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			ServerLevel level = ((ServerLevel) p.level());
			BlockPos at = p.blockPosition();
			home[0] = p.position();
			for (BlockPos pos : BlockPos.betweenClosed(at.offset(-22, -4, -22), at.offset(22, -1, 22))) level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
			for (BlockPos pos : BlockPos.betweenClosed(at.offset(-22, 0, -22), at.offset(22, 16, 22))) level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
			var data = PlayerStore.get(p);
			data.words.addAll(java.util.List.of("base:Earth", "command:Transmute", "intention:Fortitude", "charge:Maxima (Amplify power)", "attribute:Cloak", "base:Infinity", "command:Enhance",
					"intention:Empowerment", "attribute:Cat", "base:Mythic", "command:Summon", "intention:Warding"));
			data.spellTypes.add("conjuration");
			data.essence = 400;
			data.pending = null;
			kept[0] = p.getMainHandItem().copy();
			kept[1] = p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).copy();
			ItemStack beacon = WandItem.create("oak", "beacon");
			WandItem.setSockets(beacon, java.util.List.of("dragon_egg", "warden_heart"));
			p.getInventory().setItem(p.getInventory().selected, beacon);
			SpellGenerator.oracle = body -> CompletableFuture.completedFuture(WordBank.GSON.fromJson(plan, JsonObject.class));
			com.omnispell.spell.Ritual.craft(p, "conjuration", "base:Earth,command:Transmute,intention:Fortitude,charge:Maxima (Amplify power)\nattribute:Cloak,base:Infinity,command:Enhance,intention:Empowerment,charge:Maxima (Amplify power)\nattribute:Cat,base:Mythic,command:Summon,intention:Warding,charge:Maxima (Amplify power)");
		});
		server.waitFor(s -> PlayerStore.get(player(s)).pending != null, 100);
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			var data = PlayerStore.get(p);
			com.omnispell.spell.Spell keep = data.pending;
			data.pending = null;
			check(keep != null && "keep".equals(keep.ritual.working) && "deepslate".equals(keep.ritual.material), "the friends' stronghold ritual reads as their deepslate keep (" + (keep == null ? "nothing" : keep.ritual.working) + ")");
			data.spells.add(keep);
			ItemStack wand = WandItem.heldWand(p);
			WandItem.setSpell(wand, 0, keep);
			com.omnispell.spell.Casting.putCooldown(p, keep.id, 0);
			data.mana[com.omnispell.player.ManaPool.SPIRIT.ordinal()] = com.omnispell.player.Mana.max(p, com.omnispell.player.ManaPool.SPIRIT);
			com.omnispell.spell.Casting.cast(p, wand, 0);
			check(com.omnispell.spell.RitualCast.channelling(p), "the stronghold ritual begins");
		});
		String[] rose = {""}, told = {""};
		for (int i = 0; i < 12; i++) { // what the game says along the way, so a ritual that stops says why
			context.waitTicks(20);
			String line = context.computeOnClient(c -> {
				try {
					for (var f : net.minecraft.client.gui.Gui.class.getDeclaredFields()) {
						f.setAccessible(true);
						if (!java.lang.reflect.Modifier.isStatic(f.getModifiers()) && f.getType() == net.minecraft.network.chat.Component.class && f.get(c.gui) instanceof net.minecraft.network.chat.Component t && !t.getString().isBlank()) return t.getString();
					}
				} catch (ReflectiveOperationException e) {
					return e.toString();
				}
				return "";
			});
			if (!line.equals(told[0])) System.out.println("[omnispell-test] stronghold, after " + (i + 1) + "s: " + (told[0] = line));
		}
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			var up = com.omnispell.spell.RitualCast.standingOf(p);
			rose[0] = "before the blinks: " + up.size() + " standing, " + (up.isEmpty() ? 0 : com.omnispell.spell.RitualCast.blocksOf(up.get(0))) + " blocks, still channelling " + com.omnispell.spell.RitualCast.channelling(p) + ", health " + p.getHealth() + ", moved " + p.position().distanceTo(home[0]);
			System.out.println("[omnispell-test] " + rose[0]);
		});
		context.takeScreenshot("41-keep");
		float[][] aims = {{180f, 0f}, {0f, 0f}, {90f, 0f}, {270f, 0f}, {180f, -40f}, {180f, 40f}, {225f, 0f}, {180f, -70f}};
		for (int round = 0; round < 3; round++) {
			for (float[] aim : aims) {
				server.runOnServer(s -> {
					ServerPlayer p = player(s);
					com.omnispell.spell.DragonEgg.clear();
					PlayerStore.get(p).mana[com.omnispell.player.ManaPool.PHASE.ordinal()] = com.omnispell.player.Mana.max(p, com.omnispell.player.ManaPool.PHASE);
					p.omni$teleportTo(((ServerLevel) p.level()), p.getX(), p.getY(), p.getZ(), java.util.Set.of(), aim[0], aim[1], true);
				});
				context.waitTicks(2);
				// right-click, as a player does: the wand's ward and the egg's blink both answer it
				context.getInput().pressKey(options -> options.keyUse);
				context.waitTicks(8);
				server.runOnServer(s -> System.out.println("[omnispell-test] keep blink yaw " + aim[0] + " pitch " + aim[1] + " -> " + player(s).position()));
			}
		}
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			check(p.isAlive() && com.omnispell.spell.RitualCast.standingOf(p).size() == 1, "blinking about inside and into the stronghold leaves the game running (" + rose[0] + "; after them: alive " + p.isAlive() + ", " + com.omnispell.spell.RitualCast.standingOf(p).size() + " standing)");
			com.omnispell.spell.RitualCast.expireAll(p);
			PlayerStore.get(p).spells.removeIf(x -> x.isRitual());
			p.getInventory().setItem(p.getInventory().selected, kept[0]);
			SpellGenerator.oracle = OmnispellClientTest::fakeGenerator;
			p.omni$teleportTo(((ServerLevel) p.level()), home[0].x + 90, home[0].y, home[0].z - 90, java.util.Set.of(), 0f, 0f, true);
		});
		context.waitTicks(5);
	}

	/** A spellbook's own backup: a book that loses its spells gets them back when it loads; a spell forgotten on purpose stays gone. */
	private static void bookBackup(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			var data = PlayerStore.get(p);
			for (int i = 0; i < 3; i++) { // three spells of its own, so the test does not touch the rest of the book
				com.omnispell.spell.Spell sp = new com.omnispell.spell.Spell();
				sp.type = "attack";
				sp.words.addAll(java.util.List.of("base:Fire", "command:Sever"));
				sp.id = "attack|backup-test-" + i;
				sp.name = "Backup " + i;
				com.omnispell.spell.Fallback.fill(sp);
				data.spells.add(sp);
			}
			PlayerStore.save(p);
			java.nio.file.Path file = s.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).resolve("omnispell/spellbooks/" + p.getUUID() + ".json");
			check(java.nio.file.Files.exists(file), "a spellbook's backup is kept in the world folder, apart from the player's save");
			com.omnispell.spell.SpellCrafting.forget(p, "attack|backup-test-2");
			java.util.List<com.omnispell.spell.Spell> before = new java.util.ArrayList<>(data.spells);
			// the mishap: the book comes back empty, and is saved that way
			data.spells.clear();
			PlayerStore.unload(p);
			var fresh = PlayerStore.get(p);
			boolean back = fresh.spells.stream().anyMatch(x -> "attack|backup-test-0".equals(x.id)) && fresh.spells.stream().anyMatch(x -> "attack|backup-test-1".equals(x.id));
			boolean stayedGone = fresh.spells.stream().noneMatch(x -> "attack|backup-test-2".equals(x.id));
			check(back && fresh.spells.size() >= before.size() && fresh.healed != null, "a book that lost its spells gets them all back from its backup when it loads (" + fresh.spells.size() + " of " + before.size() + ")");
			check(stayedGone, "but a spell forgotten on purpose stays forgotten");
			fresh.healed = null;
			// the book as it was before the test (earlier tests took spells out by hand, which the backup does not know)
			java.util.Set<String> was = new java.util.HashSet<>();
			for (com.omnispell.spell.Spell x : before) was.add(x.id);
			fresh.spells.removeIf(x -> !was.contains(x.id) || x.id.startsWith("attack|backup-test-"));
			com.omnispell.player.BookBackup.cleared(p); // and its backup begun afresh from it
			PlayerStore.save(p);
			PlayerStore.save(p);
			PlayerStore.syncState(p);
		});
		context.waitTicks(3);
	}

	/** Transmutations: unmade stone and lava you walk through, glass to see through, a pool from the ground, and a lake drained by ritual. */
	private static void transmutations(ClientGameTestContext context, TestServerContext server) {
		Vec3[] home = new Vec3[1];
		Vec3[] back = new Vec3[1];
		ItemStack[] kept = new ItemStack[1];
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			back[0] = p.position();
			p.omni$teleportTo(((ServerLevel) p.level()), p.getX() + 140, p.level().omni$getMinY() + 24, p.getZ() + 140, java.util.Set.of(), 180f, 18f, true); // well above the world's floor, for the pools dug below
			standOn(p);
		});
		context.waitTicks(20);
		java.util.List<BlockPos> lavaPool = new java.util.ArrayList<>();
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			ServerLevel level = ((ServerLevel) p.level());
			BlockPos at = p.blockPosition();
			home[0] = p.position();
			for (BlockPos pos : BlockPos.betweenClosed(at.offset(-30, -8, -30), at.offset(30, -1, 30))) level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
			for (BlockPos pos : BlockPos.betweenClosed(at.offset(-30, 0, -30), at.offset(30, 14, 30))) level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
			// a lava pool four blocks ahead, two deep
			for (BlockPos pos : BlockPos.betweenClosed(at.offset(-1, -2, -6), at.offset(1, -1, -4))) {
				level.setBlock(pos, Blocks.LAVA.defaultBlockState(), 2);
				lavaPool.add(pos.immutable());
			}
			kept[0] = p.getMainHandItem().copy();
			p.getInventory().setItem(p.getInventory().selected, WandItem.create("oak", "flint"));
			home[0] = Vec3.atBottomCenterOf(at);
			// straight above the pool, looking down at it, for the cast (and back on the ground in the same moment)
			p.omni$teleportTo(level, at.getX() + 0.5, at.getY() + 3, at.getZ() - 4.5, java.util.Set.of(), 180f, 90f, true);
			com.omnispell.spell.Spell unmake = transmuteSpell("unmake", "base:Lava", "command:Transform");
			boolean cast = com.omnispell.spell.ExploreEffects.cast(new com.omnispell.spell.Cast(p, WandItem.heldWand(p), unmake));
			p.omni$teleportTo(level, home[0].x, home[0].y, home[0].z, java.util.Set.of(), 180f, 0f, true);
			int ghosts = 0;
			for (BlockPos pos : lavaPool) if (level.getBlockState(pos).is(OmniItems.UNMADE_LAVA)) ghosts++;
			check(cast && ghosts == lavaPool.size(), "Lava + Transform unmakes the whole lava pool into orange glass (" + ghosts + " of " + lavaPool.size() + ")");
			check(level.getBlockState(lavaPool.get(0)).getCollisionShape(level, lavaPool.get(0)).isEmpty(), "and it can be walked straight through");
			check(com.omnispell.spell.ExploreEffects.account(unmake).contains("trickle back") && com.omnispell.spell.ExploreEffects.knows("glass_sight"), "its book text says it trickles back (" + com.omnispell.spell.ExploreEffects.account(unmake) + ")");
		});
		context.waitTicks((20 + 8 * 3) * 20 + 10);
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			ServerLevel level = ((ServerLevel) p.level());
			int lava = 0;
			for (BlockPos pos : lavaPool) if (level.getBlockState(pos).is(Blocks.LAVA)) lava++;
			check(lava == lavaPool.size(), "when it fades, the glass trickles back into lava (" + lava + " of " + lavaPool.size() + ")");
			for (BlockPos pos : lavaPool) level.setBlock(pos, Blocks.STONE.defaultBlockState(), 2);
			// glass sight: rock to glass, ores kept
			BlockPos at = BlockPos.containing(home[0]);
			level.setBlock(at.offset(2, -3, 0), Blocks.DIAMOND_ORE.defaultBlockState(), 2);
			level.setBlock(at.offset(-2, -3, 0), Blocks.CHEST.defaultBlockState(), 2);
			com.omnispell.spell.Spell sight = transmuteSpell("glass_sight", "base:Earth", "command:Transmute", "intention:Insight");
			check(com.omnispell.spell.ExploreEffects.cast(new com.omnispell.spell.Cast(p, WandItem.heldWand(p), sight)), "Earth + Transmute + Insight casts glass sight");
			check(level.getBlockState(at.offset(0, -3, 0)).is(Blocks.GLASS) && level.getBlockState(at.offset(2, -3, 0)).is(Blocks.DIAMOND_ORE) && level.getBlockState(at.offset(-2, -3, 0)).is(Blocks.CHEST),
					"the rock around you turns to glass, and the diamond ore and the chest stay as they are");
		});
		context.waitTicks((15 + 5 * 3) * 20 + 10);
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			ServerLevel level = ((ServerLevel) p.level());
			BlockPos at = BlockPos.containing(home[0]);
			int glass = 0;
			for (BlockPos pos : BlockPos.betweenClosed(at.offset(-10, -8, -10), at.offset(10, 8, 10))) if (level.getBlockState(pos).is(Blocks.GLASS)) glass++;
			check(glass == 0 && level.getBlockState(at.offset(0, -3, 0)).is(Blocks.STONE), "and then it is rock again (" + glass + " glass left)");
			level.setBlock(at.offset(-2, -3, 0), Blocks.STONE.defaultBlockState(), 2);
			// liquefy: a held-in pool where you look
			com.omnispell.spell.Spell melt = transmuteSpell("liquefy", "base:Water", "command:Liquefy");
			p.omni$teleportTo(level, home[0].x, home[0].y, home[0].z, java.util.Set.of(), 180f, 45f, true);
			check(com.omnispell.spell.ExploreEffects.cast(new com.omnispell.spell.Cast(p, WandItem.heldWand(p), melt)), "Water + Liquefy casts");
			int water = 0;
			for (BlockPos pos : BlockPos.betweenClosed(at.offset(-6, -3, -8), at.offset(6, 0, 2))) if (level.getFluidState(pos).is(net.minecraft.tags.FluidTags.WATER)) water++;
			check(water > 0, "the ground where you look becomes a pool of water (" + water + " blocks)");
		});
		context.waitTicks(40);
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			ServerLevel level = ((ServerLevel) p.level());
			BlockPos at = BlockPos.containing(home[0]);
			int wet = 0;
			for (BlockPos pos : BlockPos.betweenClosed(at.offset(-8, 0, -10), at.offset(8, 1, 4))) if (!level.getFluidState(pos).isEmpty()) wet++;
			check(wet == 0, "the pool stays held in: nothing spills over the ground around it");
			p.omni$teleportTo(level, home[0].x, home[0].y, home[0].z + 8, java.util.Set.of(), 180f, 0f, true); // out of the pool: the test player cannot swim
		});
		context.waitTicks((30 + 10 * 3) * 20 + 10);
		java.util.List<BlockPos> lake = new java.util.ArrayList<>();
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			ServerLevel level = ((ServerLevel) p.level());
			BlockPos at = BlockPos.containing(home[0]);
			int water = 0;
			for (BlockPos pos : BlockPos.betweenClosed(at.offset(-8, -4, -10), at.offset(8, 1, 4))) if (!level.getFluidState(pos).isEmpty()) water++;
			check(water == 0, "and then it is ground again");
			// a lake, drained for good by an exploration ritual
			for (BlockPos pos : BlockPos.betweenClosed(at.offset(-6, -4, -20), at.offset(6, -1, -10))) {
				level.setBlock(pos, Blocks.WATER.defaultBlockState(), 2);
				lake.add(pos.immutable());
			}
			com.omnispell.spell.Spell drain = com.omnispell.spell.Ritual.assemble("exploration", java.util.List.of(part("base:Water", "command:Transmute"), part("attribute:Wolf")));
			com.omnispell.spell.Ritual.readLocally(drain);
			check("drain".equals(drain.ritual.working), "Water + Transmute, then a wolf: an exploration ritual reads as a drain (" + drain.ritual.working + ")");
			var data = PlayerStore.get(p);
			data.spells.add(drain);
			p.getInventory().setItem(p.getInventory().selected, WandItem.create("oak", "flint"));
			WandItem.setSpell(WandItem.heldWand(p), 0, drain);
			p.omni$teleportTo(level, home[0].x, home[0].y, home[0].z, java.util.Set.of(), 180f, 8f, true);
			data.mana[com.omnispell.player.ManaPool.FORCE.ordinal()] = com.omnispell.player.Mana.max(p, com.omnispell.player.ManaPool.FORCE);
			com.omnispell.spell.Casting.cast(p, WandItem.heldWand(p), 0);
			check(com.omnispell.spell.RitualCast.channelling(p), "the drain ritual begins");
		});
		context.waitTicks(80);
		context.waitTicks(90);
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			ServerLevel level = ((ServerLevel) p.level());
			int left = 0;
			for (BlockPos pos : lake) if (!level.getFluidState(pos).isEmpty()) left++;
			check(left == 0 && com.omnispell.spell.RitualCast.standingOf(p).isEmpty(), "the lake is drained for good (" + left + " of " + lake.size() + " still wet)");
			PlayerStore.get(p).spells.removeIf(x -> x.isRitual());
			for (var w : level.getEntitiesOfClass(net.minecraft.world.entity.animal.Wolf.class, new net.minecraft.world.phys.AABB(BlockPos.containing(home[0])).inflate(40))) w.discard();
			p.getInventory().setItem(p.getInventory().selected, kept[0]);
			setDown(p, back[0]);
		});
		context.waitTicks(5);
	}

	/** The creative ledger writes down creative mode, what the creative menu hands out and operator commands; Wayfinder trails lead to a map's mark. */
	/** Writes what every armor and pickaxe in the game is worth (OMNISPELL_GEAR names the file): the numbers behind the tier list. */
	private static void gearDump(TestServerContext server) {
		server.runOnServer(s -> {
			StringBuilder out = new StringBuilder();
			for (net.minecraft.world.item.Item item : net.minecraft.core.registries.BuiltInRegistries.ITEM) {
				String id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item).toString();
				if (item instanceof net.minecraft.world.item.ArmorItem armor) {
					var m = armor.getMaterial().value();
					int total = 0;
					for (var type : net.minecraft.world.item.ArmorItem.Type.values()) if (type != net.minecraft.world.item.ArmorItem.Type.BODY) total += m.getDefense(type);
					out.append("ARMOR\t").append(id).append('\t').append(armor.getType().getName()).append('\t').append(armor.getDefense()).append('\t').append(total).append('\t')
							.append(m.toughness()).append('\t').append(m.knockbackResistance()).append('\t').append(m.enchantmentValue()).append('\t').append(new ItemStack(item).getMaxDamage()).append('\n');
				} else if (item instanceof net.minecraft.world.item.TieredItem tool) {
					var t = tool.getTier();
					out.append("TOOL\t").append(id).append('\t').append(t.getUses()).append('\t').append(t.getSpeed()).append('\t').append(t.getAttackDamageBonus()).append('\t').append(t.getEnchantmentValue()).append('\n');
				}
			}
			try {
				java.nio.file.Files.writeString(java.nio.file.Path.of(System.getenv("OMNISPELL_GEAR")), out.toString());
				System.out.println("[omnispell-gear] wrote " + out.length());
			} catch (java.io.IOException e) {
				throw new RuntimeException(e);
			}
		});
	}

	/** Word scrolls turn up in found chests, the game's own and other mods' however they are filed, and not in pots, dispensers or fishing. */
	private static void chestLoot(ClientGameTestContext context, TestServerContext server) {
		check(com.omnispell.OmniLoot.chestLoot("chests/simple_dungeon", false) && com.omnispell.OmniLoot.chestLoot("skeleton_dungeon/chests/common", false)
				&& com.omnispell.OmniLoot.chestLoot("harvest/old_manor/treasure", true) && !com.omnispell.OmniLoot.chestLoot("harvest/old_manor/treasure", false)
				&& !com.omnispell.OmniLoot.chestLoot("gameplay/fishing/treasure", false),
				"a chest is a table filed under chests/, or any table a box is filled from");
		// Really filled, 400 boxes apiece: the game's dungeon chest, and whichever other mods' chests are in this game.
		// kind: c a chest, p a pot, d a dispenser, f a fishing line
		String[][] tables = {{"minecraft:chests/simple_dungeon", "c"}, {"dungeons_arise:chests/illager_fort/illager_fort_normal", "c"}, {"structory:harvest/old_manor/treasure", "c"},
				{"structory_towers:basic/workshop_basic", "c"}, {"formationsoverworld:bamboo_hut", "c"}, {"the_bumblezone:structures/bee_dungeon", "c"}, {"friendsandfoes:barrels/citadel", "c"},
				{"villagesandpillages:village_witch/house/attic_chest", "c"}, {"aether:chests/dungeon/bronze/bronze_dungeon", "c"}, {"bosses_of_mass_destruction:chests/lich_tower", "c"},
				{"minecraft:pots/trial_chambers/corridor", "p"}, {"dungeons_arise:pots/kisegi_sanctuary/kisegi_sanctuary_pots", "p"}, {"minecraft:dispensers/trial_chambers/chamber", "d"},
				{"minecraft:gameplay/fishing/treasure", "f"}};
		java.util.Map<String, int[]> rolled = new java.util.LinkedHashMap<>();
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			ServerLevel level = (ServerLevel) p.level();
			double chance = com.omnispell.Omnispell.CONFIG.scrollChestChance;
			com.omnispell.Omnispell.CONFIG.scrollChestChance = 0.22;
			try {
				for (String[] row : tables) {
					var key = net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, net.minecraft.resources.ResourceLocation.parse(row[0]));
					var table = s.reloadableRegistries().getLootTable(key);
					if (table == net.minecraft.world.level.storage.loot.LootTable.EMPTY) continue; // that mod is not in this game
					var builder = new net.minecraft.world.level.storage.loot.LootParams.Builder(level)
							.withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN, p.position())
							.withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.THIS_ENTITY, p);
					int scrolls = 0;
					if (row[1].equals("f")) {
						builder.withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.TOOL, new ItemStack(net.minecraft.world.item.Items.FISHING_ROD));
						var params = builder.create(net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.FISHING);
						for (int i = 0; i < 400; i++) {
							for (ItemStack stack : table.getRandomItems(params)) {
								if (stack.getItem() instanceof com.omnispell.item.WordScrollItem) scrolls++;
							}
						}
					} else {
						var params = builder.create(net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.CHEST);
						BlockPos at = p.blockPosition();
						net.minecraft.world.Container box = switch (row[1]) {
							case "p" -> new net.minecraft.world.level.block.entity.DecoratedPotBlockEntity(at, Blocks.DECORATED_POT.defaultBlockState());
							case "d" -> new net.minecraft.world.level.block.entity.DispenserBlockEntity(at, Blocks.DISPENSER.defaultBlockState());
							default -> new net.minecraft.world.SimpleContainer(54);
						};
						for (int i = 0; i < 400; i++) {
							box.clearContent();
							table.fill(box, params, 1000 + i);
							for (int slot = 0; slot < box.getContainerSize(); slot++) {
								if (box.getItem(slot).getItem() instanceof com.omnispell.item.WordScrollItem) scrolls++;
							}
						}
					}
					rolled.put(row[0], new int[]{scrolls, row[1].charAt(0)});
				}
			} finally {
				com.omnispell.Omnispell.CONFIG.scrollChestChance = chance;
			}
		});
		StringBuilder seen = new StringBuilder();
		for (var e : rolled.entrySet()) {
			int n = e.getValue()[0];
			seen.append(e.getKey()).append(' ').append(n).append(", ");
			if (e.getValue()[1] == 'c') check(n >= 10 && n <= 220, "400 chests of " + e.getKey() + " hold word scrolls, at most about one in five apiece (" + n + ")");
			else check(n == 0, "no word scrolls from " + e.getKey() + ", which is no chest (" + n + ")");
		}
		check(rolled.containsKey("minecraft:chests/simple_dungeon") && rolled.containsKey("minecraft:pots/trial_chambers/corridor"), "the game's own dungeon chest and pot were rolled (" + seen + ")");
	}

	private static void ledgerAndWayfinder(ClientGameTestContext context, TestServerContext server) {
		var ledger = com.omnispell.player.CreativeLedger.entries();
		int[] start = new int[1];
		ItemStack[] before = new ItemStack[64]; // the player's things, put back once the ledger checks are done
		server.runOnServer(s -> player(s).setGameMode(net.minecraft.world.level.GameType.SURVIVAL));
		context.waitTicks(15);
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			start[0] = ledger.size();
			for (int i = 0; i < p.getInventory().getContainerSize(); i++) before[i] = p.getInventory().getItem(i).copy();
			p.getInventory().setItem(0, ItemStack.EMPTY);
			p.getInventory().setItem(1, ItemStack.EMPTY);
			p.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
		});
		context.waitTicks(15);
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			var last = ledger.get(ledger.size() - 1);
			check(ledger.size() == start[0] + 1 && last.kind.equals("creative") && last.who.equals(p.getName().getString()) && last.text.contains("switched to creative"),
					"switching to creative goes in the ledger (" + last.who + " " + last.text + ")");
		});
		// the creative menu hands out five diamonds, then the player moves them along the hotbar: five taken, not ten
		context.runOnClient(c -> c.getConnection().send(new net.minecraft.network.protocol.game.ServerboundSetCreativeModeSlotPacket(36, new ItemStack(Items.DIAMOND, 5))));
		context.waitTicks(5);
		context.runOnClient(c -> {
			c.getConnection().send(new net.minecraft.network.protocol.game.ServerboundSetCreativeModeSlotPacket(36, ItemStack.EMPTY));
			c.getConnection().send(new net.minecraft.network.protocol.game.ServerboundSetCreativeModeSlotPacket(37, new ItemStack(Items.DIAMOND, 5)));
		});
		context.waitTicks(5);
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			check(p.getInventory().getItem(1).is(Items.DIAMOND) && p.getInventory().getItem(0).isEmpty(), "the diamonds moved to the second hotbar slot");
			var taking = ledger.get(ledger.size() - 1);
			check(taking.kind.equals("items") && taking.items != null && taking.items.getOrDefault("minecraft:diamond", 0) == 5,
					"the ledger counts the five diamonds taken from the creative menu once, moving them about adds nothing (" + taking.items + ")");
			var source = p.createCommandSourceStack().withPermission(4);
			s.getCommands().performPrefixedCommand(source, "give @s minecraft:emerald 3");
			s.getCommands().performPrefixedCommand(source, "give @s minecraft:emerald 3");
			s.getCommands().performPrefixedCommand(source, "help");
			int linesBefore = ledger.size();
			s.getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(0), "give @s minecraft:diamond 64");
			check(ledger.size() == linesBefore, "a player who may not use /give leaves no line by trying");
			var cmd = ledger.get(ledger.size() - 1);
			check(cmd.kind.equals("command") && cmd.text.equals("ran /give @s minecraft:emerald 3") && cmd.times == 2,
					"an operator's /give goes in the ledger, twice in a row as one line (" + cmd.text + " x" + cmd.times + "); /help does not");
			p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
		});
		context.waitTicks(15);
		server.runOnServer(s -> {
			check(ledger.get(ledger.size() - 1).text.contains("went back to survival"), "going back to survival is written down too");
			ServerPlayer p = player(s);
			for (int i = 0; i < p.getInventory().getContainerSize(); i++) p.getInventory().setItem(i, before[i] == null ? ItemStack.EMPTY : before[i]);
		});
		int size = ledger.size();
		check(context.computeOnClient(c -> com.omnispell.client.ClientState.ledger.size() == size), "every player's book has the whole ledger");
		check(context.computeOnClient(c -> com.omnispell.client.Guide.withLedger(com.omnispell.client.Guide.sections()).keySet().iterator().next().equals(com.omnispell.client.Guide.LEDGER)),
				"the ledger is the guide's first page");
		check(context.computeOnClient(c -> String.join(" ", com.omnispell.client.Guide.ledger()).contains("5 Diamond")), "its page names what was taken (5 Diamond)");
		context.runOnClient(c -> {
			BookScreen.showGuide(com.omnispell.client.Guide.LEDGER);
			c.setScreen(BookScreen.onTab(3));
		});
		context.waitTicks(5);
		context.takeScreenshot("creative-ledger");
		context.runOnClient(c -> {
			c.setScreen(null);
			BookScreen.showGuide("Getting started");
		});
		// a stored ledger survives the world being closed: read back from the file it wrote
		server.runOnServer(s -> {
			int had = ledger.size();
			com.omnispell.player.CreativeLedger.started(s);
			check(com.omnispell.player.CreativeLedger.entries().size() == had, "the ledger reads back whole from the world's files (" + com.omnispell.player.CreativeLedger.entries().size() + " of " + had + ")");
		});

		// ---- Wayfinder
		ItemStack[] kept = new ItemStack[3];
		ItemStack[] marked = new ItemStack[1];
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			ServerLevel level = ((ServerLevel) p.level());
			kept[0] = p.getMainHandItem().copy();
			kept[1] = p.getOffhandItem().copy();
			kept[2] = p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).copy();
			var wayfinder = wayfinder(level);
			BlockPos mark = p.blockPosition().offset(300, 0, 120);
			ItemStack map = net.minecraft.world.item.MapItem.create(level, mark.getX(), mark.getZ(), (byte) 2, true, true);
			net.minecraft.world.level.saveddata.maps.MapItemSavedData.addTargetDecoration(map, mark, "+", net.minecraft.world.level.saveddata.maps.MapDecorationTypes.WOODLAND_MANSION);
			marked[0] = map;
			p.getInventory().setItem(p.getInventory().selected, map.copy());
			p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, ItemStack.EMPTY);
			p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, ItemStack.EMPTY);
			check(!com.soulbind.SoulBind.showWayfinderTrail(p), "a map alone shows no trail");
			ItemStack helmet = new ItemStack(Items.IRON_HELMET);
			helmet.enchant(wayfinder, 1);
			p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, helmet);
			check(com.soulbind.SoulBind.showWayfinderTrail(p), "with Wayfinder on the helmet, holding a marked map shows the trail (no sneaking needed)");
			p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, ItemStack.EMPTY);
			ItemStack enchantedMap = map.copy();
			enchantedMap.enchant(wayfinder, 1);
			p.getInventory().setItem(p.getInventory().selected, enchantedMap);
			check(com.soulbind.SoulBind.showWayfinderTrail(p), "a map with Wayfinder on it shows the trail by itself");
			// a Spyglass wand in hand follows a marked map on the hotbar
			int other = (p.getInventory().selected + 1) % 9;
			ItemStack was = p.getInventory().getItem(other).copy();
			p.getInventory().setItem(other, map.copy());
			p.getInventory().setItem(p.getInventory().selected, WandItem.create("oak", "flint"));
			check(!com.soulbind.SoulBind.showWayfinderTrail(p), "a plain wand does not");
			p.getInventory().setItem(p.getInventory().selected, WandItem.create("oak", "spyglass"));
			check(com.soulbind.SoulBind.showWayfinderTrail(p), "a Spyglass wand in hand follows the explorer map on the hotbar");
			p.getInventory().setItem(other, was);
			check(!com.soulbind.SoulBind.showWayfinderTrail(p), "and with no map to follow, shows nothing");
			p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, map.copy());
			p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(mark));
		});
		context.waitTicks(25);
		context.runOnClient(c -> c.options.chatVisibility().set(net.minecraft.world.entity.player.ChatVisiblity.HIDDEN));
		context.takeScreenshot("wayfinder-trail");
		context.runOnClient(c -> c.options.chatVisibility().set(net.minecraft.world.entity.player.ChatVisiblity.FULL));
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			// at the mark, a map's own Wayfinder is spent
			ItemStack enchantedMap = marked[0].copy();
			enchantedMap.enchant(wayfinder(((ServerLevel) p.level())), 1);
			p.getInventory().setItem(p.getInventory().selected, enchantedMap);
			p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, ItemStack.EMPTY);
			var deco = enchantedMap.get(net.minecraft.core.component.DataComponents.MAP_DECORATIONS).decorations().values().iterator().next();
			Vec3 back = p.position();
			p.omni$teleportTo(((ServerLevel) p.level()), deco.x(), p.getY(), deco.z(), java.util.Set.of(), p.getYRot(), p.getXRot(), true);
			com.soulbind.SoulBind.showWayfinderTrail(p);
			check(com.soulbind.SoulBind.enchantmentLevel(p.getMainHandItem(), com.soulbind.SoulBind.WAYFINDER_ID) == 0, "arriving spends the map's own Wayfinder");
			p.omni$teleportTo(((ServerLevel) p.level()), back.x, back.y, back.z, java.util.Set.of(), p.getYRot(), p.getXRot(), true);
			p.getInventory().setItem(p.getInventory().selected, kept[0]);
			p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, kept[1]);
			p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, kept[2]);
		});
		context.waitTicks(5);
	}

	private static net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment> wayfinder(ServerLevel level) {
		return level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
				.getOrThrow(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ENCHANTMENT, net.minecraft.resources.ResourceLocation.parse("soulbind:wayfinder")));
	}

	/** Every block of a kind turned for a while; hostile creatures turned to stone; a villager made an iron golem; a mantle of fire. */
	private static void changingKinds(ClientGameTestContext context, TestServerContext server) {
		Vec3[] back = new Vec3[1];
		Vec3[] home = new Vec3[1];
		ItemStack[] kept = new ItemStack[1];
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			back[0] = p.position();
			p.omni$teleportTo(((ServerLevel) p.level()), p.getX() + 140, p.level().omni$getMinY() + 24, p.getZ() - 140, java.util.Set.of(), 180f, 0f, true);
			standOn(p);
		});
		context.waitTicks(20);
		java.util.List<BlockPos> tree = new java.util.ArrayList<>();
		java.util.List<BlockPos> sand = new java.util.ArrayList<>();
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			ServerLevel level = ((ServerLevel) p.level());
			BlockPos at = p.blockPosition();
			home[0] = Vec3.atBottomCenterOf(at);
			for (BlockPos pos : BlockPos.betweenClosed(at.offset(-30, -4, -30), at.offset(30, -1, 30))) level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
			for (BlockPos pos : BlockPos.betweenClosed(at.offset(-30, 0, -30), at.offset(30, 14, 30))) level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
			// a little tree six blocks ahead: five logs and a crown of leaves
			BlockPos foot = at.offset(0, 0, -6);
			for (int y = 0; y < 5; y++) {
				level.setBlock(foot.above(y), Blocks.OAK_LOG.defaultBlockState(), 2);
				tree.add(foot.above(y).immutable());
			}
			for (BlockPos pos : BlockPos.betweenClosed(foot.offset(-1, 3, -1), foot.offset(1, 5, 1))) {
				if (!level.getBlockState(pos).isAir()) continue;
				level.setBlock(pos, Blocks.OAK_LEAVES.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true), 2);
				tree.add(pos.immutable());
			}
			kept[0] = p.getMainHandItem().copy();
			p.getInventory().setItem(p.getInventory().selected, WandItem.create("oak", "flint"));
			com.omnispell.spell.Spell stone = transmuteSpell("transmute_kind", "base:Earth", "command:Transmute");
			stone.plan.from = "trees";
			stone.plan.to = "stone";
			p.omni$teleportTo(level, home[0].x, home[0].y, home[0].z, java.util.Set.of(), 180f, 10f, true); // looking at the trunk
			check(com.omnispell.spell.ExploreEffects.cast(new com.omnispell.spell.Cast(p, WandItem.heldWand(p), stone)), "Earth + Transmute, planned trees into stone, casts");
			int turned = 0;
			for (BlockPos pos : tree) if (level.getBlockState(pos).is(Blocks.STONE)) turned++;
			check(turned == tree.size(), "the whole tree, trunk and leaves, turns to stone (" + turned + " of " + tree.size() + ")");
			check(com.omnispell.spell.Masonry.isConjured(level, tree.get(0)), "and the stone it made is marked, so mining it gives nothing");
			check(com.omnispell.spell.ExploreEffects.account(stone).contains("trees") && com.omnispell.spell.ExploreEffects.account(stone).contains("then back"), "its book text says so (" + com.omnispell.spell.ExploreEffects.account(stone) + ")");
			// sand into burning soul sand, a patch behind
			for (BlockPos pos : BlockPos.betweenClosed(at.offset(-2, -1, 5), at.offset(2, -1, 9))) {
				level.setBlock(pos, Blocks.SAND.defaultBlockState(), 2);
				sand.add(pos.immutable());
			}
			com.omnispell.spell.Spell soul = transmuteSpell("transmute_kind", "base:Fire", "command:Transmute");
			soul.plan.from = "sand";
			soul.plan.to = "soul_sand";
			p.omni$teleportTo(level, home[0].x, home[0].y, home[0].z, java.util.Set.of(), 0f, 30f, true);
			check(com.omnispell.spell.ExploreEffects.cast(new com.omnispell.spell.Cast(p, WandItem.heldWand(p), soul)), "Fire + Transmute, planned sand into soul sand, casts");
			int souls = 0, fires = 0;
			for (BlockPos pos : sand) {
				if (level.getBlockState(pos).is(Blocks.SOUL_SAND)) souls++;
				if (level.getBlockState(pos.above()).is(Blocks.SOUL_FIRE)) fires++;
			}
			check(souls == sand.size() && fires > 0, "the sand becomes soul sand, some of it burning with soul fire (" + souls + " of " + sand.size() + ", " + fires + " burning)");
			p.omni$teleportTo(level, home[0].x, home[0].y, home[0].z, java.util.Set.of(), 180f, 0f, true);
		});
		// ---- petrify: a zombie turned to stone
		net.minecraft.world.entity.monster.Zombie[] zombie = new net.minecraft.world.entity.monster.Zombie[1];
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			ServerLevel level = ((ServerLevel) p.level());
			var z = EntityType.ZOMBIE.create(level);
			z.setPos(home[0].x + 4, home[0].y, home[0].z);
			z.setPersistenceRequired();
			level.addFreshEntity(z);
			zombie[0] = z;
		});
		context.waitTicks(5);
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			ServerLevel level = ((ServerLevel) p.level());
			var z = zombie[0];
			p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, z.position());
			com.omnispell.spell.Spell petrify = transmuteSpell("petrify", "base:Earth", "command:Transmute", "intention:Warding");
			check(com.omnispell.spell.ExploreEffects.cast(new com.omnispell.spell.Cast(p, WandItem.heldWand(p), petrify)), "Earth + Transmute + Warding casts petrify");
			check(com.omnispell.spell.Transfigure.solid(z) && z.isNoAi(), "the zombie is stone: still, and solid");
			float health = z.getHealth();
			z.omni$hurtServer(level, level.damageSources().playerAttack(p), 10f);
			check(z.getHealth() == health, "striking it does nothing (" + z.getHealth() + " of " + health + ")");
			check(!z.isPickable() && !z.isPushable() && z.canBeCollidedWith(), "it can't be picked out or shoved, and it is solid to walk into");
			// stand on it
			p.omni$teleportTo(level, z.getX(), z.getBoundingBox().maxY + 0.6, z.getZ(), java.util.Set.of(), 180f, 0f, true);
			p.setDeltaMovement(Vec3.ZERO);
		});
		context.waitTicks(30);
		check(context.computeOnClient(c -> com.omnispell.spell.Transfigure.CLIENT.containsKey(zombie[0].getId())), "the player's game knows the zombie is stone");
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			check(p.getY() > zombie[0].getBoundingBox().maxY - 0.2, "the player stands on top of the stone zombie (feet at " + String.format("%.2f", p.getY()) + ", its head at " + String.format("%.2f", zombie[0].getBoundingBox().maxY) + ")");
			check(!zombie[0].isOnFire(), "and stone does not burn: the zombie stands in the noon sun unlit");
			p.omni$teleportTo(((ServerLevel) p.level()), home[0].x - 1, home[0].y, home[0].z, java.util.Set.of(), -90f, 10f, true); // facing east, at the stone zombie
		});
		context.waitTicks(10);
		context.runOnClient(c -> c.options.chatVisibility().set(net.minecraft.world.entity.player.ChatVisiblity.HIDDEN));
		context.takeScreenshot("petrified-zombie");
		context.runOnClient(c -> c.options.chatVisibility().set(net.minecraft.world.entity.player.ChatVisiblity.FULL));
		context.waitTicks(com.omnispell.spell.Transfigure.petrifySeconds(3) * 20);
		server.runOnServer(s -> {
			var z = zombie[0];
			check(!com.omnispell.spell.Transfigure.inert(z) && !z.isNoAi() && z.isPickable(), "when it ends the zombie wakes, whole");
			z.discard();
		});
		// ---- transfigure: a villager made an iron golem for a while
		net.minecraft.world.entity.npc.Villager[] villager = new net.minecraft.world.entity.npc.Villager[1];
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			ServerLevel level = ((ServerLevel) p.level());
			var v = EntityType.VILLAGER.create(level);
			v.setPos(home[0].x - 4, home[0].y, home[0].z);
			v.setCustomName(net.minecraft.network.chat.Component.literal("Bob"));
			v.setPersistenceRequired();
			level.addFreshEntity(v);
			villager[0] = v;
		});
		context.waitTicks(5);
		net.minecraft.world.entity.animal.IronGolem[] golem = new net.minecraft.world.entity.animal.IronGolem[1];
		String[] bobName = new String[1];
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			ServerLevel level = ((ServerLevel) p.level());
			var v = villager[0];
			bobName[0] = v.getCustomName() == null ? null : v.getCustomName().getString(); // a naming mod in a pack may have renamed him already
			p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, v.getEyePosition());
			com.omnispell.spell.Spell metal = transmuteSpell("transfigure", "base:Metal", "command:Transform", "intention:Fortitude");
			metal.plan.into = "iron_golem";
			check(com.omnispell.spell.ExploreEffects.cast(new com.omnispell.spell.Cast(p, WandItem.heldWand(p), metal)), "Metal + Transform + Fortitude casts transfigure");
			var golems = level.getEntitiesOfClass(net.minecraft.world.entity.animal.IronGolem.class, v.getBoundingBox().inflate(4));
			golem[0] = golems.isEmpty() ? null : golems.get(0);
			check(golem[0] != null && golem[0].isPlayerCreated() && v.isInvisible() && com.omnispell.spell.Transfigure.inert(v), "the villager becomes an iron golem on your side; the villager is kept unseen and unharmed meanwhile");
			// a hostile creature is not transfigured, only petrified
			var z = EntityType.ZOMBIE.create(level);
			z.setPos(home[0].x, home[0].y, home[0].z + 4);
			level.addFreshEntity(z);
			p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, z.getEyePosition());
			com.omnispell.spell.Spell again = transmuteSpell("transfigure", "base:Metal", "command:Transform", "intention:Fortitude");
			again.plan.into = "cow";
			check(!com.omnispell.spell.ExploreEffects.cast(new com.omnispell.spell.Cast(p, WandItem.heldWand(p), again)) && !(level.getEntitiesOfClass(net.minecraft.world.entity.animal.Cow.class, z.getBoundingBox().inflate(3)).size() > 0), "a zombie can't be made into a cow");
			z.discard();
			if (golem[0] != null) golem[0].kill(); // the stand-in falls
			check(level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, v.getBoundingBox().inflate(6)).isEmpty(), "and leaves no iron behind: what a spell makes is not real");
		});
		context.waitTicks(5);
		server.runOnServer(s -> {
			var v = villager[0];
			check(v.isAlive() && !v.isInvisible() && !com.omnispell.spell.Transfigure.inert(v) && java.util.Objects.equals(bobName[0], v.getCustomName() == null ? null : v.getCustomName().getString()),
					"when the golem falls, Bob the villager is back as he was, unharmed (villager alive " + v.isAlive() + " invisible " + v.isInvisible()
							+ " inert " + com.omnispell.spell.Transfigure.inert(v) + " name " + v.getCustomName() + "; golem " + (golem[0] == null ? "none" : "alive " + golem[0].isAlive()
							+ " removed " + golem[0].getRemovalReason() + " health " + golem[0].getHealth()) + ")");
			v.discard();
		});
		// ---- the mantle: fire armor, only where the plan asks for it
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			ServerLevel level = ((ServerLevel) p.level());
			com.omnispell.spell.Spell fire = new com.omnispell.spell.Spell();
			fire.id = "defense|test-mantle";
			fire.type = "defense";
			fire.tier = 3;
			fire.code.type = "shield";
			fire.code.element = "fire";
			fire.words.addAll(java.util.List.of("base:Fire", "command:Envelop", "intention:Fortitude"));
			check(!"mantle".equals(com.omnispell.spell.Defenses.form(fire)), "with no plan for it, Fire + Envelop + Fortitude is not a mantle (" + com.omnispell.spell.Defenses.form(fire) + ")");
			fire.plan = new com.omnispell.spell.Spell.Plan();
			fire.plan.version = 9;
			fire.plan.form = "mantle";
			check("mantle".equals(com.omnispell.spell.Defenses.form(fire)) && com.omnispell.spell.Defenses.describe(fire).contains("nether brick"), "planned, it is a mantle of nether brick (" + com.omnispell.spell.Defenses.describe(fire) + ")");
			PlayerStore.get(p).mana[com.omnispell.player.ManaPool.BARRIER.ordinal()] = 100;
			check(com.omnispell.spell.Defenses.cast(new com.omnispell.spell.Cast(p, WandItem.heldWand(p), fire), 3) && com.omnispell.spell.Mantles.wearing(p), "the mantle closes over the player");
		});
		context.waitTicks(25);
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			ServerLevel level = ((ServerLevel) p.level());
			check(p.hasEffect(MobEffects.FIRE_RESISTANCE) && p.hasEffect(MobEffects.DAMAGE_RESISTANCE), "it keeps fire off and hardens its wearer");
			var z = EntityType.ZOMBIE.create(level);
			z.setPos(home[0].x + 1.5, home[0].y, home[0].z);
			z.setNoAi(true);
			level.addFreshEntity(z);
			p.setHealth(p.getMaxHealth());
			p.omni$hurtServer(level, level.damageSources().mobAttack(z), 2f);
			check(z.isOnFire(), "the zombie that strikes the player catches fire");
			z.discard();
		});
		check(context.computeOnClient(c -> {
			var w = com.omnispell.client.RitualArmorLayer.WORN.get(c.player.getId());
			return w != null && w.look().equals("mantle:nether_brick");
		}), "the player's game draws the nether brick mantle");
		context.runOnClient(c -> c.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT));
		context.waitTicks(10);
		context.takeScreenshot("mantle-of-fire");
		context.runOnClient(c -> c.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
		// the trees and sand come back
		context.waitTicks(com.omnispell.spell.Transmutation.kindSeconds(3) * 20 - com.omnispell.spell.Transfigure.petrifySeconds(3) * 20 - 40);
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			ServerLevel level = ((ServerLevel) p.level());
			int logs = 0, leaves = 0, sands = 0, fires = 0;
			for (BlockPos pos : tree) {
				if (level.getBlockState(pos).is(Blocks.OAK_LOG)) logs++;
				if (level.getBlockState(pos).is(Blocks.OAK_LEAVES)) leaves++;
			}
			for (BlockPos pos : sand) {
				if (level.getBlockState(pos).is(Blocks.SAND)) sands++;
				if (level.getBlockState(pos.above()).is(Blocks.SOUL_FIRE)) fires++;
			}
			check(logs + leaves == tree.size() && sands == sand.size() && fires == 0 && !com.omnispell.spell.Masonry.isConjured(level, tree.get(0)),
					"when it fades the tree is wood and leaves again and the sand is sand, the fire gone (" + (logs + leaves) + " of " + tree.size() + ", " + sands + " of " + sand.size() + ")");
			// a crash while it stands: the next start puts it back
			BlockPos stump = BlockPos.containing(home[0]).offset(3, 0, -6);
			for (int y = 0; y < 3; y++) level.setBlock(stump.above(y), Blocks.BIRCH_LOG.defaultBlockState(), 2);
			com.omnispell.spell.Spell stone = transmuteSpell("transmute_kind", "base:Earth", "command:Transmute");
			stone.plan.from = "logs";
			stone.plan.to = "obsidian";
			p.omni$teleportTo(level, home[0].x, home[0].y, home[0].z, java.util.Set.of(), 0f, 0f, true);
			p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(stump.above()));
			check(com.omnispell.spell.ExploreEffects.cast(new com.omnispell.spell.Cast(p, WandItem.heldWand(p), stone)) && level.getBlockState(stump).is(Blocks.OBSIDIAN) && com.omnispell.spell.Leftovers.held() >= 3,
					"logs turned to obsidian are written down while they last (" + com.omnispell.spell.Leftovers.held() + " held)");
			com.omnispell.spell.Leftovers.crashForTest(s);
			int birch = 0;
			for (int y = 0; y < 3; y++) if (level.getBlockState(stump.above(y)).is(Blocks.BIRCH_LOG)) birch++;
			check(birch == 3, "if the game crashes, the next start turns them back into logs (" + birch + " of 3)");
			for (int y = 0; y < 3; y++) level.setBlock(stump.above(y), Blocks.AIR.defaultBlockState(), 2);
			p.getInventory().setItem(p.getInventory().selected, kept[0]);
			setDown(p, back[0]);
		});
		context.waitTicks(5);
	}

	/** Conjured creatures wear a coat of their element; the eagle has its own body; conjures never shove a player. */
	private static void conjureLooks(ClientGameTestContext context, TestServerContext server) {
		Vec3[] back = new Vec3[1];
		Vec3[] home = new Vec3[1];
		java.util.List<net.minecraft.world.entity.Mob> made = new java.util.ArrayList<>();
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			back[0] = p.position();
			p.omni$teleportTo(((ServerLevel) p.level()), p.getX() - 140, p.level().omni$getMinY() + 24, p.getZ() + 140, java.util.Set.of(), 180f, 15f, true);
			standOn(p);
		});
		context.waitTicks(20);
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			ServerLevel level = ((ServerLevel) p.level());
			BlockPos at = p.blockPosition();
			home[0] = Vec3.atBottomCenterOf(at);
			for (BlockPos pos : BlockPos.betweenClosed(at.offset(-16, -3, -16), at.offset(16, -1, 16))) level.setBlockAndUpdate(pos, Blocks.GRASS_BLOCK.defaultBlockState());
			for (BlockPos pos : BlockPos.betweenClosed(at.offset(-16, 0, -16), at.offset(16, 10, 16))) level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
			String[][] kinds = {{"fire", "base:Fire", "fox", "-2.5"}, {"water", "base:Water", "wolf", "0"}, {"nature", "base:Nature", "fox", "2.5"}, {"storm", "base:Lightning", "eagle", "-1"}, {"ice", "base:Ice", "eagle", "1.5"}};
			for (String[] k : kinds) {
				com.omnispell.spell.Spell look = new com.omnispell.spell.Spell();
				look.type = "conjuration";
				look.tier = 3;
				look.code.element = k[0];
				look.words.addAll(java.util.List.of(k[1], "command:Summon", "attribute:" + (k[2].equals("eagle") ? "Eagle" : k[2].equals("fox") ? "Fox" : "Wolf")));
				look.id = com.omnispell.spell.Spell.idFor("conjuration", look.words);
				Vec3 spot = home[0].add(Double.parseDouble(k[3]) * (k[2].equals("eagle") ? 2.5 : 1), k[2].equals("eagle") ? 2.0 : 0, k[2].equals("eagle") ? -9 : -4.5);
				var mob = com.omnispell.spell.Conjuring.ritualCreature(p, look, k[2], k[0] + " " + k[2], spot, 1200, spot, 0.5, 1.0, 1.0, false);
				check(mob != null, "a " + k[0] + " " + k[2] + " is conjured");
				made.add(mob);
			}
			check(made.get(3) instanceof com.omnispell.spell.ConjuredEagle && made.get(4) instanceof com.omnispell.spell.ConjuredEagle, "an eagle is an eagle now, not a parrot");
		});
		context.waitTicks(40);
		check(context.computeOnClient(c -> made.stream().allMatch(m -> com.omnispell.spell.Conjuring.CLIENT_CONJURED.contains(m.getId()))), "the player's game knows every one of them is conjured");
		context.runOnClient(c -> c.options.chatVisibility().set(net.minecraft.world.entity.player.ChatVisiblity.HIDDEN));
		context.waitTicks(2);
		context.takeScreenshot("conjured-elementals");
		context.runOnClient(c -> c.options.chatVisibility().set(net.minecraft.world.entity.player.ChatVisiblity.FULL));
		// a conjured wolf standing right where the player stands: it does not shove them aside
		net.minecraft.world.entity.Mob[] crowd = new net.minecraft.world.entity.Mob[1];
		Vec3[] stood = new Vec3[1];
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			for (var m : made) m.discard();
			com.omnispell.spell.Spell look = new com.omnispell.spell.Spell();
			look.type = "conjuration";
			look.tier = 3;
			look.code.element = "stone";
			look.words.addAll(java.util.List.of("base:Earth", "command:Summon", "attribute:Bear"));
			look.id = com.omnispell.spell.Spell.idFor("conjuration", look.words);
			p.omni$teleportTo(((ServerLevel) p.level()), home[0].x, home[0].y, home[0].z, java.util.Set.of(), 0f, 60f, true);
			crowd[0] = com.omnispell.spell.Conjuring.ritualCreature(p, look, "bear", "stone bear", home[0].add(0.2, 0, 0.1), 1200, home[0], 0.3, 1.0, 1.0, false);
			stood[0] = p.position();
		});
		context.waitTicks(60);
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			double moved = Math.sqrt(Math.pow(p.getX() - stood[0].x, 2) + Math.pow(p.getZ() - stood[0].z, 2));
			check(moved < 0.1, "a conjured bear right on top of the player does not shove them (moved " + String.format("%.3f", moved) + " blocks)");
			crowd[0].discard();
			setDown(p, back[0]);
		});
		context.waitTicks(5);
	}

	/** A floor under the player at once, where a test has sent them up into the air, so they do not fall while it waits. */
	/** A flat stone floor with open air above, so a check does not depend on where the world happens to put a hill. */
	private static void flatGround(ServerLevel level, BlockPos from, BlockPos to, int floorY) {
		for (BlockPos b : BlockPos.betweenClosed(Math.min(from.getX(), to.getX()), floorY, Math.min(from.getZ(), to.getZ()), Math.max(from.getX(), to.getX()), floorY + 6, Math.max(from.getZ(), to.getZ()))) {
			level.setBlock(b, b.getY() == floorY ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
		}
	}

	private static void standOn(ServerPlayer p) {
		BlockPos feet = p.blockPosition();
		for (BlockPos pos : BlockPos.betweenClosed(feet.offset(-2, -1, -2), feet.offset(2, -1, 2))) p.level().setBlock(pos, Blocks.STONE.defaultBlockState(), 2);
		p.setDeltaMovement(Vec3.ZERO);
		p.resetFallDistance();
		p.setHealth(p.getMaxHealth());
	}

	/** Puts the player back where a test found them, on a fresh patch of floor with clear air above (they may have been falling, or in a pool, when it began). */
	private static void setDown(ServerPlayer p, Vec3 at) {
		ServerLevel level = ((ServerLevel) p.level());
		BlockPos feet = BlockPos.containing(at.x, Math.max(level.omni$getMinY() + 2, Math.floor(at.y)), at.z);
		for (BlockPos pos : BlockPos.betweenClosed(feet.offset(-2, -1, -2), feet.offset(2, -1, 2))) level.setBlock(pos, Blocks.STONE.defaultBlockState(), 3);
		for (BlockPos pos : BlockPos.betweenClosed(feet.offset(-2, 0, -2), feet.offset(2, 2, 2))) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
		p.omni$teleportTo(level, feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5, java.util.Set.of(), 0f, 0f, true);
		p.setDeltaMovement(Vec3.ZERO);
		p.resetFallDistance();
	}

	private static com.omnispell.spell.Spell transmuteSpell(String effect, String... words) {
		com.omnispell.spell.Spell sp = new com.omnispell.spell.Spell();
		sp.type = "exploration";
		sp.words.addAll(java.util.List.of(words));
		sp.id = com.omnispell.spell.Spell.idFor("exploration", sp.words);
		sp.name = "Transmute Test";
		sp.tier = 3;
		sp.toggle = effect;
		sp.element = words[0].equals("base:Fire") || words[0].equals("base:Lava") ? "fire" : words[0].equals("base:Water") ? "water" : "stone";
		sp.plan = new com.omnispell.spell.Spell.Plan();
		sp.plan.version = 9;
		sp.plan.form = effect;
		return sp;
	}

	/** A ritual keep needs room (not someone's house), stands on the real ground under its walls, and the book's long lists scroll. */
	private static void roomAndGround(ClientGameTestContext context, TestServerContext server) {
		Vec3[] back = new Vec3[1];
		Vec3[] home = new Vec3[1];
		ItemStack[] kept = new ItemStack[1];
		com.omnispell.spell.Spell[] keep = new com.omnispell.spell.Spell[1];
		double[] spirit = new double[1];
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			back[0] = p.position();
			p.omni$teleportTo(((ServerLevel) p.level()), p.getX() - 140, p.level().omni$getMinY() + 24, p.getZ() - 140, java.util.Set.of(), 180f, 0f, true);
			standOn(p);
		});
		context.waitTicks(20);
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			ServerLevel level = ((ServerLevel) p.level());
			BlockPos at = p.blockPosition();
			home[0] = Vec3.atBottomCenterOf(at);
			for (BlockPos pos : BlockPos.betweenClosed(at.offset(-20, -6, -20), at.offset(20, -1, 20))) level.setBlock(pos, Blocks.STONE.defaultBlockState(), 2);
			for (BlockPos pos : BlockPos.betweenClosed(at.offset(-20, 0, -20), at.offset(20, 24, 20))) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
			// a wooden hall where the keep would rise
			for (BlockPos pos : BlockPos.betweenClosed(at.offset(-11, 0, -11), at.offset(11, 6, 11))) {
				boolean shell = Math.abs(pos.getX() - at.getX()) >= 8 || Math.abs(pos.getZ() - at.getZ()) >= 8;
				if (shell) level.setBlock(pos, Blocks.OAK_PLANKS.defaultBlockState(), 2);
			}
			kept[0] = p.getMainHandItem().copy();
			p.getInventory().setItem(p.getInventory().selected, WandItem.create("oak", "flint"));
			keep[0] = com.omnispell.spell.Ritual.assemble("conjuration", java.util.List.of(part("attribute:Wall"), part("base:Fire")));
			com.omnispell.spell.Ritual.readLocally(keep[0]);
			com.omnispell.spell.Ritual.describe(keep[0]);
			var data = PlayerStore.get(p);
			data.spells.add(keep[0]);
			WandItem.setSpell(WandItem.heldWand(p), 0, keep[0]);
			spirit[0] = com.omnispell.player.Mana.max(p, com.omnispell.player.ManaPool.SPIRIT);
			data.mana[com.omnispell.player.ManaPool.SPIRIT.ordinal()] = spirit[0];
			com.omnispell.spell.Casting.cast(p, WandItem.heldWand(p), 0);
			check(com.omnispell.spell.RitualCast.channelling(p), "a keep ritual begins inside a wooden hall");
		});
		context.waitTicks(75);
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			ServerLevel level = ((ServerLevel) p.level());
			BlockPos at = BlockPos.containing(home[0]);
			int bricks = 0, planks = 0;
			for (BlockPos pos : BlockPos.betweenClosed(at.offset(-13, 0, -13), at.offset(13, 10, 13))) {
				if (!level.getBlockState(pos).isAir() && !level.getBlockState(pos).is(Blocks.OAK_PLANKS)) bricks++;
				if (level.getBlockState(pos).is(Blocks.OAK_PLANKS)) planks++;
			}
			double spiritNow = PlayerStore.get(p).mana[com.omnispell.player.ManaPool.SPIRIT.ordinal()];
			check(!com.omnispell.spell.RitualCast.channelling(p) && com.omnispell.spell.RitualCast.standingOf(p).isEmpty() && bricks == 0 && planks > 1000,
					"where someone's building already stands, the keep will not rise through it: the ritual breaks off and the hall is untouched (" + bricks + " bricks)");
			check(spiritNow >= spirit[0] - 0.5, "and the mana it took is given back (" + spiritNow + " of " + spirit[0] + ")");
			for (BlockPos pos : BlockPos.betweenClosed(at.offset(-11, 0, -11), at.offset(11, 6, 11))) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
			// up on a platform, well off the ground: the keep still stands on the ground
			for (BlockPos pos : BlockPos.betweenClosed(at.offset(-1, 9, -1), at.offset(1, 9, 1))) level.setBlock(pos, Blocks.GLASS.defaultBlockState(), 2);
			p.omni$teleportTo(level, home[0].x, home[0].y + 10, home[0].z, java.util.Set.of(), 180f, 0f, true);
			com.omnispell.spell.Casting.putCooldown(p, keep[0].id, 0);
			PlayerStore.get(p).mana[com.omnispell.player.ManaPool.SPIRIT.ordinal()] = com.omnispell.player.Mana.max(p, com.omnispell.player.ManaPool.SPIRIT);
			com.omnispell.spell.Casting.cast(p, WandItem.heldWand(p), 0);
			check(com.omnispell.spell.RitualCast.channelling(p), "the keep ritual begins again, from a platform ten blocks up (cooldown " + com.omnispell.spell.Casting.cooldownLeft(p, keep[0].id)
					+ ", spirit " + PlayerStore.get(p).mana[com.omnispell.player.ManaPool.SPIRIT.ordinal()] + "/" + com.omnispell.player.Mana.max(p, com.omnispell.player.ManaPool.SPIRIT)
					+ ", wand " + WandItem.heldWand(p) + " slot0 " + (WandItem.spell(WandItem.heldWand(p), 0) == null ? "empty" : WandItem.spell(WandItem.heldWand(p), 0).name)
					+ ", standing " + com.omnispell.spell.RitualCast.standingOf(p).size() + ", using " + p.isUsingItem() + ")");
		});
		context.waitTicks(110);
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			ServerLevel level = ((ServerLevel) p.level());
			BlockPos at = BlockPos.containing(home[0]);
			int low = 0, high = 0;
			java.util.function.Predicate<BlockPos> built = pos -> !level.getBlockState(pos).isAir() && !level.getBlockState(pos).is(Blocks.STONE) && !level.getBlockState(pos).is(Blocks.GLASS);
			for (BlockPos pos : BlockPos.betweenClosed(at.offset(-10, 0, -10), at.offset(10, 2, 10))) if (built.test(pos)) low++;
			for (BlockPos pos : BlockPos.betweenClosed(at.offset(-10, 9, -10), at.offset(10, 16, 10))) if (built.test(pos)) high++;
			check(low > 150 && high < low, "the keep stands on the ground under its walls, not up at the platform (" + low + " bricks low, " + high + " high)");
			com.omnispell.spell.RitualCast.expireAll(p);
			PlayerStore.get(p).spells.removeIf(x -> x.isRitual());
			p.getInventory().setItem(p.getInventory().selected, kept[0]);
		});
		context.waitTicks(5);
		// the guide's and the lore's lists of sections are longer than the page: they scroll within it
		context.runOnClient(c -> c.setScreen(BookScreen.onTab(4)));
		context.waitTicks(5);
		context.takeScreenshot("book-lore-sections");
		context.runOnClient(c -> c.setScreen(BookScreen.onTab(3)));
		context.waitTicks(5);
		context.takeScreenshot("book-guide-sections");
		context.runOnClient(c -> c.setScreen(null));
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			setDown(p, back[0]);
		});
		context.waitTicks(5);
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		if (System.getenv("OMNISPELL_WORLDGEN") != null) return; // the worldgen test runs alone
		if (System.getenv("OMNISPELL_EXPLAIN") != null) {
			explainOracle(context); // only: work Oracle replies through the game's rules and write what each really does
			return;
		}
		var realGenerator = SpellGenerator.transport;
		var realOracle = SpellGenerator.oracle;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			SERVER = server;
			server.runCommand("time set noon");
			server.runCommand("gamerule doMobSpawning false");
			context.waitTicks(40);

			if (System.getenv("OMNISPELL_GEAR") != null) { // only: write the gear numbers
				gearDump(server);
				return;
			}
			if (System.getenv("OMNISPELL_LOOT") != null) { // the chests alone
				server.runCommand("gamemode survival @a");
				context.waitTicks(10);
				chestLoot(context, server);
				return;
			}
			if (System.getenv("OMNISPELL_KEEP") != null) { // the stronghold and the blinks into it alone
				server.runCommand("gamemode survival @a");
				context.waitTicks(40);
				double high = Double.parseDouble(System.getenv("OMNISPELL_KEEP")); // how far up the check before it left the player
				if (high > 0) server.runOnServer(s -> player(s).omni$teleportTo(((ServerLevel) player(s).level()), player(s).getX(), player(s).getY() + high, player(s).getZ(), java.util.Set.of(), 180f, 0f, true));
				blinkIntoKeep(context, server);
				return;
			}
			if (System.getenv("OMNISPELL_LOOKS") != null) { // the newest spells' looks alone
				server.runCommand("gamemode survival @a");
				context.waitTicks(10);
				ledgerAndWayfinder(context, server);
				conjureLooks(context, server);
				changingKinds(context, server);
				return;
			}
			if (System.getenv("OMNISPELL_RITUALS") != null) { // the rituals alone, for working on them
				server.runCommand("gamemode survival @a");
				context.waitTicks(10);
				Vec3[] alone = new Vec3[1];
				server.runOnServer(s -> alone[0] = player(s).position());
				conjureLooks(context, server);
				changingKinds(context, server);
				roomAndGround(context, server);
				transmutations(context, server);
				bookBackup(context, server);
				blinkIntoKeep(context, server);
				blinkIntoWall(context, server);
				wardenDrift(context, server);
				spiritBosses(context, server);
				rituals(context, server, alone[0]);
				return;
			}

			// ---- boss parade: spawn every boss, let it fight for a while, photograph it
			if (System.getenv("OMNISPELL_BOSSES") != null) {
				server.runCommand("effect give @a minecraft:resistance infinite 4 true");
				server.runCommand("effect give @a minecraft:regeneration infinite 4 true");
				server.runCommand("effect give @a minecraft:fire_resistance infinite 0 true");
				BlockPos[] home = new BlockPos[1];
				server.runOnServer(s -> home[0] = player(s).blockPosition());
				int n = 0;
				for (com.omnispell.boss.BossDef def : com.omnispell.boss.BossDef.ALL.values()) {
					net.minecraft.world.entity.Mob[] boss = new net.minecraft.world.entity.Mob[1];
					server.runOnServer(s -> {
						ServerPlayer p = player(s);
						ServerLevel level = ((ServerLevel) p.level());
						p.omni$teleportTo(level, home[0].getX() + 0.5, home[0].getY(), home[0].getZ() + 0.5, java.util.Set.of(), 0f, -5f, true);
						boss[0] = com.omnispell.boss.Bosses.spawn(level, Vec3.atBottomCenterOf(home[0].offset(0, 0, 9)), def);
						check(boss[0] != null, def.name + " spawned");
						String body = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(boss[0].getType()).toString();
						System.out.println("[omnispell-test] BOSS " + def.name + " wears " + body + ", health " + boss[0].getMaxHealth() + ", hostile=" + (boss[0] instanceof net.minecraft.world.entity.monster.Enemy));
					});
					context.waitTicks(40);
					context.takeScreenshot("boss-" + String.format("%02d", n++) + "-" + def.id);
					context.waitTicks(Math.max(200, def.abilities.size() * 140)); // long enough for each attack to be used once
					server.runOnServer(s -> {
						ServerPlayer p = player(s);
						check(p.isAlive(), "player survived " + def.name + " with test protection");
						if (boss[0].isAlive()) boss[0].omni$hurtServer(((ServerLevel) p.level()), p.level().damageSources().playerAttack(p), 100000f);
						for (net.minecraft.world.entity.Entity e : ((ServerLevel) p.level()).getAllEntities()) {
							if (e != p && !(e instanceof net.minecraft.world.entity.item.ItemEntity) && e.distanceToSqr(p) < 60 * 60 && e instanceof net.minecraft.world.entity.LivingEntity) e.discard();
						}
					});
					context.waitTicks(10);
				}
				return;
			}

			// ---- structure building mode: build, save, screenshot, stop
			if (System.getenv("OMNISPELL_BUILD_STRUCTURES") != null) {
				server.runOnServer(s -> StructureBuilder.buildAll(((ServerLevel) player(s).level()), player(s).blockPosition()));
				context.waitTicks(20);
				server.runOnServer(s -> {
					ServerPlayer p = player(s);
					BlockPos at = p.blockPosition();
					p.omni$teleportTo(((ServerLevel) p.level()), at.getX() + 14.5, at.getY() + 3, at.getZ() - 1.5, java.util.Set.of(), 0f, 10f, true);
				});
				server.runCommand("gamemode spectator @a");
				context.waitTicks(30);
				context.takeScreenshot("structure-shrine");
				server.runOnServer(s -> {
					ServerPlayer p = player(s);
					p.omni$teleportTo(((ServerLevel) p.level()), p.getX() + 78, p.getY() + 14, p.getZ() - 24, java.util.Set.of(), 0f, 25f, true);
				});
				context.waitTicks(40);
				context.takeScreenshot("structure-lairs");
				server.runOnServer(s -> {
					ServerPlayer p = player(s);
					p.omni$teleportTo(((ServerLevel) p.level()), p.getX() - 60.5 + 6, p.getY() - 14, p.getZ() + 24 + 5, java.util.Set.of(), 0f, 5f, true);
				});
				context.waitTicks(40);
				context.takeScreenshot("structure-lair-door");
				return;
			}

			// ---- optional: one real request to the Omnispell generator (set OMNISPELL_LIVE=1).
			// "Fire" alone is a spell the website already remembers, so no AI is used.
			if (System.getenv("OMNISPELL_LIVE") != null) {
				server.runCommand("execute as @a run omnispell word Fire");
				server.runCommand("execute as @a run omnispell craft attack base:Fire");
				server.waitFor(s -> PlayerStore.get(player(s)).pending != null, 1200);
				server.runOnServer(s -> {
					Spell live = PlayerStore.get(player(s)).pending;
					System.out.println("[omnispell-test] live spell: tier " + live.tier + " | " + live.description + " | " + live.effect + " | " + live.code.type + " " + live.code.primaryValue + " " + live.code.element + " " + live.code.modifiers);
					check(!live.offline, "the real generator answered the mod");
					check(live.description.length() > 10 && live.code.primaryValue > 0, "the real reply was understood");
				});
				// A formula given in OMNISPELL_LIVE_NEW ("type word,word,...") is crafted for real: this one may use the AI.
				String fresh = System.getenv("OMNISPELL_LIVE_NEW");
				if (fresh != null && !fresh.isBlank()) {
					server.runOnServer(s -> PlayerStore.get(player(s)).pending = null);
					server.runCommand("execute as @a run omnispell words all");
					server.runCommand("execute as @a run omnispell types");
					server.runCommand("execute as @a run omnispell wand oak nether_star");
					context.waitTicks(5);
					server.runCommand("execute as @a run omnispell craft " + fresh);
					server.waitFor(s -> PlayerStore.get(player(s)).pending != null, 1800);
					server.runOnServer(s -> {
						Spell made = PlayerStore.get(player(s)).pending;
						System.out.println("[omnispell-test] NEW SPELL " + made.name + " | tier " + made.tier + " | " + made.school + " | dark=" + made.dark + " | offline=" + made.offline);
						System.out.println("[omnispell-test] NEW SPELL description: " + made.description);
						System.out.println("[omnispell-test] NEW SPELL effect: " + made.effect);
						System.out.println("[omnispell-test] NEW SPELL code: " + made.code.type + " " + made.code.primaryValue + " dur " + made.code.duration + " " + made.code.element + " status " + made.code.status + " " + made.code.modifiers);
						System.out.println("[omnispell-test] NEW SPELL visual: " + WordBank.GSON.toJson(made.visual));
						check(!made.offline, "a new spell was generated by the real generator");
					});
					throw new AssertionError("STOP-AFTER-LIVE"); // nothing else needs to run for this check
				}
				server.runCommand("execute as @a run omnispell essence 40");
				server.runOnServer(s -> {
					PlayerData data = PlayerStore.get(player(s));
					data.pending = null;
					data.words.remove("base:Fire");
				});
			}
			SpellGenerator.transport = OmnispellClientTest::fakeGenerator;
			SpellGenerator.oracle = OmnispellClientTest::fakeGenerator;

			// ---- starter bundle
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				int bundles = 0;
				boolean wand = false, book = false;
				for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
					ItemStack stack = p.getInventory().getItem(i);
					if (!stack.is(Items.BUNDLE)) continue;
					bundles++;
					check(com.soulbind.SoulBind.soulBindLevel(stack) == 2, "starter bundle has Soul Bind II");
					BundleContents contents = stack.get(DataComponents.BUNDLE_CONTENTS);
					var weight = contents.weight();
					check(weight.compareTo(org.apache.commons.lang3.math.Fraction.getFraction(4, 64)) == 0, "the starter kit takes 4 of the bundle's 64 places (takes " + weight + ")");
					for (ItemStack inside : contents.itemCopyStream().toList()) {
						if (WandItem.isWand(inside)) {
							wand = true;
							check(com.soulbind.SoulBind.soulBindLevel(inside) == 2, "the starter wand is soul-bound like its bundle");
						}
						if (inside.is(OmniItems.GRIMOIRE)) book = true;
					}
				}
				check(bundles == 1, "exactly one starter bundle (found " + bundles + ")");
				check(wand && book, "bundle holds a wand and the book");
				boolean waypoints = false;
				for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
					BundleContents contents = p.getInventory().getItem(i).get(DataComponents.BUNDLE_CONTENTS);
					if (contents == null) continue;
					for (ItemStack inside : contents.itemCopyStream().toList()) {
						if (inside.is(OmniItems.WAYPOINT_ITEM) && inside.getCount() == 2 && !com.omnispell.waypoint.WaypointItem.pairId(inside).isEmpty()) waypoints = true;
					}
				}
				check(waypoints, "bundle holds a bonded pair of waypoints");
				PlayerData data = PlayerStore.get(p);
				check(data.words.size() == 11, "eleven starting words, Maxima and Minima among them (have " + data.words.size() + ")");
				check(data.spellTypes.contains("attack") && data.spellTypes.contains("exploration"), "starting spell types");
			});

			// ---- creative mode opens the whole dictionary without changing what was earned
			server.runCommand("gamemode creative @a");
			context.waitTicks(30);
			check(context.computeOnClient(c -> ClientState.words.size()) > 200, "creative mode shows every word");
			check(server.computeOnServer(s -> PlayerStore.get(player(s)).words.size()) == 11, "creative mode does not change the words actually known");
			// The creative inventory opens, with every tab built (the Omnispell one and the search tab among them), without a crash.
			context.runOnClient(c -> c.setScreen(new net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen(c.player, c.player.connection.enabledFeatures(), true)));
			context.waitTicks(20);
			context.takeScreenshot("05-creative-inventory");
			check(context.computeOnClient(c -> c.screen instanceof net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen), "the creative inventory opens and stays open");
			int tabItems = context.computeOnClient(c -> {
				int n = 0;
				for (net.minecraft.world.item.CreativeModeTab tab : net.minecraft.world.item.CreativeModeTabs.allTabs()) n += tab.getDisplayItems().size();
				return n;
			});
			check(tabItems > 500, "every creative tab is filled (" + tabItems + " stacks)");
			context.runOnClient(c -> c.setScreen(null));
			context.waitTicks(5);
			server.runCommand("gamemode survival @a");
			context.waitTicks(30);
			check(context.computeOnClient(c -> ClientState.words.size()) == 11, "back in survival only the earned words show");

			// ---- set up: wand in hand, every word, plenty of essence
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				p.getInventory().setItem(1, WandItem.create("oak", "diamond"));
				p.getInventory().setItem(2, new ItemStack(OmniItems.GRIMOIRE));
			});
			context.getInput().pressKey(options -> options.keyHotbarSlots[1]);
			server.runCommand("execute as @a run omnispell words all");
			server.runCommand("execute as @a run omnispell types");
			server.runCommand("execute as @a run omnispell essence 100");
			context.waitTicks(10);
			check(context.computeOnClient(c -> ClientState.words.size()) > 200, "client received the dictionary");

			// ---- the book
			context.getInput().pressKey(OmnispellClient.BOOK);
			context.waitForScreen(BookScreen.class);
			context.waitTicks(5);
			context.takeScreenshot("10-book-craft-empty");
			context.runOnClient(c -> {
				BookScreen.preset("attack", List.of("base:Fire", "command:Sever", "intention:Malice"));
				c.setScreen(BookScreen.onTab(1));
			});
			context.waitTicks(5);
			context.takeScreenshot("11-book-craft-filled");
			context.runOnClient(c -> c.setScreen(BookScreen.onTab(0)));
			context.waitTicks(5);
			context.takeScreenshot("12-book-dictionary");
			context.runOnClient(c -> c.setScreen(BookScreen.onTab(3)));
			context.waitTicks(5);
			context.takeScreenshot("13-book-guide");
			context.runOnClient(c -> {
				BookScreen.showGuide("Materials");
				c.setScreen(BookScreen.onTab(3));
			});
			context.waitTicks(5);
			context.takeScreenshot("13b-book-materials");
			context.runOnClient(c -> c.setScreen(BookScreen.onTab(5)));
			context.waitTicks(5);
			context.takeScreenshot("14-book-bosses");

			// ---- craft through the server, as the Craft button does
			server.runCommand("execute as @a run omnispell craft attack base:Fire,command:Sever,intention:Malice");
			server.waitFor(s -> PlayerStore.get(player(s)).pending != null, 100);
			context.runOnClient(c -> c.setScreen(BookScreen.onTab(1)));
			context.waitTicks(8);
			context.takeScreenshot("15-book-new-spell");
			server.runOnServer(s -> {
				PlayerData data = PlayerStore.get(player(s));
				check(data.essence == 90, "crafting three words cost 10 essence (essence now " + data.essence + ")");
				check(data.pending.tier == 3 && data.pending.code.primaryValue == 30, "generator reply was read");
				check(data.pending.code.modifiers.size() == 2, "toggles were read");
			});
			server.runCommand("execute as @a run omnispell save");
			craftAndSave(context, server, "exploration", "base:Light,command:Envelop,intention:Concealment");
			craftAndSave(context, server, "defense", "base:Earth,command:Shield,intention:Warding");
			craftAndSave(context, server, "exploration", "base:Earth,command:Fortify,intention:Transportation");
			craftAndSave(context, server, "conjuration", "base:Nature,command:Summon,intention:Creation,attribute:Wolf");
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				PlayerData data = PlayerStore.get(p);
				check(data.spells.size() == 5, "five spells in the spellbook (have " + data.spells.size() + ")");
				Spell veil = data.spells.get(1);
				check("invisibility".equals(veil.toggle), "Light + Envelop + Concealment is invisibility (got " + veil.toggle + ")");
				ItemStack wand = p.getMainHandItem();
				check(WandItem.isWand(wand), "wand is in hand");
				for (int i = 0; i < 5; i++) check(WandItem.spell(wand, i) != null, "wand slot " + (i + 1) + " filled on save");
				System.out.println("[omnispell-test] slot 4 toggle: " + WandItem.spell(wand, 3).toggle + " / slot 4 desc: " + WandItem.spell(wand, 3).description);
			});
			context.runOnClient(c -> c.setScreen(BookScreen.onTab(2)));
			context.waitTicks(8);
			context.takeScreenshot("16-book-spellbook");
			// A plain left click on a tab must work.
			double[] at = context.computeOnClient(c -> {
				int[] centre = BookScreen.tabCentre(3, c.screen.width, c.screen.height);
				double scale = c.getWindow().getGuiScale();
				return new double[]{centre[0] * scale, centre[1] * scale};
			});
			context.getInput().setCursorPos(at[0], at[1]);
			context.waitTicks(3);
			long t0 = System.currentTimeMillis();
			for (int i = 0; i < 300 && "0".equals(context.computeOnClient(c -> regionCount(c.screen))); i++) context.waitTicks(1);
			System.out.println("[omnispell-test] book laid out after " + (System.currentTimeMillis() - t0) + " ms; hud frames " + com.omnispell.test.shim.Threads.hudFrames);
			context.getInput().pressMouse(0);
			context.waitTicks(3);
			check(context.computeOnClient(c -> BookScreen.currentTab()) == 3, "a left click on the Guide tab opens it (tab is " + context.computeOnClient(c -> BookScreen.currentTab()) + ", screen "
					+ context.computeOnClient(c -> c.screen == null ? "none" : c.screen.getClass().getName() + " " + c.screen.width + "x" + c.screen.height
					+ " scale " + c.getWindow().getGuiScale() + " fps " + c.getFps() + " overlay " + c.getOverlay() + " noRender " + c.noRender + " screenFrames " + com.omnispell.test.shim.Threads.screenFrames + " hudFrames " + com.omnispell.test.shim.Threads.hudFrames + " regions " + regionCount(c.screen)) + ", clicked " + at[0] + "," + at[1] + ")");
			context.runOnClient(c -> c.setScreen(null));
			context.waitTicks(5);

			// ---- cast the attack at a zombie with the first spell key
			Zombie[] zombie = new Zombie[1];
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel level = ((ServerLevel) p.level());
				BlockPos feet = p.blockPosition();
				p.omni$teleportTo(level, feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5, java.util.Set.of(), 0f, 0f, true);
				Zombie z = EntityType.ZOMBIE.create(level);
				z.omni$snapTo(feet.getX() + 0.5, feet.getY(), feet.getZ() + 5.5, 180f, 0f);
				z.setNoAi(true);
				z.setPersistenceRequired();
				z.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET)); // or daylight burns it
				level.addFreshEntity(z);
				zombie[0] = z;
			});
			context.waitTicks(20);
			context.takeScreenshot("20-hud-with-wand");
			float before = server.computeOnServer(s -> zombie[0].getHealth());
			context.getInput().pressKey(OmnispellClient.CAST[0]);
			context.waitTicks(6);
			context.takeScreenshot("20b-first-press-shows-name");
			check(server.computeOnServer(s -> zombie[0].getHealth()) == before, "one press of a spell key does not cast");
			context.getInput().pressKey(OmnispellClient.CAST[0]);
			context.waitTicks(4);
			context.takeScreenshot("21-attack-cast");
			context.waitTicks(10);
			float after = server.computeOnServer(s -> zombie[0].getHealth());
			check(after < before, "attack spell hurt the zombie (" + before + " -> " + after + ")");
			check(server.computeOnServer(s -> zombie[0].getRemainingFireTicks() > 0 || !zombie[0].isAlive()), "fire spell set the zombie alight");
			check(context.computeOnClient(c -> ClientState.cooldownFraction(0)) > 0, "client shows the spell on cooldown");

			// ---- invisibility (exploration) costs Phase mana
			double phaseBefore = server.computeOnServer(s -> PlayerStore.get(player(s)).mana[ManaPool.PHASE.ordinal()]);
			cast(context, 1);
			context.waitTicks(10);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				check(p.hasEffect(MobEffects.INVISIBILITY), "invisibility spell made the caster invisible");
				check(PlayerStore.get(p).mana[ManaPool.PHASE.ordinal()] < phaseBefore, "invisibility spent Phase mana");
				p.removeEffect(MobEffects.INVISIBILITY);
			});

			// ---- shield (defense) gives absorption and spends Barrier mana
			cast(context, 2);
			context.waitTicks(10);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				check(p.getAbsorptionAmount() > 0, "shield spell gave absorption (" + p.getAbsorptionAmount() + ")");
				check(PlayerStore.get(p).mana[ManaPool.BARRIER.ordinal()] < 100, "shield spent Barrier mana");
			});
			context.takeScreenshot("22-shield");

			// ---- conjuration summons an ally that later vanishes
			cast(context, 4);
			context.waitTicks(10);
			check(server.computeOnServer(s -> ((ServerLevel) player(s).level()).getEntities(EntityType.WOLF, e -> e.getTags().contains("omnispell_summon")).size()) == 1, "conjuration summoned one ally");
			context.takeScreenshot("23-summon");

			// ---- bridge: spans a gap (with real dirt, for Earth)
			BlockPos[] origin = new BlockPos[1];
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel level = ((ServerLevel) p.level());
				for (var wolf : level.getEntities(EntityType.WOLF, e -> true)) wolf.discard();
				if (zombie[0].isAlive()) zombie[0].discard();
				BlockPos feet = p.blockPosition();
				origin[0] = feet;
				p.omni$teleportTo(level, feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5, java.util.Set.of(), 0f, 0f, true);
				for (BlockPos pos : BlockPos.betweenClosed(feet.offset(-2, -3, 1), feet.offset(2, -1, 12))) level.setBlockAndUpdate(pos.immutable(), Blocks.AIR.defaultBlockState());
			});
			context.waitTicks(10);
			cast(context, 3);
			context.waitTicks(10);
			context.takeScreenshot("22b-bridge");
			server.runOnServer(s -> {
				ServerLevel level = ((ServerLevel) player(s).level());
				int placed = 0;
				for (int z = 1; z <= 12; z++) if (!level.getBlockState(origin[0].offset(0, -1, z)).isAir()) placed++;
				check(placed >= 10, "bridge spell spanned the gap (" + placed + " of 12 blocks)");
			});

			// ---- a second wand: wall, teleport, and five attack spells of different elements and tiers
			server.runOnServer(s -> player(s).getInventory().setItem(3, WandItem.create("birch", "nether_star")));
			context.getInput().pressKey(options -> options.keyHotbarSlots[3]);
			context.waitTicks(5);
			craftAndSave(context, server, "exploration", "base:Fire,command:Fortify,intention:Warding");
			craftAndSave(context, server, "exploration", "base:Fire,command:Scatter,intention:Transportation");
			server.runOnServer(s -> {
				ItemStack wand = player(s).getMainHandItem();
				check("raise_wall".equals(WandItem.spell(wand, 0).toggle), "Fire + Fortify + Warding is a wall (got " + WandItem.spell(wand, 0).toggle + ")");
				check("teleport".equals(WandItem.spell(wand, 1).toggle), "Fire + Scatter + Transportation is a teleport (got " + WandItem.spell(wand, 1).toggle + ")");
			});
			cast(context, 0);
			context.waitTicks(10);
			context.takeScreenshot("22c-wall");
			server.runOnServer(s -> {
				ServerLevel level = ((ServerLevel) player(s).level());
				int placed = 0;
				for (BlockPos pos : BlockPos.betweenClosed(origin[0].offset(-3, -6, 3), origin[0].offset(3, 3, 3))) if (level.getBlockState(pos).getBlock() instanceof net.minecraft.world.level.block.TransparentBlock) placed++;
				check(placed >= 12, "wall spell raised a wall (" + placed + " blocks)");
			});
			// Turn away from the wall just raised: a teleport stops at the first thing in the way.
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				p.omni$teleportTo(((ServerLevel) p.level()), origin[0].getX() + 0.5, origin[0].getY(), origin[0].getZ() + 0.5, java.util.Set.of(), 180f, 0f, true);
			});
			context.waitTicks(10);
			cast(context, 1);
			context.waitTicks(10);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				double moved = Math.sqrt(p.blockPosition().distSqr(origin[0]));
				check(moved > 20, "teleport spell moved the caster " + (int) moved + " blocks");
			});
			// conjured blocks must vanish again (bridge 20 s, wall 15 s)
			context.waitTicks(430);
			server.runOnServer(s -> {
				ServerLevel level = ((ServerLevel) player(s).level());
				int left = 0;
				for (int z = 1; z <= 12; z++) if (!level.getBlockState(origin[0].offset(0, -1, z)).isAir()) left++;
				check(left >= 10, "an Earth bridge is real dirt and stays, like the other land spells' common stuff (" + left + " blocks)");
				for (int z = 1; z <= 12; z++) for (int x = -1; x <= 1; x++) level.setBlockAndUpdate(origin[0].offset(x, -1, z), Blocks.AIR.defaultBlockState());
				for (BlockPos pos : BlockPos.betweenClosed(origin[0].offset(-5, -6, 3), origin[0].offset(5, 4, 3))) if (level.getBlockState(pos).getBlock() instanceof net.minecraft.world.level.block.TransparentBlock) level.setBlockAndUpdate(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
			});

			Zombie[] vortexed = new Zombie[1];
			BlockPos[] ruinSites = new BlockPos[2];
			// ---- land shaping: carve a tunnel, mend water into grass, raise a lasting wall; then the wand's plain bolt
			BlockPos[] site = new BlockPos[1];
			server.runOnServer(s -> player(s).getInventory().setItem(4, WandItem.create("oak", "nether_star")));
			context.getInput().pressKey(options -> options.keyHotbarSlots[4]);
			context.waitTicks(5);
			server.runCommand("execute as @a run omnispell essence 200");
			craftAndSave(context, server, "exploration", "base:Earth,command:Sever,intention:Malice");
			craftAndSave(context, server, "exploration", "base:Earth,command:Envelop,intention:Restoration");
			craftAndSave(context, server, "exploration", "base:Earth,command:Fortify,intention:Warding");
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel level = ((ServerLevel) p.level());
				ItemStack wand = p.getMainHandItem();
				check("carve".equals(WandItem.spell(wand, 0).toggle), "Earth + Sever + Malice carves (got " + WandItem.spell(wand, 0).toggle + ")");
				check("mend_land".equals(WandItem.spell(wand, 1).toggle), "Earth + Envelop + Restoration mends the land (got " + WandItem.spell(wand, 1).toggle + ")");
				check("raise_wall".equals(WandItem.spell(wand, 2).toggle), "Earth + Fortify + Warding raises a wall");
				BlockPos b = origin[0].offset(40, 0, 0);
				site[0] = b;
				var stone = net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
				for (BlockPos pos : BlockPos.betweenClosed(b.offset(-9, 0, -9), b.offset(9, 8, 9))) level.setBlockAndUpdate(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
				for (BlockPos pos : BlockPos.betweenClosed(b.offset(-9, -2, -9), b.offset(9, -1, 9))) level.setBlockAndUpdate(pos, stone);
				for (BlockPos pos : BlockPos.betweenClosed(b.offset(-3, 0, 2), b.offset(3, 4, 8))) level.setBlockAndUpdate(pos, stone);
				level.setBlockAndUpdate(b.offset(0, 1, 4), net.minecraft.world.level.block.Blocks.DIAMOND_ORE.defaultBlockState());
				for (BlockPos pos : BlockPos.betweenClosed(b.offset(-2, -1, -5), b.offset(2, -1, -2))) level.setBlockAndUpdate(pos, net.minecraft.world.level.block.Blocks.WATER.defaultBlockState());
				p.omni$teleportTo(level, b.getX() + 0.5, b.getY(), b.getZ() + 0.5, java.util.Set.of(), 0f, 0f, true);
			});
			context.waitTicks(10);
			cast(context, 0);
			context.waitTicks(10);
			context.takeScreenshot("22d-carve");
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel level = ((ServerLevel) p.level());
				BlockPos b = site[0];
				check(level.getBlockState(b.offset(0, 1, 3)).isAir() && level.getBlockState(b.offset(0, 0, 5)).isAir(), "the carve spell bored a tunnel into the stone");
				check(level.getBlockState(b.offset(0, 1, 4)).is(net.minecraft.world.level.block.Blocks.DIAMOND_ORE), "carving leaves ore standing");
				check(!level.getBlockState(b.offset(0, -1, 4)).isAir(), "carving level leaves the floor");
				check(!level.getBlockState(b.offset(0, 1, 8)).isAir(), "a tier 1 tunnel stops after five blocks");
				p.omni$teleportTo(level, b.getX() + 0.5, b.getY(), b.getZ() + 0.5, java.util.Set.of(), 180f, 40f, true);
			});
			context.waitTicks(10);
			cast(context, 1);
			context.waitTicks(10);
			context.takeScreenshot("22e-mend");
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel level = ((ServerLevel) p.level());
				BlockPos b = site[0];
				int water = 0, grass = 0;
				for (BlockPos pos : BlockPos.betweenClosed(b.offset(-2, -1, -5), b.offset(2, -1, -2))) {
					if (!level.getFluidState(pos).isEmpty()) water++;
					if (level.getBlockState(pos).is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK)) grass++;
				}
				check(water <= 4 && grass >= 12, "mending covered the water with grass (" + grass + " grass, " + water + " water left)");
				p.omni$teleportTo(level, b.getX() + 0.5, b.getY(), b.getZ() + 0.5, java.util.Set.of(), 90f, 0f, true);
			});
			context.waitTicks(10);
			cast(context, 2);
			context.waitTicks(10);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel level = ((ServerLevel) p.level());
				BlockPos b = site[0];
				int dirt = 0;
				for (BlockPos pos : BlockPos.betweenClosed(b.offset(-3, 0, -3), b.offset(-3, 3, 3))) if (level.getBlockState(pos).is(net.minecraft.world.level.block.Blocks.DIRT)) dirt++;
				check(dirt >= 12, "an Earth wall is real dirt (" + dirt + " blocks)");

				// The wand's left-click with an empty slot: a plain bolt.
				ItemStack wand = p.getMainHandItem();
				WandItem.select(wand, 4);
				Zombie z = EntityType.ZOMBIE.create(level);
				z.omni$snapTo(b.getX() + 0.5, b.getY(), b.getZ() - 5.5, 0f, 0f);
				z.setNoAi(true);
				z.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
				level.addFreshEntity(z);
				p.omni$teleportTo(level, b.getX() + 0.5, b.getY(), b.getZ() + 0.5, java.util.Set.of(), 180f, 0f, true);
				p.setYRot(180f);
				p.setXRot(0f);
				PlayerStore.get(p).mana[com.omnispell.player.ManaPool.FORCE.ordinal()] = 6;
				com.omnispell.spell.Casting.primary(p, wand);
				check(z.getHealth() < z.getMaxHealth(), "left-click with an empty slot throws an arcane bolt (zombie health " + z.getHealth() + ")");
				check(Math.abs(PlayerStore.get(p).mana[com.omnispell.player.ManaPool.FORCE.ordinal()] - 1) < 0.01, "a bolt costs 5 Force mana");
				z.discard();

				// Void + Summon + Malice: a void rift that pulls things in, a black hole.
				PlayerStore.get(p).essence = 500;
				com.omnispell.spell.SpellCrafting.craft(p, "exploration", java.util.List.of("base:Void", "command:Summon", "intention:Malice"));
				com.omnispell.spell.Spell strike = PlayerStore.get(p).pending;
				check(strike != null && "black_hole".equals(strike.toggle) && strike.description.contains("black hole"), "Void + Summon + Malice opens a black hole: " + (strike == null ? "nothing" : strike.description));
				// Hardened air: solid for players, open to hostile creatures.
				{
					var air = OmniItems.HARDENED_AIR.defaultBlockState();
					Zombie wader = EntityType.ZOMBIE.create(level);
					boolean zombieThrough = air.getCollisionShape(level, b, net.minecraft.world.phys.shapes.CollisionContext.of(wader)).isEmpty();
					boolean playerSolid = !air.getCollisionShape(level, b, net.minecraft.world.phys.shapes.CollisionContext.of(p)).isEmpty();
					check(zombieThrough && playerSolid && com.omnispell.spell.TempBlocks.material("wind") == OmniItems.HARDENED_AIR, "wind builds with hardened air: a zombie wades through it, a player stands on it");
					wader.discard();
				}

				// Pillar: Earth + Ascend + Transportation lifts the caster.
				PlayerStore.get(p).pending = null;
				com.omnispell.spell.SpellCrafting.craft(p, "exploration", java.util.List.of("base:Earth", "command:Ascend", "intention:Transportation"));
				com.omnispell.spell.Spell pillar = PlayerStore.get(p).pending;
				double yBefore = p.getY();
				check(pillar != null && "pillar".equals(pillar.toggle) && com.omnispell.spell.ExploreEffects.cast(new com.omnispell.spell.Cast(p, wand, pillar)), "Earth + Ascend + Transportation is a pillar");
				check(p.getY() >= yBefore + 4.9 && level.getBlockState(b).is(net.minecraft.world.level.block.Blocks.DIRT), "the pillar lifted the caster five blocks on dirt (rose " + (p.getY() - yBefore) + ")");
				for (int h = 0; h < 6; h++) level.setBlockAndUpdate(b.above(h), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
				p.omni$teleportTo(level, b.getX() + 0.5, b.getY(), b.getZ() + 0.5, java.util.Set.of(), 180f, 0f, true);
				PlayerStore.get(p).pending = null;

				// Launch: Air + Envelop + Liberation throws the caster upward.
				com.omnispell.spell.SpellCrafting.craft(p, "exploration", java.util.List.of("base:Air", "command:Envelop", "intention:Liberation"));
				com.omnispell.spell.Spell launch = PlayerStore.get(p).pending;
				check(launch != null && "phase".equals(launch.toggle), "Air + Envelop + Liberation is phase (got " + (launch == null ? "nothing" : launch.toggle) + ")");
				check(com.omnispell.spell.ExploreEffects.cast(new com.omnispell.spell.Cast(p, wand, launch)) && p.getDeltaMovement().y > 1.2, "with no wall in front, phase throws the caster up instead (upward speed " + p.getDeltaMovement().y + ")");
				p.setDeltaMovement(0, 0, 0);
				p.removeAllEffects();
				PlayerStore.get(p).pending = null;
				// No intention: the command let loose. Air + Envelop is a wild bound.
				com.omnispell.spell.SpellCrafting.craft(p, "exploration", java.util.List.of("base:Air", "command:Envelop"));
				com.omnispell.spell.Spell bound = PlayerStore.get(p).pending;
				check(bound != null && "bound".equals(bound.toggle) && !bound.fizzle, "Air + Envelop with no intention is a wild bound (got " + (bound == null ? "nothing" : bound.toggle) + ")");
				check(com.omnispell.spell.ExploreEffects.cast(new com.omnispell.spell.Cast(p, wand, bound)) && p.getDeltaMovement().y > 0.8 && p.getDeltaMovement().horizontalDistance() > 0.8, "the bound flings the caster up and forward");
				p.setDeltaMovement(0, 0, 0);
				p.removeAllEffects();
				PlayerStore.get(p).pending = null;
				// A colour attribute tints the magic an environment spell builds with.
				com.omnispell.spell.SpellCrafting.craft(p, "exploration", java.util.List.of("base:Fire", "command:Fortify", "intention:Warding", "attribute:Blue"));
				com.omnispell.spell.Spell blueWall = PlayerStore.get(p).pending;
				check(blueWall != null && "raise_wall".equals(blueWall.toggle) && com.omnispell.spell.Terraform.magicBlock(blueWall) == com.omnispell.compat.Colored.STAINED_GLASS.pick(net.minecraft.world.item.DyeColor.BLUE), "a Blue attribute makes a fire wall of blue magic");
				PlayerStore.get(p).pending = null;

				// Cantrips: a base word alone.
				for (var pool : com.omnispell.player.ManaPool.values()) PlayerStore.get(p).mana[pool.ordinal()] = pool.baseMax;
				com.omnispell.spell.SpellCrafting.craft(p, "exploration", java.util.List.of("base:Fire"));
				com.omnispell.spell.Spell kindle = PlayerStore.get(p).pending;
				check(kindle != null && "kindle".equals(kindle.toggle) && kindle.name.endsWith("se"), "Fire alone is the Kindle cantrip, named " + (kindle == null ? "nothing" : kindle.name));
				PlayerStore.get(p).pending = null;
				var rawBeefItem = new net.minecraft.world.entity.item.ItemEntity(level, b.getX() + 0.5, b.getY() + 0.2, b.getZ() - 2.5, new ItemStack(Items.BEEF, 3));
				rawBeefItem.setDeltaMovement(0, 0, 0);
				level.addFreshEntity(rawBeefItem);
				p.setXRot(32f);
				check(com.omnispell.spell.ExploreEffects.cast(new com.omnispell.spell.Cast(p, wand, kindle)) && rawBeefItem.getItem().is(Items.COOKED_BEEF), "Kindle cooks loose food where it lands (now " + rawBeefItem.getItem() + ")");
				rawBeefItem.discard();
				check(com.omnispell.spell.Terraform.heated(Items.RAW_IRON) == Items.IRON_INGOT, "and it smelts raw ore");
				com.omnispell.spell.SpellCrafting.craft(p, "exploration", java.util.List.of("base:Earth"));
				com.omnispell.spell.Spell clod = PlayerStore.get(p).pending;
				PlayerStore.get(p).pending = null;
				p.setXRot(89f);
				double clodY = p.getY();
				check(clod != null && "clod".equals(clod.toggle) && com.omnispell.spell.ExploreEffects.cast(new com.omnispell.spell.Cast(p, wand, clod)) && p.getY() > clodY + 0.9
						&& level.getBlockState(b).is(net.minecraft.world.level.block.Blocks.DIRT), "Earth alone sets a dirt block underfoot and lifts the caster (rose " + (p.getY() - clodY) + ")");
				level.setBlockAndUpdate(b, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
				p.omni$teleportTo(level, b.getX() + 0.5, b.getY(), b.getZ() + 0.5, java.util.Set.of(), 180f, 0f, true);
				com.omnispell.spell.SpellCrafting.craft(p, "exploration", java.util.List.of("base:Air"));
				com.omnispell.spell.Spell gust = PlayerStore.get(p).pending;
				PlayerStore.get(p).pending = null;
				check(gust != null && "gust".equals(gust.toggle) && com.omnispell.spell.ExploreEffects.cast(new com.omnispell.spell.Cast(p, wand, gust)) && p.getDeltaMovement().y > 0.6, "Air alone is a gust: a jump on demand");
				p.setDeltaMovement(0, 0, 0);
				com.omnispell.spell.SpellCrafting.craft(p, "exploration", java.util.List.of("base:Water"));
				check(PlayerStore.get(p).pending != null && "nourish".equals(PlayerStore.get(p).pending.toggle), "Water alone is Nourish");
				PlayerStore.get(p).pending = null;
				// A vortex takes hold of a creature.
				Zombie spun = EntityType.ZOMBIE.create(level);
				spun.omni$snapTo(b.getX() + 3.5, b.getY(), b.getZ() - 3.5, 0f, 0f);
				spun.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
				level.addFreshEntity(spun);
				com.omnispell.spell.Terraform.vortex(level, p, spun, 3);
				check(spun.hasEffect(net.minecraft.world.effect.MobEffects.SLOW_FALLING), "a vortex takes hold of its target");
				vortexed[0] = spun;

				// Weapon words: a Sword attack spell makes the wand a melee weapon; Arrow looses an arrow.
				check(!com.omnispell.data.WordBank.attributeFits("defense", com.omnispell.data.WordBank.word("attribute:Sword"))
						&& com.omnispell.data.WordBank.attributeFits("attack", com.omnispell.data.WordBank.word("attribute:Sword"))
						&& com.omnispell.data.WordBank.attributeFits("exploration", com.omnispell.data.WordBank.word("attribute:Tower")), "attribute words belong to their own kinds of spell");
				com.omnispell.spell.Spell blade = new com.omnispell.spell.Spell();
				blade.id = "test-blade";
				blade.name = "Test Blade";
				blade.type = "attack";
				blade.tier = 2;
				blade.words = new java.util.ArrayList<>(java.util.List.of("base:Fire", "attribute:Sword"));
				blade.code.primaryValue = 20;
				blade.code.element = "fire";
				check(com.omnispell.spell.Weapons.cast(new com.omnispell.spell.Cast(p, wand, blade)) && com.omnispell.spell.Weapons.imbued(p), "a Sword attack spell makes the wand a weapon");
				Zombie dummy = EntityType.ZOMBIE.create(level);
				dummy.omni$snapTo(b.getX() + 0.5, b.getY(), b.getZ() - 2.0, 0f, 0f);
				dummy.setNoAi(true);
				dummy.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
				level.addFreshEntity(dummy);
				p.omni$teleportTo(level, b.getX() + 0.5, b.getY(), b.getZ() + 0.5, java.util.Set.of(), 180f, 10f, true);
				p.setYRot(180f);
				p.setXRot(10f);
				com.omnispell.spell.Casting.primary(p, wand);
				check(dummy.getHealth() < dummy.getMaxHealth(), "a left-click with the imbued wand strikes in melee (zombie health " + dummy.getHealth() + ")");
				dummy.discard();
				com.omnispell.spell.Weapons.forget(p);
				blade.words.set(1, "attribute:Arrow");
				int arrowsBefore = level.getEntitiesOfClass(net.minecraft.world.entity.projectile.Arrow.class, p.getBoundingBox().inflate(6)).size();
				boolean arrowOnly = com.omnispell.spell.Weapons.cast(new com.omnispell.spell.Cast(p, wand, blade));
				check(!arrowOnly && level.getEntitiesOfClass(net.minecraft.world.entity.projectile.Arrow.class, p.getBoundingBox().inflate(6)).size() > arrowsBefore, "an Arrow attack spell looses a magic arrow, and leaves the spell itself to be cast too");
				// The Wizard's Hat: holds 64 of anything, beds and totems too, and three stacks of sixteen are one pile.
				ItemStack hat = new ItemStack(OmniItems.WIZARD_HAT);
				ItemStack beds = new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.withDefaultNamespace("red_bed")), 1);
				ItemStack totem = new ItemStack(Items.TOTEM_OF_UNDYING, 1);
				ItemStack pearls = new ItemStack(Items.ENDER_PEARL, 16);
				com.omnispell.item.WizardHatItem.insert(hat, beds);
				com.omnispell.item.WizardHatItem.insert(hat, totem);
				for (int k = 0; k < 3; k++) com.omnispell.item.WizardHatItem.insert(hat, new ItemStack(Items.ENDER_PEARL, 16));
				check(com.omnispell.item.WizardHatItem.count(hat) == 50 && beds.isEmpty() && totem.isEmpty(), "the hat holds beds, totems and pearls (" + com.omnispell.item.WizardHatItem.count(hat) + " things)");
				check(com.omnispell.item.WizardHatItem.insert(hat, new ItemStack(Items.DIRT, 64)) == 14, "and stops at 64");
				check(com.omnispell.charm.Charms.slots(hat) == 2 && com.omnispell.charm.Charms.isGem(new ItemStack(Items.TOTEM_OF_UNDYING)), "the hat takes two charms, and a totem can be charmed");
				check(com.omnispell.item.WandParts.CORES.containsKey("totem_of_undying"), "a totem can be a wand core");
				int tableBound = 0, plain = 0;
				for (int k = 0; k < 40; k++) {
					ItemStack tableWand = WandItem.create("oak", "enchanting_table");
					WandItem.rollEnchantments(tableWand, level);
					if (com.soulbind.SoulBind.soulBindLevel(tableWand) > 0) tableBound++;
					if (tableWand.getEnchantments().isEmpty()) plain++;
				}
				check(plain == 0 && tableBound > 8 && tableBound < 32, "an enchanting-table core always brings an enchantment, Soul Bind about half the time (" + tableBound + " of 40)");

				// A Maxima invisibility hides armour and held things too; a plain one does not.
				PlayerStore.get(p).pending = null;
				com.omnispell.spell.SpellCrafting.craft(p, "exploration", java.util.List.of("base:Light", "command:Envelop", "intention:Concealment", "charge:Maxima (Amplify power)"));
				com.omnispell.spell.Spell fullVeil = PlayerStore.get(p).pending;
				PlayerStore.get(p).pending = null;
				PlayerStore.get(p).mana[com.omnispell.player.ManaPool.PHASE.ordinal()] = 5;
				check(fullVeil != null && "invisibility".equals(fullVeil.toggle) && com.omnispell.spell.ExploreEffects.cast(new com.omnispell.spell.Cast(p, wand, fullVeil))
						&& com.omnispell.spell.Shroud.active(p), "a Maxima invisibility shrouds armour and held items too");
				Zombie hunter = EntityType.ZOMBIE.create(level);
				hunter.omni$snapTo(p.getX() + 3, p.getY(), p.getZ(), 0f, 0f);
				hunter.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
				level.addFreshEntity(hunter);
				hunter.setTarget(p);
				com.omnispell.spell.Shroud.everySecond(level.getServer());
				check(hunter.getTarget() == null && p.getVisibilityPercent(hunter) == 0.0, "under full invisibility a hunting zombie loses track and cannot see you");
				hunter.discard();
				p.removeAllEffects();

				// Infinity: a moderator-only word. Not handed out by "words all", given only by the word command, then usable.
				check(!PlayerStore.get(p).words.contains("base:Infinity"), "Infinity is not among the words everyone can learn");
				level.getServer().getCommands().performPrefixedCommand(level.getServer().createCommandSourceStack().withEntity(p).withPermission(4), "omnispell word Infinity");
				check(PlayerStore.get(p).words.contains("base:Infinity"), "an operator can give Infinity with /omnispell word Infinity");
				PlayerStore.get(p).pending = null;
				com.omnispell.spell.SpellCrafting.craft(p, "exploration", java.util.List.of("base:Infinity", "command:Sever", "intention:Malice"));
				com.omnispell.spell.Spell endless = PlayerStore.get(p).pending;
				check(endless != null && endless.tier == 5, "a spell of Infinity can be crafted, and reaches as far as any can (tier " + (endless == null ? 0 : endless.tier) + ")");
				check(com.omnispell.spell.Casting.infinity(endless), "the spell is known to be one of Infinity");
				{
					double[] pools = PlayerStore.get(p).mana;
					int phase = com.omnispell.player.ManaPool.FORCE.ordinal();
					pools[phase] = 50;
					com.omnispell.player.Mana.DISCOUNT.set(com.omnispell.player.Mana.INFINITY_DISCOUNT);
					double got = com.omnispell.player.Mana.spend(p, com.omnispell.player.ManaPool.FORCE, 10);
					com.omnispell.player.Mana.DISCOUNT.set(1.0);
					check(Math.abs(got - 10) < 0.01 && Math.abs(pools[phase] - 49) < 0.01, "while an Infinity spell is cast, what it spends costs a tenth but works in full (" + pools[phase] + " left)");
					com.omnispell.spell.Spell infiniteAttack = new com.omnispell.spell.Spell();
					infiniteAttack.type = "attack";
					infiniteAttack.tier = 5;
					infiniteAttack.words.add("base:Infinity");
					check(com.omnispell.spell.Casting.manaCost(infiniteAttack) < 2, "an Infinity attack costs almost no mana (" + com.omnispell.spell.Casting.manaCost(infiniteAttack) + ")");
				}
				PlayerStore.get(p).pending = null;
				PlayerStore.get(p).words.remove("base:Infinity");

				// Nicknames and the archive.
				com.omnispell.spell.Spell carveSpell = WandItem.spell(wand, 0);
				com.omnispell.spell.SpellCrafting.rename(p, carveSpell.id + "|Earth Tunnel");
				check("Earth Tunnel".equals(PlayerStore.get(p).spell(carveSpell.id).label()) && "Earth Tunnel".equals(WandItem.spell(p.getMainHandItem(), 0).label()), "a spell can be given a nickname, and the wand shows it too");
				com.omnispell.spell.SpellCrafting.archive(p, carveSpell.id);
				check("Archive".equals(PlayerStore.get(p).spell(carveSpell.id).folder) && WandItem.spell(p.getMainHandItem(), 0) != null, "a spell can be archived and still sits on its wand");
				com.omnispell.spell.SpellCrafting.archive(p, carveSpell.id);
				com.omnispell.spell.SpellCrafting.rename(p, carveSpell.id + "|");
				check(PlayerStore.get(p).spell(carveSpell.id).folder == null && carveSpell.name.equals(PlayerStore.get(p).spell(carveSpell.id).label()), "and restored, and un-named");
				wand = p.getMainHandItem();

				// Fire magic cooks; Sparsus exists and is rare.
				check(com.omnispell.OmniLoot.cooked(Items.BEEF) == Items.COOKED_BEEF && com.omnispell.OmniLoot.cooked(Items.SALMON) == Items.COOKED_SALMON
						&& com.omnispell.OmniLoot.cooked(Items.POTATO) == Items.BAKED_POTATO && com.omnispell.OmniLoot.cooked(Items.BONE) == null, "raw food has a cooked form and other drops do not");
				var sparsus = com.omnispell.data.WordBank.word("charge:Sparsus (Area of effect)");
				check(sparsus != null && sparsus.rarity == 4, "Sparsus is a rare charge word");
				// A cow killed by a fire spell drops cooked beef.
				com.omnispell.spell.SpellCrafting.craft(p, "exploration", java.util.List.of("base:Fire", "command:Summon", "intention:Malice"));
				com.omnispell.spell.Spell fireStrike = PlayerStore.get(p).pending;
				PlayerStore.get(p).pending = null;
				var cow = EntityType.COW.create(level);
				cow.omni$snapTo(b.getX() + 0.5, b.getY(), b.getZ() - 3.5, 0f, 0f);
				cow.setNoAi(true);
				cow.setHealth(1f);
				level.addFreshEntity(cow);
				p.setXRot(25f);
				ItemStack fireWand = WandItem.create("oak", "nether_star");
				WandItem.setSpell(fireWand, 0, fireStrike);
				p.getInventory().setItem(6, fireWand);
				com.omnispell.spell.Casting.cast(p, fireWand, 0);
				p.getInventory().setItem(6, ItemStack.EMPTY);
				boolean cookedBeef = false, rawBeef = false;
				for (var item : level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(cow.blockPosition()).inflate(4))) {
					if (item.getItem().is(Items.COOKED_BEEF)) cookedBeef = true;
					if (item.getItem().is(Items.BEEF)) rawBeef = true;
					item.discard();
				}
				check(fireStrike != null && "strike".equals(fireStrike.toggle) && !cow.isAlive(), "the fire strike killed the cow");
				check(!rawBeef, "a cow killed by fire magic drops no raw beef" + (cookedBeef ? " (cooked beef dropped)" : " (it dropped no beef this time)"));
				p.setXRot(0f);
				// No two pairings of command and intention give the same effect.
				java.util.Set<String> effects = new java.util.HashSet<>();
				for (String command : new String[]{"launch", "envelop", "scatter", "form", "bind", "summon", "channel", "shift", "pulse", "grow"}) {
					for (String intention : new String[]{"destruction", "protection", "discovery", "concealment", "manipulation", "traversal"}) {
						check(effects.add(com.omnispell.spell.Terraform.effectFor(command, intention)), command + " + " + intention + " has an effect of its own (" + com.omnispell.spell.Terraform.effectFor(command, intention) + ")");
					}
				}
				// Command words of the same kind build different things.
				{
					String severMalice = com.omnispell.spell.Terraform.effectFor("Sever", "launch", "destruction");
					String releaseMalice = com.omnispell.spell.Terraform.effectFor("Release", "launch", "destruction");
					String envelopWard = com.omnispell.spell.Terraform.effectFor("Envelop", "envelop", "protection");
					check(!severMalice.equals(releaseMalice) && "dome".equals(envelopWard), "Sever and Release no longer build the same thing (" + severMalice + " / " + releaseMalice + "), and Envelop with Warding closes a dome");
					java.util.Set<String> starter = new java.util.HashSet<>();
					for (String c : new String[]{"Sever", "Release", "Envelop"}) {
						String kind = c.equals("Envelop") ? "envelop" : "launch";
						starter.add(com.omnispell.spell.Terraform.effectFor(c, "Malice", kind, "destruction"));
						starter.add(com.omnispell.spell.Terraform.effectFor(c, "Warding", kind, "protection"));
						starter.add(com.omnispell.spell.Terraform.effectFor(c, "Restoration", kind, "protection"));
						starter.add(com.omnispell.spell.Terraform.effectFor(c, kind, "wild"));
					}
					check(starter.size() >= 11, "the starting words make " + starter.size() + " different exploration spells: " + starter);
					for (String i : new String[]{"destruction", "protection", "wild"}) {
						for (String c : new String[]{"Elevate", "Freeze", "Fill", "Open", "Traverse", "Shield", "Grow", "Agitate"}) {
							String e = com.omnispell.spell.Terraform.effectFor(c, "form", i);
							check(e != null && (com.omnispell.spell.Terraform.handles(e) || !com.omnispell.spell.Terraform.describe(e, new com.omnispell.spell.Spell()).startsWith("Its effect")), c + " + " + i + " is a real effect (" + e + ")");
						}
					}
				}

				// Attack forms: the command decides how an attack takes hold, and ice freezes for real.
				{
					com.omnispell.spell.Spell frost = new com.omnispell.spell.Spell();
					frost.type = "attack";
					frost.tier = 3;
					frost.code.element = "ice";
					frost.words.add("command:Freeze");
					check("encase".equals(com.omnispell.spell.AttackForms.commandForm(frost)) && com.omnispell.spell.AttackForms.describe(frost).contains("block of ice"), "an ice attack with Freeze says it freezes its target in ice: " + com.omnispell.spell.AttackForms.describe(frost));
					com.omnispell.spell.Spell hurler = new com.omnispell.spell.Spell();
					hurler.type = "attack";
					hurler.code.element = "fire";
					hurler.words.add("command:Release");
					check("hurl".equals(com.omnispell.spell.AttackForms.commandForm(hurler)), "an attack with Release hurls its target into the air");
					var iceCow = EntityType.COW.create(level);
					BlockPos icePos = b.offset(6, 0, 6);
					for (BlockPos clear : BlockPos.betweenClosed(icePos.offset(-2, 0, -2), icePos.offset(2, 3, 2))) level.setBlock(clear, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
					iceCow.omni$snapTo(icePos.getX() + 0.5, icePos.getY(), icePos.getZ() + 0.5, 0f, 0f);
					iceCow.setNoAi(true);
					level.addFreshEntity(iceCow);
					com.omnispell.spell.Cast frostCast = new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), frost);
					com.omnispell.spell.AttackForms.manifest(frostCast, iceCow, "encase", "ice", 10);
					int ice = 0;
					for (BlockPos near : BlockPos.betweenClosed(icePos.offset(-2, 0, -2), icePos.offset(2, 3, 2))) if (level.getBlockState(near).is(net.minecraft.world.level.block.Blocks.ICE)) ice++;
					check(ice >= 8 && level.getBlockState(icePos).isAir(), "the cow is frozen in a shell of " + ice + " ice blocks, with room inside");
					iceCow.discard();
				}

				// Deselecting: with no spell selected, the wand reports none and left-click is the bolt.
				WandItem.select(wand, -1);
				check(WandItem.selected(wand) == -1, "a wand can have no spell selected");
				WandItem.select(wand, 4);

				// The wand's ward: holding right-click turns 70% of a hit aside for Barrier mana.
				PlayerStore.get(p).mana[com.omnispell.player.ManaPool.BARRIER.ordinal()] = 50;
				p.startUsingItem(net.minecraft.world.InteractionHand.MAIN_HAND);
				check(WandItem.warding(p), "holding the wand up raises its ward");
				float warded = com.omnispell.spell.Modifiers.modifyIncoming(p, p.damageSources().generic(), 10f);
				check(Math.abs(warded - 5f) < 0.01f, "the ward turns half of a hit aside (10 became " + warded + ")");
				p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new ItemStack(OmniItems.WIZARD_ROBE));
				p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.FEET, new ItemStack(OmniItems.WIZARD_BOOTS));
				PlayerStore.get(p).mana[com.omnispell.player.ManaPool.BARRIER.ordinal()] = 50;
				float robed = com.omnispell.spell.Modifiers.modifyIncoming(p, p.damageSources().generic(), 10f);
				check(robed < 0.01f, "in a wizard's robe the ward stops the whole blow (10 became " + robed + ")");
				float fall = com.omnispell.spell.Modifiers.modifyIncoming(p, p.damageSources().fall(), 6f);
				check(fall < 0.01f, "in wizard's boots the ward holds off a fall");
				check(com.omnispell.charm.Charms.slots(p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST)) == 2 && com.omnispell.charm.Charms.slots(wand) == 3, "attire holds two charms, a wand three");
				ItemStack eloquent = com.omnispell.charm.Charms.merge(WandItem.create("oak", "flint"), charmGem(level, "eloquence", 2));
				ItemStack mainWand = p.getMainHandItem();
				ItemStack[] kept = new ItemStack[p.getInventory().getContainerSize()];
				for (int k = 0; k < kept.length; k++) {
					kept[k] = p.getInventory().getItem(k);
					if (WandItem.isWand(kept[k])) p.getInventory().setItem(k, ItemStack.EMPTY); // only flint wands about, for a clean count
				}
				p.getInventory().setItem(p.getInventory().selected, WandItem.create("oak", "flint"));
				int budgetBefore = WandItem.bestWordBudget(p);
				p.getInventory().setItem(p.getInventory().selected, eloquent);
				check(budgetBefore == 3 && WandItem.bestWordBudget(p) == 5, "an Eloquence II charm on the wand in hand lends two more words (" + budgetBefore + " -> " + WandItem.bestWordBudget(p) + ")");
				for (int k = 0; k < kept.length; k++) p.getInventory().setItem(k, kept[k]);
				com.omnispell.player.Mana.wandUpkeep(p);
				check(PlayerStore.get(p).mana[com.omnispell.player.ManaPool.BARRIER.ordinal()] < 41, "the ward costs Barrier mana to hold");
				p.stopUsingItem();

				// Every exploration spell and cantrip shows its mana pool on the spell bar.
				{
					int pipless = 0;
					String example = "";
					for (com.omnispell.spell.Spell known : PlayerStore.get(p).spells) {
						if (known.isExploration() && !known.fizzle && com.omnispell.spell.Casting.poolOf(known) == null) {
							pipless++;
							example = known.toggle;
						}
					}
					check(pipless == 0, "every exploration spell has a mana pool pip (" + pipless + " without, e.g. " + example + ")");
				}

				// Mana potions, drunk and thrown.
				{
					com.omnispell.alchemy.Brew phaseBrew = com.omnispell.alchemy.ManaPotions.match("water", java.util.List.of("gunpowder", "glowstone_dust", "feather"));
					check(phaseBrew != null && phaseBrew.splash && "phase".equals(phaseBrew.manaType), "water, glowstone dust, a feather and gunpowder brew a splash potion of Phase mana");
					check(com.omnispell.alchemy.ManaPotions.match("water", java.util.List.of("glowstone_dust", "feather", "sugar")) == null
							&& com.omnispell.alchemy.ManaPotions.match("honey", java.util.List.of("glowstone_dust", "feather")) == null, "anything else is left to the potioneer");
					ItemStack splashPhase = com.omnispell.alchemy.BrewItem.of(phaseBrew);
					check("Splash Potion of Phase Mana".equals(splashPhase.getHoverName().getString()), "it bottles as a Splash Potion of Phase Mana");
					int phaseSlot = com.omnispell.player.ManaPool.PHASE.ordinal();
					PlayerStore.get(p).mana[phaseSlot] = 0;
					ItemStack mainKeep = p.getMainHandItem().copy();
					p.setXRot(90f); // throw it at your feet
					p.getInventory().setItem(p.getInventory().selected, splashPhase.copy());
					p.getMainHandItem().use(level, p, net.minecraft.world.InteractionHand.MAIN_HAND);
					double phaseMax = com.omnispell.player.Mana.max(p, com.omnispell.player.ManaPool.PHASE);
					check(PlayerStore.get(p).mana[phaseSlot] > phaseMax * 0.3, "thrown at your feet it refills your Phase mana (" + PlayerStore.get(p).mana[phaseSlot] + " of " + phaseMax + ")");
					check(com.omnispell.alchemy.BrewItem.onManaCooldown(p), "mana potions have a short cooldown");
					p.getInventory().setItem(p.getInventory().selected, mainKeep);
					p.setXRot(25f);
				}

				// An arcane well comes away whole only with Silk Touch.
				{
					var wellState = com.omnispell.item.OmniItems.ARCANE_WELL.defaultBlockState();
					ItemStack plainPick = new ItemStack(Items.DIAMOND_PICKAXE);
					ItemStack silkPick = new ItemStack(Items.DIAMOND_PICKAXE);
					silkPick.enchant(level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT).getOrThrow(net.minecraft.world.item.enchantment.Enchantments.SILK_TOUCH), 1);
					var plainDrops = net.minecraft.world.level.block.Block.getDrops(wellState, level, b, null, p, plainPick);
					var silkDrops = net.minecraft.world.level.block.Block.getDrops(wellState, level, b, null, p, silkPick);
					check(plainDrops.stream().noneMatch(d -> d.is(com.omnispell.item.OmniItems.ARCANE_WELL_ITEM)) && plainDrops.stream().anyMatch(d -> d.is(Items.AMETHYST_SHARD)),
							"an arcane well mined without Silk Touch shatters into amethyst");
					check(silkDrops.stream().anyMatch(d -> d.is(com.omnispell.item.OmniItems.ARCANE_WELL_ITEM)), "with Silk Touch it comes away whole");
				}

				// Air flings and the other movement spells pay Phase mana.
				{
					com.omnispell.spell.Spell fling = new com.omnispell.spell.Spell();
					fling.type = "exploration";
					fling.toggle = "bound";
					com.omnispell.spell.Spell up = new com.omnispell.spell.Spell();
					up.type = "exploration";
					up.toggle = "launch";
					check(fling.isExploration() && com.omnispell.spell.Casting.manaCost(fling) > 0 && com.omnispell.spell.Casting.poolOf(fling) == com.omnispell.player.ManaPool.PHASE
							&& com.omnispell.spell.Casting.manaCost(up) > 0 && com.omnispell.spell.Casting.poolOf(up) == com.omnispell.player.ManaPool.PHASE, "a wild bound and a launch cost Phase mana");
				}

				// The wand sprint can be switched off.
				{
					var speedAttr = p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
					ItemStack keepHand = p.getMainHandItem().copy();
					p.getInventory().setItem(p.getInventory().selected, WandItem.create("oak", "flint"));
					PlayerStore.get(p).mana[com.omnispell.player.ManaPool.PHASE.ordinal()] = 5;
					p.setSprinting(true);
					com.omnispell.player.Mana.wandUpkeep(p);
					boolean onBoost = speedAttr.hasModifier(com.omnispell.Omnispell.id("wand_sprint"));
					PlayerStore.get(p).noWandSprint = true;
					com.omnispell.player.Mana.wandUpkeep(p);
					boolean offBoost = speedAttr.hasModifier(com.omnispell.Omnispell.id("wand_sprint"));
					check(onBoost && !offBoost, "the wand sprint boost works, and stops when switched off in the Spellbook");
					PlayerStore.get(p).noWandSprint = false;
					p.setSprinting(false);
					com.omnispell.player.Mana.wandUpkeep(p);
					p.getInventory().setItem(p.getInventory().selected, keepHand);
				}

				// New wand cores.
				{
					var cores = com.omnispell.item.WandParts.CORES;
					check(cores.size() >= 35 && cores.containsKey("enchanted_golden_apple") && cores.containsKey("wither_skeleton_skull") && cores.containsKey("beacon")
							&& cores.containsKey("heart_of_the_sea") && cores.containsKey("wither_rose"), "there are " + cores.size() + " wand cores, the apple, wither skull, beacon, heart of the sea and wither rose among them");
					check(level.getServer().getRecipeManager().byKey(com.omnispell.Omnispell.id("wand_oak_enchanted_golden_apple")).isPresent(), "an apple-core wand has a recipe");
					ItemStack mainBefore = p.getMainHandItem().copy();
					int barrierSlot = com.omnispell.player.ManaPool.BARRIER.ordinal();
					p.getInventory().setItem(p.getInventory().selected, WandItem.create("oak", "enchanted_golden_apple"));
					PlayerStore.get(p).mana[barrierSlot] = 80;
					p.setHealth(6f);
					float lava = com.omnispell.item.CoreAbilities.incoming(p, level.damageSources().lava(), 30f);
					check(lava <= 5f && PlayerStore.get(p).mana[barrierSlot] < 80, "with an apple-core wand, lava that would kill leaves you alive (" + lava + " of 30 taken at 6 health) and costs Barrier mana");
					PlayerStore.get(p).mana[barrierSlot] = 0;
					float unguarded = com.omnispell.item.CoreAbilities.incoming(p, level.damageSources().lava(), 30f);
					check(unguarded == 30f, "with no Barrier mana left, the apple no longer saves you");
					p.setHealth(p.getMaxHealth());
					PlayerStore.get(p).mana[barrierSlot] = 80;
					check(com.omnispell.player.Mana.max(p, com.omnispell.player.ManaPool.BARRIER) > com.omnispell.player.ManaPool.BARRIER.baseMax, "a core can deepen a mana pool");

					p.getInventory().setItem(p.getInventory().selected, WandItem.create("oak", "wither_skeleton_skull"));
					var witherCow = EntityType.COW.create(level);
					witherCow.omni$snapTo(b.getX() + 0.5, b.getY(), b.getZ() + 3.5, 0f, 0f);
					witherCow.setNoAi(true);
					level.addFreshEntity(witherCow);
					com.omnispell.item.CoreAbilities.onStrike(p, witherCow, 2f, false, true);
					check(witherCow.hasEffect(net.minecraft.world.effect.MobEffects.WITHER), "a wither-skull core withers what its spells strike");
					witherCow.discard();

					p.getInventory().setItem(p.getInventory().selected, WandItem.create("oak", "beacon"));
					com.omnispell.item.CoreAbilities.everySecond(p);
					check(p.hasEffect(net.minecraft.world.effect.MobEffects.DIG_SPEED) && p.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SPEED), "a beacon core gives Haste and Speed while held");
					p.removeAllEffects();

					// The second sweep of cores, and wands of bone, end rods and lightning rods.
					{
						var all = com.omnispell.item.WandParts.CORES;
						int unmade = 0;
						for (String id : all.keySet()) if (com.omnispell.item.WandParts.coreItem(id).isEmpty() && !id.equals("ravager_horn")) unmade++;
						check(all.size() >= 80 && unmade == 0 && "lapis_lazuli".equals(com.omnispell.item.WandParts.coreIdOf(new ItemStack(Items.LAPIS_LAZULI))),
								"there are " + all.size() + " wand cores, lapis among them, every one made from a real item (" + unmade + " not)");
						for (String r : new String[]{"wand_oak_lapis_lazuli", "wand_bone_lapis_lazuli", "wand_end_rod_glowstone_dust", "wand_lightning_rod_redstone", "wand_faewood_flint"}) {
							check(level.getServer().getRecipeManager().byKey(com.omnispell.Omnispell.id(r)).isPresent(), r + " has a recipe");
						}
						check("blood".equals(com.omnispell.item.WandParts.wood("bone").element) && "minecraft:end_rod".equals(com.omnispell.item.WandParts.wood("end_rod").item), "a bone wand favours blood, an end rod wand is made of end rods");
						var sweepCow = EntityType.COW.create(level);
						sweepCow.omni$snapTo(b.getX() + 0.5, b.getY(), b.getZ() + 3.5, 0f, 0f);
						sweepCow.setNoAi(true);
						level.addFreshEntity(sweepCow);
						p.getInventory().setItem(p.getInventory().selected, WandItem.create("oak", "pufferfish"));
						com.omnispell.item.CoreAbilities.onStrike(p, sweepCow, 1f, false, true);
						p.getInventory().setItem(p.getInventory().selected, WandItem.create("oak", "glow_ink_sac"));
						com.omnispell.item.CoreAbilities.onStrike(p, sweepCow, 1f, false, true);
						check(sweepCow.hasEffect(net.minecraft.world.effect.MobEffects.POISON) && sweepCow.hasEffect(net.minecraft.world.effect.MobEffects.GLOWING), "a pufferfish core poisons what its spells strike, a glow ink core makes it glow");
						sweepCow.discard();
						p.getInventory().setItem(p.getInventory().selected, WandItem.create("oak", "feather"));
						float featherFall = com.omnispell.item.CoreAbilities.incoming(p, level.damageSources().fall(), 9f);
						check(Math.abs(featherFall - 6.03f) < 0.05f, "a feather core takes a third off a fall (" + featherFall + " of 9)");
						// Trims: half of what their material gives as armour.
						ItemStack[] keptArmor = new ItemStack[4];
						net.minecraft.world.entity.EquipmentSlot[] armorSlots = {net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.entity.EquipmentSlot.CHEST, net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET};
						for (int a = 0; a < 4; a++) {
							keptArmor[a] = p.getItemBySlot(armorSlots[a]).copy();
							p.setItemSlot(armorSlots[a], ItemStack.EMPTY);
						}
						p.getInventory().setItem(p.getInventory().selected, WandItem.create("oak", "flint"));
						var trims = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.TRIM_MATERIAL);
						var pattern = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.TRIM_PATTERN).getOrThrow(net.minecraft.world.item.armortrim.TrimPatterns.COAST);
						ItemStack goldPlate = new ItemStack(Items.GOLDEN_CHESTPLATE);
						double bareMax = com.omnispell.player.Mana.max(p, com.omnispell.player.ManaPool.BARRIER);
						p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, goldPlate);
						double goldOnly = com.omnispell.player.Mana.max(p, com.omnispell.player.ManaPool.BARRIER);
						goldPlate.set(net.minecraft.core.component.DataComponents.TRIM, new net.minecraft.world.item.armortrim.ArmorTrim(trims.getOrThrow(net.minecraft.world.item.armortrim.TrimMaterials.DIAMOND), pattern));
						double crit = com.omnispell.player.Mana.armorCrit(p);
						ItemStack ironHelm = new ItemStack(Items.IRON_HELMET);
						ironHelm.set(net.minecraft.core.component.DataComponents.TRIM, new net.minecraft.world.item.armortrim.ArmorTrim(trims.getOrThrow(net.minecraft.world.item.armortrim.TrimMaterials.GOLD), pattern));
						p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, ironHelm);
						double withGoldTrim = com.omnispell.player.Mana.max(p, com.omnispell.player.ManaPool.BARRIER);
						check(Math.abs(crit - 2.0) < 1e-6 && Math.abs((goldOnly - bareMax) - 15.0) < 0.2 && Math.abs((withGoldTrim - goldOnly) - (3.0 + 7.5)) < 0.2,
								"a trim gives half its material: gold armour with a diamond trim, crit " + crit + "; an iron helmet with a gold trim, +" + String.format("%.1f", withGoldTrim - goldOnly) + "% Barrier (3 iron + 7.5 gold trim)");
						// The wizard's attire takes trims too, with the same half share.
						ItemStack robe = new ItemStack(OmniItems.WIZARD_ROBE);
						p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, ItemStack.EMPTY);
						p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, robe);
						double robeOnly = com.omnispell.player.Mana.max(p, com.omnispell.player.ManaPool.BARRIER);
						robe.set(net.minecraft.core.component.DataComponents.TRIM, new net.minecraft.world.item.armortrim.ArmorTrim(trims.getOrThrow(net.minecraft.world.item.armortrim.TrimMaterials.GOLD), pattern));
						double robeTrimmed = com.omnispell.player.Mana.max(p, com.omnispell.player.ManaPool.BARRIER);
						check(robe.is(net.minecraft.tags.ItemTags.TRIMMABLE_ARMOR) && new ItemStack(OmniItems.WIZARD_HAT).is(net.minecraft.tags.ItemTags.TRIMMABLE_ARMOR)
								&& Math.abs((robeTrimmed - robeOnly) - 7.5) < 0.2, "the wizard's robe and hat take trims, a gold trim adding +" + String.format("%.1f", robeTrimmed - robeOnly) + "% Barrier");
						for (int a = 0; a < 4; a++) p.setItemSlot(armorSlots[a], keptArmor[a]);
					}
					// The echo shard: six words, cooldowns a tenth shorter, and shadow spells a fifth harder, however the Oracle labelled them.
					com.omnispell.spell.Spell gloom = new com.omnispell.spell.Spell();
					gloom.type = "attack";
					gloom.words.addAll(java.util.List.of("base:Gloom", "command:Release", "intention:Malice"));
					gloom.code.element = "darkness";
					double echoBonus = new com.omnispell.spell.Cast(p, WandItem.create("oak", "echo_shard"), gloom).damageBonus(gloom.code.element);
					double flintBonus = new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), gloom).damageBonus(gloom.code.element);
					var echo = com.omnispell.item.WandParts.core("echo_shard");
					check(echo.words == 6 && echo.haste == 10 && Math.abs(echoBonus - flintBonus - 0.2) < 1e-6
							&& "echo_shard".equals(com.omnispell.item.WandParts.coreIdOf(new ItemStack(Items.ECHO_SHARD))),
							"an echo shard core holds six words, quickens cooldowns, and a Gloom spell labelled darkness hits a fifth harder with it (" + echoBonus + " vs " + flintBonus + ")");
					// The new cores have their wands.
					for (String c : new String[]{"experience_bottle", "ravager_horn", "ender_pearl"}) {
						if (c.equals("ravager_horn") && !net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("takesapillage")) continue; // It Takes a Pillage is not loaded
						check(level.getServer().getRecipeManager().byKey(com.omnispell.Omnispell.id("wand_oak_" + c)).isPresent()
								&& c.equals(com.omnispell.item.WandParts.coreIdOf(com.omnispell.item.WandParts.coreItem(c))), "a " + c + " core makes a wand");
					}
					check(com.omnispell.item.WandParts.core("ender_pearl").crit == 0, "the ender pearl no longer copies the diamond's critical strikes");
					// The ravager horn: struck, you roar back, and the foes around you are stunned.
					p.getInventory().setItem(p.getInventory().selected, WandItem.create("oak", "ravager_horn"));
					var roared = EntityType.ZOMBIE.create(level);
					roared.omni$snapTo(p.getX() + 2, p.getY(), p.getZ(), 0f, 0f);
					roared.setNoAi(true);
					level.addFreshEntity(roared);
					com.omnispell.item.CoreAbilities.afterHurt(p, level.damageSources().mobAttack(roared), 2f);
					var stun = roared.getEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN);
					check(stun != null && stun.getAmplifier() >= 9, "struck while holding a ravager horn, you roar and stun the foe beside you");
					roared.removeAllEffects();
					com.omnispell.item.CoreAbilities.afterHurt(p, level.damageSources().mobAttack(roared), 2f);
					check(!roared.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN), "and only once every few seconds");
					// The ender pearl: a blow that leaves you badly hurt, and you blink away.
					p.getInventory().setItem(p.getInventory().selected, WandItem.create("oak", "ender_pearl"));
					Vec3 stoodAt = p.position();
					p.setHealth(10f);
					com.omnispell.item.CoreAbilities.afterHurt(p, level.damageSources().mobAttack(roared), 2f);
					check(p.position().distanceTo(stoodAt) < 0.1, "a light blow leaves you where you are");
					p.setHealth(4f);
					com.omnispell.item.CoreAbilities.afterHurt(p, level.damageSources().mobAttack(roared), 2f);
					check(p.position().distanceTo(stoodAt) > 3, "a blow that leaves you badly hurt blinks you away (" + String.format("%.1f", p.position().distanceTo(stoodAt)) + " blocks)");
					p.setHealth(p.getMaxHealth());
					p.omni$teleportTo(level, stoodAt.x, stoodAt.y, stoodAt.z, java.util.Set.of(), p.getYRot(), p.getXRot(), true);
					// The bottle o' enchanting: experience gathered refills mana, and kills give more of it.
					p.getInventory().setItem(p.getInventory().selected, WandItem.create("oak", "experience_bottle"));
					com.omnispell.item.CoreAbilities.everySecond(p);
					int forceSlot = com.omnispell.player.ManaPool.FORCE.ordinal();
					PlayerStore.get(p).mana[forceSlot] = 0;
					p.giveExperiencePoints(10);
					com.omnispell.item.CoreAbilities.everySecond(p);
					check(PlayerStore.get(p).mana[forceSlot] > 5, "experience gathered refills mana (" + PlayerStore.get(p).mana[forceSlot] + " Force)");
					com.omnispell.item.CoreAbilities.onKill(p, roared);
					check(!level.getEntitiesOfClass(net.minecraft.world.entity.ExperienceOrb.class, roared.getBoundingBox().inflate(2), o -> true).isEmpty(), "and a creature its spells kill gives more experience");
					for (var orb : level.getEntitiesOfClass(net.minecraft.world.entity.ExperienceOrb.class, roared.getBoundingBox().inflate(2), o -> true)) orb.discard();
					roared.discard();

					// A wand can be named on an anvil.
					var anvil = new net.minecraft.world.inventory.AnvilMenu(77, p.getInventory(), net.minecraft.world.inventory.ContainerLevelAccess.create(level, b));
					anvil.getSlot(0).set(WandItem.create("oak", "flint"));
					anvil.setItemName("Brawler");
					ItemStack named = anvil.getSlot(2).getItem();
					check(WandItem.isWand(named) && "Brawler".equals(named.getHoverName().getString()), "an anvil names a wand (" + named.getHoverName().getString() + ")");
					// and puts Soul Bind on it from a book
					ItemStack soulBook = new ItemStack(Items.ENCHANTED_BOOK);
					var soulBind = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT).getOrThrow(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ENCHANTMENT, net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("soulbind", "soul_bind")));
					soulBook.enchant(soulBind, 1);
					var bookAnvil = new net.minecraft.world.inventory.AnvilMenu(78, p.getInventory(), net.minecraft.world.inventory.ContainerLevelAccess.create(level, b));
					bookAnvil.getSlot(0).set(WandItem.create("oak", "flint"));
					bookAnvil.getSlot(1).set(soulBook);
					ItemStack soulWand = bookAnvil.getSlot(2).getItem();
					check(WandItem.isWand(soulWand) && net.minecraft.world.item.enchantment.EnchantmentHelper.getItemEnchantmentLevel(soulBind, soulWand) >= 1, "an anvil puts Soul Bind from a book onto a wand");
					bookAnvil.getSlot(0).set(ItemStack.EMPTY);
					bookAnvil.getSlot(1).set(ItemStack.EMPTY);
					anvil.getSlot(0).set(ItemStack.EMPTY);
					p.getInventory().setItem(p.getInventory().selected, mainBefore);
				}

				// Attack spells are paid for in Force mana.
				com.omnispell.spell.Spell attack = null;
				for (com.omnispell.spell.Spell known : PlayerStore.get(p).spells) if ("attack".equals(known.type)) attack = known;
				check(attack != null && com.omnispell.spell.Casting.manaCost(attack) == 4 + 3 * attack.tier, "an attack spell has a Force cost");
				ItemStack costWand = WandItem.create("oak", "nether_star");
				WandItem.setSpell(costWand, 0, attack);
				p.getInventory().setItem(6, costWand);
				var attackPool = com.omnispell.spell.Casting.poolOf(attack);
				PlayerStore.get(p).mana[attackPool.ordinal()] = 60;
				com.omnispell.spell.Casting.cast(p, costWand, 0);
				double left = PlayerStore.get(p).mana[attackPool.ordinal()];
				check(Math.abs(left - (60 - com.omnispell.spell.Casting.manaCost(attack))) < 0.01, "casting it spent " + (60 - left) + " " + attackPool.label + " mana");
				com.omnispell.spell.Spell probe = new com.omnispell.spell.Spell();
				probe.type = "attack";
				probe.code.element = "fire";
				boolean fireIsForce = com.omnispell.spell.Casting.poolOf(probe) == com.omnispell.player.ManaPool.FORCE;
				probe.code.element = "shadow";
				check(fireIsForce && com.omnispell.spell.Casting.poolOf(probe) == com.omnispell.player.ManaPool.SPIRIT, "fire attacks draw on Force and shadow attacks on Spirit");
				p.getInventory().setItem(6, ItemStack.EMPTY);

				// Villagers sell scrolls: the trades are in the game's trade lists.
				var librarianOne = net.minecraft.world.entity.npc.VillagerTrades.TRADES.get(net.minecraft.world.entity.npc.VillagerProfession.LIBRARIAN).get(1);
				var librarianFive = net.minecraft.world.entity.npc.VillagerTrades.TRADES.get(net.minecraft.world.entity.npc.VillagerProfession.LIBRARIAN).get(5);
				check(java.util.Arrays.stream(librarianOne).anyMatch(t -> t instanceof com.omnispell.world.Trades.Listing) && java.util.Arrays.stream(librarianFive).anyMatch(t -> t instanceof com.omnispell.world.Trades.Listing),
						"librarians have word scroll trades, from novice to master");

				// The Arcanist: a profession of its own, with scroll trades at every level.
				check(net.minecraft.core.registries.BuiltInRegistries.VILLAGER_PROFESSION.getKey(com.omnispell.world.Arcanist.ARCANIST) != null, "the Arcanist profession exists");
				var arcanistTrades = net.minecraft.world.entity.npc.VillagerTrades.TRADES.get(com.omnispell.world.Arcanist.ARCANIST);
				boolean allLevels = arcanistTrades != null;
				for (int lv = 1; lv <= 5 && allLevels; lv++) allLevels &= arcanistTrades.get(lv) != null && arcanistTrades.get(lv).length > 0;
				check(allLevels, "the Arcanist has trades for all five levels");
				var keeper = EntityType.VILLAGER.create(level);
				keeper.omni$snapTo(b.getX() + 4.5, b.getY(), b.getZ() - 6.5, 0f, 0f);
				keeper.setNoAi(true);
				level.addFreshEntity(keeper);
				keeper.setVillagerData(keeper.getVillagerData().setProfession(com.omnispell.world.Arcanist.ARCANIST));
				int offers = keeper.getOffers().size();
				boolean sellsScroll = keeper.getOffers().stream().anyMatch(o -> o.getResult().is(OmniItems.WORD_SCROLL) || o.getResult().is(OmniItems.ARCANE_POTION) || o.getResult().is(Items.EMERALD));
				check(offers >= 2 && sellsScroll, "a villager made an Arcanist has offers (" + offers + ")");
				System.out.println("[omnispell-test] arcanist offers: " + keeper.getOffers().stream().map(o -> o.getResult().getHoverName().getString() + " " + o.getResult().get(DataComponents.CUSTOM_DATA)).toList());
				keeper.discard();

				// The ruined Forest Gate: it builds, and its withered gate wakes only once mended with all three.
				BlockPos ruinGate = b.offset(-40, 0, 0);
				for (BlockPos pos : BlockPos.betweenClosed(ruinGate.offset(-6, -1, -6), ruinGate.offset(6, -1, 6))) level.setBlockAndUpdate(pos, net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState());
				for (BlockPos pos : BlockPos.betweenClosed(ruinGate.offset(-6, 0, -6), ruinGate.offset(6, 6, 6))) level.setBlockAndUpdate(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
				check(com.omnispell.world.PortalRuins.ForestGateRuin.INSTANCE.place(level, level.getChunkSource().getGenerator(), level.getRandom(), ruinGate), "a ruined Forest Gate builds");
				BlockPos withered = null;
				for (BlockPos pos : BlockPos.betweenClosed(ruinGate.offset(-6, -2, -6), ruinGate.offset(6, 4, 6))) if (level.getBlockState(pos).is(OmniItems.WITHERED_GATE)) withered = pos.immutable();
				check(withered != null, "the ruin holds a withered gate");
				var gateHit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(withered), net.minecraft.core.Direction.UP, withered, false);
				for (var mend : new net.minecraft.world.item.Item[]{Items.EMERALD, Items.ENDER_PEARL}) {
					p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, new ItemStack(mend));
					level.getBlockState(withered).useItemOn(p.getOffhandItem(), level, p, net.minecraft.world.InteractionHand.OFF_HAND, gateHit);
				}
				check(level.getBlockState(withered).is(OmniItems.WITHERED_GATE), "two of three is not enough to wake it");
				p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, new ItemStack(Items.GLOW_BERRIES));
				level.getBlockState(withered).useItemOn(p.getOffhandItem(), level, p, net.minecraft.world.InteractionHand.OFF_HAND, gateHit);
				check(level.getBlockState(withered).is(OmniItems.FOREST_GATE), "with emerald, pearl and glow berries it wakes as a Forest Gate");
				p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, ItemStack.EMPTY);
				boolean skyRealm = net.minecraft.core.registries.BuiltInRegistries.BLOCK.containsKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("aerialhell", "stellar_portal_frame_block"));
				BlockPos skyRuin = b.offset(-40, 0, 30);
				for (BlockPos pos : BlockPos.betweenClosed(skyRuin.offset(-6, -1, -6), skyRuin.offset(6, -1, 6))) level.setBlockAndUpdate(pos, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
				for (BlockPos pos : BlockPos.betweenClosed(skyRuin.offset(-6, 0, -6), skyRuin.offset(6, 8, 6))) level.setBlockAndUpdate(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
				boolean skyBuilt = com.omnispell.world.PortalRuins.SkyPortalRuin.INSTANCE.place(level, level.getChunkSource().getGenerator(), level.getRandom(), skyRuin);
				check(skyBuilt == skyRealm, "a ruined sky portal builds when the sky realm is installed, and only then (installed: " + skyRealm + ")");
				ruinSites[0] = ruinGate;
				ruinSites[1] = skyRuin;

				// The forest's ruin and nest build, and their chests hold what they should.
				BlockPos ruinAt = b.offset(0, 0, 30);
				for (BlockPos pos : BlockPos.betweenClosed(ruinAt.offset(-8, -1, -8), ruinAt.offset(24, -1, 8))) level.setBlockAndUpdate(pos, net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState());
				check(com.omnispell.world.ForestFeatures.Ruin.INSTANCE.place(level, level.getChunkSource().getGenerator(), level.getRandom(), ruinAt), "a forest ruin builds");
				check(com.omnispell.world.ForestFeatures.Nest.INSTANCE.place(level, level.getChunkSource().getGenerator(), level.getRandom(), ruinAt.offset(16, 0, 0)), "a familiar nest builds");
				int chests = 0, eggs = 0, pillars = 0;
				for (BlockPos pos : BlockPos.betweenClosed(ruinAt.offset(-8, -1, -8), ruinAt.offset(24, 8, 8))) {
					if (level.getBlockState(pos).is(OmniItems.FAEWOOD_LOG)) pillars++;
					if (level.getBlockEntity(pos) instanceof net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity box) {
						chests++;
						box.unpackLootTable(p);
						for (int i = 0; i < box.getContainerSize(); i++) if (com.omnispell.familiar.Familiars.isEgg(box.getItem(i))) eggs++;
					}
				}
				check(chests == 2 && pillars >= 12, "the ruin has its pillars and both have their boxes (" + chests + " boxes, " + pillars + " logs)");
				check(eggs >= 1, "the nest holds a familiar egg (" + eggs + ")");

				// Shift-click in the inventory sends a wand to the off hand, as it does a shield.
				p.getInventory().setItem(6, WandItem.create("birch", "flint"));
				p.inventoryMenu.quickMoveStack(p, 36 + 6);
				check(WandItem.isWand(p.getOffhandItem()), "shift-clicking a wand in the inventory puts it in the off hand");
				p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, ItemStack.EMPTY);
				p.getInventory().setItem(6, ItemStack.EMPTY);

				// Arcane Focus: 40% of a hit is paid in Barrier mana.
				PlayerStore.get(p).mana[com.omnispell.player.ManaPool.BARRIER.ordinal()] = 50;
				p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, new ItemStack(OmniItems.ARCANE_FOCUS));
				float hit = com.omnispell.spell.Modifiers.modifyIncoming(p, p.damageSources().generic(), 10f);
				check(Math.abs(hit - 6f) < 0.01f, "an Arcane Focus turns 40% of a hit into spent mana (10 became " + hit + ")");
				p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, ItemStack.EMPTY);
				for (BlockPos pos : BlockPos.betweenClosed(b.offset(-3, 0, -3), b.offset(-3, 4, 3))) level.setBlockAndUpdate(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
			});

			context.waitTicks(16);
			server.runOnServer(s -> {
				check(vortexed[0].getY() > site[0].getY() + 1.0, "the vortex lifts it off the ground (" + (vortexed[0].getY() - site[0].getY()) + " blocks up)");
				vortexed[0].discard();
			});
			// Sneak + right-click passes the wand to the other hand; a bolt with no mana left does nothing.
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				PlayerStore.get(p).mana[com.omnispell.player.ManaPool.FORCE.ordinal()] = 0;
				p.setXRot(-60f);
			});
			context.getInput().holdKey(options -> options.keyShift);
			context.waitTicks(5);
			context.getInput().pressKey(options -> options.keyUse);
			context.waitTicks(8);
			context.getInput().releaseKey(options -> options.keyShift);
			context.waitTicks(3);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				check(WandItem.isWand(p.getOffhandItem()) && p.getMainHandItem().isEmpty(), "sneak + right-click passes the wand to the off hand");
				ItemStack wand = p.getOffhandItem();
				p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, ItemStack.EMPTY);
				p.getInventory().setItem(4, wand);

				// Air-walk: hardened air underfoot for as long as Phase mana lasts.
				PlayerStore.get(p).mana[com.omnispell.player.ManaPool.PHASE.ordinal()] = 5;
				p.omni$teleportTo(((ServerLevel) p.level()), site[0].getX() + 0.5, site[0].getY() + 12, site[0].getZ() + 0.5, java.util.Set.of(), 0f, 0f, true);
			});
			context.waitTicks(9);
			server.runOnServer(s -> com.omnispell.player.AirWalk.toggle(player(s)));
			context.waitTicks(30);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				check(p.getY() > site[0].getY() + 5, "air-walking holds the caster up (height above ground " + (p.getY() - site[0].getY()) + ", walking " + com.omnispell.player.AirWalk.isWalking(p) + ", wand " + !WandItem.heldWand(p).isEmpty() + ", sneaking " + p.isShiftKeyDown() + ", phase " + PlayerStore.get(p).mana[com.omnispell.player.ManaPool.PHASE.ordinal()] + ", gamemode " + p.gameMode.getGameModeForPlayer() + ")");
				check(PlayerStore.get(p).mana[com.omnispell.player.ManaPool.PHASE.ordinal()] < 4, "air-walking drains Phase mana quickly");
			});
			context.waitTicks(100);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				check(p.getY() < site[0].getY() + 2, "when the mana is gone the caster comes down");
				p.setHealth(p.getMaxHealth());
			});
			context.getInput().pressKey(options -> options.keyHotbarSlots[3]);
			context.waitTicks(5);
			server.runCommand("execute as @a run omnispell essence 200");

			// ---- particles: one attack spell per element, at tiers 1 to 5
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel level = ((ServerLevel) p.level());
				ItemStack wand = p.getMainHandItem();
				for (int i = 0; i < 5; i++) WandItem.setSpell(wand, i, null);
				BlockPos feet = origin[0].offset(20, 0, 0);
				// Clear whatever earlier checks left standing on the firing line.
				for (BlockPos pos : BlockPos.betweenClosed(feet.offset(-3, 0, -2), feet.offset(3, 8, 10))) level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
				for (BlockPos pos : BlockPos.betweenClosed(feet.offset(-3, -1, -2), feet.offset(3, -1, 10))) level.setBlockAndUpdate(pos, Blocks.GRASS_BLOCK.defaultBlockState());
				p.omni$teleportTo(level, feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5, java.util.Set.of(), 0f, 5f, true);
				Zombie z = EntityType.ZOMBIE.create(level);
				z.omni$snapTo(feet.getX() + 0.5, feet.getY(), feet.getZ() + 7.5, 180f, 0f);
				z.setNoAi(true);
				z.setPersistenceRequired();
				z.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(500);
				z.setHealth(500);
				z.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
				level.addFreshEntity(z);
				zombie[0] = z;
			});
			String[] bases = {"Fire", "Nature", "Ice", "Light", "Shadow"};
			for (String base : bases) craftAndSave(context, server, "attack", "base:" + base);
			context.waitTicks(10);
			for (int i = 0; i < bases.length; i++) {
				cast(context, i);
				context.waitTicks(3);
				context.takeScreenshot("27-particles-tier" + (i + 1) + "-" + bases[i].toLowerCase());
				context.waitTicks(25);
			}
			check(server.computeOnServer(s -> zombie[0].getHealth()) < 500, "showcase spells hit their target");
			server.runOnServer(s -> {
				zombie[0].discard();
				ServerPlayer p = player(s);
				p.omni$teleportTo(((ServerLevel) p.level()), origin[0].getX() + 0.5, origin[0].getY(), origin[0].getZ() + 0.5, java.util.Set.of(), 0f, 0f, true);
				p.getInventory().setItem(3, ItemStack.EMPTY);
			});
			context.getInput().pressKey(options -> options.keyHotbarSlots[1]);
			context.waitTicks(5);

			// ---- potions: charge, liquid, ingredients, heat, bottle, drink, throw
			com.omnispell.alchemy.PotionGenerator.transport = request -> {
				boolean weapon = request.toString().contains("Void Shard");
				String code = weapon
						? "{\"type\":\"damage\",\"value\":30,\"duration\":0,\"element\":\"fire\",\"resist_type\":null,\"status\":\"none\",\"mana_type\":null}"
						: "{\"type\":\"heal\",\"value\":25,\"duration\":0,\"element\":\"nature\",\"resist_type\":null,\"status\":\"regen\",\"mana_type\":null}";
				String json = "{\"potion\":{\"name\":\"" + (weapon ? "Searing Vitriol" : "Meadow Restorative") + "\",\"description\":\"A test potion.\",\"effect\":\""
						+ (weapon ? "Deals 30 fire damage when thrown." : "Heals 25 HP.") + "\",\"tier\":3,\"type\":\"" + (weapon ? "offensive" : "healing") + "\",\"effect_code\":" + code + "}}";
				return CompletableFuture.completedFuture(WordBank.GSON.fromJson(json, JsonObject.class));
			};
			// Rare pulling and sinking effects: quicksand, vacuum, black hole.
			BlockPos[] pit = new BlockPos[1];
			net.minecraft.world.entity.animal.Cow[] sinker = new net.minecraft.world.entity.animal.Cow[2];
			double[] sinkY = new double[1];
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel level = ((ServerLevel) p.level());
				PlayerStore.get(p).essence = 500;
				PlayerStore.get(p).pending = null;
				com.omnispell.spell.SpellCrafting.craft(p, "exploration", java.util.List.of("base:Earth", "command:Open", "intention:Malice", "charge:Maxima (Amplify power)"));
				com.omnispell.spell.Spell quick = PlayerStore.get(p).pending;
				check(quick != null && "quicksand".equals(quick.toggle) && quick.description.contains("gravel"), "Earth + Open + Malice is quicksand: " + (quick == null ? "nothing" : quick.description));
				PlayerStore.get(p).pending = null;
				com.omnispell.spell.SpellCrafting.craft(p, "exploration", java.util.List.of("base:Silk", "command:Open", "intention:Malice", "charge:Maxima (Amplify power)"));
				com.omnispell.spell.Spell vac = PlayerStore.get(p).pending;
				check(vac != null && "vacuum".equals(vac.toggle), "Silk + Open + Malice is a vacuum (" + (vac == null ? "nothing" : vac.toggle) + ")");
				PlayerStore.get(p).pending = null;
				com.omnispell.spell.SpellCrafting.craft(p, "exploration", java.util.List.of("base:Void", "command:Sever", "intention:Malice"));
				com.omnispell.spell.Spell hole = PlayerStore.get(p).pending;
				check(hole != null && "black_hole".equals(hole.toggle), "Void + Sever + Malice opens a black hole (" + (hole == null ? "nothing" : hole.toggle) + ")");
				PlayerStore.get(p).pending = null;
				check(com.omnispell.spell.Rifts.forEntry("stone-launch-destruction") == null && com.omnispell.spell.Rifts.forEntry("stone-envelop-protection") == null,
						"and the common pairings are untouched (Earth + Sever + Malice still carves)");

				// An arena of dirt, then quicksand under a cow.
				BlockPos c0 = p.blockPosition().offset(0, 0, -30);
				pit[0] = c0;
				for (BlockPos pos : BlockPos.betweenClosed(c0.offset(-6, -2, -6), c0.offset(6, -1, 6))) level.setBlockAndUpdate(pos, Blocks.DIRT.defaultBlockState());
				for (BlockPos pos : BlockPos.betweenClosed(c0.offset(-6, 0, -6), c0.offset(6, 4, 6))) level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
				var cow = EntityType.COW.create(level);
				cow.omni$snapTo(c0.getX() + 0.5, c0.getY(), c0.getZ() + 0.5, 0f, 0f);
				cow.setNoAi(true);
				cow.setOnGround(true);
				level.addFreshEntity(cow);
				sinker[0] = cow;
				sinkY[0] = cow.getY();
				com.omnispell.spell.Cast qc = new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), quick);
				int turned = com.omnispell.spell.Rifts.gravel(level, c0.below(), 2, 120);
				int caught = com.omnispell.spell.Rifts.sinkArea(qc, Vec3.atBottomCenterOf(c0), 2, 60, "stone", Blocks.GRAVEL.defaultBlockState());
				check(turned >= 9 && level.getBlockState(c0.below()).is(Blocks.GRAVEL) && caught == 1, "quicksand turns " + turned + " blocks of ground to gravel and catches the cow (" + caught + ")");
				// A black hole beside a second cow.
				var cow2 = EntityType.COW.create(level);
				cow2.omni$snapTo(c0.getX() + 5.5, c0.getY(), c0.getZ() + 0.5, 0f, 0f);
				level.addFreshEntity(cow2);
				sinker[1] = cow2;
				com.omnispell.spell.Rifts.blackHole(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), hole), Vec3.atBottomCenterOf(c0.offset(1, 0, 0)), 2, 1.0, 1.0, 0x8020C0);
				// A vacuum beside a third creature, well away from the hole.
				var gasp = EntityType.PIG.create(level);
				gasp.omni$snapTo(c0.getX() - 20.5, c0.getY() + 1, c0.getZ() + 0.5, 0f, 0f);
				level.addFreshEntity(gasp);
				int airBefore = gasp.getAirSupply();
				com.omnispell.spell.Rifts.vacuum(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), vac), new Vec3(c0.getX() - 16.5, c0.getY(), c0.getZ() + 0.5), 2, 1.0);
				check(gasp.getAirSupply() < airBefore - 100 && gasp.getDeltaMovement().x > 0.2, "a vacuum pulls a pig toward its heart and leaves it gasping (air " + airBefore + " to " + gasp.getAirSupply() + ")");
				gasp.discard();
			});
			context.waitTicks(25);
			server.runOnServer(s -> {
				check(sinker[0].isAlive() && sinker[0].getY() < sinkY[0] - 0.4, "the cow sinks into the quicksand (down " + String.format("%.2f", sinkY[0] - sinker[0].getY()) + ")");
				double d = sinker[1].position().distanceTo(Vec3.atBottomCenterOf(pit[0].offset(1, 0, 0)));
				check(d < 3.5, "the black hole drags the other cow in (" + String.format("%.1f", d) + " blocks from its heart)");
			});
			context.waitTicks(110);
			server.runOnServer(s -> {
				ServerLevel level = ((ServerLevel) player(s).level());
				check(!sinker[0].isAlive() || sinker[0].getY() >= sinkY[0] - 0.1, "the ground lets the cow go again");
				check(level.getBlockState(pit[0].below()).is(Blocks.DIRT), "and the gravel turns back to dirt");
				for (var cow : sinker) if (cow.isAlive()) cow.discard();
			});
			// Great workings: every one is cast for real beside a cow, which must come to harm.
			String[][] wonders = {
					{"inferno", "base:Fire", "command:Envelop"}, {"sky_beam", "base:Light", "command:Summon"}, {"meteor", "base:Fire", "command:Release"},
					{"solar_flare", "base:Light", "command:Agitate"}, {"geyser", "base:Water", "command:Summon"}, {"tidal_wave", "base:Water", "command:Grow"},
					{"ice_spikes", "base:Ice", "command:Grow"}, {"blizzard", "base:Ice", "command:Envelop"}, {"earthquake", "base:Earth", "command:Agitate"},
					{"bloodletting", "base:Blood", "command:Bind"}, {"tendrils", "base:Shadow", "command:Grow"}, {"chain_lightning", "base:Thunder", "command:Release"}};
			net.minecraft.world.entity.animal.Cow[] marks = new net.minecraft.world.entity.animal.Cow[wonders.length];
			Vec3[] homeAt = new Vec3[1];
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel level = ((ServerLevel) p.level());
				BlockPos home = p.blockPosition();
				homeAt[0] = p.position();
				// Which spells carry which: the table, the tier gate and the book.
				com.omnispell.spell.Spell low = new com.omnispell.spell.Spell();
				low.type = "exploration";
				low.words.addAll(java.util.List.of("base:Fire", "command:Grow", "intention:Malice"));
				low.tier = 2;
				com.omnispell.spell.Spell high = new com.omnispell.spell.Spell();
				high.type = "exploration";
				high.words.addAll(low.words);
				high.tier = 3;
				check(com.omnispell.spell.Wonders.extras(low).isEmpty() && com.omnispell.spell.Wonders.describeExtras(low).contains("tier 3")
						&& com.omnispell.spell.Wonders.extras(high).contains("inferno"), "Fire + Grow + Malice gains an inferno from tier 3, and the book says so below it");
				com.omnispell.spell.Spell common = new com.omnispell.spell.Spell();
				common.type = "exploration";
				common.words.addAll(java.util.List.of("base:Earth", "command:Sever", "intention:Malice"));
				common.tier = 5;
				check(com.omnispell.spell.Wonders.extras(common).isEmpty(), "a plain tunnel spell carries no extra working, even at tier 5");
				for (int i = 0; i < wonders.length; i++) {
					BlockPos spot = home.offset(-24 + (i % 4) * 16, 0, 50 + (i / 4) * 16);
					for (BlockPos pos : BlockPos.betweenClosed(spot.offset(-6, -1, -6), spot.offset(6, -1, 6))) level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
					for (BlockPos pos : BlockPos.betweenClosed(spot.offset(-6, 0, -6), spot.offset(6, 6, 6))) level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
					p.omni$teleportTo(level, spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, java.util.Set.of(), 0f, 0f, true);
					var cow = EntityType.COW.create(level);
					cow.omni$snapTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 4.5, 0f, 0f);
					cow.setNoAi(true);
					cow.setOnGround(true);
					level.addFreshEntity(cow);
					marks[i] = cow;
					p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, cow.getBoundingBox().getCenter());
					com.omnispell.spell.Spell sp = new com.omnispell.spell.Spell();
					sp.type = "exploration";
					sp.words.addAll(java.util.List.of(wonders[i][1], wonders[i][2], "intention:Malice"));
					sp.tier = 5;
					sp.element = com.omnispell.data.WordBank.word(wonders[i][1]).explore;
					com.omnispell.spell.Cast wc = new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), sp);
					check(com.omnispell.spell.Wonders.cast(wc, wonders[i][0]), wonders[i][0] + " is cast (cow removed " + cow.isRemoved() + " " + cow.getRemovalReason()
							+ ", cow at " + cow.position() + ", player at " + p.position() + ", entities near " + level.getEntities(p, p.getBoundingBox().inflate(8)) + ")");
				}
			});
			context.waitTicks(50);
			server.runOnServer(s -> {
				for (int i = 0; i < wonders.length; i++) {
					var cow = marks[i];
					boolean killed = cow.isRemoved() && cow.getRemovalReason() == net.minecraft.world.entity.Entity.RemovalReason.KILLED;
					boolean harmed = killed || (!cow.isRemoved() && (cow.getHealth() < cow.getMaxHealth() || cow.hasEffect(MobEffects.BLINDNESS)));
					check(harmed, wonders[i][0] + " reached the cow (health " + cow.getHealth() + (killed ? ", killed" : cow.isRemoved() ? ", unloaded" : "") + ")");
					if (cow.isAlive()) cow.discard();
				}
				ServerPlayer p = player(s);
				p.omni$teleportTo(((ServerLevel) p.level()), homeAt[0].x, homeAt[0].y, homeAt[0].z, java.util.Set.of(), 0f, 0f, true);
			});
			context.waitTicks(5);
			BlockPos[] vat = new BlockPos[1];
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel level = ((ServerLevel) p.level());
				vat[0] = p.blockPosition().offset(-3, 0, 2);
				level.setBlockAndUpdate(vat[0], OmniItems.ALCHEMY_CAULDRON.defaultBlockState());
				level.setBlockAndUpdate(vat[0].below(), Blocks.MAGMA_BLOCK.defaultBlockState());
				check("high".equals(com.omnispell.alchemy.AlchemyCauldronBlock.heat(level, vat[0])), "magma under a cauldron is high heat");
			});
			java.util.function.BiConsumer<net.minecraft.world.item.Item, Integer> pour = (item, count) -> server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ItemStack held = new ItemStack(item, count);
				p.setItemInHand(InteractionHand.OFF_HAND, held);
				BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(vat[0]), Direction.UP, vat[0], false);
				p.level().getBlockState(vat[0]).useItemOn(held, p.level(), p, InteractionHand.OFF_HAND, hit);
			});
			pour.accept(Items.BLAZE_POWDER, 1);
			pour.accept(Items.HONEY_BOTTLE, 1);
			pour.accept(Items.POPPY, 1);
			pour.accept(Items.GLISTERING_MELON_SLICE, 1);
			pour.accept(Items.LAPIS_LAZULI, 1);
			context.waitTicks(5);
			context.getInput().lookAt(vat[0]);
			context.waitTicks(5);
			context.takeScreenshot("28-alchemy-cauldron");
			pour.accept(Items.GLASS_BOTTLE, 3);
			server.waitFor(s -> com.omnispell.alchemy.Vats.at(((ServerLevel) player(s).level()), vat[0]).servings > 0, 200);
			pour.accept(Items.GLASS_BOTTLE, 3);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ItemStack potion = ItemStack.EMPTY;
				for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (p.getInventory().getItem(i).is(OmniItems.BREW)) potion = p.getInventory().getItem(i);
				check(!potion.isEmpty(), "a glass bottle draws a potion from the cauldron");
				com.omnispell.alchemy.Brew brew = com.omnispell.alchemy.BrewItem.read(potion);
				check(brew != null && brew.name.equals("Meadow Restorative") && !brew.splash, "the potioneer's reply was read (" + brew.name + ")");
				check(com.omnispell.alchemy.Vats.at(((ServerLevel) p.level()), vat[0]).servings == 2, "a brew fills three bottles (two left)");
				p.setHealth(6f);
				p.setItemInHand(InteractionHand.MAIN_HAND, potion.copyWithCount(1));
				potion.getItem().use(p.level(), p, InteractionHand.MAIN_HAND);
				check(p.getHealth() >= 15.5f, "drinking the healing potion healed 10 health (now " + p.getHealth() + ")");
			});
			// sludge: a liquid and nothing but lapis
			java.util.function.Consumer<String> emptyVat = why -> server.runOnServer(s -> {
				ServerPlayer p = player(s);
				com.omnispell.alchemy.Vats.Vat v = com.omnispell.alchemy.Vats.at(((ServerLevel) p.level()), vat[0]);
				v.base = null;
				v.items.clear();
				v.servings = 0;
				v.charges = 8;
				for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (p.getInventory().getItem(i).is(OmniItems.BREW)) p.getInventory().setItem(i, ItemStack.EMPTY);
			});
			emptyVat.accept("sludge");
			pour.accept(Items.MILK_BUCKET, 1);
			pour.accept(Items.LAPIS_LAZULI, 1);
			pour.accept(Items.LAPIS_LAZULI, 1);
			pour.accept(Items.GLASS_BOTTLE, 3);
			pour.accept(Items.GLASS_BOTTLE, 3);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ItemStack potion = ItemStack.EMPTY;
				for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (p.getInventory().getItem(i).is(OmniItems.BREW)) potion = p.getInventory().getItem(i);
				com.omnispell.alchemy.Brew brew = potion.isEmpty() ? null : com.omnispell.alchemy.BrewItem.read(potion);
				check(brew != null && brew.name.equals("Sludge"), "milk and nothing but lapis makes sludge");
			});
			// boiling over: lava, potent mismatched ingredients, flora with fauna, no honeycomb
			emptyVat.accept("volatile");
			pour.accept(Items.LAVA_BUCKET, 1);
			pour.accept(Items.WITHER_ROSE, 1);
			pour.accept(Items.GHAST_TEAR, 1);
			pour.accept(Items.ECHO_SHARD, 1);
			server.runOnServer(s -> player(s).setHealth(20f));
			pour.accept(Items.GLASS_BOTTLE, 3);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				com.omnispell.alchemy.Vats.Vat v = com.omnispell.alchemy.Vats.at(((ServerLevel) p.level()), vat[0]);
				check(v.base == null && v.servings == 0, "a volatile brew with no harmonizer boils over and is lost");
				check(p.getHealth() < 20f, "boiling over burns the brewer (" + p.getHealth() + ")");
				p.setHealth(20f);
				p.clearFire();
			});
			// the same brew with honeycomb holds together
			emptyVat.accept("harmonized");
			pour.accept(Items.LAVA_BUCKET, 1);
			pour.accept(Items.WITHER_ROSE, 1);
			pour.accept(Items.GHAST_TEAR, 1);
			pour.accept(Items.ECHO_SHARD, 1);
			pour.accept(Items.HONEYCOMB, 1);
			pour.accept(Items.GLASS_BOTTLE, 3);
			server.waitFor(s -> com.omnispell.alchemy.Vats.at(((ServerLevel) player(s).level()), vat[0]).servings > 0, 200);
			check(server.computeOnServer(s -> com.omnispell.alchemy.Vats.at(((ServerLevel) player(s).level()), vat[0]).servings) == 3, "honeycomb steadies the same brew");

			// a weaponized brew is thrown
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				com.omnispell.alchemy.Vats.Vat v = com.omnispell.alchemy.Vats.at(((ServerLevel) p.level()), vat[0]);
				v.base = null;
				v.items.clear();
				v.servings = 0;
				for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (p.getInventory().getItem(i).is(OmniItems.BREW)) p.getInventory().setItem(i, ItemStack.EMPTY);
			});
			pour.accept(Items.LAVA_BUCKET, 1);
			pour.accept(Items.BLAZE_ROD, 1);
			pour.accept(Items.FERMENTED_SPIDER_EYE, 1);
			pour.accept(Items.GLASS_BOTTLE, 3);
			server.waitFor(s -> com.omnispell.alchemy.Vats.at(((ServerLevel) player(s).level()), vat[0]).servings > 0, 200);
			pour.accept(Items.GLASS_BOTTLE, 3);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel level = ((ServerLevel) p.level());
				ItemStack potion = ItemStack.EMPTY;
				for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (p.getInventory().getItem(i).is(OmniItems.BREW)) potion = p.getInventory().getItem(i);
				com.omnispell.alchemy.Brew brew = com.omnispell.alchemy.BrewItem.read(potion);
				check(brew != null && brew.splash, "a weaponized brew is a potion for throwing");
				Zombie z = EntityType.ZOMBIE.create(level);
				BlockPos feet = p.blockPosition();
				p.omni$teleportTo(level, feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5, java.util.Set.of(), 0f, 0f, true);
				z.omni$snapTo(feet.getX() + 0.5, feet.getY(), feet.getZ() + 5.5, 180f, 0f);
				z.setNoAi(true);
				z.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
				level.addFreshEntity(z);
				zombie[0] = z;
				p.setItemInHand(InteractionHand.MAIN_HAND, potion.copyWithCount(1));
			});
			context.waitTicks(10);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				p.getMainHandItem().getItem().use(p.level(), p, InteractionHand.MAIN_HAND);
				check(zombie[0].getHealth() < 20f, "the thrown potion hurt its target (" + zombie[0].getHealth() + ")");
				// Each brew comes out a colour of its own: the one its name speaks of, or its kind's colour turned by the recipe.
				com.omnispell.alchemy.Brew bCrimson = new com.omnispell.alchemy.Brew();
				bCrimson.name = "Crimson Draught";
				bCrimson.codeType = "heal";
				bCrimson.colour("a");
				com.omnispell.alchemy.Brew bOne = new com.omnispell.alchemy.Brew(), bTwo = new com.omnispell.alchemy.Brew();
				bOne.name = bTwo.name = "Bitter Tonic";
				bOne.codeType = bTwo.codeType = "damage";
				bOne.colour("water|nettle|bone");
				bTwo.colour("lava|ash|ember");
				check(bCrimson.color() == 0xE0283C && bOne.color() != bTwo.color() && bOne.color() != 0, "brews take a colour of their own (" + Integer.toHexString(bOne.color()) + " vs " + Integer.toHexString(bTwo.color()) + ")");
				zombie[0].discard();
				p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
			});
			context.getInput().pressKey(options -> options.keyHotbarSlots[1]);
			server.runOnServer(s -> player(s).getInventory().setItem(1, WandItem.create("oak", "diamond")));
			context.waitTicks(5);

			// ---- arcane well: wait for the surge, then draw
			BlockPos[] well = new BlockPos[1];
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				well[0] = p.blockPosition().offset(2, 0, 0);
				p.level().setBlockAndUpdate(well[0], OmniItems.ARCANE_WELL.defaultBlockState());
				PlayerStore.get(p).essence = 50;
			});
			Runnable useWell = () -> server.runOnServer(s -> {
				ServerPlayer p = player(s);
				BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(well[0]), Direction.UP, well[0], false);
				p.level().getBlockState(well[0]).useWithoutItem(p.level(), p, hit);
			});
			useWell.run();
			server.waitFor(s -> ArcaneWellBlock.surging(player(s)), 200);
			useWell.run();
			check(server.computeOnServer(s -> PlayerStore.get(player(s)).essence) == 60, "catching the surge gave 10 essence");
			useWell.run(); // far too early: must not give essence
			check(server.computeOnServer(s -> PlayerStore.get(player(s)).essence) == 60, "using the well too early gives nothing");
			context.takeScreenshot("24-well");

			// ---- waypoints: a crafted pair bonds, links, teleports, recolours and comes back when broken
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				p.getInventory().setItem(4, new ItemStack(OmniItems.WAYPOINT_ITEM, 2)); // as it comes out of the crafting grid
			});
			context.waitTicks(5);
			BlockPos[] ends = new BlockPos[2];
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel level = ((ServerLevel) p.level());
				ItemStack pair = p.getInventory().getItem(4);
				String id = com.omnispell.waypoint.WaypointItem.pairId(pair);
				check(!id.isEmpty() && pair.getCount() == 2, "a crafted pair of waypoints bonds in the inventory");
				check(PlayerStore.get(p).waypointPairs == 2, "second pair for this player (count " + PlayerStore.get(p).waypointPairs + ")");
				ends[0] = p.blockPosition().offset(3, 0, 3);
				ends[1] = p.blockPosition().offset(40, 0, 3);
				for (BlockPos end : ends) {
					level.setBlockAndUpdate(end, OmniItems.WAYPOINT.defaultBlockState().setValue(com.omnispell.waypoint.WaypointBlock.COLOR, 1));
					check(com.omnispell.waypoint.Waypoints.place(level, end, id, 1, ""), "waypoint end registered");
				}
				p.getInventory().setItem(4, ItemStack.EMPTY);
				PlayerStore.get(p).mana[ManaPool.PHASE.ordinal()] = 5;
				BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(ends[0]), Direction.UP, ends[0], false);
				level.getBlockState(ends[0]).useWithoutItem(level, p, hit);
			});
			context.waitTicks(10);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				check(p.blockPosition().closerThan(ends[1].above(), 2), "using a waypoint travels to its partner (now at " + p.blockPosition() + ")");
				check(PlayerStore.get(p).mana[ManaPool.PHASE.ordinal()] < 4.5, "travel spent Phase mana");
				String id = com.omnispell.waypoint.Waypoints.pairAt(((ServerLevel) p.level()), ends[1]);
				com.omnispell.waypoint.Waypoints.edit(s, id, "Home", 10);
				check(p.level().getBlockState(ends[0]).getValue(com.omnispell.waypoint.WaypointBlock.COLOR) == 10
						&& p.level().getBlockState(ends[1]).getValue(com.omnispell.waypoint.WaypointBlock.COLOR) == 10, "recolouring one end recolours both");
			});
			// a second pair of the same colour: set B, and one loop through all four
			BlockPos[] loop = {ends[0], ends[1], ends[0].offset(0, 0, 12), ends[0].offset(20, 0, 12)};
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel level = ((ServerLevel) p.level());
				ItemStack fresh = com.omnispell.waypoint.WaypointItem.newPair(p);
				String id = com.omnispell.waypoint.WaypointItem.pairId(fresh);
				int given = com.omnispell.waypoint.Waypoints.pair(s, id).color;
				check(given != 10 && com.omnispell.waypoint.Waypoints.sets(s, given).isEmpty(), "a new pair is given a colour no other pair has (" + given + ")");
				check(com.omnispell.waypoint.Waypoints.taken(s, id).get(10).equals(List.of("Home")), "the recolour screen is told which colours are taken, and by whom");
				for (int i = 2; i < 4; i++) {
					level.setBlockAndUpdate(loop[i], OmniItems.WAYPOINT.defaultBlockState());
					com.omnispell.waypoint.Waypoints.place(level, loop[i], id, given, "");
				}
				check(com.omnispell.waypoint.Waypoints.onward(level, loop[2]).size() == 1, "of its own colour, it goes only to its partner");
				com.omnispell.waypoint.Waypoints.edit(s, id, "", 10);
				check(com.omnispell.waypoint.Waypoints.label(s, id).equals("Blue B"), "recoloured to a taken colour it is set B (" + com.omnispell.waypoint.Waypoints.label(s, id) + ")");
				check(com.omnispell.waypoint.Waypoints.label(s, com.omnispell.waypoint.Waypoints.pairAt(level, loop[0])).equals("Blue A"), "and the pair that had it is set A");
				PlayerStore.get(p).mana[ManaPool.PHASE.ordinal()] = 5;
			});
			for (int i = 0; i < 5; i++) {
				int from = i % 4, to = (i + 1) % 4;
				server.runOnServer(s -> {
					ServerPlayer p = player(s);
					PlayerStore.get(p).mana[ManaPool.PHASE.ordinal()] = 5;
					p.level().getBlockState(loop[from]).useWithoutItem(p.level(), p, new BlockHitResult(Vec3.atCenterOf(loop[from]), Direction.UP, loop[from], false));
					check(p.blockPosition().closerThan(loop[to].above(), 2), "the four waypoints are one loop: " + (from + 1) + " goes to " + (to + 1));
				});
				context.waitTicks(4);
			}
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel level = ((ServerLevel) p.level());
				// a stop across worlds is passed over without a pearl
				String b = com.omnispell.waypoint.Waypoints.pairAt(level, loop[2]);
				var pair = com.omnispell.waypoint.Waypoints.pair(s, b);
				String was = pair.ends.get(0).dimension;
				pair.ends.get(0).dimension = "minecraft:the_nether";
				boolean hadPearl = p.getInventory().hasAnyMatching(st -> st.is(Items.ENDER_PEARL));
				PlayerStore.get(p).mana[ManaPool.PHASE.ordinal()] = 5;
				if (!hadPearl && !p.getAbilities().instabuild) {
					level.getBlockState(loop[1]).useWithoutItem(level, p, new BlockHitResult(Vec3.atCenterOf(loop[1]), Direction.UP, loop[1], false));
					check(p.blockPosition().closerThan(loop[3].above(), 2), "without an ender pearl, a waypoint in another world is passed over");
				}
				pair.ends.get(0).dimension = was;
				for (int i = 2; i < 4; i++) {
					com.omnispell.waypoint.Waypoints.remove(level, loop[i]);
					level.removeBlock(loop[i], false);
				}
				check(com.omnispell.waypoint.Waypoints.onward(level, loop[1]).size() == 1, "with set B gone, the first pair goes back and forth as before");
				p.teleportTo(ends[1].getX() + 0.5, ends[1].getY() + 1, ends[1].getZ() + 0.5);
				System.out.println("[omnispell-test] pearl check " + (hadPearl || p.getAbilities().instabuild ? "skipped" : "done"));
			});
			context.getInput().lookAt(ends[1]);
			context.waitTicks(10);
			context.takeScreenshot("25-waypoint");
			context.runOnClient(c -> c.setScreen(new com.omnispell.client.WaypointScreen("test", "Home", 10, "[]")));
			context.waitTicks(5);
			context.takeScreenshot("26-waypoint-screen");
			context.runOnClient(c -> c.setScreen(null));

			// ---- charms: a gem only takes a charm beside a runic bookshelf, and an anvil sets it into armor
			server.runCommand("xp set @a 60 levels");
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel level = ((ServerLevel) p.level());
				BlockPos table = p.blockPosition().offset(6, 0, -6);
				for (BlockPos clear : BlockPos.betweenClosed(table.offset(-2, 0, -2), table.offset(2, 2, 2))) level.setBlockAndUpdate(clear, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
				level.setBlockAndUpdate(table, net.minecraft.world.level.block.Blocks.ENCHANTING_TABLE.defaultBlockState());
				var access = net.minecraft.world.inventory.ContainerLevelAccess.create(level, table);
				var menu = new net.minecraft.world.inventory.EnchantmentMenu(90, p.getInventory(), access);
				menu.getSlot(1).set(new ItemStack(Items.LAPIS_LAZULI, 16));
				menu.getSlot(0).set(new ItemStack(Items.DIAMOND));
				check(menu.costs[0] == 0 && menu.costs[2] == 0, "without a runic bookshelf the table offers a gem nothing");
				menu.getSlot(0).set(ItemStack.EMPTY);
				for (int dx = -2; dx <= 2; dx++) {
					level.setBlockAndUpdate(table.offset(dx, 0, -2), net.minecraft.world.level.block.Blocks.BOOKSHELF.defaultBlockState());
					level.setBlockAndUpdate(table.offset(dx, 1, -2), net.minecraft.world.level.block.Blocks.BOOKSHELF.defaultBlockState());
					level.setBlockAndUpdate(table.offset(dx, 0, 2), net.minecraft.world.level.block.Blocks.BOOKSHELF.defaultBlockState());
				}
				level.setBlockAndUpdate(table.offset(2, 0, 0), com.omnispell.item.OmniItems.RUNIC_BOOKSHELF.defaultBlockState());
				int doubles = 0;
				ItemStack charmed = ItemStack.EMPTY;
				for (int n = 0; n < 12; n++) {
					menu.getSlot(1).set(new ItemStack(Items.LAPIS_LAZULI, 16));
					p.setExperienceLevels(60);
					menu.getSlot(0).set(new ItemStack(Items.DIAMOND));
					check(menu.costs[2] > 0, "with a runic bookshelf the table offers the gem a charm (cost " + menu.costs[2] + ")");
					check(menu.clickMenuButton(p, 2), "the charm can be taken (levels " + p.experienceLevel + ", cost " + menu.costs[2] + ", lapis " + menu.getSlot(1).getItem() + ", clue " + menu.enchantClue[2] + ")");
					charmed = menu.getSlot(0).getItem().copy();
					var charms = com.omnispell.charm.Charms.charmsOn(charmed);
					check(!charms.isEmpty(), "the diamond came out charmed: " + charms);
					if (charms.size() > 1) doubles++;
					menu.getSlot(0).set(ItemStack.EMPTY);
				}
				check(doubles >= 2, "diamonds often take more than one charm (" + doubles + " of 12 did)");
				menu.getSlot(0).set(new ItemStack(Items.IRON_PICKAXE));
				check(menu.costs[2] > 0, "ordinary enchanting still works beside a runic bookshelf");
				menu.getSlot(0).set(ItemStack.EMPTY);
				menu.getSlot(1).set(ItemStack.EMPTY);

				var anvil = new net.minecraft.world.inventory.AnvilMenu(91, p.getInventory(), access);
				anvil.getSlot(0).set(new ItemStack(Items.IRON_CHESTPLATE));
				anvil.getSlot(1).set(charmed);
				ItemStack worn = anvil.getSlot(2).getItem().copy();
				check(com.omnispell.charm.Charms.stored(worn).size() == 1 && anvil.getCost() > 0, "the anvil sets the charm into armor (cost " + anvil.getCost() + ")");
				check(com.omnispell.charm.Charms.slots(worn) == 1, "plain armor has one charm slot");
				anvil.getSlot(0).set(ItemStack.EMPTY);
				anvil.getSlot(1).set(ItemStack.EMPTY);

				// A known charm, to check its effect: Vigor II is two more hearts.
				ItemStack vigorGem = new ItemStack(Items.EMERALD);
				var vigor = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
						.get(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ENCHANTMENT, com.omnispell.Omnispell.id("vigor")));
				check(vigor.isPresent(), "charm enchantments are registered");
				vigorGem.enchant(vigor.get(), 2);
				ItemStack helmet = com.omnispell.charm.Charms.merge(new ItemStack(Items.IRON_HELMET), vigorGem);
				ItemStack second = com.omnispell.charm.Charms.merge(helmet, charmed);
				check(com.omnispell.charm.Charms.stored(second).size() == 1, "a full piece pushes out its oldest charm");
				p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, helmet);
				com.omnispell.charm.Charms.everySecond(p);
				check(p.getMaxHealth() == 24.0f, "Vigor II gives two more hearts (max health " + p.getMaxHealth() + ")");
				p.getInventory().setItem(7, worn);
			});
			context.waitTicks(30);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, ItemStack.EMPTY);
				com.omnispell.charm.Charms.everySecond(p);
				check(p.getMaxHealth() == 20.0f, "taking the armor off takes the charm away");
			});

			// ---- familiars: an egg's leanings, soaking, hatching, fighting and pocketing
			Zombie[] prey = new Zombie[1];
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel level = ((ServerLevel) p.level());
				var F = com.omnispell.familiar.Familiars.Stat.POWER;
				ItemStack egg = com.omnispell.familiar.Familiars.egg("phoenix", F, com.omnispell.familiar.Familiars.Stat.SPIRIT);
				check(egg.getHoverName().getString().equals("Strong Phoenix Egg"), "egg is named for its leaning: " + egg.getHoverName().getString());
				check(java.util.Arrays.equals(com.omnispell.familiar.Familiars.eggStats(egg), new int[]{4, 1, 1, 4}), "egg stats " + java.util.Arrays.toString(com.omnispell.familiar.Familiars.eggStats(egg)));
				check(java.util.Arrays.equals(com.omnispell.familiar.Familiars.hatchStats(egg), new int[]{14, 1, 1, 10}), "an unsoaked egg splits 60/40: " + java.util.Arrays.toString(com.omnispell.familiar.Familiars.hatchStats(egg)));
				check(com.omnispell.familiar.Familiars.egg("griffin", null, null).getHoverName().getString().equals("Blank Griffin Egg"), "blank eggs are named blank");
				boolean[] changed = {false};
				com.omnispell.familiar.Familiars.soak(egg, com.omnispell.familiar.Familiars.Stat.VITALITY, 1000, changed);
				check(changed[0] && com.omnispell.familiar.Familiars.eggStats(egg)[1] == 3, "a soak adds two to its stat");
				changed[0] = false;
				com.omnispell.familiar.Familiars.soak(egg, com.omnispell.familiar.Familiars.Stat.VITALITY, 2000, changed);
				check(!changed[0], "the shell needs time between soaks");
				com.omnispell.familiar.Familiars.soak(egg, com.omnispell.familiar.Familiars.Stat.POWER, 8000, changed);
				check(changed[0], "after five minutes it soaks again");
				int[] hatch = com.omnispell.familiar.Familiars.hatchStats(egg);
				check(java.util.Arrays.equals(hatch, new int[]{18, 3, 1, 4}), "a soaked egg puts the rest into its highest stat: " + java.util.Arrays.toString(hatch));

				BlockPos feet = p.blockPosition();
				var mob = com.omnispell.familiar.Familiars.release(p, com.omnispell.familiar.Familiars.SPECIES.get("phoenix"), hatch, "", net.minecraft.world.phys.Vec3.atBottomCenterOf(feet.offset(1, 0, 1)));
				check(mob != null && com.omnispell.familiar.Familiars.familiarOf(p) == mob, "the familiar hatched as " + (mob == null ? "nothing" : net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType())));
				check(mob.getMaxHealth() == 25.0f, "Vitality 3 gives 25 health (has " + mob.getMaxHealth() + ")");
				check(com.omnispell.familiar.Familiars.spiritPercent(p) == 6.0, "Spirit 4 refills mana 6% faster");
				Zombie z = EntityType.ZOMBIE.create(level);
				z.omni$snapTo(feet.getX() + 0.5, feet.getY(), feet.getZ() + 4.5, 180f, 0f);
				z.setNoAi(true);
				z.setPersistenceRequired();
				z.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
				level.addFreshEntity(z);
				p.setLastHurtMob(z);
				prey[0] = z;
			});
			context.waitTicks(100);
			context.takeScreenshot("27-familiar");
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				check(!prey[0].isAlive() || prey[0].getHealth() < prey[0].getMaxHealth(), "the familiar fought what its owner fought (zombie health " + prey[0].getHealth() + ")");
				prey[0].discard();
				var mob = com.omnispell.familiar.Familiars.familiarOf(p);
				check(mob != null && mob.isAlive(), "the familiar is still with its owner");
				float healthBefore = mob.getHealth();
				mob.omni$hurtServer(((ServerLevel) p.level()), p.damageSources().playerAttack(p), 5f);
				check(mob.getHealth() == healthBefore, "its owner cannot hurt it");
				com.omnispell.familiar.Familiars.pocket(p, mob, 0);
				boolean carried = false;
				for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
					ItemStack stack = p.getInventory().getItem(i);
					if (stack.is(com.omnispell.item.OmniItems.FAMILIAR)) {
						carried = java.util.Arrays.equals(com.omnispell.familiar.Familiars.pocketStats(stack), new int[]{18, 3, 1, 4});
						p.getInventory().setItem(i, ItemStack.EMPTY);
					}
				}
				check(carried && com.omnispell.familiar.Familiars.familiarOf(p) == null, "the familiar goes into a pocket with its stats intact");
				p.getInventory().setItem(7, ItemStack.EMPTY);
			});
			// Every kind of familiar, side by side, in its own body and skin.
			java.util.List<net.minecraft.world.entity.Entity> parade = new java.util.ArrayList<>();
			server.runCommand("time set noon");
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel level = ((ServerLevel) p.level());
				BlockPos b = site[0];
				int n = 0;
				for (var species : com.omnispell.familiar.Familiars.SPECIES.values()) {
					var body = com.omnispell.familiar.Familiars.TYPE.create(level);
					check(body != null, "a " + species.name() + " body can be made");
					body.setSpecies(species.id());
					body.setNoAi(true);
					body.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.SCALE).setBaseValue(species.scale());
					body.omni$snapTo(b.getX() - 6.5 + n * 1.9, b.getY(), b.getZ() - 7.5, 20f, 0f);
					body.setYBodyRot(20f);
					body.setYHeadRot(20f);
					level.addFreshEntity(body);
					parade.add(body);
					n++;
				}
				p.omni$teleportTo(level, b.getX() + 0.5, b.getY(), b.getZ() - 1.5, java.util.Set.of(), 180f, 12f, true);
			});
			server.runOnServer(s -> player(s).omni$teleportTo(((ServerLevel) player(s).level()), ruinSites[0].getX() + 6.5, ruinSites[0].getY() + 4, ruinSites[0].getZ() + 6.5, java.util.Set.of(), 135f, 25f, true));
			context.waitTicks(30);
			context.takeScreenshot("29c-forest-gate-ruin");
			server.runOnServer(s -> player(s).omni$teleportTo(((ServerLevel) player(s).level()), ruinSites[1].getX() + 7.5, ruinSites[1].getY() + 3, ruinSites[1].getZ() + 0.5, java.util.Set.of(), 90f, 15f, true));
			context.waitTicks(30);
			context.takeScreenshot("29d-sky-portal-ruin");
			context.waitTicks(30);
			context.takeScreenshot("29-familiar-kinds");
			server.runCommand("time set midnight");
			context.waitTicks(40);
			context.takeScreenshot("29b-dark-sight-and-coords");
			server.runCommand("time set noon");
			context.waitTicks(10);
			server.runOnServer(s -> parade.forEach(net.minecraft.world.entity.Entity::discard));

			context.runOnClient(c -> c.setScreen(BookScreen.onTab(4)));
			context.waitTicks(8);
			context.takeScreenshot("28-book-lore");
			context.runOnClient(c -> c.setScreen(null));
			context.waitTicks(5);

			// ---- spell folders: make one, move a spell in, hide and show it, rename it, remove it
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				PlayerData data = PlayerStore.get(p);
				String id = data.spells.get(0).id;
				com.omnispell.spell.SpellCrafting.newFolder(p, "Earth Work");
				check(data.folder("Earth Work") != null && !data.folder("Earth Work").shown, "a folder can be made, hidden from the main list at first");
				com.omnispell.spell.SpellCrafting.move(p, id + "|Earth Work");
				check("Earth Work".equals(data.spell(id).folder), "a spell can be moved into a folder");
				com.omnispell.spell.SpellCrafting.toggleFolder(p, "Earth Work");
				check(data.folder("Earth Work").shown, "a folder can be shown in the main list");
				com.omnispell.spell.SpellCrafting.renameFolder(p, "Earth Work|Builders");
				check(data.folder("Builders") != null && "Builders".equals(data.spell(id).folder), "renaming a folder takes its spells with it");
				com.omnispell.spell.SpellCrafting.deleteFolder(p, "Builders");
				check(data.folders.size() == 1 && data.folder("Archive") != null && data.spell(id).folder == null && data.spells.size() == 15, "removing a folder returns its spells and forgets nothing; the Archive stays");
				com.omnispell.spell.SpellCrafting.deleteFolder(p, "Archive");
				check(data.folder("Archive") != null, "the Archive cannot be removed");
			});

			// ---- the Arcanist: an unemployed villager walks to an Arcane Well and takes up the trade
			net.minecraft.world.entity.npc.Villager[] seeker = new net.minecraft.world.entity.npc.Villager[1];
			java.util.List<net.minecraft.world.entity.Entity> hatWearers = new java.util.ArrayList<>();
			server.runCommand("time set noon");
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel level = ((ServerLevel) p.level());
				BlockPos b = site[0].offset(0, 0, 40);
				for (BlockPos pos : BlockPos.betweenClosed(b.offset(-8, -1, -8), b.offset(8, -1, 8))) level.setBlockAndUpdate(pos, net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState());
				for (BlockPos pos : BlockPos.betweenClosed(b.offset(-8, 0, -8), b.offset(8, 4, 8))) level.setBlockAndUpdate(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
				// Other job sites nearby (the forest ruin's barrels) would compete for the villager.
				for (BlockPos pos : BlockPos.betweenClosed(b.offset(-32, -4, -32), b.offset(32, 10, 32))) {
					if (net.minecraft.world.entity.ai.village.poi.PoiTypes.forState(level.getBlockState(pos)).isPresent()) level.setBlockAndUpdate(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
				}
				BlockPos villageWell = com.omnispell.world.Arcanist.placeWell(level, b);
				check(villageWell != null && level.getBlockState(villageWell).is(OmniItems.ARCANE_WELL), "a village well finds a place in the open");
				var villager = EntityType.VILLAGER.create(level);
				villager.omni$snapTo(b.getX() + 5.5, b.getY(), b.getZ() + 5.5, 0f, 0f);
				villager.setPersistenceRequired();
				level.addFreshEntity(villager);
				seeker[0] = villager;
			});
			for (int wait = 0; wait < 60; wait++) {
				context.waitTicks(40);
				if (server.computeOnServer(s -> seeker[0].getVillagerData().getProfession() != net.minecraft.world.entity.npc.VillagerProfession.NONE)) break;
			}
			server.runOnServer(s -> {
				check(seeker[0].getVillagerData().getProfession() == com.omnispell.world.Arcanist.ARCANIST, "an unemployed villager takes up the Arcane Well and becomes an Arcanist (is " + seeker[0].getVillagerData().getProfession().name() + ")");
				player(s).omni$teleportTo(((ServerLevel) player(s).level()), seeker[0].getX() + 3, seeker[0].getY(), seeker[0].getZ() + 3, java.util.Set.of(), 135f, 10f, true);
			});
			server.runOnServer(s -> {
				ItemStack hat = new ItemStack(OmniItems.WIZARD_HAT);
				hat.set(DataComponents.DYED_COLOR, new net.minecraft.world.item.component.DyedItemColor(0x3A2A8C, true));
				player(s).getInventory().setItem(5, hat.copy());
				for (int k = 0; k < 2; k++) {
					Zombie model = EntityType.ZOMBIE.create(player(s).level());
					model.omni$snapTo(seeker[0].getX() + 1.6 - k * 3.4, seeker[0].getY(), seeker[0].getZ() - 1.0, 150f + k * 60f, 0f);
					model.setNoAi(true);
					model.setYHeadRot(150f + k * 60f);
					ItemStack worn = hat.copy();
					if (k == 1) worn.remove(DataComponents.DYED_COLOR);
					model.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, worn);
					model.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new ItemStack(OmniItems.WIZARD_ROBE));
					model.setItemSlot(net.minecraft.world.entity.EquipmentSlot.FEET, new ItemStack(OmniItems.WIZARD_BOOTS));
					player(s).level().addFreshEntity(model);
					hatWearers.add(model);
				}
			});
			context.waitTicks(20);
			context.takeScreenshot("31-arcanist");
			server.runOnServer(s -> {
				ItemStack green = new ItemStack(OmniItems.WIZARD_HAT);
				green.set(DataComponents.DYED_COLOR, new net.minecraft.world.item.component.DyedItemColor(0x5E7C16, true));
				player(s).setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, green);
			});
			context.waitTicks(5);
			context.runOnClient(c -> c.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(c.player)));
			context.waitTicks(10);
			context.takeScreenshot("31b-hat-in-inventory");
			context.runOnClient(c -> c.setScreen(null));
			server.runOnServer(s -> {
				player(s).setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(OmniItems.WIZARD_HAT)); // undyed first
				player(s).setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new ItemStack(OmniItems.WIZARD_ROBE));
				player(s).setItemSlot(net.minecraft.world.entity.EquipmentSlot.FEET, new ItemStack(OmniItems.WIZARD_BOOTS));
			});
			context.runOnClient(c -> c.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT));
			context.waitTicks(10);
			context.takeScreenshot("31c-hat-third-person");
			server.runOnServer(s -> {
				for (var slot : new net.minecraft.world.entity.EquipmentSlot[]{net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.entity.EquipmentSlot.CHEST, net.minecraft.world.entity.EquipmentSlot.FEET}) {
					ItemStack piece = player(s).getItemBySlot(slot).copy();
					piece.set(DataComponents.DYED_COLOR, new net.minecraft.world.item.component.DyedItemColor(0x5E7C16, true));
					player(s).setItemSlot(slot, piece);
				}
			});
			context.waitTicks(10);
			context.takeScreenshot("31d-attire-dyed");
			context.runOnClient(c -> c.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
			server.runOnServer(s -> {
				player(s).setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, ItemStack.EMPTY);
				player(s).setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, ItemStack.EMPTY);
				player(s).setItemSlot(net.minecraft.world.entity.EquipmentSlot.FEET, ItemStack.EMPTY);
			});
			server.runOnServer(s -> {
				seeker[0].discard();
				hatWearers.forEach(net.minecraft.world.entity.Entity::discard);
			});

			// ---- conjuration: the creature word picks the body, the base word colours it, and it casts the spell
			net.minecraft.world.entity.monster.Zombie[] conjPrey = new net.minecraft.world.entity.monster.Zombie[1];
			float[] casterHealth = new float[1];
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel level = ((ServerLevel) p.level());
				BlockPos conjAt = p.blockPosition();
				for (BlockPos pos : BlockPos.betweenClosed(conjAt.offset(-8, -1, -4), conjAt.offset(8, -1, 14))) level.setBlockAndUpdate(pos, Blocks.GRASS_BLOCK.defaultBlockState());
				for (BlockPos pos : BlockPos.betweenClosed(conjAt.offset(-8, 0, -4), conjAt.offset(8, 5, 14))) level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
				p.setHealth(p.getMaxHealth());
				casterHealth[0] = p.getHealth();
				String[][] kinds = {{"water", "", "Water Serpent", "-35"}, {"ice", "attribute:Wolf", "Frost Hound", "0"}, {"fire", "attribute:Fox", "Ember Fox", "35"}};
				String[] expect = {"serpent", "wolf", "fox"};
				for (int i = 0; i < kinds.length; i++) {
					com.omnispell.spell.Spell conj = new com.omnispell.spell.Spell();
					conj.type = "conjuration";
					conj.tier = 3;
					conj.code.element = kinds[i][0];
					if (!kinds[i][1].isEmpty()) conj.words.add(kinds[i][1]);
					conj.name = kinds[i][2];
					check(expect[i].equals(com.omnispell.spell.Conjuring.bodyFor(conj, kinds[i][2]).id()), kinds[i][2] + " takes the body of a " + expect[i] + " (" + com.omnispell.spell.Conjuring.bodyFor(conj, kinds[i][2]).id() + ")");
					p.setYRot(Float.parseFloat(kinds[i][3]));
					p.setXRot(0f);
					check(com.omnispell.spell.Conjuring.spawn(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), conj), kinds[i][2], 10, 20), kinds[i][2] + " is conjured");
				}
				p.setYRot(0f);
				var conjZombie = EntityType.ZOMBIE.create(level);
				conjZombie.omni$snapTo(conjAt.getX() + 0.5, conjAt.getY(), conjAt.getZ() + 9.5, 180f, 0f);
				conjZombie.setNoAi(true);
				conjZombie.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.FIRE_RESISTANCE, 2000, 0));
				level.addFreshEntity(conjZombie);
				conjPrey[0] = conjZombie;
				p.omni$hurtServer(level, level.damageSources().mobAttack(conjZombie), 0.01f); // the zombie "hit" the caster, so the creatures know their foe
				casterHealth[0] = p.getHealth();
				p.omni$teleportTo(level, conjAt.getX() + 0.5, conjAt.getY(), conjAt.getZ() - 3.5, java.util.Set.of(), 0f, 10f, true);
			});
			context.runOnClient(c -> c.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
			context.waitTicks(25);
			context.takeScreenshot("32-conjured-creatures");
			check(context.computeOnClient(c -> ClientState.conjureElements.containsValue("water") && ClientState.conjureElements.containsValue("ice") && ClientState.conjureElements.containsValue("fire")),
					"each conjured creature wears its element's markings (" + context.computeOnClient(c -> String.valueOf(ClientState.conjureElements.values())) + ")");
			context.waitTicks(80);
			server.runOnServer(s -> {
				var conjZombie = conjPrey[0];
				boolean harmed = (conjZombie.isRemoved() && conjZombie.getRemovalReason() == net.minecraft.world.entity.Entity.RemovalReason.KILLED) || conjZombie.getHealth() < conjZombie.getMaxHealth();
				check(harmed, "the conjured creatures fight the zombie (health " + conjZombie.getHealth() + ")");
				check(player(s).getHealth() >= casterHealth[0] - 0.01f, "and never hurt their caster");
				if (!conjZombie.isRemoved()) conjZombie.discard();
				for (var e : player(s).level().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, player(s).getBoundingBox().inflate(30), com.omnispell.spell.Conjuring::isConjured)) com.omnispell.spell.Summons.dismiss(e);
			});

			// ---- defense: a shield is a ward you can see, shaped by its element and command
			net.minecraft.world.entity.monster.Zombie[] striker = new net.minecraft.world.entity.monster.Zombie[1];
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel level = ((ServerLevel) p.level());
				com.omnispell.spell.Spell fireShield = new com.omnispell.spell.Spell();
				fireShield.type = "defense";
				fireShield.tier = 3;
				fireShield.code.type = "shield";
				fireShield.code.element = "fire";
				fireShield.words.addAll(java.util.List.of("base:Ember", "command:Repel", "intention:Restoration"));
				String said = com.omnispell.spell.Wards.describe(fireShield);
				check(said.contains("flame") && said.contains("thrown back"), "Ember + Repel describes a flame shell that throws attackers back: " + said);
				PlayerStore.get(p).mana[com.omnispell.player.ManaPool.BARRIER.ordinal()] = 100;
				ItemStack shieldWand = WandItem.create("oak", "flint");
				WandItem.setSpell(shieldWand, 0, fireShield);
				p.getInventory().setItem(p.getInventory().selected, shieldWand);
				com.omnispell.spell.Casting.cast(p, shieldWand, 0);
				check(com.omnispell.spell.Wards.active(p) && p.getAbsorptionAmount() > 0 && p.hasEffect(MobEffects.FIRE_RESISTANCE), "casting it raises a fire ward with its hearts (" + p.getAbsorptionAmount() + " absorption)");
				var z = EntityType.ZOMBIE.create(level);
				z.omni$snapTo(p.getX() + 1.2, p.getY(), p.getZ(), 90f, 0f);
				z.setNoAi(true);
				level.addFreshEntity(z);
				striker[0] = z;
				com.omnispell.spell.Modifiers.modifyIncoming(p, level.damageSources().mobAttack(z), 3f);
				check(z.isOnFire() && z.getDeltaMovement().horizontalDistance() > 0.5, "a zombie that strikes the fire ward is set alight and thrown back");
				p.invulnerableTime = 0;
				float beforeFire = p.getHealth() + p.getAbsorptionAmount();
				p.omni$hurtServer(level, level.damageSources().inFire(), 4f);
				check(p.getHealth() + p.getAbsorptionAmount() == beforeFire, "and fire cannot hurt the one inside it");
			});
			context.runOnClient(c -> c.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT));
			context.waitTicks(12);
			context.takeScreenshot("33-fire-ward");
			context.runOnClient(c -> c.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
			server.runOnServer(s -> {
				if (!striker[0].isRemoved()) striker[0].discard();
				// Other elements do other things: wind turns arrows aside, shadow lets blows pass.
				com.omnispell.spell.Spell windShield = new com.omnispell.spell.Spell();
				windShield.type = "defense";
				windShield.code.element = "wind";
				windShield.words.add("command:Reflect");
				check(com.omnispell.spell.Wards.describe(windShield).contains("arrows aside") && com.omnispell.spell.Wards.describe(windShield).contains("sent back"), "a wind shield with Reflect turns arrows aside and sends spells back");
			});

			// ---- ice on lava in the Nether holds only for a while: real casts, by the player standing there
			BlockPos netherLava = new BlockPos(8, 100, 8);
			Vec3[] beforeNether = new Vec3[1];
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				beforeNether[0] = p.position();
				ServerLevel nether = s.getLevel(net.minecraft.world.level.Level.NETHER);
				for (BlockPos pos : BlockPos.betweenClosed(netherLava.offset(-8, -2, -8), netherLava.offset(8, -1, 8))) nether.setBlockAndUpdate(pos, Blocks.NETHERRACK.defaultBlockState());
				for (BlockPos pos : BlockPos.betweenClosed(netherLava.offset(-8, 0, -8), netherLava.offset(8, 6, 8))) nether.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
				// a lava pool ahead of the player, 3 x 3, one deep
				for (BlockPos pos : BlockPos.betweenClosed(netherLava.offset(-1, -1, 3), netherLava.offset(1, -1, 5))) nether.setBlockAndUpdate(pos, Blocks.LAVA.defaultBlockState());
				p.omni$teleportTo(nether, netherLava.getX() + 0.5, netherLava.getY(), netherLava.getZ() + 0.5, java.util.Set.of(), 0f, 0f, true);
				check(com.omnispell.spell.TempBlocks.scorching(nether, netherLava) && !com.omnispell.spell.TempBlocks.scorching(s.overworld(), BlockPos.containing(beforeNether[0])), "the Nether is scorching and the Overworld is not");
			});
			context.waitTicks(20);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel nether = ((ServerLevel) p.level());
				PlayerStore.get(p).mana[com.omnispell.player.ManaPool.FORCE.ordinal()] = 60;
				// The Ice cantrip (chill), looking down at the pool.
				p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(netherLava.offset(0, -1, 4)));
				com.omnispell.spell.Spell chill = new com.omnispell.spell.Spell();
				chill.type = "exploration";
				chill.words.add("base:Ice");
				chill.toggle = "chill";
				chill.element = "ice";
				chill.tier = 1;
				check(com.omnispell.spell.ExploreEffects.cast(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), chill)), "the Ice cantrip is cast at Nether lava");
				int ice = 0;
				for (BlockPos pos : BlockPos.betweenClosed(netherLava.offset(-1, -1, 3), netherLava.offset(1, -1, 5))) if (nether.getBlockState(pos).is(Blocks.PACKED_ICE)) ice++;
				check(ice >= 4, "it freezes the lava over (" + ice + " of 9)");
				// Ice + Freeze + Warding: solidify, around the player, on a second pool behind them.
				for (BlockPos pos : BlockPos.betweenClosed(netherLava.offset(-1, -1, -3), netherLava.offset(1, -1, -2))) nether.setBlockAndUpdate(pos, Blocks.LAVA.defaultBlockState());
				com.omnispell.spell.Spell hold = new com.omnispell.spell.Spell();
				hold.type = "exploration";
				hold.words.addAll(java.util.List.of("base:Ice", "command:Freeze", "intention:Warding"));
				hold.toggle = "solidify";
				hold.element = "ice";
				hold.tier = 2;
				check(com.omnispell.spell.ExploreEffects.cast(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), hold)), "an ice Solidify is cast beside Nether lava");
				int held = 0;
				for (BlockPos pos : BlockPos.betweenClosed(netherLava.offset(-1, -1, -3), netherLava.offset(1, -1, -2))) if (nether.getBlockState(pos).is(Blocks.PACKED_ICE)) held++;
				check(held >= 4, "it freezes that pool too (" + held + " of 6)");
				// Ice + Envelop + Restoration (mend the land) fills a lava pool with packed ice; in the Nether that melts too.
				for (BlockPos pos : BlockPos.betweenClosed(netherLava.offset(4, -1, -1), netherLava.offset(5, -1, 1))) nether.setBlockAndUpdate(pos, Blocks.LAVA.defaultBlockState());
				p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(netherLava.offset(4, -1, 0)));
				com.omnispell.spell.Spell mend = new com.omnispell.spell.Spell();
				mend.type = "exploration";
				mend.words.addAll(java.util.List.of("base:Ice", "command:Envelop", "intention:Restoration"));
				mend.toggle = "mend_land";
				mend.element = "ice";
				mend.tier = 1;
				com.omnispell.spell.ExploreEffects.cast(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), mend));
				int filled = 0;
				for (BlockPos pos : BlockPos.betweenClosed(netherLava.offset(4, -1, -1), netherLava.offset(5, -1, 1))) if (nether.getBlockState(pos).is(Blocks.PACKED_ICE)) filled++;
				check(filled >= 3, "mending the land with Ice fills Nether lava with packed ice (" + filled + " of 6)");
			});
			context.waitTicks(270);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel nether = ((ServerLevel) p.level());
				int left = 0, lava = 0;
				for (BlockPos pos : BlockPos.betweenClosed(netherLava.offset(-1, -1, -3), netherLava.offset(5, -1, 5))) {
					if (nether.getBlockState(pos).is(Blocks.PACKED_ICE)) left++;
					if (nether.getBlockState(pos).is(Blocks.LAVA)) lava++;
				}
				check(left == 0 && lava >= 12, "after its time the ice melts back to lava (" + left + " ice left, " + lava + " lava)");
				p.omni$teleportTo(s.overworld(), beforeNether[0].x, beforeNether[0].y, beforeNether[0].z, java.util.Set.of(), 0f, 0f, true);
			});
			context.waitTicks(20);

			// ---- the friends' notes: costs, attribute shapes, conjured crowds and warriors, masonry, defense forms, wand enchantments, armor
			net.minecraft.world.entity.monster.Zombie[] archerPrey = new net.minecraft.world.entity.monster.Zombie[1];
			int[] crowd = new int[2];
			Vec3[] notesHome = new Vec3[1];
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel level = ((ServerLevel) p.level());
				notesHome[0] = p.position();
				ItemStack testWand = WandItem.create("oak", "flint");
				// Every exploration spell either pays as it goes or costs mana up front, and shows its pool.
				String[] toggles = {"carve", "drill", "crater", "pit", "moat", "flatten", "dry", "clear", "raise_wall", "ring", "dome", "platform", "mend_land", "calm", "attune", "growth",
						"illuminate", "prospect", "thicket", "solidify", "weather", "gather", "conjure", "path", "tree", "stairs", "pillar", "strike", "field", "launch", "survey", "echo", "augury",
						"waymark", "lull", "bound", "bridge", "projectile", "beam", "area_damage", "shrapnel", "eruption", "detonate", "disintegrate", "barrier_wall", "armor", "deflect", "anchor",
						"ward_element", "smoke_screen", "blackout", "decoy", "mirage", "phantom", "dash", "leap", "grapple", "tether", "current", "mount", "reveal", "scout", "true_sight", "track",
						"push", "polymorph", "transmute", "hearth", "stash", "rest", "cloud", "construct_weapon"};
				int free = 0;
				String freeOne = "";
				for (String t : toggles) {
					com.omnispell.spell.Spell sp = new com.omnispell.spell.Spell();
					sp.type = "exploration";
					sp.toggle = t;
					sp.tier = 2;
					if (com.omnispell.spell.Casting.manaCost(sp) <= 0 || com.omnispell.spell.Casting.poolOf(sp) == null) {
						free++;
						freeOne = t;
					}
				}
				check(free == 0, "every exploration spell that does not pay as it goes costs mana up front and shows its pool (" + free + " free, e.g. " + freeOne + ")");
				// Attribute words shape exploration spells.
				PlayerStore.get(p).essence = 500;
				PlayerStore.get(p).pending = null;
				p.getInventory().setItem(27, WandItem.create("oak", "nether_star")); // room for four words
				com.omnispell.spell.SpellCrafting.craft(p, "exploration", java.util.List.of("base:Earth", "command:Grow", "intention:Warding", "attribute:Bed"));
				com.omnispell.spell.Spell bed = PlayerStore.get(p).pending;
				check(bed != null && "rest".equals(bed.toggle), "Earth + Bed in an environment spell makes a place to wake (" + (bed == null ? "nothing" : bed.toggle) + ")");
				PlayerStore.get(p).pending = null;
				com.omnispell.spell.SpellCrafting.craft(p, "exploration", java.util.List.of("base:Water", "command:Grow", "intention:Warding", "attribute:Bed"));
				com.omnispell.spell.Spell balloon = PlayerStore.get(p).pending;
				check(balloon != null && "mine".equals(balloon.toggle) && balloon.description.contains("balloon"), "Water + Bed sets a water-balloon mine (" + (balloon == null ? "nothing" : balloon.toggle) + ")");
				PlayerStore.get(p).pending = null;
				com.omnispell.spell.SpellCrafting.craft(p, "exploration", java.util.List.of("base:Fire", "command:Grow", "intention:Warding", "attribute:Bridge"));
				com.omnispell.spell.Spell fuseSpell = PlayerStore.get(p).pending;
				check(fuseSpell != null && "fuse".equals(fuseSpell.toggle), "Fire + Bridge lays a fuse of mines (" + (fuseSpell == null ? "nothing" : fuseSpell.toggle) + ")");
				PlayerStore.get(p).pending = null;
				com.omnispell.spell.SpellCrafting.craft(p, "exploration", java.util.List.of("base:Thunder", "command:Grow", "intention:Warding", "attribute:Bridge"));
				com.omnispell.spell.Spell wire = PlayerStore.get(p).pending;
				check(wire != null && "tripwire".equals(wire.toggle), "Thunder + Bridge strings a tripwire (" + (wire == null ? "nothing" : wire.toggle) + ")");
				PlayerStore.get(p).pending = null;
				com.omnispell.spell.SpellCrafting.craft(p, "exploration", java.util.List.of("base:Earth", "command:Grow", "intention:Warding", "attribute:Bridge"));
				com.omnispell.spell.Spell span = PlayerStore.get(p).pending;
				check(span != null && "bridge".equals(span.toggle), "Bridge in an environment spell builds a bridge (" + (span == null ? "nothing" : span.toggle) + ")");
				PlayerStore.get(p).pending = null;
				var bedWord = com.omnispell.data.WordBank.word("attribute:Bed");
				var bowWord = com.omnispell.data.WordBank.word("attribute:Bow");
				var swordWord = com.omnispell.data.WordBank.word("attribute:Sword");
				check(com.omnispell.data.WordBank.attributeFits("conjuration", bedWord) && !com.omnispell.data.WordBank.attributeFits("conjuration", com.omnispell.data.WordBank.word("attribute:Currency")) && com.omnispell.data.WordBank.attributeFits("conjuration", bowWord)
						&& com.omnispell.data.WordBank.attributeFits("conjuration", swordWord), "conjurations take creatures, weapons, masonry and things (a bed), not currency");

				// Conjuration: how many, how big, which warrior, what it costs.
				com.omnispell.spell.Spell pack = new com.omnispell.spell.Spell();
				pack.type = "conjuration";
				pack.tier = 2;
				pack.code.element = "fire";
				pack.words.addAll(java.util.List.of("attribute:Wolf", "charge:Sparsus (Area of effect)"));
				java.util.Random dice = new java.util.Random(7);
				int lo = 99, hi = 0;
				for (int i = 0; i < 40; i++) {
					int n = com.omnispell.spell.Conjuring.count(pack, dice);
					lo = Math.min(lo, n);
					hi = Math.max(hi, n);
				}
				check(lo == 2 && hi == 3, "Sparsus conjures two or three (" + lo + "-" + hi + ")");
				pack.words.add("charge:Maxima (Amplify power)");
				lo = 99;
				hi = 0;
				for (int i = 0; i < 60; i++) {
					int n = com.omnispell.spell.Conjuring.count(pack, dice);
					lo = Math.min(lo, n);
					hi = Math.max(hi, n);
				}
				check(lo == 3 && hi == 5, "Sparsus with Maxima conjures three to five (" + lo + "-" + hi + ")");
				check(com.omnispell.spell.Casting.manaCost(pack) > 0 && com.omnispell.spell.Casting.poolOf(pack) == com.omnispell.player.ManaPool.SPIRIT, "conjurations cost Spirit mana, and show it");
				com.omnispell.spell.Spell archerSpell = new com.omnispell.spell.Spell();
				archerSpell.type = "conjuration";
				archerSpell.tier = 3;
				archerSpell.code.element = "ice";
				archerSpell.words.add("attribute:Bow");
				check("archer".equals(com.omnispell.spell.Conjuring.bodyFor(archerSpell, "Frost Archer").id()), "Bow conjures an archer");
				com.omnispell.spell.Spell linked = new com.omnispell.spell.Spell();
				linked.type = "conjuration";
				linked.description = "A wolf of embers rises to fight. When it is destroyed, its remaining health is redirected to you, and it explodes in a shower of sparks as it dies.";
				var promised = com.omnispell.spell.Conjuring.traits(linked);
				check(promised.contains("link") && promised.contains("explode"), "a conjuration keeps the promises its description makes (" + promised + ")");

				// Conjure them for real, in a clear field away from everything else.
				BlockPos field = BlockPos.containing(notesHome[0]).offset(60, 0, 0);
				for (BlockPos pos : BlockPos.betweenClosed(field.offset(-12, -1, -12), field.offset(12, -1, 12))) level.setBlockAndUpdate(pos, Blocks.GRASS_BLOCK.defaultBlockState());
				for (BlockPos pos : BlockPos.betweenClosed(field.offset(-12, 0, -24), field.offset(12, 8, 12))) level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
				// a gap to the north for the bridge to span
				for (BlockPos pos : BlockPos.betweenClosed(field.offset(-5, -5, -22), field.offset(5, -1, -2))) level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
				for (BlockPos pos : BlockPos.betweenClosed(field.offset(-5, -6, -22), field.offset(5, -6, -2))) level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
				p.omni$teleportTo(level, field.getX() + 0.5, field.getY(), field.getZ() + 0.5, java.util.Set.of(), 0f, 0f, true);
				int crowdBefore = level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, p.getBoundingBox().inflate(20), com.omnispell.spell.Conjuring::isConjured).size();
				com.omnispell.spell.Spell twoOrThree = new com.omnispell.spell.Spell();
				twoOrThree.type = "conjuration";
				twoOrThree.tier = 2;
				twoOrThree.code.element = "nature";
				twoOrThree.words.addAll(java.util.List.of("attribute:Frog", "charge:Sparsus (Area of effect)"));
				check(com.omnispell.spell.Conjuring.spawn(new com.omnispell.spell.Cast(p, testWand, twoOrThree), "Bog Frog", 8, 20), "a Sparsus conjuration is cast");
				crowd[0] = level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, p.getBoundingBox().inflate(20), com.omnispell.spell.Conjuring::isConjured).size() - crowdBefore;
				check(crowd[0] >= 2 && crowd[0] <= 3, "and two or three frogs come (" + crowd[0] + ")");
				com.omnispell.spell.Spell giant = new com.omnispell.spell.Spell();
				giant.type = "conjuration";
				giant.tier = 2;
				giant.code.element = "stone";
				giant.words.addAll(java.util.List.of("attribute:Bear", "charge:Maxima (Amplify power)"));
				p.setYRot(90f);
				com.omnispell.spell.Conjuring.spawn(new com.omnispell.spell.Cast(p, testWand, giant), "Great Bear", 8, 20);
				var bear = level.getEntitiesOfClass(net.minecraft.world.entity.animal.PolarBear.class, p.getBoundingBox().inflate(20), com.omnispell.spell.Conjuring::isConjured);
				check(!bear.isEmpty() && bear.get(0).getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.SCALE) > 1.6, "Maxima conjures a giant (scale " + (bear.isEmpty() ? 0 : bear.get(0).getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.SCALE)) + ")");
				// An archer, and something to shoot at.
				p.setYRot(-90f);
				check(com.omnispell.spell.Conjuring.spawn(new com.omnispell.spell.Cast(p, testWand, archerSpell), "Frost Archer", 10, 20), "an archer is conjured");
				var target = EntityType.ZOMBIE.create(level);
				target.omni$snapTo(field.getX() + 9.5, field.getY(), field.getZ() + 0.5, 90f, 0f);
				target.setNoAi(true);
				target.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.FIRE_RESISTANCE, 2000, 0));
				level.addFreshEntity(target);
				archerPrey[0] = target;
				p.omni$hurtServer(level, level.damageSources().mobAttack(target), 0.01f);
				for (var stray : level.getEntitiesOfClass(net.minecraft.world.entity.monster.Stray.class, p.getBoundingBox().inflate(20), com.omnispell.spell.Conjuring::isConjured)) {
					check(stray.getMainHandItem().is(Items.BOW) && stray.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).is(Items.LEATHER_HELMET), "a frost archer is a stray with a bow and a cap against the sun");
					break;
				}

				// Masonry: a conjured bridge of dressed stone.
				com.omnispell.spell.Spell stoneBridge = new com.omnispell.spell.Spell();
				stoneBridge.type = "conjuration";
				stoneBridge.tier = 1;
				stoneBridge.code.element = "stone";
				stoneBridge.words.add("attribute:Bridge");
				p.setYRot(180f); // facing north
				check(com.omnispell.spell.Conjuring.spawn(new com.omnispell.spell.Cast(p, testWand, stoneBridge), "Bridge", 8, 20), "a Bridge conjuration is cast");
				int bricks = 0;
				for (BlockPos pos : BlockPos.betweenClosed(field.offset(-3, -12, -20), field.offset(3, 3, -1))) if (level.getBlockState(pos).is(Blocks.STONE_BRICKS) || level.getBlockState(pos).is(Blocks.STONE_BRICK_WALL)) bricks++;
				check(bricks >= 30, "it raises a bridge of stone bricks and rails (" + bricks + " blocks)");
				BlockPos brick = null;
				for (BlockPos pos : BlockPos.betweenClosed(field.offset(-3, -1, -8), field.offset(3, -1, -2))) if (level.getBlockState(pos).is(Blocks.STONE_BRICKS) && com.omnispell.spell.Masonry.isConjured(level, pos.immutable())) {
					brick = pos.immutable();
					break;
				}
				check(brick != null && !com.omnispell.spell.Masonry.breakBlock(level, brick) && level.getBlockState(brick).isAir(), "breaking conjured masonry gives nothing");

				// Defense forms.
				var dog = EntityType.WOLF.create(level);
				dog.omni$snapTo(field.getX() + 2.5, field.getY(), field.getZ() + 2.5, 0f, 0f);
				dog.tame(p);
				dog.setNoAi(true);
				level.addFreshEntity(dog);
				dog.setHealth(4f);
				com.omnispell.spell.Spell steam = new com.omnispell.spell.Spell();
				steam.id = "defense|test-steam";
				steam.type = "defense";
				steam.tier = 3;
				steam.code.type = "heal";
				steam.code.element = "water";
				steam.words.addAll(java.util.List.of("base:Steam", "command:Disperse", "intention:Warding"));
				check("aegis".equals(com.omnispell.spell.Defenses.form(steam)), "Steam + Disperse + Warding bursts outward to friends (" + com.omnispell.spell.Defenses.form(steam) + ")");
				PlayerStore.get(p).mana[com.omnispell.player.ManaPool.RESTORATION.ordinal()] = 75;
				PlayerStore.get(p).mana[com.omnispell.player.ManaPool.BARRIER.ordinal()] = 100;
				check(com.omnispell.spell.Defenses.cast(new com.omnispell.spell.Cast(p, testWand, steam), 3) && dog.getHealth() > 4f && p.hasEffect(MobEffects.WATER_BREATHING),
						"it mends the tamed wolf beside you and gives you water breathing (wolf at " + dog.getHealth() + ")");
				com.omnispell.spell.Spell line = new com.omnispell.spell.Spell();
				line.id = "defense|test-line";
				line.type = "defense";
				line.tier = 3;
				line.code.type = "shield";
				line.code.element = "stone";
				line.words.addAll(java.util.List.of("base:Earth", "command:Release", "intention:Warding"));
				p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, dog.getBoundingBox().getCenter());
				check("lifeline".equals(com.omnispell.spell.Defenses.form(line)) && com.omnispell.spell.Defenses.cast(new com.omnispell.spell.Cast(p, testWand, line), 3) && dog.getAbsorptionAmount() > 0,
						"Earth + Release + Warding casts a shield at the friend you look at (wolf absorption " + dog.getAbsorptionAmount() + ")");
				com.omnispell.spell.Spell cloak = new com.omnispell.spell.Spell();
				cloak.type = "defense";
				cloak.code.element = "shadow";
				cloak.words.addAll(java.util.List.of("command:Shield", "attribute:Cloak"));
				com.omnispell.spell.Spell circle = new com.omnispell.spell.Spell();
				circle.type = "defense";
				circle.code.element = "light";
				circle.words.addAll(java.util.List.of("command:Bind"));
				com.omnispell.spell.Spell statue = new com.omnispell.spell.Spell();
				statue.type = "defense";
				statue.code.element = "stone";
				statue.words.addAll(java.util.List.of("command:Fortify"));
				check("veil".equals(com.omnispell.spell.Defenses.form(cloak)) && "sanctuary".equals(com.omnispell.spell.Defenses.form(circle)) && "bulwark".equals(com.omnispell.spell.Defenses.form(statue)),
						"Cloak hides, Bind marks a sanctuary, Fortify makes you a statue");
				dog.discard();

				// Wands take the mana enchantments, and armor does what the book says.
				var wellspring = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT).getOrThrow(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ENCHANTMENT, com.omnispell.Omnispell.id("wellspring")));
				ItemStack wellBook = new ItemStack(Items.ENCHANTED_BOOK);
				wellBook.enchant(wellspring, 2);
				var wellAnvil = new net.minecraft.world.inventory.AnvilMenu(79, p.getInventory(), net.minecraft.world.inventory.ContainerLevelAccess.create(level, field));
				wellAnvil.getSlot(0).set(WandItem.create("oak", "flint"));
				wellAnvil.getSlot(1).set(wellBook);
				ItemStack wellWand = wellAnvil.getSlot(2).getItem();
				check(WandItem.isWand(wellWand) && net.minecraft.world.item.enchantment.EnchantmentHelper.getItemEnchantmentLevel(wellspring, wellWand) == 2, "an anvil puts Wellspring on a wand");
				wellAnvil.getSlot(0).set(ItemStack.EMPTY);
				wellAnvil.getSlot(1).set(ItemStack.EMPTY);
				ItemStack keep = p.getMainHandItem().copy();
				p.getInventory().setItem(p.getInventory().selected, WandItem.create("oak", "flint"));
				double plain = com.omnispell.player.Mana.regenMultiplier(p);
				p.getInventory().setItem(p.getInventory().selected, wellWand);
				double welled = com.omnispell.player.Mana.regenMultiplier(p);
				check(welled > plain + 0.25, "Wellspring on the wand in hand refills mana faster (" + plain + " to " + welled + ")");
				p.getInventory().setItem(p.getInventory().selected, keep);
				var slots = new net.minecraft.world.entity.EquipmentSlot[]{net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.entity.EquipmentSlot.CHEST, net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET};
				var nethers = new net.minecraft.world.item.Item[]{Items.NETHERITE_HELMET, Items.NETHERITE_CHESTPLATE, Items.NETHERITE_LEGGINGS, Items.NETHERITE_BOOTS};
				ItemStack[] worn = new ItemStack[4];
				for (int i = 0; i < 4; i++) {
					worn[i] = p.getItemBySlot(slots[i]).copy();
					p.setItemSlot(slots[i], new ItemStack(nethers[i]));
				}
				check(com.omnispell.player.Mana.armorDamage(p) == 20, "four pieces of netherite make spells hit 20% harder, as the book says (" + com.omnispell.player.Mana.armorDamage(p) + ")");
				for (int i = 0; i < 4; i++) p.setItemSlot(slots[i], worn[i]);
			});
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				BlockPos field = BlockPos.containing(notesHome[0]).offset(60, 0, 0);
				// stand back to the south-east and look over the bridge, the archers and the giant
				p.omni$teleportTo(((ServerLevel) p.level()), field.getX() + 6.5, field.getY() + 3, field.getZ() + 5.5, java.util.Set.of(), 150f, 22f, true);
			});
			context.waitTicks(15);
			context.takeScreenshot("34-conjured-bridge-and-warriors");
			context.waitTicks(65);
			server.runOnServer(s -> {
				var z = archerPrey[0];
				boolean shot = (z.isRemoved() && z.getRemovalReason() == net.minecraft.world.entity.Entity.RemovalReason.KILLED) || z.getHealth() < z.getMaxHealth();
				check(shot, "the conjured archers shoot the zombie (health " + z.getHealth() + ")");
				if (!z.isRemoved()) z.discard();
				for (var e : player(s).level().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, player(s).getBoundingBox().inflate(40), com.omnispell.spell.Conjuring::isConjured)) com.omnispell.spell.Summons.dismiss(e);
				player(s).omni$teleportTo(((ServerLevel) player(s).level()), notesHome[0].x, notesHome[0].y, notesHome[0].z, java.util.Set.of(), 0f, 0f, true);
			});
			context.waitTicks(10);

			// ---- corruption, sway, mines
			net.minecraft.world.entity.Mob[] swayed = new net.minecraft.world.entity.Mob[2];
			net.minecraft.world.entity.LivingEntity[] mineVictims = new net.minecraft.world.entity.LivingEntity[3];
			float[] dropFrom = new float[1];
			Vec3[] cHome = new Vec3[1];
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel level = ((ServerLevel) p.level());
				cHome[0] = p.position();
				ItemStack w = WandItem.create("oak", "flint");
				com.omnispell.spell.Spell dark = new com.omnispell.spell.Spell();
				dark.type = "attack";
				dark.tier = 4;
				dark.words.addAll(java.util.List.of("base:Void", "command:Sever", "intention:Malice"));
				check(dark.forbidden(), "a Void spell is forbidden magic");
				float fullHealth = p.getMaxHealth();
				for (int i = 0; i < 6; i++) com.omnispell.player.Corruption.onCast(p, dark);
				check(com.omnispell.player.Corruption.full(p) && p.getMaxHealth() <= fullHealth * 0.55f, "six forbidden casts fill the corruption, and the purple hearts fall to half (" + p.getMaxHealth() + " of " + fullHealth + ")");
				float arrowHit = com.omnispell.player.Corruption.incoming(p, level.damageSources().fall(), 10f);
				var biter = EntityType.ZOMBIE.create(level);
				float handHit = com.omnispell.player.Corruption.incoming(p, level.damageSources().mobAttack(biter), 10f);
				check(arrowHit <= 5.01f && handHit == 10f, "purple hearts halve a fall (" + arrowHit + ") but not a blow by hand (" + handHit + ")");
				double[] mana = PlayerStore.get(p).mana;
				for (var pool : com.omnispell.player.ManaPool.values()) mana[pool.ordinal()] = com.omnispell.player.Mana.max(p, pool);
				mana[com.omnispell.player.ManaPool.FORCE.ordinal()] = 0;
				double barrierBefore = mana[com.omnispell.player.ManaPool.BARRIER.ordinal()];
				double found = com.omnispell.player.Corruption.overdraw(p, com.omnispell.player.ManaPool.FORCE);
				check(found > 10 && mana[com.omnispell.player.ManaPool.FORCE.ordinal()] > 10 && mana[com.omnispell.player.ManaPool.BARRIER.ordinal()] < barrierBefore,
						"full corruption tears a tenth of every other reserve to pay a forbidden spell (" + String.format("%.1f", found) + " found)");
			});
			context.runOnClient(c -> c.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT));
			context.waitTicks(30);
			context.takeScreenshot("35-full-corruption");
			context.runOnClient(c -> c.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel level = ((ServerLevel) p.level());
				PlayerStore.get(p).lastForbiddenAt = level.getServer().overworld().getGameTime() - 13000;
				com.omnispell.player.Corruption.everySecond(p);
				check(PlayerStore.get(p).corruption == 0 && !p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).hasModifier(com.omnispell.Omnispell.id("corruption_health")),
						"ten quiet minutes and the corruption is gone, hearts and all");
				p.setHealth(p.getMaxHealth());

				// Sway: Banish frightens the weak and not the strong.
				BlockPos field = BlockPos.containing(cHome[0]).offset(-60, 0, 0);
				for (BlockPos pos : BlockPos.betweenClosed(field.offset(-10, -1, -10), field.offset(10, -1, 10))) level.setBlockAndUpdate(pos, Blocks.GRASS_BLOCK.defaultBlockState());
				for (BlockPos pos : BlockPos.betweenClosed(field.offset(-10, 0, -10), field.offset(10, 18, 10))) level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
				p.omni$teleportTo(level, field.getX() + 0.5, field.getY(), field.getZ() + 0.5, java.util.Set.of(), 0f, 0f, true);
				var weak = EntityType.ZOMBIE.create(level);
				weak.omni$snapTo(field.getX() + 3.5, field.getY(), field.getZ() + 0.5, 0f, 0f);
				level.addFreshEntity(weak);
				var strong = EntityType.RAVAGER.create(level);
				strong.omni$snapTo(field.getX() - 4.5, field.getY(), field.getZ() + 0.5, 0f, 0f);
				level.addFreshEntity(strong);
				swayed[0] = weak;
				swayed[1] = strong;
				com.omnispell.spell.Spell banish = new com.omnispell.spell.Spell();
				banish.type = "defense";
				banish.tier = 3;
				banish.code.type = "shield";
				banish.code.element = "shadow";
				banish.words.addAll(java.util.List.of("base:Shadow", "command:Banish", "intention:Warding"));
				PlayerStore.get(p).mana[com.omnispell.player.ManaPool.SPIRIT.ordinal()] = 60;
				check("terror".equals(com.omnispell.spell.Defenses.form(banish)) && com.omnispell.spell.Defenses.cast(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), banish), 3), "Shadow + Banish + Warding is cast");
				check(com.omnispell.spell.MobControl.held(weak, "fear") && !com.omnispell.spell.MobControl.held(strong, "fear"), "the zombie flees in fear; the ravager is too strong to sway");
				weak.discard();
				strong.discard();

				// Mines: a fire mine under a zombie, a water balloon under a falling pig, a tripwire across a zombie.
				com.omnispell.spell.Spell fireBed = new com.omnispell.spell.Spell();
				fireBed.type = "exploration";
				fireBed.toggle = "mine";
				fireBed.element = "fire";
				fireBed.tier = 3;
				fireBed.words.add("base:Fire");
				p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(field.offset(0, -1, 4)));
				check(com.omnispell.spell.Mines.cast(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), fireBed), "mine"), "a fire mine is set");
				var walker = EntityType.ZOMBIE.create(level);
				walker.omni$snapTo(field.getX() + 0.5, field.getY(), field.getZ() + 4.5, 0f, 0f);
				walker.setNoAi(true);
				walker.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.FIRE_RESISTANCE, 400, 0));
				level.addFreshEntity(walker);
				mineVictims[0] = walker;
				com.omnispell.spell.Spell waterBed = new com.omnispell.spell.Spell();
				waterBed.type = "exploration";
				waterBed.toggle = "mine";
				waterBed.element = "water";
				waterBed.tier = 2;
				waterBed.words.add("base:Water");
				p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(field.offset(5, -1, 0)));
				com.omnispell.spell.Mines.cast(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), waterBed), "mine");
				var pig = EntityType.PIG.create(level);
				pig.omni$snapTo(field.getX() + 5.5, field.getY() + 16, field.getZ() + 0.5, 0f, 0f);
				level.addFreshEntity(pig);
				mineVictims[1] = pig;
				dropFrom[0] = pig.getHealth();
				com.omnispell.spell.Spell wireSpell = new com.omnispell.spell.Spell();
				wireSpell.type = "exploration";
				wireSpell.toggle = "tripwire";
				wireSpell.element = "wind";
				wireSpell.tier = 2;
				wireSpell.words.add("base:Thunder");
				p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(field.offset(-8, 0, 0)));
				com.omnispell.spell.Mines.cast(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), wireSpell), "tripwire");
				var crosser = EntityType.ZOMBIE.create(level);
				crosser.omni$snapTo(field.getX() - 3.5, field.getY(), field.getZ() + 0.5, 0f, 0f);
				crosser.setNoAi(true);
				level.addFreshEntity(crosser);
				mineVictims[2] = crosser;
			});
			context.waitTicks(70);
			server.runOnServer(s -> {
				var walker = mineVictims[0];
				check(walker.isRemoved() || walker.getHealth() < walker.getMaxHealth(), "the zombie that stepped on the fire mine was blasted (health " + walker.getHealth() + ")");
				var pig = mineVictims[1];
				check(pig.isAlive() && pig.getHealth() >= dropFrom[0] - 0.01f, "a pig dropped sixteen blocks onto a water balloon lands unhurt (health " + pig.getHealth() + " of " + dropFrom[0] + ")");
				var crosser = mineVictims[2];
				check(crosser.isRemoved() || crosser.getHealth() < crosser.getMaxHealth(), "the tripwire shocks the zombie standing across it (health " + crosser.getHealth() + ")");
				for (var e : mineVictims) if (!e.isRemoved()) e.discard();
				player(s).omni$teleportTo(((ServerLevel) player(s).level()), cHome[0].x, cHome[0].y, cHome[0].z, java.util.Set.of(), 0f, 0f, true);
				// A wand named on an anvil: its name shows above the spell bar, clear of it.
				ItemStack named = WandItem.create("oak", "flint");
				named.set(DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Brawler's Wand"));
				player(s).getInventory().setItem(player(s).getInventory().selected, named);
			});
			context.waitTicks(10);
			context.takeScreenshot("36-wand-name");

			// ---- surging walls, crumbling earth, soul links, and a tenth of the harm for other players
			net.minecraft.world.entity.Mob[] surgeMobs = new net.minecraft.world.entity.Mob[6];
			double[] surgeStart = new double[6];
			java.util.List<net.minecraft.world.entity.Mob> surgeLook = new java.util.ArrayList<>();
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel sgLevel = ((ServerLevel) p.level());
				BlockPos sgArena = BlockPos.containing(cHome[0]).offset(0, 0, -90);
				for (BlockPos pos : BlockPos.betweenClosed(sgArena.offset(-12, -1, -6), sgArena.offset(12, -1, 16))) sgLevel.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
				for (BlockPos pos : BlockPos.betweenClosed(sgArena.offset(-12, 0, -6), sgArena.offset(12, 6, 16))) sgLevel.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
				// a stone wall twelve blocks out: the surge carries what it catches up to it, and no further
				for (BlockPos pos : BlockPos.betweenClosed(sgArena.offset(-6, 0, 12), sgArena.offset(6, 3, 12))) sgLevel.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
				p.omni$teleportTo(sgLevel, sgArena.getX() + 0.5, sgArena.getY(), sgArena.getZ() + 0.5, java.util.Set.of(), 0f, 0f, true);
				p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(sgArena.offset(0, 1, 8)));
				// two zombies and a tamed wolf in its path, and a cow off to the side for the crumbling earth
				for (int i = 0; i < 4; i++) {
					net.minecraft.world.entity.Mob sgA = i < 2 ? EntityType.ZOMBIE.create(sgLevel) : i == 2 ? EntityType.WOLF.create(sgLevel) : EntityType.COW.create(sgLevel);
					sgA.omni$snapTo(sgArena.getX() + (i == 0 ? 0.5 : i == 1 ? 2.5 : i == 2 ? -1.5 : -9.5), sgArena.getY(), sgArena.getZ() + 3.5 + (i == 3 ? 0 : i), 0f, 0f);
					// They keep their AI (a mob without it skips movement altogether, so nothing could push it), but cannot walk off.
					sgA.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 600, 9));
					sgA.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.FIRE_RESISTANCE, 600, 0));
					if (i < 2) {
						sgA.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200);
						sgA.setHealth(200f);
					}
					if (sgA instanceof net.minecraft.world.entity.TamableAnimal sgPet) {
						sgPet.tame(p);
						sgPet.setOrderedToSit(true);
						sgPet.setInSittingPose(true);
					}
					sgLevel.addFreshEntity(sgA);
					surgeMobs[i] = sgA;
					surgeStart[i] = sgA.getZ();
				}
				com.omnispell.spell.Spell sgSpell = new com.omnispell.spell.Spell();
				sgSpell.type = "attack";
				sgSpell.tier = 3;
				sgSpell.code.type = "damage";
				sgSpell.code.element = "water";
				sgSpell.code.primaryValue = 20;
				sgSpell.words.addAll(java.util.List.of("base:Water", "command:Throw", "attribute:Wall"));
				check(com.omnispell.data.WordBank.attributeFits("attack", com.omnispell.data.WordBank.word("attribute:Wall")) && com.omnispell.spell.Surges.wallAttack(sgSpell), "Wall fits an attack spell, and makes it a surging wall");
				check(com.omnispell.spell.CombatEffects.cast(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), sgSpell)), "a Water + Throw + Wall attack rolls out");
			});
			context.waitTicks(45);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel sgLevel = ((ServerLevel) p.level());
				BlockPos sgArena = BlockPos.containing(cHome[0]).offset(0, 0, -90);
				var sgA = surgeMobs[0];
				var sgB = surgeMobs[1];
				var sgPet = surgeMobs[2];
				check(sgA.getZ() > surgeStart[0] + 4 && sgB.getZ() > surgeStart[1] + 3, "the wall of water carries both zombies along (" + String.format("%.1f", sgA.getZ() - surgeStart[0]) + " and " + String.format("%.1f", sgB.getZ() - surgeStart[1]) + " blocks)");
				check(sgA.getZ() < sgArena.getZ() + 12 && sgB.getZ() < sgArena.getZ() + 12 && sgLevel.getBlockState(sgArena.offset(0, 1, 12)).is(Blocks.STONE), "it passes through the stone wall, but they stop against it (" + String.format("%.1f", sgA.getZ() - sgArena.getZ()) + ")");
				check(sgA.getHealth() < 200f && sgB.getHealth() < 200f, "each zombie it sweeps up is struck (" + sgA.getHealth() + ", " + sgB.getHealth() + ")");
				check(Math.abs(sgPet.getZ() - surgeStart[2]) < 0.3 && sgPet.getHealth() >= sgPet.getMaxHealth(), "the tamed wolf in its path is left alone (moved " + String.format("%.2f", sgPet.getZ() - surgeStart[2]) + ")");
				sgA.discard();
				sgB.discard();
				sgPet.discard();
				// A defense: Air + Repel + Wall drives hostile creatures back and leaves the cow be.
				var sgFoe = EntityType.ZOMBIE.create(sgLevel);
				sgFoe.omni$snapTo(sgArena.getX() + 0.5, sgArena.getY(), sgArena.getZ() + 3.5, 0f, 0f);
				sgFoe.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 600, 9));
				sgFoe.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.FIRE_RESISTANCE, 600, 0));
				sgLevel.addFreshEntity(sgFoe);
				var sgCow = EntityType.COW.create(sgLevel);
				sgCow.omni$snapTo(sgArena.getX() + 2.5, sgArena.getY(), sgArena.getZ() + 3.5, 0f, 0f);
				sgCow.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 600, 9));
				sgLevel.addFreshEntity(sgCow);
				surgeMobs[4] = sgFoe;
				surgeMobs[5] = sgCow;
				surgeStart[4] = sgFoe.getZ();
				surgeStart[5] = sgCow.getZ();
				com.omnispell.spell.Spell sgDef = new com.omnispell.spell.Spell();
				sgDef.id = "defense|test-surge";
				sgDef.type = "defense";
				sgDef.tier = 3;
				sgDef.code.type = "shield";
				sgDef.code.element = "wind";
				sgDef.words.addAll(java.util.List.of("base:Air", "command:Repel", "attribute:Wall"));
				PlayerStore.get(p).mana[com.omnispell.player.ManaPool.BARRIER.ordinal()] = 100;
				check("surge".equals(com.omnispell.spell.Defenses.form(sgDef)) && com.omnispell.spell.Defenses.describe(sgDef).contains("wall of wind"), "Air + Repel + Wall is a surging wall: " + com.omnispell.spell.Defenses.describe(sgDef));
				check(com.omnispell.spell.Defenses.cast(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), sgDef), 3), "the surging wall of wind is cast");
				com.omnispell.spell.Spell sgWall = new com.omnispell.spell.Spell();
				sgWall.type = "defense";
				sgWall.code.element = "stone";
				sgWall.words.addAll(java.util.List.of("base:Earth", "command:Shield", "attribute:Wall"));
				check("barrier".equals(com.omnispell.spell.Defenses.form(sgWall)), "a Wall with a shielding command still raises a plain barrier");
				// Crumble: an Earth + Disintegrate attack swallows its target into the ground for a moment.
				com.omnispell.spell.Spell sgDust = new com.omnispell.spell.Spell();
				sgDust.type = "attack";
				sgDust.tier = 3;
				sgDust.code.element = "earth";
				sgDust.words.addAll(java.util.List.of("base:Earth", "command:Disintegrate", "intention:Malice"));
				check("crumble".equals(com.omnispell.spell.AttackForms.commandForm(sgDust)) && com.omnispell.spell.AttackForms.describe(sgDust).contains("sand"), "Earth + Disintegrate crumbles the ground under its target: " + com.omnispell.spell.AttackForms.describe(sgDust));
				var crumbleCow = surgeMobs[3];
				surgeStart[3] = crumbleCow.getY();
				com.omnispell.spell.AttackForms.manifest(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), sgDust), crumbleCow, "crumble", "stone", 10);
				// A tenth for other players: only attack spells, and never villagers or animals.
				net.fabricmc.fabric.api.entity.FakePlayer sgFriend = net.fabricmc.fabric.api.entity.FakePlayer.get(sgLevel);
				com.omnispell.spell.Cast sgCast = new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), sgDust);
				var sgVillager = EntityType.VILLAGER.create(sgLevel);
				check(Math.abs(com.omnispell.spell.CombatEffects.versusPlayers(sgCast, sgFriend) - 0.1f) < 1e-6f && com.omnispell.spell.CombatEffects.versusPlayers(sgCast, sgCow) == 1f
						&& com.omnispell.spell.CombatEffects.versusPlayers(sgCast, sgVillager) == 1f && com.omnispell.spell.CombatEffects.versusPlayers(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), sgDef), sgFriend) == 1f,
						"attack spells hurt other players at a tenth; villagers, animals and other kinds of spell are untouched");
				var sgArrow = new net.minecraft.world.entity.projectile.Arrow(sgLevel, p, new ItemStack(Items.ARROW), null);
				sgArrow.addTag("omnispell_magic_arrow");
				// a fake player shrugs off everything, so this one is made to be hurt, on a server where friends can be
				var sgHurtable = new net.fabricmc.fabric.api.entity.FakePlayer(sgLevel, new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "Hurtable")) {
					@Override
					public boolean isInvulnerableTo(net.minecraft.world.damagesource.DamageSource source) {
						return false;
					}
				};
				boolean sgFire = com.omnispell.Omnispell.CONFIG.friendlyFire;
				com.omnispell.Omnispell.CONFIG.friendlyFire = true;
				float sgShot = com.omnispell.spell.Modifiers.modifyIncoming(sgHurtable, sgLevel.damageSources().arrow(sgArrow, p), 10f);
				com.omnispell.Omnispell.CONFIG.friendlyFire = sgFire;
				check(Math.abs(sgShot - 1f) < 0.01f, "a Bow spell's arrow hurts another player at a tenth (10 became " + sgShot + ")");
				// Soul link: a share of the harm your creature deals comes back to you as health.
				p.setHealth(10f);
				com.omnispell.spell.Modifiers.add(p, "soul_link", 50, 200);
				com.omnispell.spell.Conjuring.soulLink(p, 8f);
				check(Math.abs(p.getHealth() - 14f) < 0.01f, "soul link heals you for half of what your creature dealt (10 became " + p.getHealth() + ")");
				com.omnispell.spell.Modifiers.add(p, "soul_link", 0, 1);
				p.setHealth(p.getMaxHealth());
			});
			context.waitTicks(40);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				BlockPos sgArena = BlockPos.containing(cHome[0]).offset(0, 0, -90);
				var sgFoe = surgeMobs[4];
				var sgCow = surgeMobs[5];
				check(sgFoe.getZ() > surgeStart[4] + 3, "the wall of wind drives the zombie back (" + String.format("%.1f", sgFoe.getZ() - surgeStart[4]) + " blocks)");
				check(Math.abs(sgCow.getZ() - surgeStart[5]) < 0.3, "it leaves the cow be (moved " + String.format("%.2f", sgCow.getZ() - surgeStart[5]) + ")");
				var crumbleCow = surgeMobs[3];
				check(crumbleCow.isAlive() && crumbleCow.getY() < surgeStart[3] - 0.4, "the cow sinks into the crumbling ground (down " + String.format("%.2f", surgeStart[3] - crumbleCow.getY()) + ")");
				for (var m : surgeMobs) if (m != null && !m.isRemoved()) m.discard();
				// A close look at the markings conjured creatures wear: flame, storm, frost and stone, side by side.
				ServerLevel sgLevel = ((ServerLevel) p.level());
				String[][] sgLook = {{"fire", "attribute:Fox", "Ember Fox"}, {"storm", "attribute:Wolf", "Storm Hound"}, {"ice", "attribute:Bear", "Frost Bear"}, {"stone", "", "Stone Golem"}};
				net.minecraft.world.entity.EntityType<?>[] sgTypes = {EntityType.FOX, EntityType.WOLF, EntityType.POLAR_BEAR, EntityType.IRON_GOLEM};
				p.omni$teleportTo(sgLevel, sgArena.getX() + 0.5, sgArena.getY(), sgArena.getZ() + 0.5, java.util.Set.of(), 0f, 0f, true);
				for (int i = 0; i < sgLook.length; i++) {
					com.omnispell.spell.Spell sgBeast = new com.omnispell.spell.Spell();
					sgBeast.type = "conjuration";
					sgBeast.tier = 3;
					sgBeast.code.element = sgLook[i][0];
					if (!sgLook[i][1].isEmpty()) sgBeast.words.add(sgLook[i][1]);
					sgBeast.name = sgLook[i][2];
					com.omnispell.spell.Conjuring.spawn(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), sgBeast), sgLook[i][2], 10, 20);
					final int sgK = i;
					for (var sgM : sgLevel.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, p.getBoundingBox().inflate(16), m -> m.getType() == sgTypes[sgK] && !m.isNoAi())) {
						sgM.setNoAi(true);
						sgM.omni$snapTo(sgArena.getX() + 0.5 - 2.85 + 1.9 * sgK, sgArena.getY(), sgArena.getZ() + 5.5, 180f, 0f);
						sgM.setYHeadRot(180f);
						surgeLook.add(sgM);
					}
				}
				check(surgeLook.size() >= 4, "four conjured creatures stand for a look at their markings (" + surgeLook.size() + ")");
				p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, new Vec3(sgArena.getX() + 0.5, sgArena.getY() + 0.9, sgArena.getZ() + 5.5));
			});
			context.waitTicks(12);
			context.takeScreenshot("38-element-markings");
			server.runOnServer(s -> {
				surgeLook.forEach(net.minecraft.world.entity.Entity::discard);
				player(s).omni$teleportTo(((ServerLevel) player(s).level()), cHome[0].x, cHome[0].y, cHome[0].z, java.util.Set.of(), 0f, 0f, true);
			});
			context.waitTicks(5);

			// ---- elements from the base word, constructs, the cleansing veil, and invisibility that shakes off pursuit
			net.minecraft.world.entity.Mob[] cageMobs = new net.minecraft.world.entity.Mob[2];
			float[] cageHealth = new float[1];
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel cgLevel = ((ServerLevel) p.level());
				BlockPos cgArena = BlockPos.containing(cHome[0]).offset(0, 0, -90);
				for (BlockPos pos : BlockPos.betweenClosed(cgArena.offset(-12, 0, -6), cgArena.offset(12, 8, 16))) cgLevel.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
				p.omni$teleportTo(cgLevel, cgArena.getX() + 0.5, cgArena.getY(), cgArena.getZ() + 0.5, java.util.Set.of(), 0f, 0f, true);
				p.removeAllEffects();
				// The base word decides the element, whatever the Oracle labelled it.
				String[][] cgLabels = {{"base:Water", "ice", "water"}, {"base:Earth", "nature", "stone"}, {"base:Lightning", "arcane", "storm"}, {"base:Thunder", "storm", "wind"}, {"base:Wave", "nature", "water"}, {"base:Memory", "arcane", "arcane"}};
				for (String[] row : cgLabels) {
					com.omnispell.spell.Spell cgSpell = new com.omnispell.spell.Spell();
					cgSpell.type = "attack";
					cgSpell.code.element = row[1];
					cgSpell.words.add(row[0]);
					check(row[2].equals(com.omnispell.spell.AttackForms.element(cgSpell)), row[0] + " labelled " + row[1] + " by the Oracle works as " + row[2] + " (" + com.omnispell.spell.AttackForms.element(cgSpell) + ")");
				}
				com.omnispell.spell.Spell cgRock = new com.omnispell.spell.Spell();
				cgRock.type = "attack";
				cgRock.tier = 4;
				cgRock.code.element = "nature";
				cgRock.words.addAll(java.util.List.of("base:Earth", "command:Envelop", "intention:Malice"));
				var cgCow = EntityType.COW.create(cgLevel);
				cgCow.omni$snapTo(cgArena.getX() + 8.5, cgArena.getY(), cgArena.getZ() + 0.5, 0f, 0f);
				cgLevel.addFreshEntity(cgCow);
				for (int i = 0; i < 6; i++) {
					cgCow.invulnerableTime = 0;
					com.omnispell.spell.CombatEffects.strike(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), cgRock), cgCow, 1, false);
				}
				check(!cgCow.hasEffect(MobEffects.POISON), "crushing rock never poisons");
				cgCow.discard();
				// Creature words no longer go in attack spells.
				check(!com.omnispell.data.WordBank.attributeFits("attack", com.omnispell.data.WordBank.word("attribute:Snake")) && com.omnispell.data.WordBank.attributeFits("conjuration", com.omnispell.data.WordBank.word("attribute:Snake")),
						"a creature word is refused in an attack spell and welcome in a conjuration");
				// Earth + Envelop + Malice, with no creature in it, conjures a cage on what you look at.
				com.omnispell.spell.Spell cgCage = new com.omnispell.spell.Spell();
				cgCage.type = "conjuration";
				cgCage.tier = 2;
				cgCage.code.element = "nature";
				cgCage.name = "Violet Enveloper";
				cgCage.description = "Summons a spiteful violet earth elemental to constrict and batter your opponent. It comes as a spirit. It bites what is close and casts the spell's magic at what is not.";
				cgCage.words.addAll(java.util.List.of("base:Earth", "command:Envelop", "intention:Malice", "attribute:Violet"));
				check("cage".equals(com.omnispell.spell.Masonry.structure(cgCage)), "Earth + Envelop + Malice conjures a cage, not a creature (" + com.omnispell.spell.Masonry.structure(cgCage) + ")");
				com.omnispell.spell.SpellCrafting.refresh(cgCage);
				check(cgCage.description.contains("barred cage") && !cgCage.description.contains("spirit"), "an older spell's description is brought up to date: " + cgCage.description);
				var cgFoe = EntityType.ZOMBIE.create(cgLevel);
				cgFoe.omni$snapTo(cgArena.getX() + 0.5, cgArena.getY(), cgArena.getZ() + 5.5, 180f, 0f);
				cgFoe.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 600, 9));
				cgFoe.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.FIRE_RESISTANCE, 600, 0));
				cgLevel.addFreshEntity(cgFoe);
				cageMobs[0] = cgFoe;
				cageHealth[0] = cgFoe.getHealth();
				p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, cgFoe.getBoundingBox().getCenter());
				check(com.omnispell.spell.Conjuring.spawn(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), cgCage), "Violet Enveloper", 10, 20), "the cage is conjured");
				int cgBars = 0;
				for (BlockPos pos : BlockPos.betweenClosed(cgArena.offset(-2, 0, 3), cgArena.offset(2, 4, 7))) if (cgLevel.getBlockState(pos).is(Blocks.IRON_BARS)) cgBars++;
				check(cgBars >= 8, "bars close around the zombie (" + cgBars + ")");
				// With a gentler intention the same words raise a shelter instead; with a creature named, a creature.
				com.omnispell.spell.Spell cgHut = new com.omnispell.spell.Spell();
				cgHut.type = "conjuration";
				cgHut.code.element = "ice";
				cgHut.words.addAll(java.util.List.of("base:Ice", "command:Envelop", "intention:Creation"));
				com.omnispell.spell.Spell cgBeast = new com.omnispell.spell.Spell();
				cgBeast.type = "conjuration";
				cgBeast.code.element = "arcane";
				cgBeast.name = "Crimson_Stormtalon";
				cgBeast.description = "Summons a malevolent crimson thunder-beast that lacerates enemies with crackling talons.";
				cgBeast.words.addAll(java.util.List.of("base:Thunder", "command:Sever", "intention:Malice", "attribute:Red"));
				check("shelter".equals(com.omnispell.spell.Masonry.structure(cgHut)) && com.omnispell.spell.Masonry.structure(cgBeast) == null
						&& "eagle".equals(com.omnispell.spell.Conjuring.bodyFor(cgBeast, "Crimson_Stormtalon").id()) && com.omnispell.spell.Conjuring.sonic(cgBeast),
						"Ice + Envelop + Creation is a shelter; the Crimson Stormtalon is an eagle that strikes with sound (" + com.omnispell.spell.Conjuring.bodyFor(cgBeast, "Crimson_Stormtalon").id() + ")");
				com.omnispell.spell.Spell cgStone = new com.omnispell.spell.Spell();
				cgStone.type = "conjuration";
				cgStone.code.element = "nature";
				cgStone.words.addAll(java.util.List.of("base:Earth", "command:Summon", "intention:Creation"));
				var cgBody = com.omnispell.spell.Conjuring.bodyFor(cgStone, null);
				check("golem".equals(cgBody.id()) && !cgBody.flies(), "an earth elemental is a golem, and walks");
				// The cleansing veil: Light + Disenchant + Concealment strips every effect and hides the one it cleans.
				com.omnispell.spell.Spell cgClean = new com.omnispell.spell.Spell();
				cgClean.id = "defense|test-cleanse";
				cgClean.type = "defense";
				cgClean.tier = 1;
				cgClean.code.type = "shield";
				cgClean.code.element = "light";
				cgClean.words.addAll(java.util.List.of("base:Light", "command:Disenchant", "intention:Concealment"));
				p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, new Vec3(p.getX() - 10, p.getY() + 30, p.getZ() - 10));
				p.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.POISON, 400, 0));
				p.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.DAMAGE_BOOST, 400, 0));
				PlayerStore.get(p).mana[com.omnispell.player.ManaPool.BARRIER.ordinal()] = 100;
				check("cleanse".equals(com.omnispell.spell.Defenses.form(cgClean)) && com.omnispell.spell.Defenses.cast(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), cgClean), 2), "Light + Disenchant + Concealment is cast");
				check(!p.hasEffect(MobEffects.POISON) && !p.hasEffect(MobEffects.DAMAGE_BOOST) && p.hasEffect(MobEffects.INVISIBILITY), "it strips poison and strength alike and leaves you invisible");
				// Invisible: a zombie hunting you loses you, until you strike it.
				var cgHunter = EntityType.ZOMBIE.create(cgLevel);
				cgHunter.omni$snapTo(cgArena.getX() - 8.5, cgArena.getY(), cgArena.getZ() + 0.5, 0f, 0f);
				cgHunter.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 600, 9));
				cgHunter.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.FIRE_RESISTANCE, 600, 0));
				cgLevel.addFreshEntity(cgHunter);
				cgHunter.setTarget(p);
				cageMobs[1] = cgHunter;
				com.omnispell.spell.Shroud.tick(s);
				check(cgHunter.getTarget() == null && p.getVisibilityPercent(cgHunter) == 0.0, "the zombie hunting you loses track of you when you turn invisible");
			});
			context.waitTicks(50);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				var cgFoe = cageMobs[0];
				var cgHunter = cageMobs[1];
				check(cgFoe.isRemoved() || cgFoe.getHealth() < cageHealth[0], "the caged zombie is smothered (" + cgFoe.getHealth() + " of " + cageHealth[0] + ")");
				check(cgHunter.getTarget() == null, "and it stays lost while you are unseen");
				p.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.INVISIBILITY, 200, 0));
				cgHunter.invulnerableTime = 0;
				boolean cgHit = cgHunter.omni$hurtServer(((ServerLevel) p.level()), p.damageSources().playerAttack(p), 4f);
				check(!com.omnispell.spell.Shroud.hiddenFrom(p, cgHunter) && com.omnispell.spell.Shroud.hiddenFrom(p, EntityType.ZOMBIE.create(p.level())), "strike it while invisible and it alone knows where you are (hit " + cgHit + ", invisible " + p.hasEffect(MobEffects.INVISIBILITY) + ", alive " + cgHunter.isAlive() + ")");
				for (var m : cageMobs) if (m != null && !m.isRemoved()) m.discard();
				p.removeAllEffects();
				p.setHealth(p.getMaxHealth());
				BlockPos cgArena = BlockPos.containing(cHome[0]).offset(0, 0, -90);
				for (BlockPos pos : BlockPos.betweenClosed(cgArena.offset(-3, 0, 2), cgArena.offset(3, 5, 8))) com.omnispell.spell.Masonry.breakBlock(((ServerLevel) p.level()), pos.immutable());
				p.omni$teleportTo(((ServerLevel) p.level()), cHome[0].x, cHome[0].y, cHome[0].z, java.util.Set.of(), 0f, 0f, true);
			});
			context.waitTicks(5);

			// ---- the forest portal: a frame of mossy stone, woken with an ender pearl, walked through both ways
			BlockPos[] fpOrigin = new BlockPos[1];
			net.minecraft.world.phys.Vec3[] fpArrival = new net.minecraft.world.phys.Vec3[1];
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel fpLevel = ((ServerLevel) p.level());
				BlockPos fpAt = BlockPos.containing(cHome[0]).offset(30, 0, -90);
				for (BlockPos pos : BlockPos.betweenClosed(fpAt.offset(-4, -1, -4), fpAt.offset(5, -1, 4))) fpLevel.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
				for (BlockPos pos : BlockPos.betweenClosed(fpAt.offset(-4, 0, -4), fpAt.offset(5, 6, 4))) fpLevel.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
				// four wide, five tall, no corners, of mixed mossy stone, sunk one into the floor like a Nether portal
				BlockPos fpIn = fpAt; // the inside's lower corner
				for (int a = 0; a <= 1; a++) {
					fpLevel.setBlockAndUpdate(fpIn.offset(a, -1, 0), Blocks.MOSS_BLOCK.defaultBlockState());
					fpLevel.setBlockAndUpdate(fpIn.offset(a, 3, 0), Blocks.MOSSY_COBBLESTONE.defaultBlockState());
				}
				for (int h = 0; h <= 2; h++) {
					fpLevel.setBlockAndUpdate(fpIn.offset(-1, h, 0), Blocks.MOSSY_STONE_BRICKS.defaultBlockState());
					fpLevel.setBlockAndUpdate(fpIn.offset(2, h, 0), Blocks.MOSSY_COBBLESTONE.defaultBlockState());
				}
				fpOrigin[0] = fpIn;
				p.omni$teleportTo(fpLevel, fpAt.getX() + 1.0, fpAt.getY(), fpAt.getZ() + 3.5, java.util.Set.of(), 180f, 0f, true);
				fpLevel.setBlockAndUpdate(fpIn.offset(2, 1, 0), Blocks.STONE.defaultBlockState());
				check(!com.omnispell.realm.ForestPortalBlock.light(fpLevel, fpIn.offset(-1, 1, 0)), "a frame with a plain stone in it does not wake");
				fpLevel.setBlockAndUpdate(fpIn.offset(2, 1, 0), Blocks.MOSSY_COBBLESTONE.defaultBlockState());
				check(com.omnispell.realm.ForestPortalBlock.light(fpLevel, fpIn.offset(-1, 1, 0)), "a whole frame of mossy stone wakes");
				int fpLit = 0;
				for (int a = 0; a <= 1; a++) for (int h = 0; h <= 2; h++) if (fpLevel.getBlockState(fpIn.offset(a, h, 0)).is(OmniItems.FOREST_PORTAL)) fpLit++;
				check(fpLit == 6, "the inside fills with portal (" + fpLit + " of 6)");
			});
			context.waitTicks(10);
			context.takeScreenshot("39-forest-portal");
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel fpLevel = ((ServerLevel) p.level());
				BlockPos fpIn = fpOrigin[0];
				fpLevel.destroyBlock(fpIn.offset(0, 3, 0), false);
			});
			context.waitTicks(5);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel fpLevel = ((ServerLevel) p.level());
				BlockPos fpIn = fpOrigin[0];
				check(fpLevel.getBlockState(fpIn).isAir() && fpLevel.getBlockState(fpIn.offset(1, 2, 0)).isAir(), "break the frame and the portal goes out");
				fpLevel.setBlockAndUpdate(fpIn.offset(0, 3, 0), Blocks.MOSS_BLOCK.defaultBlockState());
				check(com.omnispell.realm.ForestPortalBlock.light(fpLevel, fpIn.offset(0, 3, 0)), "mended, it wakes again");
				p.omni$teleportTo(fpLevel, fpIn.getX() + 0.5, fpIn.getY(), fpIn.getZ() + 0.5, java.util.Set.of(), 0f, 0f, true);
			});
			context.waitTicks(60);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				check(com.omnispell.realm.Realms.isForest(p.level()), "walking into it carries you to the Enchanted Forest");
				BlockPos fpBack = null; // the portal itself: something in the forest may have shoved the player off it while the world loaded
				for (BlockPos fpSpot : BlockPos.betweenClosed(p.blockPosition().offset(-6, -6, -6), p.blockPosition().offset(6, 6, 6))) {
					if (p.level().getBlockState(fpSpot).is(OmniItems.FOREST_PORTAL) && !p.level().getBlockState(fpSpot.below()).is(OmniItems.FOREST_PORTAL)) {
						fpBack = fpSpot.immutable();
						break;
					}
				}
				check(fpBack != null, "a portal back stands where you arrive (you at " + p.position() + " in " + p.level().getBlockState(p.blockPosition()) + ", it at " + fpBack + ", last hurt by " + p.getLastHurtByMob() + ")");
				fpArrival[0] = Vec3.atBottomCenterOf(fpBack);
				p.omni$teleportTo(((ServerLevel) p.level()), p.getX() + 0.0, p.getY(), p.getZ() + 3.0, java.util.Set.of(), 0f, 0f, true);
			});
			context.waitTicks(40);
			server.runOnServer(s -> {
				ServerPlayer p = player(s); // back to where you came out (stepping aside can drop you off the portal's ledge)
				p.omni$teleportTo(((ServerLevel) p.level()), fpArrival[0].x, fpArrival[0].y, fpArrival[0].z, java.util.Set.of(), 0f, 0f, true);
			});
			context.waitTicks(60);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				check(p.level().dimension() == net.minecraft.world.level.Level.OVERWORLD && p.blockPosition().distManhattan(fpOrigin[0]) <= 3, "walking into that one brings you back to the first (" + p.level().dimension().location() + ")");
				p.omni$teleportTo(s.overworld(), cHome[0].x, cHome[0].y, cHome[0].z, java.util.Set.of(), 0f, 0f, true);
			});
			context.waitTicks(20);

			// ---- the Pet Shell: holds one tamed animal, whole, and lets it out again
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel psLevel = ((ServerLevel) p.level());
				BlockPos psAt = p.blockPosition();
				ItemStack psKept = p.getItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND).copy();
				p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(OmniItems.PET_SHELL));
				var psWild = EntityType.WOLF.create(psLevel);
				psWild.omni$snapTo(psAt.getX() + 2.5, psAt.getY(), psAt.getZ() + 0.5, 0f, 0f);
				psLevel.addFreshEntity(psWild);
				com.omnispell.item.PetShellItem.capture(p, net.minecraft.world.InteractionHand.MAIN_HAND, psWild);
				check(psWild.isAlive() && !com.omnispell.item.PetShellItem.full(p.getMainHandItem()), "a wild wolf will not go into a Pet Shell");
				var psCow = EntityType.COW.create(psLevel);
				check(!com.omnispell.item.PetShellItem.tamedBy(p, psCow), "nor will a cow");
				psWild.tame(p);
				psWild.setCustomName(net.minecraft.network.chat.Component.literal("Biscuit"));
				psWild.setHealth(11f);
				java.util.UUID psId = psWild.getUUID();
				com.omnispell.item.PetShellItem.capture(p, net.minecraft.world.InteractionHand.MAIN_HAND, psWild);
				ItemStack psShell = p.getMainHandItem();
				check(psWild.isRemoved() && com.omnispell.item.PetShellItem.full(psShell) && psShell.getHoverName().getString().equals("Shell of Biscuit"), "a tamed wolf goes in, and the shell takes its name (" + psShell.getHoverName().getString() + ")");
				var psOther = EntityType.CAT.create(psLevel);
				psOther.omni$snapTo(psAt.getX() + 2.5, psAt.getY(), psAt.getZ() + 2.5, 0f, 0f);
				psLevel.addFreshEntity(psOther);
				psOther.tame(p);
				com.omnispell.item.PetShellItem.capture(p, net.minecraft.world.InteractionHand.MAIN_HAND, psOther);
				check(psOther.isAlive(), "a full shell takes no second pet");
				psOther.discard();
				var psHit = new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(psAt.below()).add(2, 0.5, 0), net.minecraft.core.Direction.UP, psAt.below().offset(2, 0, 0), false);
				psShell.useOn(new net.minecraft.world.item.context.UseOnContext(p, net.minecraft.world.InteractionHand.MAIN_HAND, psHit));
				var psBack = psLevel.getEntity(psId);
				check(psBack instanceof net.minecraft.world.entity.animal.Wolf w && w.isTame() && w.isOwnedBy(p) && Math.abs(w.getHealth() - 11f) < 0.01f && "Biscuit".equals(w.getName().getString()),
						"let out, it is the same wolf: tame, yours, named, at the health it had");
				check(!com.omnispell.item.PetShellItem.full(p.getMainHandItem()) && p.getMainHandItem().is(OmniItems.PET_SHELL) && p.getMainHandItem().getHoverName().getString().equals("Pet Shell"), "and the shell is empty and plain again");
				if (psBack != null) psBack.discard();
				p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, psKept);
			});
			context.waitTicks(5);

			// ---- conjured masonry fades completely: deck, rails (walls that reshape to join their neighbours) and lanterns
			BlockPos[] fadeAt = new BlockPos[1];
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel fdLevel = ((ServerLevel) p.level());
				BlockPos fdAt = BlockPos.containing(cHome[0]).offset(-30, 0, -90);
				for (BlockPos pos : BlockPos.betweenClosed(fdAt.offset(-4, -3, -24), fdAt.offset(4, -3, 2))) fdLevel.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
				for (BlockPos pos : BlockPos.betweenClosed(fdAt.offset(-4, -2, -24), fdAt.offset(4, 6, 2))) fdLevel.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
				fdLevel.setBlockAndUpdate(fdAt.below(), Blocks.STONE.defaultBlockState());
				p.omni$teleportTo(fdLevel, fdAt.getX() + 0.5, fdAt.getY(), fdAt.getZ() + 0.5, java.util.Set.of(), 180f, 0f, true);
				com.omnispell.spell.Spell fdBridge = new com.omnispell.spell.Spell();
				fdBridge.type = "conjuration";
				fdBridge.tier = 1;
				fdBridge.code.element = "stone";
				fdBridge.words.add("attribute:Bridge");
				com.omnispell.spell.Masonry.lifeOverride = 60;
				check(com.omnispell.spell.Conjuring.spawn(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), fdBridge), "Bridge", 8, 20), "a short-lived bridge is conjured");
				com.omnispell.spell.Masonry.lifeOverride = 0;
				int fdWalls = 0;
				for (BlockPos pos : BlockPos.betweenClosed(fdAt.offset(-4, -2, -24), fdAt.offset(4, 4, 0))) if (fdLevel.getBlockState(pos).is(Blocks.STONE_BRICK_WALL)) fdWalls++;
				check(fdWalls >= 10, "it has railings of stone brick wall (" + fdWalls + ")");
				fadeAt[0] = fdAt;
			});
			context.waitTicks(80);
			server.runOnServer(s -> {
				ServerLevel fdLevel = ((ServerLevel) player(s).level());
				BlockPos fdAt = fadeAt[0];
				int fdLeft = 0;
				for (BlockPos pos : BlockPos.betweenClosed(fdAt.offset(-4, -2, -24), fdAt.offset(4, 4, 0))) {
					var st = fdLevel.getBlockState(pos);
					if (st.is(Blocks.STONE_BRICK_WALL) || st.is(Blocks.STONE_BRICKS) || st.is(Blocks.LANTERN) || st.getBlock() instanceof net.minecraft.world.level.block.StainedGlassBlock) fdLeft++;
				}
				check(fdLeft == 0, "when its time is up, all of it is gone, railings and lanterns too (" + fdLeft + " left)");
				// A conjured thunderbird is a parrot underneath, but it never settles on its caster's shoulder.
				ServerPlayer p = player(s);
				com.omnispell.spell.Spell fdBird = new com.omnispell.spell.Spell();
				fdBird.type = "conjuration";
				fdBird.tier = 3;
				fdBird.code.element = "arcane";
				fdBird.name = "Crimson_Stormtalon";
				fdBird.words.addAll(java.util.List.of("base:Thunder", "command:Sever", "intention:Malice", "attribute:Red"));
				com.omnispell.spell.Conjuring.spawn(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), fdBird), "Crimson_Stormtalon", 10, 20);
				var fdParrots = fdLevel.getEntitiesOfClass(net.minecraft.world.entity.animal.Parrot.class, p.getBoundingBox().inflate(16));
				check(!fdParrots.isEmpty() && fdParrots.stream().allMatch(bird -> ((com.omnispell.mixin.MobGoalsAccessor) bird).omnispell$goalSelector().getAvailableGoals().stream()
						.noneMatch(g -> g.getGoal() instanceof net.minecraft.world.entity.ai.goal.LandOnOwnersShoulderGoal)), "a conjured bird never perches on its caster's shoulder (" + fdParrots.size() + " birds)");
				fdParrots.forEach(net.minecraft.world.entity.Entity::discard);
				player(s).omni$teleportTo(fdLevel, cHome[0].x, cHome[0].y, cHome[0].z, java.util.Set.of(), 0f, 0f, true);
			});
			context.waitTicks(5);

			// ---- a jockey: a weapon word with a creature word calls the warrior riding the creature
			java.util.List<net.minecraft.world.entity.Entity> jkMobs = new java.util.ArrayList<>();
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel jkLevel = ((ServerLevel) p.level());
				BlockPos jkAt = BlockPos.containing(cHome[0]).offset(-30, 0, -90);
				for (BlockPos pos : BlockPos.betweenClosed(jkAt.offset(-5, -1, -8), jkAt.offset(5, -1, 3))) jkLevel.setBlockAndUpdate(pos, Blocks.GRASS_BLOCK.defaultBlockState());
				for (BlockPos pos : BlockPos.betweenClosed(jkAt.offset(-5, 0, -8), jkAt.offset(5, 5, 3))) jkLevel.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
				p.omni$teleportTo(jkLevel, jkAt.getX() + 0.5, jkAt.getY(), jkAt.getZ() + 0.5, java.util.Set.of(), 180f, 10f, true);
				com.omnispell.spell.Spell jkSpell = new com.omnispell.spell.Spell();
				jkSpell.type = "conjuration";
				jkSpell.tier = 3;
				jkSpell.code.element = "shadow";
				jkSpell.words.addAll(java.util.List.of("base:Shadow", "command:Summon", "intention:Malice", "attribute:Cat", "attribute:Bow"));
				com.omnispell.spell.Spell jkPlain = new com.omnispell.spell.Spell();
				jkPlain.type = "conjuration";
				jkPlain.tier = 3;
				jkPlain.words.addAll(java.util.List.of("base:Shadow", "command:Summon", "intention:Malice", "attribute:Bow"));
				check(com.omnispell.spell.Conjuring.mountFor(jkSpell) != null && com.omnispell.spell.Casting.manaCost(jkSpell) > com.omnispell.spell.Casting.manaCost(jkPlain) * 1.4,
						"Cat + Bow is a jockey, and costs more than an archer alone (" + com.omnispell.spell.Casting.manaCost(jkSpell) + " vs " + com.omnispell.spell.Casting.manaCost(jkPlain) + ")");
				check(com.omnispell.spell.Conjuring.describe(jkSpell, "Shadow Rider").contains("riding"), "the book says it rides: " + com.omnispell.spell.Conjuring.describe(jkSpell, "Shadow Rider"));
				// A flyer cannot carry a warrior: Bird + Bow is a bird that looses arrows, Snake + Sword a serpent with claws.
				com.omnispell.spell.Spell jkHawk = new com.omnispell.spell.Spell();
				jkHawk.type = "conjuration";
				jkHawk.tier = 3;
				jkHawk.words.addAll(java.util.List.of("base:Air", "command:Summon", "intention:Malice", "attribute:Bird", "attribute:Bow"));
				com.omnispell.spell.Spell jkWyrm = new com.omnispell.spell.Spell();
				jkWyrm.type = "conjuration";
				jkWyrm.tier = 3;
				jkWyrm.words.addAll(java.util.List.of("base:Water", "command:Summon", "intention:Malice", "attribute:Snake", "attribute:Sword"));
				check("bird".equals(com.omnispell.spell.Conjuring.bodyFor(jkHawk, null).id()) && "bow".equals(com.omnispell.spell.Conjuring.gift(jkHawk)) && com.omnispell.spell.Conjuring.mountFor(jkHawk) == null
						&& "serpent".equals(com.omnispell.spell.Conjuring.bodyFor(jkWyrm, null).id()) && "sword".equals(com.omnispell.spell.Conjuring.gift(jkWyrm))
						&& com.omnispell.spell.Conjuring.describe(jkWyrm, "Tide Wyrm").contains("claws"),
						"Bird + Bow is a bird that looses arrows; Snake + Sword a serpent with slashing claws: " + com.omnispell.spell.Conjuring.describe(jkWyrm, "Tide Wyrm"));
				check(com.omnispell.spell.Conjuring.spawn(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), jkSpell), "Shadow Rider", 10, 20), "the jockey is conjured");
				var jkRiders = jkLevel.getEntitiesOfClass(net.minecraft.world.entity.monster.AbstractSkeleton.class, p.getBoundingBox().inflate(10));
				check(!jkRiders.isEmpty() && jkRiders.get(0).getVehicle() instanceof net.minecraft.world.entity.animal.Ocelot,
						"an archer comes riding a great cat (" + (jkRiders.isEmpty() ? "no archer" : String.valueOf(jkRiders.get(0).getVehicle())) + ")");
				for (var r : jkRiders) {
					jkMobs.add(r);
					if (r.getVehicle() != null) jkMobs.add(r.getVehicle());
				}
			});
			context.waitTicks(15);
			context.takeScreenshot("40-jockey");
			server.runOnServer(s -> {
				for (var e : jkMobs) if (!e.isRemoved()) e.discard();
				player(s).omni$teleportTo(((ServerLevel) player(s).level()), cHome[0].x, cHome[0].y, cHome[0].z, java.util.Set.of(), 0f, 0f, true);
			});
			context.waitTicks(5);

			// ---- a boss walled off underground cannot reach a player standing above it
			net.minecraft.world.entity.Mob[] bsBoss = new net.minecraft.world.entity.Mob[1];
			float[] bsHealth = new float[1];
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel bsLevel = ((ServerLevel) p.level());
				BlockPos bsAt = BlockPos.containing(cHome[0]).offset(60, 0, -90);
				for (BlockPos pos : BlockPos.betweenClosed(bsAt.offset(-6, -12, -6), bsAt.offset(6, -1, 6))) bsLevel.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
				for (BlockPos pos : BlockPos.betweenClosed(bsAt.offset(-6, 0, -6), bsAt.offset(6, 5, 6))) bsLevel.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
				for (BlockPos pos : BlockPos.betweenClosed(bsAt.offset(-2, -9, -2), bsAt.offset(2, -6, 2))) bsLevel.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState()); // a sealed chamber below
				p.omni$teleportTo(bsLevel, bsAt.getX() + 0.5, bsAt.getY(), bsAt.getZ() + 0.5, java.util.Set.of(), 0f, 0f, true);
				p.setHealth(p.getMaxHealth());
				p.removeAllEffects();
				bsBoss[0] = com.omnispell.boss.Bosses.spawn(bsLevel, Vec3.atBottomCenterOf(bsAt.offset(0, -9, 0)), com.omnispell.boss.BossDef.ALL.get("frostweaver_arachne"));
				bsBoss[0].setNoAi(true);
				bsHealth[0] = p.getHealth();
			});
			context.waitTicks(400);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				check(p.getHealth() >= bsHealth[0] && bsBoss[0].getTarget() == null && !p.hasEffect(MobEffects.MOVEMENT_SLOWDOWN),
						"a boss sealed underground leaves the player above alone (health " + p.getHealth() + ", target " + bsBoss[0].getTarget() + ")");
				bsBoss[0].discard();
				p.omni$teleportTo(((ServerLevel) p.level()), cHome[0].x, cHome[0].y, cHome[0].z, java.util.Set.of(), 0f, 0f, true);
			});
			context.waitTicks(5);

			// ---- a colour word conjures a being of that colour; the shelter's doorway is hardened air you crouch through
			java.util.List<net.minecraft.world.entity.Entity> hkMobs = new java.util.ArrayList<>();
			// Go there first and let that ground load: creatures spawned in the same instant as a long teleport land in an unloaded patch.
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				BlockPos preKnight = BlockPos.containing(cHome[0]).offset(-60, 0, -90);
				p.omni$teleportTo(((ServerLevel) p.level()), preKnight.getX() + 0.5, preKnight.getY() + 1, preKnight.getZ() + 0.5, java.util.Set.of(), 0f, 0f, true);
			});
			context.waitTicks(30);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel hkLevel = ((ServerLevel) p.level());
				BlockPos hkAt = BlockPos.containing(cHome[0]).offset(-60, 0, -90);
				for (BlockPos pos : BlockPos.betweenClosed(hkAt.offset(-6, -1, -8), hkAt.offset(6, -1, 4))) hkLevel.setBlockAndUpdate(pos, Blocks.GRASS_BLOCK.defaultBlockState());
				for (BlockPos pos : BlockPos.betweenClosed(hkAt.offset(-6, 0, -8), hkAt.offset(6, 6, 4))) hkLevel.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
				p.omni$teleportTo(hkLevel, hkAt.getX() + 0.5, hkAt.getY(), hkAt.getZ() + 0.5, java.util.Set.of(), 180f, 10f, true);
				// Space + Shield + Warding + Yellow + Maxima: a giant yellow hollow knight, not a shelter.
				com.omnispell.spell.Spell hkSpell = new com.omnispell.spell.Spell();
				hkSpell.type = "conjuration";
				hkSpell.tier = 4;
				hkSpell.code.element = "void";
				hkSpell.name = "Yellow Guardian";
				hkSpell.description = "Summons a radiant yellow guardian that shields you from harm.";
				hkSpell.words.addAll(java.util.List.of("base:Space", "command:Shield", "intention:Warding", "attribute:Yellow", "charge:Maxima (Amplify power)"));
				check(com.omnispell.spell.Masonry.structure(hkSpell) == null && "hollow_knight".equals(com.omnispell.spell.Conjuring.bodyFor(hkSpell, "Yellow Guardian").id()),
						"Space + Shield + Warding + Yellow is a hollow knight, not a shelter (" + com.omnispell.spell.Masonry.structure(hkSpell) + ")");
				com.omnispell.spell.Spell hkSprite = new com.omnispell.spell.Spell();
				hkSprite.type = "conjuration";
				hkSprite.code.element = "fire";
				hkSprite.words.addAll(java.util.List.of("base:Fire", "command:Summon", "intention:Malice", "attribute:Blue"));
				check("spirit".equals(com.omnispell.spell.Conjuring.bodyFor(hkSprite, null).id()) && com.omnispell.spell.Conjuring.describe(hkSprite, "Blue Wisp").contains("sprite of blue"),
						"a colour word with no creature calls a featureless sprite of that colour: " + com.omnispell.spell.Conjuring.describe(hkSprite, "Blue Wisp"));
				com.omnispell.spell.Spell hkPlain = new com.omnispell.spell.Spell();
				hkPlain.type = "conjuration";
				hkPlain.tier = 4;
				hkPlain.words.addAll(java.util.List.of("base:Light", "command:Shield", "intention:Warding", "attribute:Yellow", "charge:Maxima (Amplify power)"));
				check(com.omnispell.spell.Masonry.alsoShelter(hkSpell) && !com.omnispell.spell.Masonry.alsoShelter(hkPlain), "Space, a mighty base word, raises the shelter as well; Light does not");
				check(com.omnispell.spell.Conjuring.spawn(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), hkSpell), "Yellow Guardian", 10, 20), "the hollow knight is conjured");
				int hkWalls = 0;
				for (BlockPos pos : BlockPos.betweenClosed(hkAt.offset(-5, 0, -5), hkAt.offset(5, 5, 5))) if (com.omnispell.spell.Masonry.isConjured(p.level(), pos.immutable())) hkWalls++;
				check(hkWalls >= 40, "and a shelter rises around the caster with it (" + hkWalls + " blocks)");
				for (BlockPos pos : BlockPos.betweenClosed(hkAt.offset(-5, -1, -5), hkAt.offset(5, 5, 5))) com.omnispell.spell.Masonry.breakBlock(hkLevel, pos.immutable());
				var hkKnights = hkLevel.getEntitiesOfClass(net.minecraft.world.entity.monster.AbstractSkeleton.class, p.getBoundingBox().inflate(14),
						x -> x.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).is(Items.LEATHER_CHESTPLATE));
				var hkKnight = hkKnights.isEmpty() ? null : hkKnights.get(0);
				check(hkKnight != null && hkKnight.hasEffect(MobEffects.INVISIBILITY) && hkKnight.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND).is(Items.SHIELD)
						&& hkKnight.getMainHandItem().is(Items.IRON_SWORD) && !com.omnispell.spell.Masonry.isConjured(hkKnight.level(), hkKnight.blockPosition()) && !com.omnispell.spell.Masonry.isConjured(hkKnight.level(), hkKnight.blockPosition().above(3)),
						"it is an unseen body in coloured armour, sword and shield in hand, standing guard outside the shelter"
						+ (hkKnight == null ? " (no knight found among " + hkLevel.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, p.getBoundingBox().inflate(14)).size() + " creatures)"
						: " (invisible " + hkKnight.hasEffect(MobEffects.INVISIBILITY) + ", offhand " + hkKnight.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND) + ", main " + hkKnight.getMainHandItem() + ", at " + hkKnight.blockPosition() + ")"));
				if (hkKnight != null) {
					hkKnight.setNoAi(true);
					hkKnight.omni$snapTo(hkAt.getX() + 0.5, hkAt.getY(), hkAt.getZ() - 4.5, 0f, 0f);
					hkMobs.add(hkKnight);
				}
				// Hardened air: solid to a player, open to one crouching, still a floor for one standing on it.
				BlockPos hkAir = hkAt.offset(3, 0, 0);
				hkLevel.setBlockAndUpdate(hkAir, OmniItems.HARDENED_AIR.defaultBlockState());
				var hkShape = OmniItems.HARDENED_AIR.defaultBlockState();
				boolean solidUpright = !hkShape.getCollisionShape(hkLevel, hkAir, net.minecraft.world.phys.shapes.CollisionContext.of(p)).isEmpty();
				p.setShiftKeyDown(true);
				boolean openCrouched = hkShape.getCollisionShape(hkLevel, hkAir, net.minecraft.world.phys.shapes.CollisionContext.of(p)).isEmpty();
				p.omni$teleportTo(hkLevel, hkAir.getX() + 0.5, hkAir.getY() + 1.0, hkAir.getZ() + 0.5, java.util.Set.of(), 180f, 10f, true);
				boolean floorCrouched = !hkShape.getCollisionShape(hkLevel, hkAir, net.minecraft.world.phys.shapes.CollisionContext.of(p)).isEmpty();
				p.setShiftKeyDown(false);
				check(solidUpright && openCrouched && floorCrouched, "hardened air is solid, but crouch and you walk through it; standing on it you stay up (" + solidUpright + ", " + openCrouched + ", " + floorCrouched + ")");
				hkLevel.setBlockAndUpdate(hkAir, Blocks.AIR.defaultBlockState());
				p.omni$teleportTo(hkLevel, hkAt.getX() + 0.5, hkAt.getY(), hkAt.getZ() + 0.5, java.util.Set.of(), 180f, 10f, true);
				// A shelter with no colour word: its doorway is hardened air.
				com.omnispell.spell.Spell hkHut = new com.omnispell.spell.Spell();
				hkHut.type = "conjuration";
				hkHut.code.element = "ice";
				hkHut.words.addAll(java.util.List.of("base:Ice", "command:Shield", "intention:Warding"));
				check("shelter".equals(com.omnispell.spell.Masonry.structure(hkHut)) && com.omnispell.spell.Conjuring.spawn(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), hkHut), "Ice Hut", 10, 20), "Ice + Shield + Warding raises a shelter");
				int hkDoor = 0;
				for (BlockPos pos : BlockPos.betweenClosed(hkAt.offset(-4, 0, -4), hkAt.offset(4, 2, 4))) if (hkLevel.getBlockState(pos).is(OmniItems.HARDENED_AIR)) hkDoor++;
				check(hkDoor >= 2, "its doorway is hardened air (" + hkDoor + " blocks)");
				p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, new Vec3(hkAt.getX() + 0.5, hkAt.getY() + 2.0, hkAt.getZ() - 4.5));
			});
			context.waitTicks(15);
			context.takeScreenshot("41-hollow-knight");
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				for (var e : hkMobs) if (!e.isRemoved()) e.discard();
				BlockPos hkAt = BlockPos.containing(cHome[0]).offset(-60, 0, -90);
				for (BlockPos pos : BlockPos.betweenClosed(hkAt.offset(-5, -1, -5), hkAt.offset(5, 5, 5))) com.omnispell.spell.Masonry.breakBlock(((ServerLevel) p.level()), pos.immutable());
				p.omni$teleportTo(((ServerLevel) p.level()), cHome[0].x, cHome[0].y, cHome[0].z, java.util.Set.of(), 0f, 0f, true);
			});
			context.waitTicks(5);

			// ---- bridges do what their spells claim, and a bridge that claims nothing stays plain
			net.minecraft.world.entity.Mob[] brFoes = new net.minecraft.world.entity.Mob[2];
			BlockPos[] brAt = new BlockPos[4];
			// Go there first and let that ground load: creatures spawned in the same instant as a long teleport land in an unloaded patch.
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				BlockPos preBridge = BlockPos.containing(cHome[0]).offset(108, 0, -100);
				p.omni$teleportTo(((ServerLevel) p.level()), preBridge.getX() + 0.5, preBridge.getY() + 1, preBridge.getZ() + 0.5, java.util.Set.of(), 0f, 0f, true);
			});
			context.waitTicks(30);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel brLevel = ((ServerLevel) p.level());
				java.util.function.Function<String[], com.omnispell.spell.Spell> brMake = parts -> {
					com.omnispell.spell.Spell made = new com.omnispell.spell.Spell();
					made.type = "conjuration";
					made.tier = 2;
					made.code.type = "summon";
					made.code.primaryValue = 20;
					made.code.duration = 3;
					made.code.element = parts[0];
					made.words.addAll(java.util.List.of(parts[1].split(",")));
					made.description = parts[2];
					made.effect = parts[3];
					if (!parts[4].isEmpty()) made.code.modifiers.addAll(java.util.List.of(parts[4].split(",")));
					return made;
				};
				// The friend's bridges, word for word as the Oracle made them.
				com.omnispell.spell.Spell brGate = brMake.apply(new String[]{"neutral", "base:Metal,command:Shield,intention:Warding,attribute:Bridge",
						"Summons a fortified metallic construct that strikes foes and shields you from harm.",
						"Materializes an Iron Bulwark for 3 turns that attacks the enemy for 15 damage each turn. While active, the metallic ward grants 6 fortify, reducing incoming damage from all enemy attacks.",
						"summoned_creature:15:3:Iron_Bulwark,fortify:6:3"});
				com.omnispell.spell.Spell brSpike = brMake.apply(new String[]{"neutral", "base:Metal,command:Fracture,intention:Binding,attribute:Bridge",
						"Summons a jagged construct of fractured iron shards bound into an arching span that attacks foes and reinforces your defense.",
						"Conjures an Iron Span-Construct for 3 turns that strikes for 20 neutral damage each turn. While active, the magnetic binding also fortifies you, reducing incoming damage by 6.",
						"summoned_creature:20:3:Iron Span-Construct,fortify:6:3"});
				com.omnispell.spell.Spell brMoss = brMake.apply(new String[]{"nature", "base:Nature,command:Solidify,intention:Soothing,attribute:Bridge",
						"Summons a living bridge-golem of solidified timber and moss that strikes foes while soothing your wounds.",
						"Materializes a Mossbridge Golem that deals 15 nature damage per turn for 3 turns. Its soothing connection heals you for 30% of all damage it inflicts.",
						"summoned_creature:15:3:Mossbridge Golem,soul_link:30:3"});
				com.omnispell.spell.Spell brPlain = brMake.apply(new String[]{"earth", "base:Earth,command:Summon,intention:Creation,attribute:Bridge",
						"Conjures a sturdy stone bridge across the gap.", "", ""});
				var tGate = com.omnispell.spell.Masonry.bridgeToggles(brGate);
				var tSpike = com.omnispell.spell.Masonry.bridgeToggles(brSpike);
				var tMoss = com.omnispell.spell.Masonry.bridgeToggles(brMoss);
				var tPlain = com.omnispell.spell.Masonry.bridgeToggles(brPlain);
				check(tGate.contains("spikes") && tGate.contains("gated") && !tGate.contains("snare"), "Metal + Shield + Warding + Bridge strikes and protects: " + tGate);
				check(tSpike.contains("spikes") && tSpike.contains("snare") && !tSpike.contains("gated"), "Metal + Fracture + Binding + Bridge strikes and binds: " + tSpike);
				check(tMoss.contains("spikes") && tMoss.contains("mend") && !tMoss.contains("gated"), "Nature + Solidify + Soothing + Bridge strikes and soothes: " + tMoss);
				check(tPlain.isEmpty(), "a bridge that claims nothing is a plain bridge: " + tPlain);
				check(com.omnispell.spell.Conjuring.describe(brGate, "Iron Bulwark").contains("gate at each end") && com.omnispell.spell.Conjuring.describe(brGate, "Iron Bulwark").contains("Spikes of iron"),
						"the book says what the bridge does: " + com.omnispell.spell.Conjuring.describe(brGate, "Iron Bulwark"));
				// Build all four over pits, facing north.
				com.omnispell.spell.Spell[] brSpells = {brGate, brSpike, brMoss, brPlain};
				com.omnispell.spell.Masonry.lifeOverride = 400;
				for (int i = 0; i < 4; i++) {
					BlockPos brHere = BlockPos.containing(cHome[0]).offset(90 + 12 * i, 0, -90); // close together, so all stay loaded around the player
					for (BlockPos pos : BlockPos.betweenClosed(brHere.offset(-4, -8, -40), brHere.offset(4, 7, -1))) brLevel.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
					for (BlockPos pos : BlockPos.betweenClosed(brHere.offset(-3, -1, 0), brHere.offset(3, -1, 3))) brLevel.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
					for (BlockPos pos : BlockPos.betweenClosed(brHere.offset(-3, 0, 0), brHere.offset(3, 5, 3))) brLevel.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
					p.omni$teleportTo(brLevel, brHere.getX() + 0.5, brHere.getY(), brHere.getZ() + 0.5, java.util.Set.of(), 180f, 0f, true);
					check(com.omnispell.spell.Conjuring.spawn(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), brSpells[i]), "Bridge " + i, 15, 3), "bridge " + i + " is conjured");
					brAt[i] = brHere;
				}
				com.omnispell.spell.Masonry.lifeOverride = 0;
				int brGates = 0;
				for (BlockPos pos : BlockPos.betweenClosed(brAt[0].offset(-3, -1, -40), brAt[0].offset(3, 1, -1))) if (brLevel.getBlockState(pos).getBlock() instanceof net.minecraft.world.level.block.FenceGateBlock) brGates++;
				check(brGates >= 6 && !brLevel.getBlockState(brAt[0].offset(0, 2, -5)).isAir(), "the protecting bridge is a roofed tunnel with gates at both ends (" + brGates + " gates)");
				// A zombie on the striking-binding bridge, and one on the plain bridge.
				for (int k = 0; k < 2; k++) {
					var foe = EntityType.ZOMBIE.create(brLevel);
					BlockPos on = brAt[k == 0 ? 1 : 3].offset(0, 0, -8);
					foe.omni$snapTo(on.getX() + 0.5, on.getY(), on.getZ() + 0.5, 0f, 0f);
					foe.setNoAi(true);
					foe.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.FIRE_RESISTANCE, 600, 0));
					brLevel.addFreshEntity(foe);
					brFoes[k] = foe;
				}
				// The caster waits on the platform of the soothing bridge, between the two zombies.
				p.removeAllEffects();
				p.omni$teleportTo(brLevel, brAt[2].getX() + 0.5, brAt[2].getY(), brAt[2].getZ() + 1.5, java.util.Set.of(), 180f, 0f, true);
			});
			context.waitTicks(45);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				var spiked = brFoes[0];
				var plain = brFoes[1];
				check(spiked.getHealth() < spiked.getMaxHealth() && spiked.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) && spiked.getEffect(MobEffects.MOVEMENT_SLOWDOWN).getAmplifier() >= 3,
						"a zombie on the jagged bridge is spiked and held fast (" + spiked.getHealth() + " of " + spiked.getMaxHealth() + ")");
				check(plain.getHealth() >= plain.getMaxHealth() && !plain.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "one on the plain bridge is left alone");
				check(!p.hasEffect(MobEffects.REGENERATION), "off the soothing bridge, you do not mend");
				p.omni$teleportTo(((ServerLevel) p.level()), brAt[2].getX() + 0.5, brAt[2].getY(), brAt[2].getZ() - 5.5, java.util.Set.of(), 180f, 0f, true);
			});
			context.waitTicks(20);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				var spiked = brFoes[0];
				var plain = brFoes[1];
				check(p.hasEffect(MobEffects.REGENERATION), "standing on the soothing bridge, you mend");
				spiked.discard();
				plain.discard();
				p.omni$teleportTo(((ServerLevel) p.level()), brAt[0].getX() + 0.5, brAt[0].getY(), brAt[0].getZ() + 2.5, java.util.Set.of(), 180f, 5f, true);
			});
			context.waitTicks(15);
			context.takeScreenshot("42-gated-bridge");
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				for (BlockPos brHere : brAt) for (BlockPos pos : BlockPos.betweenClosed(brHere.offset(-4, -14, -40), brHere.offset(4, 6, 0))) com.omnispell.spell.Masonry.breakBlock(((ServerLevel) p.level()), pos.immutable());
				p.removeAllEffects();
				p.omni$teleportTo(((ServerLevel) p.level()), cHome[0].x, cHome[0].y, cHome[0].z, java.util.Set.of(), 0f, 0f, true);
			});
			context.waitTicks(5);

			// ---- a creature word in a defense gives the creature's traits, never a living creature
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel asLevel = ((ServerLevel) p.level());
				p.removeAllEffects();
				java.util.function.Function<String, com.omnispell.spell.Spell> asMake = creatureWord -> {
					com.omnispell.spell.Spell made = new com.omnispell.spell.Spell();
					made.id = "defense|test-aspect-" + creatureWord;
					made.type = "defense";
					made.tier = 3;
					made.code.type = "shield";
					made.code.element = "nature";
					made.words.addAll(java.util.List.of("base:Nature", "command:Shield", "intention:Warding", "attribute:" + creatureWord));
					return made;
				};
				int asBefore = asLevel.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, p.getBoundingBox().inflate(16), x -> !(x instanceof ServerPlayer)).size();
				PlayerStore.get(p).mana[com.omnispell.player.ManaPool.BARRIER.ordinal()] = 100;
				com.omnispell.spell.Spell asWolf = asMake.apply("Wolf");
				check("aspect".equals(com.omnispell.spell.Defenses.form(asWolf)) && com.omnispell.spell.Defenses.describe(asWolf).contains("wolf's traits"), "Wolf in a defense gives the wolf's traits: " + com.omnispell.spell.Defenses.describe(asWolf));
				check(com.omnispell.spell.Defenses.cast(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), asWolf), 3), "the wolf defense is cast");
				int asAfter = asLevel.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, p.getBoundingBox().inflate(16), x -> !(x instanceof ServerPlayer)).size();
				check(asAfter <= asBefore && p.hasEffect(MobEffects.MOVEMENT_SPEED) && p.hasEffect(MobEffects.DAMAGE_BOOST), "it calls nothing living, and you run fast and hit hard (" + asBefore + " creatures before, " + asAfter + " after)");
				// The cat lands on its feet; the snake poisons what strikes it.
				PlayerStore.get(p).mana[com.omnispell.player.ManaPool.BARRIER.ordinal()] = 100;
				com.omnispell.spell.Defenses.cast(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), asMake.apply("Cat")), 3);
				check(com.omnispell.spell.Modifiers.modifyIncoming(p, p.damageSources().fall(), 10f) == 0f, "with the cat's traits a fall does nothing");
				PlayerStore.get(p).mana[com.omnispell.player.ManaPool.BARRIER.ordinal()] = 100;
				com.omnispell.spell.Defenses.cast(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), asMake.apply("Snake")), 3);
				var asBiter = EntityType.ZOMBIE.create(asLevel);
				asBiter.omni$snapTo(p.getX() + 1.5, p.getY(), p.getZ(), 0f, 0f);
				asBiter.setNoAi(true);
				asLevel.addFreshEntity(asBiter);
				p.invulnerableTime = 0;
				p.omni$hurtServer(asLevel, asLevel.damageSources().mobAttack(asBiter), 1f);
				check(asBiter.hasEffect(MobEffects.POISON) || asBiter.getHealth() < asBiter.getMaxHealth(), "with the snake's traits, whatever strikes you is poisoned (a zombie, immune to poison, is burned by the venom instead)");
				asBiter.discard();
				p.removeAllEffects();
				for (String gone : new String[]{"wolf", "cat", "snake"}) com.omnispell.spell.Modifiers.add(p, "aspect_" + gone, 0, 1);
				p.setHealth(p.getMaxHealth());
			});
			context.waitTicks(5);

			// ---- toggles that had no code: a counter-spell ward and an arcane anchor; reflection behind a barrier
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel tgLevel = ((ServerLevel) p.level());
				p.removeAllEffects();
				p.setHealth(p.getMaxHealth());
				var tgFoe = EntityType.ZOMBIE.create(tgLevel);
				tgFoe.omni$snapTo(p.getX() + 2, p.getY(), p.getZ(), 0f, 0f);
				tgFoe.setNoAi(true);
				tgFoe.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200);
				tgFoe.setHealth(200f);
				tgLevel.addFreshEntity(tgFoe);
				var tgArcher = EntityType.SKELETON.create(tgLevel);
				tgArcher.omni$snapTo(p.getX() - 2, p.getY(), p.getZ(), 0f, 0f);
				tgArcher.setNoAi(true);
				tgLevel.addFreshEntity(tgArcher);
				// Space + Reflect + Warding: half of every blow goes back, even while the barrier catches it.
				com.omnispell.spell.Modifiers.add(p, "damage_reflection", 50, 200);
				p.setAbsorptionAmount(10f);
				p.invulnerableTime = 0;
				p.omni$hurtServer(tgLevel, tgLevel.damageSources().mobAttack(tgFoe), 4f);
				check(tgFoe.getHealth() <= 198.1f, "with the barrier up, half the blow goes back to the striker (zombie at " + tgFoe.getHealth() + ")");
				com.omnispell.spell.Modifiers.add(p, "damage_reflection", 0, 1);
				// The counter-spell ward unravels a monster's arrow or blast, never a plain blow.
				com.omnispell.spell.Modifiers.add(p, "counter_spell", 100, 200);
				p.invulnerableTime = 0;
				float tgArrow = com.omnispell.spell.Modifiers.modifyIncoming(p, tgLevel.damageSources().mobProjectile(tgArcher, tgArcher), 6f);
				p.invulnerableTime = 0;
				float tgBlow = com.omnispell.spell.Modifiers.modifyIncoming(p, tgLevel.damageSources().mobAttack(tgFoe), 6f);
				check(tgArrow == 0f && tgBlow > 0f, "a counter-spell ward unravels a skeleton's arrow but not a zombie's blow (" + tgArrow + ", " + tgBlow + ")");
				check(com.omnispell.spell.Modifiers.wardUnravels(tgLevel, java.util.List.of(p)), "and it can unravel a boss's special attack");
				com.omnispell.spell.Modifiers.add(p, "counter_spell", 0, 1);
				// Mud + Fill + Binding: an arcane anchor cuts a turn off each harmful effect that lands, and leaves the good ones be.
				com.omnispell.spell.Modifiers.add(p, "arcane_anchor", 1, 200);
				p.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.POISON, 300, 0));
				p.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.MOVEMENT_SPEED, 300, 0));
				com.omnispell.spell.Modifiers.everySecond(p);
				com.omnispell.spell.Modifiers.everySecond(p);
				check(p.getEffect(MobEffects.POISON) != null && p.getEffect(MobEffects.POISON).getDuration() <= 200 && p.getEffect(MobEffects.POISON).getDuration() > 150
						&& p.getEffect(MobEffects.MOVEMENT_SPEED).getDuration() > 250,
						"an arcane anchor cuts a turn off poison, once, and leaves speed alone (poison " + (p.getEffect(MobEffects.POISON) == null ? 0 : p.getEffect(MobEffects.POISON).getDuration()) + ")");
				com.omnispell.spell.Modifiers.add(p, "arcane_anchor", 0, 1);
				tgFoe.discard();
				tgArcher.discard();
				p.removeAllEffects();
				p.setAbsorptionAmount(0f);
				p.setHealth(p.getMaxHealth());
			});
			context.waitTicks(5);

			// ---- lightning out of the wand, chain lightning that chains, beams that pierce, a beam that holds
			net.minecraft.world.entity.Mob[] lbFoes = new net.minecraft.world.entity.Mob[3];
			net.minecraft.world.entity.animal.Wolf[] lbWolf = new net.minecraft.world.entity.animal.Wolf[1];
			// Go there first and let that ground load: creatures spawned in the same instant as a long teleport land in an unloaded patch.
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				BlockPos preBolt = BlockPos.containing(cHome[0]).offset(0, 0, 50);
				p.omni$teleportTo(((ServerLevel) p.level()), preBolt.getX() + 0.5, preBolt.getY() + 1, preBolt.getZ() + 0.5, java.util.Set.of(), 0f, 0f, true);
			});
			context.waitTicks(30);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel lbLevel = ((ServerLevel) p.level());
				BlockPos lbAt = BlockPos.containing(cHome[0]).offset(0, 0, 40);
				for (BlockPos pos : BlockPos.betweenClosed(lbAt.offset(-8, -1, -3), lbAt.offset(8, -1, 22))) lbLevel.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
				for (BlockPos pos : BlockPos.betweenClosed(lbAt.offset(-8, 0, -3), lbAt.offset(8, 6, 22))) lbLevel.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
				for (BlockPos pos : BlockPos.betweenClosed(lbAt.offset(-8, 0, 22), lbAt.offset(8, 6, 22))) lbLevel.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
				p.omni$teleportTo(lbLevel, lbAt.getX() + 0.5, lbAt.getY(), lbAt.getZ() + 0.5, java.util.Set.of(), 0f, 0f, true);
				p.removeAllEffects();
				for (int i = 0; i < 3; i++) {
					var z = EntityType.ZOMBIE.create(lbLevel);
					z.omni$snapTo(lbAt.getX() + 0.5, lbAt.getY(), lbAt.getZ() + 4.5 + 3 * i, 180f, 0f);
					z.setNoAi(true);
					z.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200);
					z.setHealth(200f);
					z.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.FIRE_RESISTANCE, 2000, 0));
					lbLevel.addFreshEntity(z);
					lbFoes[i] = z;
				}
				var wolf = EntityType.WOLF.create(lbLevel);
				wolf.omni$snapTo(lbAt.getX() + 4.5, lbAt.getY(), lbAt.getZ() + 7.5, 0f, 0f);
				wolf.setNoAi(true);
				lbLevel.addFreshEntity(wolf);
				wolf.tame(p);
				lbWolf[0] = wolf;
				// Chain lightning: Thunder + Release + Malice with the chain toggle leaps from the first zombie to the next, and on, never to the wolf.
				com.omnispell.spell.Spell lbBolt = new com.omnispell.spell.Spell();
				lbBolt.type = "attack";
				lbBolt.tier = 3;
				lbBolt.code.type = "damage";
				lbBolt.code.element = "arcane";
				lbBolt.code.primaryValue = 20;
				lbBolt.description = "Unleashes a strike of malicious lightning that chains shocking energy.";
				lbBolt.code.modifiers.add("chain_lightning:50:1");
				lbBolt.words.addAll(java.util.List.of("base:Lightning", "command:Release", "intention:Malice"));
				com.omnispell.spell.Spell lbClap = new com.omnispell.spell.Spell();
				lbClap.type = "attack";
				lbClap.words.add("base:Thunder");
				check(com.omnispell.spell.Beams.storm(lbBolt) && !com.omnispell.spell.Beams.piercing(lbBolt) && !com.omnispell.spell.Beams.storm(lbClap), "a lightning attack leaves the wand as lightning, and is not a beam; thunder is sound, not lightning");
				p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, lbFoes[0].getBoundingBox().getCenter());
				check(com.omnispell.spell.CombatEffects.cast(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), lbBolt)), "the lightning is cast");
				check(lbFoes[0].getHealth() < 200f && lbFoes[1].getHealth() < 200f && lbFoes[2].getHealth() < 200f && wolf.getHealth() >= wolf.getMaxHealth(),
						"chain lightning leaps zombie to zombie to zombie, and spares the wolf (" + lbFoes[0].getHealth() + ", " + lbFoes[1].getHealth() + ", " + lbFoes[2].getHealth() + ")");
				com.omnispell.spell.Modifiers.add(p, "chain_lightning", 0, 1);
				for (var z : lbFoes) {
					z.setHealth(200f);
					z.omni$snapTo(z.getX(), lbAt.getY(), z.getZ(), 180f, 0f);
					z.setDeltaMovement(0, 0, 0);
				}
			});
			context.waitTicks(25);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel lbLevel = ((ServerLevel) p.level());
				BlockPos lbAt = BlockPos.containing(cHome[0]).offset(0, 0, 40);
				for (int i = 0; i < 3; i++) {
					lbFoes[i].setHealth(200f);
					lbFoes[i].teleportTo(lbAt.getX() + 0.5, lbAt.getY(), lbAt.getZ() + 4.5 + 3 * i);
					lbFoes[i].setDeltaMovement(0, 0, 0);
				}
				// A beam pierces: Light + Illuminate + Malice that says it fires a beam strikes all three in its path.
				com.omnispell.spell.Spell lbBeam = new com.omnispell.spell.Spell();
				lbBeam.type = "attack";
				lbBeam.tier = 3;
				lbBeam.code.type = "damage";
				lbBeam.code.element = "light";
				lbBeam.code.primaryValue = 20;
				lbBeam.description = "Fires a searing beam of radiant light that burns through its target.";
				lbBeam.words.addAll(java.util.List.of("base:Light", "command:Illuminate", "intention:Malice"));
				check(com.omnispell.spell.Beams.piercing(lbBeam) && !com.omnispell.spell.Beams.storm(lbBeam), "Light that says it is a beam pierces");
				p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, new Vec3(lbAt.getX() + 0.5, p.getEyeY() - 0.4, lbAt.getZ() + 20.5)); // straight down the line of them
				com.omnispell.spell.CombatEffects.cast(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), lbBeam));
				check(lbFoes[0].getHealth() < 200f && lbFoes[1].getHealth() < 200f && lbFoes[2].getHealth() < 200f && lbFoes[2].hasEffect(MobEffects.GLOWING) && lbWolf[0].getHealth() >= lbWolf[0].getMaxHealth(),
						"the beam strikes everything in its path and lights it up (" + lbFoes[0].getHealth() + ", " + lbFoes[1].getHealth() + ", " + lbFoes[2].getHealth() + ")");
				// A spell that does not say so stays a single strike.
				for (var z : lbFoes) {
					z.setHealth(200f);
					z.invulnerableTime = 0; // the beam struck them a moment ago
				}
				com.omnispell.spell.Spell lbPlain = new com.omnispell.spell.Spell();
				lbPlain.type = "attack";
				lbPlain.tier = 3;
				lbPlain.code.type = "damage";
				lbPlain.code.element = "water"; // the zombies are fire-proof against the lightning's burning
				lbPlain.code.primaryValue = 20;
				lbPlain.description = "Hurls a ball of water at the target.";
				lbPlain.words.addAll(java.util.List.of("base:Water", "command:Sever", "intention:Malice")); // a single-target form
				p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, lbFoes[0].getBoundingBox().getCenter());
				com.omnispell.spell.CombatEffects.cast(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), lbPlain));
				check(lbFoes[0].getHealth() < 200f && lbFoes[2].getHealth() >= 200f, "a water ball that is no beam strikes only what it hits first (" + lbFoes[0].getHealth() + ", " + lbFoes[2].getHealth() + ")");
				// A lightning environment spell: a grapple leaves the wand as a bolt and pulls you; landing, it jolts the foes around you.
				com.omnispell.spell.Spell lbGrap = new com.omnispell.spell.Spell();
				lbGrap.type = "exploration";
				lbGrap.toggle = "grapple";
				lbGrap.element = "wind";
				lbGrap.tier = 2;
				lbGrap.words.addAll(java.util.List.of("base:Lightning", "command:Release", "intention:Transportation"));
				check(com.omnispell.spell.Beams.stormWords(lbGrap) && com.omnispell.spell.Beams.storm(lbGrap), "Lightning in an environment spell is lightning, not wind");
				p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(lbAt.offset(0, 2, 22)));
				check(com.omnispell.spell.ExploreEffects.cast(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), lbGrap)) && p.getDeltaMovement().length() > 0.3, "the lightning grapple pulls you");
				p.setDeltaMovement(0, 0, 0);
				p.omni$teleportTo(lbLevel, lbAt.getX() + 0.5, lbAt.getY(), lbAt.getZ() + 6.0, java.util.Set.of(), 0f, 0f, true);
				for (var z : lbFoes) {
					z.setHealth(200f);
					z.invulnerableTime = 0; // the water ball struck the first a moment ago
				}
				int arcs = com.omnispell.spell.Beams.discharge(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), lbGrap), p.position(), 5);
				check(arcs >= 2 && lbFoes[0].getHealth() < 200f && lbWolf[0].getHealth() >= lbWolf[0].getMaxHealth(), "landing, it arcs to the zombies near you and not to the wolf (" + arcs + " arcs)");
				// A healing beam holds: Light + Guide + Restoration that says it is a beam keeps mending the wolf.
				com.omnispell.spell.Spell lbLink = new com.omnispell.spell.Spell();
				lbLink.id = "defense|test-link";
				lbLink.type = "defense";
				lbLink.tier = 3;
				lbLink.code.type = "heal";
				lbLink.code.element = "light";
				lbLink.description = "Projects a radiant healing beam that mends an ally over time.";
				lbLink.words.addAll(java.util.List.of("base:Light", "command:Guide", "intention:Restoration"));
				PlayerStore.get(p).mana[com.omnispell.player.ManaPool.RESTORATION.ordinal()] = 100;
				p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, lbWolf[0].getBoundingBox().getCenter());
				check("lifeline".equals(com.omnispell.spell.Defenses.form(lbLink)) && com.omnispell.spell.Defenses.cast(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), lbLink), 3), "the healing beam is cast at the wolf");
				lbWolf[0].setHealth(5f);
			});
			context.waitTicks(50);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				check(lbWolf[0].getHealth() > 5f, "the beam holds and keeps mending the wolf (" + lbWolf[0].getHealth() + ")");
				for (var z : lbFoes) z.discard();
				lbWolf[0].discard();
				p.removeAllEffects();
				p.omni$teleportTo(((ServerLevel) p.level()), cHome[0].x, cHome[0].y, cHome[0].z, java.util.Set.of(), 0f, 0f, true);
			});
			context.waitTicks(5);

			// ---- the Minecraft Oracle's plan: the spell does what the Oracle planned, whatever the words alone would give
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				p.omni$teleportTo(((ServerLevel) p.level()), cHome[0].x - 40, cHome[0].y, cHome[0].z, java.util.Set.of(), 0f, 0f, true);
			});
			context.waitTicks(30); // let that ground load
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel plLevel = ((ServerLevel) p.level());
				BlockPos plAt = p.blockPosition();
				for (BlockPos pos : BlockPos.betweenClosed(plAt.offset(-4, 0, -4), plAt.offset(4, 5, 4))) plLevel.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
				for (BlockPos pos : BlockPos.betweenClosed(plAt.offset(-4, -1, -4), plAt.offset(4, -1, 4))) plLevel.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
				p.removeAllEffects();
				p.setHealth(10f);
				for (var pool : com.omnispell.player.ManaPool.values()) PlayerStore.get(p).mana[pool.ordinal()] = com.omnispell.player.Mana.max(p, pool);
				// Earth + Conceal + Restoration, planned as a cocoon: a small dirt sphere closes around you while you heal.
				com.omnispell.spell.Spell plCocoon = new com.omnispell.spell.Spell();
				plCocoon.type = "defense";
				plCocoon.words.addAll(java.util.List.of("base:Earth", "command:Conceal", "intention:Restoration"));
				plCocoon.readGenerated(WordBank.GSON.fromJson("{\"tier\":2,\"description\":\"Earth closes around you in a small dirt sphere while you heal 3 hearts.\",\"effect\":\"Dirt rises.\","
						+ "\"effect_code\":{\"type\":\"heal\",\"primary_value\":26,\"duration\":2,\"element\":\"stone\",\"status\":\"none\",\"secondary\":null,\"modifiers\":[]},"
						+ "\"minecraft\":{\"form\":\"cocoon\",\"extras\":[\"regen\"],\"mana\":\"restoration\"}}", com.google.gson.JsonObject.class));
				check("cocoon".equals(com.omnispell.spell.Defenses.form(plCocoon)), "Earth + Conceal + Restoration planned as a cocoon is a cocoon, not the veil Conceal alone gives (" + com.omnispell.spell.Defenses.form(plCocoon) + ")");
				check(com.omnispell.spell.Casting.poolOf(plCocoon) == com.omnispell.player.ManaPool.RESTORATION, "and it draws on the mana the Oracle planned (" + com.omnispell.spell.Casting.poolOf(plCocoon) + ")");
				check(com.omnispell.spell.CombatEffects.cast(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), plCocoon)), "the cocoon is cast");
				int dirt = 0;
				for (BlockPos pos : BlockPos.betweenClosed(plAt.offset(-3, -1, -3), plAt.offset(3, 4, 3))) if (plLevel.getBlockState(pos).is(Blocks.DIRT)) dirt++;
				check(dirt >= 20 && plLevel.getBlockState(plAt).isAir() && plLevel.getBlockState(plAt.above()).isAir(), "a hollow sphere of dirt closes around you, with room to stand (" + dirt + " blocks)");
				check(p.getHealth() > 10f && p.hasEffect(MobEffects.REGENERATION), "and you heal inside it (" + p.getHealth() + ")");
				// An attack's plan: how it travels and what it does to what it hits.
				com.omnispell.spell.Spell plBeam = new com.omnispell.spell.Spell();
				plBeam.type = "attack";
				plBeam.words.addAll(java.util.List.of("base:Water", "command:Sever", "intention:Malice"));
				plBeam.readGenerated(WordBank.GSON.fromJson("{\"tier\":2,\"description\":\"Water cuts through every foe in line.\",\"minecraft\":{\"form\":\"encase\",\"delivery\":\"beam\",\"mana\":\"spirit\"}}", com.google.gson.JsonObject.class));
				check(com.omnispell.spell.Beams.piercing(plBeam) && "encase".equals(com.omnispell.spell.AttackForms.commandForm(plBeam)) && com.omnispell.spell.Casting.poolOf(plBeam) == com.omnispell.player.ManaPool.SPIRIT,
						"a planned beam pierces, takes the planned form over its command's, and draws on the planned mana");
				com.omnispell.spell.Spell plBolt = new com.omnispell.spell.Spell();
				plBolt.type = "attack";
				plBolt.words.addAll(java.util.List.of("base:Light", "command:Illuminate", "intention:Malice"));
				plBolt.readGenerated(WordBank.GSON.fromJson("{\"tier\":2,\"description\":\"A ray of light strikes the target.\",\"minecraft\":{\"delivery\":\"bolt\",\"mana\":\"barrier\"}}", com.google.gson.JsonObject.class));
				check(!com.omnispell.spell.Beams.piercing(plBolt) && com.omnispell.spell.Casting.poolOf(plBolt) != com.omnispell.player.ManaPool.BARRIER,
						"a planned bolt stays one strike even when its text says ray, and mana an attack cannot use is ignored");
				// A conjuration's plan: the creature when no word names one, the colour, a shelter, the bridge's toggles.
				com.omnispell.spell.Spell plBear = new com.omnispell.spell.Spell();
				plBear.type = "conjuration";
				plBear.words.addAll(java.util.List.of("base:Ice", "command:Summon", "intention:Malice", "attribute:Blue"));
				plBear.readGenerated(WordBank.GSON.fromJson("{\"tier\":2,\"description\":\"A frost beast hunts your foes.\",\"minecraft\":{\"form\":\"creature\",\"body\":\"bear\"}}", com.google.gson.JsonObject.class));
				check("bear".equals(com.omnispell.spell.Conjuring.bodyFor(plBear, null).id()) && com.omnispell.spell.Conjuring.tintFor(plBear) == 0x4A78E8, "a planned creature is called, in the colour word's colour");
				com.omnispell.spell.Spell plHome = new com.omnispell.spell.Spell();
				plHome.type = "conjuration";
				plHome.words.addAll(java.util.List.of("base:Earth", "command:Shield", "intention:Warding", "attribute:Yellow"));
				plHome.readGenerated(WordBank.GSON.fromJson("{\"tier\":2,\"description\":\"Earth rises into a shelter over you.\",\"minecraft\":{\"form\":\"shelter\",\"color\":\"#33cc66\"}}", com.google.gson.JsonObject.class));
				check("shelter".equals(com.omnispell.spell.Masonry.structure(plHome)), "a planned shelter is built (" + com.omnispell.spell.Masonry.structure(plHome) + ")");
				com.omnispell.spell.Spell plTint = new com.omnispell.spell.Spell();
				plTint.type = "defense";
				plTint.words.addAll(java.util.List.of("base:Fire", "command:Shield", "intention:Warding"));
				plTint.readGenerated(WordBank.GSON.fromJson("{\"tier\":2,\"description\":\"A green flame shields you.\",\"minecraft\":{\"form\":\"shell\",\"color\":\"#33cc66\"}}", com.google.gson.JsonObject.class));
				check(com.omnispell.spell.Conjuring.tintFor(plTint) == 0x33CC66, "a recoloured spell takes the Oracle's colour");
				com.omnispell.spell.Spell plBridge = new com.omnispell.spell.Spell();
				plBridge.type = "conjuration";
				plBridge.words.addAll(java.util.List.of("base:Earth", "command:Summon", "intention:Creation", "attribute:Bridge"));
				plBridge.readGenerated(WordBank.GSON.fromJson("{\"tier\":2,\"description\":\"A plain bridge.\",\"minecraft\":{\"extras\":[\"turrets\",\"glow\"]}}", com.google.gson.JsonObject.class));
				var plToggles = com.omnispell.spell.Masonry.bridgeToggles(plBridge);
				check(plToggles.contains("turrets") && plToggles.contains("glow"), "a bridge carries the toggles the Oracle planned (" + plToggles + ")");
				// Words that fix the shape still win: a creature word in a defense gives its traits, whatever the plan says.
				com.omnispell.spell.Spell plAspect = new com.omnispell.spell.Spell();
				plAspect.type = "defense";
				plAspect.words.addAll(java.util.List.of("base:Air", "command:Shield", "attribute:Bird"));
				plAspect.readGenerated(WordBank.GSON.fromJson("{\"tier\":2,\"description\":\"x\",\"minecraft\":{\"form\":\"guardian\"}}", com.google.gson.JsonObject.class));
				check("aspect".equals(com.omnispell.spell.Defenses.form(plAspect)), "a defense never calls anything living: a planned guardian is refused, and the creature word is its traits");
				p.removeAllEffects();
				p.setHealth(p.getMaxHealth());
			});
			context.waitTicks(5);
			// ---- hunger, legacy spells, trails, and masonry that lifts foes instead of burying them
			com.omnispell.spell.Spell[] plTrail = new com.omnispell.spell.Spell[1];
			net.minecraft.world.entity.Mob[] plFoe = new net.minecraft.world.entity.Mob[1];
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel plLevel = ((ServerLevel) p.level());
				for (var pool : com.omnispell.player.ManaPool.values()) PlayerStore.get(p).mana[pool.ordinal()] = com.omnispell.player.Mana.max(p, pool);
				// A planned hunger toggle fills the food bar.
				p.getFoodData().setFoodLevel(4);
				com.omnispell.spell.Spell plFeast = new com.omnispell.spell.Spell();
				plFeast.type = "defense";
				plFeast.words.addAll(java.util.List.of("base:Nature", "command:Grow", "intention:Restoration"));
				plFeast.readGenerated(WordBank.GSON.fromJson("{\"tier\":2,\"description\":\"A harvest's plenty mends you and fills your hunger.\",\"effect_code\":{\"type\":\"heal\",\"primary_value\":26,\"duration\":2,\"element\":\"nature\"},\"minecraft\":{\"form\":\"mend\",\"extras\":[\"sate\"]}}", com.google.gson.JsonObject.class));
				com.omnispell.spell.CombatEffects.cast(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), plFeast));
				check(p.getFoodData().getFoodLevel() >= 10, "a spell with the hunger toggle fills the food bar (" + p.getFoodData().getFoodLevel() + ")");
				// Legacy: a spell the old Oracle made is marked, and once forgotten a restore does not bring it back.
				var plData = PlayerStore.get(p);
				com.omnispell.spell.Spell plOld = new com.omnispell.spell.Spell();
				plOld.id = "attack|test-legacy";
				plOld.type = "attack";
				plOld.name = "Vetus";
				plOld.words.addAll(java.util.List.of("base:Fire", "command:Sever", "intention:Malice"));
				check(plOld.legacy() && !plFeast.legacy(), "a spell without the Oracle's plan is a legacy spell; a planned one is not");
				plData.spells.add(plOld);
				com.omnispell.spell.SpellCrafting.forget(p, plOld.id);
				ItemStack plWand = WandItem.create("oak", "flint");
				WandItem.setSpell(plWand, 0, plOld);
				ItemStack plWas = p.getInventory().getItem(21).copy();
				p.getInventory().setItem(21, plWand);
				com.omnispell.player.Recovery.restore(p);
				check(plData.spell(plOld.id) == null && plData.retired.contains(plOld.id), "a forgotten legacy spell is gone for good: a restore does not bring it back");
				p.getInventory().setItem(21, plWas);
				// Masonry rising where a foe stands lifts it on top; with no room above, it stays.
				BlockPos plLift = p.blockPosition().offset(3, 0, 0);
				var zLift = EntityType.ZOMBIE.create(plLevel);
				zLift.omni$snapTo(plLift.getX() + 0.5, plLift.getY(), plLift.getZ() + 0.5, 0f, 0f);
				zLift.setNoAi(true);
				plLevel.addFreshEntity(zLift);
				plLevel.setBlockAndUpdate(plLift, Blocks.STONE.defaultBlockState());
				com.omnispell.spell.Masonry.liftOnto(plLevel, zLift);
				check(zLift.getY() >= plLift.getY() + 1 - 1e-3, "a foe caught where stone rises is lifted onto it (" + zLift.getY() + ")");
				plLevel.setBlockAndUpdate(plLift, Blocks.AIR.defaultBlockState());
				zLift.discard();
				// A lightning bridge, planned as a trail: it follows you, lit, and strikes what comes after you.
				com.omnispell.spell.Spell trail = new com.omnispell.spell.Spell();
				trail.type = "conjuration";
				trail.words.addAll(java.util.List.of("base:Lightning", "command:Summon", "intention:Malice", "attribute:Bridge"));
				trail.readGenerated(WordBank.GSON.fromJson("{\"tier\":2,\"description\":\"A crackling blue trail follows you and strikes foes who chase you along it.\",\"effect_code\":{\"type\":\"summon\",\"primary_value\":12,\"duration\":4,\"element\":\"storm\",\"modifiers\":[\"summoned_creature:12:4:Storm_Trail\"]},\"minecraft\":{\"form\":\"trail\",\"extras\":[\"strike\"]}}", com.google.gson.JsonObject.class));
				plTrail[0] = trail;
				check("trail".equals(com.omnispell.spell.Masonry.structure(trail)), "a bridge of lightning the Oracle reads as a trail is a trail, not stone (" + com.omnispell.spell.Masonry.structure(trail) + ")");
				check(com.omnispell.spell.CombatEffects.cast(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), trail)) && com.omnispell.spell.Trails.laying(p), "the trail is cast and follows you");
			});
			for (int step = 1; step <= 4; step++) {
				int st = step;
				server.runOnServer(s -> {
					ServerPlayer p = player(s);
					p.omni$teleportTo(((ServerLevel) p.level()), cHome[0].x - 40 + st, cHome[0].y, cHome[0].z, java.util.Set.of(), 0f, 0f, true);
				});
				context.waitTicks(3);
			}
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel plLevel = ((ServerLevel) p.level());
				check(com.omnispell.spell.Trails.cells(p) >= 4, "it lays a stretch at every step (" + com.omnispell.spell.Trails.cells(p) + ")");
				check(plLevel.getBlockState(BlockPos.containing(cHome[0].x - 39, cHome[0].y, cHome[0].z)).is(Blocks.LIGHT), "and it lights the way");
				var z = EntityType.ZOMBIE.create(plLevel);
				z.omni$snapTo(cHome[0].x - 39.5 + 0.5, cHome[0].y, cHome[0].z, 0f, 0f);
				z.setNoAi(true);
				plLevel.addFreshEntity(z);
				plFoe[0] = z;
			});
			context.waitTicks(25);
			server.runOnServer(s -> {
				check(plFoe[0].getHealth() < plFoe[0].getMaxHealth(), "a foe following along the trail is struck (" + plFoe[0].getHealth() + ")");
				plFoe[0].discard();
			});
			// Ingenuity: Lightning + Obscure + Restoration + Bear + Red, as a charged red rush that knocks foes flying.
			net.minecraft.world.entity.Mob[] rushFoe = new net.minecraft.world.entity.Mob[1];
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel plLevel = ((ServerLevel) p.level());
				flatGround(plLevel, BlockPos.containing(cHome[0].x - 46, 0, cHome[0].z - 6), BlockPos.containing(cHome[0].x - 24, 0, cHome[0].z + 6), (int) Math.floor(cHome[0].y) - 1);
				p.omni$teleportTo(plLevel, cHome[0].x - 40, cHome[0].y, cHome[0].z, java.util.Set.of(), 0f, 0f, true);
				p.removeAllEffects();
				for (var pool : com.omnispell.player.ManaPool.values()) PlayerStore.get(p).mana[pool.ordinal()] = com.omnispell.player.Mana.max(p, pool);
				com.omnispell.spell.Spell rush = new com.omnispell.spell.Spell();
				rush.type = "defense";
				rush.words.addAll(java.util.List.of("base:Lightning", "command:Obscure", "intention:Restoration", "attribute:Bear", "attribute:Red"));
				rush.readGenerated(WordBank.GSON.fromJson("{\"tier\":3,\"description\":\"You surge forward in a red blur of lightning.\",\"effect_code\":{\"type\":\"heal\",\"primary_value\":20,\"duration\":3,\"element\":\"storm\"},\"minecraft\":{\"form\":\"stride\",\"extras\":[\"ram\",\"trail\"],\"mana\":\"restoration\"}}", com.google.gson.JsonObject.class));
				check("stride".equals(com.omnispell.spell.Defenses.form(rush)), "the plan reads the bear as part of the idea, not as bear traits (" + com.omnispell.spell.Defenses.form(rush) + ")");
				p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, new Vec3(cHome[0].x - 30, p.getEyeY(), cHome[0].z));
				check(com.omnispell.spell.CombatEffects.cast(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), rush)), "the charged rush is cast");
				check(p.hasEffect(MobEffects.MOVEMENT_SPEED) && com.omnispell.spell.Auras.ramming(p) && com.omnispell.spell.Trails.laying(p), "it gives speed, a ramming aura and a trail");
				var z = EntityType.ZOMBIE.create(plLevel);
				z.omni$snapTo(p.getX() + 0.6, p.getY(), p.getZ(), 0f, 0f);
				z.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 200, 9));
				plLevel.addFreshEntity(z);
				rushFoe[0] = z;
			});
			context.waitTicks(4);
			server.runOnServer(s -> {
				check(rushFoe[0].getHealth() < rushFoe[0].getMaxHealth(), "a foe that touches you is knocked flying and jolted (" + rushFoe[0].getHealth() + ")");
				rushFoe[0].discard();
				player(s).removeAllEffects();
				player(s).setDeltaMovement(0, 0, 0);
			});
			context.waitTicks(5);
			// A steed called up for travel comes saddled and carries its caster.
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				p.omni$teleportTo(((ServerLevel) p.level()), cHome[0].x - 40, cHome[0].y, cHome[0].z, java.util.Set.of(), 0f, 0f, true);
				com.omnispell.spell.Spell steed = new com.omnispell.spell.Spell();
				steed.type = "conjuration";
				steed.tier = 2;
				steed.words.addAll(java.util.List.of("base:Lightning", "command:Mobilize", "intention:Transportation", "attribute:Horse"));
				com.omnispell.spell.Conjuring.spawn(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), steed), "Lightning_Steed", 10, 20);
				check(p.getVehicle() instanceof net.minecraft.world.entity.animal.horse.AbstractHorse h && h.isSaddled(), "a conjured steed for travel comes saddled and carries you (" + p.getVehicle() + ")");
				if (p.getVehicle() != null) {
					var ride = p.getVehicle();
					p.stopRiding();
					ride.discard();
				}
			});
			context.waitTicks(3);
			// ---- the review's toggles: weapons that carry their spell, true sight, cleansing, holds, slow, hex, rewind, blink
			net.minecraft.world.entity.Mob[] rvFoe = new net.minecraft.world.entity.Mob[3];
			Vec3[] rvMark = new Vec3[1];
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel lv = ((ServerLevel) p.level());
				BlockPos rvAt = BlockPos.containing(cHome[0].x - 40, cHome[0].y, cHome[0].z + 16);
				for (BlockPos pos : BlockPos.betweenClosed(rvAt.offset(-7, 0, -7), rvAt.offset(7, 5, 7))) lv.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
				for (BlockPos pos : BlockPos.betweenClosed(rvAt.offset(-7, -1, -7), rvAt.offset(7, -1, 7))) lv.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
				p.omni$teleportTo(lv, rvAt.getX() + 0.5, rvAt.getY(), rvAt.getZ() + 0.5, java.util.Set.of(), 0f, 0f, true);
				p.removeAllEffects();
				p.setHealth(p.getMaxHealth());
				for (var pool : com.omnispell.player.ManaPool.values()) PlayerStore.get(p).mana[pool.ordinal()] = com.omnispell.player.Mana.max(p, pool);
			});
			context.waitTicks(10);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel lv = ((ServerLevel) p.level());
				ItemStack rvWand = WandItem.create("oak", "flint");
				// 1. An enchanted sword of Ice + Freeze + Weakening: each strike weakens, and seals what it hits in ice.
				var z = EntityType.ZOMBIE.create(lv);
				z.omni$snapTo(p.getX(), p.getY(), p.getZ() + 2.2, 180f, 0f);
				z.setNoAi(true);
				lv.addFreshEntity(z);
				rvFoe[0] = z;
				p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, z.getBoundingBox().getCenter());
				com.omnispell.spell.Spell sword = new com.omnispell.spell.Spell();
				sword.type = "attack";
				sword.tier = 2;
				sword.code.primaryValue = 20;
				sword.code.element = "ice";
				sword.words.addAll(java.util.List.of("base:Ice", "command:Freeze", "intention:Weakening", "attribute:Sword"));
				check(com.omnispell.spell.Weapons.cast(new com.omnispell.spell.Cast(p, rvWand, sword)) && com.omnispell.spell.Weapons.imbued(p), "the wand becomes a sword of ice");
				com.omnispell.spell.Weapons.swing(p, rvWand);
				int ice = 0;
				for (BlockPos pos : BlockPos.betweenClosed(z.blockPosition().offset(-1, 0, -1), z.blockPosition().offset(1, 2, 1))) if (lv.getBlockState(pos).is(Blocks.ICE)) ice++;
				check(z.hasEffect(MobEffects.WEAKNESS) && ice > 0, "a strike of the enchanted sword carries its spell: weakened and sealed in ice (" + ice + " ice)");
				com.omnispell.spell.Weapons.unimbue(p);
				for (BlockPos pos : BlockPos.betweenClosed(z.blockPosition().offset(-1, 0, -1), z.blockPosition().offset(1, 2, 1))) if (lv.getBlockState(pos).is(Blocks.ICE)) lv.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
				// 2. Arrow + Sword: the arrow flies, then the wand is the sword.
				com.omnispell.spell.Spell both = new com.omnispell.spell.Spell();
				both.type = "attack";
				both.tier = 2;
				both.words.addAll(java.util.List.of("base:Fire", "command:Release", "intention:Malice", "attribute:Arrow", "attribute:Sword"));
				p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, new Vec3(p.getX() + 10, p.getEyeY() + 2, p.getZ()));
				check(com.omnispell.spell.Weapons.cast(new com.omnispell.spell.Cast(p, rvWand, both)) && com.omnispell.spell.Weapons.imbued(p)
						&& !lv.getEntitiesOfClass(net.minecraft.world.entity.projectile.Arrow.class, p.getBoundingBox().inflate(8), a -> a.getTags().contains("omnispell_magic_arrow")).isEmpty(),
						"Arrow + Sword looses its arrow and then makes the wand a sword");
				com.omnispell.spell.Weapons.unimbue(p);
				// 3. True sight shows what hides: the zombie glows.
				com.omnispell.spell.Modifiers.add(p, "true_sight", 1, 200);
				// 4. Purify keeps your blessings and takes the poison; Disenchant wipes everything.
				p.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.MOVEMENT_SPEED, 400, 0));
				p.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.POISON, 400, 0));
				p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, new Vec3(p.getX(), p.getEyeY() + 20, p.getZ() - 1));
				com.omnispell.spell.Spell purify = new com.omnispell.spell.Spell();
				purify.type = "defense";
				purify.words.addAll(java.util.List.of("base:Light", "command:Purify", "intention:Restoration"));
				purify.readGenerated(WordBank.GSON.fromJson("{\"tier\":1,\"description\":\"x\",\"effect_code\":{\"type\":\"heal\",\"primary_value\":18,\"duration\":1},\"minecraft\":{\"form\":\"cleanse\"}}", com.google.gson.JsonObject.class));
				com.omnispell.spell.CombatEffects.cast(new com.omnispell.spell.Cast(p, rvWand, purify));
				check(p.hasEffect(MobEffects.MOVEMENT_SPEED) && !p.hasEffect(MobEffects.POISON), "a purifying cleanse takes the poison and keeps your blessings");
				com.omnispell.spell.Spell wipe = new com.omnispell.spell.Spell();
				wipe.type = "defense";
				wipe.words.addAll(java.util.List.of("base:Light", "command:Disenchant", "intention:Concealment"));
				wipe.readGenerated(WordBank.GSON.fromJson("{\"tier\":1,\"description\":\"x\",\"effect_code\":{\"type\":\"shield\",\"primary_value\":15,\"duration\":1},\"minecraft\":{\"form\":\"cleanse\"}}", com.google.gson.JsonObject.class));
				com.omnispell.spell.CombatEffects.cast(new com.omnispell.spell.Cast(p, rvWand, wipe));
				check(!p.hasEffect(MobEffects.MOVEMENT_SPEED), "Disenchant wipes the slate, blessings too");
				p.removeAllEffects();
				// 5. Bridge + Horse calls the horse; Statue + Cat calls the cat the Oracle planned (the golem without a plan).
				com.omnispell.spell.Spell brHorse = new com.omnispell.spell.Spell();
				brHorse.type = "conjuration";
				brHorse.words.addAll(java.util.List.of("base:Earth", "command:Summon", "intention:Creation", "attribute:Bridge", "attribute:Horse"));
				check(com.omnispell.spell.Masonry.structure(brHorse) == null && "horse".equals(com.omnispell.spell.Conjuring.bodyFor(brHorse, null).id()), "a creature word beats Bridge: it calls the horse");
				com.omnispell.spell.Spell stCat = new com.omnispell.spell.Spell();
				stCat.type = "conjuration";
				stCat.words.addAll(java.util.List.of("base:Marrow", "command:Summon", "intention:Binding", "attribute:Statue", "attribute:Cat"));
				String unplanned = com.omnispell.spell.Conjuring.bodyFor(stCat, null).id();
				stCat.readGenerated(WordBank.GSON.fromJson("{\"tier\":2,\"description\":\"x\",\"minecraft\":{\"body\":\"cat\"}}", com.google.gson.JsonObject.class));
				check("golem".equals(unplanned) && "cat".equals(com.omnispell.spell.Conjuring.bodyFor(stCat, null).id()), "with two creature words the Oracle's planned one is called (" + unplanned + " without a plan)");
				// 6. A glass cocoon takes the colour word.
				com.omnispell.spell.Spell redDome = new com.omnispell.spell.Spell();
				redDome.type = "defense";
				redDome.words.addAll(java.util.List.of("base:Light", "command:Envelop", "intention:Concealment", "attribute:Red"));
				redDome.readGenerated(WordBank.GSON.fromJson("{\"tier\":1,\"description\":\"x\",\"effect_code\":{\"type\":\"shield\",\"primary_value\":15,\"duration\":1},\"minecraft\":{\"form\":\"cocoon\"}}", com.google.gson.JsonObject.class));
				com.omnispell.spell.CombatEffects.cast(new com.omnispell.spell.Cast(p, rvWand, redDome));
				int red = 0;
				for (BlockPos pos : BlockPos.betweenClosed(p.blockPosition().offset(-3, -1, -3), p.blockPosition().offset(3, 4, 3))) if (lv.getBlockState(pos).is(com.omnispell.compat.Colored.STAINED_GLASS.pick(net.minecraft.world.item.DyeColor.RED))) {
					red++;
					lv.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
				}
				check(red >= 15, "a cocoon of light with Red is red glass (" + red + " blocks)");
				// 7. A shell with the Oracle's fear status: every hostile creature around you runs.
				com.omnispell.spell.Spell fright = new com.omnispell.spell.Spell();
				fright.type = "defense";
				fright.words.addAll(java.util.List.of("base:Fire", "command:Shield", "intention:Warding"));
				fright.readGenerated(WordBank.GSON.fromJson("{\"tier\":2,\"description\":\"x\",\"effect_code\":{\"type\":\"shield\",\"primary_value\":20,\"duration\":2,\"status\":\"fear\"},\"minecraft\":{\"form\":\"shell\"}}", com.google.gson.JsonObject.class));
				com.omnispell.spell.CombatEffects.cast(new com.omnispell.spell.Cast(p, rvWand, fright));
				check(com.omnispell.spell.MobControl.held(z, "fear"), "a shell carrying the fear status frightens the creatures around you");
				// 8. Time slows what it strikes.
				z.removeAllEffects();
				p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, z.getBoundingBox().getCenter());
				com.omnispell.spell.Spell slowBolt = new com.omnispell.spell.Spell();
				slowBolt.type = "attack";
				slowBolt.tier = 2;
				slowBolt.code.primaryValue = 10;
				slowBolt.words.addAll(java.util.List.of("base:Time", "command:Release", "intention:Malice"));
				z.invulnerableTime = 0;
				com.omnispell.spell.CombatEffects.cast(new com.omnispell.spell.Cast(p, rvWand, slowBolt));
				check(z.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "a bolt of Time slows what it hits");
				// 9. A hex: an attack that unravels magic stops the skeleton loosing arrows.
				var sk = EntityType.SKELETON.create(lv);
				sk.omni$snapTo(p.getX() + 3, p.getY(), p.getZ(), 90f, 0f);
				sk.setNoAi(true);
				lv.addFreshEntity(sk);
				rvFoe[1] = sk;
				p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, sk.getBoundingBox().getCenter());
				com.omnispell.spell.Spell hexer = new com.omnispell.spell.Spell();
				hexer.type = "attack";
				hexer.tier = 2;
				hexer.code.primaryValue = 10;
				hexer.code.modifiers.add("counter_spell:1:1");
				hexer.words.addAll(java.util.List.of("base:Light", "command:Release", "intention:Malice"));
				com.omnispell.spell.CombatEffects.cast(new com.omnispell.spell.Cast(p, rvWand, hexer));
				var shot = new net.minecraft.world.entity.projectile.Arrow(lv, sk, new ItemStack(Items.ARROW), null);
				shot.setPos(sk.getX(), sk.getEyeY(), sk.getZ());
				check(com.omnispell.spell.Hex.hexed(sk) && !lv.addFreshEntity(shot), "a hexed skeleton's arrow never leaves its bow");
			});
			context.waitTicks(25);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				check(rvFoe[0].hasEffect(MobEffects.GLOWING), "true sight makes the hostile creature near you glow");
				com.omnispell.spell.Modifiers.add(p, "true_sight", 0, 1);
				rvFoe[0].discard();
				rvFoe[1].discard();
				// 10. Rewind: Time marks where you stand; a few seconds later you snap back with the health you had.
				p.removeAllEffects();
				p.setHealth(p.getMaxHealth());
				com.omnispell.spell.Spell rewind = new com.omnispell.spell.Spell();
				rewind.type = "defense";
				rewind.words.addAll(java.util.List.of("base:Time", "command:Shield", "intention:Warding"));
				rewind.readGenerated(WordBank.GSON.fromJson("{\"tier\":2,\"description\":\"x\",\"effect_code\":{\"type\":\"shield\",\"primary_value\":20,\"duration\":2},\"minecraft\":{\"form\":\"shell\"}}", com.google.gson.JsonObject.class));
				rvMark[0] = p.position();
				com.omnispell.spell.CombatEffects.cast(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), rewind));
				check(com.omnispell.spell.Rewind.marked(p), "a defense of Time marks where you stand");
				p.omni$teleportTo(((ServerLevel) p.level()), p.getX() + 5, p.getY(), p.getZ(), java.util.Set.of(), 0f, 0f, true);
				p.setHealth(6f);
			});
			context.waitTicks(20 * 5 + 15);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				check(p.position().distanceTo(rvMark[0]) < 1.5 && p.getHealth() >= p.getMaxHealth() - 0.01f, "a few seconds later you snap back to the mark with the health you had ("
						+ String.format("%.1f", p.position().distanceTo(rvMark[0])) + " blocks, " + p.getHealth() + " health)");
				// A blow that would kill you rewinds you at once instead.
				com.omnispell.spell.Spell rewind = new com.omnispell.spell.Spell();
				rewind.type = "defense";
				rewind.words.addAll(java.util.List.of("base:Memory", "command:Shield", "intention:Warding"));
				rewind.readGenerated(WordBank.GSON.fromJson("{\"tier\":2,\"description\":\"x\",\"effect_code\":{\"type\":\"shield\",\"primary_value\":20,\"duration\":2},\"minecraft\":{\"form\":\"shell\"}}", com.google.gson.JsonObject.class));
				rvMark[0] = p.position();
				com.omnispell.spell.CombatEffects.cast(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), rewind));
				p.omni$teleportTo(((ServerLevel) p.level()), p.getX() + 4, p.getY(), p.getZ(), java.util.Set.of(), 0f, 0f, true);
				p.omni$hurtServer(((ServerLevel) p.level()), p.level().damageSources().magic(), 1000f);
				check(p.isAlive() && p.position().distanceTo(rvMark[0]) < 1.5 && !com.omnispell.spell.Rewind.marked(p), "a blow that would have killed you rewinds you instead");
				// 11. Blink: a defense of Space steps you forward.
				p.removeAllEffects();
				Vec3 rvBefore = p.position();
				p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, new Vec3(p.getX() - 20, p.getEyeY(), p.getZ()));
				com.omnispell.spell.Spell blink = new com.omnispell.spell.Spell();
				blink.type = "defense";
				blink.words.addAll(java.util.List.of("base:Space", "command:Shield", "intention:Warding"));
				blink.readGenerated(WordBank.GSON.fromJson("{\"tier\":2,\"description\":\"x\",\"effect_code\":{\"type\":\"shield\",\"primary_value\":20,\"duration\":2},\"minecraft\":{\"form\":\"shell\"}}", com.google.gson.JsonObject.class));
				com.omnispell.spell.CombatEffects.cast(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), blink));
				check(p.position().distanceTo(rvBefore) >= 3, "a defense of Space blinks you a few blocks forward (" + String.format("%.1f", p.position().distanceTo(rvBefore)) + ")");
				p.removeAllEffects();
				p.setHealth(p.getMaxHealth());
			});
			context.waitTicks(3);
			// ---- magic creatures, and the retired Soulbound
			net.minecraft.world.entity.Mob[] mmWitch = new net.minecraft.world.entity.Mob[1];
			net.minecraft.world.level.GameType[] mmMode = new net.minecraft.world.level.GameType[1];
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel lv = ((ServerLevel) p.level());
				mmMode[0] = p.gameMode.getGameModeForPlayer();
				p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
				p.setHealth(p.getMaxHealth());
				var w = EntityType.WITCH.create(lv);
				w.omni$snapTo(p.getX() + 5, p.getY(), p.getZ(), 90f, 0f);
				w.setNoAi(true);
				lv.addFreshEntity(w);
				com.omnispell.world.MagicMobs.become(w, com.omnispell.world.MagicMobs.Kind.TROLL_WITCH);
				w.setTarget(p);
				mmWitch[0] = w;
				check(com.omnispell.world.MagicMobs.kindOf(w) == com.omnispell.world.MagicMobs.Kind.TROLL_WITCH && Math.abs(w.getScale() - 0.8f) < 0.01f, "a troll witch is a witch, shorter (" + w.getScale() + ")");
			});
			context.waitTicks(12);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel lv = ((ServerLevel) p.level());
				int stone = 0, bog = 0;
				for (BlockPos pos : BlockPos.betweenClosed(p.blockPosition().offset(-1, -1, -1), p.blockPosition().offset(1, 2, 1))) {
					if (lv.getBlockState(pos).is(Blocks.MOSSY_COBBLESTONE)) stone++;
					if (lv.getBlockState(pos).is(Blocks.SOUL_SAND)) bog++;
				}
				check(stone >= 4 || bog >= 1, "the troll witch casts on you: a cage of mossy stone or a cursed bog (" + stone + " stone, " + bog + " soul sand)");
				for (BlockPos pos : BlockPos.betweenClosed(p.blockPosition().offset(-1, 0, -1), p.blockPosition().offset(1, 2, 1))) if (lv.getBlockState(pos).is(Blocks.MOSSY_COBBLESTONE)) lv.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
				mmWitch[0].discard();
				p.removeAllEffects();
				// A blood zombie villager always drops a rare scroll.
				var bv = EntityType.ZOMBIE_VILLAGER.create(lv);
				bv.omni$snapTo(p.getX() + 3, p.getY(), p.getZ() + 3, 0f, 0f);
				bv.setNoAi(true);
				lv.addFreshEntity(bv);
				com.omnispell.world.MagicMobs.become(bv, com.omnispell.world.MagicMobs.Kind.BLOOD_VILLAGER);
				bv.omni$hurtServer(lv, lv.damageSources().playerAttack(p), 1000f);
				boolean rare = false;
				for (var item : lv.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, bv.getBoundingBox().inflate(3))) {
					if (item.getItem().is(com.omnispell.item.OmniItems.WORD_SCROLL)) rare = true;
				}
				check(!bv.isAlive() && rare, "a blood zombie villager drops a rare scroll");
				for (var item : lv.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, bv.getBoundingBox().inflate(3))) item.discard();
				p.setGameMode(mmMode[0]);
				// Soulbound (Ender Zoology's) no longer comes into the world; existing items keep it.
				var enchants = lv.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT);
				var soulbound = enchants.get(com.omnispell.item.SoulboundRetired.SOULBOUND);
				if (soulbound.isPresent()) {
					var offers = net.minecraft.world.item.enchantment.EnchantmentHelper.getAvailableEnchantmentResults(30, new ItemStack(Items.BOOK), enchants.listElements().map(h -> (net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment>) h));
					check(offers.stream().noneMatch(e -> e.enchantment.is(com.omnispell.item.SoulboundRetired.SOULBOUND)), "the enchanting table never offers Soulbound (" + offers.size() + " offers)");
					ItemStack book = new ItemStack(Items.ENCHANTED_BOOK);
					net.minecraft.world.item.enchantment.EnchantmentHelper.updateEnchantments(book, m -> m.set(soulbound.get(), 1));
					check(com.omnispell.item.SoulboundRetired.strip(book).is(Items.BOOK), "a freshly rolled Soulbound book comes out a plain book");
					ItemStack kept = new ItemStack(Items.DIAMOND_SWORD);
					kept.enchant(soulbound.get(), 1);
					check(net.minecraft.world.item.enchantment.EnchantmentHelper.getItemEnchantmentLevel(soulbound.get(), kept) == 1, "an item that already has Soulbound keeps it");
				} else {
					check(true, "Soulbound is not in this pack");
				}
			});
			context.waitTicks(3);
			// The late game: the Wandwright's Bench, beacon sockets, the Dragon Egg's waypoints, Razza's prison, the Warden's heart.
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel lv = ((ServerLevel) p.level());
				p.omni$teleportTo(lv, cHome[0].x + 40, cHome[0].y, cHome[0].z + 40, java.util.Set.of(), 0f, 0f, true);
				BlockPos bench = p.blockPosition().offset(2, 0, 0);
				lv.setBlockAndUpdate(bench, OmniItems.WAND_BENCH.defaultBlockState());
				ItemStack beacon = WandItem.create("oak", "beacon");
				p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, beacon);
				p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, new ItemStack(OmniItems.WARDEN_HEART));
				com.omnispell.block.WandBenchBlock.use(p, bench);
				ItemStack held = p.getMainHandItem();
				check(WandItem.sockets(held).equals(java.util.List.of("warden_heart")) && p.getOffhandItem().isEmpty(), "the bench sets a Warden's Heart into a beacon wand (" + WandItem.sockets(held) + ")");
				check(WandItem.effectiveCore(held).has("warden") && WandItem.effectiveCore(held).has("beacon") && WandItem.effectiveCore(held).crit >= 20, "and the beacon wand carries the heart's powers and its crit");
				p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, new ItemStack(Items.DRAGON_EGG));
				com.omnispell.block.WandBenchBlock.use(p, bench);
				p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, new ItemStack(Items.TOTEM_OF_UNDYING));
				com.omnispell.block.WandBenchBlock.use(p, bench);
				boolean heartBack = false;
				for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (p.getInventory().getItem(i).is(OmniItems.WARDEN_HEART)) heartBack = true;
				check(WandItem.sockets(held).equals(java.util.List.of("dragon_egg", "totem_of_undying")) && heartBack, "with both sockets full, the core set first comes back whole (" + WandItem.sockets(held) + ")");
				check(WandItem.keptOnDeath(held), "a beacon holding a Dragon Egg is kept on death");
				com.omnispell.player.PlayerData data = PlayerStore.get(p);
				check(WandItem.effectiveCore(held).mana.getOrDefault(com.omnispell.player.ManaPool.PHASE, 0) == 25, "beacon + egg: every reserve 15% + 10% deeper (" + WandItem.effectiveCore(held).mana + ")");
				com.omnispell.block.WandBenchBlock.use(p, bench); // the off hand is empty again: the last core comes out
				check(WandItem.sockets(held).equals(java.util.List.of("dragon_egg")), "an empty other hand takes the last core out");
				check(WandItem.keptOnDeath(WandItem.create("oak", "dragon_egg")) && !WandItem.keptOnDeath(WandItem.create("oak", "flint")), "a Dragon Egg wand is kept on death, a flint one is not");
				// Taking a wand apart: sneak and use twice.
				p.setShiftKeyDown(true);
				com.omnispell.block.WandBenchBlock.use(p, bench);
				check(WandItem.isWand(p.getMainHandItem()), "the first sneak-use only warns");
				com.omnispell.block.WandBenchBlock.use(p, bench);
				p.setShiftKeyDown(false);
				check(!WandItem.isWand(p.getMainHandItem()), "the second takes the wand apart (" + p.getMainHandItem() + ")");
				// Dropped, a boss wand and the rarest cores never burn or despawn; an everyday core does as it always did.
				{
					ServerLevel keepLevel = ((ServerLevel) p.level());
					var heart = new net.minecraft.world.entity.item.ItemEntity(keepLevel, p.getX() + 2, p.getY() + 1, p.getZ(), new ItemStack(OmniItems.WARDEN_HEART));
					var beaconWand = new net.minecraft.world.entity.item.ItemEntity(keepLevel, p.getX() + 2, p.getY() + 1, p.getZ() + 1, WandItem.create("oak", "beacon"));
					var rod = new net.minecraft.world.entity.item.ItemEntity(keepLevel, p.getX() + 2, p.getY() + 1, p.getZ() + 2, new ItemStack(Items.BLAZE_ROD));
					var plainWand = new net.minecraft.world.entity.item.ItemEntity(keepLevel, p.getX() + 2, p.getY() + 1, p.getZ() + 3, WandItem.create("oak", "flint"));
					for (var dropped : java.util.List.of(heart, beaconWand, rod, plainWand)) keepLevel.addFreshEntity(dropped);
					boolean heartSafe = !heart.omni$hurtServer(keepLevel, keepLevel.damageSources().lava(), 100f) && heart.isAlive() && heart.isInvulnerable();
					boolean wandSafe = !beaconWand.omni$hurtServer(keepLevel, keepLevel.damageSources().inFire(), 100f) && beaconWand.isAlive();
					rod.omni$hurtServer(keepLevel, keepLevel.damageSources().lava(), 100f);
					check(heartSafe && wandSafe && !rod.isAlive() && !plainWand.isInvulnerable(),
							"a dropped Warden's Heart and beacon wand are fireproof and kept; a blaze rod and a flint wand are not (" + heartSafe + ", " + wandSafe + ", " + rod.isAlive() + ")");
					for (var dropped : java.util.List.of(heart, beaconWand, rod, plainWand)) dropped.discard();
				}
				check(Math.abs(com.omnispell.spell.Casting.boltCost(com.omnispell.item.WandParts.core("warden_heart")) - 5.0 / 3.0) < 1e-9
						&& com.omnispell.spell.Casting.boltCost(com.omnispell.item.WandParts.core("flint")) == 5.0, "the Warden's heart's sonic bolt costs a third of the Force");
				// The Warden's heart: a hard knockback on every hit, and blindness three times in ten.
				{
					ServerLevel wLevel = ((ServerLevel) p.level());
					var struck = EntityType.COW.create(wLevel);
					struck.omni$snapTo(p.getX() + 3, p.getY(), p.getZ(), 0f, 0f);
					wLevel.addFreshEntity(struck);
					int blinded = 0;
					double thrown = 0;
					for (int t = 0; t < 60; t++) {
						struck.setDeltaMovement(Vec3.ZERO);
						struck.removeAllEffects();
						com.omnispell.item.CoreAbilities.wardenHit(p, struck);
						thrown = Math.max(thrown, struck.getDeltaMovement().horizontalDistance());
						if (struck.hasEffect(MobEffects.BLINDNESS)) blinded++;
					}
					check(thrown > 0.9 && blinded >= 6 && blinded <= 32, "a Warden's heart hit throws back hard (" + String.format("%.2f", thrown) + ") and blinds about three times in ten (" + blinded + " of 60)");
					struck.discard();
				}
				// The world's threats grow with the player: a fifth of their rate at first, all of it at full power.
				{
					ServerLevel tLevel = ((ServerLevel) p.level());
					double rate = com.omnispell.world.ThreatScale.rate(p);
					int hits = 0;
					for (long night = 0; night < 4000; night++) if (com.omnispell.world.ThreatScale.roll(0.2, night, 42L)) hits++;
					check(rate >= 0.2 && rate <= 1.0 && Math.abs(hits / 4000.0 - 0.2) < 0.03, "threats come at a rate weighed by power (this player " + String.format("%.2f", rate) + "; a 20% roll came " + hits + " nights of 4000)");
					int keptPieces = 0;
					java.util.List<net.minecraft.world.entity.monster.Zombie> armoured = new java.util.ArrayList<>();
					for (int z = 0; z < 25; z++) {
						var armouredZombie = EntityType.ZOMBIE.create(tLevel);
						armouredZombie.omni$snapTo(p.getX() + 6 + z % 5, p.getY(), p.getZ() + 6 + z / 5, 0f, 0f);
						for (var slot : new net.minecraft.world.entity.EquipmentSlot[]{net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.entity.EquipmentSlot.CHEST, net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET}) {
							armouredZombie.setItemSlot(slot, new ItemStack(slot == net.minecraft.world.entity.EquipmentSlot.HEAD ? Items.IRON_HELMET : slot == net.minecraft.world.entity.EquipmentSlot.CHEST ? Items.IRON_CHESTPLATE : slot == net.minecraft.world.entity.EquipmentSlot.LEGS ? Items.IRON_LEGGINGS : Items.IRON_BOOTS));
						}
						tLevel.addFreshEntity(armouredZombie);
						armoured.add(armouredZombie);
					}
					for (var armouredZombie : armoured) {
						for (var slot : new net.minecraft.world.entity.EquipmentSlot[]{net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.entity.EquipmentSlot.CHEST, net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET}) if (!armouredZombie.getItemBySlot(slot).isEmpty()) keptPieces++;
						armouredZombie.discard();
					}
					check(Math.abs(keptPieces / 100.0 - rate) < 0.2, "a new monster keeps its armour about as often as the player's rate (" + keptPieces + " of 100 pieces, rate " + String.format("%.2f", rate) + ")");
					if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("enhancedcelestials2core")) {
						var res = tLevel.getServer().getResourceManager().getResource(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("enhancedcelestials2defaultlunarevents", "enhancedcelestials2core/lunar/event_probability/blood_moon.json"));
						String text = "";
						try {
							if (res.isPresent()) text = new String(res.get().open().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
						} catch (java.io.IOException ignored) {
						}
						var ruleTypes = net.minecraft.core.registries.BuiltInRegistries.REGISTRY.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("enhancedcelestials2core", "lunar/event_spawn_rule_type"));
						check(text.contains("omnispell:power") && ruleTypes != null && ruleTypes.containsKey(com.omnispell.Omnispell.id("power")),
								"a blood moon rises only as often as the world's power allows (data asks: " + text.contains("omnispell:power") + ", rule known: " + (ruleTypes != null && ruleTypes.containsKey(com.omnispell.Omnispell.id("power"))) + ")");
					}
				}
				{
					var fallen = new net.minecraft.world.entity.item.ItemEntity(p.level(), p.getX() + 2, p.getY() + 1, p.getZ(), new ItemStack(Items.IRON_INGOT, 5));
					com.omnispell.player.Reliquary.keepSafe(fallen);
					p.level().addFreshEntity(fallen);
					boolean lasts = fallen.getAge() == -6000;
					boolean safe = !fallen.omni$hurtServer(((ServerLevel) p.level()), p.level().damageSources().lava(), 100f) && !fallen.omni$hurtServer(((ServerLevel) p.level()), p.level().damageSources().explosion(null, null), 100f) && fallen.isAlive();
					check(lasts && safe, "what falls from a death lies ten minutes, and fire and blasts do not take it (" + lasts + ", " + safe + ")");
					fallen.discard();
				}
				int preciousOdd = 0;
				for (String precious : com.omnispell.block.WandBenchBlock.PRECIOUS) if (com.omnispell.block.WandBenchBlock.salvage(precious) < 1f || !com.omnispell.item.WandParts.CORES.containsKey(precious)) preciousOdd++;
				check(preciousOdd == 0 && com.omnispell.block.WandBenchBlock.salvage("blaze_rod") == 0.6f, "the rarest cores always come back from the bench, the rest 60% of the time");
				lv.setBlockAndUpdate(bench, Blocks.AIR.defaultBlockState());
				// Summoning a waypoint with the egg: 3 Phase; taking it back returns it; the egg then waits.
				p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, WandItem.create("oak", "dragon_egg"));
				var mode = p.gameMode.getGameModeForPlayer();
				p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
				data.summonReady = 0;
				data.mana[com.omnispell.player.ManaPool.PHASE.ordinal()] = com.omnispell.player.Mana.max(p, com.omnispell.player.ManaPool.PHASE);
				double full = data.mana[com.omnispell.player.ManaPool.PHASE.ordinal()];
				BlockPos sw = p.blockPosition().offset(0, 0, 3);
				lv.setBlockAndUpdate(sw, Blocks.AIR.defaultBlockState());
				com.omnispell.waypoint.Summoning.summon(p, lv, sw);
				check(lv.getBlockState(sw).is(OmniItems.SUMMONED_WAYPOINT) && Math.abs(data.mana[com.omnispell.player.ManaPool.PHASE.ordinal()] - (full - 3)) < 0.01, "sneak-use with an egg wand summons a waypoint for 3 Phase");
				com.omnispell.waypoint.Summoning.dismiss(p, lv, sw);
				check(lv.getBlockState(sw).isAir() && Math.abs(data.mana[com.omnispell.player.ManaPool.PHASE.ordinal()] - full) < 0.01, "taking it back returns the Phase");
				com.omnispell.waypoint.Summoning.summon(p, lv, sw);
				check(lv.getBlockState(sw).isAir(), "and the egg waits twenty seconds before it summons again");
				data.summonReady = 0;
				ServerLevel theEnd = lv.getServer().getLevel(net.minecraft.world.level.Level.END);
				com.omnispell.waypoint.Summoning.summon(p, theEnd, new BlockPos(100, 70, 100));
				check(theEnd.getBlockState(new BlockPos(100, 70, 100)).is(OmniItems.SUMMONED_WAYPOINT) && data.summoned != null, "the egg's waypoint can be summoned in the End");
				com.omnispell.waypoint.Summoning.dismiss(p, theEnd, new BlockPos(100, 70, 100));
				// A colour: it takes you to a waypoint of that colour, and is spent.
				data.summonReady = 0;
				data.mana[com.omnispell.player.ManaPool.PHASE.ordinal()] = full;
				com.omnispell.waypoint.Summoning.summon(p, lv, sw);
				BlockPos endA = p.blockPosition().offset(30, 0, 0);
				lv.setBlockAndUpdate(endA, OmniItems.WAYPOINT.defaultBlockState().setValue(com.omnispell.waypoint.WaypointBlock.COLOR, 5));
				com.omnispell.waypoint.Waypoints.place(lv, endA, "test-egg-pair", 5, "Far Field");
				com.omnispell.waypoint.Summoning.choose(p, sw.getX() + " " + sw.getY() + " " + sw.getZ() + "|c|5");
				boolean atFive = false;
				for (var pr : com.omnispell.waypoint.Waypoints.pairs(s).values()) {
					if (pr.color != 5) continue;
					for (var en : pr.ends) if (en.dimension.equals(p.level().dimension().location().toString()) && p.blockPosition().closerThan(en.pos().above(), 2)) atFive = true;
				}
				check(atFive && lv.getBlockState(sw).isAir(), "a colour takes you to a waypoint of that colour, and the summoned one is spent (" + p.blockPosition() + ")");
				p.omni$teleportTo(lv, endA.getX() + 0.5, endA.getY() + 1, endA.getZ() + 0.5, java.util.Set.of(), 0f, 0f, true);
				// A realm: the Nether, open twenty seconds.
				p.omni$teleportTo(lv, sw.getX() + 0.5, sw.getY(), sw.getZ() - 2.5, java.util.Set.of(), 0f, 0f, true);
				data.summonReady = 0;
				data.mana[com.omnispell.player.ManaPool.PHASE.ordinal()] = full;
				com.omnispell.waypoint.Summoning.summon(p, lv, sw);
				check(lv.getBlockState(sw).is(OmniItems.SUMMONED_WAYPOINT), "summoned again once the egg is ready");
				com.omnispell.waypoint.Summoning.choose(p, sw.getX() + " " + sw.getY() + " " + sw.getZ() + "|r|2");
				check(p.level().dimension() == net.minecraft.world.level.Level.NETHER, "the Nether is a choice: you go through (" + p.level().dimension().location() + ")");
				check(lv.getBlockState(sw).is(OmniItems.SUMMONED_WAYPOINT) && lv.getBlockState(sw).getValue(com.omnispell.waypoint.SummonedWaypointBlock.REALM) == 2, "and it stands open for the others");
				BlockPos landed = p.blockPosition();
				check(p.level().getBlockState(landed).getCollisionShape(p.level(), landed).isEmpty() && !p.level().getBlockState(landed.below()).isAir(), "you land somewhere you can stand (" + landed + ")");
				// The other realms of the pack: each one this world has is a choice, and you land where you can stand.
				for (int realm = 6; realm < com.omnispell.waypoint.Summoning.REALMS.length; realm++) {
					ServerLevel there = s.getLevel(com.omnispell.waypoint.Summoning.realmKey(realm));
					String realmName = com.omnispell.waypoint.Summoning.REALM_NAMES[realm];
					if (there == null) {
						System.out.println("[omnispell-test] the " + realmName + " is not in this world: not tried");
						continue;
					}
					p.omni$teleportTo(lv, sw.getX() + 0.5, sw.getY(), sw.getZ() - 2.5, java.util.Set.of(), 0f, 0f, true);
					lv.removeBlock(sw, false);
					data.summoned = null;
					data.summonReady = 0;
					data.mana[com.omnispell.player.ManaPool.PHASE.ordinal()] = full;
					com.omnispell.waypoint.Summoning.summon(p, lv, sw);
					com.omnispell.waypoint.Summoning.choose(p, sw.getX() + " " + sw.getY() + " " + sw.getZ() + "|r|" + realm);
					check(p.level() == there, "the " + realmName + " is a choice: you go through (" + p.level().dimension().location() + ")");
					BlockPos stood = p.blockPosition();
					check(there.getBlockState(stood).getCollisionShape(there, stood).isEmpty() && !there.getBlockState(stood.below()).getCollisionShape(there, stood.below()).isEmpty(),
							"in the " + realmName + " you land somewhere you can stand (" + stood + ")");
				}
				p.omni$teleportTo(lv.getServer().getLevel(net.minecraft.world.level.Level.NETHER), landed.getX() + 0.5, landed.getY(), landed.getZ() + 0.5, java.util.Set.of(), 0f, 0f, true);
				// Razza's prison: raised on arrival, with mythwood and a way out.
				data.bosses.add("ender_dragon");
				com.omnispell.realm.RazzaRealm.enter(p, ((ServerLevel) p.level()), landed);
				ServerLevel prison = ((ServerLevel) p.level());
				check(com.omnispell.realm.RazzaRealm.is(prison), "a way to Razza's prison takes you there");
				check(prison.getBlockState(com.omnispell.realm.RazzaRealm.EXIT).is(OmniItems.RAZZA_EXIT) && prison.getBlockState(new BlockPos(9, com.omnispell.realm.RazzaRealm.FLOOR_Y + 1, 9)).is(OmniItems.MYTHWOOD_LOG), "the chamber is raised, with mythwood trees and the way out");
				com.omnispell.boss.BossDef razzaDef = null;
				for (var e : prison.getAllEntities()) {
					com.omnispell.boss.BossDef def = com.omnispell.boss.Bosses.defOf(e);
					if (def != null && def.id.equals("razza")) {
						razzaDef = def;
						e.discard();
					}
				}
				check(razzaDef != null, "and Razza waits at its centre");
				// There is only ever one Razza: a second is sent away, coming back calls no other, and he keeps his wounds.
				{
					var first = com.omnispell.boss.Bosses.spawn(prison, new Vec3(0.5, com.omnispell.realm.RazzaRealm.FLOOR_Y + 1, 0.5), razzaDef);
					var second = com.omnispell.boss.Bosses.spawn(prison, new Vec3(3.5, com.omnispell.realm.RazzaRealm.FLOOR_Y + 1, 0.5), razzaDef);
					com.omnispell.realm.RazzaRealm.tick(s);
					int razzas = 0;
					net.minecraft.world.entity.LivingEntity survivor = null;
					for (var e : prison.getAllEntities()) {
						com.omnispell.boss.BossDef def = com.omnispell.boss.Bosses.defOf(e);
						if (def != null && def.id.equals("razza") && e.isAlive()) {
							razzas++;
							survivor = (net.minecraft.world.entity.LivingEntity) e;
						}
					}
					check(razzas == 1 && first != null && second != null, "of two Razzas, one is sent away (" + razzas + " left)");
					survivor.setHealth(100f);
					com.omnispell.realm.RazzaRealm.enter(p, prison, landed);
					int razzasAfter = 0;
					for (var e : prison.getAllEntities()) {
						com.omnispell.boss.BossDef def = com.omnispell.boss.Bosses.defOf(e);
						if (def != null && def.id.equals("razza") && e.isAlive()) razzasAfter++;
					}
					check(razzasAfter == 1 && survivor.isAlive() && survivor.getHealth() == 100f, "coming back calls no second Razza, and he keeps his wounds (" + razzasAfter + ", " + survivor.getHealth() + ")");
					float max = survivor.getMaxHealth();
					long razzaIdle = com.omnispell.realm.RazzaRealm.IDLE, mend = com.omnispell.realm.RazzaRealm.MEND;
					check(com.omnispell.realm.RazzaRealm.mended(100f, max, razzaIdle) == 100f
							&& Math.abs(com.omnispell.realm.RazzaRealm.mended(100f, max, razzaIdle + mend / 2) - Math.min(max, 100f + max / 2)) < 0.01f
							&& com.omnispell.realm.RazzaRealm.mended(100f, max, razzaIdle + mend * 3) == max,
							"left alone five minutes, he begins to mend, and is whole ten minutes later");
					survivor.discard();
				}
				prison.setBlockAndUpdate(new BlockPos(9, com.omnispell.realm.RazzaRealm.FLOOR_Y + 2, 9), Blocks.AIR.defaultBlockState());
				com.omnispell.realm.RazzaRealm.build(prison);
				check(prison.getBlockState(new BlockPos(9, com.omnispell.realm.RazzaRealm.FLOOR_Y + 2, 9)).is(OmniItems.MYTHWOOD_LOG), "the mythwood grows back");
				com.omnispell.realm.RazzaRealm.leave(p);
				check(p.level().dimension() == net.minecraft.world.level.Level.NETHER && p.blockPosition().closerThan(landed, 3), "the way out takes you back where you came in");
				p.omni$teleportTo(lv, cHome[0].x + 40, cHome[0].y, cHome[0].z + 40, java.util.Set.of(), 0f, 0f, true);
				p.setGameMode(mode);
				// Mythicus spells cost what a middling spell costs.
				com.omnispell.spell.Spell plainBolt = new com.omnispell.spell.Spell();
				plainBolt.type = "attack";
				plainBolt.tier = 5;
				plainBolt.words.addAll(java.util.List.of("base:Light", "command:Release", "intention:Malice"));
				com.omnispell.spell.Spell mythBolt = new com.omnispell.spell.Spell();
				mythBolt.type = "attack";
				mythBolt.tier = 5;
				mythBolt.words.addAll(java.util.List.of("base:Mythic", "command:Release", "intention:Malice"));
				check(com.omnispell.spell.Casting.manaCost(mythBolt) < com.omnispell.spell.Casting.manaCost(plainBolt) * 0.7 && !mythBolt.forbidden(), "a Mythicus spell costs about two thirds, and is not dark magic");
				// The blood zombie villager wears an arcanist's rags; a bitten arcanist becomes one.
				var arcanist = EntityType.VILLAGER.create(lv);
				arcanist.setVillagerData(arcanist.getVillagerData().setProfession(com.omnispell.world.Arcanist.ARCANIST));
				var bitten = EntityType.ZOMBIE_VILLAGER.create(lv);
				bitten.omni$snapTo(p.getX() + 4, p.getY(), p.getZ(), 0f, 0f);
				bitten.setNoAi(true);
				lv.addFreshEntity(bitten);
				com.omnispell.world.MagicMobs.onConversion(arcanist, bitten);
				check(com.omnispell.world.MagicMobs.kindOf(bitten) == com.omnispell.world.MagicMobs.Kind.BLOOD_VILLAGER && bitten.getVillagerData().getProfession() == com.omnispell.world.Arcanist.ARCANIST, "a bitten arcanist rises as a blood zombie villager, in its robes");
				bitten.discard();
				// A dragon called back and slain again leaves another egg.
				ServerLevel end = lv.getServer().getLevel(net.minecraft.world.level.Level.END);
				var dragon = EntityType.ENDER_DRAGON.create(end);
				BlockPos podium = end.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, net.minecraft.world.level.levelgen.feature.EndPodiumFeature.getLocation(BlockPos.ZERO));
				com.omnispell.OmniLoot.dragonSlain(dragon, true);
				boolean egg = end.getBlockState(podium).is(Blocks.DRAGON_EGG) || !end.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(podium).inflate(3), e -> e.getItem().is(Items.DRAGON_EGG)).isEmpty();
				check(egg, "a dragon slain again leaves another egg (" + podium + ")");
				end.setBlockAndUpdate(podium, Blocks.AIR.defaultBlockState());
				p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
				p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, ItemStack.EMPTY);
				for (int i = 0; i < p.getInventory().getContainerSize(); i++) { // only the cores this handed out; the starter bundle stays
					ItemStack it = p.getInventory().getItem(i);
					if (it.is(OmniItems.WARDEN_HEART) || it.is(Items.DRAGON_EGG) || it.is(Items.TOTEM_OF_UNDYING) || it.is(Items.BEACON)) p.getInventory().setItem(i, ItemStack.EMPTY);
				}
			});
			context.waitTicks(3);
			// ---- Ars-inspired pieces: more ways for an attack to reach its foes, what a hit can do and leave, and three ways to move.
			BlockPos[] arsAt = new BlockPos[1];
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel arsLevel = ((ServerLevel) p.level());
				BlockPos arsHome = BlockPos.containing(cHome[0]).offset(160, 40, 0);
				for (int x = -18; x <= 18; x++) for (int z = -18; z <= 18; z++) {
					arsLevel.setBlockAndUpdate(arsHome.offset(x, -1, z), Blocks.STONE.defaultBlockState());
					for (int y = 0; y < 5; y++) arsLevel.setBlockAndUpdate(arsHome.offset(x, y, z), Blocks.AIR.defaultBlockState());
				}
				arsAt[0] = arsHome;
				p.omni$teleportTo(arsLevel, arsHome.getX() + 0.5, arsHome.getY(), arsHome.getZ() + 0.5, java.util.Set.of(), 0f, 0f, true);
				com.omnispell.spell.Modifiers.clear(p);
			});
			context.waitTicks(20);
			net.minecraft.world.entity.Mob[] arsFoes = new net.minecraft.world.entity.Mob[4];
			Vec3[] arsSpots = new Vec3[2];
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel arsLevel = ((ServerLevel) p.level());
				BlockPos arsHome = arsAt[0];
				p.omni$teleportTo(arsLevel, arsHome.getX() + 0.5, arsHome.getY(), arsHome.getZ() + 0.5, java.util.Set.of(), 0f, 0f, true);
				// A touch lands on a foe within arm's reach, and not on one beyond it.
				var near = stillFoe(arsLevel, arsHome, 0, 3);
				p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, near.getBoundingBox().getCenter());
				castArs(p, arsSpell("touch", "none", "none"));
				check(hurt(near), "a touch lands on a foe within reach (" + near.getHealth() + ")");
				near.discard();
				var beyond = stillFoe(arsLevel, arsHome, 0, 9);
				p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, beyond.getBoundingBox().getCenter());
				castArs(p, arsSpell("touch", "none", "none"));
				check(!hurt(beyond), "and not on one beyond it");
				beyond.discard();
				// A seeking bolt curves onto a foe your aim misses.
				var aside = stillFoe(arsLevel, arsHome, 4, 8);
				p.setYRot(0f);
				p.setXRot(0f);
				castArs(p, arsSpell("seeker", "none", "none"));
				check(hurt(aside), "a seeking bolt finds a foe off to the side (" + aside.getHealth() + ")");
				aside.discard();
				// A volley strikes three foes ahead.
				var v1 = stillFoe(arsLevel, arsHome, -2, 8);
				var v2 = stillFoe(arsLevel, arsHome, 0, 9);
				var v3 = stillFoe(arsLevel, arsHome, 2, 8);
				p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, v2.getBoundingBox().getCenter());
				castArs(p, arsSpell("volley", "none", "none"));
				check(hurt(v1) && hurt(v2) && hurt(v3), "a volley strikes three foes ahead (" + v1.getHealth() + ", " + v2.getHealth() + ", " + v3.getHealth() + ")");
				v1.discard();
				v2.discard();
				v3.discard();
				// A nova hits everything around you, behind you too, and spares a villager.
				var behind = stillFoe(arsLevel, arsHome, 0, -3);
				var side = stillFoe(arsLevel, arsHome, 3, 0);
				var villager = EntityType.VILLAGER.create(arsLevel);
				villager.omni$snapTo(arsHome.getX() - 4.0, arsHome.getY(), arsHome.getZ() + 1.5, 0f, 0f); // inside the ring, and out of reach of any burst around the zombies
				villager.setNoAi(true);
				arsLevel.addFreshEntity(villager);
				castArs(p, arsSpell("nova", "none", "none"));
				check(hurt(behind) && hurt(side) && !hurt(villager), "a nova hits the foes around you and spares a villager (" + behind.getHealth() + ", " + side.getHealth() + ", " + villager.getHealth() + ")");
				behind.discard();
				side.discard();
				villager.discard();
				// Trading places with what it hits.
				var other = stillFoe(arsLevel, arsHome, 0, 7);
				Vec3 was = other.position();
				p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, other.getBoundingBox().getCenter());
				castArs(p, arsSpell("bolt", "swap", "none"));
				check(p.position().distanceTo(was) < 1.0 && other.position().distanceTo(new Vec3(arsHome.getX() + 0.5, arsHome.getY(), arsHome.getZ() + 0.5)) < 1.0, "a swapping bolt trades your place with the foe's");
				other.discard();
				p.omni$teleportTo(arsLevel, arsHome.getX() + 0.5, arsHome.getY(), arsHome.getZ() + 0.5, java.util.Set.of(), 0f, 0f, true);
				// Unravelling strips its effects.
				var blessed = stillFoe(arsLevel, arsHome, 0, 6);
				blessed.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.MOVEMENT_SPEED, 600, 1));
				blessed.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.DAMAGE_BOOST, 600, 1));
				p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, blessed.getBoundingBox().getCenter());
				castArs(p, arsSpell("bolt", "unravel", "none"));
				check(!blessed.hasEffect(MobEffects.MOVEMENT_SPEED) && !blessed.hasEffect(MobEffects.DAMAGE_BOOST), "an unravelling bolt strips the foe's blessings");
				blessed.discard();
				// What a hit can leave.
				String[][] leaves = {{"wither", "withers"}, {"glow", "glows"}, {"float", "floats"}, {"burn", "burns"}, {"blind", "is blinded"}, {"mark", "is marked"}, {"heavy", "is made heavy"}};
				for (String[] leave : leaves) {
					var foe = stillFoe(arsLevel, arsHome, 0, 6);
					p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, foe.getBoundingBox().getCenter());
					castArs(p, arsSpell("bolt", "none", leave[0]));
					boolean took = switch (leave[0]) {
						case "wither" -> foe.hasEffect(MobEffects.WITHER);
						case "glow" -> foe.hasEffect(MobEffects.GLOWING);
						case "float" -> foe.hasEffect(MobEffects.LEVITATION);
						case "burn" -> foe.isOnFire();
						case "blind" -> foe.hasEffect(MobEffects.BLINDNESS);
						case "mark" -> com.omnispell.spell.Afflictions.marked(foe);
						default -> com.omnispell.spell.Afflictions.heavy(foe) && foe.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.GRAVITY) > 0.1;
					};
					check(took, "a hit can leave a foe that " + leave[1]);
					foe.discard();
				}
				// A marked foe takes more of the same blow.
				var plain = stillFoe(arsLevel, arsHome, -3, 6);
				var marked = stillFoe(arsLevel, arsHome, 3, 6);
				com.omnispell.spell.Afflictions.mark(marked, 200);
				plain.omni$hurtServer(arsLevel, arsLevel.damageSources().magic(), 6f);
				marked.omni$hurtServer(arsLevel, arsLevel.damageSources().magic(), 6f);
				check(marked.getHealth() < plain.getHealth() - 1, "a marked foe takes more of the same blow (" + plain.getHealth() + " / " + marked.getHealth() + ")");
				plain.discard();
				marked.discard();
				// Fire flares on what already burns.
				var cold = stillFoe(arsLevel, arsHome, -3, 6);
				var burning = stillFoe(arsLevel, arsHome, 3, 6);
				for (var z : new net.minecraft.world.entity.Mob[]{cold, burning}) z.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.FIRE_RESISTANCE, 600, 0));
				burning.setRemainingFireTicks(200);
				com.omnispell.spell.Modifiers.clear(p);
				com.omnispell.spell.Modifiers.add(p, "flare", 100, 200);
				var flareCast = new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), arsSpell("bolt", "none", "none"));
				com.omnispell.spell.CombatEffects.strike(flareCast, cold, 10, false);
				com.omnispell.spell.CombatEffects.strike(flareCast, burning, 10, false);
				check(burning.getHealth() < cold.getHealth() - 1, "fire flares on a foe that already burns (" + cold.getHealth() + " / " + burning.getHealth() + ")");
				com.omnispell.spell.Modifiers.clear(p);
				cold.discard();
				burning.discard();
				// The lingering ones: orbs that circle you, a pulling field, a rune, and spikes erupting in a line.
				arsFoes[0] = stillFoe(arsLevel, arsHome, 1.8, 0.5);
				castArs(p, arsSpell("orbit", "none", "none"));
				check(com.omnispell.spell.Deliveries.orbiting(p), "orbs circle you");
				// Off to the side of where the field lands (aiming near a creature centres the field on it), inside its ring.
				arsFoes[1] = stillFoe(arsLevel, arsHome, -6.13, 10.66);
				// A mob with no AI cannot be moved at all, so this one keeps its AI and is slowed to a standstill instead.
				arsFoes[1].setNoAi(false);
				arsFoes[1].addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 600, 9));
				p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, new Vec3(arsHome.getX() - 7.5, arsHome.getY(), arsHome.getZ() + 9.5));
				var arsWell = arsSpell("field", "pull", "none");
				castArs(p, arsWell);
				arsSpots[0] = arsFoes[1].position();
				// Aimed clear of the other foes: aiming near a creature lays the rune under it.
				p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, new Vec3(arsHome.getX() + 6.5, arsHome.getY(), arsHome.getZ() - 5.5));
				castArs(p, arsSpell("rune", "none", "none"));
				check(com.omnispell.spell.Deliveries.runes(p) == 1, "a rune is laid on the ground");
				arsFoes[2] = stillFoe(arsLevel, arsHome, 6, -6);
				arsFoes[3] = stillFoe(arsLevel, arsHome, -5, -7);
				p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, arsFoes[3].getBoundingBox().getCenter());
				castArs(p, arsSpell("eruption", "none", "none"));
				// The book says what each does.
				String wellText = com.omnispell.spell.Mechanics.account(arsWell);
				check(wellText.contains("dragging them to its middle") && !wellText.contains("dragged toward you"), "a pulling field's book drags toward its middle: " + wellText);
				String orbitText = com.omnispell.spell.Mechanics.account(arsSpell("orbit", "none", "mark", "flare:55:3"));
				check(orbitText.contains("Orbs circle you") && orbitText.contains("marked") && orbitText.contains("more damage to foes that are on fire"), "and an orbit's book says what it does: " + orbitText);
			});
			context.waitTicks(50);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				check(hurt(arsFoes[0]), "the orbs strike a foe that stands close (" + arsFoes[0].getHealth() + ")");
				check(hurt(arsFoes[1]) && arsFoes[1].position().distanceTo(arsSpots[0]) > 0.8, "a pulling field strikes the foe in it and drags it toward its heart (" + arsFoes[1].getHealth() + ", moved " + String.format("%.1f", arsFoes[1].position().distanceTo(arsSpots[0])) + ")");
				check(hurt(arsFoes[2]) && com.omnispell.spell.Deliveries.runes(p) == 0, "the rune springs on the foe standing on it, and is spent (" + arsFoes[2].getHealth() + ")");
				check(hurt(arsFoes[3]), "spikes erupt in a line and strike the foe at its end (" + arsFoes[3].getHealth() + ")");
				for (var z : arsFoes) z.discard();
				com.omnispell.spell.Deliveries.clear();
				// Three ways to move: a leap, a bounce instead of a hard landing, and a glide.
				com.omnispell.spell.Spell spring = new com.omnispell.spell.Spell();
				spring.type = "defense";
				spring.tier = 2;
				spring.words.addAll(java.util.List.of("base:Air", "command:Ascend", "intention:Liberation"));
				spring.code.type = "buff";
				spring.code.duration = 3;
				spring.plan = new com.omnispell.spell.Spell.Plan();
				spring.plan.version = 9;
				spring.plan.form = "boon";
				spring.plan.extras.addAll(java.util.List.of("leap", "glide", "bounce"));
				check(com.omnispell.spell.CombatEffects.cast(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), spring)) && p.getDeltaMovement().y > 0.5, "a leap springs you into the air (" + String.format("%.2f", p.getDeltaMovement().y) + ")");
				check(com.omnispell.spell.Modifiers.has(p, "glide") && com.omnispell.spell.Modifiers.has(p, "bounce"), "and the glide and the bounce are yours for a while");
				String springText = com.omnispell.spell.Mechanics.account(spring);
				check(springText.contains("spring high into the air") && springText.contains("glide") && springText.contains("bounce when you land"), "and the book says so: " + springText);
				float arsBefore = p.getHealth();
				p.omni$hurtServer(((ServerLevel) p.level()), p.level().damageSources().fall(), 6f);
				check(p.getHealth() >= arsBefore && p.getDeltaMovement().y > 0.4, "a hard landing bounces you back up instead of hurting (" + p.getHealth() + " / " + arsBefore + ")");
				p.getAbilities().flying = false;
				p.setOnGround(false);
				p.setDeltaMovement(0, -0.6, 0);
				com.omnispell.spell.Afflictions.tick(s);
				Vec3 gliding = p.getDeltaMovement();
				check(gliding.horizontalDistance() > 0.4 && gliding.y > -0.2, "falling, you glide forward the way you look (" + String.format("%.2f, %.2f", gliding.horizontalDistance(), gliding.y) + ")");
				com.omnispell.spell.Modifiers.clear(p);
				// The risen dead fight for you, capped against the sun.
				com.omnispell.spell.Spell risen = new com.omnispell.spell.Spell();
				risen.type = "conjuration";
				risen.tier = 2;
				risen.words.addAll(java.util.List.of("base:Death", "command:Summon", "intention:Malice"));
				risen.code.type = "summon";
				risen.code.primaryValue = 12;
				risen.code.modifiers.add("summoned_creature:12:4:Risen_Thrall");
				risen.plan = new com.omnispell.spell.Spell.Plan();
				risen.plan.version = 9;
				risen.plan.form = "creature";
				risen.plan.body = "undead";
				check(com.omnispell.spell.Conjuring.spawn(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), risen), "Risen Thrall", 12, 4), "the dead are raised");
				var thralls = p.level().getEntitiesOfClass(net.minecraft.world.entity.monster.Zombie.class, p.getBoundingBox().inflate(8), com.omnispell.spell.Conjuring::isConjured);
				check(!thralls.isEmpty() && thralls.get(0).getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).is(Items.LEATHER_HELMET), "a risen corpse fights for you, capped against the sun (" + thralls.size() + ")");
				check(com.omnispell.spell.Conjuring.describe(risen, "Risen Thrall").contains("risen corpse"), "and the book calls it a risen corpse");
				for (var t : thralls) t.discard();
				p.omni$teleportTo(((ServerLevel) p.level()), cHome[0].x, cHome[0].y, cHome[0].z, java.util.Set.of(), 0f, 0f, true);
			});
			context.waitTicks(3);
			// ---- Statues of you: made of the spell's stuff, wearing your clothes, biting back at what strikes them.
			// Back to the platform first, and a moment for it to load: what is spawned as you arrive is not found at once.
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				p.omni$teleportTo(((ServerLevel) p.level()), arsAt[0].getX() + 0.5, arsAt[0].getY(), arsAt[0].getZ() + 0.5, java.util.Set.of(), 0f, 0f, true);
			});
			context.waitTicks(20);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel stLevel = ((ServerLevel) p.level());
				BlockPos stHome = arsAt[0];
				ItemStack keptChest = p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).copy();
				p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
				com.omnispell.spell.Spell wrap = new com.omnispell.spell.Spell();
				wrap.type = "defense";
				wrap.tier = 2;
				wrap.words.addAll(java.util.List.of("base:Silk", "command:Close", "intention:Concealment"));
				wrap.code.type = "buff";
				wrap.code.duration = 3;
				wrap.plan = new com.omnispell.spell.Spell.Plan();
				wrap.plan.version = 9;
				wrap.plan.form = "cocoon";
				wrap.plan.extras.add("decoy");
				var stStriker = stillFoe(stLevel, stHome, 0, 4);
				stStriker.setNoAi(false);
				com.omnispell.spell.CombatEffects.cast(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), wrap));
				var statues = stLevel.getEntitiesOfClass(net.minecraft.world.entity.decoration.ArmorStand.class, p.getBoundingBox().inflate(3), e -> true);
				check(statues.size() == 1, "a silk decoy leaves a statue of you (" + statues.size() + ")");
				if (!statues.isEmpty()) {
					var statue = statues.get(0);
					check(statue.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).is(com.omnispell.compat.Colored.WOOL.pick(net.minecraft.world.item.DyeColor.WHITE).asItem()) && statue.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).is(Items.IRON_CHESTPLATE)
							&& statue.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.LEGS).is(p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.LEGS).isEmpty() ? Items.LEATHER_LEGGINGS : p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.LEGS).getItem()),
							"made of wool, and wearing your clothes (its own colour where you wear none)");
					check(statue.getMaxHealth() <= 10 && "wool".equals(com.omnispell.spell.Effigies.kindOf(statue)), "with a little health (" + statue.getMaxHealth() + ")");
					statue.omni$hurtServer(stLevel, stLevel.damageSources().mobAttack(stStriker), 2f);
					check(stStriker.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) && statue.getHealth() < statue.getMaxHealth(), "a zombie that strikes the wool statue is stuck and slowed");
					statue.discard();
				}
				stStriker.discard();
				p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, keptChest);
				String wrapText = com.omnispell.spell.Mechanics.account(wrap);
				check(wrapText.contains("made of wool") && wrapText.contains("sticky"), "the book says the statue is wool, and sticky: " + wrapText);
				// Lightning makes no statue of itself: a decoy of it is an illusion of you.
				com.omnispell.spell.Spell spark = new com.omnispell.spell.Spell();
				spark.type = "defense";
				spark.tier = 2;
				spark.words.addAll(java.util.List.of("base:Lightning", "command:Mislead", "intention:Concealment"));
				check("likeness".equals(com.omnispell.spell.Effigies.kind(spark)), "lightning makes no statue of itself, only an illusion of you");
				var likeness = com.omnispell.spell.Effigies.raise(p, p.position().add(2, 0, 0), 100, 8, spark, 2);
				check(likeness != null && likeness.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).is(Items.PLAYER_HEAD), "and the illusion wears your face");
				if (likeness != null) likeness.discard();
				// An earth effigy is a deepslate statue, tougher than wool.
				com.omnispell.spell.Spell stone = new com.omnispell.spell.Spell();
				stone.type = "conjuration";
				stone.tier = 2;
				stone.words.addAll(java.util.List.of("base:Earth", "command:Mislead", "intention:Warding"));
				stone.code.type = "summon";
				stone.code.duration = 4;
				stone.plan = new com.omnispell.spell.Spell.Plan();
				stone.plan.version = 9;
				stone.plan.form = "effigy";
				check(com.omnispell.spell.Conjuring.spawn(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), stone), "Effigy", 0, 4), "an effigy rises");
				var raised = stLevel.getEntitiesOfClass(net.minecraft.world.entity.decoration.ArmorStand.class, p.getBoundingBox().inflate(14), e -> true);
				check(!raised.isEmpty() && raised.get(0).getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).is(Items.COBBLED_DEEPSLATE) && raised.get(0).getMaxHealth() > 10,
						"an earth effigy is a deepslate statue, tougher than wool (" + (raised.isEmpty() ? "none" : raised.get(0).getMaxHealth()) + ")");
				for (var r : raised) r.discard();
				check(com.omnispell.spell.Conjuring.describe(stone, null).contains("made of deepslate"), "and its book says deepslate");
				// An eruption is its element's own: fire comes up as geysers.
				com.omnispell.spell.Spell geyser = arsSpell("eruption", "none", "none");
				geyser.words.clear();
				geyser.words.addAll(java.util.List.of("base:Fire", "command:Release", "intention:Malice", "charge:Maxima (Amplify power)"));
				check(com.omnispell.spell.Mechanics.account(geyser).contains("Geysers of fire"), "a fire eruption is a line of geysers: " + com.omnispell.spell.Mechanics.account(geyser));
				p.omni$teleportTo(stLevel, cHome[0].x, cHome[0].y, cHome[0].z, java.util.Set.of(), 0f, 0f, true);
			});
			context.waitTicks(3);
			// ---- Structures are built of the spell's own stuff: silk weaves wool in its colour, quenched lava is obsidian, metal raises iron.
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				p.omni$teleportTo(((ServerLevel) p.level()), cHome[0].x + 140, cHome[0].y, cHome[0].z - 140, java.util.Set.of(), 180f, 0f, true);
			});
			context.waitTicks(20);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel mLevel = ((ServerLevel) p.level());
				BlockPos mAt = p.blockPosition();
				for (BlockPos pos : BlockPos.betweenClosed(mAt.offset(-4, -1, -12), mAt.offset(30, -1, 4))) mLevel.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
				for (BlockPos pos : BlockPos.betweenClosed(mAt.offset(-4, 0, -12), mAt.offset(30, 10, 4))) mLevel.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
				// the metal bridge's stretch is a gap, so its deck has room to be laid
				for (BlockPos pos : BlockPos.betweenClosed(mAt.offset(20, -3, -24), mAt.offset(28, -3, 2))) mLevel.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
				for (BlockPos pos : BlockPos.betweenClosed(mAt.offset(20, -2, -24), mAt.offset(28, 6, 2))) mLevel.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
				mLevel.setBlockAndUpdate(mAt.offset(24, -1, 0), Blocks.STONE.defaultBlockState());
				com.omnispell.spell.Masonry.lifeOverride = 60;
				// Silk + Green: a wall of green wool.
				com.omnispell.spell.Spell silkWall = new com.omnispell.spell.Spell();
				silkWall.type = "conjuration";
				silkWall.tier = 2;
				silkWall.code.element = "nature";
				silkWall.words.addAll(java.util.List.of("base:Silk", "command:Summon", "intention:Warding", "attribute:Wall", "attribute:Green"));
				check(com.omnispell.spell.Conjuring.spawn(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), silkWall), "Wall", 8, 20), "a silk wall is raised");
				int wool = 0, mossy = 0;
				for (BlockPos pos : BlockPos.betweenClosed(mAt.offset(-4, 0, -6), mAt.offset(4, 8, -1))) {
					if (mLevel.getBlockState(pos).is(com.omnispell.compat.Colored.WOOL.pick(net.minecraft.world.item.DyeColor.GREEN))) wool++;
					if (mLevel.getBlockState(pos).is(Blocks.MOSSY_STONE_BRICKS)) mossy++;
				}
				check(wool >= 20 && mossy == 0, "silk builds with green wool, not mossy stone (" + wool + " wool, " + mossy + " mossy)");
				check(com.omnispell.spell.Masonry.describe(silkWall).contains("built of green wool"), "and its book says green wool: " + com.omnispell.spell.Masonry.describe(silkWall));
				// Lava + Freeze: lava quenched, so obsidian.
				p.omni$teleportTo(mLevel, mAt.getX() + 10.5, mAt.getY(), mAt.getZ() + 0.5, java.util.Set.of(), 180f, 0f, true);
				com.omnispell.spell.Spell quenched = new com.omnispell.spell.Spell();
				quenched.type = "conjuration";
				quenched.tier = 2;
				quenched.code.element = "fire";
				quenched.words.addAll(java.util.List.of("base:Lava", "command:Freeze", "intention:Warding", "attribute:Wall"));
				check(com.omnispell.spell.Conjuring.spawn(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), quenched), "Wall", 8, 20), "a quenched-lava wall is raised");
				int obsidian = 0;
				for (BlockPos pos : BlockPos.betweenClosed(mAt.offset(6, 0, -6), mAt.offset(14, 8, -1))) if (mLevel.getBlockState(pos).is(Blocks.OBSIDIAN)) obsidian++;
				check(obsidian >= 20 && com.omnispell.spell.Masonry.describe(quenched).contains("built of obsidian"), "lava that Freeze quenches builds obsidian (" + obsidian + ")");
				// Metal: an iron bridge, its railings of bars joined up as if laid by hand.
				p.omni$teleportTo(mLevel, mAt.getX() + 24.5, mAt.getY(), mAt.getZ() + 0.5, java.util.Set.of(), 180f, 0f, true);
				com.omnispell.spell.Spell ironBridge = new com.omnispell.spell.Spell();
				ironBridge.type = "conjuration";
				ironBridge.tier = 1;
				ironBridge.code.element = "stone";
				ironBridge.words.addAll(java.util.List.of("base:Metal", "command:Summon", "intention:Creation", "attribute:Bridge")); // Warding would roof it over
				check(com.omnispell.spell.Conjuring.spawn(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), ironBridge), "Bridge", 8, 20), "a metal bridge is raised");
				int ironDeck = 0, bars = 0, joined = 0;
				for (BlockPos pos : BlockPos.betweenClosed(mAt.offset(20, -2, -24), mAt.offset(28, 3, -1))) {
					var st = mLevel.getBlockState(pos);
					if (st.is(Blocks.IRON_BLOCK)) ironDeck++;
					if (st.is(Blocks.IRON_BARS)) {
						bars++;
						if (st.getValue(net.minecraft.world.level.block.CrossCollisionBlock.NORTH) && st.getValue(net.minecraft.world.level.block.CrossCollisionBlock.SOUTH)) joined++;
					}
				}
				check(ironDeck >= 20 && bars >= 10 && joined >= bars / 2, "metal builds an iron bridge with railings of bars, joined up (" + ironDeck + " iron, " + bars + " bars, " + joined + " joined)");
				// It is no mine of iron: no piston shifts it, and blown up it simply goes.
				BlockPos standing = mAt.offset(24, -1, -2);
				check(mLevel.getBlockState(standing).is(Blocks.IRON_BLOCK) && !net.minecraft.world.level.block.piston.PistonBaseBlock.isPushable(mLevel.getBlockState(standing), mLevel, standing, net.minecraft.core.Direction.NORTH, true, net.minecraft.core.Direction.NORTH),
						"no piston can shift conjured masonry");
				int blasted = 0;
				mLevel.explode(null, mAt.getX() + 24.5, mAt.getY() - 0.5, mAt.getZ() - 12.5, 3f, net.minecraft.world.level.Level.ExplosionInteraction.TNT);
				for (BlockPos pos : BlockPos.betweenClosed(mAt.offset(22, -1, -15), mAt.offset(26, -1, -10))) if (mLevel.getBlockState(pos).isAir()) blasted++;
				var loot = mLevel.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(net.minecraft.world.phys.Vec3.atCenterOf(mAt.offset(16, -6, -28)), net.minecraft.world.phys.Vec3.atCenterOf(mAt.offset(32, 8, 4))),
						it -> it.getItem().is(Items.IRON_BLOCK) || it.getItem().is(Items.IRON_BARS) || it.getItem().is(Items.LANTERN));
				check(blasted > 0 && loot.isEmpty(), "blown up, the iron bridge drops nothing (" + blasted + " blocks blasted, " + loot.size() + " dropped)");
				com.omnispell.spell.Masonry.lifeOverride = 0;
				// Other stuff, as the book names it.
				String[][] stuffs = {{"base:Earth", "deepslate brick"}, {"base:Sand", "sandstone"}, {"base:Wood", "oak"}, {"base:Silk", "white wool"}, {"base:Fire", "nether brick"}, {"base:Light", "quartz"}};
				for (String[] st : stuffs) {
					com.omnispell.spell.Spell sp = new com.omnispell.spell.Spell();
					sp.type = "conjuration";
					sp.words.add(st[0]);
					sp.code.element = com.omnispell.spell.AttackForms.element(sp);
					check(st[1].equals(com.omnispell.spell.Masonry.materialName(sp)), st[0] + " builds with " + st[1] + " (" + com.omnispell.spell.Masonry.materialName(sp) + ")");
				}
				p.omni$teleportTo(mLevel, cHome[0].x, cHome[0].y, cHome[0].z, java.util.Set.of(), 0f, 0f, true);
			});
			context.waitTicks(3);
			// ---- The Dragon Egg's own workings: breath on every attack, a bite through plain blocks, a blink.
			Vec3[] eggHome = new Vec3[1];
			net.minecraft.world.entity.monster.Zombie[] breathed = new net.minecraft.world.entity.monster.Zombie[1];
			float[] breathedFrom = new float[1];
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				p.omni$teleportTo(((ServerLevel) p.level()), cHome[0].x - 140, cHome[0].y, cHome[0].z + 140, java.util.Set.of(), 180f, 0f, true);
			});
			context.waitTicks(20);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel eLevel = ((ServerLevel) p.level());
				BlockPos eAt = p.blockPosition();
				eggHome[0] = p.position();
				for (BlockPos pos : BlockPos.betweenClosed(eAt.offset(-6, -1, -12), eAt.offset(6, -1, 6))) eLevel.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
				for (BlockPos pos : BlockPos.betweenClosed(eAt.offset(-6, 0, -12), eAt.offset(6, 6, 6))) eLevel.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
				ItemStack eggWand = WandItem.create("oak", "dragon_egg");
				ItemStack keptHand = p.getMainHandItem().copy();
				p.getInventory().setItem(p.getInventory().selected, eggWand);
				// A wall of stone three blocks ahead, with a diamond ore in its face.
				for (BlockPos pos : BlockPos.betweenClosed(eAt.offset(-2, 0, -4), eAt.offset(2, 4, -3))) eLevel.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
				eLevel.setBlockAndUpdate(eAt.offset(0, 1, -3), Blocks.DIAMOND_ORE.defaultBlockState());
				p.omni$snapTo(eAt.getX() + 0.5, eAt.getY(), eAt.getZ() + 0.5, 180f, 0f);
				p.setYRot(180f);
				p.setXRot(0f);
				com.omnispell.spell.DragonEgg.clear();
				PlayerStore.get(p).mana[com.omnispell.player.ManaPool.PHASE.ordinal()] = com.omnispell.player.Mana.max(p, com.omnispell.player.ManaPool.PHASE);
				boolean bit = com.omnispell.spell.DragonEgg.dig(p, eggWand);
				int stoneLeft = 0;
				for (BlockPos pos : BlockPos.betweenClosed(eAt.offset(-2, 0, -4), eAt.offset(2, 4, -3))) if (eLevel.getBlockState(pos).is(Blocks.STONE)) stoneLeft++;
				int drops = eLevel.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(eAt).inflate(8), e -> true).size();
				check(bit && stoneLeft < 49 && stoneLeft >= 49 - 14 && eLevel.getBlockState(eAt.offset(0, 1, -3)).is(Blocks.DIAMOND_ORE) && drops == 0,
						"a Dragon Egg wand's bite takes the stone where you look (" + (49 - stoneLeft) + " blocks), leaves the diamond ore, and drops nothing");
				check(!com.omnispell.spell.DragonEgg.dig(p, eggWand), "and must wait a moment before it bites again");
				// Deepslate: fewer at a time. Obsidian: one.
				for (BlockPos pos : BlockPos.betweenClosed(eAt.offset(-2, 0, -4), eAt.offset(2, 4, -3))) eLevel.setBlockAndUpdate(pos, Blocks.DEEPSLATE.defaultBlockState());
				com.omnispell.spell.DragonEgg.clear();
				com.omnispell.spell.DragonEgg.dig(p, eggWand);
				int slateGone = 0;
				for (BlockPos pos : BlockPos.betweenClosed(eAt.offset(-2, 0, -4), eAt.offset(2, 4, -3))) if (!eLevel.getBlockState(pos).is(Blocks.DEEPSLATE)) slateGone++;
				for (BlockPos pos : BlockPos.betweenClosed(eAt.offset(-2, 0, -4), eAt.offset(2, 4, -3))) eLevel.setBlockAndUpdate(pos, Blocks.OBSIDIAN.defaultBlockState());
				com.omnispell.spell.DragonEgg.clear();
				com.omnispell.spell.DragonEgg.dig(p, eggWand);
				int obsidianGone = 0;
				for (BlockPos pos : BlockPos.betweenClosed(eAt.offset(-2, 0, -4), eAt.offset(2, 4, -3))) if (!eLevel.getBlockState(pos).is(Blocks.OBSIDIAN)) obsidianGone++;
				check(slateGone >= 3 && slateGone <= 7 && obsidianGone == 1, "harder stone goes fewer at a time: " + slateGone + " deepslate, " + obsidianGone + " obsidian");
				for (BlockPos pos : BlockPos.betweenClosed(eAt.offset(-2, 0, -4), eAt.offset(2, 4, -3))) eLevel.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
				// The blink: a short way where you look, then a wait.
				com.omnispell.spell.DragonEgg.clear();
				PlayerStore.get(p).mana[com.omnispell.player.ManaPool.PHASE.ordinal()] = com.omnispell.player.Mana.max(p, com.omnispell.player.ManaPool.PHASE);
				Vec3 blinkFrom = p.position();
				boolean blinked = com.omnispell.spell.DragonEgg.blink(p, eggWand);
				double moved = p.position().distanceTo(blinkFrom);
				check(blinked && moved > 5 && moved <= com.omnispell.spell.DragonEgg.BLINK_REACH + 0.5 && !com.omnispell.spell.DragonEgg.blink(p, eggWand),
						"right-click blinks you " + String.format("%.1f", moved) + " blocks where you look, then the egg must gather itself");
				// Looking a little down at the ground ahead (as you do walking), it still carries you forward, over a step.
				p.omni$teleportTo(eLevel, eggHome[0].x, eggHome[0].y, eggHome[0].z, java.util.Set.of(), 180f, 20f, true);
				p.setYRot(180f);
				p.setXRot(20f);
				eLevel.setBlockAndUpdate(eAt.offset(0, 0, -4), Blocks.STONE.defaultBlockState());
				eLevel.setBlockAndUpdate(eAt.offset(0, 0, -5), Blocks.STONE.defaultBlockState());
				com.omnispell.spell.DragonEgg.clear();
				PlayerStore.get(p).mana[com.omnispell.player.ManaPool.PHASE.ordinal()] = com.omnispell.player.Mana.max(p, com.omnispell.player.ManaPool.PHASE);
				Vec3 lookingDown = p.position();
				boolean walked = com.omnispell.spell.DragonEgg.blink(p, eggWand);
				double ahead = lookingDown.z - p.getZ();
				check(walked && ahead > 5, "looking a little down, the blink still carries you forward over the ground (" + String.format("%.1f", ahead) + " blocks)");
				eLevel.setBlockAndUpdate(eAt.offset(0, 0, -4), Blocks.AIR.defaultBlockState());
				eLevel.setBlockAndUpdate(eAt.offset(0, 0, -5), Blocks.AIR.defaultBlockState());
				p.setXRot(0f);
				p.omni$teleportTo(eLevel, eggHome[0].x, eggHome[0].y, eggHome[0].z, java.util.Set.of(), 180f, 0f, true);
				// The breath: it burns a zombie, never a player.
				var z = EntityType.ZOMBIE.create(eLevel);
				z.omni$snapTo(eAt.getX() + 0.5, eAt.getY(), eAt.getZ() - 5.5, 0f, 0f);
				z.setNoAi(true);
				z.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.FIRE_RESISTANCE, 2000, 0));
				eLevel.addFreshEntity(z);
				breathed[0] = z;
				breathedFrom[0] = z.getHealth();
				com.omnispell.item.CoreAbilities.onStrike(p, z, 1f, false, true);
				check(!com.omnispell.spell.DragonEgg.burns(p, p) && com.omnispell.spell.DragonEgg.burns(p, z), "the dragon's breath burns creatures, never a player");
				p.getInventory().setItem(p.getInventory().selected, keptHand);
			});
			context.waitTicks(32);
			server.runOnServer(s -> {
				check(breathed[0].getHealth() < breathedFrom[0] - 2, "an Egg wand's attack leaves dragon's breath that burns the zombie in it (" + breathedFrom[0] + " -> " + breathed[0].getHealth() + ")");
				breathed[0].discard();
				ServerPlayer p = player(s);
				p.omni$teleportTo(((ServerLevel) p.level()), cHome[0].x, cHome[0].y, cHome[0].z, java.util.Set.of(), 0f, 0f, true);
			});
			context.waitTicks(3);
			// Things named by attribute words can be conjured: a hearth that draws foes in, and the rest.
			net.minecraft.world.entity.Mob[] lured = new net.minecraft.world.entity.Mob[1];
			double[] luredFrom = new double[1];
			BlockPos[] hearthSpot = new BlockPos[1];
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				p.omni$teleportTo(((ServerLevel) p.level()), cHome[0].x + 80, cHome[0].y, cHome[0].z + 80, java.util.Set.of(), 0f, 0f, true);
			});
			context.waitTicks(20); // a moment for the place to load: a zombie spawned as you arrive may never be there at all
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel lv = ((ServerLevel) p.level());
				BlockPos hAt = p.blockPosition();
				for (BlockPos pos : BlockPos.betweenClosed(hAt.offset(-20, -1, -20), hAt.offset(20, -1, 20))) lv.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
				for (BlockPos pos : BlockPos.betweenClosed(hAt.offset(-20, 0, -20), hAt.offset(20, 8, 20))) lv.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
				for (String w : new String[]{"Fireplace", "Door", "Bed", "Cloud", "Chest/Box", "Shield", "Cloak"}) {
					check(com.omnispell.data.WordBank.attributeFits("conjuration", com.omnispell.data.WordBank.word("attribute:" + w)), w + " fits a conjuration");
				}
				check(!com.omnispell.data.WordBank.attributeFits("conjuration", com.omnispell.data.WordBank.word("attribute:Currency")), "Currency does not");
				String[][] places = {{"Door", "gate"}, {"Bed", "alcove"}, {"Cloud", "cloud"}, {"Chest/Box", "box"}, {"Shield", "shieldwall"}, {"Cloak", "canopy"}};
				for (String[] pl : places) {
					com.omnispell.spell.Spell sp = new com.omnispell.spell.Spell();
					sp.type = "conjuration";
					sp.tier = 2;
					sp.words.addAll(java.util.List.of("base:Earth", "command:Summon", "intention:Warding", "attribute:" + pl[0]));
					check(pl[1].equals(com.omnispell.spell.Masonry.structure(sp)), pl[0] + " conjures a " + pl[1] + " (" + com.omnispell.spell.Masonry.structure(sp) + ")");
				}
				// The Oracle may read it as a creature instead.
				com.omnispell.spell.Spell beast = new com.omnispell.spell.Spell();
				beast.type = "conjuration";
				beast.words.addAll(java.util.List.of("base:Fire", "command:Summon", "intention:Malice", "attribute:Fireplace"));
				beast.readGenerated(WordBank.GSON.fromJson("{\"tier\":3,\"description\":\"x\",\"effect_code\":{\"type\":\"summon\",\"primary_value\":20,\"duration\":4},\"minecraft\":{\"form\":\"creature\",\"body\":\"spirit\"}}", com.google.gson.JsonObject.class));
				check(com.omnispell.spell.Masonry.structure(beast) == null, "but the Oracle may make Fireplace a creature instead");
				// Fire + Attract + Malice + Fireplace: a fireplace that draws foes to its fire.
				com.omnispell.spell.Spell hearth = new com.omnispell.spell.Spell();
				hearth.type = "conjuration";
				hearth.tier = 3;
				hearth.code.element = "fire";
				hearth.words.addAll(java.util.List.of("base:Fire", "command:Attract", "intention:Malice", "attribute:Fireplace"));
				check("hearth".equals(com.omnispell.spell.Masonry.structure(hearth)) && com.omnispell.spell.Masonry.describe(hearth).contains("draws hostile creatures"), "Fire + Attract + Malice + Fireplace conjures a hearth that draws foes in");
				p.setYRot(0f);
				p.setXRot(0f);
				check(com.omnispell.spell.Conjuring.spawn(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), hearth), "Hearth", 10, 20), "the hearth is raised");
				BlockPos fire = null;
				for (BlockPos pos : BlockPos.betweenClosed(hAt.offset(-5, -2, -5), hAt.offset(5, 2, 5))) if (lv.getBlockState(pos).is(Blocks.CAMPFIRE)) fire = pos.immutable();
				check(fire != null, "with a fire in it (" + fire + ")");
				hearthSpot[0] = fire;
				var z = EntityType.ZOMBIE.create(lv);
				z.omni$snapTo(hAt.getX() + 0.5, hAt.getY(), hAt.getZ() - 12.5, 0f, 0f);
				z.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.FIRE_RESISTANCE, 2000, 0));
				lv.addFreshEntity(z);
				lured[0] = z;
				luredFrom[0] = fire == null ? 0 : z.position().distanceTo(Vec3.atCenterOf(fire));
				// The explore spell of the same words: a campfire that calls foes to it.
				com.omnispell.spell.SpellCrafting.craft(p, "exploration", java.util.List.of("base:Fire", "command:Attract", "intention:Malice", "attribute:Fireplace"));
				com.omnispell.spell.Spell ex = PlayerStore.get(p).pending;
				check(ex != null && "hearth".equals(ex.toggle) && ex.description.contains("draws hostile creatures"), "as an exploration spell it kindles a fire that draws foes in (" + (ex == null ? "nothing" : ex.description) + ")");
				PlayerStore.get(p).pending = null;
				// Shadow + Sever cuts a way through the dark to where you look; Earth + Sever still bores a tunnel.
				com.omnispell.spell.SpellCrafting.craft(p, "exploration", java.util.List.of("base:Shadow", "command:Sever"));
				com.omnispell.spell.Spell shadowCut = PlayerStore.get(p).pending;
				PlayerStore.get(p).pending = null;
				com.omnispell.spell.SpellCrafting.craft(p, "exploration", java.util.List.of("base:Earth", "command:Sever"));
				com.omnispell.spell.Spell earthCut = PlayerStore.get(p).pending;
				PlayerStore.get(p).pending = null;
				check(shadowCut != null && "teleport".equals(shadowCut.toggle) && earthCut != null && "carve".equals(earthCut.toggle),
						"Shadow + Sever steps you through the dark, Earth + Sever bores a tunnel (" + (shadowCut == null ? "nothing" : shadowCut.toggle) + ", " + (earthCut == null ? "nothing" : earthCut.toggle) + ")");
				// Exploration spells are read by the Oracle like every other kind: it picks one of the game's own effects.
				String[] askedType = new String[1];
				SpellGenerator.oracle = body -> {
					askedType[0] = body.get("spellType").getAsString();
					String w = body.getAsJsonArray("words").get(0).getAsJsonObject().get("english").getAsString();
					String effect = w.equals("Void") ? "blackout" : w.equals("Earth") ? "made_up" : "teleport";
					return CompletableFuture.completedFuture(WordBank.GSON.fromJson("{\"spell\":{\"picture\":\"You slice through the dark and step out where you look.\","
							+ "\"minecraft\":{\"form\":\"" + effect + "\",\"version\":9,\"rev\":\"9.9\"}}}", JsonObject.class));
				};
				com.omnispell.spell.SpellCrafting.craft(p, "exploration", java.util.List.of("base:Shadow", "command:Sever", "intention:Transportation"));
				com.omnispell.spell.Spell oracleCut = PlayerStore.get(p).pending;
				PlayerStore.get(p).pending = null;
				check("exploration".equals(askedType[0]) && oracleCut != null && "teleport".equals(oracleCut.toggle) && oracleCut.planDecides()
						&& oracleCut.description.startsWith("You slice through the dark") && oracleCut.description.contains("Carries you instantly to where you look"),
						"the Oracle reads an exploration spell: its picture, then the game's account of the effect it chose (" + (oracleCut == null ? "nothing" : oracleCut.description) + ")");
				com.omnispell.spell.SpellCrafting.refresh(oracleCut);
				check("teleport".equals(oracleCut.toggle), "and the old table does not undo its choice when the book is opened");
				// Its choice stands over the old table's rare pairings: Void + Summon + Malice was always a black hole.
				com.omnispell.spell.SpellCrafting.craft(p, "exploration", java.util.List.of("base:Void", "command:Summon", "intention:Malice"));
				com.omnispell.spell.Spell darkened = PlayerStore.get(p).pending;
				PlayerStore.get(p).pending = null;
				check(darkened != null && "blackout".equals(darkened.toggle), "the Oracle's choice stands over the table's black hole (" + (darkened == null ? "nothing" : darkened.toggle) + ")");
				com.omnispell.spell.ExploreEffects.cast(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), darkened));
				check("blackout".equals(darkened.toggle), "and casting it does not turn it back into a black hole");
				// An effect the game has not got: the table's reading stands.
				java.util.List<String> earthCutWords = java.util.List.of("base:Earth", "command:Sever", "intention:Malice");
				java.util.List<com.omnispell.spell.Spell> earthCutKept = new java.util.ArrayList<>(PlayerStore.get(p).spells.stream().filter(x -> x.id.equals(com.omnispell.spell.Spell.idFor("exploration", earthCutWords, null))).toList());
				PlayerStore.get(p).spells.removeAll(earthCutKept); // made again here, then put back as it was
				com.omnispell.spell.SpellCrafting.craft(p, "exploration", earthCutWords);
				com.omnispell.spell.Spell fellBack = PlayerStore.get(p).pending;
				PlayerStore.get(p).pending = null;
				PlayerStore.get(p).spells.addAll(earthCutKept);
				check(fellBack != null && !fellBack.planDecides() && com.omnispell.spell.ExploreEffects.knows(fellBack.toggle), "an effect the game has not got falls back to the table's reading (" + (fellBack == null ? "nothing" : fellBack.toggle) + ")");
				check(com.omnispell.spell.ExploreEffects.knows("geyser") && com.omnispell.spell.ExploreEffects.knows("quicksand") && com.omnispell.spell.ExploreEffects.knows("tripwire")
						&& com.omnispell.spell.ExploreEffects.knows("carve") && !com.omnispell.spell.ExploreEffects.knows("made_up"), "the game knows its great workings, rifts, mines and land-shaping as exploration effects");
				SpellGenerator.oracle = OmnispellClientTest::fakeGenerator;
				// A line of a base word with a drawing command is a grapple; in malice, a tether.
				com.omnispell.spell.SpellCrafting.craft(p, "exploration", java.util.List.of("base:Silk", "command:Attract"));
				com.omnispell.spell.Spell silkLine = PlayerStore.get(p).pending;
				check(silkLine != null && "grapple".equals(silkLine.toggle) && silkLine.description.contains("thread of silk"), "Silk + Attract casts a thread and hauls you to it (" + (silkLine == null ? "nothing" : silkLine.toggle) + ")");
				PlayerStore.get(p).pending = null;
				com.omnispell.spell.SpellCrafting.craft(p, "exploration", java.util.List.of("base:Vine", "command:Retract", "intention:Malice"));
				com.omnispell.spell.Spell vineLine = PlayerStore.get(p).pending;
				check(vineLine != null && "tether".equals(vineLine.toggle), "Vine + Retract + Malice drags what you look at to you (" + (vineLine == null ? "nothing" : vineLine.toggle) + ")");
				PlayerStore.get(p).pending = null;
				com.omnispell.spell.Spell oldSilk = new com.omnispell.spell.Spell();
				oldSilk.type = "exploration";
				oldSilk.words.addAll(java.util.List.of("base:Silk", "command:Attract", "intention:Transportation"));
				oldSilk.toggle = "gather";
				com.omnispell.spell.SpellCrafting.refresh(oldSilk);
				check("grapple".equals(oldSilk.toggle), "an older Silk + Attract spell in the book becomes a grapple too");
				// A command with no intention takes its own way: Disintegrate bores through, it does not grapple.
				com.omnispell.spell.SpellCrafting.craft(p, "exploration", java.util.List.of("base:Earth", "command:Disintegrate", "charge:Maxima (Amplify power)"));
				com.omnispell.spell.Spell terra = PlayerStore.get(p).pending;
				check(terra != null && "disintegrate".equals(terra.toggle), "Earth + Disintegrate + Maxima bores through what you look at (" + (terra == null ? "nothing" : terra.toggle) + ")");
				PlayerStore.get(p).pending = null;
				com.omnispell.spell.SpellCrafting.craft(p, "exploration", java.util.List.of("base:Shadow", "command:Conceal"));
				com.omnispell.spell.Spell hush = PlayerStore.get(p).pending;
				check(hush != null && "invisibility".equals(hush.toggle), "Shadow + Conceal hides you rather than flinging you (" + (hush == null ? "nothing" : hush.toggle) + ")");
				PlayerStore.get(p).pending = null;
				com.omnispell.spell.Spell oldTerra = new com.omnispell.spell.Spell();
				oldTerra.type = "exploration";
				oldTerra.words.addAll(java.util.List.of("base:Earth", "command:Disintegrate", "charge:Maxima (Amplify power)"));
				oldTerra.toggle = "grapple";
				com.omnispell.spell.SpellCrafting.refresh(oldTerra);
				check("disintegrate".equals(oldTerra.toggle), "an older Terra Disintegro in the book is made right too (" + oldTerra.toggle + ")");
				// From the Oracle's ninth plan, the book says the Oracle's picture of the spell, then the game's own account of it.
				String ninthNeedlesJson = "{\"tier\":2,\"description\":\"A sweeping wave of razor ice needles. A wave of ice rolls out, hitting for about 9 hearts.\","
						+ "\"picture\":\"A sweeping wave of razor ice needles slows everything it reaches.\",\"effect\":\"Frost hisses.\","
						+ "\"effect_code\":{\"type\":\"damage\",\"primary_value\":20,\"duration\":2,\"element\":\"ice\",\"status\":\"slow\",\"secondary\":null,\"modifiers\":[\"multi_strike:25:3\"]},"
						+ "\"minecraft\":{\"form\":\"none\",\"delivery\":\"shockwave\",\"mana\":\"force\",\"version\":9,\"rev\":\"9.1\"}}";
				com.omnispell.spell.Spell ninthNeedles = new com.omnispell.spell.Spell();
				ninthNeedles.type = "attack";
				ninthNeedles.words.addAll(java.util.List.of("base:Ice", "command:Freeze", "intention:Malice"));
				ninthNeedles.readGenerated(WordBank.GSON.fromJson(ninthNeedlesJson, JsonObject.class));
				com.omnispell.spell.SpellCrafting.refresh(ninthNeedles);
				check(ninthNeedles.description.startsWith("A sweeping wave of razor ice needles slows everything it reaches.") && ninthNeedles.description.contains("throws back everything it reaches")
						&& ninthNeedles.description.contains("about 4 hearts") && !ninthNeedles.description.contains("9 hearts") && !ninthNeedles.description.contains("of sound")
						&& ninthNeedles.description.contains("For 15 seconds, a 25% chance to strike twice"),
						"a ninth-plan spell is the Oracle's picture and the game's own account: " + ninthNeedles.description);
				String ninthOnce = ninthNeedles.description;
				com.omnispell.spell.SpellCrafting.refresh(ninthNeedles);
				check(ninthOnce.equals(ninthNeedles.description), "and it reads the same each time the book is opened");
				// A creature does what its plan says, whatever its picture's wording suggests.
				com.omnispell.spell.Spell ninthWarden = new com.omnispell.spell.Spell();
				ninthWarden.type = "conjuration";
				ninthWarden.words.addAll(java.util.List.of("base:Metal", "command:Summon", "intention:Warding", "attribute:Sword"));
				ninthWarden.readGenerated(WordBank.GSON.fromJson("{\"tier\":2,\"description\":\"x\",\"picture\":\"A knight of iron that mends you and draws the attention of your foes.\","
						+ "\"effect_code\":{\"type\":\"summon\",\"primary_value\":12,\"duration\":4,\"element\":\"stone\",\"modifiers\":[\"summoned_creature:12:4:Iron_Warden\"]},"
						+ "\"minecraft\":{\"form\":\"creature\",\"body\":\"swordsman\",\"traits\":[\"guard\"],\"version\":9}}", JsonObject.class));
				com.omnispell.spell.SpellCrafting.refresh(ninthWarden);
				check(com.omnispell.spell.Conjuring.traits(ninthWarden).equals(java.util.Set.of("guard")), "a ninth-plan creature guards as planned, and does not mend or taunt for its wording (" + com.omnispell.spell.Conjuring.traits(ninthWarden) + ")");
				check(ninthWarden.description.contains("takes a share of the blows meant for you") && ninthWarden.description.contains("It stays about 20 seconds")
						&& !ninthWarden.description.contains("turn on it"), "and its book says what it does: " + ninthWarden.description);
				// A veil that is only a vanishing gives no hearts, and says how long it lasts.
				com.omnispell.spell.Spell ninthVeil = new com.omnispell.spell.Spell();
				ninthVeil.type = "defense";
				ninthVeil.words.addAll(java.util.List.of("base:Light", "command:Envelop", "intention:Concealment"));
				ninthVeil.readGenerated(WordBank.GSON.fromJson("{\"tier\":2,\"description\":\"x\",\"picture\":\"Light bends around you and you vanish.\","
						+ "\"effect_code\":{\"type\":\"buff\",\"primary_value\":20,\"duration\":3,\"element\":\"light\",\"modifiers\":[]},"
						+ "\"minecraft\":{\"form\":\"veil\",\"mana\":\"spirit\",\"version\":9}}", JsonObject.class));
				com.omnispell.spell.SpellCrafting.refresh(ninthVeil);
				check(ninthVeil.description.startsWith("Light bends around you and you vanish. It hides you") && !ninthVeil.description.contains("heart")
						&& ninthVeil.description.contains("It lasts about 15 seconds"), "a ninth-plan veil gives no hearts and says how long it lasts: " + ninthVeil.description);
				// Crafted through the Oracle, the same.
				SpellGenerator.oracle = body -> CompletableFuture.completedFuture(WordBank.GSON.fromJson("{\"spell\":" + ninthNeedlesJson + "}", JsonObject.class));
				com.omnispell.spell.SpellCrafting.craft(p, "attack", java.util.List.of("base:Ice", "command:Freeze", "intention:Malice"));
			});
			context.waitTicks(60);
			server.runOnServer(s -> {
				double now = hearthSpot[0] == null ? 99 : lured[0].position().distanceTo(Vec3.atCenterOf(hearthSpot[0]));
				check(now < luredFrom[0] - 3, "a zombie twelve blocks off walks to the fire (" + String.format("%.1f", luredFrom[0]) + " -> " + String.format("%.1f", now) + " blocks)");
				lured[0].discard();
				ServerPlayer p = player(s);
				SpellGenerator.oracle = OmnispellClientTest::fakeGenerator;
				com.omnispell.spell.Spell ninthCrafted = PlayerStore.get(p).pending;
				check(ninthCrafted != null && ninthCrafted.gameDescribes() && ninthCrafted.description.startsWith("A sweeping wave of razor ice needles slows everything it reaches.")
						&& ninthCrafted.description.contains("about 4 hearts") && !ninthCrafted.description.contains("9 hearts"),
						"a ninth-plan spell crafted through the Oracle reads the same: " + (ninthCrafted == null ? "nothing crafted" : ninthCrafted.description));
				PlayerStore.get(p).pending = null;
				// A canopy hides you beneath it.
				com.omnispell.spell.Spell canopy = new com.omnispell.spell.Spell();
				canopy.type = "conjuration";
				canopy.tier = 2;
				canopy.words.addAll(java.util.List.of("base:Shadow", "command:Summon", "intention:Concealment", "attribute:Cloak"));
				p.omni$teleportTo(((ServerLevel) p.level()), p.getX() - 10, p.getY(), p.getZ(), java.util.Set.of(), 0f, 0f, true);
				check(com.omnispell.spell.Conjuring.spawn(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), canopy), "Canopy", 10, 20), "a canopy is raised");
			});
			context.waitTicks(12);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				check(p.hasEffect(MobEffects.INVISIBILITY), "and you cannot be seen beneath it");
				com.omnispell.spell.Zones.clear();
				p.removeAllEffects();
			});
			context.waitTicks(3);
			// A bridge that cushions: a friend who steps off it drifts down instead of falling hard.
			float[] fbHealth = new float[1];
			net.minecraft.world.level.GameType[] fbMode = new net.minecraft.world.level.GameType[1];
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel lv = ((ServerLevel) p.level());
				BlockPos base = BlockPos.containing(cHome[0]).offset(140, 0, 140);
				int top = base.getY() + 12;
				for (BlockPos pos : BlockPos.betweenClosed(base.offset(-8, -1, -34), base.offset(8, 18, 6))) lv.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
				for (BlockPos pos : BlockPos.betweenClosed(base.offset(-8, -1, -34), base.offset(8, -1, 6))) lv.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
				for (BlockPos pos : BlockPos.betweenClosed(base.offset(-1, 11, -1), base.offset(1, 11, 1))) lv.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
				p.omni$teleportTo(lv, base.getX() + 0.5, top, base.getZ() + 0.5, java.util.Set.of(), 180f, 0f, true);
				com.omnispell.spell.Spell fb = new com.omnispell.spell.Spell();
				fb.type = "conjuration";
				fb.words.addAll(java.util.List.of("base:Earth", "command:Summon", "intention:Creation", "attribute:Bridge"));
				fb.readGenerated(WordBank.GSON.fromJson("{\"tier\":2,\"description\":\"A stone bridge; anyone friendly who falls from it drifts gently down.\",\"effect_code\":{\"type\":\"summon\",\"primary_value\":12,\"duration\":4},\"minecraft\":{\"extras\":[\"feather\"]}}", com.google.gson.JsonObject.class));
				check(com.omnispell.spell.Masonry.bridgeToggles(fb).contains("feather"), "the Oracle's feather reaches the bridge");
				com.omnispell.spell.Masonry.lifeOverride = 400;
				check(com.omnispell.spell.Conjuring.spawn(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), fb), "Bridge", 12, 4), "a cushioning bridge is conjured");
				com.omnispell.spell.Masonry.lifeOverride = 0;
				fbMode[0] = p.gameMode.getGameModeForPlayer();
				p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
				p.removeAllEffects();
				p.setHealth(p.getMaxHealth());
				p.getFoodData().setFoodLevel(20); // a full belly: hunger is not what this asks about
				p.getFoodData().setSaturation(5f);
				fbHealth[0] = p.getHealth();
				// off the side of the deck, twelve blocks up
				p.omni$teleportTo(lv, base.getX() + 3.5, top + 0.5, base.getZ() - 8.5, java.util.Set.of(), 180f, 0f, true);
			});
			context.waitTicks(100);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				check(p.onGround() && p.getY() < cHome[0].y + 3, "the friend reached the ground (y " + String.format("%.1f", p.getY()) + ")");
				check(p.getHealth() >= fbHealth[0] - 0.01f, "and drifted down unhurt from twelve blocks (" + p.getHealth() + " of " + fbHealth[0] + ", food " + p.getFoodData().getFoodLevel() + ")");
				p.setGameMode(fbMode[0]);
				p.removeAllEffects();
			});
			context.waitTicks(3);
			// Defenses give hearts only when that is their point; mending grows crops only when the words are about growth;
			// a defense cast on others reaches the friend you look at, or shuts the foe you look at in.
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel lv = ((ServerLevel) p.level());
				BlockPos dAt = BlockPos.containing(cHome[0]).offset(-120, 0, 120);
				for (BlockPos pos : BlockPos.betweenClosed(dAt.offset(-10, -1, -10), dAt.offset(10, -1, 10))) lv.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
				for (BlockPos pos : BlockPos.betweenClosed(dAt.offset(-10, 0, -10), dAt.offset(10, 6, 10))) lv.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
				p.omni$teleportTo(lv, dAt.getX() + 0.5, dAt.getY(), dAt.getZ() + 0.5, java.util.Set.of(), 0f, 0f, true);
			});
			context.waitTicks(20); // let the place load, so what is spawned there can be found
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel lv = ((ServerLevel) p.level());
				BlockPos dAt = BlockPos.containing(cHome[0]).offset(-120, 0, 120);
				p.omni$teleportTo(lv, dAt.getX() + 0.5, dAt.getY(), dAt.getZ() + 0.5, java.util.Set.of(), 0f, 0f, true);
				com.omnispell.player.PlayerData dd = PlayerStore.get(p);
				java.util.function.Supplier<Void> fill = () -> {
					for (com.omnispell.player.ManaPool pool : com.omnispell.player.ManaPool.values()) dd.mana[pool.ordinal()] = com.omnispell.player.Mana.max(p, pool);
					return null;
				};
				java.util.function.BiFunction<String, String, com.omnispell.spell.Spell> def = (words, json) -> {
					com.omnispell.spell.Spell d = new com.omnispell.spell.Spell();
					d.type = "defense";
					d.words.addAll(java.util.List.of(words.split(",")));
					d.readGenerated(WordBank.GSON.fromJson(json, com.google.gson.JsonObject.class));
					return d;
				};
				ItemStack dWand = WandItem.create("oak", "flint");
				// A dash is a dash: from the eighth plan, no hearts with it.
				fill.get();
				p.setAbsorptionAmount(0);
				p.removeAllEffects();
				com.omnispell.spell.Spell dash8 = def.apply("base:Lightning,command:Mobilize,intention:Fortitude", "{\"tier\":2,\"description\":\"An energised dash.\",\"effect_code\":{\"type\":\"buff\",\"primary_value\":20,\"duration\":3},\"minecraft\":{\"form\":\"stride\",\"version\":8}}");
				com.omnispell.spell.CombatEffects.cast(new com.omnispell.spell.Cast(p, dWand, dash8));
				check(p.hasEffect(MobEffects.MOVEMENT_SPEED) && p.getAbsorptionAmount() < 0.01f && !com.omnispell.spell.Defenses.describe(dash8).contains("hearts"), "a dash from the new Oracle gives speed and no hearts (" + p.getAbsorptionAmount() + ")");
				p.omni$teleportTo(lv, dAt.getX() + 0.5, dAt.getY(), dAt.getZ() + 0.5, java.util.Set.of(), 0f, 0f, true);
				fill.get();
				p.setAbsorptionAmount(0);
				p.removeAllEffects();
				com.omnispell.spell.Spell dash7 = def.apply("base:Lightning,command:Mobilize,intention:Fortitude", "{\"tier\":2,\"description\":\"An energised dash.\",\"effect_code\":{\"type\":\"shield\",\"primary_value\":20,\"duration\":3},\"minecraft\":{\"form\":\"stride\",\"version\":7}}");
				com.omnispell.spell.CombatEffects.cast(new com.omnispell.spell.Cast(p, dWand, dash7));
				check(p.getAbsorptionAmount() > 0.5f, "an older dash keeps the hearts its words promised (" + p.getAbsorptionAmount() + ")");
				p.omni$teleportTo(lv, dAt.getX() + 0.5, dAt.getY(), dAt.getZ() + 0.5, java.util.Set.of(), 0f, 0f, true);
				p.setAbsorptionAmount(0);
				p.removeAllEffects();
				// Mending grows crops only when the words are about growth.
				BlockPos crop = dAt.offset(2, 0, 0);
				lv.setBlockAndUpdate(crop.below(), Blocks.FARMLAND.defaultBlockState());
				lv.setBlockAndUpdate(crop, Blocks.WHEAT.defaultBlockState());
				fill.get();
				com.omnispell.spell.Spell waterMend = def.apply("base:Water,command:Mend,intention:Restoration", "{\"tier\":2,\"description\":\"Water mends you.\",\"effect_code\":{\"type\":\"heal\",\"primary_value\":20,\"duration\":3},\"minecraft\":{\"form\":\"mend\",\"version\":8}}");
				com.omnispell.spell.CombatEffects.cast(new com.omnispell.spell.Cast(p, dWand, waterMend));
				int ageAfterWater = lv.getBlockState(crop).getValue(net.minecraft.world.level.block.CropBlock.AGE);
				fill.get();
				com.omnispell.spell.Spell harvest = def.apply("base:Nature,command:Grow,intention:Restoration", "{\"tier\":2,\"description\":\"A harvest's plenty.\",\"effect_code\":{\"type\":\"heal\",\"primary_value\":20,\"duration\":3},\"minecraft\":{\"form\":\"mend\",\"extras\":[\"bloom\"],\"version\":8}}");
				com.omnispell.spell.CombatEffects.cast(new com.omnispell.spell.Cast(p, dWand, harvest));
				int ageAfterNature = lv.getBlockState(crop).getValue(net.minecraft.world.level.block.CropBlock.AGE);
				check(ageAfterWater == 0 && ageAfterNature > 0, "Water + Mend leaves the crops alone; Nature + Grow makes them grow (" + ageAfterWater + ", " + ageAfterNature + ")");
				check(!com.omnispell.spell.Defenses.describe(waterMend).contains("crops") && com.omnispell.spell.Defenses.describe(harvest).contains("crops"), "and the book says so");
				// Cast on others: a shield goes to the friend you look at.
				var villager = EntityType.VILLAGER.create(lv);
				villager.omni$snapTo(dAt.getX() + 0.5, dAt.getY(), dAt.getZ() + 4.5, 180f, 0f);
				villager.setNoAi(true);
				lv.addFreshEntity(villager);
				p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, villager.getBoundingBox().getCenter());
				fill.get();
				p.setAbsorptionAmount(0);
				com.omnispell.spell.Spell guard = def.apply("base:Earth,command:Shield,intention:Warding", "{\"tier\":2,\"description\":\"A ward of stone.\",\"effect_code\":{\"type\":\"shield\",\"primary_value\":20,\"duration\":3},\"minecraft\":{\"form\":\"shell\",\"version\":8}}");
				guard.target = "others";
				net.minecraft.world.entity.LivingEntity seen = com.omnispell.spell.Targeting.entity(p, 24);
				String why = "form " + com.omnispell.spell.Defenses.form(guard) + ", on others " + com.omnispell.spell.Defenses.onOthers(guard) + ", looking at " + (seen == null ? "nothing" : seen.getType().toShortString())
						+ ", villager alive " + villager.isAlive() + " ally " + com.omnispell.spell.Defenses.ally(p, villager) + " " + String.format("%.1f", villager.distanceTo(p)) + " blocks off";
				com.omnispell.spell.CombatEffects.cast(new com.omnispell.spell.Cast(p, dWand, guard));
				check(villager.getAbsorptionAmount() > 0.5f && p.getAbsorptionAmount() < 0.01f, "cast on others, the shield goes to the villager you look at (" + villager.getAbsorptionAmount() + ", yours " + p.getAbsorptionAmount() + "; " + why + ")");
				check(com.omnispell.spell.Defenses.describe(guard).contains("friend you look at"), "and the book says where it goes");
				villager.discard();
				// Cast on others: a cocoon shuts the foe you look at in, with no way out.
				var shut = EntityType.ZOMBIE.create(lv);
				shut.omni$snapTo(dAt.getX() + 0.5, dAt.getY(), dAt.getZ() + 6.5, 180f, 0f);
				shut.setNoAi(true);
				lv.addFreshEntity(shut);
				p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, shut.getBoundingBox().getCenter());
				fill.get();
				com.omnispell.spell.Spell prison = def.apply("base:Ice,command:Detain,intention:Banishment", "{\"tier\":2,\"description\":\"An igloo shuts the foe in.\",\"effect_code\":{\"type\":\"buff\",\"element\":\"ice\",\"primary_value\":20,\"duration\":3},\"minecraft\":{\"form\":\"cocoon\",\"version\":8}}");
				prison.target = "others";
				com.omnispell.spell.CombatEffects.cast(new com.omnispell.spell.Cast(p, dWand, prison));
				int ice = 0, doorway = 0;
				BlockPos zf = shut.blockPosition();
				for (BlockPos pos : BlockPos.betweenClosed(zf.offset(-2, -1, -2), zf.offset(2, 3, 2))) {
					if (lv.getBlockState(pos).is(Blocks.PACKED_ICE)) ice++;
					if (lv.getBlockState(pos).is(com.omnispell.item.OmniItems.HARDENED_AIR)) doorway++;
				}
				check(ice >= 12 && doorway == 0, "cast on others, an igloo of ice shuts the zombie in with no doorway (" + ice + " ice, " + doorway + " doorway)");
				shut.discard();
				// The plan decides for the new Oracle's spells; older spells keep what their words switched on.
				java.util.function.BiFunction<String, String[], com.omnispell.spell.Spell> planned = (type, parts) -> {
					com.omnispell.spell.Spell made = new com.omnispell.spell.Spell();
					made.type = type;
					made.words.addAll(java.util.List.of(parts[0].split(",")));
					made.readGenerated(WordBank.GSON.fromJson(parts[1], com.google.gson.JsonObject.class));
					return made;
				};
				com.omnispell.spell.Spell wolfHearth = planned.apply("conjuration", new String[]{"base:Fire,command:Attract,intention:Malice,attribute:Fireplace,attribute:Wolf",
						"{\"tier\":3,\"description\":\"x\",\"effect_code\":{\"type\":\"summon\",\"primary_value\":18,\"duration\":4},\"minecraft\":{\"form\":\"hearth\",\"version\":8}}"});
				check("hearth".equals(com.omnispell.spell.Masonry.structure(wolfHearth)), "a planned hearth is built even with a Wolf among the words (" + com.omnispell.spell.Masonry.structure(wolfHearth) + ")");
				com.omnispell.spell.Spell plainBridge = planned.apply("conjuration", new String[]{"base:Earth,command:Summon,intention:Malice,attribute:Bridge",
						"{\"tier\":2,\"description\":\"A bridge that strikes and binds.\",\"effect_code\":{\"type\":\"summon\",\"primary_value\":12,\"duration\":4},\"minecraft\":{\"form\":\"bridge\",\"extras\":[\"snare\"],\"version\":8}}"});
				check(com.omnispell.spell.Masonry.bridgeToggles(plainBridge).equals(java.util.Set.of("snare")), "a Malice bridge has what was planned for it and no more (" + com.omnispell.spell.Masonry.bridgeToggles(plainBridge) + ")");
				com.omnispell.spell.Spell time8 = planned.apply("defense", new String[]{"base:Time,command:Shield,intention:Warding", "{\"tier\":2,\"description\":\"x\",\"effect_code\":{\"type\":\"shield\",\"primary_value\":20,\"duration\":3},\"minecraft\":{\"form\":\"shell\",\"version\":8}}"});
				com.omnispell.spell.Spell time7 = planned.apply("defense", new String[]{"base:Time,command:Shield,intention:Warding", "{\"tier\":2,\"description\":\"x\",\"effect_code\":{\"type\":\"shield\",\"primary_value\":20,\"duration\":3},\"minecraft\":{\"form\":\"shell\",\"version\":7}}"});
				check(!com.omnispell.spell.Rewind.rewinds(time8) && com.omnispell.spell.Rewind.rewinds(time7), "a Time ward rewinds only if the plan says so (older ones still do)");
				com.omnispell.spell.Spell boltOfLightning = planned.apply("attack", new String[]{"base:Lightning,command:Release,intention:Weakening", "{\"tier\":2,\"description\":\"x\",\"effect_code\":{\"type\":\"damage\",\"primary_value\":20,\"duration\":2,\"status\":\"none\"},\"minecraft\":{\"form\":\"none\",\"delivery\":\"bolt\",\"version\":8}}"});
				check(!com.omnispell.spell.Beams.storm(boltOfLightning) && !com.omnispell.spell.CombatEffects.weakens(boltOfLightning), "a Lightning attack planned as a bolt is a bolt, and Weakening weakens only if planned");
				check(com.omnispell.spell.Mechanics.explain(boltOfLightning) != null, "and the explainer still reads it");
				check(com.omnispell.spell.Fx.color("deep_purple") == 0x8E44D8 && com.omnispell.spell.Fx.color("obsidian") == 0x2A1E3A && com.omnispell.spell.Fx.color("fire") == 0xF25A26 && com.omnispell.spell.Fx.color("Gold") == 0xF2C94C,
						"colours the Oracle invents (deep_purple, obsidian, Gold) are read as what they name; the element keys stay as they were");
				p.removeAllEffects();
				p.setAbsorptionAmount(0);
			});
			context.waitTicks(3);
			// Growth quickens what grows: saplings really shoot up into trees (it no longer stops at bone meal's failed rolls).
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel lv = ((ServerLevel) p.level());
				BlockPos g = BlockPos.containing(cHome[0]).offset(60, 0, -150);
				for (BlockPos pos : BlockPos.betweenClosed(g.offset(-8, -1, -8), g.offset(8, -1, 8))) lv.setBlockAndUpdate(pos, Blocks.GRASS_BLOCK.defaultBlockState());
				for (BlockPos pos : BlockPos.betweenClosed(g.offset(-8, 0, -8), g.offset(8, 14, 8))) lv.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
				p.omni$teleportTo(lv, g.getX() + 0.5, g.getY(), g.getZ() + 0.5, java.util.Set.of(), 0f, 0f, true);
			});
			context.waitTicks(20);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel lv = ((ServerLevel) p.level());
				BlockPos g = BlockPos.containing(cHome[0]).offset(60, 0, -150);
				for (int[] spot : new int[][]{{-3, -3}, {3, -3}, {-3, 3}, {3, 3}}) lv.setBlockAndUpdate(g.offset(spot[0], 0, spot[1]), Blocks.OAK_SAPLING.defaultBlockState());
				for (com.omnispell.player.ManaPool pool : com.omnispell.player.ManaPool.values()) PlayerStore.get(p).mana[pool.ordinal()] = com.omnispell.player.Mana.max(p, pool);
				com.omnispell.spell.Spell grow = new com.omnispell.spell.Spell();
				grow.type = "exploration";
				grow.toggle = "growth";
				grow.tier = 2;
				grow.words.addAll(java.util.List.of("base:Nature", "command:Grow", "intention:Warding"));
				check(com.omnispell.spell.ExploreEffects.cast(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), grow)), "a growth spell is cast among four saplings");
			});
			context.waitTicks(40);
			server.runOnServer(s -> {
				ServerLevel lv = ((ServerLevel) player(s).level());
				BlockPos g = BlockPos.containing(cHome[0]).offset(60, 0, -150);
				int trees = 0;
				for (int[] spot : new int[][]{{-3, -3}, {3, -3}, {-3, 3}, {3, 3}}) if (lv.getBlockState(g.offset(spot[0], 0, spot[1])).is(Blocks.OAK_LOG)) trees++;
				check(trees == 4, "all four saplings shot up into trees (" + trees + " of 4)");
			});
			context.waitTicks(3);
			// A ring of blades: around you it cuts what crosses it; cast in malice it pins the foe you look at. And a decoy.
			net.minecraft.world.entity.Mob[] bladeFoes = new net.minecraft.world.entity.Mob[2];
			BlockPos[] bladeAt = new BlockPos[1];
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel lv = ((ServerLevel) p.level());
				BlockPos b0 = BlockPos.containing(cHome[0]).offset(-60, 0, -150);
				for (BlockPos pos : BlockPos.betweenClosed(b0.offset(-12, -1, -12), b0.offset(12, -1, 12))) lv.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
				for (BlockPos pos : BlockPos.betweenClosed(b0.offset(-12, 0, -12), b0.offset(12, 6, 12))) lv.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
				p.omni$teleportTo(lv, b0.getX() + 0.5, b0.getY(), b0.getZ() + 0.5, java.util.Set.of(), 0f, 0f, true);
			});
			context.waitTicks(20);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel lv = ((ServerLevel) p.level());
				BlockPos b0 = BlockPos.containing(cHome[0]).offset(-60, 0, -150);
				p.omni$teleportTo(lv, b0.getX() + 0.5, b0.getY(), b0.getZ() + 0.5, java.util.Set.of(), 0f, 0f, true);
				bladeAt[0] = b0;
				for (com.omnispell.player.ManaPool pool : com.omnispell.player.ManaPool.values()) PlayerStore.get(p).mana[pool.ordinal()] = com.omnispell.player.Mana.max(p, pool);
				com.omnispell.spell.Spell ring = new com.omnispell.spell.Spell();
				ring.type = "conjuration";
				ring.words.addAll(java.util.List.of("base:Lava", "command:Freeze", "intention:Creation", "attribute:Sword"));
				ring.readGenerated(WordBank.GSON.fromJson("{\"tier\":3,\"description\":\"A ring of obsidian blades thrusts up around you.\",\"effect_code\":{\"type\":\"summon\",\"element\":\"fire\",\"primary_value\":18,\"duration\":4},\"minecraft\":{\"form\":\"blades\",\"version\":8}}", com.google.gson.JsonObject.class));
				check("blades".equals(com.omnispell.spell.Masonry.structure(ring)), "a planned ring of blades is built, even with a Sword among the words");
				check(com.omnispell.spell.Conjuring.spawn(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), ring), "Ring", 18, 4), "the ring is raised");
				int spikes = 0;
				for (BlockPos pos : BlockPos.betweenClosed(b0.offset(-5, -1, -5), b0.offset(5, 2, 5))) if (lv.getBlockState(pos).is(Blocks.POINTED_DRIPSTONE)) spikes++;
				check(spikes >= 12, "blades thrust up in a ring around you (" + spikes + ")");
				var z = EntityType.ZOMBIE.create(lv);
				z.omni$snapTo(b0.getX() + 0.5, b0.getY(), b0.getZ() + 3.2, 0f, 0f);
				z.setNoAi(true);
				lv.addFreshEntity(z);
				bladeFoes[0] = z;
				// The pinning ring, on the zombie you look at.
				var held = EntityType.ZOMBIE.create(lv);
				held.omni$snapTo(b0.getX() + 8.5, b0.getY(), b0.getZ() + 0.5, 0f, 0f);
				held.setNoAi(true);
				lv.addFreshEntity(held);
				bladeFoes[1] = held;
				p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, held.getBoundingBox().getCenter());
				com.omnispell.spell.Spell pin = new com.omnispell.spell.Spell();
				pin.type = "conjuration";
				pin.words.addAll(java.util.List.of("base:Metal", "command:Bind", "intention:Malice", "attribute:Spear"));
				pin.readGenerated(WordBank.GSON.fromJson("{\"tier\":3,\"description\":\"A ring of spears pins the foe.\",\"effect_code\":{\"type\":\"summon\",\"primary_value\":18,\"duration\":4},\"minecraft\":{\"form\":\"blades\",\"version\":8}}", com.google.gson.JsonObject.class));
				for (com.omnispell.player.ManaPool pool : com.omnispell.player.ManaPool.values()) PlayerStore.get(p).mana[pool.ordinal()] = com.omnispell.player.Mana.max(p, pool);
				check(com.omnispell.spell.Conjuring.spawn(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), pin), "Pin", 18, 4), "a pinning ring is raised on the zombie you look at");
				held.teleportTo(held.getX() + 1.4, held.getY(), held.getZ()); // it strains against the ring
			});
			context.waitTicks(25);
			server.runOnServer(s -> {
				var z = bladeFoes[0];
				var held = bladeFoes[1];
				check(z.getHealth() < z.getMaxHealth() && z.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "a zombie in the ring is cut and slowed (" + z.getHealth() + ")");
				check(held.getHealth() < held.getMaxHealth() && Math.abs(held.getX() - (bladeAt[0].getX() + 8.5)) < 0.8, "the pinned zombie is cut and set back where it was held (" + held.getHealth() + ", x off " + String.format("%.1f", held.getX() - (bladeAt[0].getX() + 8.5)) + ")");
				z.discard();
				held.discard();
				com.omnispell.spell.Zones.clear();
				// A decoy: a statue of you is left where you stood (of wool, for silk).
				ServerPlayer p = player(s);
				for (com.omnispell.player.ManaPool pool : com.omnispell.player.ManaPool.values()) PlayerStore.get(p).mana[pool.ordinal()] = com.omnispell.player.Mana.max(p, pool);
				com.omnispell.spell.Spell husk = new com.omnispell.spell.Spell();
				husk.type = "defense";
				husk.words.addAll(java.util.List.of("base:Silk", "command:Close", "intention:Concealment"));
				husk.readGenerated(WordBank.GSON.fromJson("{\"tier\":2,\"description\":\"You slip out of a silk husk of yourself.\",\"effect_code\":{\"type\":\"buff\",\"primary_value\":20,\"duration\":3},\"minecraft\":{\"form\":\"stride\",\"extras\":[\"decoy\"],\"version\":8}}", com.google.gson.JsonObject.class));
				Vec3 stood = p.position();
				com.omnispell.spell.CombatEffects.cast(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), husk));
				var stands = p.level().getEntitiesOfClass(net.minecraft.world.entity.decoration.ArmorStand.class, new net.minecraft.world.phys.AABB(stood, stood).inflate(2), e -> e.hasCustomName());
				check(!stands.isEmpty() && com.omnispell.spell.Defenses.describe(husk).contains("statue of you"), "a decoy extra leaves a statue of you where you stood");
				for (var st : stands) st.discard();
				p.removeAllEffects();
			});
			context.waitTicks(3);
			// Thunder as sound: a thunderclap rolls out in front of you; Gravity drawing foes in slams them together.
			net.minecraft.world.entity.Mob[] clapFoes = new net.minecraft.world.entity.Mob[2];
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel plLevel = ((ServerLevel) p.level());
				flatGround(plLevel, BlockPos.containing(cHome[0].x - 46, 0, cHome[0].z - 6), BlockPos.containing(cHome[0].x - 24, 0, cHome[0].z + 6), (int) Math.floor(cHome[0].y) - 1);
				p.omni$teleportTo(plLevel, cHome[0].x - 40, cHome[0].y, cHome[0].z, java.util.Set.of(), 0f, 0f, true);
				for (int i = 0; i < 2; i++) {
					var z = EntityType.ZOMBIE.create(plLevel);
					z.omni$snapTo(cHome[0].x - 37, cHome[0].y, cHome[0].z + (i == 0 ? -1 : 1), 0f, 0f);
					z.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 400, 9));
					plLevel.addFreshEntity(z);
					clapFoes[i] = z;
				}
			});
			context.waitTicks(5); // a chunk the player has just arrived in only shows the foes to a search a tick or so later
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				p.omni$teleportTo(((ServerLevel) p.level()), cHome[0].x - 40, cHome[0].y, cHome[0].z, java.util.Set.of(), 0f, 0f, true);
				p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, new Vec3(cHome[0].x - 30, p.getEyeY(), cHome[0].z));
				com.omnispell.spell.Spell clap = new com.omnispell.spell.Spell();
				clap.type = "attack";
				clap.tier = 3;
				clap.code.primaryValue = 20;
				clap.words.addAll(java.util.List.of("base:Thunder", "command:Scatter", "intention:Malice"));
				check(com.omnispell.spell.CombatEffects.cast(new com.omnispell.spell.Cast(p, WandItem.create("oak", "flint"), clap)), "a thunderclap is cast");
				check(clapFoes[0].getHealth() < clapFoes[0].getMaxHealth() && clapFoes[1].getHealth() < clapFoes[1].getMaxHealth() && clapFoes[0].getDeltaMovement().x > 0.3,
						"Thunder + Scatter rolls out as a shockwave: both foes in front are struck and thrown back (" + clapFoes[0].getHealth() + ", " + clapFoes[1].getHealth() + ")");
				com.omnispell.spell.Spell pull = new com.omnispell.spell.Spell();
				pull.type = "attack";
				pull.words.addAll(java.util.List.of("base:Gravity", "command:Attract", "intention:Malice"));
				check("slam".equals(com.omnispell.spell.AttackForms.commandForm(pull)), "Gravity + Attract slams foes together instead of merely dragging (" + com.omnispell.spell.AttackForms.commandForm(pull) + ")");
				for (var z : clapFoes) z.discard();
			});
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				p.omni$teleportTo(((ServerLevel) p.level()), cHome[0].x, cHome[0].y, cHome[0].z, java.util.Set.of(), 0f, 0f, true);
			});
			context.waitTicks(5);

			rituals(context, server, cHome[0]);
			spiritBosses(context, server);
			wardenDrift(context, server);
			blinkIntoWall(context, server);
			blinkIntoKeep(context, server);
			bookBackup(context, server);
			transmutations(context, server);
			roomAndGround(context, server);
			changingKinds(context, server);
			conjureLooks(context, server);
			ledgerAndWayfinder(context, server);
			chestLoot(context, server);

			// ---- a lost spellbook comes back: /spellbook restore gathers spells from the saves and from every wand carried
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				var rsData = PlayerStore.get(p);
				java.util.List<com.omnispell.spell.Spell> rsKept = new java.util.ArrayList<>(rsData.spells);
				com.omnispell.spell.Spell rsSpell = new com.omnispell.spell.Spell();
				rsSpell.id = "attack|test-restore";
				rsSpell.type = "attack";
				rsSpell.name = "Restorum";
				rsSpell.words.addAll(java.util.List.of("base:Fire", "command:Sever", "intention:Malice"));
				ItemStack rsWand = WandItem.create("oak", "flint");
				WandItem.setSpell(rsWand, 0, rsSpell);
				ItemStack rsHeld = p.getInventory().getItem(20).copy();
				p.getInventory().setItem(20, rsWand);
				rsData.spells.clear();
				var rsFound = com.omnispell.player.Recovery.restore(p);
				check(rsData.spells.stream().anyMatch(x -> "attack|test-restore".equals(x.id)) && rsFound.fromWands() >= 1,
						"/spellbook restore brings back a spell from a wand the player carries (" + rsFound + ")");
				// the book exactly as it was (a restore also brings back what earlier tests took out by hand)
				rsData.spells.clear();
				rsData.spells.addAll(rsKept);
				p.getInventory().setItem(20, rsHeld);
				PlayerStore.save(p);
				PlayerStore.syncState(p);
				// A broken number no longer stops the book saving.
				rsData.mana[0] = Double.NaN;
				PlayerStore.save(p);
				check(Double.isFinite(rsData.mana[0]), "a broken mana value is put right when the book is saved");
			});
			context.waitTicks(5);

			// ---- death: the soul-bound bundle and all Omnispell progress survive
			Vec3[] deathAt = new Vec3[1];
			server.runOnServer(s -> { // near the spawn, where the respawned player keeps the Reliquary's ground loaded, but not on it
				ServerLevel spawnLevel = ((ServerLevel) player(s).level());
				BlockPos top = spawnLevel.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(12, 0, 0));
				setDown(player(s), new Vec3(12.5, top.getY(), 0.5));
			});
			context.waitTicks(10);
			server.runOnServer(s -> {
				for (int i = 0; i < 9; i++) if (WandItem.isWand(player(s).getInventory().getItem(i))) player(s).getInventory().setItem(i, ItemStack.EMPTY); // loose wands would simply drop
				player(s).getInventory().setItem(8, new ItemStack(OmniItems.GRIMOIRE)); // a loose book must not
				// A totem wand on the hotbar saves you once, then recharges for ten minutes of world time.
				ServerPlayer saved = player(s);
				saved.getInventory().setItem(7, WandItem.create("oak", "totem_of_undying"));
				PlayerStore.get(saved).totemReadyAt = 0;
				check(!com.omnispell.spell.Modifiers.allowDeath(saved), "a totem wand on the hotbar saves you from death");
				check(com.omnispell.spell.Modifiers.allowDeath(saved), "and not again until it has recharged");
				PlayerStore.get(saved).totemReadyAt = saved.level().getServer().overworld().getGameTime() - 1;
				check(!com.omnispell.spell.Modifiers.allowDeath(saved), "once recharged it saves you again");
				saved.getInventory().setItem(7, ItemStack.EMPTY);
				saved.removeAllEffects();
				saved.setHealth(saved.getMaxHealth());
				saved.getInventory().setItem(20, WandItem.create("oak", "totem_of_undying")); // off the hotbar it does not save you, but it is never lost
				player(s).setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new ItemStack(OmniItems.WIZARD_ROBE)); // nor wizard's attire
				player(s).setItemSlot(net.minecraft.world.entity.EquipmentSlot.FEET, new ItemStack(OmniItems.WIZARD_BOOTS));
				// A Reliquary, and loose things for it to catch: iron, dirt and a plain bundle.
				check(s.getRecipeManager().byKey(com.omnispell.Omnispell.id("reliquary")).isPresent(), "a bundle and a totem make a Reliquary");
				saved.getInventory().setItem(21, new ItemStack(OmniItems.RELIQUARY));
				saved.getInventory().setItem(22, new ItemStack(Items.IRON_INGOT, 16));
				saved.getInventory().setItem(23, new ItemStack(Items.DIRT, 32));
				ItemStack plainBundle = new ItemStack(Items.BUNDLE);
				saved.getInventory().setItem(24, plainBundle);
				saved.giveExperienceLevels(10);
				deathAt[0] = saved.position();
				// Soul-bound bundles that are not in a slot when you die: one held on the cursor, one put away in a chest.
				ItemStack onCursor = com.soulbind.SoulBind.createBundle(s.registryAccess(), 2, 0);
				onCursor.set(DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Carried Bundle"));
				saved.containerMenu.setCarried(onCursor);
				BlockPos chestAt = saved.blockPosition().offset(2, 0, 0);
				saved.level().setBlockAndUpdate(chestAt, Blocks.CHEST.defaultBlockState());
				if (saved.level().getBlockEntity(chestAt) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity chest) {
					ItemStack stored = com.soulbind.SoulBind.createBundle(s.registryAccess(), 2, 0);
					stored.set(DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Stored Bundle"));
					chest.setItem(0, stored);
				}
			});
			// A Totem amulet at the neck (its save still recharging from the checks above) must come through the death too.
			String[] amuletAt = {""};
			server.runOnServer(s -> amuletAt[0] = CostumeTest.wear(player(s), com.omnispell.item.Amulets.of("totem_of_undying")));
			context.waitTicks(3);
			server.runCommand("kill @a");
			context.waitForScreen(net.minecraft.client.gui.screens.DeathScreen.class);
			context.waitTicks(30);
			context.clickScreenButton("deathScreen.respawn");
			context.waitTicks(40);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				check("totem_of_undying".equals(com.omnispell.item.Amulets.coreId(com.omnispell.item.Amulets.worn(p))), "a Totem amulet worn in the " + amuletAt[0] + " is still worn after death");
				CostumeTest.wear(p, ItemStack.EMPTY);
				int carriedBack = 0, storedBack = 0;
				for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
					String name = p.getInventory().getItem(i).getHoverName().getString();
					if (name.equals("Carried Bundle")) carriedBack++;
					if (name.equals("Stored Bundle")) storedBack++;
				}
				check(storedBack == 0, "a soul-bound bundle put away in a chest does not come back with you");
				check(carriedBack == 1, "a soul-bound bundle held on the cursor when you die is kept like the rest (" + carriedBack + ")");
				for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (p.getInventory().getItem(i).getHoverName().getString().equals("Carried Bundle")) p.getInventory().setItem(i, ItemStack.EMPTY);
				int bundles = 0;
				for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
					ItemStack stack = p.getInventory().getItem(i);
					if (!stack.is(Items.BUNDLE)) continue;
					bundles++;
					check(stack.get(DataComponents.BUNDLE_CONTENTS).size() == 3, "bundle kept its three items through death");
				}
				check(bundles == 1, "one bundle after respawn, not zero and not a second one (found " + bundles + ")");
				check(p.getInventory().getItem(8).is(OmniItems.GRIMOIRE), "a loose Book of Words is kept through death");
				check("totem_of_undying".equals(WandItem.core(p.getInventory().getItem(20))), "a totem-core wand is kept through death");
				check(p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).is(OmniItems.WIZARD_ROBE) && p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.FEET).is(OmniItems.WIZARD_BOOTS), "the robe and boots are kept through death");
				PlayerData data = PlayerStore.get(p);
				check(data.spells.size() == 15 && data.words.size() > 200, "words and spells survive death (" + data.spells.size() + " spells)");

				// The Reliquary caught what fell, and only that.
				ServerLevel level = ((ServerLevel) p.level());
				var near = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(deathAt[0], deathAt[0]).inflate(8), e -> true);
				net.minecraft.world.entity.item.ItemEntity token = null;
				int loose = 0;
				StringBuilder looseNames = new StringBuilder();
				for (var e : near) {
					if (com.omnispell.player.Reliquary.holds(e.getItem())) token = e;
					else if (e.getAge() < 400) { // fell at the death, not left from an earlier test here
						loose++;
						looseNames.append(e.getItem()).append(' ');
					}
				}
				check(token != null && loose == 0, "a Reliquary lies where you fell, and nothing else is scattered (" + loose + " loose: " + looseNames + ")");
				var held = token.getItem().getOrDefault(DataComponents.CONTAINER, net.minecraft.world.item.component.ItemContainerContents.EMPTY).nonEmptyStream().toList();
				boolean iron = false, dirt = false, plainBundle = false, keptThing = false;
				for (ItemStack thing : held) {
					if (thing.is(Items.IRON_INGOT) && thing.getCount() == 16) iron = true;
					if (thing.is(Items.DIRT) && thing.getCount() == 32) dirt = true;
					if (thing.is(Items.BUNDLE)) plainBundle = true;
					boolean totemWand = WandItem.isWand(thing) && "totem_of_undying".equals(WandItem.core(thing));
					if (thing.is(OmniItems.GRIMOIRE) || totemWand || thing.is(OmniItems.WIZARD_ROBE) || thing.is(OmniItems.WIZARD_BOOTS)) keptThing = true;
				}
				check(iron && dirt && plainBundle && !keptThing, "it holds the iron, the dirt and the plain bundle, and none of what Soul Bind keeps (" + held + ")");
				check(token.getItem().getDamageValue() == 1 && token.getItem().has(DataComponents.FIRE_RESISTANT) && token.isInvulnerable(), "one use spent; it cannot burn or be blasted");
				check(level.getEntitiesOfClass(net.minecraft.world.entity.ExperienceOrb.class, new net.minecraft.world.phys.AABB(deathAt[0], deathAt[0]).inflate(8), e -> true).isEmpty(), "no experience orbs fall: half the experience is in the Reliquary");
				check(data.reliquaries.size() == 1, "the Reliquary is remembered, for the diamond on the experience bar");
				deathAt[0] = token.position();
				// stand a little way off, facing roughly toward it, for a look at the diamond on the experience bar
				p.omni$teleportTo(level, deathAt[0].x + 10, deathAt[0].y, deathAt[0].z + 3, java.util.Set.of(), 110f, 0f, true);
				com.omnispell.player.Reliquary.sendTarget(p);
			});
			context.waitTicks(10);
			context.takeScreenshot("37-reliquary-diamond");
			server.runOnServer(s -> player(s).omni$teleportTo(((ServerLevel) player(s).level()), deathAt[0].x, deathAt[0].y, deathAt[0].z, java.util.Set.of(), 0f, 0f, true));
			context.waitTicks(30);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				int iron = 0, dirt = 0;
				ItemStack reliquary = ItemStack.EMPTY;
				for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
					ItemStack stack = p.getInventory().getItem(i);
					if (stack.is(Items.IRON_INGOT)) iron += stack.getCount();
					if (stack.is(Items.DIRT)) dirt += stack.getCount();
					if (stack.is(OmniItems.RELIQUARY)) reliquary = stack;
				}
				check(iron == 16 && dirt == 32, "picking it up gives everything back (" + iron + " iron, " + dirt + " dirt)");
				check(!reliquary.isEmpty() && !com.omnispell.player.Reliquary.holds(reliquary) && reliquary.getDamageValue() == 1, "and the empty Reliquary comes back to your inventory, five uses left");
				check(p.totalExperience > 0 || p.experienceLevel > 0, "with half the lost experience (level " + p.experienceLevel + ")");
				check(PlayerStore.get(p).reliquaries.isEmpty(), "and it is no longer pointed at");
			});
			context.takeScreenshot("30-after-respawn");
		} catch (Throwable t) {
			if (!WRONG.isEmpty()) System.out.println("[omnispell-test] FAILED before this: " + String.join(" | ", WRONG));
			throw t;
		} finally {
			SpellGenerator.transport = realGenerator;
			SpellGenerator.oracle = realOracle;
		}
		if (!WRONG.isEmpty()) throw new AssertionError("FAILED: " + String.join(" | ", WRONG));
	}
}
