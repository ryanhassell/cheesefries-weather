package org.cheesefries.weather;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.SectionPos;
import org.realisticworldgen.client.Air;
import org.realisticworldgen.client.AirSky;
import org.realisticworldgen.client.AtmosphereSkyMapping;
import org.realisticworldgen.client.CloudFog;
import org.realisticworldgen.planet.PlanetConfig.Topology;
import org.realisticworldgen.planet.atmosphere.AtmosphereNow;
import org.realisticworldgen.planet.atmosphere.WeatherFrame;

/** A discontinuous camera move only ends the old fog transition when the destination is sampled. */
public final class SkyTravel {
    public interface Arrival {
        boolean cheesefries$waterArrival();
    }

    private double x = Double.NaN, y, z;
    private boolean submerged, waterArrival;

    public void clear() {
        x = Double.NaN;
        submerged = waterArrival = false;
    }

    public boolean moved(AtmosphereNow now, double x, double y, double z) {
        return moved(now, x, y, z, null, true, false);
    }

    /** Ease toward WG's missing-data sky instead of importing a distant packet's edge storm. */
    public static AtmosphereSkyMapping.Input localSky(AtmosphereSkyMapping.Input input, AtmosphereNow now,
                                                       double x, double z) {
        return !input.ready() || covered(now, x, z) ? input : AtmosphereSkyMapping.Input.clear(input.renderEnd());
    }

    public boolean needsSurvey(AtmosphereNow now, Air.State state) {
        return survey(now, state, true);
    }

    // Runoff belongs to the site being left. A distant destination need not be
    // loaded or covered yet, but the previous window still tells us how to wrap.
    public boolean leftRainSite(AtmosphereNow now, Air.State state) {
        // No canopy survey during a dive. Measure displacement from the last site,
        // even if a swimmer crosses the whole survey area in small steps.
        return now.ready() && moved(now, state.x, state.y, state.z, null, false, state.underwater);
    }

    // Keep a separate anchor while stored rain drains under snow or sleet. It
    // must not replace the previous position used to spot an abrupt return warp.
    public boolean leftWetCanopy(AtmosphereNow now, Air.State state, boolean storedWater) {
        if (!now.ready()) return false;
        boolean solidOnly = storedWater && state.localWeather && state.rain == 0 && state.snow > 0;
        // Always update the anchor, but a local return to rain is not a teleport.
        boolean outside = moved(now, state.x, state.y, state.z, null, false, solidOnly);
        return solidOnly && outside;
    }

    // Vanilla levels have no atmosphere windows or wrapped coordinates. Their
    // shelter, depth and bed readings depend only on the destination chunk.
    public boolean needsShelterSurvey(AtmosphereNow now, Air.State state) {
        return survey(now, state, state.localWeather);
    }

    private boolean survey(AtmosphereNow now, Air.State state, boolean requireFrame) {
        boolean arrival = moved(requireFrame ? now : AtmosphereNow.EMPTY, state.x, state.y, state.z,
                state.level, requireFrame, false);
        waterArrival = arrival && submerged && state.underwater;
        submerged = state.underwater;
        return arrival;
    }

    public boolean waterArrival() { return waterArrival; }

    public static void surveyed(Air.State state) {
        if (state.underground && !state.underwater) {
            AirSky.forget();
            CloudFog.capture(null);
        }
    }

    private boolean moved(AtmosphereNow now, double x, double y, double z, ClientLevel level,
                          boolean requireFrame, boolean holdSite) {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) return false;
        double dx = x - this.x, dy = y - this.y, dz = z - this.z;
        // Match the 26.3 position packet's long move boundary. A wrapped seam is local travel.
        boolean jump = dx * dx + dy * dy + dz * dz > 64 * 64;
        if (jump && requireFrame && (!(now.staleFactor() > 0) || !covered(now, x, z))) return false;
        if (jump && now.ready()) {
            var frame = now.alpha() > 0 ? now.frameB() : now.frameA();
            if (frame != null && frame.topology() == Topology.WRAPPED) {
                dx = Math.IEEEremainder(dx, frame.globalCellsX() * frame.cellWidth());
                dz = Math.IEEEremainder(dz, frame.globalCellsZ() * frame.cellWidth());
                jump = dx * dx + dy * dy + dz * dz > 64 * 64;
            }
        }
        if (jump && level != null && !level.getChunkSource().hasChunk(
                SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(z))) return false;
        if (holdSite && !jump && Double.isFinite(this.x)) return false;
        this.x = x;
        this.y = y;
        this.z = z;
        return jump;
    }

    // Only the frames contributing to the interpolated sample need to cover the camera.
    public static boolean covered(AtmosphereNow now, double x, double z) {
        double a = now.alpha();
        return now.ready() && Double.isFinite(a)
                && (a >= 1 || covers(now.frameA(), now.sourceId(), x, z))
                && (a <= 0 || covers(now.frameB(), now.sourceId(), x, z));
    }

    private static boolean covers(WeatherFrame frame, long source, double x, double z) {
        if (frame == null || frame.sourceId() != source) return false;
        double width = frame.cellWidth();
        if (!(width > 0) || !Double.isFinite(width)) return false;
        double col = (x - frame.blockX(frame.originX())) / width + .5;
        double row = (z - frame.blockZ(frame.originZ())) / width + .5;
        if (frame != null && frame.topology() == Topology.WRAPPED) {
            col -= Math.floor(col / frame.globalCellsX()) * frame.globalCellsX();
            row -= Math.floor(row / frame.globalCellsZ()) * frame.globalCellsZ();
        }
        return col >= 0 && row >= 0 && col < frame.cellsX() && row < frame.cellsZ();
    }
}
