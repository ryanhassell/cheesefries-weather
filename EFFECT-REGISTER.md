# Weather & Effects review · Minecraft 26.3

This is a headless audit of the generation 243 family and the optional 0.1.0 preview. The starting revisions are Weather `0f94123`, World Generator (WG) `4e5f54a`, Core `81ec634`, Mobs `40235c6` and Biomes `ec32505`. The E2 integration snapshot uses the Weather fixes in `fc84e89` and jar SHA-256 prefixes WG `34926997`, Core `A72D9AB2`, Mobs `FEFE5537` and Biomes `5B7416AA`. The WG jar matches pair3. Core changed since E1.

**E4 passed 164 strict checks** on Weather `6f1f363` using the same four dependencies as E3. The [visual route](VISUAL-CHECKS.md) is ready for a future client pass. E3 passed all 162 strict checks. The E2 snapshot reproduced [16 failures](#e2-reproductions-and-e3-fixes). WG `c1cd1fc` fixed 12, WG `2d1bcfa` fixed both cloud shadow cases, and Mobs `cbebb67` fixed the final two. The combined run used WG `51D05649` and the Mobs team’s local 0.58.0 build `EBDD48F5` with the same Core and Biomes jars. These are SHA-256 prefixes. Rows below describe the combined run unless marked E2.

The original preview runs 135 compatible checks. Use `-PcheckPair=strict` for acceptance against rebuilt dependencies. The [build instructions](README.md) also describe `-PcheckPair`, which records unresolved behavior as `OPEN` without failing the build.

## Wind, missing chunks and camera reset · 22 and 53

**234/234 strict checks passed** on the isolated 26.3 pairing. Only Weather changed. The 26.3 `ClientLevel.hasChunk` returns true unconditionally, including via `LevelReader.hasChunkAt`. The empty client chunk reports void air and empty fluid. The affected Weather hooks now consult `ClientChunkCache` without requesting a load.

* With the camera nearby, 32 fallback leaves in vanished chunks accumulated 1,920 more live ticks and 1,920 block reads over 60 ticks. All 32 floating leaves fell through the simulated missing river, making 1,280 fluid and snow checks over 20 ticks. The corrected paths retire them with zero subsequent block or fluid reads and no outstanding river slots. A real dry bank in a loaded chunk still restarts flight. Normal leaf ticks add one cache presence check, with a second only on a chunk crossing. A 128-block camera jump still drops the fallback before either check.
* After a camera reset the position can belong to the old level. The river path retired 32/32 fresh leaves at that stale position. Now it retires zero while uninitialized and 32/32 with the distant camera active. Loaded and missing neighbors were checked at −16, 0 and 16 in both directions.
* A separate Fabric Knot fixture ran the transformed WG crown and sand emitters with one permitted release per call, synthetic cache results and a stop at the first block read. All 16 calls per emitter reached the block check when loaded. None did with the destination absent or both chunks missing. Source, face and water checks also passed 18 signed-coordinate controls. An independent Knot pass exercised 256 wall-to-water transfers.
* A 128-flight control on seeds 243, 847, 12345 and −431 reversed a dry 18 m/s gust into wet 24 m/s wind and then held calm for 80 ticks. Peak horizontal speed was .13342 blocks/tick, peak one-tick velocity change .03216 and the largest residual flutter .03084. No upward motion or instant reversal. Sixteen bearings and five ground materials capped the wind component of debris launch at .39 blocks/tick before scatter. Keep existing motion tuning. These are headless particle and query counts. Live frame cost and GPU appearance remain unmeasured.

## Waterline and river confluences · 47–51

**227/227 strict checks passed** with the local 26.3 pairing and the previously compiled WG cloud fix. Weather changes only. The headless Fabric probe supplied bed and depth readings to the paired client, ran `WaterLight.tick`, `AirSky.tick` and `AirSky.apply`, and recorded the fog distances and RGBA before device submission.

* At eye Y63.88 → 63.90 → 63.88 in the same silty column, one dry tick reset a settled ten-block fog end to 94.925 blocks on returning to water. With an incoming end of 24 it reset to 23.825. Both now stay at ten. Weather resumes prior strengths only within one block and at most four dry ticks, capped by the new survey. Five and twenty dry ticks keep the regular entry transition. The 80 wet ticks before the exit and 20 after it needed 25 depth and five bed surveys in every case. A 128-block submerged jump retained its single immediate depth and bed survey.
* Clear, silt, tannin and rock flour passed 60 waterline controls with incoming ends 6, 10, 24, 48 and 96 and density options 0%, 100% and 200%. Lava and powder snow controls retained their original distances. At the confluence, WG already eased tint strength but the bed color changed immediately. The largest single-tick blue change from flour to tannin fell from .411375 to .027234. The reverse fell from .330250 to .024547. Endpoints stayed .5420 and .1485. The new color interpolation advances once per game tick and resets on arrival and level change.
* The actual `RiverWaterRender.SurfaceTint` wrapper over 33 synthetic blended biome colors and three active bands preserved alpha and read the base once per sample. In a separate sandy-bank fixture, a tributary met the main flow at a section seam. At draw ranges 16, 32, 96 and 160 the Core `SurfLook.surf` calculation returned 119 highlighted water samples per view, peak alpha 212/255 and zero positive dry samples. Recentring the field 16 blocks and crossing both X0 and the surface by .002 blocks changed no packed alpha. Keep surface tint and foam. These CPU probes do not establish final brightness, face culling from below, or depth behavior on sloped water.

## Cloud draw and terrain streaming · 50, 57 and 58

**Fixed in World Generator `d46ebd4`**. The original local 26.3 pairing passed 217/218 strict checks. `CloudGroundTests.loadedWestPlateauDoesNotDependOnArrivalOfEasternChunks` also failed against the current development source at `97b1731`. Compiling the corrected cloud client class over that same test pairing brought the strict suite to 218/218. A separate focused run passed 9/9 including the WG cache and Style C ground checks. No launcher or game was used.

`StyleACloudEnvironment.ground` calls `GroundSnapshot.Cache.capture` at the effective view radius up to 32. With x ≤ 0 chunks loaded at Y174 and eastern chunks still absent, 80 stationary captures produced the following results. The weather feed holds fog cover at .8 and top at Y220. The fixture passes the captured terrain through `AtmosphereCloudSource.layers` and `SceneSnapshot.TileColumns.Builder`. It samples the same western node again after 20 fully loaded captures.

| Radius | Western node x | Known chunks before → fixed | Available | Node reads before → fixed | Fog Y during streaming before → fixed | Fog Y fully loaded |
| --- | --- | --- | --- | --- | --- | --- |
| 8 | −128 | 153 → 153 | 153 | 63 → 63 | 174 → 174 | 174 |
| 16 | −192 | 215 → 561 | 561 | 0 → 6 | 63 → 174 | 174 |
| 24 | −192 | 215 → 1225 | 1225 | 0 → 3 | 63 → 174 | 174 |

The nearest-first pass can spend all 192 priority reads on repeated misses. The rotating pass previously skipped unknown positions. It now visits every position, including never-read heights, and skips duplicate scans within a capture. The budget stays at 256. WG tests reverse the missing side at radii 8, 16, 24 and 32, check single-read operation, resize the window and verify the old snapshot stays immutable. The sampled 111-block jump is gone. Pixel impact and frequency in multiplayer remain unmeasured.

`CloudDrawTests` separately exercised the shared A/B `StyleAObjects.frame` and `TileStore` draw path with two synthetic six-face meshes on either side of x = 768 and integer stand-ins for device buffers. The old draw persisted during a ten-frame upload delay and a neighbor returned mid-retirement without a hole. During 260 frames at 24 → 4 → 24 chunks with the camera at x = 640 ± .001, only the seven fully out-of-range frames culled the second mesh. It returned without another upload. The largest step in sampled opacity was .08165. No GPU or Style C marching conclusion.

## Local precipitation grid · 38 and 60

**Follow-up with WG `d46ebd4`**. All 221 paired strict checks passed with the corrected ground class. In a separate CPU recording of 26.3 `prepareInstances` with both Fabric mixins, the earlier opacity fix still let adjacent rain faces rotate abruptly. A camera move from x = −.001 to +.001 at z = .5 moved a vertex by .382683 blocks in still air. At radius 10, 156 columns with opacity at least 64/255 on both frames moved more than .05 blocks. Moving diagonally across the same corner affected 254 columns.

The Weather hook now prepares the width vector from continuous camera coordinates alongside the opacity, reusing one object per renderer. At radii 3–10 with and without WG wind, straight and diagonal crossings kept the maximum world-space vertex step below .001 blocks. No column above the same opacity threshold moved more than .05. The centered diagonal control matched vanilla within .00001 blocks. Wind displaced only the upper edge. The probe also repeated the missing-neighbor and fallback checks. The two array redirects depend on the 26.3 renderer reading the direction tables after it packs the color. A bytecode test checks this order. Third-party substitutions of the same lookups and on-screen appearance remain untested.

In 26.3, `WeatherEffectRenderer` normalizes a zero direction for the camera block. A recording vertex buffer saw four non-finite vertices per full grid. At x = −.001 → +.001, z = .5, y = 80 the incoming row also appeared at 127/255 opacity. Weather now skips that invisible quad before sizing the buffers and feathers the camera and outer boundaries. The interior keeps its original intensity. No extra world reads or frame history. The guard uses WG's atmosphere mode and leaves the vanilla fallback unchanged.

All 215 strict checks passed. `PrecipitationEdgeTests` covers signed chunk seams, diagonal travel, missing corners and stationary intensities. A separate local Fabric Knot probe paired WG's `LocalPrecipitationMixin` and Weather's hook on the actual 26.3 `prepareInstances`. The fixture supplied CPU-only terrain and light reads to extraction, called WG's column and splash passes and skipped device setup and upload. Across radii 3–10, full grids emitted 48–440 finite quads. Maximum packed alpha change at the seam was 1/255. Interleaving missing quadrants, an empty grid, wind and reload left surviving colors unchanged and restored the original grid. Turning off the guard reproduced 127 and four invalid vertices. These are buffer checks, with no claim about rasterized pixels, snow impacts or loaded-world timing.

## Trace rain below the canopy · 62

Starting dry with a .12 camera sample, the paired CameraRain kept visible rain off. AfterRain nevertheless fed .07368 displayed intensity to CanopyInterception, which produced .058947 throughfall under full cover for all 120 ticks. Its survey clock advanced on every tick despite an empty canopy. Weather now reuses the existing landing-rain decision for incoming canopy water and the final dry survey check. It leaves the stored water, recent heavy rain, dawn mist and model inputs alone.

Fabric Knot replayed AfterRain.want under eight conditions with supplied cover and fresh weather samples. Hidden trace rain produced zero throughfall and zero survey countdown steps after the fix. An existing shower tapering to .12, visible rain, lightning, freezing rain, small hail and a previously wet canopy all retained their original output for 120 ticks each. The stored-water case fell from .55 to .4407 storage. The survey timer was held above its deadline to count decrements without terrain reads. The result measures eligibility, not actual particles or audible drops.

In separate controls, 512 quarter-block crossings of a wrapped 1,024-block weather window retained active .12 drizzle after .8 rain and cleared on the first zero sample. Both axes, 64 positions each and seeds 243, 847, 12345 and −431 were used. The seeded texture test used the same normalized coordinates on a 32,768-block wrap so individual texture cells varied. Equivalent coordinates matched to nine decimals, with a maximum eight-block step of .000958. This is a controlled wet-to-dry transition. Rain generation, ordinary storm frequency and windward versus leeward climate remain outside the measurement. All 211 isolated strict checks passed.

## Fast graphics and changing cloud distance · 57 and 58

CloudTransitionTests ran a 260-frame control with an active Soft Volumetric deck, two Fast Graphics requests, an intervening cancellation and a pending replacement held past two seconds. The 26.3 style switch kept its original backend until the replacement reported ready and closed the original once. Across 43 distances sampled at quarter-block crossings, the largest opacity change during 24 → 4 → 24 chunks was .09201 per 50 ms. All 210 strict checks passed at this stage. The backend readiness was scripted, so live mesh holes, uploads and shader draws remain unverified. No graphics changes were made.

## Canopy water after travel into clear air · 62

In a bounded 26.3 fixture, 160 ticks at camera rain .8 followed by 180 ticks at zero stopped the primary CameraRain display and landing effect immediately. A 128- or 800-block move still took 3,599 wet ticks, .4324 stored water and .146 throughfall to the dry site. Both canopy drip strengths stayed above the audio eligibility threshold for all 180 ticks. This is local rain memory, separate from precipitation frequency.

Weather now treats a covered long move as a fresh site for AfterRain's existing survey clock. The hook is optional on older WG versions lacking that clock. In Fabric Knot the paired AfterRain.want, voice and CameraRain ran on supplied canopy cover and camera samples. The dry long arrivals retained zero wet ticks, storage and throughfall. Stationary, one-block, 64-block and wrapped 511 → −511 controls kept their cooling canopy for all 180 ticks. A second jump back to rain recorded .789 landing strength and a new 3,600-tick timer even with voice called first. The hook only invalidates client history and does not modify measured precipitation, surface wetness or hazards. Coverage gaps and repeated same-tick calls are covered by AfterRainTravelTests. All 209 strict checks passed. Actual rainfall frequency in natural terrain and audio playback remain unmeasured.

## Wind collisions just before water entry · 53

In a 26.3 RiverLeafParticle fixture a wall stopped a falling leaf at the water's edge. Its horizontal position stopped changing, but LeafDrift inherited the requested wind velocity on the next tick. In the first example this was .0818 blocks per tick into the wall. Even with a .15-block-per-tick current flowing away from the wall, all 32 tested phases snagged on entry. WG holds a snag for at least 60 ticks.

The addon now copies the actual horizontal displacement to the drift state only on clipped axes during an attached flight. The MixinExtras condition always permits WG's afterMove to run. The velocity update has no terrain reads. WG still owns the current, snag test and sink. Across 128 complete trajectories the outgoing-current snags dropped from 32 to zero, both open controls had zero and 26 incoming-current leaves caught. Six glancing hits travelled far enough along the wall to remain free. All matched a separate LeafDrift float step and contact decision.

RiverLeafLandingTests uses Minecraft collision shapes and a supplied river column. Fabric Knot with MixinExtras 0.5.5 also transformed the actual handler and state accessors. Direct calls on transformed particles covered 256 combinations of four wall directions, both flow directions and 32 angles, preserving motion parallel to the wall. All 208 strict tests passed. No live client or terrain was used.

## Low deck departure after a long move · 57

On fbfd484 a covered same-level jump from beneath a dense deck into clear air restored the terrain horizon to 1,024 blocks immediately. The cloud shader still received the previous underside weight. At a 256-block test distance the first haze was .65625 at default density and .71875 at 200%. It differed from the clear destination for 43 and 56 ticks respectively.

Weather now drops the departed weight on a covered jump only when the current low cloud cover and sky darkness cannot generate underside haze at any base height. Missing geometry alone is insufficient. The transformed smoother, AtmosphereSky.underDeckHaze and CloudFrameValues fed a CPU evaluation of cloud_haze with synthetic weather and camera movement. At 128 and 800 blocks, clear destinations had zero stale ticks at both densities. An equally dense destination kept .78125. The stationary and 64-block cases retained their original easing. The sky rain level still eased to .98 on the first clear tick in all four cases. All 207 strict checks passed. This does not measure live mesh or packet arrival.

## Leaf cutoff and distant work · 53

The 26.3 particle group still ticks a live particle after the player travels away. In the carried fallback path, 32 leaves from seeds 243, 847, 12345 and −431 continued for 9,568 ticks and as many explicit block reads after a 128-block move. Weather now checks the initialized camera before stepping a flight. A carried leaf stays full size through 48 blocks, tapers to zero by 64 and retires there. Replaying the move gave zero extra ticks and reads. No vanilla or third-party drops received a flight.

FallingParticle uses an opaque quad. A test drop released at Y28 still showed its full sprite at Y11.113 on tick 300, just before removal. The final 12 ticks now taper its sprite to zero without changing movement, lifetime or collision size. Controls used still air and winds of 5 and 18 m/s. A returning camera restored the original size, paused frames did no work and uninitialized cameras left the flight alone.

RiverLeafParticle already removes its translucent leaves beyond 48 blocks. In a quarter-block camera sweep the largest opacity step was 1.0000. Applying AirBudget.fade over the last eight blocks to the freshly written display alpha reduced it to .0468. A stationary snag at 44 blocks held half opacity for 20 ticks, then respected WG's sink alpha and restored the correct value on camera return. Current, drift, live count and the 48-block cutoff stayed with WG. No additional terrain queries were made for floating leaves. All 206 strict tests and the Fabric transformation smoke check passed. These are headless motion, alpha and work counts. GPU timing and the perceived transition still need a visual pass.

## Low cloud haze during entry and exit · 57

The active route is AtmosphereSkyMapping.Smoother → AtmosphereSky.underDeckHaze → CloudStyleRouter.frameValues → CloudFrameValues.inverseVisibility → cloud_frame.glsl cloud_haze. The mesh and march shaders both use it. A .02 weight step near full cover took the visibility length from 232 to 160 blocks at darkness .70 and normal fog density. At 200% density and darkness .50 the last step went from 489.6 to 160. Cloud haze changed by 5 and 13 of 32 shader steps respectively.

The addon limits the length ratio from a single weight step to 1.18. At fixed lighting, distance and whiteout, this limits the exponential haze change to two steps. No render-time state or extra world reads are required. In Knot, the transformed smoother and real frame values fed a CPU evaluation of the shader at eye Y84, cloud Y104 and distances 64–384. The maximum was two steps for both entry and exit. The .70 case at 100% settled in 53 ticks instead of 50. The .50 case at 200% took 39 instead of 30. The settled values matched. CloudHazeTests also checks all 41 slider settings for timely convergence and clearing. All 201 strict checks passed.

CloudFog.apply is a separate CPU helper with no active cloud style caller in the checked WG sources. Its 239 → 42 red-channel jump when changing from 24 to 4 chunks does not establish a rendered flash. The earlier RGB figures for storm handovers also describe this helper. The experimental change to the cloud fog distance was discarded. Changes in actual mesh coverage, moving light and simultaneous packet changes still need visual verification.

## Underwater travel within one level · 51

With the camera submerged on both sides of a 128-block move, the paired WaterLight could reuse the old lighting and bed for up to 3 and 19 ticks. Even after supplying clear water, a fully muddy departure still reduced the next 79 ticks of visibility. The first clear tick reached only 11.075 of 96 blocks. In reverse it reached 94.925 instead of 10.

For a covered jump over 64 blocks the addon now requests the regular depth and bed readings together, then starts the two sediment transitions at the destination values. This leaves the grotto packet intact. In the Fabric Knot replay each direction ran both surveys once, with zero stale ticks. The first clear and muddy readings were 96 and 10 blocks, with light factors 1 and .32. Stationary and 64-block controls kept the 79-tick transition. The next ordinary sample still eased after a jump.

The replay invoked the transformed travel callbacks and AirSky.tick with supplied camera coordinates, weather frames and controlled replacements for the two terrain readings. Live terrain and rendering remain untested. SkyTravelTests covers wet and dry endpoints, delayed packet coverage, repeated ticks and level reset. All 198 strict checks passed. The shelter, deck, level-change, immersion, storm switch, tint and rain-fog replays also passed.

## Immersed camera and rapid seams · 47 and 51

26.3 WaterFogEnvironment reads a default interval of −8 to 96 blocks and scales its end by the camera's water vision. In the paired full-sediment fixture AirWater reduced the end to 10 while retaining the negative start. At a 96-block incoming end, the fog fraction at the eye rose from .07692 to .44444. The addon scales the negative start with the contracted range only in AirSky's immersed-water branch. In Knot the eye fraction stayed .07692, two-block fog was .26154, and the 10-block limit held. Six- and ten-block incoming limits were unchanged. WaterVisibilityTests covers 81 sediment steps at five ranges and bypasses other media. The earlier untransformed test still documents WG's original start.

Moving a flat, fully breaking reach by a chunk or moving the camera .002 blocks across its seam changed zero of 2,048 sampled Core surf alphas at X = −512, 0, 512 and 32,768. The mean absolute change in Weather tint band was 1.263 across chunk seams versus 1.277 inside chunks across 16,384 edges each. SurfLook alone still returned nonzero alpha below the surface. The upward-facing geometry and default back-face culling mean this is insufficient evidence of visible whitening from below. No overlay or river logic changed. All 196 isolated strict checks passed. No rendered comparison is claimed.

## Repeated dust tint · 52

SandstormFogPolicy.apply already applies DustWallLook's tan. AirSky repeated it after a separate storm-color adjustment. The addon subtracts the sand contribution only from that final dust pass. Standalone dust, the storm-color adjustment, blizzard tint, alpha and visibility limits remain intact.

In the paired Knot fixture at .88 sand strength, black and white input fog retained .0332 of their original channel difference before and .1192 afterward. The environmental end remained 10.170. At .5 strength the retained difference went from .2350 to .3982. Five sampled blizzard strengths were unchanged. The full two-way storm switch still peaked at three RGB levels per tick. StormTransitionTests checks six sand strengths and standalone dust. All 194 strict checks passed. These are input color comparisons without lighting or GPU rendering.

## Snow and sand handovers · 50, 52 and 57

The paired AirSky chose sand as soon as its eased strength exceeded .001, even if the active blizzard was still dense. With a 256-block camera range, switching strength-one events at 22 m/s raised the environmental end from 14.883 to 571.259 in one tick. Switching the other way reached 778.233 before falling to 14.883. CloudFog.apply on a white test cloud at 96 blocks jumped by 62 RGB levels.

The addon now evaluates both paired limits against the same incoming horizons and blends by storm share. During cancellation the combined fog cannot exceed the remaining sand and snow. The secondary sand tint now tracks sand's share of the obscurity. The original single-event policies still supply each endpoint. The Knot replay stayed between 10.170 and 14.883, changed less than .1 block per tick and peaked at three RGB levels in either direction. Clearing both events halfway through a switch reduced the worst consecutive horizon ratio from 21.80 to 1.91. All 193 strict checks passed, including short inherited restrictions. These are synthetic event sequences, not a claim about their frequency.

## Wind surveys after shelter · 53

The crown and ground debris emitters decrement their survey timers only in eligible conditions. After 128 blocks of sheltered travel the original ground emitter requested .822819 from an old sand patch for eight further exposed ticks. WindSurveyMixin expires each timer when the player is more than 64 blocks from its previous survey. This conservative boundary exceeds the two survey radii of 22 and 24. The original emitter still decides whether conditions allow a survey.

WindSurveyTests runs the paired ground demand code with a supplied patch and an empty destination survey. Underground and underwater routes of 0, 8 and 64 blocks retained the patch. Routes of 65 and 128 blocks returned zero demand on emergence. Neither route surveyed while sheltered. Fabric Knot confirmed both real injection targets and a zero timer after the tunnel. All 190 isolated strict checks passed. The crown survey and actual destination terrain were not generated.

## Snowy riverbanks · 53

World Generator's RiverLeafParticle has its own airborne path before the current takes over. All 72 diverted flights passed the visible snow boundary in the headless bank fixture. The new tail hook shares the ordinary carried-leaf surface test while a flight is attached. All 72 now stop and release their particle slot. The hook costs one extra cell read per airborne routed tick and none after handoff.

RiverLeafLandingTests runs the paired constructor, tick and removal code with synthetic cells and no terrain collision, then calls the actual tail handler. An opposing current took over at the water surface, reversed drift and kept the particle .02 blocks below the surface. Floating, snagged and sinking controls required no extra reads. Fabric Knot separately confirmed both transformed classes. All 189 isolated strict checks passed.

## Near-camera storm fog · 50 and 52

AirSky applies event fog after the addon mist hook. In the 26.3 paired replay, rain with a −160 start and 768 end retained that start through a full sand or snow event. This raised the linear fog fraction at the eye from .17241 to .95238 or .94118. StormFogMixin preserves the incoming near fraction using the final slider-adjusted distance. It only moves a negative start toward zero when the end contracts under an obscurity signal.

An isolated Knot replay through AirSky.apply passed all 30 combinations of deck, event kind and event strength. The full sand and snow events retained their respective eight- and ten-block horizons. At two blocks the fog fractions were .37931 and .33793. StormFogTests exercised 3,690 combinations across 41 slider settings and checked pre-existing short limits. All 187 isolated strict checks passed. These are fog equations with supplied storm readings, not measurements of storm frequency or rendered pixels.

## Snow, walls and flowing water · 53

The 26.3 SnowLayerBlock renders one layer above its collision shape. Powder snow supplies no collision for a falling particle. All 288 addon leaves were still flying below the visible surface on first contact across seeds 243, 847, 12345 and −431, eight snow depths and powder snow. WindLeafMixin now reads the block once and checks its snow shape or fluid height. Zero of the 288 kept flying after contact. Only leaves carrying a Weather flight use this path.

All 185 isolated strict checks passed. Paired falling leaves still stopped at 512 wall contacts. At eight flowing depths below Y zero, 20 size queries per tick matched the no-query control, with one block lookup per leaf tick. These headless fixtures supply cell shapes and fluid heights. They do not render sprites or pause a game. RiverLeafParticle, ordinary drops and Mobs are unchanged.

## Local storm fog after underground travel · 50 and 52

Even with the atmosphere clear, a strength-one sandstorm or blizzard at 22 m/s shortened visibility for another 70 ticks after the paired event handler received an underground reading. The first sheltered ticks still limited the environmental end to 10.430 and 15.468 blocks respectively. Air.State normally refreshes sky access every 20 ticks, so its shelter reading can also belong to the departure point.

On a covered jump of more than 64 blocks, ShelterTravelMixin advances that same client survey once when the destination chunk is present. A fresh dry underground result clears the old local sky and captured horizon. Exposed or submerged landings keep their normal handling. With an incomplete weather window the survey follows its usual schedule until coverage arrives.

All 183 isolated strict checks passed. A Knot replay invoked the transformed survey hooks with synthetic positions and shelter flags, then ran the paired event and fog code. Both 128-block underground arrivals returned to 1,024 immediately with zero restricted ticks out of 85. Both exposed controls retained their storm for all 85 ticks. At 64 blocks both underground controls kept their 70-tick fade. The fixture checks the survey timer and resulting fog with a supplied survey result. Actual chunk availability, terrain sampling and live sky brightness remain untested.

## Same-level travel · 50, 57 and 58

The 26.3 position packet can replace the player's coordinates without replacing the level. With local mist and event fog already cleared, the paired sky smoother still took 49 ticks to release a dense deck after a move into clear air. Weather now uses the destination targets for the four distance transitions on a single move over 64 blocks, matching the long-move boundary in ClientPacketListener.setValuesFromPositionPacket. Rain, thunder, tint and underside weight keep their normal transitions. The hook requires coverage from each contributing weather window, accounts for wrapped seams and follows ordinary movement while packets are missing.

An isolated Fabric Knot replay supplied synthetic player coordinates to the transformed smoother and used the paired AirSky fog handler. For moves of 128 and 800 blocks, a clear destination gave a first environmental end of 1,024 instead of 62.567 and zero stale ticks. A 40% deck arrived at 40% and a full storm stayed at 100%. The 0 and 64 block controls kept normal smoothing, including .98 cloud share on the first clear tick. Rain stayed at .98 on that tick for all four distances. SkyTravelTests and SkyTravelMixinTests cover boundaries, source windows, delayed updates, seams, paired call sites and unit spans. All 181 isolated strict checks passed.

The replay uses synthetic input windows. It does not establish live packet timing or on-screen cloud mesh continuity. The hook changes no storm simulation or precipitation frequency. The local event layer is covered separately above.

## E13 level transitions · 50, 52, 53, 57 and 58

The paired 26.3 PlanetClient level-change callback cleared rivers and local wind but retained the captured horizon and sky smoother. The next Air.State cleared local fog. It still left 49 of 60 clear ticks with shortened visibility in a storm-to-clear replay. The first clear tick had an environmental end of 62.567 blocks against a baseline of 1,024. The eight-block sand limit was still present before that tick.

Weather now runs the generator's sky and rain column reset on Fabric's client level-change event, clears AirSky and CloudFog and drops the addon's gust. LevelTransitionTests holds the storm for 20 render calls without ticking, crosses the boundary, checks all 60 clear ticks and builds a fresh storm. A second test checks a 10-block underwater restriction returns to the incoming 64 before the destination tick. All 175 isolated strict checks passed on the cached WG E5 jar with E6–E9 classes. A separate Fabric Loader 0.19.5 Knot replay transformed the actual invoker, installed the addon and dispatched the event after the paired callback. It cleared the captured horizon, bank, deck and shedding and produced zero stale ticks.

This covers level replacement with the addon installed. A position packet within an existing level does not fire that event. Repeated frames model a pause. Client resource reloads and rendered dimension changes remain unverified.

## E12 follow-up on 50 and 52

Minecraft 26.3 moves the open-air fog start behind the camera during rain. A negative start of −160 blocks and an end of 768 yield 17.24% fog at the eye. Holding the start fixed while shortening the end increased that near opacity and could obscure nearby water and terrain. WeatherClient now preserves the incoming ratio between negative start and end. It uses WG's FogDensityOption and FogDensity.end so the 0–200% slider still controls the horizon. Positive starts, underwater fog, already short restrictions and precipitation rates are unchanged.

RainFogTests used 256 exposed, liquid-only samples on the paired 26.3 classes. Seeds 243, 847, 12345 and −431 supplied Core's texture multiplier across 64 positions each with four base rain strengths. After the WG smoother settled, the 26.3 linear fog formula at two blocks peaked at .459839 before and .181021 after. Maximum extra fog at the eye fell from .281748 to less than .000001. The distant horizon shortened in the same 192 of 256 samples. Two checks failed on 5a7228b. All 173 isolated strict checks passed afterward, including 41 slider settings, snow and sand limits and the E11 leaf fixture.

These samples measure the visibility of nearby objects during rain. The addon cannot control precipitation frequency or storm duration. Those require separate Core and WG sampling in ordinary play. No natural duration, live rendering or GPU comparison is claimed.

## E11 follow-up on 53

Carried fallback leaves now stop on the first blocked horizontal move, as they already did on landing. Minecraft 26.3 clears the blocked velocity in Particle.move. Previously WindLeafMixin overwrote it on each following tick. Near-zero rounding, motion parallel to the wall, ordinary drops, fluid height checks and WG river routing retain their own handling.

WindLeafCollisionTests runs the copied handler with Minecraft collision shapes and the 26.3 blocked-axis response. Four trajectory seeds (243, 847, 12345 and −431), four wall directions, wet and dry air, two leaf sizes and 5–20 m/s winds gave 512 matched pairs. Before the change all 512 leaves kept flying against the wall through 8,192 more contacts in the next 16 ticks. Afterward none did. Unobstructed siblings stayed airborne. The boxes never crossed the solid wall in either run. This proves repeated side impacts, leaving visual overlap at a corner and the separately routed river particle unverified in play. These are trajectory seeds in isolated fixtures. No game world was generated. The strict headless suite passed 169/169 checks.

## E10 follow-up on 50 and 57

The Weather addon now keeps the fog start and end apart through a cloud transition. The 26.3 headless test pairs the actual smoother and density slider with a clear → deck → clear path at 2–32 chunks, at 0.5×, 1×, 1.5× and 2×. Over 124 combinations, the worst one-tick change relative to the longer distance fell from 23.76% to 16.96% for terrain inside render range and from 22.93% to 17.12% for the cloud fog distance. A positive fog start of 320 with an end of 1024 used to collapse to a hard edge for 16 ticks at 2×. It retained a transition throughout the new run. The default start of zero stays zero.

The largest step in the separate cloud whiteout weight rose from .1575 to .1715 at the worst settings across the runs. The new maximum occurs at two chunks and 1.5×. The two-chunk visibility input can still move the raw terrain fog end 22.1% beyond the visible range at 2×. The test checks that such steps occur outside terrain range and match a visibility-only control. Verify the short-view transition visually. These tests cover the fog signals and shader weight, leaving actual mesh streaming, camera travel and rendered pixels unverified.

## E4 decisions for the 112 entries

The [visual route](VISUAL-CHECKS.md) separates the highest-impact tests. All screen results are pending. Each register number appears once in this triage. A redesign applies to the named caller or behavior only.

| Entries | Decision | Why and what to check next |
|---|---|---|
| 15, 47–49 | Keep tint, currents, spray and wave motion. Review the WG and Core surf sheet first | Peak tint leaves 1,860 of 4,096 cells unchanged and mixes at most 9% without changing alpha. The separate sunless surf fixture reaches mean alpha 180.72/255 at full breaking. The foam texture is nearly white with mean alpha 241.6/255. These are separate inputs. Actual output needs a frame. `LevelSurfSampler` returns integer water Y. `SurfField` and `SurfMesh` place the sheet at Y + .910, even where flowing water is shallower. If the waves switch isolates a floating bright sheet, redesign its height sampling. |
| 50–52, 55–59 | Keep the E4 fog fix, independent underwater optics, hazard limits and cloud handover | A visibility floor of 24 blocks means different fractions of a 4- or 32-chunk range. The coupled test now holds the same terrain end and whiteout through both. Verify night color, near-deck entry and actual cloud uploads. The custom cloud shader uses captured environmental end and color. Changing cloudEnd alone cannot prove a custom cloud fade. Check stale-frame recovery independently. |
| 14, 53, 78, 93–94, 96, 101, 106 | Redesign WG crown release selection. Keep species sprites, gust response and river handoff | `AutumnLeaves.exposedFace` can choose UP. `emissionPoint` then gives .06 clearance above the crown with at least .14 to its edge. In 11,520 real flight samples (720 phases × eight bearings × wet/dry, 20 m/s) the longest path through contact was .101 blocks in at most three ticks. A full top face blocks all of these. Prefer an exposed downwind edge or underside and skip trapped releases. Check real collisions and weak opposing currents. |
| 22–23, 27, 54, 73 | Redesign WG loose-debris scaling. Keep crest particles, wind ribbons and marsh lights | Sand and stone launch at 5.2 and 3.2 blocks/tick before jitter at 20 m/s. `WindGroundDebris.windStrength` is already 1 at 1.5 m/s. Check wind ribbon speed independently. `MarshGas` emits a luminous wisp and has no role in wind rendering. |
| 37–40, 60–62, 98 | Keep storm cues and fallback | Distant storm particles cover a missing cloud backend. The streaks, near precipitation and curtains serve different distances. Watch for duplicates during style changes, roof penetration, missed hail impacts or unlit funnels. |
| 01–13, 16–21, 24–26, 28–36 | Keep distinct sources and stages | The 46 custom IDs overall have 18 scene fixtures, 25 lifetime fixtures, two logic fixtures and one birth plus logic check. Water exit, drip transitions and material tint distinguish superficially similar particles. Check quicksilver contact, geyser vent removal between 40-tick scans, natural source frequency, breath growth and compact midge swarms. |
| 41–46 | Keep volcanic cues, redesign WG settings coverage | `ParticleSettings` lists 41 of 46 custom types directly and gates tornado debris separately. Cold and lit ash billows, lava spatter and volcanic haze have no matching switches. `VolcanicDepthsAmbience` checks Ember for spatter while `LavaFountain` draws spatter independently. Give both spatter callers one policy. Check both ash variants with the Ash switch. |
| 63–66, 69–70 | Keep surface, season, map and sound cues. Review quake compensation | A separate E4 probe covered season clock extrapolation, catch-up, disconnect and map token, dimension, pan, zoom, drift and request gates. Verify actual map alignment, seasonal remeshing, puddle updates, salt edges, camera pitch, mercury/lava appearance and sound in play. |
| 67–68, 107–112 | Keep local biome and animal cues, retain the five repaired water fog keys and salar deduplication | Data reads and reset checks leave actual ambient rates, biome boundaries and invisible animal layers unproven. Distinguish pale meltwater color from overlay foam. |
| 74–77, 79–92, 95, 97, 99–100, 102–105 | Keep vanilla emitters pending scene evidence | Shared particle IDs serve unrelated callers, including waterfalls, animals and local reactions. The register lists sources. Natural spawns remain unverified. Compare each caller before removing any. |
| 71–72 | Keep removed | Speed-class whitening and stacked coastal fog duplicated other work. The preview already retired these paths. Check dawn appearance before deciding whether any separate steam cue is needed. |

## How to read the results

**Keep** retains a live effect. **Rebuild** identifies a specific part to repair or verify, with ownership indicated below. **Remove** identifies a redundant path already retired by the preview. No additional visual, audio or gameplay feature was cut here.

WG owns all 46 custom particle definitions. `PlanetClient.onInitializeClient` registers 45 providers and calls `RiverLifeClient.particles` for the river leaf. Source checks found one registry entry and one provider per ID. `ParticleAssetsTests` inspects the two compiled registration methods and resolves 67 distinct sprite paths in the WG and Minecraft jars. The producer column names the emitting code, including optional Mobs consumers marked M. A provider alone would not demonstrate a use.

For each particle the last column records **additional** evidence beyond the asset check. **Life** runs a provider through removal with a stub sprite set. **Birth** stops before the first world-dependent tick. **Scene** runs particle code copied from the jar in memory, with synthetic column, camera or emitter inputs. **Logic** tests a named calculation. **Untested** means the behavior still needs a client or a world. Flight fixtures disable collision resolution. The landing check supplies the completed collision flags. All on-screen appearance, real collision, spawn frequency and performance remain untested. Sampled lifetimes do not certify every input or random roll.

`EffectHookTests` checks 11 configured WG client Mixins against the 26.3 client jar. It resolves method owners, selectors, call targets and ordinals for water specks, fog, leaf routing and tint, sky, clouds, feature submission, particle creation, lightning and precipitation. These tests inspect bytecode without launching Fabric.

| # | Particle ID | Actual producer or transition | Decision | Headless coverage |
|---|---|---|---|---|
| 01 | glow_worm_drip_hang | GlowWormBlock | Keep | Scene, expiry requests one falling drop |
| 02 | glow_worm_drip_fall | GlowWormDripParticle, hang expires | Keep | Scene, simulated landing and immersion |
| 03 | glow_worm_drip_land | GlowWormDripParticle, fall hits ground | Keep | Scene, one land event and expiry |
| 04 | quicksilver_drop | QuicksilverDripBlock | Keep | Birth and logic, first surface, tie and air expiry |
| 05 | quicksilver_splash | QuicksilverDropParticle, pool or solid hit | Keep | Life |
| 06 | alkali_fly | AlkaliFlies, SpentSalmonBlock | Keep | Scene, survives air and stops below water |
| 07 | sulfur_steam | SulfurSteam | Keep | Scene, free rise and fade |
| 08 | spring_steam | SpringSteam, GeyserJet, GeyserVentBlock, VolcanicDepthsAmbience, M VolcanicUndeadFx | Keep | Scene, free rise and fade. Volcanic source rate tested |
| 09 | geyser_spray | GeyserJet | Keep | Scene, .85 launch, apex and descent. Vent cache untested |
| 10 | vent_smoke | SulfideVentBlock | Keep | Scene, fluid height and air exit |
| 11 | vent_shimmer | SulfideVentBlock | Keep underwater | Scene, water exit. Dry magma now uses 29 |
| 12 | bioluminescence | BayGlow, ThrownBioluminescence in water | Keep | Scene, submergence and water exit |
| 13 | bioluminescent_spark | ThrownBioluminescence in air, BottleGlow, BottledBioluminescenceItem, M CombJelly and AnglerfishRenderer | Keep | Life |
| 14 | river_leaf | AutumnLeaves, FallingLeavesRiver, RiverLeafDrift via RiverLeafParticle.option | Rebuild flight, keep float | Logic, real LeafDrift fall → float → fall |
| 15 | sea_foam | Shoreline, RapidSpray, SalmonThrows, M BearThrows, BaitballChurn, BeaverThrows, OrcaThrows, WhaleThrows | Rebuild WG cliff spray sizing | Life, follow-up cliff check |
| 16 | ripple | AfterRain, SalmonThrows, M BaitballChurn, BeaverThrows, HeronThrows, RiverOtterThrows, OrcaThrows, WhaleThrows | Keep | Life |
| 17 | silt | ReddThrows, streambed disturbed | Rebuilt WG deep fallback | Scene, solid and waterlogged beds, downstream motion, exit and expiry. Deep water yields #BDB09D without a map tint read |
| 18 | blow | M OrcaThrows, WhaleThrows | Keep | Life, whale and orca spout height and crosswind cap |
| 19 | wood_chip | M BeaverThrows | Keep | Scene, 90-tick float extension, calibrated source current and flowing fallback |
| 20 | fragment | M BearThrows, OtterThrows | Rebuilt WG material selection | Scene, compiled FRAGMENT → GroundParticle.fragment. Shell and comb share #E6D1A3 over water |
| 21 | breath | Breath, BreathingCaves | Rebuilt WG allocation | Life, 40 synchronized breathers share one request. Launch at 20 m/s measured .102 blocks/tick. Growth needs visual review |
| 22 | step_grain | Footfalls, FallingDust, WindAir, ReddThrows, M BearThrows, MuskOxThrows, RiverOtterThrows, WildBoarThrows | Keep WG crest velocity fix | Scene, ground search, tint and free flight. Direction and speed tested |
| 23 | step_puff | Footfalls, FallingDust, WindAir, M BearThrows, MuskOxThrows, RiverOtterThrows, WildBoarThrows | Keep WG puff sizing fix | Scene, including neutral fallback with no ground. Peak lifetime and size tested |
| 24 | pollen | LivingAir blossom, M SugarGlider | Rebuilt WG reset, keep pollen | Life, LivingAir damp timer clears on level change |
| 25 | seed_fluff | LivingAir meadow | Rebuilt WG reset, keep drift | Life, shared damp timer clears on level change |
| 26 | midge | LivingAir swarm | Rebuilt WG reset, keep swarm | Life, dispersed swarm only. Shared damp timer clears on level change |
| 27 | wisp | MarshGas | Keep | Life |
| 28 | ember | HeatAir, VolcanicDepthsAmbience | Rebuilt WG heat cache, keep ember | Life, volcanic sampling and HeatAir reset on level change |
| 29 | shimmer | HeatAir, VolcanicDepthsAmbience | Keep, use for dry magma | Life, survives dry magma fixture. HeatAir survey resets on level change |
| 30 | fog | GasHaze, Catchment, Biomes lomas ambient particles | Keep cues, rebuilt WG reset | Life, gas survey resets on level change. Biome data tested |
| 31 | glint | ColdAir, Glitter | Keep | Scene, near and far angular size and flash duration, cold gate |
| 32 | sun_haze | SunShafts through local openings | Keep | Life |
| 33 | sunbeam | CloudRays through cloud breaks | Keep | Life |
| 34 | rainbow | Rainbows after rain or near WaterfallSpray, IceHalo | Rebuild WG timer and allocation | Logic, geometry, budget split, rollback and level change |
| 35 | aurora | Aurora | Rebuild WG opacity trough | Life, follow-up packed alpha check |
| 36 | bird | Skeins autumn dawn | Rebuild WG timer | Life, clock reset |
| 37 | storm_cloud | DistantStorms when CloudStyleRouter does not own the sky | Keep fallback | Life |
| 38 | rain_streak | RainCurtain, LocalRain, DistantStorms, Catchment, M WhaleThrows | Keep, rain lead owns motion | Scene, descent, signed lean through camera reversal. Exposure gate tested |
| 39 | tornado_debris | TornadoParticles, funnel look 4 and permitted detail | Rebuilt WG allocation | Scene, all seven kinds, camera size cap, removal and slot release. EF0 near-eye counts 200/80/0 and empty feed releases counters |
| 40 | bolt | AtmosphereFlashes, AshFall | Keep bolts, rebuilt WG flicker budget | Life, duplicate and sky gates. Ash flicker and eruption strike each average one request at share 1 |
| 41 | ash | AshFall, Biomes volcanic_depths ambient particles | Keep | Life and volcanic_depths data. Natural spawn untested |
| 42 | ash_bed | AshFall | Keep | Life |
| 43 | ash_billow | AshFall, cold plume | Keep | Life |
| 44 | ash_billow_lit | AshFall, lit plume | Keep | Life |
| 45 | lava_spatter | LavaFountain, VolcanicDepthsAmbience | Keep, review settings | Life, cooling tail, three-vent cap, dimension change and source probability |
| 46 | volcanic_haze | VolcanicHaze | Keep | Life |

The optional Mobs mod is the only producer for 18–20. Preserve them when testing just Core and WG. The original WG `ParticleSettings` lists 41 typed entries and a separate tornado debris switch. Review settings for 43–46. In particular, `VolcanicDepthsAmbience` checks the ember switch for spatter while `LavaFountain` emits it directly. These are settings questions, not evidence of unused assets.

## Other effects and transitions

The client registration census found 56 implementations of `AirEffect` installed once each. WG `PlanetClient` supplies 45, Mobs `CheesefriesMobsClient` supplies ten and `WildBoarRenderer.layers` supplies one. `Air.tick` reads the weather, calls voices, updates the camera and wind layers, then budgets particle requests. The entries below include vanilla particles, meshes, data, and other effects that a JSON census would miss.

| # | Effect and caller | Decision | Headless evidence or remaining gap |
|---|---|---|---|
| 47 | River sprites and surface tint, PlanetClient → RiverWaterRender.look → WeatherVisuals, RiverCurrentView.receive → RiverWaterLook.needsRemesh | Rebuild sparse highlights, keep velocity, UVs and currents | Tested packed bytes, bands, alpha, column bounds, lip, absent layer and resend logic. Follow-up tests cover water above and zero reads for inactive bands. Actual meshing untested. |
| 48 | Surf, moving whitecaps, standing waves, eddies, sheen, glints and swash, SurfLevelRendererMixin → SurfRenderer → Core SurfMesh and SurfLook | Keep, inspect independently of 47 | Tested synthetic inland field at three breaking levels. Ocean and shore composition untested. |
| 49 | Rapid and waterfall splashes, RapidSpray → RapidSprayModel, Shoreline → AirSurge, WaterfallSpray.tick | Keep, separate cliff foam sizing per 15 | Foam lifecycle sampled. World sampling, splash landing and perceived density untested. |
| 50 | Coastal bank, ground mist, atmospheric visibility, WeatherFogMixin → AirSky → AtmosphereSky → WeatherVisuals.mist | Rebuilt continuous horizons and visibility scaling | Tested trace/full ramps, overlap, night color, short restrictions, sliders and coupled visibility. At half cloud the 4 → 32 chunk switch now holds terrain end 84.981 and whiteout .133893 at 100%. |
| 51 | Underwater color and specks, WaterLight → AirWater, BlueGrottoLight, WaterSpeckMixin | Keep optics, rebuilt WG survey reset | Tested depth, real AirSky water branch, grotto path and daylight, tint, specks and lava/snow isolation. Wet portal resets both gates, sky and roof. No terrain queries. |
| 52 | Storm gloom, dust and snow walls, AirSky.applyUnscaled, SandstormFogPolicy, BlizzardFogPolicy, WindAir → SandLook → DustWallRenderer | Keep storms, rebuilt WG state reset | Tested storm endpoints and clearing event dust, SandLook and seaFog. Weather front resets on level change. |
| 53 | Airborne leaves, Air.tick → AutumnLeaves.emitLeaves → WeatherClient.carry → FallingParticle.tick, FallingLeavesRiverMixin → FallingLeavesRiver | Keep motion, redesign WG release face | Tested tick owner, attachment filter, bearing, reversal, wet fall, shedding, seeding, water probe and WG flight adapter. E4 found a blocked upper-face trajectory in the full-crown model. Actual collision and species rendering untested. |
| 54 | Wind streaks, crest grit and devils, Air.tick → WispRenderer and WindAir. Loose ground debris via AutumnLeaves → WindGroundDebris | Keep streaks, rebuild WG debris scaling | WindAir physical and fallback conversion tested. WindGroundDebris still uses raw velocity × material carry. Field placement and actual drift untested. |
| 55 | Sky darkening, stars, dry overcast, PlanetClient → AtmosphereSky.tick → LocalSkyWeatherMixin. AtmosphereView receives Core AtmosphereTimeline frames | Keep | Tested cloud smoother entry and exit. Packet intro, stale-frame recovery and weather-clock changes untested. |
| 56 | Style change and recovery, CloudRendererHookMixin → CloudStyleRouter → CloudStyleSwitch. A Vanilla Evolved, B Puffy Voxel, C Soft Volumetric, FAST selects A low | Rebuild WG handover, retain old sky until ready | Tested stub backend readiness, cancellation, context teardown, failure, retry and two-second boundary. GPU uploads, FAST and real frame cadence untested. |
| 57 | Cloud edge and distance, CloudDistanceFade, CloudSmoothing, StyleAObjects, C march. Haze via CloudFog.capture and HazeModel | Keep the A/B fade and WG ground cache fix | Tested moving edge, whiteout parity, delayed mesh replacement, interrupted retirement, culling and asymmetric chunk delivery. Marching untested. |
| 58 | Low cloud deck, AtmosphereSky.tick → CloudStyleRouter.lowDeck → AtmosphereSkyMapping.Smoother | Rebuild distance changes, review underside color | Tested 4 → 32 chunks clear and 40% deck across 8 → 32 → 4 → 16. Smoother.tint has no production caller after the hook change. No GPU color claim. |
| 59 | Cloud shadows, AirSky.tick → StormShadowRenderer.tick → ShadowMaskSource, submitted by SurfLevelRendererMixin | Rebuilt WG anchoring and teardown | Tested scene transitions, terrain and water receivers, sun angles and rollback. Mask clears on disconnect. Fixed receiver stays at .536060 across the camera grid boundary. No GPU test. |
| 60 | Snow and hail, LocalSnow → SNOWFLAKE, LocalHail → snow-block chips. LocalPrecipitationEffectsMixin handles vanilla weather cues | Keep, rain lead owns physical rain | Tested wind projection, blizzard descent, unloaded/roof gates and three particle settings. Impacts and double-spawn suppression untested. |
| 61 | Lightning and funnel illumination, AtmosphereFlashes.tick and StormFunnelRenderer.refresh → VortexFeed, TornadoParticles.tick | Keep WG clock fix, rebuild debris budget | Tested weather-time flash expiry, rollback, vanilla bolt suppression, depth layers and compression, and item 39. Live clock changes untested. |
| 62 | Rainwater, drips and fish rings, AfterRain. Seep bubbles via WaterAir. CaveDripPackets → CaveDrips | Rebuilt timer and seep share, keep rings | Ripple life tested. Canopy timer clears and paired seep bubbles consume individual slots. Natural impacts untested. |
| 63 | Puddles and logged vegetation, WeatherSurfaceTints.register. Cover, frost and glaze via WeatherLoggedCoverRenderer and WeatherSurfaceCoatingRenderer | Keep | Mesh tests cover hidden joins, lift, partial boundary clipping and far frost/glaze grouping. Puddle tint and live updates untested. |
| 64 | Salt-flat reflection, SurfLevelRendererMixin → SalarMirror, shares foam texture | Keep, inspect shorelines | Tested angle, rain and sampled texture alpha. Patch coverage over dry edges untested. |
| 65 | Thermal plume drift via PlumeWind. VeldFire draws flame and smoke. MercuryFluidRender and LavaLookRender register via PlanetClient. VolcanoQuakePayload → QuakeShake | Rebuilt WG fire cache, review quake compensation | Plume clamp, lava cooling, quake envelope and scale tested. Distant fires expire before bidding. Simulated pitch clipping leaves drift. Mercury and lava rendering untested. |
| 66 | Seasonal terrain and leaves, SeasonClient → SeasonalGroundTint, SeasonalFoliageTint, SeasonalPlantModels | Keep existing settings | E4 clock probe passed. Seasonal Leaf Colors off by default is intentional. Remesh and in-world display untested. |
| 67 | Biome skies, water and atmospheric attributes, Biomes worldgen JSON → game environment attributes | Keep Biomes key repairs | Integration jar checks described below. Natural appearance untested. |
| 68 | M animal effects, SidewinderRenderer and SnailRenderer → TrackDecals, AnglerfishRenderer lure, HatchetfishRenderer counterlight, CombJellyRenderer, KrillSwarmRenderer, EmberGlowLayer | Keep cues, rebuilt WG and Mobs state resets | Tested ten emitter caps, masks, lure, jelly, krill, spout and track timing. Track rollback, baitball expiry and bear/otter history reset pass. Invisibility and rendered layers untested. |
| 69 | Weather map, PlanetMapScreen.receiveStorms → drawStorms | Keep | E4 packet, viewport and clock policies tested. Actual drawn overlays and packet delivery untested. |
| 70 | Weather and ambient audio, AirEffect.voice in Thunder, WindBed, StormAudio, StormRoar, VortexAudio, WindAir, Catchment, Shoreline, AfterRain, LocalHail, BreathingCaves, CaveDrips, BiomeVoices, WaterVoices, VentVoices, M AnimalVoices. VolcanicDepthsAmbience.tick runs separately | Keep | Caller inspection only. No playback or sound changes. |
| 71 | Old speed-class whitening, RiverWaterLook.WHITEN and RiverWaterRender.Whitened in WG 315db17 | Remove, already absent in preview | Source diff verified. Fast clean water must retain biome tint. |
| 72 | Overlapping coastal and dawn fog puffs, old WaterAir steam/bank/coast draws, old low fog billboards and sequential pulls | Remove duplicate paths, already retired in preview | Source diff verified. Retain seep bubbles, local hazards and distant catchment fog. Dawn steam lost its separate particle treatment. Check appearance before accepting that tradeoff. |

## Vanilla particle callers

Rows 73–106 list source references. E2 tests the seep caller in 74 and exposure gates in 73 and 98. Actual vanilla spawning and rendering remain **untested**. This list covers explicit `ParticleTypes` references in WG and Mobs client and main Java. The same type can serve unrelated effects. For instance, `cloud` here is a puff, separate from the sky in 55–58. `RiverLeafParticle.riverOptionFor` converts a compatible option to 14 when routing permits. Cherry and pale oak keep their original sprites.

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

`BiomeEffectsTests` reads 69 base biome records and 13 optional animal-spawn variants from the integration jar. It checks duplicate visual keys, variant parity, the repaired colors, distance modifiers and 14 ambient callers. Rows 107–112 are data checks only. Natural spawn rates and colors in a running world are **untested**. The values are configured probabilities, including the two volcanic append modifiers.

| # | Effect | Biome records | Decision |
|---|---|---|---|
| 107 | white_ash | crater_lake and volcano .012, peat_bog .0085, gypsum_dunes .0022, yardangs .0016, hyperarid_desert .0011 | Keep |
| 108 | snowflake | ice_shelf .0028, glacier .0022, patterned_ground .0008, thermokarst .0004 | Keep |
| 109 | falling_water and falling_dust | crystal_caves .002 and mercury_caves .0008 with iron block state | Keep |
| 110 | Local fog and ash | lomas .01 uses 30, volcanic_depths .0025 uses 41. salar has an empty ambient list | Keep. Even with zero strength HazeParticle.fog reaches .055 alpha |
| 111 | Water fog distance | blackwater_river ×.4, glacial_flour_lakes and meltwater_river ×.3, muddy_river ×.5, peat_bog ×.55 | Keep underwater visibility rules |
| 112 | Water fog colors | drowned_tower_karst, tower_karst, tepui_summit, tepui_wall, tepui_talus and duplicate in salar | Rebuild five obsolete keys under `minecraft:visual/water_fog_color`, remove salar duplicate. Biomes commit `75786e6` handles these |

## E2 reproductions and E3 fixes

Each row describes one failing E2 test and the corresponding repair verified with the E3 jars. The simulation samples requests before game culling. It cannot predict the number of particles the player sees.

| Case | Register | E2 reproduction | Verified E3 repair |
|---|---|---|---|
| 1 | 17 | Silt starting at y=64.1 reaches nonsolid water at y=59 and tints #7E79FF. A real solid or waterlogged bed wins correctly. | Use the neutral fallback when the bounded search misses the bed. |
| 2 | 20 | The compiled FRAGMENT registration calls GroundParticle.grain. A shell above #4040FF water reads that cell and becomes #5757FF. | Give shell and comb a material tint independent of water and terrain. |
| 3 | 11, 29 | The volcanic dry-face sink uses only VENT_SHIMMER. In air it dies on tick one. HazeParticle.shimmer survives there. | Use the air effect for dry faces and keep the underwater provider. |
| 4 | 59 | Under a fixed cover gradient, moving the camera 7.999 → 8.000 changes opacity at x=0 from .536060 to 0. | Anchor the coarse deck sampling grid to world coordinates. |
| 5 | 59 | AirSky.forget clears terrain tiles and retains the shared mask and source. | Invalidate source and mask on teardown and validate readiness before cache reuse. |
| 6 | 51 | Wet portal with old roof and zero sky still applies .45 light after reset and counts down 3 depth ticks and 19 bed ticks. | Reset both survey gates for the first frame of a new level. |
| 7 | 21 | At share 1, 40 synchronized breathers average 40 requests per call. | Allocate the rounded total across the visible animals. |
| 8 | 62, 74 | At share 1 a single seep averages two bubbles per call. | Debit both bubbles against the share. |
| 9 | 40 | At share 1 an isolated ash flicker averages four bolt segments per call. | Account for the minimum segment batch in the allocation. |
| 10 | 39, 61 | A single EF0 by the camera after 20 ticks has 248 pieces against target 200 on All and 99 against 80 on Decreased. Minimal gives zero. | Spend near-eye draws within the live target. |
| 11 | 24–26, 62 | A level change at the same clock carries 3,599 wet ticks into both AfterRain and LivingAir. | Reset rain memory on a level change. |
| 12 | 28–30, 52 | With new level epoch, front stays 1 and stale heat and gas request 2.6 and .8 at the same coordinates. | Reset the front and invalidate local surveys on a level change. |
| 13 | 65 | A full fire list still holds 96/96 positions after 100 zero-bid ticks 1,000 blocks away. Only emit removes old entries. | Prune distant positions before bidding so new fires can occupy slots. |
| 14 | 68 | After a same-level rollback from 100,000 to 0, both old track kinds revive. Following fails after the usual 8 or 10 ticks. | Clear future marks and follower deadlines. |
| 15 | 68 | Mobs OtterThrows and BearThrows retain prior ID 7 and action histories when the level epoch increments. | Forget per-entity histories on level changes. |
| 16 | 16, 68 | Mobs BaitballChurn expiry predicate keeps a tick-100,000 packet at tick 0. Normal expiry and disconnect pass. | Expire observations that now lie in the future. |

The budget cases 7–9 use 512 calls each with visibility and immersion accepted. The synthetic breath survey represents synchronized animals. Case 10 accepts all requests for 20 ticks, shorter than every sampled lifetime. Case 16 exercises the compiled expiry predicate directly. Cases 11–13 seed the emitter caches without loading terrain.

**Additional review.** The raw sand carry factor in WindGroundDebris gives 5.2 blocks/tick before jitter at 20 m/s, and its rate saturates at 1.5 m/s. Breath launch in the same wind changed from .488 to .102 blocks/tick in E3. The puff still grows with launch speed. Check the visual units without changing gameplay wind. Simulating the quake pitch clamp at +90° leaves +89.73310° after 60 ticks at strength 1, although the unclipped deltas cancel. Inspect camera-only compensation. Salar reflection at a low angle can reach over 235/255 alpha. Check coverage of partially wet 4 × 4 shoreline patches in salar terrain. None of these additional observations is counted as a strict failure.

## Reproduction notes

- **Water (15, 47–49).** In `RiverIntegrationTests` the strongest packed rapid at all 4,096 coordinates in the 64 × 64 fixture used to brighten every cell. The new band counts are 1,860 unchanged and 755, 738, 743 at 3%, 6%, 9% tint. An inactive band makes no above-water query in the paired WG helper. The fluid color is per surface cell, so exposed side faces can share it. Core's separate sunless flat-water fixture at speed 6 returned mean surf alpha 0, 82.95 and 180.72 out of 255 at breaking fractions 0, .5 and 1. Check the overlay and shore spray separately if a reach still looks white. The old breath provider used launch velocity to grow spray. At vertical input 1 its estimated size at age 85 was about 24.56. The new cliff spray fixture stays under .8 for at most 36 ticks.
- **Fog (50, 56–58).** At range 256 a cloud signal of .00101 used to bring a terrain horizon of 1,024 to about 256. A restricted nine-block view pulled a 2,048 cloud end to about 120 at sea mist .0125. Tests now check each horizon against its own clear value, including the doubled slider. In WG pair2, increasing clear view distance caused 45 hazy ticks. Pair3 yields zero, and .4 deck coverage stays at .4. At two seconds the cold backend stays pending until ready in the switch fixture. Real backend uploads remain a separate check.
- **Leaves (14, 53).** Minecraft 26.3 declares `tick()V` on `FallingParticle`. Only a leaf explicitly released by the crown emitter attaches Weather flight. Full gale shedding at a light breeze and the initial roll jump failed the new fixtures. The chosen 4–17 m/s ramp and eased response still need visual tuning. Only eligible, pre-routed leaves get WG water drift. Remaining flights stop on ground or at actual fluid height.
- **Wind and sky (22, 23, 34–36, 54, 61).** The old force-2 puff formula gave a midpoint size near 11.67 at age 76. Pair3 bounds even the largest tested roll below .8 through expiry. Clock rollback from 100,000 to 0 left sky bow demand at 3.605 and prevented a flock at tick 900 in pair2. Pair3 resets both on rollback and level change, and splits a single rounded rainbow budget. Aurora at phase .3 and strength .8 previously packed a negative alpha as 255 at tick 62. The paired lifecycle test checks packed alpha throughout.

The remaining client review should compare the same viewpoint with the addon on and off, then vary one input at a time. Priorities are rapid edges above and below the waterline, short restrictions at night, slow cloud handovers, crown releases across a crosswind and a riverbank, and world changes during storms. No game, renderer, sound or saved-world tests were run here.
