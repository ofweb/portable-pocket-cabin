# Portable Pocket Cabin

A Fabric 26.2 mod for a travelling play style. Players can craft, deploy, expand, customize, pack, and relocate a persistent pocket cabin. [Direction](.workflow/direction.md) describes the intended end state. The [Backlog](.workflow/backlog.md) records possible work.

## Playing

Obtain a Block of Amethyst to reveal the three dimensional-core recipes. Combine all three cores into a Dimensional Foundation, then craft a palette-aware `Cabin Kit` with your chosen roof planks, wall wood, floor planks, and door. The [recipe data](src/main/resources/data/portable_pocket_cabin/recipe) gives the crafting ingredients.

Use the Kit on top of a solid terrain block. The first use previews the 5×5 footprint; use the same surface again within 30 seconds to deploy. The front stair appears above the selected block, and the door faces you. The first successful deployment permanently binds the cabin and creates its pocket interior. [Exterior screenshots](screenshots/cabin/exterior) show all four sides of the log cabin, with oak walls and a spruce roof.

Use the exterior door or lodestone to enter. To pack, sneak-use the exterior lodestone twice within 10 seconds. A five-second evacuation and packing countdown follows.

New cabins have a 3×3 usable interior with two blocks of clear height. Use the protected interior lodestone beside the exit to open **Cabin Upgrades**. Guests may inspect upgrades; the owner and residents may deposit or withdraw required materials. Left-click deposits a carried stack or withdraws one, right-click moves one item or half of the oldest stored stack, and shift-click deposits ordinary matching stacks from the inventory. Each icon accepts only its exact requirement and preserves stack data. Creative mode follows the same rules.

Only the owner may install a fully funded upgrade, using the check-mark button twice to confirm the unchanged target and fund. A failed installation leaves its materials available for withdrawal. Each expansion adds one block on all four sides around the fixed room center: 3×3, 5×5, 7×7, through 21×21 after nine purchases. Player blocks stay at their coordinates; the south entrance and adjacent lodestone move outward with their wall. Clear height increases with each expansion, reaching ten blocks at 19×19 and staying there at 21×21. Expansion refuses obstructed space.

Each expansion has fixed material quantities. Its plank total splits evenly across the cabin's saved floor, wall, and roof woods, combining matching types. Extra planks go to the floor, then the walls. World seed, travel, and inventory do not change costs. If an existing fund requires different wood, withdraw its materials before funding the new cost.

Datapack progression ingredients use `"palette_slot": "planks"` for this split. The old `"attuned_slot": "planks"` spelling remains accepted with palette-based behavior. `wood_pool` is optional and no longer selects upgrade materials.

The Cabin category provides two independent windows for each side and rear wall. Windows grow through `1×2`, `2×2`, `3×3`, `5×4`, `7×6`, and `9×8` tiers, refuse obstructed footprints, and move with the walls after expansion. Each window stays on its own side of the reserved wall center for future room passages. Base windows first fit at 5×5. A wall's second window becomes available after its first is installed and both footprints fit.

Installed main-room windows show the nearby exterior automatically. Walk sideways or crouch to change the view. Water, lava, rain, snow and nearby creatures appear through the glass. Players stay out of the view. **Sneak and use the glass with an empty main hand** to open or close that window's curtain for yourself. Curtains reset when you leave the main room. Windows remain sealed. The original coloured panes show exterior conditions while a view loads or is unavailable. Use the client JVM option `-Dppc.liveWindow=false` to keep those panes all the time. See [live window behaviour and limits](docs/live-window-prototype.md) for what the view can display.

Only the owner can downgrade or remove a window, with two-click confirmation. The change returns exact paid materials beside the interior controller and restores the wall. Grandfathered tier-one windows return no materials. Any newly invalid fund is named during confirmation and returned separately. Dropped items then follow ordinary Minecraft behavior.

### House cats

Stand outside your deployed cabin beside your tamed cat and use `/cabin cat adopt`. Each home has room for one cat. The same cat lives there through packing and redeployment. Use `/cabin cat` to check where it is. Inside the cabin, use `/cabin cat recall`, `/cabin cat sit` or `/cabin cat roam`. Use `/cabin cat release` to send it safely outside.

Pet your cat with an empty hand. The owner can sneak and interact to pick it up briefly, then use an empty hand on a clear surface at home to put it down. Your cat takes care of itself. It may ask for attention, watch you work, visit a kitchen counter, explore the greenhouse, sprint about, groom itself or nap by a lit heater. There are no daily obligations. Household members can offer fish, catnip or treats, or play with a feather wand. The original adult cat model adds a wake-up stretch, [grooming](docs/cat-grooming.md), [kneading](docs/cat-kneading.md) and [slow blinking](docs/cat-blink.md).

Watch an adult cat raise its tail and rub against you when you return, lean into your hand, or wriggle near the end of a cuddle. Its ears turn towards nearby sounds. Use the feather wand to see it crouch, wiggle, pounce and swat. Before a nap it may circle and yawn, then curl up or stretch out on its side. Watch the paws and tail for little twitches as it sleeps.

Look for wild catnip in plains and sunflower plains. Harvest a flowering plant for seeds, plant them on watered farmland in the greenhouse and harvest the leaves at stage six. Save some plants for seeds at stage seven. Mash one cooked salmon and one catnip leaf in a kitchen mixing bowl with a spoon for four treats. Place two cat bowls to keep food and water available together. Fill one with a water bucket. When the water turns dull, use another water bucket on the bowl to refresh it. Water ages through random ticks while the cabin is active. A cat bed, tree, box or window hammock makes a soft sleeping spot. Add shelves, a scratching post and a yarn ball. Only the ball can be batted off a table.

A purr and a belly roll ask for petting. A high chirp and a raised paw ask for a homemade treat by hand. A hungry cat calls and sits beside a bowl for food. A softer meow and a standing glance into the bowl ask for fresh water. Watch for your cat to lead you over and glance back. A bowl holds either water or a meal, so offer treats directly when the cat asks for one. Requests pass on their own after about twelve seconds with no penalty.

Feed by hand or fill the other bowl with cod or salmon (raw or cooked), anchovy, herring, skipjack tuna, cooked chicken, cooked rabbit, steak or cooked mutton. Cats initially choose fish over meat. After two servings of the same food, the most frequent food in the last eight meals becomes the favourite, with ties going to the most recent. Treats do not count as meals. Check `/cabin cat` to see the preference. Your cat seeks out its favourite bowl and may ask for that food by name, but still accepts other meals.

For play dates, connect two homes with a shared lounge. Both owners must enable `/cabin cat visits`. Cats can then visit on their own or you can try `/cabin cat visit` from home. A visit ends when the connection closes, either cabin packs or an owner uses `/cabin cat private`. If a visit is interrupted by a restart, the cabin briefly loads the last known chunk to look for the original cat. Clear a landing in the main room and use `/cabin cat recall` to retry if necessary. Visitors keep their original homes. A visit never shares inventories.

**Getting comfortable.** Hold Use with an empty hand while looking at the cat for continued strokes and purring. One continuous stroke counts once towards familiarity. Take a seat and leave space in front of you. A roaming cat may climb onto your lap and step down when you stand. Cats remember who pets or feeds them and revisit favourite warm or soft places. Removing a cushion or putting out the fire changes where they settle.

**Watching the household.** After you place furniture, an interested cat may approach and sniff it. In the kitchen, it looks for a clear table or unused prep counter beside someone cooking. In the greenhouse it watches plants, flowering baskets and visible bees from an aisle. It can sit at a window, including on a hammock. The cat tracks moving creatures when a player already has that view open. The cat never loads the exterior itself.

**Habits and sleep.** Repeated hand feeding or cooking at a similar place and time over several Minecraft days can teach your cat to wait nearby. A missed meal causes no harm. A cat resting beside its sleeping owner has a chance to leave a vanilla morning gift after completed nighttime sleep. Interrupted sleep and daytime naps earn no gift.

**Exploring together.** Visiting cats can take turns chasing each other. An awake cat free to roam can accompany its owner into the managed arboretum for up to a minute. It returns when you leave. You can also use `/cabin cat recall` from the grove. Keep a safe spot clear at home for the return.

### Stone fireplace

The stone fireplace fits in one block. It faces you when placed and starts lit. Use it with an empty main hand to put out the flames or relight them. In a cabin, the owner and residents can do this. The mantel supports decorations such as a flower pot.

Craft it with three planks across the top, stone bricks on both sides of a campfire in the middle, and stone bricks on both sides of iron bars at the bottom. Find it under Functional Blocks in Creative.

The enclosed fire gives off light level 14, occasional sparks and a soft crackle. It burns without fuel, cannot spread fire or hurt nearby creatures, and has no cooking slots. It works without any furniture mods.

### Grand fireplace

Upgrade a stone fireplace at a crafting table. Use any burnable log in each corner, a copper ingot in the centre and the stone fireplace below it. Fill the three remaining slots with stone bricks.

Place the grand fireplace on the middle of three solid floor blocks. Leave a space three blocks wide, two high and one deep, with one extra block of headroom over the centre for the chimney. The two outer mantel spots can hold flower pots, lanterns and other decorations. Break any part to collect the fireplace and unused logs. A partially burned log is spent.

| Use | Result |
| --- | --- |
| Empty hand on the grate | Extinguish or relight. The default gentle fire gives light level 13 without consuming wood. |
| Burnable log on either side rack | Add one log. The racks hold eight ordinary logs of one kind in total. |
| Empty hand on either rack | Take back one stored log. |
| Empty hand on the copper damper above the grate | Switch between gentle fire and high fire. High fire gives light level 15 and automatically feeds from the rack. |
| Empty hand on the chimney | Cycle through stone, brick and slate finishes. |

High fire spends one log per 20 minutes of active play at 20 ticks per second. It goes out when the last log finishes. Putting out the fire or switching to gentle fire pauses the current log. Packing the cabin pauses fuel use. Neither fireplace draws from central storage.

### Cabin furniture

Build a [furnished cabin](docs/cabin-furniture.md) with armchairs, sofa sections, rocking chairs, dining chairs, benches, dining tables, bookshelves, bedside tables, wall shelves and woven rugs. Right-click a seat with an empty hand to sit and press Sneak to stand. Sofa sections join when placed side by side facing the same way. You can place decorations on tables and shelves.

### Finding cabin books in Survival

