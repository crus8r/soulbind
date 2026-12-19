package net.fabricmc.fabric.api.client.gametest.v1.context;

import com.omnispell.test.shim.Threads;
import net.minecraft.server.MinecraftServer;

import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

/** The singleplayer world's server, worked on from the test thread. */
public final class TestServerContext {
	private final MinecraftServer server;

	public TestServerContext(MinecraftServer server) {
		this.server = server;
	}

	public void runOnServer(Consumer<MinecraftServer> action) {
		computeOnServer(s -> {
			action.accept(s);
			return null;
		});
	}

	public <T> T computeOnServer(Function<MinecraftServer, T> action) {
		return Threads.onServer(server, action);
	}

	public void runCommand(String command) {
		runOnServer(s -> s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), command));
	}

	/** Waits, a tick at a time, for the server to reach a state; fails after the given number of ticks. */
	public void waitFor(Predicate<MinecraftServer> condition, int timeout) {
		for (int i = 0; i <= timeout; i++) {
			if (computeOnServer(condition::test)) return;
			Threads.waitTicks(1);
		}
		throw new AssertionError("Timed out waiting for a server condition");
	}

	public void waitFor(Predicate<MinecraftServer> condition) {
		waitFor(condition, 10 * 60 * 20);
	}
}
