# Automation and personal loadouts

## Current implementation

See the [player guide](../README.md#personal-entry-loadouts) for the controls and [room job examples](../README.md#room-automation). The first implementation covers all currently installed production rooms. Personal equipment plans, the most recent deposits, unlocks, reserves, furnace fuel credit and job progress are saved with each cabin’s storage. Older saves default to disabled automation.

## Entry loadouts · B-0029

Once the owner installs a Loadout Book and central storage, each household member can [edit a personal inventory layout](features/B-0029/brief.md). Each deposited stack sets its target and stays in the editor. Ignored positions take no part in refresh. The cabin draws from carried items first, then available storage. Excess items go into storage. The player can find the latest automatic deposits through **Just removed**.

Entry runs once after successful exterior or lounge travel. It skips visitors, internal movement, joins, recovery and pending transfers. A storage receipt records the new inventory until the player save is confirmed. Removing a resident disables refresh and preserves paid items for personal reclamation.

## Room jobs today

The [control panel](../screenshots/cabin/automation/cabin-automation-stock.png) uses the same server menu from central storage and room shortcuts. For crafting, smelting and each of the three garden actions, a book reveals the action and the owner activates it after buying the room. Earlier grants remain active. Plain player deposits teach the cabin a product type for storage settings independently of production. A personally made product and a confirmed payment of finished samples unlock each supported crafting or furnace recipe. The cabin saves recipe preferences, per-type locks, reserves and minimum/maximum targets. [Kitchen controls](../README.md#kitchen-and-butchery-automation) hold refundable ten-product deposits and manage processing by species. [Gear controls](../README.md#enchanting-and-automatic-repairs) cover enchanting templates and independent per-slot repairs.

On-demand dependencies inherit the requesting order's priority. The planner limits each search to eight levels and 32 recipe visits. It rejects repeated products and checks overlapping inputs with the manual kitchen's allocation algorithm. A chain of up to 128 operations can move between crafting tables, furnaces and blast furnaces. Restocks reserve one final batch at a time. The planner simulates ingredient and fuel use, remaining heat and returned containers. It reserves enough slots to release the largest intermediate inventory. Other players and entry transfers can spend only unreserved stock.

Table-only orders refund the original ingredients on cancellation. Mixed orders save the actual items held after each step. A load belongs to its physical furnace from handoff until collection. Cancellation leaves it there and releases the rest of the order. If a player takes the output, the planner ends the order without replacing that output. Residents may preview and submit immediately reservable crafting orders by command. Tied intermediate choices pause restocking until the owner sets a preference or disables a competing recipe. Automatic furnaces use real slots, linked to the active order by a saved batch identifier.

Jobs record the current recipe step and elapsed ticks. The scheduler saves a shared game-time cursor and advances at most 32 one-second slices per check after redeployment. Blocked time cannot accumulate for future use. Garden jobs require live mature plants and use world drops.

## Longer-term design

These drafts include potential extensions beyond the current owner-operated panel, including wider resident requests, selectable alternatives, reservations across room boundaries, automatic upgrade funding and cross-cabin jobs.

## What each room should do

| Room | Proposed action and limits | Prerequisite |
| --- | --- | --- |
| Main room and storage | Refresh personal loadouts. Maintain owner-selected stock levels from local jobs, counting pending outputs. Fill a selected upgrade fund only up to the remaining cost, never auto-install. | B-0029 first, then B-0036 and B-0037 |
| Crafting | Batch a known recipe with a selected chain of intermediates. Show work, returns and by-products before committing. | B-0007 and [B-0024](features/B-0024/brief.md) |
| Smelting | Process a known material with a valid furnace or blast recipe. Charge the corresponding fuel and burn time, account for containers, and avoid competing with manually filled furnaces. | B-0040 exists. B-0042 carries burn credit between jobs and awards no XP. |
| Kitchen | Hold ten retrievable samples for each active recipe. Require the right installed stations, ingredients, heat, time, seasoning and containers. Pause on missing equipment. Keep growing, slaughter and butchery separate from meal jobs. | [B-0025](features/B-0025/brief.md) and B-0041 |
| Enchanting | Produce equipment from owner templates using compatible known enchantments. Check room caps. Charge lapis and amethyst. Entry repairs are separately unlocked. | [B-0028](features/B-0028/brief.md) and B-0008 |
| Greenhouse | Purchase harvest and replant separately. Pick ripe crops using each plant's normal behavior. Replant using available seeds and the right soil. | [B-0026](features/B-0026/brief.md) and B-0019 |
| Arboretum | Fell mature trees in the managed grove, leaving builds and wild woodlands untouched. Use existing retained saplings. Consider fruit picking as a separate action. | B-0026 and B-0023 |
| Potion room | Hold three matching potions for each active vanilla variant. Brew in installed stands with bottles, fuel and ingredients. | [B-0043](features/B-0043/brief.md) and [B-0025](features/B-0025/brief.md) |
| Livestock | Separate feeding, collecting products and explicitly enabled surplus slaughter. Enforce species limits and minimum breeding stock. | [Livestock and greenhouse bees](../README.md#livestock-and-greenhouse-bees) |
| Stable and aquatic berth | Propose care only, such as feeding a housed animal when needed. Preserve identity, owner and equipment. Never release, breed or slaughter mounts automatically. | B-0020 and B-0021 need animal profiles and care rules. |
| Shared lounge and mailbox | Route approved requests and surplus through limited deliveries. Keep storage private and receiving owner-only. Bound deliveries by capacity, permission and per-rule limits. | B-0009, B-0003 and B-0031 before B-0032 |

## Shared production rules and rollout

1. **Books and ownership.** Follow [household roles](decisions/pdr/0009-use-fixed-household-roles.md) and [book installation](decisions/pdr/0012-books-reveal-upgrades-before-purchase.md). The owner buys and toggles each capability independently. Owners and residents can request ordinary jobs. Restrict requisitions, targets, reserves and funding plans to the owner. Never share learned products, enchantments or permissions across cabins. Only sell books for implemented capabilities.
2. **Build one complete crafting path.** Learn an approved item variant through personal production and a confirmed sample payment under [B-0007](features/B-0007/brief.md). Keep product knowledge distinct from possession and recipe permissions. Bound recipe depth, operations and output. Reject cycles and resource gain loops. Show alternative plans, then revalidate the selected recipe, role and availability at commit.
3. **Prove recovery before expanding.** Save the plan, input escrow, output and refund capacity, progress, pause reason and operation ID together in cabin state. Preserve these across every upgrade-state copy and load older saves with empty defaults. All storage writers must respect holds. Commit a completed batch once. Cancel by returning unused inputs and accounting for finished intermediates. Test simultaneous requests, packing, changed recipes, revoked access, output saturation and crashes on either side of commit.
4. **Add room actions and jobs.** Separate reserved production from player-operated station inventories. Physical actions require loaded, validated fixtures. Apply the [station receipt](decisions/adr/0012-confirm-storage-transfers-with-station-receipts.md) model when changing world and registry data together. Use bounded server game time, never wall time or forced chunk loads. Empty packed cabins cannot run placed blocks. Preserve existing greenhouse, grove and [time-station](decisions/adr/0013-catch-up-time-stations-from-saved-game-time.md) catch-up without double counting. Retest unattended catch-up when adding new station types.
5. **Add demand triggers last.** Stock targets and upgrade plans reuse proven jobs. Never simultaneously reserve the same shortfall twice. Keep optional kiln and charcoal profiles separate. B-0027 coal production remains undecided. Add cross-cabin delivery only after manual mail and resource permissions survive restarts.

**Decisions before implementation.** Set future tier costs and work rates. Define how stations are shared and how job cancellation accounts for partially consumed fuel and intermediates. Test on a real multiplayer server before claiming release readiness.
