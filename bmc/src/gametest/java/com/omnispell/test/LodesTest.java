package com.omnispell.test;

import com.omnispell.block.MageLichenBlock;
import com.omnispell.item.OmniItems;
import com.omnispell.item.WandItem;
import com.omnispell.player.ManaPool;
import com.omnispell.player.PlayerStore;
import com.omnispell.spell.*;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Lichen, ore and trees; and every kind of charm. */
public class LodesTest implements FabricClientGameTest {
	private static final List<String> WRONG = new ArrayList<>();
	private static BlockPos room; // the floor of a room in a great block of stone
	private static final List<Mob> MOBS = new ArrayList<>();
	private static Villager trader;
	private static int full;

	private static void check(boolean condition, String what) {
		if (!condition) WRONG.add(what);
		System.out.println((condition ? "[omnispell-test] ok: " : "[omnispell-test] FAILED: ") + what);
	}

	private static ServerPlayer player(MinecraftServer s) {
		return s.getPlayerList().getPlayers().get(0);
	}

	private static Spell spell(String type, String toggle, int tier, String... words) {
		Spell s = new Spell();
		s.type = type;
		s.tier = tier;
		s.name = "Lode Test";
		s.words.addAll(List.of(words));
		s.element = "nature";
		s.code.element = "arcane";
		s.code.status = "none";
		s.code.duration = 3;
		s.plan = new Spell.Plan();
		s.plan.version = 9;
		s.plan.form = toggle;
		if (type.equals("exploration")) s.toggle = toggle;
		return s;
	}

	private static Cast cast(ServerPlayer p, Spell s) {
		for (ManaPool pool : ManaPool.values()) PlayerStore.get(p).mana[pool.ordinal()] = 90;
		return new Cast(p, WandItem.create("oak", "flint"), s);
	}

	private static boolean explores(ServerPlayer p, String toggle, int tier, String... words) {
		Cast c = cast(p, spell("exploration", toggle, tier, words));
		boolean done = ExploreEffects.cast(c);
		if (!done) System.out.println("[lodes] " + toggle + " failed: " + c.failure);
		return done;
	}

	/** A solid block of stone hung in the air with a room 9 across and 4 high in the middle; the player stands in it, looking along +z. */
	private static ServerPlayer fresh(MinecraftServer s) {
		ServerPlayer p = player(s);
		ServerLevel level = p.serverLevel();
		for (BlockPos at : BlockPos.betweenClosed(room.offset(-14, -10, -10), room.offset(14, 10, 30))) {
			boolean inside = Math.abs(at.getX() - room.getX()) <= 4 && Math.abs(at.getZ() - room.getZ()) <= 4 && at.getY() >= room.getY() && at.getY() < room.getY() + 4;
			level.setBlock(at, (inside ? Blocks.AIR : Blocks.STONE).defaultBlockState(), 2);
		}
		for (Entity e : level.getEntities(p, new AABB(room).inflate(40))) if (!(e instanceof net.minecraft.world.entity.player.Player)) e.discard();
		MOBS.clear();
		p.getInventory().clearContent();
		p.teleportTo(level, room.getX() + 0.5, room.getY(), room.getZ() + 0.5, 0f, 0f);
		p.setDeltaMovement(Vec3.ZERO);
		return p;
	}

