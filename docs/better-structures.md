# BETTER_STRUCTURE

A structure saved in a file, placed with a foundation, checks of the place, variation and time on it.

```yaml
id: OLD_FARMHOUSE
type: BETTER_STRUCTURE
schematic: { farmhouse_1: 3, farmhouse_2: 1 }   # or one name, or a list; .structure (WorldEdit) or .nbt (structure block)
folder: better-structures/farm
rotation: true
foundation: { type: HOUSE, block: minecraft:cobblestone, width: 4 }
place: { slope: 4, water: AVOID, away: 12, search: 6 }
vary: { mirror: true }
age: { amount: 0.4, missing: 0.05 }
biome: { wood: true, snow: true }
ground: { radius: 5, blocks: [ minecraft:coarse_dirt, minecraft:dirt_path ], litter: [ minecraft:short_grass ] }
loot: { default: minecraft:chests/village/village_plains_house, barrel: minecraft:chests/simple_dungeon }
markers:
  - { block: minecraft:red_wool, mob: mythic:FarmerGhost, chance: 0.5 }
  - { block: minecraft:lime_wool, structure: FURNITURE:lantern }
pieces:
  - { structure: [ WELL_1, HAYSTACK_1 ], distance: 8..14, count: 1..2, chance: 0.8 }
```

Every option can be left out. Files written before 26.3 load as they are.

## The files

| key | what |
|---|---|
| `schematic` | `name`, `[a, b]` (same chance) or `{a: 3, b: 1}` (weights). Without it: `folder/<id>.structure` |
| `folder` | where the files are |
| `ignored.load` | blocks of the file that are left out (air by default) |

Sponge schematics of versions 1, 2 and 3 and the game's `.nbt` are read. Names of blocks from older versions are updated.
Signs, heads, banners and spawners keep what they had.

## Where blocks go

| key | default | what |
|---|---|---|
| `replace` | `DEFAULT` | `AIR`: only air. `SOFT`: air, water, grass, flowers, snow. `ALL`: everything. `DEFAULT` = `SOFT`, and `ALL` for the foundations that dig (HOUSE, PLATFORM, BLEND, BURIED) |
| `dig-inside` | `true` | the air of rooms is dug when the house is in a hill |
| `ignored.place` | | from before: when written, it alone decides |
| `sink` | `0` | blocks below the place: `2`, `-3` (up) or `0..2` |
| `postgen` | `true` | parts in chunks that did not exist yet are placed when they do |
| `centralize`, `rotation` | | as before |

## foundation

`foundation: TREE` or `foundation: { type: TREE, ...options }`.

| type | for | options |
|---|---|---|
| `NONE` | | |
| `PILLAR` | anything | `depth` 32. Only blocks that can hold something go down, and never into a cave |
| `PILLAR_OLD` | old behaviour | any block, to the bottom |
| `TREE` | trees | `roots` (count, `3..6`), `length`, `block`. Trunk down and roots along the ground |
| `MANGROVE` | swamps | `roots`, `length`, `block` (mangrove_roots). Roots in arcs |
| `HOUSE` | houses | `block` (the edge of the base), `width` (slope around, 3), `depth`. Digs the hill in the way |
| `STILTS` | water, cliffs | `block` (a log), `every` (5), `depth` 40 |
| `BLEND` | big ones | `width` 9. The land rises or falls to it in a long slope |
| `PLATFORM` | camps, yards | `block` (rim), `width` 2. Level land, cut and filled |
| `RUINS` | ruins | `rough` 0.5, `width` (rubble around) 4 |
| `BURIED` | rocks, wrecks | `width`: how many layers go in the ground |
| `ARCHES` | bridges, towers | `every` 7: pillars and arches between them |
| `FLOATING` | sky islands | `depth` 14, `rough`, `block`. Rock below that ends in a point |
| `BRIDGE` | rivers, valleys | `every` 7, `block`. Pillars into the water, and the deck goes on until it meets land |
| `UNDERGROUND` | rooms in caves | `width` 2, `block`. Rock below and a skin of rock around: carved into the cave. Use with `place: { cave: 40 }` |
| `SUNKEN` | wrecks | `width` 2. Sand under and around, sand on what faces up, seagrass and kelp. Rooms fill with water |

The old types (`SHAPE_CONTOUR`, `RANDOMIZED_RUINS`, `MESH`, `TERRACE`, `ROOTS`, `WEBBED`, `ARMS`, `FLOAT_CRYSTAL`,
`FAN_SPREAD`, `BEARD`) still work, and now come out the same for the same seed.

All: `block` (one or a list), `depth`, `width`, `rough` (0..1), `water` (go down through water, true).

## place

Checks before placing. Without them the feature alone decides.

| key | what |
|---|---|
| `slope` | the most the ground may rise under it |
| `space` | 0..1, how much of it must be free (air, plants) |
| `water` | `ANY`, `AVOID`, `ONLY` |
| `on` | blocks it may stand on |
| `away` | blocks from anything built (other structures) |
| `search` | look this far for a better spot (0) |
| `y` | heights, `60..120` |
| `cave` | look this many blocks down for a cave floor with room for it (for `UNDERGROUND`) |

