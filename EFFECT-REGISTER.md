# Weather & Effects review · Minecraft 26.3

This is a headless audit of the generation 243 family and the optional 0.1.0 preview. The starting revisions are Weather `0f94123`, World Generator (WG) `4e5f54a`, Core `81ec634`, Mobs `40235c6` and Biomes `ec32505`. The original preview passes the 77 base checks. All 90 checks pass with the follow-up WG 0.14.1 jar `34926997021595F88D93F5A52A436856B5380741188BD13CEDFC5A2DA302DCAD` (pair3). See the [build instructions](README.md) for both test modes.

## How to read the results

**Keep** retains a live effect. **Rebuild** identifies a specific part to repair or verify, with ownership indicated below. **Remove** identifies a redundant path already retired by the preview. No additional visual, audio or gameplay feature was cut here.

WG owns all 46 custom particle definitions. `PlanetClient.onInitializeClient` registers 45 providers and calls `RiverLifeClient.particles` for the river leaf. Source checks found one registry entry and one provider per ID. `ParticleAssetsTests` inspects the two compiled registration methods and resolves 67 distinct sprite paths in the WG and Minecraft jars. The producer column names the emitting code, including optional Mobs consumers marked M. A provider alone would not demonstrate a use.

For each particle the last column records **additional** evidence beyond the asset check. **Life** means an actual provider created a particle, which ran through removal with a stub sprite set, no level and no rendering. **Birth** stops before the first world-dependent tick. **Logic** tests only a named part of the calculation. **Untested** means the behavior still needs a client or a world. All on-screen appearance, real collision, spawn frequency and performance remain untested here. Sampled lifetimes do not certify every input or random roll.

