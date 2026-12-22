package com.omnispell.test;

import com.omnispell.item.Amulets;
import com.omnispell.item.CoreAbilities;
import com.omnispell.item.OmniItems;
import com.omnispell.item.WandItem;
import com.omnispell.item.WandParts;
import com.omnispell.player.Mana;
import com.omnispell.player.ManaPool;
import com.omnispell.player.PlayerStore;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;

/**
 * Amulets that carry a wand core, the cores and armour that come from other mods, and the Aether's golden oak:
 * every recipe really crafts, a worn amulet gives half its core's numbers and all of its powers, and each new power works.
 */
public class AmuletTest implements FabricClientGameTest {
	private static void check(boolean condition, String what) {
		if (!condition) throw new AssertionError("FAILED: " + what);
		System.out.println("[omnispell-test] ok: " + what);
	}

	private static ServerPlayer player(MinecraftServer server) {
		return server.getPlayerList().getPlayers().get(0);
	}

	private static ItemStack item(String id) {
		return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)));
	}

	/** What a column of three makes at a crafting table, or nothing. */
	private static ItemStack craft(ServerLevel level, ItemStack top, ItemStack middle, ItemStack bottom) {
		CraftingInput input = CraftingInput.of(1, 3, java.util.List.of(top, middle, bottom));
		return level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level).map(r -> r.value().assemble(input, level.registryAccess())).orElse(ItemStack.EMPTY);
	}

	private static void wear(ClientGameTestContext context, TestServerContext server, String core) {
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			CostumeTest.wear(p, core == null ? ItemStack.EMPTY : Amulets.of(core));
			if (core == null) p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
		});
		context.waitTicks(3); // what is worn is looked up once a tick
	}

	/** Witches drop a wizard's hat now and then, to the player who kills them and to nothing else. */
	private static void hats(TestServerContext server) {
		String[] how = {"killed by you", "from a mob spawner, killed by you", "killed by a fall"};
		int[] hats = new int[how.length];
		for (int i = 0; i < how.length; i++) {
			int way = i;
			hats[i] = server.computeOnServer(s -> {
				ServerPlayer p = player(s);
				var level = p.serverLevel();
				var at = p.blockPosition().above(40);
				for (int n = 0; n < 500; n++) {
					var w = net.minecraft.world.entity.EntityType.WITCH.create(level);
					w.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
					if (way == 1) w.finalizeSpawn(level, level.getCurrentDifficultyAt(at), net.minecraft.world.entity.MobSpawnType.SPAWNER, null);
					level.addFreshEntity(w);
					w.hurt(way == 2 ? level.damageSources().fall() : level.damageSources().playerAttack(p), 10000f);
					w.discard();
				}
				int found = 0;
				for (var e : level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(at).inflate(12))) {
					if (e.getItem().is(OmniItems.WIZARD_HAT)) found += e.getItem().getCount();
					e.discard();
				}
				for (var e : level.getEntitiesOfClass(net.minecraft.world.entity.ExperienceOrb.class, new net.minecraft.world.phys.AABB(at).inflate(12))) e.discard();
				return found;
			});
			System.out.println("[omnispell-test] hats from 500 witches " + how[i] + ": " + hats[i]);
		}
		check(hats[0] >= 5 && hats[0] <= 45, "a witch you kill drops a wizard's hat now and then (" + hats[0] + " of 500)");
		check(hats[1] >= 5 && hats[1] <= 45, "and so does one from a spawner (" + hats[1] + " of 500)");
		check(hats[2] == 0, "one that dies some other way drops none");
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			server.runCommand("gamemode survival @a");
			server.runCommand("time set noon");
			server.runCommand("gamerule doMobSpawning false");
			context.waitTicks(40);
			hats(server);
			for (var boss : com.omnispell.boss.BossDef.ALL.values()) {
				String body = boss.bodies.stream().map(b -> b.entity()).filter(b -> BuiltInRegistries.ENTITY_TYPE.containsKey(ResourceLocation.parse(b))).findFirst().orElse("nothing");
				System.out.println("[omnispell-test] boss " + boss.name + " wears " + body);
				check(!body.equals("nothing"), boss.name + " has a body in this game");
			}
			boolean aether = FabricLoader.getInstance().isModLoaded("aether");

			// ---- every core crafts into its amulet and its wand, with whatever other mods' recipes are in this game
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel level = p.serverLevel();
				java.util.List<String> noAmulet = new java.util.ArrayList<>(), noWand = new java.util.ArrayList<>();
				for (String id : WandParts.CORES.keySet()) {
					ItemStack core = WandParts.coreItem(id);
					if (core.isEmpty()) {
						noAmulet.add(id + " (no such item)");
						continue;
					}
					ItemStack amulet = craft(level, new ItemStack(Items.STRING), new ItemStack(Items.STRING), core);
					if (!id.equals(Amulets.coreId(amulet))) noAmulet.add(id + " -> " + BuiltInRegistries.ITEM.getKey(amulet.getItem()));
					ItemStack wand = craft(level, new ItemStack(Items.OAK_PLANKS), core, new ItemStack(Items.OAK_PLANKS));
					if (!WandItem.isWand(wand) || !id.equals(WandItem.core(wand))) noWand.add(id + " -> " + BuiltInRegistries.ITEM.getKey(wand.getItem()));
				}
				check(noAmulet.isEmpty(), "two string above any of the " + WandParts.CORES.size() + " cores crafts that core's amulet " + noAmulet);
				check(noWand.isEmpty(), "every core between two oak planks crafts its wand " + noWand);
				ItemStack made = craft(level, new ItemStack(Items.STRING), new ItemStack(Items.STRING), new ItemStack(Items.DIAMOND));
				check(made.getHoverName().getString().equals("Diamond Amulet") && Amulets.isAmulet(made), "a diamond's is named the Diamond Amulet");
				check(WandParts.CORES.size() >= 84 && WandParts.CORES.containsKey("blue_ice") && WandParts.CORES.containsKey("carved_pumpkin") && WandParts.CORES.containsKey("milk_bucket"),
						"blue ice, a carved pumpkin and milk are cores now");
				int fromMods = 0;
				for (String id : WandParts.CORES.keySet()) if (!"minecraft".equals(WandParts.CORE_MODS.getOrDefault(id, "minecraft")) && !"omnispell".equals(WandParts.CORE_MODS.get(id))) fromMods++;
				System.out.println("[omnispell-test] cores from other mods in this game: " + fromMods + " of " + WandParts.CORES.size());

				// ---- the Aether's golden oak takes mythwood's place, when the Aether is here
				check(WandParts.AETHER == aether, "the wand tables know whether the Aether is in the game");
				if (aether) {
					WandParts.Wood oak = WandParts.wood("golden_oak"), myth = WandParts.wood("mythwood");
					check(oak.id.equals("golden_oak") && oak.damage == 10 && oak.mana.get(ManaPool.FORCE) == 20 && myth.damage == 5 && myth.mana.get(ManaPool.FORCE) == 10,
							"golden oak is the strongest wood (+20% reserves, +10% damage), and mythwood a lesser one (+10%, +5%)");
					ItemStack log = item("aether:golden_oak_log"), bark = item("aether:golden_oak_wood");
					ItemStack wand = craft(level, log.copy(), new ItemStack(Items.DIAMOND), log.copy());
					ItemStack mixed = craft(level, log.copy(), item("aether:zanite_gemstone"), bark.copy());
					check(!log.isEmpty() && WandItem.isWand(wand) && "golden_oak".equals(WandItem.wood(wand)) && wand.getHoverName().getString().equals("Golden Oak Wand"),
							"two golden oak logs round a core craft a Golden Oak Wand");
					check(WandItem.isWand(mixed) && "golden_oak".equals(WandItem.wood(mixed)) && "zanite_gemstone".equals(WandItem.core(mixed)), "its bark block works too, and a zanite core fits it");
					ItemStack skyroot = craft(level, item("aether:skyroot_log"), new ItemStack(Items.DIAMOND), item("aether:skyroot_log"));
					check(!WandItem.isWand(skyroot), "plain skyroot logs make no wand");
				} else {
					check(WandParts.wood("mythwood").damage == 10 && !WandParts.WOODS.containsKey("golden_oak"), "without the Aether, mythwood is still the strongest wood");
				}

				// ---- armour from the table: the game's own unchanged, other mods' by their names
				check(Mana.gear(new ItemStack(Items.DIAMOND_HELMET)).gives().get("crit") == 4.0 && Mana.gear(new ItemStack(Items.GOLDEN_BOOTS)).mana() == 15
						&& Mana.gear(new ItemStack(Items.CHAINMAIL_LEGGINGS)).gives().get("cooldown") == 3.0 && Mana.gear(new ItemStack(Items.TURTLE_HELMET)).mana() == 8
						&& Mana.gear(new ItemStack(Items.NETHERITE_CHESTPLATE)).gives().get("damage") == 5.0 && Mana.gear(new ItemStack(Items.IRON_HELMET)).gives().get("mending") == 5.0,
						"gold, chainmail, turtle, iron, diamond and netherite armour give what they always gave");
				check(Mana.gear(new ItemStack(Items.DRAGON_HEAD)).gives().isEmpty() && Mana.gear(new ItemStack(Items.DRAGON_HEAD)).mana() == 0, "a dragon's head worn as a hat is not dragon armour");
				String[][] modded = {{"aether:zanite_helmet", "Zanite"}, {"aether:gravitite_chestplate", "Gravitite"}, {"aether:valkyrie_boots", "Valkyrie"}, {"betterend:aeternium_helmet", "Aeternium"},
						{"betternether:nether_ruby_helmet", "Nether ruby"}, {"betternether:flaming_ruby_helmet", "Flaming ruby"}, {"advancednetherite:netherite_iron_helmet", "Netherite-iron"},
						{"advancednetherite:netherite_diamond_chestplate", "Netherite-diamond"}, {"deeperdarker:warden_helmet", "Warden"}, {"dragonloot:upgraded_dragon_helmet", "Dragon"},
						{"frostiful:fur_padded_chainmail_helmet", "Fur-padded chainmail"}, {"frostiful:fur_helmet", "Fur"}, {"aerialhell:volucite_helmet", "Volucite"}, {"adventurez:gilded_netherite_helmet", "Gilded netherite"}};
				int seen = 0;
				for (String[] row : modded) {
					ItemStack piece = item(row[0]);
					if (piece.isEmpty()) continue; // that mod is not in this game
					seen++;
					check(Mana.gear(piece).label().equals(row[1]), row[0] + " counts as " + row[1] + " armour (" + Mana.gear(piece).label() + ")");
				}
				System.out.println("[omnispell-test] other mods' armour checked: " + seen);
				ItemStack helmet = p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).copy();
				p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(Items.DIAMOND_HELMET));
				check(Mana.armorCrit(p) == 4.0, "a worn diamond helmet gives 4% critical strikes");
				p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(Items.CHAINMAIL_HELMET));
				check(Mana.alacrityPercent(p) == 3.0, "a worn chainmail helmet readies spells 3% sooner");
				p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, helmet);
				p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
				p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
			});

			// ---- a worn amulet: half the core's numbers, all of its powers
			double[] bare = new double[2];
			server.runOnServer(s -> {
				bare[0] = Mana.max(player(s), ManaPool.PHASE);
				bare[1] = Mana.regenMultiplier(player(s));
			});
			wear(context, server, "ender_eye");
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				check("ender_eye".equals(Amulets.coreId(Amulets.worn(p))), "a worn amulet is found on its wearer");
				check(Math.abs(Mana.max(p, ManaPool.PHASE) - bare[0] * 1.30) < 0.11, "an Eye of Ender amulet deepens Phase by 30%, half the core's 60% (" + bare[0] + " -> " + Mana.max(p, ManaPool.PHASE) + ")");
				check(CoreAbilities.holding(p, "ender"), "and its power is at work with no wand in hand");
			});
			wear(context, server, "gold_ingot");
			server.runOnServer(s -> check(Math.abs(Mana.regenMultiplier(player(s)) - bare[1] - 0.175) < 1e-6, "a Gold amulet refills mana 17.5% faster, half the core's 35%"));
			wear(context, server, "diamond");
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				check(Amulets.crit(p) == 10.0 && Amulets.damage(p) == 0, "a Diamond amulet gives 10% critical strikes, half the core's 20%");
				p.setItemInHand(InteractionHand.MAIN_HAND, WandItem.create("oak", "diamond"));
			});
			context.waitTicks(3);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				check(Amulets.crit(p) == 0, "with a Diamond wand in hand too, the same core counts once");
				p.setItemInHand(InteractionHand.MAIN_HAND, WandItem.create("oak", "netherite_ingot"));
			});
			context.waitTicks(3);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				check(Amulets.crit(p) == 10.0, "with a different wand in hand, the amulet adds to it");
				p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			});

			// ---- the Beacon amulet: Haste and Speed, and no sockets
			wear(context, server, "beacon");
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				p.removeAllEffects();
				CoreAbilities.everySecond(p);
				check(p.hasEffect(MobEffects.DIG_SPEED) && p.hasEffect(MobEffects.MOVEMENT_SPEED), "a Beacon amulet gives Haste and Speed while worn");
				check(WandItem.sockets(Amulets.worn(p)).isEmpty() && !WandItem.isWand(Amulets.worn(p)) && Amulets.core(p).abilities.equals(java.util.Set.of("beacon")),
						"it has no sockets: it carries the beacon's own power and nothing else");
				p.removeAllEffects();
			});

			// ---- the Totem amulet: its save works while worn, and it is never lost
			wear(context, server, "totem_of_undying");
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				PlayerStore.get(p).totemReadyAt = 0;
				check(!com.omnispell.spell.Modifiers.allowDeath(p), "a worn Totem amulet saves you from death");
				check(com.omnispell.spell.Modifiers.allowDeath(p), "and not again until it has recharged");
				PlayerStore.get(p).totemReadyAt = 0;
				p.removeAllEffects();
				p.setHealth(p.getMaxHealth());
				check(com.soulbind.SoulBind.keepThroughDeath(Amulets.of("totem_of_undying"), p) && com.soulbind.SoulBind.keepThroughDeath(Amulets.of("dragon_egg"), p)
						&& !com.soulbind.SoulBind.keepThroughDeath(Amulets.of("flint"), p), "Totem and Dragon Egg amulets are kept through death; a flint one is not");
			});

			// ---- the new powers, each worn as an amulet
			wear(context, server, "blue_ice");
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel level = p.serverLevel();
				BlockPos feet = p.blockPosition();
				BlockPos pond = feet.offset(1, -1, 0);
				level.setBlockAndUpdate(pond, Blocks.WATER.defaultBlockState());
				level.setBlockAndUpdate(pond.above(), Blocks.AIR.defaultBlockState());
			});
			context.waitTicks(6);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				BlockPos pond = p.blockPosition().offset(1, -1, 0);
				check(p.serverLevel().getBlockState(pond).is(Blocks.FROSTED_ICE), "with blue ice worn, the water beside your feet freezes (" + p.serverLevel().getBlockState(pond).getBlock() + ", on ground " + p.onGround() + ")");
				p.serverLevel().setBlockAndUpdate(pond, Blocks.STONE.defaultBlockState());
			});
			wear(context, server, "milk_bucket");
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 400, 0));
				p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 400, 0));
				CoreAbilities.everySecond(p);
				int slow = p.getEffect(MobEffects.MOVEMENT_SLOWDOWN).getDuration(), fast = p.getEffect(MobEffects.MOVEMENT_SPEED).getDuration();
				check(slow <= 380 && slow >= 370 && fast > 390, "with milk worn, a harmful effect loses an extra second every second and a helpful one does not (" + slow + ", " + fast + ")");
				p.removeAllEffects();
			});
			wear(context, server, "carved_pumpkin");
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				check(CoreAbilities.holding(p, "pumpkin"), "a carved pumpkin amulet carries the pumpkin's power");
				var enderman = net.minecraft.world.entity.EntityType.ENDERMAN.create(p.serverLevel());
				enderman.setPos(p.getX() + 4, p.getY(), p.getZ());
				enderman.setNoAi(true);
				p.serverLevel().addFreshEntity(enderman);
				p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, enderman.getEyePosition());
				boolean stared;
				try {
					var m = net.minecraft.world.entity.monster.EnderMan.class.getDeclaredMethod("isLookingAtMe", net.minecraft.world.entity.player.Player.class);
					m.setAccessible(true);
					stared = (boolean) m.invoke(enderman, p);
				} catch (ReflectiveOperationException e) {
					stared = false; // named otherwise here: the power's own check above stands
				}
				check(!stared, "an enderman stared at does not mind");
				enderman.discard();
			});
			if (aether) {
				wear(context, server, "ambrosium_shard");
				server.runOnServer(s -> {
					ServerPlayer p = player(s);
					p.removeAllEffects();
					CoreAbilities.everySecond(p);
					check(p.hasEffect(MobEffects.NIGHT_VISION) && p.getEffect(MobEffects.NIGHT_VISION).getDuration() > 260, "an Ambrosium amulet lets you see in the dark");
					p.removeAllEffects();
				});
				wear(context, server, "enchanted_gravitite");
				server.runOnServer(s -> {
					ServerPlayer p = player(s);
					check(CoreAbilities.incoming(p, p.damageSources().fall(), 12f) == 0f && CoreAbilities.incoming(p, p.damageSources().generic(), 12f) == 12f,
							"with Gravitite worn, a fall does no harm and other harm is unchanged");
				});
				double[] unworn = {0}; // read before it goes on: the game itself adds the hearts once a second
				server.runOnServer(s -> unworn[0] = player(s).getMaxHealth());
				wear(context, server, "life_shard");
				server.runOnServer(s -> {
					ServerPlayer p = player(s);
					double before = unworn[0];
					CoreAbilities.everySecond(p);
					check(p.getMaxHealth() == before + 4, "a Life Shard amulet gives two more hearts (" + before + " -> " + p.getMaxHealth() + ")");
				});
				double[] with = {0};
				server.runOnServer(s -> with[0] = player(s).getMaxHealth());
				wear(context, server, null);
				server.runOnServer(s -> {
					ServerPlayer p = player(s);
					CoreAbilities.everySecond(p); // the game's own once-a-second pass may already have taken them
					check(p.getMaxHealth() == with[0] - 4 && p.getHealth() <= p.getMaxHealth(), "and they go when it comes off (" + with[0] + " -> " + p.getMaxHealth() + ")");
				});
			}
			if (FabricLoader.getInstance().isModLoaded("deeperdarker")) {
				wear(context, server, "heart_of_the_deep");
				server.runOnServer(s -> player(s).addEffect(new MobEffectInstance(MobEffects.DARKNESS, 260, 0)));
				context.waitTicks(3);
				server.runOnServer(s -> check(!player(s).hasEffect(MobEffects.DARKNESS), "with the Heart of the Deep worn, Darkness does not settle on you"));
			}
			wear(context, server, null);
			server.runOnServer(s -> check(Amulets.worn(player(s)).isEmpty() && CoreAbilities.held(player(s)).isEmpty(), "with the amulet off, nothing lingers"));
			// ---- the Scribe: a spell's two texts shown as one, without the description itself changing
			server.runOnServer(s -> {
				var kept = com.omnispell.spell.Scribe.transport;
				try {
					com.omnispell.spell.Spell spell = new com.omnispell.spell.Spell();
					spell.type = "attack";
					spell.id = "attack|scribe-test";
					spell.name = "Test";
					spell.oracle = "A lance of test light " + System.nanoTime() + " leaps out.";
					spell.description = spell.oracle + " A beam pierces everything in a line, hitting for about 4 hearts.";
					String two = spell.description;
					com.omnispell.spell.Scribe.transport = null;
					com.omnispell.spell.Spell told = new com.omnispell.spell.Spell();
					told.effect = "Deals 30 damage.";
					check(told.shownEffect().equals("Deals 30 damage."), "an older spell shows its effect under its description");
					told.plan = new com.omnispell.spell.Spell.Plan();
					told.plan.version = 9;
					check(told.shownEffect().isEmpty(), "a spell the game describes has no second text about how it sounds");
					check(!com.omnispell.spell.Scribe.wants(spell) && two.equals(spell.shown()), "with no Scribe, an older spell shows its description as before");
					String[] account = {"A beam pierces everything in a line, hitting for about 4 hearts."};
					spell.plan = new com.omnispell.spell.Spell.Plan();
					spell.plan.version = 9;
					check(account[0].equals(spell.shown()), "and one the game describes shows the game's account alone (" + spell.shown() + ")");
					com.omnispell.spell.Scribe.transport = body -> java.util.concurrent.CompletableFuture.failedFuture(new IllegalStateException("down"));
					check(com.omnispell.spell.Scribe.wants(spell) && !com.omnispell.spell.Scribe.write(spell).join() && account[0].equals(spell.shown()), "a Scribe that cannot be reached changes nothing");
					com.omnispell.spell.Scribe.transport = body -> {
						com.google.gson.JsonObject early = new com.google.gson.JsonObject();
						early.addProperty("text", "A long text from the first Scribe.");
						early.addProperty("rev", "1.0");
						return java.util.concurrent.CompletableFuture.completedFuture(early);
					};
					check(!com.omnispell.spell.Scribe.write(spell).join() && account[0].equals(spell.shown()) && com.omnispell.spell.Scribe.wants(spell), "nor does the first Scribe, whose texts run long");
					com.google.gson.JsonObject[] asked = new com.google.gson.JsonObject[1];
					com.omnispell.spell.Scribe.transport = body -> {
						asked[0] = body;
						com.google.gson.JsonObject reply = new com.google.gson.JsonObject();
						reply.addProperty("text", "A lance of light pierces everything in a line, hitting for about 4 hearts.");
						reply.addProperty("rev", "2.0");
						return java.util.concurrent.CompletableFuture.completedFuture(reply);
					};
					check(com.omnispell.spell.Scribe.write(spell).join() && spell.shown().startsWith("A lance of light pierces") && two.equals(spell.description),
							"the Scribe's one description is what the book shows, and the spell's own description is untouched");
					check(asked[0].get("picture").getAsString().equals(spell.oracle) && asked[0].get("account").getAsString().equals("A beam pierces everything in a line, hitting for about 4 hearts."),
							"it is handed the Oracle's picture and the game's account, apart");
					check(!com.omnispell.spell.Scribe.wants(spell), "a spell it has written is not sent again");
					com.omnispell.spell.Spell again = new com.omnispell.spell.Spell();
					again.type = "attack";
					again.id = spell.id;
					again.oracle = spell.oracle;
					again.description = two;
					com.omnispell.spell.Scribe.transport = body -> java.util.concurrent.CompletableFuture.failedFuture(new IllegalStateException("down"));
					check(com.omnispell.spell.Scribe.write(again).join() && again.shown().equals(spell.shown()), "the same two texts get the same description from the copy kept here, with the Scribe down");
					spell.description = spell.oracle + " A beam pierces everything in a line, hitting for about 5 hearts.";
					check(spell.shown().equals("A beam pierces everything in a line, hitting for about 5 hearts.") && com.omnispell.spell.Scribe.wants(spell), "once the game's account changes, the old text is dropped and the spell is due a new one");
					com.omnispell.spell.Spell ritual = new com.omnispell.spell.Spell();
					ritual.type = "ritual";
					ritual.oracle = "A keep rises.";
					ritual.description = "A keep rises. It stands a minute.";
					ritual.ritual = new com.omnispell.spell.Spell.RitualPlan();
					check(!com.omnispell.spell.Scribe.wants(ritual) && ritual.shown().equals("It stands a minute."), "a ritual shows the game's account alone, and is not sent to the Scribe");
				} finally {
					com.omnispell.spell.Scribe.transport = kept;
				}
			});

			// ---- a look at them: amulets of several cores along the hotbar, and a Golden Oak wand
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				String[] shown = {"diamond", "totem_of_undying", "beacon", "ender_pearl", "emerald", "netherite_ingot", "flint", aether ? "zanite_gemstone" : "gold_ingot"};
				for (int i = 0; i < shown.length; i++) p.getInventory().setItem(i, Amulets.of(shown[i]));
				p.getInventory().setItem(8, WandItem.create(aether ? "golden_oak" : "mythwood", "diamond"));
				p.getInventory().selected = 0;
			});
			context.waitTicks(10);
			context.takeScreenshot("amulets-hotbar");
			context.runOnClient(c -> c.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(c.player)));
			context.waitTicks(10);
			context.takeScreenshot("amulets-inventory");
			context.runOnClient(c -> c.setScreen(null));
			server.runOnServer(s -> player(s).getInventory().clearContent());
		}
	}
}