Look for purple and gold canopies when exploring new villages. Each village has a 30% chance to try an outdoor stand with one vendor and a 10% chance to try a bookshop with two. Buildings need a clear site beside a street or the village square. Existing villages stay as they are. To start your own stall, craft a **Bookstall** with three books across the top, three wooden slabs in the middle, and a bookshelf between two planks on the bottom. An unemployed adult villager can claim the stall as a job site.

Trade with the **Book Vendor** for an immediate purchase. Each vendor stocks one permanent specialty shared by all players. There is a 60% chance of a local specialty and a 40% chance of another title. Every villager type can sell every title, and the two vendors in a shop can have the same specialty. Normal trade prices can change with demand and reputation.

| Cabin book | Favored by | Base emeralds | Expert order | Master order |
|---|---|---:|---:|---:|
| Storage | Plains, snowy | 12 | 36 | 28 |
| Liquid Storage | Any biome | 16 | 48 | 40 |
| Crafting | Plains, snowy | 12 | 36 | 28 |
| Kitchen | Savanna | 16 | 48 | 40 |
| Loadout | Savanna | 16 | 48 | 40 |
| Automation (ten titles) | Any biome | 20 | 60 | 52 |
| Potion Room | Any biome | 20 | 60 | 52 |
| Smelting | Desert, taiga | 16 | 48 | 40 |
| Greenhouse | Jungle, swamp | 20 | 60 | 52 |
| Enchanting | Desert | 24 | 64 | 56 |
| Arboretum | Taiga | 24 | 64 | 56 |

Trade paper, books and ink sacs to level the vendor. Once an **Expert** or **Master** is at work nearby, use their **Bookstall** to place a special order. Select the title with the arrows and pay the displayed price in ordinary emeralds. Each player can have one outstanding order per vendor. Expert orders take three days of server ticks (60 minutes at normal speed), Master orders take two (40 minutes). Sleep does not shorten this wait. The village can be unloaded.

The paper receipt is a reminder. Your paid orders are saved with your player and survive death and restarts. Collect at **any** bookstall, even if the vendor or receipt is gone. The earliest delivery is shown first. If your inventory is full, make space and collect again. You can trade the books to other players.

### Installing cabin books

Cabin books share the **Books** tab in Cabin Upgrades. The owner places a book or stack in its input slot to preview the upgrades, then clicks **Install Book**. Installation consumes one copy and reveals upgrades for this cabin. Room upgrades need their own funding and purchase. The Loadout Book unlocks the editor directly once central storage is installed.

Cabin books look like enchanted books. Hover text identifies their upgrades. Copies of the same type stack up to 64; different types stay separate. Already installed books consume nothing. Unused copies return to inventory on close, or drop beside the player if inventory is full.

Install a Crafting Room Book through the **Books** tab in Cabin Upgrades, then fund the next purchase in the Crafting category. The first purchase requires 5×5 main space and adds a fixed 5×5 room beside the north corridor. It provides a crafting table, loom, and cartography table. The next purchases add stonecutting and smithing. One book reveals all three purchases. For development, obtain the book with `/give @s portable_pocket_cabin:crafting_book`.

Owners and residents can use these stations manually. Select a recipe or operation to fill inputs from central storage first, then player inventory. Automatic filling protects named and customised ingredients. The loom, cartography, and smithing panels let you select a specific target, including a named item. Click the result to craft one batch; shift-click crafts up to one output stack. The selected recipe refills after crafting. Closing returns unused inputs to their source. Storage becomes available as soon as it is installed.

Install a Smelting Room Book through **Books**, then fund the next purchase in the **Smelting** category. The first purchase needs a 5×5 main room and adds a 7×7 room east of the north corridor, opposite the enchanting room, with two furnaces and a blast furnace along its far wall. The second level adds two furnaces, the third two blast furnaces. The supplied stations are protected vanilla furnaces, and they work as usual without storage. A recipe panel beside each one lists what it can smelt, what you can smelt now first: choosing a recipe fills the input with up to a stack and an empty fuel slot with enough of the longest-burning fuel, from central storage first, then your inventory. Shift-clicking the output fills your inventory, and with storage installed the rest goes into storage. Transfers that touch storage use the kitchen's receipts, so a crash completes them or undoes them. For development, use `/give @s portable_pocket_cabin:smelting_book`. [Smelting screenshots](screenshots/cabin/smelting) show the room and a furnace filled from storage.

Install an Enchanting Room Book through **Books**, then fund the next purchase in **Enchanting**. The first purchase requires 5×5 main space and adds a 5×5 room west of the north corridor, beyond crafting. It supplies an enchanting table, anvil, and grindstone. Five tiers apply up to levels I–IV, then remove the room cap. The normal enchantment maximum still applies. For development, use `/give @s portable_pocket_cabin:enchanting_book`.

Owners and residents open the supplied table to learn or apply enchantments. Select an item from inventory or installed storage, then select an enchantment and level. Hover the preview book for material sources and costs. **Confirm sacrifice** destroys one source item, including its other enchantments. Learning consumes one ordinary book per newly learned level. Knowledge can exceed the room limit and stays with the cabin through travel and restart.

**Confirm enchantment** applies one known enchantment to one compatible item or book. Amethyst shards cost the selected level multiplied by one plus the existing enchantment count; lapis costs twice that amount. Materials come from installed storage first, then inventory. Named or custom ingredients are skipped. The result returns to its selected source, and experience stays unchanged. Item eligibility and enchantment conflicts use vanilla rules. Curses require explicit selection and confirmation. The supplied anvil and grindstone follow normal Minecraft rules.

Install a Greenhouse Cabin Book through the **Books** tab, then fund the next purchase in the Greenhouse category. The room branches south from the west corridor and requires 5×5 main space. Its four gardens provide 24, 48, 112, and 200 default planting spots. Owners and residents can replace beds and waterlogged slab paths above a protected foundation. Expansion preserves existing plants, soil, water, and fixtures. Manual gardening needs no storage or automation.

For development, obtain the book with `/give @s portable_pocket_cabin:greenhouse_book`. [Greenhouse implementation notes](docs/greenhouse.md) describe packed growth, supported plants, optional ingredients, and verification.

Install an Arboretum Book, then fund the next purchase in the Arboretum category. The first purchase needs 5×5 main space and puts a door in the west corridor's south wall, past the greenhouse. The door leads into the cabin's own grove: 7×7 with nine blocks of clear height, then 19×19 with twelve, then 29×29 with fifteen, behind glass walls and under a glass roof, with a wooden wall around the door. Each size costs wall logs, glass, and four kinds of sapling, and keeps everything already growing. The planting board has two pages. On **Teach**, place 15 saplings of a tree in the slot and press Teach; any vanilla tree or the mod's fruit and spice trees can be taught, and leftover saplings come back when the board closes. On **Plant**, the taught trees show as a grid of saplings: click one to plant it or stop, one, two, or three at a time by size. The grove plants a fixed grid of 4, 20, or 42 spots, mixing the chosen types, and replants a felled spot 30 seconds later. Its leaves and planted saplings give no saplings back, but logs, sticks, apples, and fruit drop as usual. While the cabin is deployed the grove keeps growing whether anyone is there or not; while it is packed the grove waits, then catches up when the cabin is set down again. Packing moves anyone in the grove outside, as it does for the cabin. The grove stands in the cabin's own woodland, which you can see through the glass from the first size. The last purchase, Woodlands, takes the roof and glass walls away: the wooden wall with the door stays standing on its own, the grove plants four tree types, and its rows loosen into a 51×51 transition where your trees mix with the woodland's own. Beyond lie gentle hills and ponds: oak forest to the south, birch to the west, flower forest to the east, taiga to the northwest and snowy taiga to the northeast, with dark forest, old birch, cherry and pine further out, and wider forests of every kind beyond. An apple and plum orchard lies about 260 blocks west and an orange and apricot orchard as far east. The woodland grows wild fruit, berries and herbs, and only gentle animals live there: cows, pigs, sheep, chickens, rabbits, foxes, and bees around their nests. It runs about 16,000 blocks out before it thins and turns you back. Deep in the woodland, from about 700 blocks out and a few hundred blocks apart, small lamp-lit clearings hold a door home: a short dirt path leads in, and using the door from either side brings anyone back beside the grove's door. The woodland looks after itself. A tree you fell replants from its own sapling 30 seconds later, and orchard rows replant their own fruit trees. Each time everyone has left, a third of what was built in the woodland vanishes without drops (chests and other containers, with their contents, only after four such visits), a third of the dug ground fills back in, and logs left floating from felled trees go. Builds in the grove itself are never touched. For development, use `/give @s portable_pocket_cabin:arboretum_book`.

### Stable and mounts

Install a **Stable Book** from a book vendor in a cabin with central storage and at least 5×5 general space. In **Automation → Farm → Stable**, the cabin owner clicks a build choice twice. The shroomlight door on the west corridor leads to the stable. Use the smithing table on a stall or interact with the animal to see its care menu. Sneak and interact with a stabled mount to open its vanilla equipment screen where supported.

**Travelling**. Ride or lead a mount to the sparkling outer front corner post on the mailbox side of the cabin. Right-click the post, then choose **Stable mount**. If several animals are leashed, the nearest is selected. Entering the cabin while riding also stables the mount. Tame horses, donkeys, mules, llamas and nautiluses first. Other passengers must dismount. Select an occupied stall at the post and choose **Bring out** to retrieve your mount. Leave space out front, including open water for a nautilus. A blocked landing keeps the animal inside. **Packing leaves outside animals where they are.** Their stalls stay reserved. Releasing a reservation frees its slot without moving the animal. The menu shows the last known name when the animal is unloaded.

| Addition | Capacity | Materials from storage |
| --- | --- | --- |
| Main stable | One to five, one stall per purchase | 32 oak planks, 8 iron ingots and 8 hay bales each |
| Aquatic berth | Two nautiluses | 32 oak planks, 8 iron ingots and 8 prismarine |
| Heated stalls | Two striders | 32 oak planks, 8 iron ingots, 8 magma blocks and one bucket of lava from liquid storage |
| Caravan paddock | Four llamas | 32 oak planks, 8 iron ingots and 8 hay bales |

**Care and training**. The first stall enables care. Have a brush in your inventory to groom a mount. Feed wheat, pufferfish for nautiluses or warped fungus for striders. Skeleton horses need no basic feed. At level two, select two compatible adults at 70% happiness or better with a spare stall and two golden carrots. Vanilla breeding determines the offspring. Level three improves recovery, four adds apple training drills and five unlocks optional automatic feeding with the Feeding Automation Book.