| # | Particle ID | Actual producer or transition | Decision | Headless coverage |
|---|---|---|---|---|
| 01 | glow_worm_drip_hang | GlowWormBlock | Keep | Birth |
| 02 | glow_worm_drip_fall | GlowWormDripParticle, hang expires | Keep | Birth |
| 03 | glow_worm_drip_land | GlowWormDripParticle, fall hits ground | Keep | Birth |
| 04 | quicksilver_drop | QuicksilverDripBlock | Keep | Birth, QuicksilverDropFall surface order |
| 05 | quicksilver_splash | QuicksilverDropParticle, pool or solid hit | Keep | Life |
| 06 | alkali_fly | AlkaliFlies, SpentSalmonBlock | Keep | Birth |
| 07 | sulfur_steam | SulfurSteam | Keep | Birth |
| 08 | spring_steam | SpringSteam, GeyserJet, GeyserVentBlock, VolcanicDepthsAmbience, M VolcanicUndeadFx | Keep | Birth |
| 09 | geyser_spray | GeyserJet | Keep | Birth |
| 10 | vent_smoke | SulfideVentBlock | Keep | Birth |
| 11 | vent_shimmer | SulfideVentBlock, VolcanicDepthsAmbience | Keep | Birth |
| 12 | bioluminescence | BayGlow, ThrownBioluminescence in water | Keep | Birth |
| 13 | bioluminescent_spark | ThrownBioluminescence in air, BottleGlow, BottledBioluminescenceItem, M CombJelly and AnglerfishRenderer | Keep | Life |
| 14 | river_leaf | AutumnLeaves, FallingLeavesRiver, RiverLeafDrift via RiverLeafParticle.option | Rebuild flight, keep float | Logic, real LeafDrift fall → float → fall |
| 15 | sea_foam | Shoreline, RapidSpray, SalmonThrows, M BearThrows, BaitballChurn, BeaverThrows, OrcaThrows, WhaleThrows | Rebuild WG cliff spray sizing | Life, follow-up cliff check |
| 16 | ripple | AfterRain, SalmonThrows, M BaitballChurn, BeaverThrows, HeronThrows, RiverOtterThrows, OrcaThrows, WhaleThrows | Keep | Life |
| 17 | silt | ReddThrows, streambed disturbed | Keep | Untested, requires bed tint |
| 18 | blow | M OrcaThrows, WhaleThrows | Keep | Life |
| 19 | wood_chip | M BeaverThrows | Keep | Birth |
| 20 | fragment | M BearThrows, OtterThrows | Keep | Untested, requires ground tint |
| 21 | breath | Breath, BreathingCaves | Keep | Life |
| 22 | step_grain | Footfalls, FallingDust, WindAir, ReddThrows, M BearThrows, MuskOxThrows, RiverOtterThrows, WildBoarThrows | Rebuild WG crest velocity | Logic, direction and speed. Ground tint untested |
| 23 | step_puff | Footfalls, FallingDust, WindAir, M BearThrows, MuskOxThrows, RiverOtterThrows, WildBoarThrows | Rebuild WG high-speed sizing | Logic, peak lifetime and growth. Ground tint untested |
| 24 | pollen | LivingAir blossom, M SugarGlider | Keep | Life |
| 25 | seed_fluff | LivingAir meadow | Keep | Life |
| 26 | midge | LivingAir swarm | Keep | Life, dispersed swarm only |
| 27 | wisp | MarshGas | Keep | Life |
| 28 | ember | HeatAir, VolcanicDepthsAmbience | Keep | Life |
| 29 | shimmer | HeatAir | Keep | Life |
| 30 | fog | GasHaze, Catchment, Biomes lomas ambient particles | Keep hazard, distant rain and local mist cues | Life, biome spawn untested |
| 31 | glint | ColdAir, Glitter | Keep | Logic, cold-air gate |
| 32 | sun_haze | SunShafts through local openings | Keep | Life |
| 33 | sunbeam | CloudRays through cloud breaks | Keep | Life |
| 34 | rainbow | Rainbows after rain or near WaterfallSpray, IceHalo | Rebuild WG timer and allocation | Logic, geometry, budget split, rollback and level change |
| 35 | aurora | Aurora | Rebuild WG opacity trough | Life, follow-up packed alpha check |
| 36 | bird | Skeins autumn dawn | Rebuild WG timer | Life, clock reset |
| 37 | storm_cloud | DistantStorms when CloudStyleRouter does not own the sky | Keep fallback | Life |
| 38 | rain_streak | RainCurtain, LocalRain, DistantStorms, Catchment, M WhaleThrows | Keep, rain lead owns motion | Logic, wind direction and descent |
| 39 | tornado_debris | TornadoParticles, funnel look 4 and permitted detail | Keep shared type | Logic, FunnelGeometryE near-eye cap |
| 40 | bolt | AtmosphereFlashes, AshFall | Keep | Life, near and distant |
| 41 | ash | AshFall, Biomes volcanic_depths ambient particles | Keep | Life, biome spawn untested |
| 42 | ash_bed | AshFall | Keep | Life |
| 43 | ash_billow | AshFall, cold plume | Keep | Life |
| 44 | ash_billow_lit | AshFall, lit plume | Keep | Life |
| 45 | lava_spatter | LavaFountain, VolcanicDepthsAmbience | Keep | Life |
| 46 | volcanic_haze | VolcanicHaze | Keep | Life |

The optional Mobs mod is the only producer for 18–20. Preserve them when testing just Core and WG. The original WG `ParticleSettings` lists 41 typed entries and a separate tornado debris switch. Review settings for 43–46. In particular, `VolcanicDepthsAmbience` checks the ember switch for spatter while `LavaFountain` emits it directly. These are settings questions, not evidence of unused assets.

## Other effects and transitions

The client registration census found 56 implementations of `AirEffect` installed once each. WG `PlanetClient` supplies 45, Mobs `CheesefriesMobsClient` supplies ten and `WildBoarRenderer.layers` supplies one. `Air.tick` reads the weather, calls voices, updates the camera and wind layers, then budgets particle requests. The entries below include vanilla particles, meshes, data, and other effects that a JSON census would miss.

