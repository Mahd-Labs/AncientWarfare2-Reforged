# Ancient Warfare 2: Reforged - configuration

## Where the files are

All files are in the game's `config/` folder. They are created with their defaults the first time the game starts,
and most keys have a comment in the file that says what they do and what their default is.

| File | What it covers |
|---|---|
| `ancientwarfare-core.toml` | recipes (on the 2.0 line no recipe needs research), block-break events, worker energy per work unit |
| `ancientwarfare-automation.toml` | torque power, worksites, mailboxes |
| `ancientwarfare-npc.toml` | NPC levels, food, upkeep, combat, factions |
| `ancientwarfare-structure.toml` | world generation of structures and towns, gates, the template pack |
| `ancientwarfare-vehicle.toml` | siege weapons and their ammunition |
| `ancientwarfare-npc-client.toml` | client only: NPC skins, name plates, health bars, the look-at panel |
| `ancientwarfare-structure-client.toml` | client only: the structure builder's preview tint |
| `ancientwarfare-vehicle-client.toml` | client only: vehicle name plates and overlay |

The first five are common configs: the server and every client read their own copy, nothing is sent from the server.
Gameplay is decided by the server's copy. Some sections (for example `01_shared_settings` and the vehicle
`general_settings`) say in their comments that client and server must match, so give players the same five files as
the server. The two `-client` files only matter on each player's own computer and can differ.

Besides the toml files, the data files of the mod's registries can be replaced: a file at
`config/ancientwarfare/registry/<path>.json` replaces the built-in registry file of the same path, for example
`config/ancientwarfare/registry/npc/target_lists.json` for the lists of mobs NPCs attack. The file replaces the whole
built-in file (nothing is merged), so start from a copy of the built-in one. The one exception is
`registry/structure/substitutions.json` and `registry/structure/content_map.json`: an owner's copy needs only its own rows, which replace the built-in rows of
the same name. A row with nothing in it (`"biomesoplenty:mangrove": {}`) switches that built-in row off.
The section `biome_extras` of `substitutions.json` lists extra biome ids per template biome name (`"minecraft:jungle": ["biomesoplenty:tropics"]`). An entry of the owner's copy replaces the built-in entry of the same name, and an empty list (`"minecraft:jungle": []`) removes it.
`"disabled": true` in the owner's copy switches the whole file off, the built-in rows included. It is read once at start-up and needs a
restart. `/reload` does not reach it. A server with its own copy does not get entries added to the built-in file later.

The mod reads the values again when a file is saved while the game runs. Settings that are used once at start-up,
such as `load_default_structure_pack` and `template_extension`, need a restart. When in doubt, restart.

## New on the 2.0 line

