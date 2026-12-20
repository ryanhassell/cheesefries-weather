# Cheesefries’ Weather & Effects

A client extension for Minecraft 26.3. The local preview requires Core 0.13.0 and World Generator 0.14.1. The released 0.14.0 generator lacks the client rendering hooks. The weather simulation still runs in Core and World Generator.

Selected surface cells in breaking rapids pick up stable highlights. Exposed sides of the same cell can share its tint. Fog combines cloud, ground and sea observations while respecting existing visibility limits. Carried leaves follow gusts and lose height faster when wet. World Generator routes eligible leaves near water into its existing river behavior. Other carried leaves stop on landing or at fluid height.

Build with JDK 25 and a directory containing the two matching dependency jars.

    .\gradlew.bat build --offline --no-daemon --max-workers=1 "-PlocalMods=C:\path\to\jars"

The offline command assumes Gradle and Minecraft dependencies are already cached. Append `-PcheckPair` for the full headless suite against the updated World Generator jar. The original preview lacks the follow-up hooks. The [effect register](EFFECT-REGISTER.md) lists the verified jar, individual effects, regression fixtures and outstanding visual checks.

This preview is under visual review. No release has been published.
