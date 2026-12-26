# Live cabin windows

Windows in the main room connect to the cabin's deployed exterior. They use the existing purchases, including grandfathered windows. Each of the six positions supports all six tiers. Nothing changes in the save format, collision, receipts, reversals or refunds. Livestock rooms have no windows.

Walk sideways or crouch to change the view. Sneak and use the glass with an empty main hand to toggle a pleated red curtain. Each player controls their own curtains. Leaving the main room, repositioning windows during expansion, or disconnecting resets them. Glass stays sealed. When a view is unavailable, the original coloured panes show the exterior conditions.

## Performance controls

- Set the client JVM option `-Dppc.liveWindow=false` for the original panes. The same setting on the server disables all live subscriptions.
- `-Dppc.windowFps=15` lowers the maximum refresh rate per wall. The default is 30, with a range of 15 to 120. The main game's frame rate is independent.
- Both windows on one wall use different portions of the same view. The camera projection includes the gap between them. Each wall has one colour target, depth attachment, terrain mesh and creature renderer. The target fits inside 512 by 384 pixels.
- At most one exterior target is redrawn per client frame. When more than one wall is visible, the first opportunity to refresh rotates between walls. A stationary view with no changes reuses the previous image. The visible pane or curtain still draws in the room.
- Each pane checks the viewing side, range, camera frustum, managed glass and up to five lines of sight. A narrow sliver may be missed. Stationary probes are cached for up to 100 ms. When the last visible pane on a wall is closed or hidden, the client drops its request on the next client tick.

## Server and network

The same Fabric play packets serve integrated and dedicated servers. The server checks deployment, room bounds, player access and installed windows. It sends a session number and pane layout. Clients can request only a bit mask of walls in that session. They supply no exterior position, dimension or chunk. The server discards requests for other sessions and masks out uninstalled walls. A heartbeat every six ticks keeps an active request alive for up to 15 server ticks. Leaving the room or changing deployment invalidates the session.

The server staggers walls and samples a requested wall once per four ticks, sharing the result across viewers. It examines up to 23 by 20 by 17 block positions plus adjacent face checks. Temporary loading tickets expire after 12 ticks. A wall intersects four to nine chunks. Tickets do not ask for entity simulation. The engine can do additional chunk work, particularly on a cold view. Missing chunks or too many exposed blocks restore the ordinary display.

A wall carries at most 2,048 block draws and eight mob poses. Updates omit matching terrain prefixes and suffixes. A changed span can include unchanged blocks between two edits. Each transmitted draw uses a block-state VarInt and four bytes for position, face mask and light. The server sends no scene packet for an unchanged view. A clear packet discards the previous baseline when sampling stops. No block-entity inventories are sent. The surface data includes a small volume around the opening and is not a strict per-pixel visibility filter.

## Exterior detail

The server selects up to eight visible, supported mobs per wall from loaded exterior chunks. The client draws cows, pigs, chickens, sheep, zombies, skeletons, spiders and creepers. Farm animals retain their registered variants or wool colour and shearing state. The stream excludes players, invisible mobs, names, inventories and entity IDs. Creature poses use the existing sample interval.

Water and lava use the fluid sprites from the active block atlas. Source and flowing blocks use their own fill heights, with a full-height face below another block of the same fluid. Faces between matching fluids are hidden. The client caches fluid geometry separately from creature poses and precipitation.

In wet weather the server samples at most 84 columns per wall. Terrain height limits how far the precipitation falls. The local biome and altitude determine rain, snow or dry conditions. A column costs two bytes and an unchanged weather description is omitted from subsequent updates. The client animates precipitation at up to 10 steps per second per wall, within the existing shared redraw budget. A stationary wet window can redraw without requesting new terrain. Closing the last visible pane on that wall stops animation and sampling.

## Current limits

This is a bounded exterior view. Terrain uses Minecraft block models with approximate lighting, sky and biome colours. The Nether and End have their own sky colours. The sky has dawn, sunset, rain and thunder colours. Liquid surfaces use flat steps and a fixed water tint. Waterlogged blocks, smooth flow slopes, lightning flashes, equipment layers, special block entities and distant scenery are outside this version. Precipitation uses spaced strips, so narrow roof edges can be approximate. Views through transparent obstructions, third-person play, shaders, Vulkan and high-latency multiplayer need further testing. Loading-only chunks may contain stationary animals.

## Verification

Run the following separately in a graphical test environment.

```sh
./gradlew runGameTest runGreenhouseReloadTest
PPC_TEST_WINDOW=1 ./gradlew runClientGameTest
PPC_TEST_WINDOW=1 PPC_WINDOW_DEDICATED=1 ./gradlew runClientGameTest
```

The server tests exercise wire serialization, insertion and removal of terrain, mob appearances, invisibility, fluid blocks, precipitation updates, session messages, four exterior orientations and all 36 combinations of pane position and tier. The client fixture places a cabin facing north, changes a gold block to diamond, moves a cow, closes a curtain, obscures the pane and turns away. It expands to 21 by 21, installs all six 9 by 8 panes, tests paired views and independent curtains, adds a pond, lava and seven more creatures, changes the biome during rain to trigger snow and then dry desert conditions, checks both side walls against distinct blocks and leaves the dimension. The dedicated variant uses a local Fabric dedicated test server and one client.

## Earlier dedicated-server measurements before the weather update

Minecraft 26.2 Fabric on Mesa llvmpipe software rendering, two raster threads, a local dedicated test server and an already loaded exterior. Each case spans 40 game ticks. The single-pane moving cases combine two runs each after warm-up, weighted by rendered frames. Times measure total client frame time. These short trials include normal frame-time variability.

| Moving view | Original glass | Live | Difference |
| --- | ---: | ---: | ---: |
| One tier-one rear pane | 21.22 ms | 22.83 ms | +1.60 ms |
| Six maximum-tier panes installed, four in view across three walls | 22.41 ms | 23.47 ms | +1.07 ms |

The wide view drew 344 pane images over 86 client frames with 86 target refreshes. The two-pane view drew 182 pane images over 91 frames with 46 refreshes and ten server samples. Each moving wide-view server sample averaged 0.338 ms, excluding chunk management. There were 30 samples across three walls in 40 ticks. The unchanged scene generated no new frame packets during those intervals. Closing, obscuring or facing away from the single window produced zero samples and zero refreshes after settling. These results do not predict performance on a gaming GPU, during chunk generation, or with many concurrent players.

## Dedicated-server measurements with weather and creatures

In a repeat of the same software-rendered test, moving past one live pane averaged 22.76 ms per frame over 178 frames. The original glass averaged 20.91 ms over 191 frames. With six installed and four in view, the live version averaged 23.57 ms and the original averaged 24.21 ms. Differences this small in the wide view can reflect run-to-run variation.

With the camera still and two panes visible for 40 ticks, the dry scene needed zero refreshes across 100 frames. The rainy scene with eight mobs and two pools used 20 refreshes across 87 frames. Ten server samples averaged 0.447 ms each during rain. No new scene packets were sent during that interval. The client still sent its normal subscription heartbeat. Closed, obscured and offscreen cases each recorded zero refreshes and zero samples after settling.

A second run with the camera raised for the pool inspection recorded 29.39 ms per frame for one moving live view and 23.74 ms for original glass. The wide comparison was 24.54 ms and 24.07 ms respectively. The server logged a 2.016 second delay around the offscreen test. The rain sample averaged 1.016 ms of server work and used 20 refreshes across 70 frames. These runs show variability under software rendering. A hardware GPU and a busy multiplayer server still need profiling.
