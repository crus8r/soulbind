package com.omnispell.test.shim;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.EntrypointContainer;
import net.minecraft.client.gui.screens.TitleScreen;

/**
 * Runs the client game tests on 1.21.1, which has no Fabric client game test API: when the game is started
 * with -Domnispell.gametest=true it waits for the title screen, runs every "fabric-client-gametest" entrypoint
 * on a test thread, then quits with exit code 0 if they all passed and 1 if any failed.
 */
public final class Runner implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		if (!Boolean.getBoolean("omnispell.gametest")) return;
		// Each run starts from what a new player has: no Oracle replies kept from an earlier run.
		java.nio.file.Path kept = FabricLoader.getInstance().getConfigDir().resolve("omnispell").resolve("oracle");
		if (java.nio.file.Files.exists(kept)) {
			try (var walk = java.nio.file.Files.walk(kept)) {
				walk.sorted(java.util.Comparator.reverseOrder()).forEach(path -> path.toFile().delete());
			} catch (java.io.IOException e) {
				throw new java.io.UncheckedIOException(e);
			}
		}
		Threads.register();
		ClientLifecycleEvents.CLIENT_STARTED.register(client -> {
			client.options.onboardAccessibility = false;
			client.options.pauseOnLostFocus = false;
			client.options.skipMultiplayerWarning = true;
			client.options.joinedFirstServer = true;
			client.options.tutorialStep = net.minecraft.client.tutorial.TutorialSteps.NONE;
			client.getToasts().clear();
			// Keep drawing light: with a big pack and no graphics card a frame can take half a second.
			client.options.renderDistance().set(8); // also the test server's view distance: the tests teleport up to ~90 blocks
			client.options.simulationDistance().set(8);
			client.options.graphicsMode().set(net.minecraft.client.GraphicsStatus.FAST);
			client.options.particles().set(net.minecraft.client.ParticleStatus.MINIMAL);
			client.options.entityShadows().set(false);
			client.options.cloudStatus().set(net.minecraft.client.CloudStatus.OFF);
			Thread thread = new Thread(Runner::runAll, "Omnispell client game tests");
			thread.setDaemon(true);
			thread.start();
		});
	}

	private static void runAll() {
		int failed = 0;
		try {
			Threads.waitUntilClient(c -> {
				if (c.screen != null && !(c.screen instanceof TitleScreen) && c.getOverlay() == null && c.level == null
						&& c.screen.getClass().getSimpleName().contains("Onboarding")) c.setScreen(new TitleScreen());
				return c.screen instanceof TitleScreen && c.getOverlay() == null;
			}, 20 * 600);
			ClientGameTestContext context = new ClientGameTestContext();
			for (EntrypointContainer<FabricClientGameTest> test : FabricLoader.getInstance().getEntrypointContainers("fabric-client-gametest", FabricClientGameTest.class)) {
				String name = test.getEntrypoint().getClass().getName();
				String only = System.getProperty("omnispell.gametest.only");
				if (only != null && java.util.Arrays.stream(only.split(",")).noneMatch(name::contains)) continue; // one or more, with commas between
				System.out.println("[Omnispell test] Running " + name);
				try {
					test.getEntrypoint().runTest(context);
					System.out.println("[Omnispell test] Passed " + name);
				} catch (Throwable t) {
					failed++;
					System.out.println("[Omnispell test] FAILED " + name);
					t.printStackTrace(System.out);
					try {
						Threads.runOnClient(c -> {
							if (c.level != null) c.level.disconnect();
							c.disconnect();
						});
					} catch (Throwable ignored) {
					}
				}
			}
		} catch (Throwable t) {
			failed++;
			System.out.println("[Omnispell test] The test runner failed");
			t.printStackTrace(System.out);
		}
		System.out.println(failed == 0 ? "[Omnispell test] All client game tests passed" : "[Omnispell test] " + failed + " client game test(s) failed");
		System.out.flush();
		int code = failed == 0 ? 0 : 1;
		Thread halt = new Thread(() -> {
			try {
				Thread.sleep(30_000);
			} catch (InterruptedException ignored) {
			}
			Runtime.getRuntime().halt(code);
		});
		halt.setDaemon(true);
		halt.start();
		System.exit(code);
	}
}
