# Biomes in Terra 26.3 (Vernearth fork)

What changed for pack authors. Everything here is optional: packs written for 1.21.11 stay valid.

## `attributes`: every game attribute

Any Minecraft environment attribute can go under `attributes:`, by short name or by id. The list comes from the game
registry, so attributes from future versions work without changing Terra. Each key is inherited separately from abstracts.

```yaml
attributes:
  sun-angle: 90                      # sun parked on the horizon
  moon-phase: new_moon
  ambient-light-color: 0x201030      # color of the dark: nothing is fully black
  block-light-tint: 0x66FFCC         # color of torch and block light
  night-vision-color: 0x80FF80
  monsters-burn: true                # monsters burn in the sun
  surface-slime-spawn-chance: 0.5
  bed-rule: { can_sleep: never, can_set_spawn: always }
```

**Modifiers.** Instead of a value, you can alter the value of the layer below (the dimension, not the `vanilla:` biome):

```yaml
attributes:
  sky-fog-end-distance: { modifier: multiply, argument: 0.5 }
  sky-color: { modifier: multiply, argument: 0x8080A0 }
  fog-color: { modifier: alpha_blend, argument: 0x40FF0000 }   # 25% red
```

Numbers accept `add`, `subtract`, `multiply`, `minimum`, `maximum`, `alpha_blend`; colors accept `add`, `subtract`, `multiply`,
`alpha_blend`, `blend_to_gray`; true/false values accept `and`, `or`, `xor`, `nand`, `nor`, `xnor`.

**Errors do not take the pack down.** An unknown name or an invalid value becomes a warning in the log with the biome and the key, and the rest still applies.
A `gameplay/*` attribute that no biome used before only takes effect after the server restarts.

| short name | id | value | |
|---|---|---|---|
| `fog-color` | `visual/fog_color` | color `0xRRGGBB` | |
| `fog-start-distance` | `visual/fog_start_distance` | number | |
| `fog-end-distance` | `visual/fog_end_distance` | number (0 or more) | |
| `sky-fog-end-distance` | `visual/sky_fog_end_distance` | number (0 or more) | |
| `cloud-fog-end-distance` | `visual/cloud_fog_end_distance` | number (0 or more) | |
| `water-fog-color` | `visual/water_fog_color` | color `0xRRGGBB` | |
| `water-fog-start-distance` | `visual/water_fog_start_distance` | number | |
| `water-fog-end-distance` | `visual/water_fog_end_distance` | number (0 or more) | |
| `sky-color` | `visual/sky_color` | color `0xRRGGBB` | |
| `sunrise-sunset-color` | `visual/sunrise_sunset_color` | color with transparency `0xAARRGGBB` | |
| `cloud-color` | `visual/cloud_color` | color with transparency `0xAARRGGBB` | |
| `cloud-height` | `visual/cloud_height` | number | |
| `sun-angle` | `visual/sun_angle` | degrees | |
| `moon-angle` | `visual/moon_angle` | degrees | |
| `star-angle` | `visual/star_angle` | degrees | |
| `moon-phase` | `visual/moon_phase` | `full_moon`, `new_moon`... | |
| `star-brightness` | `visual/star_brightness` | number (0 to 1) | |
| `block-light-tint` | `visual/block_light_tint` | color `0xRRGGBB` | 26.x |
| `sky-light-color` | `visual/sky_light_color` | color `0xRRGGBB` | |
| `sky-light-factor` | `visual/sky_light_factor` | number (0 to 1) | |
| `night-vision-color` | `visual/night_vision_color` | color `0xRRGGBB` | 26.x |
| `ambient-light-color` | `visual/ambient_light_color` | color `0xRRGGBB` | 26.x |
| `default-dripstone-particle` | `visual/default_dripstone_particle` | particle | |
| `ambient-particles` | `visual/ambient_particles` | list (use `particles:`) | |
| `background-music` | `audio/background_music` | music (use `sound.music`) | |
| `music-volume` | `audio/music_volume` | number (0 to 1) | |
| `ambient-sounds` | `audio/ambient_sounds` | sounds (use `sound:`) | |
| `firefly-bush-sounds` | `audio/firefly_bush_sounds` | true/false | |
| `can-start-raid` | `gameplay/can_start_raid` | true/false | |
| `water-evaporates` | `gameplay/water_evaporates` | true/false | |
| `bed-rule` | `gameplay/bed_rule` | bed rule | |
| `straw-bed-rule` | `gameplay/straw_bed_rule` | bed rule | 26.x |
| `respawn-anchor-works` | `gameplay/respawn_anchor_works` | true/false | |
| `nether-portal-spawns-piglin` | `gameplay/nether_portal_spawns_piglin` | true/false | |
| `increased-fire-burnout` | `gameplay/increased_fire_burnout` | true/false | |
| `eyeblossom-open` | `gameplay/eyeblossom_open` | true/false/`default` | |
| `turtle-egg-hatch-chance` | `gameplay/turtle_egg_hatch_chance` | number (0 to 1) | |
| `piglins-zombify` | `gameplay/piglins_zombify` | true/false | |
| `snow-golem-melts` | `gameplay/snow_golem_melts` | true/false | |
| `creaking-active` | `gameplay/creaking_active` | true/false | |
| `surface-slime-spawn-chance` | `gameplay/surface_slime_spawn_chance` | number (0 to 1) | |
| `cat-waking-up-gift-chance` | `gameplay/cat_waking_up_gift_chance` | number (0 to 1) | |
| `bees-stay-in-hive` | `gameplay/bees_stay_in_hive` | true/false | |
| `monsters-burn` | `gameplay/monsters_burn` | true/false | |
| `can-pillager-patrol-spawn` | `gameplay/can_pillager_patrol_spawn` | true/false | |
| `natural-mob-spawns` | `gameplay/natural_mob_spawns` | spawns (use `spawning:`) | 26.x |
| `creature-world-gen-spawn-probability` | `gameplay/creature_world_gen_spawn_probability` | number (0 to 0.9999) | 26.x |
| `villager-activity` | `gameplay/villager_activity` | activity, e.g. `rest` | |
| `baby-villager-activity` | `gameplay/baby_villager_activity` | activity, e.g. `rest` | |

