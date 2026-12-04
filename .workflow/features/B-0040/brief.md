# The cabin has a manual smelting room

Status: Implemented
Feature ID: B-0040

## Goal

Give the household a dedicated smelting room that works before storage or automation, and uses installed central storage without another upgrade.

## Stories and acceptance

### S1: Add the smelting room

Story: An owner installs the smelting room book and purchases the room.

Acceptance:

- **Book:** the room has its own book, which reveals its three levels under B-0038. Each level requires the previous one, and only the next purchase shows.
- **Placement:** it branches east from the north corridor, opposite the enchanting room. Its usable floor stays 7×7, with three blocks of clear height, through all levels.
- **Stations:** it supplies vanilla furnaces and blast furnaces along its east wall, facing into the room.
  - Level I: two furnaces and a blast furnace.
  - Level II: two more furnaces.
  - Level III: two more blast furnaces.
  - In all, four furnaces and three blast furnaces.
- **Protection:** the supplied stations are protected. Food preparation belongs to the kitchen, so the room has no smoker.
- **Displaced blocks:** installing a station removes player blocks only from that station's space. Displaced blocks and their contents drop into the room. A failed installation changes nothing, and recovery cannot drop items or install a station twice.
- **Rooms:** installation, traversal, permissions and persistence follow B-0005. The main room must be 5×5.

| Purchase | Materials |
|---|---|
| I: smelting room | 2 furnaces, 1 blast furnace, 16 wall logs, 8 iron ingots, 4 amethyst blocks |
| II: more furnaces | 2 furnaces, 8 copper ingots, 4 amethyst blocks |
| III: more blast furnaces | 2 blast furnaces, 16 copper ingots, 8 smooth stone, 4 amethyst blocks |

Wall logs match the saved wall wood.

### S2: Smelt manually

Story: An owner or resident smelts in the room, with or without central storage.

Acceptance:

- **Without storage or automation:** the stations work like vanilla furnaces. Guests cannot use them.
- **Recipe panel:** each station gets a panel beside its screen, listing the recipes it can make: smelting for a furnace, blasting for a blast furnace. Recipes whose input is available are marked.
- **Choosing a recipe:**
  - It fills the input with as much of that input as fits, up to a stack, from installed storage first, then the inventory.
  - Input of another kind already in the slot moves to the inventory first, then storage. If it cannot fit, nothing moves.
  - If the fuel slot is empty, it is filled with enough of one fuel for the batch. The fuel is the one that burns longest per item, from storage first.
  - Named and customised stacks are never filled automatically.
- **Output:** shift-clicking the output moves it to the inventory as usual. With storage installed, what does not fit goes into storage. Experience comes as in vanilla.
- **Storage:** installed storage needs no other connection upgrade.
- **Safety:** every transfer rechecks the cabin, the player's role, the station and the quantities. An interrupted transfer that touches storage completes once or changes nothing, using the kitchen's receipts (ADR-0012).
- **Automation:** requires its separate book and purchase (B-0042, B-0007).

## Scope

The room, its three levels, the supplied stations, the recipe panel, and optional use of installed central storage.

## Non-goals

Automated smelting jobs (B-0042). Cooking and smokers (B-0041, B-0045). Kiln and charcoal profiles (B-0027).

## Related records

- [Room purchase and traversal](../B-0005/brief.md).
- [Cabin books](../B-0038/brief.md).
- [Central storage](../B-0004/brief.md).
- [Crafting room](../B-0039/brief.md).
- [Kitchen receipts](../../decisions/adr/0012-confirm-storage-transfers-with-station-receipts.md).
- [Smelting jobs](../../backlog.md#b-0042-smelting-jobs).
- [Manual production rooms](../../direction.md#manual-production-rooms).

## Open questions and assumptions

None. Station counts, levels, the storage panel and vanilla blocks were agreed on 2026-12-04.
