package net.thesmallthings.hellcraft.mixin.guest;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.util.BitStorage;
import net.minecraft.util.SimpleBitStorage;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.GlobalPalette;
import net.minecraft.world.level.chunk.Palette;
import net.thesmallthings.hellcraft.guest.Guests;
import net.thesmallthings.hellcraft.guest.StandIns;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Chunk sections too varied for a palette hold block state numbers themselves, in as many bits as the game has states: for a guest, a plain game's. */
@Mixin(targets = "net.minecraft.world.level.chunk.PalettedContainer$Data")
public abstract class PalettedContainerDataMixin<T> {
	@Shadow
	@Final
	private BitStorage storage;
	@Shadow
	@Final
	private Palette<T> palette;

	@Unique
	private boolean hellcraft$statesForGuest() {
		return palette instanceof GlobalPalette<T> && palette.valueFor(0) instanceof BlockState && Guests.writing();
	}

	@ModifyExpressionValue(method = {"write", "getSerializedSize"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/util/BitStorage;getRaw()[J"))
	private long[] hellcraft$standIns(long[] raw) {
		if (!hellcraft$statesForGuest()) {
			return raw;
		}
		SimpleBitStorage plain = new SimpleBitStorage(StandIns.vanillaStateBits(), storage.getSize());
		for (int i = 0; i < storage.getSize(); i++) {
			plain.set(i, StandIns.stateNumber(storage.get(i)));
		}
		return plain.getRaw();
	}

	@ModifyExpressionValue(method = "write", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/BitStorage;getBits()I"))
	private int hellcraft$plainBits(int bits) {
		return hellcraft$statesForGuest() ? StandIns.vanillaStateBits() : bits;
	}
}