`sky-light-level` and `fast-lava` are not listed: the game only accepts them in dimensions (see `dimension` below).

## `colors`

- New: `ambient`, `blocklight` and `night-vision`.
- `cloud`: with 6 digits (`0xF2F7FF`) it now uses the transparency of vanilla clouds. Before, the game read it as "fully
  transparent" and **did not draw clouds**. With 8 digits (`0xAARRGGBB`) the transparency is yours; `0x01FFFFFF` makes the clouds practically invisible.
- `sunset`: only shows up in dimensions without the `day` timeline. To change the sunset, use `timelines` in `dimension`. In the Overworld the game replaces this color with the one from the time of day, on top
  of the biome's (it already worked this way on 1.21.11).

## `spawning`

```yaml
spawning:
  probability: 0.3     # chance of animal groups in new chunks (vanilla: 0.1)
  inherit: true        # categories not listed keep the spawns of the vanilla biome; without this, they get nothing
  spawns: [ ... ]
```

`costs` is optional.

## `sound`

`sound.music-creative` and `sound.music-underwater` have the same format as `sound.music`. Without them, `sound.music` plays everywhere.

## `type: VANILLA_FEATURE`: game features as structures

```yaml
id: RED_POPLAR
type: VANILLA_FEATURE
feature: minecraft:red_poplar   # id in worldgen/feature (game or data pack)
offset: 0                       # blocks up or down
```

Then use `RED_POPLAR` in `structures.distribution`, like any other structure. The feature checks the ground by itself and may
generate nothing (a tree on stone, for example). New in 26.x: `red_poplar`, `orange_poplar`, `yellow_poplar`,
`fallen_poplar_tree`, `sulfur_spring`, `rooted_sulfur_spring`, `sulfur_pool`, `sulfur_spike`, `sulfur_spike_cluster`.

## New base biomes

`vanilla: minecraft:sulfur_caves` and `vanilla: minecraft:dappled_forest`. The new blocks (poplar, sulfur, cinnabar) already work in
palettes and features.

## `dimension` in `pack.yml`: a world of its own for the pack

