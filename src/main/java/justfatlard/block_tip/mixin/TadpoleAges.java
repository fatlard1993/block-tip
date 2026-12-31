package justfatlard.block_tip.mixin;

import net.minecraft.world.entity.animal.frog.Tadpole;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** A tadpole counts up to being a frog in a count of its own, which it keeps to itself. */
@Mixin(Tadpole.class)
public interface TadpoleAges {
	@Invoker("getTicksLeftUntilAdult")
	int blockTip$ticksLeft();
}
