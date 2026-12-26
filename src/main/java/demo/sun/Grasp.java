package demo.sun;

import java.util.List;

/** What hands want: one that moves turns the sky, two come closer or go away, and a fist flies on to the next world. The picture is a mirror. */
final class Grasp {

    /** What changes with this picture. @param yaw to the side @param pitch up or down @param zoom times the distance @param fist it was made just now */
    record Move(double yaw, double pitch, double zoom, boolean fist) {
    }

    private static final double TURN = 3.4; // for a hand that goes through the whole picture
    private static final double HOLD = 0.3; // seconds
    private static final double AWAY = 0.5;
    private static final int[] FINGERS = {5, 9, 13, 17}; // where they begin. The thumb does what it wants

    private int before; // open hands in the last picture
    private double x;
    private double y;
    private double apart;
    private double tilt;
    private double held;
    private double gone = AWAY;
    private boolean armed;

    /** How many of the four fingers are stretched. The tip of a bent one is nearer to the wrist than its middle. */
    static int stretched(Hands.Hand hand) {
        int n = 0;
        for (int f : FINGERS) {
            n += hand.apart(0, f + 3) > 1.05 * hand.apart(0, f + 1) ? 1 : 0;
        }
        return n;
    }

    /** @param width of the picture in dots @param seconds since the last one */
    Move step(List<Hands.Hand> hands, double width, double seconds) {
        var open = hands.stream().filter(h -> stretched(h) >= 3).sorted((a, b) -> Double.compare(a.x(9), b.x(9))).toList();
        boolean fist = hands.stream().anyMatch(h -> stretched(h) == 0);
        gone = fist ? 0 : gone + seconds;
        held = fist ? held + seconds : 0;
        armed |= !open.isEmpty() && gone > AWAY; // first a hand is open
        boolean now = armed && held > HOLD;
        armed &= !now;

        double yaw = 0;
        double pitch = 0;
        double zoom = 1;
        if (!open.isEmpty() && !fist) {
            var a = open.getFirst();
            var b = open.getLast();
            double toX = (a.x(9) + b.x(9)) / 2 / width;
            double toY = (a.y(9) + b.y(9)) / 2 / width;
            double toApart = Math.max(0.05, Math.hypot(b.x(9) - a.x(9), b.y(9) - a.y(9)) / width);
            double toTilt = open.size() < 2 ? 0 : Math.atan2(b.y(9) - a.y(9), b.x(9) - a.x(9));
            if (before == open.size()) { // else a hand came or went, and nothing should jump
                yaw = -TURN * calm(toX - x) + (open.size() < 2 ? 0 : calm(toTilt - tilt));
                pitch = TURN * calm(toY - y);
                zoom = open.size() < 2 ? 1 : Math.clamp(apart / toApart, 0.8, 1.25);
            }
            x = toX;
            y = toY;
            apart = toApart;
            tilt = toTilt;
        }
        before = fist ? 0 : open.size();
        return new Move(yaw, pitch, zoom, now);
    }

    /** No hand is ever quite still, and nothing jumps. */
    private static double calm(double by) {
        double size = Math.abs(by);
        return size > 0.3 ? 0 : by * size / (size + 0.002);
    }
}