Riding distance improves speed, jumping trains jump strength, biome exploration extends galloping and good care improves health. Training leaves inherited base stats intact. Bond grows through riding, feeding and grooming. Higher levels extend feed duration, unlock llama steering, soften falls and enable species bonuses. Use sprint while riding a horse for a short gallop. A fully bonded horse can step over taller obstacles. A trained mule climbs two blocks and gets double feed duration. Craft a racing saddle for speed or a trail saddle for safer landings.

- **Donkeys, mules and llamas** can equip saddlebags for 54, 36 and 27 extra slots respectively. Sneak and interact outside with an empty hand to access the bags. Donkeys can collect nearby ordinary drops and unload eligible bag contents on return at bond five. Both settings start off. Enable **Join caravan** on follower llamas to follow your ridden llama. Leaders defend their rider and fully bonded leaders enlist nearby companions.
- **Camels** travel faster on sand and gain stronger dashes with training. At bond five both riders benefit from protective and recovery feed. **Skeleton horses** provide night vision and eventually water breathing. **Nautiluses** improve underwater visibility and dash, and send directional particles towards nearby loaded buried treasure, adding wrecks and ruins at bond five. **Striders** gain lava speed, retain heat for 30 seconds and grant lingering fire resistance at bond five.
- **Kitchen feed** uses the mixing bowl. Choose trail mix (+10% speed), racing mash (+20% speed), jumper blend (about +20% jump height), expedition feed (+4 hearts), recovery mash (healing), breeder blend (a training head start for offspring) or spectral feed (skeleton horses only, +15% speed). One bonus at a time lasts 30 minutes of riding before bond and species bonuses. Breeding consumes an active breeder bonus.

### Aquaculture

Install the **Aquaculture Book** from a book vendor and expand to at least 5×5. Put 64 oak planks, 64 glass and 16 prismarine in central storage. The owner can then confirm construction twice in **Automation → Farm → Aquaculture**. Look for the sea lantern at the bend in the west corridor. The stairs lead under the working deck to a dry gallery overlooking the same four pools. Your house cat may follow you down to watch the fish.

Use any poolside cartography table or the Farm panel. The owner sets up schools, beds and automation. Household members can feed, breed, filter and harvest. Supplies and output go through central storage. Protected supplies and reserves stay untouched.

- **Schools** start with two matching plain catches. Choose salmon, cod, tropical fish, pufferfish, anchovy, herring, skipjack tuna, squid or prawns. Each pool holds up to ten animals. Harvesting leaves a pair. Returning the entire school frees the pool. The animals are visual representations of stored populations and cannot be caught a second time.
- **Beds** take one starter and can share a pool with a school. Mussels and oysters yield two per harvest. Wakame, laver, sea lettuce, kelp and seagrass yield three. Removing the bed returns the starter and clears growth.
- **Care** costs one serving per four animals every 20 minutes of game time. Mash dried kelp, vegetable scraps and wheat flour in a mixing bowl for four servings of fish feed. Dried kelp alone works in a pinch. Breeding needs 70% happiness. Keep at most six animals for full space, plant a bed and use charcoal to restore water quality. Beds slow fouling and stop growing below 25% water quality.
- **Automation** is optional for each pool. The Feeding, Breeding and Surplus books handle schools. Set how many animals to keep using left and right clicks. The Harvest book gathers beds and the Collection book runs the charcoal filter at 40% water quality or below. Catch-up follows elapsed server ticks in bounded batches. Animals survive neglect, and full storage leaves harvests in the pool.

### Livestock and greenhouse bees

Start with a 5×5 cabin and central storage. Install a book for the species you want to keep. In **Automation → Farm → Livestock**, select its icon, then click the bricks twice to buy a room. Each tier costs 8 oak planks and 2 iron ingots times the tier number, paid from available central storage. The first room opens the west corridor. Each door around the bend leads to a separate enclosed [habitat](screenshots/cabin/automation/cabin-automation-herd-pasture.png). Upgrades keep the animals and their individual records.

| Tier | Floor | Clear height | Comfortable | Limit |
| --- | --- | --- | --- | --- |
| 1 | 5×5 | 4 | 2 | 4 |
| 2 | 7×7 | 5 | 4 | 6 |
| 3 | 9×9 | 6 | 6 | 10 |
| 4 | 11×11 | 7 | 10 | 16 |
| 5 | 13×13 | 8 | 16 | 24 |

Lead animals to the exterior and enter normally. Household members can bring several animals at once. The cabin returns leads and sends animals to the right rooms. Animals without a safe place stay outside. To release one, leash it and use its room's exit. Sneak-use a door or click the hay panel beside the exit for the [management board](screenshots/cabin/automation/cabin-automation-herd-board.png).

| Room | Improvements | Ordinary feed | Prepared feed |
| --- | --- | --- | --- |
| Cow pasture | Scratching post and hay rack | Wheat | Hay mix or silage |
| Sheep meadow | Grazing patch and wool bedding | Wheat | Hay mix or silage |
| Pig pen | Mud bath and rooting patch | Potato, carrot, beetroot or vegetable scraps | Pig mash |
| Chicken coop | Nesting boxes and perches | Seeds | Poultry mix |
| Duck pond | Swimming pool and nesting island | Seeds | Poultry mix |
| Rabbit warren | Burrows and hiding place | Carrot or dandelion | Rabbit mix |
| Goat enclosure | Climbing ledges and rock garden | Wheat | Hay mix or silage |

Each improvement costs 8 spruce planks and 2 hay bales. Happiness changes by up to 5 points per minute. Space contributes 30 points at comfortable occupancy and drops to zero at the limit. Improvements add 25 points together. Ordinary food adds 15, scraps 12, prepared mixes 23, silage 26 and balanced feed 30. Pet an animal empty-handed or feed it to earn up to 15 affection points. A familiar player may see happy animals approach with hearts. A serving lasts 20 minutes. Hungry animals pause growth and production without starving to death.

**Manual actions** on the board feed the herd, breed one pair or collect ready products. Both parents must be fed, adult, rested and at least 70% happy. Milk goes into liquid storage or uses empty buckets. Wool uses shears. Chickens and ducks lay eggs. A batch normally takes five minutes. Productivity rises from 25% to 50%, 100%, 125% and 150% at happiness thresholds of 25, 50, 70 and 90. Full storage holds a ready batch. Time is measured in running server ticks, and husbandry catches up after redeployment.

**Automation** has separate feeding, breeding, collection and surplus slaughter books. The owner toggles each action per room. Change the breeding target and adult retention limit separately with left and right clicks. Slaughter requires a kitchen, a cleaver and free storage for the carcass. At least two adults stay. Named, individually protected, leashed, mounted, saddled and young animals are excluded. Click an animal record or sneak-pet an animal to toggle protection. Butchery processes carcasses under its own settings.

**Feed preparation** uses the kitchen mixing bowl. Cutting carrots, apples, onions and beetroot also produces compostable vegetable scraps. The last tab on the livestock board builds a shared silo for 32 bricks and 4 iron ingots. Seal 64 points of material for 40 minutes to make 32 silage. The silo uses hay bales first (18 each), then wheat, beetroot and carrots (2 each), then scraps and short grass (1 each). Protected and reserved supplies stay in storage.

**Greenhouse bees** use [hanging flower baskets](screenshots/cabin/automation/cabin-automation-herd-baskets.png) in the walls above the beds. Use a small flower to plant or replace it and an empty hand to retrieve it. Greenhouse tiers provide 2, 4, 8 and 16 baskets. Hives start at tier 2 with space for 3, 6 and 12 bees. Bring bees on leads or use an occupied hive on a wall hive. Sneak-use one empty hive to take up to three bees back. The colony lives inside the hives as saved vanilla occupants.

[Pollination](screenshots/cabin/automation/cabin-automation-herd-apiary.png) adds up to 10% growth per group of three bees, with a 40% maximum. One, two, three and four flower species give 50%, 70%, 85% and 100% efficiency. This bonus applies to ordinary crops, berry bushes and stems, including kitchen crops. Nether wart and alchemical cultures grow at their normal rates. Collect honey with bottles or honeycomb with shears. A Beekeeping Automation Book allows the owner to select automatic harvesting.

### Alchemical garden

Build a greenhouse and central storage, then install the **Alchemical Garden Book** from a book vendor. Open [Farm → Alchemical garden](screenshots/cabin/automation/cabin-automation-alchemy-farm.png) in the automation panel. The owner buys the first two [wall pedestals](screenshots/cabin/automation/cabin-automation-alchemy-room.png) for 8 blackstone and 4 amethyst shards. Each tier costs that amount multiplied by the tier number. The five tiers provide 2, 4, 6, 9 and 12 pedestals without using any planting space.

Use a pedestal to [choose a culture](screenshots/cabin/automation/cabin-automation-alchemy-setup.png). Hover over the output for its story. The owner pays setup materials once per culture on each pedestal. Switch between learned cultures for free after harvesting and turning off automation. Anyone with household storage access can start a manual cycle and collect the harvest into storage. Mature cultures wait until collected.

| Tier | Culture | Setup materials | Per cycle | Harvest |
| --- | --- | --- | --- | --- |
| 1 | Luminous fungi | 16 glowstone dust, 4 shroomlights, 4 warped fungi, 8 bone meal | 2 Nether wart, 2 bone meal | 4–8 glowstone dust in 30 min |
| 2 | Blaze crystal | 8 blaze rods, 4 magma blocks, 16 amethyst shards, 16 blackstone | 1 lava bucket, 2 Nether wart | 2 blaze powder in 20 min |
| 3 | Magma culture | 8 magma cream, 4 slimeballs, 4 magma blocks, 1 cauldron | 1 lava bucket, 4 rotten flesh, 2 Nether wart | 3–5 magma cream in 30 min |
| 4 | Quartz bed | 32 Nether quartz, 8 amethyst shards, 8 smooth basalt, 4 magma blocks | 1 lava bucket, 8 netherrack | 8–12 Nether quartz in 40 min |

All costs come from central storage and respect protections and reserves. Supply lava in shared liquid storage or leave filled buckets in item storage. The garden returns empty buckets when it uses physical ones. Harvests give ordinary vanilla items. Fortune and bone meal cannot speed up the timer or boost yields.

Install the separate **Alchemical Automation Book** to [automate individual pedestals](screenshots/cabin/automation/cabin-automation-alchemy-growing.png). Pedestals growing the same product share a minimum and maximum. Production starts below the minimum and counts growing automatic batches toward the maximum. The last whole batch may exceed the target. Full storage holds the paid harvest safely. Growth uses server ticks and catches up on deployment, including time spent packed while the server ran.

