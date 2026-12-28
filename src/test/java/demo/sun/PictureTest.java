package demo.sun;

import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/** Draws a few places into target/pictures. Run with -Dpictures=earth,saturn */
@EnabledIfSystemProperty(named = "pictures", matches = ".+")
class PictureTest {

    @Test
    void draw() throws Exception {
        Main.prepareGpu();
        var space = new Space();
        space.begin(Path.of(System.getProperty("user.home"), ".cache/until-the-sun-goes-out"), s -> { });
        new File("target/pictures").mkdirs();
        var look = new Space.Look(0, 0, 0, true, true);
        for (String place : System.getProperty("pictures").split(",")) {
            String[] p = place.split("@"); // name@zoom@turn@tilt
            if (p[0].equals("eclipse")) {
                space.eclipse();
                space.pace(0);
                space.when(Space.nextEclipse(space.worlds(), Space.now()));
            } else if (p[0].startsWith("life")) { // life6.75 is three quarters through chapter 6
                double at = Double.parseDouble(p[0].substring(4));
                space.tell(Math.floor(at), 30, false);
                space.frame(look);
                space.tell(at, 30, false);
            } else if (p[0].startsWith("hop:")) { // hop:60 is one minute after somebody took the lander, and the computer flies it
                space.take(0);
                space.frame(look);
                space.steer(Pilot.Stick.FREE, true, true);
                for (long end = System.nanoTime() + (long) (Double.parseDouble(p[0].substring(4)) * 1e9); System.nanoTime() < end;) {
                    space.frame(look);
                }
            } else if (p[0].startsWith("sky:")) { // sky:Athens:2026-12-26T21.00:saturn is a telescope over Athens; :day with the light of day
                String[] t = p[0].split(":");
                var town = space.sky().towns.stream().filter(w -> w.name().equals(t[1])).findFirst().orElseThrow();
                var told = space.sky().tell(space.worlds(), town, java.time.LocalDateTime.parse(t[2].replace('.', ':')), java.time.LocalDateTime.now());
                System.out.println(told);
                space.stand(town.name(), town.country(), told.jd(), told.look(), t.length > 3 && t[3].equals("day"));
                space.frame(look);
                if (t.length > 3 && !t[3].equals("day")) {
                    space.gaze(t[3]);
                }
            } else if (p[0].startsWith("deep:")) { // deep:s-Vega:-50 is Vega 50,000 years ago; deep:leave is the first second
                String[] t = p[0].split(":");
                space.depart();
                space.among(t[1].equals("leave") ? null : t[1].replace("_", " "), t.length > 2 ? Double.parseDouble(t[2]) : 0.0, null);
                System.out.println(space.deep().tell(t[1].replace("_", " "), 2026));
                for (int i = 0; i < (t[1].equals("leave") ? 40 : 260); i++) { // the way there
                    space.frame(look);
                    Thread.sleep(50);
                }
            } else if (p[0].startsWith("trip:")) { // trip:cassini:1.5
                String[] t = p[0].split(":");
                space.travel(t[1], Math.floor(Double.parseDouble(t[2])), 30, false);
                space.frame(look);
                space.travel(t[1], Double.parseDouble(t[2]), 30, false);
            } else {
                space.go(p[0]);
            }
            for (int i = 0; i < 80 && !p[0].startsWith("hop:"); i++) {
                space.frame(i == 50 && p.length > 1 ? new Space.Look(p.length > 2 ? Double.parseDouble(p[2]) : 0, p.length > 3 ? Double.parseDouble(p[3]) : 0, Double.parseDouble(p[1]), true, true) : look);
                Thread.sleep(50);
            }
            long begin = System.nanoTime();
            for (int i = 0; i < 20; i++) {
                space.frame(look);
            }
            double each = (System.nanoTime() - begin) / 20e6;
            var frame = space.frame(look);
            var picture = new BufferedImage(Space.WIDTH, Space.HEIGHT, BufferedImage.TYPE_INT_RGB);
            var points = ByteBuffer.wrap(frame.picture()).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer();
            for (int i = 0; i < Space.WIDTH * Space.HEIGHT; i++) {
                int c = points.get(i);
                picture.setRGB(i % Space.WIDTH, i / Space.WIDTH, (c & 255) << 16 | c & 0xff00 | c >> 16 & 255);
            }
            var pen = picture.createGraphics();
            frame.state().labels().forEach(l -> pen.drawString(l.name(), l.x(), l.y()));
            ImageIO.write(picture, "png", new File("target/pictures/" + p[0].replace(':', '-') + ".png"));
            System.out.printf("%s: %.1f ms, %s, %,.0f km away%n", place, each, frame.state().day(), frame.state().away());
            System.out.println(frame.state().life() + " " + frame.state().trip() + " " + frame.state().hop() + " " + frame.state().above() + " " + frame.state().deep() + " " + space.meter());
        }
    }
}
