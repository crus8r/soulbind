package com.omnispell.test;

import com.omnispell.item.OmniItems;
import com.omnispell.realm.ForestPortalBlock;
import com.omnispell.realm.Realms;
import com.omnispell.waypoint.SummonedWaypointBlock;
import com.omnispell.waypoint.Summoning;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

/** Walking (not teleporting) into the ways between realms: at no moment does the server hold you at your old coordinates in the new realm. */
public class PortalTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			var server = world.getServer();
			server.runCommand("gamemode survival @a");
			context.waitTicks(20);
			BlockPos[] home = new BlockPos[1];
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel l = p.serverLevel();
				home[0] = p.blockPosition();
				BlockPos o = home[0].offset(0, 0, -4);
				for (int a = -1; a <= 2; a++) for (int h = -1; h <= 3; h++) l.setBlockAndUpdate(o.offset(a, h, 0), (a >= 0 && a <= 1 && h >= 0 && h <= 2 ? Blocks.AIR : Blocks.MOSSY_COBBLESTONE).defaultBlockState());
				check(ForestPortalBlock.light(l, o.offset(-1, 1, 0)), "a forest portal is lit to walk into");
				p.teleportTo(l, p.getX(), p.getY(), p.getZ(), 180f, 0f);
			});
			walk(context, server, Realms.FOREST, "the forest portal");
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				boolean near = false;
				for (BlockPos b : BlockPos.betweenClosed(p.blockPosition().offset(-3, -3, -3), p.blockPosition().offset(3, 3, 3))) near |= p.level().getBlockState(b).is(OmniItems.FOREST_PORTAL);
				check(near, "you arrive at the portal on the other side (" + p.position() + ")");
				ServerLevel l = s.overworld();
				BlockPos o = home[0].offset(20, 0, 0);
				for (BlockPos b : BlockPos.betweenClosed(o.offset(-2, 0, -8), o.offset(2, 4, 2))) l.setBlockAndUpdate(b, Blocks.AIR.defaultBlockState());
				int nether = 0;
				for (int i = 1; i < 12 && nether == 0; i++) if (Level.NETHER.equals(Summoning.realmKey(i))) nether = i;
				check(nether > 0, "the Nether is among the realms a summoned waypoint reaches");
				l.setBlockAndUpdate(o.offset(0, -1, -4), OmniItems.SUMMONED_WAYPOINT.defaultBlockState().setValue(SummonedWaypointBlock.REALM, nether));
				p.teleportTo(l, o.getX() + 0.5, o.getY(), o.getZ() + 0.5, 180f, 0f);
			});
			context.waitTicks(40);
			server.runOnServer(s -> player(s).setPortalCooldown(0));
			walk(context, server, Level.NETHER, "an open summoned waypoint");
			// ---- in the End: the egg's waypoint is summoned, chosen from, and takes you out
			BlockPos spot = new BlockPos(100, 80, 100);
			for (String way : new String[] {"a color", "the Overworld"}) {
				server.runOnServer(s -> {
					ServerPlayer p = player(s);
					ServerLevel end = s.getLevel(Level.END);
					for (BlockPos b : BlockPos.betweenClosed(spot.offset(-3, -1, -3), spot.offset(3, -1, 3))) end.setBlockAndUpdate(b, Blocks.END_STONE.defaultBlockState());
					p.teleportTo(end, spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, 0f, 0f);
				});
				context.waitTicks(40);
				server.runOnServer(s -> {
					ServerPlayer p = player(s);
					var data = com.omnispell.player.PlayerStore.get(p);
					int phase = com.omnispell.player.ManaPool.PHASE.ordinal();
					data.summonReady = 0;
					data.mana[phase] = com.omnispell.player.Mana.max(p, com.omnispell.player.ManaPool.PHASE);
					BlockPos at = spot.offset(0, 0, 2);
					Summoning.summon(p, p.serverLevel(), at);
					check(p.serverLevel().getBlockState(at).is(OmniItems.SUMMONED_WAYPOINT), "standing in the End, the egg summons a waypoint");
					String choice;
					if (way.equals("a color")) {
						BlockPos far = home[0].offset(-6, 0, 0);
						s.overworld().setBlockAndUpdate(far, OmniItems.WAYPOINT.defaultBlockState().setValue(com.omnispell.waypoint.WaypointBlock.COLOR, 7));
						com.omnispell.waypoint.Waypoints.place(s.overworld(), far, "end-test-pair", 7, "Way Home");
						choice = "|c|7";
					} else {
						choice = "|r|1";
					}
					Summoning.choose(p, at.getX() + " " + at.getY() + " " + at.getZ() + choice);
					check(p.level().dimension() == Level.OVERWORLD, "and choosing " + way + " on it takes you there from the End (" + p.level().dimension().location() + ")");
				});
				context.waitTicks(40);
				check(server.computeOnServer(s -> player(s).isAlive() && player(s).level().dimension() == Level.OVERWORLD), "safely");
			}
		}
	}

	/** Holds forward until the realm changes, then watches where the server has the player until the world is in. */
	private static void walk(ClientGameTestContext context, TestServerContext server, ResourceKey<Level> to, String what) {
		context.waitTicks(10);
		boolean[] there = {false};
		String[] wrong = {null};
		context.getInput().holdKey(o -> o.keyUp);
		int after = 0;
		for (int t = 0; t < 300 && after < 40; t++) {
			context.waitTick();
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				if (p.level().dimension() != to) return;
				there[0] = true;
				if (p.getY() < -20 && wrong[0] == null) wrong[0] = p.position() + " in " + p.level().getBlockState(p.blockPosition()).getBlock(); // the flat world's own height: nothing is that low there
			});
			if (there[0]) {
				if (after == 0) context.getInput().releaseKey(o -> o.keyUp);
				after++;
			}
		}
		if (!there[0]) context.getInput().releaseKey(o -> o.keyUp);
		check(there[0], "walking into " + what + " takes you through");
		check(wrong[0] == null, "and never leaves you at your old coordinates there (" + wrong[0] + ")");
	}

	private static ServerPlayer player(net.minecraft.server.MinecraftServer s) {
		return s.getPlayerList().getPlayers().get(0);
	}

	private static void check(boolean ok, String what) {
		System.out.println("[omnispell-test] " + (ok ? "ok: " : "FAILED: ") + what);
		if (!ok) throw new AssertionError("FAILED: " + what);
	}
}
