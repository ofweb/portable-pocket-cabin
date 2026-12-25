# Personal entry loadouts

Status: First playable version
Feature ID: B-0029

## Goal

Owners and residents choose a complete personal inventory layout for each cabin. Returning through the front door or a connected lounge door stores extra items, restocks missing stacks from central storage and equips gear.

## Controls

- The owner installs a Loadout Book once per cabin through the Books tab. The editor and entry refresh require the book and central storage.
- Deposits in the upper grid are the personal cost. The player supplies one real stack of the desired size per target. The lower grid previews the inventory after saving. Taking a deposit back removes its target.
- Ignore marks an empty upper position. A marked slot never supplies or receives items during refresh, including hotbar, armor and offhand slots.
- Save and use commits the transfers and activates the layout. Pause commits with refresh disabled. Reset and closing without saving discard edits.
- A personal **Just removed** filter shows the types deposited on the latest entry that stored anything. It uses live storage counts and ordinary withdrawal rights.

## Entry and recovery

- Match existing carried items first. Match components exactly except for durability. Keep armor that cannot be removed. Respect automatic withdrawal reserves.
- Move excess items into storage, including items in unmarked slots with no target. If available stock falls short, fill what is available. If all extra items cannot fit, leave the entire inventory and storage untouched.
- Do not trigger on login, recovery, failed travel, or internal room changes. Guests have no loadout access. Revoking residency disables refresh and clears history. Former residents can reclaim their deposits with `/cabin auto reclaim`.
- Save storage and the resulting inventory together in a custody receipt. Confirm the player save before clearing it. Preserve templates, gear and deposit identities across restart.

## Follow-up

Multiple saved layouts and minimum durability filters are potential extensions. Automatic production of missing items is separate.

## Related records

- [Loadout direction](../../direction.md#loadouts).
- [Central storage brief](../B-0004/brief.md).
- [Cabin books](../B-0038/brief.md).
- [Book installation rules](../../decisions/pdr/0012-books-reveal-upgrades-before-purchase.md).
- [Household roles](../../decisions/pdr/0009-use-fixed-household-roles.md).
