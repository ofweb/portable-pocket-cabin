# Survival progression baseline

These totals use the shipped [progression definitions](../src/main/resources/data/portable_pocket_cabin/portable_pocket_cabin/progression/default.json) and [upgrade catalogue](../src/main/java/dev/portablepocketcabin/CabinUpgradeCatalog.java). They exclude the initial kit, books, windows and other rooms.

| Milestone | Material cost |
| --- | --- |
| First expansion from 3×3 to 5×5 | 12 palette planks, 1 amethyst block and 4 obsidian |
| All nine expansions through 21×21, including the first | 252 palette planks, 45 amethyst blocks and 108 obsidian |
| First 54 storage stacks | 2 chests, 4 iron ingots and 4 amethyst blocks |
| All six storage tiers through 1,728 stacks, including the first | 2 chests, 4 iron ingots, 24 amethyst blocks, 128 copper ingots, 40 redstone dust, 1 ender pearl, 1 crying obsidian, 1 quartz and 2 shulker shells |

Storage doubles at each tier. Maximum storage requires both Nether and End materials. The first room expansion and first storage purchase together require five amethyst blocks.

## Repeatable checks

Run `./gradlew runGameTest` with JDK 25. [SurvivalBalanceGameTest](../src/gametest/java/dev/portablepocketcabin/SurvivalBalanceGameTest.java) uses the real funding and installation services with a clear simulated build site. It offers an extra item per ingredient, checks the surplus remains with the contributor and tries to install against a changed price. The saved fund must remain usable at the original price. Update the baseline and tests together when intentionally changing prices.

A second check samples world seeds 0 through 8,191, excludes unavailable wood profiles and checks each available profile occurs within 20% of its expected equal share. This is a deterministic regression threshold. Attunement does not change expansion costs.

## Survival playtest still needed

Start a fresh world without operator commands. Record the version, seed, installed mods, active play time and resources left at the first kit, 5×5 expansion, storage book, first automated order and each subsequent storage tier. Include the number of villages visited, book prices, trips to other dimensions and time waiting for resources. Repeat across seeds before adjusting costs. Test recipe or cost changes on a separate save copy with an active job and a partly funded upgrade. Compare stored items, purchase receipts, progress and refunds after restart.