### Potion room and brewing automation

Install the **Potion Room Book**, expand the main room to at least 5×5 and fund **Potions** in Cabin Upgrades. The [5×5 potion room](screenshots/cabin/automation/cabin-brewing-room.png) opens north of the east corridor, opposite the kitchen. The first tier provides a protected stand, a lectern, a water basin for glass bottles and a vanilla display shelf. Upgrades replace upper shelves with more brewing stands. All household members can brew immediately.

Open the lectern or a stand to browse [vanilla routes](screenshots/cabin/automation/cabin-brewing-manual.png). Hover over the finished potion for effects and duration. The arrows cycle through 134 reachable variants, including extended, strong, splash and lingering forms. Numbers under reagents show available quantities. Use **Stand** to select a stand, **Step** to choose an intermediate, and **Start step** to prepare one to three bottles. Supply the next step yourself when the stand finishes. The panel uses plain matching items from your inventory first, then available central storage. **Open stand** or sneak-use the block to work directly in the [vanilla stand](screenshots/cabin/automation/cabin-brewing-stand.png). You can do all of this without storage or automation.

For automatic brewing, install central storage and a separate **Brewing Automation Book**. Open **Automate** in the room or **Brew** on the central panel. The owner buys automation tiers in order with amethyst shards from storage. Each requires at least the corresponding room tier.

| Tier | Brewing stands | Active variants | Shards for this tier |
|---|---:|---:|---:|
| 1 | 1 | 2 | 8 |
| 2 | 2 | 4 | 16 |
| 3 | 3 | 6 | 24 |
| 4 | 4 | 8 | 32 |
| 5 | 6 | 12 | 40 |

The owner [deposits three matching potions](screenshots/cabin/automation/cabin-brewing-pledge.png) from central storage to enable one exact variant. **Reclaim** returns all three after any order finishes or is cancelled. Named and modified potions stay untouched. Each active recipe automatically handles its intermediate steps. Household members may order bottles, and missing loadout potions can trigger orders for the next visit. **Keep stock** starts below the minimum and refills to the maximum. Efficient batches round up to multiples of three. **Exact** uses the requested count even when the last batch is smaller.

Each [running job](screenshots/cabin/automation/cabin-brewing-stock.png) occupies a physical stand and uses water bottles or glass bottles filled from liquid storage or the basin. One ordinary blaze powder fuels 20 steps. Each step takes 20 seconds at normal server speed and consumes one reagent. Explicit locks and reserves apply. A full store leaves finished bottles in the stand until space opens. Cancelling leaves loaded items in place. If someone changes a batch, the cabin stops collecting it. The queue catches up on elapsed server ticks after unpacking or reloading, with no credit for time the server was stopped.

### Cooking

Food is cooked only at cooking stations. The vanilla furnace, smoker, campfire, and crafting table no longer cook food, and a campfire no longer accepts raw food. Each station works like a furnace or campfire. [Cooking screenshots](screenshots/cooking) show the stations, their screens, and the cookbook.

- **Stove:** burns fuel to heat the cooking pot or skillet placed on it. The fuel sets the heat: planks, sticks, and other light wood give low heat; logs, coal, and charcoal give medium heat; coal blocks, blaze rods, and lava buckets give high heat. Other fuel gives medium heat. A lit campfire gives low heat to a pot or skillet on it.
- **Cooking pot:** six ingredient slots, a bowl slot, and water. Use a water bucket on it to fill it with three uses of water. Soups and stews simmer at low heat. The pot can also hold oil instead of water, but never both together.
- **Skillet:** holds up to four items, like a campfire, and cooks each one on its own. Use it with food to add it and with an empty hand to take food back. Meat sears at high heat, fish fries at medium heat, and eggs fry at low heat.
- **Oven:** has its own fuel slot and six ingredient slots. It bakes bread, cookies, pumpkin pie, baked potatoes, and cake, and dries kelp.
- **Cutting board:** place a stack of vegetables, fruit, or mushrooms on it, then use the kitchen knife to cut one item, or sneak-use to cut the whole stack.
- **Prep counter:** the kitchen work surface, with six ingredient slots for hand work such as threading skewers. Hand work needs no heat, and it pauses while another station stands on the counter. Cut a stick on the cutting board for four skewers, then put a skewer, a raw meat, and a vegetable on the counter for a raw skewer.
- **Bamboo sushi rolling mat:** craft three bamboo, three string and three bamboo in horizontal rows. Sneak-place the mat on a prep counter, then use the mat to open the counter. Roll sushi rice, nori and cucumber into an uncut Kappa Maki. Slice it on a cutting board with a kitchen knife for four pieces. All twelve new maki and inside-out rolls use these steps. Kitchen automation needs a mat on a free counter too. The original Maki Sushi still works on a bare counter.
- **Sushi ingredients:** wandering traders sell avocado, daikon, crab and freshwater eel. Fish for crab at beaches, stony shores and lukewarm oceans, or eel in rivers and swamps. The cookbook lists the new nigiri, gunkan, hand rolls, sashimi and platters.
- **Strainer:** sits on a prep counter and pops off if the counter is broken. It separates a liquid, which comes out in its container, from the solids left behind.
- **Grill:** has its own fuel slot and cooks up to four items or skewers on its grate, each on its own. Use it with fuel to add fuel, with food to put it on the grate, and with an empty hand to take food back. Raw skewers grill at high heat.
- **Wok:** sits on a stove or campfire, like the pot, and stir-fries in oil at high heat.
- **Æbleskive pan:** sits on a stove or campfire and cooks seven balls of batter in its wells. Each ball stops halfway until you turn it: use a skewer on the pan to turn every ball that is ready.
- **Press:** squeezes prepared fruit into juice and seeds into oil, one glass bottle per batch, and keeps the solids. Four chopped apples, sweet berries, melon slices, or grated carrots make a bottle of juice, leaving apple pomace or pulp. Grate chopped carrot on the cutting board first.

Juices are drinks that give the bottle back. Simmer six sweet berries, two sugar, and water in the pot with a glass bottle, then strain it, for sweet berry cordial. Four apple juices reduce slowly in the pot into apple syrup. Pomace, pulp, and press cake compost, and press cake also feeds cows, sheep, and goats.

Sunflower oil is the frying oil. Thresh a sunflower on the cutting board into four seeds, then press four seeds into a bottle of oil. Use the bottle on a cooking pot or wok to add a level of oil, up to three. Diced potatoes deep-fry in the pot at high heat, and chopped carrot, beetroot, and brown mushrooms stir-fry in the wok. Pumpkin seeds toasted on the skillet press into pumpkin seed oil, a dressing oil that doesn't go in the pot or wok.

**Milling, baking, and dairy.** More stations take over the kitchen's hand work:
- **Mill:** grinds wheat into flour, rock salt into salt, and crushes sugar cane into juice.
- **Mixing bowl and mortar and pestle:** both sit on a prep counter. Use the wooden spoon on the bowl, or the pestle on the mortar, once per stroke. Each recipe says how many strokes it takes.
- **Butter churn:** use it with an empty hand to churn, or sneak-use it to open its screen.
- **Cheese press:** presses curds into cheese.

Bread starts with a sourdough starter: flour and water left in the fermentation crock for a day. Feeding a starter flour and water doubles it, and a starter grown in sugar water dries into yeast. Bread dough kneads in the mixing bowl, proofs in the proofing basket, and bakes in the oven, or the counter shapes it into rolls. Shortcrust pastry, cookie dough, cake batter, and sweet dough mix in the bowl with salted butter. The oven no longer bakes bread, cookies, cake, or pumpkin pie straight from wheat.

Milk settles in the dairy pan into cream and skimmed milk. Cream churns into butter and buttermilk. Buttermilk starts the first yogurt in the crock, and yogurt starts every batch after. Cardoon, a wild thistle of meadows and savannas, flowers into the vegetable rennet that sets milk into curds and whey. Curds become fresh cheese, pressed cheese that brines and ages into hard cheese, or a ripened soft cheese.

**Time stations.** The fermentation crock, brine barrel, proofing basket, and dairy pan each run one batch over Minecraft hours or days, and their screens show the time left. The ageing shelf and drying rack hold four items that each age or dry on their own. Some drying needs sun, and wet salt dried in the shade grows coarse salt. Time stations keep working while their chunk is unloaded or their cabin is packed. When they next load they finish the batch they were running, but they never start another.

**Salt, sugar, sauces, and preserving.**
- **Salt:** rock salt ore generates in dripstone caves and badlands. A glass bottle filled in an ocean gives seawater, which boils down into wet salt and nigari.
- **Sugars and syrups:** cane juice boils down into a paste that dries into brown sugar or sets into panela. Sugar caramelises on the skillet, and the pot makes simple syrup, roux, jam, and caramel sauce.
- **Cider and vinegar:** apple juice ferments into cider, then sours into cider vinegar. The first batch takes five days; after that, a bottle of vinegar speeds up the next.
- **Pickles and drying:** vinegar pickles beetroot and carrots. The drying rack dries fruit, kelp, salt cod, and jerky.
- **Curing and smoking:** salmon and pork cure in the brine barrel, then smoke in the vanilla smoker.

**Seasoning.** The pot, oven, wok, counter, and mixing bowl screens have two seasoning slots. A dish names the tastes it wants: salty, sweet, sour, bitter, or umami. Each seasoning that brings a wanted taste raises the dish from plain to seasoned to well balanced, and an unwanted or doubled taste lowers it. Quality shows in the tooltip and makes the dish a little more filling. The counter seasons skillet and grill dishes afterwards. The cookbook shows each dish's tastes and has a page for every taste.

**Food benefits.** Try ratatouille as a meal, salmon nigiri as a snack and sencha as a drink. Each slot has its own timer. A second snack replaces only the snack. Hold Shift over food to see its effects, ingredient count and preparation bonus. Search the cookbook for `+aquatic` or `+strength` to filter by benefit. Use `/diet` to see active bonuses, timers and recent variety.

