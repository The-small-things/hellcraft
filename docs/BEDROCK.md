# Bedrock players on a Hellcraft server

Started 2026-12-21. The first stage (guests) is built; the rest waits for Geyser to support Minecraft 26.4.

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

2. **Geyser itself**, once a release supports 26.4: a test server with Geyser and Floodgate, a real Bedrock client, and `guests` on
   `bedrock`. Check joining, the scaled creatures, dust marks, the book and chests.
3. **A Bedrock resource pack** with Hellcraft's blocks and items through Geyser's custom item and block mappings, then sounds and
   music, then the bosses' models through its custom entity API (new, and marked experimental when last read).
4. **Menus and finding the way**: the Blood Altar, travel and Journal as Bedrock forms (Floodgate), a boss bar or action bar compass,
   and trial lights as particles. The compass and the lights would help plain Java guests too.

## Geyser and 26.4

On 2026-12-21 Geyser's newest release (2.12.2) supports Java up to 26.3. Its 26.4 work is an open pull request ("Feature: 26.4 / API
2.13.0"). Floodgate for Fabric has a 26.4 build.

## How it was tested

A plain Minecraft 26.4 client on a local dedicated server in an Inferno world: every Hellcraft creature at once, ten of its blocks, every
guardian's lair, Minos fighting on his own, all of Lucifer's phases, blows on a boss, a Blood Art, a shield raised at a boss's hit
box, and a player with the mod beside the guest. `/hellcraft debug test guests` checks that everything has a stand-in. **Nothing has been tested
through Geyser or on a Bedrock device.**
