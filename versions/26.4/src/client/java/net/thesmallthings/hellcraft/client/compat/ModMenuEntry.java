package net.thesmallthings.hellcraft.client.compat;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import net.thesmallthings.hellcraft.client.settings.HellcraftSettingsScreen;

/**
 * Mod Menu's entry point ({@code modmenu} in fabric.mod.json): its config button on Hellcraft opens
 * {@link HellcraftSettingsScreen}. Mod Menu is optional; without it this class is never loaded.
 */
public final class ModMenuEntry implements ModMenuApi {
	@Override
	public ConfigScreenFactory<?> getModConfigScreenFactory() {
		return HellcraftSettingsScreen::new;
	}
}
