# Examples

What is new in this fork, as files you can copy. The two packs below are complete, and they load without a problem.

| Pack | What it shows |
|---|---|
| [examples/valleys](../examples/valleys) | One landscape made with a world file: sea, worn mountains, rivers, five biomes, trees grown by rule and a landmark the server remembers |
| [examples/landscapes](../examples/landscapes) | The ten ready recipes, one biome each |

Copy the folder to `plugins/Terra/packs` and use the generator `Terra:VALLEYS` or `Terra:LANDSCAPES`. [Pictures of both](showcase.md).

- [Terrain in a few lines](#terrain-in-a-few-lines)
- [A whole world in one file](#a-whole-world-in-one-file)
- [Rivers](#rivers)
- [Natural terrain, one option at a time](#natural-terrain-one-option-at-a-time)
- [New noise types](#new-noise-types)
- [Trees without a schematic](#trees-without-a-schematic)
- [Houses, villages and memory](#houses-villages-and-memory)
- [Biomes: sky, mobs and events](#biomes-sky-mobs-and-events)
- [A dimension of its own](#a-dimension-of-its-own)
- [Commands](#commands)
- [Errors](#errors)

## Terrain in a few lines

A biome with a ready landscape. Any `EXPRESSION` sampler can do this:

```yaml
terrain:
  sampler:
    dimensions: 3
    type: EXPRESSION
    expression: |
      include "recipes"
      canyon(xyz, 110, 70, 30)      // height of the plain, depth, width
```

The same with your own changes. Here the hills come down before the next biome, and the caves are in the same text:

```yaml
terrain:
  sampler: &land
    dimensions: 3
    type: EXPRESSION
    expression: &text |
      let inside = smoothstep(4, 48, borderDistance(x, z));    // 0 at the border of the biome
      let hill = fbm(x / 120, z / 120, 4) * 40 * inside;
      let surface = seaLevel + 6 + hill;
      out cave = (0.1 - abs(noise(x / 40, y / 25, z / 40))) * saturate((surface - y - 6) / 8);
      surface - y
carving:
  sampler: { dimensions: 3, type: EXPRESSION, output: cave, expression: *text }
```

More than twenty terrains, from dunes to craters, are in [the examples of Paralithic](https://github.com/Vernearth/Paralithic/blob/main/docs/examples.md).

## A whole world in one file

`world: math/world.math` in the pack.yml, and `source: { type: WORLD }` in the biomes. This is the short version of
[the file of the valleys pack](../examples/valleys/math/world.math):

```rust
// Calculated once for each column, and read by everything below
map continent every 8 = fbm(x / 1100, z / 1100, 3)
map raised every 4 = spline(continent, [-0.6: 24, -0.1: 62, 0.12: 78, 0.6: 200])

// Water wears the mountains
region worn 512 step 8 {
  grid h = raised
  erode(h, 24, 1.5)
}
map height = worn + fbm(x / 70, z / 70, 3) * 3

biome {
  if height < 63 { SHALLOWS }
  else if height > 168 { SNOW_CRESTS }
  else { MEADOWS }
}

ground {
  if slope > 1.1 { STONE_LAYERS }          // a palette
  else if waterDistance < 2 { gravel }     // or a block
  else { biome.ground }
}

plants trees {
  if slope < 0.8 && !taken && chance(0.012) { BEECHES }
}
plants flora {
  if shade > 0.5 && moisture > 0.4 && chance(0.2) { FERNS }
  if chance(0.25 + moisture * 0.3) { GRASS }
}
```

`node tools/terra-preview/preview.mjs examples/valleys %world` draws every map of the file, with its range and what it costs:

![The maps of the valleys pack](images/world-maps.jpg)

## Rivers

From the springs to the sea, with a valley around them and water that goes down an eighth of a block at a time:

```rust
rivers stream 170 from 2 wide 1.6 forks 0.3 = raised
let away = max(stream, 0);
let valley = streamValley + 0.8 + away * 0.1 + away * away * 0.011;
let levee = streamLevel + 0.7 - max(away - 3, 0) * 0.4;
let bed = streamLevel - 0.9 - min(-stream * 0.42, 3.8);
let carved = stream < 0 ? min(land, bed) : max(min(land, valley), levee);
let cut = stream >= 165 ? land : lerp(carved, land, smoothstep(110, 165, stream));
map height = lerp(land, cut, smoothstep(58, 63, land))
map water = stream < 0 && land > 62 ? streamLevel : -1000
```

```yaml
# pack.yml
natural:
  water-layers: true
  waters: { dimensions: 2, type: EXPRESSION, expression: water }
```

Waterfalls, lakes and tunnels through mountains are in [world-math.md](world-math.md#rivers-from-the-spring-to-the-sea).

## Natural terrain, one option at a time

All in the pack.yml, all off until you write them:

```yaml
natural:
  interpolation: { smooth: true }                 # rounder slopes, without the flat sides of the usual interpolation
  palette-blend: 4                                # the ground of two biomes mixes over 4 blocks
  palette-depth:                                  # soil that is thin in one place and deep in another
    amount: 0.5
    sampler: { dimensions: 2, type: OPEN_SIMPLEX_2, frequency: 0.02 }
  blend:
    gaussian: true                                # softer mix of the terrain of two biomes
    warp: { amplitude: 8, sampler: { dimensions: 2, type: OPEN_SIMPLEX_2, frequency: 0.03 } }
  erosion:                                        # gullies on the slopes
    strength: 0.1
    sampler: { dimensions: 2, type: OPEN_SIMPLEX_2, frequency: 0.02 }
  carver-edge:                                    # rough cave walls
    width: 0.15
    sampler: { dimensions: 3, type: OPEN_SIMPLEX_2, frequency: 0.1 }
  aquifers:                                       # lakes under the ground, each at its own height
    enabled: true
    base-level: 30
    min-cover: 4
    level: { amplitude: 24, sampler: { dimensions: 2, type: OPEN_SIMPLEX_2, frequency: 0.004 } }
```

## New noise types

`BILLOW`, `HYBRID_MULTI`, `CHECKERBOARD`, `FOLDED_PLANE`, `DIAMOND_LATTICE`, `RADIAL_SHELL`, `SPIRAL`, `TRUE_SPIRAL`, `PULSE`,
`PRISM`, `GRAVITY_WELL`, `VORTEX_FIELD`, `MOIRE_PATTERN` and `WAVE_INTERFERENCE`, and to change another one `BLEND`, `INVERT`, `POWER`,
`SMOOTHSTEP` and `TERRACE`.

```yaml
samplers:
  # Round cushions: dunes, clouds, moss
  cushions:
    dimensions: 2
    type: BILLOW
    octaves: 4
    sampler: { type: OPEN_SIMPLEX_2, frequency: 0.008 }
  # Smooth valleys and rough tops
  peaks:
    dimensions: 2
    type: HYBRID_MULTI
    octaves: 5
    offset: 0.7
    sampler: { type: OPEN_SIMPLEX_2, frequency: 0.004 }
```

## Trees without a schematic

```yaml
id: BEECH
type: BETTER_STRUCTURE
tree:
  wood: minecraft:pale_oak_wood
  leaves: [ minecraft:oak_leaves, minecraft:oak_leaves, minecraft:azalea_leaves ]
  height: 13..19
  crown: ROUND                 # ROUND, CONE, WIDE, UMBRELLA or COLUMN
  crown-from: 0.35
  width: 5..7
  branches: 8..12
  trunk: 1.1
```

No two are the same. To make saplings grow into them, in the pack.yml:

```yaml
saplings:
  enabled: true
  trees: { oak: [ BEECH ], spruce: [ PINE ] }
  without-room: WAIT
```

## Houses, villages and memory

These need your own schematics, so they are not in the example packs. A house that fits a slope, looks older than its file
and uses the wood of its biome:

```yaml
id: OLD_FARMHOUSE
type: BETTER_STRUCTURE
schematic: { farmhouse_1: 3, farmhouse_2: 1 }       # files and how common each is
foundation: { type: HOUSE, block: minecraft:cobblestone, width: 4 }
place: { slope: 4, water: AVOID, away: 12, search: 6 }
age: { amount: 0.4, missing: 0.05 }
biome: { wood: true, snow: true }
history: { whole: 4, worn: 3, ruined: 2, overgrown: 2 }
loot: minecraft:chests/village/village_plains_house
```

A crypt made of pieces joined by their doors, with a boss, and loot that comes back:

```yaml
id: OLD_CRYPT
type: ASSEMBLY
start: CRYPT_ENTRANCE
size: 14..26
reach: 90
sink: 15
memory:
  name: The Old Crypt
  discover: true                                    # a title, the first time a player walks in
  protect: [ BREAK, PLACE, EXPLODE ]
  refill: 6h
  boss: { mob: minecraft:evoker, respawn: 1h }
pieces:
  CRYPT_ENTRANCE: { doors: [ { at: [5, 1, 10], side: SOUTH, kind: hall } ] }
  CRYPT_WAY:      { weight: 5, doors: [ { at: [2, 1, 0], side: NORTH, kind: hall }, { at: [2, 1, 8], side: SOUTH, kind: hall } ] }
  CRYPT_THRONE:   { count: 1, depth: 4..99, boss: true, doors: [ { at: [7, 1, 0], side: NORTH, kind: hall } ] }
  CRYPT_WALL:     { end: true, doors: [ { at: [2, 1, 0], side: NORTH, kind: hall } ] }
```

A flat place ready for it, in the world file, and the stage that builds there:

```rust
sites crypt 900 wide 40 steep 10 = land when stream > 50 && land > 72
map ready = crypt < 30 ? lerp(cryptLevel, land, smoothstep(0, 30, crypt)) : land
```

```yaml
stages:
  - { id: crypts, type: SITE, site: crypt, structures: { OLD_CRYPT: 1 } }
```

Everything else about structures is in [better-structures.md](better-structures.md).

## Biomes: sky, mobs and events

```yaml
id: EMBER_FIELDS
type: BIOME
extends: BASE
vanilla: minecraft:badlands

# Any attribute of the game. "modifier" changes the value of the dimension instead of replacing it
attributes:
  fog-end-distance: 160
  sky-color: { modifier: multiply, argument: 0xFFB090 }
  monsters-burn: false
  bed-rule: { can_sleep: never, can_set_spawn: always }

spawning:
  probability: 0.2
  inherit: true                        # what is not listed stays as in vanilla
  spawns:
    - group: CREATURE
      entries: [ { type: { id: minecraft:armadillo }, weight: 6, group-size: { min: 1, max: 3 } } ]

# Mobs of MythicMobs, in the natural spawning of the biome
mythic-spawns:
  - { mob: EMBER_KNIGHT, category: MONSTER, weight: 5, group-size: { min: 1, max: 2 }, level: { min: 1, max: 3 } }

events:
  - type: meteor
    probability: 0.015
    global-cooldown: 90                # seconds
    player-cooldown: 900
    distance: { min: 30, max: 70 }
    block: minecraft:magma_block
    size: 2.8
    impact:
      explosion: 2.5
      break-blocks: false
      crater: { radius: 3, blocks: { minecraft:magma_block: 3, minecraft:basalt: 4 } }
    announce: { actionbar: "<#FF8A5C>Something falls from the sky" }

  - type: storm
    probability: 0.03
    player-cooldown: 600
    duration: { min: 70, max: 140 }
    weather: rain
    particles: [ { particle: ash, count: 120 } ]
    wind: { x: 0.9, z: 0.35 }
    lightning: { chance: 0.03, distance: { min: 40, max: 90 } }
    conditions: { sky-visible: true }

  - type: oxygen                       # thin air: it drains until the player leaves
    probability: 1
    drain: 20
    refill: 60
    damage: 2
    message: "<#9AD8FF>The air is thin here"

  - type: potion
    probability: 1
    effects: [ { effect: slow_falling, amplifier: 0 } ]
```

The types are `storm`, `aurora`, `meteor`, `ambient_burst`, `wind`, `oxygen`, `potion`, `attribute`, `mob_buff`, `damage`, `command`,
`random_teleport`, `black_hole` and `time_dilation`. The full list of attributes is in [biomes.md](biomes.md), and every new option of a
biome in [biome-example.yml](biome-example.yml).

A feature of the game or of a data pack, as a structure of the pack:

```yaml
id: RED_POPLAR
type: VANILLA_FEATURE
feature: minecraft:red_poplar
```

## A dimension of its own

```yaml
dimension:
  base: overworld
  min-y: -64
  height: 448                          # up to y 383
  sea-level: 63
  timelines:
    - "#minecraft:in_overworld"        # the usual day and night
    - name: dusk                       # and an orange evening on top
      tracks:
        sky-color:
          modifier: multiply
          keyframes: { 6000: 0xFFFFFF, 12500: 0xFFB890, 18000: 0x8090D0 }
```

The world appears as `<main world>_terra_<pack>` after a restart.

## Commands

| Command | What it does |
|---|---|
| `/packs reload` | Loads the packs again and shows each error with its file and line |
| `/packs regen 10` | Makes the chunks around you again. **It erases what was built there** |
| `/packs errors 2` | One error, with the lines around it |
| `/terra expr --costs true` | Every variable of the terrain where you stand, and what it costs |
| `/structures place -structure BEECH` | Places a structure where you stand; `/structures undo` takes it back |
| `/structures tune` | The same one again with another foundation, width or age, with buttons |
| `/terraevents list` | The events of the biome you are in |

Without a server:

```sh
node tools/terra-preview/preview.mjs examples/valleys                      # does it load?
node tools/terra-preview/preview.mjs examples/valleys MEADOWS              # pictures and measurements of a biome
node tools/terra-preview/preview.mjs examples/valleys '^map,0,0,3000'      # a map of 3000 blocks
node tools/terra-preview/preview.mjs examples/valleys '^0,0,24,45,60,14'   # a view: x, z, chunks, direction, blocks up, degrees down
node tools/terra-preview/preview.mjs examples/valleys %world               # every map of the world file
```

## Errors

With `nois(x / 210 + 30, z / 210)` in the world file:

```
ERROR  This option could not be read
  Why      Math/world.math has an error: line 29, column 20: Unknown function: 'nois'. Did you mean 'noise'?
```

A pack with an error does not stop the others.
