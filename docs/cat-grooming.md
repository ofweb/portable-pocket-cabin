# Seated grooming

A tame adult cat that sits still in the pocket dimension can lift its left paw, lick it twice, sweep its cheek, then give itself a shorter second wash. The whole sequence takes four seconds at 20 ticks per second. It uses the vanilla model and coat, including the collar. The lick is suggested by the head and paw movement.

The first wash starts after six to twelve seconds of uninterrupted sitting. The delay varies with the cat's identity. If it stays seated, it waits at least 42 seconds after completing a wash before starting another. Standing, walking, lying down, taking damage or entering water interrupts the pose.

The animation runs locally from the time a client observes the cat sitting. Players arriving at different times can see different phases of the wash. It does not change AI, save data or the cat's position.

## Preview

Add `-Dppc.catGroomEverywhere=true` to the client JVM arguments for a repeatable preview in any dimension. Ask a tamed adult cat to sit on dry, level ground and watch its left side. After two seconds of stillness the cat starts grooming. Stand the cat up to interrupt the motion. Remove the flag to restore cabin-only behaviour.

## Test

Run `PPC_TEST_CAT_GROOMING=1 ./gradlew runClientGameTest` on a graphical test machine. The test checks the initial rest, completion and interruption by standing, and saves seated, lick, wash and finished poses under `build/run/clientGameTest/screenshots`.