| # | Effect and caller | Decision | Headless evidence or remaining gap |
|---|---|---|---|
| 47 | River sprites and surface tint, PlanetClient → RiverWaterRender.look → WeatherVisuals, RiverCurrentView.receive → RiverWaterLook.needsRemesh | Rebuild sparse highlights, keep velocity, UVs and currents | Tested packed bytes, bands, alpha, column bounds, lip, absent layer and resend logic. Follow-up tests cover water above and zero reads for inactive bands. Actual meshing untested. |
| 48 | Surf, moving whitecaps, standing waves, eddies, sheen, glints and swash, SurfLevelRendererMixin → SurfRenderer → Core SurfMesh and SurfLook | Keep, inspect independently of 47 | Tested synthetic inland field at three breaking levels. Ocean and shore composition untested. |
| 49 | Rapid and waterfall splashes, RapidSpray → RapidSprayModel, Shoreline → AirSurge, WaterfallSpray.tick | Keep, separate cliff foam sizing per 15 | Foam lifecycle sampled. World sampling, splash landing and perceived density untested. |
| 50 | Coastal bank, ground mist, atmospheric visibility, WeatherFogMixin → AirSky → AtmosphereSky → WeatherVisuals.mist | Rebuild continuous horizons | Tested clear/trace/full ramps, overlap, 2–32 chunk examples, actual smoother, night color, short restrictions and density settings. LocalGroundMist yields to atmosphere authority on planet levels. |
| 51 | Underwater color and specks, WaterLight → AirWater, BlueGrottoLight, WaterSpeckMixin | Keep | Tested depth, murk, specks and exclusion of water, lava and powder snow. Blindness and darkness exclusions inspected in WeatherFogMixin. Grotto rendering untested. |
| 52 | Storm gloom, dust and snow walls, AirSky.applyUnscaled, SandstormFogPolicy, BlizzardFogPolicy, WindAir → SandLook → DustWallRenderer | Keep storms, rebuild WG state reset | Tested full storm visibility endpoints. Portal/disconnect, shelter and immersion untested. Check eventDust and cached wall reset. |
| 53 | Airborne leaves, Air.tick → AutumnLeaves.emitLeaves → WeatherClient.carry → FallingParticle.tick, FallingLeavesRiverMixin → FallingLeavesRiver | Rebuild | Tested declaring method, attachment filter, 36 phases × 300 ticks, bearing, reversal, wet fall, bounded shedding, seeding threshold, direct water probe and WG flight adapter. Block collisions and species spawns untested. |
| 54 | Wind streaks, crest grit and devils, Air.tick → WispRenderer and WindAir. Loose ground debris via AutumnLeaves → WindGroundDebris | Keep streaks, rebuild high-wind scaling | Tested WG physical and fallback wind conversion. Field placement untested. Particle 27 is marsh light. Player push via LocalWeatherWind.tick stays independent. |
| 55 | Sky darkening, stars, dry overcast, PlanetClient → AtmosphereSky.tick → LocalSkyWeatherMixin. AtmosphereView receives Core AtmosphereTimeline frames | Keep | Tested cloud smoother entry and exit. Packet intro, stale-frame recovery and weather-clock changes untested. |
| 56 | Style change and recovery, CloudRendererHookMixin → CloudStyleRouter → CloudStyleSwitch. A Vanilla Evolved, B Puffy Voxel, C Soft Volumetric, FAST selects A low | Rebuild WG handover, retain old sky until ready | Tested stub backend readiness, cancellation, context teardown, failure, retry and two-second boundary. GPU uploads, FAST and real frame cadence untested. |
| 57 | Cloud edge and distance, CloudDistanceFade, CloudSmoothing, StyleAObjects, C march. Haze via CloudFog.capture and HazeModel | Rebuild moving edge, keep whiteout, cloud lead owns streaming | Tested CPU opacity at a fixed edge and through 4 → 24 → 4 chunks, and whiteout parity. Mesh cross-fades and marching untested. |
| 58 | Low cloud deck, AtmosphereSky.tick → CloudStyleRouter.lowDeck → AtmosphereSkyMapping.Smoother | Rebuild distance changes, review underside color | Tested 4 → 32 chunks clear and 40% deck across 8 → 32 → 4 → 16. Smoother.tint has no production caller after the hook change. No GPU color claim. |
| 59 | Cloud shadows, AirSky.tick → StormShadowRenderer.tick → ShadowMaskSource, submitted by SurfLevelRendererMixin | Keep | Untested |
| 60 | Snow and hail, LocalSnow → SNOWFLAKE, LocalHail → snow-block chips. LocalPrecipitationEffectsMixin handles vanilla weather cues | Keep, rain lead owns physical rain | Tested wind projection and blizzard descent only. Exposure, impacts and double-spawn suppression untested. |
| 61 | Lightning and funnel illumination, AtmosphereFlashes.tick and StormFunnelRenderer.refresh → VortexFeed, TornadoParticles.tick | Keep funnels, rebuild WG clock selection | Near and far bolt life, debris cap tested. Original renderer queried flashes by game time. Follow-up source uses weather ticks. Live clock divergence untested. |
| 62 | Rainwater, drips and fish rings, AfterRain. Seep bubbles via WaterAir. CaveDripPackets → CaveDrips | Keep | Ripple life tested. Block placement, timing and bubble/drip impact untested. |
| 63 | Puddles and logged vegetation, WeatherSurfaceTints.register. Cover, frost and glaze via WeatherLoggedCoverRenderer and WeatherSurfaceCoatingRenderer | Keep | Untested |
| 64 | Salt-flat reflection, SurfLevelRendererMixin → SalarMirror, shares foam texture | Keep | Untested |
| 65 | Thermal plume drift via PlumeWind. VeldFire draws flame and smoke. MercuryFluidRender and LavaLookRender register via PlanetClient. VolcanoQuakePayload → QuakeShake | Keep | Untested. Camera shake and molten fluid rendering require a client. |
| 66 | Seasonal terrain and leaves, SeasonClient → SeasonalGroundTint, SeasonalFoliageTint, SeasonalPlantModels | Keep existing settings | Untested. Seasonal leaf color off by default is intentional. |
| 67 | Biome skies, water and atmospheric attributes, Biomes worldgen JSON → game environment attributes | Keep configured colors and distances, repair obsolete keys | Data inspection only, see below. |
| 68 | M animal effects, SidewinderRenderer and SnailRenderer → TrackDecals, AnglerfishRenderer lure, HatchetfishRenderer counterlight, CombJellyRenderer, KrillSwarmRenderer, EmberGlowLayer | Keep | Untested apart from shared particle paths above |
| 69 | Weather map, PlanetMapScreen.receiveStorms → drawStorms | Keep | Untested |
| 70 | Weather and ambient audio, AirEffect.voice in Thunder, WindBed, StormAudio, StormRoar, VortexAudio, WindAir, Catchment, Shoreline, AfterRain, LocalHail, BreathingCaves, CaveDrips, BiomeVoices, WaterVoices, VentVoices, M AnimalVoices. VolcanicDepthsAmbience.tick runs separately | Keep | Caller inspection only. No playback or sound changes. |
| 71 | Old speed-class whitening, RiverWaterLook.WHITEN and RiverWaterRender.Whitened in WG 315db17 | Remove, already absent in preview | Source diff verified. Fast clean water must retain biome tint. |
| 72 | Overlapping coastal and dawn fog puffs, old WaterAir steam/bank/coast draws, old low fog billboards and sequential pulls | Remove duplicate paths, already retired in preview | Source diff verified. Retain seep bubbles, local hazards and distant catchment fog. Dawn steam lost its separate particle treatment. Check appearance before accepting that tradeoff. |

