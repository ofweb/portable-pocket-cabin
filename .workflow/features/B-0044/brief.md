# Players buy cabin books from book vendors

Status: Implemented
Feature ID: B-0044

## Goal

Give players a survival source of cabin books through village book vendors and bookstalls.

## Stories and acceptance

### S1: Find a book vendor

Story: A player finds a book vendor in a village or creates one with a bookstall.

Acceptance:

- Each newly generated village rolls once. Subject to safe terrain and space, 30% get a one-vendor outdoor stall and 10% a two-vendor bookshop. Players can also craft and place individual bookstalls.
- A bookstall is a villager job block. Villagers without jobs can claim open bookstalls under normal job rules.

### S2: Buy a cabin book

Story: A player trades with a book vendor for a cabin book.

Acceptance:

- A book vendor offers one cabin book, selected randomly when its trade screen first opens. The offer is saved and shared by all players and cabins.
- The vendor keeps its book type. Restocking adds copies without selecting a different type. Multiple vendors can select the same type.
- Each book type has higher selection rates in some villager biomes. The villager's biome sets the rate at selection; moving the villager or bookstall does not change it.
- A 60% roll selects from preferred titles and 40% from the remaining titles. Desert villagers favor enchanting and smelting. Savanna villagers favor kitchen and loadout books. All villager biomes can select all eight available titles.
- Other vendors and the player's cabin do not affect selection.
- Purchasing a book does not change cabin state. Players can give or trade books to other players.

### S3: Order a missing title

- An expert vendor serves the nearby bookstall and takes a premium order prepaid in ordinary emeralds. A master reduces the price and the three-day delay to two days.
- Each player can have one uncollected order per vendor. The order and payment share the player save. The deadline uses server ticks across village unloading and restarts.
- Any bookstall can deliver the earliest ready order, including after the vendor dies. The paper receipt is informational. A full inventory preserves a paid order. Only the buyer can collect, only once.

## Scope

The [Survival guide](../../../README.md#finding-cabin-books-in-survival) lists craft ingredients, stock and order prices. Installing purchased books follows B-0038.

## Non-goals

Book installation, upgrade effects, costs, and purchase steps belong to B-0038 and the features that own each book.

## Related records

- [Cabin books](../B-0038/brief.md).
- [Book vendor](../../context.md#book-vendor).
- [Bookstall](../../context.md#bookstall).
- [Cabin book](../../context.md#cabin-book).
- [Books reveal upgrades decision](../../decisions/pdr/0012-books-reveal-upgrades-before-purchase.md).
- [Direction](../../direction.md).
