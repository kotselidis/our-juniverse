package demo.sun;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class LandingTest {

    private static double sun(Landing landing, double jd) throws Exception {
        var worlds = new Worlds(Small.known());
        var moon = worlds.at(worlds.get("moon"), jd);
        double[] to = Orbit.unit(new double[] {-moon[0], -moon[1], -moon[2]});
        double[] up = landing.ground(Space.axes(worlds.get("moon"), jd))[2];
        return Math.toDegrees(Math.asin(to[0] * up[0] + to[1] * up[1] + to[2] * up[2]));
    }

    /** How high the Sun stood when they landed, as NASA planned it. Apollo 16 came almost six hours late, and the Sun climbs half a degree in an hour. This needs the right day, the right place of the Moon, and its right side. */
    @Test
    void theSunStandsAsItDid() throws Exception {
        var all = Landing.all();
        double[][] known = {{11, 10.8}, {12, 5.1}, {14, 10.3}, {15, 12.2}, {16, 14.8}, {17, 13.3}};
        for (double[] k : known) {
            var landing = all.get("apollo" + (int) k[0]);
            System.out.printf("%s: the Sun is %.1f degrees high%n", landing.id, sun(landing, landing.contact));
            assertEquals(k[1], sun(landing, landing.contact), 0.8, landing.id);
        }
    }

    /** The chapter of the landing takes as long as it did, and the recording covers all of it. */
    @Test
    void theChaptersFit() throws Exception {
        var all = Landing.all();
        for (var mission : new Missions().all) {
            var landing = all.get(mission.id());
            if (landing == null) {
                continue;
            }
            assertEquals(List.of("moon", "ready", "land", "stand", "earth"), mission.chapters().stream().map(Missions.Chapter::look).toList(), mission.id());
            var down = mission.chapters().get(2);
            assertEquals(landing.start, landing.seconds(down.from()), 0.6, mission.id());
            assertEquals(mission.chapters().get(1).to(), down.from(), 1e-9);
            assertTrue(landing.seconds(down.to()) > 20 && landing.heard + landing.seconds(down.from()) > 0, mission.id());
            assertTrue(landing.seconds(mission.chapters().get(3).from()) > 3600 && mission.chapters().get(3).from() < mission.chapters().get(4).from(), mission.id());
            for (var c : mission.chapters()) {
                assertTrue(!c.photos().isEmpty(), c.id());
            }
        }
    }

    /** It never goes up or back more than the crew said, stays above the ground, and stands at the end. */
    @Test
    void itComesDown() throws Exception {
        var sites = new Sites();
        for (var landing : Landing.all().values()) {
            int site = Sites.number(landing.id);
            for (double t = landing.start - 35; t < 5; t += 0.25) {
                assertTrue(landing.falls(t) > -0.01, landing.id + " goes up at " + t);
                assertTrue(landing.falls(t) < 75 && landing.flies(t) < 1000 && landing.flies(t) > -0.01, landing.id + " is too fast at " + t);
                double ground = sites.high(site, landing.way(t), 0);
                assertTrue(landing.high(t) > ground - 3, "%s: %.0f m high at %.0f s, but the ground is at %.0f m".formatted(landing.id, landing.high(t), t, ground));
            }
            assertEquals(0, landing.high(5), 0.01);
            assertEquals(0, landing.leans(5), 0.001);
            assertTrue(landing.said.stream().anyMatch(s -> Math.abs(s.at()) < 1.5 && s.words().toLowerCase().contains("contact")), landing.id);
            assertTrue(landing.heard + landing.start >= 0);
        }
        assertEquals("102:45:40", Landing.all().get("apollo11").clock(0));
    }
}
