package demo.sun;

import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import javax.imageio.ImageIO;
import org.jboss.logging.Logger;
import uk.ac.manchester.tornado.api.types.arrays.IntArray;

/** The surfaces of the worlds, one behind the other in the memory of the GPU, each one also in smaller sizes. */
final class Maps {

    static final int WIDE = 2048;
    static final int HIGH = 1024;
    private static final int SIZES = 5;
    private static final Logger LOG = Logger.getLogger("Space");

    /** @param from where the largest one starts */
    record Map1(int from) {

        /** @param size 0 for the largest */
        int at(int size) {
            int at = from;
            for (int s = 0; s < size; s++) {
                at += (WIDE >> s) * (HIGH >> s);
            }
            return at;
        }

        /** The size with about one point for each pixel. @param radius of the world on the screen, in pixels */
        static int size(double radius) {
            int size = 0;
            while (size < SIZES - 1 && (WIDE >> size) / Math.PI > radius * 2.4) {
                size++;
            }
            return size;
        }
    }

    final IntArray points;
    private final Map<String, Map1> maps = new HashMap<>();
    final String day; // of the clouds, or null

    Maps(Store store, Consumer<String> doing) throws Exception {
        var pictures = new HashMap<String, int[]>();
        var yesterday = LocalDate.now(ZoneOffset.UTC).minusDays(2); // the newest one that is surely complete
        var jobs = new ArrayList<Callable<Void>>();
        var lines = Worlds.lines("maps.txt");
        int[] done = {0};
        for (String line : lines) {
            String[] m = line.split("\\|", -1);
            jobs.add(() -> {
                boolean today = m[0].equals("earth-today");
                try {
                    String name = "maps/" + m[0] + (today ? "-" + yesterday : "") + ".jpg";
                    boolean here = java.nio.file.Files.exists(store.path(name));
                    var file = store.get(name, m[1].replace("{date}", yesterday.toString()));
                    var points = read(ImageIO.read(file.toFile()), m[2].equals("gaps"));
                    synchronized (pictures) {
                        pictures.put(m[0], points);
                        done[0]++;
                        if (!here) {
                            doing.accept("Getting the surfaces of the worlds from NASA and USGS: %d of %d".formatted(done[0], lines.size()));
                        }
                    }
                } catch (IOException | RuntimeException e) {
                    LOG.warnf("No map for %s: %s", m[0], e.getMessage()); // it gets one color
                }
                return null;
            });
        }
        try (var threads = Executors.newFixedThreadPool(4)) {
            for (var job : threads.invokeAll(jobs)) {
                job.get();
            }
        }
        pictures.computeIfAbsent("sky", k -> new int[WIDE * HIGH]);
        pictures.put("saturn", bands(new int[][] {{0x6f7f86, 0}, {0xa79c78, 14}, {0xc8b68a, 40}, {0xd6c293, 60}, {0xe2cfa2, 78}, {0xeddcb4, 90}, {0xdcc698, 102}, {0xd2bd8d, 122}, {0xbfae86, 145}, {0xa39a7c, 180}}, 0.022));
        pictures.put("uranus", bands(new int[][] {{0xcfe9ea, 0}, {0xc0e3e6, 45}, {0xb2dce2, 90}, {0xaed9e0, 140}, {0xa8d5de, 180}}, 0.004));
        pictures.put("neptune", bands(new int[][] {{0x86b1cf, 0}, {0x90bbd8, 50}, {0x9ac4df, 90}, {0x8ab6d5, 130}, {0x7faecf, 180}}, 0.012));
        var today = pictures.remove("earth-today");
        var earth = pictures.get("earth");
        if (today != null && earth != null) {
            clouds(earth, today);
        }
        day = today == null || earth == null ? null : yesterday.toString();
        int each = 0;
        for (int s = 0; s < SIZES; s++) {
            each += (WIDE >> s) * (HIGH >> s);
        }
        points = new IntArray(each * pictures.size());
        var order = new ArrayList<>(pictures.keySet());
        order.remove("sky");
        order.add(0, "sky"); // the kernel looks for it at the start
        int at = 0;
        for (String name : order) {
            maps.put(name, new Map1(at));
            int[] now = pictures.get(name);
            for (int s = 0; s < SIZES; s++) {
                for (int p : now) {
                    points.set(at++, p);
                }
                now = half(now, WIDE >> s, HIGH >> s);
            }
        }
    }

