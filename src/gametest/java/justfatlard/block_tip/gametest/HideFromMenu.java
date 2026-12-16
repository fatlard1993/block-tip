package justfatlard.block_tip.gametest;

import justfatlard.block_tip.TipPreferences;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.client.actions.ActionMenus;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;

/**
 * Hiding a block's tip without typing: the Block Tip menu's Hide button hides the block under the
 * crosshair, Show brings it back, and Hidden opens the page that lists them.
 */
public final class HideFromMenu implements FabricClientGameTest {
	private static final String BLOCK = "minecraft:diamond_block";

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full()) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			server.waitFor(s -> PandoricalApi.isAvailable(connection.getServerPlayer()));
			context.waitTicks(10);

			// A diamond block at eye height two blocks north, and the player facing it.
			server.runOnServer(s -> {
				ServerPlayer player = connection.getServerPlayer();
				BlockPos here = player.blockPosition();
				for (BlockPos pos : BlockPos.betweenClosed(here.offset(-3, 0, -3), here.offset(3, 3, 3))) {
					s.overworld().setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
				}
				s.overworld().setBlockAndUpdate(here.offset(0, 1, -2), Blocks.DIAMOND_BLOCK.defaultBlockState());
				player.teleportTo(s.overworld(), here.getX() + 0.5, here.getY(), here.getZ() + 0.5,
					java.util.Set.of(), 180, 0, true);
			});
			context.waitTicks(10);

			press(context, "Hide");
			context.waitTicks(5);
			check(hidden(server, connection), "the Hide button did not hide the block in view");

			press(context, "Show");
			context.waitTicks(5);
			check(!hidden(server, connection), "the Show button did not bring the block in view back");

			press(context, "Hidden");
			context.waitTicks(10);
			String opened = context.computeOnClient(client -> client.gui.screen() == null ? "nothing"
				: client.gui.screen().getClass().getSimpleName());
			check(!opened.equals("nothing"), "the Hidden button opened no page");
			context.runOnClient(client -> client.gui.setScreen(null));
			context.waitTicks(10);
		}
		context.waitTicks(10);
		System.out.println("[block-tip-test] hide from menu passed");
	}

	/** Pressed as the menu presses it, from the menu the server offered. */
	private static void press(ClientGameTestContext context, String label) {
		context.runOnClient(client -> {
			ActionMenus.Menu menu = ActionMenus.menuById("block-tip:tips");
			if (menu == null) throw new AssertionError("the Block Tip menu did not arrive");
			ActionMenus.Entry button = menu.buttons.stream().filter(entry -> label.equals(entry.label)).findFirst()
				.orElseThrow(() -> new AssertionError("the Block Tip menu has no " + label + " button: "
					+ menu.buttons.stream().map(entry -> entry.label).toList()));
			ActionMenus.run(button);
		});
	}

	private static boolean hidden(TestServerContext server, TestServerConnection connection) {
		return server.computeOnServer(s -> {
			ServerPlayer player = connection.getServerPlayer();
			return TipPreferences.hides(player.level(), player.getUUID(), BLOCK);
		});
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
