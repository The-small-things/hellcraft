package net.thesmallthings.hellcraft.mixin;

import com.mojang.math.Transformation;
import net.minecraft.util.Brightness;
import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Display entities keep their setters private: boss animation (BossModel) needs the transformation ones, the
 * inscriptions (util/Inscriptions) the billboard, brightness and view range.
 */
@Mixin(Display.class)
public interface DisplayAccess {
	@Invoker("setTransformation")
	void hellcraft$setTransformation(Transformation transformation);

	@Invoker("setTransformationInterpolationDuration")
	void hellcraft$setInterpolationDuration(int ticks);

	@Invoker("setTransformationInterpolationDelay")
	void hellcraft$setInterpolationDelay(int ticks);

	@Invoker("setGlowColorOverride")
	void hellcraft$setGlowColorOverride(int rgb);

	@Invoker("setBillboardConstraints")
	void hellcraft$setBillboardConstraints(Display.BillboardConstraints billboard);

	@Invoker("setBrightnessOverride")
	void hellcraft$setBrightnessOverride(Brightness brightness);

	@Invoker("setViewRange")
	void hellcraft$setViewRange(float range);
}
