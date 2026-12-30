package justfatlard.block_tip.gametest;

import justfatlard.block_tip.Sighted;
import justfatlard.block_tip.api.BlockTipApi;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.cow.Cow;

import java.util.List;

/** Two mods with a line each about one creature are both on its card, and a baby held by a golden dandelion says it won't grow. */
public final class CreaturesSayAllOfIt implements FabricClientGameTest {
	private static final String TAG = "creatures_say_all_of_it";

	static {
		BlockTipApi.describeEntity((entity, player) -> entity.entityTags().contains(TAG) ? "Waiting for you" : null);
		BlockTipApi.describeEntity((entity, player) -> entity.entityTags().contains(TAG) ? "Likes hay" : null);
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full()) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			for (boolean held : new boolean[] {false, true}) {
				Cow calf = server.computeOnServer(s -> {
					ServerPlayer player = connection.getServerPlayer();
					BlockPos at = player.blockPosition().east(2);
					Cow cow = EntityTypes.COW.create(s.overworld(), EntitySpawnReason.COMMAND);
					cow.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
					cow.setNoAi(true);
					cow.setBaby(true);
					cow.setAgeLocked(held);
					cow.addTag(TAG);
					s.overworld().addFreshEntity(cow);
					player.lookAt(EntityAnchorArgument.Anchor.EYES, cow.getBoundingBox().getCenter());
					return cow;
				});
				context.waitTicks(10);
				context.takeScreenshot("block-tip-calf-" + (held ? "held" : "growing"));
				server.runOnServer(s -> {
					Sighted card = Sighted.inFrontOf(connection.getServerPlayer());
					List<String> lines = card.details().stream().map(BlockTipApi.Tip::line).toList();
					check(lines.contains("Waiting for you") && lines.contains("Likes hay"), "two mods spoke of the calf, and its card says " + lines);
					check(lines.contains("Won't grow") == held, "a calf " + (held ? "held by a dandelion" : "still growing") + " says " + lines);
					calf.discard();
				});
				context.waitTicks(3);
			}
			System.out.println("[block-tip-test] creatures say all of it passed");
		}
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
