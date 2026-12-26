package demo.sun;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import uk.ac.manchester.tornado.api.GridScheduler;
import uk.ac.manchester.tornado.api.KernelContext;
import uk.ac.manchester.tornado.api.TaskGraph;
import uk.ac.manchester.tornado.api.TornadoExecutionPlan;
import uk.ac.manchester.tornado.api.WorkerGrid1D;
import uk.ac.manchester.tornado.api.enums.DataTransferMode;
import uk.ac.manchester.tornado.api.types.arrays.FloatArray;
import uk.ac.manchester.tornado.api.types.arrays.IntArray;

class PilotTest {

    private static Pilot pilot(Sites sites) throws Exception {
        var pilot = new Pilot(Landing.all().get("apollo11"), sites, 0);
        pilot.begun = true;
        return pilot;
    }

    /** Whoever takes the same way as Armstrong needs as much fuel as he did. */
    @Test
    void theFuelIsThatOfApollo11() throws Exception {
        var landing = Landing.all().get("apollo11");
        double fuel = Pilot.FUEL, dt = 0.05;
        for (double t = Pilot.BEGIN; t < 0; t += dt) {
            double up = Futures.GRAVITY - (landing.falls(t + 1) - landing.falls(t - 1)) / 2, side = (landing.flies(t + 1) - landing.flies(t - 1)) / 2;
            double mass = Futures.EMPTY + fuel;
            fuel -= mass * Math.hypot(Math.max(up, 0), side) / Futures.BLAST * dt;
        }
        double left = Futures.BLAST / Futures.GRAVITY * Math.log((Futures.EMPTY + fuel) / Futures.EMPTY);
        System.out.printf("With the way of Armstrong, %.0f kg are left, for %.0f s%n", fuel, left);
        assertTrue(left > 35 && left < 60, "left: " + left);
    }

    /** Who does nothing does not land, and who falls does not survive. */
    @Test
    void itIsNotTooEasy() throws Exception {
        var sites = new Sites();
        var pilot = pilot(sites);
        while (pilot.end == Pilot.End.FLIES) {
            pilot.move(0.02);
        }
        System.out.printf("Hands off: %s after %.0f s, %.0f m from Armstrong, %.1f m/s down, %.1f m/s sideways%n", pilot.end, pilot.time, Math.hypot(pilot.x, pilot.y), pilot.falls, pilot.slides);
        assertNotEquals(Pilot.End.SAFE, pilot.end);
        var empty = pilot(sites);
        empty.fuel = 0;
        while (empty.end == Pilot.End.FLIES) {
            empty.move(0.02);
        }
        assertNotEquals(Pilot.End.SAFE, empty.end);
    }

    /** The GPU says how it ends for each spot. The lander in the picture, which computes with finer steps, comes to the same end if the same computer flies it there. */
    @Test
    void theGpuKnowsHowItEnds() throws Exception {
        Main.prepareGpu();
        var sites = new Sites();
        var spots = Futures.spots();
        var now = new FloatArray(Futures.NOW);
        var futures = new FloatArray(Futures.COUNT * Futures.FUTURE);
        var ends = new IntArray(Futures.ENDS);
        var start = pilot(sites);
        Space.tell(start, now);
        var ctx = new KernelContext();
        var graph = new TaskGraph("futures").transferToDevice(DataTransferMode.EVERY_EXECUTION, sites.heights, spots, now, futures, ends).task("fly", Futures::fly, ctx, sites.heights, spots, now, futures, ends, Futures.COUNT).transferToHost(DataTransferMode.EVERY_EXECUTION, futures, ends);
        var grid = new WorkerGrid1D(Futures.COUNT);
        grid.setLocalWork(64, 1, 1);
        try (var plan = new TornadoExecutionPlan(graph.snapshot())) {
            plan.withGridScheduler(new GridScheduler("futures.fly", grid));
            Space.tell(new Pilot(Landing.all().get("apollo11"), sites, 60), now);
            plan.execute();
            System.out.printf("With fuel for a minute: %d never, %d safe%n", ends.get(0), ends.get(1));
            assertTrue(ends.get(0) > Futures.COUNT / 4 && ends.get(1) > 1000, "a minute should be hard, but possible");
            for (double high : new double[] {8, 4, 2, 1, 0.4}) { // just before the feet touch the ground, no place becomes a bad one that is not steep
                var low = pilot(sites);
                low.x = 330;
                low.z = low.ground(330, 0) + high;
                low.vx = -0.2;
                low.vz = -1.2;
                ends.init(0);
                Space.tell(low, now);
                plan.execute();
                System.out.printf("From %.1f m: %d never, %d safe, %d hard, %d slide, %d steep%n", high, ends.get(0), ends.get(1), ends.get(2), ends.get(3), ends.get(4));
                assertTrue(ends.get(2) + ends.get(3) < Futures.COUNT / 100, "the computer pilot scrapes over the ground");
            }
            ends.init(0);
            Space.tell(start, now);
            plan.execute();
        }
        System.out.printf("From the beginning: %d never, %d safe, %d hard, %d slide, %d steep%n", ends.get(0), ends.get(1), ends.get(2), ends.get(3), ends.get(4));
        int all = 0;
        for (int i = 0; i < Futures.ENDS; i++) {
            all += ends.get(i);
        }
        assertEquals(Futures.COUNT, all);
        assertTrue(ends.get(1) > Futures.COUNT / 5, "too few are safe");
        assertTrue(ends.get(4) > 100, "no slope is too steep");
        int same = 0, tried = 0;
        for (int i = 0; i < Futures.COUNT; i += 163) {
            int end = (int) futures.get(4 * i + 3);
            if (end == Futures.NEVER) {
                continue;
            }
            var pilot = pilot(sites);
            pilot.goes = new double[] {futures.get(4 * i), futures.get(4 * i + 1)};
            while (pilot.end == Pilot.End.FLIES && pilot.time < 400) {
                pilot.move(0.02);
            }
            tried++;
            same += pilot.end.ordinal() == end ? 1 : 0;
            assertTrue(Math.hypot(pilot.x - futures.get(4 * i), pilot.y - futures.get(4 * i + 1)) < 8, "another place");
        }
        System.out.printf("%d of %d come to the same end%n", same, tried);
        assertTrue(same > 0.93 * tried);
    }
}
