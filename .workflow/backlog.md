# Backlog

Each item moves through these statuses:

- **Needs Direction:** the intended outcome is not settled. [Direction](direction.md) records the open question.
- **Ready for Shape:** direction is settled. Shape writes or completes the feature brief.
- **Ready for Design:** the brief is Ready. Design records technical decisions, in a feature design or ADRs.
- **Ready for Implementation:** the design is Ready. Implementation builds and tests it.

Implemented items leave the backlog. Their briefs and designs stay in [features](features/) as the record.

See the [automation and personal loadout review](automation.md) for the proposed room actions, safeguards and implementation order.

The [acceptance review](backlog-review.md) links each item to implementation and test evidence. Review labels describe current coverage independently of workflow status. Items marked for verification have a playable core and specific checks remaining.

## B-0006: House cat

- Status: Ready for Shape
- Review: [Verify current scope](backlog-review.md#b-0006-house-cat)
- Remaining: Interrupt adoption and release during saving and check that exactly one cat survives with the correct home. Verify long-running social behavior and animation timing on separate clients.
- Direction: [Direction](direction.md).
- Feature Brief: [House cat brief](features/B-0006/brief.md).
- Relationships: Uses household roles in B-0002.

## B-0007: Product knowledge and automation books

- Status: Ready for Shape
- Review: [Partial](backlog-review.md#b-0007-product-knowledge-and-automation-books)
- Remaining: Reconcile paid recipe learning with safe first-deposit templates and direct book unlocks with PDR-0012. Test unsafe variants, cabin isolation, retention after emptying and moving, and unpaid or unauthorized use.
- Direction: [Direction](direction.md).
- Feature Brief: [Product knowledge brief](features/B-0007/brief.md).
- Relationships: Uses B-0004 and B-0038. Used by B-0024 through B-0027 and B-0036 through B-0037.

## B-0011: Optional mod compatibility

- Status: Ready for Shape
- Review: [Partial](backlog-review.md#b-0011-optional-mod-compatibility)
- Remaining: Record supported versions and removal policies. Test vanilla, individual and combined mods, then removal and reload. Check saved materials, error messages and Tom’s Simple Storage isolation.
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
- Review: [Partial](backlog-review.md#b-0020-stable)
- Remaining: Settle whether the specified widths require clear space. Verify expansion preserves occupied stalls and player contents. Test permissions and restart during installation.
- Direction: [Direction](direction.md).
- Relationships: Uses B-0005.
- Feature Brief: [Stable brief](features/B-0020/brief.md).

## B-0021: Aquatic berth

- Status: Ready for Shape
- Review: [Verify current scope](backlog-review.md#b-0021-aquatic-berth)
- Remaining: Verify the reserved footprint against neighboring rooms, blocked construction and water containment. Exercise a tamed nautilus from housing through blocked and successful release.
- Direction: [Direction](direction.md).
- Relationships: Extends the stable in B-0020.
- Feature Brief: [Aquatic berth brief](features/B-0021/brief.md).

## B-0024: Bounded crafting jobs

- Status: Ready for Shape
- Review: [Partial](backlog-review.md#b-0024-bounded-crafting-jobs)
- Remaining: Support resident requests and complete selectable plans with net-gain checks. Reserve inputs and output space across steps, save the plan and pause reason, and refund unused inputs on cancellation.
- Direction: [Direction](direction.md).
- Feature Brief: [Crafting jobs brief](features/B-0024/brief.md).
- Relationships: Uses B-0004, B-0007, and B-0039. Used by B-0008, B-0025, B-0028, B-0036, B-0037, and B-0042.

## B-0026: Room automation

- Status: Ready for Shape
- Review: [Partial](backlog-review.md#b-0026-room-automation)
- Remaining: Show the actual reason each action pauses. Check independent harvest and replant controls, full storage and world drops. Verify owner permissions, packed inactivity and duplicate-free recovery.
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
- Review: [Verify current scope](backlog-review.md#b-0028-equipment-requisitions)
- Remaining: Test unauthorized orders, competing withdrawals and exactly one completion after packing and restart. Treat full material previews and advance reservations as later B-0024 work.
- Direction: [Direction](direction.md).
- Feature Brief: [Equipment requisitions brief](features/B-0028/brief.md).
- Relationships: Uses B-0008, B-0024, and B-0038.

## B-0029: Personal loadout progression

- Status: Ready for Shape
- Review: [Verify current scope](backlog-review.md#b-0029-personal-loadout-progression)
- Remaining: Verify interrupted transfers, former residents reclaiming deposits and no refresh on login, recovery, failed travel or internal moves. Multiple presets and minimum durability filters are optional extensions.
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
- Review: [Partial](backlog-review.md#b-0033-survival-balance)
- Remaining: Set progression targets and measure command-free acquisition, book rarity, attunement weights, capacities and production rates. Check that balance changes preserve purchases, jobs and refunds or reject incompatible changes safely. Include food benefits, seasoning and diet variety.
- Direction: [Direction](direction.md).
- Feature Brief: [Feature brief](features/B-0033/brief.md).
- Relationships: Applies to completed features. Used by B-0035.

## B-0034: Cabin presentation

- Status: Ready for Shape
- Review: [Partial](backlog-review.md#b-0034-cabin-presentation)
- Remaining: Audit controls, actionable failures, role visibility, models, textures, sounds and tooltips across screens. Verify window fallback transitions and identity after relocation.
- Direction: [Direction](direction.md).
- Feature Brief: [Feature brief](features/B-0034/brief.md).
- Relationships: Applies to completed features that players can use. Used by B-0035.

## B-0035: Release verification and documentation

- Status: Ready for Shape
- Review: [Partial](backlog-review.md#b-0035-release-verification-and-documentation)
- Remaining: Record fresh Survival, simultaneous multiplayer, repeated recovery, operator repair, invalid data and mod removal results. Review UI and sound manually. Publish tested versions, incompatibilities, migration limits and extension schemas. Check active food effects on relog, restart and death.
- Direction: [Direction](direction.md).
- Feature Brief: [Feature brief](features/B-0035/brief.md).
- Relationships: Uses completed features and B-0011, B-0033, and B-0034.

## B-0036: Local stock targets

- Status: Ready for Shape
- Review: [Partial](backlog-review.md#b-0036-local-stock-targets)
- Remaining: Stop on ambiguous plans and explain the choice. Show complete plans and work history. Preserve B-0024 reservations through target edits. Test role visibility, blocked recovery, packing and restart.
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
- Review: [Verify current scope](backlog-review.md#b-0042-smelting-jobs)
- Remaining: Verify XP, manual output removal, full storage, cancellation mid-burn and interrupted packing and redeployment. Settle catch-up limits and B-0007 purchase rules.
- Direction: [Manual production rooms](direction.md#manual-production-rooms).
- Relationships: Uses B-0004, B-0007, B-0024, and B-0040.
