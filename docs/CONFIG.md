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
| `ancientwarfare-vehicle-client.toml` | client only: vehicle name plates and overlay |

The first five are common configs: the server and every client read their own copy, nothing is sent from the server.
Gameplay is decided by the server's copy. Some sections (for example `01_shared_settings` and the vehicle
`general_settings`) say in their comments that client and server must match, so give players the same five files as
the server. The two `-client` files only matter on each player's own computer and can differ.

The mod reads the values again when a file is saved while the game runs. Settings that are used once at start-up,
such as `load_default_structure_pack` and `template_extension`, need a restart; when in doubt, restart.

## New on the 2.0 line

| File | Section | Key | Default | What it does |
|---|---|---|---|---|
| `ancientwarfare-npc.toml` | `tiers` | `promotion_offer_level` | 10 | level at which promotion is offered; separate from the level caps |
| `ancientwarfare-npc.toml` | `tiers` | `tier_level_cap_factors` | [2, 3, 4] | level caps of tiers 2, 3, 4 as a multiple of the tier 1 caps (`npc_worker_max_level`, `npc_combat_max_level`) |
| `ancientwarfare-npc.toml` | `tiers` | `tier_step_multiplier` | 1.25 | each tier above 1 multiplies max health, damage and work by this (compounding) |
| `ancientwarfare-npc-client.toml` | | `glance_overlay` | true | the look-at panel for your NPCs and worksites |
| `ancientwarfare-npc-client.toml` | | `classic_screens` | false | the new screens keep their layout but use the light, vanilla-like look (panels, buttons, slots, dark text) instead of the dark one |
| `ancientwarfare-npc-client.toml` | | `baton_pick_runs` | true | command wheel: true = a pick runs at once and becomes the baton's mode; false = a pick only sets the mode, and the run key runs it |
| `ancientwarfare-automation.toml` | Server Options | `fruit_farm_auto_detect_right_click` | true | the fruit farm also picks right-click fruit that is not in the tag below |
| `ancientwarfare-epicfight-server.toml` (server config in `config/`; a copy in a world's `serverconfig/` overrides it) | | `npc_combat_animations` | false | Epic Fight combat animations for NPCs that fight in melee (your soldiers, commanders and medics, faction soldiers and leaders); created and read only when Epic Fight is installed |

Block tags for pack makers: `ancientwarfare:fruit_farm/right_click` (fruit the fruit farm picks with a right-click)
and `ancientwarfare:fruit_farm/never_right_click` (never clicked, also when found automatically).

## Improvements over the original

Where this port deliberately behaves differently from Ancient Warfare 2 for 1.12, a switch restores the original.
To get the 1.12 behaviour back for all of them, set every key below to the value in the "Original" column. The keys
are in the section `[improvements]`, except the three `town_search_*` keys, which are in `[a_world-gen_settings]`.

### `ancientwarfare-npc.toml`

| Key | Default | Original | What it does |
|---|---|---|---|
| `reuse_paths` | true | false | an NPC keeps its path while it still leads to the same place, instead of recalculating it almost every tick |
| `skip_unreachable_worksites` | true | false | a worker that gets no closer to a worksite it chose itself for 10 seconds skips it for 30 seconds, then 1 and 2 minutes if it stays out of reach, and tries another; a worksite you assigned is never skipped |
| `medic_heals_worst_first` | true | false | medics treat the most injured NPC first |
| `medic_heal_scales` | true | false | a medic's healing grows with its level and tier as a soldier's damage does (0.5 per second at tier 1 level 0) |
| `medic_stays_near` | true | false | a medic heals before it chases enemies (it still fights back, obeys attack orders, follows you, answers the alarm and eats first), picks enemies only within 6 blocks and goes back after 8 blocks (needs a restart) |
| `upkeep_counts_only_taken_food` | true | false | fixes the original's counting error where one food item taken from a town hall filled the whole food bar |
| `npc_level_editor` | true | false | the NPC inventory screen shows the level; the creative controls screen shows and edits level and experience |
| `npc_unsupplied_archer_delay` | 50 | 35 | ticks between free arrows: an owned archer with a real arrow (quiver or off hand) shoots every 35 ticks and uses it up; with none it shoots a free plain arrow this often and its bow does not wear. Set 35 for the original rate |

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
| `budgeted_placement` | true | false | large structures are placed over several ticks instead of in one |
| `placement_ms_per_tick` | 10 | - | time per tick for that |
| `background_attempt_chunks` | true | false | world-generation attempts wait for their terrain instead of generating it on the server thread |
| `town_search_height_drop` | 12 | 3 | how many blocks a chunk may lie below the town search start and still join the town area |
| `town_search_water_fraction` | 0.25 | 0 | share of a chunk that may be deep water |
| `town_search_rough_fraction` | 0.25 | 0 | share of a town's chunks that may be too low, too high or under water (levelled or filled when built) |

## Other settings players often change

`ancientwarfare-structure.toml`:
- `enable_world_generation` (section `[02_server_settings]`): turns all world generation off.
- `enable_structure_generation`, `enable_town_generation` (section `[a_world-gen_settings]`, like the keys below): turn
  single structures or towns off.
- `random_generation_chance` (0.075): chance per chunk that a structure is attempted.
- `town_generation_chance` (0.125) and `town_min_distance` (1440): chance per chunk that a town is attempted, and the
  minimum distance between towns.
- `spawn_protection_radius` (400): no random structures this close to the world spawn.
- `chunk_cluster_value` (1.0): how many cluster value points a chunk can hold.
- `load_default_structure_pack` (true): load the bundled templates.

`ancientwarfare-npc.toml`:
- `archer_attack_range` (60.0): attack range of archers; mounted archers use half.
- `allow_upkeep_any_inventory` (true): false allows only Town Halls as upkeep locations.
- `npc_vanilla_equipment_drop_rate` (true): false makes faction NPCs always drop all their equipment.
- `npc_repack_creative_only` (false): true allows repacking NPCs only in creative mode.

`ancientwarfare-vehicle.toml`:
- `shots_destroys_blocks` (true), `block_fires` (true): whether siege shots break blocks and start fires.
- `allow_friendly_fire` (false): whether shots can hurt friendly NPCs and players.

`ancientwarfare-core.toml`:
- `disabled_recipes` (empty): item ids whose Ancient Warfare recipe is disabled. (`use_research_system` and
  `no_research_recipes` of 1.0 are gone on the progression-redesign line: no recipe needs research.)

Client (`ancientwarfare-npc-client.toml`, `ancientwarfare-vehicle-client.toml`):
- `render_friendly_nameplates`, `render_hostile_nameplates` (false): name plates above NPCs.
- `render_vehicle_nameplates` (true), `render_overlay` (true): vehicle name plates and the driving overlay.
- `load_default_skin_pack` (true): the bundled NPC skins.

Everything else is described by the comments in the files themselves.
