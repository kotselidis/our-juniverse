package demo.sun;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class HandsTest {

    /** @param tip how far the finger tips are from the wrist: 1 for an open hand */
    private static Hands.Hand hand(double x, double y, double tip) {
        float[] at = new float[63];
        for (int p = 1; p < 21; p++) {
            int finger = (p - 1) / 4;
            double[] far = {60, 80, 60 + 60 * tip, 40 + 100 * tip};
            at[3 * p] = (float) (x + (finger - 2) * 18);
            at[3 * p + 1] = (float) (y - far[(p - 1) % 4]);
        }
        at[0] = (float) x;
        at[1] = (float) y;
        return new Hands.Hand(at, 1);
    }

    @Test
    void handsTurnTheSkyAndAFistIsMadeOnce() {
        var grasp = new Grasp();
        assertEquals(4, Grasp.stretched(hand(100, 200, 1)));
        assertEquals(0, Grasp.stretched(hand(100, 200, 0)));
        assertFalse(grasp.step(List.of(hand(300, 200, 0)), 640, 1).fist(), "a hand must be open first");
        double yaw = 0;
        for (int i = 0; i < 20; i++) {
            var move = grasp.step(List.of(hand(100 + 10 * i, 200, 1)), 640, 0.05);
            yaw += move.yaw();
            assertEquals(1, move.zoom());
        }
        assertEquals(-3.4 * 190 / 640, yaw, 0.15);
        assertEquals(0, grasp.step(List.of(hand(100, 200, 1), hand(500, 200, 1)), 640, 0.05).yaw(), "nothing jumps when a hand comes");
        double zoom = 1;
        for (int i = 1; i <= 20; i++) {
            zoom *= grasp.step(List.of(hand(100 + 5 * i, 200, 1), hand(500 - 5 * i, 200, 1)), 640, 0.05).zoom();
        }
        assertEquals(2, zoom, 0.01, "half as far apart, twice as far away");
        int fists = 0;
        for (int i = 0; i < 40; i++) {
            fists += grasp.step(List.of(hand(100, 200, 0)), 640, 0.05).fist() ? 1 : 0;
        }
        assertEquals(1, fists);
        assertFalse(grasp.step(List.of(), 640, 0.05).fist());
    }

    @Test
    void theNetworksFindADrawnHand() throws Exception {
        Main.prepareGpu();
        var files = Hands.files(new Store(java.nio.file.Path.of(System.getProperty("user.home"), ".cache/until-the-sun-goes-out")));
        try (var hands = new Hands(files[0], files[1])) {
            hands.warm();
            assertEquals(0, hands.find(new byte[3 * 640 * 360], 640, 360).size());
            var found = List.<Hands.Hand>of();
            for (int i = 0; i < 10; i++) {
                found = hands.find(drawn(), 640, 360);
            }
            assertEquals(1, found.size());
            var hand = found.getFirst();
            assertEquals(4, Grasp.stretched(hand));
            assertEquals(320, hand.x(9), 40);
            assertTrue(hand.y(12) < hand.y(9) && hand.y(9) < hand.y(0), "the fingers are up");
        }
    }

    private static byte[] drawn() throws java.io.IOException {
        var picture = new java.awt.image.BufferedImage(640, 360, java.awt.image.BufferedImage.TYPE_INT_RGB);
        var g = picture.createGraphics();
        g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new java.awt.Color(0x5b6b78));
        g.fillRect(0, 0, 640, 360);
        int[][] fingers = {{352, 250, 402, 205, 372, 238}, {342, 200, 356, 112, 0, 0}, {322, 195, 324, 95, 0, 0}, {302, 198, 292, 108, 0, 0}, {284, 210, 262, 138, 0, 0}};
        for (int layer = 0; layer < 2; layer++) { // a dark edge, then the skin
            g.setColor(new java.awt.Color(layer == 0 ? 0xb07a55 : 0xe2b48f));
            int edge = layer == 0 ? 4 : 0;
            g.fillRoundRect(272 - edge, 185 - edge, 84 + 2 * edge, 95 + 2 * edge, 46, 46);
            g.fillRoundRect(288 - edge, 250, 52 + 2 * edge, 110, 20, 20);
            g.setStroke(new java.awt.BasicStroke(19 + 2 * edge, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND));
            for (int[] f : fingers) {
                g.drawLine(f[0], f[1], f[2], f[3]);
            }
        }
        byte[] rgb = new byte[3 * 640 * 360];
        for (int i = 0; i < 640 * 360; i++) {
            int dot = picture.getRGB(i % 640, i / 640);
            rgb[3 * i] = (byte) (dot >> 16);
            rgb[3 * i + 1] = (byte) (dot >> 8);
            rgb[3 * i + 2] = (byte) dot;
        }
        return rgb;
    }
}
