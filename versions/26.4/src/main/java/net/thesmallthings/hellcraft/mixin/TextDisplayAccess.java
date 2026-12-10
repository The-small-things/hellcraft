package net.thesmallthings.hellcraft.mixin;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Text displays keep their text and its look behind private setters: the inscriptions (util/Inscriptions) need them. */
@Mixin(Display.TextDisplay.class)
public interface TextDisplayAccess {
	@Invoker("setText")
	void hellcraft$setText(Component text);

	@Invoker("setLineWidth")
	void hellcraft$setLineWidth(int width);

	@Invoker("setBackgroundColor")
	void hellcraft$setBackgroundColor(int argb);

	@Invoker("setFlags")
	void hellcraft$setFlags(byte flags);
}