## Vanilla particle callers

All rows 73–106 were checked in source only. Actual vanilla spawning and rendering remain **untested**. This list covers explicit `ParticleTypes` references in WG and Mobs client and main Java. The same type can serve unrelated effects. For instance, `cloud` here is a puff, separate from the sky in 55–58. `RiverLeafParticle.riverOptionFor` converts a compatible option to 14 when routing permits. Cherry and pale oak keep their original sprites.

| # | Minecraft type | Caller or converter | Decision |
|---|---|---|---|
| 73 | block | WG DuckweedBlock, GoldPanItem, GreyMudBlock, LocalHail, QuicksandBlock, ReddBlock, Redds, WindGroundDebris. M ArcherfishTargets, BarkStrip, Bluegill, CanyonWren, Cuttlefish, DigSeepGoal, DustRollGoal, Flounder, FreshwaterMussel, GrazeGoal, IbexHornItem, Manatee, Mole, MoleCrab, Octopus, Parrotfish, PocketGopher, RootSeabedGoal, RubTreeGoal, SnowMonkey, Termite, WadeFeedGoal, WallowGoal, Woodpecker | Keep |
| 74 | bubble | WG BoneWormsBlock, GoldPanItem, RiverDecorEmitters, WaterAir. M AmbushGoal, Beaver, BeaverLodgeBlockEntity, ChumGoal, Cuttlefish, GardenEel, HomeGoal, NautilusReef, PaintedTurtle, SnapPreyGoal, SwarmEntity, WadeFeedGoal, WhaleShark, YetiCrabCluster | Keep |
| 75 | bubble_column_up | WG TufaVentBlock, WhaleFallBlock | Keep |
| 76 | bubble_pop | WG FloodEffects | Keep |
| 77 | campfire_cosy_smoke | WG RiverDecorEmitters, VeldFire | Keep |
| 78 | cherry_leaves | WG AutumnLeaves | Keep sprite, rebuild carried flight per 53 |
| 79 | cloud | WG FloodEffects, SteamVentService, VolcanoUnrest. M SnowMonkey | Keep |
| 80 | dripping_dripstone_water | WG HangingCrystalBlock | Keep |
| 81 | dripping_water | WG AfterRain. M Eel | Keep |
| 82 | falling_honey | M BearThrows | Keep |
| 83 | falling_water | WG CaveDrips, SurfaceDewEffects | Keep |
| 84 | flame | WG VeldFire, VolcanicBombEntity | Keep |
| 85 | geyser_base | WG WaterfallSpray | Keep |
| 86 | geyser_plume | WG WaterfallSpray | Keep |
| 87 | geyser_poof | WG WaterfallSpray | Keep |
| 88 | glow | WG GlowWormBlock | Keep |
| 89 | heart | WG Courtship. M Sable | Keep |
| 90 | item | WG ThrownBioluminescence. M Crane, Meat, SableGoals | Keep |
| 91 | item_slime | M Hagfish | Keep |
| 92 | large_smoke | WG GasSnuff, VeldFire, VolcanicBombEntity | Keep |
| 93 | orange_poplar_leaves | WG AutumnLeaves, RiverLeafParticle | Keep sprite, rebuild carried flight per 53 |
| 94 | pale_oak_leaves | WG AutumnLeaves | Keep sprite, rebuild carried flight per 53 |
| 95 | poof | M MarineIguana | Keep |
| 96 | red_poplar_leaves | WG AutumnLeaves, RiverLeafParticle | Keep sprite, rebuild carried flight per 53 |
| 97 | sneeze | M GarterSnake | Keep |
| 98 | snowflake | WG DistantStorms, LocalSnow. M CraterSnowGoal, MuskOx | Keep |
| 99 | splash | WG AfterRain, CaveDrips, FloodEffects, Footfalls, GeyserJet, GoldPanItem, RapidSpray, SalmonThrows, Shoreline, WaterfallSpray. M ArcherfishTargets, BaitballChurn, Basilisk, BearThrows, Beaver, BeaverThrows, BreachGoal, BreathingHoleGoal, BrookTrout, FishingCat, HeronThrows, HomeGoal, Kingfisher, LungeGoal, OrcaThrows, OtterThrows, PaintedTurtle, RiverOtterThrows, SturgeonRunGoal, WhaleThrows | Keep |
| 100 | squid_ink | M Cuttlefish, Octopus | Keep |
| 101 | tinted_leaves | WG AutumnLeaves, RiverLeafParticle | Keep sprite, rebuild carried flight per 53 |
| 102 | underwater | M FreshwaterMussel | Keep |
| 103 | wax_off | WG QuicksilverCinnabarBlock | Keep |
| 104 | wax_on | WG GildedBlock, GoldPanning | Keep |
| 105 | white_smoke | WG SteamVentService. M BeaverLodgeVentBlock | Keep |
| 106 | yellow_poplar_leaves | WG AutumnLeaves, RiverLeafParticle | Keep sprite, rebuild carried flight per 53 |

