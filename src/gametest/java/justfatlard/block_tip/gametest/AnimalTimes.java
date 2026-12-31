package justfatlard.block_tip.gametest;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import justfatlard.block_tip.api.BlockTipApi;
import justfatlard.pandorical.client.component.AbstractComponent;
import justfatlard.pandorical.client.component.TextComponent;
import justfatlard.pandorical.client.hud.HudManager;
import justfatlard.pandorical.client.hud.HudOverlay;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;

/** What an animal's card says and draws as it is ready to breed, in love, waiting to breed again, growing, kept young, and grown. */
public final class AnimalTimes implements FabricClientGameTest {
	private static final int CARD = 212;
	private static final String CHATTY = "animal_times";
	private static final List<String> wrong = new ArrayList<>();

	static {
		BlockTipApi.describeEntity((entity, player) -> entity.entityTags().contains(CHATTY) ? "Following you wherever you go" : null);
	}

	private record Drawn(String words, String item, int heart, int emptyHeart, int bar, String colour) {}

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			wrong.clear();

			see(context, server, connection, "ready", "cow", "Age:0", "Wheat", "minecraft:wheat", 0, 0, 0, 0, null);
			see(context, server, connection, "in-love", "cow", "Age:0,InLove:600", "In love", "", 9, 9, 0, 0, null);
			see(context, server, connection, "waiting", "cow", "Age:5000", "4:(10|0\\d)", "", 0, 9, 34, 38, "#FF4AA3FF");
			see(context, server, connection, "nearly-ready", "cow", "Age:200", "0:(10|0\\d)", "", 0, 9, 204, 212, "#FF4AA3FF");
			see(context, server, connection, "growing", "cow", "Age:-15000", "Grown in 12:(30|2\\d)", "", 0, 0, 78, 81, "#FF5CC23A");
			see(context, server, connection, "kept-young", "cow", "Age:-15000,AgeLocked:1b", "Won't grow", "", 0, 0, 0, 0, null);
			see(context, server, connection, "kept-by-a-mod", "cow", "Age:-2000000000", "", "", 0, 0, 0, 0, null);
			see(context, server, connection, "tadpole", "tadpole", "Age:12000", "Grown in (10:00|9:5\\d)", "", 0, 0, 105, 108, "#FF5CC23A");
			see(context, server, connection, "villager", "villager", "Age:5000", "4:(10|0\\d)", "", 0, 9, 34, 38, "#FF4AA3FF");
			// Short of room beside the bucket and milk, it is the other fact that goes, not the time.
			see(context, server, connection, "crowded", "cow", "Age:5000,Tags:[\"" + CHATTY + "\"]", "4:(10|0\\d).*", "", 0, 9, 34, 38, "#FF4AA3FF");

			// One animal the whole way: nothing of one state may be left over in the next.
			Mob cow = summon(server, connection, "cow", "Age:-40");
			context.waitTicks(20);
			Drawn growing = drawn(context);
			context.waitTicks(50);
			Drawn grown = drawn(context);
			if (!growing.words().startsWith("Grown in 0:0")) wrong.add("a calf a second from grown reads " + growing);
			if (!grown.words().equals("Wheat") || grown.bar() != 0) wrong.add("the same calf, grown, reads " + grown);
			server.runOnServer(s -> cow.discard());
			if (!wrong.isEmpty()) throw new AssertionError(String.join("; ", wrong));
		}
		System.out.println("[block-tip-test] animal times passed");
	}

	private static void see(ClientGameTestContext context, TestServerContext server, TestServerConnection connection, String which, String kind, String nbt,
			String words, String item, int heart, int emptyHeart, int least, int most, String colour) {
		Mob mob = summon(server, connection, kind, nbt);
		context.waitTicks(15);
		Drawn drawn = drawn(context);
		context.takeScreenshot("block-tip-animal-" + which);
		if (!drawn.words().matches(words) || !drawn.item().equals(item) || drawn.heart() != heart || drawn.emptyHeart() != emptyHeart
				|| drawn.bar() < least || drawn.bar() > most || colour != null && !drawn.colour().equals(colour)) {
			wrong.add(which + " draws " + drawn);
		}
		server.runOnServer(s -> mob.discard());
		context.waitTicks(8);
	}

	private static Mob summon(TestServerContext server, TestServerConnection connection, String kind, String nbt) {
		return server.computeOnServer(s -> {
			ServerPlayer player = connection.getServerPlayer();
			BlockPos at = player.blockPosition().east(2);
			s.getCommands().performPrefixedCommand(s.createCommandSourceStack().withSuppressedOutput(), "summon " + kind + " " + (at.getX() + 0.5) + " " + at.getY()
				+ " " + (at.getZ() + 0.5) + " {NoAI:1b,NoGravity:1b,Silent:1b,Invulnerable:1b," + nbt + "}");
			Mob mob = s.overworld().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(6), one -> !one.isRemoved()).getFirst();
			player.lookAt(EntityAnchorArgument.Anchor.EYES, mob.getBoundingBox().getCenter());
			return mob;
		});
	}

	private static Drawn drawn(ClientGameTestContext context) {
		return context.computeOnClient(client -> {
			HudOverlay card = HudManager.getActiveOverlays().get("block-tip:tip");
			if (card == null) return new Drawn("no card", "", 0, 0, 0, "");
			return new Drawn((String) field(card, "detail", TextComponent.class, "displayText"), prop(card, "detail-icon", "item_id"),
				(int) field(card, "heart", AbstractComponent.class, "width"), (int) field(card, "heart-shape", AbstractComponent.class, "width"),
				(int) field(card, "meter", AbstractComponent.class, "width"), prop(card, "meter", "color"));
		});
	}

	private static String prop(HudOverlay card, String part, String name) {
		return (String) ((java.util.Map<?, ?>) field(card, part, AbstractComponent.class, "props")).get(name);
	}

	private static Object field(HudOverlay card, String part, Class<?> from, String name) {
		try {
			Field field = from.getDeclaredField(name);
			field.setAccessible(true);
			return field.get(card.componentIndex.get(part));
		} catch (ReflectiveOperationException moved) {
			throw new AssertionError(moved);
		}
	}
}
