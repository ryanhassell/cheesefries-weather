# Cheesefries’ Weather & Effects

A client extension for Minecraft 26.3. The local preview requires Core 0.13.0 and World Generator 0.14.1. The released 0.14.0 generator lacks the client rendering hooks. The weather simulation still runs in Core and World Generator.

Selected surface cells in breaking rapids pick up stable highlights. Exposed sides of the same cell can share its tint. Fog combines cloud, ground and sea observations while respecting existing visibility limits. Carried leaves follow gusts and lose height faster when wet. World Generator routes eligible leaves near water into its existing river behavior. Other carried leaves stop on landing or at fluid height.

Build with JDK 25 and a directory containing the two matching dependency jars.

    .\gradlew.bat build --offline --no-daemon --max-workers=1 "-PlocalMods=C:\path\to\jars"

The offline command assumes Gradle and Minecraft dependencies are already cached. It runs the checks compatible with the original preview. For updated World Generator builds, append `-PcheckPair`. If the same directory also holds one Biomes and one Mobs jar, Gradle adds both to the test runtime and runs their integration checks. They remain optional for the addon.

Use `-PcheckPair=strict` to turn findings marked `OPEN` into failing assertions. The E2 integration snapshot reproduced 16 failures. The E4 run passed all 164 checks with World Generator `2d1bcfa`, Mobs `cbebb67` and the same Core and Biomes jars. The [effect register](EFFECT-REGISTER.md) identifies the builds and remaining risks. The [visual route](VISUAL-CHECKS.md) covers the priority scenes for MB-151 and MB-172.

This preview is under visual review. No release has been published.
