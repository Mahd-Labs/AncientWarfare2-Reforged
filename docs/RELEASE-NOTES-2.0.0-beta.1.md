# Ancient Warfare 2: Reforged 2.0.0-beta.1: release notes

The first public beta of the 2.0 line, a redesign of how the mod progresses. It also adds new warehouse blocks that
equip your NPCs. Compared with 1.0.x (`2.7.0-reforged.1.0.1`). The jar is `2.7.0-reforged.2.0.0-beta.1`.

**1.0.1 stays the stable, recommended file.** Play the beta on a copy of a world, or in a new one.

## Before you update

- **This is a beta, on the beta channel.** 1.0.1 stays the stable file. If you just want to play, stay on 1.0.1.
- **Back up your world before you open it in the beta.** Better still, play the beta in a new world or on a copy.
- **There is no way back.** Once a world is opened in the beta, it can't be opened in 1.0.1 again. Faction NPCs would be lost (their ids changed), and so would your NPCs' tiers and kept levels.
- **Worlds from 1.0.0 and 1.0.1 load** with their blocks, NPCs, inventories, worksites and homes.
- **On a server, every player needs the same beta file.**
- **What your old NPCs and items become:**
  - NPCs already in your world keep working exactly as before. An old Combat NPC still becomes whatever it holds (a sword makes a soldier, a bow an archer). An old Worker still takes any tool.
  - Old **Combat NPC** and **Worker** spawner items in your inventory still work and spawn these old-style NPCs. They can't be crafted any more; new NPCs are crafted by class (see "NPC classes and arrows").
  - An old worker needs a tool from you before a Warehouse Armoury serves it (an empty hand doesn't say which tool it needs); after that the armoury serves it as the class its tool names (a hoe: a farmer).
  - **Your archers shoot slower at first.** Archers from your old world start with an empty quiver. They shoot a free arrow every 2.5 seconds instead of every 1.75 until an armoury fills their quiver, or until you put arrows in their off hand.
  - The **research book** and **research station** stay in your world but do nothing now (see "Known gaps in this beta").
  - Old faction NPC ids in spawners, commands and configs still work.
- **Two save bugs in 1.0.x are fixed in the beta only.** Items in mailboxes, and items that hoppers, couriers or shift-clicks moved in and out of worksites and other machines, could be lost or doubled when their chunk unloaded. 1.0.x keeps these bugs.

## What changed since 1.0

### Getting started

- **No research needed.** Every Ancient Warfare item can be crafted from the start.
- **Most recipes moved to the ordinary crafting table** (101 of the 214 former research recipes). Siege vehicles,
  vehicle parts and most ammunition (113 recipes) still use the engineering station, without research, for now.
- **Cheaper start:** the worker spawner costs one gold instead of two. The food bundle takes any four foods
  (duplicates are fine), except raw meat, raw fish, foods that can poison you and the ominous bottle.

### NPC classes and arrows

- **NPCs are crafted by class.** Each class has its own spawner recipe: gold, a food bundle and one item that names the class.
  - Fighters (2 gold): Soldier (wooden sword), Archer (arrow), Medic (glass bottle), Commander (wooden command baton).
  - Workers (1 gold): Farmer (wooden hoe), Lumberjack (wooden axe), Miner (wooden pickaxe), Craftsman (wooden hammer).
  - The item is used up. **The NPC arrives empty-handed:** hand it its weapon or tool, or let a Warehouse Armoury do it.
  - **A class is fixed.** An archer's hand takes only bows; a farmer's hand takes only hoes. Hover the hand slot to see what it takes.
- **Archers and arrows:**
  - An archer with real arrows shoots every 1.75 seconds, and each shot wears its bow. With no arrows it shoots a free arrow every 2.5 seconds, and the bow doesn't wear.
  - Its quiver holds 64 arrows per tier. An archer served by an armoury refills its quiver there once it is below half.
  - Special arrows (tipped, spectral, other mods' arrows) go in its off hand and are shot first, at targets that don't have their effect yet.
  - Archers have a **Stand ground** switch.

### Your NPCs

- **Tiers and promotion.** Your NPCs start at tier 1. From level 10 the **Promote** button on the NPC's screen
  can be used (it is always shown, and says why not yet); only the NPC's owner can promote it. It takes the NPC to tier 2, and later tier 3.
  - On promotion the levels the NPC earned are **kept as a bonus** and its level counter starts again at 0, with a
    higher cap (tier 1 cap x 2, then x 3; 20 and 30 with the default cap of 10). The kept levels are shown: "(+10)"
    at the end of the "Lv 0 / 20" line on the NPC's screen (hover it for the tier and an explanation) and
    "Lv 0/20 (+10 kept)" in the look-at panel.
  - Health, damage and work use kept plus current levels, and each tier adds a further x1.25. A promoted NPC is never
    weaker than before, and it is healed to its new maximum health.
- **Medics.** A medic's healing now grows with its level and tier the way a soldier's damage does: 0.5 health per
  second at tier 1 level 0, 0.75 at tier 1 level 10, about 3.1 at tier 3 with 60 levels (kept plus current) and about
  5.9 at tier 4 with 100. A medic with a hurt ally in range heals before it chases enemies, but fights back when
  attacked, obeys attack orders, and still follows you, answers the alarm and eats first (healing stops for each of these
  while it lasts, then picks up again); while it follows you it heals only those near you, and leaves a patient behind
  when you walk on. It picks enemies by itself only within 6 blocks and does not follow one more than 8 blocks from
  where it stood; then it goes back. Both can be switched off (`medic_heal_scales`, `medic_stays_near`). Faction priests are unchanged.
- **Fixed from 1.0:** a loaded or unpacked NPC no longer has attack damage -1 until its next level-up.
- **Fixed:** closing an unnamed NPC's screen no longer gives it an empty name that blanked its title; NPCs saved with
  such a name lose it on load.
- **Fixed: NPC max health with other mods' health bonuses.** When another mod gives every mob extra max health (for
  example "+150 %", as some packs do), the NPC's base max health grew with every save and load in 1.0.x
  (30, 75, 187.5, ...). Earlier 2.0 test builds kept the base but cut the current health on every load instead. Both
  are fixed: your NPCs' max health and current health now stay as they are across restarts. (Faction NPCs, as in
  1.0, go back to their faction's health and heal to full each time they are loaded.)
  - Upgrading repairs NPCs whose max health grew in 1.0.x: on the first load they get the max health their type,
    levels and tier give (or their creative override), and keep their current health up to that maximum.
  - A custom max health from 1.0.x is kept when no other mod changed that NPC's max health.
- **Weather:** workers keep working in rain when they have a roof over their heads, and look for cover near their
  work before going home. Couriers ignore rain completely. Other NPCs, and night behaviour, are as in 1.0.
- **Homes and beds:** a new worker, courier or other non-soldier treats its town hall as home instead of the spot
  where you placed it, and sleeps in the free bed nearest the hall. Soldiers keep the spot where you placed them. A
  home you set yourself is never changed, and NPCs from your 1.0 world keep the homes they had. The first town hall an
  NPC belongs to stays its home while that hall's range still reaches it.
- **Safety:** couriers and other non-fighters run from danger: home, or towards their town hall when the danger is
  at their home or they have none. If a monster stands in the way, they wait at a distance. They remember a threat
  they have seen for a while, also when they lose sight of it, and do not go back to a place it stands near. They do
  not out-run a monster that chases them: it will usually catch and kill them. Guards and walls are what keep workers
  alive.
- **No more doorway jams:** NPCs stuck pushing each other step aside after a few seconds and try again.
- **New screens.** Every screen of the mod has a new, darker look with tabs and a help line at the bottom:
  - hover anything and the help line says what it does, or, in orange, why you can't use it right now;
  - an option in the client settings (`classic_screens`) keeps the new layout in the classic light look;
  - Tab moves between controls; Esc first leaves a text field, then closes; the inventory key closes every screen.
- **NPC screens:**
  - The NPC's screen shows level, tier and experience at a glance, with the Promote button always visible.
  - Work, combat, upkeep, routing and trade orders: long lists scroll, rows move with ▲ ▼, times show as minutes and
    seconds (also under a minute, which 1.0 showed as 0.00), and each routing action is named in full.
  - Number fields: double-click one to type a value; Enter keeps it, Esc drops it.
  - The town hall has a Deaths tab: who died, of what ("Shot", "Blown up" ...), where, and whether a priest raised
    them; clearing it asks for a second click.
  - In creative mode the creative controls have level and tier steppers (click 1, shift 5, ctrl to the end, mouse wheel),
    applied at once. The health, damage and armour overrides show "Default" when unset.
  - Closing the creative controls no longer resets the damage and armour overrides it does not show (1.0 did); only
    values you changed are written.
  - Choosing a skin from the creative controls no longer clears the NPC's owner, its wander setting and its overrides
    (1.0 did when the skin was the only change).
  - Labels and buttons too long for their place in another language are cut with "…", with the whole text in the
    tooltip; tooltips stay on the screen at every GUI scale.
- **Research book:** opened from a research station, Esc or the inventory key go back to the station first.
- Server operators get `/awnpctier` to read or set an NPC's tier (a testing aid: the NPC keeps its current level, and no levels are kept as a bonus). Setting a lower
  tier brings the level down to that tier's cap.

### The Warehouse Armoury, the port and the Network Link

Three new blocks work inside a warehouse's area.

- **The Warehouse Armoury** equips your NPCs from the warehouse's stock.
  - NPCs in its range (32 blocks to start) walk over when they are idle and take what they lack: weapons, tools, armour and arrows.
  - **Combat** and **Workers** tabs choose what each group gets. **Settings** sets the range, the lowest tier it serves, and three switches:
    - **Upgrades:** swap for clearly better gear.
    - **Renamed items:** hand out items renamed on an anvil, or keep them for you.
    - **Takes worn gear:** take back worn items below a set durability, but only when a new one waits for that NPC.
  - The **Served** tab lists every NPC in range and what it still lacks ("no armour", "can't reach", "armed").
  - Each NPC has a **Use armoury** switch on its own screen. Switch it off to choose all of its gear yourself.
  - An NPC on a Move order or at its post goes back there after its trip. One on a Guard order or following you leaves only to fetch a weapon or tool for an empty hand, then goes back.
  - Its block has a weapon rack on the front and a red shield on its sides.
- **The Warehouse Port** lets pipes and hoppers move items in and out of the warehouse.
  - Modes: **In only**, **Out only** (the default) and **In and out**. Gold marks for In and red marks for Out show the mode on every side.
  - An **Allow / Block** filter with nine slots. The filter ignores wear, so a used sword in it lets every sword of that kind through, however worn; enchanted or renamed items must match the filter item's enchantments and name.
  - Out costs no worker energy. Pipes see up to 54 stacks; items that don't stack show one slot per item, up to 9 of a kind.
- **The Warehouse Network Link** is for Applied Energistics 2 and Refined Storage 2 (see "Other mods").
- **Only the owner's team** can change an armoury, port or link.

### Worksites

- **Workers find work over the whole town hall range**, not only near where they stand.
- **Each worksite says why it is not working** on its screen, for example "nothing to do", "output full",
  "nothing to plant", "no water in the area", "off (redstone signal)" or "blocked, maybe a land claim".
- **Worksite screens have tabs:** Farm, Workers, Sides and Bounds (plus Herd, Catch or Depth on the animal farm, fish
  farm and quarry). On crop, tree and fruit farms, click single blocks in the Bounds tab to leave them alone.
- **Fixed: a farm's area at its default size** (reported on GitHub). A new farm or warehouse got an area 7 wide where
  it allows only 5 without a size upgrade, so part of it lay outside what you could set, it could not be set back to its
  default after shrinking, and the ▲ ▼ ◀ ▶ buttons did not move it. A new one now starts 5 x 4 (the quarry keeps 7 x 4).
  An area that is already wider (an older world, or after you take out a size upgrade) can be moved and shrunk, and the
  plots you ticked are kept when you move it.
- **The Sides screen and routing orders make sense now:** Top, Bottom, Front, Back, Left, Right (as seen from behind
  the block), with the compass direction each one points, in one fixed order, with tooltips.
- **Quarry throw-away slots:** put cobblestone or dirt in one of the 5 slots and the quarry throws those away instead
  of filling up and stopping.
- **Fixed from 1.0: slots that take only certain items now refuse others on a click too.** A plain click could put
  any item into the crop farm's Seeds or Bone meal slots, the animal farm's food or tool slots, a siege engine's ammo
  slots, the Stirling generator's fuel slot or the research station's book slot, and the screen then showed it
  wrongly. Shift-click, hoppers and pipes already followed the filter; now every way in does. A backpack can no
  longer be clicked into another backpack, and an NPC's armour slots refuse anything but armour for that slot also
  when another mod inserts it.
  - Shift-clicking an item into a worksite never puts it into the worksite's output any more: with its input slots
    full the item stays with you.
  - Cocoa beans go into the fruit farm (they grow on jungle logs), not the crop farm; golden carrots are not animal
    farm feed. Both are refused by the other farms, as their hoppers already did in 1.0.
- **Stock linker without its warehouse:** a stock linker whose warehouse is missing or not loaded now gives no
  signal, whatever its rules say (1.0 gave one when a rule held for a count of 0, such as "less than 5"). Its rules are
  kept and work again once the warehouse is back.
- **Warehouse search:** a word matches the item's name; `@word` its mod, `#word` one of its tags, `$word` its tooltip.
  Words with a space between must all match; `|` separates alternatives. While Shift is held the list keeps its order,
  so shift-clicking items out does not move the rest.
- **Fruit from other mods** that you pick by right-clicking (for example Pam's HarvestCraft 2 trees, Mama's Herbs and
  Harvest fruit leaves, Farmer's Delight tomatoes) is picked by the fruit farm and lands in its output. Pack makers
  can add blocks with the block tag `ancientwarfare:fruit_farm/right_click` and exclude them with
  `ancientwarfare:fruit_farm/never_right_click`. Fruit that nobody listed is found by itself; server owners can switch
  that off with `fruit_farm_auto_detect_right_click` (the tag always works). A farm whose output is full stops picking
  and says "output full".
- **The town hall's range** on its screen follows the server's maximum, not the client's own config.
- **Less server load from a worksite workers cannot reach** (for example one walled off): a worker no longer searches
  for a path to it again almost every time it moves. After a failed search it waits 1, then 2, then 4 seconds before
  searching for the same place again. Part of `reuse_paths` (on by default).

### Shorter waits, and the reason on screen

- **When an NPC waits, the look-at panel says why and for how long**, for example "Waiting: can't reach the armoury, 10 s" (the seconds count down).
- **An NPC that can't reach the armoury** tries again after 10 seconds, then after longer gaps of up to 2 minutes. Being carried or teleported more than 4 blocks (its own walking doesn't count), a new order, a change to its gear, or an armoury placed or linked in range ends the wait. NPCs stuck in the same spot take turns trying, so they don't all search at once.
- **"Nothing in stock"** lasts up to 1 minute and ends as soon as the warehouse gets new gear.
- **A worker that can't reach a worksite it chose itself** gets no closer for 10 seconds, gives it up and tries again after 30 seconds, then after longer gaps of up to 2 minutes. The worksite's status line shows it too. A worksite you assigned it to is never given up.
- **A worksite that skips another mod's faulty block** rests 1 minute first, longer only if it fails again (up to 5 minutes). A replaced block is worked on again at once.
- **An NPC that can't reach its town hall bed** looks again after 1 minute, then after 2. Placing a bed or giving it a new home ends the wait.

### Commanding

- **Send a worker to a worksite:**
  - with the command baton (new modes Assign to Worksite / Clear Worksite);
  - or with the **Work Pointer** from the worker's screen: right-click a worksite with it. It is only for the player
    who took it and runs out after 5 minutes or when dropped.
  - The worker's screen shows "Works at" (also when the site is far away or in another dimension) with a button to
    clear it, and the worksite's screen has a Workers tab.
  - A worker sent to a site with no work waits there. A work order item in the NPC still comes first.
- **An NPC can't guard itself.** A Guard order aimed at one of the selected NPCs is refused for that NPC (it keeps
  its old order; the others guard it), and the chat says so. Before, such an NPC stood guard over itself for good and
  only went to the armoury for an empty hand. An NPC saved with that order has no order when the world loads.