	private static int count(ServerPlayer p, Item item) {
		return p.getInventory().countItem(item) + p.serverLevel().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(12), i -> i.getItem().is(item)).stream().mapToInt(i -> i.getItem().getCount()).sum();
	}

	private static List<BlockPos> lichens(ServerLevel level) {
		List<BlockPos> out = new ArrayList<>();
		for (BlockPos at : BlockPos.betweenClosed(room.offset(-14, -10, -10), room.offset(14, 10, 30))) if (level.getBlockState(at).is(OmniItems.MAGE_LICHEN)) out.add(at.immutable());
		return out;
	}

	private static <T extends Mob> T mob(ServerPlayer p, EntityType<T> type, double dx, double dz) {
		T m = type.create(p.serverLevel());
		m.moveTo(room.getX() + 0.5 + dx, room.getY(), room.getZ() + 0.5 + dz, 180f, 0f);
		if (m instanceof net.minecraft.world.entity.monster.Monster) m.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
		p.serverLevel().addFreshEntity(m);
		MOBS.add(m);
		return m;
	}

	private static void lookAt(ServerPlayer p, Entity e) {
		p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, e.getBoundingBox().getCenter());
	}

	/** What the first trade costs this player now, asked the way a click on the villager asks. */
	private static int price(ServerPlayer p) {
		trader.mobInteract(p, net.minecraft.world.InteractionHand.MAIN_HAND);
		int cost = trader.getOffers().get(0).getCostA().getCount();
		p.closeContainer();
		return cost;
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			var server = world.getServer();
			server.runCommand("gamemode survival @a");
			server.runCommand("time set midnight");
			server.runCommand("gamerule doMobSpawning false");
			context.waitTicks(20);
			server.runOnServer(s -> room = player(s).blockPosition().above(40));

			// ---------------------------------------------------------------- lichen
			for (String color : new String[]{"", "Blue", "Red", "Violet"}) {
				server.runOnServer(s -> {
					ServerPlayer p = fresh(s);
					String[] words = color.isEmpty() ? new String[]{"base:Light", "command:Cover"} : new String[]{"base:Light", "command:Cover", "attribute:" + color};
					check(explores(p, "lichen", 2, words), "lichen is cast " + color);
				});
				context.waitTicks(50);
				server.runOnServer(s -> {
					ServerPlayer p = player(s);
					List<BlockPos> grown = lichens(p.serverLevel());
					int hue = switch (color) { case "Blue" -> 5; case "Red" -> 1; case "Violet" -> 7; default -> 0; };
					check(grown.size() > 60 && grown.stream().allMatch(at -> p.serverLevel().getBlockState(at).getValue(MageLichenBlock.HUE) == hue), "it covers the room in its colour (" + grown.size() + " spots)");
					check(p.serverLevel().getMaxLocalRawBrightness(p.blockPosition()) >= 8, "and lights it (" + p.serverLevel().getMaxLocalRawBrightness(p.blockPosition()) + ")");
				});
				context.waitTicks(60);
				context.takeScreenshot("lichen-" + (color.isEmpty() ? "plain" : color.toLowerCase()));
			}

			// ---------------------------------------------------------------- a trail to ore
			server.runOnServer(s -> {
				ServerPlayer p = fresh(s);
				ServerLevel level = p.serverLevel();
				for (int z = 5; z <= 16; z++) for (int y = 0; y < 2; y++) level.setBlockAndUpdate(room.offset(2, y, z), Blocks.AIR.defaultBlockState());
				level.setBlockAndUpdate(room.offset(0, -1, 3), Blocks.COAL_ORE.defaultBlockState());
				level.setBlockAndUpdate(room.offset(2, -2, 18), Blocks.DIAMOND_ORE.defaultBlockState());
				check(explores(p, "ore_trail", 3, "base:Ember", "command:Guide", "intention:Insight"), "a trail is cast");
			});
			context.waitTicks(40);
			server.runOnServer(s -> {
				List<BlockPos> grown = lichens(player(s).serverLevel());
				check(grown.size() >= 12 && grown.stream().anyMatch(at -> at.getZ() - room.getZ() >= 15), "it runs down the tunnel to the diamond, past the coal (" + grown.size() + " spots)");
				check(grown.stream().allMatch(at -> player(s).serverLevel().getBlockState(at).getValue(MageLichenBlock.HUE) == 2), "in ember's orange");
			});
			context.runOnClient(c -> c.player.setYRot(-15));
			context.waitTicks(120);
			context.takeScreenshot("lichen-trail");

			// ---------------------------------------------------------------- digging to ore
			server.runOnServer(s -> {
				ServerPlayer p = fresh(s);
				ServerLevel level = p.serverLevel();
				level.setBlockAndUpdate(room.offset(1, 0, 16), Blocks.IRON_ORE.defaultBlockState());
				check(explores(p, "delve", 2, "base:Earth", "command:Pierce"), "a level tunnel is cast");
			});
			context.waitTicks(80);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel level = p.serverLevel();
				check(level.getBlockState(room.offset(0, 0, 15)).isAir() && level.getBlockState(room.offset(0, 0, 18)).is(Blocks.STONE), "it digs to the ore and stops");
				check(level.getBlockState(room.offset(1, 0, 16)).is(Blocks.IRON_ORE), "and leaves the ore standing");
				p = fresh(s);
				p.setXRot(60);
				level.setBlockAndUpdate(room.offset(0, -6, 9), Blocks.GOLD_ORE.defaultBlockState());
				check(explores(p, "delve", 2, "base:Earth", "command:Descend"), "a stair down is cast");
			});
			context.waitTicks(80);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel level = p.serverLevel();
				check(level.getBlockState(room.offset(0, -5, 5)).isAir() && level.getBlockState(room.offset(0, -6, 5)).is(Blocks.STONE), "it goes down a step at a time");
				check(!level.getBlockState(room.offset(0, -9, 9)).isAir(), "and stops by the gold");
				p = fresh(s);
				level.setBlockAndUpdate(room.offset(0, 0, 8), Blocks.LAVA.defaultBlockState());
				explores(p, "delve", 2, "base:Earth", "command:Pierce");
			});
			context.waitTicks(60);
			server.runOnServer(s -> check(player(s).serverLevel().getBlockState(room.offset(0, 0, 7)).is(Blocks.STONE) && player(s).serverLevel().getBlockState(room.offset(0, 0, 8)).is(Blocks.LAVA), "it stops short of lava"));

			// ---------------------------------------------------------------- ore out of the rock
			server.runOnServer(s -> {
				ServerPlayer p = fresh(s);
				ServerLevel level = p.serverLevel();
				for (int i = 0; i < 4; i++) level.setBlockAndUpdate(room.offset(-1 + i, -2, 0), Blocks.IRON_ORE.defaultBlockState());
				level.setBlockAndUpdate(room.offset(0, -2, 2), Blocks.DIAMOND_ORE.defaultBlockState());
				check(explores(p, "extract", 3, "base:Magnetism", "command:Attract"), "ore is drawn out");
				int iron = count(p, Items.IRON_INGOT), gems = count(p, Items.DIAMOND);
				check(iron >= 4 && count(p, Items.RAW_IRON) == 0, "the iron comes smelted (" + iron + " ingots from 4 ores)");
				check(gems >= 1, "the diamond comes as it is (" + gems + ")");
				check(level.getBlockState(room.offset(0, -2, 0)).is(Blocks.STONE), "and stone closes over the hole");
				level.setBlockAndUpdate(room.offset(0, -2, 0), Blocks.DIAMOND_ORE.defaultBlockState());
				check(!explores(p, "extract", 1, "base:Magnetism", "command:Attract") && level.getBlockState(room.offset(0, -2, 0)).is(Blocks.DIAMOND_ORE), "a weak spell cannot draw diamond");
				int before = 0;
				for (int i = 0; i < 40; i++) {
					level.setBlockAndUpdate(room.offset(0, -2, 2), Blocks.IRON_ORE.defaultBlockState());
					explores(p, "extract", 5, "base:Magnetism", "command:Attract");
					level.setBlockAndUpdate(room.offset(0, -2, 0), Blocks.STONE.defaultBlockState());
				}
				int more = count(p, Items.IRON_INGOT) - iron - before;
				check(more > 55, "fortune gives more than one each (" + more + " from 40)");
			});
			server.runOnServer(s -> {
				ServerPlayer p = fresh(s);
				ServerLevel level = p.serverLevel();
				check(explores(p, "bounty", 5, "base:Metal", "command:Enhance"), "a bounty is cast");
				p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
				for (int i = 0; i < 40; i++) {
					level.setBlockAndUpdate(room.offset(0, 0, 2), Blocks.IRON_ORE.defaultBlockState());
					p.gameMode.destroyBlock(room.offset(0, 0, 2));
				}
				int raw = count(p, Items.RAW_IRON);
				check(raw > 55 && raw <= 80, "and ore mined by hand often gives double (" + raw + " from 40)");
				for (int i = 0; i < 10; i++) {
					level.setBlockAndUpdate(room.offset(0, 0, 2), Blocks.ANCIENT_DEBRIS.defaultBlockState());
					p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.NETHERITE_PICKAXE));
					p.gameMode.destroyBlock(room.offset(0, 0, 2));
				}
				check(count(p, Items.ANCIENT_DEBRIS) == 10, "but debris, which can be placed again, never doubles (" + count(p, Items.ANCIENT_DEBRIS) + ")");
			});

			// ---------------------------------------------------------------- a tree
			server.runOnServer(s -> {
				ServerPlayer p = fresh(s);
				ServerLevel level = p.serverLevel();
				for (int y = 0; y < 3; y++) level.setBlockAndUpdate(room.offset(0, y, 3), Blocks.OAK_LOG.defaultBlockState());
				check(!explores(p, "fell", 2, "base:Wood", "command:Sever") && level.getBlockState(room.offset(0, 0, 3)).is(Blocks.OAK_LOG), "a post without leaves is left alone");
				level.setBlockAndUpdate(room.offset(1, 2, 3), Blocks.OAK_LEAVES.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, false));
				check(explores(p, "fell", 2, "base:Wood", "command:Sever") && count(p, Items.OAK_LOG) == 3 && level.getBlockState(room.offset(0, 2, 3)).isAir(), "a tree comes down whole (" + count(p, Items.OAK_LOG) + " logs)");
				for (String t : new String[]{"lichen", "ore_trail", "delve", "extract", "bounty", "fell", "charm"}) System.out.println("[lodes] " + t + ": " + ExploreEffects.account(spell("exploration", t, 3, "base:Light", "command:Cover", "attribute:Blue")));
			});

			// ---------------------------------------------------------------- charms on monsters
			server.runOnServer(s -> {
				ServerPlayer p = fresh(s);
				mob(p, EntityType.HUSK, 0, 3);
				mob(p, EntityType.HUSK, 2, 3);
				MOBS.get(1).setNoAi(true);
				lookAt(p, MOBS.get(0));
				check(explores(p, "charm", 5, "base:Charm", "command:Enthrall"), "a charm is cast on one of two husks");
			});
			context.waitTicks(100);
			server.runOnServer(s -> check(MOBS.get(1).getHealth() < MOBS.get(1).getMaxHealth() || !MOBS.get(1).isAlive(), "the charmed husk strikes the other (" + MOBS.get(1).getHealth() + ")"));
			server.runOnServer(s -> {
				ServerPlayer p = fresh(s);
				p.setHealth(p.getMaxHealth());
				for (int i = 0; i < 4; i++) mob(p, EntityType.HUSK, i - 1.5, 3);
				Spell all = spell("defense", "enthrall", 5, "base:Charm", "command:Enthrall", "intention:Warding");
				all.target = "others";
				all.code.type = "shield";
				all.code.primaryValue = 20;
				check(Defenses.cast(cast(p, all), 3), "a defense that enthralls is cast on a group");
				check(MOBS.stream().allMatch(m -> MobControl.held(m, "charm")), "all four are charmed");
				System.out.println("[lodes] enthrall: " + Mechanics.account(all));
			});
			context.waitTicks(100);
			server.runOnServer(s -> {
				long hurt = MOBS.stream().filter(m -> m.getHealth() < m.getMaxHealth()).count();
				check(hurt >= 2, "and fight each other (" + hurt + " of 4 hurt)");
				check(player(s).getHealth() == player(s).getMaxHealth(), "and not you");
			});
			server.runOnServer(s -> {
				ServerPlayer p = fresh(s);
				for (int i = 0; i < 3; i++) mob(p, EntityType.HUSK, i - 1, 3);
				Spell all = spell("defense", "daze", 5, "base:Dreams", "command:Confuse", "intention:Warding");
				all.code.type = "shield";
				all.code.primaryValue = 20;
				check(Defenses.cast(cast(p, all), 3) && MOBS.stream().allMatch(m -> MobControl.held(m, "confusion")), "a daze confuses the group");
			});
			context.waitTicks(80);
			server.runOnServer(s -> check(MOBS.stream().anyMatch(m -> m.getHealth() < m.getMaxHealth()), "and they strike at each other"));

			// ---------------------------------------------------------------- charms on villagers and animals
			server.runOnServer(s -> {
				ServerPlayer p = fresh(s);
				trader = mob(p, EntityType.VILLAGER, 0, 2);
				trader.setNoAi(true);
				trader.setVillagerData(trader.getVillagerData().setProfession(VillagerProfession.FARMER).setLevel(1));
				trader.getOffers().clear();
				trader.getOffers().add(new net.minecraft.world.item.trading.MerchantOffer(new net.minecraft.world.item.trading.ItemCost(Items.EMERALD, 20), new ItemStack(Items.BREAD), 10, 1, 0.05f));
				full = price(p);
				lookAt(p, trader);
				check(explores(p, "charm", 3, "base:Charm", "command:Enthrall"), "a charm is cast on a villager");
				int cheap = price(p);
				check(full == 20 && cheap == 14, "its prices drop (" + full + " to " + cheap + ")");
				check(!explores(p, "charm", 3, "base:Charm", "command:Enthrall"), "it cannot be charmed twice over");
				p.serverLevel().getServer().getWorldData().overworldData().setGameTime(p.serverLevel().getGameTime() + 3700);
				int dear = price(p);
				check(dear == 26, "once it wears off they rise (" + dear + ")");
				check(!explores(p, "charm", 3, "base:Charm", "command:Enthrall"), "and it will not be charmed while annoyed");
				var saved = new net.minecraft.nbt.CompoundTag();
				trader.saveWithoutId(saved);
				check(saved.toString().contains("omnispell:deals"), "it remembers across a reload");
				p.serverLevel().getServer().getWorldData().overworldData().setGameTime(p.serverLevel().getGameTime() + 12100);
				check(price(p) == 20, "in time it forgives (" + price(p) + ")");
			});
			server.runOnServer(s -> {
				ServerPlayer p = fresh(s);
				var wolf = mob(p, EntityType.WOLF, 0, 2);
				lookAt(p, wolf);
				check(explores(p, "charm", 3, "base:Charm", "command:Enthrall") && wolf.isOwnedBy(p), "a wild wolf is tamed");
				wolf.discard();
				var horse = mob(p, EntityType.HORSE, 0, 2);
				lookAt(p, horse);
				check(explores(p, "charm", 3, "base:Charm", "command:Enthrall") && horse.isTamed(), "and a horse");
			});

			// ---------------------------------------------------------------- blocks one can see through
			server.runOnServer(s -> {
				ServerPlayer p = fresh(s);
				ServerLevel level = p.serverLevel();
				Block[] clear = {OmniItems.HARDENED_AIR, OmniItems.UNMADE_STONE, OmniItems.UNMADE_LAVA, OmniItems.UNMADE_WATER};
				for (int i = 0; i < 4; i++) for (int y = 0; y < 3; y++) level.setBlockAndUpdate(room.offset(3 - 2 * i, y, 2), clear[i].defaultBlockState());
				for (int x = -4; x <= 4; x++) for (int y = 0; y < 4; y++) level.setBlockAndUpdate(room.offset(x, y, 4), (Math.floorMod(x + y, 2) == 0 ? Blocks.SEA_LANTERN : Blocks.GOLD_BLOCK).defaultBlockState());
				p.teleportTo(level, room.getX() + 0.5, room.getY(), room.getZ() - 2.5, 0f, 0f);
			});
			context.waitTicks(150);
			context.takeScreenshot("see-through");
			boolean layers = context.computeOnClient(c -> net.minecraft.client.renderer.ItemBlockRenderTypes.getChunkRenderType(OmniItems.UNMADE_STONE.defaultBlockState()) == net.minecraft.client.renderer.RenderType.translucent()
					&& net.minecraft.client.renderer.ItemBlockRenderTypes.getChunkRenderType(OmniItems.HARDENED_AIR.defaultBlockState()) == net.minecraft.client.renderer.RenderType.translucent());
			check(layers, "hardened air and unmade blocks are drawn see-through");
			if (!WRONG.isEmpty()) throw new AssertionError("FAILED: " + String.join(" | ", WRONG));
		}
	}

}