| File | Section | Key | Default | What it does |
|---|---|---|---|---|
| `ancientwarfare-npc.toml` | `tiers` | `promotion_offer_level` | 10 | level at which promotion is offered. Separate from the level caps |
| `ancientwarfare-npc.toml` | `tiers` | `tier_level_cap_factors` | [2, 3, 4] | level caps of tiers 2, 3, 4 as a multiple of the tier 1 caps (`npc_worker_max_level`, `npc_combat_max_level`) |
| `ancientwarfare-npc.toml` | `tiers` | `tier_step_multiplier` | 1.25 | each tier above 1 multiplies max health, damage and work by this (compounding) |
| `ancientwarfare-npc-client.toml` | | `glance_overlay` | true | the look-at panel for your NPCs and worksites |
| `ancientwarfare-npc-client.toml` | | `classic_screens` | false | the new screens keep their layout but use the light, vanilla-like look (panels, buttons, slots, dark text) instead of the dark one |
| `ancientwarfare-npc-client.toml` | | `baton_pick_runs` | true | command wheel: true = a pick runs at once and becomes the baton's mode. False = a pick only sets the mode, and the run key runs it |
| `ancientwarfare-automation.toml` | `02_server_settings` | `fruit_farm_auto_detect_right_click` | true | the fruit farm also picks right-click fruit that is not in the tag below |
| `ancientwarfare-epicfight-server.toml` (server config in `config/`. A copy in a world's `serverconfig/` overrides it) | | `npc_combat_animations` | false | Epic Fight combat animations for NPCs that fight in melee (your soldiers, commanders and medics, faction soldiers and leaders). Created and read only when Epic Fight is installed |
| `ancientwarfare-core.toml` | `02_server_settings` | `servercore_full_ticks` | true | only with ServerCore installed: every NPC, siege vehicle and missile gets ServerCore's `exclude_ear` tag when it is created or loaded, so it keeps full ticks with no player within 16 blocks (ServerCore's activation range would tick it once a second). Off: the tag is taken off them when they are next loaded (chunk reload or restart). Then ServerCore's `excluded-entity-types` list is the way to exclude them |
| `ancientwarfare-npc.toml` | `tiers` | `promotion_xp_levels` | [5, 10, 0] | player XP levels the owner pays to promote an NPC to tier 2, 3 and 4 (tier 4 is kept for a later fee. The Promote button stops at tier 3). A missing entry is 0. Each entry 0 or more. Creative players promote for free |
| `ancientwarfare-npc.toml` | `tiers` | `promotion_items_tier2` | empty | items paid for tier 1 to 2: entries `<class>=<count>*<item id or #tag>,...` (class soldier, archer, medic, commander, farmer, lumberjack, miner, craftsman or `*` for every other NPC. Count 1 to 64). Items must be undamaged, unenchanted and not renamed. A bad entry is skipped with a warning in the log |
| `ancientwarfare-npc.toml` | `tiers` | `promotion_items_tier3` | the class's iron tool or weapon (a bow for archers, the iron command baton for commanders, the iron hammer for craftsmen) + 2 gold ingots. `*=3*#c:ingots/gold` for every other NPC | items paid for tier 2 to 3, same entry format as `promotion_items_tier2` |
| `ancientwarfare-npc.toml` | `tiers` | `promotion_items_tier4` | empty | items for tier 3 to 4, kept for a later fee (the Promote button stops at tier 3). Same entry format |
| `ancientwarfare-npc.toml` | `tiers` | `promotion_pay_from` | `inventory_then_warehouse` | where promotion items come from: `inventory` (the owner's inventory only) or `inventory_then_warehouse` (the inventory first, then the warehouse of an armoury that serves the NPC) |
| `ancientwarfare-npc.toml` | `population` | `conquest_enabled` | true | conquest raises the population cap (the number of NPCs a player may own. Placing one over it is refused in survival, nothing is removed): the cap is `town_npc_cap_base` + `conquest_npc_per_claim` per conquest, up to `town_npc_cap_max`. Off, or with structure and town generation both off: the cap is `no_conquest_npc_cap` |
| `ancientwarfare-npc.toml` | `population` | `town_npc_cap_base` | 50 | population cap without conquests (0 or more) |
| `ancientwarfare-npc.toml` | `population` | `conquest_npc_per_claim` | 50 | population cap added per conquest (0 or more. 0: conquest does not raise the cap) |
| `ancientwarfare-npc.toml` | `population` | `town_npc_cap_max` | 1000 | highest population cap by conquest (0 or more. If lower than `town_npc_cap_base`, the base is used) |
| `ancientwarfare-npc.toml` | `population` | `no_conquest_npc_cap` | 1000 | population cap when `conquest_enabled` is false or no structures or towns generate (0 or more) |
| `ancientwarfare-npc.toml` | `population` | `conquest_value_steps` | [50, 100, 200] | structure value steps: a claimed structure counts as the `conquest_value_worth` entry of the highest step its value reaches, nothing below the first step. Sorted if unsorted, entries below 0 skipped, empty = the default |
| `ancientwarfare-npc.toml` | `population` | `conquest_value_worth` | [1, 2, 3] | conquests per value step, one entry per `conquest_value_steps` entry (with different lengths the shorter is used) |
| `ancientwarfare-npc.toml` | `population` | `population_check_minutes` | 10 | real minutes between population count checks, which note every loaded NPC (1 to 1440) |
| `ancientwarfare-npc.toml` | `population` | `population_forget_days` | 0 | 0: an NPC counts until it dies or is repacked, also while its area is not loaded. Above 0: game days after which an NPC whose area was not loaded stops counting until it loads again (0 or more) |
| `ancientwarfare-npc.toml` | `population` | `conquest_reach_per_claim` | 10 | blocks each conquest adds to the highest range of the owner's town halls, from `town_hall_max_range` up to `town_reach_max` (0 or more. 0: conquest does not raise it) |
| `ancientwarfare-npc.toml` | `population` | `town_reach_max` | 300 | highest town hall range by conquest (0 or more. If `town_hall_max_range` is higher, that is the reach) |
| `ancientwarfare-npc.toml` | `population` | `no_conquest_reach` | 100 | highest town hall range when `conquest_enabled` is false or no structures or towns generate. `town_hall_max_range` if that is higher (0 or more) |
| `ancientwarfare-npc.toml` | `population` | `scout_report_radius` | 1000 | the town hall's Scout tab lists up to 8 unclaimed structures whose flag is within this many blocks of the hall (16 to 4000) |
| `ancientwarfare-npc.toml` | `population` | `capital_bonus` | 1 | extra conquests for claiming a faction capital at its capital hall, once per capital (0 to 10. 0: no extra) |
| `ancientwarfare-npc.toml` | `npc_targets` | `extra_hostile_mobs` | empty | entity ids or `#tags` your NPCs attack on sight besides the built-in hostile list. Also for factions that hunt hostile mobs. Such a mob that attacks players hunts your NPCs in turn. An id without a namespace means `minecraft:`. Applies on save |
| `ancientwarfare-npc.toml` | `npc_targets` | `ignored_mobs` | empty | entity ids or `#tags` no NPC targets on sight or flees from. NPC potions and recruit abilities spare them. Your NPCs still fight one that hurts them or you, faction NPCs do not. Such a mob no longer goes for NPCs on sight (it still goes for players and villagers). An id without a namespace means `minecraft:`. Beats every other list. Applies on save |
| `ancientwarfare-npc.toml` | `capital_recruits` | `capital_recruits_enabled` | true | claimed capitals train recruits. Off: halls refuse, placed recruits fight with their class's numbers, keep their unit and use no ability |
| `ancientwarfare-npc.toml` | `capital_recruits` | `recruit_profile_knight` | 1.15, 1.0, 4, 1.0, 1.0 | health x, melee damage x, armour +, speed x, arrow damage x (health, damage, arrows 0.1 to 10. Armour 0 to 30. Speed 0.5 to 2. Not five numbers: default) |
| `ancientwarfare-npc.toml` | `capital_recruits` | `recruit_profile_warband` | 1.0, 1.15, 0, 1.10, 1.0 | as the Knight row |
| `ancientwarfare-npc.toml` | `capital_recruits` | `recruit_profile_wizard` | 1.0, 1.0, 0, 1.05, 1.20 | as the Knight row. The arrow factor also grows with tier like health |
| `ancientwarfare-npc.toml` | `capital_recruits` | `recruit_profile_sapper` | 1.10, 1.0, 3, 1.0, 1.0 | as the Knight row |
| `ancientwarfare-npc.toml` | `capital_recruits` | `recruit_costs` | knight: iron sword, shield, 4 gold, food bundle. Warband: iron axe, 4 gold, food bundle. Wizard: bow, 8 lapis, 4 gold, food bundle. Sapper: iron sword, shield, 8 gunpowder, 4 gold, food bundle | `<unit>=<count>*<item or #tag>,...`, up to 6 kinds, counts 1 to 64. An entry with any bad item is dropped whole with a warning and the unit uses its default |
| `ancientwarfare-npc.toml` | `capital_recruits` | `recruit_pay_from` | inventory_then_warehouse | or `inventory`: where recruit items may come from |
| `ancientwarfare-structure.toml` | `a_world-gen_settings` | `capital_halls_enabled` | true | walled faction towns get a capital hall, when they generate and in towns generated before (at the town centre when a player first walks in). Off: no new hall is placed, halls already standing stay |
| `ancientwarfare-structure.toml` | `a_world-gen_settings` | `capital_regions_enabled` | true | guaranteed capitals: one walled capital of each faction planned in each 3 x 3 block of capital regions where fitting free land is left, built in land that generates new. Off: no new plans or builds, and reserved squares stop blocking structures and towns. Capitals already built stay. Also off while `enable_town_generation` is off |
| `ancientwarfare-structure.toml` | `a_world-gen_settings` | `capital_region_size` | 128 | side of a capital region in chunks (96 to 512, 128 is 2048 blocks). A world keeps the size it had when its first capital plan was made. A later change is ignored for that world, with one log line at the first new chunk after a server start |
| `ancientwarfare-structure.toml` | `a_world-gen_settings` | `capital_region_build_tries` | 3 | refused builds of one faction's capital in one 3 x 3 block of regions before it gives up there (1 to 10). A build is refused when a chunk of its square was generated without it or the town's area check fails, and the capital moves to its next spot. Moves caused by a player's changes use no try |
| `ancientwarfare-structure.toml` | `a_world-gen_settings` | `capital_gap_same_faction` | 400 | blocks between a guaranteed capital and an ordinary town of the same faction (0 to 1440) |
| `ancientwarfare-structure.toml` | `a_world-gen_settings` | `capital_gap_other_faction` | 800 | blocks between a guaranteed capital and an ordinary town of another faction or of none (0 to 1440). Two capitals keep `town_min_distance` (1440) |
| `ancientwarfare-structure.toml` | `a_world-gen_settings` | `structure_max_underfill_depth` | 8 | world generation only: a ground structure is not placed where the ground under a sampled column of its footprint (a 4-block grid and the spawn column, in chunks that are already loaded) lies more than this many blocks below it, so it does not stand on a pillar or cliff of fill. Water counts from its surface, not its floor. 0 = no limit (as in 1.12). Commands, the drafting station and the builders are not limited |
| `ancientwarfare-structure.toml` | `a_world-gen_settings` | `structure_max_overhead` | 8 | world generation only: a ground structure is not placed where sampled columns of its footprint (the same columns as the fill limit) have solid terrain more than this many blocks above its top. Above the structure the terrain is cut as a slope, cleared to 3 blocks over the top and one block higher per block outward, instead of a straight 50-block box. A block next to water or lava is left standing. The cut reaches 8 rings out, and it keeps the step between straight neighbours (diagonals are not counted) to 2 (or the natural step) around the structure, except right at the structure's edge: where a bank is too high to step down within the rings, what is left stands there against the structure. 0 = no limit and the old box |
| `ancientwarfare-structure.toml` | `a_world-gen_settings` | `structure_min_blend_border` | true | world generation only: ground structures get a smoothing border of at least 3 blocks, as wide as the height difference at their edge up to 8, so the edge steps into the terrain instead of a wall. A template's own larger border wins. The border keeps the step between straight neighbours (diagonals are not counted) to 2 (or the natural step), except right at the structure's edge where a higher step can remain, and never opens water or lava to air: where the edge is too high it blends less. With this or the overhead limit on, a new ground structure keeps 10 blocks (or its template border, if larger) from other structures and towns. Off: the template's border only |
| `ancientwarfare-structure.toml` | `a_world-gen_settings` | `structure_min_distance` | 48 | world generation of single structures only: a structure is not placed where an existing structure's box lies within this many blocks of its footprint, edge to edge in x and z, at any height. A refused site is an ordinary failed attempt, nothing is tried again. Towns, guaranteed capitals, the buildings of a town, commands, the drafting station and the builders are not held to it, and a town or capital does not count as a structure for it (a structure keeps the same distance from a town's area as before, 10 blocks for a ground structure). Only new chunks. An existing config gains the key with 48. 0 to 256, 0 = off (then only the blend reach and the template border apply, as before) |
| `ancientwarfare-structure.toml` | `a_world-gen_settings` | `structure_biomes_mod_fill` | true | a structure template that lists vanilla biomes may also generate in modded biomes of the same kind (category and climate biome tags), vanilla biomes are never added. Off: only the listed biomes, and kinds only for names that do not exist |
| `ancientwarfare-structure.toml` | `a_world-gen_settings` | `content_mapping_enabled` | true | blocks, items and entities of templates that do not exist take the same mod's renamed or successor id from `registry/structure/content_map.json`, ids that exist are never changed. Off: skipped as before (air, an empty stack, no entity). Items need a restart |
| `ancientwarfare-structure.toml` | `a_world-gen_settings` | `content_loot_fill` | true | chest slots of templates whose item is from a mod that is not installed (and has no renamed id) are filled when the chest is placed, from one roll of the structure's faction loot table (`ancientwarfare:chests/<faction>`), else `minecraft:chests/simple_dungeon`. The pack's loot modifiers join in and the roll can give anything of value. Survival builds leave these slots empty. Off: a plain stand-in of the item's kind as before |
| `ancientwarfare-structure.toml` | `a_world-gen_settings` | `content_mod_priority` | [] | mods whose stand-ins win when several installed mods could fill a missing template block (tiers 2 and 3 of `registry/structure/content_map.json`). Empty: a pick seeded from the world seed and the structure's position |
| `ancientwarfare-structure.toml` | `a_world-gen_settings` | `content_size_margin` | 0.2 | how many blocks wider or taller a creature stand-in of a missing mod may be than the old creature (0 to 2), 0 is the strict check, never larger |
| `ancientwarfare-npc-client.toml` | | `render_town_bounds` | false | town borders: draws the range of the town halls you may command within 200 blocks. Switched with the map tile on the town hall screen or its key |
| `ancientwarfare-npc.toml` | `capital_recruits` | `recruit_abilities_enabled` | true | recruit abilities on or off. Off: no recruit uses its ability |
| `ancientwarfare-npc.toml` | `capital_recruits` | `knight_challenge_enabled` | true | Knight: Challenge. Mobs within 8 blocks that already attack the Knight's owner or a same-side NPC turn on the Knight (at most 6, nearest first, in sight, at most 4 blocks up or down. Never `c:bosses` or `ancientwarfare:challenge_immune`). The Knight gets Resistance I for 10 s |
| `ancientwarfare-npc.toml` | `capital_recruits` | `knight_challenge_cooldown` | 30 | seconds between two Challenges (5 to 600. A value outside is set to the nearer end) |
| `ancientwarfare-npc.toml` | `capital_recruits` | `warband_charge_enabled` | true | Warband: Charge. At a foe 5 to 14 blocks away, on foot, within its home range, while it walks to the foe on a path that reaches it: 40 % faster for 3 s. The first swing deals 30 % more damage and +1 knockback |
| `ancientwarfare-npc.toml` | `capital_recruits` | `warband_charge_cooldown` | 15 | seconds between two Charges (5 to 600. A value outside is set to the nearer end) |
| `ancientwarfare-npc.toml` | `capital_recruits` | `wizard_hex_enabled` | true | Wizard: Hex. At a target within 16 blocks in sight, with no ally within 2 blocks of it: a splash potion (Slowness at 8+ blocks, else Poison, else Weakness) that affects only the Wizard's foes |
| `ancientwarfare-npc.toml` | `capital_recruits` | `wizard_hex_cooldown` | 12 | seconds between two Hexes (5 to 600. A value outside is set to the nearer end) |
| `ancientwarfare-npc.toml` | `capital_recruits` | `wizard_ars_enabled` | true | used only when Ars Nouveau is installed. On: the Wizard casts Ars Nouveau spells instead of Hex (`wizard_hex_enabled` still switches the Wizard's ability off). Off: Hex. No Ars mana is used |
| `ancientwarfare-npc.toml` | `capital_recruits` | `wizard_ars_attack_glyphs` | `["ars_nouveau:glyph_projectile", "ars_nouveau:glyph_harm"]` | used only when Ars Nouveau is installed. The attack spell, glyph ids in order. The first must be a cast method (`ars_nouveau:glyph_projectile`). Allowed: `glyph_projectile`, `glyph_self`, `glyph_harm`, `glyph_heal`, `glyph_wither`, `glyph_wind_shear` and the augments `glyph_accelerate`, `glyph_decelerate`, `glyph_amplify`, `glyph_dampen`, `glyph_aoe`, `glyph_extend_time`, `glyph_duration_down`, `glyph_extract`, `glyph_fortune`, `glyph_pierce`, `glyph_randomize`, `glyph_split` (all `ars_nouveau:`), and with Ars Elemental installed `ars_elemental:glyph_spark` and `ars_elemental:glyph_envenom`. Any other glyph (also of Ars add-ons), an unknown id or a glyph disabled in Ars's config is dropped with a warning. No usable spell: the Wizard uses Hex |
| `ancientwarfare-npc.toml` | `capital_recruits` | `wizard_ars_heal_glyphs` | `["ars_nouveau:glyph_self", "ars_nouveau:glyph_heal"]` | used only when Ars Nouveau is installed. The self-heal spell, same rules (first `ars_nouveau:glyph_self`. No `glyph_harm`, `glyph_wither`, `glyph_wind_shear`, Spark or Envenom). Empty: no self-heal |
| `ancientwarfare-npc.toml` | `capital_recruits` | `wizard_ars_heal_below` | 0.5 | used only when Ars Nouveau is installed. Below this share of its health (0.1 to 0.9) the Wizard heals itself instead of attacking, while it has a target |
| `ancientwarfare-npc.toml` | `capital_recruits` | `wizard_ars_cooldown_base` | 6 | used only when Ars Nouveau is installed. Seconds after each spell (1 to 600), plus `wizard_ars_cooldown_per_cost`. The sum is kept within 5 to 600 seconds. Defaults: attack 9 s, heal 12 s |
| `ancientwarfare-npc.toml` | `capital_recruits` | `wizard_ars_cooldown_per_cost` | 1 | used only when Ars Nouveau is installed. Seconds added for each 10 of the spell's Ars cost, rounded up (0 to 60) |
| `ancientwarfare-npc.toml` | `capital_recruits` | `sapper_charge_enabled` | true | Sapper: Satchel charge. At a target 5 to 16 blocks away, with no ally within 4 blocks of it: a thrown charge that lies 1.5 s and explodes, hurting and pushing only the Sapper's foes (never villagers, traders, golems, armour stands, items, frames, carts or vehicles. Players only with PvP on) |
| `ancientwarfare-npc.toml` | `capital_recruits` | `sapper_charge_cooldown` | 20 | seconds between two satchel charges (5 to 600. A value outside is set to the nearer end) |
| `ancientwarfare-npc.toml` | `capital_recruits` | `sapper_charge_power` | 2.0 | satchel blast strength, 0.5 to 4.0 (a creeper is 3. A value outside is set to the nearer end) |
| `ancientwarfare-npc.toml` | `capital_recruits` | `sapper_charge_breaks_blocks` | false | the satchel blast may break blocks (also needs the gamerule `mobGriefing`). Never blocks with contents, capital halls, unbreakable blocks, TNT or other blocks that would explode by themselves (any block that reacts to being blown up, and the block tag `ancientwarfare:satchel_spares`), or anything inside a loaded town hall's area (any owner), a capital or a recorded structure. A player town whose hall is in an unloaded chunk is not covered |
| `ancientwarfare-npc.toml` | `capital_recruits` | `sapper_charge_fire` | false | the satchel blast lights fires (also needs `sapper_charge_breaks_blocks` and the gamerule `mobGriefing`). A fire can then spread like any fire, into protected areas too, and light TNT |

Block tags for pack makers: `ancientwarfare:fruit_farm/right_click` (fruit the fruit farm picks with a right-click)
and `ancientwarfare:fruit_farm/never_right_click` (never clicked, also when found automatically), and
`ancientwarfare:satchel_spares` (empty. Blocks the Sapper's satchel charge never breaks).
Entity tags: `ancientwarfare:challenge_immune` (empty. Mobs the Knight's Challenge never pulls) and NeoForge's
`c:bosses` (never pulled either).

## Improvements over the original

Where this port deliberately behaves differently from Ancient Warfare 2 for 1.12, a switch restores the original.
To get the 1.12 behaviour back for all of them, set every key below to the value in the "Original" column. The keys
are in the section `[improvements]`, except the three `town_search_*` keys, which are in `[a_world-gen_settings]`.

### `ancientwarfare-npc.toml`

| Key | Default | Original | What it does |
|---|---|---|---|
| `reuse_paths` | true | false | an NPC keeps its path while it still leads to the same place, instead of recalculating it almost every tick |
| `skip_unreachable_worksites` | true | false | a worker that gets no closer to a worksite it chose itself for 10 seconds skips it for 30 seconds, then 1 and 2 minutes if it stays out of reach, and tries another. A worksite you assigned is never skipped |
| `medic_heals_worst_first` | true | false | medics treat the most injured NPC first |
| `medic_heal_scales` | true | false | a medic's healing grows with its level as a soldier's damage does (0.5 per second at level 0: 0.5 x (1 + level x `npc_level_damage_multiplier`)), and each tier above the first lets it heal its patient from 1 block farther (tier 4: 3 blocks) while it can see the patient. Off: 0.5 from right next to it. Faction priests are unchanged |
| `medic_stays_near` | true | false | a medic heals before it chases enemies (it still fights back, obeys attack orders, follows you, answers the alarm and eats first), picks enemies only within 6 blocks and goes back after 8 blocks (needs a restart) |
| `upkeep_counts_only_taken_food` | true | false | fixes the original's counting error where one food item taken from a town hall filled the whole food bar |
| `npc_level_editor` | true | false | the NPC inventory screen shows the level. The creative controls screen shows and edits level and experience |
| `npc_unsupplied_archer_delay` | 50 | 35 | ticks between free arrows: an owned archer with a real arrow (quiver or off hand) shoots every 35 ticks and uses it up. With none it shoots a free plain arrow this often and its bow does not wear. Set 35 for the original rate |

### `ancientwarfare-vehicle.toml`

| Key | Default | Original | What it does |
|---|---|---|---|
| `ammo_fallback` | true | false | a siege weapon uses other loaded ammunition when the chosen type runs out |
| `missile_hit_margin` | 0.5 | 0.3 | how far (blocks) a missile may pass outside a target and still hit it |
| `missile_hit_sweep` | true | false | missiles test every entity along their whole step per tick |
| `crew_leads_targets` | true | false | NPC crews aim ahead of moving targets |
| `crew_accuracy_per_level` | 0.067 | 0 | each crew level removes this share of the scatter |
| `crew_accuracy_max_reduction` | 0.5 | - | the most scatter levels can remove |

### `ancientwarfare-structure.toml`

| Key | Default | Original | What it does |
|---|---|---|---|
| `budgeted_placement` | true | false | large structures are placed over several ticks instead of in one, and so are the trees cleared for them |
| `placement_ms_per_tick` | 10 | - | time per tick for that |
| `background_attempt_chunks` | true | false | world-generation attempts wait for their terrain and then read it as it is, instead of generating and loading it on the server thread; those still waiting when the server stops continue at the next start |
| `town_search_height_drop` | 12 | 3 | how many blocks a chunk may lie below the town search start and still join the town area |
| `town_search_water_fraction` | 0.25 | 0 | share of a chunk that may be deep water |
| `town_search_rough_fraction` | 0.25 | 0 | share of a town's chunks that may be too low, too high or under water (levelled or filled when built) |

## Other settings players often change

`ancientwarfare-structure.toml`:
- `enable_world_generation` (section `[02_server_settings]`): turns all world generation off.
- `enable_structure_generation`, `enable_town_generation` (section `[a_world-gen_settings]`, like the keys below): turn
  single structures or towns off.
- `random_generation_chance` (0.04, 0.075 before beta 3): chance per chunk that a structure is attempted. A config file
  written by an older version keeps its own value.
- `town_generation_chance` (0.125) and `town_min_distance` (1440): chance per chunk that a town is attempted, and the
  minimum distance between towns.
- `spawn_protection_radius` (400): no random structures this close to the world spawn.
- `chunk_cluster_value` (1.0): how many cluster value points a chunk can hold.
- `load_default_structure_pack` (true): load the bundled templates.

`ancientwarfare-npc.toml`:
- `archer_attack_range` (60.0): attack range of archers. Mounted archers use half.
- `allow_upkeep_any_inventory` (true): false allows only Town Halls as upkeep locations.
- `npc_vanilla_equipment_drop_rate` (true): false makes faction NPCs always drop all their equipment.
- `npc_repack_creative_only` (false): true allows repacking NPCs only in creative mode.

`ancientwarfare-vehicle.toml`:
- `shots_destroys_blocks` (true), `block_fires` (true): whether siege shots break blocks and start fires.
- `allow_friendly_fire` (false): whether siege shots of an NPC crew can hurt the crew's own side. Off: a faction
  crew's shot passes its own faction, and the shot of a player's NPC crew passes that player, the player's NPCs, team
  and friends, and flies on to what is behind. On: the shot hurts the first of them in its line and stops there, like
  any other hit. A player who mans the weapon is not guarded when off: the shot stops on the player's own NPC without
  hurting it. When on, it hurts that NPC too. Only siege shots are affected: melee and bow arrows still spare NPCs of the own side, except siege engineers, which anyone can hit.

`ancientwarfare-core.toml`:
- `disabled_recipes` (empty): item ids whose Ancient Warfare recipe is disabled. (`use_research_system` and
  `no_research_recipes` of 1.0 are gone on the progression-redesign line: no recipe needs research.)

Client (`ancientwarfare-npc-client.toml`, `ancientwarfare-vehicle-client.toml`, `ancientwarfare-structure-client.toml`):
- `preview_tint` (0.7, 0 to 1): how strongly the structure builder's preview is tinted blue and made see-through, so it
  is not taken for real buildings. 0 draws solid blocks as before.
- `render_friendly_nameplates`, `render_hostile_nameplates` (false): name plates above NPCs.
- `render_vehicle_nameplates` (true), `render_overlay` (true): vehicle name plates and the driving overlay.
- `load_default_skin_pack` (true): the bundled NPC skins.

Custom NPC skins (as in 1.12): put png files in `config/ancientwarfare/npc/skins/` on each client (sub folders are
fine). They are read when the game starts. A file named in `skin_pack.meta` at the top of that folder, one
`type=file.png` line each (for example `worker=farmer_hat.png` or `worker.farmer=farmer_hat.png`, a file may be named
for several types), joins that NPC type's random skins. Every other png is of type `custom` and can be picked in the
NPC's skin screen. The texture name is `ancientwarfare:skin_pack/` and the file's path in lower case with spaces as
`_`, so a file with a bundled skin's name replaces its look. A file that is not a readable png, or whose name holds
other characters than letters, digits, spaces and `_ - . /`, is left out with a log line naming it. The server does
not send skins: every player needs the same files (a modpack ships them). A player without them sees other random
skins, and a missing texture on an NPC given one of these skins in its skin screen.

Everything else is described by the comments in the files themselves.
