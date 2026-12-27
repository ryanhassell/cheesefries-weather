# Weather & Effects · 26.4.1

## Distant clouds and travel

Look toward a thick Soft cloud at the horizon. Move the camera sideways and check that the far side thins out before the draw limit. Switch to Puffy and cross a chunk boundary at low Cloud Distance. Pause on either side to check for gaps. Turn clouds off and on again, then restore your settings.

## Scheelite bearing

Craft an anemometer using scheelite for the bearing. Compare its held reading and placed redstone output with an anemometer made with ruby or sapphire at the same spot in the same weather.

## Storm approach

Read the anemometer as a storm approaches, passes over you and retreats. A storm on course to reach you can add “Storm nearing” to the reading. Watch the instrument’s redstone strength to check that the message leaves it unchanged. Compare a geothermal bank to a nearby ordinary lake in winter.

## Quick weather checks

Use an anemometer in freezing rain and check the instrument’s reading. The wind direction and redstone signal should stay consistent with the same wind in ordinary rain. Stand on a frozen lake and try `/season query` for a local ice reading.

## Clouds at short range

Set Cloud Distance to 2, turn clouds on and find a bank of cloud cover. Travel across several chunks beneath the bank. Check both directions at a tile edge. The edge should move with you. Watch for a missing band that pops back into view after another few steps. Restore your usual distance afterward.

## Sleet during a clock correction

In sustained sleet, face a dark hillside from open ground. Look for tiny, fast ice chips among any slower flakes. If the weather clock catches up while the local mix stays icy, check that new chips keep falling through the correction and recovery. Switch to Minimal and let existing chips settle. Return to All, then enter the Nether while chips are falling. Check for strays on arrival. Record the particle setting and a short moving view. Use video to check for a pause in the fall.

A controlled 26.4.1 replay in Planet r113 recorded ice pellets through the hold, correction and recovery. Minimal drew zero pellets. The client cleared 198 queued effects when leaving the Overworld and drew no residual ice in 84 frames in the Nether. This was a scripted weather sequence on a flat test world. Record a hillside view separately to check visibility against natural terrain.

## Storms on the Globe

On the Globe, enable the atmosphere and hover over a surveyed chunk near you while ice pellets fall with rain. In the mixed band, the Globe should read **Rain + sleet** when pellets account for at least half the solid precipitation. Compare that with a mixed shower dominated by snowflakes. Check the reading again with the atmosphere hidden.

On the Globe, turn the atmosphere on and zoom from the world view into a storm along the outer coast of a bounded planet. Slowly pan past the shore and back. Check that regional weather remains visible over the part of the map still inside the planet. Look for stale weather when changing region or dimension. Repeat with the atmosphere hidden to check for leftovers.

## Archived 26.3 visual route

These notes describe an earlier build. Some commands, river names and water effects have since been retired.

**MB-151 and MB-172 await play.** Commands checked in WG `2d1bcfa`, paired with Weather `6f1f363`. Use a disposable Creative planet with commands enabled, Fancy clouds, Particles All, Fog Density 100% and subtitles. Wait for `/planet atmosphere` to report running. Save matching shots with seed, position, direction, settings and `/weather query`. Repeat the first three scenes without Weather on the same dependencies.

1. **White water.** Go to a result from `/planet locate river_type cascade` or `/planet locate river_type step_pool`. Check `/planet inspect` and `/planet river`. View a shallow lip side-on and underwater. Toggle Water Waves, waiting ten seconds per view. Restore it and toggle Sea Foam and Spray under Realistic Worldgen Particles → Water and Bioluminescence. Which switch removes a white sheet or floating foam? Compare `/planet locate clear_river` with `/planet locate meltwater_river` if available. Currents should persist.
2. **Fog.** Use cloud base, top and visibility from `/weather query`. Enter a partial low cloud slowly. Hold three seconds facing a ridge. Change render distance 4 → 32 → 4 chunks, recording any server cap. Check for instant whitening, then compare settled views at night and at Fog Density 0% and 200%. Underwater visibility should ignore the slider.
3. **Leaves.** Turn Seasonal Leaf Colors off and River leaves on. Face an exposed oak or poplar within six vertical blocks of a cross-current. Compare separate runs of `/weather wind 2 0 300s`, `/weather wind 20 0 300s` and `/weather wind 20 180 300s`. Allow the 120-second ramp. Verify actual wind. Zero points east and 180 west. Follow one release from crown to current. Flag immediate landings, launches or clipping. Compare River leaves off and restore. Try `/weather event rain 300s here` for wet fall and rustle.
4. **Storm.** From dry ground use `/weather storm 2 here`. Compare sky darkness, ground rain, wind and sound outdoors, under glass and indoors. Rejoin and check for doubled audio. Between scenarios `/weather reset` fades **all** commanded weather. Use only on this test planet.
5. **Clouds.** Face a hill. Use `/planetclouds stats on` and `/planetclouds debugsky frozen`. Cycle Vanilla, Evolved → Puffy Voxel → Soft Volumetric → Vanilla, Evolved. Check gaps, double decks and shadow stability. Compare Fast (first style, Low), Off and Fancy. Watch `/planetclouds debugsky rigid` drift for one minute. Save fallback notices and `[cloudstats]` from latest.log. Finish with `/planetclouds debugsky off` and `/planetclouds stats off`. Synthetic geometry cannot establish live fog behavior.

### Historical checklist corrections

- **cloud-ingame** retains the optional `/planetclouds probe on` and `/planetclouds probe off` with clouds enabled. Cold handovers can exceed two seconds. The stall limit is ten.
- **p2-ingame** has obsolete authority and legacy fallback steps. Observe actual readiness and arrival times.
- **wave1-ingame** has useful shelter and rejoin checks. A 60-second wind test ends mid-ramp. Use `here` for local events. LARGE and VERY_LARGE worker cost, natural lightning and multiplayer behavior need separate tests.

Sources include `PlanetCommands`, `PlanetSites`, `LocalWeatherCommands`, `AtmosphereCommands`, `CloudProbeCommand`, `CloudStyleSwitch`, Core `Perturbations` and `AtmosphereReadout`.
