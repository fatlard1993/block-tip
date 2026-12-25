package justfatlard.block_tip;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class Main implements ModInitializer {
	public static final String MOD_ID = "block-tip";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	/**
	 * Four times a second. A tip that lags behind where you are looking feels
	 * broken, and one recomputed every tick is twenty raycasts a second per player
	 * to answer a question that changes at the speed of a turning head.
	 */
	private static final int INTERVAL_TICKS = 5;

	@Override
	public void onInitialize() {
		justfatlard.pandorical.api.PandoricalApi.commandHelp().describe("/blocktip", "How long the card names an item you switch to: held and a number of seconds, or held off");
		TipCommand.register();

		// The same choice the command offers, on the settings screen, reading and writing the
		// mod's own store so the two never disagree.
		java.util.Map<String, String> modes = new java.util.LinkedHashMap<>();
		modes.put("always", "Always");
		modes.put("sneaking", "When sneaking");
		modes.put("off", "Off");
		justfatlard.pandorical.api.PandoricalApi.settings().group(MOD_ID, "Block Tip")
			.choice("mode", "Show tips", modes, "always")
			.describe("Names what you are looking at, at the top of the screen")
			.backedBy(
				player -> TipPreferences.modeOf(player.level(), player.getUUID()).name().toLowerCase(java.util.Locale.ROOT),
				(player, mode) -> {
					TipPreferences.Mode chosen = TipPreferences.Mode.valueOf(mode.toUpperCase(java.util.Locale.ROOT));
					TipPreferences.set(player.level(), player.getUUID(), chosen);
					if (chosen != TipPreferences.Mode.ALWAYS) TipHud.clear(player);
				});
		// The blocks a player has muted, readable and prunable without the command; muting stays
		// a look and a command, since the block to mute is the one on screen.
		justfatlard.pandorical.api.PandoricalApi.settings().group(MOD_ID, "Block Tip")
			.list("hidden", "Hidden blocks",
				player -> {
					java.util.Map<String, String> named = new java.util.LinkedHashMap<>();
					for (String id : TipPreferences.hiddenBy(player.level(), player.getUUID())) {
						named.put(id, blockName(id));
					}
					return named;
				},
				(player, id) -> TipPreferences.show(player.level(), player.getUUID(), id))
			.describe("Never named on a card. Look at a block and press Hide in the Block Tip menu, or /blocktip hide, to add one");
		// Hiding a block was a look and a typed command, which a player on a pad cannot type. The
		// block is still under the crosshair with the menu open, so the same commands are buttons.
		// The list itself is on the settings page, each block with its own button to bring it back.
		justfatlard.pandorical.api.PandoricalApi.actionMenus().suggestMenu(MOD_ID + ":tips", "Block Tip", java.util.List.of(
			justfatlard.pandorical.api.ActionMenuApi.Button.runs("minecraft:ink_sac", "Hide", "blocktip hide"),
			justfatlard.pandorical.api.ActionMenuApi.Button.runs("minecraft:glow_ink_sac", "Show", "blocktip show"),
			justfatlard.pandorical.api.ActionMenuApi.Button.runs("minecraft:book", "Hidden", "pandorical settings")));
		HeldItem.seconds = justfatlard.pandorical.api.PandoricalApi.settings().group(MOD_ID, "Block Tip")
			.number("held", "Held item", 0, HeldItem.MOST_SECONDS, 1, HeldItem.DEFAULT_SECONDS)
			.describe("Seconds the card names the item you switch to; 0 for never");
		VanillaTips.register();

		ServerTickEvents.END_SERVER_TICK.register(server -> {
			// The break bar every tick, the words four times a second. A bar redrawn at the
			// card's own rate would fill in two steps on anything softer than stone.
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				try {
					// A switch is answered on the tick it happens, not up to a quarter second later.
					if (HeldItem.notice(player, server.getTickCount())) tick(player);
					TipHud.progress(player, BreakProgress.of(player));
				} catch (Throwable error) {
					if (firstTime("progress", error)) {
						LOGGER.error("[{}] Failed to update break progress for {}",
							MOD_ID, player.getName().getString(), error);
					}
				}
			}

			if (server.getTickCount() % INTERVAL_TICKS != 0) return;

			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				try {
					tick(player);
				} catch (Throwable error) {
					// Throwable, not Exception. A provider deep enough to overflow the stack throws an
					// Error, and an Error let out of here does not spoil one card: it ends the tick,
					// and with it the server. Nothing this mod does is worth that.
					if (firstTime("tip", error)) {
						LOGGER.error("[{}] Failed to update tip for {}", MOD_ID, player.getName().getString(), error);
					}
				}
			}
		});

		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			TipHud.forget(handler.getPlayer().getUUID());
			HeldItem.forget(handler.getPlayer().getUUID());
			Slices.forget(handler.getPlayer().getUUID());
		});

		// What a block drops and what an animal eats are a data pack's answers, so a reload makes
		// ours a guess, and so does the next world opened in the same game.
		ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resources, success) -> {
			Drops.forget();
			Breeding.forget();
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			Drops.forget();
			Breeding.forget();
		});

		LOGGER.info("[{}] Loaded (server-side with Pandorical)", MOD_ID);
	}

	/**
	 * Failures already logged, by where they were thrown.
	 *
	 * <p>Whatever breaks here breaks again on the next pass, every tick for as long as somebody
	 * stands there; the first stack trace names the fault and the rest would bury it.
	 */
	private static final java.util.Set<String> COMPLAINED = java.util.concurrent.ConcurrentHashMap.newKeySet();

	private static boolean firstTime(String what, Throwable error) {
		StackTraceElement[] trace = error.getStackTrace();
		String where = trace.length > 0 ? trace[0].toString() : "";
		return COMPLAINED.add(what + '|' + error.getClass().getName() + '|' + where);
	}

	/** A block's name as the game knows it, or the id when the game does not know the block. */
	private static String blockName(String id) {
		net.minecraft.resources.Identifier key = net.minecraft.resources.Identifier.tryParse(id);
		if (key == null) return id;
		return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getOptional(key)
			.map(block -> block.getName().getString()).orElse(id);
	}

	private static void tick(ServerPlayer player) {
		// Just joined, their game has not yet said it draws a HUD: a card sent now is dropped, and would count as showing.
		if (!justfatlard.pandorical.api.PandoricalApi.hasCapability(player, justfatlard.pandorical.api.Capabilities.HUD)) return;
		boolean allowed = card(player);
		Slices.update(player, allowed);
	}

	/** The card for this player, put up or taken down; whether they are allowed tips at all, for the slices. */
	private static boolean card(ServerPlayer player) {
		ServerLevel level = player.level();

		TipPreferences.Mode mode = TipPreferences.modeOf(level, player.getUUID());

		if (mode == TipPreferences.Mode.OFF
			|| (mode == TipPreferences.Mode.SNEAKING && !player.isShiftKeyDown())) {
			TipHud.clear(player);
			return false;
		}

		// Spectators are usually looking through things rather than at them, and a
		// card naming whatever is behind a wall is noise.
		if (player.isSpectator()) {
			TipHud.clear(player);
			return false;
		}

		Sighted held = HeldItem.showing(player, player.level().getServer().getTickCount());
		if (held != null) {
			TipHud.update(player, held);
			return true;
		}

		Sighted sighted = Sighted.inFrontOf(player);

		// Asked here rather than inside the look itself, so that the command can still name what
		// somebody is pointing at when they want it back.
		if (TipPreferences.hides(level, player.getUUID(), sighted.blockId())) {
			TipHud.clear(player);
			return true;
		}

		TipHud.update(player, sighted);
		return true;
	}
}
