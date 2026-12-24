# The world file

One `.math` file for what the whole pack shares and decides: values of the landscape, which biome goes where, the blocks of the
ground and the plants. Everything in it is optional, and a pack without the file is what it always was.

```yaml
# pack.yml
world: math/world.math
```

```rust
include "math/land.math"

map cold = coldAt(x, z)
map height = landHeight(x, z)        // a sampler of the pack.yml

region soft 512 step 4 {
  grid h = height
  repeat 6 { h = (h[-1, 0] + h[1, 0] + h[0, -1] + h[0, 1]) / 4 }
  h
}

biome {
  if cold > 0.46 && height > 226 { SNOWFIELDS }
  else if height < 63 { TURQUOISE_LAKES }
  else { LEDGE_MEADOWS }
}

ground {
  if slope > 0.8 { calcite }
  else if waterDistance < 3 { mud }
  else { biome.ground }
}

plants flora {
  if waterDistance < 3 && chance(0.4) { REEDS }
  biome.plants
}
```

## `map`: calculate once, use everywhere

A value of a column. It is calculated when somebody asks, once, and the biomes, the terrain, the palettes and the features read
the same number. In any expression of a config, `height` is the one of this column and `height(x + 6, z)` the one of another.
A place that is not a whole block is calculated on the spot.

- `map cold every 8 = ...` calculates every 8 blocks and fills in between. It changes the result a little, so it is up to you.
- A map uses the maps above it, the samplers and the functions of the `pack.yml`. Those can't use maps: they are read first.
- If a sampler or function of the `pack.yml` has the name of a map, the configs get the one of the `pack.yml`, with a warning.

## `region`: look at the neighbours

