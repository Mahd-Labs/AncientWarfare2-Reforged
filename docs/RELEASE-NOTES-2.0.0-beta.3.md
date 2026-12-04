# Ancient Warfare 2: Reforged 2.0.0-beta.3

Released on 2026-12-03.

The third beta of the 2.0 redesign. **Back up first:** a world opened in a 2.0 beta cannot go back to 1.0.x. 1.0.1 stays the stable file.
Worlds from 2.0.0-beta.2 load as they are.
Client and server of beta 2 and beta 3 work together (network version 3, unchanged). A player still on beta 2 sees some new beta 3 messages in English. Beta 2 still describes most of the 2.0 features: [RELEASE-NOTES-2.0.0-beta.2.md](RELEASE-NOTES-2.0.0-beta.2.md).

## New: structures from missing mods

Many structure templates were made for 1.12 mods that are gone or renamed. Their blocks, creatures and items used to be left out, which left holes, empty rooms and empty chests. Now:

- **Renamed blocks, creatures and items** are placed under their new name when the mod's current version is installed. For example Ice and Fire Community Edition (gold piles, dragons in their colour), Pam's HarvestCraft 2 and Reliquary Reincarnations.
- **Stand-ins:** a missing block takes a similar block of another installed mod, or a vanilla one. One choice per structure, and one per town, so a town's houses and walls match. Blends such as burnt lair ground mix their blocks. Never a block of value: no enchanting tables, lodestones, respawn anchors, ores or spawners. Treasure piles without Ice and Fire become carpet.
- **Creatures** take a stand-in of the same kind (hostile, peaceful or boss), of similar strength and size. A stand-in may be up to 0.2 blocks wider or taller than the old creature. Ghasts, giants, withers, ender dragons and wardens are never used, and dragons appear only with Ice and Fire. Mob spawners of missing creatures spawn the same stand-in, fewer at a time when it is stronger. A 1.12 Ice and Fire dragon spawner spawns the Community Edition dragon in its colour.
- **Chest slots** whose item is missing are filled when the chest is placed, from one loot table roll per chest: the structure's faction table, else the vanilla dungeon chest table. The installed pack's loot modifiers join in, so the pack decides what is found, things of value included. The same chest in the same world gets the same loot. Survival builds leave these slots empty. Slots with real or renamed items keep them. A stand-in item or the egg of a missing mob stays in its own slot, also in the trades of traders.
- **Items** in creatures' hands and armour, in traders' trades and in chests with their own loot settings take a plain stand-in of the same kind. Never anything of value: no ores, ingots, gems, enchanted books, diamond or netherite gear, totems or other rare finds. A spawn egg of a missing creature becomes the egg of its stand-in.
- **Templates made for a missing mod** now load when every missing part has a new name or a stand-in from another installed mod. A vanilla stand-in alone never lets one in.
- **Newer vanilla biomes:** meadows get the structures of plains, cherry groves those of flower forests and mangrove swamps those of swamps, Undead graveyards included.
- **More Biomes O' Plenty biomes get structures:** snowy coniferous forests, snowy fir clearings and snowy maple woods those of snowy taiga, Norska towns included. Coniferous forests, fir clearings and fields those of taiga, tropics those of jungle, wasteland steppes those of wasteland, crags those of stony shores and auroral gardens those of frozen oceans and rivers. Pack makers find these rows in the new `biome_extras` section of `registry/structure/substitutions.json`.
- **Biomes of missing mods (issue 7)** in a template's biome list are filled by kind (swamp, forest, desert...) instead of being skipped. Templates that list vanilla biomes also take modded biomes of the same kind.
- **Survival builds** list the stand-ins in the drafting station's resources, show them in the builder's preview and place them. Adding a mod halfway does not change a build's stand-ins. A stand-in whose mod is removed is left out.
- Only new chunks are affected. Placed structures never change.

## New: how claimed structures open

A structure keeps its generated chests locked, and its blocks slow to dig, until you get in. What gets you in changed:

