# Optional mod compatibility

The dedicated server checks used Minecraft 26.2, Fabric Loader 0.19.5, Fabric API 0.159.0+26.2 and Temurin 25.0.5.1. The checks cover startup and cabin persistence. Individual provider gameplay still needs the checks below.

## Tested combination

The following Modrinth builds ran together. The version strings come from Fabric’s loaded mod list.

| Mod | Loaded version |
| --- | --- |
| [Biomes O’ Plenty](https://modrinth.com/mod/biomes-o-plenty/version/Wh39Z5IZ) | 26.1.2.0.40 |
| [GlitchCore](https://modrinth.com/mod/glitchcore/version/SDUCBYRU) | 26.2.0.0.0 |
| [TerraBlender](https://modrinth.com/mod/terrablender/version/KQix25Qc) | 26.2.0.0.2 |
| [Farmer’s Delight Refabricated](https://modrinth.com/mod/farmers-delight-refabricated/version/J6sAZl6u) | 26.2-3.6.30+refabricated |
| [Tom’s Simple Storage](https://modrinth.com/mod/toms-storage/version/cwif4LaZ) | 2.11.4 |

Fresh startup passed separately with Biomes O’ Plenty and its two dependencies, Farmer’s Delight Refabricated alone and Tom’s Simple Storage alone. Startup and restart passed with all five jars. The cabin loaded 26 wood and 35 door profiles, compared with 12 and 21 in the baseline. The [startup check](../src/main/java/dev/portablepocketcabin/DedicatedServerStartupCheck.java) verifies household roles, interrupted deployment and packing, partial upgrade funds, storage, interior fixtures and redeployment.

**Removing providers can change the world.** On a separate copy made immediately after the seed run, removing all five jars still allowed cabin recovery to pass. Minecraft logged missing biome and block keys and substituted defaults, including for `biomesoplenty:cold_desert`, `biomesoplenty:dead_grass` and `biomesoplenty:desert_grass`. The test cabin used baseline materials. This check gives no assurance that modded terrain, a custom palette or provider items will survive removal.

## Remaining gameplay checks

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

Run the server GameTests with no optional providers. The two checks in `OptionalCompatibilityGameTest` simulate provider absence, a missing block, a changed profile and registry reload. Repeat with each provider and their combination when changing versions. Record exact versions and loader dependencies. On a copied save, test each feature above, save and restart, remove one provider and compare the kit, saved attunement, partial funds and unaffected rooms. Check that blocked actions explain the missing provider or profile. Restore the backup before the next case.
