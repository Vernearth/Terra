# Expressions in a pack

`type: EXPRESSION` samplers, `EXPRESSION_NORMALIZER` and `functions:` use our fork of Paralithic. The whole language is in
its [docs/language.md](https://github.com/Vernearth/Paralithic/blob/main/docs/language.md). This is what Terra adds.

```yaml
terrain:
  sampler:
    type: EXPRESSION
    dimensions: 3
    variables: { height: 40 }
    expression: |
      let far = borderDistance(x, z);            // blocks to the nearest other biome, up to 64
      let up = smoothstep(4, 48, far);           // flat where the biome ends, high inside
      let hill = fbm(x / 120, z / 120, 4) * height * up;
      out cave = 0.12 - abs(noise(x / 40, y / 25, z / 40));
      seaLevel + 4 + hill - y
```

- **Samplers and functions** of the pack.yml, and the ones declared next to the expression, are called by name: `simplex(x, z)`.
  With `Salted` at the end there is one more argument, a number that makes it another noise.
- **`seaLevel`, `minHeight`, `maxHeight`**: from `dimension` in the pack.yml, or 63, -64 and 320. More of them, or other values, in
  `expressions.constants`.
- **`worldSeed()`**: a number from the seed. The noises of the language already change with it.
- **`borderDistance(x, z)`**: not in what decides where biomes go (it says so if it is tried). It looks at the biomes once for each
  64x64 blocks.
- **`include "math/file.math"`**: a file of the pack, with `fn` and `let`. `include "recipes"` comes with the language.
- **`output: cave`** next to `expression`: the sampler is that `out` instead of the result. So `carving.sampler` can have the same
  text as `terrain.sampler` (with a YAML anchor) and use its caves.
- Errors say the line, show it with an arrow, and suggest the name that was probably meant.

A pack can also have one file with the values, biomes, ground and plants of its whole world: [world-math.md](world-math.md).

## Looking inside

- `/terra expr` in the game: what every variable is worth where you stand. `--part elevation` or `carving` for the others, `--costs true`
  for the nanoseconds each takes, `--world name --x 0 --y 64 --z 0` for another place. Permission `terra.expr`.
- `node tools/terra-preview/preview.mjs <pack> %BIOME`: a picture of every variable from above and cut, with its range and cost.
  `%BIOME:first,second` for some.
- `node tools/terra-preview/preview.mjs <pack> '#' --out before`, change something, again with `--out after`, and
  `node tools/terra-preview/compare.mjs before after`: which biomes changed, and how much faster or slower they are.
