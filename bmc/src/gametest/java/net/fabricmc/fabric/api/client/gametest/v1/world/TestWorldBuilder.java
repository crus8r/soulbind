package net.fabricmc.fabric.api.client.gametest.v1.world;

import com.omnispell.test.shim.Worlds;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

/** Makes a new singleplayer world. With consistent settings (the default) it is the same every run, as Fabric's is. */
public final class TestWorldBuilder {
	private boolean consistent = true;

	public TestWorldBuilder setUseConsistentSettings(boolean consistent) {
		this.consistent = consistent;
		return this;
	}

	public TestSingleplayerContext create() {
		return Worlds.create(consistent);
	}
}
