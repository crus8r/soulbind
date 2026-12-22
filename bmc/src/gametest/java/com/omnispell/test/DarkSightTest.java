package com.omnispell.test;

import com.mojang.blaze3d.platform.NativeImage;
import com.omnispell.client.ClientSettings;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;

/** Dark sight lights a pitch-dark room a little on Low and more on High, with shaders or without. */
public class DarkSightTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		float was = ClientSettings.get().darkSight;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			var server = world.getServer();
			server.runCommand("time set midnight");
			server.runOnServer(s -> {
				ServerPlayer p = s.getPlayerList().getPlayers().get(0);
				ServerLevel l = p.serverLevel();
				BlockPos o = p.blockPosition();
				for (BlockPos b : BlockPos.betweenClosed(o.offset(-6, -1, -6), o.offset(6, 5, 6))) {
					boolean shell = Math.abs(b.getX() - o.getX()) == 6 || Math.abs(b.getZ() - o.getZ()) == 6 || b.getY() == o.getY() - 1 || b.getY() == o.getY() + 5;
					l.setBlockAndUpdate(b, (shell ? Blocks.STONE_BRICKS : Blocks.AIR).defaultBlockState());
				}
				l.setBlockAndUpdate(o.offset(1, 0, -4), Blocks.BIRCH_PLANKS.defaultBlockState());
				p.teleportTo(l, o.getX() + 0.5, o.getY(), o.getZ() + 0.5, 180f, 10f);
			});
			context.waitTicks(60);
			double off = seen(context, 0f, "off"), low = seen(context, 0.3f, "low"), high = seen(context, 0.6f, "high");
			String all = String.format("off %.1f, low %.1f, high %.1f of 255", off, low, high);
			check(low > off + 4, "Dark sight on Low lights a dark room (" + all + ")");
			check(high > low + 4, "and High lights it more (" + all + ")");
		} finally {
			context.runOnClient(c -> ClientSettings.get().darkSight = was);
		}
	}

	/** How bright the middle of the view is. */
	private static double seen(ClientGameTestContext context, float sight, String name) {
		context.runOnClient(c -> ClientSettings.get().darkSight = sight);
		context.waitTicks(60); // a shader's exposure takes a moment to settle
		context.takeScreenshot("dark-sight-" + name);
		return context.computeOnClient(c -> {
			try (NativeImage im = Screenshot.takeScreenshot(c.getMainRenderTarget())) {
				long sum = 0;
				int n = 0;
				for (int y = im.getHeight() / 4; y < im.getHeight() * 6 / 10; y += 3) for (int x = im.getWidth() / 4; x < im.getWidth() * 6 / 10; x += 3) {
					int p = im.getPixelRGBA(x, y);
					sum += (p >> 16 & 255) + (p >> 8 & 255) + (p & 255);
					n += 3;
				}
				return sum / (double) n;
			}
		});
	}

	private static void check(boolean ok, String what) {
		System.out.println("[omnispell-test] " + (ok ? "ok: " : "FAILED: ") + what);
		if (!ok) throw new AssertionError("FAILED: " + what);
	}
}
