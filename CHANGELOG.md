# Changelog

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
