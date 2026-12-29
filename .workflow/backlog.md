# Backlog

Each item moves through these statuses:

- **Needs Direction:** the intended outcome is not settled. [Direction](direction.md) records the open question.
- **Ready for Shape:** direction is settled. Shape writes or completes the feature brief.
- **Ready for Design:** the brief is Ready. Design records technical decisions, in a feature design or ADRs.
- **Ready for Implementation:** the design is Ready. Implementation builds and tests it.

Implemented items leave the backlog. Their briefs and designs stay in [features](features/) as the record.

See the [automation and personal loadout review](automation.md) for the proposed room actions, safeguards and implementation order.

The [original audit](backlog-review.md) records the starting point. Each entry below separates subsequent changes from outstanding work. See the [release checks](../docs/release-checks.md) for the manual test plan.

## B-0006: House cat

- Status: Ready for Shape
- Review: [Original audit](backlog-review.md#b-0006-house-cat)
- Implemented: Recovery handles stale home records and alternate landings. The dedicated restart check covers interrupted adoption, release and care history.
- Remaining: Observe long visits and animation timing from independent clients.
- Direction: [Direction](direction.md).
- Feature Brief: [House cat brief](features/B-0006/brief.md).
- Relationships: Uses household roles in B-0002.

## B-0007: Product knowledge and automation books

- Status: Ready for Shape
- Review: [Original audit](backlog-review.md#b-0007-product-knowledge-and-automation-books)
- Implemented: Plain player deposits retain product IDs. Five books now require owner activation after room purchase. Old grants remain active.
- Remaining: Decide on separately priced upgrades and safe variant profiles beyond plain vanilla and cabin items.
- Direction: [Direction](direction.md).
- Feature Brief: [Product knowledge brief](features/B-0007/brief.md).
- Relationships: Uses B-0004 and B-0038. Used by B-0024 through B-0027 and B-0036 through B-0037.

## B-0011: Optional mod compatibility

- Status: Ready for Shape
- Review: [Original audit](backlog-review.md#b-0011-optional-mod-compatibility)
- Implemented: Missing optional registry entries are isolated. Deployment checks saved profiles before preview and commit.
- Remaining: The [provider matrix](../docs/optional-compatibility.md) records startup, combined restart and removal results. Test modded palettes, crops and external storage isolation on real save copies before claiming gameplay compatibility.
- Direction: [Direction](direction.md).
- Feature Brief: [Feature brief](features/B-0011/brief.md).
- Relationships: Applies to optional mod features. Used by B-0035.

## B-0012: Palette renovation

- Status: Needs Direction
- Review: [Needs a decision](backlog-review.md#b-0012-palette-renovation)
- Remaining: Decide whether owners may replace saved woods and how to handle partly funded upgrades. If approved, test payment, ownership, block replacement and persistence through relocation.
- Direction: [Open question](direction.md#cabin-palette-changes).

## B-0013: Emergency fire packing

- Status: Needs Direction
- Review: [Needs a decision](backlog-review.md#b-0013-emergency-fire-packing)
- Remaining: Decide which fires, if any, trigger packing and what happens without a safe exit. If approved, cover occupied cabins, blocked exits and repeated triggers.
- Direction: [Open question](direction.md#automatic-packing-during-a-fire).

## B-0014: More cabin styles

- Status: Needs Direction
- Review: [Needs a decision](backlog-review.md#b-0014-more-cabin-styles)
- Remaining: Decide which exterior and room designs preserve cabin identity and whether existing cabins can switch. If approved, test placement, packing, persistence and room compatibility.
- Direction: [Open question](direction.md#more-cabin-styles).

## B-0015: Cabin names and maps

- Status: Needs Direction
- Review: [Needs a decision](backlog-review.md#b-0015-cabin-names-and-maps)
- Remaining: Decide who may name a cabin and see its location. If approved, test permissions, name persistence, marker removal on packing and relocation on deployment.
- Direction: [Open question](direction.md#cabin-names-and-maps).

## B-0016: Cabin sleep and exterior night

- Status: Needs Direction
- Review: [Needs a decision](backlog-review.md#b-0016-cabin-sleep-and-exterior-night)
- Remaining: Check vanilla behavior and decide whether cabin sleepers count toward the deployed world’s sleep threshold. Cover mixed groups, interrupted sleep, packing and different dimensions.
- Direction: [Open question](direction.md#cabin-sleep-and-exterior-night).

## B-0018: Wider material support

- Status: Needs Direction
- Review: [Needs a decision](backlog-review.md#b-0018-wider-material-support)
- Remaining: Choose additional materials and compatible versions, including whether Alex’s Mobs Continued qualifies. Verify installed profiles and preserve partly funded upgrades when mods change.
- Direction: [Open question](direction.md#more-modded-materials).

## B-0020: Stable

- Status: Ready for Shape
- Review: [Original audit](backlog-review.md#b-0020-stable)
- Implemented: Expansion checks the old wall and preserves existing stalls. New main stalls and aisles have clear floors. Recovery repairs interrupted seams.
- Remaining: Test simultaneous expansion attempts and a process interruption while adding a stall with a live mount.
- Direction: [Direction](direction.md).
- Relationships: Uses B-0005.
- Feature Brief: [Stable brief](features/B-0020/brief.md).

## B-0021: Aquatic berth

- Status: Ready for Shape
- Review: [Original audit](backlog-review.md#b-0021-aquatic-berth)
- Implemented: The entire nautilus must fit in water. The client test covers blocked construction, pool boundaries, storage, failed release and successful retrieval.
- Remaining: Check the berth alongside every neighboring room at maximum expansion and repeat after redeployment.
- Direction: [Direction](direction.md).
- Relationships: Extends the stable in B-0020.
- Feature Brief: [Aquatic berth brief](features/B-0021/brief.md).

## B-0024: Bounded crafting jobs

- Status: Ready for Shape
- Review: [Original audit](backlog-review.md#b-0024-bounded-crafting-jobs)
- Implemented: Crafting, smelting and blasting share a saved route, reserved ingredients and fuel, and storage for intermediate and final items. Cancellation releases remaining items and leaves physical loads in their furnace. Owners and residents can preview and request eligible work by command.
- Remaining: Expose selectable alternative plans, define work rates by tier and persist pause details. Check resource gains across alternative chains.
- Direction: [Direction](direction.md).
- Feature Brief: [Crafting jobs brief](features/B-0024/brief.md).
- Relationships: Uses B-0004, B-0007, and B-0039. Used by B-0008, B-0025, B-0028, B-0036, B-0037, and B-0042.

## B-0026: Room automation

- Status: Ready for Shape
- Review: [Original audit](backlog-review.md#b-0026-room-automation)
- Implemented: Garden and livestock controls explain blockers. Packed gardens stay idle and automated slaughter requires a kitchen.
- Remaining: Verify role changes and packed catch-up across a live restart. Decide how world drops should count toward output limits.
- Direction: [Direction](direction.md).
- Feature Brief: [Room automation brief](features/B-0026/brief.md).
- Relationships: Uses B-0007, B-0024, and room features B-0019, B-0022, or B-0023.

## B-0027: Optional production profiles

- Status: Ready for Shape
- Review: [Planned](backlog-review.md#b-0027-optional-production-profiles)
- Remaining: Define supported wood, tiers and mod versions for kiln and charcoal jobs. Decide whether to include coal. Add reservations, work costs and failure messages. Test recovery, packed limits and profile removal in isolation.
- Direction: [Direction](direction.md).
- Feature Brief: [Optional production brief](features/B-0027/brief.md).
- Relationships: Uses B-0025. Optional mods must have integration profiles.

## B-0028: Equipment requisitions

- Status: Ready for Shape
- Review: [Original audit](backlog-review.md#b-0028-equipment-requisitions)
- Implemented: Equipment orders recheck the owner, active template and station. Tests cover competing withdrawals, packing, reload and single payment.
- Remaining: Verify live server interruption. Extend full previews and advance reservations to equipment after B-0024.
- Direction: [Direction](direction.md).
- Feature Brief: [Equipment requisitions brief](features/B-0028/brief.md).
- Relationships: Uses B-0008, B-0024, and B-0038.

## B-0029: Personal loadout progression

- Status: Ready for Shape
- Review: [Original audit](backlog-review.md#b-0029-personal-loadout-progression)
- Implemented: Stale commits are rejected. Saving retires only the matching receipt. Tests cover interrupted transfers and partial refunds after revocation.
- Remaining: Check excluded travel paths on live login and internal movement. Additional layouts and minimum durability filters remain optional.
- Direction: [Loadouts](direction.md#loadouts).
- Feature Brief: [Personal loadouts brief](features/B-0029/brief.md).
- Relationships: Uses B-0004 and B-0038. Independent of B-0028 and production rooms.

## B-0030: Safe packed cabin access

- Status: Needs Direction
- Review: [Needs a decision](backlog-review.md#b-0030-safe-packed-cabin-access)
- Remaining: Decide vacancy catch-up limits and safe exit rules. Cover permitted routes, owner-only interior packing, concurrent loss of the last exits, failed kit delivery, revoked access and interrupted travel.
- Direction: [Progress after vacancy](direction.md#progress-after-an-empty-cabin-becomes-occupied).
- Feature Brief: [Feature brief](features/B-0030/brief.md).
- Relationships: Uses B-0009 and the [portable-home decision](decisions/pdr/0001-preserve-the-portable-home.md).

## B-0031: Resource requests and surplus

- Status: Ready for Shape
- Review: [Planned](backlog-review.md#b-0031-resource-requests-and-surplus)
- Remaining: Add owner confirmation, protected restocks, atomic transfers between independent stores, source records and role-based status. Test competing withdrawals, revoked rights, full destinations, item data and exactly-once recovery.
- Direction: [Direction](direction.md).
- Feature Brief: [Feature brief](features/B-0031/brief.md).
- Relationships: Uses B-0009 and B-0024. Used by B-0032.

## B-0032: Mailbox automation

- Status: Ready for Shape
- Review: [Planned](backlog-review.md#b-0032-mailbox-automation)
- Remaining: Build on B-0031 with owner rules for item, amount, destination and limit. Set costs and timing. Test reserves, access changes, capacity, failure messages and recovery without lost or duplicated items.
- Direction: [Direction](direction.md).
- Feature Brief: [Feature brief](features/B-0032/brief.md).
- Relationships: Uses B-0003 and B-0031.

## B-0033: Survival balance

- Status: Ready for Shape
- Review: [Original audit](backlog-review.md#b-0033-survival-balance)
- Implemented: The [cost baseline](../docs/survival-balance.md) covers expansion, storage, price changes and attunement sampling.
- Remaining: Time a command-free playthrough. Measure book rarity, room production, food effects and diet variety. Check saved purchases, refunds and active jobs after price changes.
- Direction: [Direction](direction.md).
- Feature Brief: [Feature brief](features/B-0033/brief.md).
- Relationships: Applies to completed features. Used by B-0035.

## B-0034: Cabin presentation

- Status: Ready for Shape
- Review: [Original audit](backlog-review.md#b-0034-cabin-presentation)
- Implemented: Window fallback tracks location, layout and generation. Obstruction messages identify the fix. Only owners see reversal previews.
- Remaining: Review controls, models, textures, sounds and tooltips across all screens. Check window transitions with two clients.
- Direction: [Direction](direction.md).
- Feature Brief: [Feature brief](features/B-0034/brief.md).
- Relationships: Applies to completed features that players can use. Used by B-0035.

## B-0035: Release verification and documentation

- Status: Ready for Shape
- Review: [Original audit](backlog-review.md#b-0035-release-verification-and-documentation)
- Implemented: The [release checklist](../docs/release-checks.md) records save limits, datapack contracts and test procedures. Invalid progression prices fail before use.
- Remaining: Record command-free Survival, simultaneous multiplayer, operator recovery, food timers across server restart, provider-specific gameplay and manual display and sound results.
- Direction: [Direction](direction.md).
- Feature Brief: [Feature brief](features/B-0035/brief.md).
- Relationships: Uses completed features and B-0011, B-0033, and B-0034.

## B-0036: Local stock targets

- Status: Ready for Shape
- Review: [Original audit](backlog-review.md#b-0036-local-stock-targets)
- Implemented: Ambiguous stock plans pause. Preferences resolve ingredient ties. Stock orders reserve one mixed crafting and furnace batch at a time. Saved batch counts and active reservations appear in automation status.
- Remaining: Add explicit selection between recipes producing the same intermediate, previews for other station types and a detailed work history.
- Direction: [Direction](direction.md).
- Feature Brief: [Stock targets brief](features/B-0036/brief.md).
- Relationships: Uses B-0024.

## B-0037: Upgrade funding plans

- Status: Ready for Shape
- Review: [Planned](backlog-review.md#b-0037-upgrade-funding-plans)
- Remaining: Use B-0024 to preview alternatives, reserve inputs and fund only the outstanding amount after owner confirmation. Test concurrent contributions, changed costs, cancellation and restart without duplicate funding or automatic installation.
- Direction: [Direction](direction.md).
- Feature Brief: [Upgrade funding plan brief](features/B-0037/brief.md).
- Relationships: Uses B-0024 and upgrade funds.

## B-0042: Smelting jobs

- Status: Ready for Shape
- Review: [Original audit](backlog-review.md#b-0042-smelting-jobs)
- Implemented: Cancellation detaches the batch and stops automatic restocking. Tests cover XP, spent fuel and manual recovery.
- Remaining: Exercise interruption while packing and redeploying a burning furnace. Confirm catch-up limits and any extra upgrade costs.
- Direction: [Manual production rooms](direction.md#manual-production-rooms).
- Relationships: Uses B-0004, B-0007, B-0024, and B-0040.