- **Every flag counts.** A structure or town with several protection flags opens for you when every one of its flags is claimed by you or your side (teammates, allies and friends). Before, only the flag whose chunk had loaded last counted, so the answer could change after a restart.
- **Capital towns with their hall:** the hall decides. The player who claimed the hall, and everyone friendly with him, can open the town's chests and dig there without claiming each flag. Anyone else gets in only by holding every flag of the town. While the hall is unclaimed its chests are locked and its blocks slow to dig across the town's footprint, also where it has no flag, from 3 blocks under the town's ground to 37 above it. Cellars and catacombs deeper than that and the tops of taller towers are not covered.
- **Claims are remembered.** The structure keeps each flag's claim, so a flag far away in an unloaded chunk still counts as it was when last seen.
- **The game now tells you why a chest stays shut.** Clicking a locked chest or container says on the action bar what is missing: claim the town at its capital hall, whose capital it is when someone else holds the hall, or claim every flag of the place with the number of flags left. Before, a click mostly did nothing at all.
- **Locked chests look locked.** Digging a locked chest, barrel or other container of a structure is now slow on your screen as well, instead of looking as if it breaks and then coming back. A chest kept shut by hostile faction soldiers that are still alive now says so.
- **Claiming a flag while others are unclaimed** still says "You have conquered" and now adds how many flags are left before the chests open.

What this changes in an existing world:

- Old worlds load as they are. Each flag joins its structure's record the first time its chunk loads.
- **You may lose access** in a structure where you claimed only some of the flags. Before, you got in whenever your flag happened to be the last one loaded. Now you need every flag.
- **In a capital with its hall,** players who got in only through a flag claimed by someone the hall holder is not friendly with lose that access, unless every flag of the town is theirs or their friends'.
- **Generated chests of a structure whose recorded flag lay in an unloaded chunk** were open to everyone before. They now lock once a flag's chunk has loaded (the flag then joins the structure's record) and stay locked until the flags are claimed.
- **The hall holder and his friends gain access** in their capital even where they never claimed a flag.

## New: your own NPC skins

- Png files in `config/ancientwarfare/npc/skins` are NPC skins again, as in 1.12. Name them for an NPC type in a `skin_pack.meta` file there (`worker=my_worker.png`), or pick them as custom skins in the NPC's skin screen. Each player needs the same files, the server does not send them. See CONFIG.md.

## New: a builder preview you cannot mistake

- The preview of the survival and creative structure builders is now tinted blue and see-through. Before, it looked like a real building in the wrong place. The client setting `preview_tint` (0.7) sets how strong, 0 brings back the solid look.

## New: guaranteed capitals

Faction capitals no longer depend on a lucky town roll. The mod now plans them in new land.

- The world is divided into capital regions of 2048 x 2048 blocks. In every 3 x 3 block of regions (6144 x 6144 blocks) the mod plans one walled capital of each faction, Empire, Norska, Nogg, Sarkonid and Undead, where it finds fitting free land. A faction can end without a capital in a block of regions when no fitting free land is left.
- The spots come from the world seed. They are planned when the first new chunk of a block of regions is generated, and only where the capital's whole square is still ungenerated. A capital looks first in its faction's own biomes, then in similar ones, then on any land that is not ocean, river, beach, stony shore, mountain peak, mushroom fields or cave.
- A capital is built after land of its square first generates, once one of the two build slots is free and no player stands in its town area. It is built at the town's smallest size, with walls and buildings, and with its capital hall while `capital_halls_enabled` is on.
- While you stand in a waiting capital's town area, its build waits. If you place or break a block by hand anywhere in its square, or use a bucket that changes a block there, the capital moves to another spot. These are not noticed: explosions, pistons, flowing water and lava, tool actions such as stripping logs, making paths or tilling, changes by mobs, and blocks that break at once or can be replaced, such as grass, flowers, snow layers, torches, redstone wire, slime blocks, scaffolding and TNT. A capital can be built over those.
- Distances: two guaranteed capitals are at least 1440 blocks apart. An ordinary town keeps at least 400 blocks from a guaranteed capital of its own faction, and 800 blocks from one of another faction, also when the town has no faction. Ordinary towns are still at least 1440 blocks from each other.
- A walled capital of the faction that already stands in that block of regions when it is planned, made by town generation or by `/awtown generate`, counts for its faction.
- Overworld only, and only while town generation is on.

What this changes in an existing world:

- **The update switches guaranteed capitals on.** A capital is planned only where its whole square is new land, so capitals appear in land nobody has explored yet. In a well explored block of regions a faction can end without one.
- A world keeps the region size it had when its first capital plan was made.

Finding them: operators can use `/awcapital locate <faction>` and `/awcapital locate`, see Commands.

