# Boss balance (2026-12-11)

Why: Morhaf took Lucifer's true form (the Emperor) to half health wearing only iron armour and iron tools. This
pass makes Lucifer the hardest fight in the mod and gives every guardian a matching lift, using what the
well-regarded Minecraft boss mods do. Wind-up tints, the danger marks, parry windows and instant light hits are
unchanged. Every number is a config setting, and it is all untested in game so far.

## What the research found

| Mod and boss | What it does | What Hellcraft took |
|---|---|---|
| **The Illusioner** (Fqkeh): a mansion boss with 15 attacks and 2 phases | Made to be hard. The author recommends full diamond armour with Protection IV, good food and a good bow. A no-hit run is possible. [1] | Lucifer should demand endgame gear, and should stay fair (every blow readable). |
| **Ignis** (L_Ender's Cataclysm): 450 HP, 3 phases at 300 and 150 HP | At most 20 damage per hit and about 14 a second. Hits from beyond 15 blocks do less, and from 22.5 blocks none. He heals 25 HP a second with no target. Below 150 HP his shield breaks for good and he gains an Ultimate. Some attacks take a share of your max health. Netherite recommended. [2] | **Hit cap** (`bossHitCap`), **no arrows from across the pit** (20 blocks), **last stands** below a quarter. |
| **Obsidilith** (Bosses of Mass Destruction): 300 HP | At 75/50/25% it raises Obsidian Rune pillars and can't be hurt until they are broken. It heals only up to the top of its current quarter, so progress past a notch is kept. Every attack glows on the ground first. [3] | **Notch healing** (`bossNotches`). **Traitor wards**: Lucifer is sealed until the adds die. |
| **Night Lich** (Bosses of Mass Destruction): 300 HP | Rage bursts at 75/50/25%, each threshold once even if you skip past it. Minions die with it. It teleports away when you close in or break line of sight. [4] | Each ward triggers once per threshold. The traitors are discarded when the fight ends. |
| **The Masquerade** (Illager boss) | Immune while the other Illagers at the ball are alive. Four masks, each with its own attack set. [5] | The Emperor is immune while Judas, Brutus and Cassius live. |
| **Ferrous Wroughtnaut** (Mowzie's Mobs) | Immune from the front. It can only be hurt from behind for about 3 seconds after its overhead slam. Its combos lengthen as its health drops (double below 90%, triple below 60%). [6] | Fits the Emperor's existing weak points. Combos already lengthen after half health; they lengthen again in the last fifth. |
| **Maledictus** (L_Ender's Cataclysm) | A rage meter adds 20% damage for each hit it lands. [7] | **Wrath** (`bossWrath`): +5% for each blow a boss lands, up to +30%. A parry or a broken posture resets it. |
| **Ender Guardian / Harbinger** (L_Ender's Cataclysm) | Arrows bounce off until the helmet breaks, or stop working below half health. [7] | Arrows were already weak (`bossProjectileDamage` 0.4). Lucifer now ignores arrows shot from beyond 20 blocks. |

I couldn't watch gameplay videos: this container's network blocks YouTube (yt-dlp got 403 from the proxy). The
findings above come from the mods' pages and wikis only. Allow `youtube.com` in the environment's network
settings and /watch will work.

Sources:
1. https://www.curseforge.com/minecraft/mc-mods/the-illusioner
2. https://www.minecraft-guides.com/wiki/cataclysm/burning-arena/ignis/
3. https://www.minecraft-guides.com/mod/bosses-of-mass-destruction/wiki/obsidilith/
4. https://www.minecraft-guides.com/mod/bosses-of-mass-destruction/wiki/night-lich/
5. https://modrinth.com/mod/xzWsG6hc (The Masquerade)
6. https://www.minecraft-guides.com/mod/mowzies-mobs/wiki/ferrous-wroughtnaut/
7. https://www.minecraft-guides.com/wiki/cataclysm/

Why Lucifer was easy:
- His health (500, then 600) never grew with the party. Up to 12 souls shared one bar sized for one.
- Any weapon hurt him fully, and iron armour took his blows like any other armour.
- Nothing punished trading blows, or healing on a pillar or behind a wall of blocks.
- The Emperor had only one change of pace, at half health.

## Lucifer

| Change | Before | Now | Setting |
|---|---|---|---|
| Fallen Seraph health (one soul) | 500 | 700 | `luciferAvatarHealth` |
| Emperor health (one soul) | 600 | 900 | `luciferHealth` |
| Health with more souls | the same for any party | grows like a guardian's: +50% each for souls 2 to 4, +35% each for 5 to 8, +25% each after that (4 souls: x2.5) | `luciferPartyHealth` |
| His damage | 90% | 100% | `luciferDamage` |
| Weapons | any weapon did full damage | only Hell weapons (Bloodletter, Reaper of Minos, Tithe Axe) do full damage; anything else does 50%, with a reminder on screen | `luciferMortalWeapons` |
| Armour | any armour | **hellfire**: up to 40% more of each blow gets through armour with no toughness (iron, chain, gold, leather). Diamond, netherite and blood armour stop it | `luciferArmourPierce` |
| Wrath | none | +5% per blow he lands, up to +30%. A parry or a broken posture resets it; otherwise one stack ebbs away every 5 seconds | `bossWrath`, `bossWrathPerHit`, `bossWrathMax` |
| Healing | none | after 15 seconds without being hit, he heals 1% a second, but only to the top of the current tenth of his bar | `bossNotches` |
| Hit cap | none | no single blow takes more than 30 | `bossHitCap` |
| Emperor's traitors | none | at 2/3 and 1/3 health he spits out **Judas, Brutus and Cassius** (glowing wither skeletons, 50 HP + 20 per extra soul). The ice seals him until all three die, and he keeps attacking meanwhile | `luciferTraitorWards` |
| Last stands | the Seraph sped up once, at half health | Morning Star below 25%: a third less pause between strings, and the stars fall every 400 ticks instead of 600. Emperor below 20%: pauses of 9 ticks instead of 14, and 85% of his slams and swats chain into another blow | (fixed) |
| Camping | none | no building in the pit during the fight. Anyone standing 6+ blocks above the floor for 3 seconds is torn down onto the ice (4 damage). Arrows from more than 20 blocks away do nothing | `bossNoBuilding`, `bossPullsArchers` |
| Warnings | none | at the ready check, anyone carrying no Hell weapon is told. The Codex entry explains the traitors, forged arms, hellfire, wrath and notches | |

What this means for iron gear: an iron sword does half damage against 700 HP, so it needs roughly 230 light hits
for the Seraph alone. Each of his blows lands about 1.4 times harder through iron, before wrath. With the
expected gear (diamond armour and the three Hell weapons, the `lucifer` loadout kit), he takes full damage and
hellfire does nothing.

## The guardians (all of them)

- **Faster pace:** `bossTempo` goes from 0.6 to 0.7. Every wind-up still stretches to match, so the telegraphs
  read the same, just quicker.
- **Wrath, notch healing and the hit cap**, the same rules as Lucifer's.
- **Forged arms** apply to Vulcan and the Seraph too: by the journey order, you reach them after Lucifer's pit.
- **Last stand** below 25% health (`bossLastStand`): 20% shorter pauses between attacks, a "Last stand!" notice
  that says plainly what changes, and one themed change per guardian:

| Guardian | Circle | Last stand |
|---|---|---|
| Minos | II, Lust (the judge) | His tail sweeps round twice in a row: jump, then jump again |
| Cerberus | III, Gluttony | He devours: every blow he lands heals him 2% of his health |
| Plutus | IV, Greed | His gold rain falls twice as thick: four extra red circles round each soul instead of two |
| Phlegyas | V, Wrath (the Styx) | The sullen rise every other blow: hands through the red circles |
| The Furies | Dis | Medusa gazes 40% more often |
| Farinata | VI, Heresy | His tombs blast three rounds instead of two |
| The Minotaur | VII, Violence | He charges three times in a row instead of twice |
| Geryon | VIII, Fraud | Four false faces instead of two |
| Vulcan | the Forge of Dis | The forge's seams burst every 160 ticks instead of 260 |
| The Seraph | Paradiso | The heavens turn every 180 ticks instead of 280 |

## Config migration

Config version 7 moves `luciferAvatarHealth` (500 to 700), `luciferHealth` (600 to 900), `luciferDamage`
(0.9 to 1.0) and `bossTempo` (0.6 to 0.7), but only where a server still has the old default. A value an admin
chose is kept.

## Tests

- `/hellcraft debug test balance` checks the notch maths, hellfire (iron versus diamond), the wrath ceiling, the hit
  cap and the party health. The smoke test runs it.
- The smoke test now also deals the Emperor 400 damage, checks that the traitors come out and seal him, kills
  them, and checks that the seal breaks.
- `/hellcraft boss lucifer status` shows `warded=` and `wards=`.
