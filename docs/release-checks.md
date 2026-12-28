# Release checks

The [development configuration](../gradle.properties) targets Minecraft 26.2, Fabric Loader 0.19.5, Fabric API 0.159.0+26.2 and Java 25. This checklist describes how to qualify a build. Record the commit, actual versions, mod list, server type, result and logs for each run. Keep untested combinations marked unverified.

## Development readiness results

[PR #51](https://github.com/ofweb/portable-pocket-cabin/pull/51) was checked in stages on Linux with Java 25 and the versions above. These results cover the development branch and its regression fixes. They do not certify a release.

- The [corrected candidate](https://github.com/ofweb/portable-pocket-cabin/commit/3ff58c60b5716858c7825c9079ab0d44fbd22bb4) passed all 388 required server GameTests and built the mod jar. All 77 server test classes were registered.
- The initial aggregate build recorded two failures in the new login and window test setups. The corrected run loaded the saved player data before login and projected panes into the available GameTest level. The aggregate command was not repeated end to end.
- Dedicated seed and restart checks passed for the main registry, arboretum, brewing, corridors, enchanting, greenhouse, kitchen, lounge, smelting and cat visits. These ran separately from the corrected GameTest suite.
- Nine focused client suites passed under Xvfb during development. They covered stable and berth, loadouts, gear, livestock, windows, books, smelting, house cats and food benefits. The window captures showed a closed curtain and exterior block changes.
- [Provider startup and removal results](optional-compatibility.md) include missing block and biome warnings. Keep a complete backup before any mod changes.

## Save compatibility

Back up the complete world, mods and datapacks first. Use a disposable copy for restart and failure tests. The [registry](../src/main/java/dev/portablepocketcabin/CabinRegistry.java) checks schema 10 before opening a saved registry. Earlier versions require a new world. Editing the version field does not migrate a save. Keep a backup from before updating because older builds can discard new fields such as reserved crafting inputs.

## Automated checks

Run the following on the baseline and the candidate in separate clean checkouts. Test directories under `build` are disposable. Run client suites one at a time with a display.

```sh
./gradlew build
./gradlew runCatVisitReloadTest
PPC_TEST_STABLE=1 ./gradlew runClientGameTest
PPC_TEST_LOADOUT=1 ./gradlew runClientGameTest
PPC_TEST_GEAR=1 ./gradlew runClientGameTest
PPC_TEST_HERD=1 ./gradlew runClientGameTest
PPC_TEST_WINDOW=1 PPC_WINDOW_DEDICATED=1 ./gradlew runClientGameTest
```

Record required and optional test counts separately. Check the [dedicated server markers](../build.gradle) and read the first failure in each log. A completed seed run alone cannot establish that recovery worked. Compare [client captures](../screenshots/README.md) at the same resolution and UI scale.

## Manual acceptance

| Session | Evidence to record |
| --- | --- |
| New Survival world without commands | Follow [the progression checks](survival-balance.md). Obtain the kit, deploy, upgrade, automate, pack, restart and redeploy twice. Record costs, elapsed time and any blocked step. |
| Owner, resident and guest on independent clients | Start a craft while a resident withdraws ingredients. Revoke access during a transfer. Pack during entry and disconnect a lounge during travel. Compare each player inventory, reserves, storage, safe return positions and permissions before and after restart. |
| Interrupted operation on a world copy | Interrupt expansion and packing separately. Verify a single cabin identity and current kit generation. Check room contents, mounts, pets and refunds after two restarts. Confirm stale kits cannot deploy. |
| Operator recovery on a copy | Damage a generated structure and exercise available repair controls. Verify only generated blocks change. Mark any missing repair path unresolved. |
| Display and sound | Compare owner and guest controls, failure reasons, curtains, weather fallback and window identity after moving. Check interaction sounds on both clients. Verify food timers on reconnect, death and server restart. |
| Optional providers | Follow the [compatibility matrix and removal precautions](optional-compatibility.md). Record actual provider versions and observed conflicts. |

## Datapack contracts

- [Material profiles](../src/main/resources/data/portable_pocket_cabin/portable_pocket_cabin/material_profiles) use schema 1. Put a JSON file under `data/<namespace>/portable_pocket_cabin/material_profiles/<path>.json`. Its ID is `<namespace>:<path>`. A `wood_family` specifies planks, structural wood, matching ingredient items, stairs and slab. A `door` specifies a door block and its matching item. Use `required_mod` for an optional provider. Preserve profile IDs and selections used by saved kits.
- Override [progression/default.json](../src/main/resources/data/portable_pocket_cabin/portable_pocket_cabin/progression/default.json) in the original namespace. Use schema 2, a positive `definition_version`, an odd maximum size from 5 through 21 and one expansion for every odd size from 5 through that maximum. Supply `window_base` and one price per tier from 2 through 6. Every price needs ingredients with positive integer counts. Each ingredient selects a registered item or the palette plank slot. Legacy `attuned_slot` accepts `planks` as an alias. The optional wood pool does not select expansion planks.
- In a test copy, reload a valid override, then try a duplicate target, an unknown mandatory item and a fractional cost separately. Confirm rejection identifies the offending field or item and leaves the prior prices available. Correct the data, reload and repeat with a partly funded upgrade. Existing contributions must remain withdrawable.
