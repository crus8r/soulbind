package net.fabricmc.fabric.api.client.gametest.v1;

import com.omnispell.test.shim.Threads;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

import java.util.function.Function;

/** Presses keys and the mouse as a player would. */
public final class TestInput {
	private double cursorX, cursorY;

	private static KeyMapping of(Function<Options, KeyMapping> pick) {
		return Threads.computeOnClient(c -> pick.apply(c.options));
	}

	public void holdKey(Function<Options, KeyMapping> pick) {
		holdKey(of(pick));
	}

	public void holdKey(KeyMapping mapping) {
		Threads.runOnClient(c -> mapping.setDown(true));
	}

	public void releaseKey(Function<Options, KeyMapping> pick) {
		releaseKey(of(pick));
	}

	public void releaseKey(KeyMapping mapping) {
		Threads.runOnClient(c -> mapping.setDown(false));
	}

	public void pressKey(Function<Options, KeyMapping> pick) {
		pressKey(of(pick));
	}

	/** Down for a tick and up again, counted as one press. */
	public void pressKey(KeyMapping mapping) {
		Threads.runOnClient(c -> {
			mapping.setDown(true);
			KeyMapping.click(KeyBindingHelper.getBoundKeyOf(mapping));
		});
		Threads.waitTicks(1);
		Threads.runOnClient(c -> mapping.setDown(false));
	}

	public void lookAt(BlockPos pos) {
		lookAt(Vec3.atCenterOf(pos));
	}

	public void lookAt(Vec3 at) {
		Threads.runOnClient(c -> {
			if (c.player != null) c.player.lookAt(EntityAnchorArgument.Anchor.EYES, at);
		});
	}

	/** Where the cursor is, in window pixels. */
	public void setCursorPos(double x, double y) {
		cursorX = x;
		cursorY = y;
	}

	/** A click of a mouse button: on the open screen where the cursor is, or in the world (attack / use). */
	public void pressMouse(int button) {
		if (Threads.computeOnClient(c -> c.screen != null)) Threads.waitScreenFrames(2);
		Threads.runOnClient(c -> {
			if (c.screen != null) {
				double scale = c.getWindow().getGuiScale();
				c.screen.mouseClicked(cursorX / scale, cursorY / scale, button);
				c.screen.mouseReleased(cursorX / scale, cursorY / scale, button);
				return;
			}
			KeyMapping mapping = button == 0 ? c.options.keyAttack : c.options.keyUse;
			KeyMapping.click(KeyBindingHelper.getBoundKeyOf(mapping));
		});
	}

	static Minecraft client() {
		return Minecraft.getInstance();
	}
}