- **Follow me / Stop following** baton modes, for the NPCs you selected with the baton.
- **Command wheel:** press **H** with the baton in your main hand. Every baton command is on one wheel: the ones that
  act on what you aim at above, the ones that work anywhere below. The bottom line says exactly what a pick will do.
  - **Every pick becomes the baton's mode**, so **Z** repeats it later at a new aim. The wheel's centre and the line
    under your crosshair show the mode; a second line there says what Z would do now, or (in orange) why it can't.
  - **"On pick"** switch in the wheel (or **Tab**): "Apply and run" (the default) runs the pick at once at what you
    aimed at when you opened the wheel; "Apply" only sets the mode, and Z runs it. It is remembered
    (`baton_pick_runs` in `ancientwarfare-npc-client.toml`).
  - Hold H and release over a command, or tap H and click. H again, the inventory key, right-click or Esc close the
    wheel without a change.
  - Sneak + scroll steps through the same modes in the same order, without a chat line per step.
  - Clear home and Clear upkeep no longer need you to aim at something.
  - Change the key in Controls ("Command wheel (with the baton)"); a mouse button works too. A crafted baton starts in
    the Move mode.
- **Look at your NPC or worksite** to see a small panel: what it is doing, why it is idle, its food and level. Sneak
  for more detail. Other players' NPCs show only their name and job, and their worksites only their name and owner, and only when you can see
  them (not through walls). Switch it off in the client config (`glance_overlay` in `ancientwarfare-npc-client.toml`) or with
  a key you bind in Controls ("Look-at panel on/off").
