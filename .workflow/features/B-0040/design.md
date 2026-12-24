# B-0040 design: manual smelting room

Status: Implemented
Feature ID: B-0040

## Shape of the change

The smelting room follows the crafting and enchanting rooms. It has:
- `CabinSmeltingState(revealed, level)`;
- a `smelting_book`;
- `Target.smelting(1..3)` purchases;
- a `CabinSmelting` class for its geometry, stations and installation, with displacement receipts like the crafting room's.

`CabinSmeltingStation` adds the recipe panel and storage transfers to the vanilla furnace and blast furnace menus. It reuses the crafting room's panel on the client.

## Room

Coordinates are relative to the cabin centre, with `h = s / 2` (main room width `s`, rounded down) and `zc = -h - 14`:

| Part | Coordinates |
|---|---|
| Shell | x 2 to 10, y 0 to 4, z `zc - 4` to `zc + 4` |
| Floor, 7×7 | x 3 to 9, z `zc - 3` to `zc + 3` |
| Entrance, 1×2 | x 2, y 1 and 2, z `zc` |

- **Layout:** the room shares the north corridor's east wall and lines up with the enchanting room across the corridor.
- **Stations:** they stand at x 9, facing west, by z offset from `zc`:

| z offset | -3 | -2 | -1 | 0 | +1 | +2 | +3 |
|---|---|---|---|---|---|---|---|
| Station | blast (III) | furnace (I) | furnace (I) | blast (I) | furnace (II) | furnace (II) | blast (III) |

- **Installation, protection and recovery:** these follow the crafting room. The corridor is built if needed, the shell comes from the palette, displaced blocks drop through a journal, the stations are protected, and the room is paused while installing.

## Recipe panel

- **Opening:**
  - Using a supplied station in a deployed cabin, as a household member inside the room, opens the vanilla menu through its block entity.
  - The station is then registered in `CabinSmeltingStation.OPEN`.
  - The client panel (`CabinStationScreenMixin`) now also shows for `AbstractFurnaceMenu`.
- **Choices:**
  - The choices are the station's recipe type: smelting for a furnace, blasting for a blast furnace.
  - Each choice is titled by its result and marked available when an ordinary matching input is in storage, the inventory or the input slot.
  - The vanilla recipe book's placement on these menus is routed to the same fill.
- **Fill plan:**
  - **Input:** if the input slot holds another kind, it is displaced to the inventory, then storage, or the fill is refused. The slot then gets as many matching ordinary items as fit, up to a stack, from storage first.
  - **Fuel:** if the fuel slot is empty, it gets `ceil(count × cookTime / burnDuration)` of the ordinary fuel with the longest burn per item, capped at a stack, from storage first.
- **Commit:**
  - With storage installed, the plan commits through `CabinKitchenStorage.commit`, whose receipts now name any `ReceiptStation`: cooking stations as before, and furnaces through a mixin that stores `last_transfer` on the furnace block entity.
  - Without storage, the furnace and inventory are set directly, as a vanilla click would.
- **Output:** a shift-click on the output first runs vanilla's quick move, so experience and recipe unlocks work. Whatever stays in the slot then goes to storage through a receipt.

## Persistence

- `CabinUpgradeState` gains an optional `smelting` field.
- Furnaces gain an optional `last_transfer` UUID.
- Receipts live in the kitchen state's pending list. The kitchen and the smelting room share the recovery that settles them at start and on join.

## Verification

### GameTests

- Costs and levels, with the corridor and room committed once.
- Geometry: the floor inside the reservation, and no overlap with the enchanting or crafting rooms.
- The station layout per level.
- The fill plan:
  - storage first;
  - displacement;
  - longest-burning fuel;
  - named stacks skipped.

### Dedicated-server check

- Installing each level in a real pocket:
  - displaced blocks drop once;
  - stations are protected;
  - the room moves with the main room.
- A storage fill commits a receipt that a restart settles once.

### Client screenshots

- The room at level III.
- The furnace screen with its panel.
