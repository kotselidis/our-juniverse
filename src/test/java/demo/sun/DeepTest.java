package demo.sun;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class DeepTest {

    private final Sky sky = new Sky();
    private final Deep deep = new Deep(sky);

    DeepTest() throws Exception {
    }

    private int star(String name) {
        return deep.named.stream().filter(s -> s.name().equals(name)).findFirst().orElseThrow().at();
    }

    @Test
    void starsAreAsFarAwayAsMeasured() {
        assertEquals(4.24, Orbit.length(deep.place(star("Proxima Centauri"), 0)), 0.03);
        assertEquals(8.6, Orbit.length(deep.place(star("Sirius"), 0)), 0.05);
        assertEquals(25, Orbit.length(deep.place(star("Vega"), 0)), 0.2);
        assertEquals(0.03, deep.bright(star("Vega"), new double[3]), 0.1);
        assertEquals(4.83, deep.bright(0, new double[] {32.6156, 0, 0}), 0.001); // the Sun
    }

    /** Barnard's Star moves faster over our sky than any other: 10.4 seconds of arc in a year. */
    @Test
    void theyMove() {
        double[] now = Orbit.unit(deep.place(star("Barnard's Star"), 0)), then = Orbit.unit(deep.place(star("Barnard's Star"), 0.1));
        assertEquals(10.37 * 100, Math.toDegrees(Math.acos(Sky.dot(now, then))) * 3600, 12);
    }

    @Test
    void everyConstellationIsComplete() {
        int lines = sky.figures.stream().flatMap(f -> java.util.Arrays.stream(f.lines())).mapToInt(l -> l.length - 1).sum();
        assertEquals(lines, deep.ties.getSize() / 2);
        assertEquals(sky.figures.size(), deep.shapes.size());
    }

    @Test
    void theFlightArrives() {
        deep.begin(new double[] {5, 5, 2}, Orbit.unit(new double[] {-5, -5, -2}));
        double before = 0;
        for (int i = 0; i < 1200; i++) {
            deep.move(0.01, 0, 0, 0);
            double far = Orbit.length(deep.eye());
            assertTrue(far >= before - 1e-6);
            before = far;
        }
        assertEquals(45, before, 0.01);
        deep.go("f-Big Dipper"); // that one we see from home
        for (int i = 0; i < 1200; i++) {
            deep.move(0.01, 0, 0, 0);
        }
        assertEquals(0, Orbit.length(deep.eye()), 1e-6);
        deep.play(true);
        for (int i = 0; i < 1200; i++) {
            deep.move(0.01, 0, 0, 0);
        }
        assertEquals(Deep.LONG, deep.when(), 1e-9);
    }

    @Test
    void thereAreWordsForEverything() {
        for (var s : deep.named) {
            assertTrue(deep.tell(s.id(), 2026).length() > 80, s.name());
        }
        for (var s : deep.shapes) {
            assertTrue(deep.tell(s.id(), 2026).contains("light-years"), s.name());
        }
        assertEquals("", deep.tell("s-Nowhere", 2026));
    }
}
