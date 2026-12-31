package justfatlard.block_tip;

import java.util.ArrayList;
import java.util.List;
import justfatlard.block_tip.api.BlockTipApi;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * What a player is looking at, reduced to the two things worth showing: a name
 * and a picture of it.
 *
 * @param itemId the item to draw as the icon, empty when there is nothing
 *        sensible to draw
 * @param itemComponents the icon's own components, packed by Pandorical's {@code ItemIcons},
 *        empty to draw the plain item
 * @param blockId the block's registry id, empty for creatures and for nothing:
 *        what a player names when they ask never to be told about this again
 * @param nameKey a translation key where there is one, so the client can say it
 *        in whatever language that client is set to rather than whatever
 *        language the server happens to think in, and plain text where there is
 *        not, which is how a named villager gets to be called by their name
 * @param details what the name does not already say, most important first: a
 *        living thing's remaining health, whatever
 *        {@link justfatlard.block_tip.api.BlockTipApi} has to add about this
 *        block or this creature, and empty for the vast majority of blocks about
 *        which there is nothing to add. The card shows as many as its line will
 *        hold, so the order is what survives a card that runs out of room.
 *        Each carries its own picture, so a loaf can only ever be drawn at the
 *        head of the sentence that brought it
 * @param spawnable whether hostile mobs can appear on top of this block, which
 *        is drawn as a mark in the card's corner rather than as words
 * @param underBossBar whether this player has a boss bar on screen at all, which
 *        is where the card would otherwise sit. Not the same question as whether
 *        the bar belongs to what they are looking at: that one decides what the
 *        card says, this one only decides where it sits
 * @param modName which mod this came from, empty for vanilla
 * @param mark the one-glyph verdict on whether this can be acted on now; see
 *        {@link Advice.Mark}
 * @param toolItem the tool to draw beside the mark, or empty when there is
 *        nothing worth showing
 * @param gauge what the card's bottom edge measures while nobody is mining
 * @param fill how full that edge is, from 0 to 1; meaningless under {@link Gauge#NONE}
 * @param meter a creature's second bar, drawn over the first, or null
 */
public record Sighted(String blockId, String itemId, String itemComponents, String nameKey, List<BlockTipApi.Tip> details,
		boolean spawnable, boolean underBossBar, String modName, Advice.Mark mark, String toolItem,
		Gauge gauge, float fill, BlockTipApi.Meter meter) {

	/**
	 * What the bottom edge of the card is saying when it is not the break bar.
	 *
	 * <p>A creature's health, or how far a crop has grown: the things that have a fill of their
	 * own. A crop takes no time to break and has no health, so the edge that would sit empty over
	 * it says how ripe it is instead, which is the one thing a player looks at a crop to learn.
	 */
	public enum Gauge { NONE, HEALTH, GROWTH }

	/** What a golden dandelion did to it. The card draws the dandelion on its picture too: see {@link #heldYoung}. */
	private static final BlockTipApi.Tip HELD_YOUNG = BlockTipApi.Tip.of("Won't grow");

	public boolean heldYoung() {
		return details.contains(HELD_YOUNG);
	}

	/** How far a tip will reach. A little past arm's length, so it answers before you arrive. */
	private static final double RANGE = 6.0;

	/** Nothing in range, or nothing worth naming. */
	public static final Sighted NOTHING =
		new Sighted("", "", "", "", List.of(), false, false, "", Advice.Mark.NONE, "", Gauge.NONE, 0F, null);

	public boolean isNothing() {
		return this.nameKey.isEmpty();
	}

	/** The block under the crosshair, whatever creature may stand in front of it. */
	static BlockHitResult blockUnderCrosshair(ServerPlayer player) {
		Vec3 eye = player.getEyePosition();
		Vec3 end = eye.add(player.getViewVector(1.0F).scale(RANGE));

		// OUTLINE, not the collision shape. A flower, a torch, a blade of grass and a carpet all
		// collide with nothing, so a collision clip passes straight through them and names the dirt
		// behind instead of the thing being looked at. Outline is the shape the crosshair itself is
		// drawn around, which makes this agree with what the player can see they are pointing at.
		return player.level().clip(new ClipContext(
			eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
	}

	public static Sighted inFrontOf(ServerPlayer player) {
		Vec3 eye = player.getEyePosition();
		Vec3 end = eye.add(player.getViewVector(1.0F).scale(RANGE));
		BlockHitResult blockHit = blockUnderCrosshair(player);

		Vec3 stop = blockHit.getType() == HitResult.Type.MISS ? end : blockHit.getLocation();

		// Bounded by the block, so an entity only wins when it genuinely stands in front of it.
		EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(
			player, eye, stop, player.getBoundingBox().expandTowards(end.subtract(eye)).inflate(1.0),
			Sighted::worthNaming, eye.distanceToSqr(stop));

		if (entityHit != null) return ofEntityOrItsBlock(player, entityHit.getEntity());
		if (blockHit.getType() == HitResult.Type.BLOCK) return ofBlock(player, blockHit.getBlockPos());
		return NOTHING;
	}

	private static Sighted ofEntityOrItsBlock(ServerPlayer player, Entity entity) {
		if (!entity.entityTags().contains(BlockTipApi.STAND_IN)) return ofEntity(player, entity);
		BlockPos wearing = entity.blockPosition();
		return player.level().getBlockState(wearing).isAir() ? NOTHING : ofBlock(player, wearing);
	}

	private static boolean worthNaming(Entity entity) {
		return !entity.isSpectator() && entity.isPickable();
	}

	private static Sighted ofEntity(ServerPlayer player, Entity entity) {
		// The pick item is what middle-click would hand you: a spawn egg for a
		// mob, the boat for a boat. Exactly the picture of the thing.
		ItemStack pick = entity.getPickResult();
		String icon = pick == null || pick.isEmpty() ? standIn(entity) : idOf(pick.getItem());

		// The mod is read off the entity type, not off the pick item: a modded mob whose pick result
		// is a vanilla spawn egg still came from the mod.
		Identifier typeId = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());

		// Display name rather than type name, so a villager who has been given a
		// name is introduced by it.
		// Whose bar it is and whether one is up are different questions with different answers, and
		// the card needs both: the first decides whether repeating the health adds anything, the
		// second decides whether sitting at the top of the screen lands on top of something.
		boolean ownBar = BossBars.over(player.level(), entity);
		boolean underBar = ownBar || BossBars.anyShowing(player);

		List<BlockTipApi.Tip> details = detailsOf(player, entity, ownBar);
		String modName = typeId == null ? "" : ModNames.of(typeId.toString());

		// A bar across the top of the screen already names it and draws its health. Where that
		// leaves the card with nothing of its own to say, it says nothing: the whole difference
		// between two things sharing a corner and two things arguing over it is whether the second
		// one turns up when it has something to add.
		if (ownBar && details.isEmpty() && modName.isEmpty()) return NOTHING;

		String named = BlockTipApi.nameForEntity(entity, player);
		float health = healthFractionOf(entity);
		return new Sighted("", icon, "", named != null ? named : textOf(entity.getDisplayName()), details, false, underBar,
			modName, Advice.Mark.NONE, "", health < 0F ? Gauge.NONE : Gauge.HEALTH, Math.max(0F, health),
			meterOf(entity, player));
	}

	/** A mod's own second bar first: one that measures its creature some other way knows it better. */
	private static BlockTipApi.Meter meterOf(Entity entity, ServerPlayer player) {
		BlockTipApi.Meter told = BlockTipApi.meterFor(entity, player);
		return told != null ? told : Ages.meter(entity);
	}

	/**
	 * The health, and whatever a mod has to add about this particular creature.
	 *
	 * <p>Both, rather than one winning: they answer different questions, and how much fight is left
	 * in something is worth knowing at the same moment as how you are meant to deal with it. Health
	 * leads, being the shorter and the one that changes while you watch.
	 */
	private static List<BlockTipApi.Tip> detailsOf(ServerPlayer player, Entity entity, boolean ownBar) {
		List<BlockTipApi.Tip> details = new ArrayList<>(2);

		// The bar over the top of the screen is a health bar with a number's worth of precision
		// already. Printing the same health under it would be the card's only contribution being
		// the thing that was never missing.
		// The food leads, with its picture, and the exchange rides the far end of the same row:
		// wheat, the word, then bucket to milk.
		BlockTipApi.Tip feed = Ages.readyToBreed(entity) ? Breeding.of(entity) : null;
		if (feed != null) details.add(feed);
		BlockTipApi.Tip age = Ages.line(entity);
		if (age != null) details.add(age);

		BlockTipApi.Tip exchange = Interactions.of(entity);
		if (exchange != null) details.add(exchange);

		if (BlockTipApi.isHeldYoung(entity)) details.add(HELD_YOUNG);
		for (String added : BlockTipApi.linesForEntity(entity, player)) {
			BlockTipApi.Tip tip = BlockTipApi.Tip.of(added);
			if (!details.contains(tip)) details.add(tip);
		}

		return List.copyOf(details);
	}

	/**
	 * A picture for the creatures middle-click will not hand you.
	 *
	 * <p>Only players, and only because a player is the one thing you look at expecting a face.
	 * Everything else without a pick item is a mechanism or a projectile, and a blank square beside
	 * its name is the truth about it.
	 *
	 * <p>A plain head rather than their own skin: the card carries an item id and nothing else, so
	 * this is a picture of "a person" while the name beside it says which one.
	 */
	private static String standIn(Entity entity) {
		return entity instanceof Player ? "minecraft:player_head" : "";
	}

	/**
	 * How much fight is left, as a fraction, for the bar along the bottom of the card.
	 *
	 * <p>Negative for anything that cannot be hurt, which is how the card knows to leave the
	 * bottom edge to the break bar instead.
	 */
	private static float healthFractionOf(Entity entity) {
		if (!(entity instanceof LivingEntity living)) return -1F;
		float max = living.getMaxHealth();
		if (max <= 0F) return -1F;
		return Math.clamp(living.getHealth() / max, 0F, 1F);
	}

	private static Sighted ofBlock(ServerPlayer player, BlockPos pos) {
		ServerLevel level = player.level();
		BlockState state = level.getBlockState(pos);
		if (state.isAir()) return NOTHING;

		Block block = state.getBlock();
		Identifier blockId = BuiltInRegistries.BLOCK.getKey(block);

		String id = blockId == null ? "" : blockId.toString();
		// Named either way; only what the card would read out of the inside of it is withheld.
		List<BlockTipApi.Tip> tips = BlockTipApi.mayInspect(level, pos, state, player)
			? BlockTipApi.tipsFor(level, pos, state, player, id)
			: List.of();

		// A mod's stand-in wins: it is only ever set for blocks that have no item
		// of their own, where the alternative is an empty square.
		String override = BlockTipApi.iconOverride(id);
		String icon = override != null ? override : iconFor(block);
		String components = "";
		ItemStack drawn = override != null ? null : BlockTipApi.iconFor(level, pos, state, player);
		if (drawn != null) {
			icon = BuiltInRegistries.ITEM.getKey(drawn.getItem()).toString();
			components = justfatlard.pandorical.api.ItemIcons.components(drawn, level.registryAccess());
		}

		Advice advice = Advice.on(player, level, pos, state);

		// A mod may know this block by a better name than its registry does.
		String named = BlockTipApi.nameFor(level, pos, state, player);
		int grown = Growth.percent(level, pos, state, player);
		return new Sighted(id, icon, components, named != null ? named : textOf(block.getName()), tips,
			VanillaTips.mobsCanSpawnOn(level, pos, state), BossBars.anyShowing(player), ModNames.of(id),
			advice.mark(), advice.toolItem(),
			grown < 0 ? Gauge.NONE : Gauge.GROWTH, Math.max(0, grown) / 100F, null);
	}

	/**
	 * The item to draw for a block. Some blocks have none at all: fire, portals,
	 * the top half of a door. Those still get a name, just no picture, which is
	 * better than a picture of the wrong thing.
	 */
	private static String iconFor(Block block) {
		Item item = block.asItem();
		return item == Items.AIR ? "" : idOf(item);
	}

	private static String idOf(Item item) {
		Identifier id = BuiltInRegistries.ITEM.getKey(item);
		return id == null ? "" : id.toString();
	}

	/**
	 * The translation key where there is one, rather than the translated words,
	 * so the client says it in its own language. Anything else travels as it reads: a name somebody
	 * typed, one with a blank to fill or more words after it, which its key alone would lose, and
	 * one with a fallback, given because a player's game may not know the key.
	 */
	static String textOf(Component name) {
		if (name.getContents() instanceof TranslatableContents translatable && translatable.getArgs().length == 0
				&& translatable.getFallback() == null && name.getSiblings().isEmpty()) {
			return translatable.getKey();
		}
		return name.getString();
	}
}
