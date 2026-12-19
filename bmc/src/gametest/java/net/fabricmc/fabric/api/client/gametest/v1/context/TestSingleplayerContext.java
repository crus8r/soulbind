package net.fabricmc.fabric.api.client.gametest.v1.context;

import com.omnispell.test.shim.Threads;
import net.minecraft.client.gui.screens.TitleScreen;

/** A singleplayer world the test has opened; closing it leaves to the title screen. */
public final class TestSingleplayerContext implements AutoCloseable {
	private final TestServerContext server;

	public TestSingleplayerContext(TestServerContext server) {
		this.server = server;
	}

	public TestServerContext getServer() {
		return server;
	}

	@Override
	public void close() {
		Threads.runOnClient(c -> {
			if (c.level != null) c.level.disconnect();
			c.disconnect(new net.minecraft.client.gui.screens.GenericMessageScreen(net.minecraft.network.chat.Component.literal("Leaving the test world")));
			c.setScreen(new TitleScreen());
		});
		Threads.waitUntilClient(c -> c.level == null && c.getSingleplayerServer() == null, 20 * 120);
	}
}
