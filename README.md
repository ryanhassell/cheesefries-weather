# Cheesefries’ Weather & Effects 0.1.148

For Minecraft Java **26.4.1**, Java 25, Fabric Loader 0.20.1 and Fabric API 0.170.0+26.4.1.

[Install](#install) · [Build from source](#build-from-source) · [Full modpack](https://github.com/ryanhassell/cheesefries-planet/releases/latest)

## What’s new

Changing cloud style or leaving a world now releases the old terrain cache immediately. Both cloud styles wait until they need terrain before reserving memory for the next view. The same clouds, weather settings and cloud distance apply.

## Earlier changes in r163

Use this client build with Core 0.14.146 and World Generator 0.15.147. The paired World Generator update keeps distant tornado debris away from your new position after respawn. Your weather settings carry over.

## Earlier changes in r162

Changing between Fast and Fancy keeps the current cloud shapes visible while the replacement loads. The game skips rebuilding the layer that’s about to disappear. Gusts crossing the seam of a wrapped planet now sound at the same distance on both sides. Respawning clears thunder queued at your previous position.

## Earlier changes in r161

Use this client extension with Core 0.14.145 and World Generator 0.15.145 for the cloud distance and weather timing fixes. Your current cloud settings carry over.

## Earlier changes in r159

When you switch cloud styles and turn clouds off mid-change, the time spent with clouds off no longer counts against the loading timeout.

## Earlier changes in r158

In Vanilla Evolved and Puffy Voxel skies, the cloud renderer now checks for a new view sooner when movement and cloud drift combine. This helps the next cloud layer appear in time.

## Earlier changes in r157

Distant rain and snow stay visible across the planet seam. A late update from an earlier storm no longer hides the next hail shower.

## Earlier changes in r156

Respawning clears the weather from the place you died. Old storms no longer leave fresh glaze on newly surveyed faces. Removing a leaf or blocking the gap beneath it stops new drips and their sounds.

## Earlier changes in r155

After a short teleport, cloud cover and fog can now catch up to your new location without replaying a correction from the previous one. Use matching Core and World Generator builds.

## Earlier changes in r154

As a storm moves on, splashes on dry ground stop even if rain is still falling nearby. The matching World Generator now checks the landing spot again. Leaves can still drip after rain.

## Earlier changes in r153

Extra splashes in shallow hollows now require heavy rain at the hollow itself. Wet leaves can still drip as the rain eases. While switching cloud styles, a full work queue can now recover on later frames even while paused. The matching World Generator includes both corrections.

## Earlier changes in r152

Increasing Cloud Distance while moving now schedules the next cloud tiles before the expanding edge reaches them. Open water waits for the weather clock to catch up before it can start freezing. Both corrections are in World Generator.

## Earlier changes in r151

Crossing a snowy ridge now updates the mix of sleet and flakes as soon as the local ground height is known. On wrapped planets, lightning across the map seam now lights the nearby sky and appears on the same side as the sound. These fixes ship in Core and World Generator.

## Earlier changes in r150

After a few flakes pass through a light shower, rain can resume immediately if liquid precipitation stayed dominant. Snow depth now uses the available nearby measurements when a record is missing, smoothing steps between cells while keeping measured bare ground.

## Earlier changes in r149

After fast travel, the sky now ignores rain or snow at the edge of the previous location’s weather data. This prevents a brief false storm when moving between dry places. Soft Volumetric clouds also hold their transition steady when a client repeats a tick.

## Earlier changes in r148

Wind wisps now rise over obstacles or fade when blocked, keeping trails out of walls without adding particles.

## Earlier changes in r147

With Soft Volumetric clouds, trailing rain now follows the ground beneath it on slopes. Previously it could stop above a valley or extend too far down a ridge.

## Earlier changes in r146

Turning Puffy clouds off and back on can now recover a missed tile update. The paired Core also fixes valley rain lingering on snowy ridges and mountain snow lingering in warmer valleys.

## Earlier changes in r145

Puffy clouds use a faster tile lookup in the paired World Generator. Switching levels clears old rain fronts. A delayed blizzard can no longer add powder on chunk arrival using an outdated storm frame.

## Earlier changes in r144

Weather & Effects pairs with the r144 winter ice fix in World Generator. The cloud settings are unchanged.

## Earlier changes in r143

Vanilla Evolved clouds keep their rain shading when a frame is missed during a weather recovery. The matching World Generator uses your saved season calendar when estimating evaporation across gaps in weather records.

## Earlier changes in r142

Cloud detail responds when you fly up or down without moving sideways. Light rain can start during a mixed shower when the snow is too faint to produce visible flakes. Use the matching World Generator for both fixes.

## Earlier changes in r141

Pair Weather & Effects with the r141 World Generator to keep tornado debris within its particle limit when the server corrects the clock.

## Earlier changes in r140

Use Weather & Effects with the matching World Generator for the light rain timing fix.

## Earlier changes in r139

Pair Weather & Effects with the matching World Generator for the snow correction near low clouds. Existing cloud and particle preferences carry over.

## Earlier changes in r138

Use the matching r138 World Generator for the globe forecast and snowmelt fixes. The Weather & Effects client keeps its existing cloud and particle settings.

## Earlier changes in r137

Windblown leaves now stop when their diagonal path crosses the corner of a snowbank or water surface.

## Earlier changes in r136

Use Weather & Effects 0.1.120 on the client with Core 0.14.120 and World Generator 0.15.120. The cloud distance and sky lighting changes run in World Generator.

## Earlier changes in r135

Use Weather & Effects 0.1.119 on the client with Core 0.14.119 and World Generator 0.15.119. The dry-weather leaf fix runs in World Generator.

## Earlier changes in r134

Use Weather & Effects 0.1.118 on the client with Core 0.14.118 and World Generator 0.15.118. The portal and blizzard corrections run in World Generator.

## Earlier changes in r133

Use Weather & Effects 0.1.117 on the client with Core 0.14.117 and World Generator 0.15.117. The snow fixes run in those two mods.

## Earlier changes in r132

Use this client-only build with Core 0.14.116 and World Generator 0.15.116. World Generator handles the snow calendar and catch-up fixes.

## Earlier changes in r131

Pair this client-only release with Core 0.14.115 and World Generator 0.15.115 for the precipitation and ice fixes.

## Earlier changes in r130

Install this client-only companion with Core 0.14.114 and World Generator 0.15.114. The matching World Generator build updates the cloud renderers. It checks newly visible tiles during distance changes and avoids a redundant Soft Volumetric refresh when you move back before a capture finishes.

## Earlier changes in r129

Use this client-only build with Core 0.14.113 and World Generator 0.15.113. Both Planet editions use the same Weather & Effects jar.

## Earlier changes in r128

Install this client companion with World Generator 0.15.112. That build fixes a drawing error that could close the game as a wind streak, tornado or salt reflection came into view with Improved Transparency enabled.

## Earlier changes in r127

Install this client companion with World Generator 0.15.111 for the cloud and storm sound fixes. Switching clouds off and back on keeps the active sky, and switching styles releases the old cloud buffers. Existing graphics preferences carry over.

## Earlier changes in r126

In heavy local rain the sunlit edges of cloud banks dim while the underside stays visible. Clear days, snow and night skies keep their usual lighting. Use this client extension with World Generator 0.15.110 for the new cloud timing. Leave it out of the server mods folder.

## Earlier changes in r125

Pair this client extension with World Generator 0.15.109. That version handles the fixes for stale weather on joining, snow under glass, blizzard particles and river spray. Leave Weather & Effects out of the server mods folder.

## Earlier changes in r124

Pair this client extension with World Generator 0.15.108. World Generator contains the fixes for cloud uploads, tornado debris after resource reloads, and repeated hail sounds when game time is frozen. This extension remains client-only.

## Earlier changes in r123

Pair this client extension with the matching World Generator. River particles follow surface drops, ice checks recent weather, and tornado debris waits for the funnel after a gap in weather updates. The renderer changes are in World Generator.

## Earlier changes in r122

Install Weather & Effects on the client. The matching World Generator handles the new light rain threshold and fades sunlight after a shower according to your cloud-distance setting.

## Overview

Explore the Overworld after dark to see a faint band of stars and dust across the sky. Rain dims the stars. On clear nights, watch for a shooting star anywhere in the sky. At normal game speed, one appears at a varying time in each 56-second window and lasts 0.55 to 0.85 seconds.

When a shooting star crosses the center of your telescope on a clear Overworld night, the eyepiece briefly shows its compass direction and elevation. This works with a handheld or mounted telescope. Constellation sightings and active directions take priority.

[Reading a storm](#reading-a-storm) · Globe controls, hurricane tracks and local conditions

## Finding constellations

On a clear Overworld night, look for three bright stars in a short row. They form Orion’s belt. You can see the stars with the naked eye as the sky turns. A **Telescope** from World Generator reveals the lines between them and records your discoveries. A vanilla spyglass cannot identify patterns.

- **Handheld.** Stack a Brass Hand Lens, a brass ingot and a silver ingot in one crafting column, top to bottom. In first person, hold **Use** to look through the telescope.
- **Mounted.** Use the telescope on a Telescope Stand to mount it. With your main hand empty, hold **Use** on the stand and look up. Release to stop viewing. Sneak and use the stand with an empty hand to retrieve the telescope.
- **Focus.** Start at 8× to see the whole pattern. Sneak while viewing for a closer 20× look.

### Discovery journal

Keep the HUD visible and sweep the sky slowly. When faint lines appear, center the figure and hold steady until the bar fills, about 0.7 seconds at normal speed. The telescope shows the name and your discovery count. Rain interrupts observation.

Center a constellation you already know in a handheld or mounted telescope to see its compass bearing and elevation. Bearings run clockwise from north. Near the horizon or directly overhead, the telescope hides unreliable readings. On very small screens the prompt moves above the center to leave room for the armor bar.

To find a constellation again, type `/stargaze` for the IDs in your journal. If you have discovered Orion, try `/stargaze orion` and raise your telescope on a clear night. Follow the turn and tilt hints to center the figure. If the figure is below the horizon, the guide can show its direction at midnight. Use `/stargaze off` to cancel. The guide stops after one minute or when you lower the scope.

There are 12 patterns to find. The six inspired by Earth’s sky use fictional positions and scales.

- **Real sky patterns** include Orion, the Big Dipper, Cassiopeia, Lyra, the Northern Cross and the Sickle of Leo.
- **Fictional patterns** include the Leaping Salmon, the Pickaxe, the Lantern, the Sailboat, the Sea Turtle and the Mask. Look for the Mask’s uneven square eyes and crooked grin.

The client saves discoveries in `config/cheesefries-weather/constellations/`, separately for each player and singleplayer world or multiplayer server address. If the journal says **This session only**, new discoveries will be lost when you disconnect.

## Night sky settings

Both effects are on by default. Edit `config/cheesefries-weather.properties` in your Minecraft instance and restart the client to apply changes.

- Set `shootingStars=false` to keep the star field and constellation discovery without meteors.
- Set `nightSky=false` to restore vanilla stars and disable meteors and constellation discovery. Your saved discoveries stay on disk.

## Weather and water

Gusts carry fallen leaves, which drop faster when wet and can drift downstream. Breaking rapids catch the light. Cloud cover, ground conditions and sea mist affect visibility.

Watch where a salmon lands after a leap. If the river is moving, the ring follows the current for a moment. A jump in the clock or a large position correction no longer causes a splash on its own.

During a tropical cyclone, look for nearby boats rocking on exposed water as the wind reaches gale strength. The motion is visual only. Steering and passenger movement stay the same.

## Reading a storm

Place a **Globe** from World Generator and use it to open the map. Press **T** to turn weather on if the symbols are hidden. Press **V** to switch between the globe and regional views. Scroll to zoom or press **R** to recenter. The pocket **Atlas** shares surveyed terrain and pins. Use the Globe for live weather.

- **Hover the storm marker.** A hurricane can move east at 4 m/s while its peak winds reach 48 m/s. Use **Moves** to follow the track. **Peak wind** describes the strongest wind in the storm. Move the pointer off the marker to inspect a place.
- **Compare the map with the shore.** The cloud percentage and rain colors cover an area. Even at close zoom a narrow downpour can be stronger than the map suggests. A nearby surveyed spot can also show local wind and what’s falling. Use those readings alongside what you see on the water.
- **Watch for the second wall.** Natural hurricanes form on Medium and larger planets. A clear patch near the center can be the eye. The far wall may still be coming, and a separate **Band tornado** can appear over land well away from the eye.

On a north-up map, hurricane winds usually turn counterclockwise in the north and clockwise in the south. In seasonal regions, summer in one hemisphere coincides with winter in the other. Near the equator, a spot can read **Tropical** or **Aseasonal** instead.

At **20 ticks per second** with the normal weather clock, a storm cell that becomes a supercell typically lives **10–20 real minutes** from first growth. In one Medium example, it spent 16 minutes as a supercell and its core covered one spot for 12 minutes. Hurricanes can last much longer. A storm can move beyond your cloud view while it’s still active.

## Wind and thaw

Watch an outdoor campfire during strong winds. Smoke leans downwind near the fire, while a solid wall upwind or a roof shelters the plume. On a dry thaw, the last layer of natural ice can leave a single drop on nearby grass or a fern. Both effects respect the Minimal particle setting.

## Weather on the move

- Grit rattles more quietly in a light breeze along canyon walls. It falls silent when you dive.
- A swim no longer pauses the timer for drops falling from wet leaves.
- Windblown leaves start at the right size for their distance, so the first frame no longer flashes a full-sized particle in the distance.

## Cloud compatibility

Fixed a startup or rendering failure that could occur when the companion World Generator was compiled without Java debugging information. The same cloud styles and video controls remain available. Use the matching World Generator for the shared storm shapes and cloud rendering fixes.

## Wind, snow and rain on leaves

A leaf blowing over a snowbank now checks the snow surface along its path, so it can land on the lip without slipping through the drift. Drips from a wet canopy no longer follow you across a teleport or persist through a long walk into cold sleet. This remains a client-only mod.

## Observing the night sky

Use a handheld telescope or a mounted one to frame a constellation and hold it steady for about 0.7 seconds. A roof or hillside blocks discovery. A clear line of sight through a glass window works. Your journal keeps previously learned shapes and now gives a better hint when the stars are hidden by weather. Weather & Effects remains client-only.

Sleet now keeps falling as ice pellets while the weather clock catches up. Pellets still follow the local mix of snow and ice, and shelter and Minimal particles still block the effect. This is a client-only change.

## Install

Install this client extension with Core 0.14.147 and World Generator 0.15.148. Leave it out of the dedicated server mods folder.

Place `cheesefries-weather-0.1.148.jar` and its dependencies in the instance’s `mods` folder. Remove older copies and match the server’s versions for shared mods.

## Build from source

Build Core first. Build World Generator next. Place the matching dependency JARs together and run `./gradlew build -PlocalMods=/absolute/path/to/jars`. On Windows use `.\gradlew.bat build "-PlocalMods=C:\path\to\jars"` with JDK 25. The resulting JAR is in `build/libs/`.

For the full integration checks, include Biomes 0.6.148 and Mobs 0.62.148 in the dependency directory and add `-PcheckPair=strict`.

## Matching versions for 26.4.1

Core 0.14.147 · World Generator 0.15.148 · Biomes 0.6.148 · Mobs 0.62.148 · Weather & Effects 0.1.148
