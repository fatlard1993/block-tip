package justfatlard.block_tip.gametest;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.ServerSocket;
import java.util.ArrayDeque;
import java.util.Properties;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

import justfatlard.pandorical.api.Capabilities;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.client.hud.HudManager;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pandorical.protocol.HelloC2S;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;

/**
 * Joining already facing a block puts its card up, without looking away from it and back first. Over a
 * real connection the server ticks a player before their game has said what it can draw; how long that
 * lasts is the network's business, so here their word is held for two seconds.
 */
public final class ShownOnJoining implements FabricClientGameTest {
	private static final String CARD = "block-tip:tip";
	private static final int HELD_TICKS = 40;

	private static final Queue<Runnable> held = new ConcurrentLinkedQueue<>();
	private static volatile boolean holding;
	private static int undrawn;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full()) return;
		holdHellos();
		try (TestDedicatedServerContext server = context.worldBuilder().createServer(onFreePort())) {
			try (TestDedicatedServerConnection connection = server.connect()) {
				connection.waitForChunksRender();
				// Straight down at the ground underfoot, which is what they face on coming back.
				server.runCommand("gamemode survival @a");
				server.runCommand("execute as @a at @s run tp @s ~ ~ ~ 0 90");
				context.waitTicks(20);
				context.waitFor(client -> HudManager.getActiveOverlays().containsKey(CARD));
			}
			context.waitTicks(20);
			holding = true;
			try (TestDedicatedServerConnection connection = server.connect()) {
				connection.waitForChunksRender();
				context.waitFor(client -> !holding);
				context.waitTicks(60);
				int before = server.computeOnServer(s -> undrawn);
				if (before < HELD_TICKS) throw new AssertionError("only " + before + " ticks passed before the hello: the scene is wrong");
				if (!server.computeOnServer(s -> PandoricalApi.hasCapability(connection.getServerPlayer(), Capabilities.HUD))) {
					throw new AssertionError("the held hello was never heard: the scene is wrong");
				}
				float pitch = context.computeOnClient(client -> client.player.getXRot());
				if (pitch < 80) throw new AssertionError("the player came back looking elsewhere, at " + pitch + ": the scene is wrong");
				if (!context.computeOnClient(client -> HudManager.getActiveOverlays().containsKey(CARD))) {
					throw new AssertionError("joined facing the ground, and three seconds on no card is up");
				}
			}
		} finally {
			holding = false;
		}
		System.out.println("[block-tip test] PASSED ShownOnJoining");
	}

	/** While {@link #holding}, the next hello waits until its player has been ticked without it for {@link #HELD_TICKS}. */
	@SuppressWarnings("unchecked")
	private static void holdHellos() {
		var heard = (ServerPlayNetworking.PlayPayloadHandler<HelloC2S>) ServerPlayNetworking.unregisterGlobalReceiver(HelloC2S.TYPE.id());
		if (heard == null) throw new AssertionError("nobody listens for a hello: the scene is wrong");
		ServerPlayNetworking.registerGlobalReceiver(HelloC2S.TYPE, (hello, from) -> {
			if (holding) held.add(() -> heard.receive(hello, from));
			else heard.receive(hello, from);
		});
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (!holding) return;
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				if (!PandoricalApi.hasCapability(player, Capabilities.HUD)) undrawn++;
			}
			if (undrawn < HELD_TICKS || held.isEmpty()) return;
			for (Runnable hello : new ArrayDeque<>(held)) hello.run();
			held.clear();
			holding = false;
		});
	}

	private static Properties onFreePort() {
		Properties properties = new Properties();
		try (ServerSocket socket = new ServerSocket(0)) {
			properties.setProperty("server-port", String.valueOf(socket.getLocalPort()));
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		return properties;
	}
}
