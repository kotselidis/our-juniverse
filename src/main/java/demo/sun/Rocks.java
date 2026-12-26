package demo.sun;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import tools.jackson.core.JsonToken;
import tools.jackson.core.json.JsonFactory;
import uk.ac.manchester.tornado.api.types.arrays.FloatArray;
import uk.ac.manchester.tornado.api.types.arrays.LongArray;

/** Every asteroid and comet that JPL knows and that goes around the Sun. */
final class Rocks {

    private static final String FROM = "https://ssd-api.jpl.nasa.gov/sbdb_query.api?fields=pdes,name,class,H,e,q,i,om,w,ma,epoch,tp&full-prec=1";
    private static final double TICKS = 1024; // in a day
    private static final double CIRCLE = 0x1p64;
    private static final int NUMBERS = 8; // for each: perihelion distance, e, i, node, w, M, epoch, H

    private final double[] orbits;
    private final byte[] names; // "number name" of each, one line each
    private final int[] lines; // where they start
    private final byte[] kinds;
    final int count;
    final int skipped;

    private Rocks(int count, int skipped, double[] orbits, byte[] kinds, byte[] names) {
        this.count = count;
        this.skipped = skipped;
        this.orbits = orbits;
        this.kinds = kinds;
        this.names = names;
        lines = new int[count + 1];
        int at = 0;
        for (int i = 0; i < names.length; i++) {
            if (names[i] == '\n') {
                lines[++at] = i + 1;
            }
        }
    }

    static Rocks get(Store store, Consumer<String> doing) throws Exception {
        var small = store.path("asteroids.bin");
        if (!Files.exists(small)) {
            long[] told = {0};
            var json = store.get("asteroids.json", FROM, null, n -> {
                if (n - told[0] > 5_000_000) {
                    told[0] = n;
                    doing.accept("Getting all asteroids from JPL, only this once: %,d MB of about 310".formatted(n / 1_000_000));
                }
            });
            doing.accept("Reading the asteroids");
            pack(json, small);
            Files.delete(json);
        }
        try (var in = new DataInputStream(new BufferedInputStream(Files.newInputStream(small), 1 << 20))) {
            int count = in.readInt();
            int skipped = in.readInt();
            var orbits = new double[count * NUMBERS];
            var bytes = java.nio.ByteBuffer.wrap(in.readNBytes(orbits.length * 8));
            bytes.asDoubleBuffer().get(orbits);
            byte[] kinds = in.readNBytes(count);
            return new Rocks(count, skipped, orbits, kinds, in.readNBytes(in.readInt()));
        }
    }

