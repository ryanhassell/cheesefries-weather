package org.cheesefries.weather;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Properties;

record NightSkyOptions(boolean enabled, boolean shootingStars) {
    static NightSkyOptions load(Path file) {
        Properties values = new Properties();
        try {
            if (Files.notExists(file)) {
                Files.writeString(file, """
                        # Client only. Restart Minecraft after editing.
                        # false restores the vanilla sky and disables meteors.
                        nightSky=true
                        shootingStars=true
                        """, StandardOpenOption.CREATE_NEW);
            }
            try (var in = Files.newBufferedReader(file)) {
                values.load(in);
            }
        } catch (IOException | IllegalArgumentException e) {
            System.getLogger("cheesefries_weather").log(System.Logger.Level.WARNING,
                    "Cannot load night sky options, using defaults", e);
            values.clear();
        }
        boolean enabled = Boolean.parseBoolean(values.getProperty("nightSky", "true").trim());
        return new NightSkyOptions(enabled,
                enabled && Boolean.parseBoolean(values.getProperty("shootingStars", "true").trim()));
    }
}
