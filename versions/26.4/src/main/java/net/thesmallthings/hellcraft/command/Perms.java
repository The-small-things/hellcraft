package net.thesmallthings.hellcraft.command;

import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.permissions.Permission;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.PermissionProviderCheck;

/**
 * Permission checks for Hellcraft's commands. Since 26.4 a command node's requirement must be one of vanilla's
 * {@link PermissionProviderCheck}s (a plain lambda throws when the commands are built), so every check lives here.
 */
public final class Perms {
	private Perms() {
	}

	/** Op level 2, the level of Hellcraft's admin and test commands. */
	public static final PermissionProviderCheck<CommandSourceStack> GAMEMASTER = Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS);

	/** Holders of one permission (a staff rank's op level). */
	public static PermissionProviderCheck<CommandSourceStack> of(Permission permission) {
		return new PermissionProviderCheck<>(new PermissionCheck.Require(permission));
	}
}