Switching it off: set `capital_regions_enabled` to false in `ancientwarfare-structure.toml`, section `a_world-gen_settings`. No new capitals are then planned or built, and their reserved squares are free for other structures and towns. Capitals already built stay.

## New: structures step into the terrain

Ground structures placed by world generation now meet the land around them in steps instead of walls and boxes.

- **A slope instead of a box.** Above a structure the terrain used to be cleared in a straight 50-block box, which left a cut in hills. Now it is cleared to 3 blocks over the structure's top and one block higher per block outward. A site with more than `structure_max_overhead` (8) blocks of terrain above the structure on its sampled columns is not used.
- **A wider edge.** Ground structures get a smoothing border of at least 3 blocks, as wide as the height difference at their edge up to 8. A template's own larger border wins. The setting is `structure_min_blend_border` (on).
- **Small steps, no floods.** Around the structure the border and the slope keep the step between straight neighbours to 2 blocks (or the natural step there). Diagonal neighbours are not counted. At the structure's own edge a higher step can remain, see Known limits. They never take away a block next to water or lava. Where the height difference is too large to step down, they do less at that side.
- **More room.** A new ground structure keeps at least 10 blocks (or its border, if larger) from other structures and towns, the full width its smoothing, cut and tree clearing can reach.
- **Room between structures.** A single structure is not placed within `structure_min_distance` (48) blocks of an existing structure, measured edge to edge in x and z at any height, so flat land is less crowded. A refused site is an ordinary failed try. Towns, capitals and the buildings of a town are not held to it, and a structure keeps the same distance from a town's area as before (10 blocks for a ground structure).
- World generation only, in new chunks. Commands, the drafting station and the builders are not changed, and towns and capitals are built as before. With both settings off, the old checks and the old box come back.

## Fixes

- **Resource packs (issue 8):** changing resource packs in game, or any resource reload after start-up such as F3+T, failed with Ancient Warfare installed in 1.0.x and in beta 2. The game removed all selected packs and dropped to the title screen, out of the world when you were in one. Now it works. Packs chosen before the game started always worked. On 1.0.x, set the packs in `resourcePacks` in options.txt before starting the game and do not open the Resource Packs screen in game.
- `/awstructure reload` with players online could run a server out of memory. It now sends the players only the new list of templates.
- Town templates in `config/ancientwarfare/structures/included`: a file with a bad value or a line with missing parts is now left out with an error that names the file, the line and the reason, and every other template loads. Before, the mod failed to load, or `/awstructure reload` left the server without templates until a restart.
- Registry overrides in `config/ancientwarfare/registry`: a file that is valid JSON but fails partway is now left out with an error naming it, and the built-in file is used instead. Before, half of the override was kept and the built-in file was skipped.
- A template in `config/ancientwarfare/structures/included` with the same name as a built-in one still replaces it, and the log now says so in one line.
- Structures in snowy forests no longer stand on a pillar at tree-top height. A snow layer on leaves or logs is no longer taken for the ground.
- Siege weapons manned by faction NPCs never hurt NPCs of other factions, and their shots vanished without a sound. Now a faction crew hits the factions it is hostile to and spares its own and those it is at peace with. A shot that spares someone flies on past them and can hit an enemy behind. With friendly fire off, this also holds for the shots of your NPC crews past your own NPCs.
- With the `allow_friendly_fire` setting on (it is off by default), siege shots of an NPC crew now hurt NPCs of their own side in the line, as the setting says. Before, the shot stopped on such an NPC without any damage and vanished, so the enemy behind was spared too. Melee and bow arrows are not changed by the setting: they still spare NPCs of the own side, except siege engineers, which anyone can hit.
- No faction ever fought the lizardmen, while the lizardmen fought most factions. The faction table misspelled their name since 1.12. Now the factions that are hostile to them fight them. A copy of `registry/npc/factions.json` in the config folder that still says "lizardmen" keeps working as before. The server log names the unknown faction. Change it to "lizardman" there.
- Flowing water and lava no longer wash away mob spawners, protection flags, decorative flags, fire pits, statues, altar candles, chairs, stools, gibbets and coin stacks of structures. A spawner by a moat used to vanish and its creatures never came, and a structure whose flag was washed away could not be claimed. Already generated structures do not get their lost blocks back.

## Commands

