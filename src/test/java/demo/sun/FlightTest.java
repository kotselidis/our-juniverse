package demo.sun;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class FlightTest {

    private static double[] pass(String craft, String world, String from, String to) throws Exception {
        var worlds = new Worlds(Small.known());
        var flight = Flight.all().get(craft);
        double a = day(from), b = day(to), best = 1e99, when = 0;
        for (double x = a; x < b; x += 1 / 1440.0) {
            double t = x;
            var ship = flight.at(t, id -> worlds.at(worlds.get(id), t));
            var there = worlds.at(worlds.get(world), t);
            double far = Flight.length(new double[] {ship[0] - there[0], ship[1] - there[1], ship[2] - there[2]}) * Orbit.AU;
            if (far < best) {
                best = far;
                when = t;
            }
        }
        return new double[] {best, when};
    }

    private static double day(String text) {
        return Space.julian(java.time.LocalDateTime.parse(text).toEpochSecond(java.time.ZoneOffset.UTC));
    }

    /** Distances from the middle of the planet and times, as NASA and ESA tell them. */
    @Test
    void theyPassAtTheRightHeight() throws Exception {
        var jupiter = pass("voyager1", "jupiter", "1979-03-04T00:00", "1979-03-06T00:00");
        assertEquals(348_900, jupiter[0], 1500);
        assertEquals(day("1979-03-05T12:05"), jupiter[1], 0.02);
        var neptune = pass("voyager2", "neptune", "1989-08-24T00:00", "1989-08-26T00:00");
        assertEquals(29_240, neptune[0], 700);
        assertEquals(day("1989-08-25T03:56"), neptune[1], 0.01);
        var pluto = pass("newhorizons", "pluto", "2015-07-14T00:00", "2015-07-15T00:00");
        assertEquals(12_500 + 1188, pluto[0], 150);
        assertEquals(day("2015-07-14T11:50"), pluto[1], 0.005);
        assertEquals(250 + 3390, pass("rosetta", "mars", "2007-02-24T12:00", "2007-02-25T12:00")[0], 40);
        assertEquals(560 + 6371, pass("juno", "earth", "2013-10-09T12:00", "2013-10-10T00:00")[0], 40);
        var sun = pass("parker", "sun", "2024-12-23T00:00", "2024-12-26T00:00");
        assertEquals(6.1e6 + 0.6957e6, sun[0], 0.1e6);
        assertEquals(day("2024-12-24T11:53"), sun[1], 0.03);
    }

    /** No jumps where one path ends and another begins, and all stories happen while JPL knows where the craft was. */
    @Test
    void theyMoveSmoothly() throws Exception {
        var worlds = new Worlds(Small.known());
        var flights = Flight.all();
        var crafts = new Crafts();
        for (var mission : new Missions().all) {
            var flight = flights.get(mission.id());
            assertNotNull(crafts.all.get(mission.model()), mission.model());
            if (flight == null) {
                assertNotNull(Landing.all().get(mission.id()), mission.id());
                continue;
            }
            for (var c : mission.chapters()) {
                double from = c.from() == 0 ? Space.now() : c.from(), to = c.to() == 0 ? from + 1 : c.to();
                assertTrue(from < to, c.id());
                assertTrue(c.look().equals("craft") ? worlds.get(c.behind()) != null : worlds.get(c.look()) != null, c.id());
                assertTrue(c.look().equals("sun") || flight.close((from + to) / 2) != null || c.look().equals("craft") && c.behind().equals("sun"), c.id());
                assertTrue(from >= flight.sun.at()[0] - 1.01, c.id() + " begins too early");
                double step = (to - from) / 5000;
                double[] last = null;
                for (double t = from; t < to; t += step) {
                    double now = t;
                    var here = flight.at(t, id -> worlds.at(worlds.get(id), now));
                    if (last != null) {
                        double speed = Flight.length(new double[] {here[0] - last[0], here[1] - last[1], here[2] - last[2]}) * Orbit.AU / step / 86400;
                        assertTrue(speed < 220, c.id() + " at " + Space.day(t) + ": " + speed + " km/s");
                    }
                    last = here;
                }
            }
        }
    }
}
