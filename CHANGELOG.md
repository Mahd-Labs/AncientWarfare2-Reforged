# Changelog

## 2.7.0-reforged.2.0.1 (2026-12-28)

- Less lag while new terrain generates: a structure looking for a place read the ground of chunks that were generated but
  not loaded yet, and the server waited for each of them, also when the place was refused in the end. It now reads the
  generated ground directly. With `background_attempt_chunks` off it works as before.
- Less lag when a structure is placed in a dense forest or jungle: the trees on its site are now cleared a few
  blocks at a time within the time limit per tick (`budgeted_placement`, `placement_ms_per_tick`).
- Freezes of several seconds while exploring fixed: when the terrain for a large structure (most of all the giant
  islands in deep ocean) was not ready after 20 seconds, the game generated all of it at once, up to 200 chunks. Such
  a structure now lets the others go first and tries again later, up to five times.
- Freezes while a structure is built at the edge of new terrain fixed, most of all in forests and with other mods
  installed: clearing the last tree block could make the game generate the next chunk at once.
- Large structures look at a few spots of their border first. When these rule the place out, the rest of the terrain
  is not generated for them any more.
- Leaving a world or stopping a server no longer hangs for 10 to 20 seconds on structures and towns that still look
  for a place. They are saved with the world and continue at the next start.
- A world that is closed while new terrain is still being generated could hang on saving for ever (a fault in Minecraft
  itself, also without this mod). With `background_attempt_chunks` on it closes properly.
- Short stutters when a new territory is laid out are smaller.
- Stutter of about half a second in large mod packs when a faction capital starts to build fixed: the ground heights
  around it are worked out in the background first.
- Worlds, clients and servers of 2.0.0 work with 2.0.1 as they are. The network version is unchanged (3). The fixes
  are on the side that runs the world: the server, or your own game in single player. Config files keep their values.

## 2.7.0-reforged.2.0.0 (2026-12-13)

- New mod logo in the mod list: pixel art made for this port.
- Client crash with Sodium near torque shafts fixed (issue 9, "Tried to access render state from outside the main
  render thread", for example three shafts joined in a row). Joined shafts still change their look when a shaft next
  to them is placed or removed.
- Tree farm with shears (issue 10): sheared leaves vanished with nothing in the farm, and each one cost a full
  activation. Each sheared leaf now gives the leaf block's own item into the farm, the same item a player's shears
  give (also for modded leaves), for the energy of a normal leaf chop. Sheared leaves give no saplings, as in the
  original mod. A farm without shears works as before.
- Fish farm treasure fixed: the farm never gave fishing treasure (name tags, saddles, enchanted books and the like).
  It now picks junk, treasure or fish with the original mod's odds (junk 10, treasure 5, fish 85, the fortune upgrade
  raises treasure and lowers junk).
- Windmills, flywheel stacks (with their top spindle) and waterwheels stay on screen while part of them is in view, as
  in the original mod. Before, they vanished as soon as their control block left the view. Windmills also stay on
  screen with Sodium and Entity Culling at their default settings.
- Water left inside new towns fixed (issue 7): a town built where water stood above its ground level kept that water
  as a sheet over the courtyard, and waterlogged blocks kept their water. The town clearing now removes water and
  lava from the town floor up, as the original mod did. Towns that are already generated keep their water.
