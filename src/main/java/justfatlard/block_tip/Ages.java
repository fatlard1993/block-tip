package justfatlard.block_tip;

import justfatlard.block_tip.api.BlockTipApi;
import justfatlard.block_tip.mixin.TadpoleAges;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.frog.Tadpole;

/**
 * How long until a young one is grown, or one that has bred can breed again. Never both: the game keeps the two in one number,
 * below nothing while it grows and above it while it waits, so they share a line and a bar.
 */
final class Ages {
	private Ages() {}

	/** Drawn as hearts rather than items: {@link TipHud} knows them by these. */
	static final String HEART = "block-tip:heart", NO_HEART = "block-tip:no_heart";

	private static final String GROWING = "#FF5CC23A", WAITING = "#FF4AA3FF";
	private static final int WAIT = 6000, SECOND = 20;
	/** Longer than this is a mod keeping it as it is, not a time anybody is waiting out. */
	private static final int LONGEST = 100 * 60 * SECOND;

	/** Whether what it breeds on is worth the room: only while offering it would start it breeding. */
	static boolean readyToBreed(Entity entity) {
		return entity instanceof Animal animal && animal.getAge() == 0 && !animal.isInLove();
	}

	static BlockTipApi.Tip line(Entity entity) {
		int left = left(entity);
		if (left < 0) return BlockTipApi.Tip.of("Grown in " + clock(-left));
		if (left > 0) return new BlockTipApi.Tip(clock(left), NO_HEART);
		return entity instanceof Animal animal && animal.isInLove() ? new BlockTipApi.Tip("In love", HEART) : null;
	}

	static BlockTipApi.Meter meter(Entity entity) {
		int left = left(entity);
		if (left == 0) return null;
		return left < 0 ? new BlockTipApi.Meter(done(-left, -AgeableMob.BABY_START_AGE), GROWING) : new BlockTipApi.Meter(done(left, WAIT), WAITING);
	}

	static boolean isHeart(String icon) {
		return icon.equals(HEART) || icon.equals(NO_HEART);
	}

	/** In whole seconds, so a card is sent again once a second and not each time it is looked at. */
	private static int left(Entity entity) {
		int age = switch (entity) {
			case AgeableMob mob when !mob.isAgeLocked() -> mob.getAge();
			case Tadpole tadpole when !tadpole.isAgeLocked() -> -((TadpoleAges) tadpole).blockTip$ticksLeft();
			default -> 0;
		};
		if (age < -LONGEST || age > LONGEST) return 0;
		return Integer.signum(age) * Math.ceilDiv(Math.abs(age), SECOND);
	}

	private static float done(int left, int outOf) {
		return Math.clamp(1F - (float) (left * SECOND) / outOf, 0F, 1F);
	}

	private static String clock(int seconds) {
		return seconds / 60 + ":" + (seconds % 60 < 10 ? "0" : "") + seconds % 60;
	}
}
