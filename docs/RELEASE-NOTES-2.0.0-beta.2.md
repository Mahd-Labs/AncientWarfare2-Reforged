# Ancient Warfare 2: Reforged 2.0.0-beta.2

The second beta of the 2.0 redesign. **Back up first:** a world opened in a 2.0 beta cannot go back to 1.0.x. 1.0.1 stays the stable file.
Worlds from 2.0.0-beta.1 load as they are.
Client and server must both run 2.0.0-beta.2 (network version 3): a beta 1 or 1.0.x client is refused when it connects to a beta 2 server (and the other way round), with a version message, instead of being disconnected later.

## Conquest

- **Population cap:** each player may own 50 NPCs at the start. At the cap, placing a new NPC from a spawner item is refused in survival, and you keep the item. Nothing is ever removed. Creative players are not refused, but their NPCs count.
- **Conquest raises the cap:** claiming a generated structure's protection flag counts 1, 2 or 3 conquests by its size (value 50-99, 100-199, 200 and up, smaller ones count nothing). Each conquest adds 50, up to 1000.
  - A structure counts once, for the first claimer and their team. Its other flags give no credit later.
- **Team credit:** conquests count for every member of the claimer's team (vanilla teams, FTB Teams parties), online or not. Allies don't share. Members who were away are told when they log in.
- **Town hall:**
  - the Hall tab shows your conquests and your NPCs against the cap,
  - a new **Scout** tab lists up to 8 unclaimed structures within 1,000 blocks, nearest first, with direction, distance and what each counts,
  - placing a town hall inside a structure your side conquered tells you whether its range covers it.
- **Reach by conquest:** a town hall's range can be set up to 100 blocks plus 10 per conquest of its owner, up to 300. New halls still start at 100. A hall already set higher keeps its range and can only be lowered.
- **Town borders:** a map tile on the town hall screen (or a key, unbound by default) draws the range of every town hall you may command within 200 blocks, in green. It is your own switch, off by default. Nobody sees anyone else's town halls (capital halls excepted).
- **Capital halls:** each walled faction town (Empire, Norska, Nogg, Sarkonid, Undead) is a capital with a capital hall beside the town's leader, placed when the town generates.
  - Claim it at the hall when the whole town is clear of hostile faction NPCs and spawners, catacombs and towers included. It counts the town's conquest plus 1 more (`capital_bonus`), for you and your team, and gives a title.
  - The hall becomes your town hall for the whole town. Everyone else sees a read-only Capital screen.
  - Until a capital is claimed, nobody in survival can place a town hall in it, and nobody can claim a flag in it. After the claim, only the claimer's side can (flags give no extra conquest).
  - Creative players can claim without the check. If the town was not clear, it counts for them alone.
  - With town borders on, everyone sees capitals' outlines: gold if unclaimed or yours, red if someone else's.
  - Beta 1 worlds: a walled town gets its hall when a player first walks in. A town someone already conquered gets its hall already claimed for that player, with no extra conquest. Until the hall appears, the town keeps the old rules.
  - Operators: `/awcapital place` places or moves a town's hall. Config: `capital_halls_enabled` (structure config) and `capital_bonus` (NPC config).
- Without structure generation the cap is fixed at 1000 and the reach at 100.
- In a claimed structure natural hostile mobs may spawn again, also after a restart. Structures remember that they were conquered across restarts.
- Operators: `/awconquest get`, `set`, `add` and `recount`, and `/awcapital place`.
- Full details: the new Conquest page in the wiki.

## Capital recruits

- A claimed capital trains a **recruit**: a combat NPC with its own profile from tier 1.
  - Empire: **Knight** (soldier, +15 % health, +4 armour).
  - Norska: **Warband** (soldier, +15 % melee damage on the whole hit, +10 % speed).
  - Nogg: **Wizard** (archer, +20 % arrow damage, +5 % speed).
  - Sarkonid: **Sapper** (soldier, +3 armour, +10 % health).
  - The Undead capital trains none.
- **Recruit tab** on the capital hall:
  - It shows the unit, its cost, where the items come from, and your NPCs against the cap.
  - **Recruit** gives a spawner item. It goes into your inventory, or drops at your feet for you alone when the inventory is full.
  - The status line shows the result of a click, or what still stops you. The button stays greyed until the server answers.
  - Shift-click moves nothing into the hall's hidden food slots while the tab is open.