- `/awtown generate <town>` builds a whole town where you stand, or at `<x> <z>`. Operators only. It uses the same generator as towns in a new world: walls, buildings, villagers and, for the five capitals (the Empire walled city, the walled Norska, Nogg and Sarkonid towns and the Undead walled graveyard), the capital hall. Chat says when it starts and when the town is finished.
- A capital made this way is a real capital. Defeat its soldiers and break its spawners, then claim it at the hall.
- It ignores the biome, the dimension, the protected area around world spawn, other towns nearby and the town generation setting. It refuses an unloaded place, a place without solid ground or over deep water, and an area where a structure or town stands or is within 25 blocks. `/awtown list` names the town templates you can generate.
- `/awcapital locate <faction>` (operators, level 2, also from the server console) names the nearest guaranteed capital of that faction in the block of regions you stand in and the eight around it: position, distance and whether it is built, planned, being moved to a new spot or an older capital. `/awcapital locate` without a faction lists all five for the block of regions you stand in, failed ones included. It only reads the saved plans and loads no land. It works in the overworld only.
- `/awstructure missing` prints one line that counts the missing biomes, blocks, items and creatures. `/awstructure missing biomes`, `blocks`, `items`, `entities` or `templates` lists that kind, with what each became or why it stayed out. One line at server start counts them too.

## Config

- **Fewer single structures:** the default `random_generation_chance` is now 0.04 (was 0.075). An existing `ancientwarfare-structure.toml` keeps its own value. Set it to 0.04 there, or delete the line, to get the new default.
- **Deep fill limit:** world generation no longer places a ground structure where the fill under its footprint would be deeper than `structure_max_underfill_depth` (8 blocks). Water counts from its surface, so shores and harbours still get their structures. 0 turns the limit off as in 1.12. Commands, the drafting station and the builders are not limited.
- **Terrain blending:** `structure_max_overhead` (8 blocks, 0 brings back the old box and no limit) and `structure_min_blend_border` (on, off keeps the template's own border). See CONFIG.md.
- **Distance between structures:** `structure_min_distance` (48 blocks, 0 to 256). An existing `ancientwarfare-structure.toml` gains the key with 48. 0 switches it off. Only new chunks are affected.
- Structures: `content_mapping_enabled` (on), `content_mod_priority` (the mods whose stand-ins win), `content_size_margin` (0.2, 0 is the strict size check), `structure_biomes_mod_fill` (on), `content_loot_fill` (on, off brings back the plain stand-ins in chests).
- Guaranteed capitals: `capital_regions_enabled` (on), `capital_region_size` (128 chunks), `capital_region_build_tries` (3), `capital_gap_same_faction` (400 blocks) and `capital_gap_other_faction` (800 blocks). See CONFIG.md.
- Pack makers: `registry/structure/content_map.json` and `registry/structure/substitutions.json` can be copied to `config/ancientwarfare/registry/structure/` with only the rows you change. A pin in `content_map.json` keeps a template out.

## Known limits / not tested

- **Stand-ins** were checked with a few mods installed (Ice and Fire Community Edition among them). Most other mod combinations have not been tried in a game.
- **Item stand-ins** in creatures' hands are plain items of the same kind from another installed mod or vanilla. Only the slots of plain chests are filled from loot tables. Chests with their own loot settings keep plain stand-ins.
- **Survival builds:** removing a mod while a drafting station is still collecting its resources has not been tried, and the station may then wait forever. Cancel it if that happens.
- **Town command:** tried in flat test worlds and on real terrain (a normal overworld) on a dedicated server, from the console and by a player, and in single player. Towns generated this way kept after a restart and their capital could be claimed at the hall. Not tried: large towns on steep or wet ground, the Nether and the End, and the Empire and Undead capitals made by the command.
- **Mixed versions:** a player still on beta 2 sees a locked chest that is not a full block break at normal speed and then come back, as in beta 2. A beta 3 player on a beta 2 server gets no message on a locked chest. The server's answer is what counts.
- **Terrain blending:** on steep sites a wall of several blocks can remain at a structure's edge, where the bank is too high to step down within the border. At a shore the cut can end in a straight edge, because blocks next to water are left standing. Tried in new test worlds only, not in an existing world.
- **Protection** was tested with teams and with allies set up for the test. A real FTB Teams ally has not been tried.

---
Full changelog: CHANGELOG.md.