- The cookbook traces intermediate ingredients back to their sources. A shared ingredient or preparation is counted once per distinct item. Identical stacks receive the same benefits. For alternative recipes the game uses a single consistent recipe and tag selection, so it does not need to store a cooking log on each item.
- Simple preparation adds 5%, simmering or steaming 10%, grilling or baking 15%, curing or smoking 20%, fermentation 25% and ageing 30%. Total processing is capped at +150%. Seasoned dishes multiply potency by 1.15 and well-balanced dishes by 1.30. Spices add another 10% and herbs extend duration by 20%.
- Raw food starts at 30 seconds. Prepared foods last 1, 3, 5, 10, 15 or 20 minutes before duration bonuses. Sugar gives a speed burst for up to 30 seconds. For the same effect from different slots the strongest counts in full, the next at half strength and the last at a quarter.
- Eat 3, 5, 7 or 10 different ingredient families in the last 24,000 game ticks to extend new benefits by 5%, 10%, 15% or 20%. Seven families also grant one extra heart, ten grant two. The window rolls forward while the world runs, even when you log out. Death clears the bonuses.

**Pastry, chocolate, and more.** Puff, choux, and strudel pastry, noodle and dumpling wrappers, pretzels, cheeses such as queso Oaxaca, condensed milk and dulce de leche, and a full cocoa chain from fermented beans to chocolate round out the kitchen. With them come Tarte Tatin, Profiteroles, Gougères, Brigadeiros, Brunsviger, and hot and cold chocolate.

**Garden.** Cooking plants grow wild in the biomes they come from, and wandering traders and farmers sometimes sell their seeds. The plains, meadows, and forests come first:
- **Field crops:** barley, rye, corn, rapeseed, mustard, caraway, white beans, asparagus, cabbage, courgette, lettuce, radish, spring onion, garlic, onions, shallots, cilantro, dill, and parsley. Plant them on farmland with water nearby. Cilantro left to flower gives coriander seed. Corn and dill grow two blocks tall, so they need open air above them.
- **Vines:** cucumber, white grapes, and hops climb a trellis on farmland. Picking a ripe vine leaves it to fruit again. Stack a second trellis on a tomato or grape vine and it climbs that too, growing two blocks tall.
- **Bushes:** thyme, marjoram, strawberries, raspberries, and oyster mushrooms regrow after picking.
- **Trees:** plum and apple trees grow from saplings, and an elder cutting grows into a small elder tree three or four blocks high; pick its elderflowers, or leave them to ripen into elderberries. About one leaf block in eight flowers and fruits, and fruits again after picking; breaking it, shears included, gives one or two fruit. Apple trees grow wild in forests and plains, oak and dark oak leaves rarely drop an apple sapling, and wandering traders sometimes sell one.
- **Rosehips:** shears pick them from rose bushes.
- **Taigas and coasts:** red cabbage, rhubarb, blackcurrants, and redcurrants grow in taigas. Wasabi grows on gravel beside running water. Wakame, laver, and sea lettuce grow underwater in cold oceans, on stony shores, and on beaches. Planted in any water, they grow, give two or three when grown, and slowly spread, and bone meal helps them along.
- **Savannas, deserts, and badlands:** peppers, chilies, tomatillos, aubergines, sesame, peanuts, chickpeas, basil, anise, roselle, and blue corn. Tomatoes and grapes climb trellises. Lemon, orange, apricot, almond, tamarind, and bay laurel trees grow there too. Cumin grows at desert oases.
- **Windswept savannas and hills:** olive trees, rosemary, oregano, and savory grow in windswept savannas. Olive leaves give green olives, then black olives if left longer, and both press into olive oil. Purple corn and ají amarillo grow in the windswept hills.
- **Rivers, swamps, cherry groves, and bamboo jungles:**
  - Rice, glutinous rice, and water chestnut grow standing in water one block deep.
  - Soybeans, azuki beans, celery, and mint grow on land.
  - Tea gives shaded tea leaves for matcha when it ripens under an opaque roof. Glass doesn't shade it.
  - Sweet cherry, ume, and star anise trees grow there too.
- **Jungles:**
  - Beans, roots, chilies, basils, lemongrass, ginger, turmeric, galangal, cardamom, and pineapple grow on land. Long beans, pepper, vanilla, and betel climb trellises.
  - Lime, mango, papaya, makrut lime, allspice, annatto, clove, nutmeg, coffee, and yerba mate trees grow there too. Coconut palms grow on beaches.
  - An axe strips bark from a cinnamon tree without felling it, and the bark grows back.
  - Oil palm and coconut palm trunks fill with sap that a glass bottle taps.

**Growing.** Each plant gives its food and its next planting in its own way:
- **Grains and tubers** plant from their own harvest: barley, rye, corn, rice, beans, onions, garlic, ginger, and more. Vanilla wheat plants from wheat too, and a ripe crop gives two to four wheat without seeds. Wheat seeds still plant it.
- **Fruiting crops** such as peppers, chilies, aubergines, cabbages, tomatoes, and cucumbers give their produce and one to three seeds.
- **Leafy crops** such as lettuce, radish, the basils, dill, parsley, celery, and spring onion give their leaves or root one stage before they ripen. Left a stage longer, they flower and give seeds instead, as cilantro gives coriander.
- **Bushes and vines** grown from cuttings, such as currants, raspberries, herbs, tea, grapes, and hops, are picked for their fruit or leaves. Shears on a grown plant take a cutting, and a strawberry gives a runner. Their fruit doesn't plant them.
- **Perennial crowns:** asparagus, rhubarb, and cardoon are cut again and again from one planting, and digging up a grown one divides it in two.

Plants also grow at different speeds:
- Leafy greens grow quickly. Roots and rhizomes grow slowly. Asparagus, rhubarb, pineapple, vanilla, wasabi, and fruit trees grow very slowly.
- Each plant prefers a cold, temperate, warm, or hot climate, and grows at a quarter of its pace elsewhere. The cabin greenhouse suits every climate.
- Wasabi, vanilla, coffee, and cardamom need shade.

The cookbook's Garden page shows each plant's pace and climate, how it multiplies, whether it spreads, and whether wandering traders sell it. Every food plant can be grown, and the cardoon has a page too.

**Compost and rich soil.** The composter makes compost instead of bone meal; bone meal still comes from bones. Use compost on farmland for rich farmland, or on dirt or grass for rich soil, which a hoe tills into rich farmland. A plant on rich ground grows about twice as fast. Each ripe harvest from it spends some of its richness, and after about four it turns back into plain farmland or dirt; more compost tops it up. Rich farmland that dries out or is trampled becomes rich soil. Greenhouse beds can be composted like any farmland, and rich ground keeps its speed while the cabin is packed.

Each plant's growing needs, such as soil, light, and water, are data, and the cookbook's Garden section shows where it grows and what it needs. The plants complete new chains: rye bread, corn tortillas, sauerkraut, gherkins, wine vinegar, mustard and mayonnaise, jams, nori, cassis, redcurrant jelly, rødgrød, salsas, spices, red wine, Käsekuchen, Madeleines, and more.

**Butchery.** Cows, pigs, sheep, chickens, rabbits, goats, and ducks drop a whole carcass instead of meat, hide, feathers, or wool:
1. **Hang:** put the carcass on a hanging hook, under a block or on a wall. A glass bottle collects blood from a fresh carcass.
2. **Dress:** skin cows, sheep, rabbits, and goats with the knife, for leather, wool of the sheep's colour, or rabbit hide. Scald chickens and pigs in a cooking pot first, then pluck chickens by hand and scrape pigs with the knife.
3. **Butcher:** put the dressed carcass on a butcher block. Each cleaver use takes the next part in real butchery order, from steaks and roasts to offal, bones, and fat. Sneak to take the rest at once.

Bones become bone meal and stocks, fat renders into lard, tallow, and schmaltz for frying, trotters and feet give gelatin, and a calf's stomach gives rennet. Dressed chickens and ducks roast whole. Ducks live in rivers and swamps, and their fat renders for frying and for duck confit and cassoulet. A meat grinder and a sausage stuffer on the prep counter, each turned by hand, make mince, bratwurst, Toulouse sausage, chorizo, smoked and cocktail sausages, and blood sausage, for currywurst, feijoada, frikadeller, and pølsehorn. The cuts complete bacon, ham, carne seca, boeuf bourguignon, coq au vin, tamales, tacos al pastor, empanadas, and more. Each animal's parts are data, and the cookbook's Butchery section lists them in order. Fish go on the butcher block too: the knife scales and guts them, then fillets them, and squid drop whole to be cleaned. Anchovy and skipjack tuna bite in warm oceans and herring in cold ones, mussel and oyster beds are gathered by hand underwater and grow back, and spread, in any water, and a prawn trap set in any water fills with prawns over time, twice as fast in warm waters. Wandering traders also sell rum and kirsch, and queso fresco curdles with either rennet. Every dish in the recipe catalogue can now be made. Wandering traders sell koji spores, and every batch of koji rice gives spores back, for miso, soy sauce, sake, mirin, and rice vinegar, and for sushi, ramen, tempura, gyoza, yakitori, and more. Seafood completes fish sauce, shrimp paste, curry pastes, katsuobushi and dashi, ceviche, pad Thai, tom yum goong, moules marinières, and more. [Butchery screenshots](screenshots/cooking) show the hook, the block, and the cookbook pages.

A station lights new fuel only when it has something to cook, but lit fuel always burns down. Cooking advances only at the recipe's heat. When the wrong fuel is burning, use a shovel on the stove or oven to put it out. The next fuel then lights at its own heat. Hoppers work with the container stations as with a furnace, but never reach seasoning slots. On the grill they only add fuel and take spent fuel. On the ageing shelf and drying rack they add items a recipe takes and take finished ones.

The **cookbook**, crafted from a book and a bowl, lists every recipe by station. Each page shows the ingredients, heat, time, strokes, water, oil, and tastes, and explains the technique behind the dish. An ingredient that another recipe makes links to that recipe. Recipes you have everything for show in green. Household members in a cabin with central storage also count stored items. Station screens have a recipe button that fills the station from your inventory, skipping named and customised items. Inside a cabin, only the household can use the stations.

Install a Kitchen Book through **Books**, then fund the purchase in the **Kitchen** category. It needs a 5×5 main room and adds an empty 5×5 kitchen south of the east corridor, lit by two hanging lanterns. Owners and residents furnish it with their own stations. Once central storage is installed, every cooking station inside the kitchen draws on it:
- The recipe button fills the station from storage first, then your inventory.
- It also gives the stove or oven an empty-slot top-up of the longest-burning fuel at the recipe's heat.
- Displaced items and shift-clicked outputs go to your inventory, then storage.

Each transfer is recorded before it happens, so a crash completes it or undoes it, never both. For development, use `/give @s portable_pocket_cabin:kitchen_book`. [Kitchen screenshots](screenshots/cabin/kitchen) show the room, a furnished kitchen, and a fill from storage.

