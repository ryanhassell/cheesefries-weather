package org.cheesefries.weather;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class NightSkyTests {
    private static ByteBuffer mesh() {
        ByteBuffer out = ByteBuffer.allocate(NightSky.BYTES).order(ByteOrder.nativeOrder());
        NightSky.build(out);
        assertEquals(out.capacity(), out.position());
        return out.flip();
    }

    @Test void stableBoundedSkyAndSeam() {
        ByteBuffer data = mesh();
        assertEquals(data, mesh());
        assertTrue(data.capacity() < 524288);
        for (int i = 0; i < NightSky.SKY; i++) {
            int offset = i * NightSky.STRIDE;
            float x = data.getFloat(offset), y = data.getFloat(offset + 4), z = data.getFloat(offset + 8);
            assertEquals(100, Math.sqrt(x*x + y*y + z*z), .002);
            assertEquals(255, data.get(offset + 15) & 255);
        }
        int wrap = (NightSky.SEGMENTS - 1) * NightSky.ROWS * 6;
        for (int row = 0; row < NightSky.ROWS; row++) {
            int left = row * 6 * NightSky.STRIDE;
            int right = (wrap + row * 6 + 1) * NightSky.STRIDE;
            assertEquals(data.slice(left, 16), data.slice(right, 16));
        }
    }

    @Test void softBandVariedStarsAndClearMoon() {
        ByteBuffer data = mesh();
        int band = NightSky.SEGMENTS * NightSky.ROWS * 6;
        int bright = 0, warm = 0, cool = 0, disc = 0, dust = 0;
        for (int i = 0; i < NightSky.SKY; i += 6) {
            int off = i * NightSky.STRIDE;
            int r = data.get(off + 12) & 255, b = data.get(off + 14) & 255;
            if (i < band) {
                assertTrue(b <= 30);
                if (b > 9) dust++;
                continue;
            }
            if (r > 155) bright++;
            if (r > b + 15) warm++;
            if (b > r + 15) cool++;
            if (data.getFloat(off + 4) < -98.9f) {
                assertEquals(0, r + b);
                disc++;
            }
        }
        assertTrue(dust > 100 && dust < 1200);
        assertTrue(disc > 0 && bright > 25 && bright < 400 && warm > 100 && cool > 100);
    }

    @Test void duskAndLocalRain() {
        assertEquals(0f, NightSky.light(0, 1));
        assertEquals(0f, NightSky.light(.5f, 0));
        assertEquals(1f, NightSky.light(.5f, 1));
        assertEquals(.25f, NightSky.light(.25f, .5f));
        for (int i = 1; i <= 100; i++) {
            assertTrue(NightSky.light(i / 200f, 1) > NightSky.light((i - 1) / 200f, 1));
            assertTrue(NightSky.light(.5f, i / 100f) > NightSky.light(.5f, (i - 1) / 100f));
        }
    }

    @Test void briefSparseSkyFixedTrailsEvenInOldWorlds() {
        long last = 0;
        for (long w = 50000000; w < 50000064; w++) {
            int duration = 0;
            float travel = -1;
            for (long tick = w * NightSky.WINDOW; tick < (w + 1) * NightSky.WINDOW; tick++) {
                var m = NightSky.meteor(tick + .5);
                if (m == null) continue;
                if (duration++ == 0) assertTrue(tick - last > 420);
                else assertEquals(last + 1, tick);
                assertEquals(m, NightSky.meteor(tick + .5));
                assertTrue(m.travel() > travel && m.intensity() > 0 && m.intensity() <= 1);
                var mat = new Matrix4f().rotateY(m.yaw()).rotateX(-m.altitude()).rotateZ(m.roll()).rotateY(m.travel());
                assertTrue(mat.transformPosition(new Vector3f(0, 0, 100)).y > 15);
                travel = m.travel();
                last = tick;
            }
            assertTrue(duration >= 11 && duration <= 17);
            assertNull(NightSky.meteor(last + 1));
        }
    }

    @Test void noRewritingPlayerOptions(@TempDir Path dir) throws Exception {
        Path config = dir.resolve("night.properties");
        assertEquals(new NightSkyOptions(true, true), NightSkyOptions.load(config));
        Files.writeString(config, "shootingStars=false");
        assertEquals(new NightSkyOptions(true, false), NightSkyOptions.load(config));
        Files.writeString(config, "nightSky=false");
        assertEquals(new NightSkyOptions(false, false), NightSkyOptions.load(config));
        assertEquals("nightSky=false", Files.readString(config));
    }
}