`region <name> <size> step <n> { ... }` calculates a square at once. `size` is from 64 to 2048, a multiple of 16 and of `step`
(4 if it isn't said).

- `grid h = <expression>` fills a grid; `h` is this cell and `h[1, 0]` the one beside it.
- `repeat n { ... }` repeats. Every assignment reads the whole grid as it was before it.
- `nearest(<condition>, <reach>)` is the blocks to the nearest cell where the condition is true, up to the reach.
- The last line is the value. Outside it is read like a map.

No seams: the plugin adds up how far the steps look and calculates that much more around the square. More than a whole square is
an error. The first chunk of a square waits for it: see the time with `%world` in the preview.

## `rivers`: from the spring to the sea

```rust
rivers stream 170 from 2 wide 1.3 forks 0.4 = basin into pools       // a spring every 170 blocks, water to see from 2 springs on
let away = max(stream, 0);
let valley = streamValley + 0.8 + away * 0.1 + away * away * 0.011;      // the land comes down to it
let levee = streamLevel + 0.7 - max(away - 3, 0) * 0.4;                  // low banks hold it where the land is flat
let bed = streamLevel - 0.9 - min(-stream * 0.42, 3.8);
let carved = stream < 0 ? min(land, bed) : max(min(land, valley), levee);
map height = stream >= 165 ? land : lerp(carved, land, smoothstep(110, 165, stream))
map water = stream < 0 ? streamLevel : -1000                             // natural.waters reads it
```

`rivers <name> <blocks between springs> [from <springs>] [wide <blocks>] [forks <0..1>] [caves <0..1>] = <height> [into <map of water>]`
- `forks`: how often a stream leaves the river and joins it again further down, with its own bed. 0 when it isn't said.
- `caves`: how many of the rivers begin inside of the mountain behind their spring, 0 to 1. 0 when it isn't said. See "Tunnels".
- `into`: water that is already there (lakes, pools), -1000 where there is none. The rivers end in it. The sea counts by itself.

It gives four maps:
- `<name>`: blocks to the water, below 0 in it, never above the distance between springs.
- `<name>Level`: the height of the water, with its part after the point. It never stands still and never climbs. -1000 where there is no river.
- `<name>Valley`: the same height without its falls, for the shape of the land around: a valley made with it has no steps across.
- `<name>Flow`: how many springs came together here. Half of the width is `wide * sqrt(flow)`.

It only says where the water is. The ground has to be cut for it, and `natural.waters` has to be given the level. A place with nothing
lower within 6 springs becomes a lake.

`natural.water-layers: true` in the pack.yml: the surface goes down an eighth of a block at a time (the layers 1 to 7 of the water, then
a full block again). The server keeps those layers where the pack put them; a hole in the bank still lets the river out.

## Tunnels, and rivers that begin in a cave

```yaml
natural:
  tunnels:                                       # pack.yml. 2D samplers: usually maps of the world file
    floor: { dimensions: 2, type: EXPRESSION, expression: tunnelFloor }
    roof: { dimensions: 2, type: EXPRESSION, expression: tunnelRoof }      # -1000: no tunnel in that column
```
- One tunnel per column, from above `floor` up to `roof`, whatever the density says. Where the land is lower than the roof it is open: that is its mouth. A roof above the world opens it to the sky.
- The water of `natural.waters` runs inside of it. There is still one height of water per column: no river over another one.
- `rivers ... caves 0.7` gives three more maps: `<name>Cave` (blocks to the water in the cave), `<name>CaveLevel` (its height) and `<name>Spring` (0 at the mouth, 1 where the water rises). They change nothing by themselves: use them for the floor, the roof and the water.
- `ground caves` also decides the rock around a tunnel, 3 blocks deep: `depth` is -1 in a wall and -2 in a roof.
- Features do not go into tunnels, except those of a stage with `tunnels: true`: `{ id: caves, type: FEATURE, tunnels: true }`. A `SAMPLER` locator puts them on the floor (`tunnelFloor + 1`) or under the roof (`tunnelRoof`).
- To look: `^tunnels,x,z,size` lists them with their mouths, `^in,x,y,z,direction,down,fov` takes a picture from inside. Example: a `math/caves.math` file in the pack.

## `sites`: the land gets ready for a structure

```rust
sites castle 1100 wide 60 steep 14 = land when stream > 50 && land > 72 && land < 175
map height = castle < 30 ? lerp(castleLevel, natural, smoothstep(0, 30, castle)) : natural
```

`sites <name> <blocks> [wide <blocks>] [steep <blocks>] = <height> [when <condition>]`: one place or none in each square of that many
blocks (64 to 8192), where the land is already the flattest. `wide` is from side to side (4 to 256), `steep` how much the land can
differ there (12), and the condition is true all over it. It gives three maps:
- `<name>`: blocks to its edge, below 0 inside.
- `<name>Level`: the height it gets, or -1000.
- `<name>Pick`: a number from 0 to 1, the same all over it, to make them different.

The `lerp` is what makes the slope: 30 blocks here, for a difference of up to `steep`. Then the structure, in the stages of the pack.yml,
before the one of the trees:

```yaml
- { id: castles, type: SITE, site: castle, structures: { OLD_CASTLE: 3, BURNT_CASTLE: 1 } }   # BETTER_STRUCTURE or ASSEMBLY
```

`face: sealine` turns it: its front (south in the file) looks to where that map is lowest, a pier to the water. `face: -sealine` is the
opposite. `across: stream` puts its front and its back where the map is high, for a bridge over a river. Only a BETTER_STRUCTURE with `rotation: true`.

Every chunk makes its own part, so big ones cost nothing at once. Plants and other features stay out of what is built.

## `erode`: what the water takes from a height

`erode(h, 24, 1.5)`, only inside of a `region`: water runs down `h` 24 times, cuts gullies where it gathers on a slope and leaves the
ground where it gets flat. The strength (1 when it is not written) goes up to 10, the times up to 200. Use the difference on the land:

```rust
region worn 512 step 8 { grid h = raised
  erode(h, 24, 1.5) }
let land = detailed + (worn - raised) * smoothstep(100, 150, raised);
```

### Careful

- **The height given to `rivers` is the real height, never one made higher to push the water to the sea.** The water takes its level from
  it: with a false one the river runs on top of a wall. The inspector does not see it (no water moves): look at the picture.
- The shape around a river uses `<name>Valley`, the bed and the banks `<name>Level`: with the level a fall becomes a line across the valley.
- `sites` reads its height and condition at 28 places of each square: cheap maps, and never the map that it changes (`height`).
- Keep two `sites` apart in the condition of the second one (`&& castle > 190`), and apply them one after the other: `flat1`, `flat2`.
- `sites` goes above the map `height` and below the rivers, and its condition keeps it off them: `stream > 50` for one that is 60 wide.
- `rivers` reads its height far away (6 springs): give it cheap maps, and nothing that depends on the river itself.
- Lands with their own water (pools, a canyon river) keep theirs: fade the cut to 0 there and give -1000 to the water in them.
- `erode` looks 2 cells further each time: 48 times with step 4 took 3 s for a square of 512, 24 times with step 8 took 0.3 s.
- The distance to one biome is `biomeDistance(OCEAN)`, and to a tag `tagDistance("t")`: `borderDistance` is to any other biome.

## `biome`: which biome goes where

```yaml
biomes:
  type: PIPELINE
  resolution: 4
  pipeline:
    source: { type: WORLD }
    stages: []
```

`resolution`, `blend` and the `stages` still come after it. Every path has to end in a biome.

## `ground`: the blocks on top

The first 8 layers under the open sky or an overhang (`ground 20 { ... }` for another number). `ground caves { ... }` is for the
floors under air that was carved. It gives a block, a `PALETTE` (its layer of this depth) or `biome.ground` (what would be there
without the section). Water, air, lakes in steps and the bed of `river-levels` stay as they are.

A block with `:` or `[` goes in quotes: `"nexo:note:12"`, `"minecraft:oak_log[axis=x]"`.

## `plants`: what grows

`plants <stage> { ... }`, one for each stage of type `FEATURE`; without a name, the last one. Here a name on a line is an order,
and there can be many. The `distributor` of the feature is ignored, because the file decides; its `locator` and structures stay.
`biome.plants` does what the biome says, and without that line it doesn't happen. Only the biome of the surface is changed.

`chance(0.4)` is a draw for the column. Each has its own, by their order: `chance(0.4, 7)` keeps its draw when a line is
added before it.

## What can be read

Each step reads its own and all above it.

| step | name | what it is |
|---|---|---|
| always | `x` `z` `seaLevel` `minHeight` `maxHeight` `worldSeed()` | |
| landscape | the maps and regions | |
| terrain | `borderDistance(x, z)` | blocks to the nearest other biome, up to 64 |
| | `biomeDistance(X)`, `tagDistance("t")` | blocks to that biome or tag, up to 64; 0 in it |
| ground | `biome`, `hasTag("t")`, `nearestBiome` | this biome, and the nearest other one |
| | `surface` | height of the ground, before the caves |
| | `slope` | blocks up for each to the side; 1 is 45° |
| | `facing` | where the slope goes down to, in degrees: 0 north, 90 east |
| | `waterLevel`, `waterDistance` | height of the water of the column, or -1000; blocks to water, up to 16 |
| | `y`, `depth` | solid blocks above this one, 0 is the top |
| ground | `shade` | 0 in the sun all day, 1 behind a wall or below a slope that looks north |
| | `wind` | 0 in a gully or behind a hill, 1 on a crest; a plain is in the middle |
| | `moisture` | 0 on a dry crest, 1 at the edge of water; hollows and shade keep some rain |
| | `overWater` | blocks from the water beside it up to the ground, 99 when there is none |
| plants | `block`, `isTag(block, "minecraft:dirt")` | the block of the ground |
| | `space`, `taken` | free blocks above it, up to 32; whether the first one is occupied |

Palettes and features of the configs can use `surface`, `slope`, `facing`, `waterLevel` and `waterDistance` too.

`biome` doesn't exist in the terrain on purpose: the generator mixes the land of both biomes near a border, and an `if` there
would make a step. Use `biomeDistance(X)`, that changes little by little: `lerp(hill, 0, smoothstep(0, 24, biomeDistance(SWAMP)))`.

## Seeing it

- `/terra expr` shows every value of the file where you stand.
- `node tools/terra-preview/preview.mjs <pack> %world` draws each map and region from above, with its range and what it costs.
  `%world:soft,cold` for some of them.
- Errors come at the reload with the line, and with the closest name when one doesn't exist.