## vary, age, biome, ground

- `vary: { mirror: true, grow: 0..4, from: 3, tilt: 5, sizes: [0.7, 1, 1.3] }`: mirror, repeat layer `from` for taller
  trunks, lean in degrees, and the same structure at other sizes (neighbours tend to share one, as trees of a stand).
- `ruin: 0.25` or `{ chance, amount }`: that share of them comes as a ruin of itself: the top goes first, moss and webs,
  rubble around.
- `season: true` (or `{ south: true }`, `{ always: AUTUMN }`): follows the month on the server. Winter: snow on top in
  any biome. Autumn: fewer leaves, fallen leaves around. Spring: flowers around.
- `age: 0.4` or `{ amount, moss, cracks, vines, webs, missing }`: moss and cracks on stone, vines and webs, blocks gone.
- `biome: { wood: true, from: oak, snow: true }`: the wood of the biome instead of `from`; snow on top in cold biomes.
- `ground: { radius, blocks, density, litter }`: worn ground around it that fades out.

## loot, markers, pieces

- `loot: minecraft:chests/simple_dungeon` for all containers, or a map: `default`, by block (`barrel`, `chest`) or by
  position in the file (`"3,1,5"`). Names of Bukkit's list (`SIMPLE_DUNGEON`) also work, and keys of data packs.
- `markers`: a block of the file that becomes a `mob` (`mythic:Name` or `minecraft:zombie`) or a `structure` (any id:
  `FURNITURE:x`, `NEXO:x`, `BLOCK:x`, another structure). `chance`, `keep` (leave the block too).
- `pieces`: other structures with this one, at a `distance` in a direction of their own, or `at: [x, y, z]`.
- A marker's `structure` can be a list: one is picked for each marker block, so furniture changes from house to house:
  `{ block: minecraft:lime_wool, structure: [ FURNITURE:chair_1, FURNITURE:chair_2, BLOCK:minecraft:barrel ] }`.

## saplings

Every sapling, also with bone meal, grows into a tree of the pack: those with its wood or its leaves, first the ones of the biome where it
stands. It works alone. In the pack.yml:

```yaml
saplings:
  enabled: true
  trees: { cherry: [ MAPLE_1, MAPLE_2 ], jungle-big: [ SEQUOIA_4 ] }   # -big: four in a square
  without-room: VANILLA      # the tree of the game when none has room, or WAIT
```

## memory

The server remembers where each one stands (files in `terra-structures/` of the world), also after a restart. `memory: The Old Tower`, or:

```yaml
memory:
  name: The Old Tower
  discover: true                      # a title, the first time a player walks in
  protect: [ BREAK, PLACE, EXPLODE ]  # or true for all
  refill: 6h                          # its containers get their loot again, that long after the last time
  boss: { mob: "mythic:Castellan", at: [28, 9, 28], level: 3, respawn: 1h, range: 48 }   # at: in the file
```

- `terra.structures.build` can build in all of them. `/structures near [distance]` lists the ones around.
- Other plugins hear `StructureFoundEvent` (it can be cancelled, and `showsTitle` turned off).
- Parts for chunks that are not there yet are never lost, also when the server stops in between.
- Only structures made after this was written in the yml are known.

## A place made for it

With a world file, `sites` levels the land first and a stage `type: SITE` builds there: docs/world-math.md.

## ASSEMBLY: villages and dungeons

Pieces (each one a BETTER_STRUCTURE) joined by their doors, another one each time.

```yaml
id: OLD_CRYPT
type: ASSEMBLY
start: CRYPT_ENTRANCE                 # one, a list or weights
size: 14..26                          # pieces, without the ones that close a door
reach: 90                             # the furthest from the start, to each side
sink: 15                              # the start goes this deep
cover: 3                              # blocks of ground over every room. Needs a world file
seal: minecraft:cobblestone           # closes a door when nothing fits behind it
memory: { name: The Old Crypt, protect: true, boss: { mob: minecraft:evoker } }
pieces:
  CRYPT_ENTRANCE: { doors: [{ at: [5, 1, 10], side: SOUTH, kind: hall }] }
  CRYPT_WAY:      { weight: 5, doors: [{ at: [2, 1, 0], side: NORTH, kind: hall }, { at: [2, 1, 8], side: SOUTH, kind: hall }] }
  CRYPT_THRONE:   { count: 1, depth: 4..99, boss: true, doors: [{ at: [7, 1, 0], side: NORTH, kind: hall }] }
  CRYPT_WALL:     { end: true, doors: [{ at: [2, 1, 0], side: NORTH, kind: hall }] }
```

| of a piece | default | |
|---|---|---|
| `weight` | 1 | how often it is picked |
| `count` | any | `1`: exactly one, `0..3`: up to three. The smallest number is always there |
| `depth` | any | doors between it and the start |
| `end` | `false` | only closes doors that lead nowhere |
| `boss` | `false` | the boss of the memory stands here; else in the furthest one |
| `lay` | `false` | with `follow`: every column lies on the land, for roads |
| `doors` | | `at` in the file (the lowest block of the opening), `side`, `kind`, and `to` when it wants another kind |