The [cooking book](.workflow/cooking/book) describes the full cooking design, including later stations and processes.

The registry uses schema 10 for household roles, centered interiors, and connected corridors. Earlier schemas are rejected without rewriting the save. Back up an older world and create a new one; for development, replace the world with `just fresh-world`. New cabins begin with solid walls.

Cabins deploy in the Overworld, Nether, or End, and their protected interiors run only while deployed. Installed windows reflect the cabin's dimension, time, weather, or inactive state.

## Persistence and safety

Packing moves the entrance but keeps the cabin interior and its contents in place. Ordinary interior blocks pause while the cabin is packed. One cabin can have only one active exterior. Deployment rejects blocked or unsafe sites without clearing terrain. Packing removes only cabin-owned exterior blocks.

Packing stops if an occupant has no safe evacuation destination or the packed item cannot be delivered. A player who logged out inside an inactive cabin returns to a safe destination on login. If the exterior or packed item is lost, an operator can inspect and recover the cabin without deleting its interior.

**Receiving mail.** Install both central storage and lounge access. Anyone can send to the deployed cabin using the copper block beside its exterior door, or beside its door in the shared lounge. Click a stack in your inventory to preview the delivery, or right-click for one. Click the green dye to confirm. Closing without confirming keeps the items.

The owner opens **Inventory → Inbox** in central storage or uses the lounge copper block (crouch there to send). Click a stack to collect it, or right-click for one. If the selected amount cannot fit, nothing moves. The 27 mail slots stay separate from storage and travel with the cabin. Only the owner can see or collect deliveries.

Sleeping in a cabin bed makes it the owner's cabin home. If that bed is unavailable, respawning tries the current exterior, then a safe position near the death site for an inactive cabin. The last campsite and Overworld spawn remain fallbacks. A resident can sleep without changing their own home.

Each player has one household role in each cabin: its owner, a resident, or a guest. Anyone can enter a deployed cabin. Residents use household facilities, storage, rooms, and upgrade funds. Only the owner installs or reverses upgrades and changes the household. Guests can use the exit, inspect upgrades, and eat or drink. They cannot change blocks, open interior inventories, interact with entities, use other items, or drop or collect items inside the cabin. A role in one cabin gives no access to another.

Normal player commands are:

```text
/cabin status
/cabin resident add <player>
/cabin resident remove <player>
/cabin household list
```

The owner can change residents while the cabin is deployed or packed. A new resident must be online or have joined this server before. A removed resident becomes a guest immediately.

**Shared lounges.** Once your main room is 5×5, find **Lounge connection** in the Cabin tab. Each owner buys the upgrade once for 8 obsidian, 4 amethyst blocks and 1 iron door. With both cabins deployed, one owner runs `/cabin lounge invite <owner>` and the other runs `/cabin lounge accept <owner>` within two minutes. Any member owner can invite another unconnected owner, up to eight cabins.

Use the iron door at the end of the east corridor to visit the lounge. The labelled doors lead to deployed cabins. **Everyone visiting the lounge can build, remove blocks and open shared containers there.** Keep private supplies in your own cabin. Entering a different cabin checks your role there. Use `/cabin lounge exit` for a safe way out if a door is blocked.

Run `/cabin lounge` to see your membership and room number, or `/cabin lounge leave confirm` to disconnect your own cabin. You keep the upgrade. The last owner to leave can bring the room and its contents back with `/cabin lounge restore <number>` while their cabin is deployed and unconnected.

The lifecycle commands `/cabin preview`, `/cabin deploy`, and `/cabin pack` remain available only to operators for debugging and recovery. The [material profile code](src/main/java/dev/portablepocketcabin/CabinMaterialProfiles.java) validates version 1 profiles. [Profiles](src/main/resources/data/portable_pocket_cabin/portable_pocket_cabin/material_profiles) give datapack examples.

Central storage requires a Storage Cabin Book. The owner opens the interior Lodestone, selects Books, places the book in the input slot, and clicks Install Book to reveal all six capacity levels. Fund and install the first level in the Storage tab. The protected bookshelf on the opposite wall opens storage for owners and residents. The browser provides Search, Creative categories, Miscellaneous, and Inventory tabs. Fill moves eligible missing materials from storage into the selected upgrade fund.

[Identical items](screenshots/cabin/storage/cabin-storage-identical.png) share a total even for tools, buckets and potions. Names, damage, enchantments and all other item data must match. Capacity and withdrawals use ordinary Minecraft stack sizes. Existing worlds convert to the grouped save format on their next save. Back up your world before upgrading if you may want to return to an earlier version.

**Liquid storage.** Install a separate [Liquid Storage Book](screenshots/cabin/books/cabin-books-liquid-storage.png) to add a [bucket tab](screenshots/cabin/storage/cabin-storage-liquids.png) to central storage. All liquids share one meter. Storage levels 1–6 hold 64, 256, 1,024, 4,096, 16,384 and 715,827,882 buckets respectively. One bucket equals three bottles. Hover over the meter for the exact total.

- Deposit ordinary filled containers to store their contents and return the empties to item storage. This includes water buckets and water bottles, milk, lava, honey, blood, juices, oils, vinegar, dairy and bottled cooking ingredients. Finished potions and customised items stay intact. If either the contents or empties cannot fit, storage tries to keep the original items.
- Owners and residents can search the tab or use the arrows and mouse wheel. **Fill** spends one matching empty from your inventory or storage and puts the filled item in your inventory. **Drain** empties one matching container from either location. Water has two views, one for each container size.
- Owners can switch **Auto** off for individual liquids, **Lock** a supply against automatic use, or set a **Reserve** and a **Collect to** limit. Zero removes the collection limit. The limit applies to automatic collection such as bleeding carcasses. Players can still deposit more. Shift-click the adjustment buttons to change 64 containers at once.
- Kitchen automation can pipe water and oil directly into cooking stations. Butchery can collect blood directly and falls back to bottles. Recipe fills, loadouts and furnace fuel use real empty containers from storage to draw bottled ingredients or lava. Furnaces use stored lava as fallback fuel and automated jobs return the actual bucket when there is room.

Operators can give the books with `/give @s portable_pocket_cabin:storage_book` and `/give @s portable_pocket_cabin:liquid_storage_book`.

### Personal entry loadouts

The owner installs one **Loadout Book** in **Cabin Upgrades → Books** for the whole household. Buy it from a book vendor or place a special order. Each cabin needs its own book. Installing the book before storage is fine. Once both are installed, open **Central storage → Inventory → Loadout**.

Each player leaves real items in the upper grid to keep a personal loadout. There is no extra amethyst fee. For a target of 32 torches, deposit 32 torches and keep a separate supply in storage for refills.

1. Select an item below, then click a destination above to leave a stack or right-click to leave one. Shift-click a lower slot to move its stack to the corresponding position above. The lower grid previews what you will carry after saving.
2. With no source selected, click an upper stack to take it back, or right-click to take one. Select the same source again to deselect it.
3. Choose **Ignore**, mark empty upper slots, then click **Done**. A red barrier means the corresponding player slot stays untouched on entry, even if it contains an item needed elsewhere. Right-clicking an empty upper slot also toggles this setting. Take back a deposit before ignoring its slot.
4. **Save & use** commits the transfers and enables automatic refresh. **Pause** saves the transfers and disables refresh. **Reset** reverts unsaved changes. Closing without saving cancels edits.

On entry through the front door or a connected lounge, the cabin fills target slots using carried items and then available storage. Deposits stay in the editor. Empty, unmarked positions are cleared. **An empty active layout stores everything removable outside ignored slots.** A former resident can use `/cabin auto reclaim` with free inventory space to collect personal deposits. Old copy-based layouts start empty and disabled after updating. Existing paid layouts wait for book installation. Until then, use `/cabin auto reclaim` to take back the deposited items.

The cabin respects locked armor and automatic withdrawal reserves. Gear can have different durability, while enchantments, names and other components must match. A shortage leaves a gap. If the extras cannot fit, the entire swap is skipped. Open the **Just removed** hopper tab in storage to find the item types from your latest deposit. It shows current shared quantities. Withdraw items normally and update your plan or pause it to keep them on the next visit.

[Book installation](screenshots/cabin/books/cabin-books-loadout-preview.png) · [Editor](screenshots/cabin/storage/cabin-storage-loadout.png) · [Ignored slots](screenshots/cabin/storage/cabin-storage-loadout-ignore.png) · [Just removed](screenshots/cabin/storage/cabin-storage-just-removed.png)

### Room automation

Open **Central storage → Inventory → Automation**. You can also sneak-use a crafting station, a smelter, the block under the greenhouse entrance or the grove planting board. These shortcuts open the same [Automation Control Panel](screenshots/cabin/automation/cabin-automation-stock.png). The owner changes settings and places orders. Residents can inspect progress, request one-off orders for active potions and use the crafting commands below when the full order can be reserved immediately. Guests cannot access storage or automation.

1. Install central storage and the corresponding room. Buy a **Crafting, Smelting, Harvest, Replanting, Grove, Enchanting, Repair, Kitchen, Butchery or Brewing Automation Book** from a book vendor, then install it in **Cabin Upgrades → Books**. For a new Crafting, Smelting, Harvest, Replanting or Grove book, the owner selects **Activate automation** in Craft, Smelt or the corresponding Garden action. Activation is included with the purchased room. Existing room unlocks are retained.
2. For crafting and smelting, make the product yourself first. The list uses your Minecraft crafted-item statistics, including manually collected furnace output. Choose a fixed-output recipe, put plain finished samples in central storage and confirm **Learn**. This consumes the displayed payment once for that recipe in this cabin. Unstackable equipment, diamonds and netherite ingots cost one. A batch yielding four or more costs 20 samples. Other recipes cost four. Servers can override individual prices in `config/portable-pocket-cabin-automation.properties` with entries such as `minecraft\:torch=20` and `minecraft\:diamond_pickaxe=1` (1–64, restart to apply).
3. **On demand** allows one-time orders of 1–64 batches and lets other jobs request this recipe as an intermediate. **Keep stock** also starts an order when storage drops below Min, then runs to Max. **Disabled** blocks production. Hold Shift with a plus or minus button to change by 16. One recipe per product can own a stock target. If several intermediate recipes are equally suitable, automatic restocking pauses. Mark a preferred ingredient or disable competing recipes. Use `/cabin auto status` for the committed plan and completed stock batches.
4. Cycle through ingredients and mark the alternatives you want. **Preferred** tries marked items in storage first. **Restricted** accepts only the marked alternatives for each group you marked. Choosing oak for sticks leaves other required ingredients unaffected. **Automatic** permits all unprotected alternatives.
5. The panel shows the current step, remaining batches and the reason a job is waiting. **Cancel** leaves completed outputs in storage. Cancelling an automatic refill switches that recipe to On demand.