- **Cost:** items only, for example a Knight takes an iron sword, a shield, 4 gold ingots and a food bundle.
  - They come from your inventory first, then from the nearest warehouse inside the capital that you may command.
  - Only undamaged, unenchanted, not renamed items count. Nothing is taken unless all of it can be paid.
- **Who may recruit:** the holder and the holder's team, within 8 blocks of the hall. Friends see the tab and the cost, but cannot recruit (with FTB Teams, a friend is a party both sides have made an ally). Creative players recruit for free.
- **Placing** the item gives you the recruit like any NPC. It counts against your population cap, and it is refused at the cap in survival.
- A recruit levels and promotes like its class, and keeps its profile at every tier.
- Operators: `/awrecruit give <players> <unit> [count]` gives the full count, in several stacks if needed. It also works in worlds without capitals.
- A fast double click on Recruit buys one recruit, not two.
- **Abilities:** each recruit uses one ability by itself in a fight, against a target it already fights.
  - Knight, **Challenge** (every 30 s): mobs within 8 blocks that attack the Knight's allies turn on the Knight (at most 6, never bosses), and the Knight gets Resistance I for 10 s.
  - Warband, **Charge** (every 15 s): while it walks at a foe 5 to 14 blocks away that it can reach, it runs 40 % faster for 3 s, and its first swing deals 30 % more damage and knocks back harder.
  - Wizard, **Hex** (every 12 s): it throws a splash potion of Slowness, Poison or Weakness at a foe up to 16 blocks away. The undead get Weakness instead of Poison.
  - Sapper, **Satchel charge** (every 20 s): it throws a charge at a foe 5 to 16 blocks away that it can see. The charge lies 1.5 s and explodes.
  - Hex and the satchel spare the thrower's side, villagers, traders and golems. They spare other players unless the server allows PvP. The satchel breaks no blocks by default.
  - The Wizard holds its Hex (or Ars spell) while one of its own side stands in the path to the target (you, your team, your and their NPCs, villagers, traders, golems, your pets, and players while PvP is off), and throws once the way is clear. A cow or the target's own mount in the way does not stop it.
  - Hex now reaches targets above the Wizard, such as a flier or a mob on a ledge: it throws fast and nearly straight at them.
  - Your pets count as your side also while you are logged off or in another dimension: recruit throws and your NPCs leave them alone.
  - The NPC screen shows the ability and its cooldown. Cooldowns are not saved: a recruit that loads starts ready.
  - Config: a switch for all abilities, and a switch and a cooldown for each. With `capital_recruits_enabled = false` recruits use no ability either.
- Config: the new section `capital_recruits` of the NPC config (on/off, the four profiles, the costs, where items come from, the abilities). A cost entry with a bad item is dropped whole, and that unit keeps its default cost.
- Full details: the new Capital recruits page in the wiki.

## NPCs

- **Promotion costs:** tier 2 takes 5 of your XP levels. Tier 3 takes 10 levels plus, for soldiers, archers, medics, commanders, farmers, lumberjacks, miners and craftsmen, the class's tool or weapon in iron (a bow for archers) and 2 gold ingots. Every other NPC pays 3 gold ingots and no tool. The items come from your inventory first, then from the warehouse of an armoury that serves the NPC. Nothing is taken unless all of it can be paid. Creative players promote for free. In survival only the owner can promote.
- **Medics:** a new **Heals all** switch on the medic's screen, off by default (also in existing worlds). Off, medics heal only players and NPCs and stop walking to hurt animals, pets, villagers and golems. The command baton's new **Heal** order makes the selected medics heal what you aim at, whatever the switch says.
- **Medic tiers give reach:** each tier above the first lets a medic heal from 1 block farther away (tier 4: 3 blocks), when it can see the patient. It stops there and faces the patient. The amount healed grows with the level only, 0.5 x (1 + level x `npc_level_damage_multiplier`) per second. The tier no longer multiplies it (a tier 4 medic at level 0 heals 0.5 a second, as at tier 1). With `medic_heal_scales` off: 0.5 from right next to the patient, as in the original. Faction priests are unchanged.
- **Town hall NPCs tab:** lists the hall's NPCs that are loaded and that you may command, grouped by job and nearest first, each with its distance and direction from the hall. **Find** outlines that NPC for you alone for 90 seconds, through walls. One NPC at a time, press again to restart. NPCs in unloaded chunks are listed too, as "last seen … m <direction>": where they were when their chunk unloaded, without a Find button. Only their owner and the owner's teammates see those rows, not friends. An NPC shows up this way once it has unloaded after the update.
- **Target lists:** new section `npc_targets` in the NPC config with two lists, both empty by default. Entries are mob ids or `#tags`. An id without a namespace means `minecraft:`.
  - `extra_hostile_mobs`: your NPCs attack these on sight, on top of the built-in list. Factions that hunt hostile mobs attack them too.
  - `ignored_mobs`: no NPC picks these as a target on sight, workers do not flee from them, and NPC potions and recruit abilities leave them alone. This list beats every other list.
  - It works both ways: a mob on `extra_hostile_mobs` that attacks players also hunts your NPCs, and a mob on `ignored_mobs` no longer goes for NPCs on sight.
  - Your NPCs still fight an ignored mob that hurts them or you. Faction NPCs do not.
  - The lists apply when the file is saved, without a restart. An NPC holding a target that becomes ignored lets go of it, unless you ordered that attack.
