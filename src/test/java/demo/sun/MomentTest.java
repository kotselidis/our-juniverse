package demo.sun;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class MomentTest {

    private static double jd(String utc) {
        return LocalDateTime.parse(utc).toEpochSecond(ZoneOffset.UTC) / 86400.0 + 2440587.5 + 69.2 / 86400;
    }

    /** Greatest eclipse, from NASA's catalog: https://eclipse.gsfc.nasa.gov/solar.html. The ones in between only touch the Earth. */
    @Test
    void eclipsesComeWhenNasaSaysTheyCome() throws Exception {
        var worlds = new Worlds(Small.known());
        double at = jd("2026-12-26T12:00:00");
        for (String real : new String[] {"2027-02-06T16:00:48", "2027-08-02T10:07:50", "2028-01-26T15:08:59", "2028-07-22T02:56:40", "2030-06-01T06:29:13", "2030-11-25T06:51:37"}) {
            at = Space.nextEclipse(worlds, at + 1);
            assertEquals(0, (at - jd(real)) * 1440, 6, real + " in minutes, but was " + Space.day(at));
        }
    }

    /** At noon in London the Sun is over the meridian of Greenwich, give or take the equation of time. */
    @Test
    void theEarthTurnsTheRightWay() throws Exception {
        var worlds = new Worlds(Small.known());
        var earth = worlds.get("earth");
        for (String[] c : new String[][] {{"2026-04-15T12:00:00", "0", "9.7"}, {"2026-12-25T12:00:00", "0", "-23.4"}, {"2026-06-13T18:00:00", "-90", "23.2"}, {"2026-06-13T06:00:00", "90", "23.2"}}) {
            double jd = jd(c[0]);
            double[] at = worlds.at(earth, jd);
            double[][] axes = Space.axes(earth, jd);
            double[] sun = Orbit.unit(new double[] {-at[0], -at[1], -at[2]});
            double[] local = new double[3];
            for (int j = 0; j < 3; j++) {
                local[j] = sun[0] * axes[j][0] + sun[1] * axes[j][1] + sun[2] * axes[j][2];
            }
            assertEquals(Double.parseDouble(c[1]), Math.toDegrees(Math.atan2(local[1], local[0])), 0.6, c[0]); // 0.36 of it is the precession since 2000
            assertEquals(Double.parseDouble(c[2]), Math.toDegrees(Math.asin(local[2])), 0.3, c[0]);
        }
    }

    /** The GPU counts circles in whole numbers. That has to be the same as the long way, also after a thousand years. */
    @Test
    void wholeNumbersGoAroundLikeAngles() throws Exception {
        for (var orbit : Small.known().values()) {
            double turns = (orbit.m0() + orbit.n() * (Orbit.J2000 - orbit.epoch())) / (2 * Math.PI);
            long phase = (long) ((turns - Math.rint(turns)) * 0x1p64);
            long rate = (long) (orbit.n() / (2 * Math.PI) / 1024 * 0x1p64);
            for (double jd : new double[] {2461401, 2461401.25, 2816000, 2100000}) {
                double mean = (int) (phase + rate * Rocks.ticks(jd) >> 32) * (Math.PI / 2147483648.0);
                double real = orbit.m0() + orbit.n() * (jd - orbit.epoch());
                assertEquals(0, Math.IEEEremainder(mean - real, 2 * Math.PI), 1e-4);
            }
        }
    }

    @Test
    void datesHaveNoYearZero() {
        assertEquals("1 Jan 2000, 12:00 UTC", Space.day(Orbit.J2000 + 69.2 / 86400 + 1e-7));
        assertTrue(Space.day(Planets.FIRST).contains("BC"), Space.day(Planets.FIRST));
    }

    @Test
    void onlyOurPageMayUseTheSocket() {
        assertTrue(Door.ours("http://localhost:8160", 8160));
        assertFalse(Door.ours("https://example.com", 8160));
        assertFalse(Door.ours(null, 8160));
    }
}
