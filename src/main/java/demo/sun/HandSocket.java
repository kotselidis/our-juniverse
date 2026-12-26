package demo.sun;

import io.quarkus.websockets.next.OnBinaryMessage;
import io.quarkus.websockets.next.OnClose;
import io.quarkus.websockets.next.OnTextMessage;
import io.quarkus.websockets.next.WebSocket;
import io.quarkus.websockets.next.WebSocketConnection;
import io.vertx.core.buffer.Buffer;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import java.util.ArrayList;
import java.util.List;
import org.jboss.logging.Logger;
import tools.jackson.databind.ObjectMapper;

/** Takes the pictures of a camera, one after the other, and says what the hands in them do. No picture is kept, and none leaves this computer. */
@Singleton
@WebSocket(path = "/hands")
public class HandSocket {

    private static final Logger LOG = Logger.getLogger("Space");
    private static final int MOST = 1280;
    private static final String HELLO = "I can see your hands. Move one to look around, and use two to come closer. And if you make a fist, we fly on.";

    /** @param soon what takes a moment @param broken why it does not work @param ready for the first picture @param voice where the narrator's greeting can be heard, or null */
    public record News(String soon, String broken, boolean ready, String voice) {
    }

    /** One hand. @param points x and y of 21 points, from 0 to 1 of the picture's width @param fist whether it is closed */
    public record Shape(List<Float> points, boolean fist) {
    }

    /** What the hands in one picture want. @param fist one was made just now */
    public record Held(List<Shape> hands, double yaw, double pitch, double zoom, boolean fist, double high) {
    }

    @Inject
    Space space;
    @Inject
    Voice voice;
    @Inject
    ObjectMapper json;

    private Hands hands; // finds them, once somebody wants that. It and the next two belong to the thread of the GPU
    private Grasp grasp = new Grasp();
    private long watched; // when the last picture came
    private volatile WebSocketConnection page;

    /** @param speaks "voice" if the narrator may speak */
    @OnTextMessage
    void begin(String speaks, WebSocketConnection from) {
        page = from;
        try {
            tell(from, new News("Getting the networks that find hands, 8 MB, only this once", null, false, null));
            var files = Hands.files(space.store());
            tell(from, new News("TornadoVM compiles the networks for your GPU. Everything stands still for a few seconds.", null, false, null));
            space.borrow(() -> {
                if (hands == null) {
                    var next = new Hands(files[0], files[1]);
                    next.warm();
                    hands = next;
                }
                grasp = new Grasp();
                return null;
            });
            tell(from, new News(null, null, true, speaks.equals("voice") ? voice.prepare(HELLO) : null));
        } catch (Exception e) {
            LOG.error("The hands do not work", e);
            tell(from, new News(null, "The hands do not work here: " + (e.getCause() == null ? e : e.getCause()).getMessage(), false, null));
        }
    }

    /** A picture: its width and height with two bytes each, then three bytes for each dot. */
    @OnBinaryMessage
    void look(Buffer picture, WebSocketConnection from) throws Exception {
        int width = picture.length() < 4 ? 0 : picture.getUnsignedShort(0);
        int height = width == 0 ? 0 : picture.getUnsignedShort(2);
        if (from == page && width > 0 && height > 0 && width <= MOST && height <= MOST && picture.length() == 4 + 3 * width * height) {
            byte[] rgb = picture.getBytes(4, picture.length());
            tell(from, space.borrow(() -> watch(rgb, width, height)));
        }
    }

    private Held watch(byte[] rgb, int width, int height) {
        long now = System.nanoTime();
        var found = hands == null ? List.<Hands.Hand>of() : hands.find(rgb, width, height);
        var move = grasp.step(found, width, Math.min(0.2, (now - watched) / 1e9));
        watched = now;
        var shapes = new ArrayList<Shape>();
        for (var hand : found) {
            var points = new ArrayList<Float>();
            for (int p = 0; p < 21; p++) {
                points.add((float) (hand.x(p) / width));
                points.add((float) (hand.y(p) / width));
            }
            shapes.add(new Shape(points, Grasp.stretched(hand) == 0));
        }
        return new Held(shapes, move.yaw(), move.pitch(), move.zoom(), move.fist(), (double) height / width);
    }

    @OnClose
    void end(WebSocketConnection gone) {
        if (page == gone) {
            page = null;
        }
    }

    private void tell(WebSocketConnection to, Object news) {
        if (to.isOpen()) {
            try {
                to.sendTextAndAwait(json.writeValueAsString(news));
            } catch (RuntimeException e) { // the page left just now
                LOG.debug("Nobody is there", e);
            }
        }
    }
}
