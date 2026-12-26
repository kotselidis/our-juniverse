package demo.sun;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

class SkyTest {

    private final Sky sky;
    private final Worlds worlds;

    SkyTest() throws Exception {
        sky = new Sky();
        worlds = new Worlds(Small.known());
    }

    private Sky.Town town(String name) {
        return sky.towns.stream().filter(t -> t.name().equals(name)).findFirst().orElseThrow();
    }

    /** Where a world stands above a town. @param utc such as 1985-03-14T20:00 */
    private Sky.Place place(String world, String town, String utc) {
        double ut = LocalDateTime.parse(utc).toEpochSecond(java.time.ZoneOffset.UTC) / 86_400.0 + 2440587.5, jd = ut + Space.TDB;
        double[][] ground = Sky.ground(town(town).lat(), town(town).lon(), ut);
        double[] earth = worlds.at(worlds.get("earth"), jd), at = worlds.at(worlds.get(world), jd);
        var to = new double[3];
        for (int k = 0; k < 3; k++) {
            to[k] = at[k] - earth[k] - ground[2][k] * Sky.GROUND / Orbit.AU;
        }
        return Sky.place(to, ground);
    }

    /** The numbers come from JPL Horizons, https://ssd.jpl.nasa.gov/horizons/: azimuth and height for this town, without the bending of light in the air. */
    @Test
    void itAgreesWithHorizons() {
        String[] known = {"moon Athens 1985-03-20T18:00 281.904 -26.955", "jupiter Athens 1985-08-14T20:00 151.232 28.377", "saturn Manchester 1952-05-01T21:00 159.199 33.391", "venus Sydney 2010-08-20T09:00 279.605 25.827", "mars New_York 1971-08-12T04:00 164.414 25.306",
                "sun Luxor 2027-08-02T10:02 190.663 81.941", "moon Luxor 2027-08-02T10:02 190.796 81.952", "moon Tokyo 1931-01-15T15:00 88.685 -54.098", "mercury Athens 2026-12-26T10:00 177.458 27.259"};
        for (String line : known) {
            String[] k = line.split(" ");
            var at = place(k[0], k[1].replace('_', ' '), k[2]);
            double high = Math.toRadians(at.high()), other = Math.toRadians(Double.parseDouble(k[4])), turn = Math.toRadians(at.where() - Double.parseDouble(k[3]));
            double off = Math.toDegrees(Math.acos(Math.min(1, Math.sin(high) * Math.sin(other) + Math.cos(high) * Math.cos(other) * Math.cos(turn))));
            System.out.printf("%s: %.3f degrees off%n", line, off);
            assertTrue(off < 0.3, line + ": " + at);
        }
    }

    @Test
    void thePoleStarStandsAsHighAsTheTownIsNorth() {
        var pole = sky.stars.stream().filter(s -> s.name().equals("Polaris")).findFirst().orElseThrow();
        for (String name : new String[] {"Athens", "Manchester", "Luxor"}) {
            var at = Sky.place(pole.to(), Sky.ground(town(name).lat(), town(name).lon(), 2461401.3));
            assertEquals(town(name).lat(), at.high(), 0.75, name);
        }
    }

    @Test
    void everyTownHasItsClockAndPlace() {
        assertTrue(sky.towns.size() > 500 && sky.figures.size() == 36);
        for (var t : sky.towns) {
            ZoneId.of(t.zone());
            assertTrue(Math.abs(t.lat()) <= 90 && Math.abs(t.lon()) <= 180, t.name());
        }
    }

    @Test
    void itTellsWhatWasThere() {
        var now = LocalDateTime.parse("2026-12-26T21:00");
        var told = sky.tell(worlds, town("Luxor"), LocalDateTime.parse("2027-08-02T13:02"), now);
        assertTrue(told.day() && told.text().contains("eclipse") && told.look().equals("sun"), told.text());
        told = sky.tell(worlds, town("Athens"), LocalDateTime.parse("2001-10-10T22:00"), now);
        System.out.println(told.text());
        assertTrue(!told.day() && told.text().contains("Vega"), told.text()); // its light needs 25 years
        for (int year = 1920; year < 2100; year += 7) {
            for (int hour = 0; hour < 24; hour += 5) {
                String text = sky.tell(worlds, town("Sydney"), LocalDateTime.of(year, 1 + year % 12, 1 + year % 28, hour, 0), now).text();
                assertTrue(text.length() > 60 && !text.contains("null") && !text.contains("  ") && !text.contains(" ."), text);
            }
        }
    }
}
