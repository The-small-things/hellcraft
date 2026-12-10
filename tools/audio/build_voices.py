#!/usr/bin/env python3
"""Cut the ElevenLabs voice takes into one clip per line and wire them into the mod.

    python3 tools/audio/build_voices.py [--check]

Each character's lines (tools/audio/voices.py) were spoken in one take, the lines separated by "...", so a character keeps
one voice and one mood across its lines. A take is tools/audio/cache/voice/raw/<character>.mp3 with its word timings in
<character>.words.json (from the speech generation, or a Scribe transcript of the take where the generation gave none;
tools/audio/voice_takes.txt has the ElevenLabs ids of both, so a lost cache can be fetched again without paying twice).
The words are lined up with the script, and each line is cut out at the quietest moment between it and its neighbours.

Writes:
  assets/hellcraft/sounds/voice/<character>/<slug>.ogg   mono, Vorbis q4, trimmed, levelled (Emperor pitched down)
  their "voice.<character>.<slug>" entries in sounds.json (build_sounds.py leaves "voice.*" alone)
  net.thesmallthings.hellcraft.sound.VoiceLines (the text of every voiced line, its sound and its length)
--check only checks that every line's text is still in the Java sources (a renamed line would go silent).
Deterministic: re-running leaves git clean.
"""
import difflib
import glob
import json
import os
import re
import subprocess
import sys

import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
from build_sounds import ASSETS, SOUNDS, V, decode, encode, peak, rms  # noqa: E402
from voices import COMPOSED, LINES, VOICES, spoken  # noqa: E402

RATE = 44100
RAW = os.path.join(HERE, "cache", "voice", "raw")
JAVA = os.path.join(V, "java", "net", "thesmallthings", "hellcraft", "sound", "VoiceLines.java")


def check():
    src = ""
    for f in glob.glob(os.path.join(V, "java", "**", "*.java"), recursive=True):
        with open(f, encoding="utf-8") as fh:
            src += fh.read()
    src = re.sub(r'"\s*\+\s*"', "", src)  # "a " + "b" written over two lines
    bad = [line[1] for line in LINES
           if '"' + line[1] + '"' not in src and not any(re.fullmatch(p, line[1]) for p in COMPOSED)]
    texts = [line[1] for line in LINES]
    dupes = {t for t in texts if texts.count(t) > 1}
    if bad or dupes:
        sys.exit("Voiced lines no longer in the code (fix tools/audio/voices.py):\n  " + "\n  ".join(bad)
                 + ("\nVoiced twice:\n  " + "\n  ".join(dupes) if dupes else ""))


def norm(word):
    return re.sub(r"[^a-z0-9]", "", word.lower().replace("à", "a").replace("á", "a").replace("è", "e").replace("ì", "i"))


def tokens(text):
    text = re.sub(r"\[[^\]]*\]", " ", text)
    return [t for t in (norm(w) for w in re.split(r"[\s\-]+", text)) if t]


def slug(text, used):
    words = [w for w in (norm(w) for w in text.split()) if w][:5]
    base = "_".join(words) or "line"
    s, n = base, 2
    while s in used:
        s, n = f"{base}_{n}", n + 1
    used.add(s)
    return s


def spans(character, lines, words):
    """(start, end) seconds of each line in the take, from the words lined up with the script."""
    script = []  # (line index, token)
    for i, line in enumerate(lines):
        script += [(i, t) for t in tokens(spoken(line))]
    heard, tag = [], False
    for w in words:
        if w.get("type", "word") != "word":
            continue
        text = w["text"]
        if text.startswith("["):
            tag = True
        if not tag and norm(text):
            heard.append((norm(text), w["start"], w["end"]))
        if text.endswith("]"):
            tag = False
    sm = difflib.SequenceMatcher(a=[t for _, t in script], b=[h[0] for h in heard], autojunk=False)
    first, last = {}, {}
    for a, b, size in sm.get_matching_blocks():
        for k in range(size):
            i = script[a + k][0]
            first.setdefault(i, heard[b + k][1])
            last[i] = heard[b + k][2]
    missing = [lines[i][1] for i in range(len(lines)) if i not in first]
    if missing:
        sys.exit(f"{character}: these lines weren't heard in the take:\n  " + "\n  ".join(missing))
    out = [(first[i], last[i]) for i in range(len(lines))]
    for i in range(1, len(out)):
        if out[i][0] < out[i - 1][1]:
            sys.exit(f"{character}: line {i + 1} starts before line {i} ends ({lines[i][1]!r})")
    return out


def quietest(a, lo, hi):
    """The quietest 20 ms in [lo, hi) samples (its middle)."""
    win = int(0.02 * RATE)
    if hi - lo <= win:
        return (lo + hi) // 2
    e = np.convolve(a[lo:hi, 0] ** 2, np.ones(win), "valid")
    return lo + int(np.argmin(e)) + win // 2