    Map1 get(String name) {
        return maps.get(name);
    }

    /** @param gaps true if parts that are fully white or black are parts that nobody has seen */
    private static int[] read(BufferedImage from, boolean gaps) throws IOException {
        if (from == null) {
            throw new IOException("this is no picture");
        }
        var to = new BufferedImage(WIDE, HIGH, BufferedImage.TYPE_INT_RGB);
        var pen = to.createGraphics();
        pen.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        pen.drawImage(from.getWidth() > 2 * WIDE ? from.getScaledInstance(WIDE, HIGH, java.awt.Image.SCALE_AREA_AVERAGING) : from, 0, 0, WIDE, HIGH, null);
        pen.dispose();
        int[] points = to.getRGB(0, 0, WIDE, HIGH, null, 0, WIDE);
        for (int i = 0; i < points.length; i++) {
            int r = points[i] >> 16 & 255, g = points[i] >> 8 & 255, b = points[i] & 255;
            boolean seen = !gaps || Math.max(r, Math.max(g, b)) > 7 && Math.min(r, Math.min(g, b)) < 250;
            points[i] = (seen ? 0xff000000 : 0) | b << 16 | g << 8 | r;
        }
        return points;
    }

    /** What a satellite saw. In the polar night it saw nothing: there the ground stays as it is. */
    private static void clouds(int[] earth, int[] today) {
        for (int y = 0; y < HIGH; y++) {
            for (int x = 0; x < WIDE; x++) {
                int i = y * WIDE + x;
                int bright = 0;
                for (int k = -6; k <= 6; k += 6) { // gently at the border
                    int p = today[Math.clamp(y + k, 0, HIGH - 1) * WIDE + x];
                    bright += (p & 255) + (p >> 8 & 255) + (p >> 16 & 255) > 24 ? 1 : 0;
                }
                earth[i] = mix(earth[i], today[i], (today[i] & 0xffffff) == 0 ? 0 : bright / 3.0);
            }
        }
    }

    private static int mix(int a, int b, double part) {
        int all = 0xff000000;
        for (int shift = 0; shift < 24; shift += 8) {
            all |= (int) Math.round((a >> shift & 255) * (1 - part) + (b >> shift & 255) * part) << shift;
        }
        return all;
    }

    /** For planets without a map: colors from north to south, 0 to 180 degrees. */
    private static int[] bands(int[][] colors, double contrast) {
        var points = new int[WIDE * HIGH];
        for (int y = 0; y < HIGH; y++) {
            double at = 180.0 * y / HIGH;
            int k = 1;
            while (colors[k][1] < at) {
                k++;
            }
            double part = (at - colors[k - 1][1]) / (colors[k][1] - colors[k - 1][1]);
            int color = mix(colors[k - 1][0], colors[k][0], part);
            double wave = 1 + contrast * (Math.sin(at * 0.31 + 1) + 0.8 * Math.sin(at * 0.47) + 0.6 * Math.sin(at * 0.83 + 2) * Math.sin(at * 0.11) + 0.3 * Math.sin(at * 1.9));
            int c = 0xff000000;
            for (int shift = 0; shift < 24; shift += 8) {
                c |= (int) Math.clamp((color >> (16 - shift) & 255) * wave, 0, 255) << shift;
            }
            for (int x = 0; x < WIDE; x++) {
                points[y * WIDE + x] = c;
            }
        }
        return points;
    }

    private static int[] half(int[] from, int wide, int high) {
        var to = new int[wide / 2 * (high / 2)];
        for (int i = 0; i < to.length; i++) {
            int x = i % (wide / 2) * 2;
            int y = i / (wide / 2) * 2;
            int a = from[y * wide + x], b = from[y * wide + x + 1], c = from[(y + 1) * wide + x], d = from[(y + 1) * wide + x + 1];
            int all = 0;
            for (int shift = 0; shift < 32; shift += 8) {
                all |= ((a >>> shift & 255) + (b >>> shift & 255) + (c >>> shift & 255) + (d >>> shift & 255) + 2) / 4 << shift;
            }
            to[i] = all;
        }
        return to;
    }

    List<String> names() {
        return List.copyOf(maps.keySet());
    }
}
