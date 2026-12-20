package org.realisticworldgen.client;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Record open cross-mod reproductions in the report. Require their fixes with -PcheckPair=strict. */
final class EffectProbe {
    private EffectProbe() {}

    static void check(boolean fixed, String message) {
        if (!fixed) System.out.println("OPEN " + message);
        if (Boolean.getBoolean("weather.verifyFixes")) assertTrue(fixed, message);
    }
}
