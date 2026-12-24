# Terra, Vernearth fork

A fork of [Terra](https://github.com/PolyhedralDev/Terra) by Polyhedral Development, the data-driven world generator for Minecraft.

This is an unofficial, modified version, started from Terra 6.6.1. It is not made or supported by Polyhedral Development. Please report problems with this fork here, not to them.

- **Runs on:** Paper 26.3, Java 25. Only the Bukkit platform is kept; for Fabric and others, use the original.
- **Original:** Terra has moved on to 7.0.0, and this fork does not include everything that is new there.

## Showcase

![A stone arch over a stream, with flowering bushes](docs/images/screenshots/stone-arch.jpg)

| | |
|---|---|
| ![A turquoise lake with steps of water](docs/images/screenshots/terraced-lake.jpg) | ![A pine forest below a cliff](docs/images/screenshots/pine-forest.jpg) |

Screenshots from the game. More in the [showcase](docs/showcase.md), with the landscapes of the two packs in [examples](examples).

## What this fork adds

None of these were found in the original's code as of its commit `05ddc8b` (November 2026).

### Terrain
- **A full expression language**, from [our fork of Paralithic](https://github.com/Vernearth/Paralithic): variables, `if`, loops, functions, vectors, curves, 3D shapes and files to include. Ready recipes cover mesas, canyons, fjords, karst, volcanoes and floating islands.
- **Three speeds for expressions:** `expressions.mode` in the pack is `normal`, `fast` or `ultra`, which gives up the last digits.
- **`borderDistance(x, z)`**, so mountains can come down before the next biome.
- **`world.math`**, one file for the maps, regions, biomes, ground and plants of a whole pack.
- **Rivers in layers**, with streams, waterfalls, lakes at any height, and tunnels through mountains.
- **Natural terrain options**, all off by default: erosion, underground water tables, warped biome blending, surface layers of varying depth, rough cave walls and blended ground at biome borders.
- **[Soft steps](docs/steps.md):** slabs, stairs and layers of snow where the ground goes up by one block.
- **More noise types:** `BILLOW`, `HYBRID_MULTI`, `CHECKERBOARD`, `FOLDED_PLANE` and others.

### Structures and plants
- **Foundations that fit the land:** stilts, bridges, terraces, mangrove roots, underground, sunken and more.
- **Variation:** ruins, seasons, sizes, and materials taken from the region.
- **Villages and dungeons** built from pieces joined by their doors.
- **Memory:** discovery, protection, loot that comes back and bosses.
- **Plants that read the place:** shade, wind, moisture and height over the water.
- **Saplings grow into the trees of the pack.**

### Biomes
- **Vanilla features inside packs**, with `VANILLA_FEATURE`.
- **Biome events:** storms, auroras, meteors, wind, low oxygen and more.
- **MythicMobs** in natural spawning.

### Changing a pack on a live world
- **No cuts in the terrain:** new chunks slope from the older ones, and a new biome changes only the area it needs.
- **`/packs regen`** makes the chunks around you again.
- **`/packs param`** changes a number of the pack while you look at it: write `param height = 40 in 10..80;` in an expression.
- **Clear errors:** file, line, reason and a suggestion. One broken pack no longer stops the others.

### Tools
- **`/terra expr`** shows what every variable is worth where you stand, and what it costs.
- **`/terraprofiler`** and **`/terraevents`**.
- **Biome previews without a server:** pictures and measurements, straight from the generator code.

## A taste of it

A canyon, in one line of a biome:

```yaml
terrain:
  sampler:
    dimensions: 3
    type: EXPRESSION
    expression: |
      include "recipes"
      canyon(xyz, 110, 70, 30)
```

Biomes, ground and plants of the whole world, in one file:

```rust
map height = 64 + fbm(x / 300, z / 300, 5) * 90

biome { if height < 63 { SHALLOWS } else if height > 130 { SNOW_CRESTS } else { MEADOWS } }
ground { if slope > 1.1 { stone } else { biome.ground } }
plants trees { if moisture > 0.4 && chance(0.01) { BEECHES } }
```

Rivers, trees, villages, biome events, dimensions and two complete packs are in the [examples](docs/examples.md).

## Building

You need JDK 25. This fork uses our fork of Paralithic, which is not in a public Maven repository, so publish it to your computer first:

```sh
git clone https://github.com/Vernearth/Paralithic
cd Paralithic
./gradlew publishToMavenLocal

cd ..
git clone https://github.com/Vernearth/Terra
cd Terra
./gradlew shadowJar --no-configuration-cache
```

The plugin is `platforms/bukkit/build/libs/Terra.jar`. It needs no other plugin; MythicMobs is optional.

## Documentation

- [Examples](docs/examples.md) of everything that is new, and [pictures](docs/showcase.md)
- [Expressions](docs/expressions.md) and [the world file](docs/world-math.md)
- [Biomes](docs/biomes.md), with [an example of the newest options](docs/biome-example.yml)
- [Soft steps](docs/steps.md)
- [Structures](docs/better-structures.md)
- [Biome previews](docs/biome-preview.md)

For everything the original already did, see [its wiki](https://github.com/PolyhedralDev/Terra/wiki).

## Performance

Measured on 20 and 21 December 2026, on the version we run ourselves, before this public copy was made. **None of this compares with Terra 7.0.0.** Results depend on the pack.

**Terrain noise per chunk**, original Paralithic against our fork, on a desktop PC. The terrain came out the same, apart from rounding.

| Pack | Before | After | |
|---|---|---|---|
| Oblivion | 16.3 ms | 2.0 ms | 8x |
| TheMare | 1.64 ms | 0.67 ms | 2.5x |
| TheOverOver | 3.03 ms | 1.42 ms | 2.1x |
| Factions | 1.83 ms | 0.59 to 1.17 ms | 1.6x to 3x |
| Substratum | 0.31 ms | 0.25 ms | about the same |

**Other gains**, this fork before and after each change:

| What | Before | After | |
|---|---|---|---|
| Whole Oblivion chunk, without trees and structures (desktop) | 50 ms | 27.7 ms | 1.8x |
| CPU for the same 256 Oblivion chunks (test server, profiler samples) | 1888 | 1296 | -31% |
| `/locate` while a 9 s search runs | 249 ms | 33 ms | 7.5x |

Noise is only one part of a chunk, so the gains do not add up.

**December 23:** each piece of land is now calculated once and shared by the threads, and plants are placed without boxes or lists. Flights over new land of our own pack, on the same test server and with the same limits:

| For each chunk | Before | After | |
|---|---|---|---|
| Plants and structures | 13.4 ms | 9.8 ms | 1.4x |
| Memory allocated | 14.6 MB | 5.6 MB | 2.6x |

This was before soft steps, whose cost on a server has not been measured yet.

## License

This fork keeps the licenses of the original:

- **API and core addons:** [MIT](LICENSE)
- **`common/implementation` and `platforms`:** [GNU GPL v3](common/implementation/LICENSE)

If you are not sure about a file, check its header, then the nearest `LICENSE` above it. Terra is copyright of Polyhedral Development and its contributors; changes in this fork are by Vernearth. [Paralithic](https://github.com/PolyhedralDev/Paralithic) is MIT, copyright dfsek.