- **The inventory key closes every Ancient Warfare screen**, as Escape does, also the ones without slots (work order,
  creative controls, town hall). While you type in a text field the key types. The structure scanner's settings
  dialogs go back to the scanner.

### Screens

- **Resource packs can restyle every screen of the mod.** All textures the screens draw are now GUI sprites under
  `assets/ancientwarfare/textures/gui/sprites/` (with nine-slice scaling), so a pack replaces a panel, button or bar
  the way it does for vanilla.
- Buttons, checkboxes, text fields and item slots use vanilla's own sprites, so the High Contrast pack and dark GUI
  packs change them along with vanilla's. Buttons now look like vanilla buttons; a button under the mouse gets a white
  outline instead of turning blue, and its text stays white (it was grey and hard to read).
- **Labels are readable:** in the classic look, dark grey on the grey panels instead of white (contrast 6:1 instead of
  1.7:1).
- **Siege weapons:** one screen with Load, Stats and Ammo tabs. Load holds the ammo and packs the weapon up (two
  clicks); Stats lists its values; Ammo lists every type it fires with its count, and a click chooses it.
- **Mailbox:** one screen with Mail, Names and Sides tabs. Mail shows what came in and what goes out, and why nothing is
  sent. Names (sorted A to Z, ignoring case) picks this box's name or its target with one click; deleting a name asks
  for a second click. Sides shows what each face reaches. Shift-click moves items. The Auto Output checkbox, which did
  nothing, is gone.
