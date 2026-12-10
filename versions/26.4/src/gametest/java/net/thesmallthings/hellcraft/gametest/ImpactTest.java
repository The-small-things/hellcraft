package net.thesmallthings.hellcraft.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

/**
 * A boss's blows landing (client/danger/Impacts): a red circle, a white ring and a purple line in front of the player
 * (/hellcraft danger show), filmed as they fill and the moment they erupt (screenshots impact_*).
 */
public class ImpactTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			world.getServer().runCommand("time set noon");
			world.getServer().runCommand("gamerule advance_time false");
			world.getServer().runCommand("execute as Player0 at @s run tp @s ~ ~ ~ 0 18");
			context.waitTicks(20);
			world.getServer().runCommand("execute as Player0 at @s run hellcraft danger show");
			context.waitTicks(30);
			context.takeScreenshot("impact_warning");
			context.waitTicks(11);
			context.takeScreenshot("impact_land");
			context.waitTicks(6);
			context.takeScreenshot("impact_after");
			// each mark's cue sound played, timed to its landing (client/sound/DangerCues)
			int[] played = context.computeOnClient(client -> net.thesmallthings.hellcraft.client.sound.DangerCues.PLAYED.clone());
			if (played[0] < 1 || played[1] < 1 || played[2] < 1) {
				throw new AssertionError("each danger mark should play its cue: red, white, purple played " + java.util.Arrays.toString(played));
			}
			// and every cue sound (tools/gen_sounds.py) is known to the sound manager, its file found
			String missing = context.computeOnClient(client -> {
				java.util.List<String> gone = new java.util.ArrayList<>();
				for (net.minecraft.resources.Identifier id : client.getSoundManager().getAvailableSounds()) {
					if (!id.getNamespace().equals("hellcraft") || !id.getPath().startsWith("cue.")) {
						continue;
					}
					net.minecraft.resources.Identifier file = net.minecraft.resources.Identifier.fromNamespaceAndPath("hellcraft",
							"sounds/" + id.getPath().replace("cue.", "cue/") + ".ogg");
					if (client.getResourceManager().getResource(file).isEmpty()) {
						gone.add(id.toString());
					}
				}
				long cues = client.getSoundManager().getAvailableSounds().stream()
						.filter(id -> id.getNamespace().equals("hellcraft") && id.getPath().startsWith("cue.")).count();
				return cues < 10 ? "only " + cues + " cue sounds known" : String.join(", ", gone);
			});
			if (!missing.isEmpty()) {
				throw new AssertionError("cue sounds without their file: " + missing);
			}
			// every voice line (tools/audio/build_voices.py) has its sound and file, and a voiced line is spoken as it comes up
			String unvoiced = context.computeOnClient(client -> {
				java.util.List<String> gone = new java.util.ArrayList<>();
				for (net.thesmallthings.hellcraft.sound.VoiceLines.Voice v : net.thesmallthings.hellcraft.sound.VoiceLines.all()) {
					net.minecraft.resources.Identifier file = net.minecraft.resources.Identifier.fromNamespaceAndPath("hellcraft",
							"sounds/" + v.sound().getPath().replace('.', '/') + ".ogg");
					if (!client.getSoundManager().getAvailableSounds().contains(v.sound()) || client.getResourceManager().getResource(file).isEmpty()) {
						gone.add(v.sound().toString());
					}
				}
				return net.thesmallthings.hellcraft.sound.VoiceLines.all().size() < 100 ? "too few voice lines" : String.join(", ", gone);
			});
			if (!unvoiced.isEmpty()) {
				throw new AssertionError("voice lines without their sound: " + unvoiced);
			}
			context.runOnClient(client -> {
				net.thesmallthings.hellcraft.client.dialogue.DialogueHud.reset();
				net.thesmallthings.hellcraft.client.dialogue.DialogueHud.receive(new net.thesmallthings.hellcraft.net.DialoguePayload(
						net.thesmallthings.hellcraft.net.Dialogue.Kind.SPEECH.ordinal(), "Lucifer", 0xAA0000,
						net.minecraft.network.chat.Component.literal("Fool."), false));
			});
			context.waitTicks(5);
			net.minecraft.resources.Identifier spoke = context.computeOnClient(client -> net.thesmallthings.hellcraft.client.dialogue.DialogueHud.lastVoice());
			if (spoke == null || !spoke.getPath().equals("voice.lucifer.fool")) {
				throw new AssertionError("Lucifer's \"Fool.\" should be spoken as it comes up, spoke " + spoke);
			}
		}
	}
}
