package demo.sun;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import uk.ac.manchester.tornado.api.types.arrays.FloatArray;

/** NASA's 3D models of spacecraft, in meters, sorted into boxes within boxes, so that a ray meets only a few triangles. */
final class Crafts {

    static final int NODE = 8; // the smallest corner of a box, the largest, the next box if a ray misses this one, and its triangles: 8 times the first one, plus how many
    static final int TRIANGLE = 12; // a corner, two edges, color
    private static final int LEAF = 4;

    /** @param radius of a ball around it in meters @param dish which way its antenna looks, or its shield @param from,to its boxes */
    record Craft(String name, double radius, double[] dish, int from, int to) {
    }

    final Map<String, Craft> all = new HashMap<>();
    final FloatArray nodes;
    final FloatArray triangles;

    private final List<float[]> boxes = new ArrayList<>();
    private final List<float[]> sorted = new ArrayList<>();

    Crafts() throws IOException {
        ByteBuffer in;
        try (var file = new GZIPInputStream(Crafts.class.getResourceAsStream("/data/crafts.bin.gz"))) {
            in = ByteBuffer.wrap(file.readAllBytes()).order(ByteOrder.LITTLE_ENDIAN);
        }
        for (int count = in.getInt(); count > 0; count--) {
            var name = new byte[16];
            in.get(name);
            float half = in.getFloat();
            double[] dish = {in.getFloat(), in.getFloat(), in.getFloat()};
            var corners = new float[in.getInt()][3];
            var parts = new float[in.getInt()][];
            double radius = 0;
            for (float[] c : corners) {
                for (int k = 0; k < 3; k++) {
                    c[k] = in.getShort() / 32767f * half;
                }
                radius = Math.max(radius, Math.sqrt(c[0] * c[0] + c[1] * c[1] + c[2] * c[2]));
            }
            var faces = new int[parts.length][3];
            for (int[] f : faces) {
                for (int k = 0; k < 3; k++) {
                    f[k] = in.getInt();
                }
            }
            for (int i = 0; i < parts.length; i++) {
                float[] a = corners[faces[i][0]], b = corners[faces[i][1]], c = corners[faces[i][2]];
                parts[i] = new float[] {a[0], a[1], a[2], b[0] - a[0], b[1] - a[1], b[2] - a[2], c[0] - a[0], c[1] - a[1], c[2] - a[2], light(in.get()), light(in.get()), light(in.get())};
            }
            int from = boxes.size();
            sort(parts, 0, parts.length);
            String id = new String(name, StandardCharsets.US_ASCII).trim();
            all.put(id, new Craft(id, radius, dish, from, boxes.size()));
        }
        nodes = flat(boxes, NODE);
        triangles = flat(sorted, TRIANGLE);
    }

    /** From the numbers of a picture to light. */
    private static float light(byte color) {
        return (float) Math.pow((color & 255) / 255.0, 2.0);
    }

    private static FloatArray flat(List<float[]> all, int wide) {
        var flat = new FloatArray(all.size() * wide);
        for (int i = 0; i < all.size(); i++) {
            for (int k = 0; k < wide; k++) {
                flat.set(i * wide + k, all.get(i)[k]);
            }
        }
        all.clear();
        return flat;
    }

    private static float middle(float[] t, int k) {
        return t[k] + (t[3 + k] + t[6 + k]) / 3;
    }

    /** Writes the box around some triangles, then the boxes in it. */
    private void sort(float[][] parts, int from, int to) {
        var box = new float[] {1e9f, 1e9f, 1e9f, -1e9f, -1e9f, -1e9f, 0, 0};
        for (int i = from; i < to; i++) {
            for (int k = 0; k < 3; k++) {
                float a = parts[i][k], b = a + parts[i][3 + k], c = a + parts[i][6 + k];
                box[k] = Math.min(box[k], Math.min(a, Math.min(b, c)) - 1e-4f);
                box[3 + k] = Math.max(box[3 + k], Math.max(a, Math.max(b, c)) + 1e-4f);
            }
        }
        boxes.add(box);
        if (to - from <= LEAF) {
            box[7] = sorted.size() * 8 + to - from;
            sorted.addAll(Arrays.asList(parts).subList(from, to));
        } else {
            int longest = box[3] - box[0] > box[4] - box[1] ? 0 : 1;
            int side = box[5] - box[2] > box[3 + longest] - box[longest] ? 2 : longest;
            Arrays.sort(parts, from, to, Comparator.comparingDouble(t -> middle(t, side)));
            int half = (from + to) >>> 1;
            sort(parts, from, half);
            sort(parts, half, to);
        }
        box[6] = boxes.size();
    }
}
