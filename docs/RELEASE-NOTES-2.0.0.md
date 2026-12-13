# Ancient Warfare 2: Reforged 2.0.0

2.0.0 is the finished 2.0 line, a redesign of how the mod progresses. Working NPCs come first, research is gone,
conquering structures grows your town, and the world is built from the old 1.12 structure packs. 2.0.0 is for
Minecraft 1.21.1 and NeoForge 21.1.122 or newer.

## Before you update

For everyone:

- 2.0.0 needs NeoForge 21.1.122 or newer. On an older one the game does not start and says a newer NeoForge is
  needed.

From 1.0.1:

- **Back up your world first. There is no way back.** If you open a 2.0 world in 1.0.1 again, these are lost for good
  in every chunk that loads there, and 2.0.0 does not bring them back:
  - every faction NPC (their ids changed, the horses of mounted ones stay, riderless)
  - the faction entries of spawners. Those spawners make zombies from then on.
  - armoury, capital hall, warehouse port and network link blocks, and the armoury, warehouse port, network link,
    satchel charge and work pointer items
  - your NPCs' tiers, classes and kept levels
  - values you changed in config keys that only 2.0 has. They come back with their defaults.

  Chunks that do not load in 1.0.1 keep their content. If your server runs ServerCore with an exclusion list that
  names 2.0 ids, 1.0.1 makes that list invalid.
- **Worlds from 1.0.0 and 1.0.1 load** with their blocks, NPCs, inventories, worksites and homes.
- **Server and clients:** every player needs the 2.0.0 file. A 1.0.x client on a 2.0 server, or a 2.0 client on a
  1.0.x server, gets "Connection Lost" with "Channel of mod "Ancient Warfare 2: Reforged" failed to connect". The log
  also names a NeoForge version, but the cause is the Ancient Warfare version.
- **What your old NPCs and items become:**
  - NPCs already in your world keep working as before. An old Combat NPC still becomes whatever it holds (a sword
    makes a soldier, a bow an archer). An old Worker still takes any tool.
  - Old Combat NPC and Worker spawner items still spawn these old-style NPCs. They cannot be crafted any more. New
    NPCs are crafted by class.
  - An old worker needs a tool from you before a Warehouse Armoury serves it. After that the armoury serves it as the
    class its tool names (a hoe: a farmer).
  - Archers from your old world start with an empty quiver. They shoot a free arrow every 2.5 seconds instead of
    every 1.75 until an armoury fills their quiver or you put arrows in their off hand.
  - Old faction NPC ids in spawners, commands and configs still work.
- **Population cap:** if you own more than 50 NPCs, they all stay, but in survival a spawner places no new NPC of
  yours until you are under the cap (see "Your NPCs").
- **Deluxe Chunk Loader:** it keeps only chunks in the 5 x 5 around its own chunk. Chunks farther away in its list
  are dropped from the list on load.
- **Fixed:** items in mailboxes and machines are no longer lost or doubled when their chunk unloads.
- **New land, new rules:** guaranteed capitals, the stand-ins for missing mods' blocks and the new terrain blending
  only apply to chunks generated after the update. Other structures already in your world keep their blocks.
- **Walled towns already in your world become capitals.** The first time a player walks into an Empire, Norska, Nogg,
  Sarkonid or Undead walled town, it gets a capital hall. From then on its chests stay locked and digging is slow
  until the hall is claimed (see "Capitals and recruits"). A flag you claimed in 1.0.1 does not count: claim the hall
  too. A town you already cleared usually only needs the claim.
- **Claimed structures:** a structure now opens when every one of its flags is claimed by your side. In an old world
  you can lose access to a structure where you claimed only some of its flags (see "Claimed structures").
- **Config:** an existing config file keeps its values. New keys are added with their defaults. A changed default
  does not replace the value in your file: an old `ancientwarfare-structure.toml` keeps `random_generation_chance`
  at 0.075, the new default is 0.04. Set it by hand if you want the new rate.
