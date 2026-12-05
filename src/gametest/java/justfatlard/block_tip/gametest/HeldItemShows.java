package justfatlard.block_tip.gametest;

import java.util.UUID;
import justfatlard.block_tip.Sighted;
import justfatlard.block_tip.TipHud;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

/**
 * Switching to an item puts it on the card, enchantments and all, for the seconds the player chose;
 * then the card goes back to the look, and with the setting at nothing a switch leaves it alone.
 */
public final class HeldItemShows implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		// A smoke run is the SmokeTest's; this builds a world, so only a full run comes here.
		if (!Smoke.full()) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			UUID player = server.computeOnServer(s -> connection.getServerPlayer().getUUID());
			// Looking at the sky: no card of the look's to confuse with the hand's.
			server.runCommand("execute as @a at @s run tp @s ~ ~ ~ 0 -90");
			server.runCommand("item replace entity @a hotbar.1 with minecraft:diamond_sword[enchantments={\"minecraft:sharpness\":5}]");
			server.runCommand("item replace entity @a hotbar.2 with minecraft:stone");
			server.runCommand("execute as @a run blocktip held 1");
			context.waitTicks(10);
			check(TipHud.showing(player) == null, "a card was up before anything was switched to");

			select(context, 1);
			context.waitTicks(5);
			Sighted sword = TipHud.showing(player);
			check(sword != null && sword.itemId().equals("minecraft:diamond_sword"), "the switch did not name the sword: " + sword);
			check(sword.details().stream().anyMatch(tip -> tip.line().equals("Sharpness V")),
				"the sword's enchantment was not on the card: " + sword.details());

			context.waitTicks(25);
			check(TipHud.showing(player) == null, "the sword stayed on the card past its second: " + TipHud.showing(player));

			server.runCommand("execute as @a run blocktip held off");
			select(context, 2);
			context.waitTicks(10);
			check(TipHud.showing(player) == null, "a switch named the item with the setting off: " + TipHud.showing(player));
			System.out.println("[block-tip-test] held item passed");
		}
	}

	private static void select(ClientGameTestContext context, int slot) {
		context.runOnClient(client -> client.player.getInventory().setSelectedSlot(slot));
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
