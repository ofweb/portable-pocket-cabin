# Optional mod compatibility

The development target is Minecraft 26.2, Fabric Loader 0.19.5, Fabric API 0.159.0+26.2 and Java 25. No third-party mod version or combination has a recorded passing run here. The mod works without optional providers.

| Provider | Scope to verify |
| --- | --- |
| Biomes O’ Plenty | Wood and door profiles, world attunement, palette persistence and upgrade ingredient fallbacks |
| Farmer’s Delight Refabricated | Greenhouse cabbage, onion, tomato and rice only |
| Tom’s Simple Storage | Check that external networks cannot see or withdraw central storage |
| Fruits Delight and Alex’s Mobs Continued | No supported profile set or confirmed compatible port |

## Changing or removing a provider

Back up the entire world and the original mods and datapacks first. Use a disposable copy for version changes. Keep the original provider installed for worlds containing its blocks, items or entities. Minecraft may discard missing registry entries before the cabin can recover them. Packing a cabin does not remove its interior or inventory.

A material profile with an absent required mod stays inactive. A missing item or block from a loaded optional provider skips that profile and logs the ID. Invalid mandatory definitions still fail reload. If a kit’s saved wood or door selection no longer matches, placement stops before the kit or world changes. Restore the original provider and profile before retrying. World attunement keeps its original choice. Ingredient fallbacks in new offers do not convert saved palettes or existing contributions.

## Verification

Run the server GameTests with no optional providers. The two checks in `OptionalCompatibilityGameTest` simulate provider absence, a missing block, a changed profile and registry reload. Real compatibility requires separate runs with each provider and their combination. Record exact versions and loader dependencies. On a copied save, test each feature above, save and restart, remove one provider and compare the kit, saved attunement, partial funds and unaffected rooms. Check that blocked actions explain the missing provider or profile. Restore the backup before the next case.
