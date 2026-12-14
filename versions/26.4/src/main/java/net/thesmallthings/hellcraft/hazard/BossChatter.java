package net.thesmallthings.hellcraft.hazard;

import net.thesmallthings.hellcraft.config.HellConfig;

import java.util.HashSet;
import java.util.Set;

/**
 * Keeps a boss fight from talking over itself (the 2026-12-13 playtest: lines queued up behind each other and arrived long
 * after the blow they belonged to, so nobody read them). A fight has two kinds of line:
 * <ul>
 * <li>declarations: its entrance, its turns (half health, last stand, a summons), its fall, and anything a mechanic needs
 * read (Minos's verdicts). These always come.</li>
 * <li>remarks: the passing line that comes with a blow. At most one every {@code bossChatterSeconds}, and none in the few
 * seconds after a declaration, so they never queue; the rest are dropped, not delayed.</li>
 * </ul>
 * Plain tips said with a blow are shown once a fight each ({@link #firstTime}): teach once, then let the colours speak.
 */
public final class BossChatter {
	/** No remark this soon after a declaration (real ticks): the declaration gets read. */
	private static final int AFTER_DECLARATION = 160;

	private long lastRemark = Long.MIN_VALUE / 2;
	private long lastDeclaration = Long.MIN_VALUE / 2;
	private final Set<String> told = new HashSet<>();

	/** A declaration is made now (server tick). */
	public void declared(long now) {
		lastDeclaration = now;
	}

	/** Whether a remark may be made now (server tick); if so it counts as made. */
	public boolean remark(long now) {
		int gap = HellConfig.get().bossChatterSeconds * 20;
		if (gap <= 0 || now - lastRemark < gap || now - lastDeclaration < AFTER_DECLARATION) {
			return false;
		}
		lastRemark = now;
		return true;
	}

	/** True the first time this text is asked about in this fight. */
	public boolean firstTime(String text) {
		return told.add(text);
	}

	/** /hellcraft debug test chatter: the rules on a made-up clock. */
	public static String selfTest() {
		BossChatter c = new BossChatter();
		c.declared(0);
		boolean early = c.remark(20);
		boolean later = c.remark(AFTER_DECLARATION + 1);
		boolean again = c.remark(AFTER_DECLARATION + 40);
		boolean once = c.firstTime("tip") && !c.firstTime("tip");
		int gap = HellConfig.get().bossChatterSeconds * 20;
		boolean ok = !early && later == (gap > 0) && !again && once;
		return "Boss chatter " + (ok ? "OK" : "FAILED") + " (early " + early + ", later " + later + ", again " + again + ", once " + once + ")";
	}
}
