package demo.sun;

import ai.beestream.jitnn.Tensor;
import ai.beestream.jitnn.onnx.OnnxModel;
import ai.beestream.jitnn.onnx.OnnxSession;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Finds hands in a picture. Two networks do it, both on the GPU with jitNN: one looks for palms in the whole picture, the other one
 * finds 21 points in a small picture of one hand. They are Google's MediaPipe Hands, as ONNX files.
 */
final class Hands implements AutoCloseable {

    /** @param points x and y of the 21 points in dots of the picture, and how near each one is @param sure 0 to 1 */
    record Hand(float[] points, float sure) {

        double x(int point) {
            return points[3 * point];
        }

        double y(int point) {
            return points[3 * point + 1];
        }

        double apart(int a, int b) {
            return Math.hypot(x(a) - x(b), y(a) - y(b));
        }
    }

    /** A turned square around a hand. */
    private record Square(double x, double y, double side, double angle) {
    }

    static final int MOST = 2;
    private static final int WHOLE = 192;
    private static final int ONE = 224;
    private static final int[] PALM = {0, 1, 2, 3, 5, 6, 9, 10, 13, 14, 17, 18};

    private static final String FROM = "https://media.githubusercontent.com/media/opencv/opencv_zoo/56cef36ae45e5a6da7eba01a91631f6d7e955da1/models/";

    private final OnnxSession palms;
    private final OnnxSession points;
    private final float[] whole = new float[3 * WHOLE * WHOLE];
    private final float[] one = new float[3 * ONE * ONE];
    private final float[] anchors = anchors();
    private List<Hand> last = List.of();
    private int since; // pictures since the last look at the whole picture

    Hands(Path palms, Path points) throws IOException {
        this.palms = load(palms);
        this.points = load(points);
    }

    /** The two networks. They are downloaded once, 8 MB. */
    static Path[] files(Store store) throws IOException, InterruptedException {
        return new Path[] {
                store.get("hands/palm.onnx", FROM + "palm_detection_mediapipe/palm_detection_mediapipe_2023feb.onnx", "78ff51c38496b7fc8b8ebdb6cc8c1abb02fa6c38427c6848254cdaba57fcce7c", n -> { }),
                store.get("hands/points.onnx", FROM + "handpose_estimation_mediapipe/handpose_estimation_mediapipe_2023feb.onnx", "db0898ae717b76b075d9bf563af315b29562e11f8df5027a1ef07b02bef6d81c", n -> { })};
    }

    /** Uses both networks once, because their kernels are compiled then. */
    void warm() {
        palms(new byte[3], 1, 1);
        points(new byte[3], 1, 1, new Square(0, 0, 1, 0));
    }

    /** Loads a network, without its constants that have no numbers in them: jitNN 0.3.0 does not take these. */
    private static OnnxSession load(Path file) throws IOException {
        var model = OnnxModel.load(file);
        var graph = model.graph();
        var numbers = new LinkedHashMap<>(graph.initializers());
        numbers.values().removeIf(t -> t.numel() == 0);
        var nodes = graph.nodes().stream().map(n -> new OnnxModel.Node(n.name(), n.opType(), n.domain(),
                n.inputs().stream().map(i -> graph.initializers().containsKey(i) && !numbers.containsKey(i) ? "" : i).toList(), n.outputs(), n.attributes())).toList();
        return OnnxSession.of(OnnxModel.of(new OnnxModel.Graph(graph.name(), nodes, numbers, graph.inputs(), graph.outputs()), Map.of("", model.opset(""))), false);
    }

    /** @param rgb three bytes for each dot, row after row */
    List<Hand> find(byte[] rgb, int width, int height) {
        var squares = new ArrayList<Square>();
        for (var hand : last) {
            squares.add(around(hand)); // it cannot have gone far
        }
        if (last.isEmpty() || last.size() < MOST && ++since >= 8) {
            since = 0;
            for (var square : palms(rgb, width, height)) {
                if (squares.size() < MOST && squares.stream().noneMatch(s -> Math.hypot(s.x - square.x, s.y - square.y) < 0.35 * Math.max(s.side, square.side))) {
                    squares.add(square);
                }
            }
        }
        var found = new ArrayList<Hand>();
        for (var square : squares) {
            var hand = points(rgb, width, height, square);
            if (hand.sure > 0.6 && found.stream().noneMatch(h -> Math.hypot(h.x(9) - hand.x(9), h.y(9) - hand.y(9)) < 0.5 * hand.apart(0, 9))) {
                found.add(hand);
            }
        }
        return last = List.copyOf(found);
    }