- Research has no function in this version. The research station, the research book and the five quills (the
  researcher's tool) can no longer be crafted. Traders no longer sell the book or the quills, also traders from
  structures and in existing worlds. No loot table gives the book, quills or research notes any more (the research
  note table stays only for chests in old worlds that name it). Two structures still hold one as fixed chest contents:
  a chest in one of the coven witch houses has a wooden quill, and a chest in the town hall of unwalled Empire towns
  has a research note. Stations, books, quills and notes already in a world stay. Their tooltip says they have no
  function in this version, and so do the JEI pages of the station and the book and the Engineering Bench's book
  slot. The core creative tab shows the wooden hammer instead of the research book.
- The in-game manual is brought up to 2.0 in English. It no longer sends players to research, the Engineering Bench
  for ordinary recipes, RF, driving siege weapons, armour and upgrade items for vehicles, Empire coins or the
  Researcher and Siege Engineer spawners, and many old names, numbers and screen names are corrected. New short
  sections cover conquest and the Scout tab, the population cap, capital halls, beds and town borders, the command
  wheel, NPC tiers and promotion, the Warehouse Armoury, the Warehouse Port and the Network Link. The German and
  Simplified Chinese manuals have the same changes and the same new sections. A player who has an old copy
  of the manual under `config/ancientwarfare/registry/manual` keeps its old text until they delete that copy.
- 22 blocks that had no name of their own (warehouse storage, the torque blocks and generators, the flywheel
  blocks, furniture, coffins, braziers and a few more) now have one. A routing order's point list showed
  `tile.warehouse_storage.name` for a storage block, and other lists that name a block did the same. The names are in
  English, and in the other languages that already name the matching item.
- German, French, Dutch, Russian, Japanese, Simplified Chinese and Traditional Chinese have an entry for every English
  key of the game text. Translations added or changed in 2.0 are machine translated.
- A private mailbox now opens only for the player who placed it and for server operators (permission level 2 and up),
  not for team mates. Anyone else who clicks it gets "This private mailbox belongs to another player." on the action
  bar, and the server refuses the screen to them. A player who has the box open when it turns private loses the
  screen. Before, anyone could open a private box. Public mailboxes, and a mailbox with no owner, open for everyone as
  before. Private covers the mailbox screen, its names and its switch. It does not lock the items away: a hopper on
  the box, a courier of a team mate and breaking the block reach them as before.
- The mailbox's Private switch is for the owner and operators. For another player at a public box it is greyed with
  "Only the owner can switch this.", and the server ignores the switch from them. Anyone can still switch a box that
  has no owner.
- Config comments say which keys do nothing in this version: `rf_energy_conversion_factor` (no RF support),
  `include_research_in_chests` and `npc_max_level` (the per-kind level keys replace it). The research section and
  its two keys say that only the kept Research Station reads them. Keys and defaults are unchanged.
- The command block in the pirates' haunted coast house template uses the 1.21 `setblock` syntax. The old command
  with a 1.12 block data value is not valid in 1.21.
- Claiming a protection flag names the structure with spaces, as the town hall's Scout tab does ("You have conquered
  Empire Small Colony"), not by its template id. The line teammates get ("... conquered ... for your team.")
  does the same.
- Two refused flag claims now say why on the action bar. Part of the structure in a chunk that is not loaded: "Can't
  conquer yet: part of this structure is not loaded. Stand nearer its middle and try again." A flag in no
  structure: "This flag is not in a structure. There is nothing to conquer here." Before, both refused in silence. A
  flag that a player already holds still refuses in silence.
- Routing order screen: the help line warns when the selected point is a Warehouse Port set to Out only on a route
  that puts items in ("Out only port. Set it to In only or In and out."), and when the chosen face of a block has no
  item slots ("A courier can't use this face of this block."). Mailboxes and worksites get no face warning. On a
  mailbox the side button's second line says "On this block that is its ... face." instead of calling the mailbox a
  worksite.
- Advanced spawner items: an advanced spawner given with a plain /give now opens its settings screen with the
  default settings. Before, nothing opened and the server logged an error. The shift + key screen of a spawner placer
  with a creature set now shows that placer's settings. Before, it showed empty settings, and closing it wiped the
  placer's settings.
- Release notes for players coming from 1.0.1, with the upgrade steps and the known limits, are in
  `docs/RELEASE-NOTES-2.0.0.md`.
- Worlds, clients and servers of 2.0.0-beta.3 work with 2.0.0 as they are. The network version is unchanged (3), so a
  beta 2 or beta 3 client can join a 2.0.0 server and the other way round. Config files keep their values.
- 2.0.0 needs NeoForge 21.1.122 or newer. Older versions loaded the mod before, but structure biome picks were off,
  and on the very first 21.1 builds the napalm charge could not be crafted.

## 2.7.0-reforged.2.0.0-beta.3 (beta, 2026-12-03)

- Worlds, clients and servers of 2.0.0-beta.2 work with beta 3 as they are. The network version is unchanged (3), so a
  beta 2 client can join a beta 3 server and the other way round.
- Structure templates (issue 7): a biome name that does not exist in the game (biomes of 1.12 mods, or of mods that are not
  installed) is filled by kind instead of being skipped silently. The kinds are biome tags (all of these, any of
  those, none of these) in the new registry file `registry/structure/substitutions.json`, section `biomes`, with a
  row for each of the 51 old Biomes O' Plenty names, so for example `biomesoplenty:dead_swamp` takes every biome
  tagged `c:is_swamp`. A name that exists is used exactly as before. An owner's copy in
  `config/ancientwarfare/registry/structure/substitutions.json` needs only the rows it changes: they replace the
  built-in rows of the same name. A biome list may also name a tag (`#c:is_swamp`). New structure setting
  `structure_biomes_mod_fill` (on): templates that list vanilla biomes also take modded biomes of the same kind,
  never other vanilla biomes. One log line at server start counts the missing names, and `/awstructure missing
  [biomes] [name]` lists them with what each became and the templates that name it. Only new chunks are affected.
- Structure templates: a block, item or entity of a mod whose current version renamed it (or moved it to a new
  namespace) is placed under its new id instead of being left out. The rows are in the new registry file
  `registry/structure/content_map.json`, sections `blocks`, `items` and `entities`. The first rows are the same mod's
  own renames, for example Ice and Fire Community Edition (`goldpile` -> `gold_pile`, `firedragon` -> `fire_dragon`),
  Pam's HarvestCraft 2 and Reliquary Reincarnations. An id that exists is never changed. 1.12 block properties the new
  block does not have are dropped. An owner's copy in `config/ancientwarfare/registry/structure/content_map.json`
  needs only the rows it changes. New structure setting `content_mapping_enabled` (on). The start-up line now also
  counts missing blocks, items and entities, and `/awstructure missing [biomes|blocks|items|entities] [id]` lists
  them with what each became or why it was skipped. Placed structures are never changed.
- Structure templates: a block of a mod that is not installed and has no renamed id takes a stand-in from another
  current mod (tier 2) or a vanilla one (tier 3), from the new `block_classes` section of `content_map.json`. One
  stand-in per structure, and per town for every house of a town, picked from the world seed and the position. Blends
  such as burnt lair ground mix their blocks per position. Facing, axis, half, waterlogged and layers are kept, crop age
  is scaled. Treasure piles without Ice and Fire become carpet, never gold or iron blocks. New structure setting
  `content_mod_priority` (empty): the mods listed first win over the seeded pick.
- Structure templates: an entity of a mod that is not installed and has no renamed id takes a stand-in from another
  current mod or, for low-risk kinds (birds, small sea life, vermin, wild animals, undead soldiers, raiders,
  spiders and creepers, reptiles, traders), a vanilla one, from the new `entity_classes` section of `content_map.json`.
  A stand-in must be of the same kind (boss, hostile or peaceful), of a strength within 2 and no larger. Ghasts, giants,
  withers, ender dragons and wardens are never used. Dragons without Ice and Fire are not placed. One pick per
  structure. The stand-in keeps the name, persistence, NoAI and equipment, with its health up to its own maximum.
  Mob spawners of missing mobs spawn the same stand-in, fewer at a time when it is stronger.
- Structure templates: a creature stand-in may be slightly larger than the old creature. New structure setting
  `content_size_margin` (0.2): how many blocks wider or taller it may be. 0 is the strict check of before. Goblins,
  orcs, dwarves, demons and other raiders of the old mods now find a stand-in.
- Structure templates: no vanilla stand-in of value for missing magic furniture, gems or spawners either (no
  enchanting tables, lodestones, respawn anchors, ores or spawners). The walls and street lamps of a town take the same
  stand-ins as its houses. A missing lantern that hung from a ceiling hangs.
- Structure templates: an Ice and Fire dragon placed under its Community Edition id keeps its colour from the 1.12
  template (the old number becomes CE's colour name).
- Structure templates: the mob spawners of Ancient Warfare in templates take the same new ids and stand-ins as the
  templates' own creatures. A 1.12 Ice and Fire dragon spawner spawns the Community Edition dragon, in its colour,
  instead of nothing. A stand-in never spawns more strength than the old mob did.
- Structure templates: items of a mod that is not installed and has no renamed id (in the hands and armour of
  creatures, in the trades of traders, in chests with loot settings, and in all chests with `content_loot_fill` off) take a plain stand-in of the same kind from another mod or vanilla, never one worth more than the old
  item and never anything of value (ores, ingots, nuggets, gems, enchanted books, experience, diamond or netherite gear,
  totems and other rare finds). Armour stand-ins are worn in the same slot, and missing equipment no longer moves the
  rest into other slots. A 1.12 spawn egg of a missing mob becomes the egg of its stand-in instead of a wither egg.
  Stand-ins stay common: spell loot becomes paper or a book (no blaze rods), bombs become snowballs (no TNT or fire
  charges), and an item whose worth is not known counts as common. Lost compasses no longer turn into clocks.
- Structure templates: a template made for a mod that is not installed now loads when every one of its missing blocks,
  creatures and items has a renamed id or a stand-in from another installed mod. A vanilla stand-in alone never lets it
  in. A pack maker can keep a template out with a pin in content_map.json, and /awstructure missing templates says
  which templates loaded and why each other one stayed out.
- Survival builds: a template block that takes a stand-in (from another mod or vanilla) is now listed in the drafting
  station's resources, drawn in the structure builder's preview and placed by the builder. Before, the survival builder
  left those blocks out. The stand-in is picked once when the template is chosen at the drafting station and kept with
  the builder, so adding or removing a mod halfway through a build does not mix two mods' blocks. A picked block whose
  mod was removed is left out.
- Flowing water no longer washes away protection flags, decorative flags, fire pits, statues, altar candles, chairs,
  stools, tribal chairs, gibbets and coin stacks. In 1.12 water stopped at them, and in 2.0 a flag under water could
  vanish before anyone claimed it.
- Structure templates: flowing water and lava no longer wash away Ancient Warfare mob spawners (three spawners under
  the moat of the Count's castle were lost on a running server).
- New operator command `/awtown generate <town> [<x> <z>]` generates a whole town where you stand (or at x z) through
  the same town generator as world generation, walls, buildings and the capital hall of a faction capital included.
  It says when it starts and when the town is finished, and the capital can be cleared and claimed at its hall like a
  generated one. It skips the biome and dimension lists, the spawn protection range, the distance to other towns and
  the town generation setting, but refuses an unloaded place, a place without ground and an area where a structure or
  town stands or is within 25 blocks. `/awtown list` names the town templates.
- Siege weapons manned by faction NPCs now hurt NPCs of the factions they are hostile to. Before, a faction crew took
  every faction NPC for a friend, so its bolts and shots did nothing to them and vanished silently. A crew still spares
  its own faction and the factions it is at peace with and, with friendly fire off, a player's crew still spares that
  player's NPCs and friends. A shot that
  spares someone now flies on past them and can hit an enemy or a wall behind (all ammunition, not only bolts).
- Factions: no faction was hostile to the lizardmen, while the lizardmen were hostile to most factions. The faction
  table wrote their name as "lizardmen" instead of "lizardman" (since 1.12). Now the factions that are hostile to
  them by the table fight them. A config copy of `registry/npc/factions.json` that still says "lizardmen" keeps working
  as before, and the server log names the unknown faction.
- `/awstructure reload` no longer runs a server out of memory when players are online. The reload sent every player
  each removed template and each new one in full as it went, over a thousand of each at once. Now the players get the
  new list of template names when the reload is done, and a client fetches a template again when it needs it.
- Resource packs (issue 8): adding or removing a resource pack (or any resource reload after start-up, such as F3+T) no longer
  fails with "Resource reload failed" and puts the packs back as they were. Ancient Warfare set the look of the
  flywheel storage block on every reload, which Minecraft allows only while the game starts. Since 1.0.0.
- Town templates in `config/ancientwarfare/structures/included`: a file with a value that is not a number or a line
  with missing parts is now left out with an error that names the file, the line and the reason, and every other
  template loads. Before, the mod failed to load (the error named no file), and `/awstructure reload` left the server
  without templates until a restart. Spaces around header values are ignored.
- Registry overrides in `config/ancientwarfare/registry`: a file that is valid JSON but fails partway (a value of the
  wrong type, a bad id) is now left out with an error naming it, and the built-in file is loaded instead. Before, the
  registry kept the part of the override read so far and the built-in file was skipped.
- A structure or town template in `config/ancientwarfare/structures/included` with the same name as a built-in one
  still replaces it, and the log now says so with one line naming the template and the file.
- Siege weapons with `allow_friendly_fire` on now hurt NPCs of the crew's own side in their line, as the setting
  says. Before, the shot stopped on such an NPC without any damage and vanished, so it also spared the enemy behind.
  With the setting off (the default) nothing changes. Melee and bow arrows are not changed by the setting:
  they still spare NPCs of the own side, except siege engineers, which anyone can hit.
- A structure or town with several protection flags now keeps its chests locked and its blocks slow to dig for a
  player until every one of its flags is claimed by that player or his side. Before, only the flag whose chunk loaded
  last counted, so after a restart a conqueror could find his chests locked again, or a town could open to a player
  who had claimed only one of its flags. The claim of every flag is now saved with the structure, so a flag far away
  in an unloaded chunk still counts as it was last seen. Worlds load as they are and each flag is added the first time
  its chunk loads. The generated chests of a structure whose recorded flag lay in an unloaded chunk were open to
  everyone before. They now lock once a flag's chunk has loaded (the flag then joins the structure's record) and stay
  locked until the flags are claimed.
- In a capital town with its hall, chests and digging are now open to the hall holder and to everyone the holder is
  friendly with (teammates, allies and friends, the same check the flags use) without claiming each flag. Anyone else
  gets in only by holding every flag of the town, as in any structure. While the hall is unclaimed its chests
  are locked and its blocks slow to dig across the town's footprint, also where it has no flag, from 3 blocks under the town's ground
  to 37 above it. Cellars and catacombs deeper than that and the tops of taller towers are not covered. Players who got in only through a flag claimed by someone the hall holder is
  not friendly with lose that access unless every flag of the town is friendly to them. Before, they got in whenever
  that flag was the one whose chunk loaded last.
- Clicking a locked generated chest or container now tells the player how to open it on the action bar: claim the
  town at its capital hall (or, when someone else holds the hall, whose capital it is), or claim every flag of the
  place, with the number of flags left. Before, the line was drawn
  only by the client, which does not know most such containers are locked, so mostly nothing was shown, and where it
  did show it ended in a raw "%s". Claiming a flag while others are still unclaimed adds how many flags are left before the chests open to
  the "You have conquered" line.

- Locked generated containers: the server now tells each client which containers of a chunk a structure generated,
  when the chunk is sent and again when a structure is placed in a chunk a player already sees. So digging a locked
  chest, barrel or other container that is not a full block is slow on the player's screen too. Before, the client
  drew the break at normal speed and the block came back. Player-placed containers are never listed, and a block
  replaced later loses the mark. The packet is optional: a beta 2 client still joins and behaves as before, and the
  network version stays 3. The line for a chest kept shut by a hostile faction NPC that is still alive is now sent by
  the server, with English text for a client that lacks it. Before, it was drawn only by the client, which mostly did
  not know the chest was locked, so nothing was shown.
- Structure templates: a chest slot whose item is from a mod that is not installed and has no renamed id is now filled
  when the chest is placed, from one roll of a loot table per chest: the faction table of the structure's faction
  (`ancientwarfare:chests/<faction>`, the faction most of its spawners name), else `minecraft:chests/simple_dungeon`.
  The roll goes through the installed pack's loot modifiers, so the pack decides what is found, things of value
  included. It is seeded from the world seed, the template, the structure's position and the chest's position, so the
  same chest in the same world gets the same loot, and the roll's position is the chest. Slots with real or renamed
  items keep them. Survival builds leave these slots empty and do not charge for them. `/awstructure missing items`
  lists such items as filled from a loot table. New structure setting `content_loot_fill` (on). Off gives the plain stand-in
  of before, now in its own slot (before, the stand-ins of a chest were all put into its first slot). Chests with a
  loot level and advanced loot chests get no roll. Their stand-ins and the eggs of missing mobs also stay in their own
  slot now, as do stand-ins in the trades of traders.

- NPC skins: png files in `config/ancientwarfare/npc/skins` (and its sub folders) are added to the skins again, as
  in 1.12. A `skin_pack.meta` file at the top of the folder maps NPC types to files (`type=file.png`), every other
  file is a `custom` skin. Each client reads its own folder when the game starts, the server sends no skins. A file
  that is not a readable png or has an unusable name is left out with a log line naming it. NPCs of a 1.12 world with
  such a skin find it under the same file name, unless the name holds characters other than letters, digits, spaces
  and _ - . /

- Structure builders: the preview of the structure is now drawn tinted blue and see-through, so it is not taken for
  real buildings. Before, it was drawn as solid blocks (as in 1.12). New client setting `preview_tint` (0.7) in the
  new file `ancientwarfare-structure-client.toml`, 0 draws the solid blocks of before. Blocks with their own renderer
  (for example banners or flags) in the preview are not tinted.

- Structure templates: the newer vanilla biomes meadow, cherry grove and mangrove swamp now take the structures,
  territories and towns of plains, flower forest and swamp (for the 1.12 names and the current ids), for example the
  Undead graveyards in mangrove swamps. They only add these biomes: modded biomes are still added by the kind of the
  template's own biome, never by the newer biome's.

- Structure templates: Biomes O' Plenty biomes that no template biome reached now take the structures, territories
  and towns of one vanilla anchor (1.12 names and current ids alike). The snowy coniferous forest, snowy fir clearing
  and snowy maple woods take those of snowy taiga, the Norska towns included. Coniferous forest, fir clearing and
  field take those of taiga, tropics those of jungle, wasteland steppe those of wasteland, crag those of stony shore
  and auroral garden those of frozen ocean and frozen river. The rows are in `registry/structure/substitutions.json`,
  new section `biome_extras` (template biome name -> extra biome ids). An owner's copy needs only the names it
  changes, and an empty list removes a name. Ids not in the game are skipped, and they never add other modded biomes of their own kind.

- World generation: structures in snowy forests no longer stand on a pillar at tree-top height. The site height scan
  now passes a snow layer lying on leaves or logs (a snow layer on the ground still counts), and any leaves block of a
  mod counts as leaves also when the mod left it out of the `minecraft:leaves` tag.
- World generation: a ground structure is no longer placed where the fill under its footprint would be deeper than
  the new structure setting `structure_max_underfill_depth` (8 blocks), checked on sampled columns of the footprint.
  Water counts from its surface, so shores and harbours are not refused for deep water. 0 turns the limit off as in
  1.12. Commands, the drafting station and the builders are not limited.
- World generation: ground structures no longer cut a straight 50-block box out of a hill. Above the structure the
  terrain is cleared to 3 blocks over its top and then one block higher per block outward, as a slope. A site with more
  than `structure_max_overhead` (8) blocks of terrain above the structure on its sampled columns is not used. A block
  next to water or lava is left standing, so the cut opens no flow. 0 brings back the box.
- World generation: ground structures get a smoothing border of at least 3 blocks, as wide as the height difference at
  their edge up to 8, so the edge steps into the terrain instead of ending in a wall. A template's own larger border
  wins. New structure setting `structure_min_blend_border` (on), off keeps the template's border.
- World generation: around a ground structure the smoothing border and the slope cut keep the step between straight
  neighbours to 2 blocks (or the natural step there). Diagonal neighbours are not counted. At the structure's own edge
  a higher step can remain. They never take away a block that holds back water or lava. Where the height difference is
  too large to step down, they do less at that side. A new ground structure now keeps at least 10 blocks (or its
  border, if larger) from other structures and towns, the full width that its smoothing, cut and tree clearing can
  reach. With both settings off the old checks and the old box stay.
- World generation: new structure setting `structure_min_distance` (48 blocks, 0 to 256). A single structure is not
  placed where an existing structure lies within that many blocks of its footprint, measured edge to edge in x and z
  at any height. A refused site is an ordinary failed attempt and is not tried again. Towns, guaranteed capitals, the
  buildings of a town, commands, the drafting station and the builders are not held to it. A town or capital does not
  count as a structure for it: a single structure keeps the same distance from a town's area as before (10 blocks
  for a ground structure). Only new chunks are affected. An existing `ancientwarfare-structure.toml` gains the key with 48. 0 switches it off, and then only the
  reach of the blend and the template border keep structures apart, as before.
- World generation: the default `random_generation_chance` is now 0.04 (was 0.075), so about half as many single
  structures are attempted per chunk. A world or server with an existing `ancientwarfare-structure.toml` keeps the
  value written there. To take the new default, set `random_generation_chance` to 0.04 in that file, or delete the line
  and the game writes the default back.

- Guaranteed capitals: the world is divided into capital regions of 2048 x 2048 blocks (128 chunks). In every 3 x 3
  block of regions the mod plans one walled capital of each faction (Empire, Norska, Nogg, Sarkonid and Undead) where
  it finds fitting free land. The spots are planned from the world seed when the first new chunk of that block of
  regions is generated, and only where every chunk of the capital's square is still ungenerated. The square is
  reserved at once. The capital is built at its smallest size after land of its square first generates, once one of
  the two build slots is free and no player stands in its town area. A capital looks first in its faction's own
  biomes, then in similar ones, then on any land that is not ocean, river, beach, stony shore, mountain peak, mushroom
  fields or cave. A walled capital of the faction that already stands in that block of regions when it is planned,
  made by town generation or by `/awtown generate`, counts for its faction. Overworld only, and only while town
  generation is on.
- Guaranteed capitals: two guaranteed capitals stay at least `town_min_distance` (1440 blocks) apart. An ordinary town
  keeps at least `capital_gap_same_faction` (400 blocks) from a guaranteed capital of its own faction and
  `capital_gap_other_faction` (800 blocks) from one of another faction, also when the town has no faction. Structures
  are not placed in a reserved square.
- Guaranteed capitals and players: while a player stands in a waiting capital's town area its build waits. A block a
  player places or breaks by hand anywhere in its square (larger than the town area), or a bucket
  that changes a block there, moves the capital to its next spot. Not noticed: explosions, pistons, flowing water and
  lava, tool actions such as stripping logs, making paths or tilling, changes by mobs, mod blocks that send no block
  event, and blocks that break at once or can be replaced (grass, flowers, snow layers, torches, redstone wire, slime
  blocks, scaffolding, TNT). A capital can be built over those.
- Guaranteed capitals: a build is refused when a chunk of its square was generated without it, or when the town's
  area check fails (no ground, deep water, a structure or town within 25 blocks). Each refusal uses one of
  `capital_region_build_tries` (3) and the capital moves to its next spot. With the tries used up, or when no fitting
  spot is left, the faction has no capital in that block of regions. Moves caused by a player use no try.
- Guaranteed capitals in existing worlds: the update switches them on. A capital is planned only where its whole
  square is new land, so capitals appear in land nobody has explored yet, and in a well explored block of regions a
  faction can end without one.
- New operator command `/awcapital locate [faction]` (level 2, also from the server console): with a faction, the
  nearest capital of that faction in the plans of the block of regions you stand in and the eight around it, with
  position, distance and state (built, planned, being moved to a new spot, or an older capital). Without one, the plan
  of the block of regions you stand in, all five factions. It only reads the saved plans and loads no land. Overworld
  only.
- New structure settings (section `a_world-gen_settings`): `capital_regions_enabled` (on) switches guaranteed capitals
  off and on. Off: no new plans or builds, and reserved squares stop blocking structures and towns. Capitals already
  built stay. `capital_region_size` (128 chunks, 96 to 512): a world keeps the size it had when its first capital plan
  was made, and a later change is ignored for it with one log line at the first new chunk after a server start.
  `capital_region_build_tries` (3, 1 to 10), `capital_gap_same_faction` (400, 0 to 1440) and
  `capital_gap_other_faction` (800, 0 to 1440). The biomes each faction's capital may use are in the new
  `capital_biomes` section of `registry/structure/substitutions.json`.

## 2.7.0-reforged.2.0.0-beta.2 (beta, 2026-12-02)

- Client and server must both run 2.0.0-beta.2 (network version 3): a client with an older version (or a server with
  one) is refused at connect with a version message, instead of disconnecting later on a packet it can't read.
- The mod's settings screen names each file (Core, Automation, NPCs, Structures, Siege weapons, and the two client
  files) instead of showing five buttons all called "Common settings".
