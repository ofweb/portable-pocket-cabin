# The cabin has livestock rooms by animal type

Status — implemented on the livestock branch

Feature ID — B-0022

## Layout

Each species has its own vendor book. Owners use the Farm panel to build individual rooms for cattle, sheep, pigs, chickens, ducks, rabbits and goats. Protected doors line the existing west wing, with the goat door at its end. Each door leads to its own enclosed, windowless habitat inside the same cabin cell. Room sizes run from 5×5 to 13×13 in two-block steps with four to eight blocks of headroom.

Rooms occupy a single dedicated chunk each. Moving the main room moves only the west corridor doors. Deployed rooms use cabin simulation tickets. Packing pauses the physical room and stops its entity ticks. The registry tracks care by animal UUID. Ordinary saves preserve the animal itself. The [player guide](../../../README.md#livestock-and-greenhouse-bees) lists capacities, improvements and feed.

## Husbandry

Leashed animals enter with household members and route to a matching room. A full or missing room leaves the animal outside. The exit releases a leashed animal into the exterior if a safe landing is available. The herd board offers manual feeding, breeding, collection and individual protection. Pets remember who cared for them. Nutrition, space, improvements and affection determine happiness.

Separate books enable each of the four automatic actions in [B-0026](../B-0026/brief.md). Breeding requires two happy adults and a free place. Surplus slaughter has a separate adult retention setting, needs a kitchen and a cleaver, and sends complete carcasses to storage. Mounts belong to [B-0020](../B-0020/brief.md).

## Verification

Run the livestock GameTests with `./gradlew runGameTest`. Run `./gradlew runGreenhouseReloadTest` to verify that a protected purple sheep and its doors survive restart and main-room expansion. Set `PPC_TEST_HERD=1` for `./gradlew runClientGameTest` to exercise purchases, a real cow transfer, the pasture, the hive panel and flower baskets.
