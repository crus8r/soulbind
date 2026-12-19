package net.fabricmc.fabric.api.client.gametest.v1;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

/**
 * Omnispell's stand-in for Fabric's client game test API, which only exists for newer versions.
 * Tests written against that API run here unchanged; see com.omnispell.test.shim.Runner.
 */
public interface FabricClientGameTest {
	void runTest(ClientGameTestContext context);
}