- Command wheel and the hint under the hotbar: with Guard aimed at an NPC that is itself selected, they no longer
  promise that it will guard. They count only the other selected NPCs, and when it is the only one selected they say
  that an NPC can't guard itself.
- The Epic Fight setting's description names medics too (they were already animated in melee).
- Warehouse Armoury: a Special arrows switch (Settings, off by default). With it off, archers get plain arrows only
  and keep special arrows they already hold until they are used up. Armouries from 2.0.0-beta.1 start with it off.
- A worker you assigned to a worksite it can't reach says so: its look-at panel reads "Can't reach <site>, keeps
  trying" and the worksite's Status line "a worker can't get here", instead of "Working at <site>". It keeps the
  assignment and walks on as soon as the way is clear.
- Inside the settings screens every section and entry has a readable name (English and German) instead of a key cut
  off at "ancientwarfare.configuratio...". The descriptions stay in the tooltips.
- Promotion now costs: tier 2 takes 5 of your XP levels, tier 3 takes 10 levels plus, for soldiers, archers, medics,
  commanders, farmers, lumberjacks, miners and craftsmen, the class's tool or weapon in iron (a bow for archers) and
  2 gold ingots (every other NPC: 3 gold ingots and no tool), from your inventory first, then the warehouse of an
  armoury that serves it. Items must be undamaged, unenchanted and not renamed, and nothing is taken unless all of it can be paid.
  Creative players promote for free. In survival only the owner can promote. All in the config
  (`promotion_xp_levels`, `promotion_items_tier2/3`, `promotion_pay_from`). 0 and empty = free.