## Biomes data

The source review covered 69 base biome records and 13 optional animal-spawn variants. Rows 107–112 are data checks only. Natural spawn rates and colors in a running world are **untested**. The values are configured probabilities, including the two volcanic append modifiers.

| # | Effect | Biome records | Decision |
|---|---|---|---|
| 107 | white_ash | crater_lake and volcano .012, peat_bog .0085, gypsum_dunes .0022, yardangs .0016, hyperarid_desert .0011 | Keep |
| 108 | snowflake | ice_shelf .0028, glacier .0022, patterned_ground .0008, thermokarst .0004 | Keep |
| 109 | falling_water and falling_dust | crystal_caves .002 and mercury_caves .0008 with iron block state | Keep |
| 110 | Local fog and ash | lomas .01 uses 30, volcanic_depths .0025 uses 41. salar has an empty ambient list | Keep. Even with zero strength HazeParticle.fog reaches .055 alpha |
| 111 | Water fog distance | blackwater_river ×.4, glacial_flour_lakes and meltwater_river ×.3, muddy_river ×.5, peat_bog ×.55 | Keep underwater visibility rules |
| 112 | Water fog colors | drowned_tower_karst, tower_karst, tepui_summit, tepui_wall, tepui_talus and duplicate in salar | Rebuild five obsolete keys under `minecraft:visual/water_fog_color`, remove salar duplicate. Biomes commit `75786e6` handles these |

