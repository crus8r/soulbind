package com.omnispell.test.shim;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

/** Moving work between the test thread, the client thread and the server thread, and counting client ticks. */
public final class Threads {
	private static final Object LOCK = new Object();
	private static long ticks;
	private static volatile long serverTicks;

	private Threads() {
	}

	/** Work for the server, run at the end of a server tick: outside any queued task, as Fabric's own test harness does. */
	private static final java.util.concurrent.ConcurrentLinkedQueue<Runnable> SERVER_WORK = new java.util.concurrent.ConcurrentLinkedQueue<>();

	/** Frames the open screen has drawn; clicks wait for a fresh one so the screen has laid itself out. */
	public static volatile long screenFrames, hudFrames;

	/** Waits until the open screen has drawn at least {@code count} more frames (a few seconds at most). */
	public static void waitScreenFrames(int count) {
		long until = screenFrames + count;
		long deadline = System.currentTimeMillis() + 10_000;
		while (screenFrames < until && System.currentTimeMillis() < deadline) {
			try {
				Thread.sleep(5);
			} catch (InterruptedException e) {
				throw new RuntimeException(e);
			}
		}
	}

	static void register() {
		net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register((client, screen, w, h) ->
				net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.afterRender(screen).register((s, g, mx, my, d) -> screenFrames++));
		net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback.EVENT.register((g, delta) -> hudFrames++);
		net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(server -> {
			Runnable work;
			while ((work = SERVER_WORK.poll()) != null) work.run();
			synchronized (LOCK) {
				serverTicks++;
				LOCK.notifyAll();
			}
		});
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			synchronized (LOCK) {
				ticks++;
				LOCK.notifyAll();
			}
			keepInStep(client);
		});
	}

	/**
	 * Waits for the client to tick the given number of times and, while a world is open, for its server to tick
	 * as often too: Fabric's own harness keeps the two in step, and the tests count on that.
	 */
	public static void waitTicks(int count) {
		if (Minecraft.getInstance().isSameThread()) throw new IllegalStateException("waitTicks on the client thread");
		synchronized (LOCK) {
			long until = ticks + Math.max(1, count);
			while (ticks < until) {
				try {
					LOCK.wait(1000);
				} catch (InterruptedException e) {
					throw new RuntimeException(e);
				}
			}
		}
	}

	/** How far the server's tick count is ahead of the client's in the open world; Long.MIN_VALUE when none is open. */
	private static long offset = Long.MIN_VALUE;

	/**
	 * Fabric's own harness keeps the client and its server in step, tick for tick, and the tests count on that.
	 * Here the client waits at the end of each tick (a little at most) for its server to have ticked as often.
	 */
	private static void keepInStep(Minecraft client) {
		MinecraftServer server = client.getSingleplayerServer();
		if (server == null || client.level == null || client.player == null || !server.isRunning() || client.isPaused()) {
			offset = Long.MIN_VALUE;
			return;
		}
		synchronized (LOCK) {
			if (offset == Long.MIN_VALUE) offset = serverTicks - ticks;
			long deadline = System.currentTimeMillis() + 5000;
			while (serverTicks - offset < ticks) {
				long left = deadline - System.currentTimeMillis();
				if (left <= 0) {
					offset = serverTicks - ticks; // the server is far behind (or stopped): start counting again from here
					break;
				}
				try {
					LOCK.wait(left);
				} catch (InterruptedException e) {
					throw new RuntimeException(e);
				}
			}
		}
	}

	private static RuntimeException unwrap(Throwable t) {
		while ((t instanceof ExecutionException || t instanceof java.util.concurrent.CompletionException) && t.getCause() != null) t = t.getCause();
		if (t instanceof RuntimeException r) return r;
		if (t instanceof Error e) throw e;
		return new RuntimeException(t);
	}

	public static <T> T computeOnClient(Function<Minecraft, T> action) {
		Minecraft client = Minecraft.getInstance();
		if (client.isSameThread()) return action.apply(client);
		CompletableFuture<T> future = new CompletableFuture<>();
		client.execute(() -> {
			try {
				future.complete(action.apply(client));
			} catch (Throwable t) {
				future.completeExceptionally(t);
			}
		});
		try {
			return future.get();
		} catch (Throwable t) {
			throw unwrap(t);
		}
	}

	public static void runOnClient(Consumer<Minecraft> action) {
		computeOnClient(c -> {
			action.accept(c);
			return null;
		});
	}

	public static <T> T onServer(MinecraftServer server, Function<MinecraftServer, T> action) {
		if (server.isSameThread()) return action.apply(server);
		CompletableFuture<T> future = new CompletableFuture<>();
		Runnable work = () -> {
			if (future.isDone()) return;
			try {
				future.complete(action.apply(server));
			} catch (Throwable t) {
				future.completeExceptionally(t);
			}
		};
		java.util.concurrent.atomic.AtomicBoolean taken = new java.util.concurrent.atomic.AtomicBoolean();
		Runnable once = () -> {
			if (taken.compareAndSet(false, true)) work.run();
		};
		SERVER_WORK.add(once);
		try {
			// A paused game does not tick its server: after a while the work goes in as an ordinary server task instead.
			return future.get(5, java.util.concurrent.TimeUnit.SECONDS);
		} catch (java.util.concurrent.TimeoutException e) {
			server.execute(once);
		} catch (Throwable t) {
			throw unwrap(t);
		}
		try {
			return future.get();
		} catch (Throwable t) {
			throw unwrap(t);
		}
	}

	public static void waitUntilClient(Predicate<Minecraft> condition, int timeout) {
		for (int i = 0; i <= timeout; i++) {
			if (computeOnClient(condition::test)) return;
			if (i % 200 == 199) System.out.println("[Omnispell test] still waiting: " + computeOnClient(c -> "screen="
					+ (c.screen == null ? "none" : c.screen.getClass().getName()) + " player=" + (c.player != null)
					+ " level=" + (c.level != null) + " server=" + (c.getSingleplayerServer() != null)
					+ " overlay=" + c.getOverlay()));
			waitTicks(1);
		}
		throw new AssertionError("Timed out waiting for the client");
	}
}
