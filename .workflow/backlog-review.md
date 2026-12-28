# Portable Pocket Cabin · Backlog review

Reviewed [master at 795be25](https://github.com/ofweb/portable-pocket-cabin/commit/795be250d6e5be25aacf67a97db38c7d646d6421) against the [backlog](backlog.md), [direction](direction.md), [automation review](automation.md) and linked briefs. Each feature received a separate source and test review. No tests were run for this audit. Coverage describes assertions found in the repository. A missing test means the review did not find one.

## Findings

| Assessment | Count | Features |
| --- | ---: | --- |
| Implemented | 1 | Food benefits, including seasoning |
| Verify current scope | 5 | House cat, aquatic berth, equipment, loadouts, smelting |
| Partial | 9 | Product knowledge, compatibility, stable, crafting, room automation, balance, presentation, release checks, stock targets |
| Planned | 4 | Production profiles, resource requests, mailbox automation, upgrade funding |
| Needs a decision | 7 | Renovation, emergency packing, styles, names and maps, sleep, materials, packed access |

The [active backlog](backlog.md) retains 25 items. Its workflow status tracks the next planning step. The assessment here describes implementation and evidence. Current scope takes precedence where a brief explicitly replaces an earlier draft. B-0042 and B-0051 have no standalone brief at this revision, so the review uses their backlog goals and linked design notes.

## Recommended order

1. Check stable expansion with player contents before changing layout. The builder writes the whole wing. Exercise interrupted transfers and packing in the same recovery test pass.
2. Resolve how cabins learn products and buy capabilities (B-0007). Define when jobs reserve inputs and output space (B-0024). Stock targets and upgrade funding both depend on that decision.
3. Prove a single owner-confirmed transfer between cabins (B-0031) before scheduling mailbox deliveries (B-0032).
4. Record Survival, compatibility and multiplayer results for the release. Keep proposed extensions separate from failures of existing behavior.

## B-0006: House cat

**Verify current scope** · [House cat brief](features/B-0006/brief.md).

[`HouseCats`](../src/main/java/dev/portablepocketcabin/HouseCats.java), [`CatGroveVisit`](../src/main/java/dev/portablepocketcabin/CatGroveVisit.java), [`CatVisits`](../src/main/java/dev/portablepocketcabin/CatVisits.java) and [`CatBedtime`](../src/main/java/dev/portablepocketcabin/CatBedtime.java) cover the current scope, including grove recall, visits, sleep and gifts. The brief supersedes its earlier room restrictions.

**Test coverage** — [`HouseCatGameTest`](../src/gametest/java/dev/portablepocketcabin/HouseCatGameTest.java) checks identity and duplicate rejection. [`HouseCatClientTest`](../src/gametest/java/dev/portablepocketcabin/HouseCatClientTest.java), [`CatGroveClientTest`](../src/gametest/java/dev/portablepocketcabin/CatGroveClientTest.java) and [`CatBedtimeTest`](../src/gametest/java/dev/portablepocketcabin/CatBedtimeTest.java) exercise release, blocked recall and sleep. [`CatVisitStartupCheck`](../src/main/java/dev/portablepocketcabin/CatVisitStartupCheck.java) checks a controlled restart.

**Next** — Interrupt adoption and release during saving and check that exactly one cat survives with the correct home. Verify long-running social behavior and animation timing on separate clients.

## B-0007: Product knowledge and automation books

**Partial** · [Product knowledge brief](features/B-0007/brief.md).

S1 differs from the draft. [`CabinStorageState.deposit`](../src/main/java/dev/portablepocketcabin/CabinStorageState.java) does not teach a template. [`ProductionRecipe.learn`](../src/main/java/dev/portablepocketcabin/ProductionRecipe.java) uses crafting history and samples. For S2, [`CabinBookItem.reveal`](../src/main/java/dev/portablepocketcabin/CabinBookItem.java) enables several actions immediately. Gear has a separate purchase.

**Test coverage** — [`GearGameTest.distinctBooksAndSeparateUpgrades`](../src/gametest/java/dev/portablepocketcabin/GearGameTest.java) and [`PortablePocketCabinClientGameTest.captureBooks`](../src/gametest/java/dev/portablepocketcabin/PortablePocketCabinClientGameTest.java) cover purchases and duplicates. [`CabinAutomationGameTest`](../src/gametest/java/dev/portablepocketcabin/CabinAutomationGameTest.java) checks persistence.

**Next** — Reconcile paid recipe learning with safe first-deposit templates and direct book unlocks with PDR-0012. Test unsafe variants, cabin isolation, retention after emptying and moving, and unpaid or unauthorized use.

## B-0011: Optional mod compatibility

**Partial** · [Feature brief](features/B-0011/brief.md).

[`CabinMaterialProfiles`](../src/main/java/dev/portablepocketcabin/CabinMaterialProfiles.java) gates Biomes O’ Plenty wood and doors. [`CabinIngredientFallbacks`](../src/main/java/dev/portablepocketcabin/CabinIngredientFallbacks.java) supplies substitutes. [`CabinGreenhouseGrowth`](../src/main/java/dev/portablepocketcabin/CabinGreenhouseGrowth.java) handles four Farmer’s Delight crops. Fruits Delight and Alex’s Mobs Continued still need compatible versions and profile evidence.

**Test coverage** — [`PortablePocketCabinGameTest`](../src/gametest/java/dev/portablepocketcabin/PortablePocketCabinGameTest.java) checks profiles and attunement. [`CabinGreenhouseGameTest.sizesPatternsCostsAndLegacyState`](../src/gametest/java/dev/portablepocketcabin/CabinGreenhouseGameTest.java) covers a fallback. These checks do not establish mod compatibility.

**Next** — Record supported versions and removal policies. Test vanilla, individual and combined mods, then removal and reload. Check saved materials, error messages and Tom’s Simple Storage isolation.

## B-0012: Palette renovation

**Needs a decision** · [Open question](direction.md#cabin-palette-changes).

[`CabinRecord`](../src/main/java/dev/portablepocketcabin/CabinRecord.java) saves the original palette and [`CabinPlacement`](../src/main/java/dev/portablepocketcabin/CabinPlacement.java) rejects mismatched kits. No renovation action found.

**Test coverage** — [`PortablePocketCabinGameTest.expansionCostsFollowSavedPaletteAcrossWorldsAndReload`](../src/gametest/java/dev/portablepocketcabin/PortablePocketCabinGameTest.java) covers existing prices and persistence. No replacement test found.

**Next** — Decide whether owners may replace saved woods and how to handle partly funded upgrades. If approved, test payment, ownership, block replacement and persistence through relocation.

## B-0013: Emergency fire packing

**Needs a decision** · [Open question](direction.md#automatic-packing-during-a-fire).

[`FireBlockMixin`](../src/main/java/dev/portablepocketcabin/mixin/FireBlockMixin.java) protects blocks. [`CabinPacking.useController`](../src/main/java/dev/portablepocketcabin/CabinPacking.java) checks evacuation and warns occupants during manual packing. No automatic fire trigger found.

**Test coverage** — [`PortablePocketCabinGameTest`](../src/gametest/java/dev/portablepocketcabin/PortablePocketCabinGameTest.java) checks unsafe destinations, packing identity and offline recovery. No fire-trigger test found.

**Next** — Decide which fires, if any, trigger packing and what happens without a safe exit. If approved, cover occupied cabins, blocked exits and repeated triggers.

## B-0014: More cabin styles

**Needs a decision** · [Open question](direction.md#more-cabin-styles).

[`ExteriorCabin`](../src/main/java/dev/portablepocketcabin/ExteriorCabin.java) and [`CabinCorridorLayout`](../src/main/java/dev/portablepocketcabin/CabinCorridorLayout.java) build fixed designs with palette variations. Legacy exteriors serve migration.

**Test coverage** — [`PortablePocketCabinGameTest.paletteDrivesExteriorBlocks`](../src/gametest/java/dev/portablepocketcabin/PortablePocketCabinGameTest.java) and `exteriorUsesStableExactOwnedMask` check materials and boundaries. No alternate style tests found.

**Next** — Decide which exterior and room designs preserve cabin identity and whether existing cabins can switch. If approved, test placement, packing, persistence and room compatibility.

## B-0015: Cabin names and maps

**Needs a decision** · [Open question](direction.md#cabin-names-and-maps).

[`CabinRecord`](../src/main/java/dev/portablepocketcabin/CabinRecord.java) lacks a custom name and [`CabinItems`](../src/main/java/dev/portablepocketcabin/CabinItems.java) uses fixed labels. No cabin markers or visibility controls found.

**Test coverage** — [`PortablePocketCabinClientGameTest.captureCrafting`](../src/gametest/java/dev/portablepocketcabin/PortablePocketCabinClientGameTest.java) uses a vanilla map for screenshots. No dedicated name or marker checks found.

**Next** — Decide who may name a cabin and see its location. If approved, test permissions, name persistence, marker removal on packing and relocation on deployment.

## B-0016: Cabin sleep and exterior night

**Needs a decision** · [Open question](direction.md#cabin-sleep-and-exterior-night).

[`CabinRespawning`](../src/main/java/dev/portablepocketcabin/CabinRespawning.java) binds beds. [`CatBedtime`](../src/main/java/dev/portablepocketcabin/CatBedtime.java) observes sleep. No explicit link to the exterior clock found.

**Test coverage** — [`PortablePocketCabinGameTest.onlyOwnerCanBindACabinBed`](../src/gametest/java/dev/portablepocketcabin/PortablePocketCabinGameTest.java) covers binding. [`CatBedtimeTest`](../src/gametest/java/dev/portablepocketcabin/CatBedtimeTest.java) checks sleep and gifts. Neither measures exterior time.

**Next** — Check vanilla behavior and decide whether cabin sleepers count toward the deployed world’s sleep threshold. Cover mixed groups, interrupted sleep, packing and different dimensions.

## B-0018: Wider material support

**Needs a decision** · [Open question](direction.md#more-modded-materials).

[`CabinUpgradeCatalog`](../src/main/java/dev/portablepocketcabin/CabinUpgradeCatalog.java) uses Biomes O’ Plenty plants and saplings with substitutes in [`CabinIngredientFallbacks`](../src/main/java/dev/portablepocketcabin/CabinIngredientFallbacks.java). No Alex’s Mobs material profiles found.

**Test coverage** — [`CabinGreenhouseGameTest.sizesPatternsCostsAndLegacyState`](../src/gametest/java/dev/portablepocketcabin/CabinGreenhouseGameTest.java) checks lavender fallback. [`PortablePocketCabinGameTest.componentRecipesAndMaterialProfilesLoad`](../src/gametest/java/dev/portablepocketcabin/PortablePocketCabinGameTest.java) checks vanilla profiles.

**Next** — Choose additional materials and compatible versions, including whether Alex’s Mobs Continued qualifies. Verify installed profiles and preserve partly funded upgrades when mods change.

## B-0020: Stable

**Partial** · [Stable brief](features/B-0020/brief.md).

S1–S2 are playable. [`StableRoom`](../src/main/java/dev/portablepocketcabin/StableRoom.java) and [`StableState`](../src/main/java/dev/portablepocketcabin/StableState.java) provide the west corridor’s north entrance and one to five partitioned stalls. Hay and cauldrons occupy part of the 5×7 floor. Decorations narrow the three-block aisle. [`StableRoom.build`](../src/main/java/dev/portablepocketcabin/StableRoom.java) rewrites the wing on expansion.

**Test coverage** — [`StableClientTest`](../src/gametest/java/dev/portablepocketcabin/StableClientTest.java) covers purchase, traversal, breeding, blocked retrieval, identity, cargo and packing. [`StableGameTest`](../src/gametest/java/dev/portablepocketcabin/StableGameTest.java) checks training and saved reservations.

**Next** — Settle whether the specified widths require clear space. Verify expansion preserves occupied stalls and player contents. Test permissions and restart during installation.

## B-0021: Aquatic berth

**Verify current scope** · [Aquatic berth brief](features/B-0021/brief.md).

[`StableRoom.buy`](../src/main/java/dev/portablepocketcabin/StableRoom.java) requires a stable and checks the volume. Its 13-block wings start 16 blocks apart. The berth holds two three-block-deep pools. [`StableState`](../src/main/java/dev/portablepocketcabin/StableState.java) reserves two slots and [`Stable`](../src/main/java/dev/portablepocketcabin/Stable.java) requires a water landing.

**Test coverage** — [`StableClientTest`](../src/gametest/java/dev/portablepocketcabin/StableClientTest.java) installs and traverses the wings together. [`StableGameTest`](../src/gametest/java/dev/portablepocketcabin/StableGameTest.java) checks reservations and nautilus support.

**Next** — Verify the reserved footprint against neighboring rooms, blocked construction and water containment. Exercise a tamed nautilus from housing through blocked and successful release.

## B-0024: Bounded crafting jobs

**Partial** · [Crafting jobs brief](features/B-0024/brief.md).

S1–S3 have a working base. [`ProductionQueue`](../src/main/java/dev/portablepocketcabin/ProductionQueue.java) handles timed chains, bounds, cycles and blocked steps. [`CabinAutomation`](../src/main/java/dev/portablepocketcabin/CabinAutomation.java) enforces reserves. [`CabinAutomationState.Job`](../src/main/java/dev/portablepocketcabin/CabinAutomationState.java) saves current progress. Jobs replan against live storage per operation.

**Test coverage** — [`CabinAutomationGameTest`](../src/gametest/java/dev/portablepocketcabin/CabinAutomationGameTest.java) checks real recipes, persistence, protected choices and intermediates. Add competing withdrawals, role changes, reserve edits, cancellation and restart during work. Assert one output after recovery.

**Next** — Support resident requests and complete selectable plans with net-gain checks. Reserve inputs and output space across steps, save the plan and pause reason, and refund unused inputs on cancellation.

## B-0026: Room automation

**Partial** · [Room automation brief](features/B-0026/brief.md).

[`AutomationMenu`](../src/main/java/dev/portablepocketcabin/AutomationMenu.java) and [`LivestockMenu`](../src/main/java/dev/portablepocketcabin/LivestockMenu.java) enforce owner controls. [`GardenJobs`](../src/main/java/dev/portablepocketcabin/GardenJobs.java) harvests, replants from drops and fells trunks. [`Livestock.Work`](../src/main/java/dev/portablepocketcabin/Livestock.java) bounds catch-up. [`RoomJobs.status`](../src/main/java/dev/portablepocketcabin/RoomJobs.java) can report a wait for mature plants for unrelated blockers.

**Test coverage** — [`CabinAutomationGameTest`](../src/gametest/java/dev/portablepocketcabin/CabinAutomationGameTest.java) checks mature plants and leafy trunks. [`LivestockGameTest`](../src/gametest/java/dev/portablepocketcabin/LivestockGameTest.java) checks limits, reserves and protection. [`CabinGreenhouseGameTest`](../src/gametest/java/dev/portablepocketcabin/CabinGreenhouseGameTest.java) covers growth catch-up.

**Next** — Show the actual reason each action pauses. Check independent harvest and replant controls, full storage and world drops. Verify owner permissions, packed inactivity and duplicate-free recovery.

## B-0027: Optional production profiles

**Planned** · [Optional production brief](features/B-0027/brief.md).

[`FurnaceProduction`](../src/main/java/dev/portablepocketcabin/FurnaceProduction.java) handles coal and charcoal fuel. No dedicated kiln, wood-to-charcoal or renewable coal profiles found. PDR-0015 retired optional food profiles.

**Test coverage** — [`CabinAutomationGameTest.furnaceQueueSpendsFuelOnceAndSurvivesReload`](../src/gametest/java/dev/portablepocketcabin/CabinAutomationGameTest.java) and [`CabinSmeltingGameTest`](../src/gametest/java/dev/portablepocketcabin/CabinSmeltingGameTest.java) exercise furnaces. No profile-specific tests found.

**Next** — Define supported wood, tiers and mod versions for kiln and charcoal jobs. Decide whether to include coal. Add reservations, work costs and failure messages. Test recovery, packed limits and profile removal in isolation.

## B-0028: Equipment requisitions

**Verify current scope** · [Equipment requisitions brief](features/B-0028/brief.md).

The current brief replaces individual enchantment slots with equipment templates. [`GearMenu`](../src/main/java/dev/portablepocketcabin/GearMenu.java), [`GearPlans`](../src/main/java/dev/portablepocketcabin/GearPlans.java) and [`GearProduction`](../src/main/java/dev/portablepocketcabin/GearProduction.java) implement paid slots, level and compatibility checks, timed orders, targets and loadout requests. Materials are rechecked at completion.

**Test coverage** — [`GearGameTest`](../src/gametest/java/dev/portablepocketcabin/GearGameTest.java) checks purchases, costs, knowledge, room limits, base crafting, enchantments, repairs and duplicate requests.

**Next** — Test unauthorized orders, competing withdrawals and exactly one completion after packing and restart. Treat full material previews and advance reservations as later B-0024 work.

## B-0029: Personal loadout progression

**Verify current scope** · [Personal loadouts brief](features/B-0029/brief.md).

[`LoadoutMenu`](../src/main/java/dev/portablepocketcabin/LoadoutMenu.java), [`CabinLoadouts`](../src/main/java/dev/portablepocketcabin/CabinLoadouts.java) and [`CabinAutomationState.Profile`](../src/main/java/dev/portablepocketcabin/CabinAutomationState.java) implement one paid layout per player per cabin, ignored slots, entry restocking, reserves, rollback and reclamation. Repair thresholds exist. Matching ignores durability.

**Test coverage** — [`CabinAutomationGameTest`](../src/gametest/java/dev/portablepocketcabin/CabinAutomationGameTest.java) covers repeat entry, rollback, ignored slots, deposits and revocation. [`CabinLoungeStartupCheck`](../src/main/java/dev/portablepocketcabin/CabinLoungeStartupCheck.java) checks one refresh after restart. [`GearGameTest`](../src/gametest/java/dev/portablepocketcabin/GearGameTest.java) covers repairs.

**Next** — Verify interrupted transfers, former residents reclaiming deposits and no refresh on login, recovery, failed travel or internal moves. Multiple presets and minimum durability filters are optional extensions.

## B-0030: Safe packed cabin access

**Needs a decision** · [Feature brief](features/B-0030/brief.md).

[`CabinLounge`](../src/main/java/dev/portablepocketcabin/CabinLounge.java) rejects packed destinations. It already handles hallway mail, target loadouts and login recovery. [`CabinPacking`](../src/main/java/dev/portablepocketcabin/CabinPacking.java) checks lounge exits and requires proximity to the outside controller.

**Test coverage** — [`CabinLoungeGameTest`](../src/gametest/java/dev/portablepocketcabin/CabinLoungeGameTest.java) checks membership and door persistence. [`PortablePocketCabinClientGameTest`](../src/gametest/java/dev/portablepocketcabin/PortablePocketCabinClientGameTest.java) covers lounge mail. No packed-entry test found.

**Next** — Decide vacancy catch-up limits and safe exit rules. Cover permitted routes, owner-only interior packing, concurrent loss of the last exits, failed kit delivery, revoked access and interrupted travel.

## B-0031: Resource requests and surplus

**Planned** · [Feature brief](features/B-0031/brief.md).

[`CabinLounge`](../src/main/java/dev/portablepocketcabin/CabinLounge.java) supplies membership and [`CabinMailbox.commit`](../src/main/java/dev/portablepocketcabin/CabinMailbox.java) handles player mail. No owner requests, surplus rules, cross-cabin reservations or source history found.

**Test coverage** — [`CabinLoungeGameTest`](../src/gametest/java/dev/portablepocketcabin/CabinLoungeGameTest.java) covers invitations. [`CabinMailboxGameTest`](../src/gametest/java/dev/portablepocketcabin/CabinMailboxGameTest.java) covers manual transfer and full destinations. No request-specific tests found.

**Next** — Add owner confirmation, protected restocks, atomic transfers between independent stores, source records and role-based status. Test competing withdrawals, revoked rights, full destinations, item data and exactly-once recovery.

## B-0032: Mailbox automation

**Planned** · [Feature brief](features/B-0032/brief.md).

[`CabinMailbox`](../src/main/java/dev/portablepocketcabin/CabinMailbox.java) and [`CabinMail`](../src/main/java/dev/portablepocketcabin/CabinMail.java) provide manual delivery and owner collection. No automatic request processing or delivery rules found.

**Test coverage** — [`CabinMailboxGameTest.aFullDestinationRejectsTheWholeTransfer`](../src/gametest/java/dev/portablepocketcabin/CabinMailboxGameTest.java) covers manual rejection. [`CabinLoungeStartupCheck`](../src/main/java/dev/portablepocketcabin/CabinLoungeStartupCheck.java) checks collection without duplication. No automated delivery tests found.

**Next** — Build on B-0031 with owner rules for item, amount, destination and limit. Set costs and timing. Test reserves, access changes, capacity, failure messages and recovery without lost or duplicated items.

## B-0033: Survival balance

**Partial** · [Feature brief](features/B-0033/brief.md).

[`CabinUpgradeCatalog`](../src/main/java/dev/portablepocketcabin/CabinUpgradeCatalog.java) sets costs and tier limits. [`CabinUpgradeState`](../src/main/java/dev/portablepocketcabin/CabinUpgradeState.java) keeps window refund receipts. No end-to-end Survival balance results found.

**Test coverage** — [`PortablePocketCabinGameTest`](../src/gametest/java/dev/portablepocketcabin/PortablePocketCabinGameTest.java) covers palette costs, attunement, legacy funds and receipts. [`CabinAutomationGameTest`](../src/gametest/java/dev/portablepocketcabin/CabinAutomationGameTest.java) covers reserves, rollback and catch-up.

**Next** — Set progression targets and measure command-free acquisition, book rarity, attunement weights, capacities and production rates. Check that balance changes preserve purchases, jobs and refunds or reject incompatible changes safely.

## B-0034: Cabin presentation

**Partial** · [Feature brief](features/B-0034/brief.md).

S2 has saved identities in [`CabinWindowState`](../src/main/java/dev/portablepocketcabin/CabinWindowState.java), fallback displays in [`CabinWindows`](../src/main/java/dev/portablepocketcabin/CabinWindows.java) and shared views with independent curtains in [`LiveCabinWindow`](../src/main/java/dev/portablepocketcabin/LiveCabinWindow.java). For S1, [`CabinUpgradeMenu`](../src/main/java/dev/portablepocketcabin/CabinUpgradeMenu.java) enforces roles but [`RoomJobs.status`](../src/main/java/dev/portablepocketcabin/RoomJobs.java) can misidentify blockers.

**Test coverage** — [`WindowNetworkGameTest`](../src/gametest/java/dev/portablepocketcabin/WindowNetworkGameTest.java) checks weather, transfers and apertures. [`WindowPrototypeTest.sixPanes`](../src/gametest/java/dev/portablepocketcabin/WindowPrototypeTest.java) checks curtain independence.

**Next** — Audit controls, actionable failures, role visibility, models, textures, sounds and tooltips across screens. Verify window fallback transitions and identity after relocation.

## B-0035: Release verification and documentation

**Partial** · [Feature brief](features/B-0035/brief.md).

[`CabinRegistry`](../src/main/java/dev/portablepocketcabin/CabinRegistry.java) and the README agree on schema 10 and rejection of older saves. Client checks run separately. No accepted screenshot baselines found.

**Test coverage** — [`PortablePocketCabinGameTest.registrySurvivesSaveReload`](../src/gametest/java/dev/portablepocketcabin/PortablePocketCabinGameTest.java) and `storageRecoveryRetainsReceiptWhenPlayerFileCannotBeWritten` cover persistence and interrupted storage. [`CabinLoungeStartupCheck`](../src/main/java/dev/portablepocketcabin/CabinLoungeStartupCheck.java) checks collection.

**Next** — Record fresh Survival, simultaneous multiplayer, repeated recovery, operator repair, invalid data and mod removal results. Review UI and sound manually. Publish tested versions, incompatibilities, migration limits and extension schemas.

## B-0036: Local stock targets

**Partial** · [Stock targets brief](features/B-0036/brief.md).

[`AutomationMenu`](../src/main/java/dev/portablepocketcabin/AutomationMenu.java) restricts edits to owners. [`ProductionPolicy`](../src/main/java/dev/portablepocketcabin/ProductionPolicy.java) saves the target recipe. [`ProductionQueue`](../src/main/java/dev/portablepocketcabin/ProductionQueue.java) starts below minimum and works toward maximum with reserve and capacity checks. Tied intermediates can fall back to the first viable option.

**Test coverage** — [`CabinAutomationGameTest.targetCrossesThresholdAndCatchesUpThroughIntermediates`](../src/gametest/java/dev/portablepocketcabin/CabinAutomationGameTest.java) and `preferredRestrictedAndProtectedChoicesAgree` cover thresholds, chains and restrictions.

**Next** — Stop on ambiguous plans and explain the choice. Show complete plans and work history. Preserve B-0024 reservations through target edits. Test role visibility, blocked recovery, packing and restart.

## B-0037: Upgrade funding plans

**Planned** · [Upgrade funding plan brief](features/B-0037/brief.md).

[`CabinStorageFunding`](../src/main/java/dev/portablepocketcabin/CabinStorageFunding.java) moves existing items. [`CabinUpgradeMenu`](../src/main/java/dev/portablepocketcabin/CabinUpgradeMenu.java) separates installation. [`ProductionQueue`](../src/main/java/dev/portablepocketcabin/ProductionQueue.java) sends new output to storage. No confirmed production plan tied to an upgrade found.

**Test coverage** — [`PortablePocketCabinGameTest.storageFundingIsAtomicAndOwnerInitiated`](../src/gametest/java/dev/portablepocketcabin/PortablePocketCabinGameTest.java) and `currentSchemaPreservesWindowsFundsAndActiveInstallation` cover transfers and persistence. No production-funding tests found.

**Next** — Use B-0024 to preview alternatives, reserve inputs and fund only the outstanding amount after owner confirmation. Test concurrent contributions, changed costs, cancellation and restart without duplicate funding or automatic installation.

## B-0042: Smelting jobs

**Verify current scope** · [Room jobs](automation.md#room-jobs-today)

[`FurnaceProduction`](../src/main/java/dev/portablepocketcabin/FurnaceProduction.java) and [`ProductionQueue`](../src/main/java/dev/portablepocketcabin/ProductionQueue.java) use actual slots, saved batch IDs, residual heat, blast fuel rates and container returns. Automatic collection leaves XP for manual use according to the README. The automation review’s proposed XP rule differs.

**Test coverage** — [`CabinAutomationGameTest`](../src/gametest/java/dev/portablepocketcabin/CabinAutomationGameTest.java) covers reload and fuel consumption, `lavaFuelReturnsOneBucket` and `blastCatchUpStopsAtFuelAndOccupiedStation`.

**Next** — Verify XP, manual output removal, full storage, cancellation mid-burn and interrupted packing and redeployment. Settle catch-up limits and B-0007 purchase rules.

## B-0051: Food benefits

**Implemented** · [Cooking and food production](direction.md#cooking-and-food-production)

[`FoodBenefits`](../src/main/java/dev/portablepocketcabin/FoodBenefits.java) traces ingredients through intermediate recipes, caps the processing bonus at 150% and adds 15% per seasoning quality level. [`FoodDiet`](../src/main/java/dev/portablepocketcabin/FoodDiet.java) manages timed slots and variety. [`FoodEffects`](../src/main/java/dev/portablepocketcabin/FoodEffects.java) applies gameplay modifiers.

**Test coverage** — [`FoodBenefitsGameTest.recipesTraceThroughIntermediateFoods`](../src/gametest/java/dev/portablepocketcabin/FoodBenefitsGameTest.java) checks seasoning. [`FoodDietGameTest`](../src/gametest/java/dev/portablepocketcabin/FoodDietGameTest.java), [`FoodEffectsGameTest`](../src/gametest/java/dev/portablepocketcabin/FoodEffectsGameTest.java) and [`FoodBenefitClientTest`](../src/gametest/java/dev/portablepocketcabin/FoodBenefitClientTest.java) cover consumption, expiry, serialization, variety, effects and tooltips.

**Next** — The seasoning proposal is implemented. Track balance under B-0033 and verify relog, restart and death cleanup on a real server under B-0035.