- **Crafting stations:** a station that had the old Worker or Combat NPC spawner recipe selected loses that selection.
  Pick the new recipe again.
- **Your own registry files:** a file in `config/ancientwarfare/registry` replaces the built-in file of that name
  whole. A copy made from 1.0.1 keeps the old content (old faction names, target lists without the newer mobs, the
  research book trade). Delete it or make it again from the new built-in file.
- **Private mailboxes:** a mailbox set to Private now opens only for the player who placed it and for operators
  (permission level 2 and up), not for team mates, and only they can flip its Private switch. In 1.0.1 anyone could
  open a private box.
  A mailbox with no owner stays open to everyone. A mailbox that came with a template scanned from a world keeps the
  owner and Private setting it was scanned with.
  Private covers the mailbox screen, its names and its switch. The items are not locked away. A hopper on the box, a
  courier of a team mate and breaking the block reach them as before.
- **Fish farm and other mods' fishing loot:** the fish farm now picks from the junk, treasure and fish tables itself.
  Items that other mods add to the main fishing table, or change through it, no longer reach the farm. A fishing rod
  still gets them.

From a 2.0 beta:

- Worlds from beta 1, beta 2 and beta 3 load as they are, and your config files keep their values. A config file made
  before beta 3 keeps `random_generation_chance` at 0.075 (the default is 0.04 since beta 3).
- The fish farm no longer gets what other mods add to the main fishing table (see above).
- Private mailboxes changed (see "Private mailboxes" above). In beta 3 anyone could open one.
- A file of your own in `config/ancientwarfare/registry` replaces the built-in one whole, so a copy from a beta still
  has the research book trade.
- Beta 2, beta 3 and 2.0.0 join each other. A beta 1 client is refused by a 2.0.0 server.
- A walled town from a beta 1 world gets its capital hall when a player first walks in.
- Back up your world first.

## Getting started

- **No research.** No item needs research.
- **Most recipes are in the ordinary crafting table.** Siege vehicles, vehicle parts and most ammunition are made at
  the Engineering Bench.
- **The research book, the research station, the quills and research notes** have no function and can no longer be
  crafted, bought or found in loot. Ones you already have, and ones in structures, stay, and their tooltip says so. A
  book or quill trade set up by hand on a faction trader is removed when the trader loads.
- **The in-game manual** (a Wooden Hammer and a book, shapeless) describes 2.0 in English, German and Simplified
  Chinese. Delete an old copy under
  `config/ancientwarfare/registry/manual` to see the new text.
- **Cheaper start:** the worker spawner costs one gold instead of two. The food bundle takes any four foods
  (duplicates are fine), except raw meat, raw fish, foods that can poison you and the ominous bottle.

## NPC classes and arrows

- **NPCs are crafted by class.** Each class has its own spawner recipe: gold, a food bundle and one item that names
  the class.
  - Fighters (2 gold): Soldier (wooden sword), Archer (arrow), Medic (glass bottle), Commander (wooden command baton).
  - Workers (1 gold): Farmer (wooden hoe), Lumberjack (wooden axe), Miner (wooden pickaxe), Craftsman (wooden hammer).
  - The item is used up. The NPC arrives empty-handed. Hand it its weapon or tool, or let a Warehouse Armoury do it.
  - A class is fixed. An archer's hand takes only bows, a farmer's hand only hoes. Hover the hand slot to see what it
    takes.
