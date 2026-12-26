# Greenhouse implementation

B-0019 installs four sequential gardens: 5×8, 7×11, 9×20, and 11×29.
Clear heights above the gardening surface are four through seven blocks.
The north entrance stays centered. Growth widens both sides and extends south.
The surface occupies one editable layer above the protected foundation.
It aligns with the corridor floor so the 1×2 entrance permits normal walking.
Default paths use waterlogged stone-brick top slabs. Their covered water hydrates
the vanilla farmland beds in the same layer.
A protected sea-lantern band in the walls lights default crops at every size.
Players can shade plants with their own construction.

Upgrades change old shell blocks and fill added space. They preserve existing
interior blocks, including altered surfaces, plants, inventories, and supports.
The shared corridor relocation system moves the greenhouse during main-room
expansion. Unsupported mod contents can prevent that move under B-0005.

## Packed growth

A saved clock accumulates random-tick selections while the server operates.
It respects `random_tick_speed` and excludes time while the server is stopped.
An empty packed cabin records the clock when its greenhouse suspends.
Redeployment applies plant random ticks at the expected vanilla selection rate.
Each return uses at most 8,192 rounds and stops ticking mature plants.
Only plants receive catch-up ticks; soil, compost, and machines do not.
Catch-up supplies no harvesting, replanting, hydration, or yield bonus. A plant on
rich soil or rich farmland (B-0054) gets two catch-up ticks per round, as it
grows twice as fast while deployed; catch-up never harvests, so it spends no charge.

A recovery journal saves original block states, elapsed selections, and a random
seed before catch-up changes the world. Recovery restores that starting point
and retries growth. Plants are saved before elapsed time is consumed; consumption
is saved before the journal is deleted. Pending recovery blocks garden edits,
packing, and main-room expansion.

Vanilla profiles cover wheat, carrots, potatoes, beetroot, torchflower, pitcher,
melon and pumpkin stems, berries, cocoa, nether wart, sugar cane, cactus, bamboo,
and growing vine or kelp heads. Normal light, soil, water, and support checks apply.
Stems stop at maturity before producing fruit. Spreading mushrooms and unknown
mod plants have no catch-up profile; their normal deployed behavior still applies.

Cooking plants (B-0050, B-0054) catch up too: field and paddy crops, trellis
vines, bushes, fruiting leaves, sea plants, and shellfish beds advance their
`age`; fruit-tree saplings grow into their tree when it fits, and wait when it
doesn't; cinnamon trunks grow bark back and palm trunks fill with sap. Sea
plants and beds spread only on live random ticks, so catch-up never places new
plants. Glass and other blocks that let skylight through don't shade plants.
The pocket dimension suits every plant climate (B-0054), so plants grow at their
full pace in the greenhouse wherever they come from.

## Optional mods

Botanical costs select registered Biomes O' Plenty ingredients, with shared 1:1
vanilla fallbacks from the brief. Existing funds retain their saved requirements.
A changed ingredient selection uses the existing stale-fund return flow.

Farmer's Delight profiles cover cabbage, onions, budding and mature tomatoes,
and both rice blocks. Rice needs its normal water and soil arrangement. Tomatoes
use their normal supports. The profiles call each block's own growth behavior.
The [tomato source](https://github.com/vectorwing/FarmersDelight/blob/1.21/src/main/java/vectorwing/farmersdelight/common/block/TomatoBlock.java)
and [rice source](https://github.com/vectorwing/FarmersDelight/blob/1.21/src/main/java/vectorwing/farmersdelight/common/block/RiceBlock.java)
informed these profiles. This source review does not verify Fabric 26.2 mod
compatibility. Rich soil, rich farmland, compost, and mushroom colonies keep
their mod behavior during normal simulation.

## Verification

`./gradlew build` runs cost, geometry, light-condition, maturity, and legacy-save
GameTests. Dedicated greenhouse checks cover every expansion, altered surfaces,
fixtures, permissions, lighting, main-room relocation, and interrupted operations
across a server restart. Run those checks with `./gradlew runGreenhouseReloadTest`.

`PPC_TEST_GREENHOUSE=1 ./gradlew runClientGameTest` checks book confirmation and
purchases through the real menu. It captures the book preview, missing materials,
initial and final purchase readiness, completed state, and garden under
`build/run/clientGameTest/screenshots/greenhouse-*.png`.

## Alchemical garden checks

The [garden guide](../README.md#alchemical-garden) lists setup and feed costs. Only the greenhouse record owns paid yields and completion times. Wall blocks display the stage and contain no inventory. The structural block list permits moving pedestals with the greenhouse when the main room expands.

Run `./gradlew runGameTest runGreenhouseReloadTest` to check payments, timed harvests, blocked storage, shared targets and recovery after an interrupted expansion. Set `PPC_TEST_ALCHEMY=1` for `./gradlew runClientGameTest` to exercise the Farm panel and capture the controls and mature models. Regenerate the block models with `python3 scripts/build-alchemy-models.py`.
