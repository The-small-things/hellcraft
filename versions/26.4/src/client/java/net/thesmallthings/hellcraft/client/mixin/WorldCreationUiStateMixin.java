package net.thesmallthings.hellcraft.client.mixin;

import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.thesmallthings.hellcraft.client.world.InfernoOptionsScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.Map;
import java.util.Optional;

/**
 * Gives the Inferno world type a preset editor, so the create-world screen's "Customize" button opens
 * {@link InfernoOptionsScreen}: vanilla looks editors up in a fixed map ({@code PresetEditor.EDITORS}), which holds only the
 * flat and single-biome types. Both of its lookups (the button, and keeping a customised world type over a data pack reload)
 * find ours too.
 */
@Mixin(WorldCreationUiState.class)
public abstract class WorldCreationUiStateMixin {
	@Redirect(method = {"getPresetEditor", "updatePresetLists"},
			at = @At(value = "INVOKE", target = "Ljava/util/Map;get(Ljava/lang/Object;)Ljava/lang/Object;"))
	private Object hellcraft$infernoEditor(Map<?, ?> editors, Object key) {
		Object editor = editors.get(key);
		if (editor == null && key instanceof Optional<?> preset && preset.isPresent() && InfernoOptionsScreen.PRESET.equals(preset.get())) {
			return InfernoOptionsScreen.EDITOR;
		}
		return editor;
	}
}