    /** From JPL's text to numbers. The ones that will never come back are left out: they have no ellipse. */
    private static void pack(Path json, Path to) throws IOException {
        var orbits = new ArrayList<double[]>();
        var kinds = new java.io.ByteArrayOutputStream();
        var names = new java.io.ByteArrayOutputStream();
        int skipped = 0;
        try (var in = new JsonFactory().createParser(tools.jackson.core.ObjectReadContext.empty(), json)) {
            while (!"data".equals(in.currentName()) || in.currentToken() != JsonToken.START_ARRAY) {
                if (in.nextToken() == null) {
                    throw new IOException("JPL's answer has no asteroids in it");
                }
            }
            var c = new String[12];
            while (in.nextToken() == JsonToken.START_ARRAY) {
                for (int k = 0; k < 12; k++) {
                    in.nextToken();
                    c[k] = in.currentToken() == JsonToken.VALUE_NULL ? null : in.getString();
                }
                in.nextToken();
                double e = number(c[4]), q = number(c[5]), epoch = number(c[10]);
                double mean = number(c[9]);
                if (Double.isNaN(mean) && e < 1) {
                    mean = Math.toDegrees(Small.pace(q / (1 - e)) * (epoch - number(c[11])));
                }
                if (!(e < 0.9999) || Double.isNaN(mean + q + number(c[6]) + number(c[7]) + number(c[8]))) {
                    skipped++;
                    continue;
                }
                orbits.add(new double[] {q, e, number(c[6]), number(c[7]), number(c[8]), mean, epoch, number(c[3])});
                kinds.write(switch (c[2] == null ? "" : c[2]) {
                    case "APO", "ATE", "AMO", "IEO" -> 1;
                    case "TJN" -> 2;
                    case "TNO", "CEN" -> 3;
                    case "COM", "HTC", "JFC", "JFc", "ETc", "CTc", "PAR", "HYP" -> 4;
                    default -> 0;
                });
                names.writeBytes((c[1] == null ? c[0] : c[0] + " " + c[1]).replace('\n', ' ').getBytes(StandardCharsets.UTF_8));
                names.write('\n');
            }
        }
        var part = to.resolveSibling("asteroids.bin.part");
        try (var out = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(part), 1 << 20))) {
            out.writeInt(orbits.size());
            out.writeInt(skipped);
            for (var o : orbits) {
                for (double x : o) {
                    out.writeDouble(x);
                }
            }
            kinds.writeTo(out);
            out.writeInt(names.size());
            names.writeTo(out);
        }
        Files.move(part, to, StandardCopyOption.REPLACE_EXISTING);
    }

    private static double number(String text) {
        return text == null ? Double.NaN : Double.parseDouble(text);
    }

    /** What the GPU wants to know. The place on the orbit is a whole number of which the full circle is 2^64: it goes around by itself, and stays exact for thousands of years. */
    void fill(FloatArray rocks, LongArray phase, LongArray rate) {
        java.util.stream.IntStream.range(0, count).parallel().forEach(id -> {
            var orbit = orbit(id);
            var path = orbit.path(Orbit.J2000);
            for (int k = 0; k < 3; k++) {
                rocks.set(Lens.ROCK * id + k, (float) path.p()[k]);
                rocks.set(Lens.ROCK * id + 3 + k, (float) path.q()[k]);
            }
            rocks.set(Lens.ROCK * id + 6, (float) orbit.e());
            double h = orbits[id * NUMBERS + 7];
            int bright = (int) Math.clamp(Double.isNaN(h) ? 4 : (21 - h) * 1.6, 0, 40);
            rocks.set(Lens.ROCK * id + 7, bright << 3 | kinds[id]);
            double turns = (orbit.m0() + orbit.n() * (Orbit.J2000 - orbit.epoch())) / (2 * Math.PI);
            turns -= Math.rint(turns);
            phase.set(id, (long) (turns * CIRCLE));
            rate.set(id, (long) (orbit.n() / (2 * Math.PI) / TICKS * CIRCLE));
        });
    }

    static long ticks(double jd) {
        return Math.round((jd - Orbit.J2000) * TICKS);
    }

    Orbit orbit(int id) {
        int k = id * NUMBERS;
        return Small.orbit(orbits[k], orbits[k + 1], orbits[k + 2], orbits[k + 3], orbits[k + 4], orbits[k + 5], orbits[k + 6]);
    }

    /** How bright it is, as astronomers write it, or NaN. */
    double magnitude(int id) {
        return orbits[id * NUMBERS + 7];
    }

    String name(int id) {
        return new String(names, lines[id], lines[id + 1] - lines[id] - 1, StandardCharsets.UTF_8);
    }

    int kind(int id) {
        return kinds[id];
    }

    /** The first ones whose number or name starts like this, whole words first. */
    List<Integer> find(String text, int most) {
        byte[] want = text.strip().toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8);
        var whole = new ArrayList<Integer>();
        var start = new ArrayList<Integer>();
        if (want.length == 0) {
            return whole;
        }
        for (int id = 0; id < count && whole.size() < most; id++) {
            int from = lines[id];
            int end = lines[id + 1] - 1;
            for (int at = from; at + want.length <= end; at++) {
                if (at == from || names[at - 1] == ' ') {
                    int k = 0;
                    while (k < want.length && lower(names[at + k]) == want[k]) {
                        k++;
                    }
                    if (k == want.length) {
                        if (at + k == end || names[at + k] == ' ') {
                            whole.add(id);
                        } else if (start.size() < most) {
                            start.add(id);
                        }
                        break;
                    }
                }
            }
        }
        whole.addAll(start);
        return whole.subList(0, Math.min(most, whole.size()));
    }

    private static byte lower(byte b) {
        return b >= 'A' && b <= 'Z' ? (byte) (b + 32) : b;
    }

    /** For tests: the one with exactly this number. */
    int byNumber(String number) {
        return find(number, 50).stream().filter(id -> name(id).split(" ")[0].equals(number)).findFirst().orElse(-1);
    }
}
