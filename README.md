# Cheesefries’ Weather & Effects 0.1.21

For Minecraft Java **26.4.1**, Java 25, Fabric Loader 0.20.1 and Fabric API 0.170.0+26.4.1.

Selected surface cells in breaking rapids pick up stable highlights. Exposed sides of the same cell can share its tint. Fog combines cloud, ground and sea observations while respecting existing visibility limits. Carried leaves follow gusts and lose height faster when wet. World Generator routes eligible leaves near water into its existing river behavior. Other carried leaves stop on landing or at fluid height.

## Install

Install this client extension with Core 0.14.21 and World Generator 0.15.21. Leave it out of the dedicated server mods folder.

Place `cheesefries-weather-0.1.21.jar` and its dependencies in the instance’s `mods` folder. Remove older copies and match the server’s versions for shared mods.

## Build from source

Build Core first. Build World Generator next. Place the matching dependency JARs together and run `./gradlew build -PlocalMods=/absolute/path/to/jars`. On Windows use `.\gradlew.bat build "-PlocalMods=C:\path\to\jars"` with JDK 25. The resulting JAR is in `build/libs/`.

For the full integration checks, include Biomes 0.6.21 and Mobs 0.62.21 in the dependency directory and add `-PcheckPair=strict`.

## Matching versions for 26.4.1

Core 0.14.21 · World Generator 0.15.21 · Biomes 0.6.21 · Mobs 0.62.21 · Weather & Effects 0.1.21
