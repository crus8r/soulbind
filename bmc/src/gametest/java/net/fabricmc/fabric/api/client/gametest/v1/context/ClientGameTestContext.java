package net.fabricmc.fabric.api.client.gametest.v1.context;

import com.omnispell.test.shim.Threads;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.contents.TranslatableContents;

import java.util.function.Consumer;
import java.util.function.Function;

/** What a client game test works with: the client's thread, its input, screenshots and new worlds. */
public final class ClientGameTestContext {
	private final TestInput input = new TestInput();

	public void waitTick() {
		Threads.waitTicks(1);
	}

	public void waitTicks(int ticks) {
		Threads.waitTicks(ticks);
	}

	public void runOnClient(Consumer<Minecraft> action) {
		Threads.runOnClient(action);
	}

	public <T> T computeOnClient(Function<Minecraft, T> action) {
		return Threads.computeOnClient(action);
	}

	public TestInput getInput() {
		return input;
	}

	public TestWorldBuilder worldBuilder() {
		return new TestWorldBuilder();
	}

	/** Saves the next drawn frame as screenshots/<name>.png in the run folder. */
	public void takeScreenshot(String name) {
		waitTick();
		Threads.runOnClient(c -> Screenshot.grab(c.gameDirectory, name + ".png", c.getMainRenderTarget(), message -> {
		}));
	}

	public void waitForScreen(Class<? extends Screen> type) {
		Threads.waitUntilClient(c -> type == null ? c.screen == null : type.isInstance(c.screen), 20 * 60);
	}

	/** Presses the button on the open screen whose label is the given translation key. */
	public void clickScreenButton(String translationKey) {
		Threads.runOnClient(c -> {
			if (c.screen == null) throw new AssertionError("No screen is open to press " + translationKey);
			for (GuiEventListener child : c.screen.children()) {
				if (child instanceof AbstractButton button && button.getMessage().getContents() instanceof TranslatableContents t
						&& t.getKey().equals(translationKey)) {
					if (!button.active) throw new AssertionError("The button " + translationKey + " is not active yet");
					button.onPress();
					return;
				}
			}
			throw new AssertionError("No button " + translationKey + " on " + c.screen.getClass().getSimpleName());
		});
	}
}