## Reproduction notes

- **Water (15, 47–49).** In `RiverIntegrationTests` the strongest packed rapid at all 4,096 coordinates in the 64 × 64 fixture used to brighten every cell. The new band counts are 1,860 unchanged and 755, 738, 743 at 3%, 6%, 9% tint. An inactive band makes no above-water query in the paired WG helper. The fluid color is per surface cell, so exposed side faces can share it. Core's separate sunless flat-water fixture at speed 6 returned mean surf alpha 0, 82.95 and 180.72 out of 255 at breaking fractions 0, .5 and 1. Check the overlay and shore spray separately if a reach still looks white. The old breath provider used launch velocity to grow spray. At vertical input 1 its estimated size at age 85 was about 24.56. The new cliff spray fixture stays under .8 for at most 36 ticks.
- **Fog (50, 56–58).** At range 256 a cloud signal of .00101 used to bring a terrain horizon of 1,024 to about 256. A restricted nine-block view pulled a 2,048 cloud end to about 120 at sea mist .0125. Tests now check each horizon against its own clear value, including the doubled slider. In WG pair2, increasing clear view distance caused 45 hazy ticks. Pair3 yields zero, and .4 deck coverage stays at .4. At two seconds the cold backend stays pending until ready in the switch fixture. Real backend uploads remain a separate check.
- **Leaves (14, 53).** Minecraft 26.3 declares `tick()V` on `FallingParticle`. Only a leaf explicitly released by the crown emitter attaches Weather flight. Full gale shedding at a light breeze and the initial roll jump failed the new fixtures. The chosen 4–17 m/s ramp and eased response still need visual tuning. Only eligible, pre-routed leaves get WG water drift. Remaining flights stop on ground or at actual fluid height.
- **Wind and sky (22, 23, 34–36, 54, 61).** The old force-2 puff formula gave a midpoint size near 11.67 at age 76. Pair3 bounds even the largest tested roll below .8 through expiry. Clock rollback from 100,000 to 0 left sky bow demand at 3.605 and prevented a flock at tick 900 in pair2. Pair3 resets both on rollback and level change, and splits a single rounded rainbow budget. Aurora at phase .3 and strength .8 previously packed a negative alpha as 255 at tick 62. The paired lifecycle test checks packed alpha throughout.

The remaining client review should compare the same viewpoint with the addon on and off, then vary one input at a time. Priorities are rapid edges above and below the waterline, short restrictions at night, slow cloud handovers, crown releases across a crosswind and a riverbank, and world changes during storms. No game, renderer, sound or saved-world tests were run here.