def shift(a, semitones):
    """Lower the pitch (and slow the line with it, like a tape played slow: a bigger, heavier voice)."""
    if not semitones:
        return a
    f = 2 ** (-semitones / 12)
    n = int(len(a) / f)
    x = np.linspace(0, len(a) - 1, n)
    return np.interp(x, np.arange(len(a)), a[:, 0])[:, None]


def tidy(a, threshold_db=-45.0):
    level = np.abs(a[:, 0])
    loud = np.nonzero(level > 10 ** (threshold_db / 20))[0]
    if len(loud):
        a = a[max(0, loud[0] - int(0.01 * RATE)):loud[-1] + int(0.12 * RATE)].copy()
    for n, rising in ((min(len(a) // 4, int(0.005 * RATE)), True), (min(len(a) // 4, int(0.06 * RATE)), False)):
        if n > 1:
            t = np.linspace(0, 1, n)[:, None]
            if rising:
                a[:n] *= t
            else:
                a[-n:] *= 1 - t
    return a


def main():
    check()
    if "--check" in sys.argv:
        print(f"{len(LINES)} voiced lines, all still in the code")
        return
    with open(os.path.join(ASSETS, "sounds.json")) as f:
        sounds = {k: v for k, v in json.load(f).items() if not k.startswith("voice.")}
    entries = []  # (text, event, ticks)
    for character, (voice_id, name, tags, semitones) in VOICES.items():
        lines = [line for line in LINES if line[0] == character]
        if not lines:
            continue
        with open(os.path.join(RAW, character + ".words.json")) as f:
            words = json.load(f)
        words = words["words"] if isinstance(words, dict) else words
        a = decode(os.path.join(RAW, character + ".mp3"), 1)
        times = spans(character, lines, words)
        used = set()
        for i, line in enumerate(lines):
            start = int(times[i][0] * RATE)
            end = int(times[i][1] * RATE)
            lo = 0 if i == 0 else quietest(a, int(times[i - 1][1] * RATE), start)
            hi = len(a) if i == len(lines) - 1 else quietest(a, end, int(times[i + 1][0] * RATE))
            clip = tidy(shift(a[lo:hi].copy(), semitones))
            clip = rms(clip, -18.0)
            clip = peak(clip, -1.0) if np.abs(clip).max() > 10 ** (-1 / 20) else clip
            s = slug(line[1], used)
            rel = f"voice/{character}/{s}"
            encode(clip, os.path.join(SOUNDS, rel + ".ogg"), 4)
            event = f"voice.{character}.{s}"
            sounds[event] = {"sounds": [{"name": "hellcraft:" + rel}]}
            entries.append((line[1], event, int(np.ceil(len(clip) / RATE * 20))))
    # stale clips of lines since dropped
    for f in glob.glob(os.path.join(SOUNDS, "voice", "*", "*.ogg")):
        rel = os.path.relpath(f, SOUNDS)[:-4].replace(os.sep, "/")
        if "voice." + rel[len("voice/"):].replace("/", ".") not in sounds:
            os.remove(f)
    with open(os.path.join(ASSETS, "sounds.json"), "w") as f:
        json.dump(sounds, f, indent=2, ensure_ascii=False)
        f.write("\n")

    rows = "\n".join(f"\t\tput({json.dumps(t, ensure_ascii=False)}, \"{e}\", {n});" for t, e, n in entries)
    java = f"""package net.thesmallthings.hellcraft.sound;

import net.minecraft.resources.Identifier;
import net.thesmallthings.hellcraft.HellcraftMod;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

// Generated by tools/audio/build_voices.py from tools/audio/voices.py: edit those, not this file.

/**
 * The lines Hellcraft's characters speak aloud (ElevenLabs voices; the script is tools/audio/voices.py). A line in the
 * message box whose text is one of these plays its clip as it comes up (DialogueHud in the client sources). The sounds
 * aren't registered: the client plays them by id from the mod's sounds.json.
 */
public final class VoiceLines {{
	private VoiceLines() {{
	}}

	/** A voiced line: its sound and how long it plays (ticks). */
	public record Voice(Identifier sound, int ticks) {{
	}}

	private static final Map<String, Voice> LINES = new HashMap<>();

	private static void put(String text, String event, int ticks) {{
		LINES.put(text, new Voice(HellcraftMod.id(event), ticks));
	}}

	static {{
{rows}
	}}

	/** The voice for a line's exact text, or null if it isn't voiced. */
	@Nullable
	public static Voice of(String text) {{
		return LINES.get(text);
	}}

	/** Whether a line's text is voiced. */
	public static boolean voiced(String text) {{
		return LINES.containsKey(text);
	}}

	/** Every voice (for the tests). */
	public static Collection<Voice> all() {{
		return LINES.values();
	}}
}}
"""
    with open(JAVA, "w") as f:
        f.write(java)
    print(f"{len(entries)} voice lines from {len(VOICES)} voices")


if __name__ == "__main__":
    main()
