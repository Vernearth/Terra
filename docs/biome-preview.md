# Biome preview without a server

Loads a pack with the plugin's code, generates a piece of each biome in memory, takes photos with the game's models and textures and measures the
result. It lets a person see a biome before uploading it to a server.

```
node tools/terra-preview/preview.mjs MyPack MEADOW DUNES
node tools/terra-preview/preview.mjs MyPack                  # only loads the pack and lists the problems
```

| Option | What it does |
|---|---|
| `--out folder` | where to write (default: `build/preview/<pack>`) |
| `--seed n` | another seed (default: 77) |
| `--build` | rebuilds; use after changing Terra's code |
| `--client jar` | game client for the textures (default: the newest in `.minecraft/versions`) |
| `--nexo folder` | Nexo folder with `items/` and `pack/` (default: the server's local copy) |

Exits with 0 when there is nothing to fix, 2 when there is a `✗` or the pack does not load, and 1 when the preview itself failed.

## Structures only
`preview.mjs MyPack @CLAW_TREE` photographs up close every structure whose id starts with `CLAW_TREE`, alone on a floor.

## The expression from the inside

- `%BIOME`: an image of each terrain variable, from above and in cross-section, with its minimum, its maximum and what it costs.
  `%BIOME:one,other` shows only those.
- `'#'`: writes the terrain of the whole pack as numbers and the blocks of 512 chunks. Run it before and after a change, each one
  with its own `--out`, and `node tools/terra-preview/compare.mjs before after` tells what changed and what got faster.
  `'#-'` does only the chunks, faster.

See [expressions.md](expressions.md).

## What comes out
- `<biome>.png`: top view, four views of the ground, map, cross-section, colors and materials, in 3 distant places.
- `report.json`: the same warnings and all the numbers (heights, slope, water, trees and plants per chunk, blocks per feature...).
- `preview.log`: timings and Terra's log.

`✗` is wrong in any biome (never generates, terrain cut off at the top of the world). `⚠` may be on purpose.

## Limits
- The whole area belongs to the requested biome: transitions with the neighbors do not show up.
- Nexo furniture is counted, not drawn. Mobs, particles and sounds do not exist here.
- A purple block is a Nexo block without a texture in the local configuration.
- Lighting is approximate: fixed sun, simple shadow, no night.

Code: `platforms/bukkit/src/preview`. `Game` brings up the game's registries, `PreviewWorld` is the in-memory world, `Models` and `Camera` take the
photos, `Measures` counts and `Main` writes the warnings.
