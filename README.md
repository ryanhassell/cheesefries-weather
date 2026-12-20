# Cheesefries’ Weather & Effects

A client extension for Minecraft 26.3. The local preview requires Core 0.13.0 and World Generator 0.14.1. The released 0.14.0 generator lacks the client rendering hooks. The weather simulation still runs in Core and World Generator.

Only the surface of breaking rapids picks up highlights. The fog layer combines observations of cloud, ground and sea mist. Falling leaves follow gusts, lose height faster when wet and pass to the existing river behavior on reaching water. The other weather effects stay in the original mod during the transition.

Build with JDK 25 and a directory containing the two matching dependency jars.

    .\gradlew.bat build "-PlocalMods=C:\path\to\jars"

This preview is under visual review. No release has been published.