Use `/cabin auto preview craft minecraft:stick 4` to see the route, inputs, steps, returns, space and work time for four batches. Replace `preview` with `run` to place the order. The owner can also preview smelting with `/cabin auto preview smelt minecraft:iron_ingot_from_smelting_raw_iron 8`.

For example, enable the recipes for unpacking raw iron, blasting raw iron and making an iron trapdoor. With a raw iron block and coal in storage, try `/cabin auto preview craft minecraft:iron_trapdoor 1`. The table unpacks nine raw iron, the blast furnace processes four and the table makes a trapdoor. The cabin deposits the trapdoor and five unused raw iron together.

A chain reserves materials, fuel and enough storage for each stage before it starts. Other jobs cannot spend the reserved items. A plan can contain up to 128 operations. Restocks plan one final batch at a time. Use `/cabin auto status` to check the current step. If a delay lets the furnace cool and the order pauses for fuel, cancel and preview again with fresh fuel available.

Cancelling a table-only order returns its original materials. Cancelling a mixed order returns the unused materials and completed items still held by the order. Check the physical furnace for any load already handed over. Taking its output yourself ends the chain without creating a replacement.

With Min 32 and Max 128, 32 torches sit idle. Taking one starts 25 batches of four. The cabin keeps all 131 torches. It uses existing sticks before making more, and can make missing planks from logs when both intermediate recipes are learned and enabled. A single order inherits its priority through the chain. Manual orders run ahead of automatic refills.

**Storage rules.** The cabin remembers plain Minecraft and cabin item types deposited by players, so their settings remain available in Storage even after the last stack leaves. This does not teach a recipe. Ctrl-click a stored item to open its settings. **Protected** blocks production, fuel and entry refills for that item type. **For loadout** allows entry refills to draw even from the **Keep** reserve. Unprotected items respect reserves. Manual withdrawals remain available. Named, enchanted, customised stacks and special cabin items are excluded from production automatically. Select **Protected** beside Search to find protected items. Settings persist when stock reaches zero.

**Unpack** starts enabled. Player deposits and entry transfers separate the contents of a shulker box or bundle from its empty container, preserving item data. If the contents and empty container do not all fit, the original container stays packed. Disable unpacking to store filled containers intact.

**Timing.** Deployed cabins work even while their owners are offline. After packing, queued work catches up on redeployment using elapsed server game ticks. Sleep and time spent with the server stopped add no progress. The server processes at most 32 one-second slices per cabin per check. It rechecks stations, stock, reserves, fuel and space. Manual users take priority. Automatic smelting loads one input and the fuel it needs into a free furnace or blast furnace. Open the furnace to see the actual slots, flame and cooking progress. The cabin collects the finished item from the output slot and reuses remaining heat in that furnace. Taking the result yourself counts toward a one-time order. Removing the input interrupts the batch. Cancelling leaves any loaded items in the furnace. If storage fills, the result stays in the output slot until it fits. Blast furnaces take half the time and use the same fuel per ingot. Garden drops land in the room.

#### Kitchen and butchery automation

Install the kitchen and central storage. Buy the **Kitchen Automation Book** or **Butchery Automation Book** from a vendor. The owner installs each independently through **Cabin Upgrades → Books**. Open [Automation → Kitchen](screenshots/cabin/automation/cabin-automation-kitchen-access.png) or sneak-use the block below the kitchen entrance. A sneak-click with an empty hand on an empty kitchen station also opens its controls. Residents can inspect the settings.

Use [Upgrades](screenshots/cabin/automation/cabin-automation-kitchen-upgrades.png) to buy one tier at a time from unreserved storage materials. Hover a recipe title in the [cookbook](screenshots/cabin/automation/cabin-automation-kitchen-cookbook-tooltip.png) to see its tier, ingredient and step requirements.

| Kitchen tier | Active recipes | Ingredients | Steps | Amethyst shards |
|---|---:|---:|---:|---:|
| I | 2 | 3 | 3 | 2 |
| II | 4 | 5 | 5 | 4 |
| III | 6 | 7 | 8 | 8 |
| IV | 8 | 10 | 12 | 16 |
| V | 12 | Unlimited | Unlimited | 32 |

For dishes with requested tastes, switch [Season off](screenshots/cabin/automation/cabin-automation-kitchen-season-off.png) to [Season on](screenshots/cabin/automation/cabin-automation-kitchen-season-on.png) after depositing samples. The setting is saved per recipe and starts off. Each new batch uses up to two available seasonings that improve quality, preferring fewer items for the same score. The kitchen respects protected stock and reserves, returns empty bottles, and leaves intermediate products plain. If no seasoning fits, normal orders cook plain. Stock targets count plain, seasoned and well-balanced versions together.

For a skillet or grill dish with a separate **Season** recipe, choose that recipe to finish plain food at the prep counter. These orders wait for a matching seasoning and count only finished, seasoned food toward their stock targets. Supply the cooked item yourself or let the kitchen prepare it.

Put **ten plain finished items** in central storage. Under Recipes, select the dish and [confirm the deposit](screenshots/cabin/automation/cabin-automation-kitchen-deposit.png). The list starts with active recipes, then products in storage. All ten stay separate from usable stock. **Retrieve 10** stops that recipe and frees its slot once storage can accept the entire deposit. Cancelling leaves any loaded items at the station.

- Order 1–64 batches, produce on demand for another recipe or [maintain minimum and maximum stock](screenshots/cabin/automation/cabin-automation-kitchen-stock.png). The progress bar tracks the current step. Alternative ingredients support automatic, preferred and restricted selection.
- Supply any intermediate by hand. The kitchen uses stored ingredients first. It can chop, roast, grind and perform other simple steps on demand. A missing compound ingredient needs its own deposit for automatic production. It counts once as an ingredient and once as a sourcing step. Water, fuel, containers and tools still need to be supplied.
- For onion soup, one tier II slot lets the kitchen chop and caramelise onions, use your bottled beef stock and simmer the soup. Deposit ten beef stocks in a second slot to roast bones, simmer stock with vegetables and strain it automatically. Storage receives the pulp and empty containers.
- Provide the actual workstations in the room. Heated vessels use stoves and the appropriate fuel. Pots take water buckets or bottled oil. Knives wear with use. Worked stations take one action per second. Recipes requiring direct sunlight still need a clear sky. Manually filling or emptying a working station can interrupt its job.

**[Butchery](screenshots/cabin/automation/cabin-automation-kitchen-butchery.png)** works independently of cooking slots. Enable each species separately and set how many dressed carcasses or whole fish to keep. Only supplied carcasses and fish are processed. No animals are bred or slaughtered.

| Tier | Added operation | Iron ingots |
|---|---|---:|
| I | Cut dressed carcasses with a cleaver and prepare fish with a knife on the butcher block | 2 |
| II | Use the hanging hook to skin, scrape or pluck prepared carcasses | 4 |
| III | Scald fresh pigs and birds with a pot, water and low heat | 8 |
| IV | Optionally collect blood before dressing or scalding when bottles are available | 16 |

The kitchen knife and cleaver have 250 durability. Supply enough uses to complete each cut. The worker preserves the animal's parts, including coloured wool, hides and feathers. If storage cannot fit the outputs, the carcass waits at the station. Disable processing to take over manually.

#### Enchanting and automatic repairs

Install central storage and the enchanting room. The owner installs each automation book separately in **Cabin Upgrades → Books**, then opens **Automation → Gear → Upgrades** to [confirm purchases](screenshots/cabin/automation/cabin-automation-gear-upgrades.png). Sneak-use the supplied enchanting table for templates or the anvil for upgrades.

**Enchanting Automation Book.** Owners can expand the cabin to 2, 4, 8, 16 and 32 template slots, paying the new total in amethyst shards at each step. These purchases leave manual enchanting and its room tiers unchanged.

1. Choose **Templates → New template** and select a type of gear from inventory, storage or a learned recipe. A template uses the cabin's knowledge. Saving one costs no equipment.
2. Select compatible enchantments and levels within the room limit. Selecting another level replaces that enchantment. Hover the gear to inspect the result. The [editor](screenshots/cabin/automation/cabin-automation-gear-editor.png) displays shard cost, lapis cost and enchanting time. Each level takes 10 seconds. Higher levels go first at the same prices as manual enchanting, with no XP cost. For example, Efficiency V, Fortune III, Unbreaking III and Mending I take 24 shards, 48 lapis and two minutes.
3. Save to enable **On demand**. Order 1–64 items or choose [Keep stock](screenshots/cabin/automation/cabin-automation-gear-stock.png) and adjust Min and Max. Each template counts its exact finished product. An enabled personal loadout can request a matching missing item on entry. Collect it from storage once ready or let the next entry refill the slot.
4. Production takes a plain, undamaged base item from available storage. If needed, a learned, enabled crafting recipe can make it, including available intermediate recipes. Crafting takes additional time and materials. The cabin rechecks stock and deducts the base item, lapis and shards together when each enchanted item finishes. Items already customized or enchanted stay untouched.
5. The [occupied table](screenshots/cabin/automation/cabin-automation-gear-table.png) displays the gear. Use it to [inspect progress](screenshots/cabin/automation/cabin-automation-gear-order.png). A manual library session already in use gets priority. Cancel a job before editing its template. Cancelling a stock order returns it to On demand. Editing resets the template's targets and mode.

**Repair Automation Book.** The owner unlocks repairs for eight iron ingots. This upgrade works without an enchanting automation book or template slots. It requires the cabin's Loadout Book for individual settings.

In **Loadout**, click the [anvil button](screenshots/cabin/automation/cabin-automation-gear-repairs.png), then click a repairable gear deposit to cycle through off, 25%, 50%, 75% and 100%. Right-click cycles backwards. Choose **Save & use**. On entry, gear below the chosen remaining durability is repaired using ordinary, unreserved repair ingredients from storage. Each ingredient restores up to one quarter of maximum durability. Limited stock allows partial repairs. An absent or busy room anvil skips repairs. This instant step uses no XP and preserves names, enchantments and other custom data. It affects the item in your refreshed loadout, never the paid deposit or ignored and locked slots.

