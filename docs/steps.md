# Soft steps

The stage `STEPS` puts slabs, stairs and layers of snow where the ground goes up by one block, so a slope reads as a slope and not as
a stack of whole blocks. It only adds blocks in the air above the ground: the height of the land does not change.

![Sand and snow, before and with the stage](images/soft-steps.jpg)

```yaml
stages:
  # ... the others. This one goes last, so that plants and structures keep their places
  - id: steps
    type: STEPS
    caves: true
    blocks:
      minecraft:stone: minecraft:stone
      minecraft:deepslate: minecraft:cobbled_deepslate
      minecraft:sand: minecraft:smooth_sandstone
      minecraft:grass_block: minecraft:green_wool
      minecraft:snow_block: minecraft:snow
```

| Key | What it does |
|---|---|
| `blocks` | Each ground, and the block whose slab and stairs continue it. A ground that is not here gets no step |
| `caves` | `true`: every floor under the ground too. `false` (the default): only the ground under the sky |

## What goes where

- **A slab** at the foot of a step of one block. Steps of two or more are walls and stay as they are.
- **Stairs** where the ground also goes down behind the step, with their corners turned.
- **Layers of snow** for a ground whose block is `minecraft:snow`: 6, 4 and 2 layers over three blocks.
- **The look** is of the higher block, which the step is a part of. Both blocks have to be in the list: a lonely stone in the soil gets nothing.
- **Nothing** next to a fluid, around the structures of a `SITE` stage, on a plant, or against a trunk.

The game has no slab of grass or soil. Wool, green and brown, is the nearest in color.

Only new chunks have them. `/packs reload regen 10` makes the ones around the player again, with everything that was built there lost.
