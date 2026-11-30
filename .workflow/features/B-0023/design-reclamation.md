# B-0023 design, part 3: return landmarks and woodland reclamation

Status: Implemented
Feature ID: B-0023

This design covers S4 and S5 of the [B-0023 brief](brief.md). It builds on [part 1](design.md) and [part 2](design-woodlands.md).

## Return landmarks (S4)

### Where they stand

- **Placement:** landmarks sit on a 256-block grid in each region, on a whole-grid lattice around the core centre.
  - Each grid cell holds at most one landmark, jittered within the cell so that neighbours lie about 200 to 300 blocks apart.
  - The jitter keeps a landmark's centre 6 to 9 blocks inside its chunk, so the whole landmark lies within the chunks next to it while the chunk is decorated.
- **Layers:** the brief counts layers by the fewest forest regions crossed from the core, with the first-ring forests as layer 1. This design stands in a distance for that count:
  - Landmarks start 700 blocks from the core.
  - That is beyond the first ring (layer 1), the second ring (layer 2) and at least one further forest patch.
- **Biomes with none:** no landmarks in orchards, dark forest or old-growth pine taiga. About one cell in four in the other forests also has none.
- **Clearing:** `WoodlandLayout.kind` returns the featureless grove biome within 6 blocks of a landmark centre, so no trees or plants grow there.

### The structure

At its centre, facing a random direction, a landmark has:
- **Return door:** the new `return_door` block. It has the grove door's textures and can't be broken or moved.
- **Frame:** two stripped spruce log posts beside the door, joined by a stripped spruce log lintel over it.
- **Lamp:** a lantern hanging from the lintel's middle-front, plus a lamp post one block in front of the door: a stripped spruce log post with a lantern on top.
- **Path:** a short winding path of dirt-path blocks, 8 to 10 blocks long, leads out from the clearing's edge in the door's direction. It is the discreet trail that reveals the lamp.

### Using a landmark

- Using either side of the return door takes the player home beside the grove's entrance: the arrival spot just inside the exit door.
- If that spot is blocked, the nearest safe spot within 8 blocks is used.
- No item is needed. Guests may use it.

### Protection

- The door, frame, lantern and lamp post are protected, as are the path and the clearing's ground beneath them. Nothing at those positions can be broken.
- Protection is computed from the landmark layout of the position's grid cell, so nothing is stored.
- The path is a dirt path, which nothing grows on. The clearing grows nothing because of its biome. Together these keep both open.

## Woodland reclamation (S5)

### What is tracked

A `CabinWoodlandData` saved-data file holds, for each cabin:
- **Placed:** blocks players placed in the woodland, by position, with their block and the number of reclamation cycles each has seen.
- **Dug:** positions where a player broke the woodland's own ground. The ground of any position is known from `WoodlandLayout`, so nothing else is stored for it.
- **Felled:** stumps of felled trees, by position, with the sapling to replant and the game time they were felled.
- **Visited:** whether a player has been in the woodland since the last cycle.

The cultivated core (the grove's 29×29 floor and the space above it) is never tracked: builds there stay for good.

**Recording:**
- A mixin on `BlockItem.place` records placed blocks.
- Fabric's after-break event records the rest:
  - Breaking a tracked placed block removes its entry.
  - Breaking a block that matches the woodland's own ground there, such as grass, dirt, stone or sand, records a dug position.
  - Breaking a log whose block below is ground records a stump. The sapling to replant is an orchard's own tree at an orchard row place, and otherwise follows the log's kind (oak, birch, spruce, dark oak, cherry, jungle, acacia, mangrove or pale oak).

### Replanting

- Every second, each felled stump at least 30 seconds old is replanted if its block is free and its ground can hold the sapling. Otherwise it waits.
- Replanting removes the entry.
- Like the grove's spots, a replanted sapling grows by random ticks while players are near.

### The reclamation cycle

The cycle runs when a region that was visited becomes empty of players. That includes the last player disconnecting, and a server that stopped while players were in the woodland. Once per cycle:

1. **Placed blocks:**
   - A container stays until it has seen four cycles.
   - A third of the other placed blocks, rounded up, are removed without drops, oldest first. Containers are emptied first, and their contents vanish.
   - Entries whose block is already gone are dropped.
2. **Dug ground:**
   - A third of the dug positions, rounded up, are repaired, nearest the surface first. Only a position that is now air (or water, for ground below a pond's water) gets back its original block, pond water included.
   - A position holding a player-placed block waits until that block is reclaimed.
3. **Tree remnants:**
   - Around each felled stump, logs not joined to a log that stands on the ground are removed without drops.
   - Loose leaves within four blocks of them are removed too.
4. Every placed block's cycle count goes up by one, and the visited flag clears.

The cycle loads only the chunks its tracked positions lie in. It touches nothing else, so builds in the cultivated core and the landmarks are never reclaimed.

### Limits

- Water a player scoops from a pond with a bucket is not tracked. Ponds are wider than two blocks, so vanilla water refills such holes from the source blocks around them.
- Ground under a pond that a player digs out is tracked and comes back as sand.
- A fruit tree felled in the woodland outside an orchard replants by its log's kind.

### Catch-up

When a packed cabin is deployed again, the grove's catch-up (part 1) also:
- replants every felled stump whose 30 seconds passed during the elapsed time;
- grows those saplings, with the area around each stump added to the catch-up receipt so a repeat after a crash gives the same result.

Elapsed time is never counted twice, because the grove's sleep record and receipt cover both.

## Verification

### GameTests

- **Landmarks:**
  - They keep 200 to 300 blocks from their neighbours.
  - None lie within 700 blocks, in orchards, in dark forest or in pine taiga.
  - Clearings are grove-kind.
  - The structure layout protects its door, frame, lamp and path.
- **Sapling choice:** follows the log kind, and orchard row places choose the orchard's tree.

### Dedicated-server check

- **Return door:** a player-free check uses the generated woodland to find a landmark, checks its door, frame and lanterns, and checks that the destination is the grove's arrival spot.
- **Reclamation:**
  - Placed blocks are a third removed per cycle, rounded up, without drops.
  - A chest survives four cycles, then goes with its contents.
  - Dug ground is a third repaired per cycle, pond water included.
  - A felled stump replants after 30 seconds.
  - A floating log is removed.
- **Catch-up:** a felled stump of a packed cabin is replanted and grown at redeployment, exactly once.

### Client screenshots

- A landmark clearing with its lamp and path.
- Using the return door brings the player home beside the grove's door.