#### Automation commands

Commands remain available inside the deployed cabin. Use `/cabin auto status` for orders, `/cabin auto cancel craft` to clear crafting orders or `/cabin auto reserve 16` while holding a plain item. Zero clears a reserve. Kitchen orders use the panel. Legacy cook commands and unpaid cook jobs are retired.

| Capability | Example | What happens |
| --- | --- | --- |
| craft | `/cabin auto run craft minecraft:stick 4` | Run four crafting table recipes and return remainders. |
| smelt | `/cabin auto run smelt minecraft:iron_ingot_from_smelting_raw_iron 8` | Use an idle furnace or the matching blast furnace for blasting recipes. Lit fuel burns down normally. |
| enchant | `/cabin auto enchant` | Open the equipment automation panel. |
| harvest | `/cabin auto run harvest 12` | Pick up to twelve ripe crop blocks in the greenhouse, waiting for more to mature when needed. |
| replant | `/cabin auto run replant 12` | Harvest and pay one seed or crop from each yield to replant wheat, carrots, potatoes or beets. Use this instead of harvest when you want to keep growing. |
| grove | `/cabin auto run grove 3` | Fell three straight trunks capped by natural leaves on the managed planting grid. The existing grove replants them. Keep decorative trees off these spots. |

Cancelling a smelting job stops automatic collection. Check the furnace for remaining items and collect its output manually. Lit fuel continues burning. Automatic collection leaves furnace experience for manual collection. Available fuels are coal, charcoal, sticks and blaze rods. For more planned features see the [automation review](.workflow/automation.md).

## Development

Requires JDK 25 or newer. See the [release checks](docs/release-checks.md), [optional mod compatibility](docs/optional-compatibility.md) and [Survival progression costs](docs/survival-balance.md). Back up your world before updating. Older builds cannot restore crafting materials held by an in-progress order.

Shared corridor support is available for room features. A first room installation adds its complete north, west, or east corridor for free. The west passage includes the livestock bend. Corridors have 3×3 clear interiors and 1×2 entrances. Their protected walls stay closed at uninstalled room positions. Room features own purchases, facilities, dimensions, and room upgrades; B-0005 adds no room offers.

Main-room expansion moves installed wings and their contents outward. It requires online occupants to return to the main room. Recovery snapshots preserve supported blocks, inventories, scheduled updates, animal identities, and cabin-home beds. Moving spaces stay closed and paused until recovery finishes. Ordinary containers, decorations, livestock, pets, boats, and basic minecarts are supported. Contents with unsupported external state, mod contents, leashed entities, extended pistons, split objects, and blocked destinations prevent expansion. Saved palette materials remain supported as generated structure.

```sh
./gradlew build
./gradlew runServer
```

The build runs server-side GameTests and headless dedicated-server startup and reload checks. The [GameTests](src/gametest/java/dev/portablepocketcabin/PortablePocketCabinGameTest.java) validate cabins, crafting, expansion, and upgrades. The corridor checks save interrupted and committed expansions, then verify recovery in a separate server process. Run them separately with `./gradlew runCorridorReloadTest`. Greenhouse checks verify interrupted room expansion and growth catch-up across separate server processes with `./gradlew runGreenhouseReloadTest`. Enchanting checks verify interrupted upgrades, knowledge, displaced contents, packing, and redeployment with `./gradlew runEnchantingReloadTest`. Smelting checks install all three levels, displace a container, verify a furnace transfer across a restart, and move the room with a main-room expansion. Run them with `./gradlew runSmeltingReloadTest`. Arboretum checks build every grove size in the real dimensions, open it into the woodland, keep trees inside the walls, and verify planting, drops, landmarks, woodland reclamation, packed catch-up, and the door moving with the main room across a restart with `./gradlew runArboretumReloadTest`. Development-world operators also have these inspection and recovery commands:

```text
/cabin create [player]
/cabin list
/cabin inspect <uuid>
/cabin visit <uuid>
/cabin reconcile <uuid>
/cabin recover-item <uuid> <player>
/cabin visit-test
/cabin leave-test
```

Run the Fabric client GameTests separately with a working graphical display:

```sh
just test-client
# Or: ./gradlew runClientGameTest
# Book vendor, order preview and receipt:
PPC_TEST_BOOKSTALL=1 ./gradlew runClientGameTest
# Book installation and screenshots only:
PPC_TEST_BOOKS=1 ./gradlew runClientGameTest
# Smelting room and furnace panel only:
PPC_TEST_SMELTING=1 ./gradlew runClientGameTest
# Stable construction, doors, hitching post, breeding, cargo, transfers and packing
PPC_TEST_STABLE=1 ./gradlew runClientGameTest
# Build and stock all four pools, walk the stairs and check local controls
PPC_TEST_AQUACULTURE=1 ./gradlew runClientGameTest
# Livestock, greenhouse bees and the management board
PPC_TEST_FIREPLACE=1 ./gradlew runClientGameTest
PPC_TEST_FURNITURE=1 ./gradlew runClientGameTest
PPC_TEST_HERD=1 ./gradlew runClientGameTest
# Alchemical garden and cultivation
PPC_TEST_ALCHEMY=1 ./gradlew runClientGameTest
# Potion room, stand and brewing controls
PPC_TEST_BREW=1 ./gradlew runClientGameTest
# Adopt, protect, visit, disconnect and release
PPC_TEST_HOUSE_CAT=1 ./gradlew runClientGameTest
# Follow the owner into the grove, test blocked recall and return
PPC_TEST_CAT_GROVE=1 ./gradlew runClientGameTest
# Restart with one cat at a packed host and one in the arboretum
./gradlew runCatVisitReloadTest
# Cat poses, gesture synchronization and render captures
PPC_TEST_CAT_MOTION=1 ./gradlew runClientGameTest
# Cat wake-up stretch with pose captures
PPC_TEST_CAT_STRETCH=1 ./gradlew runClientGameTest
# Live windows with an integrated server, then a dedicated server
PPC_TEST_WINDOW=1 ./gradlew runClientGameTest
PPC_TEST_WINDOW=1 PPC_WINDOW_DEDICATED=1 ./gradlew runClientGameTest
./gradlew runBrewingReloadTest
# Mail delivery, storage access, and owner collection only:
PPC_TEST_MAILBOX=1 ./gradlew runClientGameTest
PPC_TEST_LOADOUT=1 ./gradlew runClientGameTest
# Gear templates, room display, personal repairs and central controls
PPC_TEST_GEAR=1 ./gradlew runClientGameTest
# Arboretum walk-through and screenshots only:
PPC_TEST_ARBORETUM=1 ./gradlew runClientGameTest
# Woodland around the grove, opened grove and orchards:
PPC_TEST_WOODLAND=1 ./gradlew runClientGameTest
# Regenerate every screenshot, including vanilla references:
just screenshots
```

The [client test](src/gametest/java/dev/portablepocketcabin/PortablePocketCabinClientGameTest.java) creates a fresh world and cabin. It opens the server-synchronized upgrade screen and checks missing materials, partial funding, readiness, and installation confirmation. Screenshots use a 1280×800 window, GUI scale 3, a fixed cabin palette, and a fixed cursor position. They are saved under `build/run/clientGameTest/screenshots/`. The test leaves development saves untouched.

`just screenshots` captures all cabin screens, exterior views, vanilla crafting stations, and vanilla creative inventory in one run. It overrides the individual capture filters and copies the results into the top-level [screenshots](screenshots/README.md) folder after the tests pass. Images are grouped under `screenshots/cabin/` and `screenshots/vanilla/`, with an index linking every capture. Keep screenshots there and link to them from experiment notes. Their paths stay stable across runs, and later tests can clear build output without removing them. The command requires Python 3 and automatically uses Xvfb when no display is configured.

On Linux without a display, install Xvfb and run `xvfb-run -a ./gradlew runClientGameTest`. Client tests are separate from `build`, so the existing server checks can still run without graphics. Screenshots are captures for visual review; no regression baselines have been accepted yet. Fabric supports fuzzy comparisons through `ClientGameTestContext.assertScreenshotEquals` when an inspected baseline is ready.

`visit-test` creates a 7×7 smooth-stone safety platform in the otherwise empty pocket dimension. `leave-test` returns to the Overworld spawn.

For a headless dedicated-server smoke check:

```sh
./gradlew runStartupTest
```

The server stops after initialization and logs `DEDICATED_SERVER_STARTUP_TEST_PASSED` once the pocket dimension and registry are available. The full build also reloads that world and checks recovery, persistence, packing, redeployment, and cell allocation.

Cabin near-death respawn distance defaults to 128–256 blocks. Operators can persist different bounds with the namespaced gamerules:

```text
/gamerule portable_pocket_cabin:respawn_min_distance 128
/gamerule portable_pocket_cabin:respawn_max_distance 256
```

If the maximum is configured below the minimum, the effective maximum is clamped to the minimum; `/cabin status` reports the effective range.

### Local server and Prism client

The development launcher uses `itzg/minecraft-server` for a persistent local server and Prism Launcher for the client. One-time setup:

1. In Prism, create a clean Minecraft 26.2 instance with Fabric Loader 0.19.5.
2. Give its instance folder the ID `portable-pocket-cabin-dev`, or set `PRISM_INSTANCE` to its existing folder ID.

Then launch both sides and connect directly:

```sh
just dev
```

The mod jar is rebuilt, mounted into the server, and copied into the Prism instance before launch. If the instance lacks Fabric API, `just dev` copies the server's downloaded jar. Useful commands:

```sh
just server                 # start the Docker server and make ofweb an OP
just client                 # launch Prism and join localhost:25566
just client my-instance-id  # use a different Prism instance
just op YourMinecraftName   # enable the development OP commands
just fresh-world            # archive the current world and start a clean one
just logs
just stop
```

The server world persists under `run/server`. `just fresh-world` archives it under `run/world-backups` before generating a replacement. The server defaults to `localhost:25566`, peaceful difficulty, and no natural mob spawning. It grants operator status to `ofweb`; set `PPC_OPS` to a comma-separated list of other usernames or UUIDs. Override local defaults with `PPC_PORT`, `PPC_MEMORY`, `PPC_SERVER`, `PPC_DNS`, `PRISM_ROOT`, `PRISM_INSTANCE_DIR`, or `PRISM_BIN`. The container defaults to public DNS at `1.1.1.1` because host-local DNS stubs may be unreachable from Docker.
