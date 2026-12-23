# Showcase

## In the game

Screenshots of worlds made with this fork.

![A stone arch over a stream, with flowering bushes](images/screenshots/stone-arch.jpg)
*A stone arch over a stream.*

![A turquoise lake with steps of water and a house on the shore](images/screenshots/terraced-lake.jpg)
*A lake that goes down in steps, with a house on the shore.*

| | |
|---|---|
| ![Rocky mountains around a green valley](images/screenshots/mountain-valley.jpg) | ![A pine forest with a stream below a cliff](images/screenshots/pine-forest.jpg) |
| A green valley between rocky mountains | A pine forest below a cliff |

<!-- New screenshots: put the file in docs/images/screenshots/ and copy one of the lines above. -->

## From the preview tool

The pictures from here on come from the [preview tool](biome-preview.md): the real blocks of the generator, drawn without a server. In the game
the light and the sky are different. The two packs are in [examples](../examples), so you can walk in these places yourself.

### One landscape, one file

The [valleys pack](../examples/valleys). Its land, rivers, biomes, ground and plants come from [one world file](../examples/valleys/math/world.math), and
its trees are grown by rule, without schematics.

![A valley with a stream and the elder beech](images/valleys-valley.jpg)
*A stream runs past the elder beech. The land was made flat for the tree, and the server remembers it.*

| | |
|---|---|
| ![A mountain over pine woods](images/valleys-peak.jpg) | ![Beech woods below a cliff](images/valleys-woods.jpg) |
| Pines up to the snow, bare rock where it is too steep | Beeches below, pines above |

![A map of 3000 blocks](images/valleys-map.jpg)
*3000 blocks from above: worn mountains, and rivers that run to the sea.*

### Ready landscapes

The [landscapes pack](../examples/landscapes): each one is a single line, with `include "recipes"`.

| | |
|---|---|
| ![Karst](images/landscape-karst.jpg) | ![Natural arches](images/landscape-natural-arch.jpg) |
| `karst(xyz, 66, 70, 60)` | `naturalArch(xyz, 68, 26, 7)` |
| ![Mesa](images/landscape-mesa.jpg) | ![Canyon](images/landscape-canyon.jpg) |
| `mesa(xyz, 70, 60, 220)` | `canyon(xyz, 110, 70, 30)` |
| ![Fjord](images/landscape-fjord.jpg) | ![Floating islands](images/landscape-floating-islands.jpg) |
| `fjord(xyz, 63, 110, 70)` | `floatingIslands(xyz, 160, 150, 50)` |
| ![Volcano](images/landscape-volcano.jpg) | ![Overhanging cliff](images/landscape-overhang-cliff.jpg) |
| `volcano(xyz, 68, 120, 130)` | `overhangCliff(xyz, 66, 60, 18)` |
| ![Archipelago](images/landscape-archipelago.jpg) | ![Hills](images/landscape-hills.jpg) |
| `archipelago(xyz, 63, 50, 260)` | `hills(xyz, 70, 20, 200)` |
