# Ancient Warfare 2: Reforged - details

The longer notes behind [README.md](../README.md).

## Requirements

- Minecraft 1.21.1 and NeoForge 21.1.122 or newer (tested with NeoForge 21.1.265 and 21.1.266, the test suite also run on
  21.1.122). No other mods are needed. Older NeoForge versions loaded the mod before 2.0.0, but structure biome picks
  were off, and on the very first 21.1 builds the napalm charge could not be crafted.
- The same jar on the server and on every client.
- Mod id `ancientwarfare`. Do not keep an older `ancientwarfare-*.jar` next to it.
- A server that loads the bundled structure pack should have 4 GB of memory or more.

## What is in, and what is not

In: worksites and torque power, the warehouse, NPCs with orders (workers, soldiers, couriers, traders, priests,
bards, siege engineers), factions and their NPCs, structure scanning and building, world-generated structures and
towns with the bundled template pack, stationary siege weapons with NPC crews.

Removed in 2.0: research. No item needs it, and the research book, the research station, the quills and the research
notes have no function.

Not ported from 1.12: mobile siege weapons, boats, the battering ram, the chest cart, vehicle upgrades and vehicle
armour.

`CHANGELOG.md` lists the changes build by build.

## Claimed structures

Generated chests and containers of a structure stay locked, and its blocks are slow to dig, until a player gets in:

- A structure or town without a capital hall opens for a player when every one of its protection flags is claimed by
  him or by someone friendly with him (teammates, allies and friends). The claim of each flag is saved with the
  structure, also while its chunk is unloaded.
- A capital town with its hall opens for the hall holder and everyone friendly with him. Anyone else needs every flag
  of the town. While the hall is unclaimed its chests are locked and its blocks slow to dig across the town's footprint, also where it has no flag, from 3 blocks under the town's ground to 37 above
  it. Cellars and catacombs deeper than that and the tops of taller towers are not covered.
- A click on a locked container says on the action bar what is missing: the capital hall, whose capital it is, or the
  number of flags left.
- While hostile faction NPCs of the structure are alive, its generated containers stay shut even for a player who
  holds the flags, as before, and the action bar says which faction holds it.

## Config switches

The improvement switches and the other settings are described in [CONFIG.md](CONFIG.md).

## Known issues

- Some sounds of the original are silent or replaced. Sound files of third-party or unclear origin were removed
  (list: `tools/licensing_dropped_sounds.txt`). Some NPC hurt, death and attack sounds now use Minecraft's own
  sounds; the protection-flag claim and many structure ambience sounds (for example in Nogg markets, the Empire
  cathedral and the Cthulhu temple) are silent.
- Some textures differ slightly from the original where pixels copied from Minecraft were redrawn or replaced by
  Minecraft's own textures (builder, altar and totem bottoms, banner poles, a few machine and gate textures).
- Kept from the original on purpose:
  - Siege weapons: with mouse aim on (key C, on by default) the R / F keys seem to do nothing, because the mouse
    sets pitch or power every tick. The ammunition count shown is one lower than what is loaded after a shot, and
    the last round of a stack is fired only after the inventory is touched.
  - The worksite "Sides" screen maps block faces to the worksite's inventories for hoppers and pipes; worksites do
    not push items out by themselves.
  - Warehouse: storage blocks and the controller expose nothing to pipes and other mods. The Warehouse Interface
    does, through its own 9-slot buffer and its filters. New in this port, the Warehouse Port also does: linked to a
    warehouse, it offers pipes and hoppers the same items on every side, set to In (items go into the warehouse), Out
    (up to 54 slots that show what the warehouse holds) or Both, with its own filter and without worker energy.
  - Torque distributors only take input from the back.
  - Faction cavalry and mounted archers made with `/summon` get no horse unless the command adds `{horseLives:1b}`;
    the ones from structure spawners have their horses.
- Minecraft 1.21 behaviour: a rider's body follows its horse, so an NPC that looks sideways sits turned on its
  horse (in 1.12 the horse turned with the rider).
- Research leftovers: the archivist chest no longer gives the research book. Two structures still hold one in a chest
  as fixed contents: a wooden quill in one of the coven witch houses and a research note in the town hall of unwalled
  Empire towns.
- The in-game manual describes 2.0 in English, German and Simplified Chinese, the new 2.0 sections included.
- Town borders at render distance 4: seen from outside, the far half of a large border box may not be drawn.
- Recruit ability cooldowns are not saved: a recruit that loads starts ready.
- Envenom from a Nogg Wizard (Ars Elemental) only re-applies Poison, because the casts come at least 5 seconds apart.
- Item stand-ins in creatures' hands are plain items of the same kind. Only plain chests are filled from loot tables.
- Not every screen and animation has been checked by a person yet. Please report anything that looks wrong.

## Using 1.12 structure templates

The bundled template pack loads by default (`load_default_structure_pack` in `ancientwarfare-structure.toml`).
Your own 1.12 templates (`.aws`, town templates `.awt`) go into `config/ancientwarfare/structures/included/`. They
are converted when loaded, and the files are not changed. Blocks, creatures and items of mods that are not installed
take their new name or a stand-in where `content_map.json` has one, and are left out otherwise. A template made for a
mod that is not installed loads only when every missing part has a new name or a stand-in from another installed mod.
`/awstructure missing templates` says which templates loaded and why each other one stayed out. A template in that
folder with the same name as a built-in one replaces it, and the log says so. A file that cannot be read is left out
with an error that names it. Templates scanned in game are saved to `config/ancientwarfare/structures/export/`, or
straight into `included/` when the scanner is set to include them (a file of the same name there is overwritten).

## What to put in a problem report

Open an issue at https://github.com/Mahd-Labs/AncientWarfare2-Reforged/issues, not with the original authors. Say
what you did, what you expected and what happened; which build; single player or server; new or existing world;
which other mods. Attach `logs/latest.log` (and `logs/debug.log` if you have it) from the side where it happened,
any file from `crash-reports/`, and a screenshot for anything visual. For a structure or town, add the
coordinates (F3).

## Building from source and the tools/ scripts

Needs a Java 21 JDK. In the source tree:

```
./gradlew build          # compile
./gradlew releaseJar     # the release jar, in build/release/
```

The scripts in `tools/` regenerated or converted some shipped resources from the 1.12 sources; they are not needed
to build. They read the 1.12 Ancient Warfare 2 sources from `AW2_112_SOURCE` and, where needed, decompiled
Minecraft 1.21.1 sources from `MC_SOURCES`.