- **Archers:** with real arrows an archer shoots every 1.75 seconds and each shot wears its bow. With no arrows it
  shoots a free arrow every 2.5 seconds and the bow does not wear. Its quiver holds 64 arrows per tier. Special arrows
  (tipped, spectral, other mods' arrows) go in its off hand and are shot first, at targets that do not have their
  effect. Archers have a Stand ground switch.

## Your NPCs

- **Population cap:** each player may own 50 NPCs at the start. At the cap a new NPC from a spawner item is refused
  in survival and you keep the item. Nothing is ever removed. Conquering structures raises the cap (see "Conquest").
- **Tiers and promotion.** NPCs start at tier 1. From level 10 the Promote button on the NPC's screen takes it to
  tier 2, and later tier 3. Only the owner can promote.
  - The levels it earned are kept as a bonus and its level counter starts again at 0, with a higher cap (20 at tier
    2 and 30 at tier 3 with the default cap of 10). Health, damage and work use kept plus current levels, and each tier
    adds a further x1.25.
  - **Cost:** tier 2 takes 5 of your XP levels. Tier 3 takes 10 levels plus, for soldiers, archers, medics,
    commanders, farmers, lumberjacks, miners and craftsmen, the class's tool or weapon in iron (a bow for archers) and
    2 gold ingots. Every other NPC pays 3 gold ingots. The items come from your inventory first, then from the
    warehouse of an armoury that serves the NPC. Creative players promote for free.
- **Medics** heal more with their level. Each tier above the first lets a medic heal from 1 block farther away when it
  can see the patient. A Heals all switch on its screen (off by default) decides whether it also heals animals, pets,
  villagers and golems. A medic with a hurt ally in range heals before it chases enemies, but fights back when
  attacked and obeys orders. The command baton's Heal order makes selected medics heal what you aim at.
- **Weather:** workers keep working in rain under a roof, and look for cover near their work before going home.
  Couriers ignore rain.
- **Homes and beds:** a new worker, courier or other non-soldier treats its town hall as home and sleeps in the free
  bed nearest the hall. Soldiers keep the spot where you placed them. A home you set yourself is never changed.
- **Safety:** couriers and other non-fighters run from danger, home or towards their town hall. They remember a
  threat for a while and do not go back to where it stands. They do not out-run a monster that chases them.
- **Doorways:** NPCs stuck pushing each other step aside after a few seconds and try again.
- **Fliers:** melee NPCs let go of a target that stays out of reach above them for 5 seconds, such as a phantom
  overhead, and take it again when it comes down.
- **Later vanilla mobs:** your NPCs attack pillagers, ravagers, drowned, bogged, zoglins, piglin brutes, hoglins,
  breezes and phantoms on sight. Creepers, endermen, piglins (not piglin brutes or zombified piglins) and wardens
  stay off the list. The `npc_targets` config section adds mobs to attack or to leave alone.
- **NPC max health with other mods' health bonuses** no longer grows or shrinks with every save and load. Upgrading
  repairs NPCs whose max health grew in 1.0.x.

## Commanding

- **Command wheel:** hold H with the command baton in your main hand. Every baton command is on one wheel, and the
  bottom line says what a pick will do. Each pick becomes the baton's mode, so Z repeats it at a new aim.
- **Look-at panel:** look at your NPC or worksite to see what it is doing, why it is idle, its food and its level.
  Sneak for more. When an NPC waits, the panel says why and for how long.
- **Send a worker to a worksite** with the baton or with the Work Pointer from the worker's screen. The worker's
  screen shows where it works, and the worksite has a Workers tab.
- **Follow me / Stop following** for the NPCs you selected with the baton.

## Screens

- Every screen of the mod has a new, darker look with tabs and a help line at the bottom that says what a control
  does, or in orange why you cannot use it now. The client setting `classic_screens` keeps the layout in the light
  look. Resource packs can restyle every screen.
- The inventory key closes every Ancient Warfare screen. Tab moves between controls. Double-click a number field to
  type a value.
- The town hall has a Deaths tab, an NPCs tab with a Find button that outlines an NPC for you for 90 seconds, a Scout
  tab and a Hall tab (see "Conquest").
- Siege weapons, mailboxes, the drafting station, traders, the bard and the small machine screens have tabs and say
  why something does not happen.
- The settings screen names each config file, and every entry has a readable name.
- German, French, Dutch, Russian, Japanese, Simplified Chinese and Traditional Chinese have an entry for every English
  key of the game text. The in-game manual is in English, German and Simplified Chinese.

## Worksites

- **Workers find work over the whole town hall range.**
- **Each worksite says why it is not working**, for example "nothing to do", "output full", "no water in the area"
  or "blocked, maybe a land claim". A worker that cannot reach its assigned worksite says so, and keeps trying.
- **Worksite screens have tabs:** Farm, Workers, Sides and Bounds. On crop, tree and fruit farms, click single blocks
  in the Bounds tab to leave them alone. A new farm starts 5 x 4.
- **Sides** are named Top, Bottom, Front, Back, Left and Right as seen from behind the block, with the compass
  direction each one points.
- **Quarry throw-away slots:** cobblestone or dirt in one of the 5 slots is thrown away instead of filling the quarry.
- **Tree farm with shears:** each sheared leaf gives the leaf block's own item into the farm, as a player's shears
  do, for the energy of a normal leaf chop, and no sapling.
- **Fruit from other mods** that you pick by right-clicking is picked by the fruit farm. Farmer's Delight rice is
  harvested as one plant with its panicle.
- **Another mod's crop, block, animal or loot can no longer crash a worksite or an NPC.** The worksite skips that
  block for a while and says "skipping <name>".

## The Warehouse Armoury, the Port and the Network Link

- **The Warehouse Armoury** equips your NPCs from the warehouse's stock: weapons, tools, armour and arrows. Combat
  and Workers tabs choose what each group gets, Settings sets the range and its switches (upgrades, renamed items,
  worn gear, special arrows), and the Served tab lists every NPC in range and what it still lacks. Each NPC has a Use
  armoury switch.
- **The Warehouse Port** lets pipes and hoppers move items in and out of the warehouse: In only, Out only or In and
  out, with a nine-slot Allow or Block filter. It needs no worker energy.
- **The Warehouse Network Link** shows the warehouse's stock with true counts to Applied Energistics 2 (storage bus)
  and Refined Storage 2 (external storage).
- Only the owner's team can change an armoury, a port or a link.

## Conquest

- **Conquest raises the population cap:** claiming a generated structure's protection flag counts 1, 2 or 3
  conquests by the structure's size. Each conquest adds 50 to the cap, up to 1000. A structure counts once, for the
  first claimer and their team.
- **Team credit:** conquests count for every member of the claimer's team (vanilla teams, FTB Teams parties).
- **Town hall:** the Hall tab shows your conquests and your NPCs against the cap. The Scout tab lists up to 8
  unclaimed structures within 1,000 blocks with direction, distance and what each counts.
- **Reach by conquest:** a town hall's range can be set up to 100 blocks plus 10 per conquest, up to 300.
- **Town borders:** a map tile on the town hall screen draws the range of every town hall you may command, in green.
  It is your own switch, off by default.

## Capitals and recruits

- **Capital halls:** each walled faction town (Empire, Norska, Nogg, Sarkonid, Undead) is a capital with a capital
  hall beside the town's leader. Claim it when the whole town is clear of hostile faction NPCs and spawners. It counts
  the town's conquest plus 1 more, gives a title, and the hall becomes your town hall for the whole town. Until a
  capital is claimed nobody in survival can place a town hall or claim a flag in it.
- **Guaranteed capitals:** in new land the mod plans one walled capital of each faction in every 3 x 3 block of
  capital regions (6144 x 6144 blocks) where it finds fitting free land. Operators find them with `/awcapital locate`.
  `capital_regions_enabled` switches it off.
- **Recruits:** a claimed capital trains a recruit, a combat NPC with its own profile: the Empire Knight, the Norska
  Warband, the Nogg Wizard and the Sarkonid Sapper. The Undead capital trains none. The Recruit tab shows the cost
  in items, which come from your inventory first, then from a warehouse inside the capital. The holder and the
  holder's team recruit within 8 blocks of the hall.
- **Abilities:** each recruit uses one ability by itself in a fight. The Knight's Challenge draws attackers onto it,
  the Warband's Charge runs at a foe and hits harder, the Wizard's Hex throws a splash potion and the Sapper's satchel
  charge explodes. With Ars Nouveau installed the Wizard casts Ars spells instead. They spare their own side.

## Claimed structures

- A generated structure keeps its chests locked and its blocks slow to dig until you get in.
- **Every flag counts.** A structure or town with several flags opens for you when every one of its flags is claimed
  by you or your side (teammates, allies and friends). Claims of flags in unloaded chunks are remembered.
- **Capital towns with their hall:** the hall decides. The player who claimed the hall, and everyone friendly with
  them, can open the town's chests and dig there.
- **A locked chest says what is missing** on the action bar, and digging a locked container is slow on your screen too.
- In a claimed structure natural hostile mobs may spawn again.

## The world

- **Structures from missing mods:** many structure templates were made for 1.12 mods that are gone or renamed. Renamed
  blocks, creatures and items are placed under their new name when the mod is installed. A missing block takes a
  similar block of another installed mod or a vanilla one, never a block of value. A missing creature takes a stand-in
  of the same kind and strength. Chest slots whose item is missing are filled from a loot table roll. `/awstructure
  missing` lists what was replaced.
- **Biomes:** newer vanilla biomes and many Biomes O' Plenty biomes get the structures of the biomes they resemble.
  Biome names of missing mods in a template are filled by kind.
- **Structures step into the terrain.** Ground structures placed by world generation meet the land around them in
  steps instead of a cut box, keep at least 10 blocks from other structures and towns, and single structures keep
  `structure_min_distance` (48 blocks) from each other.
- **Towns:** pieces that 1.12 towns had are back, such as the Empire's ballista wall tower and
  watch commander tower and the Nogg Smingol invasion force. A town built where water stood above its ground level no
  longer keeps that water inside its walls (see "Known limits" for the ground around a town).
- **Spawners, flags and furniture** of structures hold against flowing water and lava.
- **Advanced spawners:** one given with a plain /give opens its settings screen with the default settings, and the
  shift + key screen of a spawner placer with a creature set shows that placer's settings. Before, the first opened
  nothing, and the second showed empty settings and wiped them on close.

## Other mods

- **FTB Teams:** members of the same party are teammates. Two parties that have both added each other as allies are
  friends. Party members open each other's claimed chests and share conquest credit. An ally opens your chests, town
  hall and capital hall, but gets no conquest credit, no Find and none of your NPCs on the town hall screen.
- **Epic Fight (optional):** NPCs that fight in melee can use Epic Fight's combat animations. Off by default
  (`npc_combat_animations`).
- **ServerCore:** NPCs, siege vehicles and their missiles keep full speed with no player near
  (`servercore_full_ticks`).
- **Ars Nouveau (optional):** the Nogg Wizard recruit casts Ars spells.
- **Inventory Profiles Next** sorts only your own inventory on Ancient Warfare screens.
- **Sodium:** a client crash near joined torque shafts is fixed.
- **Resource packs** can be changed in game. With 1.0.x this dropped you to the title screen.

## Commands

- `/awtown generate <town>` builds a whole town where you stand, or at `<x> <z>` (operators). `/awtown list` names
  the town templates.
- `/awcapital locate [faction]` and `/awcapital place` (operators).
- `/awconquest get`, `set`, `add` and `recount`, `/awrecruit give`, `/awnpctier` (operators).
- `/awstructure missing` counts and lists the missing biomes, blocks, items and creatures.

## Config

All keys are described in [CONFIG.md](CONFIG.md). New sections and keys since 1.0.1 include the NPC tiers and
promotion costs, `population`, `capital_recruits` and `npc_targets` in the NPC config, the content mapping, terrain
blending, structure distance and guaranteed capital keys in the structure config, `servercore_full_ticks` in the core
config and `classic_screens`, `glance_overlay`, `baton_pick_runs` and `render_town_bounds` on the client. The keys
`use_research_system` and `no_research_recipes` are gone.

## Since beta 3

- Water left inside the walls of new towns is fixed (issue 7). The town clearing now removes water and lava from the
  town floor up, waterlogged blocks included. Towns already generated keep their water.
- A client crash with Sodium near torque shafts is fixed (issue 9).
- Tree farm with shears (issue 10): each sheared leaf now gives the leaf item into the farm, for the energy of a normal
  leaf chop.
- The fish farm gives fishing treasure again, with the original mod's odds.
- The research leftovers can no longer be crafted, bought or found in loot (see "Getting started").
- Windmills, flywheel stacks and waterwheels no longer vanish while still on screen when their control block leaves
  the view.
- A private mailbox opens only for the player who placed it and for operators (see "Before you update").
- Claiming a flag names the structure in plain words, not by its template id. A claim refused because part of the
  structure is not loaded, or because the flag is in no structure, now says why. A flag someone already holds still
  refuses in silence.
- The routing order screen warns when a point is an Out only port that should take items in, or a block face with
  no item slots.

## Known limits

- **Promotion** stops at tier 3. The capital title has no effect.
- **NPCs** do not pick up, drink or throw potions and have no carry slots for travel food.
- **There is no spawner recipe for the siege engineer.**
- **Population count in old worlds** fills in only as areas load, so the town hall can show fewer NPCs than you own
  until you have visited them (`/awconquest recount` counts the loaded ones).
- **Scout tab:** the list can be up to 30 seconds old. A structure whose flag lies in an unloaded chunk gets no
  "covers" line when you place a hall in it.
- **NPCs tab:** an NPC in an unloaded chunk shows where it was when its chunk unloaded. A Find on an NPC beyond your
  view range answers, but the outline shows only once you come close enough to see it.
- **Recruits** come without gear. The warehouse search for their cost covers only the loaded parts of the capital.
  With `sapper_charge_fire` on (off by default), a fire from the satchel can spread like any fire, also into
  protected areas.
- **ServerCore** versions from before 2.0 need the mod's entity ids added by hand. Current versions are handled.
- **Terrain blending:** on steep sites a wall of several blocks can remain at a structure's edge, where the bank is
  too high to step down within the border. At a shore the cut can end in a straight edge, because blocks next to
  water are left standing.
- **Towns by a lake:** a lake above a town's ground can flow in over the town's edge, and the cut ring around a town
  can fill with water up to a nearby lake's level, so new pools can appear outside its walls.
- **Faction NPCs guard their chests:** a chest that came with a generated structure stays closed to every player in
  survival, the owner and allies included, while an armed faction NPC is alive inside that structure's area. The
  nearest one glows for a moment. Clear them out first. Spawners in a capital can bring new ones.
- **Quarry throw-away slots** match exact items only.
- **The worksite's Workers tab** lists only workers in loaded chunks.
- **The Warehouse Port** shows other mods at most 54 slots. For AE2 or Refined Storage 2, use the Network Link.
- **Torque distributors** take input from the back only.
- **Faction cavalry made with `/summon`** gets no horse unless the command adds `{horseLives:1b}`.
- **Numbers:** tier bonuses, level caps, costs and the free-arrow rate can all be set in the config.
- **Screens:** some admin screens, the siege engine item tooltip and a few chat messages are in English in every
  language. The descriptions on the settings screen are in English.
- **Translations:** translations added or changed in 2.0 were machine translated and have not been read by native
  speakers. Corrections are welcome as issues.
- **Drafting station:** if a mod is removed while the station still collects its resources, the station may wait
  forever. Cancel it if that happens.
- Behaviour kept from the original mod on purpose, and the 1.12 parts that were not ported (mobile siege weapons,
  boats, the battering ram and others), are listed in [DETAILS.md](DETAILS.md).

## Reporting problems

Report at https://github.com/Mahd-Labs/AncientWarfare2-Reforged/issues, not to the original authors. For a crash,
add the crash report and `logs/latest.log`.

---
Full changelog: [CHANGELOG.md](../CHANGELOG.md). The beta notes, as history:
[beta 1](RELEASE-NOTES-2.0.0-beta.1.md), [beta 2](RELEASE-NOTES-2.0.0-beta.2.md), [beta 3](RELEASE-NOTES-2.0.0-beta.3.md).
