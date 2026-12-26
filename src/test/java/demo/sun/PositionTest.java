package demo.sun;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

/** Are the worlds where NASA says they are? The answers of JPL Horizons are in horizons.csv. */
class PositionTest {

    @Test
    void worldsAreWhereNasaSaysTheyAre() throws Exception {
        var worlds = new Worlds(Small.known());
        var worst = new TreeMap<String, Double>();
        try (var in = new BufferedReader(new InputStreamReader(getClass().getResourceAsStream("/horizons.csv")))) {
            for (String line : in.lines().filter(l -> !l.startsWith("#")).toList()) {
                String[] c = line.split(",");
                double jd = Double.parseDouble(c[1]);
                var world = worlds.get(c[0]);
                double[] here = worlds.at(world, jd), from = worlds.at(world.parent(), jd);
                double[] ours = {here[0] - from[0], here[1] - from[1], here[2] - from[2]};
                double[] real = {Double.parseDouble(c[2]), Double.parseDouble(c[3]), Double.parseDouble(c[4])};
                double off = Math.toDegrees(Math.atan2(Orbit.length(Orbit.cross(ours, real)), ours[0] * real[0] + ours[1] * real[1] + ours[2] * real[2]));
                double limit = world.planet() >= 0 ? 0.2 : world.moon() ? 6 : jd < 2461000 ? 12 : 1; // the ellipses of small bodies are for today, and Bennu came close to the Earth since 2000
                worst.merge(c[0], off, Math::max);
                assertTrue(off < limit, "%s on %s is off by %.2f degrees".formatted(c[0], Space.day(jd), off));
                assertEquals(1, Orbit.length(ours) / Orbit.length(real), 0.06, c[0]);
            }
        }
        assertEquals(45, worst.size());
        System.out.println(worst);
    }
}