Height, sky type, scale, timeline and fast lava belong to the dimension; no biome changes them. With this block, the pack
gets a dimension of its own. All options are optional: whatever is missing comes from the `base` dimension.

```yaml
dimension:
  base: overworld            # overworld, the_nether or the_end
  min-y: -128                # multiples of 16, between -2032 and 2031
  height: 768
  sea-level: 63              # used by aquatic mobs, rain and snow (the terrain's water is the pack's)
  skybox: overworld          # overworld, end or none
  cardinal-light: default    # default or nether (block shading)
  coordinate-scale: 1        # blocks per Overworld block in portals (Nether: 8)
  has-skylight: true
  has-ceiling: false
  monster-spawn-block-light-limit: 0
  attributes:                # the same as in biomes, plus fast-lava and sky-light-level
    fast-lava: true
    ambient-light-color: 0x101018
  timelines:
    - "#minecraft:in_overworld"      # the normal day cycle
    - name: sunset                   # and ours on top
      tracks:
        sunrise-sunset-color:
          keyframes: { 0: 0xB0FF5A2A, 12000: 0xB0FF3A12, 13800: "#00FF3A12", 22300: "#00FF5A2A" }
        sky-color:
          modifier: multiply
          keyframes: { 6000: 0xFFFFFF, 18000: 0x402060 }
```

It also accepts `logical-height`, `ambient-light`, `infiniburn`, `monster-spawn-light-level`, `has-ender-dragon-fight` and
`default-clock`.

**How to use it**

1. Write the block and run `packs reload` (or start the server). Terra writes the `terra-dimensions` data pack into the main world.
2. **Restart.** The game only reads dimensions on startup. The log warns when a change is waiting.
3. The world shows up as `<main world>_terra_<pack>` (e.g. `world_terra_mypack`), key `terra:mypack`, already using the pack's generator.
   A generator set in `bukkit.yml` for that world takes priority.

**Timeline.** The list replaces the base's, and order matters: the last one wins. `keyframes` is `tick: value`; the game interpolates between
them and repeats every `period-ticks` (24000 if unspecified). Any attribute works, gameplay ones included. On Paper, each world has
its own time.

**Transparent** must be text: `"#00FF3A12"`. The number `0x00FF3A12` equals `0xFF3A12`, which is opaque.

**Letting each biome keep its own.** The `minecraft:day` cycle replaces the biome's `sunset`, `sun-angle`, `star-angle` and `eyeblossom-open` with its own. For the
sunset to be the biome's, remove `#minecraft:in_overworld` from the list and write a cycle of your own with `modifier: multiply`.

**Caveats**

- A block with a serious error is not written: the last good one stays in effect, and the log says why. Errors in one attribute or timeline only leave
  that item out.
- Removing the block makes the world stop loading on the next start. Its folder is not deleted.
- If the pack fails to load, the dimension exists, but new chunks come out vanilla. The log shows an error on startup.
- Lowering the height loses whatever falls outside the limit. Raising it does not generate new terrain in chunks that already exist.
- Multiverse worlds that use the pack (e.g. `MyWorld` with `Terra:MYPACK`) also receive the `dimension:` on the next start. A newly
  created world needs a restart. The old registry is kept in `world_gen_settings.dat.before-terra`, in the world's `data` folder.
- If the pack's height is lower than the world's, the world stays as it is and the log warns, so builds are not cut off.
- Removing `dimension:` from the pack brings back the vanilla dimension on the next start: whatever is above 319 is lost.
- The terrain only uses the new height if the pack's samplers reach it.

## Pack errors: how to read them

`/packs reload` shows a card for each error, with the file and line (click to copy), the surrounding lines, the reason and a suggested fix.
All of the pack's errors appear at once, not just the first.

| where | what it has |
|---|---|
| `/packs reload` | the first 3 problems |
| `/packs errors [number]` | any of them, with previous and next. Also works for the errors from when the server started |
| console | the same text, without colors |
| `plugins/Terra/pack-errors.log` | the same text and the full technical error. Rewritten on every reload |

- **Error**: the pack did not load. Its worlds keep the version from before the reload.
- **Warning**: it loaded, but something was left out: duplicate id, nonexistent block (becomes air), refused attribute, wrong option in `dimension`,
  or a script that asks for a structure or loot table that does not exist.
