package demo.sun;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class LandingTest {

    private static double sun(Landing landing, double jd) throws Exception {
        var worlds = new Worlds(Small.known());
        var moon = worlds.at(worlds.get(landing.world), jd);
        double[] to = Orbit.unit(new double[] {-moon[0], -moon[1], -moon[2]});
        double[] up = landing.ground(Space.axes(worlds.get(landing.world), jd))[2];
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
            boolean mars = landing.descent != null;
            assertEquals(mars ? List.of("mars", "ready", "land", "stand", "mars") : List.of("moon", "ready", "land", "stand", "earth"), mission.chapters().stream().map(Missions.Chapter::look).toList(), mission.id());
            var down = mission.chapters().get(2);
            assertEquals(landing.start, landing.seconds(down.from()), 0.6, mission.id());
            assertEquals(mission.chapters().get(1).to(), down.from(), 1e-9);
            assertTrue(landing.seconds(down.to()) > 20 && landing.heard + landing.seconds(down.from()) > 0, mission.id());
            assertTrue(landing.seconds(mission.chapters().get(3).from()) > (mars ? 1200 : 3600) && mission.chapters().get(3).from() < mission.chapters().get(4).from(), mission.id());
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
            if (landing.descent != null) {
                continue;
            }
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

    /** The path of Perseverance agrees with what mission control read out from its radio signal, which came a few seconds late. */
    @Test
    void perseveranceFliesAsTheySaid() throws Exception {
        var landing = Landing.all().get("perseverance");
        // seconds, km high, m/s
        double[][] told = {{-161.9, 12, 450}, {-141.8, 9.5, 145}, {-110.3, 6.6, 100}, {-89.5, 4.2, 90}, {-59.2, 2.6, 83}, {-47.2, 1, 75}, {-33.8, 0.3, 30}};
        for (double[] k : told) {
            boolean seen = false;
            for (double t = k[0] - 14; t <= k[0] + 6; t += 0.25) {
                seen |= Math.abs(landing.high(t) / 1000 - k[1]) < 0.3 + 0.05 * k[1];
            }
            assertTrue(seen, "never %.1f km high around %.0f s".formatted(k[1], k[0]));
        }
        var sites = new Sites();
        int site = Sites.number("perseverance");
        double last = 1e9;
        for (double t = -190; t <= 0; t += 0.5) {
            double[] at = landing.descent.rover(t);
            assertTrue(at[2] < last + 0.01, "goes up at " + t);
            assertTrue(at[2] > sites.high(site, at[0], at[1]) - 1, "in the ground at " + t);
            last = at[2];
        }
        assertEquals(0, landing.high(0), 0.01);
        assertEquals(0, sites.high(site, 0, 0), 0.3);
        assertEquals(1, landing.descent.axes(0)[1][2], 0.02, "it stands on its wheels");
        assertTrue(sun(landing, landing.contact) > 20 && sun(landing, landing.contact) < 45, "in the afternoon, but the Sun is %.0f degrees high".formatted(sun(landing, landing.contact)));
        assertEquals("20:43:49", landing.clock(0));
    }

    /** All its parts come off when they did, and the ropes are as long as they were. */
    @Test
    void perseveranceComesApart() throws Exception {
        var descent = new Descent();
        java.util.function.DoubleFunction<List<String>> parts = t -> descent.parts(t).stream().map(Descent.Part::model).sorted().toList();
        assertEquals(List.of("rover", "shell", "shield", "stage"), parts.apply(-200));
        assertEquals(List.of("chute", "rover", "shell", "shield", "stage"), parts.apply(-170));
        assertTrue(parts.apply(-8).containsAll(List.of("ropes", "stage")));
        assertEquals(List.of("rover"), parts.apply(3600));
        assertEquals(0, Descent.rope(-17), 1e-9);
        assertEquals(7.17, Descent.rope(-10), 0.01);
        for (double t = -260; t < 60; t += 0.1) {
            assertTrue(descent.parts(t).size() <= Lens.PARTS);
        }
    }
}
