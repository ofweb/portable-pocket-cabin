# B-0023 design, part 2: the woodlands

Status: Implemented
Feature ID: B-0023

This design covers S3 of the [B-0023 brief](brief.md): the woodlands around each cabin's grove, and the final purchase that opens the grove into them. It builds on [part 1](design.md). Return landmarks (S4) and woodland reclamation and replanting (S5) are part 3.

## Choices agreed on 2026-11-30

- **Orchards grow the mod's own trees.** Fruits Delight is retired by PDR-0015, and there are no pear or peach trees. The two new orchard biomes therefore pair apple with plum, and orange with apricot.
- **Vanilla forests only, for now.** The woodland uses vanilla forest kinds. Biomes O' Plenty woodlands are added later with B-0011 mod profiles.
- **The woodland exists from the start.** Every region's terrain is generated as woodland from the beginning. Before the final purchase, the woodland can be seen through the grove's glass walls but not reached. There is no migration step, because the arboretum has not been released.

## Shape of the change

- **Generator:** a new `woodland` chunk generator and biome source replace the arboretum dimension's flat generator.
- **Biomes:** woodland copies of vanilla forest biomes, with no hostile mobs, plus a grove biome and two orchard biomes.
- **Final purchase:** a fourth purchase, Woodlands, removes the grove's side and south walls and its roof. The north wall stays standing with its door.
- **Transition:** the 51×51 transition gets loosened planting spots around the core.
- **Region edge:** a guard turns players back near the edge of their cabin's region.

## Terrain

The `portable_pocket_cabin:woodland` chunk generator writes terrain directly:

- **Layers:** bedrock at y 0, stone, three blocks of dirt, then grass at the surface height.
- **Surface height:** y 64 plus gentle noise.
  - **Core square:** around the core centre at the anchor plus (0, 0, 14), the height is exactly 64 out to 26 blocks in each axis. That covers the whole 51×51 transition.
  - **First ring:** the noise rises to ±3 blocks by 60 blocks from the core.
  - **Further out:** it reaches up to ±8 for gentle hills.
- **Ponds:**
  - Possible pond centres lie on a jittered 48-block grid, and about one in three becomes a pond.
  - A pond is 5 to 12 blocks across and 1 to 3 deep, with a sand bottom and banks that slope down from the surrounding ground.
  - No pond lies within 45 blocks of the core.
- **Features and animals:** the biome source's biome features decorate each chunk: trees, flowers, grass, mushrooms and bee nests. Animals from the biome's creature list are placed when a chunk is generated.
- **What it leaves out:** there are no carvers, no structures and no ores beyond what the biome features place.

The generator's noise is seeded from the world seed, so the same world always grows the same woodland.

## Biomes

The `portable_pocket_cabin:woodland` biome source chooses a biome from a position's offset to the core centre of its region.

**Woodland biomes** are copies of vanilla forests, named `woodland_<forest>`:
- forest, birch forest, flower forest, dark forest, old-growth birch forest, cherry grove, taiga, old-growth pine taiga, snowy taiga.

Each copy keeps its colours, vegetation features and lake features, but:
- It has no monsters, no wolves, no goats and no slimes.
- It has no monster rooms, no lava lakes and no carvers.
- Its creatures are cows, pigs, sheep, chickens and rabbits, with foxes in the taigas. Bees come from bee nests on trees.

**Grove biome:** `arboretum_grove` covers the core square. It has no features and no spawns, so nothing grows or spawns there except what the grove plants.

**Orchards:**
- `apple_orchard` (temperate) grows apple and plum trees.
- `citrus_orchard` (hot, with high downfall so the grass stays green) grows orange and apricot trees.
- Both are flat, with trees in rows six blocks apart and grassy gaps between them.

**Rings:**

| Distance from the core | Biomes |
|---|---|
| Up to 26 (square) | Grove |
| First ring, to about 160 | By direction: south forest, west birch forest, east flower forest, northwest taiga, northeast snowy taiga. Noise warps the boundaries by up to 15°. |
| Second ring, about 160 to 420 | The same groups continue. Temperate sectors mix in dark forest, old-growth birch forest and cherry grove; northwest turns to old-growth pine taiga; northeast stays snowy taiga. The apple orchard is centred about 260 blocks west and the citrus orchard about 260 blocks east, each about 45 blocks across, surrounded by woodland. |
| Beyond 420 | Large-scale temperature noise chooses temperate, coniferous or snowy groups in any direction. Coniferous always lies between temperate and snowy. Rare orchard patches appear in temperate land. |

## Climate in the grove

The grove suits every climate, as the greenhouse does, so hot fruit and spice trees grow at full speed there. The woodland's biomes set the climate everywhere else.

## The final purchase: Woodlands

`Target.arboretum(4)` costs:
- pale oak, BOP redwood (jungle), BOP snowblossom (cherry) and BOP pine (spruce) saplings, one each;
- 64 wall logs.

It needs the 29×29 grove.

**What it changes:**
- The grove keeps its 29×29 floor, and the core plants up to four types.
- The roof and the side and south walls are removed. The north wall stays as a freestanding wall 31 blocks wide and 16 tall, with its door and board.
- The torches on the removed walls come down.
- The wooden sill and the foundation below ground stay, so walls of planks run around the grove under the grass.

**Transition spots:**
- The planting service plants spots between the core and the 51×51 square.
- The spots continue the 4-block grid, each one jittered further from the grid the further out it lies.
- The share of selected types falls from all of them at the core to none at the edge. Other spots get the surrounding woodland biome's own trees.
- Transition spots replant like core spots. A change of selection replaces only the transition saplings of types no longer selected.

**Markers:**
- Within 39×39, toward the snowy northeast, tiny snow patches are scattered. Elsewhere, isolated ferns and bushes appear.
- Within 45×45, toward the northeast, there is snow cover, and elsewhere a few flowers.

These are placed once, when the woodland opens.

## Region edge

A region runs 16,384 blocks from its anchor in each direction. Within 512 blocks of a region's edge, a player in the arboretum is pushed gently back toward the grove, with an action-bar message: "The woodland thins out here." This keeps each cabin's woodland its own.

## Verification

### GameTests

- The biome source by ring and direction.
- The grove biome over the whole core square.
- Each orchard's centre.
- Only temperate, coniferous and snowy groups beyond the second ring.
- No hostile spawns in any woodland biome.
- The core terrain is flat at y 64.
- Ponds keep away from the core.

### Dedicated-server check

The arboretum check already builds every grove size in the real dimension, and now does so on woodland terrain. It adds:
- The final purchase leaves the freestanding north wall and no roof.
- Transition spots are planted, with their selected share.
- The region-edge guard turns a player back.

### Client screenshots

- The woodland through the glass.
- The opened grove from the north wall.
- Each first-ring direction.
- Both orchards.
- A pond.
