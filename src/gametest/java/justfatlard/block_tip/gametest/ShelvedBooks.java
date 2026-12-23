package justfatlard.block_tip.gametest;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import justfatlard.block_tip.Sighted;
import justfatlard.block_tip.TipHud;
import justfatlard.block_tip.api.BlockTipApi;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * A chiseled bookshelf names the book under the crosshair and no other, and leaves an empty slot
 * and the shelf's other faces to the shelf's own line.
 */
public final class ShelvedBooks implements FabricClientGameTest {
	private static final String BOOKS = """
		{Items:[\
		{Slot:0b,id:"minecraft:enchanted_book",count:1,components:{"minecraft:stored_enchantments":{"minecraft:mending":1}}},\
		{Slot:1b,id:"minecraft:written_book",count:1,components:{"minecraft:written_book_content":{title:"Tides",author:"Marlow",pages:[]}}},\
		{Slot:3b,id:"minecraft:book",count:1},\
		{Slot:4b,id:"minecraft:enchanted_book",count:1,components:{"minecraft:custom_name":"Rod","minecraft:stored_enchantments":{"minecraft:lure":3}}},\
		{Slot:5b,id:"minecraft:enchanted_book",count:1,components:{"minecraft:stored_enchantments":{\
		"minecraft:blast_protection":4,"minecraft:fire_protection":4,"minecraft:projectile_protection":4,"minecraft:feather_falling":4,"minecraft:unbreaking":3}}}\
		]}""";

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full()) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			BlockPos shelf = server.computeOnServer(s -> connection.getServerPlayer().blockPosition().offset(0, 1, -2));
			server.runCommand("fill %d %d %d %d %d %d air".formatted(shelf.getX() - 3, shelf.getY() - 1, shelf.getZ() - 3,
				shelf.getX() + 3, shelf.getY() + 3, shelf.getZ() + 4));
			server.runCommand("setblock %d %d %d minecraft:chiseled_bookshelf[facing=south,slot_0_occupied=true,slot_1_occupied=true,slot_3_occupied=true,slot_4_occupied=true,slot_5_occupied=true]%s"
				.formatted(shelf.getX(), shelf.getY(), shelf.getZ(), BOOKS));
			server.runCommand("item replace entity @a weapon.mainhand with air");

			// Seen from the front: slots run left to right, the top row first.
			says(context, server, connection, shelf, 0, 0, "Mending");
			says(context, server, connection, shelf, 1, 0, "Tides by Marlow");
			saysOnlyTheShelf(context, server, connection, shelf, new Vec3(shelf.getX() + 5 / 6.0, shelf.getY() + 0.75, shelf.getZ() + 1), 0, 2);
			says(context, server, connection, shelf, 0, 1, "Book");
			says(context, server, connection, shelf, 1, 1, "Rod: Lure III");

			String crowded = look(context, server, connection, shelf, slot(shelf, 2, 1), 0, 2).getFirst();
			check(crowded.matches("\\S.*(I|V)( \\+[1-4])"), "five enchantments did not end in how many were left out: " + crowded);
			context.takeScreenshot(TestScreenshotOptions.of("shelved-book"));

			saysOnlyTheShelf(context, server, connection, shelf, Vec3.atCenterOf(shelf).add(0.5, 0.25, 0), 2, 0);
			System.out.println("[block-tip-test] shelved books passed: " + crowded);
		}
	}

	private static Vec3 slot(BlockPos shelf, int column, int row) {
		return new Vec3(shelf.getX() + (column * 2 + 1) / 6.0, shelf.getY() + (row == 0 ? 0.75 : 0.25), shelf.getZ() + 1);
	}

	private static void says(ClientGameTestContext context, TestServerContext server, TestServerConnection connection,
			BlockPos shelf, int column, int row, String expected) {
		List<String> lines = look(context, server, connection, shelf, slot(shelf, column, row), 0, 2);
		check(lines.getFirst().equals(expected), "column " + column + " row " + row + " said " + lines + ", not " + expected);
	}

	private static void saysOnlyTheShelf(ClientGameTestContext context, TestServerContext server, TestServerConnection connection,
			BlockPos shelf, Vec3 at, double east, double south) {
		List<String> lines = look(context, server, connection, shelf, at, east, south);
		check(lines.getFirst().equals("75% full"), "no book there, yet it said " + lines);
	}

	/** The card's lines after standing off from the shelf that far and looking at that spot on it. */
	private static List<String> look(ClientGameTestContext context, TestServerContext server, TestServerConnection connection,
			BlockPos shelf, Vec3 at, double east, double south) {
		server.runOnServer(s -> {
			ServerPlayer player = connection.getServerPlayer();
			player.teleportTo(s.overworld(), shelf.getX() + 0.5 + east, shelf.getY() - 1, shelf.getZ() + 0.5 + south, Set.of(), 180, 0, true);
			player.lookAt(EntityAnchorArgument.Anchor.EYES, at);
		});
		context.waitTicks(12);
		UUID id = server.computeOnServer(s -> connection.getServerPlayer().getUUID());
		Sighted card = TipHud.showing(id);
		check(card != null && card.blockId().equals("minecraft:chiseled_bookshelf"), "the shelf was not in view: " + card);
		return card.details().stream().map(BlockTipApi.Tip::line).toList();
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