- **Fliers:** melee NPCs let go of a target that stays more than 3.5 blocks above their feet and off the ground for 5 s without coming within reach, such as a phantom overhead. They take it again as soon as it comes down or within reach. A target you ordered them to attack is never dropped this way, and one that hurts them is still fought. Archers are unchanged.
- **Creative players** can open another player's NPC screen with a click to promote it for free. The other controls stay greyed. For traders it is a sneak click. A plain click still trades.
- **Later vanilla mobs:** your NPCs now attack pillagers, ravagers, drowned, bogged, zoglins, piglin brutes, hoglins, breezes and phantoms on sight. Creepers, endermen, piglins and wardens stay off the list on purpose.
- A worker that can't reach its assigned worksite says so ("Can't reach …, keeps trying"), and the worksite's Status line reads "a worker can't get here". It keeps the assignment and goes as soon as the way is clear.

## Towns

Pieces that 1.12 towns had and the port had lost are back:
- Empire walled city: the **ballista wall tower** (in the largest cities' walls), the **watch commander tower** and the **stock barn** outside the walls.
- The stock barn's goats are vanilla goats now (they spawned nothing before), and its two gables have no holes.
- Nogg towns, walled and unwalled: the **Smingol invasion force** outside the town.
- Norska unwalled town: the **glass worker**, only when the Zoo and Wild Animals mod (`zawa`) is installed.

## Farms and compatibility

- **Farmer's Delight rice:** the crop farm harvests rice and its panicle as one plant. The panicle's drops go into the farm (with the farm's fortune) instead of falling on the ground.
- **Warehouse Armoury:** a new **Special arrows** switch (Settings, off by default, also for armouries from beta 1). Off, archers get plain arrows only and use up the special arrows they already hold.
- **Warehouse Port:** the AE2 hints now say what happens: an In port on a high-priority storage bus gets what the network takes in, and an import bus on an Out port takes only what fits.
- The Epic Fight setting's description names medics too (they were already animated in melee).
- **ServerCore:** NPCs, siege vehicles and their missiles now opt out of ServerCore's activation range by themselves, so they keep full speed with no player near (before, they ticked once a second beyond 16 blocks from a player). They carry ServerCore's own `exclude_ear` tag, also those from existing worlds once they load. The new `servercore_full_ticks` setting (core config, on by default) turns it off.
- **Ars Nouveau (optional):** with it installed, the Wizard casts Ars spells instead of throwing Hex, with no mana.
  - Attack: by default a projectile with Harm, at a foe up to 16 blocks away in sight. Self-heal: below half its health it casts Self with Heal instead.
  - The cooldown follows the spell's cost: 9 s for the default attack, 12 s for the default heal.
  - Only 18 Ars Nouveau glyphs are allowed: Projectile, Self, Harm, Heal, Wither, Wind Shear and 12 augments. Any other glyph is dropped from the spell with a warning, and without a usable attack spell the Wizard uses Hex.
  - With **Ars Elemental** installed, Spark and Envenom are allowed too. Its other glyphs stay refused, and the self-heal may hold neither. Spark damages and shocks the target. Envenom poisons it (not the undead): from a Wizard each hit puts on Poison again, because the casts come at least 5 s apart.
  - The spells spare the Wizard's side, as Hex does. Config: six `wizard_ars_*` keys in `capital_recruits`.

## Screens and config

- The mod's settings screen names each file (Core, Automation, NPCs, Structures, Siege weapons and the two client files) instead of five buttons all called "Common settings".
- Every section and entry inside the settings screens has a readable name in English and German, and labels too long for their row are shorter. The full wording stays in the tooltips.
- New config: the `capital_recruits` (recruits), `population` (cap, conquest, reach, scout radius, capital bonus) and `npc_targets` (target lists) sections of the NPC config, promotion cost keys in `tiers`, `servercore_full_ticks` in the core config, `capital_halls_enabled` in the structure config and the client option `render_town_bounds`.
- German: the NPC screens say "Stufe" for level and "Optik" for skin.
- New world data file `AWPopulationData` (NPCs per owner, conquests per player). In old worlds your NPC count fills in as their areas load.

## Fixes

- Crop farm: the panicle of Farmer's Delight rice was dropped beside the farm on every harvest.
- Guard on a selected NPC: the wheel and hotbar hint promised a guard that never happened.
- Settings screens: entry names cut off at "ancientwarfare.configuratio…".
- A commander gave its Strength buff to every NPC in range, whoever owned it. Now only to NPCs its owner may command.
- A player could be refused at login with "Invalid player data" when the mod still listed them in a team they had left besides another team (a scoreboard team changed while they were offline, or FTB Teams removed from a world with parties). The old team is now dropped at login.
- A player could be disconnected when an Ancient Warfare screen was opened for them before their game had the block or creature it belongs to (for example a screen opened by a command right after a teleport). The screen now just closes, with one line in the log.
- Dragging a scroll bar's handle in screens with slots (town hall Scout and Deaths tabs, warehouse, mailbox, orders, drafting station, vehicle ammo, ...) did nothing. Only the wheel and a click in the bar scrolled.
- A right click on a trader that opened nothing gave no reason. A hungry trader now says "This trader is hungry and won't trade until it is fed." on the action bar, and a trader busy with another player says "This trader is busy with another player." (faction traders too). Who may trade is unchanged: the owner still gets the NPC screen, and a hungry trader still does not trade.
- Servers: a modified client could change a trader's trades from the trade screen, or take items from or put items into a player-owned trader's stock through it (faction and player-owned traders). The server now ignores trade lists sent from that screen, trades only by the trader's own list as the screen shows it, and the stock can only change by a trade. Only the creative setup screen edits a faction trader.
- A single player world opened after playing on a multiplayer server in the same game session had no structure templates (no structures generated, "Template could not be located") until `/awstructure reload`. It keeps them now.

## Known limits / not tested

- **Town borders** at render distance 4: seen from outside, the far half of a large border box may not be drawn. At 12 the whole box draws.
- **FTB Teams:** team credit for conquests has not been tried in a game with FTB Teams installed.
- **Population count in old worlds** fills in only as areas load, so the town hall can show fewer NPCs than you own until you have visited them (`/awconquest recount` counts the loaded ones).
- **Scout tab:** the list can be up to 30 seconds old. A structure whose flag lies in an unloaded chunk gets no "covers" line when you place a hall in it.
- **Medic Heal order:** checked on a resting target. Healing a target that is moving or being attacked has not been checked.
- **Rice:** a full farm inventory and fortune hoes with rice have not been checked.
- **Settings screens:** entries below the first screenful were checked by reading, not on screen, in a few sections.
- **Recruits:**
  - Recruits come without gear: equip them like any soldier or archer.
  - The warehouse search covers only the loaded parts of the capital.
  - With `sapper_charge_fire` on, a fire from the satchel can spread like any fire, also into protected areas.
- **NPCs tab:** an NPC in an unloaded chunk shows where it was when its chunk unloaded, and only once it has unloaded after the update. A Find on an NPC beyond your client's view range answers, but the outline shows only once you come close enough to see it.
- **Find for an FTB Teams friend:** not tested.
- **Find with shader packs:** not tested.
- **Envenom from a Wizard** (Ars Elemental) only re-applies Poison: the casts come at least 5 s apart, so it never turns into Venom.
- **ServerCore before this beta:** on a server running 1.0.x or beta 1, add our entity ids by hand under `activation-range: excluded-entity-types:` in `config/servercore/config.yml`. Use only ids your installed version has: one unknown id makes ServerCore ignore its whole config file.
- **Not in this beta yet:** research (the book and station still do nothing), tier 4. The capital title has no effect yet.

---
Full changelog: CHANGELOG.md.