- A creative player can open any of another player's NPC screens with a click to promote it for free. The other
  controls there stay greyed and do nothing for them (no orders, no gear, no other screens of that NPC).
- Medics heal only players and NPCs unless their new **Heals all** switch is on (on the medic's screen, off by default,
  also for medics in existing worlds, so those stop walking to hurt animals, pets, villagers and golems until switched
  on). The command baton's new **Heal** order makes the selected medics heal any target you aim at that they aren't
  hostile towards, whatever the switch says.
- Settings screens: labels too long for their row (cut with "...") are shorter, in English and German. The full
  wording stays in each entry's tooltip.
- Population cap: each player may own a limited number of NPCs (50 by default). At the cap, placing a new NPC from a
  spawner item is refused in survival (the item is kept). Nothing is ever removed, and creative players are not
  refused but their NPCs count. Settings in the new `population` section of the NPC config. Operators can use
  `/awconquest get <player>` and `/awconquest recount <player>`.
- Conquest raises the population cap: claiming a generated structure's protection flag counts 1, 2 or 3 conquests
  by its size (value 50-99, 100-199, 200 and up, smaller ones count nothing), once per structure, for you and every
  member of your team (see below). Each conquest adds 50 to the cap, up to 1000. Without structure generation the cap
  is fixed (1000). The town hall shows your NPCs against the cap and your conquests. Operators can also use
  `/awconquest set` and `/awconquest add`.
