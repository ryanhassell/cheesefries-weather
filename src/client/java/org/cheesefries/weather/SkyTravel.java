package org.cheesefries.weather;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.SectionPos;
import org.realisticworldgen.client.Air;
import org.realisticworldgen.client.AirSky;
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
        return moved(now, x, y, z, null);
    }

    public boolean needsSurvey(AtmosphereNow now, Air.State state) {
        boolean arrival = moved(now, state.x, state.y, state.z, state.level);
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

    private boolean moved(AtmosphereNow now, double x, double y, double z, ClientLevel level) {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) return false;
        double dx = x - this.x, dy = y - this.y, dz = z - this.z;
        // Match the 26.3 position packet's long move boundary. A wrapped seam is local travel.
        boolean jump = dx * dx + dy * dy + dz * dz > 64 * 64;
        if (jump) {
            double a = now.alpha();
            if (!now.ready() || !Double.isFinite(a) || !(now.staleFactor() > 0)
                    || (a < 1 && !covers(now.frameA(), now.sourceId(), x, z))
                    || (a > 0 && !covers(now.frameB(), now.sourceId(), x, z))) return false;
            var frame = a > 0 ? now.frameB() : now.frameA();
            if (frame.topology() == Topology.WRAPPED) {
                dx = Math.IEEEremainder(dx, frame.globalCellsX() * frame.cellWidth());
                dz = Math.IEEEremainder(dz, frame.globalCellsZ() * frame.cellWidth());
                jump = dx * dx + dy * dy + dz * dz > 64 * 64;
            }
            if (jump && level != null && !level.getChunkSource().hasChunk(
                    SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(z))) return false;
        }
        this.x = x;
        this.y = y;
        this.z = z;
        return jump;
    }

    // Outside a received window the sampler can return a clamped border reading.
    private static boolean covers(WeatherFrame frame, long source, double x, double z) {
        if (frame == null || frame.sourceId() != source) return false;
        double width = frame.cellWidth();
        if (!(width > 0) || !Double.isFinite(width)) return false;
        double col = (x - frame.blockX(frame.originX())) / width + .5;
        double row = (z - frame.blockZ(frame.originZ())) / width + .5;
        if (frame.topology() == Topology.WRAPPED) {
            col -= Math.floor(col / frame.globalCellsX()) * frame.globalCellsX();
            row -= Math.floor(row / frame.globalCellsZ()) * frame.globalCellsZ();
        }
        return col >= 0 && row >= 0 && col < frame.cellsX() && row < frame.cellsZ();
    }
}