**A village** stands on the land: `follow: 3` puts each piece at the height of its place, at most 3 higher or lower than the one before,
never in water. `apart: 2` leaves blocks between houses. A road has `kind: road` at its ends and `{ kind: street, to: yard }` at its sides, and a
house has `{ kind: yard, to: street }`. The start is as high as its site.

**Doors in the game**: save the piece with jigsaw blocks instead of `doors:`. Name and target are `kind` and `to`, and its final state stays there.

- The door is in the outermost layer of the file, and the file is as big as the piece: no empty rows around it.
- Two doors join at `at`: openings of one kind are as wide and as high, on the same spot of the wall.
- `structure_void` in the file leaves what the world has there, also indoors; air is air when `ignored: { load: [minecraft:structure_void] }`.
- The ground of a house is the layer below its door. What is lower is its cellar.
- Give it small pieces (a bend, a wall with `end: true`), or many doors end in a seal.
- `lay` is for files without walls: each column moves on its own.

## Commands

- `/structures place -structure <id> [--seed n]`: places it where you stand. `/structures undo` puts the area back (the last 5).
- `/structures tune`: the buttons in chat after a place put it again with another foundation, width, sink, age or as a
  ruin, the same seed, so you can compare. Write the one you like in the yml.
- `/structures pos1`, `/structures pos2` (looking at a block), then `/structures save -id NAME [--folder f] [--foundation T]`:
  the box becomes a `.structure` and its yml in the pack of the world. `/packs reload` and it can be placed.
- `/structures stats`: how many of each were placed per 1000 new chunks since `/structures statsreset`, and how many
  did not fit their `place:` checks. Explore or pregenerate, then read it to set rarities.

## Pack options

In `pack.yml`, `natural.palette-blend: 4` mixes the ground of two biomes over 4 blocks at their border, in patches,
instead of a straight line. `/packs regen <radius> <BIOME>` regenerates only the chunks of one biome.
- `/structures view`, `/structures generate` as before.

## Checks

- `node tools/terra-preview/preview.mjs <pack> !PREFIX`: places every better structure that starts with PREFIX twice,
  and in parts as it happens when the chunks around do not exist yet (only its own chunk at first, the rest later, in
  two orders). Placed twice or in parts in any order it must come out the same block for block: a difference would be
  a seam in the world. `!` alone takes all of them. A part placed later reads only its own chunk and the ground the
  first placement saw.
- `~site,x,z,range,n` in the preview: the first n sites there. Is the land flat, does it come out the same chunk by chunk, where are its
  containers and boss, can a player walk to every piece, and how different are 300 of them.
- `@=PREFIX` in the preview: the pictures of a sheet at the same scale, to compare sizes.

## `history`: what the years did to it

```yaml
history: { whole: 4, worn: 3, ruined: 2, overgrown: 2 }     # how common each one is
history: OVERGROWN                                          # always the same one
```

- `whole`: as in the file. `worn`: moss, cracks and vines. `ruined`: the top fell, webs and rubble. `overgrown`: the roof fell in, and moss,
  ferns and azaleas grow on what is left.
- The place decides, so a structure is always the same one there. In an `ASSEMBLY` all the pieces have the same history.
- It comes before `ruin` and `age`, which stay for one structure that needs numbers of its own. Not for rooms under the ground: a ruin has no roof.

## `biome.regions`: built with what the land gives

```yaml
biome:
  regions:                                   # the first one that has the biome
    - in: [ BANDED_WALLS, USE_RED_ROCK ]     # ids of biomes, or tags
      wood: acacia                           # the wood of `from` (oak) becomes this one
      swap: { stone_bricks: mud_bricks, cobblestone: red_sandstone }
```

A block brings its stairs, slabs, walls, fences and doors. Where the other one has no such shape, that block stays as it is. An
`ASSEMBLY` can have it too: then every piece takes the biome where it starts. Several structures can share a file, all of the option at once:
`biome: $better-structures/styles.yml:style`.

## `tree`: grown by rule, without a file

```yaml
id: OLD_BEECH
type: BETTER_STRUCTURE
tree:
  wood: minecraft:pale_oak_wood
  leaves: [ minecraft:oak_leaves, minecraft:oak_leaves, minecraft:azalea_leaves ]     # written twice is picked twice as often
  height: 27..35
  crown: WIDE           # ROUND, CONE, WIDE, UMBRELLA, COLUMN
  crown-from: 0.34      # where the lowest branches are, from 0 (the ground) to 0.9
  width: 11..14         # blocks from the trunk to the end of the longest branches
  branches: 14..18
  trunk: 2.4            # radius at the foot
```

Also: `bend` (0.25, how crooked), `light` (0.8), `roots` (3..5), `dense` (1, the size of the clouds of leaves), `hang` (0, leaves that hang) and
`stems` (1..1, trunks from one foot).

No two are the same, and the same place always gives the same one. On a slope it leans to the open side, its branches are longer there and
its roots go down the bank (`light` says how much). For that the pack needs a world file; without one all trees grow as on flat land. It does
not look at the trees around it. Saplings grow into them like into any other tree of the pack.
