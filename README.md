# Cheesefries’ Weather & Effects

## Local port for Minecraft Java 26.4.1

This source builds a local test jar with the Preview 5 version number. Use Java 25, Fabric Loader 0.20.1 and Fabric API 0.170.0+26.4.1. Keep this set separate from the 26.3 jars with the same filenames. Use a fresh test world. Existing saves have not been tested on this port.

Install this add-on only on the client with Core 0.13.1-preview.5 and World Generator 0.14.1-preview.5 built for 26.4.1. The simulation runs without it.

Selected surface cells in breaking rapids pick up stable highlights. Exposed sides of the same cell can share its tint. Fog combines cloud, ground and sea observations while respecting existing visibility limits. Carried leaves follow gusts and lose height faster when wet. World Generator routes eligible leaves near water into its existing river behavior. Other carried leaves stop on landing or at fluid height.

Build with JDK 25 and a directory containing the two matching dependency jars.

    .\gradlew.bat build --offline --no-daemon --max-workers=1 "-PlocalMods=C:\path\to\jars"

The offline command assumes Gradle and Minecraft dependencies are already cached. It runs the checks compatible with the original preview. For updated World Generator builds, append `-PcheckPair`. If the same directory also holds one Biomes and one Mobs jar, Gradle adds both to the test runtime and runs their integration checks. They remain optional for the addon.

Use `-PcheckPair=strict` to turn the E2 findings marked `OPEN` in test output into failing assertions. For the full strict suite, put the matching Biomes and Mobs jars in the same directory. The [effect register](EFFECT-REGISTER.md) identifies the jars, reproduction steps and remaining visual checks.

The [visual route](VISUAL-CHECKS.md) covers the priority scenes for MB-151 and MB-172.

This preview is under visual review. No release has been published.