- **Drafting station:** Draft, Needs and Structures tabs. Needs shows the total still needed of each item; Stop asks
  for a second click, since the items used so far are lost.
- **Traders:** a list and a detail view of the trades, with a line saying why a trade is greyed. **Bard:** its tunes,
  the pauses in minutes and seconds, and a preview.
- **Small screens:** the Stirling generator (burn time left, torque), the deluxe chunk loader, the backpack, the loot
  basket, the gate (pack up with two clicks) and the NPC skin screen.
- **Admin and creative screens** (structure scanner and its dialogs, spawners, sound block, statue, stake, info tool,
  faction trade setup, town selection, the siege weapon's ammo picker (its key while riding) and others) take the
  dark look too; their layout is as before. The statue screen has a dark panel behind its controls, so they stay readable over the sky.
- **German:** the new screens, the command wheel, the look-at panel and most item and block names are in German.
- **The narrator** reads each screen's name when it opens.
- The level and tier steppers of the creative controls can be used with the keyboard: Tab to them, then the arrow
  keys (Home and End for the lowest and highest).

### Other fixes

- **Items duplicated or lost when a chunk unloads.** Several ways of changing a block's slots did not mark the block
  as changed: a click in its screen, a worksite's output, the crop farm's seeds and bone meal, the Stirling generator's
  fuel, the drafting station and the scanner block. A chunk saved without that mark kept the old slots, so an item
  could come back or vanish after the chunk unloaded. All of them mark it now.
- **Mailbox:** sent mail no longer comes back and delivered mail is no longer lost after an unload. A box whose target
  name was deleted keeps its items and says so, instead of sending them to a name nobody sees.
- **Drafting station:** shift-clicking the finished item no longer puts it into the input slots, and the list of what
  is still needed is no longer always empty.
- **Gate:** the gate screen also opens for the owner's team and friends, but only a creative player can change its
  owner.
- **Fixed from 1.0.1: a client crash** when a creative player clicked "Select Trade Template" in a faction trader's
  setup screen.
- **Faction trader setup (creative):** picking a trade template now gives the trader that template's trades and keeps
  the trader where it is. A template none of whose trades can be used in your game (all name items of mods that are
  not installed) is refused, and the screen says so. A trader you set up yourself stays in the world even when you
  remove all its trades; a trader that nobody set up and that has no trades still leaves, as before.

### Compatibility

- **FTB Teams (new, untested):** members of the same party count as teammates. They don't attack each other's NPCs, can command them, and can use each other's armoury and port. Two parties that have both added each other as allies are friends: their NPCs leave each other alone.
  - This is new and hasn't been tried by real players in a multiplayer world yet. If something about parties or allies doesn't work as described, please tell us.
- **Applied Energistics 2 and Refined Storage 2:** put a storage bus (AE2) or an external storage (Refined Storage 2) on a **Warehouse Network Link**, and your terminal or grid shows the warehouse's stock with true counts.
  - The link has the port's modes and filter.
  - Use one link per network, and don't also export from that network back into the same warehouse, or items go round in circles.
  - Without either mod the link does nothing and says so; use a port for pipes and hoppers.
- **Another mod's crop, block, animal or loot can no longer crash a worksite or an NPC.** The worksite skips that
  block for 1 minute, longer only if it fails again (up to 5 minutes), and works on it again at once when it is
  replaced. Its Status line says "skipping <name>" (or "resting after an error" if the whole site had to pause,
  for the same times). The server log gets one line per block type, worded for a bug report. This also covers siege
  shots that break blocks, mod beds without the vanilla bed properties, and mod food with unusual food code.
- **Fixed a client crash with LambDynamicLights.** 15 faction NPC ids lost their dots (for example
  `faction.soldier.elite` is now written with underscores). Old worlds, spawners, commands and configs that use the
  old ids still work.
- **Optional Epic Fight support:** with Epic Fight installed, NPCs that fight in melee (your soldiers, commanders
  and medics, and faction soldiers and leaders) can use Epic Fight's combat animations; archers, mounted NPCs and
  non-combat NPCs are not changed. It is **off by default**; turn on `npc_combat_animations` in the server config
  `config/ancientwarfare-epicfight-server.toml` (created once Epic Fight is installed; a copy in a world's
  `serverconfig/` folder overrides it for that world).
  Epic Fight is not bundled, and nothing changes without it.
- **Pack skins** can be slim (Alex-style) skins.
- **Inventory Profiles Next:** its sort key and buttons no longer move your items into an NPC's equipment or a
  worksite's slots. On Ancient Warfare screens it sorts only your own inventory, and its buttons sit beside the window
  instead of over its fields. This is done with a hints file the mod writes into Inventory Profiles Next's config folder
  (`integrationHints/ancientwarfare.json`) when that mod is installed; if you edit that file, it is left as it is.
  Other inventory mods also see your inventory slots as your own now.

## Known gaps in this beta

- **The research book and the research station are still in the game, but they do nothing.** No recipe needs research
  any more, and their tooltips say so. What becomes of research is not decided yet.
- **Higher tiers are not all here:** promotion goes up to tier 3 (the mundane line). Magic and clockwork (tier 4), the
  discovery sites that unlock them and the portal are planned. Tier 4 can already be set for testing, with the creative
  controls or `/awnpctier`.
- **Siege vehicles, vehicle parts and most ammunition** still need the engineering station.
- **Farmer's Delight in the crop farm:** it does not harvest tomato vines (put a fruit farm over them instead) and does
  not plant rice into water.
- **Other mods' fruit:** right-click picking is new and finds fruit by itself. Some mods' fruit may still be missed;
  tell us which.
- **The quarry's throw-away slots** match exact items only. Matching by kind (for example "all stone") comes later.
- **The worksite's Workers tab** lists only workers in loaded chunks.
- **The port shows other mods at most 54 slots**: one stack per kind, and up to 9 slots for a kind that doesn't stack. For AE2 or Refined Storage 2, use the Network Link.
- **Potions:** NPCs don't pick up, drink or throw potions yet.
- **Carry slots:** NPCs don't have their own slots for travel food and potions yet, and there is no refill switch for them.
- **Numbers are not balanced yet:** tier bonuses, level caps, promotion timing and arrow rates are first values, all in
  the config.
- **Screens** were checked mostly at GUI scales 2 and 3, in English and German. Tell us if anything overlaps or is cut
  at your scale or in your language.
- **German** texts are new and not yet read by a native speaker. Faction NPC names and some admin screens are still
  in English.

## What we want feedback on

1. **Promotion:** after promoting, was it clear that the levels were kept as a bonus? Did promoting feel worth it, and
   when did you do it?
2. **Command wheel and look-at panel:** do you use them over the old baton scrolling? Which command or information is
   missing? Does H clash with another mod in your pack?
3. **Where workers go:** with the town hall range search, the baton and the Work Pointer, did your workers end up where
   you expected? Was any worker idle without you knowing why?
4. **Homes and beds:** did new NPCs sleep where you expected? Did any NPC walk somewhere odd at night or in rain?
5. **Armoury:** did the armoury arm everyone you expected? Did any NPC wait without the panel saying why?
6. **FTB Teams:** did party members and allies behave as described?
7. **Other mods:** which modded crops, fruit or trees do the farms miss, or show as "skipping"? Please paste the status
   line or the log line.
8. **Without research:** what would you like to work towards in the mid and late game?

Report at https://github.com/Mahd-Labs/AncientWarfare2-Reforged/issues, not to the original authors.

## Config keys

### Added

| File | Section | Key | Default | What it does |
|---|---|---|---|---|
| `ancientwarfare-npc.toml` | `tiers` | `promotion_offer_level` | 10 | level at which promotion is offered; separate from the level caps |
| `ancientwarfare-npc.toml` | `tiers` | `tier_level_cap_factors` | [2, 3, 4] | level caps of tiers 2, 3, 4 as a multiple of the tier 1 caps |
| `ancientwarfare-npc.toml` | `tiers` | `tier_step_multiplier` | 1.25 | each tier above 1 multiplies max health, damage and work by this (compounding) |
| `ancientwarfare-npc.toml` | `improvements` | `medic_heal_scales` | true | a medic heals more with level and tier, as damage grows |
| `ancientwarfare-npc.toml` | `improvements` | `medic_stays_near` | true | a medic heals first and does not chase enemies far from where it stood |
| `ancientwarfare-npc.toml` | `improvements` | `npc_unsupplied_archer_delay` | 50 | ticks between an owned archer's free arrows when it has no real arrow (35 = the original rate) |
| `ancientwarfare-npc-client.toml` | | `glance_overlay` | true | the look-at panel for your NPCs and worksites |
| `ancientwarfare-npc-client.toml` | | `classic_screens` | false | the new screens keep their layout in the light, vanilla-like look instead of the dark one |
| `ancientwarfare-npc-client.toml` | | `baton_pick_runs` | true | command wheel: a pick runs at once and becomes the baton's mode (false: a pick only sets the mode, the run key runs it) |
| `ancientwarfare-automation.toml` | Server Options | `fruit_farm_auto_detect_right_click` | true | the fruit farm also picks right-click fruit that is not in the tag (any bone-mealable block with an integer "age" at its maximum) |
| `ancientwarfare-epicfight-server.toml` (server config in `config/`; a world's `serverconfig/` copy overrides it) | | `npc_combat_animations` | false | Epic Fight animations for NPCs that fight in melee; created and read only when Epic Fight is installed |

### Removed

| File | Key | Why |
|---|---|---|
| `ancientwarfare-core.toml` | `use_research_system` | no recipe needs research any more |
| `ancientwarfare-core.toml` | `no_research_recipes` | same |

### Unchanged but relevant

- `npc_worker_max_level` and `npc_combat_max_level` (10) are now the tier 1 caps.

### New key bindings (Controls, category "Ancient Warfare 2: Reforged")

| Name | Default |
|---|---|
| Command wheel (hold, with the baton) | H |
| Look-at panel on/off | not bound |
