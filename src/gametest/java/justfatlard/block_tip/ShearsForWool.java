package justfatlard.block_tip;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * Every wool, its slabs and its stairs say shears would be quicker, and say nothing once shears are
 * in hand; what has a tool of its own still names that, and a block nothing is quick on names none.
 */
public final class ShearsForWool implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		List<String> wrong = new ArrayList<>();
		Smoke.run(context, "block-tip", session -> session.onServer(server -> {
			ServerPlayer player = session.player();
			ServerLevel level = player.level();
			BlockPos at = player.blockPosition().above(4);
			int wools = 0;
			for (Block block : BuiltInRegistries.BLOCK) {
				var state = block.defaultBlockState();
				if (!state.is(BlockTags.WOOL) && !state.is(BlockTags.WOOL_SLABS) && !state.is(BlockTags.WOOL_STAIRS)) continue;
				wools++;
				expect(wrong, player, level, at, block, ItemStack.EMPTY, "minecraft:shears");
				expect(wrong, player, level, at, block, new ItemStack(Items.SHEARS), "");
			}
			if (wools < 48) wrong.add("only " + wools + " wool blocks were looked at");
			Map.of(Blocks.OAK_PLANKS, "minecraft:wooden_axe", Blocks.DIRT, "minecraft:wooden_shovel", Blocks.STONE, "minecraft:wooden_pickaxe",
				Blocks.GLOWSTONE, "").forEach((block, tool) -> expect(wrong, player, level, at, block, ItemStack.EMPTY, tool));
			level.setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
		}));
		if (!wrong.isEmpty()) throw new AssertionError(String.join("; ", wrong));
	}

	private static void expect(List<String> wrong, ServerPlayer player, ServerLevel level, BlockPos at, Block block, ItemStack held, String tool) {
		level.setBlock(at, block.defaultBlockState(), 18);
		player.setItemInHand(InteractionHand.MAIN_HAND, held);
		String said = Advice.on(player, level, at, level.getBlockState(at)).toolItem();
		if (!said.equals(tool)) wrong.add(block + " with " + held + " in hand says '" + said + "', not '" + tool + "'");
	}
}
