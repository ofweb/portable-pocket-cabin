# Slow blink

A calm, tamed adult cat in the pocket dimension occasionally closes both eyes. The upper lid does most of the work. The cat holds the eyes shut briefly and opens them a little more slowly. Sitting and standing both work. Lying down, walking away, getting hurt or entering water cancels the motion.

The client waits 6–16 seconds between blinks and animates each for 28 ticks (1.4 seconds at normal speed). This is a cosmetic preview. It has no effect on trust, pathfinding or server state. Viewers can see different timing.

## Preview

Add `-Dppc.catBlinkPreview=true` to the client JVM options. Have a tamed adult cat sit on dry ground facing you. In preview mode all dimensions are eligible and the delay is two seconds. Remove the option to restore the normal timing and pocket dimension restriction.

## Rendering

The render layer follows the current head transform. It samples the fur above and below each eye on the active adult texture, shading the edge of the upper lid. It draws only during a blink. The implementation uses the vanilla adult eye positions and proportions. Resource packs that move the eyes or change the model may need different coordinates.

## Verification

Run the following with a graphical display and the project Java version.

```sh
JAVA_TOOL_OPTIONS="-Dppc.catBlinkPreview=true" PPC_TEST_CAT_BLINK=1 ./gradlew runClientGameTest
```

The test checks the easing curve and the transition to lying down. It captures the open, closed and reopened eyes under `build/run/clientGameTest/screenshots` for visual comparison.
