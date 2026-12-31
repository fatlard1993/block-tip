package justfatlard.block_tip.gametest;

import justfatlard.block_tip.Sighted;
import justfatlard.block_tip.api.BlockTipApi;
import justfatlard.pandorical.client.component.ItemIconComponent;
import justfatlard.pandorical.client.component.TextComponent;
import justfatlard.pandorical.client.hud.HudManager;
import justfatlard.pandorical.client.hud.HudOverlay;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.item.ItemStack;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

/** Two mods with a line each about one creature are both on its card, and a creature a golden dandelion was used on shows it and says it won't grow. */
public final class CreaturesSayAllOfIt implements FabricClientGameTest {
	private static final String TAG = "creatures_say_all_of_it";
	private static final String KEPT = "kept_young";

	static {
		BlockTipApi.describeEntity((entity, player) -> entity.entityTags().contains(TAG) ? "Waiting for you" : null);
		BlockTipApi.describeEntity((entity, player) -> entity.entityTags().contains(TAG) ? "Shy" : null);
		BlockTipApi.heldYoung(entity -> entity.entityTags().contains(KEPT));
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
					check(lines.contains("Waiting for you") && lines.contains("Shy"), "two mods spoke of the calf, and its card says " + lines);
					check(lines.contains("Won't grow") == held, "a calf " + (held ? "held by a dandelion" : "still growing") + " says " + lines);
					calf.discard();
				});
				context.waitTicks(3);
			}
			saysItInWords(context, server, connection);
			dandelionShows(context, server, connection);
			titlesReadWhole(context, server);
			System.out.println("[block-tip-test] creatures say all of it passed");
		}
	}

	/** What the player reads, on one calf held by a dandelion, let go and held again: the food by its name, and nothing left over from before. */
	private static void saysItInWords(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		Cow calf = server.computeOnServer(s -> {
			ServerPlayer player = connection.getServerPlayer();
			BlockPos at = player.blockPosition().east(2);
			Cow cow = EntityTypes.COW.create(s.overworld(), EntitySpawnReason.COMMAND);
			cow.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
			cow.setNoAi(true);
			cow.setBaby(true);
			s.overworld().addFreshEntity(cow);
			player.lookAt(EntityAnchorArgument.Anchor.EYES, cow.getBoundingBox().getCenter());
			return cow;
		});
		List<String> wrong = new ArrayList<>();
		for (boolean held : new boolean[] {true, false, true}) {
			server.runOnServer(s -> calf.setAgeLocked(held));
			context.waitTicks(20);
			String read = context.computeOnClient(client -> shown("detail"));
			String should = held ? "Wheat \u00B7 Won't grow" : "Wheat";
			context.takeScreenshot("block-tip-calf-words-" + (held ? "held" : "let-go"));
			if (!read.equals(should)) wrong.add((held ? "held" : "let go") + ", its card reads '" + read + "', not '" + should + "'");
		}
		// Held and tagged, it has more to say than there is room for: the wheat is left to its picture.
		server.runOnServer(s -> calf.addTag(TAG));
		context.waitTicks(20);
		String full = context.computeOnClient(client -> shown("detail"));
		if (!full.equals("Won't grow \u00B7 Waiting for you \u00B7 Shy")) wrong.add("with three things to say besides its food, its card reads '" + full + "'");
		context.takeScreenshot("block-tip-calf-full-card");
		server.runOnServer(s -> calf.discard());
		check(wrong.isEmpty(), String.join("; ", wrong));
	}

	/** The dandelion on the picture: a calf's, a tadpole's, which is no animal to the game, and one a mod answers for; gone when it is let go. */
	private static void dandelionShows(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		List<String> wrong = new ArrayList<>();
		for (EntityType<? extends Mob> type : List.of(EntityTypes.COW, EntityTypes.TADPOLE, EntityTypes.ZOMBIE)) {
			for (boolean held : new boolean[] {false, true, false}) {
				String nbt = type == EntityTypes.ZOMBIE ? held ? "Tags:[\"" + KEPT + "\"]" : "" : "Age:-1000,AgeLocked:" + (held ? "1b" : "0b");
				Mob mob = server.computeOnServer(s -> {
					ServerPlayer player = connection.getServerPlayer();
					BlockPos at = player.blockPosition().east(2);
					s.getCommands().performPrefixedCommand(s.createCommandSourceStack().withSuppressedOutput(), "summon " + EntityType.getKey(type)
						+ " " + (at.getX() + 0.5) + " " + at.getY() + " " + (at.getZ() + 0.5) + " {NoAI:1b,NoGravity:1b,Silent:1b" + (nbt.isEmpty() ? "" : "," + nbt) + "}");
					Mob one = s.overworld().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(6), found -> found.getType() == type).getFirst();
					player.lookAt(EntityAnchorArgument.Anchor.EYES, one.getBoundingBox().getCenter());
					return one;
				});
				context.waitTicks(20);
				String what = EntityType.getKey(type).getPath() + (held ? " held" : " not held");
				String icon = context.computeOnClient(client -> drawnItem("held-young")), read = context.computeOnClient(client -> shown("detail"));
				if (!icon.equals(held ? "minecraft:golden_dandelion" : "minecraft:air")) wrong.add(what + " has " + icon + " on its picture");
				if (read.contains("Won't grow") != held) wrong.add(what + " reads '" + read + "'");
				context.takeScreenshot("block-tip-dandelion-" + what.replace(' ', '-'));
				server.runOnServer(s -> mob.discard());
				context.waitTicks(3);
			}
		}
		check(wrong.isEmpty(), String.join("; ", wrong));
	}

	private static String drawnItem(String part) {
		HudOverlay card = HudManager.getActiveOverlays().get("block-tip:tip");
		if (card == null) return "no card";
		try {
			Field stack = ItemIconComponent.class.getDeclaredField("stack");
			stack.setAccessible(true);
			return BuiltInRegistries.ITEM.getKey(((ItemStack) stack.get(card.componentIndex.get(part))).getItem()).toString();
		} catch (ReflectiveOperationException moved) {
			throw new AssertionError(moved);
		}
	}

	/** Names a key alone would not say: one with a blank to fill, one with more after it, one the player's game does not know. */
	private static void titlesReadWhole(ClientGameTestContext context, TestServerContext server) {
		List<String> wrong = new ArrayList<>();
		for (String[] name : new String[][] {
				{"{translate:\"item.minecraft.wheat\"}", "Wheat"},
				{"{translate:\"block.minecraft.player_head.named\",with:[\"Somebody\"]}", "Somebody's Head"},
				{"{translate:\"item.minecraft.wheat\",extra:[\" of the hills\"]}", "Wheat of the hills"},
				{"{translate:\"block-tip.nobody.knows.this\",fallback:\"Stone Giant\"}", "Stone Giant"}}) {
			server.runCommand("item replace entity @a weapon.mainhand with air");
			context.waitTicks(10);
			server.runCommand("item replace entity @a weapon.mainhand with stick[item_name=" + name[0] + "]");
			context.waitTicks(10);
			String read = context.computeOnClient(client -> shown("label"));
			if (!read.equals(name[1])) wrong.add("a title reads '" + read + "', not '" + name[1] + "'");
		}
		server.runCommand("item replace entity @a weapon.mainhand with air");
		check(wrong.isEmpty(), String.join("; ", wrong));
	}

	/** One part of the card as it is drawn on this player's screen: {@code label} its title, {@code detail} the line under it. */
	private static String shown(String part) {
		HudOverlay card = HudManager.getActiveOverlays().get("block-tip:tip");
		if (card == null) return "no card";
		try {
			Field words = TextComponent.class.getDeclaredField("displayText");
			words.setAccessible(true);
			return (String) words.get(card.componentIndex.get(part));
		} catch (ReflectiveOperationException moved) {
			throw new AssertionError(moved);
		}
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