- `Used by` is the path from `pack.yml` to the file with the error. `Also at` lists the other places with the same error.
- A pack with an error does not stop the others from loading.

For developers: `PackReports.warn(packId, d -> d.refused(...))` warns with file and line, and `PackIssues.missing(...)` does the same
from an addon, once per name.

## Changing the pack in a world that already exists

You can change weights, add or remove biomes and edit the terrain. Terra does two things so the world does not come out cut up:

**1. Biomes stay where they were.** Each distribution weight list remembers which part of the world belongs to each biome, in
`plugins/Terra/layouts/<PACK>.txt`. When a weight changes, only the area that has to change is swapped. Going back to the previous weights brings back
the previous distribution. This applies to cell noise (`CELLULAR` with `CellValue`); with smooth noise the order of the list is meaningful
(cold, temperate, hot) and nothing changes.

- **Do not delete the `layouts` folder**, and take it along when copying the world to another server. Without it, the next change shuffles the biomes.
- The first time, the file stores the current distribution without changing anything. So start the server once with the pack as it is
  before editing.
- Changing the distribution's `sampler`, `frequency`, `cellDistance` or `salt` still changes the whole map: the cell layout is different.

**2. New chunks meet old ones with a ramp.** Terra compares the height at the edge of the old chunks with what the current pack would make there and
spreads the difference over 96 blocks. The old biome continues for 5 to 22 blocks, along an irregular line. Each chunk stores the version of the
pack that made it; chunks without a version (from before this feature) count as old. Where the pack did not change the terrain, nothing is altered.

- To turn it off, in `pack.yml`: `blend-old-chunks: false`.
- Caves, water and structures are not blended: only the terrain and the surface biome. Within the 16 blocks next to the edge, a new cave
  does not open onto the surface, so it does not turn into a straight-walled hole.
- Chunks that already came out cut up stay that way. Only new ones are affected.

### What happens on `/packs reload`

- **A chunk's terrain, biome and plants always belong to the same pack.** A chunk that was half-done at reload time has its biomes
  chosen again together with the terrain. If the terrain was already done, the plants follow the biome it has.
- **New biome:** enters immediately, with its colors, in a reserved slot (`terra:reserved/N` in F3). On the next start it gets its
  final name, and chunks are adjusted on load. There are 32 slots per start; beyond that, use a restart.
- **Changed colors and effects:** online players go through a quick configuration screen to receive them. Only if something visible changed.
- Chunks saved before this with the wrong biome stay as they are.

### Seeing the change without walking: regenerate the chunks around you

| Command | What it does |
|---|---|
| `/packs reload regen 10` | Reloads and redoes the chunks within a radius of 10 (10 if no number; up to 32) |
| `/packs reload regen loaded` | Reloads and redoes every loaded chunk of the world |
| `/packs regen 10` | Only redoes, without reloading |
| `/packs auto 10` / `/packs auto off` | Turns automatic regen on or off on every `/packs reload`. Saved per player |

- **It erases what was built in those chunks**, chests and furniture included. The command asks for confirmation once per world on each start.
- What stays: players (moved up to the surface), NPCs, pets and named mobs. If the pack fails to load, nothing is redone.
- The chunks are generated in a hidden world (`terra_regen_N`), deleted at the end, and copied from the center outward.
- The edge of the redone area is not blended with the old terrain around it.

### Addons always from the same jar

All of this lives in the addons (`plugins/Terra/addons`), not in the main jar. On startup, Terra replaces every addon that differs
from the one that came in the jar; the old one is kept in `plugins/Terra/old-addons`. An addon replaced by hand stays until the jar brings another. To check: the
log shows `Updated addon ...` and the folder `plugins/Terra/layouts` exists.

### Biome order

`plugins/Terra/layouts/biome-order.txt` stores each biome's number in the game. Servers using `chunk-format: lucid` save chunks with that
number instead of the name: in a different order, every saved chunk would swap biomes. Do not edit or delete it, and take the file along with the world.
A biome removed from the pack keeps its place; a new biome goes to the end.
`biome-reserved.txt`, in the same folder, stores the slots in use. The same care applies.