- New world data file AWPopulationData: owned NPCs per owner and conquests per player. Old worlds: your NPC count
  fills in as their areas load.
- Structure entries remember that they were conquered across restarts.
- In a claimed structure natural hostile mobs may spawn again, also after a restart. A structure counts as a conquest
  only for the first claim of it (and the claimer's team). Claiming another of its flags later gives no credit.
- A creative player who is not a trader's owner or team opens its NPC screen with a sneak click to promote it for
  free. A plain click still opens the trade screen.
- Warehouse Port: the hints about AE2 now say what happens: an In port on a high-priority storage bus gets what the
  network takes in, and an import bus on an Out port takes only what fits.
- Crop farm: a crop whose plant goes on in the block above (Farmer's Delight rice and its panicles) is harvested as
  one plant, and the panicle's drops go into the farm (with the farm's fortune) instead of falling beside the pit.
- Town borders: a map tile right of the name on the town hall screen (or a key, unbound by default, "Show town
  borders") draws the range of every town hall you may command (yours and your team's) within 200 blocks, in green.
  It is your own switch, off by default and kept between sessions. Nobody is shown anyone else's halls.
- Conquests count for every member of the claimer's team (vanilla teams, FTB Teams parties), online or not.
  Allies don't share. Team members who were away hear about it when they log in.
- Town hall: a new Scout tab lists up to 8 unclaimed structures within 1,000 blocks (`scout_report_radius`),
  nearest first, with the direction, the distance and what each counts as a conquest. Placing a town hall inside a
  structure you or your team conquered tells you whether its range covers the structure.
- Town hall reach grows by conquest: a hall's range can be set up to 100 blocks plus 10 per conquest of its owner,
  up to 300 (`conquest_reach_per_claim`, `town_reach_max`, and the start is `town_hall_max_range`). Without conquest the
  limit is `no_conquest_reach`. New halls still start at 100. A hall already set higher keeps its range and can only
  be lowered. The screen shows the limit next to the range.
- Capital halls: each walled faction town (Empire Walled City, Norska Walled Town, Nogg Walled Town, Sarkonid Walled
  Town, Undead Walled Graveyard) is a capital with a capital hall, placed when the town generates beside the town's
  leader (else at a fixed spot in the leader's building, beside the door of the town's unique building, or at the town
  centre). The hall can't be broken in survival, isn't pushed by pistons, survives explosions and has no item.
- Claiming a capital: press Claim on the hall's screen. The whole town must be loaded and clear of hostile faction
  NPCs and hostile spawners over its footprint at any height (catacombs and towers count). The screen names what is
  left, and the leader or the nearest enemy glows for 10 s. A capital is claimed once. The claim counts the town's
  conquest plus `capital_bonus` more (default 1) for the claimer and the team, and gives a title in chat (listed by
  `/awconquest get`, and it has no effect yet). The hall becomes the claimer's town hall for the whole town. Everyone else
  sees a read-only Capital screen. A creative player can claim without the check. If the town was not clear, the
  conquests count for that player alone.
- Inside a capital that has its hall: nobody in survival can place a town hall, and nobody can claim a protection
  flag, until the capital is claimed. Afterwards only the claimer's side can (the flag gives no extra conquest). A
  smaller structure inside a capital's footprint keeps its own flag and conquest.
- Town borders show every capital to everyone: gold for an unclaimed capital or one your side holds, red for someone
  else's.
- Worlds from beta 1: a walled town gets its hall when a player first walks into it, at the town centre. A town
  already conquered gets its hall claimed for the earliest holder of its conquest (else the owner of its recorded
  flag), with no extra conquest. While neither can be read, no hall is placed. Until the hall appears the town keeps
  the old town hall and flag rules.
- Operators: `/awcapital place` (level 2) sets the capital hall on the block looked at (within 20 blocks) for the
  capital town there, or moves the town's hall there, and the claim stays.
- New config: `capital_bonus` (NPC config, `population`) and `capital_halls_enabled` (structure config,
  `a_world-gen_settings`. Off: no new halls are placed, standing ones stay).
- Capital recruits: a claimed capital trains its own combat unit, built on a class with a profile from tier 1 on top
  of level and tier: Empire Knight (soldier, health x1.15, armour +4), Norska Warband (soldier, melee damage x1.15 on
  the whole hit, speed x1.10), Nogg Wizard (archer, arrow damage x1.20 and grows with tier like health, speed x1.05),
  Sarkonid Sapper (soldier, armour +3, health x1.10). The Undead capital trains none.
- Recruit tab on a claimed capital hall whose town trains a unit: the unit, its profile, the cost (short items in red),
  where the items come from, and the NPC count against the cap. Recruit gives one spawner item, into the inventory or
  dropped at the player's feet for that player only. The holder and the holder's team may recruit, within 8 blocks of
  the hall and under the population cap. Friends see the cost and a greyed button, and everyone else's Capital screen
  names the unit. Creative players recruit for free and are not held to the cap. The status line shows a click's
  result for 4 s, else what still stops the player. The button stays greyed until the server answers a click (at most
  2 s). While the tab is open, shift-click and double-click collect leave the hall's hidden food slots alone.
- Recruit cost in items (`recruit_costs`): undamaged, unenchanted, not renamed. Nothing is taken unless all of it can be
  paid. From the inventory first, then (`recruit_pay_from`) from the warehouse nearest the hall whose block stands
  inside the town and whose owner lets the player command it. Only loaded chunks are searched, at most once a second
  per player and hall.
- A recruit spawner names the unit and shows its profile and capital. Placed, the recruit belongs to the placer and
  counts against the population cap. It has no gear, starts at tier 1 and levels and promotes as its class.
- Off (`capital_recruits_enabled = false`): halls refuse, and placed recruits keep their unit and fight with their class's
  numbers, without their ability. A live change refreshes loaded recruits.
- Operators: `/awrecruit give <targets> <knight|warband|wizard|sapper> [count 1-64]` (level 2) gives recruit spawners
  without a capital: the full count, in as many stacks as needed, and says how many it gave.
- New config: section `capital_recruits` of the NPC config (`capital_recruits_enabled`, `recruit_profile_knight`,
  `recruit_profile_warband`, `recruit_profile_wizard`, `recruit_profile_sapper`, `recruit_costs`, `recruit_pay_from`).
  A `recruit_costs` entry with any bad item is dropped whole with one warning, so that unit keeps its default cost.
- Capital recruits use an ability in a fight: the Knight's **Challenge** turns mobs within 8 blocks that attack its
  allies on itself (at most 6, never bosses) and gives it Resistance I for 10 s. The Warband's **Charge**, while it
  walks at a foe 5 to 14 blocks away that it can reach, runs 40 % faster for 3 s, and its first swing deals 30 % more
  damage and knocks back harder. The Wizard's **Hex** throws a splash potion (Slowness, Poison or Weakness) up to 16
  blocks. The Sapper's **Satchel charge** is thrown 5 to 16 blocks, comes down at the target, lies 1.5 s and explodes.
  Hex and the satchel spare the thrower's side (also after the thrower died), villagers, traders, golems, armour
  stands, items, frames and vehicles, and other players unless the server allows PvP (with PvP off they throw nothing
  at a player). The satchel breaks no blocks by default, and never TNT or other blocks that would explode by
  themselves. The NPC screen shows the ability and its cooldown, the spawner tooltip what it does. Config section
  `capital_recruits` (`recruit_abilities_enabled` and a switch and cooldown per ability). Entity tag
  `ancientwarfare:challenge_immune` for mobs Challenge must leave alone, block tag `ancientwarfare:satchel_spares` for
  blocks the satchel must leave standing. With `capital_recruits_enabled = false` recruits use no ability either.
  Cooldowns are not saved (a loaded recruit starts ready).
- Towns: pieces the 1.12 towns had are back. Empire walled cities place the ballista wall tower in their walls (the
  largest wall patterns, 22 to 24 sections), and the watch commander tower and the stock barn outside the walls. The
  barn's goat spawners spawn vanilla goats (they named a mod entity and spawned nothing) and its gables have no holes.
  Nogg towns (walled and unwalled) place the Smingol invasion force outside. The Norska unwalled town places the glass
  worker when the ZAWA mod (`zawa`) is installed.
- NPC hostile list: pillager, ravager, drowned, bogged, zoglin, piglin brute, hoglin, breeze and phantom are attacked
  on sight by your NPCs and by factions that use the hostile list. Creeper, enderman, piglin and warden stay off on
  purpose.
- New config section `npc_targets` (NPC config): `extra_hostile_mobs` (mobs your NPCs attack on sight besides the
  built-in hostile list, also for factions that use that list) and `ignored_mobs` (no NPC targets them on sight or
  flees from them, NPC potions and recruit abilities spare them, and it beats every other list). Entity ids or `#tags`. An id
  without a namespace means `minecraft:`. It works both ways: an extra hostile mob that attacks players hunts NPCs in
  turn, and an ignored mob no longer goes for NPCs on sight. Your NPCs still fight an ignored mob that hurts them or
  you. Faction NPCs do not. Applies when the file is saved: an NPC holding a target that is now ignored lets go of it,
  unless you ordered that attack.
- Ars Nouveau (optional): with it installed the Wizard casts Ars spells instead of Hex, with no mana: an attack spell
  (default Projectile + Harm) at a foe within 16 blocks in sight, and below half its health a self-heal (default Self +
  Heal). The cooldown follows the spell's cost (default attack 9 s, heal 12 s). Only 18 glyphs are allowed (Projectile,
  Self, Harm, Heal, Wither, Wind Shear and 12 augments). Any other glyph, also from Ars add-ons, is dropped with a
  warning, and without a usable attack spell the Wizard uses Hex. Six new keys `wizard_ars_*` in `capital_recruits`.
- With Ars Elemental installed the Wizard's Ars spell may also use Spark and Envenom
  (`ars_elemental:glyph_spark`, `ars_elemental:glyph_envenom`). Its other glyphs stay refused, and the self-heal may
  not hold either.
- Fixed: a commander's Strength buff reached every owner's NPCs in range. It now reaches only NPCs its owner may
  command.
- NPCs fighting in melee let go of a target that stays more than 3.5 blocks above their feet and off the ground for
  5 s without coming within reach (a phantom or ghast overhead), and don't pick it again by themselves while it stays
  up there out of reach. They take it again at once when it comes down or within reach. A target you ordered them to
  attack is never let go, one that hurts them is still fought, and a Wizard keeps a flier its Hex or Ars spell reaches
  (within 16 blocks, in sight). Archers are unchanged.
- Fixed: the Wizard's Hex reaches targets above it (a flier, a mob on a ledge higher than the throw). Before, the
  potion came down short of them. It now throws fast and nearly straight at the middle of the body, and a potion
  that misses the body but passes within a block of it bursts at the nearest point of its path (with no block in
  between), with the splash weakened by distance as usual. Targets at or below the throw get the arc as before.
- The Wizard doesn't throw Hex (or cast its Ars attack) while one of its own side stands in the path to its target
  (you, your team, your and their NPCs, villagers and traders, golems, your pets, and players while PvP is off). It
  keeps the ability ready and throws once the way is clear. Anything else in the way (a cow, an armour stand, the
  target's own mount) doesn't stop it.
- A pet whose owner is logged off or in another dimension stays on its owner's side: the owner's (and their team's)
  NPCs leave it alone and recruit throws (Hex, satchel, Ars spells) spare it, as while the owner is present.
- Fixed: dragging the scroll bar's handle in the mod's screens with slots (town hall Scout and Deaths tabs,
  warehouse, mailbox, orders, drafting station, vehicle ammo, ...) did nothing. Only the wheel and a click in the bar
  scrolled.
- With ServerCore installed, NPCs, siege vehicles and their missiles keep working at full speed when no player is
  near. ServerCore's activation range made them tick only once a second beyond 16 blocks from a player (couriers
  crept along their routes, workers did a sixth of their work). They now carry ServerCore's own `exclude_ear` tag,
  also those from existing worlds once they load. The new `servercore_full_ticks` setting (core settings, on by
  default) turns it off again.
- Medics: the tier now gives reach instead of a bigger heal. Each tier above the first lets a medic heal its patient
  from 1 block farther away (tier 4: 3 blocks), when it can see the patient. It stops there and faces the patient.
  The amount healed grows with the level only: 0.5 x (1 + level x `npc_level_damage_multiplier`), so a tier 4 medic
  at level 0 heals 0.5 a second, as at tier 1 (it was 0.98). With `medic_heal_scales` off: 0.5 from right next to
  the patient, as in the original. Faction priests are unchanged.
- Town hall: a new NPCs tab lists the hall's NPCs that are loaded and that you may command, grouped by job and nearest
  first, each with its distance and direction from the hall. Its Find button outlines that NPC for you alone for
  90 seconds, through walls (one NPC at a time, press again to restart). NPCs in unloaded chunks follow, as "last
  seen ... m <direction>" where they were when their chunk unloaded, without a Find button. Only their owner and the
  owner's teammates see them (friends do not). An NPC is listed so once it has unloaded after this update.
- Fixed: a player could be refused at login with "Invalid player data" when the mod still listed them in a team they
  had left besides another team (a scoreboard team changed while they were offline, or FTB Teams removed from a world
  with parties). The old team is now dropped at login as intended.
- Fixed: a player could be disconnected when an Ancient Warfare screen was opened for them before their game had
  the block or creature it belongs to (for example a screen opened by a command right after a teleport). The screen
  now just closes, with one line in the log.
- German: the NPC screens say "Stufe" for level and "Optik" for skin.
- Fixed: a right click on a trader that opened nothing gave no reason. A player-owned trader that is hungry now says
  "This trader is hungry and won't trade until it is fed." on the action bar, and one busy with another player says
  "This trader is busy with another player." A faction trader busy with another player says the same. Who may trade
  is unchanged (the owner still gets the NPC screen, a hungry trader still does not trade).
- Fixed: a modified client could change a trader's trades on the server from the trade screen, or take items from
  or put items into a player-owned trader's stock through it (faction and player-owned traders). The server now
  ignores trade lists sent from that screen, trades only by the trader's own list as the screen shows it, and the
  stock can only change by a trade. Only the creative setup screen edits a faction trader.
- Fixed: a single player world opened after a visit to a multiplayer server in the same game session had no structure
  templates (no world generation of structures, "Template could not be located" for the build command) until
  `/awstructure reload`. The server's template list emptied the templates of the game itself. A server that removes a
  template no longer removes it from the game's own templates either.

## 2.7.0-reforged.2.0.0-beta.1 (beta, 2026-11-29)

The first beta of the 2.0 redesign. **Back up first: a world opened in the beta cannot go back to 1.0.x.** 1.0.1 stays
the stable file. Full notes, known gaps and config keys: [docs/RELEASE-NOTES-2.0.0-beta.1.md](docs/RELEASE-NOTES-2.0.0-beta.1.md).
- No research needed: every item can be crafted from the start, most recipes in the ordinary crafting table (siege
  vehicles, parts and most ammunition still in the engineering station). Cheaper worker; simpler food bundle.
- NPC tiers 1 to 3 with promotion from level 10; levels earned are kept as a bonus.
- NPCs are crafted by class (soldier, archer, medic, commander, farmer, lumberjack, miner, craftsman) and arrive
  empty-handed.
- Warehouse Armoury: equips your NPCs with weapons, tools, armour and arrows from the warehouse.
- Archers use real arrows from a quiver; without arrows they shoot slower.
- Warehouse Port for pipes and hoppers; Network Link for AE2 and Refined Storage 2.
- FTB Teams (new, untested): party members are teammates, mutual allies are friends.
- Shorter, smarter waits when NPCs can't reach the armoury, a worksite or a bed; the look-at panel says what an NPC
  is waiting for.
- Workers work under a roof in rain; couriers ignore weather; non-combat NPCs use the town hall as home and its
  nearest free bed; fleeing NPCs run from danger at home too; NPCs unjam in doorways.
- Workers can be sent to a worksite with the baton or a Work Pointer; workers search the town hall's whole range.
- Worksites say why they are not working; clearer Sides and routing screens; quarry throw-away slots.
- The fruit farm picks fruit that other mods hand out on right-click (Pam's HarvestCraft 2, Mama's Herbs and
  Harvest, Farmer's Delight tomatoes, others found automatically).
- New: the command wheel (hold H with the baton) and the look-at panel for your NPCs and worksites.
- Another mod's code can no longer crash a worksite or NPC (as in 1.0.1, plus a status line naming what is skipped).
  A skipped block or a resting worksite now waits 1 minute first, longer only if it fails again (up to 5 minutes,
  1.0.1 always waited 5); a replaced block is worked on again at once.
- Fixed: a new farm's area was wider than its size limit, so it lay partly outside what could be set, could not be
  set back to its default after shrinking, and could not be moved (issue 5). New farms and warehouses start 5 x 4;
  a wider area can be moved and shrunk.
- An NPC can no longer be ordered to guard itself (it stood still for good and never went to the armoury for
  upgrades or armour); a saved self-guard order loads as no order.
- Faction NPC ids without dots (fixes a crash with LambDynamicLights); old ids still load. Optional Epic Fight
  combat animations, off by default.
- Fixes: items lost or doubled on chunk unload, a faction-standing server crash, and more.
- Old NPCs keep working; old archers start with an empty quiver. Old Combat NPC and Worker spawner items still work
  but can't be crafted any more.
- Known gaps: the research book and station do nothing; no tier 4 yet; Farmer's Delight tomato vines and rice in the
  crop farm; numbers not balanced.

## 2.7.0-reforged.1.0.1 (2026-11-24)

Crash fixes for mod packs. No packet, registry id or save format changed: 1.0.0 worlds load as before, and a world
saved by 1.0.1 still opens in 1.0.0.
- Fixed: the crop farm crashed the server when it fertilized Farmer's Delight tomato vines (issue 4). After bone
  meal the farm checked the new block with the old block's state.
- Worksites no longer take the server down when another mod's block, entity, loot or recipe code throws inside
  them (crop, fruit and tree farm, quarry, fish farm, animal farm, auto crafting). The worksite skips that block
  or rests for five minutes and writes one line to the log.
- The same protection for siege shots that break blocks, for NPCs looking for a bed (mod beds without the vanilla
  bed properties), for mod food with unusual food code, and for drawing a sleeping NPC on the client.

## 2.7.0-reforged.1.0.0 (2026-11-17)

First release (release candidates rc.1 and rc.2 were tested on the owner's instances).
- Fixed: NPCs with a fixed skin from the 1.12 structure templates (for example "Angry Townsman") were drawn with
  the missing-texture pattern; NPCs already in a world are repaired when they load.
- Fixed: faction NPCs (also from structure spawners) floated about 0.6 blocks above their horse's saddle.
- Licensing: 98 sound files of third-party or unclear origin removed (list in tools/licensing_dropped_sounds.txt);
  some NPC sounds now use Minecraft's own sound events, the protection-flag claim and 47 structure ambience sounds are
  silent. No Mojang texture pixels in the mod's own textures. CREDITS.md, AI_DISCLOSURE.md and NOTICE added; the mod
  metadata links https://github.com/Mahd-Labs/AncientWarfare2-Reforged.
- No packet, registry id or save format changed since beta.4: beta worlds load as before.

## 2.7.0-reforged.0.1.0-beta.9 (internal test build, 2026-11-16)

- Fixed: in packs whose data fixers return read-only tags (ATM10), every 1.12 leaves rule failed to convert in beta.8
  (994 "Could not upgrade the 1.12 block state" warnings at start, leaves built as air); 1.12 item conversion had the
  same weakness. Both now work on a copy.

## 2.7.0-reforged.0.1.0-beta.8 (internal test build, 2026-11-16)

- Fixed: structures from the 1.12 templates build as in 1.12: door and chair facings; fence, pane, iron bar, wall,
  corner stair and bench-leg connections and double chests on every build path; leaves, skulls, double plants and the
  plant in flower pots no longer missing; bed and banner colours, banner patterns and sign texts kept; benches along z
  drawn correctly. Structures generated before this build are unchanged.
- Improvement (switchable, `background_attempt_chunks` in `ancientwarfare-structure.toml`): world generation structure
  and town attempts no longer generate missing terrain on the server thread; they wait until Minecraft's chunk workers
  (and, for town searches, two background threads) have prepared it, then run unchanged in the same order. The mod's
  longest world generation tick went from about 4 s to about 0.3 s (ATM10: 0.12 s). No packet, registry id or save
  format changed.

## 2.7.0-reforged.0.1.0-beta.7 (internal test build, 2026-11-15)

- Fix (as in 1.12): ground structures in cold biomes get their ring of snow again; the port had used a stricter snow
  test than the original, so the ring was almost never placed.
- No packet, registry id or save format changed since beta.6.

## 2.7.0-reforged.0.1.0-beta.6 (internal test build, 2026-11-15)

- Budgeted placement (improvement, `budgeted_placement`) now also spreads a town's terrain preparation and a
  world-generation structure's clearing, levelling, filling and snow over several ticks within the same per-tick
  budget. A town's preparation went from one 6.9 s tick to slices of at most about 30 ms, with the same result.
- No packet, registry id or save format changed since beta.5.

## 2.7.0-reforged.0.1.0-beta.5 (internal test build, 2026-11-15)

- Improvement (switchable, `budgeted_placement` in `ancientwarfare-structure.toml`): structures from world
  generation, towns, the creative structure builder and `/awstructure build` are now placed over several ticks within
  `placement_ms_per_tick` (10 ms) instead of freezing the server for seconds; the result is identical.
- Malformed ids in saved data, packets and typed text (ammunition, spawners, NPC skins, teams, songs, recipes,
  structure screens) are skipped or replaced by a default instead of throwing.
- Mailbox sides loaded into a mailbox already in the world (`/data merge`, structure data) refresh what pipes see;
  out-of-range sides are skipped.
- No packet changed since beta.4; server and client should still both be beta.5 for the same behaviour.

## 2.7.0-reforged.0.1.0-beta.4 (internal test build, 2026-11-15)

- JEI support again (optional, JEI 19 for 1.21.1): research recipes in their own shaped / shapeless categories with
  the required research, the mod's data-variant items (NPC spawners, coins, vehicle spawners, research notes,
  structure decorations) listed separately, the engineering station, auto crafting and warehouse crafting station as
  catalysts, and the "+" recipe transfer into them. Server and client must both be beta.4 (a new packet).

## 2.7.0-reforged.0.1.0-beta.3 (internal test build, 2026-11-15)

- Farms recognise crops, seeds and saplings of other mods through their tags (`minecraft:crops`,
  `minecraft:saplings`, `c:seeds`, `minecraft:villager_plantable_seeds`). In 1.12 they were recognised through
  Forge's IPlantable, which no longer exists; until now only crops and saplings built on the vanilla classes worked.

## 2.7.0-reforged.0.1.0-beta.2 (internal test build, 2026-11-15)

- Siege weapons: after getting off a weapon and on again, the aim shown in the overlay is the weapon's real aim
  (it could show a power the server never took).
- NPC crews really lead moving targets now with the `crew_leads_targets` switch on (the speed measurement was reset
  all the time, so the lead stayed zero).
- Big-modpack fixes: holding a command baton no longer makes the client scan the whole world every tick; bad ids in
  config lists and registry files are skipped with a log line instead of stopping the game.

## 2.7.0-reforged.0.1.0-beta.1 (internal test build, 2026-11-15)

First build handed out for testing. Ancient Warfare 2: Reforged is an unofficial port of Ancient Warfare 2
(version 2.7.0 for Minecraft 1.12.2) to Minecraft 1.21.1 / NeoForge 21.1. It is not made or endorsed by the
original authors.

Ported
- Core: research, engineering station, backpack, hammer, manual, the mod's own GUI framework.
- Automation: worksites (crop, tree, fruit, animal, fish farms, quarry, auto crafting), warehouse (control,
  storage, interface, crafting station, stock viewer and linker), torque (generators, shafts, junctions,
  distributors, flywheel, windmill, waterwheel), chunk loaders, mailbox.
- NPCs: workers, combat NPCs, couriers, traders, priests, bards, siege engineers, the faction NPCs, orders
  (work, upkeep, combat, routing, trade), town hall, command baton, factions and standing.
- Structures: scanner, builder, drafting station, gates, advanced spawners, loot chests, decoration blocks,
  the bundled template pack (1484 templates), world generation of structures and towns.
- Siege weapons, stationary only: catapult, ballista, cannon and trebuchet stands (fixed and turret), hwacha,
  large trebuchet, 51 ammunition types, NPC crews.

Not in this build
- Everything that drives or floats (mobile siege weapons, battering ram, boats, chest cart), vehicle upgrades and
  armour. Structures that contained them are generated without them.
- Compatibility code for mods that do not exist for 1.21.1 in the form the original used (the original's optional
  integrations). Templates that need blocks of absent mods are skipped.

Changed on purpose compared with 1.12 (each can be switched back in the config files, see README)
- NPCs: paths are reused, workers give up unreachable worksites, medics heal the worst wounded first, upkeep
  counts only food really taken, NPC level shown and (creative) editable.
- Siege weapons: ammunition fallback, wider hit margin, hit test along the whole flight step, NPC crews lead
  moving targets and shoot more accurately with level.
- Towns: the search for a building site tolerates rougher ground and some water (1.21 terrain is rougher).
- The server no longer trusts the client for opening screens, research and work bounds; chunk tickets are capped
  at 25 chunks as Forge 1.12 did.

Removed
- 18 sound clips taken from television shows, and 19 unused sound files.
