package justfatlard.block_tip;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import justfatlard.block_tip.api.BlockTipApi;
import justfatlard.pandorical.api.ItemIcons;
import justfatlard.pandorical.api.SettingsApi;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;

/**
 * The card names what you just picked up, for a few seconds after you switch to it.
 *
 * <p>The same card in the same place, rather than a second panel over the hotbar: the top of the
 * screen is already where this mod answers "what is that", and the item in your hand is one more
 * thing to answer it about. When the time runs out the card goes back to whatever you are looking at.
 *
 * <p>A switch is a different slot or a different item in the same one. A stack changing under you -
 * one fewer block after placing, a point of wear after a swing - is not a switch, or building a
 * wall would keep the card on the trowel instead of the wall.
 */
public final class HeldItem {
	private HeldItem() {}

	static final int MOST_SECONDS = 10;
	static final int DEFAULT_SECONDS = 2;

	/** How long the card stays on the item, per player; set at init from the mods menu page. */
	static SettingsApi.Setting<Integer> seconds;

	private record Hand(int slot, ItemStack stack, int until) {}

	private static final Map<UUID, Hand> hands = new ConcurrentHashMap<>();

	/**
	 * Watch the hand, every tick.
	 *
	 * @return whether the card should be redone now: a switch just started a showing, or one just ran out
	 */
	static boolean notice(ServerPlayer player, int now) {
		UUID id = player.getUUID();
		int slot = player.getInventory().getSelectedSlot();
		ItemStack stack = player.getMainHandItem();
		Hand last = hands.get(id);

		// The first look at a player only learns what they hold: joining the game is not a switch.
		if (last == null) {
			hands.put(id, new Hand(slot, stack.copy(), 0));
			return false;
		}

		boolean switched = slot != last.slot() || !ItemStack.isSameItem(stack, last.stack());
		if (switched) {
			int length = stack.isEmpty() ? 0 : secondsFor(player);
			hands.put(id, new Hand(slot, stack.copy(), length == 0 ? 0 : now + length * 20));
			return length > 0 || last.until() > now;
		}

		if (last.until() != 0 && now >= last.until()) {
			hands.put(id, new Hand(slot, last.stack(), 0));
			return true;
		}
		return false;
	}

	/** The card for the hand while a showing lasts, or null to go back to the look. */
	static Sighted showing(ServerPlayer player, int now) {
		Hand hand = hands.get(player.getUUID());
		if (hand == null || hand.until() <= now) return null;

		ItemStack stack = player.getMainHandItem();
		return stack.isEmpty() ? null : of(player, stack);
	}

	static void forget(UUID player) {
		hands.remove(player);
	}

	private static int secondsFor(ServerPlayer player) {
		return seconds == null ? DEFAULT_SECONDS : Math.clamp(seconds.get(player), 0, MOST_SECONDS);
	}

	/**
	 * The item as a card: its picture and name, then what the name does not say.
	 *
	 * <p>Enchantments first, being what a player switched to the sword to check; then what a potion
	 * does, then whatever lore it carries. Wear is the second bar along the bottom, in the colour
	 * the hotbar draws it, so it reads the same as the bar under the slot it came from.
	 */
	private static Sighted of(ServerPlayer player, ItemStack stack) {
		String itemId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
		List<BlockTipApi.Tip> details = new ArrayList<>();

		enchantments(stack.get(DataComponents.ENCHANTMENTS), details);
		enchantments(stack.get(DataComponents.STORED_ENCHANTMENTS), details);

		PotionContents potion = stack.get(DataComponents.POTION_CONTENTS);
		if (potion != null) {
			for (MobEffectInstance effect : potion.getAllEffects()) details.add(BlockTipApi.Tip.of(effectOf(effect)));
		}

		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore != null) {
			for (Component line : lore.lines()) {
				String text = line.getString();
				if (!text.isBlank()) details.add(BlockTipApi.Tip.of(text));
			}
		}

		BlockTipApi.Meter wear = stack.isBarVisible()
			? new BlockTipApi.Meter(stack.getBarWidth() / 13F, String.format("#FF%06X", stack.getBarColor() & 0xFFFFFF))
			: null;

		return new Sighted("", itemId, ItemIcons.components(stack, player.level().registryAccess()),
			Sighted.textOf(stack.getHoverName()), List.copyOf(details), false, BossBars.anyShowing(player),
			ModNames.of(itemId), Advice.Mark.NONE, "", Sighted.Gauge.NONE, 0F, wear);
	}

	private static void enchantments(ItemEnchantments enchantments, List<BlockTipApi.Tip> details) {
		if (enchantments == null) return;
		for (Object2IntMap.Entry<Holder<Enchantment>> entry : enchantments.entrySet()) {
			details.add(BlockTipApi.Tip.of(Enchantment.getFullname(entry.getKey(), entry.getIntValue()).getString()));
		}
	}

	/** "Speed II 3:00", the way the potion's own tooltip says it, less the brackets. */
	private static String effectOf(MobEffectInstance effect) {
		StringBuilder text = new StringBuilder(effect.getEffect().value().getDisplayName().getString());
		if (effect.getAmplifier() > 0) {
			text.append(' ').append(Component.translatable("potion.potency." + effect.getAmplifier()).getString());
		}
		if (!effect.getEffect().value().isInstantaneous()) {
			text.append(' ').append(MobEffectUtil.formatDuration(effect, 1F, 20F).getString());
		}
		return text.toString();
	}
}
