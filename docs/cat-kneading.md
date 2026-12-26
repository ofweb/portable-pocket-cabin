# Cat kneading

A tamed adult cat standing quietly on a bed, wool block or wool carpet in the pocket dimension can knead the surface. The cat settles for 1.5 seconds, then alternates its front paws for four seconds. Its weight follows each paw, and the head dips as the paw presses down. The animation plays once per uninterrupted standing spell.

Walking, sitting, lying down, injury or leaving the soft surface stops the motion. If the cat stretches after waking, it finishes the stretch before settling for kneading. The cat keeps its existing model and texture. This is a local visual effect. Clients observing the cat at different times can see different phases. It changes no AI goals, interaction rules, server data or blocks.

## Preview

To preview outside the cabin, start the client with the JVM option `-Dppc.catKneadingEverywhere=true`. Have a tamed adult cat sit in the middle of a flat patch of wool, then use an empty hand to let it stand. Stay close to avoid triggering following. Wait through any wake-up stretch and the settling interval. Remove the option to restore the dimension limit.

For a reproducible preview, run the following in a graphical test environment.

```sh
PPC_TEST_CAT_KNEADING=1 ./gradlew runClientGameTest
```

The test puts a stationary tamed adult cat in a cabin and captures opposite paw presses in `build/run/clientGameTest/screenshots/knead-left.png` and `knead-right.png`. It checks pose reset between cats, hard flooring, wool, carpet, one-shot timing, sitting, wake-up stretch exclusion and interruption by lying down.
