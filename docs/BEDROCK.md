# Bedrock players on a Hellcraft server

Started 2026-12-21. Stage 1 (guests) shipped in 3.7.1. Stage 2 (through Geyser itself) was tested on 2026-12-25 with Geyser 2.13.0 and a
scripted Bedrock client; nobody has yet looked at it on a real Bedrock device.

## How it fits together

Bedrock players join through **Geyser**, a proxy that speaks Bedrock to them and Java to the server. To the server they look
like a plain Java client. They can't install Hellcraft, so the server has to send them only what a plain client knows. That is
what **guests** are. **Floodgate** lets them join without a Java account and tells the server who came from Bedrock.

## The setting

`/hellcraft config guests <value>`

| Value | Who may join without the mod |
|---|---|
| `off` (default) | nobody, as before |
| `bedrock` | Bedrock players (needs Floodgate on the server) |
| `all` | anyone, plain Java clients too (for testing) |

Players with the mod still join at exactly the server's version, and what they are sent doesn't change.

## What a guest gets (stage 1, built)

- **Blocks, items and sounds**: vanilla look-alikes. An item keeps its Hellcraft name, and its powers still work.
- **Creatures**: a vanilla one at the real one's height, with its name over a boss. The further hit boxes (Cerberus's heads,
  Geryon's tail, the Emperor's hands and faces) can be hit.
- **Danger marks**: outlines in red, white or purple dust, with a second outline growing to show when the blow lands.
- **Words**: dialogue and tips in chat, short status words on the action bar, headlines as titles.
- **Journal**: `/guide` opens it as a book; `/guide <number or word>` opens a page.
- **Fighting**: vanilla attacks and shields (blocking a white blow in time still staggers a boss). Right-click looses a full hell
  weapon's Blood Art; sneak and right-click swears the Blood Oath.

## What a guest doesn't get yet

- Hellcraft's look: the models, their animations, textures, music and sounds.
- The compass, the minimap, the Map of Hell, waymarks, cutscenes and trial lights. Paradiso's trials are therefore hard to follow.
- The roll, the weapon guard and parry, and combos. Tips in some fights still say "roll".
- Creative mode is for staff with the mod only: a guest in creative who moves a Hellcraft item turns it into its look-alike.

## Next stages

2. **Geyser itself**: tested with a scripted client (see below). Left: a real Bedrock device, to see how the scaled creatures, the dust marks
   and the inscriptions look, and how the fights feel by touch and on a controller.
3. **A Bedrock resource pack** with Hellcraft's blocks and items through Geyser's custom item and block mappings, then sounds and
   music, then the bosses' models through its custom entity API (new, and marked experimental when last read).
4. **Menus and finding the way**: the Blood Altar, travel and Journal as Bedrock forms (Floodgate), a boss bar or action bar compass,
   and trial lights as particles. The compass and the lights would help plain Java guests too.

## Geyser and the Minecraft version

Geyser 2.13.0 (first build 2026-12-25) speaks **Minecraft 26.4.1** only, and 26.4 and 26.4.1 can't connect to each other (protocol 778 and
779). So a server with Bedrock players has to run 26.4.1, and its Java players too. Hellcraft is built for 26.4.1
since the 3.7.4 beta; stable 3.7.3 is for 26.4, so it can't take Bedrock players.

To let Bedrock players in:

1. Copy the world first: once opened in 26.4.1 it shouldn't go back to 26.4.
2. Move the server to Minecraft 26.4.1 with the Hellcraft 3.7.4 beta, and every Java player too.
3. Put Geyser-Fabric and Floodgate-Fabric (from geysermc.org/download) in the server's `mods` and start it once.
4. Set `auth-type: floodgate` in `config/Geyser-Fabric/config.yml` (it may start as `online`), and open port 19132 for TCP and UDP.
5. Restart, then run `/hellcraft config guests bedrock`. Bedrock players add the server by its address and port 19132.

## How it was tested

A plain Minecraft 26.4 client on a local dedicated server in an Inferno world: every Hellcraft creature at once, ten of its blocks, every
guardian's lair, Minos fighting on his own, all of Lucifer's phases, blows on a boss, a Blood Art, a shield raised at a boss's hit
box, and a player with the mod beside the guest. `/hellcraft debug test guests` checks that everything has a stand-in.

Through Geyser (2026-12-25): a 26.4.1 server with Hellcraft, Geyser 2.13.0-b1354 and Floodgate 2.2.8-b72, `guests` on `bedrock`, and a
Bedrock 1.26.70 client written with the `bedrock-protocol` library, which logs what it is sent but draws nothing. Geyser's check of the
Xbox sign-in was off for it, and it came in over RakNet, not NetherNet (the way Geyser 2.13 lets players in by default). It joined, and got: the stand-ins at their scales with the bosses' names, every guardian's fight and
Lucifer's (boss bars, dust in the marks' colours, speech, titles), the Blood Altar and travel menus as chests, item names and lore, blows and a
Blood Art that hurt, and the Journal as a book.

Found and fixed: Hellcraft's own entity event (`SoulMonster.SPECIAL`) isn't one Geyser knows and its packet failed; guests now get the attack
event. Lessons that name one of the mod's keys are no longer given to guests, whichever they are.

## Known limit: Paradiso

Bedrock can't show blocks above y 512, and Paradiso is 1,024 high with a sphere every 96 blocks from y 64. From Jupiter (y 544) up,
Geyser can't send the islands, the Seraph's included. Not solved yet.
