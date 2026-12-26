# Cabin furniture

The ten pieces use standard Minecraft texture references and their own models. They work with Fabric and Fabric API alone. Find them in Functional Blocks in Creative or craft them at a crafting table. Place a seat facing you. Sitting turns you to face forward once, then you can look around freely.

## Arranging a room

- Right-click an armchair, sofa section, rocking chair, dining chair or bench with an empty main hand to sit. Press Sneak to stand up. Leave one adjacent space clear for getting up and a free block above the seat. The cabin's normal household permissions apply.
- Place sofa sections side by side facing the same way. Their inside arms disappear. Each section seats one player. Break a section to restore the adjoining arms. The rocking chair has curved wooden runners and a leather cushion. Its frame stays still.
- Place dining tables next to one another for a long table. Bedside tables, cabin bookshelves and wall shelves also have display surfaces. Place decorations such as flower pots or lanterns on top. The bedside drawer fronts are decorative. The cabin bookshelf supplies vanilla enchanting power.
- Attach shelves to a solid wall. Removing their support drops them. Rugs use carpet placement and can be tiled into a larger patterned rug.
- Seat anchors are temporary. Removing an occupied seat dismounts its rider. Empty furniture has no ticking entity. As with other custom blocks, clear pieces out of moving passages before expanding a cabin.

## Survival recipes

Read each group left to right, then top to bottom. Dots mark empty crafting slots. Use any planks (P), any wooden slabs (S), sticks (T), red wool (R), white wool (W), cyan wool (C), leather (H), a bookshelf (B) and gold nuggets (G). Wood inputs do not change the finished colour.

| Piece | Recipe | Yield |
| --- | --- | ---: |
| Armchair | `.R. / PRP / T.T` | 1 |
| Sofa section | `CCC / PPP / T.T` | 1 |
| Rocking chair | `P.. / PHP / S.S` | 1 |
| Dining chair | `P.. / PCP / T.T` | 1 |
| Bench | `SSS / PTP` | 1 |
| Dining table | `PPP / TST / T.T` | 1 |
| Cabin bookshelf | `SSS / TBT / SSS` | 1 |
| Bedside table | `SSS / PGP / PGP` | 1 |
| Wall shelf | `SSS / T.T / G.G` | 2 |
| Woven rug | `RWR / WCW / RWR` | 6 |

## Optional furniture compatibility

The separate house cat feature uses `#portable_pocket_cabin:furniture_bedding` for soft places and `#portable_pocket_cabin:furniture_perches` for places to watch the room. These block tags include optional references to Macaw's Furniture couches, chaises, desks, counters, bookshelves and tables. Tag names were checked against [Macaw’s Furniture for Fabric 26.2](https://modrinth.com/mod/macaws-furniture/version/ptL25rVF). The integrated game test runs with Macaw’s Furniture absent. Testing with both mods installed is still pending. A missing reference is ignored. The tags do not change a third-party block's inventory, interactions or sitting behaviour.

To include another pack's sofa, add a data pack file at `data/portable_pocket_cabin/tags/block/furniture_bedding.json` with the following content, replacing the example ID.

```json
{
  "replace": false,
  "values": [
    { "id": "example:sofa", "required": false }
  ]
}
```

Add perches in `furniture_perches.json` in the same directory. To refer to a whole block tag, prefix its ID with `#`.

## Verification

Run the following separately in a graphical test environment. The client test stages a furnished room and checks mounting, dismounting and cleanup, including an occupied sofa that is removed.

```sh
./gradlew runGameTest
PPC_TEST_FURNITURE=1 ./gradlew runClientGameTest
```

Run `python3 scripts/build-cabin-furniture.py` to regenerate the block models, rotations and item model references.
