# Ancient Warfare 2: Reforged

<img src="docs/img/logo-banner.png" alt="Ancient Warfare 2: Reforged" width="640">

An unofficial port of the Minecraft mod Ancient Warfare 2 (2.7.0 for Minecraft 1.12.2, by Shadowmage, P3pp3rF1y and
contributors) to Minecraft 1.21.1 on NeoForge. It is not made or endorsed by the original authors. Status: 2.0.1,
the 2.0 redesign with fixes, is the stable release. 2.0.0 is the previous one. Keep backups of worlds you care about.

## 2.0: a redesigned progression

The 2.0 line changes how the mod progresses, so that working NPCs come first:
- **No research:** no item needs research, and most are made in the ordinary crafting table. The research
  book and station are still in the game but have no function and cannot be crafted.
- **NPC tiers:** NPCs are promoted to higher tiers from level 10 and keep the levels they earned as a bonus.
- **Easier to command:** a command wheel for the baton (hold H), a look-at panel for your NPCs and worksites, worksites
  that say why they are idle, and workers you can send to a worksite.
- **NPC classes:** NPCs are crafted by class and arrive empty-handed. Archers use real arrows from a quiver, and
  without arrows they shoot slower.
- **New warehouse blocks:** the Warehouse Armoury equips your NPCs with weapons, tools, armour and arrows from the
  warehouse, the Warehouse Port serves pipes and hoppers, and the Network Link is for AE2 and Refined Storage 2.
- **Shorter, smarter waits** when NPCs can't reach the armoury, a worksite or a bed, and the look-at panel says what
  an NPC is waiting for.
- **FTB Teams:** party members are teammates, mutual allies are friends. Tried on a dedicated server with two players.
- **New in beta 2:** a population cap that conquering structures raises, capital halls in the walled faction towns,
  capital recruits with their own abilities, and town hall tabs that list your NPCs and nearby unclaimed structures.
- **New in beta 3:** structures made for missing 1.12 mods are filled with renamed or similar blocks, creatures and
  items. Chest slots of missing items are filled from loot tables. A structure opens when every one of its flags is claimed by your side, a capital town when your side holds
  its hall, and a locked chest says what is missing. Spawners and furniture hold against water and lava, resource
  packs can now be changed in game, NPC skins can come from the config folder again, the builder preview is tinted,
  new ground structures step into the terrain at their edges instead of a cut box and keep 48 blocks from other structures,
  and operators can generate a whole town on command. Guaranteed capitals: new land gets a walled capital of each
  faction in every 3 x 3 block of capital regions where fitting free land is left.
- **New in 2.0.0 since beta 3:** fixes for water left inside new towns, a client crash with Sodium near torque shafts,
  tree farm shears, fish farm treasure, and windmills that vanished while on screen (flywheels and waterwheels got the
  same fix, not yet seen in a client). The research station and book can no longer be crafted, traders no longer sell
  the book. A new logo.
- **New in 2.0.1:** fixes for freezes of several seconds while exploring new land, less lag when structures, towns and
  capitals are placed, and leaving a world no longer hangs on structures that still look for a place.
- **A world opened in 2.0 cannot go back to 1.0.x.** Back it up first.

What 2.0 is for a player coming from 1.0.1, how to upgrade, and the known limits: [docs/RELEASE-NOTES-2.0.0.md](docs/RELEASE-NOTES-2.0.0.md).
The notes of the three betas, as history: [beta 3](docs/RELEASE-NOTES-2.0.0-beta.3.md), [beta 2](docs/RELEASE-NOTES-2.0.0-beta.2.md) (with the
config keys of the conquest features), [beta 1](docs/RELEASE-NOTES-2.0.0-beta.1.md) (with the config keys of the 2.0 base).

## Why this port

A friend of mine and I used this mod all the time back in the day and got up to all sorts of shenanigans. We always
talked about porting it some day, but never found the time. I decided to experiment with AI, and one of the
experiments turned into porting this mod for fun for a private modpack. I spent quite a bit more time than I thought I
would on this, and had all decisions come to me before executing. As a result, there are a few improvements. NPCs should
react a little faster to changes, aiming should be a little more precise, etc. Each one can be switched off in the
[config](docs/CONFIG.md).

## In short

- **Requirements:** Minecraft 1.21.1 and NeoForge 21.1.122 or newer, the same jar on the server and every client.
- **Not ported from 1.12:** mobile siege weapons, boats, the battering ram, the chest cart, vehicle upgrades and armour.
- **Problems:** report them at https://github.com/Mahd-Labs/AncientWarfare2-Reforged/issues, not to the original authors.
- **Building:** with a Java 21 JDK, `./gradlew releaseJar` (the jar is in `build/release/`).
- **More:** settings in [docs/CONFIG.md](docs/CONFIG.md), known issues and 1.12 templates in
  [docs/DETAILS.md](docs/DETAILS.md), and changes in [CHANGELOG.md](CHANGELOG.md).

## Licence and credits

GPL-3.0-or-later ([LICENSE.txt](LICENSE.txt)). What was changed and when: [NOTICE](NOTICE). Credits for the original
mod and its art, structures, skins, music and sounds: [CREDITS.md](CREDITS.md). The port's code was written largely
by AI agents (Claude, by Anthropic): see [AI_DISCLOSURE.md](AI_DISCLOSURE.md).

Original project: https://www.curseforge.com/minecraft/mc-mods/ancient-warfare-2
Original source: https://github.com/P3pp3rF1y/AncientWarfare2 (GPL-3.0)

Please report problems with this port on its own issue tracker, not to the original authors:
https://github.com/Mahd-Labs/AncientWarfare2-Reforged/issues