    /** The first network sees the whole picture in a square, and says for each of 2,016 places whether a palm is there. */
    private List<Square> palms(byte[] rgb, int width, int height) {
        double side = Math.max(width, height);
        sample(rgb, width, height, new Square(width / 2.0, height / 2.0, side, 0), whole, WHOLE);
        var out = palms.run(Map.of(palms.inputNames().getFirst(), Tensor.of(whole, 1, WHOLE, WHOLE, 3)));
        float[] scores = null;
        float[] boxes = null;
        for (var tensor : out.values()) {
            float[] values = tensor.toFloatArray();
            if (values.length == anchors.length / 2) {
                scores = values;
            } else {
                boxes = values;
            }
        }
        var found = new ArrayList<Square>();
        while (found.size() < MOST) {
            int best = -1;
            for (int i = 0; i < scores.length; i++) {
                best = scores[i] > (best < 0 ? 0 : scores[best]) ? i : best; // more than 0 is more likely than not
            }
            if (best < 0) {
                break;
            }
            int b = 18 * best;
            double[] at = new double[18];
            for (int i = 0; i < 18; i++) {
                double offset = i == 2 || i == 3 ? 0 : anchors[2 * best + i % 2] - 0.5;
                at[i] = (boxes[b + i] / WHOLE + offset) * side + (i == 2 || i == 3 ? 0 : i % 2 == 0 ? width / 2.0 : height / 2.0);
            }
            double angle = Math.atan2(at[8] - at[4], -(at[9] - at[5])); // from the wrist to the middle finger is up
            double size = Math.max(at[2], at[3]);
            found.add(new Square(at[0] + 0.5 * size * Math.sin(angle), at[1] - 0.5 * size * Math.cos(angle), 2.6 * size, angle));
            for (int i = 0; i < scores.length; i++) { // the same palm, seen from the places next to it
                double x = (boxes[18 * i] / WHOLE + anchors[2 * i] - 0.5) * side + width / 2.0;
                double y = (boxes[18 * i + 1] / WHOLE + anchors[2 * i + 1] - 0.5) * side + height / 2.0;
                scores[i] = Math.hypot(x - at[0], y - at[1]) < 0.8 * size ? -100 : scores[i];
            }
        }
        return found;
    }

    /** The second network sees one hand, always with the fingers up. */
    private Hand points(byte[] rgb, int width, int height, Square square) {
        sample(rgb, width, height, square, one, ONE);
        var out = points.run(Map.of(points.inputNames().getFirst(), Tensor.of(one, 1, ONE, ONE, 3)));
        float[] at = out.get(points.outputNames().get(0)).toFloatArray();
        float sure = out.get(points.outputNames().get(1)).toFloatArray()[0];
        float[] to = new float[63];
        double scale = square.side / ONE;
        double cos = Math.cos(square.angle) * scale;
        double sin = Math.sin(square.angle) * scale;
        for (int i = 0; i < 63; i += 3) {
            double u = at[i] - ONE / 2.0;
            double v = at[i + 1] - ONE / 2.0;
            to[i] = (float) (square.x + u * cos - v * sin);
            to[i + 1] = (float) (square.y + u * sin + v * cos);
            to[i + 2] = (float) (at[i + 2] * scale);
        }
        return new Hand(to, sure);
    }

    /** Where the hand will be in the next picture: around the palm, because fingers move too much. */
    private static Square around(Hand hand) {
        double angle = Math.atan2(hand.x(9) - hand.x(0), -(hand.y(9) - hand.y(0)));
        double cos = Math.cos(angle);
        double sin = Math.sin(angle);
        double left = 1e9;
        double right = -1e9;
        double top = 1e9;
        double bottom = -1e9;
        for (int p : PALM) {
            double u = hand.x(p) * cos + hand.y(p) * sin;
            double v = -hand.x(p) * sin + hand.y(p) * cos;
            left = Math.min(left, u);
            right = Math.max(right, u);
            top = Math.min(top, v);
            bottom = Math.max(bottom, v);
        }
        double size = Math.max(right - left, bottom - top);
        double u = (left + right) / 2;
        double v = (top + bottom) / 2 - 0.1 * size;
        return new Square(u * cos - v * sin, u * sin + v * cos, 2 * size, angle);
    }

    /** Copies a turned square of the picture into the input of a network. What is outside of the picture is black. */
    private static void sample(byte[] rgb, int width, int height, Square square, float[] to, int size) {
        double scale = square.side / size;
        double cos = Math.cos(square.angle) * scale;
        double sin = Math.sin(square.angle) * scale;
        for (int j = 0; j < size; j++) {
            for (int i = 0; i < size; i++) {
                double u = i + 0.5 - size / 2.0;
                double v = j + 0.5 - size / 2.0;
                double x = square.x + u * cos - v * sin - 0.5;
                double y = square.y + u * sin + v * cos - 0.5;
                int left = (int) Math.floor(x);
                int top = (int) Math.floor(y);
                float fx = (float) (x - left);
                float fy = (float) (y - top);
                for (int c = 0; c < 3; c++) {
                    to[3 * (j * size + i) + c] = ((dot(rgb, width, height, left, top, c) * (1 - fx) + dot(rgb, width, height, left + 1, top, c) * fx) * (1 - fy)
                            + (dot(rgb, width, height, left, top + 1, c) * (1 - fx) + dot(rgb, width, height, left + 1, top + 1, c) * fx) * fy) / 255;
                }
            }
        }
    }

    private static int dot(byte[] rgb, int width, int height, int x, int y, int c) {
        return x < 0 || y < 0 || x >= width || y >= height ? 0 : rgb[3 * (y * width + x) + c] & 255;
    }

    /** The places that the first network speaks about: 2 on each square of 8 dots, then 6 on each square of 16. */
    private static float[] anchors() {
        float[] all = new float[2 * 2016];
        int n = 0;
        for (int[] grid : new int[][] {{24, 2}, {12, 6}}) {
            for (int y = 0; y < grid[0]; y++) {
                for (int x = 0; x < grid[0]; x++) {
                    for (int i = 0; i < grid[1]; i++) {
                        all[n++] = (x + 0.5f) / grid[0];
                        all[n++] = (y + 0.5f) / grid[0];
                    }
                }
            }
        }
        return all;
    }

    @Override
    public void close() {
        palms.close();
        points.close();
    }
}
