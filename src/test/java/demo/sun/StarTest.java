package demo.sun;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class StarTest {

    @Test
    void theSunOfTodayIsTheRealOne() throws Exception {
        var sun = new Star(1);
        var now = sun.at(sun.step(Star.TODAY));
        assertEquals(1, now.light(), 1e-3);
        assertEquals(1, now.radius(), 1e-3);
        assertEquals(5772, now.heat(), 5);
        assertTrue(now.burns());
        assertTrue(now.reach() < 0.387, "Mercury is still here");
    }

    /** What the narrator says has to be what the table says. */
    @Test
    void theStoryFitsToTheNumbers() throws Exception {
        var sun = new Star(1);
        var ocean = sun.at(sun.step(Star.TODAY + 1e9));
        assertTrue(ocean.light() > 1.06 && ocean.light() < 1.14, "ten percent brighter in a billion years: " + ocean.light());
        double young = sun.at(sun.step(1e8)).light();
        assertTrue(young > 0.62 && young < 0.75, "almost a third fainter: " + young);
        var giant = sun.at(604);
        assertTrue(giant.radius() > 100 && giant.light() > 1000);
        assertTrue(giant.reach() > 0.723, "Venus is gone");
        assertEquals(7e9, giant.age() - Star.TODAY, 5e8);
        var dwarf = sun.at(sun.steps() - 1);
        assertEquals(0.5, dwarf.mass(), 0.06);
        assertEquals(1, dwarf.radius() * 109.2, 1.1);
        var heavy = new Star(20);
        var end = heavy.at(heavy.steps() - 1);
        assertTrue(end.age() > 9e6 && end.age() < 1e7);
        assertTrue(end.radius() * 0.00465 > 1.67, "Mars is gone");
        double blue = heavy.at(heavy.step(3e6)).light();
        assertTrue(blue > 2e4 && blue < 1e5);
    }

    @Test
    void everyMomentOfTheStoryCanBeDrawn() throws Exception {
        var life = new Life();
        var worlds = new Worlds(Small.known());
        assertEquals(18, life.chapters.size());
        for (int c = 0; c < life.chapters.size(); c++) {
            for (double u = 0; u < 1; u += 0.002) {
                var s = life.scene(c, u);
                for (double number : new double[] {s.star().light(), s.star().heat(), s.star().radius(), s.star().mass(), s.shines(), s.size(), s.far(), s.dense()}) {
                    assertTrue(Double.isFinite(number) && number >= 0, life.chapters.get(c).id() + " at " + u + ": " + s);
                }
                assertTrue(s.far() > 0 && s.size() > 0 && worlds.get(s.target()) != null);
            }
        }
    }
}
